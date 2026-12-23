package com.etheller.warsmash.viewer5.handlers.w3x;

import com.etheller.warsmash.viewer5.SceneLightInstance;
import com.etheller.warsmash.viewer5.SceneLightManager;
import com.etheller.warsmash.viewer5.gl.DataTexture;

/** A scene without a light. */
public final class TestLights implements SceneLightManager, W3xSceneLightManager {
	private final DataTexture none;

	public TestLights(final DataTexture none) {
		this.none = none;
	}

	@Override
	public void add(final SceneLightInstance lightInstance) {
	}

	@Override
	public void remove(final SceneLightInstance lightInstance) {
	}

	@Override
	public void update() {
	}

	@Override
	public DataTexture getUnitLightsTexture() {
		return this.none;
	}

	@Override
	public int getUnitLightCount() {
		return 0;
	}

	@Override
	public DataTexture getTerrainLightsTexture() {
		return this.none;
	}

	@Override
	public int getTerrainLightCount() {
		return 0;
	}
}
