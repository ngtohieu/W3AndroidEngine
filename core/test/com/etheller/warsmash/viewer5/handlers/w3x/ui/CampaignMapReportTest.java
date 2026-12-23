package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.DialogWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignCatalog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMenuData;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.menu.CampaignMission;
import com.google.common.io.LittleEndianDataOutputStream;

/** What the player is told about a mission whose map cannot start. */
class CampaignMapReportTest {
	private static final String MAP = "Maps\\Campaign\\Own01.w3m";

	@TempDir
	Path data;

	/** The error dialog without its frames. */
	static class Dialog extends DialogWar3 {
		private List<String> shown;

		Dialog() {
			super(null, null);
		}

		@Override
		public void showError(final String message, final Runnable runnable) {
			this.shown.add(message);
		}
	}

	private void write(final String path, final byte[] bytes) throws Exception {
		final Path file = this.data.resolve(path.replace('\\', File.separatorChar));
		Files.createDirectories(file.getParent());
		Files.write(file, bytes);
	}

	private List<String> shownWhenStarted(final String script) throws Exception {
		write("Scripts\\common.j", "type agent extends handle\n".getBytes(StandardCharsets.US_ASCII));
		write("Scripts\\Blizzard.j", "globals\nendglobals\n".getBytes(StandardCharsets.US_ASCII));
		write(MAP + "\\war3map.j", script.getBytes(StandardCharsets.US_ASCII));
		final ByteArrayOutputStream information = new ByteArrayOutputStream();
		final War3MapW3i emptyMap = new War3MapW3i(null);
		for (final Field field : War3MapW3i.class.getDeclaredFields()) {
			if (field.getType() == String.class) {
				field.setAccessible(true);
				field.set(emptyMap, "");
			}
		}
		emptyMap.save(new LittleEndianDataOutputStream(information));
		write(MAP + "\\war3map.w3i", information.toByteArray());
		write(MAP + "\\war3map.w3e", new byte[0]);

		final MenuUI menu = TestObjects.allocate(MenuUI.class);
		final Dialog dialog = TestObjects.allocate(Dialog.class);
		dialog.shown = new ArrayList<>();
		final MenuCampaigns campaigns = new MenuCampaigns(menu);
		TestObjects.set(menu, "dataSource", new FolderDataSource(this.data));
		TestObjects.set(menu, "rootFrame", TestObjects.allocate(GameUI.class));
		TestObjects.set(menu, "dialog", dialog);
		TestObjects.set(menu, "mapStart", new MenuMapStart(menu));
		TestObjects.set(menu, "campaigns", campaigns);
		final CampaignCatalog catalog = TestObjects.allocate(CampaignCatalog.class);
		TestObjects.set(catalog, "entries", new ArrayList<>());
		TestObjects.set(campaigns, "campaignCatalog", catalog);
		final CampaignMenuData missions = TestObjects.allocate(CampaignMenuData.class);
		TestObjects.set(missions, "missions", Collections.singletonList(new CampaignMission("One", "Own", MAP)));
		final Class<?> entryType = Class.forName(MenuCampaigns.class.getName() + "$CampaignEntry");
		final Constructor<?> entry = entryType.getDeclaredConstructors()[0];
		entry.setAccessible(true);
		@SuppressWarnings("unchecked")
		final List<Object> entries = (List<Object>) TestObjects.get(campaigns, "campaignEntries");
		entries.add(entry.newInstance(missions, "Own", 1, null, null, new ArrayList<>()));

		TestObjects.call(campaigns, "startListedMission", new Class<?>[] { int.class, int.class }, 1, 0);
		return dialog.shown;
	}

	@Test
	@NoSurvivedErrors.Expected("A script that does not compile")
	void aMissionWhoseScriptDoesNotCompileSaysSoWithTheLine() throws Exception {
		final List<String> shown = shownWhenStarted("function config takes nothing returns nothing\n"
				+ "endfunction\nfunction main takes nothing returns nothing\n  call ) (\nendfunction\n");
		assertEquals(Collections.singletonList("The map's script does not compile: "
				+ "SmashJassLexer: syntax error at war3map.j:4:7"), shown);
	}
}
