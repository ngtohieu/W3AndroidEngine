package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.TouchSettings;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

/**
 * Boards, timers, dialogs and quests on screens of 4:3, 16:9 and 20:9, at the usual and at the largest interface size:
 * all of it is on the screen, above the console, and nothing covers another.
 */
class BoardLayoutTest {
	private static final int[][] SCREENS = { { 1024, 768 }, { 1920, 1080 }, { 2400, 1080 } };
	private static final float[] SIZES = { 1, TouchSettings.MAX_HUD_SCALE };

	private interface Layout {
		void check(InterfaceStage stage, String where);
	}

	private static void onEveryScreen(final Layout layout) {
		for (final int[] screen : SCREENS) {
			for (final float size : SIZES) {
				try (InterfaceStage stage = new InterfaceStage(screen[0], screen[1], size)) {
					layout.check(stage, screen[0] + "x" + screen[1] + " at " + size);
				}
			}
		}
	}

	private static Rectangle bounds(final UIFrame frame) {
		return ((AbstractRenderableFrame) frame).getRenderBounds();
	}

	private static Rectangle bounds(final InterfaceStage stage, final String name) {
		return bounds(stage.root.getFrameByName(name, 0));
	}

	private static CMultiboard board(final InterfaceStage stage, final int rows) {
		final CMultiboard board = new CMultiboard();
		board.setRowCount(rows);
		board.setColumnCount(4);
		board.setItemsWidth(0.06f);
		board.setItemsValue("text");
		board.setItemsIcon(InterfaceStage.ICON);
		board.setTitle("The title of the board");
		board.setDisplayed(true);
		stage.simulation.setShownMultiboard(board);
		return board;
	}

	private static CLeaderboard leaderboard(final InterfaceStage stage, final int rows) {
		final CLeaderboard board = new CLeaderboard();
		board.setLabel("Leaders");
		for (int i = 0; i < rows; i++) {
			board.addItem("Name " + i, i, -2 - i);
		}
		stage.messages.setLeaderboard(board);
		return board;
	}

	private static void timers(final InterfaceStage stage, final int count) {
		for (int i = 0; i < count; i++) {
			final CTimerDialog dialog = stage.messages.createTimerDialog(null);
			dialog.setTitle("Wave " + i, Runnable::run);
			dialog.setVisible(true, Runnable::run);
		}
	}

	private static void assertSeen(final InterfaceStage stage, final List<Rectangle> frames, final String where) {
		final Rectangle screen = stage.screen();
		final float console = GameUI.convertY(stage.viewport, stage.ui.consoleTop());
		for (int i = 0; i < frames.size(); i++) {
			final Rectangle frame = frames.get(i);
			final String which = where + ", " + i + ": " + frame + " on " + screen;
			assertTrue(frame.x >= (screen.x - 0.5f), which);
			assertTrue((frame.x + frame.width) <= (screen.x + screen.width + 0.5f), which);
			assertTrue((frame.y + frame.height) <= (screen.height + 0.5f), which);
			assertTrue(frame.y >= (console - 0.5f), which);
			for (int j = 0; j < i; j++) {
				assertFalse(frame.overlaps(frames.get(j)), which + " covers " + j + ": " + frames.get(j));
			}
		}
	}

	@Test
	void aMinimizedBoardIsAsWideAsItsTitleWhateverItsColumns() {
		for (final int[] screen : SCREENS) {
			try (InterfaceStage stage = new InterfaceStage(screen[0], screen[1], 1)) {
				final CMultiboard board = board(stage, 3);
				stage.frame();
				final float open = bounds(stage, "MultiboardTitleBackdrop").width;
				board.setMinimized(true);
				stage.frame();
				final float minimized = bounds(stage, "MultiboardTitleBackdrop").width;
				assertTrue(minimized < open, screen[0] + ": " + minimized + " of " + open);
				board.setColumnCount(1);
				stage.frame();
				assertEquals(minimized, bounds(stage, "MultiboardTitleBackdrop").width, 0.5f);
			}
		}
	}

	@Test
	void boardsAndTimersAreOnTheScreenAboveTheConsole() {
		for (final int rows : new int[] { 1, 6, 12, 20 }) {
			for (final int items : new int[] { 0, 3, 8 }) {
				for (final int timers : new int[] { 0, 1, 3, 6 }) {
					onEveryScreen((stage, where) -> {
						board(stage, rows);
						leaderboard(stage, items);
						timers(stage, timers);
						stage.frame();
						stage.frame();
						final List<Rectangle> frames = new ArrayList<>();
						frames.add(bounds(stage, "MultiboardTitleBackdrop"));
						frames.add(bounds(stage, "MultiboardBackdrop"));
						frames.add(bounds(stage, "Leaderboard"));
						for (final CTimerDialog dialog : stage.timerDialogs) {
							frames.add(bounds(dialog.getFrame()));
						}
						assertSeen(stage, frames, where + " with " + rows + " rows, " + items + " items and " + timers
								+ " timers");
					});
				}
			}
		}
	}

	@Test
	void aLongLeaderboardIsOnTheScreenAboveTheConsole() {
		onEveryScreen((stage, where) -> {
			leaderboard(stage, 24);
			timers(stage, 1);
			stage.frame();
			stage.frame();
			assertSeen(stage, Collections.singletonList(bounds(stage, "Leaderboard")), where);
			final Rectangle box = bounds(stage, "Leaderboard");
			final StringFrame labels = (StringFrame) stage.root.getFrameByName("SmashLeaderboardLabels", 0);
			assertTrue(labels.getPredictedViewportHeight() <= box.height, where + ": the rows are in the box");
		});
	}

	@Test
	void theCellsAreInTheirRows() {
		onEveryScreen((stage, where) -> {
			board(stage, 20);
			stage.frame();
			stage.frame();
			final Rectangle body = bounds(stage, "MultiboardBackdrop");
			float above = body.y + body.height;
			for (int row = 0; row < 20; row++) {
				final Rectangle text = bounds(stage, "SmashMultiboardCell" + (row * 4));
				final Rectangle icon = bounds(stage, "SmashMultiboardIcon" + (row * 4));
				assertTrue((text.y + text.height) <= (above + 0.5f), where + " row " + row);
				assertTrue((icon.y >= (text.y - 0.5f)) && ((icon.x + icon.width) <= (text.x + 0.5f)),
						where + " row " + row);
				above = text.y;
			}
			assertTrue(above >= body.y, where);
		});
	}

	@Test
	void theUsualSizeKeepsTheRowsAndTheBoardComesBackToThem() {
		try (InterfaceStage stage = new InterfaceStage(2400, 1080, TouchSettings.MAX_HUD_SCALE)) {
			final CMultiboard board = board(stage, 20);
			stage.frame();
			stage.frame();
			final float larger = bounds(stage, "MultiboardBackdrop").height;
			stage.viewport.setUnscaled(true);
			stage.root.updateRootBounds();
			stage.frame();
			final float usual = bounds(stage, "MultiboardBackdrop").height;
			assertEquals(GameUI.convertY(stage.viewport, 0.0052f + (20 * 0.014f) + 0.0074f), usual, 0.1f);
			assertTrue(larger < usual);
			board.setRowCount(3);
			stage.viewport.setUnscaled(false);
			stage.root.updateRootBounds();
			stage.frame();
			assertEquals(GameUI.convertY(stage.viewport, 0.0052f + (3 * 0.014f) + 0.0074f),
					bounds(stage, "MultiboardBackdrop").height, 0.1f, "few rows need no smaller ones");
		}
	}

	/** The interface drawn at another scale, as the open menu and a changed setting do it. */
	private static void rescale(final InterfaceStage stage, final boolean unscaled) {
		stage.viewport.setUnscaled(unscaled);
		stage.root.updateRootBounds();
		stage.ui.timerDialogSlots.clear();
		stage.ui.leaderboardSlot = -1;
		stage.multiboard.resetAnchor();
		quietFrames(stage);
	}

	private static void quietFrames(final InterfaceStage stage) {
		for (int i = 0; i < 4; i++) {
			stage.frame();
		}
	}

	@Test
	void boardsShownForLongFollowTheScaleAndTheirRows() {
		try (InterfaceStage stage = new InterfaceStage(2400, 1080, TouchSettings.MAX_HUD_SCALE)) {
			final CMultiboard board = board(stage, 20);
			final CLeaderboard leaders = leaderboard(stage, 24);
			quietFrames(stage);
			final Rectangle rows = new Rectangle(bounds(stage, "MultiboardBackdrop"));
			final Rectangle names = new Rectangle(bounds(stage, "Leaderboard"));
			rescale(stage, true);
			assertTrue(bounds(stage, "MultiboardBackdrop").height > rows.height);
			assertTrue(bounds(stage, "Leaderboard").height > names.height);
			rescale(stage, false);
			assertEquals(rows, bounds(stage, "MultiboardBackdrop"));
			assertEquals(names, bounds(stage, "Leaderboard"));
			board.setRowCount(3);
			leaders.clear();
			leaders.addItem("Name", 1, -2);
			quietFrames(stage);
			timers(stage, 3);
			quietFrames(stage);
			for (int i = 1; i < 24; i++) {
				leaders.addItem("Name " + i, i, -2 - i);
			}
			board.setRowCount(20);
			quietFrames(stage);
			assertSeen(stage, Arrays.asList(bounds(stage, "MultiboardBackdrop"), bounds(stage, "Leaderboard")),
					"after more rows");
		}
	}

	@Test
	void rowsThatShrinkALittleKeepTheirTextsBesideTheirIcons() {
		try (InterfaceStage stage = new InterfaceStage(1280, 720, TouchSettings.MAX_HUD_SCALE)) {
			final CMultiboard board = board(stage, 10);
			for (int rows = 10; rows < 30; rows++) {
				board.setRowCount(rows);
				board.setItemsWidth(0.06f);
				board.setItemsValue("text");
				board.setItemsIcon(InterfaceStage.ICON);
				quietFrames(stage);
				try (InterfaceStage other = new InterfaceStage(1280, 720, TouchSettings.MAX_HUD_SCALE)) {
					board(other, rows);
					quietFrames(other);
					assertEquals(bounds(other, "SmashMultiboardCell0").x, bounds(stage, "SmashMultiboardCell0").x, 0.001f,
							rows + " rows");
				}
			}
		}
	}

	@Test
	void aLeaderboardThatGrowsWhereItHangsStaysAboveTheConsole() {
		try (InterfaceStage stage = new InterfaceStage(2400, 1080, TouchSettings.MAX_HUD_SCALE)) {
			final CLeaderboard leaders = leaderboard(stage, 1);
			quietFrames(stage);
			for (int i = 1; i < 24; i++) {
				leaders.addItem("Name " + i, i, -2 - i);
			}
			quietFrames(stage);
			assertSeen(stage, Collections.singletonList(bounds(stage, "Leaderboard")), "after more rows");
		}
	}

	@Test
	void timersKeepTheirOrderInTheRowsTheyNeed() {
		onEveryScreen((stage, where) -> {
			timers(stage, 7);
			stage.frame();
			Rectangle before = null;
			for (final CTimerDialog dialog : stage.timerDialogs) {
				final Rectangle frame = bounds(dialog.getFrame());
				if (before != null) {
					assertTrue((frame.y < before.y) || ((frame.y == before.y) && (frame.x < before.x)), where);
				}
				before = frame;
			}
		});
	}

	@Test
	void aDialogOfManyButtonsIsOnTheScreen() {
		onEveryScreen((stage, where) -> {
			for (final int buttons : new int[] { 1, 6, 12 }) {
				final CScriptDialog dialog = stage.messages.createScriptDialog(null);
				stage.messages.setScriptDialogTitle(dialog, "A message|nof two lines");
				final List<CScriptDialogButton> made = new ArrayList<>();
				for (int i = 0; i < buttons; i++) {
					made.add(stage.messages.createScriptDialogButton(dialog, "Button " + i, 'A'));
				}
				TestObjects.set(stage.simulation, "gameTurnTick", 1);
				stage.messages.displayScriptDialog(dialog, true);
				// as the interface does while a dialog is open
				stage.viewport.setUnscaled(true);
				stage.root.updateRootBounds();
				dialog.layOut(stage.root, stage.viewport);
				dialog.getScriptDialogFrame().positionBounds(stage.root, stage.viewport);
				final Rectangle box = bounds(dialog.getScriptDialogFrame());
				final String which = where + " with " + buttons + " buttons: " + box;
				assertTrue(box.y >= 0, which);
				assertTrue((box.y + box.height) <= (stage.screen().height + 0.5f), which);
				float above = bounds(dialog.getScriptDialogTextFrame()).y;
				for (final CScriptDialogButton button : made) {
					final Rectangle frame = bounds(button.getButtonFrame());
					assertTrue((frame.y + frame.height) < above, which + ", in the order they were added");
					above = frame.y;
				}
				assertTrue(above > box.y, which);
				stage.messages.destroyDialog(dialog);
				stage.viewport.setUnscaled(false);
				stage.root.updateRootBounds();
			}
		});
	}

	@Test
	void theQuestLogIsOnTheScreen() {
		onEveryScreen((stage, where) -> {
			stage.viewport.setUnscaled(true);
			stage.root.updateRootBounds();
			for (int i = 0; i < 5; i++) {
				stage.simulation.getQuestLog().createQuest().setTitle("Quest " + i);
			}
			stage.questDialog().setVisible(true);
			final Rectangle page = bounds(stage, "QuestDialog");
			final Rectangle screen = stage.screen();
			assertTrue((page.y >= 0) && ((page.y + page.height) <= screen.height) && (page.x >= screen.x)
					&& ((page.x + page.width) <= (screen.x + screen.width)), where + ": " + page);
			assertEquals(Arrays.asList("Quest 0", "Quest 1", "Quest 2"), titles(stage), where);
			((ScrollBarFrame) TestObjects.get(TestObjects.get(stage.questDialog(), "mainList"), "scrollBar"))
					.setValue(stage.root, stage.viewport, 0);
			assertEquals(Arrays.asList("Quest 2", "Quest 3", "Quest 4"), titles(stage), where);
		});
	}

	private static List<String> titles(final InterfaceStage stage) {
		final List<String> titles = new ArrayList<>();
		final Object list = TestObjects.get(stage.questDialog(), "mainList");
		for (final Object item : (List<?>) TestObjects.get(list, "items")) {
			titles.add(((StringFrame) TestObjects.get(item, "title")).getText());
		}
		return titles;
	}

	/** A map's frames are under the dialog on the screen, made before or after it, and only a higher level is over it. */
	@Test
	void theDialogOnTheScreenIsOverTheFramesOfTheMap() {
		try (InterfaceStage stage = new InterfaceStage(1024, 768, 1)) {
			final List<UIFrame> children = stage.root.getChildFrames();
			final CScriptDialog dialog = stage.messages.createScriptDialog(null);
			final UIFrame box = dialog.getScriptDialogFrame();
			final UIFrame early = stage.root.createSimpleFrame("Early", stage.root, 0);
			final AbstractRenderableFrame high = (AbstractRenderableFrame) stage.root.createSimpleFrame("High", stage.root, 0);
			high.setLevel(2);
			stage.root.placeByLevel(high);
			assertTrue(children.indexOf(box) < children.indexOf(early));
			assertEquals(-1, stage.root.getFrontIndex());
			stage.messages.displayScriptDialog(dialog, true);
			final AbstractRenderableFrame late = (AbstractRenderableFrame) stage.root.createSimpleFrame("Late", stage.root, 0);
			assertTrue(children.indexOf(box) > children.indexOf(early));
			assertTrue(children.indexOf(box) > children.indexOf(late));
			assertTrue(children.indexOf(box) < children.indexOf(high));
			assertEquals(-1, stage.root.getFrontIndex(), "something is over it");
			high.setVisible(false);
			assertEquals(children.indexOf(box), stage.root.getFrontIndex());
			late.setLevel(1);
			stage.root.placeByLevel(late);
			assertTrue(children.indexOf(box) < children.indexOf(late));
			final CScriptDialog defeat = stage.messages.createScriptDialog(null);
			stage.messages.displayScriptDialog(defeat, true);
			assertTrue(children.indexOf(defeat.getScriptDialogFrame()) > children.indexOf(box));
			stage.messages.displayScriptDialog(defeat, false);
			assertEquals(-1, stage.root.getFrontIndex());
			stage.messages.destroyDialog(defeat);
		}
	}

	private static AbstractRenderableFrame frame(final InterfaceStage stage, final String name) {
		return (AbstractRenderableFrame) stage.root.createSimpleFrame(name, stage.root, 0);
	}

	private static void assertOrder(final InterfaceStage stage, final UIFrame... fromBelow) {
		final List<UIFrame> children = stage.root.getChildFrames();
		for (int i = 1; i < fromBelow.length; i++) {
			assertTrue(children.indexOf(fromBelow[i - 1]) >= 0, fromBelow[i - 1].getName());
			assertTrue(children.indexOf(fromBelow[i - 1]) < children.indexOf(fromBelow[i]),
					fromBelow[i].getName() + " is over " + fromBelow[i - 1].getName());
		}
	}

	/** Stacks the layers of the interface as the game does, over one frame of the console. */
	private static void stackLayers(final InterfaceStage stage) {
		frame(stage, "Console");
		stage.ui.tooltipFrame = frame(stage, "Tip");
		stage.ui.hovertipFrame = frame(stage, "HoverTip");
		TestObjects.set(stage.ui, "modalFrames", new UIFrame[] { frame(stage, "QuestLog"), frame(stage, "Menu") });
		stage.ui.stackLayers();
	}

	/**
	 * The boards are over the frames a map makes under the interface and over its dialogs, made before or after them,
	 * and under the tool tips and the menus; a frame a map lifts by its level is over all of them.
	 */
	@Test
	void theBoardsAreOverTheFramesAndTheDialogsOfTheMap() {
		try (InterfaceStage stage = new InterfaceStage(1024, 768, 1)) {
			stackLayers(stage);
			final GameUI root = stage.root;
			final UIFrame early = frame(stage, "Early");
			final CScriptDialog dialog = stage.messages.createScriptDialog(null);
			final UIFrame box = dialog.getScriptDialogFrame();
			board(stage, 3);
			leaderboard(stage, 3);
			timers(stage, 1);
			stage.frame();
			final UIFrame late = frame(stage, "Late");
			stage.messages.displayScriptDialog(dialog, true);
			final AbstractRenderableFrame high = frame(stage, "High");
			high.setLevel(1);
			root.placeByLevel(high);
			final UIFrame latest = frame(stage, "Latest");
			for (final String board : new String[] { "Multiboard", "SmashMultiboardCell0", "Leaderboard",
					"SmashLeaderboardLabels", "TimerDialog" }) {
				final UIFrame shown = root.getFrameByName(board, 0);
				assertOrder(stage, early, late, latest, box, shown, stage.ui.tooltipFrame, stage.ui.hovertipFrame,
						root.getFrameByName("QuestLog", 0), root.getFrameByName("Menu", 0), high);
			}
			assertEquals(-1, root.getFrontIndex(), "a lifted frame is over the dialog");
			high.setVisible(false);
			assertEquals(root.getChildFrames().indexOf(box), root.getFrontIndex(), "the boards are drawn after it");
			high.setLevel(0);
			root.placeByLevel(high);
			assertOrder(stage, latest, high, box, root.getFrameByName("Multiboard", 0));
		}
	}

	/** Where they overlap, the button of the multiboard takes the click; the rest of the board lets it through. */
	@Test
	void onlyTheButtonOfTheBoardTakesClicksFromTheFramesUnderIt() {
		try (InterfaceStage stage = new InterfaceStage(1024, 768, 1)) {
			stackLayers(stage);
			board(stage, 3);
			stage.frame();
			final UIFrame window = stage.root.createFrame("ScriptDialogButton", stage.root, 0, 0);
			window.setWidth(stage.viewport.getWorldWidth());
			window.setHeight(stage.viewport.getWorldHeight());
			window.addSetPoint(new SetPoint(FramePoint.BOTTOMLEFT, stage.root, FramePoint.BOTTOMLEFT, 0, 0));
			window.positionBounds(stage.root, stage.viewport);
			final Rectangle button = bounds(stage, "MultiboardMinimizeButton");
			final Rectangle body = bounds(stage, "MultiboardBackdrop");
			final float x = body.x + (body.width / 2);
			final float y = body.y + (body.height / 2);
			assertTrue(bounds(window).contains(x, y) && bounds(window).contains(button.x + 1, button.y + 1));
			assertEquals("MultiboardMinimizeButton", stage.root.touchDown(button.x + (button.width / 2),
					button.y + (button.height / 2), 0).getName());
			assertEquals(window, stage.root.touchDown(x, y, 0));
		}
	}
}
