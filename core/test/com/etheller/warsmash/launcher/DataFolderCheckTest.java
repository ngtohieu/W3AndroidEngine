package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.units.DataTable;

class DataFolderCheckTest {
	@TempDir
	File folder;

	private void buildInfo(final String tags) throws IOException {
		Files.write(new File(this.folder, ".build.info").toPath(),
				("Branch!STRING:0|Tags!STRING:0|Version!STRING:0\nus|" + tags + "|1.32.10\n")
						.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void anInstallInAnotherLanguageReadsItsOwnLocaleLayer() throws IOException {
		buildInfo("Windows x86_64 ruRU? ruRU speech?:ruRU text?");
		assertEquals(Arrays.asList("ruRU"), DataFolderCheck.cascLocales(this.folder));
		assertEquals("war3.w3mod,war3.w3mod\\_deprecated.w3mod,war3.w3mod\\_locales\\ruru.w3mod",
				DataFolderCheck.cascPrefixes(this.folder));
	}

	@Test
	void anInstallWithSeveralLanguagesListsAllOfThem() throws IOException {
		buildInfo("Windows enUS? deDE? enUS speech?:enUS text?:deDE text?");
		assertEquals(Arrays.asList("enUS", "deDE"), DataFolderCheck.cascLocales(this.folder));
	}

	@Test
	void theLanguageOfTheDeviceDoesNotPickTheGameLanguage() throws IOException {
		buildInfo("Windows deDE? enUS? frFR? deDE speech?:deDE text?:deDE");
		final java.util.Locale before = java.util.Locale.getDefault();
		try {
			java.util.Locale.setDefault(java.util.Locale.FRANCE);
			assertEquals("enUS", DataFolderCheck.cascLocale(this.folder));
		}
		finally {
			java.util.Locale.setDefault(before);
		}
	}

	@Test
	void anInstallWithoutEnglishReadsTheFirstLanguageItLists() throws IOException {
		buildInfo("Windows deDE? frFR? deDE speech?:deDE text?:frFR text?");
		assertEquals("deDE", DataFolderCheck.cascLocale(this.folder));
	}

	@Test
	void anInstallThatNamesNoLanguageIsEnglish() throws IOException {
		buildInfo("Windows x86_64");
		assertEquals("war3.w3mod,war3.w3mod\\_deprecated.w3mod,war3.w3mod\\_locales\\enus.w3mod",
				DataFolderCheck.cascPrefixes(this.folder));
	}

	@Test
	void anInstallListsTheLanguagesOfItsTags() throws IOException {
		buildInfo("Windows enUS? deDE? enUS speech?:enUS text?:deDE text?");
		assertEquals(Arrays.asList("enUS", "deDE"), DataFolderCheck.locales(DataFolderCheck.Kind.CASC, this.folder));
	}

	@Test
	void anExtractedFolderListsTheLanguageFoldersThatHoldText() throws IOException {
		for (final String layer : new String[] { "enus", "eses" }) {
			final File ui = new File(this.folder, "_locales/" + layer + ".w3mod/ui");
			ui.mkdirs();
			Files.write(new File(ui, "WorldEditGameStrings.txt").toPath(), new byte[] { 1 });
		}
		new File(this.folder, "_locales/frfr.w3mod").mkdirs();
		assertEquals(Arrays.asList("enUS", "esES"), DataFolderCheck.locales(DataFolderCheck.Kind.FOLDER, this.folder));
	}

	@Test
	void anExtractedFolderKeepsItsOwnLanguageBesideTheAddedPacks() throws IOException {
		Files.write(new File(this.folder, "w3-datapacker.txt").toPath(), "locale=enUS\n".getBytes(StandardCharsets.UTF_8));
		final File ui = new File(this.folder, "_locales/eses.w3mod/ui");
		ui.mkdirs();
		Files.write(new File(ui, "WorldEditGameStrings.txt").toPath(), new byte[] { 1 });
		assertEquals(Arrays.asList("enUS", "esES"), DataFolderCheck.locales(DataFolderCheck.Kind.FOLDER, this.folder));
	}

	private void pack(final String layer) throws IOException {
		final File ui = new File(this.folder, "_locales/" + layer + ".w3mod/ui");
		ui.mkdirs();
		Files.write(new File(ui, "WorldEditGameStrings.txt").toPath(), new byte[] { 1 });
	}

	@Test
	void aFolderWithoutMarkerKeepsEnglishBesideAnAddedPack() throws IOException {
		pack("eses");
		assertEquals("enUS", DataFolderCheck.locale(DataFolderCheck.Kind.FOLDER, this.folder));
		assertEquals(Arrays.asList("enUS", "esES"), DataFolderCheck.locales(DataFolderCheck.Kind.FOLDER, this.folder));
	}

	@Test
	void aFolderWithoutMarkerReadsItsLanguageFromTheConfig() throws IOException {
		Files.write(new File(this.folder, "config.txt").toPath(), "LANGID='deDE'\n".getBytes(StandardCharsets.UTF_8));
		pack("eses");
		assertEquals("deDE", DataFolderCheck.locale(DataFolderCheck.Kind.FOLDER, this.folder));
		assertEquals(Arrays.asList("deDE", "esES"), DataFolderCheck.locales(DataFolderCheck.Kind.FOLDER, this.folder));
	}

	@Test
	void aFolderWithoutLanguagePacksOrMarkerHasNoKnownLanguage() {
		assertEquals("", DataFolderCheck.locale(DataFolderCheck.Kind.FOLDER, this.folder));
	}

	@Test
	void aLocalFilesInstallTakesItsLanguageFromItsLocaleLayer() throws IOException {
		pack("eses");
		assertEquals("esES", DataFolderCheck.locale(DataFolderCheck.Kind.LOCAL_FILES, this.folder));
	}

	private String playedIn(final DataFolderCheck.Kind kind) throws IOException {
		final DataTable ini = new DataTable(null);
		ini.readTXT(new java.io.ByteArrayInputStream(
				DataFolderCheck.dataSourcesSection(kind, this.folder).getBytes(StandardCharsets.UTF_8)), true);
		return GameLanguage.effective(ini);
	}

	private void gameFile(final String path) throws IOException {
		final File file = new File(this.folder, path);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), new byte[] { 1 });
	}

	@Test
	void aFolderOfTwoLanguagesIsPlayedInTheOneTheOptionsShow() throws IOException {
		gameFile("ui/WorldEditGameStrings.txt");
		gameFile("units/UnitData.slk");
		Files.write(new File(this.folder, "config.txt").toPath(), "LANGID='esES'\n".getBytes(StandardCharsets.UTF_8));
		pack("enus");
		assertEquals("esES", DataFolderCheck.locale(DataFolderCheck.Kind.FOLDER, this.folder));
		assertEquals("esES", playedIn(DataFolderCheck.Kind.FOLDER));
	}

	@Test
	void aLocalFilesInstallOfTwoLanguagesIsPlayedInTheOneTheOptionsShow() throws IOException {
		gameFile("units/UnitData.slk");
		pack("dede");
		pack("eses");
		// the launchers ask as for any folder
		assertEquals("deDE", DataFolderCheck.locale(DataFolderCheck.Kind.FOLDER, this.folder));
		assertEquals(Arrays.asList("deDE", "esES"), DataFolderCheck.locales(DataFolderCheck.Kind.FOLDER, this.folder));
		assertEquals("deDE", playedIn(DataFolderCheck.Kind.LOCAL_FILES));
	}

	@Test
	void anInstallIsPlayedInTheLanguageOfItsPrefixes() throws IOException {
		buildInfo("Windows x86_64 deDE? deDE speech?:deDE text?:Windows x86_64 frFR? frFR speech?:frFR text?");
		assertEquals("deDE", DataFolderCheck.locale(DataFolderCheck.Kind.CASC, this.folder));
		assertEquals("deDE", playedIn(DataFolderCheck.Kind.CASC));
	}

	private void buildInfoRows(final String... rows) throws IOException {
		Files.write(new File(this.folder, ".build.info").toPath(),
				("Branch!STRING:0|Active!DEC:1|Tags!STRING:0|Version!STRING:0\n" + String.join("\n", rows) + "\n")
						.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void theTableLayoutIsNotWrittenToTheConfiguration() throws IOException {
		for (final String version : new String[] { "1.30.4.11274", "1.31.1.12164", "1.32.10.19151" }) {
			buildInfoRows("eu|1|Windows EU? enUS speech?:Windows EU? enUS text?|" + version);
			assertEquals(false, DataFolderCheck.dataSourcesSection(DataFolderCheck.Kind.CASC, this.folder)
					.contains("OldFormat"), version);
		}
	}

	@Test
	void aBuildInfoWithoutAVersionIsNotUnsupported() throws IOException {
		assertEquals(false, DataFolderCheck.isUnsupportedCasc(this.folder));
		buildInfoRows("us|1|Windows enUS?|unknown");
		assertEquals(false, DataFolderCheck.isUnsupportedCasc(this.folder));
	}

	@Test
	void versionsBeforeTheFirstSupportedOneAreUnsupported() {
		assertEquals(false, DataFolderCheck.isUnsupportedCascVersion("1.30.4.11274"));
		assertEquals(false, DataFolderCheck.isUnsupportedCascVersion("version 1.30.4.11274"));
		assertEquals(true, DataFolderCheck.isUnsupportedCascVersion("1.29.2.9231"));
		assertEquals(false, DataFolderCheck.isUnsupportedCascVersion("1.31.1.12164"));
		assertEquals(false, DataFolderCheck.isUnsupportedCascVersion("version 1.32.10.19151"));
		assertEquals(false, DataFolderCheck.isUnsupportedCascVersion("3.0.1.23456"));
		assertEquals(false, DataFolderCheck.isUnsupportedCascVersion(""));
		assertEquals(false, DataFolderCheck.isUnsupportedCascVersion(null));
	}

	/** The engine reads the Classic files of 1.30 from the folders its storage names like the old archives. */
	@Test
	void version130IsPlayedWhereItIs() throws IOException {
		buildInfoRows("eu|1|Windows EU? enUS speech?:Windows EU? enUS text?|1.30.4.11274");
		assertEquals(false, DataFolderCheck.isUnsupportedCasc(this.folder));
		assertEquals(Arrays.asList(), DataContentCheck.check(DataFolderCheck.Kind.CASC, this.folder));
		buildInfoRows("eu|1|Windows EU? enUS speech?:Windows EU? enUS text?|1.29.2.9231");
		assertEquals(Arrays.asList(DataContentCheck.Problem.UNSUPPORTED_VERSION),
				DataContentCheck.check(DataFolderCheck.Kind.CASC, this.folder));
	}

	/** 1.30 has its melee maps beside the storage, not in it. */
	@Test
	void theFolderOfA130InstallWithMapsIsASourceToo() throws IOException {
		assertEquals(true, new File(this.folder, "Maps").mkdirs());
		buildInfoRows("eu|1|Windows EU? enUS text?|1.30.4.11274");
		final String section = DataFolderCheck.dataSourcesSection(DataFolderCheck.Kind.CASC, this.folder);
		assertEquals(true, section.contains("Count=2\n"));
		assertEquals(true, section.contains("Type01=Folder\nPath01=\"" + this.folder.getAbsolutePath() + "\""));
		buildInfoRows("eu|1|Windows EU? enUS text?|1.31.1.12164");
		assertEquals(true, DataFolderCheck.dataSourcesSection(DataFolderCheck.Kind.CASC, this.folder).contains("Count=1\n"));
	}

	private void installLayout(final boolean config) throws IOException {
		final String key = "7c45731c22f6bf4ff30035ab9d905745";
		Files.write(new File(this.folder, ".build.info").toPath(),
				("Branch!STRING:0|Active!DEC:1|Build Key!HEX:16|CDN Path!STRING:0|Tags!STRING:0|Version!STRING:0\n"
						+ "eu|1|" + key + "|tpr/war3|Windows enUS|1.31.1.12164\n").getBytes(StandardCharsets.UTF_8));
		final File data = new File(this.folder, "Data/data");
		data.mkdirs();
		Files.write(new File(data, "0000000001.idx").toPath(), new byte[] { 1 });
		Files.write(new File(data, "data.000").toPath(), new byte[] { 1 });
		if (config) {
			final File file = new File(this.folder, "Data/config/7c/45/" + key);
			file.getParentFile().mkdirs();
			Files.write(file.toPath(), new byte[] { 1 });
		}
	}

	@Test
	void anInstallWithItsBuildConfigurationIsMountable() throws IOException {
		installLayout(true);
		assertEquals(null, DataFolderCheck.missingCascFile(this.folder));
		assertEquals(DataFolderCheck.Kind.CASC, DataFolderCheck.detect(this.folder));
	}

	/** An index whose entries point at the archives of these numbers, the last one an entry that names no data. */
	private void index(final String name, final int... archives) throws IOException {
		final int entry = 9 + 5 + 4;
		final ByteBuffer file = ByteBuffer.allocate(32 + 8 + (archives.length * entry)).order(ByteOrder.LITTLE_ENDIAN);
		file.putInt(16).putInt(0).putShort((short) 7).put((byte) 0).put((byte) 0).put((byte) 4).put((byte) 5).put((byte) 9)
				.put((byte) 30).putLong(1L << 40);
		file.position(32);
		file.putInt(archives.length * entry).putInt(0);
		for (int i = 0; i < archives.length; i++) {
			file.put(new byte[] { (byte) i, 0, 0, 0, 0, 0, 0, 0, 0 });
			final long offset = ((long) archives[i] << 30) + 1000;
			for (int shift = 32; shift >= 0; shift -= 8) {
				file.put((byte) (offset >>> shift));
			}
			file.putInt(i == (archives.length - 1) ? 0 : 500);
		}
		Files.write(new File(this.folder, "Data/data/" + name + ".idx").toPath(), file.array());
	}

	private void archive(final String name) throws IOException {
		Files.write(new File(this.folder, "Data/data/" + name).toPath(), new byte[] { 1 });
	}

	@Test
	void anInstallWithoutAllItsArchivesIsToldIncomplete() throws Exception {
		installLayout(true);
		index("0000000001", 0, 7, 9);
		index("000000000a", 0, 1, 2, 12, 9);
		index("0f00000001", 3, 4, 9);
		for (final String name : new String[] { "data.001", "data.002", "data.003", "data.004", "data.012" }) {
			archive(name);
		}
		assertEquals(Arrays.asList(), DataFolderCheck.missingArchives(this.folder));

		Files.delete(new File(this.folder, "Data/data/data.012").toPath());
		Files.delete(new File(this.folder, "Data/data/data.002").toPath());
		assertEquals(DataFolderCheck.Kind.CASC, DataFolderCheck.detect(this.folder));
		assertEquals(Arrays.asList("data.002", "data.012"), DataFolderCheck.missingArchives(this.folder));
		assertIncomplete("data.002, data.012", "1.31.1.12164");

		for (final String name : new String[] { "data.000", "data.001" }) {
			Files.delete(new File(this.folder, "Data/data/" + name).toPath());
		}
		assertEquals(DataFolderCheck.Kind.NONE, DataFolderCheck.detect(this.folder));
		assertIncomplete("data.000, data.001, data.002, …", "1.31.1.12164");
	}

	private void assertIncomplete(final String archives, final String version) throws Exception {
		final GameSetup.Found found = new PackerSetup().inspect(this.folder);
		assertEquals(true, found.blocked());
		assertEquals(version, found.gameVersion);
		assertEquals(Arrays.asList("setup_problem_incomplete " + archives), GameSetupText.blockedLines(found.problems,
				(name, arguments) -> name + " " + arguments[0]));
	}

	@Test
	void aFolderThatIsNoInstallLacksNoArchives() throws IOException {
		assertEquals(Arrays.asList(), DataFolderCheck.missingArchives(this.folder));
		assertEquals(false, DataFolderCheck.lacksFirstArchive(this.folder));
	}

	@Test
	void anInstallWithoutItsBuildConfigurationNamesTheMissingFile() throws IOException {
		installLayout(false);
		assertEquals("Data/config/7c/45/7c45731c22f6bf4ff30035ab9d905745", DataFolderCheck.missingCascFile(this.folder));
		assertEquals(DataFolderCheck.Kind.NONE, DataFolderCheck.detect(this.folder));
	}
}
