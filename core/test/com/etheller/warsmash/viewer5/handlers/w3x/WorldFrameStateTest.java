package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.testing.CountingDrawing;
import com.etheller.warsmash.testing.CountingDrawing.Kind;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.ParticleEmitter2Object;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.CliffMesh;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.IVec3;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.RenderCorners;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.TerrainShaders;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;

/** What a frame of a fight asks the driver for that it was asked for already. */
class WorldFrameStateTest extends WorldFrameRig {
	private static final String SHADOW = "shadow, start";
	private static final String SOLID = "models, solid";
	private static final String SEE_THROUGH = "models, see-through and particles";

	private static CountingDrawing counted;
	private boolean forgetful;
	private boolean hd;

	private static final class DrawnGround extends Terrain {
		private DrawnGround() throws Exception {
			super(null, null, null, null, null, null, null, null, null);
		}

		@Override
		public void update(final float deltaTime) {
		}

		@Override
		public void renderGround(final DynamicShadowManager dynamicShadowManager) {
			counted.pass("terrain");
			super.renderGround(dynamicShadowManager);
		}

		@Override
		public void renderCliffs() {
			counted.pass("cliffs");
			super.renderCliffs();
		}

		@Override
		public void renderUberSplats(final boolean onTopLayer) {
			counted.pass("splats");
			super.renderUberSplats(onTopLayer);
			counted.pass(onTopLayer ? "end" : SOLID);
		}

		@Override
		public void renderWater(final DynamicShadowManager dynamicShadowManager) {
			counted.pass("water");
			super.renderWater(dynamicShadowManager);
			counted.pass(SEE_THROUGH);
		}
	}

	@Override
	NoDrawing driver() {
		return counted = this.forgetful ? new CountingDrawing() {
			@Override
			protected void drawn(final String call) {
				super.drawn(call);
				if (DrawState.isTracking()) {
					DrawState.begin();
				}
			}
		} : new CountingDrawing();
	}

	@Override
	Terrain ground() throws Exception {
		final DrawnGround ground = TestObjects.allocate(DrawnGround.class);
		final WebGL webGL = this.map.webGL;
		TestObjects.set(ground, "groundShader",
				webGL.createShaderProgram(TerrainShaders.Terrain.vert(), TerrainShaders.Terrain.frag));
		TestObjects.set(ground, "cliffShader",
				webGL.createShaderProgram(TerrainShaders.Cliffs.vert(), TerrainShaders.Cliffs.frag));
		TestObjects.set(ground, "waterShader",
				webGL.createShaderProgram(TerrainShaders.Water.vert(), TerrainShaders.Water.frag));
		TestObjects.set(ground, "groundTextures", new ArrayList<>());
		TestObjects.set(ground, "groundSlots", new int[64]);
		TestObjects.set(ground, "shownTiles", new int[4]);
		TestObjects.set(ground, "groundBanks", TestObjects.get(new Banks(), "banks"));
		for (final String color : new String[] { "minShallowColorApplied", "maxShallowColorApplied", "minDeepColorApplied",
				"maxDeepColorApplied", "shaderMapBounds" }) {
			TestObjects.set(ground, color, new float[4]);
		}
		int name = 9000;
		for (final String picture : new String[] { "groundHeight", "groundCornerHeight", "groundTextureData", "shadowMap",
				"fogOfWarMap", "waterHeight", "waterExists", "waterTextureArray", "cliffTextureArray", "quadVertexBuffer",
				"quadIndexBuffer", "groundCornerHeightLinear" }) {
			TestObjects.set(ground, picture, name++);
		}
		final Corner[][] corners = new Corner[65][65];
		for (final Corner[] column : corners) {
			for (int i = 0; i < column.length; i++) {
				column[i] = TestObjects.allocate(Corner.class);
			}
		}
		TestObjects.set(ground, "corners", new RenderCorners(corners));
		final List<CliffMesh> meshes = new ArrayList<>();
		final List<IVec3> cliffs = new ArrayList<>();
		for (int i = 0; i < 20; i++) {
			final CliffMesh mesh = new CliffMesh("", null, Gdx.gl30);
			mesh.vertexBuffer = name++;
			mesh.uvBuffer = name++;
			mesh.normalBuffer = name++;
			mesh.indexBuffer = name++;
			mesh.instanceBuffer = name++;
			meshes.add(mesh);
			for (int k = 0; k < 10; k++) {
				cliffs.add(new IVec3(i, k, i));
			}
		}
		TestObjects.set(ground, "cliffMeshes", meshes);
		TestObjects.set(ground, "cliffs", cliffs);
		return ground;
	}

	/** The solid part of each model with the six pictures and the weights of an HD one. */
	@Override
	MdxModel build(final MdlxModel file) throws Exception {
		if (this.hd) {
			file.version = 1000;
			final MdlxMaterial material = file.getMaterials().get(0);
			material.shader = "Shader_HD_DefaultUnit";
			while (material.getLayers().size() < 6) {
				material.getLayers().add(material.getLayers().get(0));
			}
			final MdlxGeoset geoset = file.getGeosets().get(0);
			geoset.tangents = new float[12];
			geoset.skin = new short[24];
		}
		return super.build(file);
	}

	private static final class Banks {
		private final Object banks;

		private Banks() throws Exception {
			final java.lang.reflect.Constructor<?> constructor = Class
					.forName("com.etheller.warsmash.viewer5.handlers.w3x.environment.GroundBanks").getDeclaredConstructor();
			constructor.setAccessible(true);
			this.banks = constructor.newInstance();
		}
	}

	/** A texture of its own for each model, which the files of the rig do not have. */
	private static final class Picture extends Texture {
		private final int handle = Gdx.gl.glGenTexture();

		private Picture(final ModelViewer viewer) {
			super(viewer, ".blp", null, null, null);
		}

		@Override
		public void bind(final int unit) {
			this.viewer.webGL.bindTexture(this, unit);
		}

		@Override
		public void internalBind() {
			Gdx.gl.glBindTexture(getGlTarget(), this.handle);
		}

		@Override
		public int getWidth() {
			return 1;
		}

		@Override
		public int getHeight() {
			return 1;
		}

		@Override
		public int getGlTarget() {
			return GL20.GL_TEXTURE_2D;
		}

		@Override
		public int getGlHandle() {
			return this.handle;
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
		protected void load(final java.io.InputStream src, final Object options) {
		}

		@Override
		protected void error(final Exception e) {
		}
	}

	private void paint() {
		final Set<MdxModel> painted = new HashSet<>();
		for (final ModelInstance instance : this.map.worldScene.instances) {
			final MdxModel model = (MdxModel) instance.model;
			if (painted.add(model)) {
				final Picture picture = new Picture(this.map);
				model.getTextures().set(0, picture);
				for (final ParticleEmitter2Object fire : model.particleEmitters2) {
					TestObjects.set(fire, "internalTexture", picture);
				}
			}
		}
	}

	/** The first frame puts everything into the scene. */
	private void shadeAndPaint() {
		frame();
		paint();
		this.map.getDynamicShadowManager().setModelShadows(true);
		for (final ModelInstance instance : this.map.worldScene.instances) {
			((MdxComplexInstance) instance).groundShadow = true;
		}
		for (int i = 0; i < 100; i++) {
			frame();
		}
		counted.forgetCounts();
		counted.pass(SHADOW);
	}

	private static void print() {
		final StringBuilder head = new StringBuilder("BENCH pass");
		for (final Kind kind : Kind.values()) {
			head.append(" | ").append(kind);
		}
		System.out.println(head + " | bytes");
		for (final Map.Entry<String, CountingDrawing.Pass> entry : counted.passes.entrySet()) {
			final StringBuilder line = new StringBuilder("BENCH " + entry.getKey());
			for (final Kind kind : Kind.values()) {
				line.append(" | ").append(entry.getValue().calls(kind)).append(" (").append(entry.getValue().again(kind))
						.append(")");
			}
			System.out.println(line + " | " + entry.getValue().uploadedBytes);
		}
	}

	private static int sum(final Kind kind, final boolean onlyAgain, final String... names) {
		int sum = 0;
		for (final String name : names) {
			final CountingDrawing.Pass pass = counted.passes.get(name);
			sum += onlyAgain ? pass.again(kind) : pass.calls(kind);
		}
		return sum;
	}

	@Test
	void aHoleTileThatComesInLaterBringsItsGroundShader() throws Exception {
		final Terrain ground = this.map.terrain;
		final Object plain = TestObjects.get(ground, "groundShader");
		final Map<String, Integer> tiles = new HashMap<>();
		tiles.put("Ldrt", 0);
		TestObjects.set(ground, "groundTextureToId", tiles);
		TestObjects.set(ground, "groundShaderBanks", 3);
		final Method find = Terrain.class.getDeclaredMethod("findHoleImage");
		find.setAccessible(true);
		find.invoke(ground);
		assertSame(plain, TestObjects.get(ground, "groundShader"));
		assertEquals(3, TestObjects.get(ground, "groundShaderBanks"));
		tiles.put("Maph", 1);
		find.invoke(ground);
		final Object withHoles = TestObjects.get(ground, "groundShader");
		assertNotSame(plain, withHoles);
		assertEquals(0, TestObjects.get(ground, "groundShaderBanks"), "a new shader has none of its samplers set");
		find.invoke(ground);
		assertSame(withHoles, TestObjects.get(ground, "groundShader"));
	}

	@Test
	void theModelsBindNothingThatIsBound() {
		shadeAndPaint();
		frame();
		print();
		final String[] models = { SHADOW, SOLID, SEE_THROUGH };
		assertTrue(sum(Kind.DRAW, false, models) >= 1820);
		// the few that are left are the first of each pass, where nothing is known of what was before
		for (final Kind kind : new Kind[] { Kind.TEXTURE, Kind.BUFFER, Kind.ATTRIBUTE, Kind.UNIFORM }) {
			assertTrue(sum(kind, true, models) <= 10, () -> kind + " set again " + sum(kind, true, models));
		}
		assertTrue(sum(Kind.TEXTURE_UNIT, false, models) <= 20);
	}

	/** The fires between the models have their arrays in an object of their own. */
	@Test
	void theArraysAreNotSetUpAnewForEachFire() {
		shadeAndPaint();
		frame();
		assertTrue(sum(Kind.DRAW, false, SEE_THROUGH) >= 1000);
		assertEquals(0, sum(Kind.DIVISOR, false, SEE_THROUGH));
		// the blending and the depth mask change with each, the enabled arrays do not
		assertTrue(sum(Kind.SWITCH, false, SEE_THROUGH) <= 1100, () -> sum(Kind.SWITCH, false, SEE_THROUGH) + " switches");
	}

	@Test
	void theParticlesOfAllModelsAreUploadedTogether() {
		shadeAndPaint();
		frame();
		assertTrue(counted.passes.get(SEE_THROUGH).uploadedBytes > 100000);
		assertTrue(sum(Kind.UPLOAD, false, SEE_THROUGH) <= 2, () -> sum(Kind.UPLOAD, false, SEE_THROUGH) + " uploads");
	}

	@Test
	void theArraysOfTheCliffsAreSetUpOnce() {
		shadeAndPaint();
		frame();
		assertEquals(20, sum(Kind.DRAW, false, "cliffs"));
		assertEquals(0, sum(Kind.ATTRIBUTE, false, "cliffs"));
		assertEquals(0, sum(Kind.DIVISOR, false, "cliffs"));
		assertEquals(0, sum(Kind.BUFFER, false, "cliffs"));
	}

	/** The screens and the launcher each have one of their own, which nobody tells the viewer. */
	@Test
	void theVertexArrayObjectOfTheScreenIsBoundAgain() {
		shadeAndPaint();
		for (final int screen : new int[] { 77, 78 }) {
			Gdx.gl30.glBindVertexArray(screen);
			frame();
			assertEquals(screen, counted.vertexArrays());
			assertTrue(sum(Kind.VERTEX_ARRAYS, false, SEE_THROUGH) >= 1000);
		}
	}

	private void fightAgain() throws Exception {
		restore();
		this.units.clear();
		this.missiles.clear();
		startAgain();
		aFight();
	}

	/** An HD model does not turn the blending on for its layers, of which each sets what it needs. */
	@Test
	void solidModelsInHdDoNotSwitchTheBlending() throws Exception {
		this.hd = true;
		fightAgain();
		shadeAndPaint();
		frame();
		assertTrue(sum(Kind.DRAW, false, SOLID) >= 300);
		assertTrue(sum(Kind.SWITCH, false, SOLID) <= 20, () -> sum(Kind.SWITCH, false, SOLID) + " switches");
	}

	private List<String> drawsOfAFrame() {
		shadeAndPaint();
		counted.draws = new ArrayList<>();
		frame();
		// the shadows are drawn model by model, in an order that is another one in each run
		Collections.sort(counted.draws.subList(0, counted.passes.get(SHADOW).calls(Kind.DRAW)));
		return counted.draws;
	}

	/** The state at each draw is the one there is when every draw sets all of its own. */
	@Test
	void everyDrawIsMadeWithTheSameState() throws Exception {
		final List<String> draws = drawsOfAFrame();
		this.forgetful = true;
		fightAgain();
		final List<String> alone = drawsOfAFrame();
		assertTrue(draws.size() > 1800);
		assertEquals(alone.size(), draws.size());
		for (int i = 0; i < draws.size(); i++) {
			assertEquals(alone.get(i), draws.get(i));
		}
	}

	/** The next frame may have another fog than the one the programs still hold. */
	@Test
	void theModelsOfTheNextFrameAreInItsFog() {
		drawsOfAFrame();
		this.map.worldScene.fogSettings.end = 4321;
		counted.draws.clear();
		counted.forgetCounts();
		frame();
		final int modelDraws = counted.passes.get(SOLID).calls(Kind.DRAW) + counted.passes.get(SEE_THROUGH).calls(Kind.DRAW);
		assertTrue(modelDraws > 500, modelDraws + " draws");
		assertTrue(counted.draws.stream().filter(draw -> draw.contains("4321.0")).count() >= modelDraws);
	}

	/** The shader knows eleven banks of ground images, and all of them need an array, also where the map has fewer. */
	@Test
	void theGroundBindsTheBanksTheMapHas() {
		shadeAndPaint();
		final Object banks = TestObjects.get(this.map.terrain, "groundBanks");
		final int program = (Integer) TestObjects.get(TestObjects.get(this.map.terrain, "groundShader"), "program");
		for (int count = 1; count <= 3; count++) {
			frame();
			counted.forgetCounts();
			frame();
			assertEquals(6 + count, sum(Kind.TEXTURE, false, "terrain"));
			for (int bank = 0; bank < 11; bank++) {
				final int unit = counted.unitOf(program, "groundBank" + bank);
				assertEquals(3 + Math.min(bank, count - 1), unit);
				assertTrue(counted.isBound(unit, GL30.GL_TEXTURE_2D_ARRAY));
			}
			for (int slot = 0; slot < 6; slot++) {
				TestObjects.call(banks, "allocateSlot", new Class<?>[0]);
			}
			if (count == 1) {
				TestObjects.call(banks, "allocateSlot", new Class<?>[0]);
			}
		}
	}

	@Test
	void nothingIsMadeReadyForNoCliffsAndNoSplats() {
		((List<?>) TestObjects.get(this.map.terrain, "cliffs")).clear();
		((List<?>) TestObjects.get(this.map.terrain, "uberSplatModelsList")).clear();
		frame();
		counted.forgetCounts();
		frame();
		for (final Kind kind : new Kind[] { Kind.PROGRAM, Kind.TEXTURE, Kind.UNIFORM, Kind.BUFFER }) {
			assertEquals(0, sum(kind, false, "cliffs", "splats"), kind.toString());
		}
	}
}
