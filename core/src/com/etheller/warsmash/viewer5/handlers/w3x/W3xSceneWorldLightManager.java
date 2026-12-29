package com.etheller.warsmash.viewer5.handlers.w3x;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.SceneLightInstance;
import com.etheller.warsmash.viewer5.SceneLightManager;
import com.etheller.warsmash.viewer5.gl.DataTexture;
import com.etheller.warsmash.viewer5.handlers.mdx.LightInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;

public class W3xSceneWorldLightManager implements SceneLightManager, W3xSceneLightManager {
	/**
	 * The graphics packages' day and night light is strongly tinted at night and has no ambient part (the packages light
	 * the models from an environment map), so the night ground came out nearly black and saturated blue. At night the
	 * light's colour is moved this far towards grey (1 keeps it), and an ambient light of the light's own hue with this
	 * strength is added to the terrain light, fading out as the light reaches full day strength.
	 */
	private static final float HD_NIGHT_SATURATION = Float
			.parseFloat(System.getProperty("warsmash.hdNightSaturation", "0.3"));
	private static final float HD_TERRAIN_NIGHT_FILL = Float
			.parseFloat(System.getProperty("warsmash.hdTerrainNightFill", "0.3"));
	private static final float DE_TERRAIN_NIGHT_FILL = 0.85f;
	/**
	 * The same two numbers for a DE light that has an ambient part of its own, whose ground is to come out a pale
	 * lavender blue at night, about three quarters as bright as by day.
	 */
	private static final float DE_OWN_NIGHT_SATURATION = 0.12f;
	private static final float DE_OWN_NIGHT_FILL = 0.36f;
	/**
	 * Some packages' night light (the summer tilesets') is nearly as strong as their day light, so a night map stayed
	 * bright. In the HD package, at full night the light's strength (colour brightness times intensity) is lowered to at
	 * most this.
	 */
	private static final float HD_NIGHT_MAX_STRENGTH = Float
			.parseFloat(System.getProperty("warsmash.hdNightMaxStrength", "0.2"));
	/**
	 * The same ambient light of the sun's own hue for the models of the world, which the environment map alone left
	 * nearly black (trees, crates, a mill) next to the lit ground: by day and at full night.
	 */
	private static final float HD_UNIT_DAY_FILL = 0.2f;
	private static final float HD_UNIT_NIGHT_FILL = 0.45f;
	/**
	 * At full night the Reforged models keep about half of their daytime brightness, as the ground does: their sun,
	 * fill and environment map light all go down together to this share of the day's.
	 */
	private static final float HD_UNIT_NIGHT_STRENGTH = 0.22f;
	private static final float HD_IBL_SCALE = 0.7f;
	public final List<LightInstance> lights;
	private FloatBuffer lightDataCopyHeap;
	private final DataTexture unitLightsTexture;
	private final DataTexture terrainLightsTexture;
	private final War3MapViewer viewer;
	private int terrainLightCount;
	private int unitLightCount;

	public W3xSceneWorldLightManager(final War3MapViewer viewer) {
		this.viewer = viewer;
		this.lights = new ArrayList<>();
		this.unitLightsTexture = new DataTexture(viewer.gl, 4, 4, 1);
		this.terrainLightsTexture = new DataTexture(viewer.gl, 4, 4, 1);
		this.lightDataCopyHeap = ByteBuffer.allocateDirect(16 * 1 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
	}

	@Override
	public void add(final SceneLightInstance lightInstance) {
		// TODO redesign to avoid cast
		final LightInstance mdxLight = (LightInstance) lightInstance;
		this.lights.add(mdxLight);
	}

	@Override
	public void remove(final SceneLightInstance lightInstance) {
		// TODO redesign to avoid cast
		final LightInstance mdxLight = (LightInstance) lightInstance;
		this.lights.remove(mdxLight);
	}

	@Override
	public void dispose() {
		this.unitLightsTexture.dispose();
		this.terrainLightsTexture.dispose();
	}

	@Override
	public void update() {
		final int numberOfLights = this.lights.size() + Math.max(dayNightLightCount(this.viewer.dncUnit),
				dayNightLightCount(this.viewer.dncTerrain));
		final int bytesNeeded = (numberOfLights + 1) * 4 * 16;
		if (bytesNeeded > (this.lightDataCopyHeap.capacity() * 4)) {
			this.lightDataCopyHeap = ByteBuffer.allocateDirect(bytesNeeded).order(ByteOrder.nativeOrder())
					.asFloatBuffer();
			this.unitLightsTexture.reserve(4, numberOfLights + 1);
			this.terrainLightsTexture.reserve(4, numberOfLights + 1);
		}

		this.lightDataCopyHeap.clear();
		int offset = bindDayNight(this.viewer.dncUnit, false, 0);
		this.unitLightCount = offset / 16;
		for (int i = 0; i < this.lights.size(); i++) {
			this.lights.get(i).bind(offset, this.lightDataCopyHeap);
			offset += 16;
			this.unitLightCount++;
		}
		this.lightDataCopyHeap.limit(offset);
		this.unitLightsTexture.bindAndUpdateIfChanged(this.lightDataCopyHeap, 4, this.unitLightCount);

		this.lightDataCopyHeap.clear();
		offset = bindDayNight(this.viewer.dncTerrain, true, 0);
		this.terrainLightCount = offset / 16;
		for (int i = 0; i < this.lights.size(); i++) {
			this.lights.get(i).bind(offset, this.lightDataCopyHeap);
			offset += 16;
			this.terrainLightCount++;
		}
		this.lightDataCopyHeap.limit(offset);
		this.terrainLightsTexture.bindAndUpdateIfChanged(this.lightDataCopyHeap, 4, this.terrainLightCount);
	}

	/**
	 * The lights of a day and night model the scene is lit by: the Classic files light by their first light alone,
	 * while the package models of a campaign carry a rim light after the key light that belongs to the picture.
	 */
	private int dayNightLightCount(final MdxComplexInstance dayNight) {
		if (dayNight == null) {
			return 0;
		}
		final int count = dayNight.getLights().size();
		return this.viewer.isPackageInterface() ? count : Math.min(count, 1);
	}

	/** Binds the lights of a day and night model from the offset on; the key light gets the package adjustment. */
	private int bindDayNight(final MdxComplexInstance dayNight, final boolean terrain, final int start) {
		int offset = start;
		final int count = dayNightLightCount(dayNight);
		for (int i = 0; i < count; i++) {
			dayNight.getLights().get(i).bind(offset, this.lightDataCopyHeap);
			if (i == 0) {
				adjustPackageLight(offset, terrain);
				if (!terrain && this.viewer.isHdGraphics()) {
					this.viewer.dynamicShadowManager.setReforgedLight(this.lightDataCopyHeap.get(offset + 11),
							this.lightDataCopyHeap.get(offset + 15));
				}
			}
			offset += 16;
		}
		return offset;
	}

	private void adjustPackageLight(final int base, final boolean terrain) {
		if (!this.viewer.isPackageInterface()) {
			return;
		}
		adjustNightLight(this.lightDataCopyHeap, base, this.viewer.isHdGraphics(), terrain,
				this.viewer.dynamicShadowManager.getNight());
	}

	/**
	 * Lifts the night of a package's day and night light, bound at the offset. The DE files give their light a weak
	 * ambient part of their own, which does not lift the ground by far: there the ground gets help on top of it, only
	 * while it is night. Their models, and a light as faint as a cave's, which is the same at any hour, are left as
	 * the files have them.
	 *
	 * @param darkness 1 at night, 0 by day
	 */
	static void adjustNightLight(final FloatBuffer light, final int base, final boolean hd, final boolean terrain,
			final float darkness) {
		final float ownRed = light.get(base + 12) * light.get(base + 15);
		final float ownGreen = light.get(base + 13) * light.get(base + 15);
		final float ownBlue = light.get(base + 14) * light.get(base + 15);
		final boolean own = (ownRed + ownGreen + ownBlue) > 0.01f;
		if (own && (hd || !terrain || (darkness <= 0) || (light.get(base + 11) < 0.5f))) {
			return;
		}
		final float red = light.get(base + 8);
		final float green = light.get(base + 9);
		final float blue = light.get(base + 10);
		final float grey = (0.299f * red) + (0.587f * green) + (0.114f * blue);
		if (hd) {
			final float nightStrength = terrain ? HD_NIGHT_MAX_STRENGTH : HD_UNIT_NIGHT_STRENGTH;
			final float maxStrength = 1f + ((nightStrength - 1f) * darkness);
			if ((light.get(base + 11) * grey) > maxStrength) {
				light.put(base + 11, maxStrength / grey);
			}
		}
		final float strength = light.get(base + 11) * grey;
		final float night = own ? darkness : 1f - Math.min(1f, strength);
		final float nightSaturation = own ? DE_OWN_NIGHT_SATURATION : HD_NIGHT_SATURATION;
		final float saturation = nightSaturation + ((1f - nightSaturation) * (1f - night));
		light.put(base + 8, grey + ((red - grey) * saturation));
		light.put(base + 9, grey + ((green - grey) * saturation));
		light.put(base + 10, grey + ((blue - grey) * saturation));
		if (grey > 0.001f) {
			final float scale = 1f / grey;
			float hueRed = light.get(base + 8) * scale;
			float hueGreen = light.get(base + 9) * scale;
			float hueBlue = light.get(base + 10) * scale;
			final float fill;
			if (terrain) {
				final float deFill = own ? DE_OWN_NIGHT_FILL : DE_TERRAIN_NIGHT_FILL;
				fill = (hd ? HD_TERRAIN_NIGHT_FILL : deFill) * night;
			}
			else {
				fill = hd ? HD_UNIT_DAY_FILL * unitNightDim(darkness)
						: HD_UNIT_DAY_FILL + ((HD_UNIT_NIGHT_FILL - HD_UNIT_DAY_FILL) * night);
			}
			if (own) {
				hueRed = (hueRed * fill) + ownRed;
				hueGreen = (hueGreen * fill) + ownGreen;
				hueBlue = (hueBlue * fill) + ownBlue;
			}
			light.put(base + 12, hueRed);
			light.put(base + 13, hueGreen);
			light.put(base + 14, hueBlue);
			light.put(base + 15, own ? 1f : fill);
		}
	}

	private static float unitNightDim(final float darkness) {
		return 1f + ((HD_UNIT_NIGHT_STRENGTH - 1f) * darkness);
	}

	private float unitNightDim() {
		return unitNightDim(this.viewer.dynamicShadowManager.getNight());
	}

	@Override
	public float getHdIblScale() {
		return HD_IBL_SCALE * unitNightDim();
	}

	@Override
	public com.badlogic.gdx.graphics.Texture getEnvironmentMap() {
		final HdEnvironmentMaps maps = this.viewer.environmentMaps;
		return maps == null ? null : maps.texture(this.viewer.dynamicShadowManager.getNight());
	}

	@Override
	public DataTexture getUnitLightsTexture() {
		return this.unitLightsTexture;
	}

	@Override
	public int getUnitLightCount() {
		return this.unitLightCount;
	}

	@Override
	public DataTexture getTerrainLightsTexture() {
		return this.terrainLightsTexture;
	}

	@Override
	public int getTerrainLightCount() {
		return this.terrainLightCount;
	}
}
