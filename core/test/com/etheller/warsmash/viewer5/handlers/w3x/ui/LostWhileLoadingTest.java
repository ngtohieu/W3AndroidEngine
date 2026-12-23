package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.WarsmashGdxGame;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.WarsmashGdxMultiScreenGame;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.RecordedContext;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** The menu that is taken down while it loads a game takes that game down with it. */
class LostWhileLoadingTest {
	private final RecordedContext context = new RecordedContext(new NoDrawing());
	private Runnable restore;
	private Viewer viewer;
	private MenuMapStart start;

	private static final class Viewer extends War3MapViewer {
		private int disposed;

		private Viewer() {
			super(null, null, null, null);
		}

		@Override
		public void dispose() {
			this.disposed++;
		}
	}

	@BeforeEach
	void aGameLoads() throws Exception {
		this.restore = this.context.install();
		this.viewer = TestObjects.allocate(Viewer.class);
		this.start = TestObjects.allocate(MenuMapStart.class);
		final Object loading = TestObjects.allocate(Class.forName(MenuMapStart.class.getName() + "$LoadingMap"));
		TestObjects.set(loading, "viewer", this.viewer);
		TestObjects.set(this.start, "loadingMap", loading);
	}

	@AfterEach
	void restore() {
		WarsmashGdxGame.VAO = 0;
		this.restore.run();
	}

	private WarsmashGdxMapScreen screen() {
		final WarsmashGdxMapScreen screen = TestObjects.allocate(WarsmashGdxMapScreen.class);
		TestObjects.set(screen, "viewer", this.viewer);
		TestObjects.set(screen, "screenManager", TestObjects.allocate(WarsmashGdxMultiScreenGame.class));
		return screen;
	}

	@Test
	void theMapThatIsRead() {
		this.start.dispose();
		this.start.dispose();
		assertEquals(1, this.viewer.disposed);
	}

	@Test
	void theGameWhoseScreenIsSetUp() {
		TestObjects.set(this.start, "startingScreen", screen());
		this.start.dispose();
		assertEquals(1, this.viewer.disposed);
		assertEquals(Collections.emptyList(), this.context.faults);
	}

	@Test
	void theGameOnTheScreenDoesNotBindTheMenusVertexArrayInTheNewContext() {
		final WarsmashGdxMapScreen screen = screen();
		final java.nio.IntBuffer names = java.nio.IntBuffer.allocate(2);
		Gdx.gl30.glGenVertexArrays(2, names);
		TestObjects.set(screen, "vaoGl", Gdx.gl30);
		TestObjects.set(screen, "previousVao", names.get(0));
		TestObjects.set(screen, "vao", names.get(1));
		final RecordedContext now = this.context.lose();
		screen.dispose();
		assertEquals(Collections.emptyList(), this.context.faults);
		assertEquals(Collections.emptyList(), now.faults);
	}
}
