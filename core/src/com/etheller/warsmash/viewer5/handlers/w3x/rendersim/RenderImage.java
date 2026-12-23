package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel.SplatMover;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CImage;

/**
 * Draws a script image on the ground. The splat is laid again when the image changes its type or water setting; one
 * that moves stays between the same others. The type sets the draw order: ubersplat images lowest, then occlusion masks,
 * indicators and selections on top; images of one type in the order they were made. An image at a constant height is
 * drawn flat at that height instead of on the ground.
 */
public final class RenderImage {
	private static final float LOWEST_LAYER = 2.0f;
	private static final float LAYER_STEP = 0.5f;
	private static int nextKey;

	private final War3MapViewer viewer;
	private final String modelKey;
	private SplatModel model;
	private SplatMover mover;
	private float laidX = Float.NaN;
	private float laidY = Float.NaN;
	private boolean laidAboveWater;
	private int laidType;

	public RenderImage(final War3MapViewer viewer) {
		this.viewer = viewer;
		this.modelKey = "image#" + (nextKey++);
	}

	/** Draws the image as given; false once it is destroyed and no longer drawn. */
	public boolean update(final CImage image) {
		if (image.isDestroyed()) {
			remove();
			return false;
		}
		final float x = image.getMinX();
		final float y = image.getMinY();
		if ((this.model == null) || (image.getImageType() != this.laidType)
				|| (image.isAboveWater() != this.laidAboveWater)) {
			if (image.getImageType() != this.laidType) {
				remove();
			}
			this.laidX = x;
			this.laidY = y;
			this.laidAboveWater = image.isAboveWater();
			this.laidType = image.getImageType();
			this.mover = this.viewer.terrain.addImageSplat(this.modelKey, image.getFile(), x, y,
					x + image.getSizeX(), y + image.getSizeY(), this.laidAboveWater, layer(this.laidType));
			this.model = this.viewer.terrain.getSplatModel(this.modelKey);
		}
		else if ((x != this.laidX) || (y != this.laidY)) {
			this.laidX = x;
			this.laidY = y;
			this.mover.place(x, y, x + image.getSizeX(), y + image.getSizeY(),
					this.viewer.terrain.centerOffset);
		}
		this.mover.setHeightAbsolute(image.isConstantHeight(), image.getHeight());
		final int color = image.getColor();
		final float[] drawn = this.model.color;
		drawn[0] = ((color >>> 24) & 0xFF) / 255f;
		drawn[1] = ((color >>> 16) & 0xFF) / 255f;
		drawn[2] = ((color >>> 8) & 0xFF) / 255f;
		drawn[3] = image.isDrawn() ? (color & 0xFF) / 255f : 0;
		return true;
	}

	/** Selection (1) on top, ubersplat (4) lowest. */
	private static float layer(final int imageType) {
		final int fromBottom = CImage.TYPE_UBERSPLAT - Math.max(CImage.TYPE_SELECTION,
				Math.min(CImage.TYPE_UBERSPLAT, imageType));
		return LOWEST_LAYER + (fromBottom * LAYER_STEP);
	}

	private void remove() {
		if (this.model != null) {
			this.viewer.terrain.removeSingleUberSplat(this.modelKey, this.model);
			this.model = null;
			this.mover = null;
		}
	}
}
