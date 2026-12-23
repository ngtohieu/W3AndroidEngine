package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWeatherEffect;

/** The weather of a map and what scripts set for its day come back once from a save. */
class SavedSkyAndWeatherTest {
	private static final class Viewer extends War3MapViewer {
		private Viewer() {
			super(null, null, null, null);
		}

		@Override
		public RenderWeatherEffect createWeatherEffect(final War3ID weatherId, final float minX, final float minY,
				final float maxX, final float maxY) {
			final RenderWeatherEffect weather = weather(weatherId, minX, minY, maxX, maxY);
			getWeatherEffects().add(weather);
			return weather;
		}
	}

	private static RenderWeatherEffect weather(final War3ID id, final float minX, final float minY, final float maxX,
			final float maxY) {
		final RenderWeatherEffect weather = TestObjects.allocate(RenderWeatherEffect.class);
		TestObjects.set(weather, "weatherId", id);
		TestObjects.set(weather, "minX", minX);
		TestObjects.set(weather, "minY", minY);
		TestObjects.set(weather, "maxX", maxX);
		TestObjects.set(weather, "maxY", maxY);
		TestObjects.set(weather, "ambientSoundId", -1L);
		TestObjects.set(weather, "instance", TestObjects.allocate(MdxComplexInstance.class));
		return weather;
	}

	/** A map as it is before a script ran or a save is read: with the weather its settings name. */
	private static Viewer started() {
		final Viewer viewer = TestObjects.allocate(Viewer.class);
		TestObjects.set(viewer, "weatherEffects", new ArrayList<>());
		viewer.createWeatherEffect(War3ID.fromString("RAhr"), 0, 0, 4096, 4096).setEnabled(true);
		return viewer;
	}

	private static List<RenderWeatherEffect> shown(final War3MapViewer viewer) {
		final List<RenderWeatherEffect> shown = new ArrayList<>();
		for (final RenderWeatherEffect weather : viewer.getWeatherEffects()) {
			if (!weather.isRemoved()) {
				shown.add(weather);
			}
		}
		return shown;
	}

	private static Viewer savedAndLoaded(final Viewer viewer) {
		final List<SavedWeather> saved = new ArrayList<>();
		for (final RenderWeatherEffect weather : shown(viewer)) {
			final SavedWeather form = SavedWeather.of(weather);
			TestObjects.set(form, "liveObject", null);
			saved.add(form);
		}
		final Viewer loaded = started();
		SavedGame.showWeathers(loaded, saved);
		return loaded;
	}

	@Test
	void theMapsOwnWeatherIsNotDoubled() {
		Viewer viewer = started();
		viewer.createWeatherEffect(War3ID.fromString("SNhs"), 100, 100, 500, 500).setEnabled(false);
		for (int i = 0; i < 3; i++) {
			viewer = savedAndLoaded(viewer);
			final List<RenderWeatherEffect> shown = shown(viewer);
			assertEquals(2, shown.size());
			assertEquals("RAhr", shown.get(0).getWeatherId().toString());
			assertEquals(true, shown.get(0).isEnabled());
			assertArrayEquals(new float[] { 100, 100, 500, 500 }, shown.get(1).getRect());
			assertFalse(shown.get(1).isEnabled());
		}
	}

	@Test
	void whatScriptsSetForTheDayIsKept() throws IOException {
		final ContinuedGame game = new ContinuedGame(new ContinuedGame.Story() {
			@Override
			String script() {
				return String.join("\n", "native EnableDawnDusk takes boolean b returns nothing",
						"native IsDawnDuskEnabled takes nothing returns boolean",
						"native SetTimeOfDayScale takes real r returns nothing",
						"native GetTimeOfDayScale takes nothing returns real",
						"native SuspendTimeOfDay takes boolean b returns nothing",
						"native CreateTimer takes nothing returns timer",
						"native TimerStart takes timer t, real timeout, boolean periodic, code handlerFunc returns nothing",
						"function Told takes nothing returns nothing", "if IsDawnDuskEnabled() then", "call Say(\"on\")",
						"else", "call Say(\"off \" + R2S(GetTimeOfDayScale()))", "endif", "endfunction",
						"function main takes nothing returns nothing", "call Told()", "call EnableDawnDusk(false)",
						"call SetTimeOfDayScale(0.25)", "call SuspendTimeOfDay(true)",
						"call TimerStart(CreateTimer(), 1, false, function Told)", "endfunction", "");
			}
		});
		game.playTo(5);
		final ContinuedGame loaded = game.savedAndLoaded();
		final float time = loaded.game.getGameTimeOfDay();
		game.playTo(80);
		loaded.playTo(80);
		assertEquals("0: on", game.said.get(0));
		assertEquals(1, loaded.said.size());
		assertEquals(game.said.get(1), loaded.said.get(0));
		assertEquals("off 0.250", loaded.said.get(0).split(": ")[1]);
		assertEquals(time, loaded.game.getGameTimeOfDay());
		assertEquals(game.checksum(), loaded.checksum());
		game.close();
		loaded.close();
	}
}
