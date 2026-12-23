package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.testing.TestObjects;

class HeroAlertsOfALongGameTest {
	@Test
	void alertsThatAreOverAreNotKept() {
		final MeleeUIControlGroups groups = TestObjects.allocate(MeleeUIControlGroups.class);
		final LongMap<Long> starts = new LongMap<>();
		TestObjects.set(groups, "heroAlertStarts", starts);
		groups.startHeroAlert(1, 1000);
		groups.startHeroAlert(1, 1001);
		groups.startHeroAlert(2, 1002);
		assertEquals(2, starts.size);
		assertEquals(1000L, starts.get(1));
		assertEquals(1002L, starts.get(2));
		for (int minute = 1; minute <= 60; minute++) {
			groups.startHeroAlert(100 + minute, minute * 60000L);
		}
		assertTrue(starts.size <= 1, starts.size + " alerts");
		groups.startHeroAlert(160, 61 * 60000L);
		assertEquals(1, starts.size);
		assertEquals(61 * 60000L, starts.get(160));
	}
}
