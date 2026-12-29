package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadPoolExecutor;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.launcher.FrameGeometry;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.testing.Waiting;
import com.etheller.warsmash.util.FileReadChannel;

/** The pictures read beside the window: those of the open page first, and none for a window that is closed. */
class ArtPicturesTest {
	private final ArtPictures pictures = new ArtPictures();

	private ArtPictures.Picture next() throws InterruptedException {
		final ArtPictures.Picture[] picture = new ArtPictures.Picture[1];
		Waiting.until(() -> (picture[0] = this.pictures.take()) != null);
		return picture[0];
	}

	/** A slow disk that an interrupted reader waits for all the same. */
	private static void waitFor(final CountDownLatch latch) {
		boolean open = false;
		while (!open) {
			try {
				latch.await();
				open = true;
			}
			catch (final InterruptedException e) {
				// Goes on waiting.
			}
		}
	}

	@Test
	void theLastAskedForIsReadFirst() throws Exception {
		final CountDownLatch first = new CountDownLatch(1);
		final CountDownLatch rest = new CountDownLatch(1);
		final CountDownLatch busy = new CountDownLatch(3);
		final List<String> read = Collections.synchronizedList(new ArrayList<>());
		for (int i = 0; i < 3; i++) {
			final CountDownLatch slow = i == 0 ? first : rest;
			this.pictures.ask("busy" + i, () -> {
				busy.countDown();
				waitFor(slow);
				return null;
			});
		}
		busy.await();
		for (final String key : new String[] { "left page", "open page", "left page" }) {
			this.pictures.ask(key, () -> {
				read.add(key);
				return null;
			});
		}
		assertTrue(this.pictures.awaits("left page"));
		assertNull(this.pictures.take());
		first.countDown();
		for (int i = 0; i < 3; i++) {
			assertNotNull(next());
		}
		rest.countDown();
		assertEquals(Arrays.asList("open page", "left page"), read);
		assertFalse(this.pictures.awaits("left page"));
	}

	@Test
	void oneThatCannotBeReadIsAnsweredWithNone() throws Exception {
		this.pictures.ask("damaged", () -> {
			throw new IOException("damaged");
		});
		final ArtPictures.Picture picture = next();
		assertEquals("damaged", picture.key);
		assertNull(picture.pixmap);
	}

	@Test
	void theGameDataStaysOpenWhenALookIsLeft() throws Exception {
		final File archive = File.createTempFile("archive", ".mpq");
		Files.write(archive.toPath(), new byte[64]);
		try (FileReadChannel data = new FileReadChannel(archive)) {
			final CountDownLatch slow = new CountDownLatch(1);
			final CountDownLatch busy = new CountDownLatch(1);
			this.pictures.ask("slow", () -> {
				busy.countDown();
				while (slow.getCount() > 0) {
					data.position(0);
					data.read(ByteBuffer.allocate(64));
				}
				return null;
			});
			busy.await();
			this.pictures.close();
			slow.countDown();
			final ThreadPoolExecutor readers = (ThreadPoolExecutor) TestObjects.get(this.pictures, "readers");
			assertTrue(Waiting.until(() -> readers.getActiveCount() == 0));
			assertTrue(data.isOpen());
		}
		finally {
			Files.delete(archive.toPath());
		}
	}

	@Test
	void aClosedWindowGetsNothingLate() throws Exception {
		final CountDownLatch slow = new CountDownLatch(1);
		final CountDownLatch busy = new CountDownLatch(1);
		this.pictures.ask("late", () -> {
			busy.countDown();
			waitFor(slow);
			return new ArtPictures.Picture(null, FrameGeometry.WHOLE);
		});
		busy.await();
		this.pictures.close();
		slow.countDown();
		final ThreadPoolExecutor readers = (ThreadPoolExecutor) TestObjects.get(this.pictures, "readers");
		assertTrue(Waiting.until(() -> readers.getActiveCount() == 0));
		assertNull(this.pictures.take());
		this.pictures.ask("after", () -> null);
		assertFalse(this.pictures.awaits("after"));
	}
}
