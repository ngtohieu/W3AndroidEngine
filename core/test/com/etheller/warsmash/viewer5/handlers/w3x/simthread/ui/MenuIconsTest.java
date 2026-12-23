package com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class MenuIconsTest {
	private static final int PEASANT = 1;
	private static final int PEON = 2;
	private static final int BUILD_MENU = 100;

	private final UiFrameWriter.MenuIcons icons = new UiFrameWriter.MenuIcons();
	private final List<Integer> built = new ArrayList<>();

	private static void button(final CommandCardModel card, final int kind, final int id, final String icon,
			final boolean enabled) {
		final CommandButtonModel button = card.nextButton();
		button.kind = kind;
		button.id = id;
		button.iconPath = icon;
		button.enabled = enabled;
	}

	private void note(final int unitType, final CommandCardModel card) {
		this.icons.note(unitType, card, (menuOrderId, menu) -> {
			this.built.add(menuOrderId);
			menu.clear();
			button(menu, CommandButtonModel.KIND_BUILD, 7, "farm", true);
			button(menu, CommandButtonModel.KIND_BUILD, 8, "castle", false);
			button(menu, CommandButtonModel.KIND_BUILD, 9, null, true);
		});
	}

	private List<String> waiting() {
		final List<String> waiting = new ArrayList<>();
		for (UiFrameWriter.MenuIcon icon = this.icons.poll(); icon != null; icon = this.icons.poll()) {
			waiting.add(icon.path + (icon.enabled ? "" : " disabled"));
		}
		return waiting;
	}

	private static CommandCardModel workerCard() {
		final CommandCardModel card = new CommandCardModel();
		button(card, CommandButtonModel.KIND_ORDER, 5, "move", true);
		button(card, CommandButtonModel.KIND_MENU, BUILD_MENU, "build", true);
		return card;
	}

	@Test
	void theIconsOfAMenuWaitOnceTheCardIsBuilt() {
		note(PEASANT, workerCard());
		assertEquals(Arrays.asList(BUILD_MENU), this.built);
		assertEquals(Arrays.asList("farm", "castle disabled"), waiting());
	}

	@Test
	void aMenuIsMadeOnceForAKindOfUnit() {
		note(PEASANT, workerCard());
		note(PEASANT, workerCard());
		assertEquals(1, this.built.size());
		note(PEON, workerCard());
		assertEquals(2, this.built.size());
	}

	@Test
	void aButtonThatOpensNothingIsLeftOut() {
		final CommandCardModel card = new CommandCardModel();
		button(card, CommandButtonModel.KIND_MENU, 0, "cancel", true);
		button(card, CommandButtonModel.KIND_MENU, BUILD_MENU, "build", false);
		button(card, CommandButtonModel.KIND_ORDER, 5, "move", true);
		note(PEASANT, card);
		assertEquals(0, this.built.size());
		assertEquals(0, waiting().size());
	}
}
