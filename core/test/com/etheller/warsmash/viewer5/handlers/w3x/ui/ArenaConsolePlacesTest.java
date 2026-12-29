package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Texture;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchHudLayout.Element;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;

/** The Hero Arena console is laid out only when something it goes by has changed, and then at once. */
class ArenaConsolePlacesTest {
	@Test
	void everyChangeMovesTheConsole() throws IOException, IllegalAccessException {
		try (HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.WIDE, true, 3)) {
			final HeroArenaHud console = (HeroArenaHud) TestObjects.get(hud.stage.ui, "arenaHud");
			final Map<String, Runnable> changes = new LinkedHashMap<>();
			changes.put("another screen", () -> hud.resize(2208, 1840));
			changes.put("back again", () -> hud.resize(2400, 1080));
			changes.put("the round buttons moved to the left", () -> move(-0.05f, 0, 1));
			changes.put("and up", () -> move(-0.05f, 0.03f, 1));
			changes.put("and larger", () -> move(-0.05f, 0.03f, 1.2f));
			changes.put("the spells further apart", () -> {
				final TouchHudLayout layout = TouchHudLayout.installed();
				layout.setSkillGap(1.2f);
				TouchHudLayout.install(layout);
			});
			changes.put("the player's own layout given up", () -> TouchHudLayout.install(new TouchHudLayout()));
			changes.put("a picture for the frame of the race",
					() -> ((Texture[]) TestObjects.get(console, "raceNine"))[ArenaFrameRace.HUMAN] = TestObjects
							.allocate(Texture.class));
			console.layout();
			for (final Map.Entry<String, Runnable> change : changes.entrySet()) {
				final float[] before = places(console);
				change.getValue().run();
				console.layout();
				final float[] after = places(console);
				assertFalse(Arrays.equals(before, after), change.getKey());
				TestObjects.set(console, "laidOutFrom", new float[19]);
				console.layout();
				assertArrayEquals(places(console), after, change.getKey());
			}
		}
	}

	@Test
	void theFrameFollowsTheItemSlotsOfTheShownUnit() throws IOException {
		try (HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.WIDE, true, 3)) {
			final HeroArenaHud console = (HeroArenaHud) TestObjects.get(hud.stage.ui, "arenaHud");
			final ArenaHudModel unit = new ArenaHudModel();
			TestObjects.set(console, "model", unit);
			unit.itemCapacity = 6;
			hud.resize(2208, 1840);
			console.layout();
			final float wide = console.hudLayout().hp[2];
			unit.itemCapacity = 0;
			TestObjects.set(console, "laidOutFrom", new float[19]);
			console.layout();
			assertTrue(console.hudLayout().hp[2] < wide);
		}
	}

	private static void move(final float x, final float y, final float size) {
		final TouchHudLayout layout = TouchHudLayout.installed();
		layout.set(Element.ABILITIES, x, y, size);
		TouchHudLayout.install(layout);
	}

	/** Every number of the layout, and where the block of the round buttons is in the design. */
	private static float[] places(final HeroArenaHud console) throws IllegalAccessException {
		float[] all = ((float[]) TestObjects.get(console, "placedDesign")).clone();
		for (final Field field : ArenaHudLayout.class.getDeclaredFields()) {
			if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
				continue;
			}
			field.setAccessible(true);
			final Object value = field.get(console.hudLayout());
			if (value instanceof Float) {
				all = with(all, (Float) value);
			}
			else if (value instanceof float[]) {
				all = with(all, (float[]) value);
			}
			else if (value instanceof float[][]) {
				for (final float[] one : (float[][]) value) {
					all = with(all, one);
				}
			}
		}
		return all;
	}

	private static float[] with(final float[] all, final float... more) {
		final float[] joined = Arrays.copyOf(all, all.length + more.length);
		System.arraycopy(more, 0, joined, all.length, more.length);
		return joined;
	}
}
