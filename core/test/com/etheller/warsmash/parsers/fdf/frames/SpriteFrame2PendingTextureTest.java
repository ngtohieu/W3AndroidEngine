package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.SceneLightManager;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.TextureMapper;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.PortraitCameraManager;

/** A model frame shows its whole model or nothing of it, while its textures are still on their way. */
class SpriteFrame2PendingTextureTest {
	private GL30 gl30Before;
	private Graphics graphicsBefore;
	private final TestTexture body = new TestTexture();
	private final TestTexture teamColor = new TestTexture();
	private MdxComplexInstance instance;
	private TestScene scene;
	private SpriteFrame2 frame;

	private static final class TestTexture extends Texture {
		int asked;

		TestTexture() {
			super(null, ".dds", null, "x.dds", null);
		}

		void pending(final boolean pending) {
			setPending(pending);
		}

		@Override
		public void markDrawn() {
			this.asked++;
		}

		@Override
		public void bind(final int unit) {
		}

		@Override
		public void internalBind() {
		}

		@Override
		public int getWidth() {
			return 0;
		}

		@Override
		public int getHeight() {
			return 0;
		}

		@Override
		public int getGlTarget() {
			return 0;
		}

		@Override
		public int getGlHandle() {
			return 0;
		}

		@Override
		public void setWrapS(final boolean wrapS) {
		}

		@Override
		public void setWrapT(final boolean wrapT) {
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

	private static final class TestScene extends SimpleScene {
		int updates;
		int opaque;
		int translucent;

		TestScene() {
			super(null, null);
		}

		@Override
		public void update(final float dt) {
			this.updates++;
		}

		@Override
		public void startFrame() {
		}

		@Override
		public void renderOpaque() {
			this.opaque++;
		}

		@Override
		public void renderTranslucent() {
			this.translucent++;
		}
	}

	private static final class TestViewer extends ModelViewer {
		TestViewer() {
			super(null, null);
		}

		@Override
		public SceneLightManager createLightManager(final boolean simple) {
			return null;
		}
	}

	private static final class TestBatch extends SpriteBatch {
		@Override
		public void begin() {
		}

		@Override
		public void end() {
		}
	}

	private static final class TestViewport extends Viewport {
		@Override
		public void apply(final boolean centerCamera) {
		}
	}

	@SuppressWarnings("unchecked")
	private static <T> T proxy(final Class<T> type) {
		return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Class<?> returned = method.getReturnType();
			return returned == int.class ? (Object) 0
					: returned == float.class ? (Object) 0f : returned == boolean.class ? (Object) false : null;
		});
	}

	@BeforeEach
	void setUp() {
		this.gl30Before = Gdx.gl30;
		this.graphicsBefore = Gdx.graphics;
		Gdx.gl30 = proxy(GL30.class);
		Gdx.graphics = proxy(Graphics.class);

		final TestViewer viewer = TestObjects.allocate(TestViewer.class);
		viewer.gl = proxy(GL20.class);
		viewer.webGL = TestObjects.allocate(WebGL.class);
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		TestObjects.set(model, "viewer", viewer);
		model.textures = new ArrayList<>();
		model.textures.add(this.body);
		this.instance = TestObjects.allocate(MdxComplexInstance.class);
		this.instance.model = model;
		this.instance.rendered = true;
		this.instance.textureMapper = new TextureMapper(model, new HashMap<>());
		this.instance.replaceableTextures = new Texture[] { null, this.teamColor };

		this.scene = TestObjects.allocate(TestScene.class);
		TestObjects.set(this.scene, "viewer", viewer);
		TestObjects.set(this.scene, "camera", new Camera());
		this.scene.camera.rect.set(0, 0, 10, 10);
		final PortraitCameraManager cameras = new PortraitCameraManager();
		cameras.setupCamera(this.scene);
		this.frame = TestObjects.allocate(SpriteFrame2.class);
		TestObjects.set(this.frame, "childFrames", new ArrayList<>());
		TestObjects.set(this.frame, "renderBounds", new Rectangle(0, 0, 10, 10));
		TestObjects.set(this.frame, "scene", this.scene);
		TestObjects.set(this.frame, "uiViewport", new TestViewport());
		TestObjects.set(this.frame, "portraitCameraManager", cameras);
		TestObjects.set(this.frame, "viewer", viewer);
		TestObjects.set(this.frame, "instance", this.instance);
	}

	@AfterEach
	void tearDown() {
		Gdx.gl30 = this.gl30Before;
		Gdx.graphics = this.graphicsBefore;
	}

	private void draw() {
		this.frame.internalRender(TestObjects.allocate(TestBatch.class), null, null);
	}

	private void assertDrawn(final int frames) {
		assertEquals(frames, this.scene.opaque);
		assertEquals(frames, this.scene.translucent);
	}

	@Test
	void modelIsDrawnOnceItsLastTextureIsReady() {
		this.body.pending(true);
		this.teamColor.pending(true);
		draw();
		assertDrawn(0);
		this.body.pending(false);
		draw();
		assertDrawn(0);
		this.teamColor.pending(false);
		draw();
		assertDrawn(1);
	}

	@Test
	void waitingModelKeepsItsClockAndItsVisibility() {
		this.body.pending(true);
		draw();
		draw();
		assertEquals(2, this.scene.updates);
		assertTrue(this.instance.rendered);
	}

	@Test
	void textureThatWasLetGoIsAskedForAtEveryDraw() {
		this.body.pending(true);
		draw();
		draw();
		assertEquals(2, this.body.asked);
		assertEquals(0, this.teamColor.asked);
	}

	@Test
	void frameWithoutAModelIsDrawn() {
		TestObjects.set(this.frame, "instance", null);
		draw();
		assertDrawn(1);
	}

	@Test
	void readinessFollowsTheTextures() {
		assertTrue(SpriteFrame2.isReadyToDraw(null));
		assertTrue(SpriteFrame2.isReadyToDraw(this.instance));
		this.teamColor.pending(true);
		assertFalse(SpriteFrame2.isReadyToDraw(this.instance));
		assertEquals(1, this.teamColor.asked);
	}
}
