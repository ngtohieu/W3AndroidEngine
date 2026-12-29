package mpq;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.zip.Deflater;

import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream;
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.MpqDataSource;
import com.etheller.warsmash.testing.TestArchive;

import mpq.util.Cryption;

/** Archives damaged anywhere: a file reads, is not there or is refused, and the archive around it goes on. */
class DamagedArchiveTest {
	static final int EXISTS = 0x80000000;
	static final int IMPLODE = 0x100;
	static final int COMPRESS = 0x200;
	static final int ENCRYPTED = 0x10000;
	static final int FIX_KEY = 0x20000;
	static final int SINGLE_UNIT = 0x1000000;
	static final int SECTOR_CRC = 0x4000000;
	private static final int SECTOR = 512;
	private static final int[] NUMBERS = { 0, 1, -1, 7, 511, 0x7FFFFFFF, 0x80000000, 0x10000, 0x10000000 };

	/** AIAIAIAIAIAIA: the first two bytes as they are, the others as a repeat of them. */
	private static final byte[] IMPLODED = { 0, 4, (byte) 0x82, 0x24, 0x25, (byte) 0x8f, (byte) 0x80, 0x7f };

	/** A file as it lies in an archive, and what it holds; null when the made up bytes hold nothing. */
	static final class Stored {
		final String name;
		final byte[] content;
		final byte[] bytes;
		final int size;
		final int flags;
		final int locale;

		Stored(final String name, final byte[] content, final byte[] bytes, final int size, final int flags,
				final int locale) {
			this.name = name;
			this.content = content;
			this.bytes = bytes;
			this.size = size;
			this.flags = flags | EXISTS;
			this.locale = locale;
		}
	}

	/** An archive whose tables are not encrypted yet, so that a number in them can be damaged. */
	static final class Plain {
		byte[] bytes;
		int hashPosition;
		int hashCount;
		int blockPosition;
		int blockCount;

		byte[] encrypted(final byte[] damaged) {
			final byte[] out = damaged.clone();
			crypt(out, this.hashPosition, this.hashCount * 16, Cryption.KEY_HASH_TABLE);
			crypt(out, this.blockPosition, this.blockCount * 16, Cryption.KEY_BLOCK_TABLE);
			return out;
		}
	}

	private static void crypt(final byte[] bytes, final int from, final int length, final int key) {
		final int end = Math.min(bytes.length, from + length);
		if (end > from) {
			final byte[] part = Arrays.copyOfRange(bytes, from, end);
			final ByteBuffer buffer = ByteBuffer.wrap(part);
			Cryption.encryptData(buffer, buffer, key);
			System.arraycopy(part, 0, bytes, from, part.length);
		}
	}

	static byte[] content(final int length) {
		final StringBuilder text = new StringBuilder();
		for (int i = 0; text.length() < length; i++) {
			text.append("line ").append(i * 7919 % 1000).append(';');
		}
		return Arrays.copyOf(text.toString().getBytes(StandardCharsets.UTF_8), length);
	}

	interface Packer {
		byte[] pack(byte[] sector) throws IOException;
	}

	static byte[] deflated(final byte[] sector) {
		final Deflater deflater = new Deflater();
		deflater.setInput(sector);
		deflater.finish();
		final byte[] buffer = new byte[sector.length + 64];
		final int length = deflater.deflate(buffer, 1, buffer.length - 1);
		deflater.end();
		buffer[0] = 0x02;
		return Arrays.copyOf(buffer, length + 1);
	}

	private static byte[] bzipped(final byte[] sector) throws IOException {
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(0x10);
		try (BZip2CompressorOutputStream stream = new BZip2CompressorOutputStream(out)) {
			stream.write(sector);
		}
		return out.toByteArray();
	}

	static Stored packed(final String name, final byte[] content, final int sectorSize, final int flags,
			final Packer packer) throws IOException {
		final List<byte[]> sectors = new ArrayList<>();
		for (int from = 0; from < content.length; from += sectorSize) {
			final byte[] sector = Arrays.copyOfRange(content, from, Math.min(content.length, from + sectorSize));
			final byte[] small = packer.pack(sector);
			sectors.add(small.length < sector.length ? small : sector);
		}
		if ((flags & SECTOR_CRC) != 0) {
			// checksums that are wrong: they are not looked at
			sectors.add(new byte[sectors.size() * 4]);
		}
		return sectored(name, content, sectors, content.length, flags);
	}

	private static Stored sectored(final String name, final byte[] content, final List<byte[]> sectors,
			final int size, final int flags) {
		final int key = Cryption.HashString(name, Cryption.MPQ_HASH_FILE_KEY);
		final boolean encrypted = (flags & ENCRYPTED) != 0;
		final ByteBuffer table = ByteBuffer.allocate((sectors.size() + 1) * 4).order(ByteOrder.LITTLE_ENDIAN);
		final ByteArrayOutputStream data = new ByteArrayOutputStream();
		int block = 0;
		for (final byte[] sector : sectors) {
			table.putInt(table.capacity() + data.size());
			final byte[] stored = sector.clone();
			if (encrypted) {
				crypt(stored, 0, stored.length, key + block);
			}
			block++;
			data.write(stored, 0, stored.length);
		}
		table.putInt(table.capacity() + data.size());
		if (encrypted) {
			crypt(table.array(), 0, table.capacity(), key - 1);
		}
		final byte[] bytes = Arrays.copyOf(table.array(), table.capacity() + data.size());
		System.arraycopy(data.toByteArray(), 0, bytes, table.capacity(), data.size());
		return new Stored(name, content, bytes, size, flags, 0);
	}

	private static Stored madeUp(final String name, final int mask, final int seed) {
		final byte[] sector = new byte[180];
		new Random(seed).nextBytes(sector);
		sector[0] = (byte) mask;
		return sectored(name, null, Arrays.asList(sector), SECTOR, COMPRESS);
	}

	/** One file of every way to store one. */
	static List<Stored> files() throws IOException {
		final List<Stored> files = new ArrayList<>();
		final byte[] plain = content(700);
		files.add(new Stored("plain.txt", plain, plain, plain.length, 0, 0));
		files.add(packed("zip.bin", content(1300), SECTOR, COMPRESS, DamagedArchiveTest::deflated));
		files.add(packed("bzip.bin", content(900), SECTOR, COMPRESS, DamagedArchiveTest::bzipped));
		files.add(packed("checked.bin", content(1100), SECTOR, COMPRESS | SECTOR_CRC, DamagedArchiveTest::deflated));
		files.add(packed("secret.bin", content(1200), SECTOR, COMPRESS | ENCRYPTED, DamagedArchiveTest::deflated));
		final byte[] unit = content(800);
		final byte[] unitPacked = deflated(unit);
		files.add(new Stored("unit.bin", unit, unitPacked, unit.length, COMPRESS | SINGLE_UNIT, 0));
		files.add(sectored("imploded.bin", "AIAIAIAIAIAIA".getBytes(StandardCharsets.US_ASCII), Arrays.asList(IMPLODED),
				13, IMPLODE));
		files.add(madeUp("huffman.wav", 0x01, 1));
		files.add(madeUp("stereo.wav", 0x81, 2));
		files.add(madeUp("mono.wav", 0x40, 3));
		files.add(new Stored("many.txt", content(20), content(20), 20, 0, 0));
		files.add(new Stored("many.txt", content(21), content(21), 21, 0, 0x407));
		files.add(new Stored("many.txt", content(22), content(22), 22, 0, 0x409));
		final byte[] list = "plain.txt\r\nzip.bin\r\n".getBytes(StandardCharsets.UTF_8);
		files.add(new Stored("(listfile)", list, list, list.length, 0, 0));
		return files;
	}

	static Plain archive(final List<Stored> files, final int version, final int shift) {
		final int headerSize = version >= 3 ? 208 : version == 0 ? 32 : 44;
		final Plain plain = new Plain();
		plain.hashCount = 16;
		while (plain.hashCount < files.size() * 2) {
			plain.hashCount *= 2;
		}
		plain.blockCount = files.size();
		int dataSize = 0;
		for (final Stored file : files) {
			dataSize += file.bytes.length;
		}
		plain.hashPosition = headerSize + dataSize;
		plain.blockPosition = plain.hashPosition + (plain.hashCount * 16);
		final ByteBuffer out = ByteBuffer.allocate(plain.blockPosition + (plain.blockCount * 16))
				.order(ByteOrder.LITTLE_ENDIAN);
		out.put(new byte[] { 'M', 'P', 'Q', 0x1a }).putInt(headerSize).putInt(out.capacity()).putShort((short) version)
				.putShort((short) shift).putInt(plain.hashPosition).putInt(plain.blockPosition).putInt(plain.hashCount)
				.putInt(plain.blockCount);
		if (version >= 3) {
			out.putLong(44, out.capacity());
			out.putLong(68, plain.hashCount * 16);
			out.putLong(76, plain.blockCount * 16);
		}
		for (int i = 0; i < plain.hashCount; i++) {
			for (int at = 0; at < 16; at++) {
				out.put(plain.hashPosition + (i * 16) + at, (byte) 0xFF);
			}
		}
		int position = headerSize;
		for (int i = 0; i < files.size(); i++) {
			final Stored file = files.get(i);
			final HashLookup lookup = new HashLookup(file.name);
			int slot = lookup.index & (plain.hashCount - 1);
			while (out.getInt(plain.hashPosition + (slot * 16) + 12) != -1) {
				slot = (slot + 1) & (plain.hashCount - 1);
			}
			final int entry = plain.hashPosition + (slot * 16);
			out.putLong(entry, lookup.hash).putInt(entry + 8, file.locale).putInt(entry + 12, i);
			final int block = plain.blockPosition + (i * 16);
			out.putInt(block, position).putInt(block + 4, file.bytes.length).putInt(block + 8, file.size)
					.putInt(block + 12, file.flags);
			for (int at = 0; at < file.bytes.length; at++) {
				out.put(position + at, file.bytes[at]);
			}
			position += file.bytes.length;
		}
		plain.bytes = out.array();
		return plain;
	}

	interface Case {
		void run(String name, byte[] archive) throws Exception;
	}

	/** Every cut, every byte of the whole overwritten, and every number of the header and the tables. */
	static void damaged(final Plain plain, final int cutStep, final Case run) throws Exception {
		for (int length = 0; length < plain.bytes.length; length += cutStep) {
			run.run("cut at " + length, Arrays.copyOf(plain.encrypted(plain.bytes), length));
		}
		for (int at = 0; at < plain.bytes.length; at++) {
			for (final int value : new int[] { 0, 0xFF, plain.bytes[at] ^ 0x10 }) {
				final byte[] damaged = plain.bytes.clone();
				damaged[at] = (byte) value;
				run.run("byte " + at + " = " + (value & 0xFF), plain.encrypted(damaged));
			}
		}
		for (int at = 4; at < (plain.bytes.length - 4); at += 2) {
			for (final int number : NUMBERS) {
				final byte[] damaged = plain.bytes.clone();
				ByteBuffer.wrap(damaged).order(ByteOrder.LITTLE_ENDIAN).putInt(at, number);
				run.run(number + " at " + at, plain.encrypted(damaged));
			}
		}
	}

	/** What each file of an archive reads as: its bytes, "none" or "refused". */
	static Map<String, Object> readAll(final byte[] archive, final List<Stored> files) {
		final Map<String, Object> read = new LinkedHashMap<>();
		final MpqDataSource source;
		try {
			final SeekableInMemoryByteChannel channel = new SeekableInMemoryByteChannel(archive);
			source = new MpqDataSource(new MPQArchive(channel), channel);
		}
		catch (final IOException | MPQException e) {
			read.put("", "refused");
			return read;
		}
		for (final Stored file : files) {
			Object result;
			try {
				final ByteBuffer whole = source.read(file.name);
				result = whole == null ? "none" : whole.array();
			}
			catch (final IOException e) {
				result = "refused";
			}
			read.put(file.name, result);
			Object streamed;
			try (InputStream in = source.getResourceAsStream(file.name)) {
				streamed = in == null ? "none" : in.readAllBytes();
			}
			catch (final IOException e) {
				streamed = "refused";
			}
			assertTrue(same(result, streamed), () -> file.name + " streamed");
			assertEquals(result != "none", source.has(file.name), file.name);
			source.originOf(file.name);
			source.opener(file.name);
		}
		source.getListfile();
		return read;
	}

	static boolean same(final Object a, final Object b) {
		return (a instanceof byte[]) && (b instanceof byte[]) ? Arrays.equals((byte[]) a, (byte[]) b) : a.equals(b);
	}

	private static void check(final int version, final int cutStep) throws Exception {
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		final List<Stored> files = files();
		final Plain plain = archive(files, version, 0);
		readAll(plain.encrypted(plain.bytes), files);
		damaged(plain, cutStep, (name, bytes) -> {
			final long before = threads.getThreadAllocatedBytes(thread);
			final long start = threads.getThreadCpuTime(thread);
			try {
				readAll(bytes, files);
			}
			catch (final Throwable e) {
				throw new AssertionError("version " + version + ", " + name, e);
			}
			final long allocated = threads.getThreadAllocatedBytes(thread) - before;
			// one unit that claims 16 MB is believed, is read twice here, and each time grows an array to it
			assertTrue(allocated < (160 << 20), () -> "version " + version + ", " + name + " takes " + allocated);
			final long time = threads.getThreadCpuTime(thread) - start;
			assertTrue(time < 2_000_000_000L, () -> "version " + version + ", " + name + " takes " + time + " ns");
		});
	}

	@Test
	void everyWayToStoreAFileReads() throws Exception {
		final List<Stored> files = files();
		for (final int version : new int[] { 0, 1, 2, 3 }) {
			final Plain plain = archive(files, version, 0);
			final Map<String, Object> read = readAll(plain.encrypted(plain.bytes), files);
			for (final Stored file : files) {
				if ((file.content != null) && !file.name.equals("many.txt")) {
					assertArrayEquals(file.content, (byte[]) read.get(file.name), "version " + version + " " + file.name);
				}
			}
			assertArrayEquals(content(22), (byte[]) read.get("many.txt"));
		}
	}

	/** The buffer of the first sector is then only as large as what is left of the archive. */
	@Test
	void largeSectorsAtTheEndOfAnArchiveReadWhole() throws Exception {
		final int sector = 512 << 8;
		final byte[] content = content(sector * 3 + 700);
		final Stored file = packed("large.txt", content, sector, COMPRESS, DamagedArchiveTest::deflated);
		final List<Stored> files = Arrays.asList(file);
		final Plain plain = archive(files, 0, 8);
		assertArrayEquals(content, (byte[]) readAll(plain.encrypted(plain.bytes), files).get("large.txt"));
	}

	@Test
	void aFileThatClaimsMoreThanItsSectorsHoldEndsInZeros() throws Exception {
		final byte[] content = content(300);
		final byte[] packed = deflated(content);
		final Stored file = new Stored("raised.txt", null, packed, 500, COMPRESS | SINGLE_UNIT, 0);
		final List<Stored> files = Arrays.asList(file);
		final Plain plain = archive(files, 0, 3);
		assertArrayEquals(Arrays.copyOf(content, 500),
				(byte[]) readAll(plain.encrypted(plain.bytes), files).get("raised.txt"));
	}

	@Test
	void anImplodedRepeatPastTheEndOfItsSectorRefusesTheFileAlone() throws Exception {
		final byte[] plainText = content(300);
		final List<Stored> files = Arrays.asList(sectored("cut.bin", null, Arrays.asList(IMPLODED), 10, IMPLODE),
				new Stored("plain.txt", plainText, plainText, plainText.length, 0, 0));
		final Plain plain = archive(files, 0, 0);
		final Map<String, Object> read = readAll(plain.encrypted(plain.bytes), files);
		assertEquals("refused", read.get("cut.bin"));
		assertArrayEquals(plainText, (byte[]) read.get("plain.txt"));
	}

	@Test
	void theSizesOfPackedTablesAreJunkInAProtectedArchive() throws Exception {
		final List<Stored> files = files();
		final Plain plain = archive(files, 3, 0);
		for (final long junk : new long[] { 0, -1, Long.MIN_VALUE, 0x7FFFFFFF, 1L << 40 }) {
			ByteBuffer.wrap(plain.bytes).order(ByteOrder.LITTLE_ENDIAN).putLong(68, junk).putLong(76, junk);
			assertArrayEquals(content(700), (byte[]) readAll(plain.encrypted(plain.bytes), files).get("plain.txt"),
					Long.toString(junk));
		}
	}

	@Test
	void packedTablesOfALaterVersionAreUnpacked() throws Exception {
		final List<Stored> files = files();
		final Plain plain = archive(files, 3, 0);
		final byte[] hashes = deflated(Arrays.copyOfRange(plain.bytes, plain.hashPosition, plain.blockPosition));
		final byte[] blocks = deflated(Arrays.copyOfRange(plain.bytes, plain.blockPosition, plain.bytes.length));
		crypt(hashes, 0, hashes.length, Cryption.KEY_HASH_TABLE);
		crypt(blocks, 0, blocks.length, Cryption.KEY_BLOCK_TABLE);
		final ByteBuffer out = ByteBuffer.allocate(plain.hashPosition + hashes.length + blocks.length)
				.order(ByteOrder.LITTLE_ENDIAN);
		out.put(plain.bytes, 0, plain.hashPosition).put(hashes).put(blocks);
		out.putInt(20, plain.hashPosition + hashes.length).putLong(68, hashes.length).putLong(76, blocks.length);
		assertArrayEquals(content(1300), (byte[]) readAll(out.array(), files).get("zip.bin"));
	}

	/** Many small files, as in a big map: found and read in no more than the time and memory of their bytes. */
	@Test
	void anArchiveOfFiveThousandFilesIsRead() throws Exception {
		final Map<String, byte[]> files = new LinkedHashMap<>();
		for (int i = 0; i < 5000; i++) {
			files.put("war3mapImported\\file" + i + ".blp", content(200 + (i % 800)));
		}
		final SeekableInMemoryByteChannel channel = new SeekableInMemoryByteChannel(TestArchive.archive(files));
		final MpqDataSource source = new MpqDataSource(new MPQArchive(channel), channel);
		for (final Map.Entry<String, byte[]> file : files.entrySet()) {
			assertArrayEquals(file.getValue(), source.read(file.getKey()).array());
		}
		assertEquals(5000, source.getListfile().size());
	}

	@Test
	void theChecksumsNobodyReadsAreToldOfOnceForAnArchive() throws Exception {
		final List<Stored> files = files();
		final Plain plain = archive(files, 0, 0);
		final PrintStream before = System.err;
		final ByteArrayOutputStream log = new ByteArrayOutputStream();
		System.setErr(new PrintStream(log, true));
		try {
			readAll(plain.encrypted(plain.bytes), files);
		}
		finally {
			System.setErr(before);
		}
		assertEquals(1, log.toString().lines().filter(line -> line.contains("CRC")).count());
	}

	@Test
	void anArchiveDamagedAnywhereIsReadOrRefused() throws Exception {
		check(0, 1);
	}

	@Test
	void anArchiveOfALaterVersionDamagedAnywhereIsReadOrRefused() throws Exception {
		check(3, 7);
	}
}
