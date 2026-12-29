package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Gdx2DPixmap;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.NoTexture;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.Quadtree;
import com.etheller.warsmash.viewer5.CanvasProvider;
import com.etheller.warsmash.viewer5.gl.ANGLEInstancedArrays;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.SceneUpdateWorkers;
import com.etheller.warsmash.viewer5.gl.ClientBuffer;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.gl.StreamBuffer;
import com.etheller.warsmash.viewer5.gl.VertexArrays;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxHandler;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MeleeUIMinimap;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;

/** A frame of a fight without a screen: units walking with their shadows and circles, missiles, effects and tags. */
abstract class WorldFrameRig {
	private static final int CORNERS = 65;
	static final int UNITS = 300;
	private static final int LOCAL_PLAYER = 0;
	static final int DEATH = 1;

	private Runnable restoreDriver;
	private Field currentOptions;
	private Object previousOptions;
	private ANGLEInstancedArrays previousArrays;
	private Object workers;
	int particlesDrawn;
	War3MapViewer map;
	final List<Walker> units = new ArrayList<>();
	final List<Missile> missiles = new ArrayList<>();
	private Runnable drawMinimap;
	private int frame;

	/** The ground itself is not drawn, only what lies on it. */
	private static final class FlatGround extends Terrain {
		private FlatGround() throws Exception {
			super(null, null, null, null, null, null, null, null, null);
		}

		@Override
		public void update(final float deltaTime) {
		}

		@Override
		public void renderGround(final DynamicShadowManager dynamicShadowManager) {
		}

		@Override
		public void renderCliffs() {
		}

		@Override
		public void renderWater(final DynamicShadowManager dynamicShadowManager) {
		}
	}

	/** A unit that is where the test puts it. */
	private static final class Walker extends CUnit {
		private float atX;
		private float atY;

		private Walker() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public float getX() {
			return this.atX;
		}

		@Override
		public float getY() {
			return this.atY;
		}
	}

	static final class Missile extends CProjectile {
		private Missile(final CUnit source, final CUnit target) {
			super(source.getX(), source.getY(), 900, target, true, source);
		}

		private void fly(final float toX, final float toY) {
			this.x = toX;
			this.y = toY;
		}

		@Override
		protected void onHitTarget(final CSimulation game) {
		}
	}

	NoDrawing driver() {
		return new NoDrawing();
	}

	/** The ground under the fight; its corners are laid down flat after it is made. */
	Terrain ground() throws Exception {
		return TestObjects.allocate(FlatGround.class);
	}

	private static Graphics clock(final Graphics before) {
		// made once: a frame must not be charged for the numbers this answers with
		final Object frameTime = 1 / 60f;
		final Object width = 800;
		final Object height = 600;
		return (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(), new Class<?>[] { Graphics.class },
				(proxy, method, args) -> {
					if (method.getReturnType() == float.class) {
						return frameTime;
					}
					if (method.getName().endsWith("Width")) {
						return width;
					}
					if (method.getName().endsWith("Height")) {
						return height;
					}
					return method.invoke(before, args);
				});
	}

	private static Object part(final String name) throws Exception {
		final Constructor<?> constructor = Class.forName(CUnit.class.getPackage().getName() + "." + name)
				.getDeclaredConstructor();
		constructor.setAccessible(true);
		return constructor.newInstance();
	}

	@BeforeEach
	void aFight() throws Exception {
		final Constructor<GameOptions> options = GameOptions.class.getDeclaredConstructor();
		options.setAccessible(true);
		this.currentOptions = GameOptions.class.getDeclaredField("current");
		this.currentOptions.setAccessible(true);
		this.previousOptions = this.currentOptions.get(null);
		this.currentOptions.set(null, options.newInstance());
		this.restoreDriver = driver().install();
		Gdx.graphics = clock(Gdx.graphics);
		this.previousArrays = Extensions.angleInstancedArrays;
		Extensions.angleInstancedArrays = new ANGLEInstancedArrays() {
			@Override
			public void glVertexAttribDivisorANGLE(final int index, final int divisor) {
				Gdx.gl30.glVertexAttribDivisor(index, divisor);
			}

			@Override
			public void glDrawElementsInstancedANGLE(final int mode, final int count, final int type,
					final int indicesOffset, final int instanceCount) {
			}

			@Override
			public void glDrawArraysInstancedANGLE(final int mode, final int first, final int count,
					final int instanceCount) {
				WorldFrameRig.this.particlesDrawn += instanceCount;
				Gdx.gl30.glDrawArraysInstanced(mode, first, count, instanceCount);
			}
		};
		// the scene's workers would make their share on threads nobody counts for
		SceneUpdateWorkers.workerCount();
		this.workers = worker("instance").get(null);
		worker("instance").set(null, null);
		this.map = viewer();
		final PathingGrid pathing = layTheGround();
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "pathingGrid", pathing);
		TestObjects.set(simulation, "unitData", TestObjects.allocate(CUnitData.class));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "gameDayHours", 24f);
		TestObjects.set(constants, "bulletDeathTime", 1f);
		TestObjects.set(simulation, "gameplayConstants", constants);
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "fogOfWar", new CPlayerFogOfWar(pathing));
		final List<CPlayer> players = new ArrayList<>();
		final EnumSet<?>[] alliances = new EnumSet<?>[16];
		Arrays.fill(alliances, EnumSet.noneOf(CAllianceType.class));
		TestObjects.set(player, "alliances", alliances);
		for (int i = 0; i < 16; i++) {
			players.add(player);
		}
		TestObjects.set(simulation, "players", players);
		this.map.simulation = simulation;
		this.map.localPlayerIndex = LOCAL_PLAYER;
		this.map.anyReady = true;
		this.map.worldScene.camera.viewport(new Rectangle(0, 0, 800, 600));
		this.map.worldScene.camera.ortho(-3000, 3000, -3000, 3000, -3000, 3000);
		marchIn();
		shootAndCast();
		layTheMinimap();
	}

	@AfterEach
	void restore() throws Exception {
		worker("instance").set(null, this.workers);
		Extensions.angleInstancedArrays = this.previousArrays;
		this.currentOptions.set(null, this.previousOptions);
		this.restoreDriver.run();
	}

	private static Field worker(final String name) throws Exception {
		final Field field = SceneUpdateWorkers.class.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	/** A viewer as its constructor makes it, which cannot run here: its first textures are made in native memory. */
	private static War3MapViewer viewer() throws Exception {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.gl = Gdx.gl;
		viewer.webGL = TestObjects.allocate(WebGL.class);
		viewer.webGL.gl = Gdx.gl;
		viewer.webGL.instancedArrays = Extensions.angleInstancedArrays;
		TestObjects.set(viewer.webGL, "shaderPrograms", new HashMap<>());
		TestObjects.set(viewer.webGL, "floatPrecision", "");
		TestObjects.set(viewer.webGL, "emptyTexture", NoTexture.make());
		TestObjects.set(viewer.webGL, "transparentTexture", NoTexture.make());
		final Texture[] standIns = new Texture[WebGL.StandIn.values().length];
		Arrays.setAll(standIns, i -> NoTexture.make());
		TestObjects.set(viewer.webGL, "standIns", standIns);
		TestObjects.set(viewer, "dataSource", noFiles());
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
		for (Class<?> type = War3MapViewer.class; type != Object.class; type = type.getSuperclass()) {
			for (final Field field : type.getDeclaredFields()) {
				field.setAccessible(true);
				final boolean collection = Collection.class.isAssignableFrom(field.getType())
						|| (field.getType() == Map.class);
				if (!Modifier.isStatic(field.getModifiers()) && (field.get(viewer) == null)
						&& (collection || Modifier.isFinal(field.getModifiers()))) {
					final Object value = empty(field.getType());
					if (value != null) {
						TestObjects.set(viewer, field.getName(), value);
					}
				}
			}
		}
		viewer.buffer = new ClientBuffer(Gdx.gl);
		viewer.emitterStream = new StreamBuffer(Gdx.gl30);
		viewer.emitterArrays = new VertexArrays(Gdx.gl30);
		viewer.gameTurnManager = GameTurnManager.PAUSED;
		viewer.debugDepth = 9999;
		viewer.setReplaySpeed(1);
		TestObjects.set(viewer, "scriptSounds", new ScriptSounds(null));
		TestObjects.set(viewer, "scriptDialogPause", (BooleanSupplier) () -> false);
		TestObjects.set(viewer, "timeScale", 1f);
		viewer.wc3PathSolver = PathSolver.DEFAULT;
		viewer.addHandler((MdxHandler) TestObjects.get(viewer, "mdxHandler"));
		TestObjects.set(viewer, "worldScene", viewer.addWorldScene());
		return viewer;
	}

	/** What a field of the kind starts with when it starts empty; null for what is only there later. */
	private static Object empty(final Class<?> type) throws Exception {
		if ((type == List.class) || (type == Collection.class)) {
			return new ArrayList<>();
		}
		if (type == Set.class) {
			return new HashSet<>();
		}
		if (type == Map.class) {
			return new HashMap<>();
		}
		for (final Constructor<?> constructor : type.getDeclaredConstructors()) {
			if ((constructor.getParameterCount() == 0) && (type != String.class)) {
				if (type.getName().startsWith("com.")) {
					constructor.setAccessible(true);
				}
				return constructor.newInstance();
			}
		}
		return null;
	}

	private static DataSource noFiles() {
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[] { DataSource.class },
				(proxy, method, args) -> {
					if (method.getName().equals("hashCode")) {
						return System.identityHashCode(proxy);
					}
					if (method.getName().equals("equals")) {
						return proxy == args[0];
					}
					final Class<?> returned = method.getReturnType();
					return returned == boolean.class ? (Object) false : returned == int.class ? (Object) 0 : null;
				});
	}

	private PathingGrid layTheGround() throws Exception {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = (CORNERS - 1) * 4;
		wpm.getSize()[1] = (CORNERS - 1) * 4;
		wpm.setPathing(new short[wpm.getSize()[0] * wpm.getSize()[1]]);
		final float[] centerOffset = { -4096, -4096 };
		final PathingGrid pathing = new PathingGrid(wpm, centerOffset);
		final Terrain terrain = ground();
		TestObjects.set(terrain, "columns", CORNERS);
		TestObjects.set(terrain, "rows", CORNERS);
		TestObjects.set(terrain, "mapSize", new int[] { CORNERS, CORNERS });
		TestObjects.set(terrain, "centerOffset", centerOffset);
		TestObjects.set(terrain, "groundCornerHeights", new float[CORNERS * CORNERS]);
		TestObjects.set(terrain, "waterHeights", new float[CORNERS * CORNERS]);
		TestObjects.set(terrain, "waterHeightOffset", -10f);
		TestObjects.set(terrain, "pathingGrid", pathing);
		TestObjects.set(terrain, "viewer", this.map);
		TestObjects.set(terrain, "webGL", this.map.webGL);
		TestObjects.set(terrain, "gl", Gdx.gl30);
		TestObjects.set(terrain, "camera", this.map.worldScene.camera);
		TestObjects.set(terrain, "uberSplatShader", this.map.webGL.createShaderProgram(W3xShaders.UberSplat.vert(), W3xShaders.UberSplat.frag));
		TestObjects.set(terrain, "uberSplatModels", new HashMap<>());
		TestObjects.set(terrain, "uberSplatModelsList", new ArrayList<>());
		TestObjects.set(terrain, "unitShadowSplatModels", new HashSet<>());
		TestObjects.set(terrain, "waterShadowSplatModels", new HashSet<>());
		this.map.terrain = terrain;
		this.map.walkableObjectsTree = new Quadtree<>(new Rectangle(-4096, -4096, 8192, 8192));
		return pathing;
	}

	static MdlxSequence sequence(final String name, final long start) {
		final MdlxSequence sequence = new MdlxSequence();
		sequence.name = name;
		sequence.interval = new long[] { start, start + 1000 };
		return sequence;
	}

	/** Two geosets of a triangle each, one see-through, on a bone; and a fire that burns all the time. */
	private MdxModel model() throws Exception {
		final MdlxModel file = new MdlxModel();
		file.getSequences().add(sequence("Stand", 0));
		file.getSequences().add(sequence("Death", 2000));
		file.getSequences().add(sequence("Attack - 1", 4000));
		file.getSequences().add(sequence("Attack - 2", 6000));
		final MdlxTexture texture = new MdlxTexture();
		texture.setPath("skin.blp");
		file.getTextures().add(texture);
		final MdlxBone bone = new MdlxBone();
		bone.setName("Bone");
		bone.setObjectId(0);
		file.getBones().add(bone);
		for (final MdlxLayer.FilterMode mode : new MdlxLayer.FilterMode[] { MdlxLayer.FilterMode.NONE,
				MdlxLayer.FilterMode.BLEND }) {
			final MdlxLayer layer = new MdlxLayer();
			layer.setFilterMode(mode);
			layer.setTextureId(0);
			final MdlxMaterial material = new MdlxMaterial();
			material.getLayers().add(layer);
			final MdlxGeoset geoset = new MdlxGeoset();
			geoset.setVertices(new float[] { 0, 0, 0, 50, 0, 0, 0, 0, 50 });
			geoset.setNormals(new float[9]);
			geoset.setFaces(new short[] { 0, 1, 2 });
			geoset.setFaceTypeGroups(new long[] { 4 });
			geoset.setFaceGroups(new long[] { 3 });
			geoset.setVertexGroups(new short[3]);
			geoset.setMatrixGroups(new long[] { 1 });
			geoset.setMatrixIndices(new long[] { 0 });
			geoset.setUvSets(new float[][] { new float[6] });
			geoset.setMaterialId(file.getMaterials().size());
			file.getMaterials().add(material);
			file.getGeosets().add(geoset);
		}
		final MdlxParticleEmitter2 fire = new MdlxParticleEmitter2();
		fire.setName("Fire");
		fire.setObjectId(1);
		fire.setEmissionRate(10);
		fire.setLifeSpan(0.5f);
		fire.setSpeed(50);
		fire.setRows(1);
		fire.setColumns(1);
		file.getParticleEmitters2().add(fire);
		file.getPivotPoints().add(new float[3]);
		file.getPivotPoints().add(new float[3]);
		return build(file);
	}

	MdxModel build(final MdlxModel file) throws Exception {
		final MdxModel model = new MdxModel((MdxHandler) TestObjects.get(this.map, "mdxHandler"), this.map, ".mdx",
				this.map.wc3PathSolver, "");
		// without an application the parts kept outside the heap are plain buffers, for which nothing native is asked
		final Application app = Gdx.app;
		Gdx.app = null;
		model.load(file);
		Gdx.app = app;
		TestObjects.set(model, "ok", true);
		return model;
	}

	private void marchIn() throws Exception {
		final CUnitType walker = TestObjects.allocate(CUnitType.class);
		TestObjects.set(walker, "movementType", PathingGrid.MovementType.FOOT);
		final List<RenderUnitType> types = new ArrayList<>();
		for (int i = 0; i < 12; i++) {
			types.add(new RenderUnitType(model(), null, null, null, null, 0, 0, 0, 0, false, 0, 270, 200, 1, null, null, 0,
					EnumSet.noneOf(AnimationTokens.SecondaryTag.class), EnumSet.noneOf(AnimationTokens.SecondaryTag.class),
					null, null, new Vector3(1, 1, 1), 1, 0, 0, 0.15f));
		}
		for (int i = 0; i < UNITS; i++) {
			final Walker unit = TestObjects.allocate(Walker.class);
			TestObjects.set(unit, "unitType", walker);
			TestObjects.set(unit, "life", 100f);
			TestObjects.set(unit, "abilities", new ArrayList<>());
			TestObjects.set(unit, "teamGlowShown", true);
			for (final String[] state : new String[][] { { "placement", "CUnitPlacementState" },
					{ "movement", "CUnitMovementState" }, { "death", "CUnitDeathState" },
					{ "visibility", "CUnitVisibilityState" }, { "illusionState", "CUnitIllusionState" },
					{ "production", "CUnitProductionState" }, { "stats", "CUnitStatsState" } }) {
				TestObjects.set(unit, state[0], part(state[1]));
			}
			TestObjects.set(TestObjects.get(unit, "stats"), "maximumLife", 100);
			this.units.add(unit);
			place(i);
			final RenderUnit shown = new RenderUnit(this.map, unit.getX(), unit.getY(), 0, 0, 0, false, LOCAL_PLAYER, unit,
					types.get(i % types.size()), null, 100, 200, 270, 1);
			this.map.widgets.add(shown);
			this.map.units.add(shown);
			shown.shadow = this.map.terrain.addUnitShadowSplat("shadow.blp", unit.getX() - 50, unit.getY() - 50,
					unit.getX() + 50, unit.getY() + 50, 3, new float[] { 1, 1, 1, 0.5f }, false);
			shown.assignSelectionCircle(this.map.terrain.addUnitShadowSplat("circle.blp", unit.getX() - 60,
					unit.getY() - 60, unit.getX() + 60, unit.getY() + 60, 5, new float[] { 0, 1, 0, 1 }, false));
		}
	}

	/** Round and round, so that every frame is like every other. */
	private void place(final int index) {
		final double angle = (this.frame + (index * 7)) * 0.02;
		final Walker unit = this.units.get(index);
		unit.atX = (float) ((((index % 20) - 10) * 250) + (Math.cos(angle) * 100));
		unit.atY = (float) ((((index / 20) - 8) * 300) + (Math.sin(angle) * 100));
	}

	private void shootAndCast() throws Exception {
		final MdxModel shot = model();
		final MdxModel flash = model();
		for (int i = 0; i < 100; i++) {
			final Missile missile = new Missile(this.units.get(i), this.units.get(i + 100));
			this.missiles.add(missile);
			final MdxComplexInstance instance = (MdxComplexInstance) shot.addInstance();
			instance.setLocation(missile.getX(), missile.getY(), 60);
			instance.setScene(this.map.worldScene);
			this.map.projectiles.add(new RenderProjectile(missile, instance, 60, 0.15f, this.map));
		}
		for (int i = 0; i < 100; i++) {
			final MdxComplexInstance instance = (MdxComplexInstance) flash.addInstance();
			instance.setLocation(this.units.get(i).getX(), this.units.get(i).getY(), 0);
			instance.setScene(this.map.worldScene);
			this.map.projectiles.add(new RenderSpellEffect(instance, this.map, 0, RenderSpellEffect.STAND_ONLY,
					EnumSet.noneOf(AnimationTokens.SecondaryTag.class)).holdUntilDestroyed());
		}
		for (int i = 0; i < 50; i++) {
			this.map.textTags.add(new TextTag(new Vector3(i, i, 0), new Vector2(0, 0.03f), "+12", Color.GOLD, 10000, 9000,
					0.024f, i));
		}
	}

	/** The interface draws the minimap once a frame; its fog, a picture made in native memory, is not filled here. */
	private void layTheMinimap() {
		final Texture picture = TestObjects.allocate(Texture.class);
		final Texture[] colors = new Texture[12];
		Arrays.fill(colors, picture);
		final Texture[] icons = new Texture[6];
		Arrays.fill(icons, picture);
		final MeleeUIMinimap minimap = new MeleeUIMinimap(new Rectangle(0, 0, 200, 200),
				new Rectangle(-4096, -4096, 8192, 8192), picture, colors, icons);
		TestObjects.set(minimap, "lineTexture", picture);
		final Gdx2DPixmap pixels = TestObjects.allocate(Gdx2DPixmap.class);
		TestObjects.set(pixels, "width", 64);
		TestObjects.set(pixels, "height", 64);
		final Pixmap fog = TestObjects.allocate(Pixmap.class);
		TestObjects.set(fog, "pixmap", pixels);
		TestObjects.set(minimap, "fogPixmap", fog);
		TestObjects.set(minimap, "fogTexture", picture);
		TestObjects.set(minimap, "fogRefreshedMillis", Long.MAX_VALUE / 2);
		minimap.setObserverView(true);
		final CSimulation game = this.map.simulation;
		final CPlayer player = game.getPlayer(LOCAL_PLAYER);
		final NoBatch batch = TestObjects.allocate(NoBatch.class);
		this.drawMinimap = () -> {
			batch.drawn = 0;
			minimap.render(game, batch, this.map.units, this.map.getFogGhosts(), game.getPathingGrid(),
					player.getFogOfWar(), player);
			assertTrue(batch.drawn > this.map.units.size());
		};
	}

	private static final class NoBatch extends SpriteBatch {
		private int drawn;

		@Override
		public void setColor(final float r, final float g, final float b, final float a) {
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height) {
			this.drawn++;
		}
	}

	/** The next frame is the first one again. */
	void startAgain() {
		this.frame = 0;
	}

	void frame() {
		this.frame++;
		for (int i = 0; i < UNITS; i++) {
			place(i);
		}
		for (int i = 0; i < this.missiles.size(); i++) {
			final double angle = (this.frame + (i * 5)) * 0.05;
			this.missiles.get(i).fly((float) (Math.cos(angle) * 2000), (float) (Math.sin(angle) * 2000));
		}
		this.map.update();
		this.map.render();
		this.drawMinimap.run();
	}
}
