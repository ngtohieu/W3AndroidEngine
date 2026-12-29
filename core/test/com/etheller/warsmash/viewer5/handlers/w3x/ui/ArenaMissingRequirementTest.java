package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandButtonModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The round buttons of a hero whose abilities, not its skills, wait for a building or a research. */
class ArenaMissingRequirementTest {
	private static final String REQUIRES = "Requires:|n - Castle|n|rSends a wave.";

	@TempDir
	Path saves;

	private final Texture icon = picture();
	private final Texture grey = picture();

	private static Texture picture() {
		final Texture picture = TestObjects.allocate(Texture.class);
		TestObjects.set(picture, "data", InterfaceStage.nothing(TextureData.class));
		return picture;
	}

	private void button(final CommandCardModel card, final int slot, final int order, final int reason) {
		final CommandButtonModel button = card.nextButton();
		button.slot = slot;
		button.id = order;
		button.kind = CommandButtonModel.KIND_ABILITY;
		button.abilityHandleId = 100 + slot;
		button.enabled = reason == CommandButtonModel.NONE;
		button.disabledReason = reason;
		button.iconTexture = this.icon;
		button.iconTextureDisabled = this.grey;
		button.charges = -1;
		button.tooltip.title = "Wave";
		button.tooltip.body = reason == CommandButtonModel.REQUIREMENTS ? REQUIRES : "Sends a wave.";
	}

	/** The console with the hero's card on which the second ability is in this state. */
	private HeroArenaHud.Slot[] shown(final GameFingers fingers, final int version, final int secondReason) {
		final MeleeUI ui = fingers.ui;
		for (final CommandCardIcon[] row : ui.commandCard) {
			for (final CommandCardIcon icon : row) {
				icon.clear();
			}
		}
		final CommandCardModel card = new CommandCardModel();
		button(card, 0, OrderIds.move, CommandButtonModel.REQUIREMENTS);
		button(card, 1, OrderIds.stop, CommandButtonModel.DISABLED_OTHER);
		button(card, 4, 0, CommandButtonModel.DISABLED_OTHER);
		button(card, 5, OrderIds.blink, CommandButtonModel.NONE);
		button(card, 8, OrderIds.shockwave, secondReason);
		button(card, 9, OrderIds.stomp, CommandButtonModel.NONE);
		button(card, 10, OrderIds.thunderbolt, CommandButtonModel.DISABLED_OTHER);
		ui.commands.showCommandCard(card, new UnitDetailsModel());
		final HeroArenaHud console = (HeroArenaHud) TestObjects.get(ui, "arenaHud");
		final ArenaHudModel hero = new ArenaHudModel();
		hero.unit = 1;
		hero.hero = true;
		hero.owned = true;
		TestObjects.set(console, "cardVersion", version);
		TestObjects.call(console, "build", new Class<?>[] { ArenaHudModel.class, long.class }, hero, 0L);
		return (HeroArenaHud.Slot[]) TestObjects.get(console, "slots");
	}

	private static List<Integer> handles(final HeroArenaHud.Slot[] slots) {
		final List<Integer> handles = new ArrayList<>();
		for (final HeroArenaHud.Slot slot : slots) {
			if (slot.shown) {
				handles.add(slot.abilityHandleId);
			}
		}
		return handles;
	}

	@Test
	void theAbilityKeepsItsPlaceGreyUntilItsRequirementIsMet() throws IOException {
		final HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.values()[0], true, 3, WindowFrames.all(0.4f));
		try (GameFingers fingers = new GameFingers(new GameWindows(hud, 24, this.saves), TouchLayout.HERO_ARENA)) {
			HeroArenaHud.Slot[] slots = shown(fingers, 1, CommandButtonModel.REQUIREMENTS);
			assertEquals(List.of(105, 108, 109), handles(slots));
			assertSame(this.grey, slots[1].texture);
			assertEquals(REQUIRES, slots[1].uberTip);
			assertFalse(fingers.ui.commandCard[2][0].answers(), "no hotkey");

			fingers.answered();
			final HeroArenaHud console = (HeroArenaHud) TestObjects.get(fingers.ui, "arenaHud");
			TestObjects.call(console, "cast", new Class<?>[] { HeroArenaHud.Slot.class }, slots[1]);
			assertEquals(List.of(), fingers.answered(), "no press");
			assertNull(fingers.ui.activeCommand);
			final ArenaCastGuide guide = (ArenaCastGuide) TestObjects.get(console, "cast");
			assertFalse(guide.aims(slots[1].abilityHandleId, slots[1].orderId, false), "no aiming");

			slots = shown(fingers, 2, CommandButtonModel.NONE);
			assertEquals(List.of(105, 108, 109), handles(slots));
			assertSame(this.icon, slots[1].texture);
			assertEquals(OrderIds.shockwave, slots[1].orderId);
		}
	}
}
