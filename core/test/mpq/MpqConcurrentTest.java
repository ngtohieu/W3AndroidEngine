package mpq;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.Deflater;

import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.MpqDataSource;
import com.etheller.warsmash.util.FileReadChannel;

/**
 * Threads that read one archive at the same time, as the game thread and its texture and model loading threads do
 * with a map, must each get exactly the bytes of the file.
 */
class MpqConcurrentTest {
	private static final int THREADS = 8;
	private static final int ROUNDS = 40;
	private static final int SECTOR = 4096;

	/** Text that compresses and differs from file to file. */
	private static byte[] content(final int index, final int size) {
		final Random random = new Random(index * 7919L);
		final String[] words = { "unit", "ability", "function", "endfunction", "call", "set", "local", "integer", "real",
				"trigger", "0x0100", "1.25", "\"Footman\"" };
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		while (out.size() < size) {
			final byte[] word = (words[random.nextInt(words.length)] + (random.nextInt(8) == 0 ? random.nextInt() : "")
					+ " ").getBytes();
			out.write(word, 0, word.length);
		}
		return Arrays.copyOf(out.toByteArray(), size);
	}

	/** A file stored in sectors: the sector offsets, then each sector deflated (or as it is when that is no smaller). */
	private static byte[] compressedSectors(final byte[] content) {
		final int sectors = (content.length + SECTOR - 1) / SECTOR;
		final List<byte[]> stored = new ArrayList<>();
		for (int i = 0; i < sectors; i++) {
			final byte[] sector = Arrays.copyOfRange(content, i * SECTOR, Math.min(content.length, (i + 1) * SECTOR));
			final Deflater deflater = new Deflater();
			deflater.setInput(sector);
			deflater.finish();
			final byte[] buffer = new byte[sector.length + 64];
			final int length = deflater.deflate(buffer);
			deflater.end();
			if (length + 1 < sector.length) {
				final byte[] packed = new byte[length + 1];
				packed[0] = 0x02;
				System.arraycopy(buffer, 0, packed, 1, length);
				stored.add(packed);
			}
			else {
				stored.add(sector);
			}
		}
		final ByteBuffer out = ByteBuffer.allocate((sectors + 1) * 4 + stored.stream().mapToInt(b -> b.length).sum())
				.order(ByteOrder.LITTLE_ENDIAN);
		int offset = (sectors + 1) * 4;
		out.putInt(offset);
		for (final byte[] sector : stored) {
			offset += sector.length;
			out.putInt(offset);
		}
		for (final byte[] sector : stored) {
			out.put(sector);
		}
		return out.array();
	}

	private static final class Archive {
		final byte[] bytes;
		final Map<String, byte[]> files = new LinkedHashMap<>();

		Archive() {
			final MPQArchiveTest.Builder builder = new MPQArchiveTest.Builder(256);
			for (int i = 0; i < 60; i++) {
				final String name = "war3map" + i + (i % 3 == 0 ? ".blp" : ".j");
				final int size = 300 + (i * 2791) % 30000;
				final byte[] content = content(i, size);
				final int block = i % 4 == 0 ? builder.file(content)
						: builder.block(compressedSectors(content), size, BlockTable.FLAG_EXISTS | BlockTable.FLAG_COMPRESS);
				builder.chain(name, 0, block);
				this.files.put(name, content);
			}
			this.bytes = builder.build(new byte[0]);
		}
	}

	private static MpqDataSource open(final SeekableByteChannel channel) throws Exception {
		return new MpqDataSource(new MPQArchive(channel), channel);
	}

	private static byte[] drain(final InputStream in) throws Exception {
		try (InputStream stream = in) {
			return stream.readAllBytes();
		}
	}

	private interface Reader {
		byte[] read(MpqDataSource source, String name) throws Exception;
	}

	private static void hammer(final MpqDataSource source, final Archive archive, final Reader reader) throws Exception {
		final List<String> names = new ArrayList<>(archive.files.keySet());
		final ExecutorService pool = Executors.newFixedThreadPool(THREADS);
		final CyclicBarrier start = new CyclicBarrier(THREADS);
		final AtomicReference<Throwable> failure = new AtomicReference<>();
		try {
			final List<Future<Integer>> results = new ArrayList<>();
			for (int t = 0; t < THREADS; t++) {
				final int thread = t;
				final Callable<Integer> task = () -> {
					final Random random = new Random(thread);
					start.await();
					int bad = 0;
					for (int round = 0; round < ROUNDS; round++) {
						for (int n = 0; n < names.size(); n++) {
							final String name = names.get(random.nextInt(names.size()));
							byte[] got;
							try {
								got = reader.read(source, name);
							}
							catch (final Exception | Error exc) {
								got = null;
								failure.compareAndSet(null, exc);
							}
							if (!Arrays.equals(archive.files.get(name), got)) {
								bad++;
							}
						}
					}
					return bad;
				};
				results.add(pool.submit(task));
			}
			int bad = 0;
			for (final Future<Integer> result : results) {
				bad += result.get();
			}
			assertEquals(0, bad, "reads that did not return the bytes of the file, first failure " + failure.get());
		}
		finally {
			pool.shutdownNow();
		}
	}

	private static final Reader READ = (source, name) -> {
		final ByteBuffer buffer = source.read(name);
		return buffer == null ? null : buffer.array();
	};
	private static final Reader STREAM = (source, name) -> drain(source.getResourceAsStream(name));
	private static final Reader OPENER = (source, name) -> drain(source.opener(name).open());

	@Test
	void anArchiveHeldInMemoryIsReadByManyThreads() throws Exception {
		final Archive archive = new Archive();
		final MpqDataSource source = open(new SeekableInMemoryByteChannel(archive.bytes));
		hammer(source, archive, READ);
		hammer(source, archive, STREAM);
		hammer(source, archive, OPENER);
	}

	@Test
	void anArchiveOfAFileReadChannelIsReadByManyThreads(@TempDir final File dir) throws Exception {
		final Archive archive = new Archive();
		final File file = new File(dir, "map.w3x");
		Files.write(file.toPath(), archive.bytes);
		final FileReadChannel channel = new FileReadChannel(file);
		try {
			final MpqDataSource source = open(channel);
			hammer(source, archive, READ);
			hammer(source, archive, STREAM);
			hammer(source, archive, OPENER);
		}
		finally {
			channel.close();
		}
	}

	@Test
	void anArchiveOfAChannelWithOnePositionIsReadByManyThreads(@TempDir final File dir) throws Exception {
		final Archive archive = new Archive();
		final File file = new File(dir, "map.w3x");
		Files.write(file.toPath(), archive.bytes);
		try (FileChannel channel = FileChannel.open(file.toPath(), StandardOpenOption.READ)) {
			final MpqDataSource source = open(channel);
			hammer(source, archive, READ);
			hammer(source, archive, STREAM);
			hammer(source, archive, OPENER);
		}
	}

	@Test
	void aSingleThreadReadsTheSameBytes() throws Exception {
		final Archive archive = new Archive();
		final MpqDataSource source = open(new SeekableInMemoryByteChannel(archive.bytes));
		for (final Map.Entry<String, byte[]> entry : archive.files.entrySet()) {
			assertEquals(Arrays.hashCode(entry.getValue()), Arrays.hashCode(source.read(entry.getKey()).array()),
					entry.getKey());
		}
	}
}
