package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.WarsmashConstants;

public class ParticleSettingTest {
	@Test
	public void theHighParticleSettingEmitsAtTheModelsRate() {
		assertEquals(1f, WarsmashConstants.MODEL_DETAIL_PARTICLE_FACTOR, 0f);
	}
}
