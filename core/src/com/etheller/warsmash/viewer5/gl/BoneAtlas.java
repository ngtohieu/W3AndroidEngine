package com.etheller.warsmash.viewer5.gl;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;

import com.badlogic.gdx.graphics.GL20;

/**
 * The bone matrices of every instance a scene draws in a frame, packed one after another into one texture and sent
 * before anything is drawn with them. One upload per instance was the largest single cost of a frame on phones.
 *
 * Matrices that have not changed for a while (trees, buildings, what is dead) are kept in the first rows, which are
 * sent only after something was put there; the others are packed anew behind those rows and sent every frame.
 */
public class BoneAtlas {
	public static final int WIDTH = 1024;
	// Uploading into a texture the GPU may still read from the last frame makes some drivers wait or copy it.
	private static final int TEXTURE_COUNT = 3;
	/** So many frames matrices have to stay as they are before they are kept. */
	private static final int CALM_FRAMES = 30;
	/** So many rows that did not change are sent between two that did rather than making two uploads of it. */
	private static final int STALE_GAP = 2;
	/**
	 * After so many uploads the kept rows are sent again, and after so many frames without an upload everything is, for
	 * a texture whose contents the driver lost.
	 */
	private static final int REFRESH_UPLOADS = 120;

	/** Where the matrices of one instance are while it is packed in every frame. */
	public static final class Place {
		private final BoneAtlas atlas;
		private int stamp;
		private int base;
		private int texels;
		/** How many frames in a row the matrices were those of the frame before. */
		private int calm;
		/** Its number among the kept ones, or -1. */
		private int kept = -1;

		public Place(final BoneAtlas atlas) {
			this.atlas = atlas;
		}

		public boolean isIn(final BoneAtlas atlas) {
			return this.atlas == atlas;
		}

		/** The texel the matrices start at. */
		public int getBase() {
			return this.base;
		}
	}

	private final GL20 gl;
	private final DataTexture[] textures = new DataTexture[TEXTURE_COUNT];
	private int textureIndex;
	/** Starts at one row and grows: each of the small scenes of the interface has an atlas, with a model or two. */
	private float[] data = new float[WIDTH * 4];
	private FloatBuffer heap;
	/** What is packed behind the kept rows. */
	private int usedTexels;
	private int stamp;
	/** Whether a matrix that is not kept differs from what lay in its place in the frame before. */
	private boolean changed;
	/** The texels behind the kept rows that the texture last filled holds, and how many kept rows those were. */
	private int uploadedTexels;
	private int uploadedKeptRows;
	private int skippedUploads;

	private float[] keptData = new float[0];
	private int keptRows;
	private Place[] kept = new Place[0];
	private int keptCount;
	private int keptTexels;
	/** Behind this no place was given to anything yet; the ones given back before it are the free ones. */
	private int keptEnd;
	private int[] freeBases = new int[0];
	private int[] freeTexels = new int[0];
	private int freeCount;
	/** What was to be kept in this frame and found no place. */
	private int wantedTexels;
	// The kept rows that a texture does not have yet: from the first to before the last.
	private final int[] staleFrom = new int[TEXTURE_COUNT];
	private final int[] staleTo = new int[TEXTURE_COUNT];
	private final int[] uploads = new int[TEXTURE_COUNT];
	/** Textures of this many rows are not worth letting go of. */
	private static final int FEW_ROWS = 32;
	private final RecentPeak recent = new RecentPeak();
	/** The height the textures get when their turn comes, and how many of them still wait for it. */
	private int lowerRows;
	private int toLower;

	public BoneAtlas(final GL20 gl) {
		this.gl = gl;
	}

	public void dispose() {
		for (final DataTexture texture : this.textures) {
			if (texture != null) {
				texture.dispose();
			}
		}
	}

	public void begin() {
		for (int i = this.keptCount - 1; i >= 0; i--) {
			if (this.kept[i].stamp != this.stamp) {
				giveBack(this.kept[i]);
			}
		}
		if ((this.keptEnd > WIDTH) && ((this.keptTexels * 2) < this.keptEnd)) {
			// mostly gaps: all of them are put there again, side by side
			this.wantedTexels += this.keptTexels;
			while (this.keptCount > 0) {
				giveBack(this.kept[this.keptCount - 1]);
			}
		}
		if (this.keptCount == 0) {
			this.keptEnd = 0;
			this.freeCount = 0;
		}
		// What is packed anew starts behind the kept rows, so their number stays the same until the next frame.
		this.keptRows = ((this.keptEnd + this.wantedTexels + WIDTH) - 1) / WIDTH;
		this.wantedTexels = 0;
		if (this.keptData.length < (this.keptRows * WIDTH * 4)) {
			this.keptData = Arrays.copyOf(this.keptData, this.keptRows * WIDTH * 4);
		}
		this.usedTexels = 0;
		this.changed = false;
		this.stamp++;
	}

	public int getStamp() {
		return this.stamp;
	}

	/**
	 * Whether the matrices are kept from the frame before, so that they need not be added.
	 *
	 * @param changed whether they are other ones than when they were packed last
	 */
	public boolean keeps(final Place place, final int floatCount, final boolean changed) {
		final int texels = floatCount / 4;
		final boolean same = !changed && (place.stamp == (this.stamp - 1)) && (place.texels == texels);
		place.stamp = this.stamp;
		if (same) {
			place.calm++;
			return place.kept >= 0;
		}
		if (place.kept >= 0) {
			giveBack(place);
		}
		place.texels = texels;
		place.calm = 0;
		return false;
	}

	/**
	 * Packs matrices that are not kept. Those that do not fit in the rest of a row start on the next row, and a model
	 * with more bones than a row holds takes whole rows, so the texture never needs to be wider than {@link #WIDTH}
	 * (phones allow no more than 8192 texels).
	 */
	public void add(final Place place, final float[] matrices) {
		final int texels = place.texels;
		if ((place.calm >= CALM_FRAMES) && (texels <= WIDTH) && keep(place)) {
			System.arraycopy(matrices, 0, this.keptData, place.base * 4, texels * 4);
			final int row = place.base / WIDTH;
			for (int i = 0; i < TEXTURE_COUNT; i++) {
				final boolean none = this.staleTo[i] <= this.staleFrom[i];
				this.staleFrom[i] = none ? row : Math.min(this.staleFrom[i], row);
				this.staleTo[i] = none ? row + 1 : Math.max(this.staleTo[i], row + 1);
			}
			return;
		}
		final int base = start(this.usedTexels, texels);
		final int end = base + texels;
		if ((end * 4) > this.data.length) {
			this.data = Arrays.copyOf(this.data, Math.max(this.data.length * 2, end * 4));
		}
		// In a game that moves one of the first matrices differs already, so there the comparing is over at once.
		if (this.changed || !holds(matrices, base * 4, texels * 4)) {
			this.changed = true;
			System.arraycopy(matrices, 0, this.data, base * 4, texels * 4);
		}
		this.usedTexels = end;
		place.base = (this.keptRows * WIDTH) + base;
	}

	private static int start(final int used, final int texels) {
		final int rowEnd = ((used / WIDTH) + 1) * WIDTH;
		return ((used + texels) > rowEnd) && ((used % WIDTH) != 0) ? rowEnd : used;
	}

	private boolean keep(final Place place) {
		int base = -1;
		for (int i = 0; i < this.freeCount; i++) {
			if (this.freeTexels[i] == place.texels) {
				base = this.freeBases[i];
				this.freeCount--;
				this.freeBases[i] = this.freeBases[this.freeCount];
				this.freeTexels[i] = this.freeTexels[this.freeCount];
				break;
			}
		}
		if (base < 0) {
			base = start(this.keptEnd, place.texels);
			if ((base + place.texels) > (this.keptRows * WIDTH)) {
				this.wantedTexels += place.texels;
				return false;
			}
			this.keptEnd = base + place.texels;
		}
		if (this.keptCount == this.kept.length) {
			this.kept = Arrays.copyOf(this.kept, (this.keptCount * 2) + 8);
		}
		place.base = base;
		place.kept = this.keptCount;
		this.kept[this.keptCount++] = place;
		this.keptTexels += place.texels;
		return true;
	}

	private void giveBack(final Place place) {
		if (this.freeCount == this.freeBases.length) {
			this.freeBases = Arrays.copyOf(this.freeBases, (this.freeCount * 2) + 8);
			this.freeTexels = Arrays.copyOf(this.freeTexels, (this.freeCount * 2) + 8);
		}
		this.freeBases[this.freeCount] = place.base;
		this.freeTexels[this.freeCount++] = place.texels;
		this.keptTexels -= place.texels;
		final Place last = this.kept[--this.keptCount];
		this.kept[place.kept] = last;
		last.kept = place.kept;
		this.kept[this.keptCount] = null;
		place.kept = -1;
	}

	private boolean holds(final float[] matrices, final int offset, final int floatCount) {
		final float[] data = this.data;
		for (int i = 0; i < floatCount; i++) {
			if (data[offset + i] != matrices[i]) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Sends the matrices of the frame that are not kept and the kept ones the next texture lacks, or nothing when the
	 * texture last filled has them all: while the game is paused, or in an interface scene that stands still, they are
	 * the same frame after frame.
	 */
	public void upload() {
		final int packedRows = ((this.usedTexels + WIDTH) - 1) / WIDTH;
		letGoOfPeak(this.keptRows + packedRows);
		final boolean same = (this.toLower == 0) && isLastFilledCurrent();
		if (same && (((this.keptRows + packedRows) == 0) || (this.skippedUploads < REFRESH_UPLOADS))) {
			this.skippedUploads++;
			return;
		}
		this.skippedUploads = 0;
		this.textureIndex = (this.textureIndex + 1) % TEXTURE_COUNT;
		final int index = this.textureIndex;
		final int rows = this.keptRows + packedRows;
		DataTexture texture = this.textures[index];
		boolean all = same || (this.uploads[index]++ >= REFRESH_UPLOADS);
		if (texture == null) {
			texture = new DataTexture(this.gl, 4, WIDTH, rows);
			this.textures[index] = texture;
			all = true;
		}
		else if (texture.getHeight() < rows) {
			texture.reserve(WIDTH, rows);
			all = true;
		}
		else if ((this.toLower > 0) && (texture.getHeight() > Math.max(this.lowerRows, rows))) {
			texture.setHeight(Math.max(this.lowerRows, rows));
			all = true;
		}
		if (this.toLower > 0) {
			this.toLower--;
		}
		int from = this.staleFrom[index];
		int to = Math.min(this.staleTo[index], this.keptRows);
		if (all) {
			from = 0;
			to = this.keptRows;
			this.uploads[index] = 0;
		}
		this.staleFrom[index] = 0;
		this.staleTo[index] = 0;
		this.uploadedTexels = packedRows * WIDTH;
		this.uploadedKeptRows = this.keptRows;
		if ((packedRows > 0) && (to > from) && ((this.keptRows - to) <= STALE_GAP)) {
			to = this.keptRows;
			start(rows - from);
			this.heap.put(this.keptData, from * WIDTH * 4, (to - from) * WIDTH * 4);
			putPacked(packedRows);
			send(texture, from, rows - from);
			return;
		}
		if (to > from) {
			start(to - from);
			this.heap.put(this.keptData, from * WIDTH * 4, (to - from) * WIDTH * 4);
			send(texture, from, to - from);
		}
		if (packedRows > 0) {
			start(packedRows);
			putPacked(packedRows);
			send(texture, this.keptRows, packedRows);
		}
	}

	private boolean isLastFilledCurrent() {
		if (this.textures[this.textureIndex] == null) {
			return (this.keptRows == 0) && (this.usedTexels == 0);
		}
		return (this.staleTo[this.textureIndex] <= this.staleFrom[this.textureIndex]) && ((this.usedTexels == 0)
				|| (!this.changed && (this.usedTexels <= this.uploadedTexels) && (this.keptRows == this.uploadedKeptRows)));
	}

	/** What a frame long ago needed and none does any more: memory now, the textures one in each of the next frames. */
	private void letGoOfPeak(final int rows) {
		final DataTexture texture = this.textures[this.textureIndex];
		final int held = texture == null ? 0 : texture.getHeight();
		final int keep = this.recent.frame(rows, held);
		if ((keep < 0) || (held <= FEW_ROWS)) {
			return;
		}
		this.lowerRows = Math.max(keep, FEW_ROWS);
		this.toLower = TEXTURE_COUNT;
		final int floats = this.lowerRows * WIDTH * 4;
		if (this.data.length > floats) {
			this.data = Arrays.copyOf(this.data, floats);
		}
		if (this.keptData.length > floats) {
			this.keptData = Arrays.copyOf(this.keptData, floats);
		}
		this.heap = null;
	}

	private void start(final int rows) {
		final int floats = rows * WIDTH * 4;
		if ((this.heap == null) || (this.heap.capacity() < floats)) {
			this.heap = ByteBuffer.allocateDirect(Math.max(floats, this.data.length) * 4).order(ByteOrder.nativeOrder())
					.asFloatBuffer();
		}
		this.heap.clear();
	}

	private void putPacked(final int rows) {
		final int floats = rows * WIDTH * 4;
		if (this.data.length < floats) {
			this.data = Arrays.copyOf(this.data, floats);
		}
		this.heap.put(this.data, 0, floats);
	}

	private void send(final DataTexture texture, final int firstRow, final int rows) {
		this.heap.flip();
		texture.bindAndUpdateRows(this.heap, firstRow, rows);
	}

	public DataTexture getTexture() {
		return this.textures[this.textureIndex];
	}
}
