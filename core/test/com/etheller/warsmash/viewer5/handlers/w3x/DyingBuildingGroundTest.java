package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;

/** The ground texture of a building lies under its explosion and goes when that is over. */
class DyingBuildingGroundTest extends WorldFrameRig {
	private RenderUnit building() {
		final RenderUnit building = this.map.units.get(0);
		final CPlayerFogOfWar fog = this.map.simulation.getPlayer(0).getFogOfWar();
		fog.revealAll();
		TestObjects.set(this.map, "observerFogOfWar", fog);
		building.uberSplat = this.map.terrain.addUnitShadowSplat("ground.blp", 0, 0, 100, 100, 1,
				new float[] { 1, 1, 1, 1 }, false);
		frame();
		assertNotNull(building.uberSplat);
		TestObjects.set(this.units.get(0), "life", 0f);
		return building;
	}

	private int framesOfGround(final RenderUnit building) {
		int frames = 0;
		do {
			frame();
			frames++;
		}
		while ((building.uberSplat != null) && (frames < 1000));
		return frames;
	}

	@Test
	void itStaysForTheDeathAnimation() {
		final RenderUnit building = building();
		frame();
		assertNull(building.shadow, "the shadow does not wait");
		// one second at 60 pictures a second, seen in the picture after the last
		assertEquals(61, framesOfGround(building), 2);
	}

	@Test
	void itGoesWithTheDeathTimeOfTheUnitWhenThatIsShorter() {
		final RenderUnit building = building();
		for (int i = 0; i < 10; i++) {
			frame();
			assertNotNull(building.uberSplat);
		}
		TestObjects.set(TestObjects.get(this.units.get(0), "death"), "corpse", true);
		frame();
		assertNull(building.uberSplat);
	}
}
