package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** An Acolyte sacrificing itself casts with no range on the Sacrificial Pit, from any side of it. */
class ZeroRangeCastOnBuildingTest extends SimulationTestWorld {

	private CUnit building;

	@BeforeEach
	void build() {
		this.building = hall();
	}

	private boolean reaches(final float offsetX, final float offsetY) {
		final CUnit caster = create(GNOLL, OWNER,
				this.building.getX() + offsetX, this.building.getY() + offsetY);
		assertEquals(this.building.getX() + offsetX, caster.getX());
		assertEquals(this.building.getY() + offsetY, caster.getY());
		return caster.canCastReach(this.building, 0);
	}

	@Test
	void aCasterWhoseCellsTouchTheBuildingReachesItFromEverySideAndCorner() {
		// The building's cells end 128 from its centre.
		assertTrue(reaches(186, 15), "east");
		assertTrue(reaches(15, 186), "north");
		assertTrue(reaches(-153, 15), "west");
		assertTrue(reaches(15, -154), "south");
		assertTrue(reaches(184, 184), "north east");
		assertTrue(reaches(-151, 182), "north west");
		assertTrue(reaches(176, -160), "south east");
		assertTrue(reaches(-160, -160), "south west");
	}

	@Test
	void aCellOfGapIsTooFar() {
		assertFalse(reaches(192, 0), "east");
		assertFalse(reaches(0, 192), "north");
		assertFalse(reaches(-161, 0), "west");
		assertFalse(reaches(0, -161), "south");
		assertFalse(reaches(192, 192), "north east");
	}
}
