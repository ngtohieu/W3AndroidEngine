package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.IntBuffer;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.launcher.LauncherBoard;

/** The running change of the menu picture covers the tooltip of the logo that was clicked to start it. */
class CoverOrderTest {
	@TempDir
	Path temp;
	private final Application app = Gdx.app;
	private final com.badlogic.gdx.Files files = Gdx.files;
	private final Graphics graphics = Gdx.graphics;
	private final GL20 gl = Gdx.gl;
	private final GL20 gl20 = Gdx.gl20;

	@SuppressWarnings("unchecked")
	private static <T> T nothing(final Class<T> type) {
		return (T) Proxy.newProxyInstance(CoverOrderTest.class.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> {
					if (method.getName().equals("glGetShaderiv") || method.getName().equals("glGetProgramiv")) {
						((IntBuffer) args[2]).put(0, (Integer) args[1] == GL20.GL_COMPILE_STATUS
								|| (Integer) args[1] == GL20.GL_LINK_STATUS ? 1 : 0);
					}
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
	}

	@AfterEach
	void stop() {
		Gdx.app = this.app;
		Gdx.files = this.files;
		Gdx.graphics = this.graphics;
		Gdx.gl = this.gl;
		Gdx.gl20 = this.gl20;
	}

	private static int drawn(final Gui gui) {
		try {
			final Field index = SpriteBatch.class.getDeclaredField("idx");
			index.setAccessible(true);
			return index.getInt(gui.batch) + gui.batch.totalRenderCalls;
		}
		catch (final ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	@Test
	void theCoverIsDrawnAfterTheTooltip() {
		assumeTrue(new File("C:/Windows/Fonts/arial.ttf").isFile()
				|| new File("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf").isFile());
		final LauncherArt art = new LauncherArt(new FolderDataSource(this.temp), false);
		final Gui gui = new Gui();
		final int[] atCover = new int[1];
		for (int frame = 0; frame < 3; frame++) {
			gui.begin(art, LauncherBoard.window(1280, 720, 100), 1280, 720);
			final int before = drawn(gui);
			gui.tip("another picture");
			gui.end(() -> atCover[0] = drawn(gui) - before);
			// a frame of the graphics here takes a second: the tip shows from the second frame on
			assertEquals(frame > 0, atCover[0] > 0);
		}
		assertTrue(atCover[0] > 0);
		art.dispose();
	}
}
