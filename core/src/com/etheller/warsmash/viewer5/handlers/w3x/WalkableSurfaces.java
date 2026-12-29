package com.etheller.warsmash.viewer5.handlers.w3x;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.mdx.SetupGeosets;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWalkableState;
import com.hiveworkshop.rms.parsers.mdlx.AnimationMap;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGenericObject;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeosetAnimation;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxTimeline;

/**
 * The height of what is walked on, worked out for the game rather than for the picture: from the Classic models, posed
 * by the game's own time, so that every machine of a game reads the same whatever graphics it shows. A model is read
 * the first time a height on it is asked for.
 */
public final class WalkableSurfaces {
	private static final float TICK_MILLIS = WarsmashConstants.SIMULATION_STEP_TIME * 1000f;
	/** The side of a square of the grid the walkables are found by. */
	private static final float CELL = 512;
	/** The grid wraps after this many squares, more than the widest map is across; a power of two. */
	private static final int CELLS = 128;
	/** Past the far side of any map, so that a coordinate divides without rounding a negative one up. */
	private static final float OFFSET = CELL * CELLS * 4;
	/** A pose's triangles are found by this many squares each way over it. */
	private static final int PARTS = 8;

	private final DataSource data;
	private final Map<String, Surface> surfaces = new HashMap<>();
	/** Added and not yet in the grid: their models are read when a height is first asked for. */
	private final List<CDestructable> pending = new ArrayList<>();
	private final Map<CDestructable, Placed> placed = new IdentityHashMap<>();
	@SuppressWarnings("unchecked")
	private final List<Placed>[] grid = new List[CELLS * CELLS];

	public WalkableSurfaces(final DataSource data) {
		this.data = data;
	}

	/** The first of the .mdx paths that the Classic data have, as it is or as an .mdl; null if none. */
	public String findModel(final String... paths) {
		final DataSource classic = this.data.graphicsIndependent();
		for (final String path : paths) {
			if (classic.has(path)) {
				return path;
			}
			final String mdlPath = War3MapViewer.mdl(path);
			if (classic.has(mdlPath)) {
				return mdlPath;
			}
		}
		return null;
	}

	public void add(final CDestructable destructable) {
		destructable.setWalkableRemoval(this::remove);
		this.pending.add(destructable);
	}

	private void remove(final CDestructable destructable) {
		final Placed gone = this.placed.remove(destructable);
		if (gone == null) {
			this.pending.remove(destructable);
			return;
		}
		for (int cellY = gone.minCellY; cellY <= gone.maxCellY; cellY++) {
			for (int cellX = gone.minCellX; cellX <= gone.maxCellX; cellX++) {
				this.grid[index(cellX, cellY)].remove(gone);
			}
		}
	}

	/** After a saved game has been read, whose destructables are not those that were added. */
	public void restore(final List<CDestructable> destructables) {
		this.pending.clear();
		this.placed.clear();
		Arrays.fill(this.grid, null);
		for (final CDestructable destructable : destructables) {
			if ((destructable.getWalkableState() != null) && !destructable.isRemovedFromGame()) {
				add(destructable);
			}
		}
	}

	private static int cell(final float coordinate) {
		return (int) ((coordinate + OFFSET) * (1 / CELL));
	}

	private static int index(final int cellX, final int cellY) {
		return ((cellY & (CELLS - 1)) * CELLS) + (cellX & (CELLS - 1));
	}

	private void place() {
		for (int i = 0, n = this.pending.size(); i < n; i++) {
			final CDestructable destructable = this.pending.get(i);
			final CWalkableState state = destructable.getWalkableState();
			final Surface surface = surface(state.getModel());
			if (surface == null) {
				continue;
			}
			final Placed added = new Placed(destructable, surface);
			final float reach = surface.reach * Math.max(state.getScaleX(), state.getScaleY());
			added.reachSquared = reach * reach;
			added.cos = (float) StrictMath.cos(state.getFacing());
			added.sin = (float) StrictMath.sin(state.getFacing());
			added.minCellX = cell(destructable.getX() - reach);
			added.maxCellX = Math.min(cell(destructable.getX() + reach), added.minCellX + CELLS - 1);
			added.minCellY = cell(destructable.getY() - reach);
			added.maxCellY = Math.min(cell(destructable.getY() + reach), added.minCellY + CELLS - 1);
			for (int cellY = added.minCellY; cellY <= added.maxCellY; cellY++) {
				for (int cellX = added.minCellX; cellX <= added.maxCellX; cellX++) {
					final int index = index(cellX, cellY);
					if (this.grid[index] == null) {
						this.grid[index] = new ArrayList<>(2);
					}
					this.grid[index].add(added);
				}
			}
			this.placed.put(destructable, added);
		}
		this.pending.clear();
	}

	/** The top of the walkable destructables at the point, or negative infinity where there is none. */
	public float getHeight(final float x, final float y, final int tick) {
		if (!this.pending.isEmpty()) {
			place();
		}
		float height = Float.NEGATIVE_INFINITY;
		final List<Placed> near = this.grid[index(cell(x), cell(y))];
		if (near == null) {
			return height;
		}
		for (int i = 0, n = near.size(); i < n; i++) {
			final Placed walkable = near.get(i);
			final CDestructable destructable = walkable.destructable;
			final float dx = x - destructable.getX();
			final float dy = y - destructable.getY();
			if (((dx * dx) + (dy * dy)) > walkable.reachSquared) {
				continue;
			}
			final CWalkableState state = destructable.getWalkableState();
			final float localX = ((dx * walkable.cos) + (dy * walkable.sin)) / state.getScaleX();
			final float localY = ((dy * walkable.cos) - (dx * walkable.sin)) / state.getScaleY();
			final float top = walkable.surface.top(walkable, state, tick, localX, localY);
			if (top != Float.NEGATIVE_INFINITY) {
				height = Math.max(height, state.getZ() + (top * state.getScaleZ()));
			}
		}
		return height;
	}

	private Surface surface(final String path) {
		if (this.surfaces.containsKey(path)) {
			return this.surfaces.get(path);
		}
		Surface surface = null;
		try {
			final DataSource classic = this.data.graphicsIndependent();
			if (classic.has(path)) {
				surface = new Surface(new MdlxModel(classic.read(path)));
			}
		}
		catch (final IOException | RuntimeException exc) {
			Log.warn("No walkable surface from " + path, exc);
		}
		this.surfaces.put(path, surface);
		return surface;
	}

	/** One walkable destructable in the grid. */
	static final class Placed {
		private final CDestructable destructable;
		private final Surface surface;
		private float reachSquared;
		private float cos;
		private float sin;
		private int minCellX;
		private int maxCellX;
		private int minCellY;
		private int maxCellY;
		/** Its own pose while its model moves. */
		Pose moving;

		Placed(final CDestructable destructable, final Surface surface) {
			this.destructable = destructable;
			this.surface = surface;
		}
	}

	/** The corners of a model's geosets at one moment of one animation. */
	static final class Pose {
		private int sequence = -2;
		private long frame;
		private final float[][] corners;
		/** The rectangle the shown corners are in, and the size of its parts. */
		private float minX;
		private float minY;
		private float maxX;
		private float maxY;
		private float partWidth;
		private float partHeight;
		/** Where each part begins in the list of triangles; a triangle is its geoset and its first face corner. */
		private final int[] starts = new int[(PARTS * PARTS) + 1];
		private int[] triangles = new int[0];

		private Pose(final List<MdlxGeoset> geosets) {
			this.corners = new float[geosets.size()][];
			for (int g = 0; g < this.corners.length; g++) {
				this.corners[g] = new float[geosets.get(g).vertices.length];
			}
		}

		private static int part(final float from, final float size) {
			return Math.max(0, Math.min(PARTS - 1, (int) (from / size)));
		}
	}

	/** A model and the poses taken of it. */
	static final class Surface {
		private final MdlxModel model;
		private final List<Sequence> sequences = new ArrayList<>();
		private final Map<String, Integer> sequenceByName = new HashMap<>();
		final float reach;

		private final MdlxGenericObject[] nodes;
		private final MdlxTimeline<?>[] moves;
		private final MdlxTimeline<?>[] turns;
		private final MdlxTimeline<?>[] sizes;
		private final float[][] pivots;
		private final MdlxTimeline<?>[] alphas;
		private final float[][] alphaDefaults;
		/** The faces of each geoset without the triangles that name a corner it has not. */
		private final short[][] faces;
		/** Where each group of a geoset's bones begins in its list of them. */
		private final int[][] groupStarts;

		/** Whether nothing moves during each sequence, and the pose at its start and end, which then stay. */
		private final boolean[] still;
		private final Pose[] atStart;
		private final Pose[] atEnd;
		private Pose unanimated;
		/** The last pose taken of a moving model, shared by those in the same state. */
		private Pose latest;
		int posesTaken;

		/** Scratch: each node's transform, three rows of four, and which pose it was last worked out for. */
		private final float[] matrices;
		private final int[] worked;
		private int working;
		private final float[] noMove = { 0, 0, 0 };
		private final float[] noTurn = { 0, 0, 0, 1 };
		private final float[] noSize = { 1, 1, 1 };
		private final float[] move = new float[3];
		private final float[] turn = new float[4];
		private final float[] size = new float[3];
		private final float[] alpha = new float[1];
		private final float[] local = new float[12];
		private final boolean[] shown;
		private final int[] filled = new int[PARTS * PARTS];

		Surface(final MdlxModel model) {
			this.model = model;
			for (final MdlxSequence sequence : model.sequences) {
				this.sequences.add(new Sequence(sequence));
			}
			final List<MdlxGenericObject> all = new ArrayList<>();
			all.addAll(model.bones);
			all.addAll(model.helpers);
			all.addAll(model.attachments);
			all.addAll(model.lights);
			all.addAll(model.eventObjects);
			all.addAll(model.collisionShapes);
			all.addAll(model.particleEmitters);
			all.addAll(model.particleEmitters2);
			all.addAll(model.ribbonEmitters);
			int count = 0;
			for (final MdlxGenericObject object : all) {
				count = Math.max(count, object.objectId + 1);
			}
			this.nodes = new MdlxGenericObject[count];
			this.moves = new MdlxTimeline<?>[count];
			this.turns = new MdlxTimeline<?>[count];
			this.sizes = new MdlxTimeline<?>[count];
			this.pivots = new float[count][];
			this.matrices = new float[count * 12];
			this.worked = new int[count];
			for (final MdlxGenericObject object : all) {
				final int id = object.objectId;
				if (id < 0) {
					continue;
				}
				this.nodes[id] = object;
				this.moves[id] = timeline(object.timelines, AnimationMap.KGTR);
				this.turns[id] = timeline(object.timelines, AnimationMap.KGRT);
				this.sizes[id] = timeline(object.timelines, AnimationMap.KGSC);
				this.pivots[id] = id < model.pivotPoints.size() ? model.pivotPoints.get(id) : this.noMove;
			}
			final int geosets = model.geosets.size();
			this.shown = new boolean[geosets];
			this.alphas = new MdlxTimeline<?>[geosets];
			this.alphaDefaults = new float[geosets][];
			this.faces = new short[geosets][];
			this.groupStarts = new int[geosets][];
			for (int g = 0; g < geosets; g++) {
				this.alphaDefaults[g] = new float[] { 1 };
				for (final MdlxGeosetAnimation animation : model.geosetAnimations) {
					if (animation.geosetId == g) {
						this.alphas[g] = timeline(animation.timelines, AnimationMap.KGAO);
						this.alphaDefaults[g][0] = animation.alpha;
						break;
					}
				}
				final MdlxGeoset geoset = model.geosets.get(g);
				this.faces[g] = drawableFaces(geoset);
				if (geoset.skin == null) {
					// A text model may leave out its groups; it has no surface then, as it has no picture.
					Objects.requireNonNull(geoset.vertexGroups);
					this.groupStarts[g] = SetupGeosets.matrixGroupStarts(geoset);
				}
			}
			final int sequenceCount = model.sequences.size();
			this.still = new boolean[sequenceCount];
			this.atStart = new Pose[sequenceCount];
			this.atEnd = new Pose[sequenceCount];
			for (int i = 0; i < sequenceCount; i++) {
				this.still[i] = isStill(i);
			}
			// Compared, not passed to Math.max: a radius that is no number, as some exporters write, does not count.
			float radius = model.extent.boundsRadius > 0 ? model.extent.boundsRadius : 0;
			for (final MdlxGeoset geoset : model.geosets) {
				for (int i = 0; (i + 2) < geoset.vertices.length; i += 3) {
					final float distance = (float) StrictMath.hypot(geoset.vertices[i], geoset.vertices[i + 1]);
					radius = distance > radius ? distance : radius;
				}
			}
			for (final MdlxSequence sequence : model.sequences) {
				final float bounds = sequence.getExtent().getBoundsRadius();
				radius = bounds > radius ? bounds : radius;
			}
			this.reach = radius * 1.5f;
		}

		private static short[] drawableFaces(final MdlxGeoset geoset) {
			final short[] faces = geoset.faces;
			final int vertices = geoset.vertices.length / 3;
			final short[] drawable = new short[faces.length];
			int count = 0;
			for (int f = 0; (f + 2) < faces.length; f += 3) {
				if (((faces[f] & 0xFFFF) < vertices) && ((faces[f + 1] & 0xFFFF) < vertices)
						&& ((faces[f + 2] & 0xFFFF) < vertices)) {
					System.arraycopy(faces, f, drawable, count, 3);
					count += 3;
				}
			}
			return count == faces.length ? faces : Arrays.copyOf(drawable, count);
		}

		/** A track naming a global sequence the model does not have plays on the normal sequences, as in the picture. */
		private boolean isGlobal(final MdlxTimeline<?> timeline) {
			return (timeline.globalSequenceId >= 0)
					&& (timeline.globalSequenceId < this.model.globalSequences.size());
		}

		private boolean isStill(final int sequence) {
			for (int i = 0; i < this.nodes.length; i++) {
				if (changes(this.moves[i], sequence) || changes(this.turns[i], sequence)
						|| changes(this.sizes[i], sequence)) {
					return false;
				}
			}
			for (final MdlxTimeline<?> timeline : this.alphas) {
				if (changes(timeline, sequence)) {
					return false;
				}
			}
			return true;
		}

		private boolean changes(final MdlxTimeline<?> timeline, final int sequence) {
			if (timeline == null) {
				return false;
			}
			final boolean global = isGlobal(timeline);
			final long[] interval = this.model.sequences.get(sequence).interval;
			float[] first = null;
			for (int i = 0; i < timeline.frames.length; i++) {
				if (!global && ((timeline.frames[i] < interval[0]) || (timeline.frames[i] > interval[1]))) {
					continue;
				}
				if (first == null) {
					first = (float[]) timeline.values[i];
				}
				else if (!Arrays.equals(first, (float[]) timeline.values[i])) {
					return true;
				}
			}
			return false;
		}

		private int sequence(final String animation) {
			final Integer known = this.sequenceByName.get(animation);
			if (known != null) {
				return known;
			}
			final int chosen = chooseSequence(animation);
			this.sequenceByName.put(animation, chosen);
			return chosen;
		}

		private int chooseSequence(final String animation) {
			PrimaryTag primary = null;
			final EnumSet<SecondaryTag> secondary = EnumSet.noneOf(SecondaryTag.class);
			// As the picture reads a script's animation name: known words up to the first unknown one.
			words: for (final String word : animation.split("\\s+")) {
				final String name = word.toUpperCase(Locale.ROOT);
				for (final PrimaryTag tag : PrimaryTag.values()) {
					if (name.equals(tag.name())) {
						primary = tag;
						continue words;
					}
				}
				for (final SecondaryTag tag : SecondaryTag.VALUES) {
					if (name.equals(tag.name())) {
						secondary.add(tag);
						continue words;
					}
				}
				break;
			}
			final IndexedSequence chosen = SequenceUtils.selectSequence(primary, secondary,
					this.sequences, false, () -> 0);
			return chosen == null ? -1 : chosen.index;
		}

		float top(final Placed walkable, final CWalkableState state, final int tick, final float x, final float y) {
			return topOf(pose(walkable, state, tick), x, y);
		}

		private Pose pose(final Placed walkable, final CWalkableState state, final int tick) {
			int sequence = sequence(state.getAnimation());
			if (sequence < 0) {
				if (this.unanimated == null) {
					this.unanimated = take(new Pose(this.model.geosets), -1, 0);
				}
				return this.unanimated;
			}
			float millis = state.ticksPlayed(tick) * TICK_MILLIS;
			long[] interval = this.model.sequences.get(sequence).interval;
			long length = interval[1] - interval[0];
			final long end = state.getQueued() == null ? 0 : endAfter(sequence, length, state.getQueuedAt() * TICK_MILLIS);
			if ((state.getQueued() != null) && (millis >= end)) {
				final int next = sequence(state.getQueued());
				if (next >= 0) {
					millis -= end;
					sequence = next;
					interval = this.model.sequences.get(sequence).interval;
					length = interval[1] - interval[0];
				}
			}
			final boolean loops = loops(sequence);
			long played = loops && (length > 0) ? (long) millis % length : Math.min((long) millis, length);
			played = this.still[sequence] ? 0 : Math.max(0, played);
			if (this.still[sequence] || (played == 0)) {
				if (this.atStart[sequence] == null) {
					this.atStart[sequence] = take(new Pose(this.model.geosets), sequence, interval[0]);
				}
				return this.atStart[sequence];
			}
			if (!loops && (played >= length)) {
				if (this.atEnd[sequence] == null) {
					this.atEnd[sequence] = take(new Pose(this.model.geosets), sequence, interval[1]);
				}
				return this.atEnd[sequence];
			}
			final long frame = interval[0] + played;
			if ((this.latest != null) && (this.latest.sequence == sequence) && (this.latest.frame == frame)) {
				return this.latest;
			}
			if (walkable.moving == null) {
				walkable.moving = new Pose(this.model.geosets);
			}
			if ((walkable.moving.sequence != sequence) || (walkable.moving.frame != frame)) {
				take(walkable.moving, sequence, frame);
			}
			this.latest = walkable.moving;
			return this.latest;
		}

		private boolean loops(final int sequence) {
			return (this.model.sequences.get(sequence).flags & 1) == 0;
		}

		/** When the animation ends for one queued while it played: a round of one that repeats, or its only end. */
		private long endAfter(final int sequence, final long length, final float queuedAt) {
			final long asked = (long) Math.ceil(queuedAt);
			if (asked <= length) {
				return length;
			}
			return loops(sequence) && (length > 0) ? (((asked + length) - 1) / length) * length : asked;
		}

		private float topOf(final Pose pose, final float x, final float y) {
			float top = Float.NEGATIVE_INFINITY;
			// asked this way round, a point in a model without width, which is no number, is outside as well
			if (!((x >= pose.minX) && (y >= pose.minY) && (x <= pose.maxX) && (y <= pose.maxY))) {
				return top;
			}
			final int part = (Pose.part(y - pose.minY, pose.partHeight) * PARTS)
					+ Pose.part(x - pose.minX, pose.partWidth);
			for (int i = pose.starts[part], end = pose.starts[part + 1]; i < end; i++) {
				final int geoset = pose.triangles[i] >>> 20;
				final int f = pose.triangles[i] & 0xFFFFF;
				final short[] faces = this.faces[geoset];
				top = Math.max(top, heightOn(pose.corners[geoset], (faces[f] & 0xFFFF) * 3,
						(faces[f + 1] & 0xFFFF) * 3, (faces[f + 2] & 0xFFFF) * 3, x, y));
			}
			return top;
		}

		/** The height of the triangle above or below the point, negative infinity when the point is beside it. */
		private static float heightOn(final float[] v, final int a, final int b, final int c, final float x,
				final float y) {
			final float area = ((v[b + 1] - v[c + 1]) * (v[a] - v[c])) + ((v[c] - v[b]) * (v[a + 1] - v[c + 1]));
			if (Math.abs(area) < 0.0001f) {
				return Float.NEGATIVE_INFINITY;
			}
			final float wa = (((v[b + 1] - v[c + 1]) * (x - v[c])) + ((v[c] - v[b]) * (y - v[c + 1]))) / area;
			final float wb = (((v[c + 1] - v[a + 1]) * (x - v[c])) + ((v[a] - v[c]) * (y - v[c + 1]))) / area;
			final float wc = 1 - wa - wb;
			if ((wa < -0.0001f) || (wb < -0.0001f) || (wc < -0.0001f)) {
				return Float.NEGATIVE_INFINITY;
			}
			return (wa * v[a + 2]) + (wb * v[b + 2]) + (wc * v[c + 2]);
		}

		/** Takes the corners of each shown geoset at the frame. */
		private Pose take(final Pose pose, final int sequence, final long frame) {
			this.posesTaken++;
			this.working++;
			pose.sequence = sequence;
			pose.frame = frame;
			pose.minX = Float.POSITIVE_INFINITY;
			pose.minY = Float.POSITIVE_INFINITY;
			pose.maxX = Float.NEGATIVE_INFINITY;
			pose.maxY = Float.NEGATIVE_INFINITY;
			for (int g = 0; g < this.shown.length; g++) {
				final MdlxGeoset geoset = this.model.geosets.get(g);
				this.shown[g] = (geoset.lod <= 0) && (value(this.alphas[g], sequence, frame, this.alphaDefaults[g],
						this.alpha)[0] > 0);
				if (this.shown[g]) {
					final float[] vertices = pose.corners[g];
					corners(g, geoset, sequence, frame, vertices);
					for (int i = 0; (i + 2) < vertices.length; i += 3) {
						pose.minX = Math.min(pose.minX, vertices[i]);
						pose.minY = Math.min(pose.minY, vertices[i + 1]);
						pose.maxX = Math.max(pose.maxX, vertices[i]);
						pose.maxY = Math.max(pose.maxY, vertices[i + 1]);
					}
				}
			}
			sort(pose);
			return pose;
		}

		/** Lists each shown triangle in the parts its rectangle touches: counted first, then written. */
		private void sort(final Pose pose) {
			// a little room for a point on an edge
			pose.minX -= 0.1f;
			pose.minY -= 0.1f;
			pose.maxX += 0.1f;
			pose.maxY += 0.1f;
			pose.partWidth = (pose.maxX - pose.minX) / PARTS;
			pose.partHeight = (pose.maxY - pose.minY) / PARTS;
			Arrays.fill(pose.starts, 0);
			list(pose, false);
			for (int i = 1; i < pose.starts.length; i++) {
				pose.starts[i] += pose.starts[i - 1];
			}
			final int count = pose.starts[PARTS * PARTS];
			if (pose.triangles.length < count) {
				pose.triangles = new int[count + (count / 4)];
			}
			System.arraycopy(pose.starts, 0, this.filled, 0, this.filled.length);
			list(pose, true);
		}

		private void list(final Pose pose, final boolean write) {
			for (int g = 0; g < this.shown.length; g++) {
				if (!this.shown[g]) {
					continue;
				}
				final float[] v = pose.corners[g];
				final short[] faces = this.faces[g];
				for (int f = 0; (f + 2) < faces.length; f += 3) {
					final int a = (faces[f] & 0xFFFF) * 3;
					final int b = (faces[f + 1] & 0xFFFF) * 3;
					final int c = (faces[f + 2] & 0xFFFF) * 3;
					final int left = Pose.part(Math.min(v[a], Math.min(v[b], v[c])) - 0.1f - pose.minX,
							pose.partWidth);
					final int right = Pose.part((Math.max(v[a], Math.max(v[b], v[c])) + 0.1f) - pose.minX,
							pose.partWidth);
					final int low = Pose.part(Math.min(v[a + 1], Math.min(v[b + 1], v[c + 1])) - 0.1f - pose.minY,
							pose.partHeight);
					final int high = Pose.part((Math.max(v[a + 1], Math.max(v[b + 1], v[c + 1])) + 0.1f) - pose.minY,
							pose.partHeight);
					for (int row = low; row <= high; row++) {
						for (int column = left; column <= right; column++) {
							final int part = (row * PARTS) + column;
							if (write) {
								pose.triangles[this.filled[part]++] = (g << 20) | f;
							}
							else {
								pose.starts[part + 1]++;
							}
						}
					}
				}
			}
		}

		private void corners(final int g, final MdlxGeoset geoset, final int sequence, final long frame,
				final float[] result) {
			final int[] starts = this.groupStarts[g];
			Arrays.fill(result, 0);
			for (int vertex = 0, count = result.length / 3; vertex < count; vertex++) {
				float weightSum = 0;
				if (geoset.skin != null) {
					for (int j = 0; j < 4; j++) {
						final int at = (vertex * 8) + 4 + j;
						final float weight = at < geoset.skin.length ? geoset.skin[at] & 0xFF : 0;
						if (weight > 0) {
							add(result, geoset.vertices, vertex,
									matrix(geoset.skin[(vertex * 8) + j] & 0xFFFF, sequence, frame), weight);
							weightSum += weight;
						}
					}
				}
				else {
					final int group = vertex < geoset.vertexGroups.length ? geoset.vertexGroups[vertex] & 0xFF : 0;
					if (group < geoset.matrixGroups.length) {
						for (int i = starts[group]; i < starts[group + 1]; i++) {
							add(result, geoset.vertices, vertex,
									matrix((int) geoset.matrixIndices[i], sequence, frame), 1);
							weightSum++;
						}
					}
				}
				for (int axis = 0; axis < 3; axis++) {
					result[(vertex * 3) + axis] = weightSum > 0 ? result[(vertex * 3) + axis] / weightSum
							: geoset.vertices[(vertex * 3) + axis];
				}
			}
		}

		/** @param at where in the scratch the node's transform begins, negative for a node the model has not */
		private void add(final float[] result, final float[] vertices, final int vertex, final int at,
				final float weight) {
			final float x = vertices[vertex * 3];
			final float y = vertices[(vertex * 3) + 1];
			final float z = vertices[(vertex * 3) + 2];
			if (at < 0) {
				result[vertex * 3] += weight * x;
				result[(vertex * 3) + 1] += weight * y;
				result[(vertex * 3) + 2] += weight * z;
				return;
			}
			final float[] m = this.matrices;
			for (int row = 0; row < 3; row++) {
				final int r = at + (row * 4);
				result[(vertex * 3) + row] += weight * ((m[r] * x) + (m[r + 1] * y) + (m[r + 2] * z) + m[r + 3]);
			}
		}

		/** Works out the node's transform from the modelled place to the posed one. */
		private int matrix(final int id, final int sequence, final long frame) {
			if ((id < 0) || (id >= this.nodes.length) || (this.nodes[id] == null)) {
				return -1;
			}
			final int at = id * 12;
			if (this.worked[id] == this.working) {
				return at;
			}
			this.worked[id] = this.working;
			// the parent first: it uses the same scratch
			final int parent = matrix(this.nodes[id].parentId, sequence, frame);
			final float[] move = value(this.moves[id], sequence, frame, this.noMove, this.move);
			final float[] turn = value(this.turns[id], sequence, frame, this.noTurn, this.turn);
			final float[] size = value(this.sizes[id], sequence, frame, this.noSize, this.size);
			final float length = (float) StrictMath.sqrt(
					(turn[0] * turn[0]) + (turn[1] * turn[1]) + (turn[2] * turn[2]) + (turn[3] * turn[3]));
			// a turn of four zeros, which some exporters write, turns nothing
			final float by = length > 0 ? length : 1;
			final float x = turn[0] / by;
			final float y = turn[1] / by;
			final float z = turn[2] / by;
			final float w = turn[3] / by;
			final float[] local = this.local;
			local[0] = (1 - (2 * ((y * y) + (z * z)))) * size[0];
			local[1] = 2 * ((x * y) - (z * w)) * size[1];
			local[2] = 2 * ((x * z) + (y * w)) * size[2];
			local[4] = 2 * ((x * y) + (z * w)) * size[0];
			local[5] = (1 - (2 * ((x * x) + (z * z)))) * size[1];
			local[6] = 2 * ((y * z) - (x * w)) * size[2];
			local[8] = 2 * ((x * z) - (y * w)) * size[0];
			local[9] = 2 * ((y * z) + (x * w)) * size[1];
			local[10] = (1 - (2 * ((x * x) + (y * y)))) * size[2];
			final float[] pivot = this.pivots[id];
			for (int row = 0; row < 3; row++) {
				local[(row * 4) + 3] = pivot[row] + move[row] - (local[row * 4] * pivot[0])
						- (local[(row * 4) + 1] * pivot[1]) - (local[(row * 4) + 2] * pivot[2]);
			}
			final float[] m = this.matrices;
			if (parent < 0) {
				System.arraycopy(local, 0, m, at, 12);
				return at;
			}
			for (int row = 0; row < 3; row++) {
				final int p = parent + (row * 4);
				for (int column = 0; column < 4; column++) {
					m[at + (row * 4) + column] = (m[p] * local[column]) + (m[p + 1] * local[4 + column])
							+ (m[p + 2] * local[8 + column]) + (column == 3 ? m[p + 3] : 0);
				}
			}
			return at;
		}

		private static MdlxTimeline<?> timeline(final List<MdlxTimeline<?>> timelines, final AnimationMap tag) {
			for (final MdlxTimeline<?> timeline : timelines) {
				if (timeline.name.equals(tag.getWar3id())) {
					return timeline;
				}
			}
			return null;
		}

		/** The value at the frame from the keys inside the sequence; the fallback where it has none. */
		private float[] value(final MdlxTimeline<?> timeline, final int sequence, final long frame,
				final float[] fallback, final float[] result) {
			if ((timeline == null) || (sequence < 0)) {
				return fallback;
			}
			long start;
			long end;
			long at = frame;
			if (isGlobal(timeline)) {
				start = 0;
				end = this.model.globalSequences.get(timeline.globalSequenceId).longValue();
				at = end > 0 ? frame % end : 0;
			}
			else {
				start = this.model.sequences.get(sequence).interval[0];
				end = this.model.sequences.get(sequence).interval[1];
			}
			int before = -1;
			int after = -1;
			for (int i = 0; i < timeline.frames.length; i++) {
				final long key = timeline.frames[i];
				if ((key < start) || (key > end)) {
					continue;
				}
				if (key <= at) {
					before = i;
				}
				else {
					after = i;
					break;
				}
			}
			if ((before < 0) && (after < 0)) {
				return fallback;
			}
			if (before < 0) {
				return (float[]) timeline.values[after];
			}
			final float[] from = (float[]) timeline.values[before];
			if ((after < 0) || (timeline.interpolationType == InterpolationType.DONT_INTERP)) {
				return from;
			}
			final float[] to = (float[]) timeline.values[after];
			final float t = (at - timeline.frames[before]) / (float) (timeline.frames[after] - timeline.frames[before]);
			// A turn goes the shorter way round; the curve types of turns are taken as straight.
			float side = 1;
			if (from.length == 4) {
				side = ((from[0] * to[0]) + (from[1] * to[1]) + (from[2] * to[2]) + (from[3] * to[3])) < 0 ? -1 : 1;
			}
			for (int i = 0; i < result.length; i++) {
				if ((from.length != 4) && (timeline.interpolationType == InterpolationType.BEZIER)) {
					final float s = 1 - t;
					result[i] = (s * s * s * from[i]) + (3 * s * s * t * ((float[]) timeline.outTans[before])[i])
							+ (3 * s * t * t * ((float[]) timeline.inTans[after])[i]) + (t * t * t * to[i]);
				}
				else if ((from.length != 4) && (timeline.interpolationType == InterpolationType.HERMITE)) {
					final float t2 = t * t;
					final float t3 = t2 * t;
					result[i] = (((2 * t3) - (3 * t2) + 1) * from[i])
							+ ((t3 - (2 * t2) + t) * ((float[]) timeline.outTans[before])[i])
							+ ((t3 - t2) * ((float[]) timeline.inTans[after])[i]) + (((-2 * t3) + (3 * t2)) * to[i]);
				}
				else {
					result[i] = from[i] + (((to[i] * side) - from[i]) * t);
				}
			}
			return result;
		}
	}
}
