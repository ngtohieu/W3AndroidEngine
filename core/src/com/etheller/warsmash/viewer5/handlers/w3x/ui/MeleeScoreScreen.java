package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerGameResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * The score screen the original game shows when a game ends with EndGame(true): the Overview, Units, Heroes and
 * Resources tabs with one row per player, the elapsed time and OK.
 */
public class MeleeScoreScreen {
	private static final String[][] COLUMN_KEYS = {
			{ "OVERVIEW_COLUMN0", "OVERVIEW_COLUMN1", "OVERVIEW_COLUMN2", "OVERVIEW_COLUMN3" },
			{ "UNIT_COLUMN0", "UNIT_COLUMN1", "UNIT_COLUMN2", "UNIT_COLUMN3", "UNIT_COLUMN4" },
			{ "HEROES_COLUMN0", "HEROES_COLUMN1", "HEROES_COLUMN2", "HEROES_COLUMN3", "HEROES_COLUMN4" },
			{ "RESOURCES_COLUMN0", "RESOURCES_COLUMN1", "RESOURCES_COLUMN2", "RESOURCES_COLUMN3",
					"RESOURCES_COLUMN4" } };
	private static final String BAR_PATH = "UI\\Glues\\ScoreScreen\\ScoreScreen-%1$sBar\\ScoreScreen-%1$sBar.mdl";
	// The bar models' frames are their bounds (0.0373, 0.0328 and 0.0375 high); the 0.032 high bar sits at the
	// bottom of the top and center ones and at the top of the bottom one.
	private static final float[] BAR_FRAME_HEIGHT = { 0.0373f, 0.0328f, 0.0375f };
	private static final float[] BAR_CENTER = { 0.0213f, 0.0168f, 0.016f };
	private static final float FIRST_ROW_TOP = 0.11f;
	private static final float HEADER_CENTER = 0.09125f;
	// Measured on the original screen (1.29): the name banner, the race icon with the team number, the name.
	private static final float BANNER_WIDTH = 0.199f;
	private static final float BANNER_HEIGHT = 0.0497f;
	private static final float ICON_SIZE = 0.028f;
	private static final float TEAM_LEFT = 0.0225f;
	private static final float NAME_LEFT = 0.0307f;
	// The banner ends in a point; the name stops this short of its end.
	private static final float NAME_TAIL = 0.012f;
	private static final Color GOLD = new Color(1.0f, 0.86f, 0.28f, 1.0f);
	private static final int VISIBLE_ROWS = 12;
	private static final float TEAM_COLOR_ICON_INSET = 0.004f;
	private static final float VALUE_SHADOW_OFFSET = 0.001f;
	// Measured on the drawn banner: the stripe is as tall as the silver frame of the name banner, 0.0034 above the
	// bottom of the 0.016 below the row's center (0.0008 below the top for the last row, whose bar hangs below).
	private static final float TINT_HEIGHT = 0.0283f;
	private static final float TINT_RISE = 0.0034f;
	private static final float TINT_DROP = 0.0008f;
	// Where the bright part of a row's tint ends: the name banner, then the darker field of the values.
	private static final float TINT_BANNER_RATIO = 0.215f;
	private static final int TINT_WIDTH = 256;
	private static final int TINT_HEIGHT_PIXELS = 16;
	// The column each tab is sorted by, shown checked: Total Score, Largest Army, Heroes Used, Gold Mined.
	private static final int[] SORT_COLUMN = { 3, 4, 0, 0 };
	private static final int HEROES_TAB = 2;
	// Measured on the original Heroes tab (1.29): the portrait fills the left 34 of its 64 texels, the level is just
	// right of it; a hero with its level is 0.0233 wide.
	private static final float HERO_TEXTURE_SIZE = 0.0313f;
	private static final float HERO_TEXTURE_LEFT = -0.0007f;
	private static final float HERO_ICON_RISE = 0.002f;
	private static final float HERO_LEVEL_LEFT = 0.0193f;
	private static final float HERO_ENTRY_WIDTH = 0.0233f;
	private static final float HERO_GAP = 0.004f;

	/**
	 * What the screen is laid out from, by the kinds the data's frame files give them. The scroll bar and the replay
	 * buttons are not in every version's files, and the screen does without them.
	 */
	private static final Map<String, Class<?>> PARTS = parts();

	private final GameUI rootFrame;
	private final Viewport uiViewport;
	private final CSimulation simulation;
	private final com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData objectData;
	private final Runnable onOk;
	private GlueTextButtonFrame okButton;
	private BooleanSupplier replaySaver;
	private final int localPlayerIndex;
	private java.util.function.IntPredicate keyboardAndMouse = slot -> false;
	private com.badlogic.gdx.graphics.Texture keyboardAndMouseMark;
	private AbstractUIFrame frame;
	private final List<ScoreEntry> players = new ArrayList<>();
	private String elapsed;
	private final List<Row> rows = new ArrayList<>();
	private int firstShownPlayer;
	private final Map<String, StringFrame> headers = new HashMap<>();
	private final Map<Integer, com.badlogic.gdx.graphics.Texture> rowTints = new HashMap<>();
	private int tab;
	private java.util.function.Consumer<Runnable> simulationHold = Runnable::run;
	// The column each tab's rows are ordered by, highest first; a header click changes it.
	private final int[] sortColumn = SORT_COLUMN.clone();

	public MeleeScoreScreen(final GameUI rootFrame, final Viewport uiViewport, final CSimulation simulation,
			final com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData objectData,
			final int localPlayerIndex, final Runnable onOk) {
		this.localPlayerIndex = localPlayerIndex;
		this.rootFrame = rootFrame;
		this.uiViewport = uiViewport;
		this.simulation = simulation;
		this.objectData = objectData;
		this.onOk = onOk;
	}

	/** In a LAN game the players who play with a keyboard and mouse get its mark after their name. */
	public void setKeyboardAndMouse(final java.util.function.IntPredicate keyboardAndMouse) {
		this.keyboardAndMouse = keyboardAndMouse;
	}

	/** A small keyboard and a mouse, white on clear, as the lobby draws them. */
	private com.badlogic.gdx.graphics.Texture keyboardAndMouseMark() {
		if (this.keyboardAndMouseMark == null) {
			final com.badlogic.gdx.graphics.Pixmap pixmap = new com.badlogic.gdx.graphics.Pixmap(48, 32,
					com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888);
			pixmap.setColor(0.91f, 0.85f, 0.66f, 1);
			pixmap.drawRectangle(0, 8, 31, 18);
			pixmap.drawRectangle(1, 9, 29, 16);
			for (int i = 0; i < 4; i++) {
				pixmap.fillRectangle(4 + (i * 6), 12, 3, 3);
				pixmap.fillRectangle(4 + (i * 6), 17, 3, 3);
			}
			pixmap.fillRectangle(8, 21, 15, 3);
			pixmap.drawRectangle(35, 6, 12, 21);
			pixmap.drawRectangle(36, 7, 10, 19);
			pixmap.fillRectangle(40, 7, 2, 8);
			this.keyboardAndMouseMark = SessionResources.track(new com.badlogic.gdx.graphics.Texture(pixmap));
			pixmap.dispose();
		}
		return this.keyboardAndMouseMark;
	}

	/**
	 * The row's stripe in its player's color. The stripe models of the interface scene are drawn behind the 2D layer
	 * and do not show through it, so the stripe is a frame under the row's banner and text.
	 */
	private com.badlogic.gdx.graphics.Texture rowTint(final int colorIndex) {
		final int index = Math.floorMod(colorIndex, com.etheller.warsmash.launcher.CustomGame.PLAYER_COLORS.length);
		com.badlogic.gdx.graphics.Texture texture = this.rowTints.get(index);
		if (texture == null) {
			final int argb = com.etheller.warsmash.launcher.CustomGame.PLAYER_COLORS[index];
			final float r = ((argb >> 16) & 0xFF) / 255f;
			final float g = ((argb >> 8) & 0xFF) / 255f;
			final float b = (argb & 0xFF) / 255f;
			final com.badlogic.gdx.graphics.Pixmap pixmap = new com.badlogic.gdx.graphics.Pixmap(TINT_WIDTH,
					TINT_HEIGHT_PIXELS, com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888);
			final int bannerEnd = Math.round(TINT_WIDTH * TINT_BANNER_RATIO);
			for (int x = 0; x < TINT_WIDTH; x++) {
				// A short ramp from the bright banner part to the darker value field.
				final float t = Math.max(0f, Math.min(1f, (x - bannerEnd) / 8f));
				final float shade = 0.95f + ((0.42f - 0.95f) * t);
				final float alpha = 0.95f + ((0.80f - 0.95f) * t);
				for (int y = 0; y < TINT_HEIGHT_PIXELS; y++) {
					// The thin dark edge along the top and bottom of the stripe.
					final float edge = ((y == 0) || (y == (TINT_HEIGHT_PIXELS - 1))) ? 0.45f : 1f;
					pixmap.setColor(r * shade * edge, g * shade * edge, b * shade * edge, alpha);
					pixmap.drawPixel(x, y);
				}
			}
			texture = SessionResources.track(new com.badlogic.gdx.graphics.Texture(pixmap));
			texture.setFilter(com.badlogic.gdx.graphics.Texture.TextureFilter.Linear,
					com.badlogic.gdx.graphics.Texture.TextureFilter.Linear);
			pixmap.dispose();
			this.rowTints.put(index, texture);
		}
		return texture;
	}

	private static Map<String, Class<?>> parts() {
		final Map<String, Class<?>> parts = new LinkedHashMap<>();
		parts.put("ScoreScreenOkButton", GlueTextButtonFrame.class);
		for (final String model : new String[] { "RaceArt", "Background", "PageTab", "BarTop" }) {
			parts.put("ScoreScreen" + model, SpriteFrame.class);
		}
		parts.put("ScoreScreenElapsedTimeValue", StringFrame.class);
		parts.put("ScoreScreenTabTextSelected", StringFrame.class);
		parts.put("ScoreScreenTeamsButton", UIFrame.class);
		parts.put("ScoreScreenTeamColorButton", GlueButtonFrame.class);
		for (int i = 0; i < COLUMN_KEYS.length; i++) {
			parts.put("ScoreScreenTabText" + i, StringFrame.class);
			parts.put("ScoreScreenTabButton" + i, GlueButtonFrame.class);
		}
		for (int columns = 4; columns <= 5; columns++) {
			parts.put("ScoreScreen" + columns + "ColumnFrame", UIFrame.class);
			for (int i = 0; i < columns; i++) {
				parts.put("ScoreScreen" + columns + "ColumnButton" + i, CheckBoxFrame.class);
			}
		}
		return Collections.unmodifiableMap(parts);
	}

	/** Once shown the screen stays until OK, whatever the scripts still hide or show in the step that ends the game. */
	public boolean isVisible() {
		return this.frame != null;
	}

	/** Save Replay is shown after a game that was recorded; the saver keeps its replay and says whether it could. */
	public void setReplaySaver(final BooleanSupplier replaySaver) {
		this.replaySaver = replaySaver;
	}

	/**
	 * The score screen copies everything it shows out of the simulation's players and units once, when it is shown;
	 * with the simulation on its own thread this happens between two steps. Set by the interface.
	 */
	public void setSimulationHold(final java.util.function.Consumer<Runnable> simulationHold) {
		this.simulationHold = simulationHold;
	}

	/** The key that goes back does what a click on the button does. */
	void pressOk() {
		if (this.okButton.isEnabled()) {
			this.okButton.onClick(Input.Buttons.LEFT);
		}
	}

	/** A game whose data has no such screen, or one of other parts, is left at once instead, as OK does it. */
	public void show() {
		this.simulationHold.accept(this::showHeld);
		if (this.frame == null) {
			this.onOk.run();
		}
	}

	/** The screen as the data's frame files make it; null when a part it is laid out from is not in them. */
	private AbstractUIFrame createParts() {
		final UIFrame screen = this.rootFrame.createFrame("ScoreScreenFrame", this.rootFrame, 0, 0);
		if (!(screen instanceof AbstractUIFrame)) {
			Log.error("The game is left without its score screen: the data has no frame for it");
			return null;
		}
		for (final Map.Entry<String, Class<?>> part : PARTS.entrySet()) {
			if (!part.getValue().isInstance(this.rootFrame.getFrameByName(part.getKey(), 0))) {
				Log.error("The game is left without its score screen: the data's one has no " + part.getKey());
				this.rootFrame.remove(screen);
				return null;
			}
		}
		return (AbstractUIFrame) screen;
	}

	/** The screen is no part of the interface a script can hide, fade or scale as a whole. */
	private void showWhole() {
		if (this.rootFrame.isScriptHidden()) {
			this.rootFrame.setScriptHidden(false);
		}
		if (this.rootFrame.getRenderAlpha() != 1f) {
			this.rootFrame.setRenderAlpha(1f);
		}
		if (this.rootFrame.getRenderScale() != 1f) {
			this.rootFrame.setRenderScale(1f);
		}
		if (!this.frame.isVisible()) {
			this.frame.setScriptHidden(false);
			this.frame.setVisible(true);
		}
	}

	/** The step that ends the game goes on to its end, and what its scripts still show stays behind the screen. */
	void stayAlone(final UIFrame cursor) {
		showWhole();
		final List<UIFrame> children = this.rootFrame.getChildFrames();
		for (int i = 0; i < children.size(); i++) {
			final UIFrame child = children.get(i);
			if ((child != this.frame) && (child != cursor) && child.isVisible()) {
				child.setVisible(false);
			}
		}
	}

	private void showHeld() {
		if (this.frame != null) {
			return;
		}
		final GameUI root = this.rootFrame;
		if (this.uiViewport instanceof HudViewport) {
			((HudViewport) this.uiViewport).setUnscaled(true);
		}
		for (final UIFrame child : new ArrayList<>(root.getChildFrames())) {
			child.setVisible(false);
		}
		this.frame = createParts();
		if (this.frame == null) {
			return;
		}
		showWhole();
		this.frame.setSetAllPoints(true);
		final List<ScoreEntry> players = this.players;
		final String raceArt = takeSnapshot(players);
		final SpriteFrame raceArtFrame = (SpriteFrame) root.getFrameByName("ScoreScreenRaceArt", 0);
		if (raceArt != null) {
			root.setSpriteFrameModel(raceArtFrame, raceArt);
			raceArtFrame.setSequence(0);
		}
		// The 2D interface is one layer of the UI scene; these models go behind it, as the frame order has them in
		// the original, with the bars over the race art.
		raceArtFrame.setZDepth(-1.0f);
		((SpriteFrame) root.getFrameByName("ScoreScreenBackground", 0)).setZDepth(-1.0f);
		((SpriteFrame) root.getFrameByName("ScoreScreenPageTab", 0)).setZDepth(-1.0f);

		// The rows beyond the twelfth are reached with the scroll bar: the shown rows take the next players.
		final int shownRows = Math.min(players.size(), VISIBLE_ROWS);
		float rowTop = FIRST_ROW_TOP;
		UIFrame previousBar = null;
		for (int i = 0; i < shownRows; i++) {
			final int kind = i == 0 ? 0 : (i == (shownRows - 1) ? 2 : 1);
			final Row row = new Row(i, kind, rowTop, previousBar);
			this.rows.add(row);
			previousBar = row.bar;
			rowTop += BAR_FRAME_HEIGHT[kind];
		}

		for (int i = 0; i < COLUMN_KEYS.length; i++) {
			final int tabIndex = i;
			FrameTextFit.line(root, (StringFrame) root.getFrameByName("ScoreScreenTabText" + i, 0), tabTitle(i),
					tabWidth(i));
			((GlueButtonFrame) root.getFrameByName("ScoreScreenTabButton" + i, 0))
					.setOnClick(() -> selectTab(tabIndex));
		}
		root.setText((StringFrame) root.getFrameByName("ScoreScreenElapsedTimeValue", 0),
				this.elapsed);
		this.okButton = (GlueTextButtonFrame) root.getFrameByName("ScoreScreenOkButton", 0);
		this.okButton.setOnClick(this.onOk);
		this.okButton.setKeyboardFocus(true);
		setupTeamColorButton();
		for (int i = 0; i < 5; i++) {
			final int column = i;
			for (final String columnFrame : new String[] { "ScoreScreen4Column", "ScoreScreen5Column" }) {
				final UIFrame button = root.getFrameByName(columnFrame + "Button" + i, 0);
				if (button instanceof CheckBoxFrame) {
					((CheckBoxFrame) button).setOnClick(() -> {
						this.sortColumn[this.tab] = column;
						selectTab(this.tab);
					});
				}
			}
		}
		final UIFrame saveReplayButton = root.getFrameByName("ScoreScreenSaveReplayButton", 0);
		final UIFrame replaySavedButton = root.getFrameByName("ScoreScreenReplaySavedButton", 0);
		if (saveReplayButton != null) {
			saveReplayButton.setVisible(this.replaySaver != null);
		}
		if (replaySavedButton != null) {
			replaySavedButton.setVisible(false);
		}
		if ((this.replaySaver != null) && (saveReplayButton instanceof GlueTextButtonFrame) && (replaySavedButton != null)) {
			((GlueTextButtonFrame) saveReplayButton).setOnClick(() -> {
				if (this.replaySaver.getAsBoolean()) {
					saveReplayButton.setVisible(false);
					replaySavedButton.setVisible(true);
				}
			});
		}
		// The original shows the scroll bar only when the rows do not fit.
		// The older frame definitions have no scroll bar; their screens show the twelve rows only.
		final ScrollBarFrame scrollBar = (ScrollBarFrame) root.getFrameByName("ScoreScreenScrollBar", 0);
		if (scrollBar != null) {
			scrollBar.setVisible(players.size() > VISIBLE_ROWS);
		}
		if ((scrollBar != null) && (players.size() > VISIBLE_ROWS)) {
			// The scroll bar's value is a percentage, 100 at the top.
			scrollBar.setChangeListener((gameUI, viewport, value) -> {
				final int first = Math.round(((100 - value) / 100f) * (this.players.size() - VISIBLE_ROWS));
				if (first != this.firstShownPlayer) {
					this.firstShownPlayer = first;
					selectTab(this.tab);
				}
			});
			scrollBar.setValue(root, this.uiViewport, 100);
		}
		final StringFrame teams = this.rootFrame.createStringFrame("SmashScoreScreenTeamsText", this.frame,
				Color.WHITE, TextJustify.CENTER, TextJustify.MIDDLE, 0.009f);
		teams.addSetPoint(new SetPoint(FramePoint.CENTER, root.getFrameByName("ScoreScreenTeamsButton", 0),
				FramePoint.CENTER, 0, 0));
		FrameTextFit.line(root, teams, root.getTemplates().getDecoratedString("TEAMS"),
				root.getFrameByName("ScoreScreenTeamsButton", 0).getAssignedWidth());
		own(teams);
		selectTab(0);
		this.frame.positionBounds(root, this.uiViewport);
	}

	private boolean leftNetworkGame;

	/** The local player left a network game by their own choice. */
	void setLeftNetworkGame() {
		this.leftNetworkGame = true;
	}

	/**
	 * Leaving keeps a result already given, otherwise it is a defeat. A player who leaves a network game closes its link
	 * at once, so the step that would give the result never reaches their own game.
	 */
	static CPlayerGameResult ownResult(final CPlayerGameResult removed, final boolean leftNetworkGame) {
		return (removed == null) && leftNetworkGame ? CPlayerGameResult.DEFEAT : removed;
	}

	/** Copies the rows, hero lists, race art and elapsed time; the screen reads only the copy afterwards. */
	private String takeSnapshot(final List<ScoreEntry> entries) {
		final List<CPlayer> shown = shownPlayers();
		final Map<CPlayer, List<HeroEntry>> heroes = collectHeroes(shown);
		for (final CPlayer player : shown) {
			entries.add(new ScoreEntry(player, heroes.get(player)));
		}
		this.elapsed = elapsedTime(this.simulation.getGameTurnTick() * WarsmashConstants.SIMULATION_STEP_TIME);
		final CPlayer localPlayer = this.simulation.getPlayer(this.localPlayerIndex);
		return raceArt(localPlayer, ownResult(localPlayer.getRemovedResult(), this.leftNetworkGame),
				this.simulation.getGameData().getGameVersion());
	}

	/** Who played, by team, without those a script took off the score screen. */
	List<CPlayer> shownPlayers() {
		final List<CPlayer> shown = new ArrayList<>();
		for (int i = 0; i < (this.simulation.getGameData().getMaxPlayers() - 4); i++) {
			final CPlayer player = this.simulation.getPlayer(i);
			if (player.isOnScoreScreen() && ((player.getSlotState() == CPlayerSlotState.PLAYING)
					|| (player.getSlotState() == CPlayerSlotState.LEFT))) {
				shown.add(player);
			}
		}
		shown.sort(Comparator.comparingInt(CPlayer::getTeam).thenComparingInt(CPlayer::getId));
		return shown;
	}

	// The frame has no art of its own: the local player's victory scene for its race, or the defeat scene.
	private static String raceArt(final CPlayer player, final CPlayerGameResult result, final int gameVersion) {
		if (result == CPlayerGameResult.DEFEAT) {
			return "UI\\Glues\\ScoreScreen\\ScoreScreen-Defeat\\ScoreScreen-Defeat.mdl";
		}
		if ((result != CPlayerGameResult.VICTORY) || (player.getRace() == null)) {
			return null;
		}
		final String race;
		switch (player.getRace().getId()) {
		case 1:
			race = "Human";
			break;
		case 2:
			race = "Orc";
			break;
		case 3:
			race = "Undead";
			break;
		case 4:
			race = "NightElf";
			break;
		default:
			return null;
		}
		final String name = "ScoreScreen-" + race + "Victory" + (gameVersion == 0 ? "" : "Expansion");
		return "UI\\Glues\\ScoreScreen\\" + name + "\\" + name + ".mdl";
	}

	private String tabTitle(final int tab) {
		return this.rootFrame.getTemplates().getDecoratedString("SCORESCREEN_TAB" + tab);
	}

	private float tabWidth(final int tab) {
		return this.rootFrame.getFrameByName("ScoreScreenTabButton" + tab, 0).getAssignedWidth();
	}

	private void selectTab(final int tab) {
		this.tab = tab;
		// The selected tab's title is drawn with the selected text template in place of its own.
		final StringFrame selected = (StringFrame) this.rootFrame.getFrameByName("ScoreScreenTabTextSelected", 0);
		for (int i = 0; i < COLUMN_KEYS.length; i++) {
			this.rootFrame.getFrameByName("ScoreScreenTabText" + i, 0).setVisible(i != tab);
		}
		// The original centers the selected title on its tab button, above where the plain title sits.
		selected.clearFramePointAssignments();
		selected.addSetPoint(new SetPoint(FramePoint.CENTER,
				this.rootFrame.getFrameByName("ScoreScreenTabButton" + tab, 0), FramePoint.CENTER, 0, 0));
		FrameTextFit.line(this.rootFrame, selected, tabTitle(tab), tabWidth(tab));
		// The tabs model has one sequence per selected tab; without one it draws every tab's art at once.
		((SpriteFrame) this.rootFrame.getFrameByName("ScoreScreenPageTab", 0)).setSequence(tab);
		final String[] keys = COLUMN_KEYS[tab];
		// The background draws the header boxes: its first sequence has five of them, the second four.
		((SpriteFrame) this.rootFrame.getFrameByName("ScoreScreenBackground", 0))
				.setSequence(keys.length == 5 ? 0 : 1);
		final String columnFrame = keys.length == 4 ? "ScoreScreen4Column" : "ScoreScreen5Column";
		this.rootFrame.getFrameByName("ScoreScreen4ColumnFrame", 0).setVisible(keys.length == 4);
		this.rootFrame.getFrameByName("ScoreScreen5ColumnFrame", 0).setVisible(keys.length == 5);
		for (int i = 0; i < keys.length; i++) {
			FrameTextFit.line(this.rootFrame, header(columnFrame, i),
					this.rootFrame.getTemplates().getDecoratedString(keys[i]),
					this.rootFrame.getFrameByName(columnFrame + "Button" + i, 0).getAssignedWidth());
		}
		// The headers made here belong to the screen, not to the column frame hidden above.
		for (final Map.Entry<String, StringFrame> entry : this.headers.entrySet()) {
			entry.getValue().setVisible(entry.getKey().startsWith(columnFrame + "Header"));
		}
		for (int i = 0; i < keys.length; i++) {
			((CheckBoxFrame) this.rootFrame.getFrameByName(columnFrame + "Button" + i, 0))
					.setChecked(i == this.sortColumn[tab]);
		}
		// Equal values keep the team order the list started in.
		final int sortBy = this.sortColumn[tab];
		this.players.sort(Comparator.comparingInt((final ScoreEntry player) -> -number(player.values[tab][sortBy]))
				.thenComparingInt((final ScoreEntry player) -> player.team)
				.thenComparingInt((final ScoreEntry player) -> player.id));
		// The original draws each column's best value (above zero) in gold and the others in white.
		final int[] best = new int[keys.length];
		for (final ScoreEntry player : this.players) {
			for (int i = 0; i < keys.length; i++) {
				best[i] = Math.max(best[i], number(player.values[tab][i]));
			}
		}
		for (int i = 0; i < this.rows.size(); i++) {
			final Row row = this.rows.get(i);
			row.setPlayer(this.players.get(this.firstShownPlayer + i));
			row.update(columnFrame, keys.length, best);
		}
		this.frame.positionBounds(this.rootFrame, this.uiViewport);
	}

	// The original shows the minimap's ally color button art in the box, inside the backdrop's insets.
	private void setupTeamColorButton() {
		final GlueButtonFrame button = (GlueButtonFrame) this.rootFrame.getFrameByName("ScoreScreenTeamColorButton",
				0);
		button.setControlBackdrop(teamColorIcon(button, "MiniMapAllyButtonInactiveEnabled"));
		button.setControlPushedBackdrop(teamColorIcon(button, "MiniMapAllyButtonInactivePushed"));
		button.setControlDisabledBackdrop(teamColorIcon(button, "MiniMapAllyButtonInactiveDisabled"));
		button.setEnabled(true);
	}

	private TextureFrame teamColorIcon(final GlueButtonFrame button, final String skinKey) {
		final TextureFrame icon = this.rootFrame.createTextureFrame(button.getName() + skinKey, button, false, null);
		// The button draws only its active backdrop; drawn by the root as well, the last one would cover it.
		this.rootFrame.remove(icon);
		icon.setTexture(this.rootFrame.getSkinField(skinKey), this.rootFrame);
		final float insetX = GameUI.convertX(this.uiViewport, TEAM_COLOR_ICON_INSET);
		final float insetY = GameUI.convertY(this.uiViewport, TEAM_COLOR_ICON_INSET);
		icon.addSetPoint(new SetPoint(FramePoint.TOPLEFT, button, FramePoint.TOPLEFT, insetX, -insetY));
		icon.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, button, FramePoint.BOTTOMRIGHT, -insetX, insetY));
		return icon;
	}

	// GameUI adds the frames it creates to the root as well, which would draw them a second time over the screen.
	private void own(final UIFrame child) {
		this.rootFrame.remove(child);
		this.frame.add(child);
	}

	// The headers are inside the column check boxes, whose children the engine does not register by name.
	private StringFrame header(final String columnFrame, final int column) {
		final String name = columnFrame + "Header" + column;
		final UIFrame existing = this.rootFrame.getFrameByName(name, 0);
		if (existing instanceof StringFrame) {
			return (StringFrame) existing;
		}
		if (this.headers.containsKey(name)) {
			return this.headers.get(name);
		}
		final UIFrame button = this.rootFrame.getFrameByName(columnFrame + "Button" + column, 0);
		final StringFrame header = this.rootFrame.createStringFrame(name, this.frame, Color.WHITE, TextJustify.CENTER,
				TextJustify.MIDDLE, 0.009f);
		header.addSetPoint(new SetPoint(FramePoint.CENTER, button, FramePoint.CENTER, 0, 0));
		own(header);
		this.headers.put(name, header);
		return header;
	}

	private static String columnValue(final CPlayer player, final int tab, final int column) {
		switch (tab) {
		case 0:
			switch (column) {
			case 0:
				return score(player, CPlayerScore.UNIT_TOTAL);
			case 1:
				return score(player, CPlayerScore.HERO_TOTAL);
			case 2:
				return score(player, CPlayerScore.RESOURCE_TOTAL);
			default:
				return score(player, CPlayerScore.TOTAL);
			}
		case 1:
			switch (column) {
			case 0:
				return score(player, CPlayerScore.UNITS_TRAINED);
			case 1:
				return score(player, CPlayerScore.UNITS_KILLED);
			case 2:
				return score(player, CPlayerScore.STRUCT_BUILT);
			case 3:
				return score(player, CPlayerScore.STRUCT_RAZED);
			default:
				return score(player, CPlayerScore.FOOD_MAXUSED);
			}
		case 2:
			switch (column) {
			case 0:
				return Integer.toString(player.getHeroesUsed());
			case 1:
				return score(player, CPlayerScore.HEROES_KILLED);
			case 2:
				return score(player, CPlayerScore.ITEMS_GAINED);
			case 3:
				return score(player, CPlayerScore.MERCS_HIRED);
			default:
				return Integer.toString(player.getExperienceGained());
			}
		default:
			switch (column) {
			case 0:
				return score(player, CPlayerScore.GOLD_MINED_TOTAL);
			case 1:
				return score(player, CPlayerScore.LUMBER_TOTAL);
			case 2:
				// The original shows the resources given and received as "given/received".
				return (player.getScore(CPlayerScore.GOLD_GIVEN) + player.getScore(CPlayerScore.LUMBER_GIVEN)) + "/"
						+ (player.getScore(CPlayerScore.GOLD_RECEIVED)
								+ player.getScore(CPlayerScore.LUMBER_RECEIVED));
			case 3:
				return score(player, CPlayerScore.TECH_PERCENT);
			default:
				return score(player, CPlayerScore.GOLD_LOST_UPKEEP);
			}
		}
	}

	private static int number(final String value) {
		final int slash = value.indexOf('/');
		if (slash >= 0) {
			return Integer.parseInt(value.substring(0, slash)) + Integer.parseInt(value.substring(slash + 1));
		}
		return Integer.parseInt(value);
	}

	// The game is over when the screen opens; a hero's level is the one it ended with, dead or alive. A player the
	// script cached the heroes of (CachePlayerHeroData, before a defeat hands the units over) shows those.
	private Map<CPlayer, List<HeroEntry>> collectHeroes(final List<CPlayer> shown) {
		final Map<CPlayer, List<HeroEntry>> heroes = new HashMap<>();
		final Set<CUnit> cached = new HashSet<>();
		for (final CPlayer player : shown) {
			final List<HeroEntry> list = new ArrayList<>();
			heroes.put(player, list);
			final List<CUnit> cachedHeroes = player.getCachedHeroes();
			if (cachedHeroes != null) {
				for (int i = 0; i < cachedHeroes.size(); i++) {
					list.add(new HeroEntry(heroIcon(cachedHeroes.get(i)), player.getCachedHeroLevel(i)));
					cached.add(cachedHeroes.get(i));
				}
			}
		}
		final List<CUnit> units = new ArrayList<>(this.simulation.getUnits());
		units.sort(Comparator.comparingInt(CUnit::getHandleId));
		for (final CUnit unit : units) {
			if (!unit.isHero() || unit.isIllusion() || (unit.getHeroData() == null) || cached.contains(unit)) {
				continue;
			}
			final CPlayer owner = this.simulation.getPlayer(unit.getPlayerIndex());
			if (owner.getCachedHeroes() != null) {
				continue;
			}
			final List<HeroEntry> list = heroes.get(owner);
			if (list != null) {
				list.add(new HeroEntry(heroIcon(unit), unit.getHeroData().getHeroLevel()));
			}
		}
		return heroes;
	}

	private String heroIcon(final CUnit unit) {
		final GameObject type = this.objectData.getUnits().get(unit.getTypeId());
		if (type == null) {
			return null;
		}
		final String icon = type.getFieldAsString("ScoreScreenIcon", 0);
		if ((icon != null) && !icon.isEmpty() && !"_".equals(icon)) {
			return icon;
		}
		return type.getFieldAsString("Art", 0);
	}

	private static final class HeroEntry {
		private final String icon;
		private final int level;

		private HeroEntry(final String icon, final int level) {
			this.icon = icon;
			this.level = level;
		}
	}

	/** One player's row as it stood when the screen opened. */
	private static final class ScoreEntry {
		private final int id;
		private final int team;
		private final int color;
		private final String name;
		private final String raceIcon;
		private final boolean winner;
		private final List<HeroEntry> heroes;
		// The text of every column of every tab.
		private final String[][] values = new String[COLUMN_KEYS.length][];

		private ScoreEntry(final CPlayer player, final List<HeroEntry> heroes) {
			this.id = player.getId();
			this.team = player.getTeam();
			this.color = player.getColor();
			this.name = player.getName();
			this.raceIcon = raceIcon(player);
			this.winner = player.getRemovedResult() == CPlayerGameResult.VICTORY;
			this.heroes = heroes;
			for (int tab = 0; tab < COLUMN_KEYS.length; tab++) {
				this.values[tab] = new String[COLUMN_KEYS[tab].length];
				for (int column = 0; column < COLUMN_KEYS[tab].length; column++) {
					this.values[tab][column] = columnValue(player, tab, column);
				}
			}
		}
	}

	private static String score(final CPlayer player, final CPlayerScore score) {
		return Integer.toString(player.getScore(score));
	}

	private static String elapsedTime(final float seconds) {
		final int total = (int) seconds;
		return String.format(Locale.ROOT, "%d:%02d:%02d", total / 3600, (total / 60) % 60, total % 60);
	}

	private static String raceIcon(final CPlayer player) {
		if (player.getRace() == null) {
			return null;
		}
		switch (player.getRace().getId()) {
		case 1:
			return "human";
		case 2:
			return "orc";
		case 3:
			return "undead";
		case 4:
			return "nightelf";
		default:
			return null;
		}
	}

	private final class Row {
		private ScoreEntry player;
		private final float barCenter;
		private final SpriteFrame bar;
		private final TextureFrame tint;
		private final TextureFrame banner;
		private final TextureFrame icon;
		private final TextureFrame keyboardMark;
		private final StringFrame team;
		private final StringFrame name;
		private final StringFrame[] values = new StringFrame[5];
		private final int index;
		private final List<TextureFrame> heroIcons = new ArrayList<>();
		private final List<StringFrame> heroLevels = new ArrayList<>();

		private Row(final int index, final int kind, final float top, final UIFrame previousBar) {
			this.index = index;
			this.barCenter = top + BAR_CENTER[kind];
			final GameUI root = MeleeScoreScreen.this.rootFrame;
			final Viewport viewport = MeleeScoreScreen.this.uiViewport;
			final AbstractUIFrame parent = MeleeScoreScreen.this.frame;
			if (kind == 0) {
				this.bar = (SpriteFrame) root.getFrameByName("ScoreScreenBarTop", 0);
			}
			else {
				this.bar = (SpriteFrame) root.createFrameByType("MODEL", "SmashScoreScreenBar" + index, parent, "", 0);
				root.setSpriteFrameModel(this.bar, String.format(Locale.ROOT, BAR_PATH, kind == 1 ? "Center" : "Bottom"));
				this.bar.addSetPoint(new SetPoint(FramePoint.TOPLEFT, previousBar, FramePoint.BOTTOMLEFT, 0, 0));
				parent.add(this.bar);
			}
			this.bar.setZDepth(-0.9f);
			final float centerY = -BAR_CENTER[kind];

			this.tint = root.createTextureFrame("SmashScoreScreenTint" + index, parent, false, null);
			this.tint.setHeight(GameUI.convertY(viewport, TINT_HEIGHT));
			final boolean hanging = kind == 2;
			final float stripeY = GameUI.convertY(viewport, hanging ? -TINT_DROP : TINT_RISE);
			this.tint.addSetPoint(new SetPoint(hanging ? FramePoint.TOPLEFT : FramePoint.BOTTOMLEFT, this.bar,
					hanging ? FramePoint.TOPLEFT : FramePoint.BOTTOMLEFT, 0, stripeY));
			this.tint.addSetPoint(new SetPoint(hanging ? FramePoint.TOPRIGHT : FramePoint.BOTTOMRIGHT, this.bar,
					hanging ? FramePoint.TOPRIGHT : FramePoint.BOTTOMRIGHT, 0, stripeY));
			own(this.tint);

			this.banner = root.createTextureFrame("SmashScoreScreenBanner" + index, parent, false, null);
			this.banner.setWidth(GameUI.convertX(viewport, BANNER_WIDTH));
			this.banner.setHeight(GameUI.convertY(viewport, BANNER_HEIGHT));
			this.banner.addSetPoint(new SetPoint(FramePoint.LEFT, this.bar, FramePoint.TOPLEFT, 0,
					GameUI.convertY(viewport, centerY)));
			own(this.banner);

			this.icon = root.createTextureFrame("SmashScoreScreenRace" + index, parent, false, null);
			this.icon.setWidth(GameUI.convertX(viewport, ICON_SIZE));
			this.icon.setHeight(GameUI.convertY(viewport, ICON_SIZE));
			this.icon.addSetPoint(new SetPoint(FramePoint.LEFT, this.bar, FramePoint.TOPLEFT, 0,
					GameUI.convertY(viewport, centerY)));
			own(this.icon);

			this.keyboardMark = root.createTextureFrame("SmashScoreScreenKeyboard" + index, parent, false, null);
			this.keyboardMark.setWidth(GameUI.convertX(viewport, ICON_SIZE * 1.05f));
			this.keyboardMark.setHeight(GameUI.convertY(viewport, ICON_SIZE * 0.7f));
			this.keyboardMark.addSetPoint(new SetPoint(FramePoint.LEFT, this.bar, FramePoint.TOPLEFT,
					GameUI.convertX(viewport, BANNER_WIDTH - (ICON_SIZE * 1.25f)), GameUI.convertY(viewport, centerY)));
			this.keyboardMark.setVisible(false);
			own(this.keyboardMark);

			this.team = root.createStringFrame("SmashScoreScreenTeam" + index, parent, GOLD, TextJustify.LEFT,
					TextJustify.MIDDLE, 0.010f);
			this.team.addSetPoint(new SetPoint(FramePoint.LEFT, this.bar, FramePoint.TOPLEFT,
					GameUI.convertX(viewport, TEAM_LEFT), GameUI.convertY(viewport, centerY)));
			own(this.team);

			this.name = root.createStringFrame("SmashScoreScreenName" + index, parent, Color.WHITE, TextJustify.LEFT,
					TextJustify.MIDDLE, 0.012f);
			this.name.addSetPoint(new SetPoint(FramePoint.LEFT, this.bar, FramePoint.TOPLEFT,
					GameUI.convertX(viewport, NAME_LEFT), GameUI.convertY(viewport, centerY)));
			own(this.name);
			for (int i = 0; i < this.values.length; i++) {
				this.values[i] = root.createStringFrame("SmashScoreScreenValue" + index + "_" + i, parent, GOLD,
						TextJustify.CENTER, TextJustify.MIDDLE, 0.012f);
				this.values[i].setFontShadowColor(Color.BLACK);
				this.values[i].setFontShadowOffsetX(GameUI.convertX(viewport, VALUE_SHADOW_OFFSET));
				this.values[i].setFontShadowOffsetY(GameUI.convertY(viewport, -VALUE_SHADOW_OFFSET));
				own(this.values[i]);
			}
		}

		private void setPlayer(final ScoreEntry player) {
			if (player == this.player) {
				return;
			}
			this.player = player;
			final GameUI root = MeleeScoreScreen.this.rootFrame;
			// The bar sequences are in player color order; their names do not match the colors they show.
			this.bar.setSequence(player.color);
			this.tint.setTexture(rowTint(player.color));
			final boolean winner = player.winner;
			this.banner.setTexture("UI\\Glues\\ScoreScreen\\scorescreen-" + (winner ? "gold" : "silver")
					+ "bannerborder.blp", root);
			final String race = player.raceIcon;
			this.icon.setVisible(race != null);
			if (race != null) {
				this.icon.setTexture("UI\\Glues\\ScoreScreen\\scorescreen-player-" + race + ".blp", root);
			}
			final boolean keyboardAndMouse = MeleeScoreScreen.this.keyboardAndMouse.test(player.id);
			this.keyboardMark.setVisible(keyboardAndMouse);
			if (keyboardAndMouse) {
				this.keyboardMark.setTexture(MeleeScoreScreen.this.keyboardAndMouseMark());
			}
			root.setText(this.team, Integer.toString(player.team + 1));
			// The name stays on its banner: past it the text would run over the first value column.
			final float nameRoom = GameUI.convertX(MeleeScoreScreen.this.uiViewport, BANNER_WIDTH - NAME_LEFT
					- NAME_TAIL - (keyboardAndMouse ? ICON_SIZE * 1.25f : 0));
			FrameTextFit.line(root, this.name, player.name, nameRoom);
			this.name.setColor(winner ? GOLD : Color.WHITE);
		}

		private void update(final String columnFrame, final int columns, final int[] best) {
			final GameUI root = MeleeScoreScreen.this.rootFrame;
			final Viewport viewport = MeleeScoreScreen.this.uiViewport;
			final float below = this.barCenter - HEADER_CENTER;
			for (int i = 0; i < this.values.length; i++) {
				final StringFrame value = this.values[i];
				value.setVisible(i < columns);
				if (i >= columns) {
					continue;
				}
				final UIFrame column = root.getFrameByName(columnFrame + "Button" + i, 0);
				final String text = this.player.values[MeleeScoreScreen.this.tab][i];
				final Color color = ((best[i] > 0) && (number(text) == best[i])) ? GOLD : Color.WHITE;
				if ((MeleeScoreScreen.this.tab == HEROES_TAB) && (i == 0)) {
					// The original shows each hero used, with its level, in place of a count.
					value.setVisible(false);
					showHeroes(column, below, color);
					continue;
				}
				value.clearFramePointAssignments();
				value.addSetPoint(new SetPoint(FramePoint.CENTER, column, FramePoint.CENTER, 0,
						GameUI.convertY(viewport, -below)));
				root.setText(value, text);
				value.setColor(color);
			}
			if (MeleeScoreScreen.this.tab != HEROES_TAB) {
				for (int i = 0; i < this.heroIcons.size(); i++) {
					this.heroIcons.get(i).setVisible(false);
					this.heroLevels.get(i).setVisible(false);
				}
			}
		}

		private void showHeroes(final UIFrame column, final float below, final Color color) {
			final GameUI root = MeleeScoreScreen.this.rootFrame;
			final Viewport viewport = MeleeScoreScreen.this.uiViewport;
			final List<HeroEntry> entries = this.player.heroes;
			final int count = entries == null ? 0 : entries.size();
			float left = -((count * HERO_ENTRY_WIDTH) + (Math.max(0, count - 1) * HERO_GAP)) / 2;
			final float y = -below + HERO_ICON_RISE;
			while (this.heroIcons.size() < count) {
				final int n = this.heroIcons.size();
				final TextureFrame icon = root.createTextureFrame(
						"SmashScoreScreenHero" + this.index + "_" + n, MeleeScoreScreen.this.frame, false, null);
				icon.setWidth(GameUI.convertX(viewport, HERO_TEXTURE_SIZE));
				icon.setHeight(GameUI.convertY(viewport, HERO_TEXTURE_SIZE));
				own(icon);
				this.heroIcons.add(icon);
				final StringFrame level = root.createStringFrame("SmashScoreScreenHeroLevel" + this.index + "_" + n,
						MeleeScoreScreen.this.frame, GOLD, TextJustify.LEFT, TextJustify.MIDDLE, 0.010f);
				level.setFontShadowColor(Color.BLACK);
				level.setFontShadowOffsetX(GameUI.convertX(viewport, VALUE_SHADOW_OFFSET));
				level.setFontShadowOffsetY(GameUI.convertY(viewport, -VALUE_SHADOW_OFFSET));
				own(level);
				this.heroLevels.add(level);
			}
			for (int i = 0; i < this.heroIcons.size(); i++) {
				final TextureFrame icon = this.heroIcons.get(i);
				final StringFrame level = this.heroLevels.get(i);
				final boolean shown = i < count;
				icon.setVisible(shown && (entries.get(i).icon != null));
				level.setVisible(shown);
				if (!shown) {
					continue;
				}
				final HeroEntry entry = entries.get(i);
				if (entry.icon != null) {
					icon.setTexture(entry.icon, root);
				}
				icon.clearFramePointAssignments();
				icon.addSetPoint(new SetPoint(FramePoint.LEFT, column, FramePoint.CENTER,
						GameUI.convertX(viewport, left + HERO_TEXTURE_LEFT), GameUI.convertY(viewport, y)));
				level.clearFramePointAssignments();
				level.addSetPoint(new SetPoint(FramePoint.LEFT, column, FramePoint.CENTER,
						GameUI.convertX(viewport, left + HERO_LEVEL_LEFT), GameUI.convertY(viewport, y)));
				root.setText(level, Integer.toString(entry.level));
				level.setColor(color);
				left += HERO_ENTRY_WIDTH + HERO_GAP;
			}
		}
	}
}
