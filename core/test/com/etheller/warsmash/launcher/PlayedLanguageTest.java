package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.DataTable;

/** Options name the language whose texts the engine reads, compared with what it does read. */
class PlayedLanguageTest {
	private static final String TEXTS = "ui/WorldEditGameStrings.txt";

	@TempDir
	File folder;

	@BeforeEach
	void forget() {
		DataFolderCheck.resetMemory();
	}

	/** Each file of texts holds the language it is in. */
	private void texts(final String path, final String language) throws IOException {
		final File file = new File(this.folder, path + TEXTS);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), language.getBytes(StandardCharsets.UTF_8));
	}

	private void write(final String path, final String text) throws IOException {
		final File file = new File(this.folder, path);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
	}

	private DataTable configuration(final String chosen) throws IOException {
		return table(DataFolderCheck.dataSourcesSection(DataFolderCheck.detect(this.folder), this.folder)
				+ (chosen.isEmpty() ? "" : "[Language]\nLocale=" + chosen + "\n"));
	}

	private static DataTable table(final String text) throws IOException {
		final DataTable ini = new DataTable(null);
		ini.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
		return ini;
	}

	private void assertShowsWhatIsRead(final DataTable ini, final String expected, final String... languages)
			throws IOException {
		final DataSource source = WarsmashGdxMapScreen.parseDataSources(ini);
		final java.io.ByteArrayOutputStream read = new java.io.ByteArrayOutputStream();
		try (java.io.InputStream in = source.getResourceAsStream(TEXTS.replace('/', '\\'))) {
			for (int b = in.read(); b != -1; b = in.read()) {
				read.write(b);
			}
		}
		source.close();
		assertEquals(expected, new String(read.toByteArray(), StandardCharsets.UTF_8));
		assertEquals(expected, DataFolderCheck.playedLanguage(ini));
		final List<String> playable = DataFolderCheck.playableLanguages(ini);
		assertEquals(Arrays.asList(languages), playable);
	}

	@Test
	void anUnpackedInstallWithoutEnglishIsPlayedInTheFirstOfItsLanguages() throws IOException {
		write("units/UnitData.slk", "x");
		texts("_locales/dede.w3mod/", "deDE");
		texts("_locales/frfr.w3mod/", "frFR");
		assertEquals(DataFolderCheck.Kind.LOCAL_FILES, DataFolderCheck.detect(this.folder));
		assertShowsWhatIsRead(configuration(""), "deDE", "deDE", "frFR");
		assertShowsWhatIsRead(configuration("frFR"), "frFR", "deDE", "frFR");
	}

	@Test
	void theConfigOfAnUnpackedInstallHasNoSayInWhatIsRead() throws IOException {
		write("units/UnitData.slk", "x");
		write("config.txt", "LANGID='deDE'\n");
		texts("_locales/dede.w3mod/", "deDE");
		texts("_locales/enus.w3mod/", "enUS");
		assertShowsWhatIsRead(configuration(""), "enUS", "enUS", "deDE");
	}

	@Test
	void aFolderWithALanguagePackIsPlayedInItsOwnLanguage() throws IOException {
		write("units/UnitData.slk", "x");
		write("w3-datapacker.txt", "locale=esES\n");
		texts("", "esES");
		texts("_locales/dede.w3mod/", "deDE");
		assertShowsWhatIsRead(configuration(""), "esES", "deDE", "esES");
		assertShowsWhatIsRead(configuration("deDE"), "deDE", "deDE", "esES");
	}

	/** The marker beside the manifest only names the tool and the number of files. */
	@Test
	void aPackageIsPlayedInTheLanguageItsManifestNames() throws IOException {
		write("units/UnitData.slk", "x");
		write(DataManifest.MANIFEST, "format=2\ntool=Packer 2\nlocale=esES\ngameVersion=1.27.1.7085\n");
		write(DataPackage.MARKER, "tool=Packer\nentries=5\n");
		texts("", "esES");
		texts("_locales/dede.w3mod/", "deDE");
		assertShowsWhatIsRead(configuration(""), "esES", "deDE", "esES");
	}

	@Test
	void aPackageIsOfTheVersionItsManifestNames() throws IOException {
		write(DataManifest.MANIFEST, "format=2\ntool=Packer 2\ngameVersion=1.27.1.7085\n");
		write(DataPackage.MARKER, "tool=Packer\nentries=5\n");
		assertEquals("1.27.1.7085", DataFolderCheck.folderGameVersion(this.folder));
		assertEquals("Packer 2", DataFolderCheck.packerTool(this.folder));
	}

	@Test
	void aChosenLanguageThatTheDataDoesNotHoldIsNotShown() throws IOException {
		write("units/UnitData.slk", "x");
		write("w3-datapacker.txt", "locale=esES\n");
		texts("", "esES");
		texts("_locales/dede.w3mod/", "deDE");
		// Chosen with other data; the first of the list was shown for it.
		assertShowsWhatIsRead(configuration("frFR"), "esES", "deDE", "esES");
	}

	@Test
	void anInstalledGameIsPlayedInTheLanguageItsConfigurationWasWrittenFor() throws IOException {
		write(".build.info", "Branch!STRING:0|Active!DEC:1|Build Key!HEX:16|Tags!STRING:0\n"
				+ "eu|1|0123456789abcdef|Windows deDE speech?:deDE text?\n");
		final DataTable ini = table(DataFolderCheck.dataSourcesSection(DataFolderCheck.Kind.CASC, this.folder));
		assertEquals("deDE", DataFolderCheck.playedLanguage(ini));
		// The player adds English in the game's own launcher; the sources stay as they were written.
		write(".build.info", "Branch!STRING:0|Active!DEC:1|Build Key!HEX:16|Tags!STRING:0\n"
				+ "eu|1|0123456789abcdef|Windows deDE speech?:deDE text?:enUS speech?:enUS text?\n");
		DataFolderCheck.resetMemory();
		assertEquals("deDE", DataFolderCheck.playedLanguage(ini));
		assertEquals(Arrays.asList("enUS", "deDE"), DataFolderCheck.playableLanguages(ini));
	}

	@Test
	void whatIsKnownOfAFolderDoesNotDependOnWhichKindIsAskedFirst() throws IOException {
		write("units/UnitData.slk", "x");
		texts("_locales/dede.w3mod/", "deDE");
		DataFolderCheck.locale(DataFolderCheck.Kind.FOLDER, this.folder);
		assertEquals("deDE", DataFolderCheck.locale(DataFolderCheck.Kind.LOCAL_FILES, this.folder));
	}
}
