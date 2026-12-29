package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The bars under the last hero button stay above what the column of hero buttons has to stay above. */
class HeroColumnRoomTest {
	@Test
	void aShrunkColumnKeepsTheLastBars() {
		for (int buttons = 1; buttons <= 7; buttons++) {
			for (float room = 0.05f; room < 0.4f; room += 0.01f) {
				final float fit = TouchHudGeometry.heroFit(room, buttons);
				final float taken = fit * (((buttons - 1) * TouchHudGeometry.HERO_BUTTON_STEP)
						+ (TouchHudGeometry.HERO_BUTTON_SIZE * 1.39f));
				assertTrue((fit == 1) || (taken <= (room + 0.00001f)), buttons + " in " + room + " take " + taken);
			}
		}
	}
}
