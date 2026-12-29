package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static com.etheller.warsmash.viewer5.handlers.w3x.ui.HudPartsTest.none;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.input.touch.OnscreenKeyboard;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.launcher.CustomKeys;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameDefinition;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.FocusableFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;

/** The game ends on its score screen at any moment, and from there the player always gets on. */
class EndedGameTest {
	private static final int[][] SHAPES = { { 2208, 1840 }, { 2400, 1080 } };

	@TempDir
	Path saves;

	/** What the interface is in the middle of when the game ends. */
	private static Map<String, Consumer<GameFingers>> moments() {
		final Map<String, Consumer<GameFingers>> all = new LinkedHashMap<>();
		all.put("nothing", fingers -> {
		});
		all.put("a target being chosen", GameFingers::aimCommand);
		all.put("the menu", fingers -> fingers.windows.openMenu());
		all.put("the saving page", fingers -> {
			fingers.windows.openMenu();
			fingers.windows.press("SaveGameButton");
		});
		all.put("the chat line", fingers -> fingers.windows.openChatLine());
		all.put("the chat window", fingers -> fingers.windows.chatWindow());
		all.put("the quest log", fingers -> fingers.windows.questLog());
		all.put("a dialog", fingers -> fingers.windows.scriptDialog());
		all.put("a scene", fingers -> fingers.ui.cinematics.enableUserControl(false));
		all.put("a carried item", fingers -> fingers.ui.draggingItem = TestObjects.allocate(CItem.class));
		all.put("the layout editor", fingers -> fingers.ui.openTouchLayoutEditor());
		all.put("a fade", fingers -> fingers.ui.cinematics.showInterface(false, 1));
		all.put("a finger down", fingers -> fingers.down(0, fingers.point(fingers.windows.hud.screen(), 0.45f, 0.6f)));
		return all;
	}

	private GameFingers fingers(final int[] screen, final HudStage.Data data, final int[] left) throws IOException {
		return fingers(screen, data, left, 4);
	}

	private GameFingers fingers(final int[] screen, final HudStage.Data data, final int[] left, final int players)
			throws IOException {
		final HudStage hud = new HudStage(screen[0], screen[1], 100, data, false, 3, WindowFrames.all(0.4f));
		final GameFingers fingers = new GameFingers(new GameWindows(hud, players, this.saves), TouchLayout.SMART);
		fingers.windows.menu();
		for (final String part : new String[] { "consoleUI", "resourceBar", "timeIndicator", "minimapButtonBar",
				"smashSimpleInfoPanel", "smashCommandButtons", "upperButtonBar", "cursorFrame" }) {
			if (TestObjects.get(fingers.ui, part) == null) {
				TestObjects.set(fingers.ui, part, part.endsWith("Indicator") || part.startsWith("cursor")
						? TestObjects.allocate(SpriteFrame.class) : new SimpleFrame(part, null));
			}
			final Object frame = TestObjects.get(fingers.ui, part);
			if ((frame instanceof AbstractUIFrame) && (((AbstractUIFrame) frame).getChildFrames() == null)) {
				TestObjects.set(frame, "childFrames", new ArrayList<>());
			}
		}
		fingers.windows.hud.portrait();
		TestObjects.set(fingers.ui, "cineFilter", new CineFilter());
		final AbilityDataUI abilities = TestObjects.allocate(AbilityDataUI.class);
		TestObjects.set(abilities, "customKeys", TestObjects.allocate(CustomKeys.class));
		TestObjects.set(fingers.windows.hud.stage.viewer, "abilityDataUI", abilities);
		TestObjects.set(fingers.windows.hud.stage.viewer, "pendingSaves", new ArrayDeque<>());
		TestObjects.set(fingers.ui, "commandCardGridHotkeys", new int[MeleeUI.COMMAND_CARD_HEIGHT][MeleeUI.COMMAND_CARD_WIDTH]);
		fingers.windows.closedScoreScreen(() -> left[0]++);
		return fingers;
	}

	@Test
	void theScoreScreenLetsThePlayerGoOn() throws IOException {
		final Set<String> faults = new TreeSet<>();
		for (final Map.Entry<String, Consumer<GameFingers>> moment : moments().entrySet()) {
			for (final HudStage.Data data : HudStage.Data.values()) {
				for (final int[] screen : SHAPES) {
					final int[] left = new int[1];
					final String at = " after " + moment.getKey() + " at " + screen[0] + "x" + screen[1] + ", " + data;
					try (GameFingers fingers = fingers(screen, data, left)) {
						moment.getValue().accept(fingers);
						fingers.ui.endGame(true);
						fingers.windows.hud.measure();
						faults.addAll(shownBeside(fingers, at));
						for (final int key : new int[] { Input.Keys.BACK, Input.Keys.F10, Input.Keys.F12, Input.Keys.ENTER,
								Input.Keys.ESCAPE, Input.Keys.F9, Input.Keys.A }) {
							fingers.ui.keyDown(key);
							fingers.ui.keyUp(key);
							faults.addAll(shownBeside(fingers, ", key " + Input.Keys.toString(key) + at));
						}
						fingers.up(0, fingers.point(fingers.windows.hud.screen(), 0.45f, 0.6f));
						final GameWindows.Control ok = control(fingers.windows.scoreControls(), "ScoreScreenOkButton");
						final float[] middle = fingers.middle(ok.at);
						fingers.down(0, middle);
						fingers.up(0, middle);
						fingers.pass(600);
						// Back, Escape and the click itself
						if (left[0] != 3) {
							faults.add("OK answers " + left[0] + " times" + at);
						}
					}
				}
			}
		}
		none(faults);
	}

	/** The step in which a script ends the game goes on to its end, and so do the frames after it. */
	@Test
	void nothingComesUpOverTheScoreScreen() throws IOException {
		final int[] left = new int[1];
		try (GameFingers fingers = fingers(SHAPES[0], HudStage.Data.values()[0], left)) {
			final MeleeUI ui = fingers.ui;
			final CScriptDialog dialog = fingers.windows.scriptDialog();
			ui.displayScriptDialog(dialog, false);
			ui.cinematics.showInterface(false, 1);
			ui.endGame(true);
			ui.displayScriptDialog(dialog, true);
			fingers.windows.hud.stage.messages.createTimerDialog(null).setVisible(true, Runnable::run);
			ui.cinematics.enableUserUI(true);
			ui.cinematics.updateInterfaceFade(2);
			ui.cinematics.showInterface(true, 0);
			ui.scoreScreen.stayAlone(ui.cursorFrame);
			assertEquals(new TreeSet<>(), shownBeside(fingers, ""));
			assertFalse(ui.infoPanel.isPortraitShown());

			ui.cineFilter.setStartColor(0, 0, 0, 255);
			ui.cineFilter.display(true);
			assertFalse(ui.isCineFilterShown());
		}
	}

	/** Presses OK where the player sees it. */
	private static void pressOk(final GameFingers fingers) {
		final GameWindows.Control ok = control(fingers.windows.scoreControls(), "ScoreScreenOkButton");
		final float[] middle = fingers.middle(ok.at);
		fingers.down(0, middle);
		fingers.up(0, middle);
		fingers.pass(600);
	}

	/** Maps hide, fade and scale the frame of the whole interface, which the score screen is made under. */
	@Test
	void theScoreScreenStandsWhateverAScriptDidToTheInterface() throws IOException {
		final Map<String, Consumer<GameUI>> done = new LinkedHashMap<>();
		done.put("hidden", root -> root.setScriptHidden(true));
		done.put("faded", root -> root.setRenderAlpha(0));
		done.put("scaled", root -> root.setRenderScale(0.01f));
		done.put("its frames hidden", root -> {
			for (final UIFrame child : new ArrayList<>(root.getChildFrames())) {
				child.setVisible(false);
			}
		});
		for (final Map.Entry<String, Consumer<GameUI>> way : done.entrySet()) {
			for (final boolean after : new boolean[] { false, true }) {
				final int[] left = new int[1];
				final String at = way.getKey() + (after ? " after" : " before") + " the end";
				try (GameFingers fingers = fingers(SHAPES[1], HudStage.Data.values()[0], left)) {
					final MeleeUI ui = fingers.ui;
					final GameUI root = fingers.windows.hud.stage.root;
					if (!after) {
						way.getValue().accept(root);
					}
					ui.endGame(true);
					if (after) {
						// the step in which the script ends the game goes on
						way.getValue().accept(root);
					}
					assertTrue(ui.scoreScreen.isVisible(), at);
					ui.scoreScreen.stayAlone(ui.cursorFrame);
					fingers.windows.hud.measure();
					assertTrue(root.getFrameByName("ScoreScreenOkButton", 0).isVisibleOnScreen(), at);
					assertEquals(1f, root.getRenderAlpha(), at);
					assertEquals(1f, root.getRenderScale(), at);
					pressOk(fingers);
					assertEquals(1, left[0], at);
				}
			}
		}
	}

	private static void withoutPart(final FrameDefinition screen, final String part) {
		screen.getInnerFrames().removeIf(frame -> part.equals(frame.getName()));
		for (final FrameDefinition frame : screen.getInnerFrames()) {
			withoutPart(frame, part);
		}
	}

	private static void partsOf(final FrameDefinition screen, final Set<String> parts) {
		for (final FrameDefinition frame : screen.getInnerFrames()) {
			parts.add(frame.getName());
			partsOf(frame, parts);
		}
	}

	private static FrameDefinition scoreScreenOf(final GameFingers fingers) {
		return fingers.windows.hud.stage.root.getTemplates().getFrame("ScoreScreenFrame");
	}

	/** The frame files of the game's versions differ, and so may those of a data set someone put together. */
	@Test
	void aScoreScreenTheDataHasNotAllOfNeverHoldsThePlayer() throws IOException {
		final Set<String> parts = new TreeSet<>();
		try (GameFingers fingers = fingers(SHAPES[1], HudStage.Data.values()[0], new int[1])) {
			partsOf(scoreScreenOf(fingers), parts);
		}
		assertTrue(parts.contains("ScoreScreenOkButton") && parts.contains("ScoreScreen5ColumnButton4"), parts.toString());
		parts.add("ScoreScreenFrame");
		final Set<String> shownWithout = new TreeSet<>();
		for (final String part : parts) {
			final int[] left = new int[1];
			try (GameFingers fingers = fingers(SHAPES[1], HudStage.Data.values()[0], left)) {
				TestObjects.set(fingers.ui, "exitGameRunnable", (Runnable) () -> left[0]++);
				fingers.windows.closedScoreScreen(fingers.ui::quitMission);
				if ("ScoreScreenFrame".equals(part)) {
					fingers.windows.hud.stage.root.getTemplates().put(part, null);
				}
				else {
					withoutPart(scoreScreenOf(fingers), part);
				}
				fingers.ui.endGame(true);
				if (left[0] == 0) {
					shownWithout.add(part);
					fingers.windows.hud.measure();
					pressOk(fingers);
				}
				assertEquals(1, left[0], "without " + part);
			}
		}
		assertTrue(shownWithout.contains("ScoreScreenScrollBar") && shownWithout.contains("ScoreScreenSaveReplayButton"),
				shownWithout.toString());
	}

	/** A game nobody is listed of, as when a script takes every player off the screen, and one of every slot. */
	@Test
	void theScoreScreenOfNoPlayersAndOfAllLetsThePlayerGoOn() throws IOException {
		for (final int players : new int[] { 0, 1, 2, 24 }) {
			for (final boolean back : new boolean[] { false, true }) {
				final int[] left = new int[1];
				try (GameFingers fingers = fingers(SHAPES[1], HudStage.Data.values()[0], left, Math.max(1, players))) {
					if (players == 0) {
						fingers.windows.hud.stage.simulation.getPlayer(0).setSlotState(CPlayerSlotState.EMPTY);
					}
					fingers.ui.endGame(true);
					fingers.windows.hud.measure();
					if (back) {
						fingers.ui.keyDown(Input.Keys.BACK);
					}
					else {
						pressOk(fingers);
					}
					assertEquals(1, left[0], players + " players, back " + back);
				}
			}
		}
	}

	/** Two triggers of a map can end its game in the same step. */
	@Test
	void theGameIsLeftOnce() throws IOException {
		final int[] left = new int[1];
		try (GameFingers fingers = fingers(SHAPES[0], HudStage.Data.values()[0], left)) {
			final int[] music = new int[1];
			TestObjects.set(fingers.ui, "musicPlayer", Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { MusicPlayer.class }, (proxy, method, arguments) -> {
						music[0] += method.getName().equals("stopMusic") ? 1 : 0;
						return null;
					}));
			TestObjects.set(fingers.ui, "exitGameRunnable", (Runnable) () -> left[0]++);
			fingers.ui.endGame(true);
			fingers.ui.endGame(true);
			assertEquals(1, music[0]);
			assertEquals(0, left[0]);
			fingers.ui.endGame(false);
			fingers.ui.endGame(false);
			fingers.ui.quitMission();
			fingers.ui.endGame(true);
			assertEquals(1, left[0]);
		}
	}

	/** The next screen, the menu or the next mission, has no use for the keyboard of a line written in this game. */
	@Test
	void theKeyboardGoesWithTheGame() throws IOException {
		final Map<String, Consumer<GameFingers>> lines = new LinkedHashMap<>();
		lines.put("the name of a save", moments().get("the saving page").andThen(fingers -> {
			final FocusableFrame box = TestObjects.allocate(EditBoxFrame.class);
			fingers.ui.menuFocusFromTouch = true;
			fingers.ui.menus.setMenuFocus(box);
		}));
		lines.put("a script's box", fingers -> fingers.ui.takeScriptFocus(TestObjects.allocate(EditBoxFrame.class)));
		for (final Map.Entry<String, Consumer<GameFingers>> line : lines.entrySet()) {
			try (GameFingers fingers = fingers(SHAPES[0], HudStage.Data.values()[0], new int[1])) {
				TestObjects.set(fingers.ui, "exitGameRunnable", (Runnable) () -> {
				});
				line.getValue().accept(fingers);
				assertTrue(OnscreenKeyboard.isTextFieldFocused(), line.getKey());
				fingers.ui.endGame(false);
				assertFalse(OnscreenKeyboard.isTextFieldFocused(), line.getKey());
			}
			finally {
				OnscreenKeyboard.setTextFieldFocused(false);
			}
		}
	}

	/** A dialog without a button stops a single player game, and nothing on it ends that. */
	@Test
	void theMenuAnswersUnderADialogWithoutButtons() throws IOException {
		for (final int key : new int[] { Input.Keys.F10, Input.Keys.BACK }) {
			try (GameFingers fingers = fingers(SHAPES[0], HudStage.Data.values()[0], new int[1])) {
				final MeleeUI ui = fingers.ui;
				final CScriptDialog dialog = fingers.windows.scriptDialog();
				ui.menus.updateAlliesButton();
				ui.keyDown(key);
				assertFalse(ui.smashEscMenu.isVisible());

				ui.displayScriptDialog(dialog, false);
				ui.displayScriptDialog(ui.messages.createScriptDialog(null), true);
				ui.menus.updateAlliesButton();
				ui.keyDown(key);
				assertTrue(ui.smashEscMenu.isVisible());
			}
		}
	}

	/** What a player of a seeded game did, counted apart from the engine, a value for each column of the four tabs. */
	private static final class Tally {
		private int unitCost;
		private int trained;
		private int killed;
		private int built;
		private int razed;
		private int food;
		private int heroesKilled;
		private int experience;
		private int gold;
		private int lumber;
		private int upkeep;
		private int given;
		private int received;

		private int[] shown() {
			final int resources = (this.gold - this.upkeep) + this.lumber;
			return new int[] { this.unitCost, this.experience * 10, resources,
					this.unitCost + (this.experience * 10) + resources, this.trained, this.killed, this.built,
					this.razed, this.food, -1, this.heroesKilled, 0, 0, this.experience, this.gold, this.lumber,
					this.given, 0, this.upkeep };
		}
	}

	private static Map<String, Tally> play(final CSimulation game, final int players, final long seed) {
		final Random random = new Random(seed);
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "upkeepUsage", new int[] { 50, 80, 10000 });
		TestObjects.set(constants, "upkeepGoldTax", new float[] { 0, 0.3f, 0.6f });
		TestObjects.set(constants, "upkeepLumberTax", new float[] { 0, 0, 0 });
		TestObjects.set(game, "gameplayConstants", constants);
		final Tally[] all = new Tally[players];
		for (int i = 0; i < players; i++) {
			all[i] = new Tally();
		}
		for (int i = 0; i < (players * 200); i++) {
			final int who = random.nextInt(players);
			final CPlayer player = game.getPlayer(who);
			final Tally tally = all[who];
			final int kind = random.nextInt(6);
			final CUnitType type = TestObjects.allocate(CUnitType.class);
			final int gold = random.nextInt(400);
			final int lumber = random.nextInt(200);
			final boolean building = random.nextInt(4) == 0;
			final boolean hero = !building && (random.nextInt(8) == 0);
			TestObjects.set(type, "goldCost", gold);
			TestObjects.set(type, "lumberCost", lumber);
			TestObjects.set(type, "building", building);
			TestObjects.set(type, "hero", hero);
			switch (kind) {
			case 0:
				player.scoreUnitGained(type);
				tally.unitCost += gold + lumber;
				tally.trained += building ? 0 : 1;
				tally.built += building ? 1 : 0;
				break;
			case 1:
				player.scoreKill(type);
				tally.unitCost += gold + lumber;
				tally.killed += building ? 0 : 1;
				tally.razed += building ? 1 : 0;
				tally.heroesKilled += hero ? 1 : 0;
				break;
			case 2:
				final int food = random.nextInt(100);
				player.setFoodUsed(food);
				tally.food = Math.max(tally.food, food);
				break;
			case 3:
				player.addHarvestedGold(game, gold);
				player.addHarvestedLumber(game, lumber);
				tally.gold += gold;
				tally.upkeep += gold - Math.round(
						gold * (player.getFoodUsed() <= 50 ? 1 : player.getFoodUsed() <= 80 ? 1 - 0.3f : 1 - 0.6f));
				tally.lumber += lumber;
				break;
			case 4:
				final int other = (who + 1 + random.nextInt(players - 1)) % players;
				final int sentGold = Math.min(gold, player.getGold());
				final int sentLumber = Math.min(lumber, player.getLumber());
				new CPlayerUnitOrderExecutor(game, who).transferResources(other, gold, lumber);
				tally.given += sentGold + sentLumber;
				all[other].received += sentGold + sentLumber;
				break;
			default:
				player.addExperienceGained(gold);
				tally.experience += gold;
				break;
			}
		}
		final Map<String, Tally> named = new HashMap<>();
		for (int i = 0; i < players; i++) {
			named.put(game.getPlayer(i).getName(), all[i]);
		}
		// some left early and one was never there
		game.getPlayer(1).setSlotState(CPlayerSlotState.LEFT);
		game.getPlayer(2).setSlotState(CPlayerSlotState.EMPTY);
		named.remove(game.getPlayer(2).getName());
		return named;
	}

	@Test
	void everyPlayerIsOnTheScoreScreenWithWhatHappened() throws IOException {
		for (final int players : new int[] { 12, 24 }) {
			for (final boolean mouse : new boolean[] { false, true }) {
				try (GameFingers fingers = fingers(SHAPES[1], HudStage.Data.values()[0], new int[1], players)) {
					final Map<String, Tally> played = play(fingers.windows.hud.stage.simulation, players, 7);
					fingers.ui.endGame(true);
					fingers.windows.hud.measure();
					final GameUI root = fingers.windows.hud.stage.root;
					int column = 0;
					for (int tab = 0; tab < 4; tab++) {
						final int columns = tab == 0 ? 4 : 5;
						((GlueButtonFrame) root.getFrameByName("ScoreScreenTabButton" + tab, 0)).onClick(0);
						final Set<String> seen = new TreeSet<>();
						for (final float[] stop : new float[][] { { 0.01f, 0.5f }, { 0.5f, 0.99f }, { 0.99f, 0.01f } }) {
							for (final Object row : (List<?>) TestObjects.get(fingers.ui.scoreScreen, "rows")) {
								final StringFrame name = (StringFrame) TestObjects.get(row, "name");
								final Tally tally = played.get(name.getText());
								seen.add(name.getText());
								for (int i = 0; i < columns; i++) {
									final String text = ((StringFrame[]) TestObjects.get(row, "values"))[i].getText();
									final int expected = tally.shown()[column + i];
									if (expected >= 0) {
										assertEquals((tab == 3) && (i == 2) ? tally.given + "/" + tally.received
												: Integer.toString(expected), text, name.getText() + ", " + tab + "." + i);
									}
								}
							}
							if (players > 12) {
								scroll(fingers, mouse, stop[0], stop[1]);
							}
						}
						assertEquals(played.keySet().size(), seen.size(), players + " players, mouse " + mouse + ": " + seen);
						column += columns;
					}
				}
			}
		}
	}

	/** From one height of the scroll bar to another, counted from the top. */
	private static void scroll(final GameFingers fingers, final boolean mouse, final float from, final float to) {
		final ScrollBarFrame bar = (ScrollBarFrame) fingers.windows.hud.stage.root
				.getFrameByName("ScoreScreenScrollBar", 0);
		final Rectangle at = fingers.windows.hud.toDesign(bar.getRenderBounds());
		final float[][] points = new float[7][];
		for (int i = 0; i < points.length; i++) {
			final float share = from + (((to - from) * i) / (points.length - 1));
			points[i] = fingers.middle(new Rectangle(at.x, at.y + (at.height * (1 - share)), at.width, 0));
		}
		if (mouse) {
			fingers.mouse(points[0], 0);
			for (final float[] point : points) {
				fingers.mouse(point, 1);
			}
			fingers.mouse(points[6], 0);
		}
		else {
			fingers.down(0, points[0]);
			for (final float[] point : points) {
				fingers.move(0, point);
			}
			fingers.up(0, points[6]);
		}
		fingers.pass(300);
	}

	private static GameWindows.Control control(final List<GameWindows.Control> controls, final String name) {
		for (final GameWindows.Control control : controls) {
			if (name.equals(control.name)) {
				return control;
			}
		}
		throw new AssertionError(name);
	}

	private static Set<String> shownBeside(final GameFingers fingers, final String at) {
		final Set<String> shown = new TreeSet<>();
		for (final UIFrame frame : fingers.windows.hud.stage.root.getChildFrames()) {
			if (frame.isVisible() && !"ScoreScreenFrame".equals(frame.getName())
					&& (frame != fingers.ui.cursorFrame)) {
				shown.add(frame.getName() + " is shown" + at);
			}
		}
		return shown;
	}
}
