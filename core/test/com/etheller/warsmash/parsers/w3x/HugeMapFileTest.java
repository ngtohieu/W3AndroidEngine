package com.etheller.warsmash.parsers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.FolderDataSource;

import mpq.HashLookup;
import mpq.util.Cryption;

/** Map files of more bytes than an int counts; the files are sparse, so they take no room on the disk. */
class HugeMapFileTest {
	private static final long GB = 1L << 30;
	private static final String[] NAMES = { "war3map.j", "imported.bin" };

	@TempDir
	Path folder;

	private static byte[] content(final int number) {
		final byte[] bytes = new byte[5000];
		Arrays.fill(bytes, (byte) (number + 1));
		System.arraycopy(NAMES[number].getBytes(StandardCharsets.UTF_8), 0, bytes, 0, NAMES[number].length());
		return bytes;
	}

	/** @param places where the files are, then the tables, all from the start of the archive */
	private File map(final long archive, final int version, final long... places) throws IOException {
		final File file = this.folder.resolve("Huge.w3x").toFile();
		final int entries = 16;
		final ByteBuffer hashes = ByteBuffer.allocate(entries * 16).order(ByteOrder.LITTLE_ENDIAN);
		for (int i = 0; i < entries * 4; i++) {
			hashes.putInt(i * 4, -1);
		}
		final ByteBuffer blocks = ByteBuffer.allocate(NAMES.length * 16).order(ByteOrder.LITTLE_ENDIAN);
		final ByteBuffer high = ByteBuffer.allocate(NAMES.length * 2).order(ByteOrder.LITTLE_ENDIAN);
		final long tables = places[NAMES.length];
		try (RandomAccessFile out = new RandomAccessFile(file, "rw")) {
			for (int i = 0; i < NAMES.length; i++) {
				final byte[] content = content(i);
				out.seek(archive + places[i]);
				out.write(content);
				blocks.putInt((int) places[i]).putInt(content.length).putInt(content.length).putInt(0x80000000);
				high.putShort((short) (places[i] >>> 32));
				final HashLookup name = new HashLookup(NAMES[i]);
				int slot = name.index & (entries - 1);
				while (hashes.getInt((slot * 16) + 12) != -1) {
					slot = (slot + 1) & (entries - 1);
				}
				hashes.putLong(slot * 16, name.hash).putInt((slot * 16) + 8, 0).putInt((slot * 16) + 12, i);
			}
			final ByteBuffer hashPlain = ByteBuffer.wrap(hashes.array());
			final ByteBuffer blockPlain = ByteBuffer.wrap(blocks.array());
			Cryption.encryptData(hashPlain, hashPlain, Cryption.KEY_HASH_TABLE);
			Cryption.encryptData(blockPlain, blockPlain, Cryption.KEY_BLOCK_TABLE);
			out.seek(archive + tables);
			out.write(hashes.array());
			out.write(blocks.array());
			out.write(high.array());
			final long blockTable = tables + hashes.capacity();
			final ByteBuffer header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
			header.put(new byte[] { 'M', 'P', 'Q', 0x1a }).putInt(version == 0 ? 32 : 44)
					.putInt((int) (blockTable + blocks.capacity())).putShort((short) version).putShort((short) 3)
					.putInt((int) tables).putInt((int) blockTable).putInt(entries).putInt(NAMES.length)
					.putLong(version == 0 ? 0 : blockTable + blocks.capacity()).putShort((short) (tables >>> 32))
					.putShort((short) (blockTable >>> 32));
			out.seek(archive);
			out.write(header.array(), 0, version == 0 ? 32 : 44);
		}
		return file;
	}

	private void assertRead(final File file) throws IOException {
		final War3Map listed = new War3Map(new FolderDataSource(this.folder), file.getName(), true);
		final War3Map played = new War3Map(new FolderDataSource(this.folder), file.getName());
		final War3Map chosen = new War3Map(new CompoundDataSource(Collections.emptyList()), file);
		for (final War3Map map : new War3Map[] { listed, played, chosen }) {
			for (int i = 0; i < NAMES.length; i++) {
				assertArrayEquals(content(i), map.read(NAMES[i]).array(), NAMES[i]);
				assertArrayEquals(content(i), map.getResourceAsStream(NAMES[i]).readAllBytes(), NAMES[i]);
			}
			map.close();
		}
	}

	@Test
	void theFilesOfAMapPastTwoGigabytesAreRead() throws IOException {
		assertRead(map(0, 0, 32, (2 * GB) - 100, (2 * GB) + 8192));
	}

	@Test
	void aMapIsReadUpToFourGigabytes() throws IOException {
		assertRead(map(512, 0, 3 * GB, (4 * GB) - 6000, (3 * GB) + 8192));
	}

	@Test
	void aMapPastFourGigabytesIsReadWithItsHighTable() throws IOException {
		assertRead(map(0, 1, 5 * GB, 32 + 512, (5 * GB) + 8192));
	}

	@Test
	void anArchiveFarInTheFileIsFound() throws IOException {
		assertRead(map((2 * GB) + 512, 0, 32, 8192, 16384));
	}

	/**
	 * A sector table can name sectors before the file and gigabytes apart, which only a file this big has room for. Of
	 * a sector no more is read than the file holds of it.
	 */
	@Test
	void aSectorOfGigabytesIsReadOnlyAsFarAsTheFileGoes() throws IOException {
		for (final int first : new int[] { Integer.MIN_VALUE, Integer.MIN_VALUE + 4096 }) {
			final long place = (2 * GB) + 512;
			final File file = map(0, 0, place, 32, place + 8192);
			final byte[] text = "the information of the map".getBytes(StandardCharsets.UTF_8);
			try (RandomAccessFile out = new RandomAccessFile(file, "rw")) {
				out.seek(place);
				out.write(ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(first).putInt(0).array());
				out.seek(place + first);
				out.write(text);
				final ByteBuffer blocks = ByteBuffer.allocate(NAMES.length * 16).order(ByteOrder.LITTLE_ENDIAN);
				blocks.putInt((int) place).putInt(8).putInt(text.length).putInt(0x80000200);
				blocks.putInt(32).putInt(5000).putInt(5000).putInt(0x80000000).rewind();
				Cryption.encryptData(blocks, blocks, Cryption.KEY_BLOCK_TABLE);
				out.seek(place + 8192 + (16 * 16));
				out.write(blocks.array());
			}
			final War3Map map = new War3Map(new FolderDataSource(this.folder), file.getName(), true);
			assertArrayEquals(text, map.read(NAMES[0]).array());
			map.close();
		}
	}

	@Test
	void aHugeFileThatIsNoMapIsToldInAMoment() throws IOException {
		final File file = this.folder.resolve("None.w3x").toFile();
		try (RandomAccessFile out = new RandomAccessFile(file, "rw")) {
			out.setLength(3 * GB);
		}
		assertTimeoutPreemptively(Duration.ofSeconds(60), () -> assertThrows(RuntimeException.class,
				() -> new War3Map(new FolderDataSource(this.folder), file.getName(), true)));
		assertEquals(3 * GB, file.length());
	}
}
