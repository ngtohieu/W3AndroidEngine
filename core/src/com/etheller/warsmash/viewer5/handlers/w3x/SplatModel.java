package com.etheller.warsmash.viewer5.handlers.w3x;

import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.BufferUtils;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.RenderMathUtils;
import com.etheller.warsmash.viewer5.ViewerTextureRenderable;

/**
 * TODO this is copied from RivSoft stuff.
 * https://github.com/d07RiV/wc3data/blob/3435e9728663825d892693318d0a0bb823dfad8c/src/mdx/viewer/handlers/w3x/splatmodel.js
 *
 * Shouldn't this just be a geomtry shader that takes X/Y/Texture as input and
 * renders a splat, so that we can simply change the X/Y attribute values and
 * move around the unit selection circles without memory allocations? For now I
 * plan to simply port the RivSoft stuff, and come back later.
 */
public class SplatModel implements Comparable<SplatModel> {
	private static final int MAX_VERTICES = 65000;
	private static final float NO_ABS_HEIGHT = -257f;
	/** Farther than any ground; past the range of an int every tile is the same one, and counting them never ends. */
	private static final int FARTHEST_TILE = 1 << 24;
	private final ViewerTextureRenderable texture;
	private final List<Batch> batches;
	public final float[] color;
	private final List<float[]> locations;
	private final List<SplatMover> splatInstances;
	private final boolean unshaded;
	private final boolean noDepthTest;
	private final boolean highPriority;
	private final boolean aboveWater;
	private boolean released;
	private int blendSrc = GL20.GL_SRC_ALPHA;
	private int blendDst = GL20.GL_ONE_MINUS_SRC_ALPHA;
	/** The centre offset of splats added since the batches were last built; null when they are up to date. */
	private float[] pendingCenterOffset;
	/** Whether marks were changed since the buffers had them. */
	private boolean stale;
	/** Whether marks were moved whose place among the vertices has not been worked out since. */
	private boolean waiting;

	public SplatModel(final GL30 gl, final ViewerTextureRenderable texture, final List<float[]> locations,
			final float[] centerOffset, final List<Consumer<SplatMover>> unitMapping, final boolean unshaded,
			final boolean noDepthTest, final boolean highPriority, final boolean aboveWater) {
		this.texture = texture;
		this.unshaded = unshaded;
		this.noDepthTest = noDepthTest;
		this.highPriority = highPriority;
		this.aboveWater = aboveWater;
		this.batches = new ArrayList<>();
		this.color = new float[] { 1, 1, 1, 1 };

		this.locations = locations;
		if (unitMapping != null) {
			this.splatInstances = new ArrayList<>();
			for (int i = 0; i < unitMapping.size(); i++) {
				this.splatInstances.add(new SplatMover(this));
			}
		}
		else {
			this.splatInstances = null;
		}
		loadBatches(gl, centerOffset);
		if (unitMapping != null) {
			if (this.splatInstances.size() != unitMapping.size()) {
				throw new IllegalStateException();
			}
			for (int i = 0; i < this.splatInstances.size(); i++) {
				unitMapping.get(i).accept(this.splatInstances.get(i));
			}
		}
	}

	public void dispose(final GL30 gl) {
		for (int i = 0, n = this.batches.size(); i < n; i++) {
			final Batch b = this.batches.get(i);
			// Vertices
			gl.glDeleteBuffer(b.vertexBuffer);

			// Faces.
			gl.glDeleteBuffer(b.faceBuffer);
		}
		this.batches.clear();
	}

	/**
	 * Frees the buffers of a batch taken off the ground for good (a selection that ended). A unit can still hold one of
	 * its movers for a while; moving it then does nothing.
	 */
	public void release(final GL30 gl) {
		this.released = true;
		dispose(gl);
	}

	public void compact(final GL30 gl, final float[] centerOffset) {
		// delete all the batches
		dispose(gl);

		loadBatches(gl, centerOffset);
	}

	private void loadBatches(final GL30 gl, final float[] centerOffset) {
		this.stale = false;
		final List<float[]> vertices = new ArrayList<>();
		final List<float[]> uvs = new ArrayList<>();
		final List<float[]> absoluteHeights = new ArrayList<>();
		final List<int[]> indices = new ArrayList<>();
		final List<SplatMover> batchRenderUnits = new ArrayList<>();
		final int instances = this.locations.size();
		for (int idx = 0; idx < instances; ++idx) {
			final float[] locs = this.locations.get(idx);
			final float x0 = locs[0];
			final float y0 = locs[1];
			final float x1 = locs[2];
			final float y1 = locs[3];
			final float zoffs = locs[4];

			final float centerOffsetX = centerOffset[0];
			final float centerOffsetY = centerOffset[1];
			final int ix0 = (int) Math.floor((x0 - centerOffsetX) / 128.0);
			final int ix1 = (int) Math.ceil((x1 - centerOffsetX) / 128.0);
			final int iy0 = (int) Math.floor((y0 - centerOffsetY) / 128.0);
			final int iy1 = (int) Math.ceil((y1 - centerOffsetY) / 128.0);

			// In doubles, as a script's image can be so large that the counts do not fit an int or a long.
			final double newVerts = (((double) iy1 - iy0) + 1) * (((double) ix1 - ix0) + 1);
			final double maxPossibleVerts = (Math.ceil((y1 - y0) / 128.0) + 2) * (Math.ceil((x1 - x0) / 128.0) + 2);
			final double maxPossibleFaces = (Math.ceil((y1 - y0) / 128.0) + 1) * (Math.ceil((x1 - x0) / 128.0) + 1);

			final double numVertsToCrate = this.splatInstances == null ? newVerts : maxPossibleVerts;
			if ((numVertsToCrate <= MAX_VERTICES) && ((vertices.size() + numVertsToCrate) > MAX_VERTICES)) {
				addBatch(gl, vertices, uvs, absoluteHeights, indices, batchRenderUnits);
				vertices.clear();
				uvs.clear();
				absoluteHeights.clear();
				indices.clear();
				batchRenderUnits.clear();
			}

			final int start = vertices.size();
			final SplatMover splatMover = (this.splatInstances == null) ? null
					: this.splatInstances.get(idx).reset(start * 3 * 4, indices.size() * 6 * 2, idx);
			// The movers only upload their height when it changes, so a rebuild keeps the height they have.
			final float absoluteHeight = ((splatMover != null) && splatMover.heightIsAbsolute)
					? splatMover.absoluteHeightValue
					: NO_ABS_HEIGHT;

			if ((numVertsToCrate > MAX_VERTICES) || !isCountable(ix0) || !isCountable(ix1) || !isCountable(iy0)
					|| !isCountable(iy1)) {
				continue;
			}

			final int step = (ix1 - ix0) + 1;
			final float uvXScale = x1 - x0;
			final float uvYScale = y1 - y0;
			for (int iy = iy0; iy <= iy1; ++iy) {
				final float y = (iy * 128.0f) + centerOffsetY;
				for (int ix = ix0; ix <= ix1; ++ix) {
					final float x = (ix * 128.0f) + centerOffsetX;
					final float[] vertex = new float[] { x, y, zoffs };
					vertices.add(vertex);
					final float[] uv = new float[] { (x - x0) / uvXScale, 1.0f - ((y - y0) / uvYScale) };
					uvs.add(uv);
					final float[] absHeight = new float[] { absoluteHeight };
					absoluteHeights.add(absHeight);
					if (splatMover != null) {
						splatMover.vertices.add(vertex);
						splatMover.uvs.add(uv);
						splatMover.absoluteHeights.add(absHeight);
					}
				}
			}
			if (splatMover != null) {
				splatMover.uvXScale = uvXScale;
				splatMover.uvYScale = uvYScale;
				splatMover.locs = locs;
				splatMover.ix0 = ix0;
				splatMover.iy0 = iy0;
				splatMover.ix1 = ix1;
				splatMover.iy1 = iy1;

				final float y = (iy1 * 128.0f) + centerOffsetY;
				final float x = (ix1 * 128.0f) + centerOffsetX;
				while (splatMover.vertices.size() < maxPossibleVerts) {
					final float[] vertex = new float[] { x, y, zoffs };
					vertices.add(vertex);
					final float[] uv = new float[] { (x - x0) / uvXScale, 1.0f - ((y - y0) / uvYScale) };
					uvs.add(uv);
					final float[] absHeight = new float[] { absoluteHeight };
					absoluteHeights.add(absHeight);
					splatMover.vertices.add(vertex);
					splatMover.uvs.add(uv);
					splatMover.absoluteHeights.add(absHeight);
				}
			}
			for (int i = 0; i < (iy1 - iy0); ++i) {
				for (int j = 0; j < (ix1 - ix0); ++j) {
					final int i0 = start + (i * step) + j;
					final int[] indexArray = new int[] { i0, i0 + 1, i0 + step, i0 + 1, i0 + step + 1, i0 + step };
					indices.add(indexArray);
					if (splatMover != null) {
						splatMover.indices.add(indexArray);
					}
				}
			}
			if (this.splatInstances != null) {
				batchRenderUnits.add(splatMover);

				while (splatMover.indices.size() < maxPossibleFaces) {
					final int i0 = start;
					final int[] indexArray = new int[] { i0, i0, i0, i0, i0, i0 };
					indices.add(indexArray);
					splatMover.indices.add(indexArray);
				}
			}

		}
		if (indices.size() > 0) {
			addBatch(gl, vertices, uvs, absoluteHeights, indices, batchRenderUnits);
		}
		if (this.splatInstances != null) {
			for (final SplatMover splatMover : this.splatInstances) {
				if (splatMover.hidden) {
					splatMover.hide();
				}
			}
		}
	}

	private static boolean isCountable(final double tile) {
		return Math.abs(tile) <= FARTHEST_TILE;
	}

	private void addBatch(final GL30 gl, final List<float[]> vertices, final List<float[]> uvs,
			final List<float[]> absoluteHeights, final List<int[]> indices, final List<SplatMover> batchRenderUnits) {
		final int uvsOffset = vertices.size() * 3 * 4;
		final int paramsOffset = uvsOffset + (uvs.size() * 4 * 2);

		final int vertexBuffer = gl.glGenBuffer();
		gl.glBindBuffer(GL30.GL_ARRAY_BUFFER, vertexBuffer);
		gl.glBufferData(GL30.GL_ARRAY_BUFFER, uvsOffset + (uvs.size() * 4 * 2) + (absoluteHeights.size() * 4), null,
				GL30.GL_STATIC_DRAW);
		gl.glBufferSubData(GL30.GL_ARRAY_BUFFER, 0, vertices.size() * 4 * 3, RenderMathUtils.wrap(vertices));
		gl.glBufferSubData(GL30.GL_ARRAY_BUFFER, uvsOffset, uvs.size() * 4 * 2, RenderMathUtils.wrap(uvs));
		gl.glBufferSubData(GL30.GL_ARRAY_BUFFER, paramsOffset, absoluteHeights.size() * 4,
				RenderMathUtils.wrap(absoluteHeights));

		final int faceBuffer = gl.glGenBuffer();
		gl.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, faceBuffer);
		gl.glBufferData(GL30.GL_ELEMENT_ARRAY_BUFFER, indices.size() * 6 * 2, RenderMathUtils.wrapFaces(indices),
				GL30.GL_STATIC_DRAW);

		this.batches.add(new Batch(uvsOffset, vertexBuffer, faceBuffer, indices.size() * 6, paramsOffset,
				batchRenderUnits.toArray(new SplatMover[0])));
		for (final SplatMover mover : batchRenderUnits) {
			mover.uvsOffset = uvsOffset;
			mover.absHeightsOffset = paramsOffset;
		}
	}

	/**
	 * Builds the batches for the splats added since. A hundred splats added in one frame (a script making that many
	 * units) built them a hundred times over, every one a rebuild of all of the splats there are.
	 */
	private boolean rebuildPending() {
		return (this.pendingCenterOffset != null) && !this.released;
	}

	private void flushAdded() {
		final float[] centerOffset = this.pendingCenterOffset;
		if (centerOffset != null) {
			this.pendingCenterOffset = null;
			if (!this.released) {
				compact(Gdx.gl30, centerOffset);
			}
		}
	}

	public boolean prepare(final GL30 gl) {
		return prepare(gl, null);
	}

	/**
	 * Whether the splat has anything to draw; one that is only empty still leaves its depth test, as when drawn.
	 *
	 * @param view what is in view: marks that moved, and neither are in it nor were, wait until they are; null brings
	 *             all of them up to date
	 */
	public boolean prepare(final GL30 gl, final MarkView view) {
		flushAdded();
		if (this.color[3] <= 0) {
			return false;
		}

		if (this.noDepthTest) {
			gl.glDisable(GL20.GL_DEPTH_TEST);
		}
		else {
			gl.glEnable(GL20.GL_DEPTH_TEST);
		}
		if (this.waiting) {
			this.waiting = false;
			for (int i = 0, n = this.batches.size(); i < n; i++) {
				for (final SplatMover mover : this.batches.get(i).movers) {
					this.waiting |= mover.waits(view);
				}
			}
		}
		if (this.stale) {
			this.stale = false;
			for (int i = 0, n = this.batches.size(); i < n; i++) {
				uploadStale(gl, this.batches.get(i));
			}
		}
		return !this.batches.isEmpty();
	}

	/**
	 * The units of a battle move their marks all in one frame, and each mark that went into the buffers by itself was
	 * up to three calls into the driver. What lies side by side goes there together, once before it is drawn.
	 */
	private static void uploadStale(final GL30 gl, final Batch batch) {
		final SplatMover[] movers = batch.movers;
		int stale = 0;
		for (final SplatMover mover : movers) {
			stale |= mover.stale;
		}
		if (stale == 0) {
			return;
		}
		if ((stale & ~STALE_FACES) != 0) {
			gl.glBindBuffer(GL30.GL_ARRAY_BUFFER, batch.vertexBuffer);
			uploadStale(gl, movers, stale & STALE_VERTICES);
			uploadStale(gl, movers, stale & STALE_UVS);
			uploadStale(gl, movers, stale & STALE_HEIGHTS);
		}
		if ((stale & STALE_FACES) != 0) {
			gl.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, batch.faceBuffer);
			uploadStale(gl, movers, STALE_FACES);
		}
		for (final SplatMover mover : movers) {
			mover.stale = 0;
		}
	}

	private static void uploadStale(final GL30 gl, final SplatMover[] movers, final int what) {
		if (what == 0) {
			return;
		}
		int first = 0;
		while (first < movers.length) {
			if ((movers[first].stale & what) == 0) {
				first++;
				continue;
			}
			int last = first;
			for (int i = first + 1; (i < movers.length) && ((i - last) <= STALE_GAP)
					&& movers[i].follows(movers[i - 1], what); i++) {
				if ((movers[i].stale & what) != 0) {
					last = i;
				}
			}
			final int offset = movers[first].offset(what);
			if (what == STALE_FACES) {
				final ShortBuffer data = scratchShorts(movers, first, last);
				gl.glBufferSubData(GL30.GL_ELEMENT_ARRAY_BUFFER, offset, data.remaining() * 2, data);
			}
			else {
				final FloatBuffer data = scratchFloats(movers, first, last, what);
				gl.glBufferSubData(GL30.GL_ARRAY_BUFFER, offset, data.remaining() * 4, data);
			}
			first = last + 1;
		}
	}

	/** To be called when {@link #prepare} said that there is something to draw. */
	public void render(final GL30 gl, final ShaderProgram shader) {
		gl.glActiveTexture(GL30.GL_TEXTURE1);
		gl.glBindTexture(GL30.GL_TEXTURE_2D, this.texture.getGlHandle());
		shader.setUniformi("u_show_lighting", this.unshaded ? 0 : 1);
		shader.setUniformi("u_aboveWater", this.aboveWater ? 1 : 0);
		shader.setUniform4fv("u_color", this.color, 0, 4);
		final boolean ownBlend = (this.blendSrc != GL20.GL_SRC_ALPHA) || (this.blendDst != GL20.GL_ONE_MINUS_SRC_ALPHA);
		shader.setUniformi("u_alphaBlend", ownBlend ? 0 : 1);
		if (ownBlend) {
			gl.glBlendFunc(this.blendSrc, this.blendDst);
		}

		for (int i = 0, n = this.batches.size(); i < n; i++) {
			final Batch b = this.batches.get(i);
			// Vertices
			gl.glBindBuffer(GL30.GL_ARRAY_BUFFER, b.vertexBuffer);
			shader.setVertexAttribute("a_position", 3, GL30.GL_FLOAT, false, 12, 0);
			shader.setVertexAttribute("a_uv", 2, GL30.GL_FLOAT, false, 8, b.uvsOffset);
			shader.setVertexAttribute("a_absoluteHeight", 1, GL30.GL_FLOAT, false, 4, b.paramsOffset);

			// Faces.
			gl.glBindBuffer(GL30.GL_ELEMENT_ARRAY_BUFFER, b.faceBuffer);

			// Draw
			PerfStats.draw();
			gl.glDrawElements(GL30.GL_TRIANGLES, b.elements, GL30.GL_UNSIGNED_SHORT, 0);
		}
		if (ownBlend) {
			gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
		}
	}

	/** Blends the splat other than by its alpha, as an ubersplat of a model event may (additive glows). */
	public void setBlend(final int src, final int dst) {
		this.blendSrc = src;
		this.blendDst = dst;
	}

	public boolean isNoDepthTest() {
		return this.noDepthTest;
	}

	public boolean isHighPriority() {
		return this.highPriority;
	}

	public SplatMover add(final float x, final float y, final float x2, final float y2, final float zDepthUpward,
			final float[] centerOffset) {
		final float[] location = new float[] { x, y, x2, y2, zDepthUpward };
		this.locations.add(location);
		final SplatMover splatMover;
		if (this.splatInstances != null) {
			splatMover = new SplatMover(this);
			splatMover.locs = location;
			splatMover.index = this.locations.size() - 1;
			this.splatInstances.add(splatMover);
		}
		else {
			splatMover = null;
		}
		this.pendingCenterOffset = centerOffset;
		return splatMover;
	}

	private static final int STALE_VERTICES = 1;
	private static final int STALE_UVS = 2;
	private static final int STALE_HEIGHTS = 4;
	private static final int STALE_FACES = 8;
	/** As many marks in a row that did not change are sent again rather than making two uploads of it. */
	private static final int STALE_GAP = 8;

	private static final class Batch {
		private final int uvsOffset;
		private final int vertexBuffer;
		private final int faceBuffer;
		private final int elements;
		private final int paramsOffset;
		/** The marks of it that can move, as they lie in the buffers. */
		private final SplatMover[] movers;

		public Batch(final int uvsOffset, final int vertexBuffer, final int faceBuffer, final int elements,
				final int paramsOffset, final SplatMover[] movers) {
			this.uvsOffset = uvsOffset;
			this.vertexBuffer = vertexBuffer;
			this.faceBuffer = faceBuffer;
			this.elements = elements;
			this.paramsOffset = paramsOffset;
			this.movers = movers;
		}
	}

	// Splats move with their units every frame; the moved geometry goes through these shared buffers (GL copies
	// it right away) instead of a new direct buffer for each upload.
	private static FloatBuffer scratchFloatBuffer = BufferUtils.newFloatBuffer(256);
	private static ShortBuffer scratchShortBuffer = BufferUtils.newShortBuffer(256);

	private static FloatBuffer scratchFloats(final SplatMover[] movers, final int first, final int last,
			final int what) {
		int count = 0;
		for (int m = first; m <= last; m++) {
			count += movers[m].vertices.size() * floats(what);
		}
		if (scratchFloatBuffer.capacity() < count) {
			scratchFloatBuffer = BufferUtils.newFloatBuffer(Math.max(count, scratchFloatBuffer.capacity() * 2));
		}
		final FloatBuffer buffer = scratchFloatBuffer;
		buffer.clear();
		for (int m = first; m <= last; m++) {
			final List<float[]> values = movers[m].values(what);
			for (int i = 0, n = values.size(); i < n; i++) {
				buffer.put(values.get(i));
			}
		}
		buffer.flip();
		return buffer;
	}

	/** How many numbers a vertex has of it. */
	private static int floats(final int what) {
		return what == STALE_VERTICES ? 3 : what == STALE_UVS ? 2 : 1;
	}

	private static ShortBuffer scratchShorts(final SplatMover[] movers, final int first, final int last) {
		int count = 0;
		for (int m = first; m <= last; m++) {
			count += movers[m].indices.size() * 6;
		}
		if (scratchShortBuffer.capacity() < count) {
			scratchShortBuffer = BufferUtils.newShortBuffer(Math.max(count, scratchShortBuffer.capacity() * 2));
		}
		final ShortBuffer buffer = scratchShortBuffer;
		buffer.clear();
		for (int m = first; m <= last; m++) {
			final List<int[]> values = movers[m].indices;
			for (int i = 0, n = values.size(); i < n; i++) {
				final int[] face = values.get(i);
				for (int j = 0; j < face.length; j++) {
					buffer.put((short) face[j]);
				}
			}
		}
		buffer.flip();
		return buffer;
	}

	public static final class SplatMover {
		public int absHeightsOffset;
		/** What the buffers do not have yet. */
		private int stale;
		public int uvsOffset;
		public int iy1;
		public int ix1;
		public int iy0;
		public int ix0;
		public float[] locs;
		public float uvYScale;
		public float uvXScale;
		private int startOffset;
		private int start;
		private final List<float[]> vertices = new ArrayList<>();
		private final List<float[]> uvs = new ArrayList<>();
		private final List<float[]> absoluteHeights = new ArrayList<>();
		private final List<int[]> indices = new ArrayList<>();
		private int indicesStartOffset;
		private int index;
		private final SplatModel splatModel;
		private boolean hidden = false;
		private boolean heightIsAbsolute = false;
		private float absoluteHeightValue = 0.0f;
		/** Whether the vertices, and what is in the buffers, are still those of where it was, or of its height then. */
		private boolean placeWaits;
		private boolean heightWaits;
		/**
		 * While it waits, a box round what is still drawn of it and all places it was asked for at since: one test for
		 * both, that needs none of the vertices.
		 */
		private boolean boxed;
		/** Whether its place or height changed after the box was made. */
		private boolean moved;
		private boolean boxOnGround;
		private float boxX0;
		private float boxY0;
		private float boxX1;
		private float boxY1;
		private float boxLow;
		private float boxHigh;
		private float boxAbove;
		private int hidingPlane = -1;
		private float[] centerOffset;

		private SplatMover(final SplatModel splatModel) {
			this.splatModel = splatModel;
		}

		private void changed(final int what) {
			this.stale |= what;
			this.splatModel.stale = true;
		}

		private List<float[]> values(final int what) {
			return what == STALE_VERTICES ? this.vertices : what == STALE_UVS ? this.uvs : this.absoluteHeights;
		}

		private int offset(final int what) {
			switch (what) {
			case STALE_VERTICES:
				return this.startOffset;
			case STALE_UVS:
				return this.uvsOffset + ((this.startOffset / 3) * 2);
			case STALE_HEIGHTS:
				return this.absHeightsOffset + (this.startOffset / 3);
			default:
				return this.indicesStartOffset;
			}
		}

		/** Whether it lies right behind the other one in the buffer. */
		private boolean follows(final SplatMover other, final int what) {
			final int bytes = what == STALE_FACES ? other.indices.size() * 6 * 2
					: other.vertices.size() * floats(what) * 4;
			return offset(what) == (other.offset(what) + bytes);
		}

		private SplatMover reset(final int i, final int indicesStartOffset, final int index) {
			this.startOffset = i;
			this.indicesStartOffset = indicesStartOffset;
			this.start = i / 12;
			this.stale = 0;
			this.placeWaits = false;
			this.heightWaits = false;
			this.boxed = false;
			this.index = index;
			this.vertices.clear();
			this.uvs.clear();
			this.absoluteHeights.clear();
			this.indices.clear();
			return this;
		}

		public void move(final float deltaX, final float deltaY, final float[] centerOffset) {
			if (((deltaX == 0) && (deltaY == 0)) || this.splatModel.released) {
				// Units and items move their splats every frame; one standing still would upload the same data again.
				return;
			}
			this.locs[0] += deltaX;
			this.locs[2] += deltaX;
			this.locs[1] += deltaY;
			this.locs[3] += deltaY;
			// A rebuild that is waiting for the next draw takes the places from the locations; uploading to the
			// batches it is about to replace would do the work twice.
			if (!this.hidden && !this.splatModel.rebuildPending()) {
				this.placeWaits = true;
				this.moved = true;
				this.centerOffset = centerOffset;
				this.splatModel.waiting = true;
			}
		}

		/** Brings the vertices up to date if the mark, or what is still drawn of it where it was, may be in view. */
		private boolean waits(final MarkView view) {
			if (!this.placeWaits && !this.heightWaits) {
				return false;
			}
			if ((view != null) && !isIn(view)) {
				return true;
			}
			if (this.placeWaits) {
				updateAfterMove(this.centerOffset);
			}
			if (this.heightWaits) {
				updateAbsoluteHeightParams();
			}
			return false;
		}

		private boolean isIn(final MarkView view) {
			if (!this.boxed) {
				this.boxed = true;
				this.moved = true;
				final float[] first = this.vertices.get(0);
				final float[] last = this.vertices.get(this.vertices.size() - 1);
				this.boxX0 = first[0];
				this.boxY0 = first[1];
				this.boxX1 = last[0];
				this.boxY1 = last[1];
				this.boxLow = Float.POSITIVE_INFINITY;
				this.boxHigh = Float.NEGATIVE_INFINITY;
				this.boxOnGround = false;
				boxReaches(this.absoluteHeights.get(0)[0]);
			}
			if (this.moved) {
				this.moved = false;
				// the vertices lie on the corners of the ground around it
				this.boxX0 = Math.min(this.boxX0, this.locs[0] - 128);
				this.boxY0 = Math.min(this.boxY0, this.locs[1] - 128);
				this.boxX1 = Math.max(this.boxX1, this.locs[2] + 128);
				this.boxY1 = Math.max(this.boxY1, this.locs[3] + 128);
				boxReaches(this.heightIsAbsolute ? this.absoluteHeightValue : NO_ABS_HEIGHT);
			}
			final float low = this.boxOnGround ? Math.min(this.boxLow, view.getLowest()) : this.boxLow;
			final float high = this.boxOnGround ? Math.max(this.boxHigh, view.getHighest()) : this.boxHigh;
			this.hidingPlane = view.hidingPlane(this.boxX0, this.boxY0, this.boxX1, this.boxY1, low + this.boxAbove,
					high + this.boxAbove, this.hidingPlane);
			return this.hidingPlane < 0;
		}

		private void boxReaches(final float height) {
			this.boxAbove = this.locs[4];
			// as the shader tells them apart
			if (height < -256) {
				this.boxOnGround = true;
			}
			else {
				this.boxLow = Math.min(this.boxLow, height);
				this.boxHigh = Math.max(this.boxHigh, height);
			}
		}

		public void setLocation(final float x, final float y, final float[] centerOffset) {
			if (this.splatModel.released) {
				return;
			}
			final float width = this.locs[2] - this.locs[0];
			final float height = this.locs[3] - this.locs[1];
			this.locs[0] = x - (width / 2);
			this.locs[2] = x + (width / 2);
			this.locs[1] = y - (height / 2);
			this.locs[3] = y + (height / 2);
			if (!this.splatModel.rebuildPending()) {
				updateAfterMove(centerOffset);
			}
		}

		/** Lays it on another place, where it stays between the same other splats. */
		public void place(final float x, final float y, final float x2, final float y2, final float[] centerOffset) {
			this.locs[0] = x;
			this.locs[1] = y;
			this.locs[2] = x2;
			this.locs[3] = y2;
			if (this.splatModel.released || this.splatModel.rebuildPending()) {
				return;
			}
			final double column = Math.floor((x - centerOffset[0]) / 128.0);
			final double row = Math.floor((y - centerOffset[1]) / 128.0);
			final double columns = Math.ceil((x2 - centerOffset[0]) / 128.0) - column;
			final double rows = Math.ceil((y2 - centerOffset[1]) / 128.0) - row;
			if ((((columns + 1) * (rows + 1)) > this.vertices.size()) || ((columns * rows) > this.indices.size())
					|| !isCountable(column) || !isCountable(row)) {
				// One far too large or far away was left out, and far away the size of any is rounded.
				this.splatModel.pendingCenterOffset = centerOffset;
				return;
			}
			this.uvXScale = x2 - x;
			this.uvYScale = y2 - y;
			updateAfterMove(centerOffset);
		}

		private void updateAfterMove(final float[] centerOffset) {
			this.placeWaits = false;
			this.boxed = false;
			final float x0 = this.locs[0];
			final float y0 = this.locs[1];
			final float x1 = this.locs[2];
			final float y1 = this.locs[3];

			final float centerOffsetX = centerOffset[0];
			final float centerOffsetY = centerOffset[1];
			final int ix0 = (int) Math.floor((x0 - centerOffsetX) / 128.0);
			final int ix1 = (int) Math.ceil((x1 - centerOffsetX) / 128.0);
			final int iy0 = (int) Math.floor((y0 - centerOffsetY) / 128.0);
			final int iy1 = (int) Math.ceil((y1 - centerOffsetY) / 128.0);

			if ((ix0 != this.ix0) || (iy0 != this.iy0) || (ix1 != this.ix1) || (iy1 != this.iy1)) {
				// splat geometry has moved, difficult case
				final float newVerts = ((iy1 - iy0) + 1) * ((ix1 - ix0) + 1);
				if (newVerts <= this.uvs.size()) {
				}
				int vertexIndex = 0;
				float y = 0;
				float x = 0;
				for (int iy = iy0; iy <= iy1; ++iy) {
					y = (iy * 128.0f) + centerOffsetY;
					for (int ix = ix0; ix <= ix1; ++ix) {
						x = (ix * 128.0f) + centerOffsetX;
						final float[] vertexToUpdate = this.vertices.get(vertexIndex);
						vertexToUpdate[0] = x;
						vertexToUpdate[1] = y;
						// hiding cleared the height above the ground as well
						vertexToUpdate[2] = this.locs[4];
						final float[] uvItem = this.uvs.get(vertexIndex);
						uvItem[0] = (x - x0) / this.uvXScale;
						uvItem[1] = 1.0f - ((y - y0) / this.uvYScale);
						vertexIndex++;
					}
				}

				for (; vertexIndex < this.vertices.size(); vertexIndex++) {
					final float[] vertexToUpdate = this.vertices.get(vertexIndex);
					vertexToUpdate[0] = x;
					vertexToUpdate[1] = y;
					vertexToUpdate[2] = this.locs[4];
					final float[] uvItem = this.uvs.get(vertexIndex);
					uvItem[0] = (x - x0) / this.uvXScale;
					uvItem[1] = 1.0f - ((y - y0) / this.uvYScale);
				}

				final int step = (ix1 - ix0) + 1;
				int faceIndicesIndex = 0;
				for (int i = 0; i < (iy1 - iy0); ++i) {
					for (int j = 0; j < (ix1 - ix0); ++j) {
						final int i0 = this.start + (i * step) + j;
						final int[] indexArr = this.indices.get(faceIndicesIndex++);
						indexArr[0] = i0;
						indexArr[1] = i0 + 1;
						indexArr[2] = i0 + step;
						indexArr[3] = i0 + 1;
						indexArr[4] = i0 + step + 1;
						indexArr[5] = i0 + step;
					}
				}

				for (; faceIndicesIndex < this.indices.size(); faceIndicesIndex++) {
					final int i0 = this.start;
					final int[] indexArr = this.indices.get(faceIndicesIndex);
					for (int i = 0; i < indexArr.length; i++) {
						indexArr[i] = i0;
					}
				}
				changed(STALE_VERTICES | STALE_FACES);
				this.ix0 = ix0;
				this.iy0 = iy0;
				this.ix1 = ix1;
				this.iy1 = iy1;
			}
			else {
				// splat will use same geometry, easy case, just update the UVs

				int index = 0;
				for (int iy = iy0; iy <= iy1; ++iy) {
					final float y = (iy * 128.0f) + centerOffsetY;
					for (int ix = ix0; ix <= ix1; ++ix) {
						final float x = (ix * 128.0f) + centerOffsetX;
						final float[] uvItem = this.uvs.get(index++);
						uvItem[0] = (x - x0) / this.uvXScale;
						uvItem[1] = 1.0f - ((y - y0) / this.uvYScale);
					}
				}
			}
			changed(STALE_UVS);
		}

		public void destroy(final GL30 gl, final float[] centerOffset) {
			if (this.splatModel.released) {
				return;
			}
			// Many units dying in a frame (a wave cleared) took the splats down one rebuild each; the batches are
			// built once, at the next draw. The places of the others are not moved by this, only their numbers.
			final SplatModel model = this.splatModel;
			int at = this.index;
			if ((at >= model.locations.size()) || (model.locations.get(at) != this.locs)) {
				at = indexOfLocation(model.locations, this.locs);
			}
			if (at < 0) {
				return;
			}
			model.locations.remove(at);
			model.splatInstances.remove(at);
			model.pendingCenterOffset = centerOffset;
		}

		public void hide() {
			// does not remove the shadow, just makes it not show, so it would still be
			// using GPU resources
			if (this.splatModel.released || this.splatModel.rebuildPending()) {
				// The rebuild hides it once its batches are made.
				this.hidden = true;
				return;
			}
			for (final float[] vertex : this.vertices) {
				for (int i = 0; i < vertex.length; i++) {
					vertex[i] = 0.0f;
				}
			}
			for (final int[] indices : this.indices) {
				for (int i = 0; i < indices.length; i++) {
					indices[i] = 0;
				}
			}
			for (final float[] uv : this.uvs) {
				for (int i = 0; i < uv.length; i++) {
					uv[i] = 0;
				}
			}
			changed(STALE_VERTICES | STALE_UVS | STALE_FACES);
			this.placeWaits = false;
			this.boxed = false;
			this.hidden = true;
		}

		public void show(final float[] centerOffset) {
			// It tries to only update if it is located at a new position... but here we are
			// forcing it visible again by putting the position outside the map
			this.ix0 = this.ix1 = this.iy0 = this.iy1 = Integer.MIN_VALUE;
			this.hidden = false;
			if (!this.splatModel.released && !this.splatModel.rebuildPending()) {
				updateAfterMove(centerOffset);
			}
		}

		public void setHeightAbsolute(final boolean absolute, final float absoluteHeightValue) {
			final boolean changed = (absolute != this.heightIsAbsolute)
					|| (absolute && (absoluteHeightValue != this.absoluteHeightValue));
			this.absoluteHeightValue = absoluteHeightValue;
			if (changed) {
				this.heightIsAbsolute = absolute;
				if (!this.splatModel.released && !this.splatModel.rebuildPending()) {
					this.heightWaits = true;
					this.moved = true;
					this.splatModel.waiting = true;
				}
			}
		}

		private void updateAbsoluteHeightParams() {
			this.heightWaits = false;
			this.boxed = false;
			final float height = this.heightIsAbsolute ? this.absoluteHeightValue : NO_ABS_HEIGHT;
			for (final float[] absHeight : this.absoluteHeights) {
				absHeight[0] = height;
			}
			changed(STALE_HEIGHTS);
		}
	}

	private static int indexOfLocation(final List<float[]> locations, final float[] location) {
		for (int i = 0, n = locations.size(); i < n; i++) {
			if (locations.get(i) == location) {
				return i;
			}
		}
		return -1;
	}

	@Override
	public int compareTo(final SplatModel other) {
		if (this.locations.isEmpty()) {
			if (other.locations.isEmpty()) {
				return 0;
			}
			else {
				return 1;
			}
		}
		else {
			if (other.locations.isEmpty()) {
				return -1;
			}
			else {
				return Float.compare(this.locations.get(0)[4], other.locations.get(0)[4]);
			}
		}
	}
}
