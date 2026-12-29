package com.etheller.warsmash.viewer5.handlers.mdx;

import java.util.Arrays;
import java.util.List;

/**
 * What of a model can be another from one frame to the next while one of its sequences plays: the rest stays as the
 * last forced update left it, on an instance that stands still. Never changed once made, so the scene's workers share
 * it.
 */
final class SequenceMotion {
	/** The nodes in the order of the hierarchy: those a timeline moves or hides, those with an object, and all below. */
	final int[] nodes;
	final int[] geosets;
	final int[] layers;

	SequenceMotion(final MdxModel model, final int sequence) {
		this.nodes = nodes(model, sequence);
		this.geosets = geosets(model.geosets, sequence);
		this.layers = layers(model.layers, sequence);
	}

	private static int[] nodes(final MdxModel model, final int sequence) {
		final List<GenericObject> sorted = model.sortedGenericObjects;
		final int count = sorted.size();
		// by the place among the nodes of an instance, not in the hierarchy
		final boolean[] moves = new boolean[count];
		boolean more = true;
		while (more) {
			more = false;
			for (int i = 0; i < count; i++) {
				final int node = model.hierarchy.get(i);
				final GenericObject object = sorted.get(i);
				final int parent = object.parentId == -1 ? -1 : model.nodeIndexOf(object.parentId);
				if (!moves[node] && ((object.variants.of(sequence) != 0) || object.hasNodeObject()
						|| object.isVisibilityVariant(sequence) || ((parent != -1) && moves[parent]))) {
					moves[node] = true;
					// a broken file may have a node before the one it hangs on
					more = true;
				}
			}
		}
		final int[] nodes = new int[count];
		int moving = 0;
		for (int i = 0; i < count; i++) {
			if (moves[model.hierarchy.get(i)]) {
				nodes[moving++] = i;
			}
		}
		return Arrays.copyOf(nodes, moving);
	}

	private static int[] geosets(final List<Geoset> geosets, final int sequence) {
		final int[] moved = new int[geosets.size()];
		int moving = 0;
		for (int i = 0; i < moved.length; i++) {
			final GeosetAnimation animation = geosets.get(i).geosetAnimation;
			if ((animation != null) && (animation.isColorVariant(sequence) || animation.isAlphaVariant(sequence))) {
				moved[moving++] = i;
			}
		}
		return Arrays.copyOf(moved, moving);
	}

	private static int[] layers(final List<Layer> layers, final int sequence) {
		final int[] moved = new int[layers.size()];
		int moving = 0;
		for (int i = 0; i < moved.length; i++) {
			final Layer layer = layers.get(i);
			final TextureAnimation animation = layer.textureAnimation;
			if ((layer.variants.get("alpha")[sequence] != 0) || (layer.variants.get("textureId")[sequence] != 0)
					|| ((animation != null) && (animation.isTranslationVariant(sequence)
							|| animation.isRotationVariant(sequence) || animation.isScaleVariant(sequence)))) {
				moved[moving++] = i;
			}
		}
		return Arrays.copyOf(moved, moving);
	}
}
