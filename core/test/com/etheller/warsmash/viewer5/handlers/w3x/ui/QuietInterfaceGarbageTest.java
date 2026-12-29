package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.Gdx2DPixmap;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.etheller.warsmash.input.touch.VirtualCursor;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SingleStringFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPreset;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraRates;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.Extrapolator;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.PlayerPanelWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

/**
 * The whole interface, updated and drawn, in a game nothing happens in: a group of twelve selected, sixty units, two
 * heroes in the hero bar, two running timer dialogs whose second does not change, and a leaderboard. The game's own
 * frame files and models are left out; everything the interface runs again each frame is there.
 */
class QuietInterfaceGarbageTest {
	private static final int UNITS = 60;
	private static final int SELECTED = 12;
	private static final int HEROES = 2;
	private static final int TIMERS = 2;
	private static final int FIRST_TIMER_HANDLE = 100;
	private static final int MAP_TILES = 64;
	private static final int FRAMES = 100;
	/** Room for the iterators over the text messages and over the timer dialogs, whatever the heap's layout. */
	private static final long ALLOWED = 64;
	private static final List<Class<?>> SMALL_PARTS = Arrays.asList(Vector2.class, Vector3.class, Quaternion.class,
			Matrix4.class, Rectangle.class, Color.class);

	private static final class SmallTexture extends Texture {
		private SmallTexture() {
			super((String) null);
		}

		@Override
		public int getWidth() {
			return 64;
		}

		@Override
		public int getHeight() {
			return 64;
		}
	}

	private static final class NoBatch extends SpriteBatch {
		@Override
		public void setColor(final Color tint) {
		}

		@Override
		public void setColor(final float r, final float g, final float b, final float a) {
		}

		@Override
		public void draw(final Texture texture, final float[] vertices, final int offset, final int count) {
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height) {
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height,
				final float u, final float v, final float u2, final float v2) {
		}
	}

	/** The interface under the Hero Arena scheme when asked for; it keeps the screen points the stick looks at. */
	private static class ArenaUI extends MeleeUI {
		private boolean arena;
		private List<Integer> looksAt;

		private ArenaUI() {
			super(null, null, null, null, null, null, null, null, null, null);
		}

		@Override
		boolean arenaSchemeOn() {
			return this.arena;
		}

		@Override
		public boolean screenToWorld(final int screenX, final int screenY, final float[] out) {
			this.looksAt.add(screenX);
			this.looksAt.add(screenY);
			return false;
		}
	}

	private final SimFrame frame = new SimFrame();
	private final NoBatch batch = TestObjects.allocate(NoBatch.class);
	private final GlyphLayout glyphLayout = new GlyphLayout();
	private Input inputBefore;
	private Graphics graphicsBefore;
	private Object optionsBefore;
	private Method renderMinimap;
	private Object[] renderMinimapArguments;
	private MeleeUI ui;
	private War3MapViewer viewer;
	private GameUI root;

	@BeforeEach
	void setUp() throws ReflectiveOperationException {
		this.inputBefore = Gdx.input;
		this.graphicsBefore = Gdx.graphics;
		Gdx.input = answering(Input.class);
		Gdx.graphics = answering(Graphics.class);
		final GameOptions options = made(GameOptions.class);
		this.optionsBefore = TestObjects.get(options, "current");
		TestObjects.set(options, "current", options);

		this.ui = TestObjects.allocate(ArenaUI.class);
		TestObjects.set(this.ui, "heatRelief", new HeatRelief(null));
		TestObjects.set(this.ui, "arenaExtras", new ArenaExtras());
		this.viewer = part(War3MapViewer.class);
		TestObjects.set(this.ui, "war3MapViewer", this.viewer);
		makeGame();
		makeRoot();
		final List<RenderUnit> units = makeUnits();
		makeUiFrame();
		makeInterface(units);
		makeHeroBar();
		makeBoards();
		makeMinimap();
		this.renderMinimap = MeleeUI.class.getDeclaredMethod("renderMinimapLayer", SpriteBatch.class);
		this.renderMinimap.setAccessible(true);
		this.renderMinimapArguments = new Object[] { this.batch };
	}

	@AfterEach
	void tearDown() {
		Gdx.input = this.inputBefore;
		Gdx.graphics = this.graphicsBefore;
		TestObjects.set(TestObjects.allocate(GameOptions.class), "current", this.optionsBefore);
	}

	@Test
	void aFrameInWhichNothingHappens() {
		for (int i = 0; i < FRAMES; i++) {
			frame();
		}
		// what the stand-in for the keyboard and, on newer Java, the platform's strict sine ask for is not the engine's
		final long outside = garbage(() -> MeleeUIInput.isAltDown()) + garbage(this::cameraAngles);
		final long inside = garbage(this::frame) - outside;
		assertTrue(inside <= ALLOWED, inside + " bytes in a frame");
	}

	@Test
	void aFrameWithTheClockTheActionsAndATouchedPoint() throws ReflectiveOperationException {
		final GameOptions options = GameOptions.get();
		options.setShowClock(true);
		options.setShowActions(true);
		options.setShowTouchPoint(true);
		TestObjects.set(this.ui, "perfIndicator", new PerfIndicator(new ActionRate()));
		final TouchMarker marker = new TouchMarker();
		TestObjects.set(this.ui, "touchMarker", marker);
		this.ui.touchShown(10, 10, 10);
		this.ui.touchShown(20, 20, 10);
		// as long as the test takes
		TestObjects.set(marker, "since", new long[] { Long.MAX_VALUE / 2, Long.MAX_VALUE / 2, 0, 0, 0 });
		aFrameInWhichNothingHappens();
		assertTrue(((boolean[]) TestObjects.get(marker, "shown"))[1], "the ring was drawn all the time");
	}

	@Test
	void aFrameInWhichNothingHappensWhileAScriptHidesTheInterface() {
		this.viewer.scriptUiState.setOriginFramesHidden(true);
		TestObjects.set(this.ui, "worldFrameWidth", 1000);
		TestObjects.set(this.ui, "worldFrameHeight", 100);
		aFrameInWhichNothingHappens();
		this.ui.uiViewport.setWorldSize(1000, 100);
		this.ui.uiViewport.getCamera().position.set(500, 50, 0);
		final SimpleFrame world = new SimpleFrame("world", null);
		TestObjects.set(world, "renderBounds", new Rectangle(0, 0, 500, 50));
		this.viewer.scriptUiState.setWorldFrame(world);
		aFrameInWhichNothingHappens();
		assertEquals(500, ((Rectangle) TestObjects.get(this.ui, "scriptWorldRect")).width);
	}

	/** The interface in the middle of the screen's width, 10 pixels over its bottom and 40 under its top. */
	private void letterbox() {
		this.ui.uiViewport.setScreenBounds(200, 10, 600, 50);
		TestObjects.set(this.ui, "userControlEnabled", true);
		TestObjects.set(this.ui, "ringBounds", new float[4]);
		TestObjects.set(this.ui, "ringFingerPoint", new float[2]);
		TestObjects.set(this.ui, "heroDirection", new float[2]);
		TestObjects.set(this.ui, "stickPoint", new float[3]);
		TestObjects.set(this.ui, "stickPointB", new float[3]);
		TestObjects.set(this.ui, "arenaRoster", new HeroArenaRoster());
	}

	@Test
	void theScreensEdgesAreThoseOfTheInterfaceWhereTheBarsDiffer() throws ReflectiveOperationException {
		letterbox();
		TestObjects.set(this.viewer.getGameData(), "catchCursor", true);
		// a finger or pen of another test may have the cursor
		TestObjects.set(TestObjects.allocate(VirtualCursor.class), "active", false);
		final int[] cursor = new int[2];
		Gdx.input = (Input) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Input.class },
				(proxy, method, args) -> method.getName().equals("getX") ? cursor[0]
						: method.getName().equals("getY") ? cursor[1]
								: method.getReturnType() == boolean.class ? Boolean.FALSE
										: method.getReturnType() == int.class ? (Object) 0 : null);
		final StringBuilder moves = new StringBuilder();
		for (final int y : new int[] { 41, 46, 60, 84, 89 }) {
			cursor[0] = 500;
			cursor[1] = y;
			this.ui.update(0.016f);
			final float speed = (Float) TestObjects.get(this.ui.cameraManager, "smoothVelocityY");
			moves.append(speed > 0 ? "up " : speed < 0 ? "down " : "stays ");
		}
		assertEquals("up stays stays stays down ", moves.toString());
	}

	@Test
	void theTouchAreaAndTheStickStandInTheInterfaceWhereTheBarsDiffer() {
		letterbox();
		final float[] area = new float[4];
		TestObjects.set(this.ui, "worldFrameFullScreen", true);
		assertTrue(this.ui.touchScrollBounds(area));
		assertEquals("[200.0, 40.0, 800.0, 90.0]", Arrays.toString(area));

		final ArenaUI arena = (ArenaUI) this.ui;
		arena.arena = true;
		arena.looksAt = new ArrayList<>();
		final com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel model = this.viewer
				.uiFrameSource().current().arena;
		model.stickCount = 1;
		model.stickSelected = 1;
		model.stickUnit[0] = 1;
		model.stickDrivable[0] = true;
		model.selectedCount = 1;
		arena.touchStick(0, 1, true);
		assertEquals(Arrays.asList(500, 65), arena.looksAt);
	}

	@Test
	void theHeroIsAwayOnceHeLeavesTheInterfaceWhereTheBarsDiffer() throws ReflectiveOperationException {
		letterbox();
		final com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel model = this.viewer
				.uiFrameSource().current().arena;
		model.schemeHero = 1;
		TestObjects.set(this.viewer, "simThread", null);
		idle(this.viewer, "abilityDataUI",
				com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI.class);
		final ThumbRingView ring = idle(this.ui, "ringView", ThumbRingView.class);
		TestObjects.set(ring, "uiViewport", this.ui.uiViewport);
		TestObjects.set(ring, "packageInterface", (BooleanSupplier) () -> false);
		TestObjects.set(ring, "screen", new float[HudScreen.SIZE]);
		TestObjects.set(ring, "usual", new float[4]);
		TestObjects.set(ring, "placed", new float[4]);
		TestObjects.set(this.ui, "arenaHudOn", false);
		// a camera that shows the ground from -1 to 1 on the whole screen, which is 100 pixels high
		this.viewer.worldScene.camera.viewProjectionMatrix.idt();
		final StringBuilder away = new StringBuilder();
		for (final int fromTop : new int[] { 36, 42, 65, 88, 94 }) {
			model.schemeHeroY = 1 - (fromTop / 50f);
			TestObjects.call(this.ui, "renderArena", new Class<?>[] { SpriteBatch.class }, this.batch);
			away.append(this.ui.touchCameraAwayFromHero() ? "away " : "seen ");
		}
		assertEquals("away seen seen seen away ", away.toString());
		final float[] box = new float[3];
		ring.box(box);
		this.ui.uiViewport.setScreenBounds(200, 25, 600, 50);
		ring.layout(1);
		final float[] centred = new float[3];
		ring.box(centred);
		assertEquals(centred[0], box[0]);
		assertEquals(centred[1] + 15, box[1], 1e-3f);
		assertEquals(centred[2], box[2]);
	}

	@Test
	void aPingLeavesTheMinimapWhenItsDeathAnimationEnds() throws ReflectiveOperationException {
		final MeleeUIMinimapPanel panel = this.ui.minimapPanel;
		@SuppressWarnings("unchecked")
		final List<Object> pings = (List<Object>) TestObjects.get(panel, "minimapPings");
		final Class<?> type = Class.forName(MeleeUIMinimapPanel.class.getName() + "$MinimapPing");
		for (int i = 0; i < 4; i++) {
			final Object ping = TestObjects.allocate(type);
			final boolean over = (i == 1) || (i == 2);
			final MdxComplexInstance model = part(MdxComplexInstance.class);
			model.sequenceEnded = over;
			final SpriteFrame sprite = sprite("ping" + i);
			TestObjects.set(sprite, "instance", model);
			TestObjects.set(ping, "frame", sprite);
			TestObjects.set(ping, "expireMillis", Long.MAX_VALUE);
			TestObjects.set(ping, "dying", over);
			pings.add(ping);
		}
		final Object first = pings.get(0);
		final Object last = pings.get(3);
		panel.updateMinimapPings(0);
		assertEquals(Arrays.asList(first, last), pings);
	}

	private void frame() {
		this.ui.update(0.016f);
		this.ui.render(this.batch, this.glyphLayout);
		try {
			this.renderMinimap.invoke(this.ui, this.renderMinimapArguments);
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
		this.ui.renderUpper(this.batch, this.glyphLayout);
		this.ui.renderModal(this.batch, this.glyphLayout);
	}

	private static volatile double angles;

	/**
	 * The five strict sines the game's camera works its place and its up out with in a frame, of the same angles: how much
	 * one asks for depends on the angle until the virtual machine has compiled it, which the tests before this one decide.
	 */
	private void cameraAngles() {
		final double vertical = this.ui.cameraManager.verticalAngle;
		final double horizontal = this.ui.cameraManager.horizontalAngle;
		angles = StrictMath.sin(vertical) + StrictMath.cos(vertical) + StrictMath.sin(horizontal)
				+ StrictMath.cos(horizontal) + StrictMath.sin(vertical);
	}

	/** The bytes one run asks for; the least of a hundred, as the speed indicator's text is made anew now and then. */
	private static long garbage(final Runnable run) {
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		for (int i = 0; i < 5; i++) {
			run.run();
		}
		long least = Long.MAX_VALUE;
		for (int i = 0; i < FRAMES; i++) {
			final long before = threads.getThreadAllocatedBytes(thread);
			run.run();
			least = Math.min(least, threads.getThreadAllocatedBytes(thread) - before);
		}
		return least;
	}

	private static <T> T answering(final Class<T> type) {
		final Object width = 1000;
		final Object height = 100;
		final Object second = 1f;
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Class<?> answer = method.getReturnType();
			return answer == boolean.class ? Boolean.FALSE
					: answer == float.class ? second : answer == long.class ? (Object) 0L
							: answer == int.class ? (method.getName().endsWith("Width") ? width : height) : null;
		}));
	}

	private static <T> T made(final Class<T> type) throws ReflectiveOperationException {
		final Constructor<T> constructor = type.getDeclaredConstructor();
		constructor.setAccessible(true);
		return constructor.newInstance();
	}

	/** An object without what its constructor loads, but with its vectors and its empty lists and maps. */
	private static <T> T part(final Class<T> type) throws ReflectiveOperationException {
		return withSmallParts(TestObjects.allocate(type));
	}

	private static <T> T withSmallParts(final T object) throws ReflectiveOperationException {
		for (Class<?> type = object.getClass(); type.getName().startsWith("com.etheller"); type = type.getSuperclass()) {
			for (final Field field : type.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive()) {
					continue;
				}
				field.setAccessible(true);
				if (field.get(object) != null) {
					continue;
				}
				if (SMALL_PARTS.contains(field.getType())) {
					field.set(object, field.getType().getDeclaredConstructor().newInstance());
				}
				else if (field.getType() == List.class) {
					field.set(object, new ArrayList<>());
				}
				else if (field.getType() == Map.class) {
					field.set(object, new HashMap<>());
				}
			}
		}
		return object;
	}

	/** A part of the interface that shows nothing in this game. */
	private static <T> T idle(final Object owner, final String fieldName, final Class<T> type)
			throws ReflectiveOperationException {
		final T made = part(type);
		TestObjects.set(owner, fieldName, made);
		return made;
	}

	private static SimpleFrame hidden(final String name) {
		final SimpleFrame frame = new SimpleFrame(name, null);
		frame.setVisible(false);
		return frame;
	}

	private static SpriteFrame sprite(final String name) {
		return new SpriteFrame(name, null, null, new ExtendViewport(1000, 100));
	}

	private static BitmapFont font() {
		final BitmapFont.BitmapFontData letters = new BitmapFont.BitmapFontData();
		letters.lineHeight = 20;
		letters.capHeight = 20;
		letters.down = -20;
		return new BitmapFont(letters, Array.with(new TextureRegion()), true);
	}

	private StringFrame text(final String name) {
		return new StringFrame(name, this.root, Color.WHITE, TextJustify.LEFT, TextJustify.TOP, font(), "", Color.WHITE,
				Color.GRAY);
	}

	private void makeGame() throws ReflectiveOperationException {
		final PathingGrid grid = TestObjects.allocate(PathingGrid.class);
		TestObjects.set(grid, "centerOffset", new float[2]);
		TestObjects.set(grid, "pathingGridSizes", new int[] { MAP_TILES * 4, MAP_TILES * 4 });
		final CSimulation game = part(CSimulation.class);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < UiFrameState.PLAYER_SLOTS; i++) {
			players.add(TestObjects.allocate(CPlayer.class));
		}
		TestObjects.set(game, "players", players);
		TestObjects.set(game, "pathingGrid", grid);
		idle(game, "gameplayConstants", com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants.class);
		TestObjects.set(this.viewer, "simulation", game);
		idle(this.viewer, "gameData", com.etheller.warsmash.util.GameDataConstants.class);
		TestObjects.set(this.viewer, "scriptUiState", new com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState());
		TestObjects.set(this.viewer, "presentation", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { PresentationClock.class }, (proxy, method, args) -> this.frame));
		// the simulation on its own thread, as in a game
		final Object thread = TestObjects.allocate(fieldType(War3MapViewer.class, "simThread"));
		TestObjects.set(thread, "free", TestObjects.allocate(fieldType(thread.getClass(), "free")));
		TestObjects.set(this.viewer, "simThread", thread);
		final Camera camera = made(Camera.class);
		camera.viewport(new Rectangle(0, 0, 1000, 100));
		final Scene scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(scene, "camera", camera);
		TestObjects.set(scene, "covered", new com.badlogic.gdx.math.Rectangle());
		TestObjects.set(this.viewer, "worldScene", scene);
	}

	private static Class<?> fieldType(final Class<?> type, final String fieldName) throws NoSuchFieldException {
		return type.getDeclaredField(fieldName).getType();
	}

	private void makeRoot() throws ReflectiveOperationException {
		this.root = part(GameUI.class);
		TestObjects.set(this.root, "renderBounds", new Rectangle(0, 0, 1000, 100));
		TestObjects.set(this.root, "visible", true);
		TestObjects.set(this.root, "renderScale", 1f);
		TestObjects.set(this.root, "renderAlpha", 1f);
		TestObjects.set(this.root, "glyphLayout", this.glyphLayout);
		TestObjects.set(this.root, "font20", font());
		TestObjects.set(this.root, "font14", font());
		final Element skin = new Element("skin", null);
		skin.setField("HeroFrameBackground", "gold");
		skin.setField("HeroFrameLevelBackground", "back");
		TestObjects.set(this.root, "skin", skin);
		final Map<String, Texture> textures = new HashMap<>();
		for (final String name : new String[] { "SimpleHpBarConsole", "SimpleManaBarConsole", "Textures\\Black32.blp",
				"gold", "back", "Icons\\BTNHero.blp", ItemPickupHud.RING }) {
			textures.put(name, TestObjects.allocate(SmallTexture.class));
		}
		TestObjects.set(this.root, "pathToTexture", textures);
		TestObjects.set(this.ui, "rootFrame", this.root);
	}

	private List<RenderUnit> makeUnits() {
		final List<RenderUnit> units = new ArrayList<>();
		for (int i = 0; i < UNITS; i++) {
			final CUnit unit = TestObjects.allocate(CUnit.class);
			TestObjects.set(unit, "handleId", i + 1);
			TestObjects.set(unit, "abilities", new ArrayList<>());
			final RenderUnit render = TestObjects.allocate(RenderUnit.class);
			TestObjects.set(render, "simulationUnit", unit);
			TestObjects.set(render, "handleId", i + 1);
			TestObjects.set(render, "pose", new Extrapolator.UnitPose());
			TestObjects.set(render, "location", new float[] { i, 0, 0 });
			units.add(render);
			final int row = this.frame.units.addRow();
			this.frame.units.handle[row] = i + 1;
			this.frame.units.hpFraction[row] = 0.75f;
		}
		TestObjects.set(this.viewer, "units", units);
		return units;
	}

	/** What the simulation hands the interface with its frame. */
	private void makeUiFrame() {
		final UiFrameState state = new UiFrameState();
		state.playersWritten = true;
		state.activeUnit = 1;
		state.active.unitHandle = 1;
		state.commandCard.unitHandle = 1;
		state.heroCount = HEROES;
		for (int i = 0; i < HEROES; i++) {
			state.heroes[i] = i + 1;
			final UnitDetailsModel hero = state.heroDetails[i];
			hero.unitHandle = i + 1;
			hero.hp = 400;
			hero.maxHp = 500;
			hero.mana = 100;
			hero.maxMana = 200;
			hero.iconPath = "Icons\\BTNHero.blp";
			hero.skillPoints = i;
		}
		state.panel.gold = 500;
		state.panel.lumber = 150;
		for (int i = 0; i < TIMERS; i++) {
			state.panel.addTimer(FIRST_TIMER_HANDLE + i, 75);
		}
		final UiFrameWriter writer = TestObjects.allocate(UiFrameWriter.class);
		TestObjects.set(writer, "panelWriter", TestObjects.allocate(PlayerPanelWriter.class));
		TestObjects.set(writer, "menuIcons", new UiFrameWriter.MenuIcons());
		final UiFrameSource source = new UiFrameSource(writer);
		source.present(state);
		TestObjects.set(this.viewer, "uiFrameSource", source);
	}

	private void makeInterface(final List<RenderUnit> units) throws ReflectiveOperationException {
		withSmallParts(this.ui);
		TestObjects.set(this.ui, "uiViewport", new ExtendViewport(1000, 100));
		TestObjects.set(this.ui, "leaveWaitFrames", -1);
		TestObjects.set(this.ui, "panelTipX", Float.NaN);
		TestObjects.set(this.ui, "draggingMouseButton", -1);
		TestObjects.set(this.ui, "questButtonFlashTime", -1f);
		TestObjects.set(this.ui, "widthRatioCorrection", 1f);
		TestObjects.set(this.ui, "heightRatioCorrection", 1f);
		TestObjects.set(this.ui, "modalFrames", new UIFrame[0]);
		TestObjects.set(this.ui, "modalFramesShown", new boolean[0]);
		TestObjects.set(this.ui, "simulationCalls", new java.util.concurrent.ConcurrentLinkedQueue<>());
		TestObjects.set(this.ui, "shownStepCalls", new java.util.ArrayDeque<>());
		TestObjects.set(this.ui, "timerDialogs", new CopyOnWriteArrayList<>());
		TestObjects.set(this.ui, "localPlayer", TestObjects.allocate(CPlayer.class));
		TestObjects.set(this.ui, "unitView", new UnitFrameView(this.viewer));
		TestObjects.set(this.ui, "commands", new MeleeUICommands(this.ui));
		TestObjects.set(this.ui, "tooltips", new MeleeUITooltips(this.ui));
		TestObjects.set(this.ui, "messages", new MeleeUIMessages(this.ui));
		TestObjects.set(this.ui, "messageLog", TestObjects.allocate(MeleeMessageLog.class));
		TestObjects.set(this.ui, "minimapPanel", new MeleeUIMinimapPanel(this.ui));
		TestObjects.set(this.ui, "groups", new MeleeUIControlGroups(this.ui));
		TestObjects.set(this.ui, "heroPanels", new HeroPanels(this.ui));
		TestObjects.set(this.ui, "menus", new MeleeUIMenus(this.ui));
		TestObjects.set(this.ui, "input", new MeleeUIInput(this.ui));
		TestObjects.set(this.ui, "originFrames", new MeleeUIOriginFrames(this.ui));
		TestObjects.set(this.ui, "cinematics", new MeleeUICinematics(this.ui));
		TestObjects.set(this.ui, "arenaLock", new ArenaTargetLock());
		TestObjects.set(this.ui, "arenaLostSelection", new ArenaLostSelection<>());
		TestObjects.set(this.ui, "arenaWriter", TestObjects.allocate(ArenaHudWriter.class));
		TestObjects.set(this.ui, "actionRate", new ActionRate());
		TestObjects.set(this.ui, "perfIndicator", new PerfIndicator());
		TestObjects.set(this.ui, "musicPlayer", MusicPlayer.DO_NOTHING);
		final MeleeUIInfoPanel infoPanel = new MeleeUIInfoPanel(this.ui);
		TestObjects.set(infoPanel, "shownActiveUnit", 1);
		TestObjects.set(infoPanel, "shownLayoutVersion", 0);
		TestObjects.set(this.ui, "infoPanel", infoPanel);
		final PanelSetGate gate = new PanelSetGate();
		TestObjects.set(gate, "shown", 1);
		TestObjects.set(this.ui, "panelSetGate", gate);

		this.ui.selectedUnits = new ArrayList<>(units.subList(0, SELECTED));
		this.ui.selectedUnit = units.get(0);
		for (int i = 0; i < UiFrameState.CONTROL_GROUPS; i++) {
			this.ui.controlGroups.add(new ArrayList<>(units.subList(0, i)));
		}

		TestObjects.set(this.ui, "consoleUI", new SimpleFrame("console", null));
		TestObjects.set(this.ui, "cinematicPanel", hidden("cinematic"));
		TestObjects.set(this.ui, "smashEscMenu", hidden("menu"));
		TestObjects.set(this.ui, "hovertipFrame", hidden("tip"));
		TestObjects.set(this.ui, "cursorFrame", sprite("cursor"));
		TestObjects.set(this.ui, "timeIndicator", sprite("time"));
		TestObjects.set(this.ui.menus.upkeepNotice, "text", text("upkeep"));
		TestObjects.set(this.ui, "goldIcon", hidden("gold"));
		for (final String name : new String[] { "simpleBuildTimeIndicator", "simpleBuildingBuildTimeIndicator",
				"simpleProgressIndicator" }) {
			final SimpleStatusBarFrame bar = new SimpleStatusBarFrame(name, this.root, true, true, 3);
			bar.setVisible(false);
			TestObjects.set(this.ui, name, bar);
		}
		TestObjects.set(this.ui.messages, "errorMessageFrame", text("error"));
		makeIdleParts();
		makeCameras();
	}

	private void makeIdleParts() throws ReflectiveOperationException {
		final MeleeAllianceDialog alliances = idle(this.ui, "allianceDialog", MeleeAllianceDialog.class);
		TestObjects.set(alliances, "simulationThreaded", (BooleanSupplier) () -> true);
		TestObjects.set(alliances, "localPlayer", this.ui.localPlayer);
		TestObjects.set(alliances, "availabilityHold", (Predicate<?>) check -> true);
		TestObjects.set(alliances, "availableShown", true);
		TestObjects.set(alliances, "container", hidden("alliances"));
		idle(this.ui, "questsButton", com.etheller.warsmash.parsers.fdf.frames.SimpleButtonFrame.class);
		idle(this.ui.menus, "alliesButton", com.etheller.warsmash.parsers.fdf.frames.SimpleButtonFrame.class);
		idle(this.ui, "cineFilter", CineFilter.class);
		final MeleeQuestDialog quests = idle(this.ui, "questDialog", MeleeQuestDialog.class);
		TestObjects.set(quests, "container", hidden("quests"));
		final MeleeChat chat = idle(this.ui, "chat", MeleeChat.class);
		TestObjects.set(chat, "entryHolder", hidden("chat"));
		final MeleeGameMenu menu = idle(this.ui, "gameMenu", MeleeGameMenu.class);
		idle(menu, "savedGames", SavedGameDialog.class);
		idle(this.ui, "scoreScreen", MeleeScoreScreen.class);
		TestObjects.set(this.ui, "teamResources", new MeleeUITeamResources(this.ui));
		TestObjects.set(this.ui, "multiboard", new MeleeUIMultiboard(this.ui));
	}

	private void makeCameras() throws ReflectiveOperationException {
		for (final String name : new String[] { "uiScene", "cursorScene" }) {
			final Scene scene = TestObjects.allocate(SimpleScene.class);
			TestObjects.set(scene, "camera", made(Camera.class));
			TestObjects.set(this.ui, name, scene);
		}
		final MeleeUIInfoPanel.Portrait portrait = idle(this.ui, "portrait", MeleeUIInfoPanel.Portrait.class);
		final Object portraitCamera = idle(portrait, "portraitCameraManager",
				com.etheller.warsmash.viewer5.handlers.w3x.camera.PortraitCameraManager.class);
		TestObjects.set(portraitCamera, "camera", made(Camera.class));
		final GameCameraManager manager = withSmallParts(new GameCameraManager(
				new CameraPreset[] { new CameraPreset(304, 70, 90, 90, 90, 1650, 5000, 100, 0, 0, 0) },
				new CameraRates(100, 100, 100, 1000, 1, 1)));
		manager.camera = made(Camera.class);
		TestObjects.set(manager, "worldUp", new Vector3(0, 0, 1));
		TestObjects.set(this.ui, "cameraManager", manager);
	}

	private void makeHeroBar() {
		TestObjects.set(this.ui, "heroBar", new SimpleFrame("heroBar", null));
		final HeroBarIcon[] icons = (HeroBarIcon[]) TestObjects.get(this.ui.groups, "heroBarIcons");
		for (int i = 0; i < icons.length; i++) {
			icons[i] = icon(i);
			// the tool tip of a hero that was there before
			TestObjects.set(icons[i], "tipHeroHandle", i + 1);
		}
		TestObjects.set(this.ui, "idleWorkerIcon", icon(icons.length));
	}

	private HeroBarIcon icon(final int index) {
		final HeroBarIcon icon = new HeroBarIcon("hero" + index, this.root, null, index);
		icon.set(new TextureFrame("icon" + index, icon, false, null),
				new SimpleStatusBarFrame("life" + index, icon, true, true, 3),
				new SimpleStatusBarFrame("mana" + index, icon, true, true, 3));
		icon.setSkillPointFrames(new TextureFrame("points" + index, icon, false, null),
				new SingleStringFrame("number" + index, icon, Color.WHITE, TextJustify.CENTER, TextJustify.MIDDLE, null),
				null);
		return icon;
	}

	private void makeBoards() throws ReflectiveOperationException {
		for (int i = 0; i < TIMERS; i++) {
			final CTimerDialog dialog = new CTimerDialog(null, null, new SimpleFrame("timer" + i, null), null, null);
			dialog.setHandleId(FIRST_TIMER_HANDLE + i);
			TestObjects.set(dialog, "shownSeconds", 75);
			this.ui.timerDialogs.add(dialog);
		}
		final CLeaderboard board = TestObjects.allocate(CLeaderboard.class);
		TestObjects.set(board, "version", 3);
		TestObjects.set(this.ui.messages, "shownLeaderboard", board);
		TestObjects.set(this.ui.messages, "leaderboardVersion", 3);
		TestObjects.set(this.ui.messages, "leaderboardFrame", new SimpleFrame("board", this.root));
		TestObjects.set(this.ui.messages, "leaderboardLabels", text("labels"));
		TestObjects.set(this.ui.messages, "leaderboardValues", text("values"));
	}

	private void makeMinimap() {
		final Texture[] icons = new Texture[6];
		Arrays.fill(icons, TestObjects.allocate(SmallTexture.class));
		final MeleeUIMinimap minimap = new MeleeUIMinimap(new Rectangle(10, 20, 100, 100),
				new Rectangle(0, 0, MAP_TILES * 128, MAP_TILES * 128), icons[0], new Texture[] { icons[0] }, icons);
		TestObjects.set(minimap, "lineTexture", icons[0]);
		// The fog's own picture is not filled here: nothing is due for a while.
		final Gdx2DPixmap pixels = TestObjects.allocate(Gdx2DPixmap.class);
		TestObjects.set(pixels, "width", MAP_TILES);
		TestObjects.set(pixels, "height", MAP_TILES);
		final Pixmap pixmap = TestObjects.allocate(Pixmap.class);
		TestObjects.set(pixmap, "pixmap", pixels);
		TestObjects.set(minimap, "fogPixmap", pixmap);
		TestObjects.set(minimap, "fogTexture", icons[0]);
		TestObjects.set(minimap, "fogRefreshedMillis", Long.MAX_VALUE / 2);
		minimap.setFrameSource(this.viewer::getPresentation, this.viewer::uiFrameSource);
		TestObjects.set(this.ui, "meleeUIMinimap", minimap);
	}
}
