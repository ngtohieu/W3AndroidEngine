package com.etheller.warsmash.parsers.fdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.datasources.DataSource;

/** An icon that the tables name in several spellings is decoded and held on the graphics card once. */
class TextureSpellingTest {
	private static final String ICON = "icons\\btnpeasant.blp";

	private GL20 gl;
	private GL20 gl20;
	private Graphics graphics;
	private int uploads;
	private int read;

	@BeforeEach
	void setUp() {
		GdxNativesLoader.load();
		this.gl = Gdx.gl;
		this.gl20 = Gdx.gl20;
		this.graphics = Gdx.graphics;
		Gdx.gl20 = (GL20) Proxy.newProxyInstance(GL20.class.getClassLoader(), new Class<?>[] { GL20.class },
				(proxy, method, args) -> {
					if ("glTexImage2D".equals(method.getName())) {
						this.uploads++;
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
		Gdx.gl = this.gl;
		Gdx.gl20 = this.gl20;
		Gdx.graphics = this.graphics;
	}

	/** Finds the icon whatever the case and the slashes of its name, as the game's data does. */
	private DataSource data() {
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[] { DataSource.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "has":
						return isIcon(args[0]);
					case "findFirst":
						for (final String path : (String[]) args[0]) {
							if (isIcon(path)) {
								return path;
							}
						}
						return null;
					case "getResourceAsStream":
						this.read++;
						return isIcon(args[0]) ? new ByteArrayInputStream(blp(8)) : null;
					default:
						throw new UnsupportedOperationException(method.getName());
					}
				});
	}

	private static boolean isIcon(final Object path) {
		return ICON.equalsIgnoreCase(((String) path).replace('/', '\\'));
	}

	private static byte[] blp(final int size) {
		final ByteBuffer b = ByteBuffer.allocate(156 + 1024 + (size * size)).order(ByteOrder.LITTLE_ENDIAN);
		b.putInt(0, 0x31504C42);
		b.putInt(4, 1);
		b.putInt(12, size);
		b.putInt(16, size);
		b.putInt(28, 156 + 1024);
		b.putInt(92, size * size);
		return b.array();
	}

	private static GameUI gameUI(final DataSource data) throws ReflectiveOperationException {
		final Field unsafe = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
		unsafe.setAccessible(true);
		final GameUI gameUI = (GameUI) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(GameUI.class);
		for (final String name : new String[] { "dataSource", "pathToTexture", "fileToTexture", "missingTextures" }) {
			final Field field = GameUI.class.getDeclaredField(name);
			field.setAccessible(true);
			field.set(gameUI, "dataSource".equals(name) ? data : new HashMap<>());
		}
		return gameUI;
	}

	@Test
	void anIconFileNamedInTwoSpellingsIsHeldOnce() throws ReflectiveOperationException {
		final GameUI gameUI = gameUI(data());
		final Object texture = gameUI.loadTexture("Icons\\BTNPeasant.blp");
		assertNotNull(texture);
		final int readOnce = this.read;
		assertSame(texture, gameUI.loadTexture("icons/btnpeasant.tga"));
		assertSame(texture, gameUI.loadTexture("ICONS\\BTNPeasant"));
		assertEquals(readOnce, this.read);
		assertEquals(1, this.uploads);
	}
}
