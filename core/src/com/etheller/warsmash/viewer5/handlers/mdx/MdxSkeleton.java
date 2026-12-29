package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.List;

import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.gl.BoneAtlas;

/**
 * The nodes of an instance that is over (a missile that hit, an effect that played) or was not in view for a while,
 * with its particle emitters and the particles they made, put back as they were made, for the next instance of the same
 * model.
 */
final class MdxSkeleton {
	/** How many a model keeps of those that are over: as many as mostly are between two that start. */
	static final int KEPT_PER_MODEL = 8;

	final MdxModel model;
	/** Among the spare ones of all models. */
	MdxSkeleton older;
	MdxSkeleton newer;
	final MdxNode[] nodes;
	final SkeletalNode[] sortedNodes;
	final float[] nodeMatrices;
	final float[] nodeExtras;
	final List<ParticleEmitter2> particleEmitters2;
	/** What the last instance had to work with, if it was in view. */
	byte[] heldObjects;
	BoneAtlas.Place packedPlace;

	MdxSkeleton(final MdxModel model, final MdxNode[] nodes, final SkeletalNode[] sortedNodes,
			final float[] nodeMatrices, final float[] nodeExtras, final List<ParticleEmitter2> particleEmitters2) {
		this.model = model;
		this.nodes = nodes;
		this.sortedNodes = sortedNodes;
		this.nodeMatrices = nodeMatrices;
		this.nodeExtras = nodeExtras;
		this.particleEmitters2 = particleEmitters2;
	}
}
