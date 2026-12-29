package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.GraphicsSettings;

class LauncherOptionsGoldmineCounterTest {
	@TempDir
	File temp;

	private EngineSettings engine() {
		return new EngineSettings(new File(this.temp, "Save"), "p", new File(this.temp, "warsmash.ini"));
	}

	@Test
	void theCounterFollowsTheGraphicsUntilItIsChosen() {
		assertEquals(0, LauncherOptions.GOLDMINE_COUNTER.value(engine()));
		for (final GraphicsSet set : GraphicsSet.values()) {
			engine().setGraphics(GraphicsSettings.KEY_SET, set.getIniName());
			assertEquals(set == GraphicsSet.CLASSIC ? 0 : 1, LauncherOptions.GOLDMINE_COUNTER.value(engine()));
		}
		// graphics the launcher found missing in the game data, or keeps itself
		final EngineSettings told = engine();
		told.setGraphicsSet(GraphicsSet.CLASSIC);
		assertEquals(0, LauncherOptions.GOLDMINE_COUNTER.value(told));
		LauncherOptions.GOLDMINE_COUNTER.set(engine(), 0);
		assertEquals(0, LauncherOptions.GOLDMINE_COUNTER.value(engine()));
		LauncherOptions.GOLDMINE_COUNTER.set(engine(), 1);
		engine().setGraphics(GraphicsSettings.KEY_SET, GraphicsSet.CLASSIC.getIniName());
		assertEquals(1, LauncherOptions.GOLDMINE_COUNTER.value(engine()));
	}
}
