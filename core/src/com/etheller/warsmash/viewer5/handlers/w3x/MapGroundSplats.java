package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.etheller.warsmash.viewer5.GroundSplats;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;

/** The ubersplats of model events, each a batch of its own on the terrain so that it fades alone. */
final class MapGroundSplats implements GroundSplats {
	private final War3MapViewer viewer;
	private final Terrain terrain;
	private final Map<SplatModel, String> keys = new IdentityHashMap<>();
	private int count;

	MapGroundSplats(final War3MapViewer viewer, final Terrain terrain) {
		this.viewer = viewer;
		this.terrain = terrain;
	}

	@Override
	public Object add(final Scene scene, final Texture texture, final float x, final float y, final float halfSize,
			final int blendSrc, final int blendDst) {
		// A portrait or another scene of the viewer has no ground of the map under it.
		if ((scene == null) || (scene != this.viewer.worldScene) || (this.viewer.terrain != this.terrain)) {
			return null;
		}
		final String key = "event:" + this.count++;
		final SplatModel model = new SplatModel(Gdx.gl30, texture, new ArrayList<>(), this.terrain.centerOffset, null,
				keepsOwnLight(this.viewer.isPackageInterface(), blendDst), false, false, false);
		model.setBlend(blendSrc, blendDst);
		model.add(x - halfSize, y - halfSize, x + halfSize, y + halfSize, 1, this.terrain.centerOffset);
		this.terrain.addSplatBatchModel(key, model);
		this.keys.put(model, key);
		return model;
	}

	/**
	 * The original darkens a crater or a scorch mark with the hour as it does the ground it lies on; only a glow that is
	 * added to the picture keeps its own light. The marks of a graphics package are left as they are.
	 */
	static boolean keepsOwnLight(final boolean packageInterface, final int blendDst) {
		return packageInterface || (blendDst == GL20.GL_ONE);
	}

	@Override
	public void setColor(final Object splat, final float red, final float green, final float blue, final float alpha) {
		final float[] color = ((SplatModel) splat).color;
		color[0] = red;
		color[1] = green;
		color[2] = blue;
		color[3] = alpha;
	}

	@Override
	public void remove(final Object splat) {
		final String key = this.keys.remove(splat);
		if ((key != null) && (this.viewer.terrain == this.terrain)) {
			this.terrain.removeSingleUberSplat(key, (SplatModel) splat);
		}
	}
}
