package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class WarmCardMenusTest {
	private static void button(final MeleeUI.CardMenus menus, final int orderId, final boolean menuButton) {
		menus.commandButton(0, 0, null, 1, orderId, 0, false, false, menuButton, "", "", '\0', 0, 0, 0, 0, 0, 0, -1);
	}

	private static MeleeUI.CardMenus card() {
		final MeleeUI.CardMenus menus = new MeleeUI.CardMenus();
		button(menus, 11, false);
		button(menus, 22, true);
		button(menus, 0, true);
		button(menus, 33, true);
		button(menus, 22, true);
		return menus;
	}

	@Test
	void eachMenuOfTheCardIsMadeOnce() {
		final List<Integer> made = new ArrayList<>();
		card().warm(() -> true, made::add);
		assertEquals(Arrays.asList(22, 33), made);
	}

	@Test
	void noMenuIsMadeOnceTheTimeIsUp() {
		final List<Integer> made = new ArrayList<>();
		card().warm(made::isEmpty, made::add);
		assertEquals(Arrays.asList(22), made);
	}
}
