package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.ArenaSettings;

class ArenaExtrasTest {
	private static final ArenaSettings USUAL = ArenaSettings.DEFAULTS;

	@Test
	void theOptionalControlsAreOffUntilTurnedOn() {
		assertFalse(USUAL.on(ArenaSetting.DRAG_AIM));
		assertFalse(USUAL.on(ArenaSetting.LAST_HIT_BUTTON));
		assertFalse(USUAL.on(ArenaSetting.HEROES_ONLY_BUTTON));
		assertTrue(USUAL.on(ArenaSetting.CAST_WHEEL), "the skill wheel stays as it was");
	}

	@Test
	void withTheSettingsOffNothingDiffers() {
		final ArenaExtras extras = new ArenaExtras();
		extras.toggleHeroes();
		assertFalse(extras.heroesOnly(USUAL));
		assertEquals(0, ArenaExtras.cancelZone(USUAL, 60), 0);
		for (int frame = 0; frame < 30; frame++) {
			extras.lean(USUAL, true, 800, -300, 0.016f);
		}
		assertEquals(0, extras.leanX(), 0);
		assertEquals(0, extras.leanY(), 0);
		final ArenaCastWheel plain = wheel(0);
		final ArenaCastWheel usual = wheel(ArenaExtras.cancelZone(USUAL, 60));
		for (int x = 1500; x <= 2400; x += 30) {
			plain.move(x, 430);
			usual.move(x, 430);
			assertEquals(plain.pushX(), usual.pushX(), 0);
			assertEquals(plain.pushY(), usual.pushY(), 0);
			assertFalse(usual.isBack());
		}
	}

	private static ArenaCastWheel wheel(final float zone) {
		final ArenaCastWheel wheel = new ArenaCastWheel();
		wheel.screen(0, 0, 2400, 1080);
		wheel.down(1800, 400, 150, 25, 1810, 390);
		wheel.cancelZone(zone);
		return wheel;
	}

	@Test
	void theCameraLeansAPartOfTheWayAndComesBack() {
		final ArenaSettings on = USUAL.with(ArenaSetting.DRAG_AIM, 1);
		final ArenaExtras extras = new ArenaExtras();
		for (int frame = 0; frame < 200; frame++) {
			extras.lean(on, true, 1000, 0, 0.016f);
		}
		assertEquals(1000 * ArenaExtras.LEAN_SHARE, extras.leanX(), 0.5f);
		for (int frame = 0; frame < 200; frame++) {
			extras.lean(on, true, 0, 5000, 0.016f);
		}
		assertEquals(ArenaExtras.LEAN_LIMIT, extras.leanY(), 0.5f);
		for (int frame = 0; frame < 200; frame++) {
			extras.lean(on, false, 0, 5000, 0.016f);
		}
		assertEquals(0, extras.leanY(), 0.5f);
		extras.lean(on, true, 1000, 0, 0.016f);
		extras.stopLean();
		assertEquals(0, extras.leanX(), 0);
	}

	@Test
	void theAimExtrasNeedTheSkillWheel() {
		final ArenaSettings without = USUAL.with(ArenaSetting.DRAG_AIM, 1).with(ArenaSetting.CAST_WHEEL, 0);
		assertEquals(0, ArenaExtras.cancelZone(without, 60), 0);
		assertEquals(60, ArenaExtras.cancelZone(USUAL.with(ArenaSetting.DRAG_AIM, 1), 60), 0);
	}

	@Test
	void heroesOnlyIsAToggleOfItsButton() {
		final ArenaSettings on = USUAL.with(ArenaSetting.HEROES_ONLY_BUTTON, 1);
		final ArenaExtras extras = new ArenaExtras();
		assertFalse(extras.heroesOnly(on), "off when a game starts");
		extras.toggleHeroes();
		assertTrue(extras.heroesOnly(on));
		assertFalse(extras.heroesOnly(USUAL), "no button, no filter");
		extras.toggleHeroes();
		assertFalse(extras.heroesOnly(on));
	}
}
