package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.input.touch.OnscreenKeyboard;
import com.etheller.warsmash.input.touch.VirtualCursorAccess;
import com.etheller.warsmash.launcher.StorageRoot;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleCheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.viewer5.CanvasProvider;
import com.etheller.warsmash.viewer5.handlers.w3x.SkippedMoments;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.HeroSystemsModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundMixer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.ReplayPanel;

/** The windows of a game on a {@link HudStage}, each opened by the engine's own class. */
final class GameWindows implements AutoCloseable {
	/** Something in a window a finger can use, in design units. */
	static final class Control {
		final String name;
		final Rectangle at;

		Control(final String name, final Rectangle at) {
			this.name = name;
			this.at = at;
		}
	}

	final HudStage hud;
	private final MeleeUI ui;
	private final GameUI root;
	private ReplayPanel card;
	private final Files filesBefore = Gdx.files;
	private final Application appBefore = Gdx.app;

	GameWindows(final HudStage hud, final int players, final Path saves) {
		GdxNativesLoader.load();
		this.hud = hud;
		this.ui = hud.stage.ui;
		this.root = hud.stage.root;
		Gdx.files = (Files) Proxy.newProxyInstance(Files.class.getClassLoader(), new Class<?>[] { Files.class },
				(proxy, method, arguments) -> new FileHandle(new File((String) arguments[0])));
		StorageRoot.set(saves.toFile());
		final GameDataConstants data = new GameDataConstants(1, null, players + 4, null, false, true, false, 0, false,
				false);
		final List<CPlayer> all = new ArrayList<>();
		for (int i = 0; i < (players + 4); i++) {
			final CPlayer player = new CPlayer(null, new float[2], new War3MapConfigPlayer(i, players + 4), null);
			player.setName("Player " + (i + 1));
			player.setColor(i);
			player.setController(CMapControl.USER);
			player.setSlotState(i < players ? CPlayerSlotState.PLAYING : CPlayerSlotState.EMPTY);
			all.add(player);
		}
		TestObjects.set(hud.stage.simulation, "players", all);
		TestObjects.set(hud.stage.simulation, "units", new ArrayList<>());
		TestObjects.set(hud.stage.simulation, "gameData", data);
		TestObjects.set(hud.stage.viewer, "gameData", data);
		TestObjects.set(this.ui, "localPlayer", all.get(0));
		TestObjects.set(hud.stage.simulation, "mapConfig", new War3MapConfig(players + 4));
		// no pictures and no models: what they show has no part in where the frames stand
		TestObjects.set(hud.stage.viewer, "dataSource", pictures());
		hud.stage.viewer.mapMpq = TestObjects.allocate(War3Map.class);
		TestObjects.set(hud.stage.viewer.mapMpq, "dataSource", pictures());
		Gdx.app = InterfaceStage.nothing(Application.class);
	}

	/** Game data in which every picture is one white point and nothing else is found. */
	private static DataSource pictures() {
		final byte[] point = new byte[22];
		point[2] = 2;
		point[12] = 1;
		point[14] = 1;
		point[16] = 32;
		Arrays.fill(point, 18, 22, (byte) 0xFF);
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[] { DataSource.class },
				(proxy, method, arguments) -> {
					final boolean picture = (arguments != null) && (arguments.length > 0)
							&& String.valueOf(arguments[0]).endsWith(".tga");
					switch (method.getName()) {
					case "getResourceAsStream":
						return picture ? new ByteArrayInputStream(point) : null;
					case "read":
						return picture ? ByteBuffer.wrap(point) : null;
					case "findFirst":
						for (final String path : (String[]) arguments[0]) {
							if (path.endsWith(".tga")) {
								return path;
							}
						}
						return null;
					default:
						return method.getReturnType() == boolean.class ? (Object) picture
								: method.getReturnType() == int.class ? (Object) 0 : null;
					}
				});
	}

	@Override
	public void close() {
		// the options set the volumes of the whole program
		CSoundMixer.setOptionScales(1, 1, 1, 1, 1);
		OnscreenKeyboard.setCoveredHeightPixels(0);
		VirtualCursorAccess.system();
		StorageRoot.set(null);
		Gdx.files = this.filesBefore;
		NoDrawing.forget(Gdx.app);
		Gdx.app = this.appBefore;
		this.hud.close();
	}

	/** As the interface does when it sees a window open. */
	private void unscaled() {
		this.hud.setUnscaled(true);
	}

	MeleeChat chat() {
		if (this.ui.chat == null) {
			TestObjects.set(this.ui, "chat", new MeleeChat(this.root, this.hud.stage.viewport, this.hud.stage.simulation,
					this.hud.stage.simulation.getPlayer(0), 0.013f, InterfaceStage.nothing(MeleeChat.Host.class)));
		}
		return this.ui.chat;
	}

	void openChatLine() {
		chat().openEntry(null);
	}

	Rectangle chatLine() {
		return place((UIFrame) TestObjects.get(chat(), "entryHolder"));
	}

	List<Control> chatWindow() {
		unscaled();
		chat().showDialog();
		return controls(chat().getDialogFrame());
	}

	List<Control> allianceWindow() {
		unscaled();
		allies().setVisible(true);
		return controls(allies().getFrame());
	}

	/** The windows of a hero the game tells this of; the hero is selected. */
	List<Control> heroPanel(final int kind, final Consumer<HeroSystemsModel> hero) {
		if (this.ui.heroPanels.getFrame() == null) {
			this.hud.setHeroes(3);
			if (this.ui.input == null) {
				input();
				TestObjects.set(this.ui, "ringBounds", new float[4]);
				TestObjects.set(this.ui, "touchScrollRect", new Rectangle());
			}
			this.ui.heroPanels.create();
		}
		selectHero(HudStage.FIRST_HERO);
		final HeroSystemsModel model = this.ui.commands.frameState(false).heroSystems;
		model.unit = HudStage.FIRST_HERO;
		hero.accept(model);
		this.ui.heroPanels.update();
		if (!this.ui.heroPanels.isVisible()) {
			unscaled();
			heroPanelButton(kind).onClick(0);
			this.ui.heroPanels.update();
		}
		return controls(this.ui.heroPanels.getFrame());
	}

	void selectHero(final int handle) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "handleId", handle);
		final RenderUnit shown = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(shown, "simulationUnit", unit);
		TestObjects.set(this.ui, "selectedUnit", shown);
	}

	HeroPanelIcon heroPanelButton(final int kind) {
		return ((HeroPanelIcon[]) TestObjects.get(this.ui.heroPanels, "buttons"))[kind];
	}

	/** What the player's commands were, in order; the simulation gets none of them. */
	final List<String> commands = new ArrayList<>();

	CPlayerUnitOrderListener commandListener() {
		return (CPlayerUnitOrderListener) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, arguments) -> {
					this.commands.add(method.getName() + (arguments == null ? "" : Arrays.deepToString(arguments)));
					return null;
				});
	}

	/** The input of the game's interface with nothing selected, over a world that answers no press. */
	MeleeUIInput input() {
		final MeleeUI ui = this.ui;
		this.hud.hideWindows();
		TestObjects.set(ui, "selectedUnits", new ArrayList<>());
		TestObjects.set(ui, "dragSelectPreviewUnits", new HashSet<>());
		TestObjects.set(ui, "draggingMouseButton", -1);
		allies();
		chat();
		this.hud.stage.questDialog();
		TestObjects.set(ui, "messageLog", new MeleeMessageLog(this.root, this.hud.stage.viewport));
		TestObjects.set(ui, "meleeUIMinimap", new MeleeUIMinimap(new Rectangle(), new Rectangle(), null, new Texture[0], null));
		TestObjects.set(ui, "includeFrames",
				new String[] { "EscMenuBackdrop", "ScriptDialog", "SmashHoverTip", "SmashHpBar" });
		TestObjects.set(ui, "ignoreFrames", MeleeUI.framesOverTheWorld());
		final MeleeUIInput input = new MeleeUIInput(ui);
		TestObjects.set(ui, "input", input);
		return input;
	}

	/** Where the middle of a frame is on the screen, in pixels with y down. */
	int[] pixels(final UIFrame frame) {
		final Rectangle at = ((AbstractRenderableFrame) frame).getRenderBounds();
		final Vector3 middle = new Vector3(at.x + (at.width / 2), at.y + (at.height / 2), 0);
		this.hud.stage.viewport.project(middle);
		return new int[] { Math.round(middle.x), Math.round(Gdx.graphics.getHeight() - middle.y) };
	}

	MeleeAllianceDialog allies() {
		if (this.ui.allianceDialog == null) {
			TestObjects.set(this.hud.stage.simulation, "gameplayConstants",
					TestObjects.allocate(CGameplayConstants.class));
			TestObjects.set(this.hud.stage.simulation.getGameplayConstants(), "tradingIncSmall", 100);
			TestObjects.set(this.hud.stage.simulation.getGameplayConstants(), "tradingIncLarge", 200);
			TestObjects.set(this.ui, "allianceDialog", new MeleeAllianceDialog(this.root, this.hud.stage.viewport,
					this.hud.stage.simulation, this.hud.stage.simulation.getPlayer(0), false, commandListener()));
		}
		return this.ui.allianceDialog;
	}

	void messageLog() {
		unscaled();
		final MeleeMessageLog log = new MeleeMessageLog(this.root, this.hud.stage.viewport);
		TestObjects.set(this.ui, "messageLog", log);
		for (int i = 0; i < 60; i++) {
			log.add("Line " + i + " of the log");
		}
		log.setVisible(true);
	}

	List<Control> questLog() {
		unscaled();
		final MeleeQuestDialog quests = this.hud.stage.questDialog();
		quests.setVisible(true);
		return controls(quests.getFrame());
	}

	/** The menu of a game, closed; its buttons are pressed with {@link #press}. */
	void menu() {
		chat();
		allies();
		this.hud.stage.questDialog();
		TestObjects.set(this.ui, "messageLog", new MeleeMessageLog(this.root, this.hud.stage.viewport));
		for (final String button : new String[] { "Quests", "Menu", "Allies", "Chat" }) {
			final Object owner = button.equals("Quests") ? this.ui : this.ui.menus;
			TestObjects.set(owner, button.toLowerCase(Locale.ROOT) + "Button", this.root.getFrameByName("Top" + button, 0));
		}
		this.ui.menus.createEscMenu();
	}

	List<Control> openMenu() {
		unscaled();
		((SimpleButtonFrame) this.root.getFrameByName("TopMenu", 0)).onClick(Input.Buttons.LEFT);
		return menuControls();
	}

	/** Presses a button of the open menu, which shows another of its pages. */
	List<Control> press(final String button) {
		((GlueButtonFrame) this.root.getFrameByName(button, 0)).onClick(Input.Buttons.LEFT);
		return menuControls();
	}

	List<Control> menuControls() {
		return controls(this.ui.smashEscMenu);
	}

	/** The keyboard comes up over this part of the screen. */
	void keyboard(final float part) {
		OnscreenKeyboard.setCoveredHeightPixels(Math.round(part * Gdx.graphics.getHeight()));
		chat().followKeyboard();
		if (this.ui.gameMenu != null) {
			this.ui.menus.followKeyboard();
		}
	}

	List<Control> scoreScreen() {
		final MeleeScoreScreen scores = closedScoreScreen(() -> {
		});
		scores.show();
		this.hud.measure();
		return scoreControls();
	}

	List<Control> scoreControls() {
		return controls((UIFrame) TestObjects.get(this.ui.scoreScreen, "frame"));
	}

	/** The score screen of the game, which the end of the game opens. */
	MeleeScoreScreen closedScoreScreen(final Runnable onOk) {
		final MeleeScoreScreen scores = new MeleeScoreScreen(this.root, this.hud.stage.viewport,
				this.hud.stage.simulation, null, 0, onOk);
		scores.setReplaySaver(() -> true);
		final Texture icon = this.root.loadTexture(InterfaceStage.ICON);
		final Map<Integer, Texture> tints = new HashMap<>();
		for (int i = 0; i < 24; i++) {
			tints.put(i, icon);
		}
		TestObjects.set(scores, "rowTints", tints);
		TestObjects.set(this.ui, "scoreScreen", scores);
		return scores;
	}

	ReplayPanel replayCard() throws IOException {
		final CReplay replay = TestObjects.allocate(CReplay.class);
		TestObjects.set(replay, "endTick", 40000);
		final ReplayPlayback playback = TestObjects.allocate(ReplayPlayback.class);
		TestObjects.set(playback, "replay", replay);
		TestObjects.set(this.hud.stage.viewer, "fastForwardTarget", 0);
		final GameCameraManager camera = TestObjects.allocate(GameCameraManager.class);
		TestObjects.set(camera, "target", new Vector3());
		final ReplayPanel card = ReplayPanel.create(this.root, this.hud.stage.viewport, this.hud.stage.viewer, playback, camera,
				this.ui.commandCard, InterfaceStage.nothing(ReplayPanel.Host.class), false);
		this.hud.measure();
		this.card = card;
		updateReplayCard();
		return card;
	}

	void updateReplayCard() {
		this.card.update(0);
	}

	List<Control> replayControls() {
		return controls(this.root.getFrameByName("SmashReplayPanel", 0));
	}

	Rectangle place(final String frame) {
		return place(this.root.getFrameByName(frame, 0));
	}

	Rectangle place(final UIFrame frame) {
		return this.hud.toDesign(((AbstractRenderableFrame) frame).getRenderBounds());
	}

	/** Everything in the window that is shown and takes a press. */
	List<Control> controls(final UIFrame window) {
		final List<Control> found = new ArrayList<>();
		collect(window, found);
		return found;
	}

	/** Every frame shown in these, whether it takes a press or not. */
	List<Control> frames(final UIFrame... windows) {
		final List<Control> found = new ArrayList<>();
		for (final UIFrame window : windows) {
			collectFrames(window, found);
		}
		return found;
	}

	private void collectFrames(final UIFrame frame, final List<Control> found) {
		if (!frame.isVisible()) {
			return;
		}
		if (frame instanceof AbstractRenderableFrame) {
			found.add(new Control(frame.getName(), place(frame)));
		}
		if (frame instanceof AbstractUIFrame) {
			for (final UIFrame child : ((AbstractUIFrame) frame).getChildFrames()) {
				collectFrames(child, found);
			}
		}
	}

	/** The letterbox of a cinematic, with a speaker and a line under it. */
	void cinematic() {
		final MeleeUICinematics cinematics = this.ui.cinematics;
		this.hud.portrait();
		TestObjects.set(this.hud.stage.viewer, "canvas", InterfaceStage.nothing(CanvasProvider.class));
		cinematics.createCinematicPanel();
		this.ui.cinematicPanel.setVisible(true);
		this.root.setText((StringFrame) this.root.getFrameByName("CinematicSpeakerText", 0), "A speaker");
		this.root.setText((StringFrame) this.root.getFrameByName("CinematicDialogueText", 0),
				"A line that is long enough to take more than one row of the text under the picture of its speaker, as the "
						+ "lines of the campaigns often are.");
		this.hud.measure();
	}

	/** Where the world is drawn, in pixels from the lower left corner. */
	Rectangle world() {
		TestObjects.set(this.ui, "tempRect", new Rectangle());
		if (TestObjects.get(this.ui, "cameraManager") == null) {
			TestObjects.set(this.ui, "cameraManager", TestObjects.allocate(GameCameraManager.class));
		}
		return (Rectangle) TestObjects.call(this.ui, "setupWorldFrameViewport", new Class<?>[] { int.class, int.class },
				Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
	}

	/** An error, some lines of the game and one of a player's chat. */
	void messages() {
		final DataTable numbers = new DataTable(null);
		final Element heights = new Element("FontHeights", numbers);
		heights.setField("WorldFrameMessage", "0.015");
		heights.setField("WorldFrameUnitMessage", "0.013");
		numbers.put("FontHeights", heights);
		TestObjects.set(this.hud.stage.viewer, "miscData", numbers);
		TestObjects.set(this.hud.stage.viewer, "skippedMoments", new SkippedMoments());
		TestObjects.set(this.hud.stage.viewer, "fastForwardTarget", -1);
		chat();
		TestObjects.set(this.ui, "messageLog", new MeleeMessageLog(this.root, this.hud.stage.viewport));
		TestObjects.set(this.hud.stage.messages, "gameMessages", new ArrayDeque<>());
		this.hud.stage.messages.createErrorMessageFrame();
		TestObjects.set(this.hud.stage.root, "errorStrings", new Element("Errors", numbers));
		TestObjects.call(this.hud.stage.messages, "showLocalCommandErrorString",
				new Class<?>[] { int.class, String.class }, 0, "Not enough gold.");
		this.hud.stage.messages.showGameMessage("A unit has come to say a line that goes on and on, until the players who "
				+ "read it have forgotten how it began and what it was about in the first place.", 60);
		this.hud.stage.messages.showChatMessage("Player 2: hello", 60);
		this.hud.measure();
	}

	List<Control> messageFrames() {
		final List<UIFrame> texts = new ArrayList<>();
		texts.add(this.hud.stage.messages.getErrorMessageFrame());
		for (final UIFrame frame : this.root.getChildFrames()) {
			if ("SmashGameMessageFrame".equals(frame.getName())) {
				texts.add(frame);
			}
		}
		return frames(texts.toArray(new UIFrame[0]));
	}

	/** A multiboard, a leaderboard, two timers and a dialog of the map, as its script puts them up. */
	void boards() {
		final InterfaceStage stage = this.hud.stage;
		final CMultiboard board = new CMultiboard();
		board.setRowCount(5);
		board.setColumnCount(3);
		board.setItemsWidth(0.05f);
		board.setItemsValue("text");
		board.setItemsIcon(InterfaceStage.ICON);
		board.setTitle("The title of the board");
		board.setDisplayed(true);
		stage.simulation.setShownMultiboard(board);
		final CLeaderboard leaders = new CLeaderboard();
		leaders.setLabel("Leaders");
		for (int i = 0; i < 4; i++) {
			leaders.addItem("Name " + i, i, -2 - i);
		}
		stage.messages.setLeaderboard(leaders);
		for (int i = 0; i < 2; i++) {
			final CTimerDialog timer = stage.messages.createTimerDialog(null);
			timer.setTitle("Wave " + i, Runnable::run);
			timer.setVisible(true, Runnable::run);
		}
		boardsFrame();
	}

	CScriptDialog scriptDialog() {
		final CScriptDialog dialog = this.hud.stage.messages.createScriptDialog(null);
		this.hud.stage.messages.setScriptDialogTitle(dialog, "Choose what the game is to be like");
		for (int i = 0; i < 4; i++) {
			this.hud.stage.messages.createScriptDialogButton(dialog, "Choice " + i, (char) ('A' + i));
		}
		this.hud.stage.messages.displayScriptDialog(dialog, true);
		return dialog;
	}

	/** Two frames of the interface, after which every board has its place. */
	void boardsFrame() {
		this.hud.stage.frame();
		this.hud.stage.frame();
	}

	List<Control> boardFrames() {
		final List<UIFrame> boards = new ArrayList<>();
		for (final UIFrame frame : this.root.getChildFrames()) {
			final String name = String.valueOf(frame.getName());
			if (name.startsWith("Multiboard") || name.startsWith("SmashMultiboard") || name.startsWith("Leaderboard")
					|| name.startsWith("SmashLeaderboard") || name.startsWith("TimerDialog")) {
				boards.add(frame);
			}
		}
		return frames(boards.toArray(new UIFrame[0]));
	}

	private void collect(final UIFrame frame, final List<Control> found) {
		if (!frame.isVisible()) {
			return;
		}
		if ((frame instanceof GlueButtonFrame) || (frame instanceof ScrollBarFrame) || (frame instanceof EditBoxFrame)
				|| (frame instanceof PopupMenuFrame) || (frame instanceof CommandCardIcon)
				|| ((frame instanceof HeroPanelIcon) && !frame.getName().startsWith("SmashHeroPanelLabel"))) {
			found.add(new Control(frame.getName(), place(frame)));
		}
		else if (frame instanceof SimpleCheckBoxFrame) {
			final Rectangle at = place(frame);
			final Rectangle label = place((UIFrame) TestObjects.get(frame, "label"));
			final float height = this.hud.toDesign(new Rectangle(0, 0, 0,
					(float) TestObjects.get(frame, "minimumTouchHeight"))).height;
			final float middle = at.y + (at.height / 2);
			final float high = Math.max(at.height, height);
			found.add(new Control(frame.getName(),
					new Rectangle(at.x, middle - (high / 2), (label.x + label.width) - at.x, high)));
		}
		else if (frame instanceof AbstractUIFrame) {
			for (final UIFrame child : ((AbstractUIFrame) frame).getChildFrames()) {
				collect(child, found);
			}
		}
	}
}
