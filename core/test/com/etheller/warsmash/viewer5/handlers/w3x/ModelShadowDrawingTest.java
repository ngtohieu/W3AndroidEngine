package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Bounds;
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
	private int depthFunc;
	private boolean depthTest;
	private int overlayDepthFunc;

	@BeforeEach
	void aSceneOfCasters() throws ReflectiveOperationException {
		final Constructor<GameOptions> options = GameOptions.class.getDeclaredConstructor();
		options.setAccessible(true);
		this.currentOptions = GameOptions.class.getDeclaredField("current");
		this.currentOptions.setAccessible(true);
		this.previousOptions = this.currentOptions.get(null);
		this.currentOptions.set(null, options.newInstance());
		this.restoreDriver = new NoDrawing() {
			@Override
			public void glDepthFunc(final int func) {
				ModelShadowDrawingTest.this.depthFunc = func;
			}

			@Override
			public void glEnable(final int cap) {
				ModelShadowDrawingTest.this.depthTest |= cap == GL20.GL_DEPTH_TEST;
			}

			@Override
			public void glDisable(final int cap) {
				ModelShadowDrawingTest.this.depthTest &= cap != GL20.GL_DEPTH_TEST;
			}

			@Override
			public void glDrawArrays(final int mode, final int first, final int count) {
				ModelShadowDrawingTest.this.overlayDepthFunc = ModelShadowDrawingTest.this.depthTest
						? ModelShadowDrawingTest.this.depthFunc
						: GL20.GL_ALWAYS;
			}
		}.install();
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
	void theShadowsLieOnlyWhereGroundIsDrawn() {
		draw();
		this.shadows.compositeUnitShadows(this.webGL);
		assertEquals(GL20.GL_GREATER, this.overlayDepthFunc, "the far plane is behind the ground and not behind the sky");
		assertEquals(GL20.GL_LEQUAL, this.depthFunc);
		assertTrue(this.depthTest);
	}

	@Test
	void aFrameAllocatesNothing() {
		assertEquals(0, AllocatedBytes.perRun(this::draw));
	}

	/** Gives the casters a size, and the light the shadows are as long as their casters are high and lie along x. */
	private void sizes() {
		for (final ModelInstance instance : this.scene.instances) {
			TestObjects.set(instance, "worldScale", new Vector3(1, 1, 1));
			final Bounds bounds = new Bounds();
			bounds.fromExtents(new float[] { -60, -60, 0 }, new float[] { 60, 60, 200 }, 0);
			TestObjects.set(((MdxComplexInstance) instance).model, "bounds", bounds);
		}
		this.shadows.setSunLight(new Vector3(-1, 0, 1).nor(), 0.5f);
	}

	@SuppressWarnings("unchecked")
	private Set<MdxComplexInstance> drawnScenery() {
		draw();
		return new HashSet<>((List<MdxComplexInstance>) TestObjects.get(this.shadows, "drawnScenery"));
	}

	/** A dense wood in the middle of the view and a row of single trees at its edge, one tree more than may cast. */
	private List<MdxComplexInstance> woodAndSingleTrees() {
		final List<MdxComplexInstance> single = new ArrayList<>();
		final List<ModelInstance> trees = new ArrayList<>(this.scene.instances.subList(0, 101));
		this.scene.instances.clear();
		this.scene.instances.addAll(trees);
		for (int i = 0; i < trees.size(); i++) {
			final MdxComplexInstance tree = (MdxComplexInstance) trees.get(i);
			tree.groundShadow = false;
			tree.sceneryShadow = true;
			if (i < 5) {
				tree.worldLocation.set(-2000, (i * 700) - 1400, 0);
				single.add(tree);
			}
			else {
				tree.worldLocation.set((((i - 5) % 12) * 80) - 440, (((i - 5) / 12) * 80) - 280, 0);
			}
		}
		return single;
	}

	@Test
	void theReforgedGraphicsLeaveOutTheTreesWhoseShadowsFallOnTrees() {
		final List<MdxComplexInstance> single = woodAndSingleTrees();
		sizes();
		assertFalse(drawnScenery().containsAll(single), "the nearest to the middle come first");
		this.shadows.setReforgedLight(1.3f, 0.2f);
		final Set<MdxComplexInstance> drawn = drawnScenery();
		assertEquals(96, drawn.size());
		assertTrue(drawn.containsAll(single));
	}

	@Test
	void withRoomForAllNoneIsLeftOut() {
		woodAndSingleTrees();
		this.scene.instances.subList(96, 101).clear();
		sizes();
		this.shadows.setReforgedLight(1.3f, 0.2f);
		assertEquals(96, drawnScenery().size());
	}

	@Test
	void theChoiceOfTreesAllocatesNothing() {
		sizes();
		this.shadows.setReforgedLight(1.3f, 0.2f);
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
