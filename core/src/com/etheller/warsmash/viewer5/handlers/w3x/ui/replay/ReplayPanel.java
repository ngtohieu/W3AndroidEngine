package com.etheller.warsmash.viewer5.handlers.w3x.ui.replay;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.MenuItem;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector4Definition;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueTextButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.PopupMenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleCheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.CommandCardIcon;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MeleeChat;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandCardCommandListener;

/**
 * The replay panel of a replay's game, the game's own SimpleReplayPanelV1 (SimpleReplayPanelV2 with the Reforged skin)
 * in the command card's place, as measured on 1.29: Replay Vision (a player, or all players), the elapsed time out of
 * the whole at the speed, the time bar, Fog of War and Auto Camera, and Pause, Speed Up, Speed Down and Restart in the
 * places the panel's own art has for them. A click on the time bar seeks. On a phone the panel is two rows under
 * the top of the screen, which a button folds away. Nothing here reaches the replay's game: the pause is the viewer's
 * own, the speed only plays its steps faster.
 */
public final class ReplayPanel implements CommandCardCommandListener {
	public interface Host {
		/** Plays the same replay again from its start, on to the step before it is shown (0: from the start). */
		void restart(int startTick);

		/** The player whose resources the resource bar shows changed. */
		void viewingPlayerChanged();
	}

	/** The panel's name in the game versions that have only the Classic one. */
	private static final String PANEL_ONLY = "SimpleReplayPanel";
	private static final String PANEL_V1 = "SimpleReplayPanelV1";
	private static final String PANEL_V2 = "SimpleReplayPanelV2";
	private static final String COLLAPSE_ART = "observer-replay-btn-collapse-resting_4k.dds";
	private static final String EXPAND_ART = "observer-replay-btn-expand-resting_4k.dds";
	private static final String FALLBACK_COLLAPSE_KEY = "EscMenuPopupMenuArrow";
	private static final int ACTION_PAUSE = 1;
	private static final int ACTION_SPEED_UP = 2;
	private static final int ACTION_SPEED_DOWN = 3;
	private static final int ACTION_RESTART = 4;
	private static final int ACTION_COLLAPSE = 5;
	/** 1/2X is the slowest (measured); faster goes by whole steps. */
	private static final float[] SPEEDS = { 0.5f, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16 };
	private static final int NORMAL_SPEED = 1;
	/** A finger's size on the panel's small controls, as the touch design asks (96 px of a 1848 px tall screen). */
	private static final float TOUCH_HEIGHT = 0.031f;
	private static final float AUTO_CAMERA_INTERVAL = 3f;
	private static final float AUTO_CAMERA_PAN_TIME = 0.75f;
	private static final float AUTO_CAMERA_MIN_DISTANCE = 512f;
	/** The panel's phone layout: used when the screen is not taller than this many inches. */
	private static final float PHONE_MAX_HEIGHT_INCHES = 3.9f;
	/** -Dwarsmash.replay.phone=true|false picks the layout by hand, also without a touch screen. */
	private static final String PHONE_PROPERTY = "warsmash.replay.phone";
	/** The command bar's frame, which the Classic panel's art is placed by: a little more than its buttons take. */
	private static final float CARD_WIDTH = 0.1745f;
	private static final float CARD_HEIGHT = 0.129f;
	/** The five button places in the Classic panel's art, of which the last stays empty (measured). */
	private static final float CLASSIC_SLOT_X = 0.01525f;
	private static final float CLASSIC_SLOT_Y = 0.01925f;
	private static final float CLASSIC_SLOT_PITCH = 0.0347f;
	private static final float CLASSIC_BUTTON = 0.032f;
	/** The gap the FrameDefs leave between the speed's number and "Speed". */
	private static final float SPEED_LABEL_GAP = 0.002f;
	/** The Reforged panel's frame around the card, its border, its button tray and the buttons on it. */
	private static final float REFORGED_MARGIN = 0.0055f;
	private static final float REFORGED_BORDER = 0.0045f;
	private static final float REFORGED_TRAY = 0.041f;
	private static final float REFORGED_BUTTON = 0.033f;
	private static final float REFORGED_BUTTON_PITCH = 0.0347f;
	private static final float MENU_OVERLAP = 0.005f;
	/** What the open menu leaves free at the edge of the screen. */
	private static final float MENU_SCREEN_MARGIN = 0.004f;
	private static final float PHONE_ROW = 0.034f;
	private static final float PHONE_PAD = 0.004f;
	/** The border's thickness: nothing is placed closer to the frame's edge than this. */
	private static final float PHONE_INSET = 0.025f;
	private static final float PHONE_MAX_WIDTH = 0.78f;
	private static final float PHONE_TOP = 0.034f;
	/** A step is never sought to the very end, which would end the replay under the finger. */
	private static final int SEEK_END_MARGIN = 20;

	private final GameUI rootFrame;
	private final Viewport uiViewport;
	private final War3MapViewer viewer;
	private final ReplayPlayback playback;
	private final GameCameraManager camera;
	private final Host host;
	private final String panel;
	private final CommandCardIcon cardTopLeft;
	private final CommandCardIcon cardBottomRight;
	/** The height of the screen {@link #phone} was found out for. */
	private int arrangedForHeight;
	private boolean phone;
	private final SimpleFrame holder;
	private final SimpleFrame content;
	private StringFrame elapsedTime;
	private StringFrame speedMultiplier;
	private UIFrame speedLabel;
	private UIFrame speedAt;
	private SimpleStatusBarFrame statusBar;
	private PopupMenuFrame visionMenu;
	private StringFrame visionTitle;
	/** The menu's item height when it has room; -1 before the menu is filled. */
	private float visionItemHeight = -1;
	/** The room the open menu was last fitted to. */
	private float visionMenuRoom = -1;
	private UIFrame visionLabel;
	private SimpleCheckBoxFrame fogCheckBox;
	private SimpleCheckBoxFrame cameraCheckBox;
	private final CommandCardIcon[] buttons = new CommandCardIcon[4];
	private final TextureFrame[] buttonPictures = new TextureFrame[5];
	private final Timeline timeline;
	/** The menu's entries: a player index or {@link War3MapViewer#REPLAY_VISION_ALL_PLAYERS}. */
	private final List<Integer> visionChoices = new ArrayList<>();
	private final List<String> visionNames = new ArrayList<>();
	private final String totalText;
	private CommandCardIcon collapseButton;
	private Texture collapseTexture;
	private Texture expandTexture;
	private boolean collapsed;
	private float laidOutWidth = -1;
	private float timeRowY;
	private float panelWidth;
	private float panelHeight;
	private int speedIndex = NORMAL_SPEED;
	private boolean paused;
	private boolean seeking;
	private int shownSecond = -1;
	private float autoCameraTime;
	// by handle and creation serial: a reused handle is another unit, not a loss of life
	private final Map<Long, Float> lastLife = new HashMap<>();

	/**
	 * @param commandCard   the command card's buttons: the panel covers the card
	 * @param reforgedSkin  whether the game is played with the Reforged skin: its panel is used when the game data has
	 *                      its art, else the Classic one
	 * @return the panel, or null when the game data has no replay panel
	 */
	public static ReplayPanel create(final GameUI rootFrame, final Viewport uiViewport, final War3MapViewer viewer,
			final ReplayPlayback playback, final GameCameraManager camera, final CommandCardIcon[][] commandCard,
			final Host host, final boolean reforgedSkin) {
		String panel = null;
		if (reforgedSkin && hasReforgedArt(rootFrame, viewer)) {
			panel = PANEL_V2;
		}
		else if (rootFrame.getTemplates().getFrame(PANEL_V1) != null) {
			panel = PANEL_V1;
		}
		else if (rootFrame.getTemplates().getFrame(PANEL_ONLY) != null) {
			panel = PANEL_ONLY;
		}
		else if (rootFrame.getTemplates().getFrame(PANEL_V2) != null) {
			panel = PANEL_V2;
		}
		if (panel == null) {
			Log.warn("Replay: the game data has no replay panel, the replay is shown without it");
			return null;
		}
		return new ReplayPanel(rootFrame, uiViewport, viewer, playback, camera, commandCard, host, panel);
	}

	private static boolean hasReforgedArt(final GameUI rootFrame, final War3MapViewer viewer) {
		if (rootFrame.getTemplates().getFrame(PANEL_V2) == null) {
			return false;
		}
		final String[] textureKeys = { "ReplayPanelBackdropV2", "ReplayTimelineFill", "ReplayTimelineBorder",
			"ReplayCheckBoxNormal", "ReplayCheckBoxCheck" };
		for (final String key : textureKeys) {
			if (!rootFrame.hasSkinField(key)) {
				return false;
			}
			try {
				if (ImageUtils.getAnyExtensionTexture(viewer.dataSource, rootFrame.getSkinField(key)) == null) {
					return false;
				}
			}
			catch (final RuntimeException e) {
				return false;
			}
		}
		return true;
	}

	private static boolean phoneScreen() {
		final String forced = System.getProperty(PHONE_PROPERTY);
		if (forced != null) {
			return Boolean.parseBoolean(forced);
		}
		if (!TouchInputRouter.isActive()) {
			return false;
		}
		final float ppi = Gdx.graphics.getPpiY();
		return (ppi > 0) && ((Gdx.graphics.getHeight() / ppi) < PHONE_MAX_HEIGHT_INCHES);
	}

	private ReplayPanel(final GameUI rootFrame, final Viewport uiViewport, final War3MapViewer viewer,
			final ReplayPlayback playback, final GameCameraManager camera, final CommandCardIcon[][] commandCard,
			final Host host, final String panel) {
		this.rootFrame = rootFrame;
		this.uiViewport = uiViewport;
		this.viewer = viewer;
		this.playback = playback;
		this.camera = camera;
		this.host = host;
		this.panel = panel;
		this.cardTopLeft = commandCard[0][0];
		this.cardBottomRight = commandCard[commandCard.length - 1][commandCard[0].length - 1];
		this.holder = (SimpleFrame) rootFrame.createFrameByType("SIMPLEFRAME", "SmashReplayPanel", rootFrame, "", 0);
		this.content = (SimpleFrame) rootFrame.createFrameByType("SIMPLEFRAME", "SmashReplayPanelContent",
				this.holder, "", 0);
		this.holder.add(this.content);
		this.content.setSetAllPoints(true);
		final int lastTick = Math.max(1, playback.getLastTick());
		this.totalText = clock((int) (lastTick * WarsmashConstants.SIMULATION_STEP_TIME));
		this.timeline = new Timeline(this.holder);
		listVisionChoices();

		final boolean touch = TouchInputRouter.isActive();
		final String[][] buttonArt = { { "ReplayPauseIcon", "REPLAY_TOOLTIP_PAUSE" },
			{ "ReplaySpeedUpIcon", "REPLAY_TOOLTIP_SPEED_UP" }, { "ReplaySpeedDownIcon", "REPLAY_TOOLTIP_SPEED_DOWN" },
			{ "ReplayRestartIcon", "REPLAY_TOOLTIP_RESTART" } };
		for (int i = 0; i < this.buttons.length; i++) {
			this.buttons[i] = button(i, skinTexture(buttonArt[i][0]), tip(buttonArt[i][1], touch));
		}
		this.holder.add(this.timeline);
		arrange(phoneScreen(), defaultVisionIndex(), true, false);
		this.viewer.setReplayVision(this.visionChoices.get(defaultVisionIndex()), true);
		lookAtStartOfRecordedPlayer();
		update(0);
	}

	/**
	 * The phone's or the tablet's arrangement. Both move and size nearly every frame of the panel's own file, so going
	 * from one to the other starts from a fresh one; the buttons, and what the player has set, stay.
	 */
	private void arrange(final boolean phone, final int vision, final boolean fogShown, final boolean autoCamera) {
		this.phone = phone;
		this.arrangedForHeight = Gdx.graphics.getHeight();
		int menuPlace = -1;
		if (this.visionMenu != null) {
			menuPlace = this.rootFrame.getChildFrames().indexOf(this.visionMenu.getPopupMenuFrame());
			this.rootFrame.remove(this.visionMenu.getPopupMenuFrame());
		}
		for (final UIFrame old : new ArrayList<>(this.content.getChildFrames())) {
			this.content.remove(old);
		}
		final boolean reforgedPanel = PANEL_V2.equals(this.panel);
		this.holder.clearFramePointAssignments();
		if (!phone) {
			this.holder.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.cardTopLeft, FramePoint.TOPLEFT, 0, 0));
			if (reforgedPanel) {
				this.holder.setWidth(0);
				this.holder.setHeight(0);
				this.holder.addSetPoint(
						new SetPoint(FramePoint.BOTTOMRIGHT, this.cardBottomRight, FramePoint.BOTTOMRIGHT, 0, 0));
			}
			else {
				this.holder.setWidth(x(CARD_WIDTH));
				this.holder.setHeight(y(CARD_HEIGHT));
			}
		}
		this.rootFrame.createSimpleFrame(this.panel, this.content, 0);

		this.elapsedTime = (StringFrame) this.rootFrame.getFrameByName("ReplayElapsedTime", 0);
		this.shownSecond = -1;
		this.speedMultiplier = (StringFrame) this.rootFrame.getFrameByName("ReplaySpeedMultiplier", 0);
		this.speedLabel = this.rootFrame.getFrameByName("ReplaySpeedLabel", 0);
		this.statusBar = (SimpleStatusBarFrame) this.rootFrame.getFrameByName("ReplayStatusBar", 0);
		this.visionMenu = (PopupMenuFrame) this.rootFrame.getFrameByName("ReplayVisionMenu", 0);
		if (menuPlace >= 0) {
			final UIFrame menu = this.visionMenu.getPopupMenuFrame();
			this.rootFrame.getChildFrames().remove(menu);
			this.rootFrame.add(menuPlace, menu);
		}
		this.visionTitle = (StringFrame) ((GlueTextButtonFrame) this.visionMenu.getPopupTitleFrame()).getButtonText();
		this.visionLabel = this.rootFrame.getFrameByName("ReplayVisionLabel", 0);
		this.fogCheckBox = (SimpleCheckBoxFrame) this.rootFrame.getFrameByName("ReplayFogCheckBox", 0);
		this.cameraCheckBox = (SimpleCheckBoxFrame) this.rootFrame.getFrameByName("ReplayCameraCheckBox", 0);
		final boolean touch = TouchInputRouter.isActive();
		final float touchHeight = touch ? y(TOUCH_HEIGHT) : 0;
		this.fogCheckBox.setTouchArea(this.rootFrame.getFrameByName("ReplayFogString", 0), touchHeight);
		this.cameraCheckBox.setTouchArea(this.rootFrame.getFrameByName("ReplayCameraString", 0), touchHeight);
		this.fogCheckBox.setChecked(fogShown);
		this.fogCheckBox.setOnClick(this::visionChanged);
		this.cameraCheckBox.setChecked(autoCamera);
		this.cameraCheckBox.setOnClick(() -> this.autoCameraTime = AUTO_CAMERA_INTERVAL);
		// The elapsed time is followed by the whole, which leaves no room for the label before it.
		hide("ReplayElapsedTimeLabel");
		this.speedAt = this.rootFrame.getFrameByName("ReplaySpeedAtLabel", 0);

		fillVisionMenu(touch);
		this.visionMenu.setMenuClickListener((button, index) -> chooseVision(index));

		final float buttonSize = phone ? PHONE_ROW : reforgedPanel ? REFORGED_BUTTON : CLASSIC_BUTTON;
		for (int i = 0; i < this.buttons.length; i++) {
			this.buttons[i].clearFramePointAssignments();
			resizeButton(i, this.buttons[i], buttonSize);
		}
		this.timeline.addSetPoint(new SetPoint(FramePoint.LEFT, this.statusBar, FramePoint.LEFT, 0, 0));
		this.timeline.addSetPoint(new SetPoint(FramePoint.RIGHT, this.statusBar, FramePoint.RIGHT, 0, 0));
		this.timeline.setHeight(Math.max(y(0.012f), touchHeight));
		if (this.collapseButton != null) {
			this.collapseButton.setVisible(phone);
		}
		if (phone) {
			layoutPhone();
			setCollapsed(this.collapsed);
		}
		else {
			showContent(true);
			if (reforgedPanel) {
				layoutReforgedCard();
			}
			else {
				layoutClassicCard();
			}
		}
		this.rootFrame.setText(this.visionTitle, this.visionNames.get(vision));
		showSpeed();
	}

	/** The screen was folded, unfolded or shared: a card made for a phone's screen is not one for a tablet's. */
	private void followScreen() {
		if (this.arrangedForHeight == Gdx.graphics.getHeight()) {
			return;
		}
		this.arrangedForHeight = Gdx.graphics.getHeight();
		final boolean phone = phoneScreen();
		if (phone != this.phone) {
			arrange(phone, Math.max(0, this.visionChoices.indexOf(this.viewer.getReplayVisionPlayer())),
					this.fogCheckBox.isChecked(), this.cameraCheckBox.isChecked());
			this.holder.positionBounds(this.rootFrame, this.uiViewport);
		}
	}

	private void hide(final String frameName) {
		final UIFrame frame = this.rootFrame.getFrameByName(frameName, 0);
		if (frame != null) {
			frame.setVisible(false);
		}
	}

	private Texture skinTexture(final String iconKey) {
		Texture texture = null;
		if (this.rootFrame.hasSkinField(iconKey)) {
			texture = loadTexture(this.rootFrame.getSkinField(iconKey));
		}
		if (texture == null) {
			texture = ImageUtils.getAnyExtensionTexture(this.viewer.dataSource, ImageUtils.DEFAULT_ICON_PATH);
		}
		return texture;
	}

	private CommandCardIcon button(final int index, final Texture texture, final String tip) {
		final String name = "SmashReplayButton_" + index;
		final CommandCardIcon button = new CommandCardIcon(name, this.holder, this);
		this.holder.add(button);
		final TextureFrame icon = new TextureFrame(name + "_Icon", this.rootFrame, false, null);
		icon.addSetPoint(new SetPoint(FramePoint.CENTER, button, FramePoint.CENTER, 0, 0));
		this.buttonPictures[index] = icon;
		final SpriteFrame cooldown = (SpriteFrame) this.rootFrame.createFrameByType("SPRITE", name + "_Cooldown",
				this.rootFrame, "", 0);
		button.set(icon, null, cooldown, null, null, null);
		button.clear();
		button.setCommandButtonData(texture, 0, index + 1, 0, false, false, false, tip, "", '\0', 0, 0, 0, 0, false,
				0, 0, -1);
		return button;
	}

	private void resizeButton(final int index, final CommandCardIcon button, final float size) {
		final float side = y(size);
		button.setWidth(side);
		button.setHeight(side);
		this.buttonPictures[index].setWidth(side);
		this.buttonPictures[index].setHeight(side);
	}

	/** A touch screen has no keys, so the key in the tip is left out there. */
	private String tip(final String key, final boolean touch) {
		final String tip = this.rootFrame.getTemplates().getDecoratedString(key);
		return touch ? tip.replaceAll("\\s*\\((?i:\\|c[0-9a-f]{8})[^|]*\\|r\\)", "") : tip;
	}

	/** The Classic panel as its FrameDef places it; only the buttons' places are the art's, not in the FrameDef. */
	private void layoutClassicCard() {
		// The art is open at the button places, where the empty card under it would show.
		fill(-0.002f, 0.0005f, 0.1725f, 0.128f);
		for (int i = 0; i < this.buttons.length; i++) {
			this.buttons[i].addSetPoint(new SetPoint(FramePoint.CENTER, this.holder, FramePoint.BOTTOMLEFT,
					x(CLASSIC_SLOT_X + (CLASSIC_SLOT_PITCH * i)), y(CLASSIC_SLOT_Y)));
		}
		placeTimeRow(0.0065f);
	}

	/**
	 * The Reforged panel over the card: its FrameDef is for an interface without one, and its art is smaller than the
	 * card and ends above the card's last row. The art's frame is drawn around the card, its button tray along the
	 * bottom inside the frame, tall enough for a finger, and the controls take the room between.
	 */
	private void layoutReforgedCard() {
		final Texture art = skinTexture("ReplayPanelBackdropV2");
		hide("SimpleReplayPanelBackdrop");
		final float left = -REFORGED_MARGIN;
		final float top = -REFORGED_MARGIN;
		final float right = 0.1692f + REFORGED_MARGIN;
		final float bottom = 0.127f + REFORGED_MARGIN;
		final float innerLeft = left + REFORGED_BORDER;
		final float innerTop = top + REFORGED_BORDER;
		final float innerRight = right - REFORGED_BORDER;
		final float innerBottom = bottom - REFORGED_BORDER;
		int index = fill(left + 0.001f, top + 0.001f, right - 0.001f, bottom - 0.001f);
		artPart(index++, art, 387, 0, 1024, 16, left, top, right, innerTop);
		artPart(index++, art, 387, 16, 404, 350, left, innerTop, innerLeft, innerBottom);
		artPart(index++, art, 1007, 16, 1024, 350, innerRight, innerTop, right, innerBottom);
		artPart(index++, art, 387, 408, 404, 424, left, innerBottom, innerLeft, bottom);
		artPart(index++, art, 405, 408, 415, 424, innerLeft, innerBottom, innerRight, bottom);
		artPart(index++, art, 1007, 408, 1024, 424, innerRight, innerBottom, right, bottom);
		final float trayTop = bottom - REFORGED_TRAY;
		final float cap = (REFORGED_TRAY * (463 - 417)) / (474 - 356);
		artPart(index++, art, 417, 356, 463, 474, innerLeft, trayTop, innerLeft + cap, bottom);
		artPart(index++, art, 463, 356, 947, 474, innerLeft + cap, trayTop, innerRight - cap, bottom);
		artPart(index++, art, 947, 356, 993, 474, innerRight - cap, trayTop, innerRight, bottom);

		final float middle = (left + right) / 2;
		for (int i = 0; i < this.buttons.length; i++) {
			this.buttons[i].addSetPoint(new SetPoint(FramePoint.CENTER, this.holder, FramePoint.TOPLEFT,
					x(middle + (REFORGED_BUTTON_PITCH * (i - ((this.buttons.length - 1) / 2f)))),
					-y((trayTop + bottom) / 2)));
		}
		final float menuLeft = 0.0046f;
		final float barLeft = 0.0096f;
		moveTo(this.visionLabel, barLeft, 0.0015f);
		moveTo(this.visionMenu, menuLeft, 0.01f);
		this.visionMenu.setWidth(x((2 * middle) - (2 * menuLeft)));
		moveTo(this.statusBar, barLeft, 0.046f);
		this.statusBar.setWidth(x((2 * middle) - (2 * barLeft)));
		placeTimeRow(0.006f);
		switchAt(this.fogCheckBox, "ReplayFogString", menuLeft);
		switchAt(this.cameraCheckBox, "ReplayCameraString", middle);
	}

	private void switchAt(final SimpleCheckBoxFrame checkBox, final String labelName, final float left) {
		moveTo(checkBox, left, 0.0635f);
		final AbstractRenderableFrame label = (AbstractRenderableFrame) this.rootFrame.getFrameByName(labelName, 0);
		label.clearFramePointAssignments();
		label.addSetPoint(new SetPoint(FramePoint.LEFT, checkBox, FramePoint.RIGHT, 0, 0));
	}

	private float x(final float fdfX) {
		return GameUI.convertX(this.uiViewport, fdfX);
	}

	private float y(final float fdfY) {
		return GameUI.convertY(this.uiViewport, fdfY);
	}

	/** Puts a frame's top left corner at this place from the panel's, in FrameDef units, down being positive. */
	private void moveTo(final UIFrame frame, final float left, final float top) {
		((AbstractRenderableFrame) frame).clearFramePointAssignments();
		frame.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.holder, FramePoint.TOPLEFT, x(left), -y(top)));
	}

	/** A black ground under everything of the panel; returns the next index over it. */
	private int fill(final float left, final float top, final float right, final float bottom) {
		final TextureFrame ground = new TextureFrame("SmashReplayPanelGround", this.holder, false, null);
		ground.setTexture("Textures\\Black32.blp", this.rootFrame);
		addPart(0, ground, left, top, right, bottom);
		return 1;
	}

	/** A part of the Reforged panel's art, in pixels of its 1024 x 512 picture. */
	private void artPart(final int index, final Texture art, final float u, final float v, final float u2,
			final float v2, final float left, final float top, final float right, final float bottom) {
		final TextureFrame part = new TextureFrame("SmashReplayPanelArt" + index, this.holder, false,
				new Vector4Definition(u / 1024, u2 / 1024, v / 512, v2 / 512));
		part.setTexture(art);
		addPart(index, part, left, top, right, bottom);
	}

	private void addPart(final int index, final TextureFrame part, final float left, final float top,
			final float right, final float bottom) {
		moveTo(part, left, top);
		part.setWidth(x(right - left));
		part.setHeight(y(bottom - top));
		this.content.add(index, part);
	}

	/** The time starts where the time bar starts and the speed ends where the bar ends, over it. */
	private void placeTimeRow(final float aboveBar) {
		this.timeRowY = y(aboveBar);
		((AbstractRenderableFrame) this.elapsedTime).clearFramePointAssignments();
		this.elapsedTime.addSetPoint(
				new SetPoint(FramePoint.LEFT, this.statusBar, FramePoint.TOPLEFT, 0, this.timeRowY));
		((AbstractRenderableFrame) this.speedMultiplier).clearFramePointAssignments();
		this.speedMultiplier.addSetPoint(new SetPoint(FramePoint.LEFT, this.speedAt, FramePoint.RIGHT, 0, 0));
	}

	private void placeSpeed() {
		if (this.phone) {
			return;
		}
		final float width = textWidth("ReplaySpeedAtLabel") + textWidth("ReplaySpeedMultiplier")
				+ x(SPEED_LABEL_GAP) + textWidth("ReplaySpeedLabel");
		((AbstractRenderableFrame) this.speedAt).clearFramePointAssignments();
		this.speedAt.addSetPoint(
				new SetPoint(FramePoint.LEFT, this.statusBar, FramePoint.TOPRIGHT, -width, this.timeRowY));
	}

	/**
	 * The phone's layout: two rows under the top of the screen, Vision and the two switches over the four buttons and
	 * the time bar, in a frame the first button folds away. One grid holds both rows: they start at the same inner
	 * left edge, the switches and the time bar end at the same inner right edge, and the frame is as wide as the
	 * wider row needs (the texts' own widths, so a longer name or a translation widens it) and as tall as the two
	 * rows with the border's inset around them.
	 */
	private void layoutPhone() {
		final float row = GameUI.convertY(this.uiViewport, PHONE_ROW);
		final float pad = GameUI.convertX(this.uiViewport, PHONE_PAD);
		final float insetX = GameUI.convertX(this.uiViewport, PHONE_INSET);
		final float insetY = GameUI.convertY(this.uiViewport, PHONE_INSET);
		final float box = GameUI.convertY(this.uiViewport, 0.022f);
		hide("SimpleReplayPanelBackdrop");
		hide("ReplayVisionLabel");
		hide("ReplaySpeedAtLabel");
		hide("ReplaySpeedLabel");

		// What the rows need, from the texts as they are drawn.
		final float fogWidth = textWidth("ReplayFogString");
		final float cameraWidth = textWidth("ReplayCameraString");
		float nameWidth = 0;
		for (final String name : this.visionNames) {
			this.rootFrame.setText(this.visionTitle, name);
			nameWidth = Math.max(nameWidth, this.visionTitle.getPredictedViewportWidth());
		}
		final float elapsedWidth = measure(this.elapsedTime, this.totalText + " / " + this.totalText);
		final float speedWidth = measure(this.speedMultiplier, "16X");
		final float textPad = GameUI.convertX(this.uiViewport, 0.005f);
		final float maxInner = GameUI.convertX(this.uiViewport, PHONE_MAX_WIDTH) - (2 * insetX);
		final float switches = (box + pad + fogWidth) + (2 * pad) + (box + pad + cameraWidth);
		final float menuMin = GameUI.convertX(this.uiViewport, 0.11f);
		final float menuWanted = Math.max(menuMin, nameWidth + GameUI.convertX(this.uiViewport, 0.045f));
		final float rowOne = row + pad + menuWanted + pad + switches;
		final float buttonsWidth = (this.buttons.length * (row + pad));
		final float barMin = elapsedWidth + speedWidth + (3 * textPad);
		final float inner = Math.min(maxInner, Math.max(rowOne, buttonsWidth + barMin));
		final float menuWidth = Math.max(menuMin, Math.min(menuWanted, inner - row - pad - pad - switches));
		this.panelWidth = inner + (2 * insetX);
		this.panelHeight = (2 * insetY) + (2 * row) + pad;

		final UIFrame backdrop = this.rootFrame.createFrame("EscMenuBackdrop", this.content, 0, 0);
		if (backdrop != null) {
			this.content.add(0, backdrop);
			backdrop.setSetAllPoints(true);
			backdrop.setWidth(this.panelWidth);
			backdrop.setHeight(this.panelHeight);
		}
		final float rowOneY = -(insetY + (row / 2));
		final float rowTwoY = -(insetY + row + pad + (row / 2));
		final float right = insetX + inner;
		float x = insetX;

		if (this.collapseButton == null) {
			this.collapseTexture = reforgedArt(COLLAPSE_ART);
			this.expandTexture = reforgedArt(EXPAND_ART);
			final Texture fallback = skinTexture(FALLBACK_COLLAPSE_KEY);
			this.collapseButton = button(4, this.collapseTexture != null ? this.collapseTexture : fallback, "");
			resizeButton(4, this.collapseButton, PHONE_ROW);
		}
		place(this.collapseButton, x, rowOneY);
		x += row + pad;

		this.visionMenu.clearFramePointAssignments();
		this.visionMenu.setWidth(menuWidth);
		this.visionMenu.setHeight(GameUI.convertY(this.uiViewport, 0.028f));
		place(this.visionMenu, x, rowOneY);

		// The switches end at the inner right edge, where the time bar ends.
		final float cameraX = right - (box + pad + cameraWidth);
		final float fogX = cameraX - (2 * pad) - (box + pad + fogWidth);
		phoneSwitch(this.fogCheckBox, "ReplayFogString", fogX, rowOneY, box, pad);
		phoneSwitch(this.cameraCheckBox, "ReplayCameraString", cameraX, rowOneY, box, pad);

		x = insetX;
		for (final CommandCardIcon button : this.buttons) {
			place(button, x, rowTwoY);
			x += row + pad;
		}
		this.statusBar.clearFramePointAssignments();
		this.statusBar.setWidth(right - x);
		this.statusBar.setHeight(GameUI.convertY(this.uiViewport, 0.02f));
		place(this.statusBar, x, rowTwoY);
		final AbstractRenderableFrame elapsed = (AbstractRenderableFrame) this.elapsedTime;
		elapsed.clearFramePointAssignments();
		elapsed.addSetPoint(new SetPoint(FramePoint.LEFT, this.statusBar, FramePoint.LEFT, textPad, 0));
		final AbstractRenderableFrame speed = (AbstractRenderableFrame) this.speedMultiplier;
		speed.clearFramePointAssignments();
		speed.addSetPoint(new SetPoint(FramePoint.RIGHT, this.statusBar, FramePoint.RIGHT, -textPad, 0));
		this.speedLabel.setVisible(false);

	}

	/** The width a text frame's text takes as it is drawn. */
	private float textWidth(final String frameName) {
		final StringFrame frame = (StringFrame) this.rootFrame.getFrameByName(frameName, 0);
		return frame == null ? 0 : measure(frame, frame.getText());
	}

	private float measure(final StringFrame frame, final String text) {
		final String before = frame.getText();
		this.rootFrame.setText(frame, text);
		final float width = frame.getPredictedViewportWidth();
		this.rootFrame.setText(frame, before == null ? "" : before);
		return width;
	}

	private float phoneSwitch(final SimpleCheckBoxFrame checkBox, final String labelName, final float x,
			final float y, final float box, final float pad) {
		checkBox.clearFramePointAssignments();
		checkBox.setWidth(box);
		checkBox.setHeight(box);
		place(checkBox, x, y);
		final AbstractRenderableFrame label = (AbstractRenderableFrame) this.rootFrame.getFrameByName(labelName, 0);
		label.clearFramePointAssignments();
		label.addSetPoint(new SetPoint(FramePoint.LEFT, checkBox, FramePoint.RIGHT, pad, 0));
		return x + box + pad;
	}

	/** Puts a frame's left edge x pixels right of the panel's, its middle y pixels (negative: below) its top. */
	private void place(final UIFrame frame, final float x, final float y) {
		frame.addSetPoint(new SetPoint(FramePoint.LEFT, this.holder, FramePoint.TOPLEFT, x, y));
	}

	/** A Reforged interface picture, or null when the game data does not have it. */
	private Texture reforgedArt(final String file) {
		final String[] folders = { "UI\\Console\\Reforged\\ControlPanel\\", "UI\\Widgets\\Console\\Reforged\\" };
		for (final String folder : folders) {
			final Texture texture = loadTexture(folder + file);
			if (texture != null) {
				return texture;
			}
		}
		return null;
	}

	private Texture loadTexture(final String path) {
		try {
			return ImageUtils.getAnyExtensionTexture(this.viewer.dataSource, path);
		}
		catch (final RuntimeException e) {
			return null;
		}
	}

	/** The width the interface is laid out in: frames are placed from the left of that, not of the whole screen. */
	private float uiWidth() {
		return this.uiViewport instanceof ExtendViewport ? ((ExtendViewport) this.uiViewport).getMinWorldWidth()
				: this.uiViewport.getWorldWidth();
	}

	/** The phone's panel hangs from the top of the screen, centered; the screen's shape can change. */
	private void anchorPhone() {
		final float inset = GameUI.convertY(this.uiViewport, PHONE_INSET);
		final float collapsedSize = GameUI.convertY(this.uiViewport, PHONE_ROW) + (2 * inset);
		final float width = this.collapsed ? collapsedSize : this.panelWidth;
		this.laidOutWidth = uiWidth();
		this.holder.addAnchor(new AnchorDefinition(FramePoint.TOPLEFT, (this.laidOutWidth - this.panelWidth) / 2,
				-GameUI.convertY(this.uiViewport, PHONE_TOP)));
		this.holder.setWidth(width);
		this.holder.setHeight(this.collapsed ? collapsedSize : this.panelHeight);
		this.holder.positionBounds(this.rootFrame, this.uiViewport);
	}

	private void showContent(final boolean shown) {
		this.content.setVisible(shown);
		for (final CommandCardIcon button : this.buttons) {
			button.setVisible(shown);
		}
		this.timeline.setVisible(shown);
	}

	private void setCollapsed(final boolean collapsed) {
		this.collapsed = collapsed;
		showContent(!collapsed);
		if (collapsed) {
			this.visionMenu.getPopupMenuFrame().setVisible(false);
		}
		if (this.collapseButton != null) {
			final Texture art = collapsed ? this.expandTexture : this.collapseTexture;
			if (art != null) {
				this.collapseButton.setCommandButtonData(art, 0, 5, 0, false, false, false, "", "", '\0', 0, 0, 0, 0,
						false, 0, 0, -1);
			}
		}
		anchorPhone();
	}

	private void listVisionChoices() {
		final CSimulation game = this.viewer.simulation;
		int people = 0;
		for (int i = 0; i < this.viewer.getGameData().getMaxPlayers(); i++) {
			final CPlayer player = game.getPlayer(i);
			if (this.viewer.isReplayVisionPlayer(player) && (player.getController() == CMapControl.USER)) {
				people++;
			}
		}
		// A replay of one person against the computer has no All Players (measured).
		if (people > 1) {
			this.visionChoices.add(War3MapViewer.REPLAY_VISION_ALL_PLAYERS);
			final String allPlayers = this.rootFrame.getTemplates().getDecoratedString("ALL_PLAYERS");
			// The older game versions have no such text, only "All".
			this.visionNames.add(!"ALL_PLAYERS".equals(allPlayers) ? allPlayers
					: this.rootFrame.getTemplates().getDecoratedString("ALL"));
		}
		for (int i = 0; i < this.viewer.getGameData().getMaxPlayers(); i++) {
			final CPlayer player = game.getPlayer(i);
			if (!this.viewer.isReplayVisionPlayer(player)) {
				continue;
			}
			this.visionChoices.add(i);
			this.visionNames.add("|cff" + MeleeChat.playerTextHex(player.getColor()) + playerName(player) + "|r");
		}
	}

	private void fillVisionMenu(final boolean touch) {
		final MenuFrame menu = (MenuFrame) this.visionMenu.getPopupMenuFrame();
		this.visionMenuRoom = -1;
		if (touch) {
			menu.setItemHeight(GameUI.convertY(this.uiViewport, TOUCH_HEIGHT));
		}
		this.visionItemHeight = menu.getItemHeight();
		setVisionItems(menu);
		menu.clearFramePointAssignments();
		if (this.phone) {
			// The phone's panel is at the top of the screen: the menu opens downwards.
			menu.addSetPoint(new SetPoint(FramePoint.TOPLEFT, this.visionMenu, FramePoint.BOTTOMLEFT, 0, 0));
			menu.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, this.visionMenu, FramePoint.BOTTOMRIGHT, 0, 0));
		}
		else {
			// The panel is at the bottom of the screen: the menu opens upwards (measured). It closes the gap the two
			// borders' empty edges leave, where half of the label behind it would show.
			menu.addSetPoint(new SetPoint(FramePoint.BOTTOMLEFT, this.visionMenu, FramePoint.TOPLEFT, 0,
					-y(MENU_OVERLAP)));
			menu.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, this.visionMenu, FramePoint.TOPRIGHT, 0,
					-y(MENU_OVERLAP)));
		}
	}

	private void setVisionItems(final MenuFrame menu) {
		final List<MenuItem> items = new ArrayList<>();
		for (final String name : this.visionNames) {
			items.add(new MenuItem(name, -2));
		}
		menu.setItems(this.uiViewport, items);
	}

	/**
	 * With many players the open menu would run off the screen: its items are made lower until it fits between the
	 * menu's button and the screen's edge, which is only known once the panel is placed on this screen.
	 */
	private void fitOpenVisionMenu() {
		final MenuFrame menu = (MenuFrame) this.visionMenu.getPopupMenuFrame();
		if (!menu.isVisible() || (this.visionItemHeight < 0)) {
			return;
		}
		final Rectangle button = this.visionMenu.getRenderBounds();
		final float room = (this.phone ? button.y : this.uiViewport.getWorldHeight() - (button.y + button.height))
				- GameUI.convertY(this.uiViewport, MENU_SCREEN_MARGIN);
		if (room == this.visionMenuRoom) {
			return;
		}
		this.visionMenuRoom = room;
		final float itemHeight = Math.min(this.visionItemHeight,
				(room - (2 * menu.getBorder())) / this.visionNames.size());
		if (itemHeight != menu.getItemHeight()) {
			menu.setItemHeight(itemHeight);
			setVisionItems(menu);
			menu.positionBounds(this.rootFrame, this.uiViewport);
		}
	}

	/** The computer's slot has no name in a replay; the original calls it by its number (measured). */
	private String playerName(final CPlayer player) {
		if (player.getController() == CMapControl.COMPUTER) {
			return this.rootFrame.getTemplates().getDecoratedString("PLAYER") + " " + (player.getId() + 1);
		}
		return player.getName();
	}

	/**
	 * The camera starts at the recorded local player's start location, as it did in the recorded game. A game that
	 * only computers played was watched from a slot nobody played, whose start location is nowhere in the game: the
	 * first player who played is shown instead.
	 */
	private void lookAtStartOfRecordedPlayer() {
		int player = this.viewer.getLocalPlayerIndex();
		if (!this.visionChoices.contains(player)) {
			player = -1;
			for (final int choice : this.visionChoices) {
				if (choice >= 0) {
					player = choice;
					break;
				}
			}
		}
		if (player < 0) {
			return;
		}
		final float[] start = this.viewer.simulation.getPlayer(player).getStartLocation();
		this.camera.target.x = start[0];
		this.camera.target.y = start[1];
	}

	private int defaultVisionIndex() {
		final int recording = this.viewer.getLocalPlayerIndex();
		final int index = this.visionChoices.indexOf(recording);
		return index >= 0 ? index : 0;
	}

	private void chooseVision(final int index) {
		if ((index < 0) || (index >= this.visionChoices.size())) {
			return;
		}
		this.rootFrame.setText(this.visionTitle, this.visionNames.get(index));
		this.viewer.setReplayVision(this.visionChoices.get(index), this.fogCheckBox.isChecked());
		this.host.viewingPlayerChanged();
		this.lastLife.clear();
	}

	private void visionChanged() {
		this.viewer.setReplayVision(this.viewer.getReplayVisionPlayer(), this.fogCheckBox.isChecked());
	}

	@Override
	public void onClick(final int abilityHandleId, final int orderId, final boolean rightClick) {
		if (rightClick) {
			return;
		}
		switch (orderId) {
		case ACTION_PAUSE:
			togglePause();
			break;
		case ACTION_SPEED_UP:
			changeSpeed(1);
			break;
		case ACTION_SPEED_DOWN:
			changeSpeed(-1);
			break;
		case ACTION_RESTART:
			this.host.restart(0);
			break;
		case ACTION_COLLAPSE:
			setCollapsed(!this.collapsed);
			break;
		default:
			break;
		}
	}

	@Override
	public void openMenu(final int orderId) {
	}

	public void togglePause() {
		this.paused = !this.paused;
		this.viewer.setGamePaused(War3MapViewer.PauseSource.REPLAY, this.paused);
	}

	public boolean isPaused() {
		return this.paused;
	}

	public void changeSpeed(final int steps) {
		this.speedIndex = Math.max(0, Math.min(SPEEDS.length - 1, this.speedIndex + steps));
		this.viewer.setReplaySpeed(SPEEDS[this.speedIndex]);
		showSpeed();
	}

	/**
	 * Plays on to a step (forward: the steps go by undrawn; back: the replay starts again from its beginning and goes
	 * on to the step undrawn), as the time bar's click asks.
	 */
	public void seekTo(final int requestedTick) {
		final int tick = Math.max(0, Math.min(requestedTick, this.playback.getLastTick() - SEEK_END_MARGIN));
		final int now = shownTick();
		if (this.seeking || this.viewer.isFastForwarding() || (tick == now)) {
			return;
		}
		if (tick < now) {
			this.host.restart(tick);
			return;
		}
		this.seeking = true;
		final boolean wasPaused = this.paused;
		if (wasPaused) {
			this.viewer.setGamePaused(War3MapViewer.PauseSource.REPLAY, false);
		}
		this.lastLife.clear();
		this.playback.skipTo(tick, () -> {
			this.seeking = false;
			if (wasPaused) {
				this.viewer.setGamePaused(War3MapViewer.PauseSource.REPLAY, true);
			}
		});
	}

	/**
	 * The step the picture shows. A seek runs the steps on the render thread while the simulation thread waits (no
	 * frames are shown meanwhile), so the bar follows the simulation itself then.
	 */
	private int shownTick() {
		return this.viewer.isFastForwarding() ? this.viewer.simulation.getGameTurnTick()
				: this.viewer.getPresentedTick();
	}

	private void showSpeed() {
		final float speed = SPEEDS[this.speedIndex];
		this.rootFrame.setText(this.speedMultiplier,
				speed < 1 ? "1/" + Math.round(1 / speed) + "X" : Math.round(speed) + "X");
		placeSpeed();
		// "Speed" follows the number, which changes its width.
		this.speedAt.positionBounds(this.rootFrame, this.uiViewport);
		this.speedMultiplier.positionBounds(this.rootFrame, this.uiViewport);
		this.speedLabel.positionBounds(this.rootFrame, this.uiViewport);
	}

	private static String clock(final int second) {
		return String.format(Locale.ROOT, "%02d:%02d:%02d", second / 3600, (second / 60) % 60, second % 60);
	}

	/** The replay's keys, as the tooltips name them: P pauses, + and - change the speed. */
	public boolean keyDown(final int keycode) {
		switch (keycode) {
		case Input.Keys.P:
		case Input.Keys.PAUSE:
			togglePause();
			return true;
		case Input.Keys.PLUS:
		case Input.Keys.EQUALS:
		case Input.Keys.NUMPAD_ADD:
			changeSpeed(1);
			return true;
		case Input.Keys.MINUS:
		case Input.Keys.NUMPAD_SUBTRACT:
			changeSpeed(-1);
			return true;
		default:
			return false;
		}
	}

	public UIFrame getFrame() {
		return this.holder;
	}

	public void setVisible(final boolean visible) {
		this.holder.setVisible(visible);
		if (!visible) {
			this.visionMenu.getPopupMenuFrame().setVisible(false);
		}
	}

	public void update(final float deltaTime) {
		followScreen();
		if (this.phone && (this.laidOutWidth != uiWidth())) {
			anchorPhone();
		}
		fitOpenVisionMenu();
		if (!this.phone && (this.visionLabel != null)) {
			// The open menu stands over the label and would leave a part of its first letter beside it.
			this.visionLabel.setVisible(!this.visionMenu.getPopupMenuFrame().isVisible());
		}
		final int tick = shownTick();
		final int second = (int) (tick * WarsmashConstants.SIMULATION_STEP_TIME);
		if (second != this.shownSecond) {
			this.shownSecond = second;
			this.rootFrame.setText(this.elapsedTime, clock(second) + " / " + this.totalText);
		}
		final int lastTick = Math.max(1, this.playback.getLastTick());
		this.statusBar.setValue(Math.min(1f, tick / (float) lastTick));
		if (this.cameraCheckBox.isChecked()) {
			followAction(deltaTime);
		}
	}

	private static long unitKey(final int handle, final int serial) {
		return ((long) handle << 32) | (serial & 0xFFFFFFFFL);
	}

	/**
	 * Auto Camera: every few seconds the camera pans to where the shown player's units (or anyone's, with all players
	 * shown) lost the most life since the last look, if that is away from where it looks.
	 */
	private void followAction(final float deltaTime) {
		this.autoCameraTime += deltaTime;
		if ((this.autoCameraTime < AUTO_CAMERA_INTERVAL) || this.paused || this.seeking) {
			return;
		}
		this.autoCameraTime = 0;
		final int vision = this.viewer.getReplayVisionPlayer();
		final PresentationClock clock = this.viewer.getPresentation();
		final SimFrame frame = clock == null ? null : clock.frameBefore();
		if ((clock != null) && (frame == null)) {
			return;
		}
		final float[] loss = new float[3];
		if (frame != null) {
			// the units of the frame on screen: the simulation thread may be changing the live ones
			final UnitFrameState units = frame.units;
			for (int row = 0; row < units.count; row++) {
				final int flags = units.flags[row];
				final float life = (flags & UnitFrameState.DEAD) != 0 ? 0 : units.life[row];
				final Float before = this.lastLife.put(unitKey(units.handle[row], units.serial[row]), life);
				if ((before == null) || (life >= before) || ((flags & UnitFrameState.HIDDEN) != 0)) {
					continue;
				}
				final int owner = units.owner[row];
				final boolean watched = (vision == War3MapViewer.REPLAY_VISION_ALL_PLAYERS)
						? ((owner < UiFrameState.PLAYER_SLOTS) && (((frame.ui.replayPlayerMask >>> owner) & 1) != 0))
						: (owner == vision);
				if (!watched || ((flags & UnitFrameState.VISIBLE_TO_LOCAL) == 0)) {
					continue;
				}
				final float damage = before - life;
				loss[0] += units.x[row] * damage;
				loss[1] += units.y[row] * damage;
				loss[2] += damage;
			}
			this.lastLife.keySet().removeIf((key) -> {
				final int row = units.indexOf((int) (key >>> 32), (int) key.longValue());
				return (row < 0) || ((units.flags[row] & UnitFrameState.DEAD) != 0);
			});
		}
		else {
			for (final CUnit unit : this.viewer.simulation.getUnits()) {
				final float life = unit.isDead() ? 0 : unit.getLife();
				final Float before = this.lastLife.put(unitKey(unit.getHandleId(), unit.getCreationSerial()), life);
				if ((before == null) || (life >= before) || unit.isHidden()) {
					continue;
				}
				final boolean watched = (vision == War3MapViewer.REPLAY_VISION_ALL_PLAYERS)
						? this.viewer.isReplayVisionPlayer(this.viewer.simulation.getPlayer(unit.getPlayerIndex()))
						: (unit.getPlayerIndex() == vision);
				if (!watched || !this.viewer.isShownToViewer(unit)) {
					continue;
				}
				final float damage = before - life;
				loss[0] += unit.getX() * damage;
				loss[1] += unit.getY() * damage;
				loss[2] += damage;
			}
			this.lastLife.keySet().removeIf((key) -> {
				final CUnit unit = this.viewer.simulation.getUnit((int) (key >>> 32));
				return (unit == null) || (unit.getCreationSerial() != (int) key.longValue()) || unit.isDead();
			});
		}
		final float sumX = loss[0];
		final float sumY = loss[1];
		final float lost = loss[2];
		if (lost <= 0) {
			return;
		}
		final float x = sumX / lost;
		final float y = sumY / lost;
		final float dx = x - this.camera.target.x;
		final float dy = y - this.camera.target.y;
		if (((dx * dx) + (dy * dy)) >= (AUTO_CAMERA_MIN_DISTANCE * AUTO_CAMERA_MIN_DISTANCE)) {
			this.camera.panToTimed(x, y, AUTO_CAMERA_PAN_TIME);
		}
	}

	/**
	 * The time bar's touch area, over the bar and as tall as a finger asks: a click on it seeks to the step at that
	 * place, a drag moves where it will go.
	 */
	private final class Timeline extends AbstractRenderableFrame implements ClickableFrame {
		private float pointerX;

		private Timeline(final UIFrame parent) {
			super("SmashReplayTimeline", parent);
		}

		@Override
		protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
		}

		@Override
		protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont,
				final GlyphLayout glyphLayout) {
		}

		private boolean hits(final float screenX, final float screenY) {
			if (!isVisible() || !ReplayPanel.this.holder.isVisible() || ReplayPanel.this.seeking) {
				return false;
			}
			if (!this.renderBounds.contains(screenX, screenY)) {
				return false;
			}
			this.pointerX = screenX;
			return true;
		}

		@Override
		public UIFrame touchDown(final float screenX, final float screenY, final int button) {
			return hits(screenX, screenY) ? this : null;
		}

		@Override
		public UIFrame touchUp(final float screenX, final float screenY, final int button) {
			return hits(screenX, screenY) ? this : null;
		}

		@Override
		public UIFrame getFrameChildUnderMouse(final float screenX, final float screenY) {
			return hits(screenX, screenY) ? this : null;
		}

		@Override
		public void mouseDown(final GameUI gameUI, final Viewport uiViewport) {
		}

		@Override
		public void mouseUp(final GameUI gameUI, final Viewport uiViewport) {
		}

		@Override
		public void mouseEnter(final GameUI gameUI, final Viewport uiViewport) {
		}

		@Override
		public void mouseExit(final GameUI gameUI, final Viewport uiViewport) {
		}

		@Override
		public void onClick(final int button) {
			final SimpleStatusBarFrame bar = ReplayPanel.this.statusBar;
			final float left = bar.getFramePointX(FramePoint.LEFT);
			final float width = bar.getFramePointX(FramePoint.RIGHT) - left;
			if (width <= 0) {
				return;
			}
			final float fraction = Math.max(0f, Math.min(1f, (this.pointerX - left) / width));
			seekTo(Math.round(fraction * ReplayPanel.this.playback.getLastTick()));
		}

		@Override
		public String getSoundKey() {
			return SOUND_KEY_INTERFACE_CLICK;
		}

		@Override
		public void mouseDragged(final GameUI rootFrame, final Viewport uiViewport, final float x, final float y) {
			this.pointerX = x;
		}
	}
}
