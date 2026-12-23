package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.datasources.MpqDataSource;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapObjectData;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestArchive;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.util.StringBundle;

import mpq.HashLookup;
import mpq.MPQArchive;
import mpq.util.Cryption;

/** Archives as map protectors leave them: only the file that does not read is refused, not the map around it. */
class DamagedMapTest {
	private static final int EXISTS = 0x80000000;
	private static final int IMPLODE = 0x100;
	private static final int COMPRESS = 0x200;

	@TempDir
	Path temp;
	private DataSource game;

	@BeforeEach
	void gameData() throws IOException {
		final Path data = Files.createDirectories(this.temp.resolve("data"));
		Files.createDirectories(data.resolve("Maps"));
		Files.createDirectories(data.resolve("Units"));
		Files.write(data.resolve("Units/UnitData.slk"), text("the game's"));
		this.game = new FolderDataSource(data);
	}

	@AfterEach
	void englishAgain() {
		GameLanguage.useInGame(new DataTable(null));
	}

	private static byte[] text(final String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	/** The files of a map, the damaged ones made by {@link #damage}. */
	static Map<String, byte[]> files() throws IOException {
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3map.w3i", MapDownloadsTest.information());
		files.put("war3map.j", text("function main takes nothing returns nothing\nendfunction\n"));
		files.put("war3map.wts", text("STRING 1\n{\nHello\n}\n"));
		files.put("war3map.doo", text("W3do"));
		files.put("war3mapUnits.doo", text("W3do"));
		files.put("war3mapMisc.txt", text("[Misc]\nFoo=1\n"));
		files.put("Units\\UnitData.slk", text("the map's"));
		return files;
	}

	/** Changes one number of the block table entry of a file: 0 position, 1 stored size, 2 size, 3 flags. */
	private static byte[] damage(final byte[] archive, final String name, final int field, final int value) {
		final ByteBuffer bytes = ByteBuffer.wrap(archive).order(ByteOrder.LITTLE_ENDIAN);
		final byte[] hashes = Arrays.copyOfRange(archive, bytes.getInt(16),
				bytes.getInt(16) + (bytes.getInt(24) * 16));
		final byte[] blocks = Arrays.copyOfRange(archive, bytes.getInt(20),
				bytes.getInt(20) + (bytes.getInt(28) * 16));
		Cryption.decryptData(ByteBuffer.wrap(hashes), ByteBuffer.wrap(hashes), Cryption.KEY_HASH_TABLE);
		Cryption.decryptData(ByteBuffer.wrap(blocks), ByteBuffer.wrap(blocks), Cryption.KEY_BLOCK_TABLE);
		final HashLookup lookup = new HashLookup(name);
		final ByteBuffer hashTable = ByteBuffer.wrap(hashes).order(ByteOrder.LITTLE_ENDIAN);
		int entry = -1;
		for (int i = 0; i < hashes.length; i += 16) {
			if ((hashTable.getLong(i) == lookup.hash) && (hashTable.getInt(i + 12) >= 0)) {
				entry = hashTable.getInt(i + 12);
			}
		}
		assertTrue(entry >= 0, name);
		ByteBuffer.wrap(blocks).order(ByteOrder.LITTLE_ENDIAN).putInt((entry * 16) + (field * 4), value);
		Cryption.encryptData(ByteBuffer.wrap(blocks), ByteBuffer.wrap(blocks), Cryption.KEY_BLOCK_TABLE);
		System.arraycopy(blocks, 0, archive, bytes.getInt(20), blocks.length);
		return archive;
	}

	private static byte[] outside(final byte[] archive, final String name) {
		return damage(archive, name, 0, 0x7000_0000);
	}

	private War3Map open(final byte[] archive) throws IOException {
		final File file = this.temp.resolve("map.w3x").toFile();
		Files.write(file.toPath(), archive);
		return new War3Map(this.game, file);
	}

	private void assertListed(final byte[] archive) throws IOException {
		Files.write(this.temp.resolve("data/Maps/a.w3x"), archive);
		final MapListCache.Listing listing = MapListCache
				.scan(new FolderDataSource(this.temp.resolve("data")));
		assertEquals(1, listing.maps.size(), "the map is listed, skipped: " + listing.skipped.size());
	}

	private static MpqDataSource archive(final byte[] bytes) throws Exception {
		final SeekableInMemoryByteChannel channel = new SeekableInMemoryByteChannel(bytes);
		return new MpqDataSource(new MPQArchive(channel), channel);
	}

	@Test
	void wrongSizesInEntriesNoNameLeadsToChangeNothing() throws Exception {
		final Map<String, byte[]> files = files();
		files.put("unused", text("x"));
		final byte[] archive = TestArchive.archive(files);
		for (int field = 0; field < 3; field++) {
			for (final int value : new int[] { -1, Integer.MIN_VALUE, Integer.MAX_VALUE }) {
				assertListed(damage(archive.clone(), "unused", field, value));
			}
		}
		assertListed(damage(archive.clone(), "unused", 3, EXISTS | COMPRESS | IMPLODE));
	}

	@Test
	void aBrokenListfileIsAnArchiveWithoutOne() throws Exception {
		final byte[] archive = TestArchive.archive(files());
		final byte[][] broken = { damage(archive.clone(), "(listfile)", 1, -1),
				damage(archive.clone(), "(listfile)", 2, -1), damage(archive.clone(), "(listfile)", 2, 0x7FFFFFFF),
				damage(archive.clone(), "(listfile)", 3, EXISTS | COMPRESS | IMPLODE),
				outside(archive.clone(), "(listfile)") };
		for (int i = 0; i < broken.length; i++) {
			assertTrue(archive(broken[i]).getListfile().isEmpty(), "damage " + i);
			assertListed(broken[i]);
		}
	}

	@Test
	void aMapWithoutAListfileOpensInEveryLanguage() throws Exception {
		final byte[] archive = damage(TestArchive.archive(files()), "(listfile)", 3, 0);
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		GameLanguage.apply(ini, "deDE");
		GameLanguage.useInGame(ini);
		assertListed(archive);
	}

	@Test
	void aBrokenAttributesFileIsNotRead() throws Exception {
		final Map<String, byte[]> files = files();
		files.put("(attributes)", new byte[] { 100, 0, 0, 0, 7, 0, 0, 0 });
		final byte[] archive = TestArchive.archive(files);
		assertListed(archive.clone());
		assertListed(damage(archive.clone(), "(attributes)", 2, -1));
		assertListed(outside(archive.clone(), "(attributes)"));
	}

	@Test
	void theArchiveSizeOfTheHeaderIsNotTrusted() throws Exception {
		for (final int size : new int[] { 0, 1, -1, 0x7FFFFFFF }) {
			final byte[] archive = TestArchive.archive(files());
			ByteBuffer.wrap(archive).order(ByteOrder.LITTLE_ENDIAN).putInt(8, size);
			assertListed(archive);
		}
	}

	@Test
	void hashEntriesThatPointNowhereAreSkipped() throws Exception {
		final byte[] archive = TestArchive.archive(files());
		final ByteBuffer bytes = ByteBuffer.wrap(archive).order(ByteOrder.LITTLE_ENDIAN);
		final int from = bytes.getInt(16);
		final byte[] hashes = Arrays.copyOfRange(archive, from, from + (bytes.getInt(24) * 16));
		Cryption.decryptData(ByteBuffer.wrap(hashes), ByteBuffer.wrap(hashes), Cryption.KEY_HASH_TABLE);
		final ByteBuffer table = ByteBuffer.wrap(hashes).order(ByteOrder.LITTLE_ENDIAN);
		int filled = 0;
		for (int i = 0; i < hashes.length; i += 16) {
			if (table.getInt(i + 12) == -1) {
				table.putLong(i, 0x1234_5678_9ABCL + i).putInt(i + 12, 5000 + (i * 977));
				filled++;
			}
		}
		assertTrue(filled > 0);
		Cryption.encryptData(ByteBuffer.wrap(hashes), ByteBuffer.wrap(hashes), Cryption.KEY_HASH_TABLE);
		System.arraycopy(hashes, 0, archive, from, hashes.length);
		assertListed(archive);
		assertFalse(archive(archive).has("no such file"));
	}

	/** The real header claims more blocks than the file has room for, after one that only looks like a header. */
	@Test
	void aBlockCountPastTheEndOfTheFileStillFindsTheRealHeader() throws Exception {
		for (final int count : new int[] { 100, 1 << 19, 0x0FFF_FFFF, 0x7FFF_FFFF, -1 }) {
			final byte[] real = TestArchive.archive(files());
			ByteBuffer.wrap(real).order(ByteOrder.LITTLE_ENDIAN).putInt(28, count);
			assertListed(real);

			final byte[] archive = new byte[512 + real.length];
			ByteBuffer.wrap(archive).order(ByteOrder.LITTLE_ENDIAN).put(new byte[] { 'M', 'P', 'Q', 0x1a })
					.putInt(32).putInt(77).putShort((short) 0).putShort((short) 3).putInt(0x7000_0000)
					.putInt(0x7000_1000).putInt(64).putInt(5);
			System.arraycopy(real, 0, archive, 512, real.length);
			assertListed(archive);
		}
	}

	@Test
	void aTableTheFileHasNoRoomForIsNotHeldInMemory() throws Exception {
		final byte[] archive = TestArchive.archive(files());
		ByteBuffer.wrap(archive).order(ByteOrder.LITTLE_ENDIAN).putInt(28, 1 << 20);
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory
				.getThreadMXBean();
		archive(archive.clone());
		final long id = Thread.currentThread().getId();
		final long before = threads.getThreadAllocatedBytes(id);
		archive(archive);
		final long used = threads.getThreadAllocatedBytes(id) - before;
		assertTrue(used < (1 << 20), used + " bytes for an archive of " + archive.length);
	}

	@Test
	void stringsThatDoNotReadLeaveTheMapWithoutThem() throws Exception {
		final byte[] archive = outside(TestArchive.archive(files()), "war3map.wts");
		assertListed(archive);
		final War3Map map = open(archive);
		assertEquals(WTS.DO_NOTHING, Warcraft3MapObjectData.loadWTS(map));
		map.close();
	}

	@Test
	void placedObjectsThatDoNotReadLeaveTheMapWithoutThem() throws Exception {
		final byte[] archive = TestArchive.archive(files());
		// a table that claims more than follows, once outside the archive and once cut short inside
		final Map<String, byte[]> cut = files();
		final byte[] header = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).put(text("W3do")).putInt(8)
				.putInt(11).putInt(1000).array();
		cut.put("war3map.doo", header);
		cut.put("war3mapUnits.doo", header);
		for (final byte[] damaged : new byte[][] {
				outside(outside(archive, "war3map.doo"), "war3mapUnits.doo"), TestArchive.archive(cut) }) {
			final War3Map map = open(damaged);
			final War3MapW3i information = map.readMapInformation();
			assertTrue(map.readDoodads(information).getDoodads().isEmpty());
			assertTrue(map.readUnits(information).getUnits().isEmpty());
			map.close();
		}
	}

	@Test
	void theGamesOwnFileStandsInForOneOfTheMapThatDoesNotRead() throws Exception {
		final byte[] archive = TestArchive.archive(files());
		final War3Map good = open(archive);
		assertEquals("the map's", read(good, "Units\\UnitData.slk"));
		good.close();
		final War3Map map = open(outside(archive, "Units\\UnitData.slk"));
		assertEquals("the game's", read(map, "Units\\UnitData.slk"));
		assertEquals("the game's", new String(map.read("Units\\UnitData.slk").array(), StandardCharsets.UTF_8));
		map.close();
	}

	/** A table whose second sector lies outside: read as a stream, its first rows were taken before the failure. */
	@Test
	void aTableThatReadsOnlyInPartIsRefusedWhole() throws Exception {
		final Map<String, byte[]> files = files();
		final byte[] rows = new byte[20_000];
		Arrays.fill(rows, (byte) 'a');
		files.put("Units\\UnitData.slk", rows);
		final byte[] archive = TestArchive.archive(files);
		// stored in sectors of 4096 bytes that end where the archive does
		damage(archive, "Units\\UnitData.slk", 3, EXISTS);
		damage(archive, "Units\\UnitData.slk", 0, archive.length - 5000);
		final War3Map map = open(archive);
		assertEquals("the game's", read(map, "Units\\UnitData.slk"));
		map.close();
	}

	@Test
	void theFilesNoMapStartsWithoutAreNamed() throws Exception {
		final Map<String, byte[]> files = files();
		files.put("war3map.w3e", text("W3E!"));
		final byte[] archive = TestArchive.archive(files);
		for (final String name : new String[] { "war3map.w3i", "war3map.w3e" }) {
			final War3Map map = open(outside(archive.clone(), name));
			final IOException refused = assertThrows(IOException.class, () -> {
				map.readMapInformation();
				map.readEnvironment();
			});
			assertTrue(refused.getMessage().contains(name), refused.getMessage());
			map.close();
		}
	}

	private static byte[] pathing(final String magic, final int columns, final int rows, final int cells) {
		return ByteBuffer.allocate(16 + cells).order(ByteOrder.LITTLE_ENDIAN).put(text(magic)).putInt(0).putInt(columns)
				.putInt(rows).array();
	}

	private War3MapWpm pathingOf(final byte[] archive) throws IOException {
		final War3Map map = open(archive);
		try {
			return map.readPathing();
		}
		finally {
			map.close();
		}
	}

	@Test
	void aPathingFileThatDoesNotReadIsLeftToTheTerrain() throws Exception {
		final Map<String, byte[]> files = files();
		files.put("war3map.wpm", pathing("MP3W", 4, 8, 32));
		final byte[] archive = TestArchive.archive(files);
		assertEquals(32, pathingOf(archive).getPathing().length);
		assertNull(pathingOf(outside(archive, "war3map.wpm")));
		for (final byte[] damaged : new byte[][] { pathing("XXXX", 4, 8, 32), pathing("MP3W", 4, 8, 31),
				pathing("MP3W", 0, 8, 32), pathing("MP3W", -4, -8, 32), pathing("MP3W", 0x10000, 0x10000, 32),
				text("MP3W") }) {
			files.put("war3map.wpm", damaged);
			assertNull(pathingOf(TestArchive.archive(files)));
		}
	}

	private static String read(final DataSource data, final String path) throws IOException {
		try (InputStream stream = data.getResourceAsStream(path)) {
			assertNotNull(stream);
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
