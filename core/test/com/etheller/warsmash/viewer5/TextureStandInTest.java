package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.testing.TestObjects;

/** What was out of view when the app left the screen is drawn from a small picture of its texture, not left out. */
class TextureStandInTest {
	private GL20 before;
	private TestViewer viewer;
	/** Width, height and the first pixel of every upload. */
	private final List<int[]> uploads = new ArrayList<>();

	private static final class TestViewer extends ModelViewer {
		int askedAgain;

		TestViewer() {
			super(null, null);
		}

		@Override
		public SceneLightManager createLightManager(final boolean simple) {
			return null;
		}

		@Override
		void reloadTexture(final RawOpenGLTextureResource texture) {
			this.askedAgain++;
		}
	}

	private static final class TestTexture extends RawOpenGLTextureResource {
		TestTexture(final ModelViewer viewer) {
			super(viewer, ".tga", null, "a.tga", null);
			this.ok = true;
		}

		@Override
		protected void load(final InputStream src, final Object options) {
		}

		@Override
		protected void lateLoad() {
		}
	}

	@BeforeEach
	void setUp() {
		this.before = Gdx.gl;
		Gdx.gl = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> {
					if ("glTexImage2D".equals(method.getName()) && (args[8] instanceof ByteBuffer)) {
						final ByteBuffer pixels = (ByteBuffer) args[8];
						this.uploads.add(new int[] { (Integer) args[3], (Integer) args[4],
								pixels.get(pixels.position()), pixels.remaining() });
					}
					return method.getReturnType() == int.class ? (Object) 1 : null;
				});
		this.viewer = TestObjects.allocate(TestViewer.class);
		this.viewer.gl = Gdx.gl;
	}

	@AfterEach
	void tearDown() {
		Gdx.gl = this.before;
	}

	private TestTexture texture(final int width, final int height) {
		final TestTexture texture = new TestTexture(this.viewer);
		final ByteBuffer pixels = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder());
		for (int i = 0; i < (width * height); i++) {
			pixels.put(i * 4, (byte) 7);
		}
		texture.update(width, height, pixels, false);
		assertEquals(0, pixels.position());
		this.uploads.clear();
		return texture;
	}

	@Test
	void textureOutOfViewWhenTheAppLeftIsDrawnFromItsSmallPicture() {
		this.viewer.setTextureStandIns(true);
		final TestTexture texture = texture(256, 64);
		assertTrue(texture.isEvictable());
		texture.evict();
		assertEquals(1, this.uploads.size());
		assertEquals("[32, 8, 7, 1024]", java.util.Arrays.toString(this.uploads.get(0)));
		assertFalse(texture.isPending(), "nothing to wait for: the model is drawn whole");

		texture.markDrawn();
		assertEquals(1, this.viewer.askedAgain);
		assertFalse(texture.isPending());
	}

	@Test
	void oddSizesFit() {
		this.viewer.setTextureStandIns(true);
		final TestTexture texture = texture(33, 100);
		texture.evict();
		assertEquals("[8, 25, 7, 800]", java.util.Arrays.toString(this.uploads.get(0)));
	}

	@Test
	void aTextureOfABudgetedDeviceWithoutSmallerLevelsHasOneToo() {
		this.viewer.setTextureBudget(1);
		final TestTexture texture = texture(64, 64);
		texture.evict();
		assertEquals("[32, 32, 7, 4096]", java.util.Arrays.toString(this.uploads.get(0)));
		assertFalse(texture.isPending());
	}

	@Test
	void whereTexturesStayNothingIsKept() {
		final TestTexture texture = texture(64, 64);
		texture.evict();
		assertTrue(this.uploads.isEmpty());
		assertTrue(texture.isPending());
	}
}
