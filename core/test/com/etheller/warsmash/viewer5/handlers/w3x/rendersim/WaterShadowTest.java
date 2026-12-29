package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A flying unit or a ship casts its shadow on the water, a unit on foot on the bottom. */
class WaterShadowTest {
	@Test
	void onlyWhatIsNotOnFootCastsOnTheWater() {
		assertTrue(RenderUnitTypeData.shadowOnWater(true, "fly"));
		assertTrue(RenderUnitTypeData.shadowOnWater(true, "float"));
		assertFalse(RenderUnitTypeData.shadowOnWater(true, "foot"));
		assertFalse(RenderUnitTypeData.shadowOnWater(false, "fly"));
	}
}