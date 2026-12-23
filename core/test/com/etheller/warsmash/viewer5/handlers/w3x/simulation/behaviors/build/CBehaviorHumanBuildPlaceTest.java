package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.WalkingWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/** Where a Peasant stands once its Farm, 4 x 4 cells round the site, is started. */
class CBehaviorHumanBuildPlaceTest {
	private static final int CELLS = 64;
	private static final float SITE = 32 * 32f;

	private WalkingWorld world;

	@BeforeEach
	void aFarmOnTheMap() throws IOException {
		final short[] pathing = new short[CELLS * CELLS];
		for (int row = 30; row < 34; row++) {
			for (int column = 30; column < 34; column++) {
				pathing[(row * CELLS) + column] = (short) 0x000A;
			}
		}
		this.world = new WalkingWorld(CELLS, pathing);
	}

	private CUnit startedFrom(final float x, final float y) {
		final CUnit peasant = this.world.unit(SITE + x, SITE + y, 0f, 190, 16f, 0.6f, 1.05f);
		final CBehaviorHumanBuild build = new CBehaviorHumanBuild(peasant);
		TestObjects.set(build, "target", new AbilityPointTarget(SITE, SITE));
		final CUnitType farm = TestObjects.allocate(CUnitType.class);
		TestObjects.set(farm, "collisionSize", 72f);
		build.onStructureStarted(this.world.simulation, null, farm, null);
		return peasant;
	}

	@Test
	void aWorkerBesideTheSiteStaysWhereItStands() {
		final CUnit peasant = startedFrom(-81.5f, 50f);
		assertEquals(SITE - 81.5f, peasant.getX());
		assertEquals(SITE + 50f, peasant.getY());
	}

	@Test
	void aWorkerTheBuildingStandsOnGoesToTheFirstFreeCellRoundIt() {
		// its own cell is beside the Farm, the other half of its footprint under it: south-east is the first that fits
		final CUnit peasant = startedFrom(75f, 10f);
		assertEquals(SITE + 112f, peasant.getX());
		assertEquals(SITE - 16f, peasant.getY());
	}

	/** The reach is the distance less both radii, the Footman straight beside the Farm. */
	@Test
	void theReachToABuildingCountsBothRadii() {
		final CUnit farm = this.world.unit(SITE, SITE, 0f, 0, 72f, 0f, 0f);
		final int[] pixels = new int[16];
		Arrays.fill(pixels, 0xFFFFFFFF);
		TestObjects.set(farm.getUnitType(), "buildingPathingPixelMap", new ArgbImage(4, 4, pixels));
		TestObjects.set(farm, "structure", true);
		final CUnit footman = this.world.unit(SITE - 193f, SITE, 0f, 270, 31f, 0.6f, 1.05f);
		assertTrue(footman.canReach(farm, 90f));
		TestObjects.set(footman, "x", SITE - 194f);
		assertFalse(footman.canReach(farm, 90f));
	}
}
