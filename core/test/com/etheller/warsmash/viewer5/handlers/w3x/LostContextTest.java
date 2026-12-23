package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.RecordedContext;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Bounds;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.RawOpenGLTextureResource;
import com.etheller.warsmash.viewer5.RenderScaler;
import com.etheller.warsmash.viewer5.Resource;
import com.etheller.warsmash.viewer5.TextureLoadQueue;
import com.etheller.warsmash.viewer5.gl.CachedShaderProgram;
import com.etheller.warsmash.viewer5.handlers.blp.BlpTexture;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.CliffMesh;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.lightning.LightningEffectModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** The world after Android dropped the GL context while the app was away: all of it is let go and made again. */
class LostContextTest extends WorldFrameRig {
	private static RecordedContext context;

	@Override
	NoDrawing driver() {
		return context != null ? context : (context = new RecordedContext(new NoDrawing() {
			@Override
			public int glCheckFramebufferStatus(final int target) {
				return GL20.GL_FRAMEBUFFER_COMPLETE;
			}
		}));
	}

	@Override
	Terrain ground() throws Exception {
		final Terrain ground = super.ground();
		final Constructor<?> banks = Class.forName(Terrain.class.getPackage().getName() + ".GroundBanks")
				.getDeclaredConstructor();
		banks.setAccessible(true);
		TestObjects.set(ground, "groundBanks", banks.newInstance());
		TestObjects.set(ground, "cliffMeshes", new ArrayList<>());
		TestObjects.set(ground, "groundTextures", new ArrayList<>());
		return ground;
	}

	@Override
	MdxModel build(final MdlxModel file) throws Exception {
		final MdxModel model = super.build(file);
		resources().add(model);
		return model;
	}

	@AfterEach
	void forgetTheContext() {
		context = null;
	}

	/** What a map that is let go closes, and the rig has no use for. */
	@BeforeEach
	void whatADisposeCloses() {
		TestObjects.set(this.map, "deferredTextureLoads", new TextureLoadQueue(null, 0, 0));
	}

	@Test
	void theWorldIsLetGoWithoutTouchingTheNewContext() {
		for (int i = 0; i < 5; i++) {
			frame();
		}
		assertEquals(Collections.emptyList(), context.faults, "before the loss");
		final RecordedContext lost = context;
		final RecordedContext now = lost.lose();
		this.map.dispose();
		assertEquals(Collections.emptyList(), lost.faults);
		assertEquals(Collections.emptyList(), now.faults);
		assertEquals(Collections.emptyMap(), now.alive());
	}

	@Test
	void theNextWorldMakesEverythingOnceAndUsesNothingOfTheOneBefore() throws Exception {
		context.calls.clear();
		for (int i = 0; i < 5; i++) {
			frame();
		}
		final Map<String, Integer> firstCalls = new TreeMap<>(context.calls);
		final Map<String, Integer> first = context.alive();
		context = context.lose();
		this.map.dispose();
		final Map<String, Integer> madeByLoss = new TreeMap<>(context.made);
		restore();
		this.units.clear();
		this.missiles.clear();
		aFight();
		whatADisposeCloses();
		context.calls.clear();
		for (int i = 0; i < 5; i++) {
			frame();
		}
		assertEquals(firstCalls, context.calls, "no state is taken for set in the new context");
		assertEquals(Collections.emptyList(), context.faults);
		assertEquals(first, context.alive());
		context.made.forEach((kind, made) -> assertEquals(first.getOrDefault(kind, 0),
				made - madeByLoss.getOrDefault(kind, 0), kind));
	}

	/** The world and the map of every game but the last one are let go of whole: nothing that outlives them holds them. */
	@Test
	void tenGamesLeaveNoMoreThanOne() throws Exception {
		final List<WeakReference<War3MapViewer>> worlds = new ArrayList<>();
		final List<WeakReference<Resource>> resources = new ArrayList<>();
		Map<String, Integer> first = null;
		Set<String> firstThreads = null;
		for (int game = 0; game < 10; game++) {
			for (int i = 0; i < 5; i++) {
				frame();
			}
			worlds.add(new WeakReference<>(this.map));
			for (final Resource resource : resources()) {
				resources.add(new WeakReference<>(resource));
			}
			if (first == null) {
				first = context.alive();
				firstThreads = threads();
			}
			assertEquals(first, context.alive(), "game " + game);
			assertEquals(firstThreads, threads(), "game " + game);
			this.map.dispose();
			assertEquals(Collections.emptyMap(), context.alive(), "after game " + game);
			if (game < 9) {
				restore();
				this.units.clear();
				this.missiles.clear();
				aFight();
				whatADisposeCloses();
			}
		}
		assertEquals(Collections.emptyList(), context.faults);
		for (int tries = 0; (held(worlds) > 1) && (tries < 50); tries++) {
			System.gc();
			Thread.sleep(20);
		}
		assertEquals(1, held(worlds), "worlds");
		assertEquals(resources.size() / 10, held(resources), "models and textures");
	}

	/** Whatever of the settings a game had, and whatever the one before it had. */
	@Test
	void tenGamesWithDifferentSettingsLeaveNothing() throws Exception {
		final Set<Map<String, Integer>> different = new HashSet<>();
		for (int game = 0; game < 10; game++) {
			this.map.setRenderScale(new float[] { 1f, 0.5f, 0.8f }[game % 3]);
			this.map.setSharpen((game % 4) == 1 ? 0.5f : 0f);
			this.map.setHdrWanted((game % 5) > 2);
			frame();
			for (final ModelInstance instance : this.map.worldScene.instances) {
				((MdxComplexInstance) instance).groundShadow = true;
			}
			final DynamicShadowManager shadows = this.map.getDynamicShadowManager();
			shadows.setModelShadows((game % 2) == 0);
			shadows.setReceiveShadows((game % 4) == 0);
			for (int i = 0; i < 5; i++) {
				frame();
			}
			GameOptions.get().setUnitShadowMode((game % 3) == 2 ? GameOptions.UNIT_SHADOWS_OFF : GameOptions.UNIT_SHADOWS_FULL);
			frame();
			different.add(context.alive());
			this.map.dispose();
			GameOptions.get().setUnitShadowMode(GameOptions.UNIT_SHADOWS_FULL);
			assertEquals(Collections.emptyMap(), context.alive(), "after game " + game);
			assertEquals(Collections.emptyList(), context.faults, "game " + game);
			if (game < 9) {
				restore();
				this.units.clear();
				this.missiles.clear();
				aFight();
				whatADisposeCloses();
			}
		}
		assertTrue(different.size() > 3, different.toString());
	}

	private static int held(final List<? extends WeakReference<?>> references) {
		int count = 0;
		for (final WeakReference<?> reference : references) {
			if (reference.get() != null) {
				count++;
			}
		}
		return count;
	}

	private static Set<String> threads() {
		final Set<String> names = new TreeSet<>();
		for (final Thread thread : Thread.getAllStackTraces().keySet()) {
			names.add(thread.getName() + " " + thread.getId());
		}
		// the test runner's own come and go
		names.removeIf(name -> !name.matches("(?i).*(model|texture|scan|warsmash|update|lookup|save|sim).*"));
		return names;
	}

	@SuppressWarnings("unchecked")
	private Collection<Resource> resources() {
		return (Collection<Resource>) TestObjects.get(this.map, "resources");
	}

	/** A world whose last events still wait: they are played when the game is saved. */
	private static class WithWaitingEvents extends War3MapViewer {
		private int played;

		private WithWaitingEvents() {
			super(null, null, null, null);
		}

		@Override
		public void whileSimulationHeldCaughtUp(final Runnable action) {
			this.played++;
			final int texture = this.gl.glGenTexture();
			Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, texture);
			final LightningEffectModel lightning = TestObjects.allocate(LightningEffectModel.class);
			TestObjects.set(lightning, "viewer", this);
			TestObjects.set(lightning, "textureFilePath", "");
			TestObjects.set(lightning, "bounds", new Bounds());
			TestObjects.call(lightning, "loadTexture", new Class<?>[0]);
			final float[] center = { 0, 0 };
			new SplatModel(Gdx.gl30, null, new ArrayList<>(Collections.singletonList(new float[] { 0, 0, 200, 200, 1 })),
					center, null, false, false, false, false);
		}

		@Override
		public Resource load(final String src, final PathSolver pathSolver, final Object solverParams) {
			final BlpTexture texture = TestObjects.allocate(BlpTexture.class);
			TestObjects.set(texture, "viewer", this);
			return texture;
		}
	}

	@Test
	void theEventsPlayedBeforeTheSaveDoNotTouchTheNewContext() {
		final WithWaitingEvents world = TestObjects.allocate(WithWaitingEvents.class);
		world.gl = Gdx.gl;
		world.simulation = TestObjects.allocate(CSimulation.class);
		final WarsmashGdxMapScreen screen = TestObjects.allocate(WarsmashGdxMapScreen.class);
		TestObjects.set(screen, "viewer", world);
		final RecordedContext lost = context;
		context = lost.lose();
		final GL20 now = Gdx.gl;
		context.calls.clear();
		context.made.clear();
		screen.saveAfterContextLoss(null);
		assertEquals(1, world.played);
		assertEquals(Collections.emptyMap(), context.calls);
		assertEquals(Collections.emptyMap(), context.made);
		assertEquals(Collections.emptyList(), context.faults);
		assertSame(now, Gdx.gl);
		assertSame(now, Gdx.gl20);
		assertSame(now, Gdx.gl30);
	}

	private static final class MapsOwnTexture extends RawOpenGLTextureResource {
		private MapsOwnTexture(final War3MapViewer map) {
			super(map, ".blp", null, "war3mapImported\\own.blp", null);
		}

		@Override
		protected void load(final InputStream src, final Object options) {
		}

		@Override
		protected void lateLoad() {
		}
	}

	/** A cliff that was drawn, a mark on the ground, a lightning and a texture out of the map's file. */
	private void cliffsMarksLightningAndOwnTextures() throws Exception {
		final Terrain ground = this.map.terrain;
		final CliffMesh cliff = new CliffMesh("", null, Gdx.gl30);
		cliff.vertexBuffer = Gdx.gl30.glGenBuffer();
		cliff.uvBuffer = Gdx.gl30.glGenBuffer();
		cliff.normalBuffer = Gdx.gl30.glGenBuffer();
		cliff.indexBuffer = Gdx.gl30.glGenBuffer();
		cliff.instanceBuffer = Gdx.gl30.glGenBuffer();
		cliff.renderQueue(new float[4]);
		final CachedShaderProgram shader = new CachedShaderProgram("", "");
		cliff.render(shader);
		shader.dispose();
		TestObjects.set(ground, "cliffMeshes", new ArrayList<>(Collections.singletonList(cliff)));
		ground.addSplatBatchModel("mark", new SplatModel(Gdx.gl30, null,
				new ArrayList<>(Collections.singletonList(new float[] { 0, 0, 200, 200, 1 })), new float[2], null, false,
				false, false, false));
		final LightningEffectModel lightning = TestObjects.allocate(LightningEffectModel.class);
		lightning.elementBuffer = Gdx.gl.glGenBuffer();
		TestObjects.set(lightning, "viewer", this.map);
		this.map.lightningTypeToModel = new HashMap<>(Collections.singletonMap("CLPB", lightning));
		resources().add(new MapsOwnTexture(this.map));
	}

	@Test
	void cliffsMarksLightningAndOwnTexturesAreLetGoWithTheirContextAndMadeOnce() throws Exception {
		cliffsMarksLightningAndOwnTextures();
		final Map<String, Integer> first = context.alive();
		assertEquals(1, first.get("VertexArray"));
		final RecordedContext lost = context;
		context = lost.lose();
		this.map.dispose();
		assertEquals(Collections.emptyList(), lost.faults);
		assertEquals(Collections.emptyList(), context.faults);
		assertEquals(Collections.emptyMap(), context.alive());
		restore();
		this.units.clear();
		this.missiles.clear();
		aFight();
		whatADisposeCloses();
		cliffsMarksLightningAndOwnTextures();
		assertEquals(first, context.alive());
		this.map.dispose();
		assertEquals(Collections.emptyList(), context.faults);
		assertEquals(Collections.emptyMap(), context.alive());
	}

	@Test
	void theTargetsOfTheWorldsPictureAreLetGoWithTheirContext() {
		final int[] expected = { 1, 3, 1 };
		for (int kind = 0; kind < 3; kind++) {
			final RenderScaler scaler = new RenderScaler();
			scaler.setSharpen(kind == 0 ? 0 : 1);
			assertTrue(scaler.begin(800, 600, 0.5f, kind == 1));
			scaler.end(this.map.webGL, new Rectangle(0, 0, 800, 600), 0.5f);
			assertEquals(expected[kind], context.alive().get("Framebuffer"));
			final RecordedContext lost = context;
			context = lost.lose();
			scaler.disposeAll();
			assertEquals(Collections.emptyList(), lost.faults);
			assertEquals(Collections.emptyList(), context.faults);
		}
	}

	private static final class Environment extends Texture {
		private int disposed;

		private Environment() {
			super((TextureData) null);
		}

		@Override
		public void dispose() {
			this.disposed++;
		}
	}

	/** The targets and the buffer of the unit shadows, and the pictures of the surroundings that reflect. */
	private Environment[] shadowsAndSurroundings() {
		final DynamicShadowManager shadows = this.map.dynamicShadowManager;
		shadows.setModelShadows(true);
		shadows.setReceiveShadows(true);
		shadows.prepare(this.map.webGL);
		final Class<?>[] sizes = { GL30.class, int.class, int.class };
		assertEquals(true, TestObjects.call(shadows, "createMask", sizes, Gdx.gl30, 800, 600));
		assertEquals(2, context.alive().get("Framebuffer"));
		final Environment[] pictures = new Environment[2];
		for (int i = 0; i < 2; i++) {
			pictures[i] = TestObjects.allocate(Environment.class);
			final HdEnvironmentMaps maps = TestObjects.allocate(HdEnvironmentMaps.class);
			TestObjects.set(maps, "texture", pictures[i]);
			final Pixmap pixels = TestObjects.allocate(Pixmap.class);
			TestObjects.set(pixels, "disposed", true);
			TestObjects.set(maps, "pixmap", pixels);
			TestObjects.set(this.map, i == 0 ? "environmentMaps" : "portraitEnvironmentMaps", maps);
		}
		return pictures;
	}

	@Test
	void theUnitShadowsAreLetGoWithTheirContext() {
		shadowsAndSurroundings();
		final RecordedContext lost = context;
		context = lost.lose();
		this.map.dispose();
		assertEquals(Collections.emptyList(), lost.faults);
		assertEquals(Collections.emptyList(), context.faults);
	}

	@Test
	void theUnitShadowsAndTheSurroundingsEndWithTheGame() {
		final Environment[] pictures = shadowsAndSurroundings();
		this.map.dispose();
		assertEquals(Collections.emptyList(), context.faults);
		assertEquals(Collections.emptyMap(), context.alive());
		for (final Environment picture : pictures) {
			assertEquals(1, picture.disposed);
		}
	}

	@Test
	void theWorldLeavesNothingBehindInAContextThatStays() {
		for (int i = 0; i < 5; i++) {
			frame();
		}
		this.map.dispose();
		assertEquals(Collections.emptyList(), context.faults);
		assertEquals(Collections.emptyMap(), context.alive());
	}
}
