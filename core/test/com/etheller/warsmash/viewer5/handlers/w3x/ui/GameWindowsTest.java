package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.SCREENS;
import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.SLACK;
import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.TOUCH_INCHES;
import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.none;
import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.outside;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureWrap;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.CapturedMouse;
import com.etheller.warsmash.input.touch.ControlScheme;
import com.etheller.warsmash.input.touch.ScreenEdges;
import com.etheller.warsmash.launcher.TouchHudLayoutStore;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.input.touch.VirtualCursorAccess;
import com.etheller.warsmash.launcher.ArenaOptions;
import com.etheller.warsmash.launcher.LauncherOptions;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleCheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.DebugPaths;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.ReplayPanel;

/**
 * The windows of a game as the engine itself opens and fills them, at every screen shape, interface size and kind of
 * interface files. The files of the windows are made up (see {@link WindowFrames}), so this is about what the engine
 * adds to them, moves in them and where it puts them.
 */
class GameWindowsTest {
	private static final int[][] SHAPES = { { 1080, 1200 }, { 2208, 1840 }, { 1920, 1080 }, { 2400, 1080 } };
	private static final float SAVE_WINDOW = 0.432f;

	@TempDir
	Path saves;

	private interface Check {
		void on(GameWindows windows, String at) throws IOException;
	}

	private void everywhere(final int players, final Check check) throws IOException {
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] screen : SCREENS) {
				for (final int size : new int[] { 80, 100, 120, 150 }) {
					try (GameWindows windows = new GameWindows(new HudStage(screen[0], screen[1], size, data, false, 3,
							WindowFrames.all(SAVE_WINDOW)), players, this.saves)) {
						check.on(windows, " at " + screen[0] + "x" + screen[1] + ", " + size + " %, " + data);
					}
				}
			}
		}
	}

	/** Everything a finger can use is whole on the screen, clear of the others and as high as a finger needs. */
	private static void usable(final GameWindows windows, final List<GameWindows.Control> controls, final String at,
			final Set<String> faults) {
		if (controls.isEmpty()) {
			faults.add("nothing" + at);
		}
		final Rectangle screen = windows.hud.screen();
		final float reach = 2 * windows.hud.reach();
		for (int i = 0; i < controls.size(); i++) {
			final GameWindows.Control a = controls.get(i);
			if (outside(screen, a.at) > SLACK) {
				faults.add(a.name + " off the screen" + at);
			}
			// a scroll bar is as narrow as its file says, and its place is long
			final float across = a.name.endsWith("ScrollBar") ? Math.max(a.at.width, a.at.height)
					: Math.min(a.at.width, a.at.height);
			if ((across + reach) < windows.hud.inches(TOUCH_INCHES)) {
				faults.add(a.name + a.at + " too small" + at);
			}
			for (int k = 0; k < i; k++) {
				final GameWindows.Control b = controls.get(k);
				if ((Math.min(a.at.x + a.at.width, b.at.x + b.at.width) - Math.max(a.at.x, b.at.x) > SLACK)
						&& (Math.min(a.at.y + a.at.height, b.at.y + b.at.height) - Math.max(a.at.y, b.at.y) > SLACK)) {
					faults.add(a.name + " over " + b.name + at);
				}
			}
		}
	}

	@Test
	void chatAlliesAndQuests() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final int players : new int[] { 2, 12, 24 }) {
			everywhere(players, (windows, at) -> usable(windows, windows.chatWindow(), " in the chat window" + at, faults));
			everywhere(players, (windows, at) -> usable(windows, windows.allianceWindow(),
					" in the alliance window of " + players + at, faults));
		}
		everywhere(12, (windows, at) -> usable(windows, windows.questLog(), " in the quest log" + at, faults));
		none(faults);
	}

	@Test
	void theMenuWithAllItsPages() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere(12, (windows, at) -> {
			windows.menu();
			usable(windows, windows.openMenu(), " in the menu" + at, faults);
			for (final String button : new String[] { "HelpButton", "HelpOKButton", "TipsButton", "TipsOKButton",
					"SaveGameButton", "SaveGameCancelButton", "LoadGameButton", "LoadGameCancelButton", "OptionsButton",
					"GameplayButton", "OptionsCancelButton", "VideoButton", "OptionsCancelButton", "SoundButton",
					"OptionsCancelButton", "OptionsPreviousButton", "EndGameButton", "ExitButton" }) {
				usable(windows, windows.press(button), " behind " + button + at, faults);
			}
		});
		none(faults);
	}

	/** Every page of the options stands whole on the screen under every scheme, its rows and OK and Cancel clear of each other. */
	@Test
	void theOptionsFitUnderEveryScheme() throws Exception {
		final Set<String> faults = new TreeSet<>();
		final TouchHudLayoutStore before = TouchHudLayoutStore.Holder.get();
		TouchHudLayoutStore.Holder.install(InterfaceStage.nothing(TouchHudLayoutStore.class));
		final Field debugging = DebugPaths.class.getDeclaredField("available");
		debugging.setAccessible(true);
		final boolean debuggingBefore = DebugPaths.isAvailable();
		DebugPaths.makeAvailable();
		try {
			for (final int[] screen : new int[][] { { 1600, 720 }, { 2340, 1080 }, { 1280, 800 }, { 1024, 768 } }) {
				for (final int size : new int[] { 80, 100, 150 }) {
					for (final TouchLayout layout : TouchLayout.values()) {
						for (final boolean mouse : new boolean[] { false, true }) {
							final String at = " at " + screen[0] + "x" + screen[1] + ", " + size + " %, " + layout
									+ (mouse ? " with a mouse" : "");
							try (GameWindows windows = new GameWindows(new HudStage(screen[0], screen[1], size,
									HudStage.Data.WIDE, layout == TouchLayout.HERO_ARENA, 3, WindowFrames.all(SAVE_WINDOW)),
									12, this.saves)) {
								TouchInputRouter.installedRouter().setTouchLayout(layout);
								CapturedMouse.setActive(mouse);
								optionPages(windows, layout, at, faults);
							}
						}
					}
				}
			}
		}
		finally {
			CapturedMouse.setActive(false);
			TouchHudLayoutStore.Holder.install(before);
			debugging.setBoolean(null, debuggingBefore);
		}
		none(faults);
	}

	/** The axes of a mouse are turned only where the platform has its pointer captured, which a computer never has. */
	@Test
	void theInvertedAxesAreOfferedForACapturedMouseOnly() throws Exception {
		final TouchHudLayoutStore before = TouchHudLayoutStore.Holder.get();
		TouchHudLayoutStore.Holder.install(InterfaceStage.nothing(TouchHudLayoutStore.class));
		try (GameWindows windows = new GameWindows(
				new HudStage(1920, 1080, 100, HudStage.Data.WIDE, false, 3, WindowFrames.all(SAVE_WINDOW)), 12,
				this.saves)) {
			TouchInputRouter.installedRouter().setScheme(ControlScheme.MOUSE_KEYBOARD);
			windows.menu();
			windows.openMenu();
			windows.press("OptionsButton");
			for (final boolean captured : new boolean[] { false, true, false }) {
				CapturedMouse.setActive(captured);
				windows.press("GameplayButton");
				for (final String frame : new String[] { "SmashMouseInvertX", "SmashMouseInvertXLabel",
						"SmashMouseInvertY", "SmashMouseInvertYLabel" }) {
					assertEquals(captured, windows.hud.stage.root.getFrameByName(frame, 0).isVisible(),
							frame + ", captured: " + captured);
				}
				windows.press("OptionsCancelButton");
			}
		}
		finally {
			CapturedMouse.setActive(false);
			TouchHudLayoutStore.Holder.install(before);
		}
	}

	private static void optionPages(final GameWindows windows, final TouchLayout layout, final String at,
			final Set<String> faults) {
		windows.menu();
		windows.openMenu();
		windows.press("OptionsButton");
		for (final String page : new String[] { "VideoButton", "SoundButton", "NetworkButton", "GameplayButton" }) {
			final List<GameWindows.Control> controls = windows.press(page);
			assertEquals(page.equals("NetworkButton"),
					controls.stream().anyMatch(control -> String.valueOf(control.name).contains("DebugPaths")), page + at);
			wholePage(windows, " behind " + page + at, faults);
			if (!page.equals("GameplayButton")) {
				windows.press("OptionsCancelButton");
			}
		}
		if (layout == TouchLayout.HERO_ARENA) {
			((GlueTextButtonFrame) TestObjects.get(TestObjects.get(windows.hud.stage.ui.gameMenu, "options"),
					"arenaButton")).onClick(0);
			for (int page = 0; page < ArenaOptions.values().length; page++) {
				wholePage(windows, " on the page " + ArenaOptions.values()[page] + at, faults);
				windows.press("SmashArenaNext");
			}
		}
	}

	private static void wholePage(final GameWindows windows, final String at, final Set<String> faults) {
		final List<GameWindows.Control> controls = windows.menuControls();
		usable(windows, controls, at, faults);
		for (final String button : new String[] { "OptionsOKButton", "OptionsCancelButton" }) {
			assertTrue(controls.stream().anyMatch(control -> button.equals(control.name)), button + at);
		}
		final Rectangle panel = windows.place(windows.hud.stage.root.getFrameByName("OptionsPanel", 0));
		if (outside(windows.hud.screen(), panel) > SLACK) {
			faults.add("the page " + panel + " off the screen" + at);
		}
		for (final GameWindows.Control row : windows.frames(windows.hud.stage.ui.smashEscMenu)) {
			final boolean label = (row.name != null) && row.name.startsWith("Smash")
					&& (row.name.endsWith("Label") || row.name.endsWith("Value"));
			if (label && (outside(panel, row.at) > SLACK)) {
				faults.add(row.name + " off the page" + at);
			}
			for (final GameWindows.Control control : controls) {
				if (label && (Math.min(row.at.x + row.at.width, control.at.x + control.at.width)
						- Math.max(row.at.x, control.at.x) > SLACK)
						&& (Math.min(row.at.y + row.at.height, control.at.y + control.at.height)
								- Math.max(row.at.y, control.at.y) > SLACK)) {
					faults.add(row.name + " over " + control.name + at);
				}
			}
		}
		for (final GameWindows.Control control : controls) {
			if (outside(panel, control.at) > SLACK) {
				faults.add(control.name + " off the page" + at);
			}
		}
	}

	@Test
	void theClockAndTheActionsAreChosenOnTheVideoPage() throws IOException {
		try (GameWindows windows = windows(SHAPES[3], HudStage.Data.values()[0])) {
			TestObjects.set(windows.hud.stage.ui, "musicPlayer", MusicPlayer.DO_NOTHING);
			windows.menu();
			windows.openMenu();
			windows.press("OptionsButton");
			for (int time = 0; time < 2; time++) {
				windows.press("VideoButton");
				final GameUI root = windows.hud.stage.root;
				final CheckBoxFrame clock = (CheckBoxFrame) root.getFrameByName("SmashShowClock", 0);
				final CheckBoxFrame actions = (CheckBoxFrame) root.getFrameByName("SmashShowActions", 0);
				assertEquals(time == 1, clock.isChecked());
				assertEquals(time == 1, actions.isChecked());
				clock.onClick(0);
				actions.onClick(0);
				windows.press("OptionsOKButton");
				assertEquals(time == 0, GameOptions.get().isShowClock());
				assertEquals(time == 0, GameOptions.get().isShowActions());
			}
		}
	}

	@Test
	void theHeroColorsOfTheMinimapAreChosenOnTheGameplayPage() throws IOException {
		try (GameWindows windows = windows(SHAPES[3], HudStage.Data.values()[0])) {
			TestObjects.set(windows.hud.stage.ui, "musicPlayer", MusicPlayer.DO_NOTHING);
			windows.menu();
			windows.openMenu();
			windows.press("OptionsButton");
			for (final int colors : new int[] { LauncherOptions.HERO_COLORS_BY_SIDE,
				LauncherOptions.HERO_COLORS_OF_PLAYERS }) {
				windows.press("GameplayButton");
				windows.press("SmashHeroColorsButton");
				windows.press("OptionsCancelButton");
				assertEquals(1 - colors, GameOptions.get().getHeroMinimapColors());
				windows.press("GameplayButton");
				windows.press("SmashHeroColorsButton");
				windows.press("OptionsOKButton");
				assertEquals(colors, GameOptions.get().getHeroMinimapColors());
			}
		}
	}

	@Test
	void theScoreScreen() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere(12, (windows, at) -> usable(windows, windows.scoreScreen(), " on the score screen" + at, faults));
		none(faults);
	}

	@Test
	void theReplayCard() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere(12, (windows, at) -> {
			windows.replayCard();
			usable(windows, windows.replayControls(), " on the replay card" + at, faults);
		});
		none(faults);
	}

	private interface Opened {
		/** What the window shows now; the first call opens it. */
		List<GameWindows.Control> in(GameWindows windows, boolean first) throws IOException;
	}

	/** The screen is unfolded, turned or shared while a window is open: it stands as if it was opened on that screen. */
	@Test
	void anOpenWindowFollowsTheShapeOfTheScreen() throws IOException {
		final Map<String, Opened> all = new LinkedHashMap<>();
		all.put("chat window", (windows, first) -> first ? windows.chatWindow()
				: windows.controls(windows.chat().getDialogFrame()));
		all.put("alliance window", (windows, first) -> first ? windows.allianceWindow()
				: windows.controls(windows.allies().getFrame()));
		all.put("quest log", (windows, first) -> first ? windows.questLog()
				: windows.controls(windows.hud.stage.questDialog().getFrame()));
		all.put("saving page", (windows, first) -> {
			if (first) {
				windows.menu();
				windows.openMenu();
				windows.press("SaveGameButton");
			}
			windows.keyboard(0.5f);
			return windows.menuControls();
		});
		all.put("score screen", (windows, first) -> first ? windows.scoreScreen()
				: windows.controls(windows.hud.stage.root.getFrameByName("ScoreScreenFrame", 0)));
		for (final String page : new String[] { "HelpButton", "TipsButton", "LoadGameButton", "OptionsButton GameplayButton",
				"OptionsButton VideoButton", "OptionsButton SoundButton", "EndGameButton" }) {
			all.put("menu behind " + page, (windows, first) -> {
				if (first) {
					windows.menu();
					windows.openMenu();
					for (final String button : page.split(" ")) {
						windows.press(button);
					}
				}
				return windows.frames(windows.hud.stage.ui.smashEscMenu);
			});
		}
		all.put("list of an option", (windows, first) -> {
			final GameUI root = windows.hud.stage.root;
			if (first) {
				windows.menu();
				windows.openMenu();
				windows.press("OptionsButton");
				windows.press("VideoButton");
				((PopupMenuFrame) root.getFrameByName("EscOptionsResolutionMenu", 0)).onClick(0);
			}
			return windows.frames(((PopupMenuFrame) root.getFrameByName("EscOptionsResolutionMenu", 0)).getPopupMenuFrame());
		});
		all.put("log", (windows, first) -> {
			if (first) {
				windows.messageLog();
			}
			return windows.frames(windows.hud.stage.ui.messageLog.getFrame());
		});
		all.put("cinematic", (windows, first) -> {
			if (first) {
				windows.cinematic();
			}
			return windows.frames(windows.hud.stage.ui.cinematicPanel);
		});
		all.put("messages", (windows, first) -> {
			if (first) {
				windows.messages();
			}
			windows.hud.stage.messages.liftGameMessages();
			return windows.messageFrames();
		});
		all.put("boards", (windows, first) -> {
			if (first) {
				windows.boards();
			}
			windows.boardsFrame();
			return windows.boardFrames();
		});
		all.put("script dialog", (windows, first) -> {
			if (first) {
				windows.scriptDialog();
			}
			return windows.frames(windows.hud.stage.root.getFrameByName("ScriptDialog", 0));
		});
		all.put("replay card", (windows, first) -> {
			if (first) {
				windows.replayCard();
			}
			else {
				windows.updateReplayCard();
			}
			return windows.replayControls();
		});
		final Set<String> faults = new TreeSet<>();
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] from : SHAPES) {
				for (final int[] to : SHAPES) {
					for (final Map.Entry<String, Opened> window : all.entrySet()) {
						final String at = " of the " + window.getKey() + " at " + to[0] + "x" + to[1] + ", 120 %, " + data
								+ " from " + from[0] + "x" + from[1];
						final List<GameWindows.Control> fresh;
						try (GameWindows windows = windows(to, data)) {
							fresh = window.getValue().in(windows, true);
						}
						try (GameWindows windows = windows(from, data)) {
							window.getValue().in(windows, true);
							windows.hud.resize(to[0], to[1]);
							final List<GameWindows.Control> now = window.getValue().in(windows, false);
							assertFalse(fresh.isEmpty(), at);
							moved(fresh, now, at, faults);
						}
					}
				}
			}
		}
		none(faults);
	}

	/** What the player has set on the replay card is still set on the other arrangement, and each button acts once. */
	@Test
	void theReplayCardKeepsItsStateOverAFold() throws IOException {
		for (final HudStage.Data data : HudStage.Data.values()) {
			try (GameWindows windows = windows(SHAPES[3], data)) {
				final ReplayPanel card = windows.replayCard();
				final GameUI root = windows.hud.stage.root;
				((SimpleCheckBoxFrame) root.getFrameByName("ReplayFogCheckBox", 0)).setChecked(false);
				((SimpleCheckBoxFrame) root.getFrameByName("ReplayCameraCheckBox", 0)).setChecked(true);
				TestObjects.set(windows.hud.stage.viewer, "replayVisionPlayer", 2);
				card.changeSpeed(1);
				card.togglePause();
				final int frames = root.getChildFrames().size();
				for (final int[] shape : new int[][] { SHAPES[1], SHAPES[3], SHAPES[1], SHAPES[3] }) {
					windows.hud.resize(shape[0], shape[1]);
					TestObjects.set(card, "autoCameraTime", -1000f);
					windows.updateReplayCard();
					final CommandCardIcon pause = ((CommandCardIcon[]) TestObjects.get(card, "buttons"))[0];
					pause.onClick(0);
					assertFalse(card.isPaused(), "one press of the button changes it once");
					pause.onClick(0);
					assertFalse(((SimpleCheckBoxFrame) root.getFrameByName("ReplayFogCheckBox", 0)).isChecked());
					assertTrue(((SimpleCheckBoxFrame) root.getFrameByName("ReplayCameraCheckBox", 0)).isChecked());
					assertTrue(card.isPaused());
					assertEquals("2X", text(windows, "ReplaySpeedMultiplier", 0));
					assertTrue(((StringFrame) TestObjects.get(card, "visionTitle")).getText().contains("Player 3"));
					assertEquals(frames, root.getChildFrames().size());
				}
			}
		}
	}

	/** Under the Hero Arena scheme the texts stand between the stick and the round buttons of the screen there is now. */
	@Test
	void theMessagesOfTheHeroArenaFollowTheShapeOfTheScreen() throws IOException {
		final Set<String> faults = new TreeSet<>();
		int different = 0;
		for (final HudStage.Data data : HudStage.Data.values()) {
			for (final int[] from : SHAPES) {
				for (final int[] to : SHAPES) {
					final String at = " of the messages at " + to[0] + "x" + to[1] + ", " + data + " from " + from[0] + "x"
							+ from[1];
					final List<GameWindows.Control> fresh;
					try (GameWindows windows = arena(to, data)) {
						windows.messages();
						fresh = windows.messageFrames();
					}
					try (GameWindows windows = arena(from, data)) {
						windows.messages();
						final List<GameWindows.Control> before = windows.messageFrames();
						windows.hud.resize(to[0], to[1]);
						windows.hud.stage.messages.liftGameMessages();
						moved(fresh, windows.messageFrames(), at, faults);
						different += Math.abs(before.get(1).at.width - fresh.get(1).at.width) > SLACK ? 1 : 0;
					}
				}
			}
		}
		none(faults);
		assertTrue(different > 0, "the screens differ for the messages");
	}

	private GameWindows arena(final int[] screen, final HudStage.Data data) throws IOException {
		final GameWindows windows = new GameWindows(new HudStage(screen[0], screen[1], 100, data, true, 3,
				WindowFrames.all(SAVE_WINDOW)), 4, this.saves);
		windows.hud.showArenaButtons();
		return windows;
	}

	/** What the player has typed, set, chosen and scrolled to in a window is still there on the other screen. */
	@Test
	void nothingIsLostWhenTheScreenChangesUnderAWindow() throws IOException {
		for (final HudStage.Data data : HudStage.Data.values()) {
			try (GameWindows windows = windows(SHAPES[3], data)) {
				final GameUI root = windows.hud.stage.root;
				windows.menu();
				windows.openMenu();
				windows.press("SaveGameButton");
				((EditBoxFrame) root.getFrameByName("SaveGameFileEditBox", 0)).setText("My game", root,
						windows.hud.stage.viewport);
				fold(windows);
				assertTrue(root.getFrameByName("SaveOnly", 0).isVisible());
				assertEquals("My game", ((EditBoxFrame) root.getFrameByName("SaveGameFileEditBox", 0)).getText());
				windows.press("SaveGameCancelButton");
				windows.press("OptionsButton");
				windows.press("SoundButton");
				final CheckBoxFrame music = (CheckBoxFrame) root.getFrameByName("MusicCheckBox", 0);
				final boolean checked = music.isChecked();
				music.onClick(0);
				fold(windows);
				assertEquals(!checked, music.isChecked());
				music.onClick(0);
				assertEquals(checked, music.isChecked(), "one press changes it once");
			}
			try (GameWindows windows = windows(SHAPES[3], data)) {
				windows.scoreScreen();
				((GlueButtonFrame) windows.hud.stage.root.getFrameByName("ScoreScreenTabButton2", 0)).onClick(0);
				final Object rows = TestObjects.get(windows.hud.stage.ui.scoreScreen, "rows");
				fold(windows);
				assertEquals(2, TestObjects.get(windows.hud.stage.ui.scoreScreen, "tab"));
				assertSame(rows, TestObjects.get(windows.hud.stage.ui.scoreScreen, "rows"));
			}
			try (GameWindows windows = windows(SHAPES[3], data)) {
				windows.messageLog();
				final ScrollBarFrame bar = ((TextAreaFrame) windows.hud.stage.root.getFrameByName("LogArea", 0))
						.getScrollBarFrame();
				bar.setValue(windows.hud.stage.root, windows.hud.stage.viewport, 40);
				fold(windows);
				assertEquals(40, bar.getValue());
			}
			try (GameWindows windows = windows(SHAPES[3], data)) {
				final CScriptDialog dialog = windows.scriptDialog();
				windows.input();
				TestObjects.set(windows.hud.stage.ui, "unitOrderListener", windows.commandListener());
				fold(windows);
				assertTrue(dialog.isVisible());
				((GlueTextButtonFrame) dialog.getButtons().get(1).getButtonFrame()).onClick(0);
				assertEquals(1, windows.commands.size(), windows.commands.toString());
			}
		}
	}

	private static void fold(final GameWindows windows) {
		windows.hud.resize(SHAPES[1][0], SHAPES[1][1]);
		windows.hud.resize(SHAPES[0][0], SHAPES[0][1]);
		windows.hud.resize(SHAPES[3][0], SHAPES[3][1]);
	}

	private GameWindows windows(final int[] screen, final HudStage.Data data) throws IOException {
		return new GameWindows(new HudStage(screen[0], screen[1], 120, data, false, 3, WindowFrames.all(SAVE_WINDOW)), 4,
				this.saves);
	}

	@Test
	void theKeyboardLeavesTheChatLineInSight() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere(2, (windows, at) -> {
			windows.openChatLine();
			for (final float part : new float[] { 0.4f, 0.5f, 0.6f }) {
				windows.keyboard(part);
				final float above = windows.chatLine().y - windows.hud.above(part);
				if ((above < 0) || (above > 0.02f)) {
					faults.add("the line " + above + " above a keyboard of " + part + at);
				}
				if (outside(windows.hud.screen(), windows.chatLine()) > SLACK) {
					faults.add("the line off the screen with a keyboard of " + part + at);
				}
			}
		});
		none(faults);
	}

	/** The list has its height back, and all under it its place, when the keyboard is gone or another page shows. */
	@Test
	void theSaveWindowIsWholeAgainWithoutTheKeyboard() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere(2, (windows, at) -> {
			windows.menu();
			windows.openMenu();
			final List<GameWindows.Control> before = windows.press("SaveGameButton");
			final Rectangle list = windows.place("FileListFrame");
			windows.keyboard(0.6f);
			windows.keyboard(0);
			moved(before, windows.menuControls(), " after the keyboard" + at, faults);
			assertTrue(windows.hud.stage.root.getFrameByName("FileListFrame", 0).isVisible());
			assertEquals(list.height, windows.place("FileListFrame").height, SLACK, at);
			windows.keyboard(0.6f);
			windows.press("SaveGameCancelButton");
			windows.keyboard(0);
			moved(before, windows.press("SaveGameButton"), " opened again" + at, faults);
		});
		none(faults);
	}

	@Test
	void theSaveWindowStandsStillOverTheKeyboard() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final int[] screen : SHAPES) {
			for (final float height : new float[] { 0.288f, SAVE_WINDOW }) {
				try (GameWindows windows = new GameWindows(new HudStage(screen[0], screen[1], 120, HudStage.Data.WIDE, false, 3,
						WindowFrames.all(height, true)), 2, this.saves)) {
					windows.menu();
					windows.openMenu();
					windows.press("SaveGameButton");
					for (final float part : new float[] { 0.4f, 0.5f, 0.6f }) {
						windows.keyboard(part);
						final List<GameWindows.Control> first = windows.menuControls();
						for (int frame = 0; frame < 3; frame++) {
							windows.keyboard(part);
							moved(first, windows.menuControls(), " a frame later on " + screen[0] + ", keyboard " + part, faults);
						}
					}
				}
			}
		}
		none(faults);
	}

	private static void moved(final List<GameWindows.Control> fresh, final List<GameWindows.Control> now, final String at,
			final Set<String> faults) {
		assertEquals(fresh.size(), now.size(), at);
		for (int i = 0; i < fresh.size(); i++) {
			final Rectangle a = fresh.get(i).at;
			final Rectangle b = now.get(i).at;
			final float off = Math.max(Math.max(Math.abs(a.x - b.x), Math.abs(a.y - b.y)),
					Math.max(Math.abs(a.width - b.width), Math.abs(a.height - b.height)));
			if (off > SLACK) {
				faults.add(now.get(i).name + " " + off + " off" + at);
			}
		}
	}

	@Test
	void theDimmingAndTheFilterCoverTheWholeScreen() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere(2, (windows, at) -> {
			final MeleeUI ui = windows.hud.stage.ui;
			windows.closedScoreScreen(() -> {
			});
			for (final boolean unscaled : new boolean[] { false, true }) {
				windows.hud.setUnscaled(unscaled);
				final PictureLog drawn = PictureLog.create();
				final CineFilter filter = new CineFilter();
				filter.display(true);
				TestObjects.set(ui, "cineFilter", filter);
				final Texture white = windows.hud.stage.root.loadTexture(InterfaceStage.ICON);
				TestObjects.set(white, "uWrap", TextureWrap.Repeat);
				TestObjects.set(white, "vWrap", TextureWrap.Repeat);
				TestObjects.set(filter, "textureLoaded", true);
				TestObjects.set(filter, "texture", white);
				TestObjects.call(ui, "renderCineFilter", new Class<?>[] { SpriteBatch.class }, drawn);
				whole(windows, drawn, "the filter" + at, faults);
				drawn.places.clear();
				TestObjects.set(ui, "dialogDimPortrait", new Rectangle());
				TestObjects.call(ui, "renderDialogWorldDim", new Class<?>[] { SpriteBatch.class, Texture.class }, drawn,
						windows.hud.stage.root.loadTexture(InterfaceStage.ICON));
				whole(windows, drawn, "the dimming" + at, faults);
			}
		});
		none(faults);
	}

	/** The bars of a cinematic stand on the screen's edges and the world is drawn from the lower one up. */
	@Test
	void theBarsOfACinematicReachTheEdges() throws IOException {
		barsOfACinematic(0);
	}

	/** They go on beside a cut-out, which the portrait and the text of the cinematic keep clear of. */
	@Test
	void theBarsOfACinematicReachTheEdgesBesideACutOut() throws IOException {
		ScreenEdges.show(ScreenEdges.of(2400, 1080, 50, 0, 490, 100, 590));
		try {
			barsOfACinematic(100 / 1080f);
		}
		finally {
			ScreenEdges.show(ScreenEdges.NONE);
		}
	}

	/** @param side what a cut-out takes from the side, in heights of the screen */
	private void barsOfACinematic(final float side) throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere(2, (windows, at) -> {
			windows.cinematic();
			final Rectangle panel = ((AbstractRenderableFrame) windows.hud.stage.ui.cinematicPanel).getRenderBounds();
			final HudViewport viewport = windows.hud.stage.viewport;
			final float left = ((panel.x - ((viewport.getMinWorldWidth() - viewport.getWorldWidth()) / 2))
					/ viewport.getWorldWidth()) * Gdx.graphics.getWidth();
			assertEquals(side * Gdx.graphics.getHeight(), left, 1.5f, "the portrait's side" + at);
			final Rectangle screen = windows.hud.screen();
			final Rectangle top = windows.place("CinematicTopBorder");
			final Rectangle bottom = windows.place("CinematicBottomBorder");
			for (final Rectangle bar : new Rectangle[] { top, bottom }) {
				if ((bar.x > (screen.x + SLACK)) || ((bar.x + bar.width) < ((screen.x + screen.width) - SLACK))) {
					faults.add("a bar from " + bar.x + " to " + (bar.x + bar.width) + at);
				}
			}
			final float over = (screen.y + screen.height) - (top.y + top.height);
			final float under = bottom.y - screen.y;
			if (Math.abs(over) > SLACK) {
				faults.add(over + " over the upper bar" + at);
			}
			if (Math.abs(under) > SLACK) {
				faults.add(under + " under the lower bar" + at);
			}
			final int height = Gdx.graphics.getHeight();
			TestObjects.set(windows.hud.stage.ui, "worldFrameInCinematic", true);
			final Rectangle world = windows.world();
			final float worldBottom = screen.y + ((world.y * screen.height) / height);
			if (worldBottom > (bottom.y + bottom.height + SLACK)) {
				faults.add("nothing between the lower bar and the world from " + worldBottom + at);
			}
			assertEquals(height, world.y + world.height, 1, at);
		});
		none(faults);
	}

	/** A finger that drags near the edges scrolls between the console and the upper edge of the screen. */
	@Test
	void theWorldScrollsDownToTheConsole() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere(2, (windows, at) -> {
			final Rectangle screen = windows.hud.screen();
			TestObjects.set(windows.hud.stage.ui, "touchScrollRect", new Rectangle());
			final float[] scroll = new float[4];
			assertTrue(windows.input() != null && windows.hud.stage.ui.touchScrollBounds(scroll), at);
			final int height = Gdx.graphics.getHeight();
			assertEquals(0, scroll[1], at);
			final float lowest = (screen.y + screen.height) - ((scroll[3] * screen.height) / height);
			final float console = (windows.hud.data.reforged ? 0.21333f : 0.21f) * 0.6f;
			if (Math.abs(lowest - console) > SLACK) {
				faults.add("the world scrolls down to " + lowest + " over a console of " + console + at);
			}
		});
		none(faults);
	}

	/** Every corner and the middle of each edge of the screen is under one of the pictures. */
	private static void whole(final GameWindows windows, final PictureLog drawn, final String what,
			final Set<String> faults) {
		final Rectangle screen = windows.hud.screen();
		for (int i = 0; i < 9; i++) {
			final float x = screen.x + (screen.width * (0.001f + (0.499f * (i % 3))));
			final float y = screen.y + (screen.height * (0.001f + (0.499f * (i / 3))));
			boolean covered = false;
			for (final Rectangle place : drawn.places) {
				covered |= windows.hud.toDesign(place).contains(x, y);
			}
			if (!covered) {
				faults.add(what + " leaves " + x + ", " + y + " open");
			}
		}
	}

	@Test
	void theKeyboardLeavesTheNameOfTheSavedGameInSight() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere(2, (windows, at) -> {
			windows.menu();
			windows.openMenu();
			windows.press("SaveGameButton");
			for (final float part : new float[] { 0.4f, 0.5f, 0.6f }) {
				windows.keyboard(part);
				final Rectangle name = windows.place("SaveGameFileEditBox");
				if (name.y < windows.hud.above(part)) {
					faults.add("the name " + (windows.hud.above(part) - name.y) + " under a keyboard of " + part + at);
				}
				if (outside(windows.hud.screen(), name) > SLACK) {
					faults.add("the name off the screen with a keyboard of " + part + at);
				}
				for (final String button : new String[] { "SaveGameSaveButton", "SaveGameDeleteButton",
						"SaveGameCancelButton" }) {
					final Rectangle place = windows.place(button);
					if ((place.y < windows.hud.above(part)) || (outside(windows.hud.screen(), place) > SLACK)) {
						faults.add(button + " under a keyboard of " + part + at);
					}
				}
				usable(windows, windows.menuControls(), " over a keyboard of " + part + at, faults);
				final Rectangle list = windows.place("FileListFrame");
				if ((list.height < 0.03f) || (list.y < (name.y + name.height)) || (outside(windows.hud.screen(), list) > SLACK)) {
					faults.add("the list " + list + " over " + name + " with a keyboard of " + part + at);
				}
			}
		});
		none(faults);
	}

	private static CheckBoxFrame box(final GameWindows windows, final String kind, final int player) {
		return (CheckBoxFrame) windows.hud.stage.root.getFrameByName(kind, player);
	}

	/** The players whose rows show, from the top down. */
	private static List<Integer> shownRows(final GameWindows windows) {
		final List<Integer> shown = new ArrayList<>();
		for (int player = 1; player < 24; player++) {
			if (windows.hud.stage.root.getFrameByName("AllianceSlot", player).isVisible()) {
				shown.add(player);
			}
		}
		return shown;
	}

	private static String text(final GameWindows windows, final String kind, final int player) {
		return ((StringFrame) windows.hud.stage.root.getFrameByName(kind, player)).getText();
	}

	/** A part of the row of a player, who is at least 1. */
	private static AbstractRenderableFrame delayFrame(final MeleeAllianceDialog dialog, final String part, final int player) {
		return (AbstractRenderableFrame) TestObjects.get(((List<?>) TestObjects.get(dialog, "rows")).get(player - 1), part);
	}

	/** A LAN game's delays stand whole between the name, which makes room, and the Ally box; they follow the link. */
	@Test
	void theDelaysOfALanGameStandBesideTheNames() throws IOException {
		final Set<String> faults = new TreeSet<>();
		everywhere(4, (windows, at) -> {
			final int[] delays = { 0, 45, 0, 1250 };
			final MeleeAllianceDialog dialog = windows.allies();
			for (int player = 1; player < 4; player++) {
				windows.hud.stage.simulation.getPlayer(player).setName("A player's long name");
			}
			dialog.setDelays(player -> delays[player]);
			windows.allianceWindow();
			final GameUI root = windows.hud.stage.root;
			assertFalse(delayFrame(dialog, "delayText", 2).isVisible(), at);
			assertFalse(delayFrame(dialog, "delayMark", 2).isVisible(), at);
			assertEquals("45 ms", ((StringFrame) delayFrame(dialog, "delayText", 1)).getText(), at);
			delays[1] = 300;
			dialog.updateDelays();
			assertEquals("300 ms", ((StringFrame) delayFrame(dialog, "delayText", 1)).getText(), at);
			for (final int player : new int[] { 1, 3 }) {
				final Rectangle name = ((AbstractRenderableFrame) root.getFrameByName("PlayerNameLabel", player)).getRenderBounds();
				final Rectangle text = delayFrame(dialog, "delayText", player).getRenderBounds();
				final Rectangle mark = delayFrame(dialog, "delayMark", player).getRenderBounds();
				final Rectangle ally = ((AbstractRenderableFrame) root.getFrameByName("AllyCheckBox", player)).getRenderBounds();
				final float nameEnd = name.x + ((StringFrame) root.getFrameByName("PlayerNameLabel", player)).getPredictedViewportWidth();
				if ((nameEnd > text.x) || ((text.x + text.width) > mark.x) || ((mark.x + mark.width) > ally.x)
						|| (text.width <= 0) || (mark.width <= 0)) {
					faults.add("name to " + nameEnd + ", delay " + text + ", mark " + mark + ", box " + ally + at);
				}
			}
		});
		none(faults);
	}

	/** The rows go on under a wheel and under a pressed bar, and what was set in them stays until it is accepted. */
	@Test
	void theRowsOfManyAlliesScroll() throws IOException {
		everywhere(24, (windows, at) -> {
			final CPlayer local = windows.hud.stage.simulation.getPlayer(0);
			TestObjects.set(local, "gold", 1000);
			final MeleeUIInput input = windows.input();
			windows.allianceWindow();
			final List<Integer> top = shownRows(windows);
			assertEquals(1, top.get(0), at);
			assertTrue(top.size() >= 10, top + at);
			final ScrollBarFrame bar = (ScrollBarFrame) windows.hud.stage.root.getFrameByName("AllianceDialogScrollBar", 0);
			assertTrue(bar.isVisible(), at);
			box(windows, "AllyCheckBox", 1).setChecked(true);
			final int[] gold = windows.pixels(windows.hud.stage.root.getFrameByName("GoldBackdrop", 1));
			press(input, gold);
			input.touchUp(gold[0], gold[1], 0, Input.Buttons.LEFT);
			assertEquals("100", text(windows, "GoldText", 1), at);

			VirtualCursorAccess.at(gold);
			input.scrolled(0, 1);
			assertEquals(2, shownRows(windows).get(0), at);
			input.scrolled(0, 0.5f);
			assertEquals(2, shownRows(windows).get(0), at);
			input.scrolled(0, 0.5f);
			assertEquals(3, shownRows(windows).get(0), at);
			assertEquals(top.size(), shownRows(windows).size(), at);

			final UIFrame thumb = windows.hud.stage.root.getFrameByName("AllianceDialogScrollBarThumb", 0);
			final int[] from = windows.pixels(thumb);
			final int[] below = windows.pixels(windows.hud.stage.root.getFrameByName("AllianceDialogScrollBarDown", 0));
			press(input, from);
			input.touchDragged(from[0], below[1], 0, 0);
			input.touchUp(from[0], below[1], 0, Input.Buttons.LEFT);
			final List<Integer> bottom = shownRows(windows);
			assertEquals(23, bottom.get(bottom.size() - 1), at);
			assertEquals(top.size(), bottom.size(), at);
			box(windows, "AllyCheckBox", 23).setChecked(true);
			box(windows, "VisionCheckBox", 23).setChecked(true);
			input.scrolled(0, -30);
			assertEquals(top, shownRows(windows), at);
			assertTrue(box(windows, "AllyCheckBox", 1).isChecked(), at);
			assertEquals("100", text(windows, "GoldText", 1), at);

			windows.press("AllianceAcceptButton");
			assertTrue(windows.commands.contains("transferResources[1, 100, 0]"), windows.commands + at);
			assertTrue(windows.commands.contains("setAlliance[23, 0, true]"), windows.commands + at);
			final int sent = windows.commands.size();
			// opened again before the commands have come back
			windows.allianceWindow();
			assertTrue(box(windows, "AllyCheckBox", 1).isChecked(), at);
			assertTrue(box(windows, "VisionCheckBox", 23).isChecked(), at);
			assertEquals("0", text(windows, "GoldText", 1), at);
			windows.press("AllianceAcceptButton");
			assertEquals(sent, windows.commands.size(), at);
			// they never arrived
			TestObjects.set(windows.hud.stage.simulation, "gameTurnTick", 1000);
			windows.allianceWindow();
			assertFalse(box(windows, "AllyCheckBox", 1).isChecked(), at);
		});
	}

	/** The game has allied victory only once the command is played in a step, like the choices of the rows. */
	@Test
	void alliedVictoryIsACommandLikeTheRows() throws IOException {
		everywhere(4, (windows, at) -> {
			final CSimulation game = windows.hud.stage.simulation;
			final CPlayer local = game.getPlayer(0);
			windows.menu();
			final CheckBoxFrame victory = (CheckBoxFrame) windows.hud.stage.root.getFrameByName("AlliedVictoryCheckBox", 0);
			windows.allianceWindow();
			windows.press("AllianceAcceptButton");
			assertEquals(Collections.emptyList(), windows.commands, "nothing was changed" + at);
			windows.allianceWindow();
			windows.press("AlliedVictoryCheckBox");
			windows.press("AllianceAcceptButton");
			assertEquals(List.of("setAlliedVictory[true]"), windows.commands, at);
			assertEquals(0, local.getPlayerState(game, CPlayerState.ALLIED_VICTORY), at);
			// opened again before the command has come back
			windows.allianceWindow();
			assertTrue(victory.isChecked(), at);
			windows.press("AllianceAcceptButton");
			assertEquals(1, windows.commands.size(), at);
			local.setPlayerState(game, CPlayerState.ALLIED_VICTORY, 1);
			windows.allianceWindow();
			windows.press("AlliedVictoryCheckBox");
			windows.press("AllianceAcceptButton");
			assertEquals("setAlliedVictory[false]", windows.commands.get(1), at);
		});
	}

	private static void press(final MeleeUIInput input, final int[] at) {
		input.touchDown(at[0], at[1], 0, Input.Buttons.LEFT);
	}
}
