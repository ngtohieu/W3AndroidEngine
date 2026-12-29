package mpq;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.datasources.MpqDataSource;
import com.etheller.warsmash.datasources.SubdirDataSource;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapObjectData;
import com.etheller.warsmash.units.DataTable;

/** What the data source of an archive gives its callers, the same as a data folder gives them. */
class MpqDataSourceReadTest {
	private static MpqDataSource source(final byte[] archive) throws Exception {
		final SeekableInMemoryByteChannel channel = new SeekableInMemoryByteChannel(archive);
		return new MpqDataSource(new MPQArchive(channel), channel);
	}

	@Test
	void aReadFileStartsAtPositionZero() throws Exception {
		final byte[] content = "function main takes nothing returns nothing\nendfunction\n"
				.getBytes(StandardCharsets.UTF_8);
		final MPQArchiveTest.Builder builder = new MPQArchiveTest.Builder(16);
		builder.chain("war3map.j", 0, builder.file(content));
		final ByteBuffer read = source(builder.build(new byte[0])).read("war3map.j");
		assertEquals(0, read.position());
		assertEquals(content.length, read.remaining());
		final byte[] bytes = new byte[read.remaining()];
		read.get(bytes);
		assertArrayEquals(content, bytes);
	}

	/**
	 * A protected map whose (listfile) is stored PKWARE compressed with a dictionary size the decompressor refuses is
	 * an archive with no listfile: every file is still found by its name.
	 */
	@Test
	void aListfileThatDoesNotUnpackIsNone() throws Exception {
		final byte[] sector = { 0x08, 0x00, 0x09, 0x11, 0x22, 0x33, 0x44, 0x55 };
		final ByteBuffer stored = ByteBuffer.allocate(8 + sector.length).order(ByteOrder.LITTLE_ENDIAN);
		stored.putInt(8).putInt(8 + sector.length).put(sector);
		final MPQArchiveTest.Builder builder = new MPQArchiveTest.Builder(16);
		builder.chain("(listfile)", 0,
				builder.block(stored.array(), 100, BlockTable.FLAG_EXISTS | BlockTable.FLAG_COMPRESS));
		final byte[] info = { 1, 2, 3 };
		builder.chain("war3map.w3i", 0, builder.file(info));
		final MpqDataSource source = source(builder.build(new byte[0]));
		assertTrue(source.getListfile().isEmpty());
		assertTrue(source.has("war3map.w3i"));
		final ByteBuffer read = source.read("war3map.w3i");
		assertEquals(3, read.remaining());
	}

	/**
	 * A compressed block whose single sector is stored in more bytes than the file has is not compressed data: Storm
	 * copies the first bytes of the file's size and leaves the rest of the sector alone.
	 */
	@Test
	void aSectorStoredLargerThanTheFileIsCopiedRaw() throws Exception {
		final byte[] content = new byte[100];
		for (int i = 0; i < content.length; i++) {
			content[i] = (byte) (i + 1);
		}
		final byte[] stored = new byte[8 + 300];
		final ByteBuffer table = ByteBuffer.wrap(stored).order(ByteOrder.LITTLE_ENDIAN);
		table.putInt(8).putInt(stored.length);
		table.put(content);
		final MPQArchiveTest.Builder builder = new MPQArchiveTest.Builder(16);
		builder.chain("Decoy.mdx", 0,
				builder.block(stored, content.length, BlockTable.FLAG_EXISTS | BlockTable.FLAG_COMPRESS));
		final ByteBuffer read = source(builder.build(new byte[0])).read("Decoy.mdx");
		assertEquals(content.length, read.remaining());
		final byte[] bytes = new byte[read.remaining()];
		read.get(bytes);
		assertArrayEquals(content, bytes);
	}

	/** Protected maps have no (listfile): in every language the map opens and its files are found by their names. */
	@Test
	void aMapWithoutAListfileOpensInAnotherLanguage(@TempDir final Path temp) throws Exception {
		final MPQArchiveTest.Builder builder = new MPQArchiveTest.Builder(16);
		builder.chain("war3map.wts", 0, builder.file("STRING 1\n{\nObjective\n}\n".getBytes(StandardCharsets.UTF_8)));
		final byte[] bytes = builder.build(new byte[0]);
		final File file = temp.resolve("map.w3x").toFile();
		Files.write(file.toPath(), bytes);
		final Path game = Files.createDirectories(temp.resolve("game"));
		final DataTable ini = new DataTable(null);
		GameLanguage.apply(ini, "esES");
		GameLanguage.useInGame(ini);
		try {
			final War3Map map = new War3Map(new FolderDataSource(game), file);
			assertEquals("Objective", Warcraft3MapObjectData.loadWTS(map).get(1));
			assertTrue(map.getListfile().isEmpty());
			map.close();
		}
		finally {
			GameLanguage.useInGame(new DataTable(null));
		}
		assertTrue(source(bytes).getListfile().isEmpty());
		assertTrue(source(bytes).getListfile(path -> true).isEmpty());
		assertTrue(source(bytes).getListfileByExtension(".wts").isEmpty());
		assertTrue(new SubdirDataSource(source(bytes), "folder\\").getListfile().isEmpty());
	}

	private static MpqDataSource archive(final String listfile) throws Exception {
		final MPQArchiveTest.Builder builder = new MPQArchiveTest.Builder(16);
		builder.chain("Custom_V1\\a.txt", 0, builder.file(new byte[] { 'a' }));
		if (listfile != null) {
			builder.chain("(listfile)", 0, builder.file(listfile.getBytes(StandardCharsets.UTF_8)));
		}
		return source(builder.build(new byte[0]));
	}

	@Test
	void anArchiveThatHidesNamesMayHaveAnyFolder() throws Exception {
		for (final String listfile : new String[] { null, "war3map.j\r\n", "war3map.j\r\nCustom_V1\\b.txt" }) {
			final MpqDataSource archive = archive(listfile);
			assertTrue(archive.mayHaveFolder("Melee_V1\\"), listfile);
			assertArrayEquals(new byte[] { 'a' }, new SubdirDataSource(archive, "Custom_V1\\").read("a.txt").array());
		}
	}

	@Test
	void anArchiveThatNamesAllItsFilesKnowsItsFolders() throws Exception {
		final MpqDataSource archive = archive("custom_v1/A.txt\r\nCustom_V1\\a.txt\r\ngone.txt");
		assertTrue(archive.mayHaveFolder("Custom_V1\\"));
		assertFalse(archive.mayHaveFolder("Melee_V1\\"));
	}
}
