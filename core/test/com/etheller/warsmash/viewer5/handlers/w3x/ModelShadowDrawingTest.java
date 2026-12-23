package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/** The model shadows: which of the units and trees in view cast one, in which order, and what a frame allocates. */
class ModelShadowDrawingTest {
	private static final int CORNERS = 65;
	private Runnable restoreDriver;
	private Field currentOptions;
	private Object previousOptions;
	private WorldScene scene;
	private Terrain terrain;
	private WebGL webGL;
	private DynamicShadowManager shadows;

	@BeforeEach
	void aSceneOfCasters() throws ReflectiveOperationException {
		final Constructor<GameOptions> options = GameOptions.class.getDeclaredConstructor();
		options.setAccessible(true);
		this.currentOptions = GameOptions.class.getDeclaredField("current");
		this.currentOptions.setAccessible(true);
		this.previousOptions = this.currentOptions.get(null);
		this.currentOptions.set(null, options.newInstance());
		this.restoreDriver = new NoDrawing().install();
		this.scene = TestObjects.allocate(WorldScene.class);
		final Camera camera = new Camera();
		camera.viewport(new Rectangle(0, 0, 800, 600));
		camera.ortho(-3000, 3000, -3000, 3000, -3000, 3000);
		camera.update();
		TestObjects.set(this.scene, "camera", camera);
		TestObjects.set(this.scene, "instances", new ArrayList<ModelInstance>());
		this.scene.show = true;
		final List<MdxModel> models = new ArrayList<>();
		for (int i = 0; i < 12; i++) {
			final MdxModel model = TestObjects.allocate(MdxModel.class);
			TestObjects.set(model, "opaqueGroups", new ArrayList<>());
			TestObjects.set(model, "translucentGroups", new ArrayList<>());
			models.add(model);
		}
		for (int i = 0; i < 900; i++) {
			final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
			TestObjects.set(instance, "model", models.get((i * 7) % 12));
			TestObjects.set(instance, "worldLocation", new Vector3(((i * 37) % 60) * 90 - 2700, ((i * 53) % 61) * 90 - 2700, 0));
			instance.rendered = true;
			instance.groundShadow = (i % 3) == 0;
			instance.sceneryShadow = !instance.groundShadow;
			this.scene.instances.add(instance);
		}
		this.terrain = TestObjects.allocate(Terrain.class);
		TestObjects.set(this.terrain, "centerOffset", new float[] { -4096, -4096 });
		TestObjects.set(this.terrain, "mapSize", new int[] { CORNERS, CORNERS });
		TestObjects.set(this.terrain, "columns", CORNERS);
		TestObjects.set(this.terrain, "rows", CORNERS);
		TestObjects.set(this.terrain, "groundCornerHeights", new float[CORNERS * CORNERS]);
		this.webGL = TestObjects.allocate(WebGL.class);
		this.webGL.gl = Gdx.gl;
		TestObjects.set(this.webGL, "shaderPrograms", new java.util.HashMap<>());
		this.shadows = new DynamicShadowManager();
		this.shadows.setModelShadows(true);
		this.shadows.setSceneShadows(true);
		this.shadows.setReceiveShadows(true);
	}

	@AfterEach
	void restore() throws ReflectiveOperationException {
		this.currentOptions.set(null, this.previousOptions);
		this.restoreDriver.run();
	}

	private void draw() {
		assertTrue(this.shadows.renderUnitShadowMask(this.webGL, this.scene, this.terrain));
	}

	@Test
	void aFrameAllocatesNothing() {
		assertEquals(0, AllocatedBytes.perRun(this::draw));
	}

	@Test
	@SuppressWarnings("unchecked")
	void theCastersOfOneModelAreDrawnTogether() {
		draw();
		for (final String field : new String[] { "drawnCasters", "drawnScenery" }) {
			final List<MdxComplexInstance> drawn = (List<MdxComplexInstance>) TestObjects.get(this.shadows, field);
			assertTrue(drawn.size() > 90);
			final Map<Object, Boolean> before = new IdentityHashMap<>();
			Object last = null;
			for (final MdxComplexInstance instance : drawn) {
				if (instance.model != last) {
					last = instance.model;
					assertTrue(before.put(last, true) == null, "a model's casters are drawn in two parts");
				}
			}
			assertEquals(drawn.size(), new java.util.HashSet<>(drawn).size());
		}
	}
}
