package com.etheller.warsmash.viewer5.handlers.mdx;

import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;

public class Bone extends GenericObject {

	private final GeosetAnimation geosetAnimation;

	public Bone(final MdxModel model, final MdlxBone bone, final int index) {
		super(model, bone, index);

		final int animationId = visibilityAnimation(bone.getGeosetId(), bone.getGeosetAnimationId(),
				model.getGeosetAnimations().size());
		this.geosetAnimation = animationId == -1 ? null : model.getGeosetAnimations().get(animationId);
	}

	/**
	 * The geoset animation whose alpha hides a bone, -1 for none: the one the bone names itself, not the one of the
	 * geoset it names, and only when it names a geoset as well.
	 */
	static int visibilityAnimation(final int geosetId, final int geosetAnimationId, final int geosetAnimations) {
		return (geosetId != -1) && (geosetAnimationId >= 0) && (geosetAnimationId < geosetAnimations)
				? geosetAnimationId
				: -1;
	}

	/** Where this bone's visibility comes from, which many bones of a model share; null when it is always shown. */
	GeosetAnimation getVisibilitySource() {
		return this.geosetAnimation;
	}

	@Override
	public int getVisibility(final float[] out, final int sequence, final int frame, final int counter) {
		if (this.geosetAnimation != null) {
			return this.geosetAnimation.getAlpha(out, sequence, frame, counter);
		}

		out[0] = 1;

		return -1;
	}

	@Override
	boolean isVisibilityVariant(final int sequence) {
		return (this.geosetAnimation != null) && this.geosetAnimation.isAlphaVariant(sequence);
	}

}
