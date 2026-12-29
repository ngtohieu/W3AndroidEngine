package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.util.KeptBetweenGames;
import com.etheller.warsmash.util.StringBundle;

/** What is read again of a file read before, and that nobody sees what another reader did to its rows. */
class KeptTablesTest {
	private static final String PATH = "Units\\UnitData.slk";
	private static final String TEXTS = "Units\\HumanUnitFunc.txt";

	@TempDir
	Path game;
	@TempDir
	Path map;

	@BeforeEach
	void setUp() throws IOException {
		KeptBetweenGames.release();
		write(this.game, "UnitData.slk", slk("4"));
		write(this.game, "HumanUnitFunc.txt", "[hfoo]\nTip=one,two\nHotkey=\n[HFOO]\nTip=other\n");
	}

	private static void write(final Path folder, final String name, final String text) throws IOException {
		final Path file = folder.resolve("Units").resolve(name);
		Files.createDirectories(file.getParent());
		Files.write(file, text.getBytes(StandardCharsets.UTF_8));
	}

	private static String slk(final String prio) {
		return "ID;PWXL;N;E\r\nB;X2;Y2;D0\r\nC;Y1;X1;K\"unitID\"\r\nC;X2;K\"prio\"\r\nC;Y2;X1;K\"hfoo\"\r\nC;X2;K\""
				+ prio + "\"\r\nE\r\n";
	}

	private DataSource plain() {
		return new FolderDataSource(this.game);
	}

	private DataSource withMap() {
		return new CompoundDataSource(Arrays.asList(new FolderDataSource(this.game), new FolderDataSource(this.map)));
	}

	private static DataTable table(final DataSource data) throws IOException {
		// a value parsed anew is another list once these are gone
		HashedGameObject.releaseSharedValues();
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readSLK(data, PATH);
		return table;
	}

	private static DataTable texts(final DataSource data) throws IOException {
		HashedGameObject.releaseSharedValues();
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readTXT(data, TEXTS, "Units\\Missing.txt");
		return table;
	}

	@Test
	void theSameFileIsNotParsedAgain() throws IOException {
		assertSame(table(plain()).get("hfoo").getFieldAsList("prio"), table(plain()).get("hfoo").getFieldAsList("prio"));
		assertSame(texts(plain()).get("hfoo").getFieldAsList("Tip"), texts(plain()).get("hfoo").getFieldAsList("Tip"));
	}

	@Test
	void aChangeStaysInItsTable() throws IOException {
		final DataTable first = table(plain());
		final DataTable second = table(plain());
		first.get("hfoo").setField("prio", "9");
		first.get("hfoo").setField("added", "1");
		first.cloneUnit("hfoo", "hnew");
		for (final DataTable other : new DataTable[] { second, table(plain()) }) {
			assertEquals("4", other.get("hfoo").getField("prio"));
			assertFalse(other.get("hfoo").hasField("added"));
			assertEquals(1, other.keySet().size());
			assertSame(other, other.get("hfoo").parentTable);
		}
		final DataTable texts = texts(plain());
		texts.get("hfoo").setField("Hotkey", "F");
		assertTrue(texts(plain()).get("hfoo").isBlankField("Hotkey"));
		assertEquals("other", texts(plain()).get("HFOO").getField("Tip"));
	}

	@Test
	void aMapWithATableOfItsOwnHasThatOne() throws IOException {
		write(this.map, "UnitData.slk", slk("7"));
		write(this.map, "HumanUnitFunc.txt", "[hfoo]\nTip=the map's\n");
		assertEquals("4", table(plain()).get("hfoo").getField("prio"));
		assertEquals("7", table(withMap()).get("hfoo").getField("prio"));
		assertEquals("4", table(plain()).get("hfoo").getField("prio"));
		assertEquals("one,two", texts(plain()).get("hfoo").getField("Tip"));
		assertEquals("the map's", texts(withMap()).get("hfoo").getField("Tip"));
		assertEquals("one,two", texts(plain()).get("hfoo").getField("Tip"));
	}

	@Test
	void aFileChangedOnTheDiskIsReadAgain() throws IOException {
		assertEquals("4", table(plain()).get("hfoo").getField("prio"));
		write(this.game, "UnitData.slk", slk("5"));
		assertEquals("5", table(plain()).get("hfoo").getField("prio"));
	}

	@Test
	void aDamagedTableIsLeftOutEachTime() throws IOException {
		write(this.map, "UnitData.slk", "");
		for (int i = 0; i < 2; i++) {
			final DataTable table = new DataTable(StringBundle.EMPTY);
			assertFalse(table.readSLK(withMap(), PATH));
			assertEquals("4", table.get("hfoo").getField("prio"));
		}
		write(this.game, "UnitData.slk", "");
		assertThrows(IOException.class, () -> table(plain()));
		assertThrows(IOException.class, () -> table(plain()));
	}

	@Test
	void theyAreLetGoWhenTheMemoryRunsShort() throws IOException {
		final DataTable before = table(plain());
		KeptBetweenGames.release();
		assertNotSame(before.get("hfoo").getFieldAsList("prio"), table(plain()).get("hfoo").getFieldAsList("prio"));
	}
}
