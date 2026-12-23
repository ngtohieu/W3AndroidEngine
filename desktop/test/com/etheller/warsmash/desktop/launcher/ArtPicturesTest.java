package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.launcher.FrameGeometry;

/** The pictures read beside the window: those of the open page first, and none for a window that is closed. */
class ArtPicturesTest {
	private final ArtPictures pictures = new ArtPictures();

	private ArtPictures.Picture next() throws InterruptedException {
		for (int i = 0; i < 500; i++) {
			final ArtPictures.Picture picture = this.pictures.take();
			if (picture != null) {
				return picture;
			}
			Thread.sleep(10);
		}
		return null;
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
		Thread.sleep(100);
		assertNull(this.pictures.take());
		this.pictures.ask("after", () -> null);
		assertFalse(this.pictures.awaits("after"));
	}
}
