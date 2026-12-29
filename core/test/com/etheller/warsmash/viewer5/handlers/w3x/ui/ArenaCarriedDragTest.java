package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandCardCommandListener;

/** An item dragged off the Hero Arena inventory and let go where nothing takes it is not left in the hand. */
class ArenaCarriedDragTest {
	@TempDir
	Path saves;

	@Test
	void aDragLetGoOverTheConsolePutsTheItemBack() throws IOException {
		letGoOver("arena spell 0");
	}

	/** The button is hidden during the drag, its place is still no ground to drop on. */
	@Test
	void aDragLetGoWhereTheDenyButtonStandsPutsTheItemBack() throws IOException {
		letGoOver("arena deny");
	}

	private void letGoOver(final String target) throws IOException {
		final HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.values()[0], true, 3, WindowFrames.all(0.4f));
		try (GameFingers fingers = new GameFingers(new GameWindows(hud, 4, this.saves), TouchLayout.HERO_ARENA)) {
			hud.showArenaButtons();
			final HeroArenaHud console = (HeroArenaHud) TestObjects.get(fingers.ui, "arenaHud");
			final ArenaHudModel model = new ArenaHudModel();
			model.itemCapacity = 6;
			TestObjects.set(console, "model", model);
			TestObjects.set(console, "builtUnit", 7);
			TestObjects.set(console, "hasHero", true);
			final CItem item = TestObjects.allocate(CItem.class);
			for (final CommandCardIcon[] row : fingers.ui.inventoryIcons) {
				for (final CommandCardIcon icon : row) {
					TestObjects.set(icon, "autoCastOrderId", 1);
					TestObjects.set(icon, "commandCardCommandListener",
							Proxy.newProxyInstance(getClass().getClassLoader(),
									new Class<?>[] { CommandCardCommandListener.class }, (proxy, method, arguments) -> {
										fingers.ui.draggingItem = item;
										return null;
									}));
				}
			}
			float[] from = null;
			float[] onto = null;
			for (final HudStage.Part part : hud.parts()) {
				if (part.name.equals("arena item 0")) {
					from = fingers.middle(part.at);
				}
				else if (part.name.equals(target)) {
					onto = fingers.middle(part.at);
				}
			}
			fingers.down(0, from);
			fingers.move(0, onto);
			assertTrue(fingers.ui.draggingItem != null, "the drag lifts the item");
			fingers.up(0, onto);
			assertNull(fingers.ui.draggingItem);
		}
	}
}
