package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import java.util.Arrays;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;

/**
 * A coarse picture of the ground a unit size walks on, for searching in two steps. The grid points are cut into
 * clusters of 8 by 8; inside a cluster the points that walk to each other are one region, and a link is what a unit can
 * step from one region into a region of the next cluster. A search over the regions, led by the straight distance
 * between their centers, finds the chain of clusters a path between two points goes through; the fine search then
 * keeps to those clusters and the ones round them, which is a small part of what a search round a wall looks at.
 *
 * Clusters are made when a question first reaches them and kept until the ground under them changes. What is found is a
 * function of the terrain alone, in an order that does not depend on when things were made, so a loaded game or
 * another machine finds the same chain.
 */
final class RegionGraph extends CPathfindingProcessor.PointGrid {
	private static final int SHIFT = 3;
	private static final int SIZE = 1 << SHIFT;
	private static final int MAX_REGIONS = 32;
	/** The offset of the cluster a step arrives in, one of nine slots (the middle one is never used). */
	private static final int OFFSETS = 9;
	private static final int PAIRS = MAX_REGIONS * OFFSETS * MAX_REGIONS;
	private static final double STRAIGHT = 32.0;
	private static final double DIAGONAL_EXTRA = Math.sqrt(2) - 1;
	private static final int STRAIGHT_BIT = 1 << 12;
	private static final int MAX_CHANGES = 32;
	/** What a search over the regions may settle before it gives up: the fine search then looks at the whole map. */
	static final int MAX_POPS = 2500;
	private static final int[] STEP_X = { -1, 0, 1, 1, 1, 0, -1, -1 };
	private static final int[] STEP_Y = { 1, 1, 1, 0, -1, -1, -1, 0 };

	private final int clustersX;
	private final int clustersY;
	/** The region (1 to 32, in the order its first point is met) of each point in its cluster, 0 for a closed point. */
	private final byte[] labels;
	/** The first region number of each cluster, -1 until its points are labelled. */
	private final int[] regionBase;
	private final byte[] regionCounts;
	private final boolean[] linked;
	private int version;
	private int generation;
	int lastUse;
	private final int[] changes = new int[MAX_CHANGES * 4];

	private int[] regionCluster = new int[512];
	private int[] regionLinkStart = new int[512];
	private int[] regionLinkCount = new int[512];
	private float[] regionCenterX = new float[512];
	private float[] regionCenterY = new float[512];
	private int regionsUsed;

	private int[] linkTo = new int[2048];
	private int[] linkRect = new int[2048];
	private int linksUsed;

	private int[] regionStamp = new int[512];
	private double[] regionCost = new double[512];
	private int[] regionParent = new int[512];
	private int[] regionPos = new int[512];
	private int queryId;
	private final int[] goalRegions = new int[9];
	private int goalRegionCount;
	private final int[] startRegions = new int[4];
	private int startRegionCount;
	private double startAtX;
	private double startAtY;
	private int[] heap = new int[256];
	private int heapSize;
	private int fieldGeneration = -1;
	private int generated;
	private int pops;
	/** Why the last search found no chain: 1 goal closed, 2 start closed, 3 one region, 4 too many regions, 5 no way. */
	int outcome;
	private double goalX;
	private double goalY;

	/** The regions the last search met, as many as it generated. */
	private int[] met = new int[512];
	/**
	 * With gates near the way, several chains as one: to the goal on foot and through each gate. Each region knows the
	 * best of them, as the point to walk to next and what is left from there; none left is a region of the goal.
	 */
	private boolean joined;
	/** A leg longer than that is not looked for. */
	private double longest;
	private int joinedId;
	private int[] joinedStamp;
	private double[] joinedCost;
	private float[] joinedNextX;
	private float[] joinedNextY;
	private double[] joinedRest;
	private int[] legGoalX;
	private int[] legGoalY;
	private int[] legStartX;
	private int[] legStartY;

	private final int[] gatherStamp = new int[PAIRS];
	private final int[] gatherRect = new int[PAIRS];
	private final int[] gatherKeys = new int[PAIRS];
	private int gatherRound;
	private final int[] floodStack = new int[SIZE * SIZE];
	private final byte[] localLabels = new byte[SIZE * SIZE];

	RegionGraph(final PathingGrid grid, final MovementType movementType, final float collisionSize,
			final boolean corners) {
		super(grid, movementType, collisionSize, corners);
		this.clustersX = (this.width + SIZE - 1) >> SHIFT;
		this.clustersY = (this.height + SIZE - 1) >> SHIFT;
		final int clusters = this.clustersX * this.clustersY;
		this.labels = new byte[this.width * this.height];
		this.regionBase = new int[clusters];
		Arrays.fill(this.regionBase, -1);
		this.regionCounts = new byte[clusters];
		this.linked = new boolean[clusters];
		this.version = grid.getOverlayVersion();
	}

	long bytes() {
		return ((long) this.width * this.height) + ((long) this.clustersX * this.clustersY * 10);
	}

	/** Forgets the clusters whose points, or the points beside them, changed since the version this was last asked at. */
	void validate(final PathingGrid grid) {
		final int current = grid.getOverlayVersion();
		if (this.version == current) {
			return;
		}
		final int count = grid.collectOverlayChanges(this.version, this.changes);
		this.version = current;
		this.generation++;
		if (count < 0) {
			reset();
			return;
		}
		for (int i = 0; i < count; i++) {
			final int minCellX = this.changes[i * 4];
			final int minCellY = this.changes[(i * 4) + 1];
			final int maxCellX = this.changes[(i * 4) + 2];
			final int maxCellY = this.changes[(i * 4) + 3];
			final int firstX = firstPoint(this.firstColumns, minCellX, maxCellX);
			final int firstY = firstPoint(this.firstRows, minCellY, maxCellY);
			if ((firstX < 0) || (firstY < 0)) {
				continue;
			}
			final int lastX = lastPoint(this.firstColumns, minCellX, maxCellX);
			final int lastY = lastPoint(this.firstRows, minCellY, maxCellY);
			final int minClusterX = firstX >> SHIFT;
			final int maxClusterX = lastX >> SHIFT;
			final int minClusterY = firstY >> SHIFT;
			final int maxClusterY = lastY >> SHIFT;
			for (int cy = minClusterY; cy <= maxClusterY; cy++) {
				for (int cx = minClusterX; cx <= maxClusterX; cx++) {
					this.regionBase[(cy * this.clustersX) + cx] = -1;
				}
			}
			for (int cy = Math.max(minClusterY - 1, 0); cy <= Math.min(maxClusterY + 1, this.clustersY - 1); cy++) {
				for (int cx = Math.max(minClusterX - 1, 0); cx <= Math.min(maxClusterX + 1, this.clustersX - 1); cx++) {
					this.linked[(cy * this.clustersX) + cx] = false;
				}
			}
		}
	}

	private int firstPoint(final int[] firsts, final int minCell, final int maxCell) {
		for (int i = 0; i < firsts.length; i++) {
			if (((firsts[i] + this.footprintCells) > minCell) && (firsts[i] <= maxCell)) {
				return i;
			}
		}
		return -1;
	}

	private int lastPoint(final int[] firsts, final int minCell, final int maxCell) {
		for (int i = firsts.length - 1; i >= 0; i--) {
			if (((firsts[i] + this.footprintCells) > minCell) && (firsts[i] <= maxCell)) {
				return i;
			}
		}
		return -1;
	}

	private void reset() {
		Arrays.fill(this.regionBase, -1);
		Arrays.fill(this.linked, false);
		this.regionsUsed = 0;
		this.linksUsed = 0;
	}

	/** Changes whenever clusters were forgotten: a field found before is no longer a bound over this ground. */
	int generation() {
		return this.generation;
	}

	boolean fieldCurrent() {
		return this.fieldGeneration == this.generation;
	}

	private int clusterOf(final int x, final int y) {
		return ((y >> SHIFT) * this.clustersX) + (x >> SHIFT);
	}

	private int growRegions() {
		if (this.regionsUsed + MAX_REGIONS > this.regionCluster.length) {
			final int length = this.regionCluster.length * 2;
			this.regionCluster = Arrays.copyOf(this.regionCluster, length);
			this.regionLinkStart = Arrays.copyOf(this.regionLinkStart, length);
			this.regionLinkCount = Arrays.copyOf(this.regionLinkCount, length);
			this.regionCenterX = Arrays.copyOf(this.regionCenterX, length);
			this.regionCenterY = Arrays.copyOf(this.regionCenterY, length);
			this.regionStamp = Arrays.copyOf(this.regionStamp, length);
			this.regionCost = Arrays.copyOf(this.regionCost, length);
			this.regionParent = Arrays.copyOf(this.regionParent, length);
			this.regionPos = Arrays.copyOf(this.regionPos, length);
			this.met = Arrays.copyOf(this.met, length);
			if (this.joinedStamp != null) {
				this.joinedStamp = Arrays.copyOf(this.joinedStamp, length);
				this.joinedCost = Arrays.copyOf(this.joinedCost, length);
				this.joinedNextX = Arrays.copyOf(this.joinedNextX, length);
				this.joinedNextY = Arrays.copyOf(this.joinedNextY, length);
				this.joinedRest = Arrays.copyOf(this.joinedRest, length);
			}
		}
		return this.regionsUsed;
	}

	private void growLinks(final int needed) {
		if (this.linksUsed + needed > this.linkTo.length) {
			int length = this.linkTo.length;
			while ((this.linksUsed + needed) > length) {
				length *= 2;
			}
			this.linkTo = Arrays.copyOf(this.linkTo, length);
			this.linkRect = Arrays.copyOf(this.linkRect, length);
		}
	}

	/** Gives the points of a cluster their regions. */
	private void label(final PathingGrid grid, final int cluster) {
		if (this.regionBase[cluster] >= 0) {
			return;
		}
		final int originX = (cluster % this.clustersX) << SHIFT;
		final int originY = (cluster / this.clustersX) << SHIFT;
		final int spanX = Math.min(SIZE, this.width - originX);
		final int spanY = Math.min(SIZE, this.height - originY);
		long open = 0;
		for (int ly = 0; ly < spanY; ly++) {
			for (int lx = 0; lx < spanX; lx++) {
				if (samplesPathable(grid, originX + lx, originY + ly)) {
					open |= 1L << ((ly << SHIFT) + lx);
				}
			}
		}
		final byte[] local = this.localLabels;
		Arrays.fill(local, (byte) 0);
		int found = 0;
		for (int ly = 0; ly < spanY; ly++) {
			for (int lx = 0; lx < spanX; lx++) {
				final int at = (ly << SHIFT) + lx;
				if (((open >>> at) & 1) == 0 || local[at] != 0) {
					continue;
				}
				final byte id = (byte) ++found;
				int top = 0;
				this.floodStack[top++] = at;
				local[at] = id;
				while (top > 0) {
					final int index = this.floodStack[--top];
					final int px = index & (SIZE - 1);
					final int py = index >> SHIFT;
					for (int d = 0; d < 8; d++) {
						final int qx = px + STEP_X[d];
						final int qy = py + STEP_Y[d];
						if ((qx < 0) || (qy < 0) || (qx >= spanX) || (qy >= spanY)) {
							continue;
						}
						final int next = (qy << SHIFT) + qx;
						if ((local[next] != 0) || (((open >>> next) & 1) == 0)) {
							continue;
						}
						if (((STEP_X[d] != 0) && (STEP_Y[d] != 0)) && ((((open >>> ((qy << SHIFT) + px)) & 1) == 0)
								|| (((open >>> ((py << SHIFT) + qx)) & 1) == 0))) {
							continue;
						}
						local[next] = id;
						this.floodStack[top++] = next;
					}
				}
			}
		}
		for (int ly = 0; ly < spanY; ly++) {
			for (int lx = 0; lx < spanX; lx++) {
				this.labels[((originY + ly) * this.width) + originX + lx] = local[(ly << SHIFT) + lx];
			}
		}
		final int base = growRegions();
		this.regionsUsed += found;
		this.regionBase[cluster] = base;
		this.regionCounts[cluster] = (byte) found;
		this.linked[cluster] = false;
		final int[] sumX = new int[found + 1];
		final int[] sumY = new int[found + 1];
		final int[] count = new int[found + 1];
		for (int ly = 0; ly < spanY; ly++) {
			for (int lx = 0; lx < spanX; lx++) {
				final int id = local[(ly << SHIFT) + lx];
				sumX[id] += lx;
				sumY[id] += ly;
				count[id]++;
			}
		}
		for (int r = 0; r < found; r++) {
			this.regionCluster[base + r] = cluster;
			this.regionLinkStart[base + r] = 0;
			this.regionLinkCount[base + r] = 0;
			this.regionCenterX[base + r] = originX + ((float) sumX[r + 1] / count[r + 1]);
			this.regionCenterY[base + r] = originY + ((float) sumY[r + 1] / count[r + 1]);
		}
	}

	private int labelAt(final PathingGrid grid, final int x, final int y) {
		if ((x < 0) || (y < 0) || (x >= this.width) || (y >= this.height)) {
			return 0;
		}
		label(grid, clusterOf(x, y));
		return this.labels[(y * this.width) + x];
	}

	/** The links of a cluster's regions: made once the clusters round it are labelled. */
	private void link(final PathingGrid grid, final int cluster) {
		if (this.linked[cluster]) {
			return;
		}
		label(grid, cluster);
		final int clusterX = cluster % this.clustersX;
		final int clusterY = cluster / this.clustersX;
		for (int dy = -1; dy <= 1; dy++) {
			for (int dx = -1; dx <= 1; dx++) {
				final int nx = clusterX + dx;
				final int ny = clusterY + dy;
				if ((nx >= 0) && (ny >= 0) && (nx < this.clustersX) && (ny < this.clustersY)) {
					label(grid, (ny * this.clustersX) + nx);
				}
			}
		}
		final int originX = clusterX << SHIFT;
		final int originY = clusterY << SHIFT;
		final int spanX = Math.min(SIZE, this.width - originX);
		final int spanY = Math.min(SIZE, this.height - originY);
		final int base = this.regionBase[cluster];
		final int regions = this.regionCounts[cluster];
		this.gatherRound++;
		int pairs = 0;
		for (int ly = 0; ly < spanY; ly++) {
			for (int lx = 0; lx < spanX; lx++) {
				if ((ly != 0) && (ly != (spanY - 1)) && (lx != 0) && (lx != (spanX - 1))
						&& (ly != (SIZE - 1)) && (lx != (SIZE - 1))) {
					continue;
				}
				final int x = originX + lx;
				final int y = originY + ly;
				final int from = this.labels[(y * this.width) + x];
				if (from == 0) {
					continue;
				}
				for (int d = 0; d < 8; d++) {
					final int qx = x + STEP_X[d];
					final int qy = y + STEP_Y[d];
					if ((qx < 0) || (qy < 0) || (qx >= this.width) || (qy >= this.height)) {
						continue;
					}
					final int targetCluster = clusterOf(qx, qy);
					if (targetCluster == cluster) {
						continue;
					}
					final int to = this.labels[(qy * this.width) + qx];
					if (to == 0) {
						continue;
					}
					final boolean straight = (STEP_X[d] == 0) || (STEP_Y[d] == 0);
					if (!straight && ((labelAt(grid, x, qy) == 0) || (labelAt(grid, qx, y) == 0))) {
						continue;
					}
					final int offset = ((((qy >> SHIFT) - clusterY) + 1) * 3) + ((qx >> SHIFT) - clusterX) + 1;
					final int pair = ((((from - 1) * OFFSETS) + offset) * MAX_REGIONS) + (to - 1);
					final int packedPoint = lx | (ly << 3);
					if (this.gatherStamp[pair] != this.gatherRound) {
						this.gatherStamp[pair] = this.gatherRound;
						this.gatherKeys[pairs++] = pair;
						this.gatherRect[pair] = packedPoint | (lx << 6) | (ly << 9) | (straight ? STRAIGHT_BIT : 0);
					}
					else {
						final int rect = this.gatherRect[pair];
						final int x0 = Math.min(rect & 7, lx);
						final int y0 = Math.min((rect >> 3) & 7, ly);
						final int x1 = Math.max((rect >> 6) & 7, lx);
						final int y1 = Math.max((rect >> 9) & 7, ly);
						this.gatherRect[pair] = x0 | (y0 << 3) | (x1 << 6) | (y1 << 9)
								| ((rect & STRAIGHT_BIT) | (straight ? STRAIGHT_BIT : 0));
					}
				}
			}
		}
		Arrays.sort(this.gatherKeys, 0, pairs);
		growLinks(pairs);
		int next = 0;
		for (int r = 0; r < regions; r++) {
			final int region = base + r;
			this.regionLinkStart[region] = this.linksUsed;
			int count = 0;
			while ((next < pairs) && ((this.gatherKeys[next] / (OFFSETS * MAX_REGIONS)) == r)) {
				final int pair = this.gatherKeys[next++];
				final int offset = (pair / MAX_REGIONS) % OFFSETS;
				final int to = pair % MAX_REGIONS;
				final int targetX = clusterX + (offset % 3) - 1;
				final int targetY = clusterY + (offset / 3) - 1;
				final int targetCluster = (targetY * this.clustersX) + targetX;
				final int link = this.linksUsed++;
				this.linkTo[link] = this.regionBase[targetCluster] + to;
				this.linkRect[link] = this.gatherRect[pair];
				count++;
			}
			this.regionLinkCount[region] = count;
		}
		this.linked[cluster] = true;
	}

	/** Makes every cluster now, as the searches would one by one; they find the same chains at the same cost. */
	void makeAll(final PathingGrid grid) {
		for (int cluster = 0; cluster < this.linked.length; cluster++) {
			link(grid, cluster);
		}
	}

	/** All the regions and links of one ground, for another game on it. */
	static final class Made {
		private final byte[] labels;
		private final int[] regionBase;
		private final byte[] regionCounts;
		private final int[] regionCluster;
		private final int[] regionLinkStart;
		private final int[] regionLinkCount;
		private final float[] regionCenterX;
		private final float[] regionCenterY;
		private final int[] linkTo;
		private final int[] linkRect;

		private Made(final RegionGraph from) {
			this.labels = from.labels.clone();
			this.regionBase = from.regionBase.clone();
			this.regionCounts = from.regionCounts.clone();
			final int regions = from.regionsUsed;
			this.regionCluster = Arrays.copyOf(from.regionCluster, regions);
			this.regionLinkStart = Arrays.copyOf(from.regionLinkStart, regions);
			this.regionLinkCount = Arrays.copyOf(from.regionLinkCount, regions);
			this.regionCenterX = Arrays.copyOf(from.regionCenterX, regions);
			this.regionCenterY = Arrays.copyOf(from.regionCenterY, regions);
			this.linkTo = Arrays.copyOf(from.linkTo, from.linksUsed);
			this.linkRect = Arrays.copyOf(from.linkRect, from.linksUsed);
		}
	}

	/** Once every cluster is made. */
	Made made() {
		return new Made(this);
	}

	/** Whether no region was made yet, so that {@link #makeAll} numbers them as in any other graph of the ground. */
	boolean isUntouched() {
		return this.regionsUsed == 0;
	}

	/** What {@link #makeAll} makes of the ground, which is the one the other graph was made on. */
	void take(final Made made) {
		final int regions = made.regionCluster.length;
		while (this.regionCluster.length < regions) {
			this.regionsUsed = this.regionCluster.length;
			growRegions();
		}
		this.regionsUsed = regions;
		growLinks(made.linkTo.length);
		this.linksUsed = made.linkTo.length;
		System.arraycopy(made.labels, 0, this.labels, 0, made.labels.length);
		System.arraycopy(made.regionBase, 0, this.regionBase, 0, made.regionBase.length);
		System.arraycopy(made.regionCounts, 0, this.regionCounts, 0, made.regionCounts.length);
		Arrays.fill(this.linked, true);
		System.arraycopy(made.regionCluster, 0, this.regionCluster, 0, regions);
		System.arraycopy(made.regionLinkStart, 0, this.regionLinkStart, 0, regions);
		System.arraycopy(made.regionLinkCount, 0, this.regionLinkCount, 0, regions);
		System.arraycopy(made.regionCenterX, 0, this.regionCenterX, 0, regions);
		System.arraycopy(made.regionCenterY, 0, this.regionCenterY, 0, regions);
		System.arraycopy(made.linkTo, 0, this.linkTo, 0, this.linksUsed);
		System.arraycopy(made.linkRect, 0, this.linkRect, 0, this.linksUsed);
	}

	int clustersToMake() {
		int missing = 0;
		for (final boolean made : this.linked) {
			missing += made ? 0 : 1;
		}
		return missing;
	}

	/** What the steps of the search cost over an open stretch between two points, in grid points times 32. */
	private static double walk(final double fromX, final double fromY, final double toX, final double toY) {
		final double dx = Math.abs(toX - fromX);
		final double dy = Math.abs(toY - fromY);
		return STRAIGHT * (Math.max(dx, dy) + (DIAGONAL_EXTRA * Math.min(dx, dy)));
	}

	/**
	 * Finds how to get from the start to the goal points over the regions, by a search from the goal led by the
	 * straight distance to the start; it stops when it reaches a region the start is in. The regions it has met by then
	 * (settled or only seen from a settled one) are the chain, and each knows the next region towards the goal and what
	 * is left from there: that is the estimate {@link #estimate} gives a fine search for a point in the region, which
	 * a wall in the straight way does not fool, while points outside the chain are not looked at at all. Returns the
	 * number of regions it settled, which is what the fine search is charged for it. Returns -1 when there is nothing
	 * to gain: a goal point or all start points are in no region, they share a region, or no way was found within what
	 * a search over the regions may settle.
	 */
	int corridor(final PathingGrid grid, final int[] goalXs, final int[] goalYs, final int goals,
			final int[] startXs, final int[] startYs, final int starts, final double startAtX, final double startAtY) {
		validate(grid);
		if ((this.regionsUsed > ((this.clustersX * this.clustersY) * 6) + 2048)
				|| (this.linksUsed > ((this.clustersX * this.clustersY) * 24) + 8192)) {
			reset();
			this.generation++;
		}
		this.joined = false;
		this.longest = NO_WAY;
		return search(grid, goalXs, goalYs, goals, startXs, startYs, starts, startAtX, startAtY);
	}

	private int search(final PathingGrid grid, final int[] goalXs, final int[] goalYs, final int goals,
			final int[] startXs, final int[] startYs, final int starts, final double startAtX, final double startAtY) {
		this.queryId++;
		this.generated = 0;
		this.pops = 0;
		this.outcome = 0;
		this.fieldGeneration = this.generation;
		this.heapSize = 0;
		this.goalRegionCount = 0;
		this.startRegionCount = 0;
		this.goalX = 0;
		this.goalY = 0;
		this.startAtX = startAtX;
		this.startAtY = startAtY;
		for (int i = 0; i < goals; i++) {
			final int local = labelAt(grid, goalXs[i], goalYs[i]);
			if (local == 0) {
				continue;
			}
			final int region = this.regionBase[clusterOf(goalXs[i], goalYs[i])] + local - 1;
			if (!isGoalRegion(region)) {
				this.goalRegions[this.goalRegionCount++] = region;
			}
			if (this.goalRegionCount == 1) {
				this.goalX = goalXs[i];
				this.goalY = goalYs[i];
			}
		}
		if (this.goalRegionCount == 0) {
			this.outcome = 1;
			return -1;
		}
		for (int i = 0; i < starts; i++) {
			final int local = labelAt(grid, startXs[i], startYs[i]);
			if (local == 0) {
				continue;
			}
			final int region = this.regionBase[clusterOf(startXs[i], startYs[i])] + local - 1;
			if (!isStartRegion(region)) {
				this.startRegions[this.startRegionCount++] = region;
			}
		}
		if (this.startRegionCount == 0) {
			this.outcome = 2;
			return -1;
		}
		for (int g = 0; g < this.goalRegionCount; g++) {
			final int region = this.goalRegions[g];
			this.regionStamp[region] = this.queryId;
			this.met[this.generated++] = region;
			this.regionCost[region] = 0;
			this.regionParent[region] = -1;
			this.regionPos[region] = -1;
			push(region);
		}
		for (int s = 0; s < this.startRegionCount; s++) {
			if (isGoalRegion(this.startRegions[s])) {
				this.outcome = 3;
				return -1;
			}
		}
		boolean found = false;
		while (this.heapSize > 0) {
			final int region = pop();
			this.pops++;
			if (isStartRegion(region)) {
				found = true;
				break;
			}
			if (queued(region) > this.longest) {
				break;
			}
			if (this.pops >= MAX_POPS) {
				this.outcome = 4;
				break;
			}
			final int cluster = this.regionCluster[region];
			link(grid, cluster);
			final boolean goal = this.regionParent[region] < 0;
			final double fromX = goal ? this.goalX : this.regionCenterX[region];
			final double fromY = goal ? this.goalY : this.regionCenterY[region];
			final double cost = this.regionCost[region];
			final int end = this.regionLinkStart[region] + this.regionLinkCount[region];
			for (int link = this.regionLinkStart[region]; link < end; link++) {
				final int target = this.linkTo[link];
				if ((this.regionStamp[target] == this.queryId) && (this.regionPos[target] == DONE)) {
					continue;
				}
				final double next = cost + walk(fromX, fromY, this.regionCenterX[target], this.regionCenterY[target]);
				if ((this.regionStamp[target] == this.queryId) && (next >= this.regionCost[target])) {
					continue;
				}
				if (this.regionStamp[target] != this.queryId) {
					this.regionStamp[target] = this.queryId;
					this.met[this.generated++] = target;
					this.regionPos[target] = -1;
				}
				this.regionCost[target] = next;
				this.regionParent[target] = region;
				push(target);
			}
		}
		if (!found) {
			if (this.outcome == 0) {
				this.outcome = 5;
			}
			return -1;
		}
		return this.pops;
	}

	/** The end of a leg that no ground joins, or a point no unit fits on. */
	static final double NO_WAY = Double.MAX_VALUE;

	/**
	 * Finds the chain from a point to the nearest of an area of points, given by its first point and how many more it
	 * spans, and tells about how long that way is, {@link #NO_WAY} when it is clearly longer than what is given as the
	 * longest. The joined chains stay as they are.
	 */
	double leg(final PathingGrid grid, final int startX, final int startY, final int minX, final int minY,
			final int spanX, final int spanY, final double longest) {
		if (this.legGoalX == null) {
			this.legGoalX = new int[5];
			this.legGoalY = new int[5];
			this.legStartX = new int[1];
			this.legStartY = new int[1];
		}
		if ((spanX < 0) || (spanY < 0)) {
			return NO_WAY;
		}
		final int nearX = Math.max(minX, Math.min(startX, minX + spanX));
		final int nearY = Math.max(minY, Math.min(startY, minY + spanY));
		this.legGoalX[0] = nearX;
		this.legGoalY[0] = nearY;
		int goals = 1;
		if ((spanX > 0) || (spanY > 0)) {
			// the nearest point may be closed
			for (int i = 0; i < 4; i++) {
				this.legGoalX[goals] = ((i & 1) == 0) ? minX : (minX + spanX);
				this.legGoalY[goals++] = ((i & 2) == 0) ? minY : (minY + spanY);
			}
		}
		// the middle of a region is up to half a cluster away from the points at either end
		this.longest = longest + (STRAIGHT * SIZE);
		this.legStartX[0] = startX;
		this.legStartY[0] = startY;
		for (int d = 0; (d < 8) && (labelAt(grid, this.legStartX[0], this.legStartY[0]) == 0); d++) {
			// a gate may lead to a closed point, from which a search goes on all the same
			this.legStartX[0] = startX + STEP_X[d];
			this.legStartY[0] = startY + STEP_Y[d];
		}
		if (search(grid, this.legGoalX, this.legGoalY, goals, this.legStartX, this.legStartY, 1, startX,
				startY) >= 0) {
			return estimate(this.legStartX[0], this.legStartY[0], regionAt(grid, this.legStartX[0], this.legStartY[0]));
		}
		return (this.outcome == 3) ? walk(startX, startY, nearX, nearY) : NO_WAY;
	}

	/** Regions the last search settled. */
	int settled() {
		return this.pops;
	}

	/** Makes the chain just found the first of the joined ones. */
	void joinFirst() {
		this.joined = true;
		this.joinedId++;
		if (this.joinedStamp == null) {
			this.joinedStamp = new int[this.regionStamp.length];
			this.joinedCost = new double[this.regionStamp.length];
			this.joinedNextX = new float[this.regionStamp.length];
			this.joinedNextY = new float[this.regionStamp.length];
			this.joinedRest = new double[this.regionStamp.length];
		}
		join(0);
	}

	/** Adds the chain just found to the joined ones: at its end there is that much left to the goal. */
	void join(final double rest) {
		for (int i = 0; i < this.generated; i++) {
			final int region = this.met[i];
			final double cost = this.regionCost[region] + rest;
			if ((this.joinedStamp[region] == this.joinedId) && (this.joinedCost[region] <= cost)) {
				continue;
			}
			this.joinedStamp[region] = this.joinedId;
			this.joinedCost[region] = cost;
			final int next = this.regionParent[region];
			if ((next < 0) || (this.regionParent[next] < 0)) {
				this.joinedNextX[region] = (float) this.goalX;
				this.joinedNextY[region] = (float) this.goalY;
				this.joinedRest[region] = ((next < 0) && (rest == 0)) ? -1 : rest;
			}
			else {
				this.joinedNextX[region] = this.regionCenterX[next];
				this.joinedNextY[region] = this.regionCenterY[next];
				this.joinedRest[region] = this.regionCost[next] + rest;
			}
		}
	}

	boolean isJoined() {
		return this.joined;
	}

	/**
	 * The estimate of the distance left to the goal points from a grid point: the way to the center of the next region
	 * on the chain and what is left from there; 0 in a region with a goal point, where the straight distance is the
	 * one to use; -1 outside the chain.
	 */
	double estimate(final int x, final int y) {
		final int cluster = ((y >> SHIFT) * this.clustersX) + (x >> SHIFT);
		final int base = this.regionBase[cluster];
		if (base < 0) {
			return -1;
		}
		final int local = this.labels[(y * this.width) + x];
		if (local == 0) {
			return -1;
		}
		final int region = base + local - 1;
		if (this.joined) {
			if (this.joinedStamp[region] != this.joinedId) {
				return -1;
			}
			final double rest = this.joinedRest[region];
			return (rest < 0) ? 0 : (walk(x, y, this.joinedNextX[region], this.joinedNextY[region]) + rest);
		}
		if (this.regionStamp[region] != this.queryId) {
			return -1;
		}
		return estimate(x, y, region);
	}

	private double estimate(final int x, final int y, final int region) {
		final int next = this.regionParent[region];
		if (next < 0) {
			return 0;
		}
		if (this.regionParent[next] < 0) {
			return walk(x, y, this.goalX, this.goalY);
		}
		return walk(x, y, this.regionCenterX[next], this.regionCenterY[next]) + this.regionCost[next];
	}

	/** How many regions the last search met. */
	int corridorRegions() {
		return this.generated;
	}

	/** Whether a grid point is in a region of the chain. */
	boolean inCorridor(final int x, final int y) {
		final int base = this.regionBase[((y >> SHIFT) * this.clustersX) + (x >> SHIFT)];
		if (base < 0) {
			return false;
		}
		final int local = this.labels[(y * this.width) + x];
		return (local != 0) && (this.joined ? (this.joinedStamp[base + local - 1] == this.joinedId)
				: (this.regionStamp[base + local - 1] == this.queryId));
	}

	private boolean isStartRegion(final int region) {
		for (int s = 0; s < this.startRegionCount; s++) {
			if (this.startRegions[s] == region) {
				return true;
			}
		}
		return false;
	}

	private boolean isGoalRegion(final int region) {
		for (int g = 0; g < this.goalRegionCount; g++) {
			if (this.goalRegions[g] == region) {
				return true;
			}
		}
		return false;
	}

	/** The estimate a region is queued by: what it took to get there from the goal and the straight distance to the start. */
	private double queued(final int region) {
		return this.regionCost[region]
				+ walk(this.regionCenterX[region], this.regionCenterY[region], this.startAtX, this.startAtY);
	}

	private boolean before(final int a, final int b) {
		final double ea = queued(a);
		final double eb = queued(b);
		return (ea < eb) || ((ea == eb) && (regionKey(a) < regionKey(b)));
	}

	/** Regions are told apart by where they are, never by the order they were made in. */
	private long regionKey(final int region) {
		final int cluster = this.regionCluster[region];
		return ((long) cluster * MAX_REGIONS) + (region - this.regionBase[cluster]);
	}

	private static final int DONE = -2;

	private void push(final int region) {
		int at = this.regionPos[region];
		if (at < 0) {
			if (this.heapSize == this.heap.length) {
				this.heap = Arrays.copyOf(this.heap, this.heapSize * 2);
			}
			at = this.heapSize++;
			this.heap[at] = region;
		}
		while (at > 0) {
			final int parent = (at - 1) >>> 1;
			if (!before(region, this.heap[parent])) {
				break;
			}
			this.heap[at] = this.heap[parent];
			this.regionPos[this.heap[at]] = at;
			at = parent;
		}
		this.heap[at] = region;
		this.regionPos[region] = at;
	}

	private int pop() {
		final int top = this.heap[0];
		final int last = this.heap[--this.heapSize];
		this.regionPos[top] = DONE;
		if (this.heapSize > 0) {
			int at = 0;
			final int half = this.heapSize >>> 1;
			while (at < half) {
				int child = (at << 1) + 1;
				if (((child + 1) < this.heapSize) && before(this.heap[child + 1], this.heap[child])) {
					child++;
				}
				if (!before(this.heap[child], last)) {
					break;
				}
				this.heap[at] = this.heap[child];
				this.regionPos[this.heap[at]] = at;
				at = child;
			}
			this.heap[at] = last;
			this.regionPos[last] = at;
		}
		return top;
	}

	/** The region of a grid point, or -1 for a closed point (made when asked). */
	int regionAt(final PathingGrid grid, final int x, final int y) {
		final int local = labelAt(grid, x, y);
		return local == 0 ? -1 : (this.regionBase[clusterOf(x, y)] + local - 1);
	}
}
