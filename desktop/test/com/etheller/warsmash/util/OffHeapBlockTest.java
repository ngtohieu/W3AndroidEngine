package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.GdxNativesLoader;

/** The memory of a block nothing holds any more goes back without another block being asked for. */
class OffHeapBlockTest {
	private static final int BYTES = 5 << 20;

	private Application app;

	@BeforeEach
	void open() {
		this.app = Gdx.app;
		GdxNativesLoader.load();
		Gdx.app = (Application) Proxy.newProxyInstance(Application.class.getClassLoader(),
				new Class<?>[] { Application.class }, (proxy, method, arguments) -> method.getName().equals("getType")
						? Application.ApplicationType.HeadlessDesktop : null);
	}

	@AfterEach
	void close() {
		Gdx.app = this.app;
	}

	@Test
	void aBlockLetGoIsFreedOnceItIsCollected() throws InterruptedException {
		final OffHeapBlock held = OffHeapBlock.copyOf(new byte[] { 7 });
		final int before = BufferUtils.getAllocatedBytesUnsafe();
		letGo();
		assertTrue(BufferUtils.getAllocatedBytesUnsafe() >= (before + BYTES));
		for (int i = 0; (i < 200) && (BufferUtils.getAllocatedBytesUnsafe() >= (before + BYTES)); i++) {
			System.gc();
			Thread.sleep(50);
		}
		assertTrue(BufferUtils.getAllocatedBytesUnsafe() <= before);
		assertEquals(7, held.buffer().get(0));
		held.free();
	}

	private static void letGo() {
		OffHeapBlock.allocate(BYTES);
	}
}
