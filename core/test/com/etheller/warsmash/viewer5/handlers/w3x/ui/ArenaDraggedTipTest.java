package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;

/** The description of a held button of the Hero Arena console goes away with the first drag of the finger. */
class ArenaDraggedTipTest {
	@TempDir
	Path saves;

	@Test
	void aHeldFingerThatDragsHasNoDescriptionUntilItIsLifted() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (final String name : new String[] { "arena item 0", "arena spell 0", "arena spell 1" }) {
			final HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.values()[0], true, 3,
					WindowFrames.all(0.4f));
			try (GameFingers fingers = new GameFingers(new GameWindows(hud, 4, this.saves), TouchLayout.HERO_ARENA)) {
				hud.showArenaButtons();
				final HeroArenaHud console = (HeroArenaHud) TestObjects.get(fingers.ui, "arenaHud");
				final ArenaHudModel model = new ArenaHudModel();
				model.itemCapacity = 6;
				TestObjects.set(console, "model", model);
				// the items answer only once the console has been built for a unit
				TestObjects.set(console, "builtUnit", 7);
				float[] at = null;
				for (final HudStage.Part part : hud.parts()) {
					if (part.name.equals(name)) {
						at = fingers.middle(part.at);
					}
				}
				final float[] away = { at[0] - 250, at[1] - 250 };
				fingers.down(0, at);
				console.update(TimeUtils.millis() + 5000);
				assertTrue(console.tipDrawn(), "held still on " + name);
				fingers.move(0, away);
				if (console.tipDrawn()) {
					faults.add("drawn while dragged from " + name);
				}
				console.update(TimeUtils.millis() + 10000);
				fingers.move(0, at);
				if (console.tipDrawn()) {
					faults.add("back after the drag on " + name);
				}
				fingers.up(0, at);
				fingers.down(0, at);
				console.update(TimeUtils.millis() + 5000);
				assertTrue(console.tipDrawn(), "the next hold on " + name);
				fingers.cancel(0);
				assertFalse(console.tipDrawn(), name);
			}
		}
		assertEquals(new ArrayList<String>(), faults);
	}
}
