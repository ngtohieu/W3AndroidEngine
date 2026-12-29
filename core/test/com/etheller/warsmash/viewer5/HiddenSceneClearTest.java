package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL20;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** A hidden scene, as the portrait a map script hides, leaves the colours under it. */
class HiddenSceneClearTest {
	private static final class ClearCounting extends NoDrawing {
		private int colorClears;

		@Override
		public void glClear(final int mask) {
			if ((mask & GL20.GL_COLOR_BUFFER_BIT) != 0) {
				this.colorClears++;
			}
		}
	}

	@Test
	void aHiddenSceneClearsNoColour() {
		final ClearCounting gl = new ClearCounting();
		final Runnable restore = gl.install();
		try {
			final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
			viewer.gl = gl;
			TestObjects.set(viewer, "canvas", new CanvasProvider() {
				@Override
				public float getWidth() {
					return 800;
				}

				@Override
				public float getHeight() {
					return 600;
				}
			});
			final Scene scene = new SimpleScene(viewer, (SceneLightManager) Proxy.newProxyInstance(
					getClass().getClassLoader(), new Class<?>[] { SceneLightManager.class },
					(proxy, method, args) -> null));
			scene.startFrame();
			assertEquals(1, gl.colorClears);
			scene.show = false;
			scene.startFrame();
			assertEquals(1, gl.colorClears);
		}
		finally {
			restore.run();
		}
	}
}
