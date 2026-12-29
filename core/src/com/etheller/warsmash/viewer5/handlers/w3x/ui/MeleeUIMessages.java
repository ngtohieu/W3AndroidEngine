package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.ColorCodedText;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityView;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedMessage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CPlayerStateListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUpgradeType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUpgradeType.UpgradeLevel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

/**
 * What the game and its scripts tell the player: game and error messages, timer dialogs, the
 * leaderboard and script dialogs.
 */
final class MeleeUIMessages {
	private static final String DIALOG_AUTO = System.getProperty("warsmash.dialogAuto");
	private static final int DIALOG_AUTO_STEPS = Math.max(0,
			Math.min(MeleeUI.SCRIPT_DIALOG_PAUSE_STEPS, Integer.getInteger("warsmash.dialogAutoSteps", 1)));

	private CScriptDialog autoAnsweredDialog;
	private int autoAnsweredOrder;
	static final long WORLD_FRAME_MESSAGE_FADEOUT_MILLIS = TimeUnit.SECONDS.toMillis(9);
	private static final long WORLD_FRAME_MESSAGE_EXPIRE_MILLIS = TimeUnit.SECONDS.toMillis(10);
	static final long WORLD_FRAME_MESSAGE_FADE_DURATION = WORLD_FRAME_MESSAGE_EXPIRE_MILLIS
			- WORLD_FRAME_MESSAGE_FADEOUT_MILLIS;
	private StringFrame errorMessageFrame;
	private float errorMessageShift = Float.NaN;
	private float errorMessageWidth = Float.NaN;
	private SimpleFrame unitMessageProxy;
	private SimpleFrame chatMessageProxy;
	private final Rectangle unitMessageHome = new Rectangle();
	private final Rectangle chatMessageHome = new Rectangle();
	private final float[] unitMessageOffset = new float[2];
	private final float[] chatMessageOffset = new float[2];
	private final ArrayDeque<GameMessage> gameMessages = new ArrayDeque<>();
	// Measured on 1.29: a message is shown fully for its duration and then fades out over 3 s; 0 shows it until it is
	// cleared or scrolled away. New messages come in at the bottom line and push the older ones up; a message that
	// has faded out keeps its lines empty.
	private static final long GAME_MESSAGE_FADE_MILLIS = 3000;
	private static final float GAME_MESSAGE_LEFT = 0.0519f;
	private static final float GAME_MESSAGE_WIDTH = 0.5f;
	/** The area of the messages, whose lowest line begins a little over its bottom. */
	private static final float GAME_MESSAGE_AREA_BOTTOM = 0.2305f;
	private static final float GAME_MESSAGE_AREA_HEIGHT = 0.25f;
	private static final float GAME_MESSAGE_BOTTOM = 0.2405f;
	/** The area of the interface's errors, whose text stands at its bottom. */
	private static final float ERROR_MESSAGE_LEFT = 0.21f;
	private static final float ERROR_MESSAGE_BOTTOM = 0.18f;
	private static final float ERROR_MESSAGE_WIDTH = 0.38f;
	private static final float ERROR_MESSAGE_HEIGHT = 0.05f;
	/** Messages that share the screen with the buttons of the Hero Arena are not wrapped narrower than this. */
	private static final float GAME_MESSAGE_LEAST_WIDTH = 0.3f;
	private static final float GAME_MESSAGE_BUTTON_GAP = 0.008f;
	private static final int GAME_MESSAGE_MAX_LINES = 16;
	/**
	 * Game messages keep their font height between lines, but the original draws their letters narrower and lower than
	 * that height, where other text has letters of its full font height.
	 */
	static float gameMessageGlyphScale(final boolean reforged) {
		return reforged ? 0.8f : 0.89f;
	}

	// The x and y of the last script message move all of them, by about this much per 1.
	private static final float GAME_MESSAGE_OFFSET_X_SCALE = 0.308f;
	private static final float GAME_MESSAGE_OFFSET_Y_SCALE = 0.223f;
	private float gameMessageOffsetX;
	private float gameMessageOffsetY;
	private float gameMessageLift;
	/** How far the messages begin to the right of their place, to stand clear of the Hero Arena stick. */
	private float gameMessageShift;
	private long lastErrorMessageExpireTime;
	private long lastErrorMessageFadeTime;
	private boolean targetAsked;
	private boolean targetPromptShown;
	/** The messages of a skip, and its last error or alert, until the picture is shown again. */
	private final SkippedMessages<GameText> skippedMessages = new SkippedMessages<>(GAME_MESSAGE_MAX_LINES,
			GAME_MESSAGE_FADE_MILLIS / 1000f);
	private final SkippedMessages<String> skippedError = new SkippedMessages<>(1, 0);
	/** Game time: it stands while the game is paused and runs with the game speed. */
	private double gameClockMillis;
	private CLeaderboard shownLeaderboard;
	private int leaderboardVersion = -1;
	private final MeasuredTexts<String> leaderboardCuts = new MeasuredTexts<>();
	private final MeasuredTexts<Float> leaderboardWidths = new MeasuredTexts<>();
	private UIFrame leaderboardFrame;
	private StringFrame leaderboardTitle;
	private StringFrame leaderboardLabels;
	private StringFrame leaderboardValues;
	private float timerDialogRight = Float.NaN;
	private float boardsRight = Float.NaN;
	private float worldFrameUnitMessageFontHeight;
	private static final float TIMER_DIALOG_RIGHT = -0.0055f;
	private static final float TIMER_DIALOG_TOP = -0.0353f;
	private static final float TIMER_DIALOG_STEP = 0.03f;
	private static final float TIMER_DIALOG_GAP = 0.002f;
	private static final float MULTIBOARD_TOP = -0.0236f;
	// Measured on 1.29: shown 1 s after the death, fully for 10 s, then fading out.
	private static final long HERO_DEATH_MESSAGE_DELAY_MILLIS = 1000;
	private static final int HERO_DEATH_MESSAGE_DELAY_STEPS = Math
			.round((HERO_DEATH_MESSAGE_DELAY_MILLIS / 1000f) / WarsmashConstants.SIMULATION_STEP_TIME);
	private static final float HERO_DEATH_MESSAGE_SECONDS = 10;
	private final ArrayDeque<PendingHeroDeath> pendingHeroDeaths = new ArrayDeque<>();
	// Measured on 1.29: shown fully for 10 s, then fading out; gold on the screen, plain in the log.
	private static final float SHARED_CONTROL_MESSAGE_SECONDS = 10;
	private static final Color SHARED_CONTROL_MESSAGE_COLOR = new Color(0xFED312FF);
	private SharedControlWatcher[] sharedControlWatchers;
	// Measured on 1.29: the box is always as wide as its frame file says, whatever its title, labels and values, and
	// what does not fit is cut. The original's digits are narrower than this font's, so the cuts measure them by that
	// factor.
	private static final float LEADERBOARD_WIDTH = 0.17f;
	private static final float LEADERBOARD_DIGIT_SCALE = 0.92f;
	private static final float LEADERBOARD_TITLE_LEFT = 0.02f;
	private static final float LEADERBOARD_TITLE_OVERHANG = 0.003f;
	private static final float LEADERBOARD_VALUE_GAP = 0.004f;
	private static final float LEADERBOARD_UNDER_BOARD_GAP = 0.0053f;
	// Measured on 1.29 at 1280x720: its top is 38 pixels under that of the timer.
	private static final float LEADERBOARD_UNDER_TIMER_GAP = 0.0017f;
	private float leaderboardRight = Float.NaN;
	private float leaderboardTop = Float.NaN;
	/** The height the rows of the leaderboard have, and all else of it, in design units; and what part the rows get. */
	private float leaderboardRowsHeight;
	private float leaderboardRest;
	private float leaderboardRowShare = 1;
	/** The lowest a board may end, in viewport units, for all of the leaderboard to hang between it and the console. */
	private float leaderboardNeeds;
	private static final float LEADERBOARD_FONT_HEIGHT = 0.011f;
	private static final float LEADERBOARD_INSET_X = 0.016f;
	private static final float LEADERBOARD_TITLE_TOP = 0.014f;
	private static final float LEADERBOARD_UNTITLED_HEIGHT_TOP = 0.0241f;
	private static final float LEADERBOARD_ROWS_TOP = 0.0313f;
	private static final float LEADERBOARD_ROW_HEIGHT = 0.0132f;
	private static final float LEADERBOARD_BOTTOM_INSET = 0.0113f;

	// Measured on 1.29: a script dialog is centered on the screen, a little above its middle, and takes the height of
	// its content; its buttons are 0.034 high with 0.004 between them and 0.015 under the title.
	private static final float SCRIPT_DIALOG_BUTTON_HEIGHT = CScriptDialog.BUTTON_HEIGHT;
	private static final float SCRIPT_DIALOG_BUTTON_BORDER = 0.004f;
	private static final float SCRIPT_DIALOG_BUTTON_GAP = CScriptDialog.BUTTON_GAP;
	private static final float SCRIPT_DIALOG_FIRST_BUTTON_GAP = CScriptDialog.FIRST_BUTTON_GAP;

	final MeleeUI ui;

	MeleeUIMessages(final MeleeUI ui) {
		this.ui = ui;
	}

	void createErrorMessageFrame() {
		final Element fontHeights = this.ui.war3MapViewer.miscData.get("FontHeights");
		final float worldFrameMessageFontHeight = fontHeights.getFieldFloatValue("WorldFrameMessage");
		this.errorMessageFrame = this.ui.rootFrame.createStringFrame("SmashErrorMessageFrame", this.ui.rootFrame,
				new Color(0xFFCC00FF), TextJustify.LEFT, TextJustify.BOTTOM, worldFrameMessageFontHeight);
		this.errorMessageFrame.setHeight(GameUI.convertY(this.ui.uiViewport, ERROR_MESSAGE_HEIGHT));
		placeErrorMessage(Float.NaN, Float.NaN);

		this.errorMessageFrame.setFontShadowColor(new Color(0f, 0f, 0f, 0.9f));
		this.errorMessageFrame.setFontShadowOffsetX(GameUI.convertX(this.ui.uiViewport, 0.001f));
		this.errorMessageFrame.setFontShadowOffsetY(GameUI.convertY(this.ui.uiViewport, -0.001f));
		this.errorMessageFrame.setVisible(false);
		this.ui.war3MapViewer.getSkippedMoments().atEnd(this::skipEnded);

		this.worldFrameUnitMessageFontHeight = fontHeights.getFieldFloatValue("WorldFrameUnitMessage");
	}

	public void showInterfaceError(final int playerIndex, final String externStringKey) {
		if (this.ui.war3MapViewer.isViewedPlayer(playerIndex)) {
			if (externStringKey != null) {
				showLocalCommandErrorString(playerIndex, externStringKey);
			}
			if (!this.ui.war3MapViewer.isFastForwarding()) {
				getUiSoundForError(externStringKey).play(this.ui.uiScene.audioContext, 0, 0, 0);
			}
		}
	}

	UnitSound getUiSoundForError(final String externStringKey) {
		String sound = "InterfaceError";
		final String soundKey = externStringKey + "Sound";
		if (this.ui.rootFrame.hasSkinField(soundKey)) {
			sound = this.ui.rootFrame.getSkinField(soundKey);
		}
		return this.ui.war3MapViewer.getUiSounds().getSound(sound);
	}

	public void showCommandErrorWithoutSound(final int playerIndex, final String message) {
		if (this.ui.war3MapViewer.isViewedPlayer(playerIndex)) {
			showLocalCommandErrorString(playerIndex, message);
		}
	}

	private void showLocalCommandErrorString(final int playerIndex, final String message) {
		String errorString = this.ui.rootFrame.getErrorString(message);
		if (errorString.isEmpty() && !message.isEmpty()) {
			errorString = message; // this may show some NOTEXTERN engine garbage that we should fix later
		}
		showErrorLine(errorString);
	}

	/**
	 * Puts the errors in their area, less where the Hero Arena scheme's stick or round buttons reach into it. The frame
	 * is touched only when that changes, so it stays where a map script has put it.
	 *
	 * @param stickRight  the right edge of the stick, NaN without one at the left end of the area
	 * @param buttonsLeft the left edge of the buttons, NaN without any at the height of the area
	 */
	private void placeErrorMessage(final float stickRight, final float buttonsLeft) {
		final float left = errorsLeft();
		final float gap = GameUI.convertX(this.ui.uiViewport, GAME_MESSAGE_BUTTON_GAP);
		final float shift = shiftRightOf(stickRight, left, gap);
		final float width = widthLeftOf(buttonsLeft, left + shift, gap,
				GameUI.convertX(this.ui.uiViewport, ERROR_MESSAGE_WIDTH),
				GameUI.convertX(this.ui.uiViewport, GAME_MESSAGE_LEAST_WIDTH));
		if (shift != this.errorMessageShift) {
			this.errorMessageShift = shift;
			this.errorMessageFrame.addAnchor(new AnchorDefinition(FramePoint.BOTTOMLEFT,
					GameUI.convertX(this.ui.uiViewport, ERROR_MESSAGE_LEFT) + shift,
					GameUI.convertY(this.ui.uiViewport, ERROR_MESSAGE_BOTTOM)));
		}
		if (width != this.errorMessageWidth) {
			this.errorMessageWidth = width;
			this.errorMessageFrame.setWidth(width);
		}
	}

	private float errorsLeft() {
		return this.ui.rootFrame.getFramePointX(FramePoint.LEFT)
				+ GameUI.convertX(this.ui.uiViewport, ERROR_MESSAGE_LEFT);
	}

	private float errorsBottom() {
		return this.ui.rootFrame.getFramePointY(FramePoint.BOTTOM)
				+ GameUI.convertY(this.ui.uiViewport, ERROR_MESSAGE_BOTTOM);
	}

	private void showErrorLine(final String message) {
		if (this.ui.war3MapViewer.isFastForwarding()) {
			this.skippedError.add(message, WORLD_FRAME_MESSAGE_EXPIRE_MILLIS / 1000f,
					this.ui.war3MapViewer.getSkipTick());
			return;
		}
		showErrorLine(message, TimeUtils.millis() + WORLD_FRAME_MESSAGE_FADEOUT_MILLIS);
	}

	private void showErrorLine(final String message, final long fadeMillis) {
		placeErrorMessage(this.ui.arenaStickRight(errorsLeft(), errorsBottom()),
				this.ui.arenaButtonsLeft(errorsBottom()));
		this.ui.rootFrame.setText(this.errorMessageFrame, message);
		this.errorMessageFrame.setVisible(true);
		// Another line takes the prompt's place, which then has nothing of its own to take away.
		this.targetPromptShown = false;
		this.lastErrorMessageExpireTime = fadeMillis + WORLD_FRAME_MESSAGE_FADE_DURATION;
		this.lastErrorMessageFadeTime = fadeMillis;
		this.errorMessageFrame.setAlpha(1.0f);
	}

	private void skipEnded(final int steps) {
		final int tick = this.ui.war3MapViewer.getSkipTick();
		final long skippedMillis = Math.round(steps * WarsmashConstants.SIMULATION_STEP_TIME * 1000.0);
		// what stood on the screen when the skip began has had its time too
		this.lastErrorMessageExpireTime -= skippedMillis;
		this.lastErrorMessageFadeTime -= skippedMillis;
		for (final GameMessage gameMessage : this.gameMessages) {
			gameMessage.age(skippedMillis);
		}
		this.gameClockMillis += skippedMillis;
		this.pendingHeroDeaths.removeIf(death -> (gameClock() - death.dueMillis) > (HERO_DEATH_MESSAGE_SECONDS * 1000));
		this.skippedMessages.show(tick, (text, duration, elapsed) -> showGameMessage(text,
				fadeTime(duration, (long) (elapsed * 1000))));
		this.skippedError.show(tick, (text, duration, elapsed) -> showErrorLine(text,
				(TimeUtils.millis() - (long) (elapsed * 1000)) + WORLD_FRAME_MESSAGE_FADEOUT_MILLIS));
	}

	private static final class GameText {
		private final String message;
		private final Color color;
		private final boolean chat;

		private GameText(final String message, final Color color, final boolean chat) {
			this.message = message;
			this.color = color;
			this.chat = chat;
		}
	}

	private static final class GameMessage {
		private final StringFrame stringFrame;
		private int lines;
		private long fadeTime;
		private long expireTime;
		private final boolean chat;
		private final Color color;
		private boolean expired;

		private GameMessage(final StringFrame stringFrame, final int lines, final long fadeTime,
				final long expireTime, final boolean chat, final Color color) {
			this.chat = chat;
			this.color = color;
			this.stringFrame = stringFrame;
			this.lines = lines;
			this.fadeTime = fadeTime;
			this.expireTime = expireTime;
		}

		private void age(final long millis) {
			if (this.expireTime != Long.MAX_VALUE) {
				this.fadeTime -= millis;
				this.expireTime -= millis;
			}
		}
	}

	/**
	 * Messages stack up from their bottom line; a chat line lifted by the on-screen keyboard can reach it, and on a
	 * narrow screen the Hero Arena stick stands at their left end.
	 */
	void liftGameMessages() {
		float lift = 0;
		final float chatTop = this.ui.chat.entryTop();
		if (!this.gameMessages.isEmpty() && (chatTop != Float.NEGATIVE_INFINITY)) {
			final float bottom = this.ui.rootFrame.getFramePointY(FramePoint.BOTTOM)
					+ GameUI.convertY(this.ui.uiViewport, GAME_MESSAGE_BOTTOM);
			lift = Math.max(0, (chatTop + GameUI.convertY(this.ui.uiViewport, 0.005f)) - bottom);
		}
		final float shift = this.gameMessages.isEmpty() ? this.gameMessageShift : stickShift();
		if ((lift == this.gameMessageLift) && (shift == this.gameMessageShift)) {
			return;
		}
		this.gameMessageLift = lift;
		this.gameMessageShift = shift;
		layoutGameMessages();
	}

	private float messagesLeft() {
		return this.ui.rootFrame.getFramePointX(FramePoint.LEFT) + GameUI.convertX(this.ui.uiViewport,
				GAME_MESSAGE_LEFT + (this.gameMessageOffsetX * GAME_MESSAGE_OFFSET_X_SCALE));
	}

	private float messagesBottom() {
		return this.ui.rootFrame.getFramePointY(FramePoint.BOTTOM) + GameUI.convertY(this.ui.uiViewport,
				GAME_MESSAGE_BOTTOM + (this.gameMessageOffsetY * GAME_MESSAGE_OFFSET_Y_SCALE));
	}

	private float stickShift() {
		final float left = messagesLeft();
		final float stickRight = this.ui.arenaStickRight(left, messagesBottom());
		return shiftRightOf(stickRight, left, GameUI.convertX(this.ui.uiViewport, GAME_MESSAGE_BUTTON_GAP));
	}

	/** How far a text at this left edge goes to the right to stand clear of the stick; 0 without one (NaN). */
	static float shiftRightOf(final float stickRight, final float left, final float gap) {
		return Float.isNaN(stickRight) ? 0 : Math.max(0, (stickRight + gap) - left);
	}

	/** The usual width of a text, less where the buttons (NaN without any) stand in it, but not under the least. */
	static float widthLeftOf(final float buttonsLeft, final float left, final float gap, final float usual,
			final float least) {
		return Float.isNaN(buttonsLeft) ? usual : Math.min(usual, Math.max(buttonsLeft - gap - left, least));
	}

	/** As wide as on the original, less where the round buttons of the Hero Arena stand closer to the stick. */
	private float messageWidth() {
		return widthLeftOf(this.ui.arenaButtonsLeft(messagesBottom()), messagesLeft() + this.gameMessageShift,
				GameUI.convertX(this.ui.uiViewport, GAME_MESSAGE_BUTTON_GAP),
				GameUI.convertX(this.ui.uiViewport, GAME_MESSAGE_WIDTH),
				GameUI.convertX(this.ui.uiViewport, GAME_MESSAGE_LEAST_WIDTH));
	}

	/** The screen has another shape: what is on it now goes between the stick and the round buttons where they are now. */
	void followScreen() {
		if ((this.errorMessageFrame != null) && this.errorMessageFrame.isVisible()) {
			placeErrorMessage(this.ui.arenaStickRight(errorsLeft(), errorsBottom()),
					this.ui.arenaButtonsLeft(errorsBottom()));
		}
		if (this.gameMessages.isEmpty()) {
			return;
		}
		this.gameMessageShift = stickShift();
		final float width = messageWidth();
		for (final GameMessage gameMessage : this.gameMessages) {
			if (!gameMessage.expired && (gameMessage.stringFrame.getAssignedWidth() != width)) {
				gameMessage.stringFrame.setWidth(width);
				this.ui.rootFrame.setText(gameMessage.stringFrame, gameMessage.stringFrame.getText());
				gameMessage.stringFrame.setHeight(gameMessage.stringFrame.getPredictedViewportHeight());
				gameMessage.lines = lines(gameMessage.stringFrame);
			}
		}
		layoutGameMessages();
	}

	private static int lines(final StringFrame message) {
		return Math.max(1, Math.round(message.getAssignedHeight() / message.getLineSpacing()));
	}

	private void layoutGameMessages() {
		final float left = GameUI.convertX(this.ui.uiViewport,
				GAME_MESSAGE_LEFT + (this.gameMessageOffsetX * GAME_MESSAGE_OFFSET_X_SCALE)) + this.gameMessageShift;
		float bottom = GameUI.convertY(this.ui.uiViewport,
				GAME_MESSAGE_BOTTOM + (this.gameMessageOffsetY * GAME_MESSAGE_OFFSET_Y_SCALE)) + this.gameMessageLift;
		final Iterator<GameMessage> descendingIterator = this.gameMessages.descendingIterator();
		while (descendingIterator.hasNext()) {
			final GameMessage gameMessage = descendingIterator.next();
			if (!gameMessage.expired) {
				final float[] offset = gameMessage.chat ? this.chatMessageOffset : this.unitMessageOffset;
				gameMessage.stringFrame.addAnchor(
						new AnchorDefinition(FramePoint.BOTTOMLEFT, left + offset[0], bottom + offset[1]));
				gameMessage.stringFrame.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
			}
			bottom += gameMessage.stringFrame.getAssignedHeight();
		}
	}

	public void showGameMessage(final String message, final float duration) {
		showGameMessage(message, Color.WHITE, duration, false);
	}

	/** A line of the players' chat, which a map script's chat message frame holds apart from the unit messages. */
	public void showChatMessage(final String message, final float duration) {
		showGameMessage(message, Color.WHITE, duration, true);
	}

	/** The frame of ORIGIN_FRAME_TOP_MSG, where the interface's errors and alerts appear. */
	StringFrame getErrorMessageFrame() {
		return this.errorMessageFrame;
	}

	/**
	 * The frame a map script hides or moves for the unit messages or the chat lines: a place holder at where the
	 * messages stack up, the messages follow its visibility and how far it was moved.
	 */
	UIFrame messageProxy(final boolean chat) {
		final SimpleFrame existing = chat ? this.chatMessageProxy : this.unitMessageProxy;
		if (existing != null) {
			return existing;
		}
		final SimpleFrame proxy = new SimpleFrame(chat ? "ChatMessageOrigin" : "UnitMessageOrigin", this.ui.rootFrame);
		final float left = GameUI.convertX(this.ui.uiViewport, GAME_MESSAGE_LEFT);
		final float bottom = GameUI.convertY(this.ui.uiViewport, chat ? GAME_MESSAGE_BOTTOM : GAME_MESSAGE_AREA_BOTTOM);
		proxy.addSetPoint(new SetPoint(FramePoint.BOTTOMLEFT, this.ui.rootFrame, FramePoint.BOTTOMLEFT,
				left - this.ui.rootFrame.getFramePointX(FramePoint.LEFT),
				bottom - this.ui.rootFrame.getFramePointY(FramePoint.BOTTOM)));
		proxy.setWidth(GameUI.convertX(this.ui.uiViewport, GAME_MESSAGE_WIDTH));
		proxy.setHeight(GameUI.convertY(this.ui.uiViewport, chat ? 0.1f : GAME_MESSAGE_AREA_HEIGHT));
		this.ui.rootFrame.add(proxy);
		proxy.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		if (chat) {
			this.chatMessageProxy = proxy;
			this.chatMessageHome.set(proxy.getRenderBounds());
		}
		else {
			this.unitMessageProxy = proxy;
			this.unitMessageHome.set(proxy.getRenderBounds());
		}
		return proxy;
	}

	/** Follows the message place holders of the script: shown or hidden, and moved from where they were made. */
	private void followMessageProxies() {
		boolean moved = false;
		for (int chat = 0; chat < 2; chat++) {
			final SimpleFrame proxy = chat == 1 ? this.chatMessageProxy : this.unitMessageProxy;
			if (proxy == null) {
				continue;
			}
			proxy.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
			final Rectangle home = chat == 1 ? this.chatMessageHome : this.unitMessageHome;
			final float[] offset = chat == 1 ? this.chatMessageOffset : this.unitMessageOffset;
			final float x = AbstractRenderableFrame.toHudX(proxy, proxy.getRenderBounds().x) - home.x;
			final float y = AbstractRenderableFrame.toHudY(proxy, proxy.getRenderBounds().y) - home.y;
			if ((x != offset[0]) || (y != offset[1])) {
				offset[0] = x;
				offset[1] = y;
				moved = true;
			}
			for (final GameMessage gameMessage : this.gameMessages) {
				if ((gameMessage.chat == (chat == 1)) && !gameMessage.expired) {
					gameMessage.stringFrame.setScriptHidden(!proxy.isVisible());
				}
			}
		}
		if (moved) {
			layoutGameMessages();
		}
	}

	private long gameClock() {
		return (long) this.gameClockMillis;
	}

	/** Called every frame with the game time that passed, 0 while the game is paused. */
	void advanceGameClock(final float gameSeconds) {
		this.gameClockMillis += gameSeconds * 1000.0;
	}

	private void showGameMessage(final String message, final Color color, final float duration,
			final boolean chat) {
		this.ui.messageLog.add(message);
		final GameText text = new GameText(message, color, chat);
		if (this.ui.war3MapViewer.isFastForwarding()) {
			this.skippedMessages.add(text, duration, this.ui.war3MapViewer.getSkipTick());
			return;
		}
		showGameMessage(text, fadeTime(duration, 0));
	}

	/** When a message shown some time ago begins to go. */
	private static long fadeTime(final float duration, final long elapsedMillis) {
		return duration == 0 ? Long.MAX_VALUE
				: (TimeUtils.millis() - elapsedMillis) + (long) (Math.max(0, duration) * 1000);
	}

	private void showGameMessage(final GameText text, final long fadeTime) {
		// The score screen replaces the game screen; messages that come after it are only kept in the log.
		if ((this.ui.scoreScreen != null) && this.ui.scoreScreen.isVisible()) {
			return;
		}
		final StringFrame gameMessagesFrame = this.ui.rootFrame.createStringFrame("SmashGameMessageFrame",
				this.ui.rootFrame, text.color, TextJustify.LEFT, TextJustify.MIDDLE,
				this.worldFrameUnitMessageFontHeight * gameMessageGlyphScale(this.ui.war3MapViewer.isReforgedGraphics()));
		gameMessagesFrame.setLineSpacing(GameUI.convertY(this.ui.uiViewport, this.worldFrameUnitMessageFontHeight));
		this.gameMessageShift = stickShift();
		gameMessagesFrame.setWidth(messageWidth());

		gameMessagesFrame.setFontShadowColor(new Color(0f, 0f, 0f, 0.9f));
		gameMessagesFrame.setFontShadowOffsetX(GameUI.convertX(this.ui.uiViewport, 0.001f));
		gameMessagesFrame.setFontShadowOffsetY(GameUI.convertY(this.ui.uiViewport, -0.001f));

		this.ui.rootFrame.setText(gameMessagesFrame, text.message);
		gameMessagesFrame.setHeight(gameMessagesFrame.getPredictedViewportHeight());
		gameMessagesFrame.setVisible(true);
		gameMessagesFrame.setAlpha(1.0f);

		final long expireTime = fadeTime == Long.MAX_VALUE ? Long.MAX_VALUE : fadeTime + GAME_MESSAGE_FADE_MILLIS;
		this.gameMessages.addLast(
				new GameMessage(gameMessagesFrame, lines(gameMessagesFrame), fadeTime, expireTime, text.chat, text.color));
		int shownLines = 0;
		final Iterator<GameMessage> descendingIterator = this.gameMessages.descendingIterator();
		while (descendingIterator.hasNext()) {
			final GameMessage gameMessage = descendingIterator.next();
			shownLines += gameMessage.lines;
			if (shownLines > GAME_MESSAGE_MAX_LINES) {
				removeGameMessage(gameMessage);
				descendingIterator.remove();
			}
		}
		layoutGameMessages();
	}

	void captureMessages(final SavedInterfaceState state) {
		final long now = TimeUtils.millis();
		state.messageOffsetX = this.gameMessageOffsetX;
		state.messageOffsetY = this.gameMessageOffsetY;
		state.messageLog = this.ui.messageLog.capture();
		state.messages = new ArrayList<>();
		for (final GameMessage gameMessage : this.gameMessages) {
			// One that is gone still holds its place under the others.
			state.messages.add(savedMessage(gameMessage.stringFrame.getText(), gameMessage.color, gameMessage.chat,
					gameMessage.fadeTime == Long.MAX_VALUE ? SavedMessage.STAYS : gameMessage.fadeTime - now));
		}
		state.heroDeaths = new ArrayList<>();
		for (final PendingHeroDeath death : this.pendingHeroDeaths) {
			final SavedMessage saved = savedMessage(death.message, Color.WHITE, false, death.dueMillis - gameClock());
			saved.soundField = death.soundField;
			state.heroDeaths.add(saved);
		}
		state.errorMessage = this.targetPromptShown || (now > this.lastErrorMessageExpireTime) ? null
				: savedMessage(this.errorMessageFrame.getText(), Color.WHITE, false, this.lastErrorMessageFadeTime - now);
	}

	private static SavedMessage savedMessage(final String text, final Color color, final boolean chat,
			final long restMillis) {
		final SavedMessage saved = new SavedMessage();
		saved.text = text;
		saved.color = Color.rgba8888(color);
		saved.chat = chat;
		saved.restMillis = restMillis;
		return saved;
	}

	void restoreMessages(final SavedInterfaceState state) {
		if (state.messages == null) {
			return;
		}
		final long now = TimeUtils.millis();
		this.gameMessageOffsetX = state.messageOffsetX;
		this.gameMessageOffsetY = state.messageOffsetY;
		if (state.messageLog != null) {
			this.ui.messageLog.restore(state.messageLog);
		}
		for (final SavedMessage saved : state.messages) {
			if (state.messageLog == null) {
				this.ui.messageLog.add(saved.text);
			}
			showGameMessage(new GameText(saved.text, new Color(saved.color), saved.chat),
					saved.restMillis == SavedMessage.STAYS ? Long.MAX_VALUE : now + saved.restMillis);
		}
		for (final SavedMessage saved : state.heroDeaths) {
			this.pendingHeroDeaths.addLast(
					new PendingHeroDeath(gameClock() + saved.restMillis, saved.text, saved.soundField));
		}
		if (state.errorMessage != null) {
			showErrorLine(state.errorMessage.text, now + state.errorMessage.restMillis);
		}
	}

	private void removeGameMessage(final GameMessage gameMessage) {
		if (!gameMessage.expired) {
			gameMessage.expired = true;
			this.ui.rootFrame.remove(gameMessage.stringFrame);
		}
	}

	/**
	 * A hero of the local player or of an ally died: as on 1.29, a second of game time later "<name> the <class>
	 * (level N) has fallen." in the wording of the local player's race, the name in the owner's color, with the
	 * race's hero death sound, or its ally hero death sound for an ally's hero. A paused game holds the message
	 * back; once shown, it fades in real time like any other message.
	 */
	void heroDied(final CUnit hero) {
		if ((hero.getHeroData() == null) || hero.isHideHeroDeathMsg()) {
			return;
		}
		final int localPlayerIndex = this.ui.war3MapViewer.getLocalPlayerIndex();
		final CPlayer owner = this.ui.war3MapViewer.simulation.getPlayer(hero.getPlayerIndex());
		final boolean own = hero.getPlayerIndex() == localPlayerIndex;
		if (!own && ((owner == null) || (localPlayerIndex < 0) || !isHeroDeathAlly(owner, localPlayerIndex))) {
			return;
		}
		final String format = this.ui.rootFrame.getErrorString("Herodeath");
		final String name = "|cff" + MeleeChat.playerTextHex(owner.getColor()) + hero.getHeroData().getProperName()
				+ "|r";
		final String message = (format == null) || format.isEmpty() ? null
				: format.replaceFirst("%s", Matcher.quoteReplacement(name))
						.replaceFirst("%s", Matcher.quoteReplacement(hero.getUnitType().getName()))
						.replaceFirst("%d", Integer.toString(hero.getHeroData().getHeroLevel()));
		// What is shown was read from the hero above, where the death happened; only the queue of messages is the
		// interface's.
		final String sound = own ? "HeroDiesSound" : "AllyHeroDiesSound";
		this.ui.afterSimulation(() -> {
			if (this.ui.war3MapViewer.isFastForwarding()) {
				if (message != null) {
					this.ui.messageLog.add(message);
					this.skippedMessages.add(new GameText(message, Color.WHITE, false), HERO_DEATH_MESSAGE_SECONDS,
							this.ui.war3MapViewer.getSkipTick() + HERO_DEATH_MESSAGE_DELAY_STEPS);
				}
				return;
			}
			this.pendingHeroDeaths
					.addLast(new PendingHeroDeath(gameClock() + HERO_DEATH_MESSAGE_DELAY_MILLIS, message, sound));
		});
	}

	/** Measured on 1.29: an ally answering calls for help gives the message; passive or shared vision alone not. */
	private boolean isHeroDeathAlly(final CPlayer owner, final int localPlayerIndex) {
		final CPlayer local = this.ui.war3MapViewer.simulation.getPlayer(localPlayerIndex);
		return owner.hasAlliance(localPlayerIndex, CAllianceType.PASSIVE)
				&& local.hasAlliance(owner.getId(), CAllianceType.PASSIVE)
				&& owner.hasAlliance(localPlayerIndex, CAllianceType.HELP_RESPONSE);
	}

	/**
	 * Listens to every other player for it giving the local player shared control of its units or taking it away.
	 * Again after a load, since the listeners are not part of a saved game.
	 */
	void watchSharedControl() {
		final List<CPlayer> players = this.ui.war3MapViewer.simulation.getPlayers();
		if ((this.sharedControlWatchers == null) || (this.sharedControlWatchers.length != players.size())) {
			this.sharedControlWatchers = new SharedControlWatcher[players.size()];
		}
		final int localPlayerIndex = this.ui.war3MapViewer.getLocalPlayerIndex();
		for (int i = 0; i < players.size(); i++) {
			if (i != localPlayerIndex) {
				if (this.sharedControlWatchers[i] == null) {
					this.sharedControlWatchers[i] = new SharedControlWatcher(i);
				}
				players.get(i).addStateListener(this.sharedControlWatchers[i]);
			}
		}
	}

	/** As on 1.29, the owner's name in its player color. */
	private void sharedControlChanged(final int ownerIndex, final boolean granted) {
		final String format = this.ui.rootFrame.getErrorString(granted ? "Controlgranted" : "Controlrevoked");
		if ((format == null) || format.isEmpty()) {
			return;
		}
		final CPlayer owner = this.ui.war3MapViewer.simulation.getPlayer(ownerIndex);
		final String name = "|cff" + MeleeChat.playerTextHex(owner.getColor()) + owner.getName() + "|r";
		final String message = format.replaceFirst("%s", Matcher.quoteReplacement(name));
		// told by the simulation: the message is laid out by the interface
		this.ui.afterSimulation(() -> showGameMessage(message, SHARED_CONTROL_MESSAGE_COLOR,
				SHARED_CONTROL_MESSAGE_SECONDS, false));
	}

	private final class SharedControlWatcher implements CPlayerStateListener {
		private final int playerIndex;

		private SharedControlWatcher(final int playerIndex) {
			this.playerIndex = playerIndex;
		}

		@Override
		public void allianceChanged(final int otherPlayerIndex, final CAllianceType allianceType,
				final boolean value) {
			// Full shared control alone gives no message.
			if ((allianceType == CAllianceType.SHARED_CONTROL)
					&& (otherPlayerIndex == MeleeUIMessages.this.ui.war3MapViewer.getLocalPlayerIndex())) {
				sharedControlChanged(this.playerIndex, value);
			}
		}

		@Override
		public void goldChanged() {
		}

		@Override
		public void lumberChanged() {
		}

		@Override
		public void foodChanged() {
		}

		@Override
		public void upkeepChanged() {
		}

		@Override
		public void heroDeath() {
		}

		@Override
		public void heroTokensChanged() {
		}
	}

	private void showPendingHeroDeaths() {
		final long now = gameClock();
		while (!this.pendingHeroDeaths.isEmpty() && (now >= this.pendingHeroDeaths.getFirst().dueMillis)) {
			final PendingHeroDeath death = this.pendingHeroDeaths.removeFirst();
			if (death.message != null) {
				showGameMessage(death.message, HERO_DEATH_MESSAGE_SECONDS);
			}
			if (this.ui.rootFrame.hasSkinField(death.soundField)) {
				final UnitSound sound = this.ui.war3MapViewer.getUiSounds()
						.getSound(this.ui.rootFrame.getSkinField(death.soundField));
				if (sound != null) {
					sound.play(this.ui.uiScene.audioContext, 0, 0, 0);
				}
			}
		}
	}

	private static final class PendingHeroDeath {
		private final long dueMillis;
		private final String message;
		private final String soundField;

		private PendingHeroDeath(final long dueMillis, final String message, final String soundField) {
			this.dueMillis = dueMillis;
			this.message = message;
			this.soundField = soundField;
		}
	}

	public void showUpgradeCompleteAlert(final int playerIndex, final War3ID queuedRawcode, final int level) {
		if (this.ui.war3MapViewer.isViewedPlayer(playerIndex)) {
			String upgradeName;
			final CUpgradeType upgradeType = this.ui.war3MapViewer.simulation.getUpgradeData().getType(queuedRawcode);
			if (upgradeType != null) {
				final UpgradeLevel upgradeLevel = upgradeType.getLevel(level - 1);
				if (upgradeLevel != null) {
					upgradeName = upgradeLevel.getName();
				}
				else {
					upgradeName = "NOTEXTERN Unknown Level " + level + " for '" + queuedRawcode + "'";
				}
			}
			else {
				upgradeName = "NOTEXTERN Unknown ('" + queuedRawcode + "')";
			}
			showErrorLine(
					this.ui.rootFrame.getTemplates().getDecoratedString("COLON_COMPLETED") + upgradeName);
			if (!this.ui.war3MapViewer.isFastForwarding()) {
				this.ui.war3MapViewer.getUiSounds().getSound(this.ui.rootFrame.getSkinField("ResearchComplete"))
						.play(this.ui.uiScene.audioContext, 0, 0, 0);
			}
		}
	}

	public void showStructureCompleteAlert(final int playerIndex, final War3ID typeId) {
		if (this.ui.war3MapViewer.isViewedPlayer(playerIndex)) {
			final CUnitType type = this.ui.war3MapViewer.simulation.getUnitData().getUnitType(typeId);
			if (type != null) {
				showErrorLine(
						this.ui.rootFrame.getTemplates().getDecoratedString("COLON_COMPLETED") + type.getName());
			}
		}
	}

	/** While a command waits for its target the line asks for one; it leaves with the wait. */
	private void followTargetPrompt() {
		final boolean aiming = asksForTarget(this.ui.activeCommand, this.ui.draggingItem != null,
				(this.ui.arenaHud != null) && this.ui.arenaHud.aimsCast());
		if (aiming == this.targetAsked) {
			return;
		}
		this.targetAsked = aiming;
		if (aiming) {
			showErrorLine(this.ui.rootFrame.getTemplates().getDecoratedString("SELECTTARGET"),
					TimeUtils.millis() + WORLD_FRAME_MESSAGE_FADEOUT_MILLIS);
			this.targetPromptShown = true;
			this.lastErrorMessageFadeTime = Long.MAX_VALUE;
			this.lastErrorMessageExpireTime = Long.MAX_VALUE;
		}
		else if (this.targetPromptShown) {
			this.targetPromptShown = false;
			this.lastErrorMessageExpireTime = 0;
		}
	}

	/** A building being placed and an item being moved show no prompt, nor does a cast aimed by a held button. */
	static boolean asksForTarget(final CAbilityView command, final boolean movingItem, final boolean aimedByHand) {
		return (command != null) && !movingItem && !aimedByHand && !(command instanceof AbstractCAbilityBuild);
	}

	void updateMessages(final long currentMillis) {
		showPendingHeroDeaths();
		followTargetPrompt();
		this.ui.messageLog.update();
		followMessageProxies();
		if (currentMillis > this.lastErrorMessageExpireTime) {
			this.errorMessageFrame.setVisible(false);
		}
		else if (currentMillis > this.lastErrorMessageFadeTime) {
			final float fadeAlpha = (this.lastErrorMessageExpireTime - currentMillis)
					/ (float) WORLD_FRAME_MESSAGE_FADE_DURATION;
			this.errorMessageFrame.setAlpha(fadeAlpha);
		}
		for (final GameMessage gameMessage : this.gameMessages) {
			if (gameMessage.expired) {
				continue;
			}
			if (currentMillis > gameMessage.expireTime) {
				removeGameMessage(gameMessage);
			}
			else if (currentMillis > gameMessage.fadeTime) {
				gameMessage.stringFrame
						.setAlpha((gameMessage.expireTime - currentMillis) / (float) GAME_MESSAGE_FADE_MILLIS);
			}
		}
		// Faded out messages above every shown one hold no place any more.
		while (!this.gameMessages.isEmpty() && this.gameMessages.getFirst().expired) {
			this.gameMessages.removeFirst();
		}
	}

	/**
	 * A script dialog hotkey is a Windows virtual key code ('C' is the C key; 'c' is no key). As in 1.29, only the
	 * dialog shown last takes it, not even an earlier one still shown once that one is hidden, and of its buttons
	 * sharing the key the one added last.
	 */
	boolean pressScriptDialogHotkey(final int keycode) {
		if (keycode == Input.Keys.UNKNOWN) {
			return false;
		}
		CScriptDialog shown = null;
		for (final CScriptDialog dialog : this.ui.scriptDialogs) {
			if ((shown == null) || (dialog.getShownOrder() > shown.getShownOrder())) {
				shown = dialog;
			}
		}
		if ((shown == null) || !shown.isVisible()) {
			return false;
		}
		final List<CScriptDialogButton> buttons = shown.getButtons();
		for (int i = buttons.size() - 1; i >= 0; i--) {
			final CScriptDialogButton button = buttons.get(i);
			if ((MeleeUIInput.virtualKeyToKeycode(button.getHotkey()) == keycode)
					&& (button.getButtonFrame() != null)) {
				button.getButtonFrame().onClick(Input.Buttons.LEFT);
				return true;
			}
		}
		return false;
	}

	/** The frames of the leaderboard exist before one is shown, for a script that asks for them by name. */
	void ensureLeaderboardFrames() {
		if (this.leaderboardFrame == null) {
			createLeaderboardFrames();
			this.leaderboardFrame.setVisible(false);
			this.leaderboardLabels.setVisible(false);
			this.leaderboardValues.setVisible(false);
		}
	}

	private void createLeaderboardFrames() {
		final UIFrame previous = this.ui.enterBoardLayer();
		try {
			this.leaderboardFrame = this.ui.rootFrame.createFrame("Leaderboard", this.ui.rootFrame, 0, 0);
			this.leaderboardTitle = (StringFrame) this.ui.rootFrame.getFrameByName("LeaderboardTitle", 0);
			final UIFrame backdrop = this.ui.rootFrame.getFrameByName("LeaderboardBackdrop", 0);
			this.leaderboardLabels = this.ui.rootFrame.createStringFrame("SmashLeaderboardLabels", backdrop,
					Color.WHITE, TextJustify.LEFT, TextJustify.TOP, LEADERBOARD_FONT_HEIGHT);
			this.leaderboardLabels.addSetPoint(new SetPoint(FramePoint.TOPLEFT, backdrop, FramePoint.TOPLEFT,
					GameUI.convertX(this.ui.uiViewport, LEADERBOARD_INSET_X),
					GameUI.convertY(this.ui.uiViewport, -LEADERBOARD_ROWS_TOP)));
			this.leaderboardLabels.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, backdrop, FramePoint.BOTTOMRIGHT,
					GameUI.convertX(this.ui.uiViewport, -LEADERBOARD_INSET_X), 0));
			this.leaderboardValues = this.ui.rootFrame.createStringFrame("SmashLeaderboardValues", backdrop,
					Color.WHITE, TextJustify.RIGHT, TextJustify.TOP, LEADERBOARD_FONT_HEIGHT);
			this.leaderboardValues.addSetPoint(new SetPoint(FramePoint.TOPLEFT, backdrop, FramePoint.TOPLEFT,
					GameUI.convertX(this.ui.uiViewport, LEADERBOARD_INSET_X),
					GameUI.convertY(this.ui.uiViewport, -LEADERBOARD_ROWS_TOP)));
			this.leaderboardValues.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, backdrop, FramePoint.BOTTOMRIGHT,
					GameUI.convertX(this.ui.uiViewport, -LEADERBOARD_INSET_X), 0));
			this.leaderboardLabels.setLineSpacing(GameUI.convertY(this.ui.uiViewport, LEADERBOARD_ROW_HEIGHT));
			this.leaderboardValues.setLineSpacing(GameUI.convertY(this.ui.uiViewport, LEADERBOARD_ROW_HEIGHT));
			// The title is drawn in the font of the rows, left aligned from its point.
			this.leaderboardTitle.setFrameFont(this.leaderboardLabels.getFrameFont());
			this.leaderboardTitle.setJustifyH(TextJustify.LEFT);
			this.leaderboardFrame.setWidth(GameUI.convertX(this.ui.uiViewport, LEADERBOARD_WIDTH));
			this.ui.leaderboardSlot = -1;
		}
		finally {
			this.ui.leaveBoardLayer(previous);
		}
	}

	public void setLeaderboard(final CLeaderboard leaderboard) {
		this.shownLeaderboard = leaderboard;
		if (this.leaderboardFrame == null) {
			if (leaderboard == null) {
				return;
			}
			createLeaderboardFrames();
		}
		showLeaderboard();
		if (leaderboard != null) {
			refreshLeaderboardHeld();
		}
	}

	CLeaderboard getLeaderboard() {
		return this.shownLeaderboard;
	}

	void hideLeaderboard(final CLeaderboard leaderboard) {
		if (this.shownLeaderboard == leaderboard) {
			setLeaderboard(null);
		}
	}

	/** A cinematic hides the board from its start on, also while the rest of the interface still fades out. */
	private void showLeaderboard() {
		final boolean shown = (this.shownLeaderboard != null) && this.ui.cinematics.isInterfaceShown();
		// The rows' own visibility is the game's alone: a script hides the board by the name of its frame.
		if (this.leaderboardLabels.isShownByGame() != shown) {
			this.leaderboardFrame.setVisible(shown);
			this.leaderboardLabels.setVisible(shown);
			this.leaderboardValues.setVisible(shown);
		}
	}

	/** Every frame: the items are changed by the simulation thread, so a changed board is drawn again from there. */
	void updateLeaderboard() {
		final CLeaderboard board = this.shownLeaderboard;
		if ((board != null) && (board.getVersion() != this.leaderboardVersion)) {
			refreshLeaderboardHeld();
		}
	}

	/** Draws the board between two steps, with the version it was read at. */
	private void refreshLeaderboardHeld() {
		this.ui.war3MapViewer.whileSimulationHeld(() -> {
			final CLeaderboard board = this.shownLeaderboard;
			if (board != null) {
				this.leaderboardVersion = board.getVersion();
			}
			refreshLeaderboard();
		});
	}

	/**
	 * The leaderboard is an edit box styled panel under the shown timer dialogs: the label centered on top, then one
	 * row per item with its label on the left and its value on the right, both in the item's player color unless the
	 * map sets other colors (1.29).
	 */
	private void refreshLeaderboard() {
		final CLeaderboard board = this.shownLeaderboard;
		if ((board == null) || (this.leaderboardFrame == null)) {
			return;
		}
		// Measured on 1.29: an empty title takes no line, the rows start where it would be (the Human08 board).
		final boolean titled = board.isShowLabel() && (board.getLabel() != null) && !board.getLabel().isEmpty();
		final float unit = GameUI.convertX(this.ui.uiViewport, 1f);
		this.leaderboardCuts.beginLayout();
		this.leaderboardWidths.beginLayout();
		float valuesWidth = 0;
		for (final CLeaderboard.Item item : board.getItems()) {
			if (board.isShowValues() && item.showValue) {
				valuesWidth = Math.max(valuesWidth,
						this.leaderboardWidths.get(Integer.toString(item.value), this.leaderboardValues.getFrameFont(), 0,
								value -> leaderboardTextWidth(this.leaderboardValues, value, Float.MAX_VALUE)) / unit);
			}
		}
		final String title = titled ? fitLeaderboardText(this.leaderboardTitle,
				CTimerDialog.withoutTrailingSpaces(board.getLabel()),
				(LEADERBOARD_WIDTH - LEADERBOARD_TITLE_LEFT) + LEADERBOARD_TITLE_OVERHANG) : "";
		this.leaderboardTitle.setVisible(!title.isEmpty());
		this.ui.rootFrame.setText(this.leaderboardTitle, title);
		// Measured on 1.29: with no value beside them the labels have the whole width.
		final float labelSpace = LEADERBOARD_WIDTH - (2 * LEADERBOARD_INSET_X)
				- (valuesWidth > 0 ? valuesWidth + LEADERBOARD_VALUE_GAP : 0);
		final StringBuilder labels = new StringBuilder();
		final StringBuilder values = new StringBuilder();
		for (final CLeaderboard.Item item : board.getItems()) {
			if (labels.length() > 0) {
				labels.append('\n');
				values.append('\n');
			}
			final String label = fitLeaderboardText(this.leaderboardLabels, item.label, labelSpace);
			// A row with nothing in it still takes its line.
			if (board.isShowNames() && item.showLabel && !label.isEmpty()) {
				appendLeaderboardText(labels, label,
						leaderboardColor(item.labelColorSet, item.labelColor, board.isLabelColorSet(),
								board.getLabelColor(), item.playerIndex));
			}
			else {
				labels.append(' ');
			}
			if (board.isShowValues() && item.showValue) {
				appendLeaderboardText(values, Integer.toString(item.value),
						leaderboardColor(item.valueColorSet, item.valueColor, board.isValueColorSet(),
								board.getValueColor(), item.playerIndex));
			}
			else {
				values.append(' ');
			}
		}
		final int rows = Math.max(board.getItemCount(), board.getSizeByItemCount());
		final float rowsTop = titled ? LEADERBOARD_ROWS_TOP : LEADERBOARD_TITLE_TOP;
		this.leaderboardLabels.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.leaderboardLabels.getParent(),
				FramePoint.TOPLEFT, GameUI.convertX(this.ui.uiViewport, LEADERBOARD_INSET_X),
				GameUI.convertY(this.ui.uiViewport, -rowsTop)));
		this.leaderboardValues.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.leaderboardValues.getParent(),
				FramePoint.TOPLEFT, GameUI.convertX(this.ui.uiViewport, LEADERBOARD_INSET_X),
				GameUI.convertY(this.ui.uiViewport, -rowsTop)));
		// a different height is fitted to the room again
		this.ui.leaderboardSlot = -1;
		this.leaderboardRowsHeight = rows * LEADERBOARD_ROW_HEIGHT;
		this.leaderboardRest = (titled ? LEADERBOARD_ROWS_TOP : LEADERBOARD_UNTITLED_HEIGHT_TOP)
				+ LEADERBOARD_BOTTOM_INSET;
		this.leaderboardNeeds = GameUI.convertY(this.ui.uiViewport, this.leaderboardRowsHeight + this.leaderboardRest
				+ this.ui.consoleTop() + LEADERBOARD_UNDER_BOARD_GAP);
		this.leaderboardFrame.setHeight(GameUI.convertY(this.ui.uiViewport,
				(this.leaderboardRowsHeight * this.leaderboardRowShare) + this.leaderboardRest));
		this.leaderboardFrame.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		this.leaderboardLabels.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		this.leaderboardValues.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		this.ui.rootFrame.setText(this.leaderboardLabels, labels.toString());
		this.ui.rootFrame.setText(this.leaderboardValues, values.toString());
	}

	/** Rows that a larger interface leaves too little room for above the console are drawn smaller. */
	private void fitLeaderboardRows(final float top) {
		final float room = this.ui.isLargerInterface()
				? GameUI.unconvertY(this.ui.uiViewport, this.ui.rootFrame.getFramePointY(FramePoint.TOP) + top)
						- this.leaderboardRest - this.ui.consoleTop()
				: Float.NaN;
		final float share = MeleeUIMultiboard.rowShare(this.leaderboardRowsHeight, room);
		if (share == this.leaderboardRowShare) {
			return;
		}
		this.leaderboardRowShare = share;
		for (final StringFrame text : new StringFrame[] { this.leaderboardLabels, this.leaderboardValues }) {
			text.setFrameFont(this.ui.rootFrame.generateFont(LEADERBOARD_FONT_HEIGHT * share));
			text.setLineSpacing(GameUI.convertY(this.ui.uiViewport, LEADERBOARD_ROW_HEIGHT * share));
		}
		refreshLeaderboardHeld();
	}

	/**
	 * The width the original draws the text with, in the font of the frame; color codes take no room. Of a text far
	 * wider than {@code enough} only as much is measured as shows that it is.
	 */
	private float leaderboardTextWidth(final StringFrame frame, final String text, final float enough) {
		final GlyphLayout layout = this.ui.rootFrame.getGlyphLayout();
		final String shown = ColorCodedText.withoutCodes(text);
		float total = 0;
		float previous = 0;
		for (int end = 1; (end <= shown.length()) && (total <= enough); end++) {
			layout.setText(frame.getFrameFont(), shown.substring(0, end));
			total += (layout.width - previous)
					* (Character.isDigit(shown.charAt(end - 1)) ? LEADERBOARD_DIGIT_SCALE : 1);
			previous = layout.width;
		}
		return total;
	}

	/** One line cut to the width: at a word when one fits, else at a letter; nothing when no letter fits. */
	private String fitLeaderboardText(final StringFrame frame, final String text, final float width) {
		final float unit = GameUI.convertX(this.ui.uiViewport, 1f);
		return this.leaderboardCuts.get(text, frame.getFrameFont(), width, whole -> LineCut.cut(whole,
				line -> (leaderboardTextWidth(frame, line, 2 * Math.max(0, width) * unit) / unit) <= width));
	}

	private static void appendLeaderboardText(final StringBuilder text, final String value, final int rgba) {
		text.append("|c");
		final int argb = Integer.rotateRight(rgba, 8);
		for (int shift = 28; shift >= 0; shift -= 4) {
			text.append(Character.forDigit((argb >>> shift) & 0xF, 16));
		}
		text.append(value).append("|r");
	}

	private int leaderboardColor(final boolean itemColorSet, final int itemColor, final boolean boardColorSet,
			final int boardColor, final int playerIndex) {
		if (itemColorSet) {
			return itemColor;
		}
		if (boardColorSet) {
			return boardColor;
		}
		if (playerIndex >= 0) {
			final CPlayer player = this.ui.war3MapViewer.simulation.getPlayer(playerIndex);
			if (player != null) {
				return MeleeChat.playerTextColorRgba(player.getColor());
			}
		}
		return 0xFFFFFFFF;
	}

	public void removeTimerDialog(final CTimerDialog dialog) {
		this.ui.timerDialogs.remove(dialog);
		this.ui.timerDialogSlots.remove(dialog.getFrame());
		this.ui.rootFrame.remove(dialog.getFrame());
	}

	/** The windows a save keeps: one the script destroyed may still wait here for its removal to be played. */
	static List<CTimerDialog> keptTimerDialogs(final List<CTimerDialog> dialogs) {
		final List<CTimerDialog> kept = new ArrayList<>(dialogs);
		kept.removeIf(CTimerDialog::isDestroyed);
		return kept;
	}

	/**
	 * Shown timer dialogs form a row under the upper bar from the top right corner of the screen (not of the 4:3
	 * area) to the left, the oldest on the right (1.29).
	 */
	private float arenaDropShown;
	private final float[] arenaSpot = new float[3];

	/** The space kept between the Hero Arena bar and a board, in design units. */
	private static final float ARENA_BOARD_GAP = 0.004f;

	/**
	 * Where the multiboard's top goes under the Hero Arena scheme, the board standing on the right edge: level with the
	 * heroes' bar while it fits right of the enemy heroes, else below the bar so that it never covers a hero or the score.
	 *
	 * @param barTop the top of the bar
	 * @param barBottom the bottom of the bar
	 * @param gapY the space kept under the bar
	 * @param enemyRight the right edge of the enemy heroes
	 * @param gapX the space kept between the enemy heroes and the board
	 * @param boardRight the right edge of the board
	 * @param boardWidth the width of the board
	 */
	static float arenaBoardTop(final float barTop, final float barBottom, final float gapY, final float enemyRight,
			final float gapX, final float boardRight, final float boardWidth) {
		return (boardRight - boardWidth) >= (enemyRight + gapX) ? barTop : barBottom - gapY;
	}

	/** How far the top right corner's frames go down to clear the Hero Arena bar, in viewport units; 0 without it. */
	private float arenaDrop() {
		final float bottom = this.ui.arenaBarBottom();
		if (Float.isNaN(bottom)) {
			return 0;
		}
		final float usualTop = this.ui.rootFrame.getFramePointY(FramePoint.TOP)
				+ GameUI.convertY(this.ui.uiViewport, MULTIBOARD_TOP);
		return Math.max(0, usualTop - (bottom - GameUI.convertY(this.ui.uiViewport, 0.004f)));
	}

	void layoutTimerDialogs() {
		final float screenLeft = ((this.ui.uiViewport.getMinWorldWidth() - this.ui.uiViewport.getWorldWidth()) / 2)
				+ HudScreen.side(this.ui.uiViewport);
		float screenRight = GameUI.convertX(this.ui.uiViewport, TIMER_DIALOG_RIGHT) - Math.min(0, screenLeft);
		// Without timer dialogs a multiboard hangs from the top right corner of the 4:3 area instead.
		float boardRight = 0;
		// The control group buttons take the right screen edge, so the boards go beside them, and under the touch scheme
		// the timers too. With mouse and keyboard the timers and a leaderboard have the corner and the buttons start
		// below them.
		float besideGroups = screenRight;
		final ControlGroupBar groupBar = this.ui.groups.getControlGroupBar();
		if (groupBar != null) {
			final float groupBarLeft = groupBar.columnLeft() - this.ui.rootFrame.getFramePointX(FramePoint.RIGHT);
			besideGroups = Math.min(screenRight, groupBarLeft);
			boardRight = Math.min(boardRight, groupBarLeft);
			if (TouchInputRouter.isActive()) {
				screenRight = besideGroups;
			}
		}
		if ((screenRight != this.timerDialogRight) || (besideGroups != this.boardsRight)) {
			this.timerDialogRight = screenRight;
			this.boardsRight = besideGroups;
			this.ui.timerDialogSlots.clear();
			this.ui.leaderboardSlot = -1;
		}
		// Under the Hero Arena scheme the heroes of the teams take the top edge, so what hangs there goes below, and
		// the multiboard takes the room right of the enemy heroes.
		final boolean boardBeside = this.ui.arenaBoardSpot(this.arenaSpot);
		final float usualTimerTop = this.ui.rootFrame.getFramePointY(FramePoint.TOP)
				+ GameUI.convertY(this.ui.uiViewport, TIMER_DIALOG_TOP);
		if (boardBeside) {
			final float edgeRight = GameUI.convertX(this.ui.uiViewport, TIMER_DIALOG_RIGHT) - Math.min(0, screenLeft);
			final float boardTop = arenaBoardTop(this.arenaSpot[0], this.arenaSpot[2],
					GameUI.convertY(this.ui.uiViewport, ARENA_BOARD_GAP), this.arenaSpot[1],
					GameUI.convertX(this.ui.uiViewport, ARENA_BOARD_GAP),
					this.ui.rootFrame.getFramePointX(FramePoint.RIGHT) + edgeRight, this.ui.multiboard.getWidth());
			this.ui.multiboard.anchor(edgeRight, boardTop - this.ui.rootFrame.getFramePointY(FramePoint.TOP));
		}
		float drop = arenaDrop();
		if (boardBeside && this.ui.multiboard.isShowing()) {
			drop = Math.max(drop, usualTimerTop
					- (this.ui.multiboard.getBottom() - GameUI.convertY(this.ui.uiViewport, 0.004f)));
		}
		if (drop != this.arenaDropShown) {
			this.arenaDropShown = drop;
			this.ui.timerDialogSlots.clear();
			this.ui.leaderboardSlot = -1;
		}
		final float top = GameUI.convertY(this.ui.uiViewport, TIMER_DIALOG_TOP) - drop;
		float right = screenRight;
		int slot = 0;
		int timerRows = 0;
		float timersBottom = Float.MAX_VALUE;
		for (final CTimerDialog dialog : this.ui.timerDialogs) {
			final UIFrame frame = dialog.getFrame();
			if (!dialog.isVisible()) {
				continue;
			}
			final float width = ((AbstractRenderableFrame) frame).getAssignedWidth();
			// One that has no room left on the screen starts another row.
			if ((timerRows == 0) || (((this.ui.rootFrame.getFramePointX(FramePoint.RIGHT) + right) - width) < screenLeft)) {
				timerRows++;
				right = screenRight;
			}
			final Integer placed = this.ui.timerDialogSlots.get(frame);
			if ((placed == null) || (placed != slot)) {
				this.ui.timerDialogSlots.put(frame, slot);
				frame.addAnchor(new AnchorDefinition(FramePoint.TOPRIGHT, right,
						top - GameUI.convertY(this.ui.uiViewport, (timerRows - 1) * TIMER_DIALOG_STEP)));
				frame.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
			}
			right -= width + GameUI.convertX(this.ui.uiViewport, TIMER_DIALOG_GAP);
			timersBottom = this.ui.rootFrame.getFramePointY(FramePoint.TOP) + top
					- GameUI.convertY(this.ui.uiViewport, ((timerRows - 1) * TIMER_DIALOG_STEP) + TIMER_DIALOG_GAP)
					- ((AbstractRenderableFrame) frame).getAssignedHeight();
			slot++;
		}
		// The leaderboard takes the place under the row of shown timer dialogs, right aligned with it. Under a shown
		// multiboard it hangs below the board, right aligned with it (Reforged shows both; 1.29 hid the leaderboard
		// under a script multiboard).
		final int leaderboardRow = timerRows;
		if (boardBeside) {
			// The board stands beside the heroes; the timers and the leaderboard go below it.
		}
		else if (slot == 0) {
			this.ui.multiboard.anchor(boardRight, GameUI.convertY(this.ui.uiViewport, MULTIBOARD_TOP) - drop);
		}
		else {
			this.ui.multiboard.anchor(besideGroups,
					GameUI.convertY(this.ui.uiViewport, TIMER_DIALOG_TOP - (leaderboardRow * TIMER_DIALOG_STEP)) - drop);
		}
		final boolean underBoard = this.ui.multiboard.isShowing() && !boardBeside;
		if (this.leaderboardFrame != null) {
			showLeaderboard();
		}
		final ControlGroupBar cornerBar = TouchInputRouter.isActive() ? null : groupBar;
		if (cornerBar != null) {
			cornerBar.keepUnder(timersBottom);
		}
		if (this.leaderboardFrame == null) {
			return;
		}
		float leaderboardRight;
		float leaderboardTop;
		if (underBoard) {
			leaderboardRight = this.ui.multiboard.getAnchorRight();
			final float boardBottom = this.ui.multiboard.getBottom();
			leaderboardTop = (boardBottom - this.ui.rootFrame.getFramePointY(FramePoint.TOP))
					- GameUI.convertY(this.ui.uiViewport, LEADERBOARD_UNDER_BOARD_GAP);
			if (boardBottom < this.leaderboardNeeds) {
				final float besideRight = leaderboardRight - this.ui.multiboard.getWidth()
						- GameUI.convertX(this.ui.uiViewport, LEADERBOARD_UNDER_BOARD_GAP);
				if (((this.ui.rootFrame.getFramePointX(FramePoint.RIGHT) + besideRight)
						- this.leaderboardFrame.getAssignedWidth()) >= screenLeft) {
					// Under the board it would reach under the console, so it hangs beside it.
					leaderboardRight = besideRight;
					leaderboardTop = this.ui.multiboard.getAnchorTop();
				}
			}
		}
		else {
			leaderboardRight = besideGroups;
			leaderboardTop = GameUI.convertY(this.ui.uiViewport, TIMER_DIALOG_TOP
					- (leaderboardRow == 0 ? 0 : (leaderboardRow * TIMER_DIALOG_STEP) + LEADERBOARD_UNDER_TIMER_GAP))
					- drop;
			if (cornerBar != null) {
				final float bottom = (this.ui.rootFrame.getFramePointY(FramePoint.TOP) + leaderboardTop)
						- this.leaderboardFrame.getAssignedHeight()
						- GameUI.convertY(this.ui.uiViewport, TIMER_DIALOG_GAP);
				// A list so long that it leaves the buttons no room stands beside them.
				if (cornerBar.hasRoomUnder(bottom)) {
					leaderboardRight = screenRight;
					cornerBar.keepUnder(bottom);
				}
			}
		}
		if ((this.ui.leaderboardSlot != leaderboardRow) || (leaderboardRight != this.leaderboardRight)
				|| (leaderboardTop != this.leaderboardTop)) {
			fitLeaderboardRows(leaderboardTop);
			this.ui.leaderboardSlot = leaderboardRow;
			this.leaderboardRight = leaderboardRight;
			this.leaderboardTop = leaderboardTop;
			this.leaderboardFrame
					.addAnchor(new AnchorDefinition(FramePoint.TOPRIGHT, leaderboardRight, leaderboardTop));
			this.leaderboardFrame.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
			// The row texts belong to the root frame, so moving the leaderboard does not move them.
			this.leaderboardLabels.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
			this.leaderboardValues.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		}
	}

	public CTimerDialog createTimerDialog(final CTimer timer) {
		final UIFrame previous = this.ui.enterBoardLayer();
		final UIFrame timerDialog;
		try {
			timerDialog = this.ui.rootFrame.createFrame("TimerDialog", this.ui.rootFrame, 0, 0);
		}
		finally {
			this.ui.leaveBoardLayer(previous);
		}
		final StringFrame valueFrame = (StringFrame) this.ui.rootFrame.getFrameByName("TimerDialogValue", 0);
		final StringFrame titleFrame = (StringFrame) this.ui.rootFrame.getFrameByName("TimerDialogTitle", 0);
		final CTimerDialog dialog = new CTimerDialog(this.ui.rootFrame, timer, timerDialog, valueFrame, titleFrame);
		// Like in the game, a new timer dialog stays hidden until TimerDialogDisplay.
		dialog.setVisible(false, Runnable::run);
		this.ui.timerDialogs.add(dialog);
		return dialog;
	}

	public void displayTimedText(final float x, final float y, final float duration, final String message) {
		this.gameMessageOffsetX = x;
		this.gameMessageOffsetY = y;
		showGameMessage(message, duration);
	}

	public void clearTextMessages() {
		this.skippedMessages.clear();
		for (final GameMessage gameMessage : this.gameMessages) {
			removeGameMessage(gameMessage);
		}
		this.gameMessages.clear();
	}

	public CScriptDialog createScriptDialog(final GlobalScope globalScope) {
		final SimpleFrame scriptDialog = (SimpleFrame) this.ui.rootFrame.createFrame("ScriptDialog", this.ui.rootFrame,
				0, 0);
		scriptDialog.addAnchor(
				new AnchorDefinition(FramePoint.CENTER, 0, GameUI.convertY(this.ui.uiViewport, CScriptDialog.CENTER_LIFT)));
		scriptDialog.setVisible(false);
		final StringFrame scriptDialogTextFrame = (StringFrame) this.ui.rootFrame.getFrameByName("ScriptDialogText", 0);
		scriptDialog.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		final CScriptDialog dialog = new CScriptDialog(globalScope, scriptDialog, scriptDialogTextFrame);
		dialog.layOut(this.ui.rootFrame, this.ui.uiViewport);
		this.ui.scriptDialogs.add(dialog);
		return dialog;
	}

	public CScriptDialogButton createScriptDialogButton(final CScriptDialog scriptDialog, final String text,
			final char hotkey) {
		if (scriptDialog.getScriptDialogFrame() == null) {
			// A dialog destroyed before a save has no frames in the loaded game.
			clearDialog(scriptDialog);
		}
		final CScriptDialogButton newButton = new CScriptDialogButton(null, null, text, hotkey);
		attachScriptDialogButton(scriptDialog, newButton);
		return newButton;
	}

	void attachScriptDialogButton(final CScriptDialog scriptDialog, final CScriptDialogButton button) {
		final GlueTextButtonFrame scriptDialogButton = (GlueTextButtonFrame) this.ui.rootFrame
				.createFrame("ScriptDialogButton", scriptDialog.getScriptDialogFrame(), 0, 0);
		scriptDialogButton.setHeight(GameUI.convertY(this.ui.uiViewport, SCRIPT_DIALOG_BUTTON_HEIGHT));
		final StringFrame scriptDialogTextFrame = (StringFrame) this.ui.rootFrame
				.getFrameByName("ScriptDialogButtonText", 0);
		FrameTextFit.lines(this.ui.rootFrame, scriptDialogTextFrame, button.getText(),
				scriptDialogButton.getAssignedWidth()
						- GameUI.convertX(this.ui.uiViewport, 2 * SCRIPT_DIALOG_BUTTON_BORDER),
				GameUI.convertY(this.ui.uiViewport, SCRIPT_DIALOG_BUTTON_HEIGHT - (2 * SCRIPT_DIALOG_BUTTON_BORDER)));
		scriptDialogButton.addSetPoint(new SetPoint(FramePoint.TOP, scriptDialog.getLastAddedComponent(),
				FramePoint.BOTTOM, 0, GameUI.convertY(this.ui.uiViewport,
						-(scriptDialog.getButtons().isEmpty() ? SCRIPT_DIALOG_FIRST_BUTTON_GAP : SCRIPT_DIALOG_BUTTON_GAP))));
		button.attachFrames(scriptDialogButton, scriptDialogTextFrame);
		// The first button is the one marked for the keyboard.
		scriptDialogButton.setKeyboardFocus(scriptDialog.getButtons().isEmpty());
		scriptDialog.addButton(this.ui.rootFrame, this.ui.uiViewport, button,
				() -> pressScriptDialogButton(scriptDialog, button));
	}

	private void pressScriptDialogButton(final CScriptDialog dialog, final CScriptDialogButton button) {
		if (this.ui.scriptDialogs.contains(dialog) && dialog.getButtons().contains(button)) {
			this.ui.unitOrderListener.clickDialogButton(dialog.getHandleId(), button.getHandleId());
		}
	}

	/**
	 * Test option -Dwarsmash.dialogAuto=first|last|<index>|<text>: presses a button of the script dialog on the screen,
	 * as a player command, so a game run without a person gets past the dialogs a map shows (an index counts from 0, a
	 * text is part of the button's text, no match presses the first button). -Dwarsmash.dialogAutoSteps=N is the game
	 * step of the dialog's display it is pressed at (at most the steps a dialog lets the game go on for).
	 */
	void autoAnswerScriptDialog() {
		if (DIALOG_AUTO == null) {
			return;
		}
		final War3MapViewer viewer = this.ui.war3MapViewer;
		if (viewer.isReplayPlayback()) {
			return;
		}
		final CScriptDialog dialog = CScriptDialog.shownLast(this.ui.scriptDialogs);
		if ((dialog == null) || dialog.getButtons().isEmpty()) {
			return;
		}
		if (viewer.simulation.getGameTurnTick() < (dialog.getShownTick() + DIALOG_AUTO_STEPS)) {
			return;
		}
		// The press is a command that takes effect at a later step; it is sent once for each display.
		if ((dialog == this.autoAnsweredDialog) && (dialog.getShownOrder() == this.autoAnsweredOrder)) {
			return;
		}
		this.autoAnsweredDialog = dialog;
		this.autoAnsweredOrder = dialog.getShownOrder();
		final List<CScriptDialogButton> buttons = dialog.getButtons();
		CScriptDialogButton chosen = buttons.get(0);
		if ("last".equals(DIALOG_AUTO)) {
			chosen = buttons.get(buttons.size() - 1);
		}
		else if (!"first".equals(DIALOG_AUTO)) {
			try {
				final int index = Integer.parseInt(DIALOG_AUTO);
				chosen = buttons.get(Math.max(0, Math.min(index, buttons.size() - 1)));
			}
			catch (final NumberFormatException e) {
				final String wanted = DIALOG_AUTO.toLowerCase(Locale.ROOT);
				for (final CScriptDialogButton button : buttons) {
					if ((button.getText() != null) && button.getText().toLowerCase(Locale.ROOT).contains(wanted)) {
						chosen = button;
						break;
					}
				}
			}
		}
		pressScriptDialogButton(dialog, chosen);
	}

	public void destroyDialog(final CScriptDialog dialog) {
		// A dialog destroyed while shown goes from the screen, and the game it stopped goes on.
		dialog.setVisible(false);
		this.ui.scriptDialogs.remove(dialog);
		if (dialog.getScriptDialogFrame() != null) {
			this.ui.rootFrame.remove(dialog.getScriptDialogFrame());
		}
	}

	public void displayScriptDialog(final CScriptDialog dialog, final boolean flag) {
		final boolean newlyShown = flag && !dialog.isVisible();
		if (newlyShown) {
			dialog.setShownOrder(++this.ui.lastScriptDialogShown);
			dialog.setShownTick(this.ui.war3MapViewer.simulation.getGameTurnTick());
		}
		boolean replaced = false;
		if (flag) {
			// As in 1.29, a player has one dialog on the screen: showing another takes the place of the one shown, which
			// stays hidden when the new one is closed.
			for (final CScriptDialog other : this.ui.scriptDialogs) {
				if ((other != dialog) && other.isVisible()) {
					other.setVisible(false);
					other.loseTitle(this.ui.rootFrame, this.ui.uiViewport);
					replaced = true;
				}
			}
			this.ui.pausingScriptDialog = dialog;
		}
		if (newlyShown) {
			// The title is put on the screen once for each message; a dialog shown again in the place of another has none
			// then, unless a script set its message since it was shown.
			if (!dialog.isTitleApplied()) {
				if (dialog.isTitleLost() && (dialog.getTitle() != null)) {
					setScriptDialogTitle(dialog, dialog.getTitle());
				}
			}
			else if (replaced) {
				dialog.loseTitle(this.ui.rootFrame, this.ui.uiViewport);
			}
			dialog.setTitleApplied(true);
		}
		dialog.setVisible(flag);
		if (newlyShown) {
			this.ui.rootFrame.setFrontFrame(dialog.getScriptDialogFrame());
		}
	}

	public void setScriptDialogTitle(final CScriptDialog dialog, final String text) {
		dialog.setTitle(this.ui.rootFrame, text);
		dialog.layOut(this.ui.rootFrame, this.ui.uiViewport);
	}

	public void clearDialog(final CScriptDialog dialog) {
		destroyDialog(dialog);
		this.ui.scriptDialogs.add(dialog);
		final SimpleFrame scriptDialog = (SimpleFrame) this.ui.rootFrame.createFrame("ScriptDialog", this.ui.rootFrame,
				0, 0);
		scriptDialog.addAnchor(
				new AnchorDefinition(FramePoint.CENTER, 0, GameUI.convertY(this.ui.uiViewport, CScriptDialog.CENTER_LIFT)));
		scriptDialog.setVisible(false);
		final StringFrame scriptDialogTextFrame = (StringFrame) this.ui.rootFrame.getFrameByName("ScriptDialogText", 0);
		scriptDialog.positionBounds(this.ui.rootFrame, this.ui.uiViewport);
		dialog.reset(scriptDialog, scriptDialogTextFrame);
		dialog.layOut(this.ui.rootFrame, this.ui.uiViewport);
	}
}
