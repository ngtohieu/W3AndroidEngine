package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.datasources.AssetPathFallback;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.GraphicsSettings;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.testing.TestArchive;
import com.etheller.warsmash.units.DataTable;

import mpq.MPQArchive;

/**
 * Everything that has a language follows the one the game data is played in: each language, in each kind of data,
 * with English beside it and without.
 */
class GameLanguageTableTest {
	private static final String TEXTS = "ui/WorldEditGameStrings.txt";
	private static final String SPEECH = "units/human/jaina/jainawhat1.flac";

	private enum Data {
		/** An unpacked install: every language in a folder of its own. */
		FOLDER,
		/** Data made by the packer: its own language in the files, others added as packs. */
		PACKAGE,
		/** The game's own storage. */
		STORAGE
	}

	@TempDir
	File temp;
	private File map;
	private File campaign;

	@BeforeEach
	void maps() throws IOException {
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3map.w3i", MapDownloadsTest.information());
		files.put("war3map.wts", bytes("enUS"));
		final Map<String, byte[]> campaignFiles = new LinkedHashMap<>();
		campaignFiles.put("war3campaign.w3f", campaign("enUS"));
		for (final String code : LauncherLanguage.codes()) {
			if (!code.equals("enUS")) {
				files.put("_Locales\\" + code + ".w3mod\\war3map.wts", bytes(code));
				campaignFiles.put("_Locales\\" + code + ".w3mod\\war3campaign.w3f", campaign(code));
			}
		}
		this.map = new File(this.temp, "map.w3x");
		Files.write(this.map.toPath(), TestArchive.archive(files));
		this.campaign = new File(this.temp, "campaign.w3n");
		Files.write(this.campaign.toPath(), TestArchive.archive(campaignFiles));
	}

	@AfterEach
	void english() {
		GameLanguage.useInGame(new DataTable(null));
		GameLanguage.useForSkin("");
		LauncherLanguage.useData(null);
		LauncherLanguage.use(LauncherLanguage.ENGLISH);
		DataFolderCheck.resetMemory();
	}

	private static byte[] bytes(final String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	private static byte[] campaign(final String name) throws IOException {
		final ByteArrayOutputStream info = new ByteArrayOutputStream();
		info.write(new byte[] { 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0 });
		info.write(bytes(name));
		info.write(new byte[4 + 8 + 2 + 4 + 1 + 16 + 4 + 4 + 4 + 4]);
		return info.toByteArray();
	}

	private static void write(final File folder, final String path, final String text) throws IOException {
		final File file = new File(folder, path);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), bytes(text));
	}

	private static String folderOf(final String code) {
		return "_locales/" + code.toLowerCase(Locale.ROOT) + ".w3mod/";
	}

	private File data(final Data kind, final String code, final boolean english) throws IOException {
		final File folder = new File(this.temp, kind + code + english);
		final List<String> layers = new ArrayList<>();
		if (kind == Data.STORAGE) {
			final StringBuilder tags = new StringBuilder("Windows");
			for (final String held : english ? new String[] { code, "enUS" } : new String[] { code }) {
				tags.append(' ').append(held).append(" speech?:").append(held).append(" text?");
			}
			write(folder, ".build.info", "Branch!STRING:0|Active!DEC:1|Build Key!HEX:16|Tags!STRING:0\n"
					+ "eu|1|0123456789abcdef|" + tags + "\n");
			return folder;
		}
		write(folder, "units/UnitData.slk", "x");
		if (kind == Data.PACKAGE) {
			write(folder, DataPackage.MARKER, "locale=" + code + "\n");
			write(folder, TEXTS, code);
		}
		else {
			layers.add(code);
		}
		if (english) {
			layers.add("enUS");
		}
		for (final String layer : layers) {
			write(folder, folderOf(layer) + TEXTS, layer);
		}
		// The graphics' packages carry the speech of the data's own language.
		write(folder, "_hd.w3mod/units/human/footman/footman.mdx", "x");
		write(folder, "_hd.w3mod/" + folderOf(code) + SPEECH, code);
		if (english) {
			write(folder, "_hd.w3mod/" + folderOf("enUS") + SPEECH, "enUS");
		}
		return folder;
	}

	private static DataTable configuration(final Data kind, final File folder, final String chosen)
			throws IOException {
		final DataTable ini = new DataTable(null);
		final String section = DataFolderCheck.dataSourcesSection(
				kind == Data.STORAGE ? DataFolderCheck.Kind.CASC : DataFolderCheck.detect(folder), folder);
		ini.readTXT(new ByteArrayInputStream(bytes(section + "[Language]\nLocale=" + chosen + "\n")), true);
		return ini;
	}

	private static String text(final DataSource data, final String path) throws IOException {
		final ByteBuffer read = data.read(path);
		final byte[] bytes = new byte[read.remaining()];
		read.get(bytes);
		return new String(bytes, StandardCharsets.UTF_8);
	}

	private void check(final Data kind, final DataTable ini, final String played) throws IOException {
		if (kind == Data.STORAGE) {
			final String prefixes = ini.get("DataSources").getField("Prefixes00");
			final List<String> read = GameLanguage.prefixes(java.util.Arrays.asList(prefixes.split(",")),
					GameLanguage.configured(ini));
			// The last one wins.
			assertTrue(read.get(read.size() - 1).endsWith(played.toLowerCase(Locale.ROOT) + ".w3mod"), read.toString());
			GameLanguage.useInGame(ini);
		}
		else {
			final DataSource data = WarsmashGdxMapScreen.parseDataSources(ini);
			assertEquals(played, text(data, TEXTS), "the texts");
			assertEquals(played, text(data, AssetPathFallback.find(data, SPEECH)), "the speech");
			assertEquals(played, text(GraphicsSettings.gameData(data, ini, GraphicsSet.REFORGED), SPEECH),
					"the speech in the Reforged graphics");
			data.close();
			assertEquals(played, GameLanguage.skinLanguage(), "the fonts of the skin");
		}
		assertEquals(played, DataFolderCheck.playedLanguage(ini), "Options");
		assertEquals(played, GameLanguage.effective(ini), "the lists of the launcher");
		assertEquals(played, GameLanguage.inGame(), "the map scripts");
		final War3Map opened = new War3Map(new com.etheller.warsmash.datasources.CompoundDataSource(
				java.util.Collections.emptyList()), this.map);
		assertEquals(played, text(opened, "war3map.wts"), "the texts of a map");
		opened.close();
		try (War3Campaign campaign = War3Campaign.open(this.campaign)) {
			assertEquals(played, campaign.getInfo().getName(), "a campaign file");
		}
		assertEquals(GameLanguage.archiveLocale(played), MPQArchive.getPreferredLocale(), "archives");
		LauncherLanguage.useData(ini);
		LauncherLanguage.use(LauncherLanguage.ENGLISH);
		assertEquals("enUS", LauncherLanguage.current());
		assertEquals(played.equals("enUS"), LauncherLanguage.dataSpeaksLauncherLanguage(), "the launcher's own texts");
	}

	@TestFactory
	List<DynamicTest> theLanguageOfTheDataIsTheOneOfEverything() {
		final List<DynamicTest> tests = new ArrayList<>();
		for (final Data kind : Data.values()) {
			for (final String code : LauncherLanguage.codes()) {
				for (final boolean english : new boolean[] { false, true }) {
					if (english && code.equals("enUS")) {
						continue;
					}
					tests.add(DynamicTest.dynamicTest(kind + " " + code + (english ? " and enUS" : ""), () -> {
						DataFolderCheck.resetMemory();
						final File folder = data(kind, code, english);
						final String own = english && (kind != Data.PACKAGE) ? "enUS" : code;
						check(kind, configuration(kind, folder, ""), own);
						check(kind, configuration(kind, folder, code), code);
						if (english) {
							check(kind, configuration(kind, folder, "enUS"), "enUS");
						}
						else if ((kind != Data.STORAGE) && !code.equals("jaJP")) {
							// Chosen for other data; this one does not hold it.
							check(kind, configuration(kind, folder, "jaJP"), code);
						}
					}));
				}
			}
		}
		return tests;
	}
}
