package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.io.File;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.testing.TestObjects;

class BackgroundStoreTest {
	private static final byte[] FIRST = { 1, 1 };
	private static final byte[] SECOND = { 2, 2 };

	@TempDir
	File temp;

	@BeforeEach
	void profile() {
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(BackgroundStoreTest.class.getClassLoader(),
				new Class[] { com.badlogic.gdx.Files.class },
				(proxy, method, arguments) -> new FileHandle((String) arguments[0]));
		StorageRoot.set(this.temp);
	}

	@AfterEach
	void restore() {
		CSaveStorage.finishSmallWrites();
		StorageRoot.set(null);
		Gdx.files = null;
	}

	/** The next map reads what the last one saved in its last moment, also when that gets to the disk meanwhile. */
	@Test
	@Timeout(60)
	void aWriteThatEndsDuringAReadIsRead() throws Exception {
		final CountDownLatch hasFirst = new CountDownLatch(1);
		final CountDownLatch goesOn = new CountDownLatch(1);
		final AtomicBoolean waits = new AtomicBoolean();
		final BackgroundStore store = new BackgroundStore("Test.w3v", in -> {
			final byte[] bytes = new byte[2];
			in.readFully(bytes);
			if (waits.getAndSet(false)) {
				hasFirst.countDown();
				try {
					goesOn.await();
				}
				catch (final InterruptedException e) {
					throw new IllegalStateException(e);
				}
			}
			return bytes;
		}, (known, own, current) -> own);
		store.write(FIRST);
		CSaveStorage.finishSmallWrites();
		waits.set(true);
		final FutureTask<byte[]> read = new FutureTask<>(store::read);
		final Thread reader = new Thread(read);
		reader.start();
		hasFirst.await();
		synchronized (store) {
			goesOn.countDown();
			while (reader.getState() != Thread.State.BLOCKED) {
				Thread.sleep(1);
			}
			// The reader has the first content and no more than that; the second is written before it goes on.
			store.write(SECOND);
			final Object content = ((Map<?, ?>) TestObjects.get(store, "contents")).values().iterator().next();
			TestObjects.call(store, "writeOwn", new Class<?>[] { content.getClass() }, content);
		}
		assertArrayEquals(SECOND, read.get(30, TimeUnit.SECONDS));
		assertArrayEquals(SECOND, store.read());
	}
}
