package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.IndependentStream;

/** A memory warning lets go of the textures decoded ahead on another thread than the one that is just using one. */
class PrefetchedTextureDropTest {
	private static final String PATH = "icon.blp";
	private static final int RED = 200;
	private static final int SIZE = 64;

	private Application app;
	private GL20 gl;
	private GL20 gl20;
	private Graphics graphics;
	private int wrongPixels;

	@BeforeEach
	void setUp() {
		GdxNativesLoader.load();
		this.app = Gdx.app;
		this.gl = Gdx.gl;
		this.gl20 = Gdx.gl20;
		this.graphics = Gdx.graphics;
		// with an application the pixels are kept in memory that is freed by hand
		Gdx.app = (Application) Proxy.newProxyInstance(Application.class.getClassLoader(),
				new Class<?>[] { Application.class },
				(proxy, method, args) -> "getType".equals(method.getName()) ? Application.ApplicationType.Desktop : null);
		Gdx.gl20 = (GL20) Proxy.newProxyInstance(GL20.class.getClassLoader(), new Class<?>[] { GL20.class },
				(proxy, method, args) -> {
					if ("glTexImage2D".equals(method.getName())) {
						final ByteBuffer pixels = (ByteBuffer) args[8];
						for (int i = 0; i < (SIZE * SIZE); i++) {
							if ((pixels.get(i * 4) & 0xFF) != RED) {
								this.wrongPixels++;
							}
						}
					}
					return method.getReturnType() == int.class ? (Object) 1 : null;
				});
		Gdx.gl = Gdx.gl20;
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(),
				new Class<?>[] { Graphics.class },
				(proxy, method, args) -> method.getReturnType() == boolean.class ? (Object) false : null);
	}

	@AfterEach
	void tearDown() {
		ImageUtils.dropPrefetched();
		Gdx.app = this.app;
		Gdx.gl = this.gl;
		Gdx.gl20 = this.gl20;
		Gdx.graphics = this.graphics;
	}

	/** A BLP1 of one colour with a palette. */
	private static byte[] blp() {
		final ByteBuffer b = ByteBuffer.allocate(156 + 1024 + (SIZE * SIZE)).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(0, 0x31504C42);
		b.putInt(4, 1);
		b.putInt(12, SIZE);
		b.putInt(16, SIZE);
		b.putInt(28, 156 + 1024);
		b.putInt(92, SIZE * SIZE);
		b.putInt(156, RED << 16);
		return b.array();
	}

	private static DataSource data() {
		final byte[] file = blp();
		final IndependentStream.Opener opener = () -> new ByteArrayInputStream(file);
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[] { DataSource.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "has":
						return PATH.equals(args[0]);
					case "findFirst":
						return PATH;
					case "opener":
						return opener;
					case "getResourceAsStream":
						return opener.open();
					default:
						throw new UnsupportedOperationException(method.getName());
					}
				});
	}

	@Test
	void droppedAtAnyMomentTheTextureStillLoads() throws InterruptedException {
		final DataSource data = data();
		final AtomicBoolean over = new AtomicBoolean();
		final Thread warnings = new Thread(() -> {
			while (!over.get()) {
				ImageUtils.dropPrefetched();
			}
		});
		warnings.start();
		try {
			for (int i = 0; i < 3000; i++) {
				ImageUtils.prefetchTexture(data, PATH, false);
				assertNotNull(ImageUtils.getAnyExtensionTexture(data, PATH));
				assertEquals(0, this.wrongPixels);
			}
		}
		finally {
			over.set(true);
			warnings.join();
		}
	}
}
