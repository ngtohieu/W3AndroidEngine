package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.IndependentStream;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.DynamicShadowManager;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

class StreamBytesTest {
	@Test
	void anOwnedStreamHandsOverItsArray() throws IOException {
		final byte[] file = { 1, 2, 3, 4 };
		assertSame(file, StreamBytes.readAll(new StreamBytes.Owned(file)));
	}

	@Test
	void anOwnedStreamPartlyReadIsCopiedFromWhereItStands() throws IOException {
		final byte[] file = { 1, 2, 3, 4 };
		final StreamBytes.Owned stream = new StreamBytes.Owned(file);
		stream.read();
		final byte[] rest = StreamBytes.readAll(stream);
		assertNotSame(file, rest);
		assertArrayEquals(new byte[] { 2, 3, 4 }, rest);
	}

	@Test
	void aFileOpenedWhenReadHandsOverTheArrayOfWhatItOpened() throws IOException {
		final byte[] file = { 1, 2, 3, 4 };
		assertSame(file, StreamBytes.readAll(new IndependentStream.Opening(() -> new StreamBytes.Owned(file))));
	}

	private static byte[] bytes(final ByteBuffer buffer) {
		assertEquals(0, buffer.position());
		final byte[] bytes = new byte[buffer.remaining()];
		buffer.get(bytes);
		return bytes;
	}

	/** A stream that tells less than it has left, as some do. */
	private static InputStream underCounting(final byte[] file, final int told) {
		return new ByteArrayInputStream(file) {
			@Override
			public synchronized int available() {
				return Math.min(told, super.available());
			}
		};
	}

	@Test
	void filesParsedOneAfterAnotherEachGetTheirOwnBytes() throws IOException {
		final Random random = new Random(3);
		for (final int size : new int[] { 70000, 5, 1 << 20, 300, 0, 70000, 12 }) {
			final byte[] file = new byte[size];
			random.nextBytes(file);
			assertArrayEquals(file, StreamBytes.parse(new ByteArrayInputStream(file), StreamBytesTest::bytes));
			assertArrayEquals(file, StreamBytes.parse(new StreamBytes.Owned(file.clone()), StreamBytesTest::bytes));
			assertArrayEquals(file, StreamBytes.parse(underCounting(file, size / 2), StreamBytesTest::bytes));
			assertArrayEquals(file,
					StreamBytes.parse(new IndependentStream.Opening(() -> new ByteArrayInputStream(file)),
							StreamBytesTest::bytes));
		}
	}

	@Test
	void threadsParsingAtOnceNeverSeeEachOthersBytes() throws Exception {
		final int threads = 6;
		final byte[][] files = new byte[threads][];
		final Random random = new Random(11);
		for (int i = 0; i < threads; i++) {
			files[i] = new byte[(i % 2 == 0) ? 90000 + (i * 1000) : 1500 + i];
			random.nextBytes(files[i]);
		}
		final ExecutorService pool = Executors.newFixedThreadPool(threads);
		try {
			final List<Future<Integer>> results = new ArrayList<>();
			for (int i = 0; i < threads; i++) {
				final byte[] file = files[i];
				results.add(pool.submit(() -> {
					int wrong = 0;
					for (int round = 0; round < 300; round++) {
						// every parse stays on its bytes for a while, so the other threads parse meanwhile
						final byte[] seen = StreamBytes.parse(
								new IndependentStream.Opening(() -> underCounting(file, file.length / 3)), buffer -> {
									final byte[] copy = bytes(buffer);
									Thread.yield();
									return copy;
								});
						if (!Arrays.equals(file, seen)) {
							wrong++;
						}
					}
					return wrong;
				}));
			}
			for (final Future<Integer> result : results) {
				assertEquals(0, result.get().intValue());
			}
		}
		finally {
			pool.shutdownNow();
		}
	}

	@Test
	void aParseWithinAParseDoesNotTakeItsBytes() throws IOException {
		final byte[] outer = { 1, 2, 3, 4, 5 };
		final byte[] inner = { 9, 8, 7 };
		final byte[][] seen = new byte[2][];
		StreamBytes.parse(new ByteArrayInputStream(outer), buffer -> {
			seen[1] = StreamBytes.parse(new ByteArrayInputStream(inner), StreamBytesTest::bytes);
			seen[0] = bytes(buffer);
			return null;
		});
		assertArrayEquals(outer, seen[0]);
		assertArrayEquals(inner, seen[1]);
	}

	/** Counts how often it is closed; one that does not tell its length is read without the array kept for the thread. */
	private static class Recording extends ByteArrayInputStream {
		private final boolean tellsLength;
		private int closed;

		Recording(final byte[] file, final boolean tellsLength) {
			super(file);
			this.tellsLength = tellsLength;
		}

		@Override
		public synchronized int available() {
			return this.tellsLength ? super.available() : 0;
		}

		@Override
		public void close() {
			this.closed++;
		}
	}

	private static final class IndependentRecording extends Recording implements IndependentStream {
		IndependentRecording(final byte[] file) {
			super(file, true);
		}
	}

	@Test
	void aParsedStreamIsClosedAfterTheParserHadItsBytes() throws IOException {
		final byte[] file = { 1, 2, 3, 4 };
		for (final boolean tellsLength : new boolean[] { true, false }) {
			final Recording stream = new Recording(file, tellsLength);
			assertArrayEquals(file, StreamBytes.parseAndClose(stream, StreamBytesTest::bytes));
			assertEquals(1, stream.closed);
			final Recording opened = new Recording(file, tellsLength);
			assertArrayEquals(file,
					StreamBytes.parseAndClose(new IndependentStream.Opening(() -> opened), StreamBytesTest::bytes));
			assertEquals(1, opened.closed);
		}
	}

	@Test
	void aStreamIsClosedWhenItsParserFails() throws IOException {
		final byte[] file = { 1, 2, 3, 4 };
		for (final boolean tellsLength : new boolean[] { true, false }) {
			final Recording stream = new Recording(file, tellsLength);
			final IllegalStateException damaged = new IllegalStateException("damaged");
			assertSame(damaged, assertThrows(IllegalStateException.class, () -> StreamBytes.parseAndClose(stream, buffer -> {
				throw damaged;
			})));
			assertEquals(1, stream.closed);
		}
		// the next parse of the thread is not taken for one within the failed one
		assertArrayEquals(file, StreamBytes.parse(new ByteArrayInputStream(file), StreamBytesTest::bytes));
	}

	@Test
	void aStreamIsClosedWhenItsReadingFails() {
		final IOException broken = new IOException("broken");
		final int[] closed = new int[1];
		final InputStream stream = new InputStream() {
			@Override
			public int read() throws IOException {
				throw broken;
			}

			@Override
			public void close() {
				closed[0]++;
			}
		};
		assertSame(broken,
				assertThrows(IOException.class, () -> StreamBytes.parseAndClose(stream, StreamBytesTest::bytes)));
		assertEquals(1, closed[0]);
	}

	/** A model whose file is read without a viewer to draw it. */
	private static final class ReadModel extends MdxModel {
		ReadModel() {
			super(null, viewer(), ".mdx", PathSolver.DEFAULT, "");
		}

		private static War3MapViewer viewer() {
			final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
			TestObjects.set(viewer, "dynamicShadowManager", new DynamicShadowManager());
			return viewer;
		}

		void prepare(final InputStream stream) throws InterruptedException {
			final ExecutorService helper = Executors.newSingleThreadExecutor();
			prepareLater(stream, helper);
			helper.shutdown();
			assertTrue(helper.awaitTermination(1, TimeUnit.MINUTES));
		}
	}

	private static final byte[][] MODEL_FILES = { { 'M', 'D', 'L', 'X' }, { 'M', 'D', 'L', 'X', 'G', 'E', 'O' } };

	@Test
	void aModelReadAtOnceClosesItsFile() {
		for (final byte[] file : MODEL_FILES) {
			final Recording stream = new Recording(file, true);
			new ReadModel().loadData(stream, null);
			assertEquals(1, stream.closed);
		}
	}

	@Test
	void aModelPreparedAheadClosesItsFile() throws InterruptedException {
		for (final byte[] file : MODEL_FILES) {
			final Recording archived = new Recording(file, true);
			new ReadModel().prepare(archived);
			assertEquals(1, archived.closed);
			final IndependentRecording independent = new IndependentRecording(file);
			new ReadModel().prepare(independent);
			assertEquals(1, ((Recording) independent).closed);
		}
	}

	@Test
	void otherStreamsAreCopied() throws IOException {
		final byte[] file = { 1, 2, 3, 4 };
		final byte[] read = StreamBytes.readAll(new ByteArrayInputStream(file));
		assertNotSame(file, read);
		assertArrayEquals(file, read);
	}
}
