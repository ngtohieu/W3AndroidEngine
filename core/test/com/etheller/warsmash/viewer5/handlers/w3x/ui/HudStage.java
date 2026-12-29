package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchHudLayout;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.input.touch.TouchSettings;
import com.etheller.warsmash.launcher.OptionsFile;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.PlayerPanelWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;

/**
 * Every part of a game's interface at its place, on a screen of a given size: the parts the engine places are placed by
 * the engine, the bars at the top and the windows, whose sizes the game data gives, are made up at about a real size.
 * All rectangles are in the units of the 4:3 design, 0.8 across and 0.6 high.
 */
final class HudStage implements AutoCloseable {
	/** Which interface files the made-up ones are like. */
	enum Data {
		/** No console art for a wider screen, so that the design is stretched, and no file for the minimap's buttons. */
		OLD(false, 0.025f),
		/** Console art beside the 4:3 console. */
		WIDE(false, 0.025f),
		/** The packages of 2.0 and later. */
		PACKAGES(true, 0.03f);

		final boolean reforged;
		final float barHeight;

		Data(final boolean reforged, final float barHeight) {
			this.reforged = reforged;
			this.barHeight = barHeight;
		}
	}

	/** A part: what it is, where it stands, and whether a finger can do something on it. */
	static final class Part {
		final String name;
		final Rectangle at;
		final boolean touchable;
		final boolean round;

		Part(final String name, final Rectangle at, final boolean touchable, final boolean round) {
			this.name = name;
			this.at = at;
			this.touchable = touchable;
			this.round = round;
		}
	}

	private static final float DENSITY = 2.625f;

	final InterfaceStage stage;
	final Data data;
	final boolean arena;
	private int heroes;
	private final List<Part> parts = new ArrayList<>();
	private int width;
	private int height;
	/** How high a phone's screen is, held sideways. */
	static final float PHONE_INCHES = 2.6f;

	private final float[] screen = new float[HudScreen.SIZE];
	private final Input inputBefore = Gdx.input;
	private final Object optionsBefore = TestObjects.get(plainOptions(), "current");
	private HeroArenaBar arenaBar;
	private HeroArenaRoster arenaRoster;

	static final int FIRST_HERO = 100;

	HudStage(final int width, final int height, final int sizePercent, final Data data, final boolean arena,
			final int heroes) throws IOException {
		this(width, height, sizePercent, data, arena, heroes, "");
	}

	/** @param moreFrames the frame files of the windows that are to be opened */
	HudStage(final int width, final int height, final int sizePercent, final Data data, final boolean arena,
			final int heroes, final String moreFrames) throws IOException {
		this.data = data;
		this.arena = arena;
		this.heroes = heroes;
		this.width = width;
		this.height = height;
		this.stage = new InterfaceStage(width, height, Math.max(1, sizePercent / 100f), frames(data) + moreFrames, new Skin(data));
		Gdx.graphics = screenOf(width, height);
		final MeleeUI ui = this.stage.ui;
		if (data.reforged) {
			final LayeredDataSource packages = TestObjects.allocate(LayeredDataSource.class);
			TestObjects.set(packages, "graphics", GraphicsSet.REFORGED);
			TestObjects.set(this.stage.viewer, "gameDataSource", packages);
		}
		final Scene world = TestObjects.allocate(WorldScene.class);
		TestObjects.set(world, "covered", new Rectangle());
		TestObjects.set(this.stage.viewer, "worldScene", world);
		TestObjects.set(this.stage.viewer, "scriptUiState", new ScriptUiState());
		TestObjects.set(this.stage.viewer, "gameData", TestObjects.allocate(GameDataConstants.class));
		final TouchInputRouter router = new TouchInputRouter(TouchSettings.defaults(DENSITY, ControlScheme.TOUCH),
				() -> 0, false);
		useOptions(plainOptions());
		Gdx.input = InterfaceStage.nothing(Input.class);
		router.setTouchLayout(arena ? TouchLayout.HERO_ARENA : TouchLayout.SMART);
		TestObjects.set(router, "hudScale", Math.max(1, sizePercent / 100f));
		TouchInputRouter.install(router);
		TouchHudLayout.install(new TouchHudLayout());
		TestObjects.set(ui, "commands", new MeleeUICommands(ui));
		TestObjects.set(ui, "infoPanel", new MeleeUIInfoPanel(ui));
		TestObjects.set(ui, "tooltips", new MeleeUITooltips(ui));
		final MeleeUIMinimapPanel minimapPanel = new MeleeUIMinimapPanel(ui);
		TestObjects.set(ui, "minimapPanel", minimapPanel);
		TestObjects.set(ui, "commandCard", new CommandCardIcon[MeleeUI.COMMAND_CARD_HEIGHT][MeleeUI.COMMAND_CARD_WIDTH]);
		TestObjects.set(ui, "inventoryIcons", new CommandCardIcon[MeleeUI.INVENTORY_HEIGHT][2]);
		TestObjects.set(ui, "inventoryWidth", 2);
		TestObjects.set(ui, "widthRatioCorrection", 1f);
		TestObjects.set(ui, "heightRatioCorrection", 1f);
		TestObjects.set(ui, "topHudTemp", new Rectangle());

		final GameUI root = this.stage.root;
		TestObjects.set(root, "spriteFrames", new ArrayList<>());
		TestObjects.set(root, "portraitFrames", new ArrayList<>());
		TestObjects.set(root, "modelViewer", this.stage.viewer);
		final HudViewport viewport = this.stage.viewport;
		// as MeleeUI finds out which console it has
		if ("ConsoleTexture05".equals(root.trySkinField("ConsoleTexture05"))) {
			viewport.setStretched(true);
			viewport.update(width, height, false);
		}
		viewport.centerOnDesign(viewport.getCamera());
		root.updateRootBounds();
		ui.consoleUI = root.createSimpleFrame("ConsoleUI", root, 0);
		ui.consoleUI.setSetAllPoints(true);
		ui.resourceBar = root.createSimpleFrame("ResourceBarFrame", ui.consoleUI, 0);
		ui.resourceBar.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, ui.consoleUI, FramePoint.TOPRIGHT, 0, 0));
		ui.upperButtonBar = root.createSimpleFrame("UpperButtonBarFrame", ui.consoleUI, 0);
		ui.upperButtonBar.addSetPoint(new SetPoint(FramePoint.TOPLEFT, ui.consoleUI, FramePoint.TOPLEFT, 0, 0));
		root.positionBounds(root, viewport);
		if (arena) {
			startArena();
		}
		TestObjects.set(ui.groups, "heroBarPlaces", heroes);
		TestObjects.set(ui.groups, "heroBarFirstShown", arena ? 1 : -1);
		ui.groups.createHeroBar();
		minimapPanel.createMinimapButtons();
		ui.smashSimpleInfoPanel = (SimpleFrame) root.createSimpleFrame("SmashSimpleInfoPanel", root, 0);
		ui.smashSimpleInfoPanel.addAnchor(new AnchorDefinition(FramePoint.BOTTOM, 0, 0));
		ui.smashSimpleInfoPanel.setWidth(GameUI.convertX(viewport, 0.18f));
		ui.smashSimpleInfoPanel.setHeight(GameUI.convertY(viewport, 0.12f));
		ui.commands.createInventory();
		ui.commands.createCommandCard();
		ui.tooltips.createTooltips();
		root.positionBounds(root, viewport);
		collect();
	}

	/** The game goes on with this many heroes, as the interface learns it from the frame it draws. */
	void setHeroes(final int count) {
		this.heroes = count;
		final MeleeUI ui = this.stage.ui;
		hideWindows();
		if (ui.heroBar == null) {
			ui.heroBar = hidden();
		}
		final UiFrameState state = new UiFrameState();
		state.heroCount = count;
		for (int i = 0; i < count; i++) {
			state.heroes[i] = FIRST_HERO + i;
			state.heroDetails[i].unitHandle = FIRST_HERO + i;
			state.heroDetails[i].name = "Hero";
			state.heroDetails[i].hp = 1;
			state.heroDetails[i].maxHp = 1;
		}
		if (this.arena) {
			final HeroArenaRoster.Slot own = this.arenaRoster.ally(0);
			TestObjects.set(own, "mine", true);
			TestObjects.set(own, "heroId", FIRST_HERO);
		}
		final UiFrameWriter writer = TestObjects.allocate(UiFrameWriter.class);
		TestObjects.set(writer, "panelWriter", TestObjects.allocate(PlayerPanelWriter.class));
		final UiFrameSource source = new UiFrameSource(writer);
		source.present(state);
		TestObjects.set(ui.commands, "frames", source);
		TestObjects.set(ui, "selectedUnits", new ArrayList<>());
		TestObjects.set(ui, "subMenuOrderIdStack", new ArrayList<>());
		TestObjects.set(ui, "controlGroups", new ArrayList<>());
		ui.groups.updateHeroBar();
		collect();
	}

	/** The screen gets another shape while the game runs: unfolded, turned or shared with another app. */
	void resize(final int width, final int height) {
		this.width = width;
		this.height = height;
		Gdx.graphics = screenOf(width, height);
		final MeleeUI ui = this.stage.ui;
		// what MeleeUI.resize also moves and nothing here shows
		hideWindows();
		final GameCameraManager camera = TestObjects.allocate(GameCameraManager.class);
		TestObjects.set(camera, "camera", new Camera());
		TestObjects.set(ui, "cameraManager", camera);
		portrait();
		TestObjects.set(ui, "timerDialogSlots", new IdentityHashMap<>());
		TestObjects.set(ui, "input", new MeleeUIInput(ui));
		// as WarsmashGdxMapScreen does
		this.stage.viewport.update(width, height);
		this.stage.viewport.centerOnDesign(this.stage.viewport.getCamera());
		TestObjects.set(this.stage.root, "autoPosition", true);
		ui.resize(width, height);
		if (TestObjects.get(ui.commands, "frames") != null) {
			ui.groups.updateHeroBar();
		}
		collect();
	}

	/** The player chooses another size for the group buttons and has them where they want them. */
	void setGroupButtons(final float scale, final TouchHudLayout layout) {
		TouchInputRouter.installedRouter().setGroupButtonScale(scale);
		TouchHudLayout.install(layout);
		if (this.arena) {
			arenaHud().layout();
		}
		this.stage.ui.groups.anchorHeroBar();
		this.stage.root.positionBounds(this.stage.root, this.stage.viewport);
		collect();
	}

	HeroArenaHud arenaHud() {
		return (HeroArenaHud) TestObjects.get(this.stage.ui, "arenaHud");
	}

	/** The Hero Arena console with every round button in use. */
	void showArenaButtons() {
		final Object hud = TestObjects.get(this.stage.ui, "arenaHud");
		for (final String kind : new String[] { "slots", "minionSlots" }) {
			for (final Object slot : (Object[]) TestObjects.get(hud, kind)) {
				TestObjects.set(slot, "shown", true);
			}
		}
	}

	/** The unit's picture in the console, with nobody in it. */
	void portrait() {
		final MeleeUI ui = this.stage.ui;
		if (ui.portrait != null) {
			return;
		}
		final Scene scene = TestObjects.allocate(SimpleScene.class);
		TestObjects.set(scene, "camera", new Camera());
		final MeleeUIInfoPanel.Portrait portrait = TestObjects.allocate(MeleeUIInfoPanel.Portrait.class);
		TestObjects.set(portrait, "portraitScene", scene);
		ui.portrait = portrait;
		TestObjects.set(ui, "tempRect", new Rectangle());
		TestObjects.set(ui, "originFrames", TestObjects.allocate(MeleeUIOriginFrames.class));
	}

	/** The squares the Hero Arena console shows instead of the round buttons while a building is selected. */
	List<Part> buildingGrid() {
		final ArenaHudLayout at = ((HeroArenaHud) TestObjects.get(this.stage.ui, "arenaHud")).hudLayout();
		final List<Part> before = new ArrayList<>(this.parts);
		this.parts.clear();
		for (int i = 0; i < at.grid.length; i++) {
			pixels("arena building " + i, at.grid[i], true);
		}
		final List<Part> grid = new ArrayList<>(this.parts);
		this.parts.clear();
		this.parts.addAll(before);
		return grid;
	}

	@Override
	public void close() {
		TouchInputRouter.install(null);
		Gdx.input = this.inputBefore;
		useOptions(this.optionsBefore);
		this.stage.close();
	}

	/** The console of the Hero Arena scheme without its pictures, and a bar of five heroes on each side. */
	private void startArena() {
		final MeleeUI ui = this.stage.ui;
		final HeroArenaHud hud = new HeroArenaHud(ui);
		TestObjects.set(hud, "loaded", true);
		TestObjects.set(hud.window(), "loaded", true);
		final ThumbRingView stick = TestObjects.allocate(ThumbRingView.class);
		TestObjects.set(stick, "uiViewport", this.stage.viewport);
		TestObjects.set(stick, "packageInterface", (BooleanSupplier) () -> this.data.reforged);
		TestObjects.set(stick, "screen", new float[HudScreen.SIZE]);
		TestObjects.set(stick, "transform", new Matrix4());
		TestObjects.set(stick, "transformBefore", new Matrix4());
		TestObjects.set(stick, "temp", new Vector2());
		TestObjects.set(stick, "color", new Color());
		TestObjects.set(stick, "usual", new float[4]);
		TestObjects.set(stick, "placed", new float[4]);
		TestObjects.set(ui, "ringView", stick);
		TestObjects.set(ui, "stickBox", new float[3]);
		if (this.data.reforged) {
			((Texture[]) TestObjects.get(hud, "raceNine"))[ArenaFrameRace.HUMAN] = TestObjects.allocate(Texture.class);
		}
		TestObjects.set(ui, "arenaHud", hud);
		TestObjects.set(ui, "arenaHudOn", true);
		final HeroArenaRoster roster = new HeroArenaRoster();
		TestObjects.set(roster, "allyCount", 5);
		TestObjects.set(roster, "enemyCount", 5);
		final HeroArenaBar bar = TestObjects.allocate(HeroArenaBar.class);
		TestObjects.set(bar, "uiViewport", this.stage.viewport);
		TestObjects.set(bar, "packageInterface", (BooleanSupplier) () -> this.data.reforged);
		TestObjects.set(bar, "topBarBottom", (DoubleSupplier) this::topBarBottom);
		TestObjects.set(bar, "screen", new float[HudScreen.SIZE]);
		TestObjects.set(bar, "temp", new Vector2());
		TestObjects.set(ui, "arenaBar", bar);
		TestObjects.set(ui, "arenaRoster", roster);
		hideWindows();
		this.arenaBar = bar;
		this.arenaRoster = roster;
		hud.layout();
	}

	void hideWindows() {
		final MeleeUI ui = this.stage.ui;
		ui.userControlEnabled = true;
		if (ui.cinematicPanel == null) {
			ui.cinematicPanel = hidden();
		}
		if (ui.smashEscMenu == null) {
			ui.smashEscMenu = hidden();
		}
		if (ui.scoreScreen == null) {
			ui.scoreScreen = TestObjects.allocate(MeleeScoreScreen.class);
		}
	}

	private SimpleFrame hidden() {
		final SimpleFrame frame = new SimpleFrame("StageHidden", null);
		frame.setVisible(false);
		return frame;
	}

	/** The player's options at their defaults, kept in a file of the test run. */
	private static GameOptions plainOptions() {
		try {
			final Constructor<GameOptions> constructor = GameOptions.class.getDeclaredConstructor();
			constructor.setAccessible(true);
			final GameOptions options = constructor.newInstance();
			final File file = File.createTempFile("options", ".ini");
			file.deleteOnExit();
			TestObjects.set(options, "file", new OptionsFile(file));
			return options;
		}
		catch (final ReflectiveOperationException | IOException exc) {
			throw new IllegalStateException(exc);
		}
	}

	private static void useOptions(final Object options) {
		TestObjects.set(plainOptions(), "current", options);
	}

	/** A phone, or a tablet where the screen has the shape of one. */
	static Graphics screenOf(final int width, final int height) {
		final boolean tablet = (width / (float) height) < 1.7f;
		final float ppi = tablet ? height / 5.5f : height / PHONE_INCHES;
		return (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(), new Class<?>[] { Graphics.class },
				(proxy, method, arguments) -> {
					switch (method.getName()) {
					case "getWidth":
					case "getBackBufferWidth":
						return width;
					case "getHeight":
					case "getBackBufferHeight":
						return height;
					case "getPpiX":
					case "getPpiY":
						return ppi;
					case "getDensity":
						return ppi / 160;
					case "supportsExtension":
						return false;
					default:
						throw new UnsupportedOperationException(method.getName());
					}
				});
	}

	private double topBarBottom() {
		return (double) TestObjects.call(this.stage.ui, "topBarFramesBottom", new Class<?>[0]);
	}

	private void collect() {
		this.parts.clear();
		final MeleeUI ui = this.stage.ui;
		final HudViewport viewport = this.stage.viewport;
		HudScreen.bounds(viewport, this.data.reforged, this.screen);
		final GameUI root = this.stage.root;
		for (final String button : new String[] { "Quests", "Menu", "Allies", "Chat" }) {
			frame("menu button " + button, root.getFrameByName("Top" + button, 0), true);
		}
		frame("resource bar", ui.resourceBar, false);
		world("clock", (Rectangle) TestObjects.call(ui, "clockBounds", new Class<?>[] { Rectangle.class },
				new Rectangle()), false);
		// the player's own hero is on the bar of the teams under the Hero Arena scheme
		for (int i = this.arena ? 1 : 0; i < this.heroes; i++) {
			// as the game shows the button of a hero there is, which the place of the frame rate goes by
			ui.groups.getHeroBarIcon(i).setVisible(true);
			frame("hero button " + i, ui.groups.getHeroBarIcon(i), true);
		}
		frame("idle worker", ui.idleWorkerIcon, true);
		if (this.arena) {
			collectArena();
		}
		else {
			design("console", new Rectangle(0, 0, TouchHudGeometry.DESIGN_WIDTH, this.screen[3]), false);
			world("minimap", new Rectangle(18.75f, 13.75f, 278.75f, 276.25f), true);
			for (final String button : new String[] { "MinimapSignalButton", "MiniMapTerrainButton", "MiniMapAllyButton",
					"MiniMapCreepButton", "FormationButton" }) {
				frame(button, root.getFrameByName(button, 0), true);
			}
			world("portrait", ui.infoPanel.defaultPortraitBounds(new Rectangle()), true);
			frame("info panel", ui.smashSimpleInfoPanel, false);
			for (int row = 0; row < MeleeUI.INVENTORY_HEIGHT; row++) {
				for (int column = 0; column < 2; column++) {
					frame("item " + row + column, ui.inventoryIcons[row][column], true);
				}
			}
			for (int row = 0; row < MeleeUI.COMMAND_CARD_HEIGHT; row++) {
				for (int column = 0; column < MeleeUI.COMMAND_CARD_WIDTH; column++) {
					frame("command " + row + column, ui.commandCard[row][column], true);
				}
			}
		}
		collectGroups();
		fpsText();
	}

	private void collectArena() {
		final HeroArenaHud hud = (HeroArenaHud) TestObjects.get(this.stage.ui, "arenaHud");
		final ArenaHudLayout at = hud.hudLayout();
		pixels("arena minimap", at.minimap, true);
		pixels("arena portrait", at.portrait, true);
		pixels("arena bars", new float[] { at.mana[0], at.mana[1], at.mana[2], (at.xp[1] + at.xp[3]) - at.mana[1] }, false);
		for (int i = 0; i < ArenaHudLayout.INVENTORY_SLOTS; i++) {
			pixels("arena item " + i, at.inventory[i], true);
		}
		circle("arena attack", at.attack);
		circle("arena deny", at.deny);
		circle("arena attribute", at.attribute);
		for (int i = 0; i < ArenaHudLayout.INNER_SLOTS; i++) {
			circle("arena spell " + i, at.abilities[i]);
		}
		for (int i = 0; i < ArenaHudLayout.MINION_SLOTS; i++) {
			circle("arena minion " + i, at.minions[i]);
		}
		final ThumbRingView ring = (ThumbRingView) TestObjects.get(this.stage.ui, "ringView");
		ring.layout(this.stage.ui.chosenSize());
		final float[] stick = new float[3];
		ring.box(stick);
		circle("arena stick", new float[] { stick[0], this.height - stick[1], stick[2] });
		final float top = this.arenaBar.top(this.arenaRoster);
		final float bottom = this.arenaBar.bottom(this.arenaRoster);
		final float right = this.arenaBar.enemyRight(this.arenaRoster);
		final float middle = this.stage.viewport.getMinWorldWidth() / 2;
		world("arena heroes", new Rectangle((2 * middle) - right, bottom, 2 * (right - middle), top - bottom), false);
	}

	/** The column of the group buttons with every group in use, and Shift. */
	private void collectGroups() {
		final MeleeUI ui = this.stage.ui;
		final ControlGroupBar bar = new ControlGroupBar(this.stage.viewport, () -> this.data.reforged, () -> this.arena,
				ui::arenaTopLimit, ui::consoleRightTop, null, null, null);
		bar.columnLeft();
		TestObjects.call(bar, "arrange", new Class<?>[] { int.class }, TouchHudGeometry.GROUP_SLOTS);
		final float size = (float) TestObjects.get(bar, "rowSize");
		for (int row = 0; row < TouchHudGeometry.GROUP_SLOTS; row++) {
			final float y = (float) TestObjects.call(bar, "rowBottom", new Class<?>[] { int.class }, row);
			final float x = (float) TestObjects.call(bar, "rowX", new Class<?>[] { int.class }, row);
			world("group " + row, new Rectangle(x, y, size, size), true);
		}
		if (TouchInputRouter.shiftShown()) {
			final float[] shift = (float[]) TestObjects.get(bar, "shift");
			world("shift", new Rectangle(shift[0], shift[1], shift[2], shift[3]), true);
		}
	}

	/** The frame rate as MeleeUI has it drawn, seven letters of its font wide. */
	private void fpsText() {
		this.parts.add(new Part("FPS text", fpsText(7), false, false));
	}

	/** Where a text of one line of this many letters stands in the frame rate's place, in the design's units. */
	Rectangle fpsText(final int letters) {
		final HudViewport viewport = this.stage.viewport;
		final float left = GameUI.convertX(viewport, this.screen[0]);
		final float textLeft = left + 8;
		final float width = letters * 14 * 0.6f;
		final float barsLeft = viewport.getScale() > 1 ? left
				: (float) TestObjects.call(this.stage.ui, "topBarFramesLeft", new Class<?>[0]);
		final float top = PerfIndicator.top(Math.min(viewport.getMinWorldHeight(), viewport.getWorldHeight()),
				PerfIndicator.reaches(textLeft + width + 8, barsLeft) ? topBarBottom() : Double.NaN, 8);
		final float x = PerfIndicator.beside(textLeft, width, top, 14,
				this.stage.ui.groups.heroButtonsBounds(new Rectangle()), 8);
		return toDesign(new Rectangle(x, top - 14, width, 14));
	}

	/** How far two parts lie over each other on the screen, in the design's units of height; 0 or less when they do not. */
	float overlap(final Part a, final Part b) {
		final float perX = this.width / (this.screen[1] - this.screen[0]);
		final float perY = this.height / shownHeight();
		final float ax = a.at.x + (a.at.width / 2);
		final float ay = a.at.y + (a.at.height / 2);
		final float bx = b.at.x + (b.at.width / 2);
		final float by = b.at.y + (b.at.height / 2);
		final float apartX = Math.abs(ax - bx) * perX;
		final float apartY = Math.abs(ay - by) * perY;
		// a round part is its middle with its radius round it, the other ones are boxes
		final float reach = ((a.round ? a.at.height : 0) + (b.round ? b.at.height : 0)) * perY / 2;
		final float gapX = apartX - (((a.round ? 0 : a.at.width) + (b.round ? 0 : b.at.width)) * perX / 2);
		final float gapY = apartY - (((a.round ? 0 : a.at.height) + (b.round ? 0 : b.at.height)) * perY / 2);
		final float apart = (gapX > 0) && (gapY > 0) ? (float) Math.hypot(gapX, gapY) : Math.max(gapX, gapY);
		return (reach - apart) / perY;
	}

	/** Where the tool tip of a command button stands, and what it says is as long as given. */
	Rectangle toolTip(final boolean enhanced, final String title, final String text, final UIFrame over) {
		final MeleeUI ui = this.stage.ui;
		GameOptions.get().setEnhancedTooltips(enhanced);
		TestObjects.call(ui.tooltips, "showTooltip", new Class<?>[] { String.class, String.class, String.class,
				UIFrame.class }, title, "", text, over);
		return toDesign(((AbstractRenderableFrame) ui.tooltipFrame).getRenderBounds());
	}

	/** Where a window of this size stands, which the interface shows at the design's own size. */
	Rectangle window(final float width, final float height) {
		final HudViewport viewport = this.stage.viewport;
		final GameUI root = this.stage.root;
		viewport.setUnscaled(true);
		root.updateRootBounds();
		final SimpleFrame holder = (SimpleFrame) root.createSimpleFrame("StageWindow", root, 0);
		holder.addAnchor(new AnchorDefinition(FramePoint.CENTER, 0, 0));
		holder.setWidth(GameUI.convertX(viewport, width));
		holder.setHeight(GameUI.convertY(viewport, height));
		holder.positionBounds(root, viewport);
		HudScreen.bounds(viewport, this.data.reforged, this.screen);
		return toDesign(holder.getRenderBounds());
	}

	/** As the interface shows itself while a window is open, or again when it is closed. */
	void setUnscaled(final boolean unscaled) {
		this.stage.viewport.setUnscaled(unscaled);
		measure();
	}

	/** The camera sees what the viewport shows, as after its update. */
	void look() {
		final HudViewport viewport = this.stage.viewport;
		final com.badlogic.gdx.graphics.Camera camera = viewport.getCamera();
		camera.combined.setToOrtho2D(camera.position.x - (viewport.getWorldWidth() / 2),
				camera.position.y - (viewport.getWorldHeight() / 2), viewport.getWorldWidth(), viewport.getWorldHeight());
		camera.invProjectionView.set(camera.combined).inv();
	}

	/** The screen as the interface shows it now. */
	void measure() {
		look();
		this.stage.root.updateRootBounds();
		this.stage.root.positionBounds(this.stage.root, this.stage.viewport);
		HudScreen.bounds(this.stage.viewport, this.data.reforged, this.screen);
	}

	List<Part> parts() {
		return this.parts;
	}

	Part part(final String name) {
		for (final Part part : this.parts) {
			if (part.name.equals(name)) {
				return part;
			}
		}
		throw new IllegalStateException("no " + name);
	}

	/** The part of the design the screen shows. */
	Rectangle screen() {
		return new Rectangle(this.screen[0], shownBottom(), this.screen[1] - this.screen[0], shownHeight());
	}

	/** A length on the screen in the design's units of height. */
	float inches(final float inches) {
		return (inches * Gdx.graphics.getPpiY() * shownHeight()) / this.height;
	}

	/** The top of what covers this part of the screen from below. */
	float above(final float part) {
		return shownBottom() + (part * shownHeight());
	}

	/** How far round a button of a window a finger still presses it. */
	float reach() {
		return (TouchReach.radius(Gdx.graphics.getDensity()) * shownHeight()) / this.height;
	}

	/** The lowest of the design the screen shows, below 0 on a screen narrower than the design. */
	private float shownBottom() {
		final HudViewport viewport = this.stage.viewport;
		return ((viewport.getCamera().position.y - (viewport.getWorldHeight() / 2)) / viewport.getMinWorldHeight())
				* TouchHudGeometry.DESIGN_HEIGHT;
	}

	private float shownHeight() {
		final HudViewport viewport = this.stage.viewport;
		return (viewport.getWorldHeight() / viewport.getMinWorldHeight()) * TouchHudGeometry.DESIGN_HEIGHT;
	}

	private void frame(final String name, final UIFrame frame, final boolean touchable) {
		if (frame == null) {
			throw new IllegalStateException("no frame for " + name);
		}
		world(name, ((AbstractRenderableFrame) frame).getRenderBounds(), touchable);
	}

	private void world(final String name, final Rectangle at, final boolean touchable) {
		design(name, toDesign(at), touchable);
	}

	private void design(final String name, final Rectangle at, final boolean touchable) {
		this.parts.add(new Part(name, at, touchable, false));
	}

	private void pixels(final String name, final float[] at, final boolean touchable) {
		design(name, fromPixels(at[0], at[1], at[2], at[3]), touchable);
	}

	private void circle(final String name, final float[] at) {
		this.parts.add(new Part(name, fromPixels(at[0] - at[2], at[1] - at[2], 2 * at[2], 2 * at[2]), true, true));
	}

	private Rectangle fromPixels(final float x, final float y, final float w, final float h) {
		final float perX = (this.screen[1] - this.screen[0]) / this.width;
		final float perY = shownHeight() / this.height;
		return new Rectangle(this.screen[0] + (x * perX), shownBottom() + (y * perY), w * perX, h * perY);
	}

	Rectangle toDesign(final Rectangle at) {
		final HudViewport viewport = this.stage.viewport;
		final float x = TouchHudGeometry.DESIGN_WIDTH / viewport.getMinWorldWidth();
		final float y = TouchHudGeometry.DESIGN_HEIGHT / viewport.getMinWorldHeight();
		return new Rectangle(at.x * x, at.y * y, at.width * x, at.height * y);
	}

	private static String frames(final Data data) throws IOException {
		final StringBuilder all = new StringBuilder();
		for (final String file : new String[] { "InventoryCover", "MinimapButtonBar", "ToolTip", "UnitPortrait" }) {
			all.append('\n').append(new String(Files.readAllBytes(engineFile(file)), StandardCharsets.UTF_8));
		}
		all.append("\nFrame \"SIMPLEFRAME\" \"ConsoleUI\" { }\n");
		all.append("Frame \"SIMPLEFRAME\" \"ConsoleBottomBar\" { }\n");
		all.append("Frame \"SIMPLEFRAME\" \"ResourceBarFrame\" { Width 0.34, Height " + data.barHeight + ", }\n");
		all.append("Frame \"SIMPLEFRAME\" \"UpperButtonBarFrame\" { Width 0.34, Height " + data.barHeight + ",\n");
		String left = null;
		for (final String button : new String[] { "Quests", "Menu", "Allies", "Chat" }) {
			all.append("  Frame \"SIMPLEBUTTON\" \"Top" + button + "\" { Width 0.085, Height 0.022,\n    SetPoint TOPLEFT, "
					+ (left == null ? "\"UpperButtonBarFrame\", TOPLEFT" : "\"Top" + left + "\", TOPRIGHT") + ", 0, 0, }\n");
			left = button;
		}
		return all.append("}\n").toString();
	}

	private static Path engineFile(final String name) {
		final Path fromModule = Paths.get("../resources/UI/FrameDef/SmashUI/" + name + ".fdf");
		return Files.exists(fromModule) ? fromModule : Paths.get("resources/UI/FrameDef/SmashUI/" + name + ".fdf");
	}

	/** Every picture of the skin is the same one, but the old files have none for a wider console. */
	private static final class Skin extends Element {
		private static final List<String> MODELS = Arrays.asList("CommandButtonCooldown", "CommandButtonAutocast",
				"CommandButtonEffect", "HeroBarPointModel");
		private final boolean wideConsole;

		Skin(final Data data) {
			super("skin", null);
			this.wideConsole = data != Data.OLD;
		}

		@Override
		public boolean hasField(final String field) {
			return this.wideConsole || !field.startsWith("ConsoleTexture05");
		}

		@Override
		public String getField(final String field) {
			// "_" is how the game data says that there is no model
			return MODELS.contains(field) ? "_" : InterfaceStage.ICON;
		}
	}
}
