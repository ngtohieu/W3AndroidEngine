package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchLayout;

/** The settings the Options page changes: what a missing file gives, and what a value set is read back as. */
class EngineSettingsTest {
	@TempDir
	File temp;

	private File ini() {
		return new File(this.temp, "warsmash.ini");
	}

	/** Settings as a new start of the launcher reads them. */
	private EngineSettings settings() {
		return new EngineSettings(new File(this.temp, "Save"), "Player", ini());
	}

	private void write(final String... lines) throws IOException {
		Files.write(ini().toPath(), Arrays.asList(lines), StandardCharsets.UTF_8);
	}

	@Test
	void withoutFilesEverySettingHasItsDefault() throws IOException {
		final EngineSettings settings = settings();
		assertFalse(settings.mobile());
		assertEquals(7, settings.number("Any", 7));
		assertTrue(settings.flag("Any", true));
		assertFalse(settings.flag("Any", false));
		assertEquals("x", settings.touch("Any", "x"));
		assertEquals("y", settings.graphics("Any", "y"));
		assertEquals(ControlScheme.TOUCH, settings.controlScheme(ControlScheme.TOUCH));
		assertEquals(ControlScheme.MOUSE_KEYBOARD, settings.controlScheme(ControlScheme.MOUSE_KEYBOARD));
		assertEquals(TouchLayout.DEFAULT, settings.touchLayout());
		assertFalse(settings.experimentalControls());
		assertFalse(settings.arenaMultiboard());
		for (final ArenaSetting setting : ArenaSetting.values()) {
			assertEquals(setting.fallback, settings.arena(setting), setting.key);
		}
		assertEquals(250, settings.boxHoldMs());
		assertEquals(100, settings.hudScalePercent());
		assertEquals(20, settings.magnetTapDp());
		assertTrue(settings.touchHudLayout().isUsual());
		assertEquals("", settings.language());
		assertNull(settings.customFolder());
		assertEquals("", EngineSettings.ownSections(ini()));
		assertFalse(ini().exists());
		assertFalse(new File(this.temp, "Save").exists());
	}

	@Test
	void whatIsSetIsReadBackByTheNextStart() {
		final File content = new File(this.temp, "My maps");
		final EngineSettings settings = settings();
		settings.setNumber("MusicVolume", 35);
		settings.setFlag("Subtitles", false);
		settings.setFlag("Shadows", true);
		settings.setControlScheme(ControlScheme.TOUCH);
		settings.setExperimentalControls(true);
		settings.setTouchLayout(TouchLayout.HERO_ARENA);
		settings.setArenaMultiboard(true);
		settings.setArena(ArenaSetting.DOUBLE_TAP_MS, 400);
		settings.setHudScalePercent(125);
		settings.setMagnetTapDp(0);
		settings.setGraphics("Textures", "Half");
		settings.setLanguage("DEDE");
		settings.setCustomFolder(content);

		final EngineSettings read = settings();
		assertEquals(35, read.number("MusicVolume", 100));
		assertFalse(read.flag("Subtitles", true));
		assertTrue(read.flag("Shadows", false));
		assertEquals(ControlScheme.TOUCH, read.controlScheme(ControlScheme.MOUSE_KEYBOARD));
		assertTrue(read.experimentalControls());
		assertEquals(TouchLayout.HERO_ARENA, read.touchLayout());
		assertTrue(read.arenaMultiboard());
		assertEquals(400, read.arena(ArenaSetting.DOUBLE_TAP_MS));
		assertEquals(125, read.hudScalePercent());
		assertEquals(0, read.magnetTapDp());
		assertEquals("Half", read.graphics("Textures", ""));
		assertEquals("deDE", read.language());
		assertEquals(content.getAbsoluteFile(), read.customFolder());

		read.setCustomFolder(null);
		assertNull(settings().customFolder());
	}

	@Test
	void theTouchButtonsLayoutIsReadBack() {
		final TouchHudLayout before = TouchHudLayout.installed();
		try {
			final TouchHudLayout layout = new TouchHudLayout();
			layout.setMirrored(true);
			settings().setTouchHudLayout(layout);
			assertEquals(layout, settings().touchHudLayout());
			assertTrue(TouchHudLayout.installed().isMirrored());
		}
		finally {
			TouchHudLayout.install(before);
		}
	}

	@Test
	void eachProfileHasItsOwnOptions() {
		settings().setNumber("MusicVolume", 35);
		assertEquals(100, new EngineSettings(new File(this.temp, "Save"), "Other", ini()).number("MusicVolume", 100));
	}

	@Test
	void valuesOutOfRangeOrUnreadableAreBroughtBack() throws IOException {
		write("[Touch]", "HudScale=9", "MagnetTapDp=500", "BoxHoldMs=soon");
		assertEquals(150, settings().hudScalePercent());
		assertEquals(48, settings().magnetTapDp());
		assertEquals(250, settings().boxHoldMs());
		write("[Touch]", "HudScale=0.2", "MagnetTapDp=-3", "BoxHoldMs= 400 ");
		assertEquals(100, settings().hudScalePercent());
		assertEquals(0, settings().magnetTapDp());
		assertEquals(400, settings().boxHoldMs());
		write("[Touch]", "HudScale=big", "MagnetTapDp=far");
		assertEquals(100, settings().hudScalePercent());
		assertEquals(20, settings().magnetTapDp());
	}

	@Test
	void theOlderTouchSwitchStillTurnsTouchOff() throws IOException {
		write("[Touch]", "TouchControls=Off");
		assertEquals(ControlScheme.MOUSE_KEYBOARD, settings().controlScheme(ControlScheme.TOUCH));
		settings().setControlScheme(ControlScheme.TOUCH);
		assertEquals(ControlScheme.TOUCH, settings().controlScheme(ControlScheme.MOUSE_KEYBOARD));
	}

	@Test
	void turningTheExperimentalControlsOffLeavesTheirScheme() {
		final EngineSettings settings = settings();
		settings.setExperimentalControls(true);
		settings.setTouchLayout(TouchLayout.HERO_ARENA);
		settings.setExperimentalControls(false);
		assertEquals("Smart", settings.touch("TouchLayout", ""));
		settings.setTouchLayout(TouchLayout.CLASSIC);
		settings.setExperimentalControls(false);
		assertEquals(TouchLayout.CLASSIC, settings.touchLayout());
	}

	@Test
	void aSettingLeavesTheRestOfTheFileAlone() throws IOException {
		write("// my notes", "[DataSources]", "Count=1", "Type00=Folder", "", "[touch]", "BoxHoldMs=300", "",
				"[Graphics]", "Textures=Full");
		settings().setTouch("MagnetTapDp", "10");
		settings().setTouch("BoxHoldMs", "350");
		settings().setLanguage("frFR");
		assertEquals(Arrays.asList("// my notes", "[DataSources]", "Count=1", "Type00=Folder", "", "[touch]",
				"BoxHoldMs=350", "MagnetTapDp=10", "", "[Graphics]", "Textures=Full", "", "[Language]", "Locale=frFR"),
				Files.readAllLines(ini().toPath(), StandardCharsets.UTF_8));
		assertEquals("[touch]\nBoxHoldMs=350\nMagnetTapDp=10\n[Graphics]\nTextures=Full\n[Language]\nLocale=frFR\n",
				EngineSettings.ownSections(ini()));
	}
}
