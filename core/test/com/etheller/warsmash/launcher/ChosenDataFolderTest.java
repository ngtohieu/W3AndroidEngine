package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.units.DataTable;

/** The folders a player can choose for the game data without choosing the right one. */
class ChosenDataFolderTest {
	@TempDir
	File temp;

	private File file(final String path) throws IOException {
		final File file = new File(this.temp, path);
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), new byte[] { 1 });
		return file;
	}

	private File data(final String folder) throws IOException {
		file(folder + "/ui/WorldEditGameStrings.txt");
		file(folder + "/units/UnitData.slk");
		return new File(this.temp, folder);
	}

	@Test
	void theDataIsFoundFromTwoLevelsAboveOrBelowIt() throws IOException {
		final File data = data("a/b/data");
		file("a/b/data/war3mapimported/deep/x.blp");
		for (final String chosen : new String[] { "a", "a/b", "a/b/data", "a/b/data/units",
				"a/b/data/war3mapimported/deep" }) {
			assertEquals(data, DataFolderCheck.locate(new File(this.temp, chosen)), chosen);
		}
	}

	@Test
	void theDataInTheChosenFolderComesBeforeTheGameAroundIt() throws IOException {
		data("game");
		final File newer = data("game/extracted/new/data");
		assertEquals(newer, DataFolderCheck.locate(new File(this.temp, "game/extracted/new")));
		assertEquals(newer, DataFolderCheck.locate(new File(this.temp, "game/extracted")));
	}

	@Test
	void anEmptyOrMissingFolderHoldsNoData() {
		new File(this.temp, "a/b/empty").mkdirs();
		assertNull(DataFolderCheck.locate(new File(this.temp, "a/b/empty")));
		assertNull(DataFolderCheck.locate(new File(this.temp, "a/b/gone")));
		assertNull(GameImport.findOldGame(new File(this.temp, "a/b/empty")));
		assertNull(GameImport.findOldGame(new File(this.temp, "a/b/gone")));
		assertEquals(DataFolderCheck.Kind.NONE, DataFolderCheck.detect(new File(this.temp, "a/b/gone")));
	}

	@Test
	void whatAnImportHasBesideItsTargetIsNotTaken() throws IOException {
		data("games/data.importing");
		data("games/data.import-unpacking");
		data("games/data.import-replaced");
		assertNull(DataFolderCheck.locate(new File(this.temp, "games")));
		assertEquals(data("games/other"), DataFolderCheck.locate(new File(this.temp, "games")));
	}

	@Test
	void theNearestOldGameIsTakenAndTheFirstByNameOfSeveral() throws IOException {
		file("games/a/old/War3.mpq");
		assertEquals(new File(this.temp, "games/a/old"), GameImport.findOldGame(new File(this.temp, "games")));
		for (final String version : new String[] { "w1.27", "w1.24", "w1.26" }) {
			file("games/" + version + "/War3.mpq");
		}
		assertEquals(new File(this.temp, "games/w1.24"), GameImport.findOldGame(new File(this.temp, "games")));
	}

	@Test
	void aFolderOfAnOldGameLeadsToTheGame() throws IOException {
		file("w1.27/War3.mpq");
		new File(this.temp, "w1.27/Maps/FrozenThrone").mkdirs();
		assertEquals(new File(this.temp, "w1.27"), GameImport.findOldGame(new File(this.temp, "w1.27/Maps")));
		assertEquals(new File(this.temp, "w1.27"),
				GameImport.findOldGame(new File(this.temp, "w1.27/Maps/FrozenThrone")));
	}

	private static boolean holdsGame(final File folder) throws IOException {
		final DataTable ini = new DataTable(null);
		ini.readTXT(new ByteArrayInputStream(("[DataSources]\nCount=1\nType00=Folder\nPath00=\""
				+ folder.getAbsolutePath() + "\"\n").getBytes(StandardCharsets.UTF_8)), true);
		final DataSource source = WarsmashGdxMapScreen.parseDataSources(ini);
		try {
			return DataFolderCheck.holdsGame(source);
		}
		finally {
			source.close();
		}
	}

	@Test
	void dataThatWentAwayIsToldFromDataThatIsThere() throws IOException {
		final File data = data("data");
		assertTrue(holdsGame(data));
		DataPackage.deleteTree(data);
		assertFalse(holdsGame(data));
	}
}
