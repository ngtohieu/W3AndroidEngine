package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LauncherOptionsTeamHealthBarsTest {
	@TempDir
	File temp;

	@Test
	void teamColoredBarsAreOffUntilTurnedOnAndAreKept() {
		final File save = new File(this.temp, "Save");
		final File ini = new File(this.temp, "warsmash.ini");
		final EngineSettings engine = new EngineSettings(save, "p", ini);
		assertEquals(0, LauncherOptions.TEAM_HEALTH_BARS.value(engine));
		LauncherOptions.TEAM_HEALTH_BARS.set(engine, 1);
		assertEquals(true, new EngineSettings(save, "p", ini).flag("teamColorBars", false));
	}
}
