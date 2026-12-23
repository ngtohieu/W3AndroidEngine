package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.launcher.LauncherLog;
import com.etheller.warsmash.launcher.SkinArt;

/** Fonts and pictures of the game data that are damaged leave the launcher with the ones it has without them. */
class DamagedLauncherArtTest {
	/** A font the system has; the launcher takes one of these when the game data has none. */
	private static final String SYSTEM_FONT = new File("C:/Windows/Fonts/arial.ttf").isFile()
			? "C:/Windows/Fonts/arial.ttf" : "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf";

	@TempDir
	Path temp;
	private final List<String> log = Collections.synchronizedList(new ArrayList<>());
	private final Application app = Gdx.app;
	private final com.badlogic.gdx.Files files = Gdx.files;
	private final Graphics graphics = Gdx.graphics;
	private final GL20 gl = Gdx.gl;
	private final GL20 gl20 = Gdx.gl20;
	private LauncherArt art;

	@SuppressWarnings("unchecked")
	private static <T> T nothing(final Class<T> type) {
		return (T) Proxy.newProxyInstance(DamagedLauncherArtTest.class.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> {
					final Class<?> result = method.getReturnType();
					return method.getName().equals("absolute") ? new FileHandle((String) args[0])
							: result == int.class ? (Object) 1
									: result == boolean.class ? (Object) Boolean.FALSE : result == float.class ? (Object) 1f : null;
				});
	}

	@BeforeEach
	void start() {
		GdxNativesLoader.load();
		Gdx.app = nothing(Application.class);
		Gdx.files = nothing(com.badlogic.gdx.Files.class);
		Gdx.graphics = nothing(Graphics.class);
		Gdx.gl20 = nothing(GL20.class);
		Gdx.gl = Gdx.gl20;
		LauncherLog.setSink((level, message, error) -> this.log.add(message));
	}

	@AfterEach
	void stop() {
		if (this.art != null) {
			this.art.dispose();
		}
		Gdx.app = this.app;
		Gdx.files = this.files;
		Gdx.graphics = this.graphics;
		Gdx.gl = this.gl;
		Gdx.gl20 = this.gl20;
		LauncherLog.setSink((level, message, error) -> {
		});
	}

	private void open(final String name, final String extension, final byte[] bytes) throws IOException {
		for (final SkinArt.Item item : SkinArt.items(false)) {
			if (item.name.equals(name)) {
				final File file = this.temp.resolve(item.path.replace('\\', '/') + extension).toFile();
				file.getParentFile().mkdirs();
				Files.write(file.toPath(), bytes);
			}
		}
		this.art = new LauncherArt(new FolderDataSource(this.temp), false);
	}

	/** The font with nothing in the table that tells where the outline of each letter is. */
	private static byte[] withoutLetters(final byte[] font) {
		final ByteBuffer tables = ByteBuffer.wrap(font);
		for (int i = 0; i < tables.getShort(4); i++) {
			final int entry = 12 + (i * 16);
			if (new String(font, entry, 4, StandardCharsets.US_ASCII).equals("loca")) {
				final int from = tables.getInt(entry + 8);
				Arrays.fill(font, from, from + tables.getInt(entry + 12), (byte) 0);
			}
		}
		return font;
	}

	@Test
	void aFontThatOpensButHasNoLettersIsReplacedByTheSystems() throws IOException {
		assumeTrue(new File(SYSTEM_FONT).isFile());
		open(SkinArt.FONT, "", withoutLetters(Files.readAllBytes(new File(SYSTEM_FONT).toPath())));
		for (int size = 20; size < 23; size++) {
			final BitmapFont font = this.art.font(size, size == 21);
			assertNotNull(font.getData().getGlyph('A'));
		}
		assertEquals(1, this.log.size(), this.log.toString());
	}

	@Test
	void aDamagedPictureIsToldOnce() throws Exception {
		open(SkinArt.SLIDER_BACKGROUND, ".blp", new byte[300]);
		assertNull(this.art.image(SkinArt.SLIDER_BACKGROUND));
		assertNull(this.art.muted(SkinArt.SLIDER_BACKGROUND));
		assertNull(this.art.frame(SkinArt.SLIDER_BACKGROUND));
		// The pictures are read beside the window's thread; what is told is counted when the last one came.
		final Field pictures = LauncherArt.class.getDeclaredField("pictures");
		pictures.setAccessible(true);
		final Field awaited = ArtPictures.class.getDeclaredField("awaited");
		awaited.setAccessible(true);
		final Set<?> onTheirWay = (Set<?>) awaited.get(pictures.get(this.art));
		assertFalse(onTheirWay.isEmpty());
		final long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
		while (!onTheirWay.isEmpty() && (System.nanoTime() < end)) {
			this.art.update();
			Thread.sleep(1);
		}
		assertTrue(onTheirWay.isEmpty());
		assertEquals(1, this.log.size(), this.log.toString());
	}
}
