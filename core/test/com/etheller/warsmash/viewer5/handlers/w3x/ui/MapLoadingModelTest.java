package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.Resource;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxViewer;

/** The menu lives on through the games started from it, and must not collect the loading screens of their maps. */
class MapLoadingModelTest {
	private MenuLoadingScreen loadingScreen;
	private MdxViewer viewer;
	private Frame background;

	private static final class File extends Resource {
		private final DataSource source;
		private int disposed;

		private File(final ModelViewer viewer, final String path) {
			super(viewer, ".blp", null, path);
			this.source = viewer.dataSource;
		}

		@Override
		public void dispose() {
			this.disposed++;
		}

		@Override
		protected void lateLoad() {
		}

		@Override
		protected void load(final InputStream src, final Object options) {
		}

		@Override
		protected void error(final Exception e) {
		}
	}

	private static final class Frame extends SpriteFrame {
		private boolean cleared;

		private Frame() {
			super(null, null, null, null);
		}

		@Override
		public void setModel(final MdxModel model) {
			this.cleared = model == null;
		}
	}

	/** Loads a model as its files: itself, a texture of its own and one of the game's. */
	private static final class Viewer extends MdxViewer {
		private Viewer() {
			super(null, null, null);
		}

		@Override
		public Resource load(final String src, final PathSolver pathSolver, final Object solverParams) {
			for (final String path : new String[] { src, src + ".blp", "Textures\\white.blp" }) {
				final String key = path.toLowerCase(Locale.ROOT);
				if (!this.fetchCache.containsKey(key)) {
					final File file = new File(this, path);
					this.resources.add(file);
					this.fetchCache.put(key, file);
				}
			}
			return TestObjects.allocate(MdxModel.class);
		}
	}

	private static DataSource source() {
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[] { DataSource.class },
				(proxy, method, arguments) -> method.getName().equals("equals") ? (Object) (proxy == arguments[0])
						: method.getReturnType() == boolean.class ? (Object) false : null);
	}

	@BeforeEach
	void setUp() {
		this.viewer = TestObjects.allocate(Viewer.class);
		TestObjects.set(this.viewer, "resources", new ArrayList<>());
		TestObjects.set(this.viewer, "fetchCache", new HashMap<>());
		TestObjects.set(this.viewer, "textureMappers", new HashMap<>());
		TestObjects.set(this.viewer, "dataSource", source());
		final GameUI rootFrame = TestObjects.allocate(GameUI.class);
		TestObjects.set(rootFrame, "modelViewer", this.viewer);
		final MenuUI menu = TestObjects.allocate(MenuUI.class);
		TestObjects.set(menu, "viewer", this.viewer);
		TestObjects.set(menu, "rootFrame", rootFrame);
		this.background = TestObjects.allocate(Frame.class);
		this.loadingScreen = new MenuLoadingScreen(menu);
		TestObjects.set(this.loadingScreen, "loadingBackground", this.background);
		final File white = new File(this.viewer, "Textures\\white.blp");
		this.viewer.resources.add(white);
		this.viewer.fetchCache.put("textures\\white.blp", white);
	}

	private void show(final DataSource map) throws ReflectiveOperationException {
		final Method show = MenuLoadingScreen.class.getDeclaredMethod("setSpriteFrameModelFrom", DataSource.class,
				SpriteFrame.class, String.class);
		show.setAccessible(true);
		try {
			show.invoke(this.loadingScreen, map, this.background, "LoadingScreen.mdx");
		}
		catch (final InvocationTargetException e) {
			throw new IllegalStateException(e.getCause());
		}
	}

	@Test
	void aMapsLoadingModelGoesWhenItsGameIsShown() throws ReflectiveOperationException {
		for (int game = 0; game < 10; game++) {
			final DataSource map = source();
			show(map);
			final List<Resource> shown = new ArrayList<>(this.viewer.resources);
			assertEquals(3, shown.size());
			assertSame(map, ((File) shown.get(1)).source);

			this.loadingScreen.releaseTextures();
			assertTrue(this.background.cleared);
			assertEquals(1, this.viewer.resources.size());
			assertEquals(Arrays.asList(0, 1, 1), Arrays.asList(((File) shown.get(0)).disposed,
					((File) shown.get(1)).disposed, ((File) shown.get(2)).disposed));
		}
		assertTrue(this.viewer.fetchCache.containsKey("textures\\white.blp"));
	}

	@Test
	void aModelOfTheGameUnderTheSameNameStays() throws ReflectiveOperationException {
		show(source());
		final File same = new File(this.viewer, "LoadingScreen.mdx");
		this.viewer.resources.add(same);
		this.viewer.fetchCache.put("loadingscreen.mdx", same);
		this.loadingScreen.releaseTextures();
		assertSame(same, this.viewer.fetchCache.get("loadingscreen.mdx"));
		assertEquals(0, same.disposed);

		this.background.cleared = false;
		this.loadingScreen.releaseTextures();
		assertFalse(this.background.cleared, "a screen of the game's own model keeps it");
	}
}
