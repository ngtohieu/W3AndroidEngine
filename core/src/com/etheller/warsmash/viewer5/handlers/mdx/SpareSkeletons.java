package com.etheller.warsmash.viewer5.handlers.mdx;

/** The spare skeletons of all models together: when they have too many nodes, those that wait longest are let go. */
final class SpareSkeletons {
	/** About 2 MB. */
	static final int KEPT_NODES = 10000;

	private MdxSkeleton oldest;
	private MdxSkeleton newest;
	private int nodes;

	int nodes() {
		return this.nodes;
	}

	void add(final MdxSkeleton skeleton) {
		skeleton.older = this.newest;
		if (this.newest == null) {
			this.oldest = skeleton;
		}
		else {
			this.newest.newer = skeleton;
		}
		this.newest = skeleton;
		this.nodes += skeleton.nodes.length;
		while ((this.nodes > KEPT_NODES) && (this.oldest != skeleton)) {
			this.oldest.model.dropSpareSkeleton(this.oldest);
		}
	}

	void remove(final MdxSkeleton skeleton) {
		if (skeleton.older == null) {
			this.oldest = skeleton.newer;
		}
		else {
			skeleton.older.newer = skeleton.newer;
		}
		if (skeleton.newer == null) {
			this.newest = skeleton.older;
		}
		else {
			skeleton.newer.older = skeleton.older;
		}
		skeleton.older = null;
		skeleton.newer = null;
		this.nodes -= skeleton.nodes.length;
	}
}
