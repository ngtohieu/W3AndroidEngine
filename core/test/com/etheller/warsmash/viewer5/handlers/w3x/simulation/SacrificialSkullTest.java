package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemBlightPlacement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/** The blight of a Sacrificial Skull grows every second interval, counted in exact game time. */
class SacrificialSkullTest {
	private static final int FIRST_TICK = 100;

	private final BlightTestGame map = new BlightTestGame();

	SacrificialSkullTest() throws IOException {
	}

	@Test
	void theBlightGrowsInTheStepOfItsExactTime() {
		this.map.setTick(FIRST_TICK);
		final CAbilityItemBlightPlacement skull = new CAbilityItemBlightPlacement(1, War3ID.fromString("AIbl"));
		TestObjects.set(skull, "areaOfEffect", 768f);
		TestObjects.set(skull, "createsBlight", true);
		TestObjects.set(skull, "expansionAmount", 64f);
		TestObjects.set(skull, "expansionInterval", 0.08f);
		skull.doEffect(this.map.game, TestObjects.allocate(CUnit.class), new AbilityPointTarget(0, 0));
		final List<String> growth = new ArrayList<>();
		String before = this.map.blight();
		assertEquals("4: -128, -128 .. 128, 128", before);
		for (int step = 1; step <= 60; step++) {
			this.map.setTick(FIRST_TICK + step);
			this.map.game.fireDueTimers();
			final String after = this.map.blight();
			if (!after.equals(before)) {
				growth.add(String.valueOf(step * 5));
			}
			before = after;
		}
		// 0.16, 0.32, 0.48, 0.64 and 0.80 s, each in the step that covers it
		assertEquals(Arrays.asList("20", "35", "50", "65", "80"), growth);
		assertEquals(0, this.map.game.getActiveTimers().size());
	}
}
