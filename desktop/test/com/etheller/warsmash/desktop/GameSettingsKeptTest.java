package com.etheller.warsmash.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.File;
import java.nio.file.Files;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Preferences;
import com.etheller.warsmash.launcher.EngineSettings;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.launcher.TouchHudLayoutStore;

/** The settings a game on the desktop keeps for the next one, and those it takes from the launcher. */
class GameSettingsKeptTest {
	@TempDir
	File temp;

	@Test
	void theSizeOfTheGroupButtonsChosenInAGame() throws Exception {
		final File ini = new File(this.temp, "warsmash.ini");
		Files.write(ini.toPath(), new byte[0]);
		final TouchHudLayoutStore before = TouchHudLayoutStore.Holder.get();
		try {
			DesktopLauncher.keepTouchSettingsIn(ini);
			TouchHudLayoutStore.Holder.get().saveGroupButtons(140);
			assertEquals(140, new EngineSettings(new File(this.temp, "Save"), "", ini).groupButtonPercent());
		}
		finally {
			TouchHudLayoutStore.Holder.install(before);
		}
	}

	@Test
	void theForsakenLookLoadsWithTheReforgedScreens() {
		final Preferences launcher = new KeptPreferences(new File(this.temp, "launcher"));
		assertNull(DesktopLauncher.shownSkin(launcher));
		launcher.putString(LauncherKeys.KEY_SKIN, SkinArt.FORSAKEN_SKIN);
		assertEquals(SkinArt.REFORGED_SKIN, DesktopLauncher.shownSkin(launcher));
	}
}
