package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.UnaryOperator;

import com.etheller.warsmash.input.PointerHolder;
import com.etheller.warsmash.launcher.ButtonFlash;
import com.etheller.warsmash.parsers.jass.ai.AITrace;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.BugShot;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameMarks;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayPlayback;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplayRecording;
import com.etheller.warsmash.viewer5.handlers.w3x.replay.ReplaySession;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.CSoundMixer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CCameraField;
import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer.ShapeType;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.TimeUtils;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.FocusableFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.warsmash.input.touch.ArenaSetting;
import com.etheller.warsmash.input.touch.ArenaSettings;
import com.etheller.warsmash.input.touch.PointKind;
import com.etheller.warsmash.input.touch.PointerEvent;
import com.etheller.warsmash.input.touch.TouchHudGeometry;
import com.etheller.warsmash.input.touch.TouchInputRouter;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.input.touch.VirtualCursor;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.FrameTemplatePrefetch;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.parsers.fdf.datamodel.BackdropCornerFlags;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.Vector4Definition;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.BackdropFrame;
import com.etheller.warsmash.parsers.fdf.frames.ColorCodedText;
import com.etheller.warsmash.parsers.fdf.frames.FadingSpriteBatch;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.StandAloneBackdrop;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.parsers.jass.OsKeys;
import com.etheller.warsmash.parsers.jass.Jass2.RootFrameListener;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.DebugPaths;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.lan.LanPlay;
import com.etheller.warsmash.lan.LockstepTurnManager;
import com.etheller.warsmash.lan.ui.LanOverlay;
import net.warsmash.lan.protocol.LanProtocol;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel.SplatMover;
import com.etheller.warsmash.viewer5.handlers.w3x.TextTag;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPreset;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraRates;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.SmoothedGroundHeight;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.UnitIconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderItem;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.commandbuttons.CommandButtonListener;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.OncePerStep;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.PlayerPanelState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CPlayerStateListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidgetFilterFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CWidgetAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitStateListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityView;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerColor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandHost;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerGameResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManagerEntry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.RaceSkins;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.MeleeUIAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.ClickableFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandCardCommandListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.QueueIconListener;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.replay.ReplayPanel;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

public class MeleeUI implements CUnitStateListener, CommandButtonListener, CommandCardCommandListener,
		QueueIconListener, CommandErrorListener, CPlayerStateListener, WarsmashUI, WarsmashToggleableUI,
		War3MapViewer.InterfaceStateKeeper {
	private final ActionRate actionRate = new ActionRate();
	private final PerfIndicator perfIndicator = new PerfIndicator(this.actionRate);
	private final TouchMarker touchMarker = new TouchMarker();
	final HeatRelief heatRelief = new HeatRelief(new HeatRelief.World() {
		@Override
		public float getRenderScale() {
			return MeleeUI.this.war3MapViewer.getRenderScale();
		}

		@Override
		public void setRenderScale(final float scale) {
			MeleeUI.this.war3MapViewer.setRenderScale(scale);
		}
	});
	private final Rectangle heroButtonsArea = new Rectangle();
	private final PanelSetGate panelSetGate = new PanelSetGate();
	private static final float PANEL_TIP_REFRESH_PERIOD = 0.25f;
	private static final float CLASSIC_CONSOLE_BACKDROP_HEIGHT = 0.13f;
	/**
	 * Floating text: a text tag's height is a part of the screen's, for the font as for the line spacing, and lines
	 * wrap at a quarter of the width.
	 */
	private static final float TEXT_TAG_SIZE_PER_HEIGHT = 0.6f;

	/** The size of the font and of a line of floating text, in the interface's 0.8 x 0.6 units. */
	static float textTagSize(final float tagHeight) {
		return tagHeight * TEXT_TAG_SIZE_PER_HEIGHT;
	}

	private static final float TEXT_TAG_WRAP_WIDTH = 0.2f;
	/** The black shadow straight under floating text. */
	private static final float TEXT_TAG_SHADOW_OFFSET_Y = 0.6f * 0.0015f;
	static final float CHAT_MESSAGE_SECONDS = 10;
	static final String BUILDING_PATHING_PREVIEW_KEY = "buildingPathingPreview";
	public static final float DEFAULT_COMMAND_CARD_ICON_WIDTH = 0.039f;
	public static final float DEFAULT_INVENTORY_ICON_WIDTH = 0.03125f;
	static final int COMMAND_CARD_WIDTH = 4;
	static final int COMMAND_CARD_HEIGHT = 3;
	static final int INVENTORY_HEIGHT = 3;

	static final Vector2 screenCoordsVector = new Vector2();
	static final Vector3 clickLocationTemp = new Vector3();
	static final int BUFF_DISPLAY_MAX = 8;
	final MeleeUICommands commands = new MeleeUICommands(this);
	final MeleeUIInfoPanel infoPanel = new MeleeUIInfoPanel(this);
	final MeleeUITooltips tooltips = new MeleeUITooltips(this);
	final MeleeUIInput input = new MeleeUIInput(this);
	final MeleeUIControlGroups groups = new MeleeUIControlGroups(this);
	private HudLayoutEditor layoutEditor;
	final MeleeUIMenus menus = new MeleeUIMenus(this);
	final MeleeUIMessages messages = new MeleeUIMessages(this);
	/** The clock's housing in the 0.8 by 0.6 design: half its width and its height under the top. */
	static final float CLOCK_HALF_WIDTH = 0.045f;
	static final float CLOCK_HEIGHT = 0.048f;
	final MeleeUIMultiboard multiboard = new MeleeUIMultiboard(this);
	final MeleeUITeamResources teamResources = new MeleeUITeamResources(this);
	final MeleeUIMinimapPanel minimapPanel = new MeleeUIMinimapPanel(this);
	final MeleeUICinematics cinematics = new MeleeUICinematics(this);
	private PortraitLipSync lipSync;
	final MeleeUIOriginFrames originFrames = new MeleeUIOriginFrames(this);
	FrameEventSink frameEvents;
	/** The frame templates of the interface; they are read ahead while the map loads. */
	public static final String FRAME_DEF_TOC = "UI\\FrameDef\\FrameDef.toc";
	public static final String SMASH_FRAME_DEF_TOC = "UI\\FrameDef\\SmashFrameDef.toc";

	final DataSource dataSource;
	final ExtendViewport uiViewport;
	final Scene uiScene;
	final Scene portraitScene;
	final GameCameraManager cameraManager;
	final War3MapViewer war3MapViewer;
	private final RootFrameListener rootFrameListener;
	GameUI rootFrame;
	UIFrame consoleUI;
	UIFrame resourceBar;
	StringFrame resourceBarGoldText;
	StringFrame resourceBarLumberText;
	StringFrame resourceBarSupplyText;
	StringFrame resourceBarUpkeepText;
	SpriteFrame timeIndicator;
	StringFrame unitLifeText;
	StringFrame unitManaText;
	MeleeUIInfoPanel.Portrait portrait;
	final Rectangle tempRect = new Rectangle();
	private final Rectangle touchScrollRect = new Rectangle();

	// tooltip
	UIFrame tooltipFrame;

	// hovertip
	UIFrame hovertipFrame;
	StringFrame hovertipText;

	SimpleFrame simpleInfoPanelUnitDetail;
	StringFrame simpleNameValue;
	StringFrame simpleClassValue;
	StringFrame simpleBuildingActionLabel;
	SimpleStatusBarFrame simpleBuildTimeIndicator;
	SimpleStatusBarFrame simpleHeroLevelBar;
	SimpleStatusBarFrame simpleProgressIndicator;

	final BuffBarIcon[] buffBarIcons = new BuffBarIcon[BUFF_DISPLAY_MAX];
	int currentBuffBarIconIndex = 0;

	UIFrame simpleInfoPanelBuildingDetail;
	StringFrame simpleBuildingNameValue;
	StringFrame simpleBuildingBuildingActionLabel;
	SimpleStatusBarFrame simpleBuildingBuildTimeIndicator;
	final QueueIcon[] queueIconFrames = new QueueIcon[WarsmashConstants.BUILD_QUEUE_SIZE];
	QueueIcon selectWorkerInsideFrame;
	final UIFrame[] selectedUnitHighlightBackdrop = new UIFrame[WarsmashConstants.MAX_SELECTION_SIZE];
	final MultiSelectionIcon[] selectedUnitFrames = new MultiSelectionIcon[WarsmashConstants.MAX_SELECTION_SIZE];
	HeroBarIcon idleWorkerIcon;
	SimpleFrame heroBar;
	boolean userUIEnabled = true;
	final CineFilter cineFilter = new CineFilter();
	final List<CUnit> idleWorkers = new ArrayList<>();

	UIFrame attack1Icon;
	StringFrame attack1InfoPanelIconLevel;
	UIFrame attack2Icon;
	StringFrame attack2InfoPanelIconLevel;
	UIFrame armorIcon;
	StringFrame armorInfoPanelIconLevel;
	UIFrame rankIcon;
	UIFrame foodIcon;
	UIFrame goldIcon;

	UIFrame heroInfoPanel;

	SimpleFrame inventoryBarFrame;
	StringFrame inventoryTitleFrame;
	final int inventoryWidth;
	final CommandCardIcon[][] inventoryIcons;
	Texture consoleInventoryNoCapacityTexture;

	final CommandCardIcon[][] commandCard = new CommandCardIcon[COMMAND_CARD_HEIGHT][COMMAND_CARD_WIDTH];

	RenderUnit selectedUnit;
	final List<Integer> subMenuOrderIdStack = new ArrayList<>();

	UIFrame inventoryCover;
	SpriteFrame cursorFrame;
	private Scene cursorScene;
	private boolean cursorHiddenForFinger;
	MeleeUIMinimap meleeUIMinimap;
	private MinimapLayerFrame minimapLayer;
	/**
	 * The multiboard, the leaderboard and the timer dialogs go under it and over the frames and the dialogs a map makes,
	 * whenever those are made: Reforged shows the multiboard over a map's window.
	 */
	private UIFrame boardLayer;
	MeleeAllianceDialog allianceDialog;
	MeleeQuestDialog questDialog;
	final HeroPanels heroPanels = new HeroPanels(this);
	private boolean tipOverHeroPanel;
	MeleeChat chat;
	MeleeMessageLog messageLog;
	float questButtonFlashTime = ButtonFlash.OFF;
	MeleeScoreScreen scoreScreen;
	final CPlayerUnitOrderListener unitOrderListener;
	/** The player's order listener without the watch of the Hero Arena scheme, for the orders the minions think of. */
	private final CPlayerUnitOrderListener minionOrders;
	CAbilityView activeCommand;
	int activeCommandOrderId;
	RenderUnit activeCommandUnit;
	MdxComplexInstance cursorModelInstance = null;
	MdxComplexInstance rallyPointInstance = null;
	Pixmap cursorModelUnderneathPathingRedGreenPixmap;
	Texture cursorModelUnderneathPathingRedGreenPixmapTexture;
	SplatModel cursorModelUnderneathPathingRedGreenSplatModel;
	SplatMover placementCursor = null;

	int selectedSoundCount = 0;

	// TODO these corrections are used for old hardcoded UI stuff, we should
	// probably remove them later
	final float widthRatioCorrection;
	final float heightRatioCorrection;
	ClickableFrame mouseDownUIFrame;
	ClickableFrame mouseOverUIFrame;
	SimpleFrame smashSimpleInfoPanel;
	final CPlayer localPlayer;
	MeleeUIAbilityActivationReceiver meleeUIAbilityActivationReceiver;
	List<RenderUnit> selectedUnits = Collections.emptyList();
	final List<List<RenderUnit>> controlGroups = new ArrayList<>();
	Set<RenderUnit> dragSelectPreviewUnits = new HashSet<>();
	private Set<RenderUnit> dragSelectPreviewUnitsUpcoming = new HashSet<>();
	private final Consumer<RenderUnit> dragSelectPreviewEnum = new Consumer<RenderUnit>() {
		@Override
		public void accept(final RenderUnit renderUnit) {
			final UnitFrameView view = MeleeUI.this.unitView;
			if (view.unit(renderUnit) && !view.isDead() && view.isSelectableByLocal()
					&& MeleeUI.this.dragSelectPreviewUnitsUpcoming.add(renderUnit)) {
				if (!view.isInvulnerable()) {
					MeleeUI.this.tooltips.positionUnitBars(renderUnit);
				}
				if (!MeleeUI.this.dragSelectPreviewUnits.contains(renderUnit) && isSelectionOn(DRAG_SELECT_UI_OFF)) {
					MeleeUI.this.war3MapViewer.showUnitMouseOverHighlight(renderUnit);
				}
			}
		}
	};
	private final int[] controlGroupBarSizes = new int[ControlGroupBar.SLOT_COUNT];
	private final Texture[] controlGroupBarIcons = new Texture[ControlGroupBar.SLOT_COUNT];
	// The Hero Arena scheme's bar of both teams' heroes and the ring under the left thumb, made on first use.
	private final HeroArenaRoster arenaRoster = new HeroArenaRoster();
	private HeroArenaBar arenaBar;
	private ThumbRingView ringView;
	private final float[] stickBox = new float[3];
	private ArenaSkin arenaSkin;
	private HeroStick stick;
	private List<StickUnit> stickUnits = Collections.emptyList();
	private float stickAnchorX;
	private float stickAnchorY;
	/** Where the Way Gate the stick last walked into leads, until the stick lets go. */
	private final ArenaStickGate stickGate = new ArenaStickGate();
	private volatile CUnit arenaChosenHero;
	private RenderUnit arenaCheckedSelection;
	/** The chosen hero was seen dead and has not yet come back. */
	private boolean arenaHeroWasDead;
	private final ArenaHeroPick.Heroes<CUnit> arenaHeroCheck = new ArenaHeroPick.Heroes<CUnit>() {
		@Override
		public boolean counts(final CUnit hero) {
			return !hero.isIllusion() && !hero.isHideHeroBar() && (hero.getHeroData() != null);
		}

		@Override
		public boolean dead(final CUnit hero) {
			return hero.isDead();
		}
	};
	private int arenaHeldSlot = -1;
	private final float[] ringBounds = new float[4];
	private final float[] ringFingerPoint = new float[2];
	private ConsoleSideFill consoleSideFill;
	/**
	 * The classic desktop console ends with its own art and the world is seen beside it; on a phone the side panels
	 * fill the screen's width.
	 */
	private boolean consoleSidePanels = true;
	private final float[] heroDirection = new float[2];
	private float heroScreenX;
	private float heroScreenY;
	private boolean heroAway;
	/** The Hero Arena camera keeps to the hero since the player last acted with it, until a swipe moves it away. */
	boolean arenaFollow;
	/** The unit the Hero Arena camera follows now; a different one means the selection moved. */
	private int arenaFollowedHandle;
	/** The follow was asked for since it last looked, so that it goes on to a different unit instead of stopping. */
	private boolean arenaFollowAsked;
	private SetPoint hovertipSetPoint;
	private final Rectangle hovertipClipTemp = new Rectangle();
	private final Rectangle topHudTemp = new Rectangle();
	private UIFrame hovertipSetPointFrame;
	private final Color textTagShadowColor = new Color(0, 0, 0, 1);
	private final Color textTagDrawColor = new Color();
	CItem draggingItem;
	SimpleButtonFrame questsButton;
	private final Runnable exitGameRunnable;
	private boolean resultShownOutside;
	/** The program's configuration; null where a game has none. */
	DataTable configuration;
	SimpleFrame smashEscMenu;
	MeleeGameMenu gameMenu;
	private String mapMusicField;
	private boolean mapMusicRandom;
	private int mapMusicIndex;
	private String playingMusicField;
	private int musicVolume = 127;
	boolean menuFocusFromTouch;
	Runnable openMenuAction;
	FocusableFrame menuFocus;
	/** The text box of a map's own interface that holds the typed keys while the game menu is not up. */
	FocusableFrame scriptFocus;
	private UIFrame[] modalFrames;
	private boolean[] modalFramesShown;
	RenderWidget mouseOverUnit;
	final Vector3 lastMouseDragStart = new Vector3();
	final Vector3 lastMouseDragCameraTargetStart = new Vector3();
	final Vector3 lastMouseClickLocation = new Vector3();

	final List<SimpleStatusBarFrame> hpBarFrames = new ArrayList<>();
	int hpBarFrameIndex = 0;
	int heroBarIndex = 0;
	/** Whether this frame's bars of the unit under the mouse were drawn. */
	boolean mouseOverBarsShown;
	boolean allowDrag;
	String[] includeFrames;
	String[] ignoreFrames;
	private final ShapeRenderer shapeRenderer = new ShapeRenderer();
	int draggingMouseButton;
	MusicPlayer musicPlayer;
	private int shownButtonEffectsVersion;
	final List<CTimerDialog> timerDialogs = new java.util.concurrent.CopyOnWriteArrayList<>();
	final List<CScriptDialog> scriptDialogs = new ArrayList<>();
	int lastScriptDialogShown;
	/** The dialog shown last; the only one that can be on the screen. */
	CScriptDialog pausingScriptDialog;
	static final int SCRIPT_DIALOG_PAUSE_STEPS = 3;
	private int simulationDrivenDepth;
	/** How many moments the player marked in this game. */
	private int markedMoments;
	/** Capture a Bug asked for a screenshot of the next frame drawn. */
	private boolean bugShotWanted;
	private final CPlayerCommandHost commandHost = new CPlayerCommandHost() {
		@Override
		public void clickDialogButton(final int playerIndex, final int dialogHandleId, final int buttonHandleId) {
			// By handle id: the list of dialogs changes order when a script clears one.
			for (final CScriptDialog dialog : MeleeUI.this.scriptDialogs) {
				if (dialog.getHandleId() == dialogHandleId) {
					for (final CScriptDialogButton button : dialog.getButtons()) {
						if (button.getHandleId() == buttonHandleId) {
							final War3MapViewer viewer = MeleeUI.this.war3MapViewer;
							final boolean clickedHere = playerIndex == viewer.getLocalPlayerIndex();
							runSimulationDriven(
									() -> button.click(dialog, viewer.simulation.getPlayer(playerIndex), clickedHere));
							return;
						}
					}
					return;
				}
			}
		}

		@Override
		public void chatMessage(final int playerIndex, final int recipient, final int recipientPlayerIndex,
				final String message) {
			receivedChat(playerIndex, recipient, recipientPlayerIndex, message);
		}

		@Override
		public void setGamePaused(final int playerIndex, final boolean paused) {
			final War3MapViewer viewer = MeleeUI.this.war3MapViewer;
			final boolean lan = viewer.isLanGame();
			int remaining = -1;
			// A referee pauses from the seat nobody plays, and as often as it likes.
			final boolean referee = lan && viewer.simulation.getPlayer(playerIndex)
					.getSlotState() != CPlayerSlotState.PLAYING;
			final String who = referee ? MeleeUI.this.rootFrame.smashString("SMASH_A_REFEREE", "A referee")
					: viewer.simulation.getPlayer(playerIndex).getName();
			if (lan && paused && !referee) {
				// Counted from the commands every machine gets, so every machine refuses the same pauses.
				if (viewer.isGamePaused(War3MapViewer.PauseSource.PLAYER)) {
					return;
				}
				final int used = MeleeUI.this.pausesUsed.merge(playerIndex, 1, Integer::sum);
				if (used > LanPlay.PAUSES_PER_PLAYER) {
					MeleeUI.this.pausesUsed.put(playerIndex, LanPlay.PAUSES_PER_PLAYER);
					Log.warn("LAN: " + viewer.simulation.getPlayer(playerIndex).getName() + " has no pauses left");
					if (playerIndex == viewer.getLocalPlayerIndex()) {
						MeleeUI.this.messages.displayTimedText(0, 0, 5,
								MeleeUI.this.rootFrame.smashString("SMASH_NO_PAUSES_LEFT", "You have no pauses left."));
					}
					return;
				}
				remaining = LanPlay.PAUSES_PER_PLAYER - used;
			}
			viewer.setGamePaused(War3MapViewer.PauseSource.PLAYER, paused);
			if (paused) {
				String text = MeleeUI.this.rootFrame.getTemplates().getDecoratedString("PAUSE_GAME_NOTIFY_NO_TIMEOUT")
						.replace("%s", who);
				if (remaining >= 0) {
					text += " (" + String.format(Locale.ROOT, remaining == 1
							? MeleeUI.this.rootFrame.smashString("SMASH_PAUSE_REMAINING", "%d pause remaining")
							: MeleeUI.this.rootFrame.smashString("SMASH_PAUSES_REMAINING", "%d pauses remaining"),
							remaining) + ")";
					Log.warn("LAN: " + who + " paused the game, " + remaining + " pauses remaining");
				}
				MeleeUI.this.messages.displayTimedText(0, 0, 10, text);
			}
			else if (lan) {
				Log.warn("LAN: " + who + " resumed the game");
			}
		}

		@Override
		public void minimapSignal(final int playerIndex, final float x, final float y) {
			// The sender's own signal is already shown when it was sent.
			if ((playerIndex != MeleeUI.this.war3MapViewer.getLocalPlayerIndex())
					&& MeleeUI.this.war3MapViewer.simulation.getPlayer(playerIndex)
							.hasAlliance(MeleeUI.this.war3MapViewer.getLocalPlayerIndex(), CAllianceType.PASSIVE)) {
				MeleeUI.this.minimapPanel.showMinimapSignal(playerIndex, x, y);
			}
		}
	};
	/**
	 * The commands are applied in the simulation's steps, but what they do belongs to the interface and the game's
	 * screens: a dialog's quit button leaves the game. With the simulation on its own thread the step waits while the
	 * render thread does it, as for a script's native; the render thread holds the simulation then, so leaving the game
	 * from there does not wait for the step.
	 */
	private CPlayerCommandHost onRenderThread(final CPlayerCommandHost host) {
		final War3MapViewer viewer = this.war3MapViewer;
		return new CPlayerCommandHost() {
			@Override
			public void chatMessage(final int playerIndex, final int recipient, final int recipientPlayerIndex,
					final String message) {
				viewer.onRenderThread(() -> host.chatMessage(playerIndex, recipient, recipientPlayerIndex, message));
			}

			@Override
			public void clickDialogButton(final int playerIndex, final int dialogHandleId,
					final int buttonHandleId) {
				viewer.onRenderThread(() -> host.clickDialogButton(playerIndex, dialogHandleId, buttonHandleId));
			}

			@Override
			public void setGamePaused(final int playerIndex, final boolean paused) {
				viewer.onRenderThread(() -> host.setGamePaused(playerIndex, paused));
			}

			@Override
			public void minimapSignal(final int playerIndex, final float x, final float y) {
				viewer.onRenderThread(() -> host.minimapSignal(playerIndex, x, y));
			}
		};
	}

	/** Pauses each player of a LAN game has used. */
	private final Map<Integer, Integer> pausesUsed = new HashMap<>();
	private LanOverlay lanOverlay;
	int leaderboardSlot = -1;
	private final DataTable musicSLK;

	public int[][] commandCardGridHotkeys = { { Input.Keys.Q, Input.Keys.W, Input.Keys.E, Input.Keys.R },
			{ Input.Keys.A, Input.Keys.S, Input.Keys.D, Input.Keys.F },
			{ Input.Keys.Z, Input.Keys.X, Input.Keys.C, Input.Keys.V } };

	private boolean showing;
	UIFrame upperButtonBar;
	UIFrame cinematicPanel;
	UIFrame minimapButtonBar;
	boolean minimapSignalTargeting;
	final java.util.Map<UIFrame, Integer> timerDialogSlots = new java.util.IdentityHashMap<>();
	int hoveredPanelTip = -1;
	/** Where the mouse rests outside the clickable frames, in UI coordinates; NaN when nowhere. */
	float panelTipX = Float.NaN;
	float panelTipY;
	private float panelTipRefreshTime;
	UIFrame simpleInfoPanelItemDetail;
	StringFrame simpleItemNameValue;
	StringFrame simpleItemDescriptionValue;
	UIFrame simpleInfoPanelDestructableDetail;
	StringFrame simpleDestructableNameValue;
	SimpleFrame smashCommandButtons;
	/** A replay's panel in the command card's place; null in a game that is played. */
	ReplayPanel replayPanel;
	/** The game is played with the Reforged skin (the launcher's), which a replay's panel follows. */
	private boolean reforgedSkin;
	boolean userControlEnabled = true;
	private boolean scriptCursorHidden;
	/** EnableSelect, EnableDragSelect and EnablePreSelect: a state bit off stops the player's action, a UI bit off hides its feedback. */
	static final int SELECT_OFF = 1;
	static final int SELECT_UI_OFF = 2;
	static final int DRAG_SELECT_OFF = 4;
	static final int DRAG_SELECT_UI_OFF = 8;
	static final int PRE_SELECT_OFF = 16;
	static final int PRE_SELECT_UI_OFF = 32;
	int selectionOff;
	MeleeUICinematics.CinematicPortrait cinematicPortrait;
	boolean reforgedCinematics;
	Texture cinematicGradientTexture;
	private boolean worldFrameFullScreen;
	private boolean worldFrameInCinematic;
	private boolean worldOpenBeside;
	private Rectangle scriptWorldRect;
	private final Rectangle scriptWorldRectNow = new Rectangle();
	private final Rectangle uiViewRect = new Rectangle();
	private int worldFrameWidth;
	private int worldFrameHeight;


	boolean chatOpenEntryAfterDialog;

	final UnitFrameView unitView;
	private final Thread renderThread = Thread.currentThread();
	private final ConcurrentLinkedQueue<Runnable> simulationCalls = new ConcurrentLinkedQueue<>();
	/** Render thread: what waits for the frame of its step (see {@link #whenStepIsShown}). */
	private final ArrayDeque<Runnable> shownStepCalls = new ArrayDeque<>();
	// Kinds of change of the selected unit, each sent at most once per step (see unitStateChanged).
	static final int UNIT_LIFE = 0;
	static final int UNIT_MANA = 1;
	static final int UNIT_HIDDEN = 2;
	static final int UNIT_ORDERS = 3;
	static final int UNIT_PANEL = 4;
	static final int UNIT_RALLY = 5;
	static final int UNIT_WAYPOINTS = 6;
	static final int UNIT_STATE_KINDS = 7;
	/** Simulation thread: the changes of the selected unit sent to the interface. */
	private final OncePerStep unitStateSent = new OncePerStep(UNIT_STATE_KINDS);

	public MeleeUI(final DataSource dataSource, final ExtendViewport uiViewport, final Scene uiScene,
			final Scene portraitScene, final CameraPreset[] cameraPresets, final CameraRates cameraRates,
			final War3MapViewer war3MapViewer, final RootFrameListener rootFrameListener,
			final CPlayerUnitOrderListener unitOrderListener, final Runnable exitGameRunnable) {
		this.dataSource = dataSource;
		this.uiViewport = uiViewport;
		this.uiScene = uiScene;
		this.portraitScene = portraitScene;
		this.war3MapViewer = war3MapViewer;
		this.unitView = new UnitFrameView(war3MapViewer);
		this.inventoryWidth = war3MapViewer.getGameData().isUseNineItemInventory() ? 3 : 2;
		this.inventoryIcons = new CommandCardIcon[INVENTORY_HEIGHT][this.inventoryWidth];
		this.rootFrameListener = rootFrameListener;
		this.minionOrders = unitOrderListener;
		this.unitOrderListener = unitOrderListener == null ? null
				: new ArenaOrderWatch(unitOrderListener, this::arenaUnitActed, new ArenaOrderWatch.Orders() {
					@Override
					public void targetOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
							final int targetHandleId) {
						arenaMinionOrdered(unitHandleId, abilityHandleId, orderId);
						arenaSpellOrdered(orderId);
						arenaTargetOrdered(unitHandleId, abilityHandleId, orderId, targetHandleId);
					}

					@Override
					public void otherOrder(final int unitHandleId, final int abilityHandleId, final int orderId) {
						arenaMinionOrdered(unitHandleId, abilityHandleId, orderId);
						arenaSpellOrdered(orderId);
						arenaOtherOrdered(unitHandleId, orderId);
					}
				}, this::playerActed);
		this.exitGameRunnable = exitGameRunnable;
		war3MapViewer.setGameEndScreen(() -> endGame(true));

		this.cameraManager = new GameCameraManager(cameraPresets, cameraRates);

		this.cameraManager.setupCamera(war3MapViewer.worldScene);
		this.localPlayer = this.war3MapViewer.simulation.getPlayer(war3MapViewer.getLocalPlayerIndex());
		this.war3MapViewer.simulation.setPlayerCommandHost(onRenderThread(this.commandHost));
		final float[] startLocation = this.localPlayer.getStartLocation();
		this.cameraManager.target.x = startLocation[0];
		this.cameraManager.target.y = startLocation[1];
		this.cameraManager.setStepClock(this.war3MapViewer.simulation::getGameTurnTick,
				new SmoothedGroundHeight(war3MapViewer.terrain::getGroundHeight));
		this.cameraManager.setPresentedClock(this.war3MapViewer::getPresentedTick);

		this.widthRatioCorrection = this.uiViewport.getMinWorldWidth() / 1600f;
		this.heightRatioCorrection = this.uiViewport.getMinWorldHeight() / 1200f;

		this.localPlayer.addStateListener(this);
		this.messages.watchSharedControl();

		this.musicSLK = new DataTable(StringBundle.EMPTY);
		final String musicSLKPath = "UI\\SoundInfo\\Music.SLK";
		if (war3MapViewer.dataSource.has(musicSLKPath)) {
			try {
				this.musicSLK.readSLK(war3MapViewer.dataSource, musicSLKPath);
			}
			catch (final IOException e) {
				Log.error(e);
			}
		}

		if (war3MapViewer.getGameData().isEnableMusic()) {
			this.musicPlayer = new MusicPlayerLibGDX(dataSource, this.musicSLK);
		}
		else {
			this.musicPlayer = MusicPlayer.DO_NOTHING;
		}
		war3MapViewer.getSoundMixer().setMusicScaleListener(this.musicPlayer::optionsChanged);
		war3MapViewer.getSoundMixer().makeAudible();
	}

	/**
	 * The interface sounds a game plays from its start: clicks, rally points, item pick up, and the warnings and
	 * errors the skin names (no gold, under attack, ...).
	 */
	public List<String> getInterfaceSoundKeys() {
		final List<String> keys = new ArrayList<>(Arrays.asList(ClickableFrame.SOUND_KEY_INTERFACE_CLICK,
				ClickableFrame.SOUND_KEY_MENU_BUTTON_CLICK, ClickableFrame.SOUND_KEY_SUB_GROUP_SELECTION_CHANGE,
				"InterfaceError", "RallyPointPlace", "PlaceBuildingDefault", "AutoCastButtonClick", "MapPing",
				"ItemGet", "ItemDrop"));
		for (final String field : this.rootFrame.getSkinFieldNames()) {
			if (field.endsWith("Sound")) {
				keys.add(this.rootFrame.getSkinField(field));
			}
		}
		return keys;
	}

	/**
	 * Called "main" because this was originally written in JASS so that maps could
	 * override it, and I may convert it back to the JASS at some point.
	 */
	@Override
	public void main() {
		while (!mainNext()) {
		}
	}

	private int mainSlice;

	/**
	 * {@link #main} one slice at a time, the skin and templates, the console and its bars, the panels, then the rest, so a
	 * loading screen can draw between them.
	 *
	 * @return whether main is done
	 */
	public boolean mainNext() {
		switch (this.mainSlice++) {
		case 0:
			mainSkinAndTemplates();
			return false;
		case 1:
			mainConsoleAndBars();
			return false;
		case 2:
			mainPanels();
			return false;
		default:
			mainRest();
			return true;
		}
	}

	private void mainSkinAndTemplates() {
		// =================================
		// Load skins and templates
		// =================================
		long part = System.nanoTime();
		final CRace race = this.localPlayer.getRace();
		final CRaceManagerEntry raceEntry = this.war3MapViewer.getGameData().getRaceManager().get(race);
		final String racialSkinKey = RaceSkins.interfaceSection(this.localPlayer.getRaceSkin(),
				this.war3MapViewer.getMapInterfaceRace(), raceEntry.getKey());
		final int racialCommandIndex = raceEntry.getRaceId() - 1;

		this.rootFrame = new GameUI(this.dataSource, GameUI.loadSkin(this.dataSource, racialSkinKey, raceEntry.getKey()),
				this.uiViewport, this.uiScene, this.war3MapViewer, racialCommandIndex, this.war3MapViewer.getAllObjectData().getWts(),
				this.war3MapViewer.getGameData().getGameVersion());
		this.rootFrameListener.onCreate(this.rootFrame);
		// The interface templates are the game's: a map's file of the same name does not replace them.
		final DataSource gameData = this.war3MapViewer.getGameDataSource();
		final FrameTemplatePrefetch prefetch = this.war3MapViewer.takeFrameTemplatePrefetch();
		final FrameTemplateEnvironment readAhead = prefetch == null ? null : prefetch.await();
		if (readAhead != null) {
			this.rootFrame.adoptTemplates(readAhead, prefetch.getTocFilePaths(), gameData);
		}
		else {
			try {
				this.rootFrame.loadTOCFile(gameData, FRAME_DEF_TOC);
			}
			catch (final IOException exc) {
				throw new IllegalStateException("Unable to load FrameDef.toc", exc);
			}
			try {
				this.rootFrame.loadTOCFile(gameData, SMASH_FRAME_DEF_TOC);
			}
			catch (final IOException exc) {
				throw new IllegalStateException("Unable to load SmashFrameDef.toc", exc);
			}
		}
		if (this.rootFrame.getTemplates().getFrame("MinimapButtonBar") == null) {
			try {
				this.rootFrame.loadTOCFile(gameData, "UI\\FrameDef\\SmashMinimapFrameDef.toc");
			}
			catch (final IOException exc) {
				throw new IllegalStateException("Unable to load SmashMinimapFrameDef.toc", exc);
			}
		}
		this.infoPanel.createIconBackdrops();
		PerfStats.setupPart("interface skin and templates", part);
	}

	private void mainConsoleAndBars() {
		long part = System.nanoTime();
		// =================================
		// Load major UI components
		// =================================
		this.rootFrame.dropConsoleSidesOfEmptyEnds();
		// A console without the art for a wider screen is stretched over it, as the older versions do.
		if ((this.uiViewport instanceof HudViewport) && "ConsoleTexture05".equals(this.rootFrame.trySkinField("ConsoleTexture05"))) {
			((HudViewport) this.uiViewport).setStretched(true);
			this.uiViewport.update(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
			((HudViewport) this.uiViewport).centerOnDesign(this.uiViewport.getCamera());
		}
		// Console UI is the background with the racial theme
		this.consoleUI = this.rootFrame.createSimpleFrame("ConsoleUI", this.rootFrame, 0);
		this.consoleUI.setSetAllPoints(true);
		// The console tiles leave their openings transparent for this black backdrop; the world is drawn a little
		// lower than the openings begin, so without it thin bands of the world show in the command card and info panel.
		if (this.consoleUI instanceof SimpleFrame) {
			final UIFrame consoleBackdrop = this.rootFrame.getTemplates().getFrame("ConsoleUIBackdrop") != null
					? this.rootFrame.createFrame("ConsoleUIBackdrop", this.consoleUI, 0, 0)
					: createClassicConsoleBackdrop();
			((SimpleFrame) this.consoleUI).add(0,
					consoleBackdrop instanceof BackdropFrame
							? new ConsoleBackdrop((BackdropFrame) consoleBackdrop, this.infoPanel, this.consoleUI)
							: consoleBackdrop);
			if (consoleBackdrop instanceof BackdropFrame) {
				// The frames a script hangs on the backdrop stay when it hides the console.
				this.rootFrame.add(this.rootFrame.getChildFrames().indexOf(this.consoleUI),
						new StandAloneBackdrop(this.rootFrame, (BackdropFrame) consoleBackdrop, this::isConsoleBackdropAlone));
			}
			this.consoleSideFill = new ConsoleSideFill(this.rootFrame, this.dataSource, this.uiViewport, this.consoleUI);
			((SimpleFrame) this.consoleUI).add(0, this.consoleSideFill);
			if (Gdx.app.getType() == Application.ApplicationType.Desktop) {
				final UIFrame sidePanels = this.rootFrame.getFrameByName("ConsoleBottomBarOverlay", 0);
				// Only data with the side panels as a frame of their own has end pieces under them.
				if (sidePanels != null) {
					sidePanels.setVisible(false);
					this.consoleSidePanels = false;
					this.consoleSideFill.setBottomFilled(false);
				}
			}
		}

		PerfStats.setupPart("interface console", part);
		part = System.nanoTime();
		this.menus.createTopBar();
		this.groups.createHeroBar();
		this.minimapPanel.createMinimapButtons();
		this.menus.createEscMenu();
		this.menus.createTimeIndicator();
		this.originFrames.numberChildren();
		PerfStats.setupPart("interface bars and menus", part);
	}

	private void mainPanels() {
		long part = System.nanoTime();
		this.infoPanel.createPortrait();
		PerfStats.setupPart("interface portrait", part);
		part = System.nanoTime();
		this.infoPanel.createInfoPanel();
		this.infoPanel.createInfoPanelIcons();
		this.commands.createInventory();
		this.messages.createErrorMessageFrame();
		this.commands.createCommandCard();
		this.tooltips.createTooltips();
		this.cinematics.createCinematicPanel();
		PerfStats.setupPart("interface panels and command card", part);
	}

	private void mainRest() {
		long part = System.nanoTime();

		// this.tooltipFrame = this.rootFrame.createFrameByType("BACKDROP",
		// "SmashToolTipBackdrop", this.rootFrame, "", 0);

		if (this.war3MapViewer.getReplaySession() instanceof ReplayPlayback) {
			this.replayPanel = ReplayPanel.create(this.rootFrame, this.uiViewport, this.war3MapViewer,
					(ReplayPlayback) this.war3MapViewer.getReplaySession(), this.cameraManager, this.commandCard,
					new ReplayPanel.Host() {
						@Override
						public void restart(final int startTick) {
							restartReplay(startTick);
						}

						@Override
						public void viewingPlayerChanged() {
							MeleeUI.this.menus.refreshResourceBar();
						}
					}, this.reforgedSkin);
			((ReplayPlayback) this.war3MapViewer.getReplaySession()).setChatListener(this::replayChat);
			((ReplayPlayback) this.war3MapViewer.getReplaySession()).setSkipListener(this::showReplayMoment);
			if (this.replayPanel != null) {
				this.smashCommandButtons.setVisible(false);
			}
			this.questsButton.setEnabled(false);
		}

		this.cursorFrame = (SpriteFrame) this.rootFrame.createFrameByType("SPRITE", "SmashCursorFrame", this.rootFrame,
				"", 0);
		// The interface scene draws its translucent instances by depth, which put the cursor under the console's
		// layer; its own scene, drawn after the interface's, keeps it over every part of the interface.
		this.cursorScene = this.war3MapViewer.addSimpleScene();
		this.cursorScene.alpha = true;
		this.cursorFrame.setScene(this.cursorScene);
		this.rootFrame.setSpriteFrameModel(this.cursorFrame, this.rootFrame.getSkinField("Cursor"));
		this.cursorFrame.setSequence("Normal");
		this.cursorFrame.setZDepth(1.0f);
		if (this.war3MapViewer.getGameData().isCatchCursor()) {
			PointerHolder.hold(true);
		}
		this.includeFrames = new String[] { "EscMenuBackdrop", "ScriptDialog", "SmashHoverTip", "SmashHpBar" };
		if (this.war3MapViewer.getGameTurnManager() instanceof LockstepTurnManager) {
			final LanPlay play = ((LockstepTurnManager) this.war3MapViewer.getGameTurnManager()).play();
			if (play != null) {
				this.lanOverlay = new LanOverlay(this.rootFrame, this.uiViewport, play, new LanOverlay.Host() {
					@Override
					public void showLine(final String line) {
						MeleeUI.this.messages.showChatMessage(line, CHAT_MESSAGE_SECONDS);
					}

					@Override
					public void showChat(final LanPlay.WatcherChat chat) {
						if (MeleeUI.this.chat != null) {
							MeleeUI.this.chat.showWatcherLine(chat.name,
									chat.channel == LanProtocol.CHAT_ALL ? MeleeChat.Recipient.ALL
											: MeleeChat.Recipient.OBSERVERS,
									chat.text);
						}
					}

					@Override
					public void leave() {
						quitMission();
					}
				});
			}
		}
		this.ignoreFrames = framesOverTheWorld();

		PerfStats.setupPart("interface cursor and replay panel", part);
		part = System.nanoTime();
		this.meleeUIMinimap = this.minimapPanel.createMinimap(this.war3MapViewer);
		this.meleeUIMinimap.setHeroAlertShown(this.groups::isHeroAlertMinimapShown);
		this.meleeUIMinimap.setAllyColorFilter(this.war3MapViewer.getAllyColorFilter());
		this.meleeUIMinimap.setTerrainVisible(GameOptions.get().isMinimapTerrain());
		this.meleeUIMinimap.setAltIconSource(this.war3MapViewer::getAltMinimapIcon,
				(path) -> ImageUtils.getAnyExtensionTexture(this.war3MapViewer.mapMpq, path));
		this.meleeUIMinimap.setScriptIconSource(this.war3MapViewer::getScriptMinimapIcons);
		this.meleeUIMinimap.setTerrainTextureSource(this.war3MapViewer.scriptUiState::getMinimapTerrainTexture);

		this.meleeUIAbilityActivationReceiver = new MeleeUIAbilityActivationReceiver(
				this.war3MapViewer.getLocalPlayerIndex(), this.messages::getUiSoundForError);

		this.commands.createRallyIndicators();
		this.minimapLayer = new MinimapLayerFrame(this.rootFrame, this::renderMinimapLayer);
		this.rootFrame.add(this.minimapLayer);
		this.rootFrame.add(new CooldownNumberLayer(this));

		this.heroPanels.create();
		this.modalFrames = new UIFrame[] { this.heroPanels.getFrame(), this.allianceDialog.getFrame(),
				this.questDialog.getFrame(),
				this.chat.getDialogFrame(), this.messageLog.getFrame(), this.smashEscMenu };
		this.modalFramesShown = new boolean[this.modalFrames.length];
		stackLayers();

		PerfStats.setupPart("interface minimap", part);
		part = System.nanoTime();
		this.rootFrame.positionBounds(this.rootFrame, this.uiViewport);

		this.input.selectUnit(null);
		PerfStats.setupPart("interface layout", part);
	}

	@Override
	public void onClick(final int abilityHandleId, final int orderId, final boolean rightClick) {
		this.commands.onClick(abilityHandleId, orderId, rightClick);
	}

	@Override
	public void openMenu(final int orderId) {
		this.commands.openMenu(orderId);
	}

	/**
	 * A player command even when a script's ForceUIKey opened the menu: 1.29 replays hold opening the skill and build
	 * menus as player actions, and the event comes with the command, not in the middle of the script.
	 */
	void fireMenuGameEvent(final JassGameEventsWar3 event) {
		this.unitOrderListener.fireGameEvent(event.getEventId());
	}

	/**
	 * Scripts and the game's own changes reach the interface in the middle of a step. What they make it do belongs to
	 * the game already and happens again in a replay, so it stays out of the player's command stream.
	 */
	void runSimulationDriven(final Runnable action) {
		this.simulationDrivenDepth++;
		try {
			action.run();
		}
		finally {
			this.simulationDrivenDepth--;
		}
	}

	boolean isSimulationDriven() {
		return this.simulationDrivenDepth > 0;
	}

	/**
	 * What the simulation tells the interface (a unit removed, a script selecting) happens in the next frame when the
	 * simulation runs on its own thread: that thread never touches what the interface draws from.
	 */
	boolean isSimulationThreadCall() {
		return this.unitView.isFrameMode() && (Thread.currentThread() != this.renderThread);
	}

	void afterSimulation(final Runnable action) {
		if (isSimulationThreadCall()) {
			if (SimThreadGuard.collecting()) {
				final StackTraceElement[] trace = new Throwable().getStackTrace();
				SimThreadGuard.count("afterSimulation",
						trace[1].getClassName().substring(trace[1].getClassName().lastIndexOf('.') + 1) + "."
								+ trace[1].getMethodName() + ":" + trace[1].getLineNumber());
			}
			this.simulationCalls.add(action);
		}
		else {
			action.run();
		}
	}

	/**
	 * A change the simulation tells of a unit the interface shows. The panels show the frame being presented, and
	 * laying out their text is the render thread's alone (libGDX shares the layout state of all text): with the
	 * simulation on its own thread the change is done when the frame of its step is played, once per step and kind,
	 * as it reads that frame; otherwise at once.
	 *
	 * @param sent the caller's own record of what it sent, of UNIT_STATE_KINDS kinds
	 */
	void unitStateChanged(final OncePerStep sent, final int kind, final Runnable action) {
		if (!isSimulationThreadCall()) {
			if (kind == UNIT_HIDDEN) {
				// A hold hides the unit first and pauses it after, and both tell whether it stays selected.
				this.simulationCalls.add(action);
			}
			else {
				action.run();
			}
			return;
		}
		final LocalUiLink link = this.war3MapViewer.localUiLink();
		if (link == null) {
			afterSimulation(action);
			return;
		}
		final int step = this.war3MapViewer.simulation.getGameTurnTick();
		if (sent.first(kind, step)) {
			link.send(RenderEvent.FRAME_COMMAND,
					kind == UNIT_HIDDEN ? () -> whenStepIsShown(step, action) : action);
		}
	}

	/**
	 * Render thread: runs the action once the frame shown is one of after the step. The commands of a frame are played
	 * before it is shown when the simulation waits for the render thread; whether a unit is hidden is read from the
	 * frame shown, and an older one would still have it standing there.
	 */
	void whenStepIsShown(final int step, final Runnable action) {
		final SimFrame frame = this.unitView.presentedFrame();
		if ((frame == null) || (frame.tick > step)) {
			action.run();
		}
		else {
			this.shownStepCalls.add(() -> whenStepIsShown(step, action));
		}
	}

	void runShownStepCalls() {
		for (int waiting = this.shownStepCalls.size(); waiting > 0; waiting--) {
			this.shownStepCalls.poll().run();
		}
	}

	@Override
	public boolean hasSimulationCalls() {
		return !this.simulationCalls.isEmpty();
	}

	@Override
	public void runSimulationCalls() {
		Runnable call;
		while ((call = this.simulationCalls.poll()) != null) {
			call.run();
		}
	}

	public void setReservedLocalHeroButtons(final int reserved) {
		this.groups.setReservedLocalHeroButtons(reserved);
	}

	public void forceUIKey(final String key) {
		this.commands.forceUIKey(key);
	}

	@Override
	public void showInterfaceError(final int playerIndex, final String externStringKey) {
		this.messages.showInterfaceError(playerIndex, externStringKey);
	}

	@Override
	public void showCommandErrorWithoutSound(final int playerIndex, final String message) {
		this.messages.showCommandErrorWithoutSound(playerIndex, message);
	}

	public void showGameMessage(final String message, final float expireTime) {
		this.messages.showGameMessage(message, expireTime);
	}

	@Override
	public void showStructureCompleteAlert(final int playerIndex, final War3ID typeId) {
		this.messages.showStructureCompleteAlert(playerIndex, typeId);
	}

	@Override
	public void showUpgradeCompleteAlert(final int playerIndex, final War3ID queuedRawcode, final int level) {
		this.messages.showUpgradeCompleteAlert(playerIndex, queuedRawcode, level);
	}

	/**
	 * A dialog or page is laid out at the design's own size, so the interface size is not applied while one is open;
	 * it follows what is shown, so it is back as soon as the last one closes, however it was closed.
	 */
	private void followDialogScale() {
		if (!(this.uiViewport instanceof HudViewport)) {
			return;
		}
		boolean open = (this.scoreScreen != null) && this.scoreScreen.isVisible();
		for (int i = 0; !open && (i < this.modalFrames.length); i++) {
			open = this.modalFrames[i].isVisible();
		}
		for (int i = 0; !open && (i < this.scriptDialogs.size()); i++) {
			open = this.scriptDialogs.get(i).isVisible();
		}
		open |= (this.lanOverlay != null) && this.lanOverlay.isShown();
		((HudViewport) this.uiViewport).setUnscaled(open);
	}

	@Override
	public void update(final float deltaTime) {
		showScoreScreenAfterLeave();
		this.heatRelief.update(System.nanoTime());
		if (!this.war3MapViewer.isSimulationThreaded()) {
			// with the thread on, a step may be under way: its calls run when it ends, as the step's own
			runSimulationCalls();
		}
		runShownStepCalls();
		this.menus.pollResourceBar();
		this.menus.updateUpkeepNotice(TimeUtils.millis());
		this.input.flushScriptSelection();
		this.input.dropGoneWidgetSelection();
		this.input.repeatHeldKey(deltaTime);
		this.war3MapViewer.scriptUiState.flushFrames();
		updateArenaHud();
		updateWorldFrameViewport();
		this.originFrames.update();
		followDialogScale();
		this.menus.updateAlliesButton();
		if (this.replayPanel != null) {
			this.replayPanel.update(deltaTime);
			if (this.war3MapViewer.getViewingPlayerIndex() != this.war3MapViewer.getLocalPlayerIndex()) {
				// The resource bar's events are the local player's; another player's resources are looked up.
				this.menus.refreshResourceBar();
			}
		}
		this.cinematics.advanceScene(deltaTime);
		updatePanelSet(deltaTime);
		showDeadHeroPortrait();
		this.portrait.update(this.portrait.isFaceLocked() ? this.cinematics.sceneTime(deltaTime) : deltaTime);
		this.portrait.showWhenTexturesReady();
		if (this.arenaHud != null) {
			this.arenaHud.setPortraitModelShown((this.portrait.modelInstance != null) && this.portrait.modelInstance.shown());
		}
		if (this.lipSync != null) {
			this.lipSync.update();
		}
		this.input.flushMouseMove();
		this.questDialog.update();
		this.chat.followKeyboard();
		this.menus.followKeyboard();
		this.input.typedLine.follow();
		this.messages.liftGameMessages();
		this.messages.autoAnswerScriptDialog();
		if (this.questButtonFlashTime >= 0) {
			this.questButtonFlashTime += deltaTime;
			this.questsButton.setGlow(ButtonFlash.glow(this.questButtonFlashTime));
		}
		if (this.portrait.isResetNeeded()) {
			this.portrait.resetCinematicSequence();
			if (!isPanelSetHeld()) {
				this.portrait.setSelectedUnit(this.selectedUnit);
			}
		}

		final int baseMouseX = VirtualCursor.getX();
		int mouseX = baseMouseX;
		final int baseMouseY = VirtualCursor.getY();
		int mouseY = baseMouseY;
		final int minX = this.uiViewport.getScreenX();
		final int maxX = minX + this.uiViewport.getScreenWidth();
		final int minY = this.uiViewport.getTopGutterHeight();
		final int maxY = minY + this.uiViewport.getScreenHeight();
		// Without a captured cursor (Android) only a real mouse scrolls at the edges, never a finger or pen.
		final boolean padMouse = !this.war3MapViewer.getGameData().isCatchCursor() && VirtualCursor.isMouseOver();
		final boolean edgeScroll = (this.war3MapViewer.getGameData().isCatchCursor() || padMouse)
				&& this.userControlEnabled && !GameOptions.get().isMouseScrollDisabled();
		final int edgeX = padMouse ? VirtualCursor.getMouseX() : mouseX;
		final int edgeY = padMouse ? VirtualCursor.getMouseY() : mouseY;
		final boolean left = (edgeX <= (minX + 3)) && edgeScroll;
		final boolean right = (edgeX >= (maxX - 3)) && edgeScroll;
		final boolean up = (edgeY <= (minY + 3)) && edgeScroll;
		final boolean down = (edgeY >= (maxY - 3)) && edgeScroll;
		this.cameraManager.applyVelocity(deltaTime, up, down, left, right);

		mouseX = Math.max(minX, Math.min(maxX, mouseX));
		mouseY = Math.max(minY, Math.min(maxY, mouseY));
		if (Gdx.input.isCursorCatched()) {
			if (this.war3MapViewer.getGameData().isCatchCursor() && this.showing) {
				Gdx.input.setCursorPosition(mouseX, mouseY);
			}
		}
		this.hpBarFrameIndex = 0;
		this.heroBarIndex = 0;
		this.mouseOverBarsShown = false;
		// The score screen takes the whole screen: what lies under it gets no bars or hover text.
		final boolean scoreScreenShown = (this.scoreScreen != null) && this.scoreScreen.isVisible();
		if (!this.allowDrag) {
			// While a building's placement ghost follows the cursor, what it passes over gets no bar or hover text.
			if ((this.mouseOverUnit != null) && !scoreScreenShown && isSelectionOn(PRE_SELECT_OFF)
					&& (this.cursorModelInstance == null) && this.input.isUnitSelectable(this.mouseOverUnit)) {
				this.mouseOverBarsShown = true;
				final SimpleStatusBarFrame simpleStatusBarFrame;
				if (this.mouseOverUnit instanceof RenderUnit) {
					simpleStatusBarFrame = this.tooltips.positionUnitBars((RenderUnit) this.mouseOverUnit);
				}
				else {
					simpleStatusBarFrame = this.tooltips.getHpBar();
					this.tooltips.positionHealthBar(simpleStatusBarFrame, this.mouseOverUnit, 1.0f);
					this.tooltips.hideUnderTopHud(simpleStatusBarFrame, simpleStatusBarFrame);
				}
				// A finger has no hover: the unit under the last touch would keep its tip until the next touch.
				final String hoverTipTextValue = VirtualCursor.isFingerInput() ? null
						: this.tooltips.getWorldFrameHoverTipText(this.war3MapViewer.simulation, this.mouseOverUnit);
				this.hovertipFrame.setVisible(hoverTipTextValue != null);
				if (hoverTipTextValue != null) {
					this.rootFrame.setText(this.hovertipText, hoverTipTextValue);
					final float predictedViewportHeight = this.hovertipText.getPredictedViewportHeight()
							+ GameUI.convertY(this.uiViewport, 0.009f);
					this.hovertipFrame.setHeight(predictedViewportHeight);
					this.hovertipFrame.setWidth(
							this.hovertipText.getPredictedViewportWidth() + GameUI.convertX(this.uiViewport, 0.012f));
					final float hovertipGap = GameUI.convertY(this.uiViewport, 0.003f);
					if ((this.hovertipSetPointFrame != this.hovertipFrame)
							|| (this.hovertipSetPoint.getOther() != simpleStatusBarFrame)
							|| (this.hovertipSetPoint.getY() != hovertipGap)) {
						this.hovertipSetPoint = new SetPoint(FramePoint.BOTTOM, simpleStatusBarFrame, FramePoint.TOP, 0,
								hovertipGap);
						this.hovertipSetPointFrame = this.hovertipFrame;
						((AbstractRenderableFrame) this.hovertipFrame).clearFramePointAssignments();
						this.hovertipFrame.addSetPoint(this.hovertipSetPoint);
					}
					this.hovertipFrame.positionBounds(this.rootFrame, this.uiViewport);
					if (hovertipOverTopBar()) {
						// Too near the top of the screen: the tip goes below the unit's bar instead of over the top bar.
						this.hovertipSetPoint = new SetPoint(FramePoint.TOP, simpleStatusBarFrame, FramePoint.BOTTOM, 0,
								-hovertipGap);
						((AbstractRenderableFrame) this.hovertipFrame).clearFramePointAssignments();
						this.hovertipFrame.addSetPoint(this.hovertipSetPoint);
						this.hovertipFrame.positionBounds(this.rootFrame, this.uiViewport);
					}
				}
				if ((this.unitView.widget(this.mouseOverUnit) && this.unitView.isInvulnerable())
						|| (this.mouseOverUnit instanceof RenderItem)) {
					// this is a bit silly, for now I'm using it to position the "Gold" text on gold
					// mines even though they are invulnerable
					simpleStatusBarFrame.setVisible(false);
				}
			}
			else {
				this.hovertipFrame.setVisible(false);
			}
		}
		else if ((this.draggingMouseButton == Input.Buttons.LEFT) && isSelectionOn(DRAG_SELECT_OFF)) {
			final float minDragX = Math.min(this.lastMouseClickLocation.x, this.lastMouseDragStart.x);
			final float minDragY = Math.min(this.lastMouseClickLocation.y, this.lastMouseDragStart.y);
			final float maxDragX = Math.max(this.lastMouseClickLocation.x, this.lastMouseDragStart.x);
			final float maxDragY = Math.max(this.lastMouseClickLocation.y, this.lastMouseDragStart.y);
			this.tempRect.set(minDragX, minDragY, maxDragX - minDragX, maxDragY - minDragY);
			this.dragSelectPreviewUnitsUpcoming.clear();
			this.war3MapViewer.enumPresentedUnitsInRect(this.tempRect, this.dragSelectPreviewEnum);
			for (final RenderUnit unit : this.dragSelectPreviewUnits) {
				if (!this.dragSelectPreviewUnitsUpcoming.contains(unit)) {
					this.war3MapViewer.clearUnitMouseOverHighlight(unit);
				}
			}
			final Set<RenderUnit> temp = this.dragSelectPreviewUnits;
			this.dragSelectPreviewUnits = this.dragSelectPreviewUnitsUpcoming;
			this.dragSelectPreviewUnitsUpcoming = temp;
		}
		if (this.consoleUI.isVisible() && !scoreScreenShown) {
			// Alt shows every bar, or hides them when the option shows them always; the heroes' stay either way.
			this.tooltips.showStatusBars(GameOptions.get().isAlwaysShowStatusBars() != MeleeUIInput.isAltDown());
		}
		for (int i = this.hpBarFrameIndex; i < this.hpBarFrames.size(); i++) {
			this.hpBarFrames.get(i).setVisible(false);
		}
		this.tooltips.hideUnusedHeroBars();
		this.tooltips.hideUnusedMineCounters();
		this.tooltips.hideUnusedLockMarker();

		this.cursorScene.show = this.uiScene.show;
		this.cursorScene.camera.copyProjection(this.uiScene.camera);
		screenCoordsVector.set(mouseX, mouseY);
		this.uiViewport.unproject(screenCoordsVector);
		this.cursorFrame.setFramePointX(FramePoint.LEFT, screenCoordsVector.x);
		this.cursorFrame.setFramePointY(FramePoint.BOTTOM, screenCoordsVector.y);
		if (!this.war3MapViewer.scriptUiState.isCursorEnabled() && !scoreScreenShown) {
			this.cursorFrame.setVisible(false);
			this.scriptCursorHidden = true;
		}
		else if (this.scriptCursorHidden) {
			this.scriptCursorHidden = false;
			this.cursorFrame.setVisible(true);
		}

		if (this.activeCommand != null) {
			if (this.draggingItem != null) {
				this.commands.setCursorState(MenuCursorState.HOLD_ITEM);
			}
			else {
				this.commands.setCursorState(MenuCursorState.TARGET_CURSOR);
				if ((this.arenaHud == null) || !this.arenaHud.aimsCast()) {
					this.activeCommand.visit(this.commands.cursorTargetSetupVisitor.reset(baseMouseX, baseMouseY));
				}
			}
		}
		else {
			if (this.cursorModelInstance != null) {
				this.cursorModelInstance.detach();
				this.cursorModelInstance = null;
				this.cursorFrame.setVisible(true);
			}
			if (this.placementCursor != null) {
				this.placementCursor.destroy(Gdx.gl30, this.war3MapViewer.terrain.centerOffset);
				this.placementCursor = null;
				this.cursorFrame.setVisible(true);
			}
			releaseBuildingPathingPreview();
			if (down) {
				if (left) {
					this.commands.setCursorState(MenuCursorState.SCROLL_DOWN_LEFT);
				}
				else if (right) {
					this.commands.setCursorState(MenuCursorState.SCROLL_DOWN_RIGHT);
				}
				else {
					this.commands.setCursorState(MenuCursorState.SCROLL_DOWN);
				}
			}
			else if (up) {
				if (left) {
					this.commands.setCursorState(MenuCursorState.SCROLL_UP_LEFT);
				}
				else if (right) {
					this.commands.setCursorState(MenuCursorState.SCROLL_UP_RIGHT);
				}
				else {
					this.commands.setCursorState(MenuCursorState.SCROLL_UP);
				}
			}
			else if (left) {
				this.commands.setCursorState(MenuCursorState.SCROLL_LEFT);
			}
			else if (right) {
				this.commands.setCursorState(MenuCursorState.SCROLL_RIGHT);
			}
			else if (this.minimapSignalTargeting) {
				this.commands.setCursorState(MenuCursorState.TARGET_CURSOR);
			}
			else if (this.mouseOverUnit != null) {
				if (this.mouseOverUnit instanceof RenderUnit) {
					final boolean inFrame = this.unitView.unit((RenderUnit) this.mouseOverUnit);
					if (inFrame && !this.unitView.isTeamAllied()) {
						this.commands.setCursorState(MenuCursorState.SELECT, Color.RED);
					}
					else if (inFrame && this.unitView.isTeamControlShared()) {
						this.commands.setCursorState(MenuCursorState.SELECT, Color.GREEN);
					}
					else {
						this.commands.setCursorState(MenuCursorState.SELECT, Color.YELLOW);
					}
				}
				else {
					this.commands.setCursorState(MenuCursorState.SELECT, Color.YELLOW);
				}
			}
			else {
				this.commands.setCursorState(MenuCursorState.NORMAL);
			}
		}
		if ((this.selectedUnit != null) && !isPanelSetHeld()) {
			this.infoPanel.updateBuildTimeIndicators();
		}
		this.commands.readMenuIcons();
		if ((this.mouseOverUIFrame == null) && !Float.isNaN(this.panelTipX)) {
			this.panelTipRefreshTime += deltaTime;
			// Resources, the clock, the selection and its values change under a resting mouse.
			if (this.panelTipRefreshTime >= PANEL_TIP_REFRESH_PERIOD) {
				this.panelTipRefreshTime = 0;
				this.input.updatePanelTip(this.panelTipX, this.panelTipY, true);
			}
		}

		this.input.showSelectionOnceInFrame();
		updateArenaChosenHero();
		sampleArenaFrame();
		reselectRevivedArenaHero();
		selectLostArenaHero(deltaTime);
		followArenaHero(deltaTime);
		this.input.updatePortraitHold();
		updateArenaMinions();
		this.cameraManager.frameTime(deltaTime, this.war3MapViewer.isGamePaused());
		this.cameraManager.updateCamera();
		if (this.allowDrag && (this.draggingMouseButton == Input.Buttons.MIDDLE)) {
			// in case camera updates while dragging mouse, update where we think mouse is
			// in 3d
			this.lastMouseDragCameraTargetStart.set(this.cameraManager.target);
		}

		final long currentMillis = TimeUtils.millis();
		this.messages.advanceGameClock(this.war3MapViewer.isGamePaused() ? 0
				: deltaTime * this.war3MapViewer.getTimeScale() * this.war3MapViewer.getReplaySpeed());
		this.messages.updateMessages(currentMillis);
		if (this.lanOverlay != null) {
			// after leaving through the menu nobody is waited for, though no more turns come
			if (this.leftThroughMenu) {
				this.lanOverlay.close();
			}
			else {
				this.lanOverlay.update(deltaTime);
			}
			this.allianceDialog.updateDelays();
		}
		final int buttonEffectsVersion = this.war3MapViewer.scriptUiState.getCommandButtonEffectsVersion();
		if (buttonEffectsVersion != this.shownButtonEffectsVersion) {
			this.shownButtonEffectsVersion = buttonEffectsVersion;
			if (this.selectedUnit != null) {
				reloadSelectedUnitUI();
			}
		}
		this.musicPlayer.setPausedByFocus(this.war3MapViewer.scriptUiState.isMusicHeldByFocus());
		this.musicPlayer.update();
		this.minimapPanel.updateMinimapPings(currentMillis);
		this.minimapPanel.updateCreepCamps(currentMillis);
		final CMultiboard scriptBoard = this.war3MapViewer.simulation.getShownMultiboard();
		// The score screen replaces the whole interface; a board still shown would show itself again every frame.
		this.multiboard.update(this.scoreScreen.isVisible() ? null
				: this.teamResources.update((scriptBoard != null) && scriptBoard.isDisplayed() ? scriptBoard : null));
		if (!this.scoreScreen.isVisible()) {
			this.messages.layoutTimerDialogs();
			this.messages.updateLeaderboard();
			if (!this.timerDialogs.isEmpty()) {
				// the countdown comes with the frame, written at the simulation's time
				final PlayerPanelState panel = this.commands.frameState(false).panel;
				for (int i = 0; i < this.timerDialogs.size(); i++) {
					final CTimerDialog timerDialog = this.timerDialogs.get(i);
					timerDialog.update(this.rootFrame, panel.timerSecondsOf(timerDialog.getHandleId()));
				}
			}
		}
		this.commands.updateFlags();
		this.groups.updateHeroBar();
		this.heroPanels.update();
		updateArenaRoster();
		this.groups.updateIdleWorkers();
		// A carried item has no other sign than the cursor, so a finger carrying one shows it too.
		if (VirtualCursor.isCursorHidden() && (this.draggingItem == null)) {
			if (this.cursorFrame.isVisible()) {
				this.cursorFrame.setVisible(false);
				this.cursorHiddenForFinger = true;
			}
		}
		else if (this.cursorHiddenForFinger) {
			this.cursorHiddenForFinger = false;
			this.cursorFrame.setVisible((this.userControlEnabled || this.scoreScreen.isVisible()) && this.showing
					&& (this.cursorModelInstance == null)
					&& (this.placementCursor == null));
		}
		if (this.scoreScreen.isVisible()) {
			this.scoreScreen.stayAlone(this.cursorFrame);
		}
	}

	private int selectedHandle() {
		return this.selectedUnit == null ? 0 : this.selectedUnit.getSimulationUnit().getHandleId();
	}

	/**
	 * Whether the console still shows the unit selected before. Only with the simulation thread on: without it, the
	 * state of a new selection is written in the frame of the click.
	 */
	boolean isPanelSetHeld() {
		return this.war3MapViewer.isSimulationThreaded() && !this.panelSetGate.isShown(selectedHandle());
	}

	/** The unit whose panel, items and card the console shows, 0 for none: while they are held, the one before. */
	int shownHandle() {
		return this.war3MapViewer.isSimulationThreaded() ? this.panelSetGate.shown() : selectedHandle();
	}

	/**
	 * Before another unit is selected: the next frame no longer tells of the old one, which the Hero Arena console
	 * shows together with its portrait, items and card until the new one's are there.
	 */
	void keepArenaHudModel() {
		if (this.arenaHudOn && (this.selectedUnit != null) && this.war3MapViewer.isSimulationThreaded()
				&& !isPanelSetHeld()) {
			this.arenaHudHeld.clear();
			final ArenaHudModel model = arenaHudModel();
			if (model != null) {
				this.arenaHudHeld.copyFrom(model);
			}
		}
	}

	/**
	 * Whether a press on this frame is lost: the console still shows the old unit's items, commands, passengers or
	 * build queue, and their buttons would act on the new selection. Under the game menu nothing of the console takes
	 * a press, as the world and the keys take none.
	 */
	boolean isPressLost(final UIFrame frame) {
		if ((frame instanceof QueueIcon) && !((QueueIcon) frame).isPressable()) {
			return true;
		}
		if (this.smashEscMenu.isVisible() && (this.commands.isCommandCardIcon(frame)
				|| this.commands.isInventoryIcon(frame) || (frame instanceof MultiSelectionIcon)
				|| (frame instanceof QueueIcon))) {
			return true;
		}
		return isPanelSetHeld() && (this.commands.isCommandCardIcon(frame) || this.commands.isInventoryIcon(frame)
				|| this.infoPanel.isCargoIcon(frame) || (frame instanceof QueueIcon));
	}

	/** What changed while the old unit's set is held is shown with the new one's. */
	void reloadSelectedUnitUI() {
		if (!isPanelSetHeld()) {
			this.infoPanel.reloadSelectedUnitUI(this.selectedUnit);
		}
	}

	/** Every frame, before the portrait is brought up to date: puts a new selection's set in the place of the old one. */
	private void updatePanelSet(final float deltaTime) {
		if (!this.war3MapViewer.isSimulationThreaded()) {
			this.infoPanel.updatePortraitWait(deltaTime);
			return;
		}
		if (!isPanelSetHeld()) {
			this.panelSetGate.rest();
			return;
		}
		final int selected = selectedHandle();
		final UiFrameState state = this.commands.frameState(false);
		final int details = state.activeUnit == 0 ? 0 : state.active.unitHandle;
		final int card = state.activeUnit == 0 ? 0 : state.commandCard.unitHandle;
		final int portraitUnit = (selected != 0) && arePortraitTexturesReady(this.selectedUnit) ? selected : 0;
		if ((this.panelSetGate.update(selected, portraitUnit, details, card, deltaTime) != selected)
				|| (selected == 0)) {
			return;
		}
		if ((details != selected) || (card != selected)) {
			clearPanelSet();
		}
		this.infoPanel.reloadSelectedUnitUI(this.selectedUnit);
		// The portrait came with the panel, or its wait is over now.
		this.infoPanel.updatePortraitWait(Float.POSITIVE_INFINITY);
		this.portrait.setSelectedUnit(this.selectedUnit);
	}

	/** Asks for the textures the unit's portrait still lacks, as its draw would. */
	private static boolean arePortraitTexturesReady(final RenderUnit unit) {
		final MdxModel model = unit.getPortraitModel();
		boolean ready = true;
		if (model != null) {
			for (final com.etheller.warsmash.viewer5.Texture texture : model.getTextures()) {
				if ((texture != null) && texture.isPending()) {
					Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0);
					texture.markDrawn();
					ready &= !texture.isPending();
				}
			}
		}
		return ready;
	}

	/** Empties what the console shows of a unit beside its portrait. */
	private void clearPanelSet() {
		this.infoPanel.forgetShownUnit();
		this.commands.clearCommandCard();
		this.commands.clearInventory();
		this.inventoryCover.setVisible(true);
		this.inventoryBarFrame.setVisible(false);
		for (final StringFrame text : new StringFrame[] { this.unitLifeText, this.unitManaText, this.simpleNameValue,
				this.simpleClassValue, this.simpleBuildingActionLabel, this.simpleBuildingNameValue,
				this.simpleBuildingBuildingActionLabel }) {
			this.rootFrame.setText(text, "");
		}
		for (final UIFrame frame : new UIFrame[] { this.attack1Icon, this.attack2Icon, this.armorIcon,
				this.heroInfoPanel, this.simpleHeroLevelBar, this.simpleBuildTimeIndicator,
				this.simpleBuildingBuildTimeIndicator, this.simpleInfoPanelUnitDetail,
				this.simpleInfoPanelBuildingDetail, this.selectWorkerInsideFrame, this.rankIcon, this.foodIcon,
				this.goldIcon, this.simpleInfoPanelItemDetail, this.simpleInfoPanelDestructableDetail,
				this.simpleProgressIndicator }) {
			frame.setVisible(false);
		}
		this.infoPanel.hideCargoAndQueue();
		for (final UIFrame[] frames : new UIFrame[][] { this.queueIconFrames, this.selectedUnitFrames,
				this.selectedUnitHighlightBackdrop }) {
			for (final UIFrame frame : frames) {
				frame.setVisible(false);
			}
		}
	}

	/** Measured on 1.29 with a dialog on the screen: the world keeps 0.39 of its brightness, the buttons about 0.47. */
	private static final float DIALOG_WORLD_DIM = 0.61f;
	private static final float DIALOG_BUTTON_DIM = 0.53f;
	private boolean clockDimmed;
	private final Rectangle dialogDimPortrait = new Rectangle();

	boolean isScriptDialogShown() {
		for (int i = 0; i < this.scriptDialogs.size(); i++) {
			if (this.scriptDialogs.get(i).isVisible()) {
				return true;
			}
		}
		return false;
	}

	boolean hasScriptDialogButton() {
		for (int i = 0; i < this.scriptDialogs.size(); i++) {
			final CScriptDialog dialog = this.scriptDialogs.get(i);
			if (dialog.isVisible() && !dialog.getButtons().isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/** The lower edge of the screen, under the design's on a screen narrower than that. */
	private float screenBottom() {
		return this.uiViewport.getCamera().position.y - (this.uiViewport.getWorldHeight() / 2);
	}

	@Override
	public boolean isCineFilterShown() {
		// the score screen takes the place of the world
		return this.cineFilter.isDisplayed() && !this.scoreScreen.isVisible();
	}

	@Override
	public void renderCineFilter(final SpriteBatch batch) {
		this.cineFilter.render(batch, this.rootFrame,
				(this.uiViewport.getMinWorldWidth() - this.uiViewport.getWorldWidth()) / 2, screenBottom(),
				this.uiViewport.getWorldWidth(), this.uiViewport.getWorldHeight());
	}

	/** The world darkens under a dialog, the portrait scene drawn before the interface stays as it is. */
	private void renderDialogWorldDim(final SpriteBatch batch, final Texture black) {
		final float left = (this.uiViewport.getMinWorldWidth() - this.uiViewport.getWorldWidth()) / 2;
		final float right = left + this.uiViewport.getWorldWidth();
		final float bottom = screenBottom();
		final float height = this.uiViewport.getWorldHeight();
		final float top = bottom + height;
		batch.setColor(1, 1, 1, DIALOG_WORLD_DIM);
		if (this.infoPanel.isPortraitShown()) {
			final Rectangle portrait = this.infoPanel.portraitBounds(this.dialogDimPortrait);
			final float openLeft = Math.max(left, Math.min(right, portrait.x));
			final float openRight = Math.max(openLeft, Math.min(right, portrait.x + portrait.width));
			final float openBottom = Math.max(bottom, Math.min(top, portrait.y));
			final float openTop = Math.max(openBottom, Math.min(top, portrait.y + portrait.height));
			batch.draw(black, left, bottom, openLeft - left, height);
			batch.draw(black, openRight, bottom, right - openRight, height);
			batch.draw(black, openLeft, bottom, openRight - openLeft, openBottom - bottom);
			batch.draw(black, openLeft, openTop, openRight - openLeft, top - openTop);
		}
		else {
			batch.draw(black, left, bottom, right - left, height);
		}
		batch.setColor(1, 1, 1, 1);
	}

	/** The hero buttons, the command card and the inventory darken under a dialog; the portrait and minimap do not. */
	private void renderDialogButtonDim(final SpriteBatch batch, final Texture black) {
		batch.setColor(1, 1, 1, DIALOG_BUTTON_DIM);
		for (final CommandCardIcon[] row : this.commandCard) {
			drawDialogDim(batch, black, row);
		}
		for (final CommandCardIcon[] row : this.inventoryIcons) {
			drawDialogDim(batch, black, row);
		}
		batch.setColor(1, 1, 1, 1);
		this.groups.renderDialogDim(batch, black, DIALOG_BUTTON_DIM);
	}

	/** The clock is a model drawn after the dim, so it takes the dim of the buttons as its colour. */
	private void dimClock(final boolean dim) {
		if (dim != this.clockDimmed) {
			this.clockDimmed = dim;
			final float light = dim ? 1 - DIALOG_BUTTON_DIM : 1;
			this.timeIndicator.setVertexColor(new Color(light, light, light, 1));
		}
	}

	private static void drawDialogDim(final SpriteBatch batch, final Texture black, final CommandCardIcon[] icons) {
		for (final CommandCardIcon icon : icons) {
			if ((icon != null) && icon.isVisibleOnScreen()) {
				final Rectangle bounds = icon.getRenderBounds();
				batch.draw(black, bounds.x, bounds.y, bounds.width, bounds.height);
			}
		}
	}

	@Override
	public void render(final SpriteBatch batch, final GlyphLayout glyphLayout) {
		// The tool tips of a hero's window go over it, so they wait for renderModal too.
		this.tipOverHeroPanel = this.heroPanels.isVisible() && this.tooltipFrame.isVisible();
		if (this.tipOverHeroPanel) {
			this.tooltipFrame.setVisible(false);
		}
		// The dialogs are drawn by renderModal, over the minimap and the interface's 3D models drawn after this.
		for (int i = 0; i < this.modalFrames.length; i++) {
			this.modalFramesShown[i] = this.modalFrames[i].isVisible();
			this.modalFrames[i].setVisible(false);
		}
		if (this.cinematics.isScriptDialogDim()) {
			final Texture black = this.rootFrame.loadTexture("Textures\\Black32.blp");
			if (black != null) {
				renderDialogWorldDim(batch, black);
			}
		}
		if (DebugPaths.isOn()) {
			renderPathDebug(batch);
		}
		// The console and the minimap here; the frames made after the minimap are drawn by renderUpper, over the
		// console's models.
		this.rootFrame.setRenderedChildren(0, upperLayerStart());
		try {
			this.rootFrame.render(batch, this.rootFrame.getFont20(), glyphLayout);
		}
		finally {
			this.rootFrame.setRenderedChildren(0, Integer.MAX_VALUE);
		}
		if (this.arenaHudOn && arenaShown()) {
			arenaHud().renderLower(batch, arenaHudModel(), this.meleeUIMinimap.getFilledArea());
		}
		if (this.cinematics.isScriptDialogDim()) {
			final Texture black = this.rootFrame.loadTexture("Textures\\Black32.blp");
			if (black != null) {
				renderDialogButtonDim(batch, black);
			}
		}
		dimClock(this.cinematics.isScriptDialogDim());
		if (this.selectedUnit != null) {
			this.rootFrame.getFont20().setColor(Color.WHITE);
		}
		if (this.scoreScreen.isVisible()) {
			return;
		}
		final SimFrame presented = this.unitView.presentedFrame();
		this.timeIndicator.setSequence(
				(presented != null ? presented.falseTimeOfDay : this.war3MapViewer.simulation.isFalseTimeOfDay()) ? 1
						: 0);
		this.timeIndicator.setFrameByRatio((presented != null ? presented.timeOfDay
				: this.war3MapViewer.simulation.getGameTimeOfDay())
				/ this.war3MapViewer.simulation.getGameplayConstants().getGameDayHours());
		final List<TextTag> textTags = this.war3MapViewer.textTags;
		for (int i = 0, n = textTags.size(); i < n; i++) {
			final TextTag textTag = textTags.get(i);
			if (textTag.isVisible() && textTag.isShownTo(this.war3MapViewer.getLocalPlayerIndex())) {
				this.war3MapViewer.worldScene.camera.worldToScreen(screenCoordsVector, textTag.getPosition());
				if (this.war3MapViewer.worldScene.camera.rect.contains(screenCoordsVector.x,
						(Gdx.graphics.getHeight() - screenCoordsVector.y))
						&& !isWorldCovered(screenCoordsVector.x, Gdx.graphics.getHeight() - screenCoordsVector.y)) {
					final Vector2 unprojected = this.uiViewport.unproject(screenCoordsVector);
					unprojected.add(this.uiViewport.getMinWorldWidth() * textTag.getScreenCoordTravelOffset().x,
							this.uiViewport.getMinWorldHeight() * textTag.getScreenCoordTravelOffset().y);
					final float tagSize = textTagSize(textTag.getFontHeight());
					final BitmapFont myTextTagFont = this.rootFrame.textTagFont(tagSize);
					final ColorCodedText textTagText = textTag.getLayout();
					textTagText.set(textTag.getText(), myTextTagFont, glyphLayout,
							GameUI.convertY(this.uiViewport, tagSize),
							GameUI.convertX(this.uiViewport, TEXT_TAG_WRAP_WIDTH));
					float x = unprojected.x;
					float y = unprojected.y;
					if (textTag.isCentered()) {
						x -= (textTagText.getWidth() / 2);
						y += (textTagText.getHeight() / 2);
					}
					else {
						if (textTag.isCenteredOnPoint()) {
							x -= (textTagText.getWidth() / 2);
						}
						// The point is the bottom of the last line, below its descenders.
						y += textTagText.getHeight() - myTextTagFont.getDescent();
					}
					final Color textTagColor = this.textTagDrawColor.set(textTag.getColor());
					textTagColor.a = textTag.getDrawAlpha();
					this.textTagShadowColor.a = textTagColor.a;
					textTagText.drawInColor(batch, x,
							y - GameUI.convertY(this.uiViewport, TEXT_TAG_SHADOW_OFFSET_Y), this.textTagShadowColor);
					textTagText.draw(batch, x, y, textTagColor);
				}
			}
		}
	}

	private int upperLayerStart() {
		final int minimapIndex = this.minimapLayer == null ? -1
				: this.rootFrame.getChildFrames().indexOf(this.minimapLayer);
		return minimapIndex < 0 ? Integer.MAX_VALUE : minimapIndex + 1;
	}

	@Override
	public void renderUpper(final SpriteBatch batch, final GlyphLayout glyphLayout) {
		final int start = upperLayerStart();
		if (start < this.rootFrame.getChildFrames().size()) {
			// A dialog and what is over it are drawn by renderModal, over the models of the map's frames.
			final int front = this.rootFrame.getFrontIndex();
			this.rootFrame.setRenderedChildren(start, front < start ? Integer.MAX_VALUE : front);
			try {
				this.rootFrame.render(batch, this.rootFrame.getFont20(), glyphLayout);
			}
			finally {
				this.rootFrame.setRenderedChildren(0, Integer.MAX_VALUE);
			}
		}
		for (int i = 0; i < this.modalFrames.length; i++) {
			this.modalFrames[i].setVisible(this.modalFramesShown[i]);
		}
		if (this.tipOverHeroPanel) {
			this.tooltipFrame.setVisible(true);
		}
		if (this.scoreScreen.isVisible()) {
			return;
		}
		final float gameInterfaceAlpha = this.cinematics.getGameInterfaceAlpha();
		final FadingSpriteBatch fadingBatch = (gameInterfaceAlpha < 1f) && (batch instanceof FadingSpriteBatch)
				? (FadingSpriteBatch) batch
				: null;
		if (fadingBatch != null) {
			fadingBatch.setAlphaScale(gameInterfaceAlpha);
		}
		final ControlGroupBar bar = gameInterfaceAlpha > 0f ? this.groups.getControlGroupBar() : null;
		if (bar != null) {
			final int[] groupSizes = this.controlGroupBarSizes;
			final Texture[] groupIcons = this.controlGroupBarIcons;
			for (int group = 0; group < ControlGroupBar.SLOT_COUNT; group++) {
				final List<RenderUnit> members = group < this.controlGroups.size() ? this.controlGroups.get(group)
						: Collections.<RenderUnit>emptyList();
				groupSizes[group] = this.groups.livingCount(members);
				if (this.unitView.isFrameMode()) {
					groupIcons[group] = this.groups.controlGroupIcon(group);
					continue;
				}
				final CUnit strongest = MeleeUIControlGroups.strongestUnit(members);
				final UnitIconUI strongestUI = strongest == null ? null
						: this.war3MapViewer.getAbilityDataUI().getUnitUI(strongest.getTypeId());
				groupIcons[group] = strongestUI == null ? null : strongestUI.getIcon();
			}
			bar.render(batch, this.rootFrame.getFont20(), groupSizes, groupIcons);
		}
		if ((gameInterfaceAlpha > 0f) && arenaSchemeOn()) {
			renderArena(batch);
		}
		if (gameInterfaceAlpha > 0f) {
			renderItemPickup(batch);
		}
		if (fadingBatch != null) {
			fadingBatch.setAlphaScale(1f);
		}
		if (this.layoutEditor != null) {
			this.layoutEditor.render(batch, this.rootFrame.getFont20());
		}
		if (GameOptions.get().isShowTouchPoint()) {
			this.touchMarker.draw(batch, this.uiViewport, this.rootFrame.loadTexture(ItemPickupHud.RING, false),
					System.nanoTime());
		}
		final float screenLeft = (this.uiViewport.getMinWorldWidth() - this.uiViewport.getWorldWidth()) / 2;
		// A larger interface leaves no room beside the bars at the top: the text goes under them.
		final boolean enlarged = (this.uiViewport instanceof HudViewport)
				&& (((HudViewport) this.uiViewport).getScale() > 1);
		final float viewTop = Math.min(this.uiViewport.getMinWorldHeight(), this.uiViewport.getWorldHeight());
		final float barsLeft = enlarged ? screenLeft : topBarFramesLeft();
		final double barsBottom = topBarFramesBottom();
		final Rectangle heroButtons = this.groups.heroButtonsBounds(this.heroButtonsArea);
		final float left = this.heatRelief.drawBadge(batch, screenLeft + HudScreen.corner(this.uiViewport) + 8, viewTop,
				barsLeft, barsBottom, 8, heroButtons);
		this.perfIndicator.draw(batch, this.rootFrame.getFont14(), System.nanoTime(), left, viewTop, barsLeft, barsBottom,
				8, heroButtons);
		if ((this.draggingMouseButton == Input.Buttons.LEFT) && isSelectionOn(DRAG_SELECT_UI_OFF)
				&& isSelectionOn(DRAG_SELECT_OFF)) {
			batch.end();
			this.shapeRenderer.setProjectionMatrix(batch.getProjectionMatrix());
			this.shapeRenderer.setColor(Color.GREEN);
			Gdx.gl.glLineWidth(2);
			this.shapeRenderer.begin(ShapeType.Line);
			this.cameraManager.camera.worldToScreen(screenCoordsVector, this.lastMouseDragStart);
			final Vector2 unprojected = this.uiViewport.unproject(screenCoordsVector);
			final float x = unprojected.x;
			final float y = unprojected.y;
			this.cameraManager.camera.worldToScreen(screenCoordsVector, this.lastMouseClickLocation);
			final Vector2 unprojectedEnd = this.uiViewport.unproject(screenCoordsVector);
			final float minX = Math.min(x, unprojectedEnd.x);
			final float minY = Math.min(y, unprojectedEnd.y);
			this.shapeRenderer.rect(minX, minY, Math.max(x, unprojectedEnd.x) - minX,
					Math.max(y, unprojectedEnd.y) - minY);
			this.shapeRenderer.end();
			Gdx.gl.glLineWidth(1);
			batch.begin();
		}
	}

	private void renderMinimapLayer(final SpriteBatch batch) {
		if (this.scoreScreen.isVisible()) {
			return;
		}
		updateCoveredWorld();
		this.minimapPanel.updateMinimapCameraFrame();
		final float gameInterfaceAlpha = this.cinematics.getGameInterfaceAlpha();
		final FadingSpriteBatch fadingBatch = (gameInterfaceAlpha < 1f) && (batch instanceof FadingSpriteBatch)
				? (FadingSpriteBatch) batch
				: null;
		if (fadingBatch != null) {
			fadingBatch.setAlphaScale(gameInterfaceAlpha);
		}
		this.meleeUIMinimap.render(this.war3MapViewer.simulation, batch, this.war3MapViewer.units,
				this.war3MapViewer.getFogGhosts(), this.war3MapViewer.simulation.getPathingGrid(),
				this.war3MapViewer.getFogOfWar(), this.localPlayer);
		if (fadingBatch != null) {
			fadingBatch.setAlphaScale(1f);
		}
	}

	/** Whether a frame drawn over the minimap takes the mouse at this point before the minimap does. */
	boolean isMinimapCovered(final float x, final float y) {
		final List<UIFrame> children = this.rootFrame.getChildFrames();
		for (int i = children.size() - 1; i >= 0; i--) {
			final UIFrame child = children.get(i);
			if (child == this.minimapLayer) {
				return false;
			}
			if (child.isVisible() && !((child instanceof AbstractRenderableFrame)
					&& (((AbstractRenderableFrame) child).isHiddenByAncestor()
							|| ((AbstractRenderableFrame) child).isTransparent()))
					&& (child.getFrameChildUnderMouse(AbstractRenderableFrame.childX(this.rootFrame, child, x),
							AbstractRenderableFrame.childY(this.rootFrame, child, y)) != null)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The order over the console: the frames and dialogs of the map, the boards, the tool tips, the game's own dialogs.
	 * Clicks go through it from its end, so the own dialogs take them first.
	 */
	void stackLayers() {
		final UIFrame plainTop = addLayerEnd("SmashScriptLayer");
		this.boardLayer = addLayerEnd("SmashBoardLayer");
		this.rootFrame.placeOverPlain(this.tooltipFrame);
		this.rootFrame.placeOverPlain(this.hovertipFrame);
		for (final UIFrame modalFrame : this.modalFrames) {
			this.rootFrame.placeOverPlain(modalFrame);
		}
		this.rootFrame.setPlainTop(plainTop);
	}

	private UIFrame addLayerEnd(final String name) {
		final SimpleFrame end = new SimpleFrame(name, this.rootFrame);
		end.setVisible(false);
		this.rootFrame.add(end);
		return end;
	}

	/** Adds the frames the game makes for the multiboard, the leaderboard and the timer dialogs to their layer. */
	UIFrame enterBoardLayer() {
		return this.rootFrame.setAddUnder(this.boardLayer);
	}

	void leaveBoardLayer(final UIFrame previous) {
		this.rootFrame.setAddUnder(previous);
	}

	@Override
	public void renderModal(final SpriteBatch batch, final GlyphLayout glyphLayout) {
		final int front = this.rootFrame.getFrontIndex();
		if (front >= upperLayerStart()) {
			// The own dialogs come after all of these, and a hero's tool tip after them.
			for (int i = 0; i < this.modalFrames.length; i++) {
				this.modalFramesShown[i] = this.modalFrames[i].isVisible();
				this.modalFrames[i].setVisible(false);
			}
			if (this.tipOverHeroPanel) {
				this.tooltipFrame.setVisible(false);
			}
			this.rootFrame.setRenderedChildren(front, Integer.MAX_VALUE);
			try {
				this.rootFrame.render(batch, this.rootFrame.getFont20(), glyphLayout);
			}
			finally {
				this.rootFrame.setRenderedChildren(0, Integer.MAX_VALUE);
			}
			for (int i = 0; i < this.modalFrames.length; i++) {
				this.modalFrames[i].setVisible(this.modalFramesShown[i]);
			}
			if (this.tipOverHeroPanel) {
				this.tooltipFrame.setVisible(true);
			}
		}
		for (final UIFrame modalFrame : this.modalFrames) {
			modalFrame.render(batch, this.rootFrame.getFont20(), glyphLayout);
		}
		if (this.tipOverHeroPanel) {
			this.tooltipFrame.render(batch, this.rootFrame.getFont20(), glyphLayout);
		}
		this.input.typedLine.render(batch, glyphLayout);
	}

	public void portraitTalk(final UnitSound us) {
		this.infoPanel.portraitTalk(us);
	}

	public void setDraggingItem(final CItem itemInSlot) {
		this.commands.setDraggingItem(itemInSlot);
	}

	public void selectUnit(RenderUnit unit) {
		this.input.selectUnit(unit);
	}

	@Override
	public void rallyPointChanged() {
		// the flags follow the frame, which carries where they stand (see MeleeUICommands.updateFlags)
	}

	@Override
	public void waypointsChanged() {
	}

	@Override
	public void commandButton(final int buttonPositionX, final int buttonPositionY, final Texture icon,
			final int abilityHandleId, final int orderId, final int autoCastId, final boolean active,
			final boolean autoCastActive, final boolean menuButton, final String tip, final String uberTip,
			final char hotkey, final int goldCost, final int lumberCost, final int foodCost, final int manaCost,
			final float cooldownRemaining, final float cooldownMax, final int numberOverlay) {
		this.commands.commandButton(buttonPositionX, buttonPositionY, icon, abilityHandleId, orderId, autoCastId,
				active, autoCastActive, menuButton, tip, uberTip, hotkey, goldCost, lumberCost, foodCost, manaCost,
				cooldownRemaining, cooldownMax, numberOverlay);
	}

	@Override
	public void buff(final Texture icon, final int level, final String tip, final String uberTip,
			final boolean positive, final boolean leveled) {
		this.infoPanel.buff(icon, level, tip, uberTip, positive, leveled);
	}

	@Override
	public void timedLifeBar(final int level, final String toolTip, final float durationRemaining,
			final float durationMax) {
		this.infoPanel.timedLifeBar(level, toolTip, durationRemaining, durationMax);
	}

	@Override
	public void resize(final int width, final int height) {
		this.rootFrame.updateRootBounds();
		resizeWorldCamera(width, height);
		this.infoPanel.positionPortrait();
		this.groups.anchorHeroBar();
		this.cinematics.anchorCinematicPanel();
		this.menus.anchorTimeIndicator();
		// Timer dialogs and the leaderboard follow the right screen edge, which moves with the window width.
		this.timerDialogSlots.clear();
		this.leaderboardSlot = -1;
		this.multiboard.resetAnchor();
		if (this.arenaHudOn && (this.arenaHud != null)) {
			this.arenaHud.layout();
		}
		this.messages.followScreen();
		if (this.rootFrame.isAutoPosition()) {
			this.rootFrame.positionBounds(this.rootFrame, this.uiViewport);
		}
		// The frame under the mouse is another one now; the next mouse move shows its tooltip where it belongs.
		this.input.endTouchHover();
	}

	/**
	 * Reforged cinematics show the world on the whole screen, where the classic letterbox keeps the world in the
	 * area above the console.
	 */
	void updateWorldFrameViewport() {
		// The Hero Arena console stands over the world, which fills the screen under it.
		final boolean fullScreen = (this.reforgedCinematics && this.cinematicPanel.isVisible()) || this.arenaHudOn;
		final boolean inCinematic = this.cinematicPanel.isVisible();
		final Rectangle scriptRect = scriptWorldRectangle();
		final boolean scriptChanged = (scriptRect == null) ? (this.scriptWorldRect != null)
				: !scriptRect.equals(this.scriptWorldRect);
		if (((fullScreen != this.worldFrameFullScreen) || (inCinematic != this.worldFrameInCinematic) || scriptChanged)
				&& (this.worldFrameWidth > 0)) {
			this.worldFrameInCinematic = inCinematic;
			this.worldFrameFullScreen = fullScreen;
			this.scriptWorldRect = scriptRect == null ? null : new Rectangle(scriptRect);
			resizeWorldCamera(this.worldFrameWidth, this.worldFrameHeight);
		}
	}

	/**
	 * A script that moves or sizes the world frame puts the world there, whether it hides the game's interface or not.
	 * With the interface hidden and the frame left alone the world is the whole screen; null while the classic console
	 * keeps the world to its strip.
	 */
	private Rectangle scriptWorldRectangle() {
		final ScriptUiState state = this.war3MapViewer.scriptUiState;
		if (this.worldFrameWidth <= 0) {
			return null;
		}
		final UIFrame frame = state.getWorldFrame();
		// A script may only ask for the frame, to hang its own ones on it; that moves nothing.
		if ((frame == null) || hasFirstPlace(frame)) {
			return state.isOriginFramesHidden()
					? this.scriptWorldRectNow.set(0, 0, this.worldFrameWidth, this.worldFrameHeight)
					: null;
		}
		final Vector3 center = this.uiViewport.getCamera().position;
		final float uiWidth = this.uiViewport.getWorldWidth();
		final float uiHeight = this.uiViewport.getWorldHeight();
		final Rectangle view = this.uiViewRect.set(center.x - (uiWidth / 2), center.y - (uiHeight / 2), uiWidth,
				uiHeight);
		float left = frame.getFramePointX(FramePoint.LEFT);
		float right = frame.getFramePointX(FramePoint.RIGHT);
		// With the console left in place, a frame across the whole design keeps the world across the whole screen
		if (!state.isOriginFramesHidden() && (left <= 0.5f) && (right >= (this.uiViewport.getMinWorldWidth() - 0.5f))) {
			left = view.x;
			right = view.x + view.width;
		}
		return WorldViewRect.ofFrame(AbstractRenderableFrame.toHudX(frame, left),
				AbstractRenderableFrame.toHudX(frame, right),
				AbstractRenderableFrame.toHudY(frame, frame.getFramePointY(FramePoint.BOTTOM)),
				AbstractRenderableFrame.toHudY(frame, frame.getFramePointY(FramePoint.TOP)), view, this.worldFrameWidth, this.worldFrameHeight,
				this.scriptWorldRectNow);
	}

	/** Whether a frame still stands as it was made, with no point or size set by a script. */
	private static boolean hasFirstPlace(final UIFrame frame) {
		if (!(frame instanceof AbstractRenderableFrame)) {
			return false;
		}
		final AbstractRenderableFrame placed = (AbstractRenderableFrame) frame;
		return placed.hasOnlyFilledPoints() && (placed.getAssignedWidth() == 0) && (placed.getAssignedHeight() == 0);
	}

	/**
	 * The Classic console definitions (1.29 to 1.31) have no backdrop, yet their tiles are transparent in the lower part
	 * of the openings too, from about 0.117 down, where the world is still drawn to 0.111; the same black backdrop as
	 * the later definitions' fills that strip.
	 */
	private BackdropFrame createClassicConsoleBackdrop() {
		final BackdropFrame backdrop = new BackdropFrame("ConsoleUIBackdrop", this.consoleUI, false, false,
				this.rootFrame.loadTexture("Textures\\Black32.blp"), EnumSet.noneOf(BackdropCornerFlags.class), 0, 0,
				new Vector4Definition(0, 0, 0, 0), null, false);
		backdrop.setHeight(GameUI.convertY(this.uiViewport, CLASSIC_CONSOLE_BACKDROP_HEIGHT));
		backdrop.addSetPoint(new SetPoint(FramePoint.BOTTOMLEFT, this.consoleUI, FramePoint.BOTTOMLEFT, 0, 0));
		backdrop.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, this.consoleUI, FramePoint.BOTTOMRIGHT, 0, 0));
		return backdrop;
	}

	/** A script put the console away while the interface as a whole stays on the screen. */
	private boolean isConsoleBackdropAlone() {
		return this.war3MapViewer.scriptUiState.isOriginFramesHidden() && this.cinematics.isInterfaceShown()
				&& ((this.scoreScreen == null) || !this.scoreScreen.isVisible());
	}

	/** Whether the hover tip, as placed, reaches the top menu bar, the resource bar or above the world's top edge. */
	private boolean hovertipOverTopBar() {
		final Rectangle tip = ((AbstractRenderableFrame) this.hovertipFrame).getRenderBounds();
		final Rectangle menus = topBarBounds(this.upperButtonBar);
		final Rectangle resources = topBarBounds(this.resourceBar);
		final float worldTop = worldBarClip(this.hovertipClipTemp) ? this.hovertipClipTemp.y + this.hovertipClipTemp.height
				: Float.MAX_VALUE;
		return tipReachesTopBar(tip, worldTop, menus, resources);
	}

	/** What is only shown over the world: a click there is for what lies under it. */
	static String[] framesOverTheWorld() {
		return new String[] { "SmashHoverTip", "SmashHpBar", "SmashGameMessageFrame", "SmashErrorMessageFrame" };
	}

	private static Rectangle topBarBounds(final UIFrame bar) {
		return ((bar != null) && bar.isVisible() && (bar instanceof AbstractRenderableFrame))
				? ((AbstractRenderableFrame) bar).getRenderBounds() : null;
	}

	static boolean tipReachesTopBar(final Rectangle tip, final float worldTop, final Rectangle... bars) {
		for (final Rectangle bar : bars) {
			if ((bar != null) && tip.overlaps(bar)) {
				return true;
			}
		}
		return (tip.y + tip.height) > worldTop;
	}

	/**
	 * Whether a world bar with these bounds reaches into the interface at the top of the screen: the menu and resource
	 * bars, the clock, the Hero Arena scheme's bar and a shown multiboard. Such a bar is hidden whole, as nothing of the
	 * interface may be covered; the clock is a model, drawn under the bars, so it would not cover the bar itself.
	 */
	boolean worldBarUnderTopHud(final Rectangle bar) {
		if (!worldBarClip(this.topHudTemp)) {
			return false;
		}
		return this.multiboard.overlaps(bar) || reachesTopHud(bar, arenaTopLimit(), clockBounds(this.topHudTemp),
				topBarBounds(this.upperButtonBar), topBarBounds(this.resourceBar));
	}

	/**
	 * @param arenaLimit the bottom of the Hero Arena scheme's bar and board, NaN without them; across the whole width
	 * @param clock the rectangles of the interface, null for one not shown
	 */
	static boolean reachesTopHud(final Rectangle bar, final double arenaLimit, final Rectangle clock,
			final Rectangle menus, final Rectangle resources) {
		if (((clock != null) && bar.overlaps(clock)) || ((menus != null) && bar.overlaps(menus))
				|| ((resources != null) && bar.overlaps(resources))) {
			return true;
		}
		return !Double.isNaN(arenaLimit) && ((bar.y + bar.height) > arenaLimit);
	}

	/** The clock's housing hangs from the middle of the top of the 4:3 design, lower than the bars beside it. */
	private Rectangle clockBounds(final Rectangle out) {
		final float minWidth = this.uiViewport.getMinWorldWidth();
		final float minHeight = this.uiViewport.getMinWorldHeight();
		final float top = minHeight + Math.min(0, this.uiViewport.getWorldHeight() - minHeight);
		final float halfWidth = GameUI.convertX(this.uiViewport, CLOCK_HALF_WIDTH);
		final float height = GameUI.convertY(this.uiViewport, CLOCK_HEIGHT);
		return out.set((minWidth / 2) - halfWidth, top - height, halfWidth * 2, height);
	}

	/**
	 * The part of the UI the world bars are shown in, for the classic console: below the top bar, above the console.
	 * False when the world fills the screen and nothing is to be clipped.
	 */
	boolean worldBarClip(final Rectangle out) {
		if (this.worldFrameFullScreen || (this.scriptWorldRect != null) || !this.consoleUI.isVisible()) {
			return false;
		}
		final boolean packageInterface = this.war3MapViewer.isPackageInterface();
		// The bars are as high as in the design, whatever part of it a larger interface or a narrow screen shows.
		final float height = this.uiViewport.getMinWorldHeight();
		final float bottom = (packageInterface ? 0.21333f : 0.21f) * height;
		final float screenTop = screenBottom() + this.uiViewport.getWorldHeight();
		// On a screen narrower than the design the world goes on over the top bar.
		final float top = (packageInterface || (screenTop > height)) ? screenTop : screenTop - (0.025f * height);
		final float left = (this.uiViewport.getMinWorldWidth() - this.uiViewport.getWorldWidth()) / 2;
		out.set(left, bottom, this.uiViewport.getWorldWidth(), top - bottom);
		return true;
	}

	/** The screen's sides in the design's 0.8 wide units. */
	private float screenDesignLeft() {
		return (TouchHudGeometry.DESIGN_WIDTH / 2)
				* (1 - (this.uiViewport.getWorldWidth() / this.uiViewport.getMinWorldWidth()));
	}

	private float screenDesignRight() {
		return TouchHudGeometry.DESIGN_WIDTH - screenDesignLeft();
	}

	/**
	 * Lets the world's camera see down to the bottom of the screen where the console leaves it open; the framed
	 * picture stays where it is.
	 */
	private void resizeWorldCamera(final int width, final int height) {
		final Rectangle frame = setupWorldFrameViewport(width, height);
		float below = 0;
		if (this.worldOpenBeside) {
			below = frame.y;
			frame.height += below;
			frame.y = 0;
		}
		this.cameraManager.resize(frame, below);
		if (below <= 0) {
			this.war3MapViewer.worldScene.covered.set(0, 0, 0, 0);
		}
	}

	/** Sets the part under the console that the world is not drawn in, as the console stands this frame. */
	private void updateCoveredWorld() {
		final Rectangle covered = this.war3MapViewer.worldScene.covered;
		final float below = this.cameraManager.camera.getBelow();
		if ((below <= 0) || !this.consoleUI.isVisible()) {
			covered.set(0, 0, 0, 0);
			return;
		}
		ConsoleOpenings.covered(screenDesignLeft(), screenDesignRight(), 0, TouchHudGeometry.DESIGN_WIDTH,
				this.worldFrameWidth, below, covered);
	}

	/** Whether this pixel of the screen, counted up from its bottom, is one the console hides the world at. */
	boolean isWorldCovered(final float x, final float y) {
		return this.war3MapViewer.worldScene.covered.contains(x, y);
	}

	/** Where the dialogs and windows shown over the world stand, in the interface's units. */
	void addOpenWindows(final List<Rectangle> windows) {
		for (int i = 0; i < this.scriptDialogs.size(); i++) {
			final CScriptDialog dialog = this.scriptDialogs.get(i);
			if (dialog.isVisible()) {
				addWindowArt(dialog.getScriptDialogFrame(), windows);
			}
		}
		// render() hides the modal windows while the layers under them are drawn: what they were is kept.
		for (int i = 0; (this.modalFramesShown != null) && (i < this.modalFramesShown.length); i++) {
			if (this.modalFramesShown[i]) {
				addWindowArt(this.modalFrames[i], windows);
			}
		}
	}

	/** A window's own area, or for a holder that has none, those of what it shows. */
	static void addWindowArt(final UIFrame frame, final List<Rectangle> windows) {
		if (!(frame instanceof AbstractRenderableFrame)) {
			return;
		}
		final Rectangle bounds = ((AbstractRenderableFrame) frame).getRenderBounds();
		if ((bounds.width > 0) && (bounds.height > 0)) {
			windows.add(bounds);
		}
		else if (frame instanceof AbstractUIFrame) {
			for (final UIFrame child : ((AbstractUIFrame) frame).getChildFrames()) {
				if (child.isVisible()) {
					addWindowArt(child, windows);
				}
			}
		}
	}

	/** The whole screen in the interface's units. */
	void screenArea(final Rectangle out) {
		out.set((this.uiViewport.getMinWorldWidth() - this.uiViewport.getWorldWidth()) / 2, screenBottom(),
				this.uiViewport.getWorldWidth(), this.uiViewport.getWorldHeight());
	}

	/**
	 * The strips beside the console under the part of the interface that {@code above} begins at, in the interface's
	 * units; false when there are none.
	 */
	boolean besideConsole(final float above, final Rectangle left, final Rectangle right) {
		if (!this.worldOpenBeside || !this.consoleUI.isVisible()) {
			return false;
		}
		final float screenLeft = (this.uiViewport.getMinWorldWidth() - this.uiViewport.getWorldWidth()) / 2;
		final float screenRight = screenLeft + this.uiViewport.getWorldWidth();
		final float artLeft = GameUI.convertX(this.uiViewport, this.consoleSideFill.artLeft());
		final float artRight = GameUI.convertX(this.uiViewport, this.consoleSideFill.artRight());
		final float bottom = screenBottom();
		left.set(screenLeft, bottom, Math.max(0, artLeft - screenLeft), above - bottom);
		right.set(artRight, bottom, Math.max(0, screenRight - artRight), above - bottom);
		return true;
	}

	private Rectangle setupWorldFrameViewport(final int width, final int height) {
		this.worldFrameWidth = width;
		this.worldFrameHeight = height;
		this.worldOpenBeside = false;
		if (this.scriptWorldRect != null) {
			this.tempRect.set(this.scriptWorldRect);
			this.cameraManager.setProjectionHeightScale(1);
			return this.tempRect;
		}
		this.tempRect.x = 0;
		this.tempRect.width = width;
		if (this.worldFrameFullScreen) {
			this.tempRect.y = 0;
			this.tempRect.height = height;
			this.cameraManager.setProjectionHeightScale(1);
			return this.tempRect;
		}
		// The classic world is projected into the strip between the top bar (0.015 of the 0.6 high UI) and the console
		// (from 0.126), but drawn up to the screen edge, since the bar's tiles leave its corners clear; so the
		// viewport is as tall as that strip is far from the screen top, with the field of view stretched to match.
		// The packages' world is projected into everything above their console.
		final boolean packageInterface = this.war3MapViewer.isPackageInterface();
		// On a screen narrower than the design the lower bar of a cinematic is a smaller part of it.
		final float barShare = this.worldFrameInCinematic
				? Math.min(1, this.uiViewport.getMinWorldHeight() / this.uiViewport.getWorldHeight()) : 1;
		final float bottomHeight = (packageInterface ? 0.21333f : 0.21f) * height * barShare;
		final float topHeight = packageInterface ? 0 : 0.025f * height;
		final float stripHeight = height - topHeight - bottomHeight;
		final float viewportHeight = packageInterface ? stripHeight : stripHeight + topHeight * 2;
		this.tempRect.y = height - (int) viewportHeight;
		this.tempRect.height = (int) viewportHeight;
		this.cameraManager.setProjectionHeightScale(viewportHeight / stripHeight);
		this.worldOpenBeside = (this.consoleSideFill != null) && !this.consoleSidePanels && !this.worldFrameInCinematic
				&& ConsoleOpenings.openBeside(screenDesignLeft(), screenDesignRight(), this.consoleSideFill.artLeft(),
						this.consoleSideFill.artRight());
		return this.tempRect;
	}

	public void positionPortrait() {
		this.infoPanel.positionPortrait();
	}

	@Override
	public void lifeChanged() {
		unitStateChanged(this.unitStateSent, UNIT_LIFE, this.infoPanel::lifeChanged);
	}

	@Override
	public void hideStateChanged() {
		unitStateChanged(this.unitStateSent, UNIT_HIDDEN, this.infoPanel::hideStateChanged);
	}

	@Override
	public void manaChanged() {
		unitStateChanged(this.unitStateSent, UNIT_MANA, this.infoPanel::manaChanged);
	}

	@Override
	public void goldChanged() {
		if (!isSimulationThreadCall()) {
			this.menus.goldChanged();
		}
	}

	@Override
	public void lumberChanged() {
		if (!isSimulationThreadCall()) {
			this.menus.lumberChanged();
		}
	}

	@Override
	public void foodChanged() {
		if (!isSimulationThreadCall()) {
			this.menus.foodChanged();
		}
	}

	/**
	 * A replay's Restart, or a seek back: the replay is loaded again and plays from its start at normal speed, on to
	 * the step undrawn.
	 */
	private void restartReplay(final int startTick) {
		final ReplaySession session = this.war3MapViewer.getReplaySession();
		if (!(session instanceof ReplayPlayback) || (((ReplayPlayback) session).getFile() == null)) {
			return;
		}
		final ReplayPlayback playback = (ReplayPlayback) session;
		this.war3MapViewer.getGameExit().setNextReplay(playback.getFile(), startTick, playback.isForced());
		this.war3MapViewer.setGamePaused(War3MapViewer.PauseSource.MENU, false);
		quitMission();
	}

	@Override
	public void upkeepChanged() {
		if (!isSimulationThreadCall()) {
			this.menus.upkeepChanged();
		}
	}

	@Override
	public void heroDeath() {
		afterSimulation(() -> {
			if (this.selectedUnit != null) {
				if (this.selectedUnit.getSimulationUnit().getUnitType().isRevivesHeroes()) {
					reloadSelectedUnitUI();
				}
			}
		});
	}

	@Override
	public void heroTokensChanged() {
		// A hero token makes the heroes an altar trains free, which its buttons show.
		afterSimulation(this::reloadSelectedUnitUI);
	}

	@Override
	public void ordersChanged() {
		unitStateChanged(this.unitStateSent, UNIT_ORDERS, () -> {
			reloadSelectedUnitUI();
			this.tooltips.reloadHoveredTooltip();
		});
	}

	private void reloadSelectedUnitPanel() {
		unitStateChanged(this.unitStateSent, UNIT_PANEL,
				() -> reloadSelectedUnitUI());
	}

	@Override
	public void heroStatsChanged() {
		reloadSelectedUnitPanel();
	}

	@Override
	public void attacksChanged() {
		reloadSelectedUnitPanel();
	}

	@Override
	public void abilitiesChanged() {
		reloadSelectedUnitPanel();
	}

	@Override
	public void upgradesChanged() {
		reloadSelectedUnitPanel();
	}

	@Override
	public void inventoryChanged() {
		reloadSelectedUnitPanel();
	}

	@Override
	public void itemChargesChanged() {
		reloadSelectedUnitPanel();
	}

	@Override
	public void queueChanged() {
		reloadSelectedUnitPanel();
	}

	public RenderUnit getSelectedUnit() {
		return this.selectedUnit;
	}

	/** Window pixel (from the top left) of the middle of a command card button; false when it is not shown. */
	public boolean commandCardScreenPoint(final int column, final int row, final int[] out) {
		if ((row < 0) || (row >= COMMAND_CARD_HEIGHT) || (column < 0) || (column >= COMMAND_CARD_WIDTH)) {
			return false;
		}
		final CommandCardIcon icon = this.commandCard[row][column];
		if (!icon.isVisible()) {
			return false;
		}
		screenCoordsVector.set(icon.getFramePointX(FramePoint.CENTER), icon.getFramePointY(FramePoint.CENTER));
		this.uiViewport.project(screenCoordsVector);
		out[0] = Math.round(screenCoordsVector.x);
		out[1] = Gdx.graphics.getHeight() - Math.round(screenCoordsVector.y);
		return true;
	}

	private final float[] ringProbe = new float[3];

	/** Test input: the middle of a part of the Hero Arena console in window pixels, y down; false when not shown. */
	public boolean arenaPartScreenPoint(final String part, final int index, final float[] out) {
		if ("ring".equals(part)) {
			// the left thumb's ring (the stick), whether or not the console is up
			if (!touchRing(this.ringProbe)) {
				return false;
			}
			out[0] = this.ringProbe[0];
			out[1] = this.ringProbe[1];
			return true;
		}
		return this.arenaHudOn && (this.arenaHud != null) && this.arenaHud.partScreenPoint(part, index, out);
	}

	/** Opens the editor of the touch buttons on this interface; the game stands still while it is open. */
	void openTouchLayoutEditor() {
		if (this.layoutEditor == null) {
			this.layoutEditor = new HudLayoutEditor(this.rootFrame, this.uiViewport,
					this.war3MapViewer::isPackageInterface, new HudLayoutEditor.Host() {
				@Override
				public void layoutChanged() {
					MeleeUI.this.groups.anchorHeroBar();
					MeleeUI.this.groups.positionHeroBar();
				}

				@Override
				public boolean stickOnly() {
					return arenaSchemeOn();
				}

				@Override
				public void stickUsual(final float[] screen, final float[] out) {
					ringView().usualRect(chosenSize(), screen, out);
				}

				@Override
				public boolean abilitiesUsual(final float[] screen, final float[] out) {
					if (!MeleeUI.this.arenaHudOn) {
						return false;
					}
					MeleeUI.this.arenaHud.editorBlockUsual(out);
					return true;
				}

				@Override
				public com.etheller.warsmash.input.touch.TouchHudDivider abilitiesDivider() {
					return MeleeUI.this.arenaHud.divider();
				}

				@Override
				public void closed() {
					if (isSinglePlayerGame()) {
						MeleeUI.this.war3MapViewer.setGamePaused(War3MapViewer.PauseSource.MENU, false);
					}
				}
			});
		}
		if (isSinglePlayerGame()) {
			this.war3MapViewer.setGamePaused(War3MapViewer.PauseSource.MENU, true);
		}
		this.layoutEditor.begin();
	}

	@Override
	public boolean keyDown(final int keycode) {
		if ((this.layoutEditor != null) && this.layoutEditor.isActive()) {
			if ((keycode == Input.Keys.ESCAPE) || (keycode == Input.Keys.BACK)) {
				this.layoutEditor.back();
			}
			return true;
		}
		if (this.scoreScreen.isVisible()) {
			// nothing behind it opens or takes a key
			if ((keycode == Input.Keys.ESCAPE) || (keycode == Input.Keys.BACK)) {
				this.scoreScreen.pressOk();
			}
			return true;
		}
		final FocusableFrame box = this.input.typingInto();
		this.input.heldKeys.press(keycode, box);
		if (box == null) {
			sendScriptKeyEvent(keycode, true);
		}
		return this.input.keyDown(keycode);
	}

	@Override
	public UIFrame getOriginFrame(final int originType, final int index) {
		return this.originFrames.get(originType, index);
	}

	@Override
	public UIFrame getNamedFrame(final String name) {
		return this.originFrames.getNamed(name);
	}

	@Override
	public boolean mayNameFrame(final String name) {
		return this.originFrames.mayName(name);
	}

	@Override
	public void setFrameEventSink(final FrameEventSink sink) {
		this.frameEvents = sink;
	}

	@Override
	public void setScriptFocus(final UIFrame frame, final boolean focus) {
		if (focus) {
			if ((frame instanceof FocusableFrame) && ((FocusableFrame) frame).isFocusable()) {
				takeScriptFocus((FocusableFrame) frame);
			}
		}
		else if (frame == this.scriptFocus) {
			takeScriptFocus(null);
		}
	}

	void takeScriptFocus(final FocusableFrame frame) {
		if (frame == this.scriptFocus) {
			return;
		}
		if (this.scriptFocus != null) {
			this.scriptFocus.onFocusLost();
		}
		this.scriptFocus = frame;
		if (frame != null) {
			frame.onFocusGained();
		}
	}

	@Override
	public CPlayerUnitOrderListener getUnitOrderListener() {
		return this.unitOrderListener;
	}

	@Override
	public CUnit getMouseFocusUnit() {
		return this.mouseOverUnit instanceof RenderUnit ? ((RenderUnit) this.mouseOverUnit).getSimulationUnit() : null;
	}

	/** A key the player presses reaches the key triggers of a script as a player command, like every input. */
	private void sendScriptKeyEvent(final int keycode, final boolean down) {
		final int localPlayerIndex = this.war3MapViewer.getLocalPlayerIndex();
		if ((this.unitOrderListener == null) || (localPlayerIndex < 0)) {
			return;
		}
		final int virtualKey = OsKeys.toVirtual(keycode);
		final JassGameEventsWar3 arrowEvent = OsKeys.arrowEvent(keycode, down);
		if ((arrowEvent != null) && localPlayerListens(arrowEvent)) {
			this.unitOrderListener.issueGuiPlayerEvent(arrowEvent.getEventId());
		}
		if ((virtualKey >= 0) && localPlayerListens(
				down ? JassGameEventsWar3.EVENT_PLAYER_KEY_DOWN : JassGameEventsWar3.EVENT_PLAYER_KEY_UP)) {
			this.unitOrderListener.keyEvent(virtualKey, OsKeys.heldMetaKeys(Gdx.input), down);
		}
	}

	/**
	 * Whether a trigger of the local player listens for the input event. With frames it is what the frame on screen
	 * says, since the player's trigger lists are changed by the simulation thread.
	 */
	boolean localPlayerListens(final JassGameEventsWar3 eventType) {
		final PresentationClock clock = this.war3MapViewer.getPresentation();
		if (clock == null) {
			final CPlayer player = this.war3MapViewer.simulation.getPlayer(this.war3MapViewer.getLocalPlayerIndex());
			return (player != null) && player.hasPlayerEvents(eventType);
		}
		final SimFrame frame = clock.frameBefore();
		if ((frame == null) || !frame.ui.playersWritten) {
			return false;
		}
		final int bit;
		switch (eventType) {
		case EVENT_PLAYER_KEY_DOWN:
			bit = UiFrameState.EVENT_KEY_DOWN;
			break;
		case EVENT_PLAYER_KEY_UP:
			bit = UiFrameState.EVENT_KEY_UP;
			break;
		case EVENT_PLAYER_MOUSE_DOWN:
			bit = UiFrameState.EVENT_MOUSE_DOWN;
			break;
		case EVENT_PLAYER_MOUSE_UP:
			bit = UiFrameState.EVENT_MOUSE_UP;
			break;
		case EVENT_PLAYER_MOUSE_MOVE:
			bit = UiFrameState.EVENT_MOUSE_MOVE;
			break;
		default:
			int arrow = -1;
			for (int i = 0; i < UiFrameState.ARROW_EVENTS.length; i++) {
				if (UiFrameState.ARROW_EVENTS[i] == eventType) {
					arrow = i;
				}
			}
			if (arrow < 0) {
				return false;
			}
			bit = 1 << (UiFrameState.EVENT_ARROW_FIRST_BIT + arrow);
		}
		return (frame.ui.localPlayerEvents & bit) != 0;
	}

	public boolean keyTyped(final char character) {
		return this.input.keyTyped(character);
	}

	/** Lets go of every key: a window without the focus, or an app in the background, may not hear of their release. */
	public void releaseKeys() {
		for (final int keycode : this.input.heldKeys.keycodes()) {
			keyUp(keycode);
		}
		this.input.heldKeys.expectNoLetter();
	}

	/** A key press that was answered before it came here, so that its letter is typed nowhere either. */
	public void keyTaken(final int keycode) {
		this.input.heldKeys.take(keycode);
	}

	/** Whether a text box has the keys. */
	public boolean isTyping() {
		return this.input.typingInto() != null;
	}

	@Override
	public void tapKey(final int keycode) {
		keyDown(keycode);
		keyUp(keycode);
		expectNoLetter();
	}

	/** The last key pressed types nothing. */
	public void expectNoLetter() {
		this.input.heldKeys.expectNoLetter();
	}

	@Override
	public boolean keyUp(final int keycode) {
		if (this.input.heldKeys.release(keycode)) {
			sendScriptKeyEvent(keycode, false);
		}
		return this.input.keyUp(keycode);
	}

	@Override
	public boolean scrolled(final float amountX, final float amountY) {
		return this.input.scrolled(amountX, amountY);
	}

	@Override
	public boolean touchDown(final int screenX, final int screenY, final float worldScreenY, final int button) {
		if ((this.layoutEditor != null) && this.layoutEditor.mouse(0, screenX, screenY)) {
			return true;
		}
		this.input.sendMouseEvent(JassGameEventsWar3.EVENT_PLAYER_MOUSE_DOWN, screenX, screenY, worldScreenY, button);
		return this.input.touchDown(screenX, screenY, worldScreenY, button);
	}

	@Override
	public boolean touchUp(final int screenX, final int screenY, final float worldScreenY, final int button) {
		if ((this.layoutEditor != null) && this.layoutEditor.mouse(1, screenX, screenY)) {
			return true;
		}
		this.input.sendMouseEvent(JassGameEventsWar3.EVENT_PLAYER_MOUSE_UP, screenX, screenY, worldScreenY, button);
		return this.input.touchUp(screenX, screenY, worldScreenY, button);
	}

	public void assignControlGroup(final int group, final boolean add) {
		this.groups.assignControlGroup(group, add);
	}

	public boolean selectControlGroup(final int group) {
		return this.groups.selectControlGroup(group);
	}

	public List<RenderUnit> getControlGroup(final int group) {
		return this.groups.getControlGroup(group);
	}

	public boolean isOverSlider(final int screenX, final int screenY) {
		return this.input.isOverSlider(screenX, screenY);
	}

	@Override
	public boolean touchDragged(final int screenX, final int screenY, final float worldScreenY, final int pointer) {
		if ((this.layoutEditor != null) && this.layoutEditor.mouse(2, screenX, screenY)) {
			return true;
		}
		this.input.sendMouseEvent(JassGameEventsWar3.EVENT_PLAYER_MOUSE_MOVE, screenX, screenY, worldScreenY, 0);
		return this.input.touchDragged(screenX, screenY, worldScreenY, pointer);
	}

	@Override
	public boolean isOverClickableUi(final int screenX, final int screenY) {
		return this.input.isOverClickableUi(screenX, screenY);
	}

	@Override
	public PointKind pointKindAt(final int screenX, final int screenY) {
		return this.input.pointKindAt(screenX, screenY);
	}

	@Override
	public boolean hasOrderableSelection() {
		return this.input.hasOrderableSelection();
	}

	@Override
	public int selectionRoles() {
		return this.input.selectionRoles();
	}

	@Override
	public boolean isOwnOrderTargetAt(final int screenX, final int screenY) {
		return this.input.isOwnOrderTargetAt(screenX, screenY);
	}

	@Override
	public Object followTargetAt(final int screenX, final int screenY) {
		return this.input.followTargetAt(screenX, screenY);
	}

	@Override
	public boolean isWayGateAt(final int screenX, final int screenY) {
		return this.input.isWayGateAt(screenX, screenY);
	}

	@Override
	public boolean isOverInventorySlot(final int screenX, final int screenY) {
		return this.commands.isOverInventorySlot(screenX, screenY);
	}

	@Override
	public boolean isOverAutocastButton(final int screenX, final int screenY) {
		return this.commands.isOverAutocastButton(screenX, screenY);
	}

	@Override
	public boolean isOverAmountField(final int screenX, final int screenY) {
		screenCoordsVector.set(screenX, screenY);
		this.uiViewport.unproject(screenCoordsVector);
		return this.allianceDialog.isOverTradeField(screenCoordsVector.x, screenCoordsVector.y);
	}

	@Override
	public int inventorySlotAt(final int screenX, final int screenY) {
		return this.commands.inventorySlotAt(screenX, screenY);
	}

	@Override
	public boolean isCarryingItem() {
		return this.draggingItem != null;
	}

	@Override
	public void cancelCarriedItem() {
		this.commands.cancelCarriedItem();
	}

	@Override
	public boolean isOverInterface(final int screenX, final int screenY) {
		return this.input.isOverInterface(screenX, screenY);
	}

	@Override
	public Object touchedButtonAt(final int screenX, final int screenY) {
		return this.input.touchedButtonAt(screenX, screenY);
	}

	@Override
	public boolean hasActiveCommand() {
		return this.commands.hasActiveCommand();
	}

	@Override
	public boolean isPlacingBuilding() {
		return this.commands.isPlacingBuilding();
	}

	@Override
	public boolean screenToWorld(final int screenX, final int screenY, final float[] out) {
		return this.input.screenToWorld(screenX, screenY, out);
	}

	@Override
	public void worldToScreen(final float[] world, final float[] out) {
		this.input.worldToScreen(world, out);
	}

	@Override
	public int touchOverlaySlotAt(final int screenX, final int screenY) {
		if (this.smashEscMenu.isVisible()) {
			return -1;
		}
		return this.groups.touchOverlaySlotAt(screenX, screenY);
	}

	@Override
	public void selectControlGroupSlot(final int slot) {
		this.groups.selectControlGroupSlot(slot);
	}

	@Override
	public void assignControlGroupSlot(final int slot, final boolean add) {
		this.groups.assignControlGroupSlot(slot, add);
	}

	@Override
	public void dragControlGroupSlot(final int slot, final int screenX, final int screenY, final boolean drop) {
		this.groups.dragControlGroupSlot(slot, screenX, screenY, drop);
	}

	@Override
	public void noteAlertPosition(final int playerIndex, final float x, final float y) {
		this.minimapPanel.noteAlertPosition(playerIndex, x, y);
	}

	@Override
	public void unitAttacked(final CUnit unit, final CUnit attacker) {
		if (this.war3MapViewer.isFastForwarding()) {
			// an alert is of its moment
			return;
		}
		this.minimapPanel.unitAttacked(unit, attacker);
		this.groups.unitAttacked(unit, attacker);
	}

	@Override
	public void heroDied(final CUnit hero) {
		this.messages.heroDied(hero);
	}

	@Override
	public void cancelPointerDrag() {
		this.input.cancelPointerDrag();
	}

	/** Whether the game menu, the chat line or the editor of the layout is open, which Back leaves before anything else. */
	public boolean isBackTaken() {
		return this.smashEscMenu.isVisible() || this.chat.isEntryOpen() || this.heroPanels.isVisible()
				|| ((this.layoutEditor != null) && this.layoutEditor.isActive());
	}

	@Override
	public boolean skipCinematic() {
		return this.cinematics.skipCinematic();
	}

	@Override
	public void endTouchHover() {
		this.input.endTouchHover();
	}

	@Override
	public boolean touchScrollBounds(final float[] out) {
		if (!this.userControlEnabled || this.cinematicPanel.isVisible() || this.smashEscMenu.isVisible()) {
			return false;
		}
		final float left = this.uiViewport.getScreenX();
		final float top = this.uiViewport.getTopGutterHeight();
		final float height = this.uiViewport.getScreenHeight();
		out[0] = left;
		out[1] = top;
		out[2] = left + this.uiViewport.getScreenWidth();
		out[3] = top + height;
		if (worldBarClip(this.touchScrollRect)) {
			// The console's top edge, from the bottom of the interface as the viewport shows it.
			out[3] = top + (height * (1 - ((this.touchScrollRect.y - screenBottom()) / this.uiViewport.getWorldHeight())));
		}
		return true;
	}

	@Override
	public void touchScroll(final float right, final float up) {
		if ((right != 0) || (up != 0)) {
			this.arenaFollow = false;
		}
		this.cameraManager.touchScroll(right, up);
	}

	/** The player's Hero Arena settings, changed live from Options. */
	ArenaSettings arenaSettings() {
		return TouchInputRouter.installedArenaSettings();
	}

	/** Whether the Hero Arena scheme is in force, which brings the ring and the bar of the teams' heroes. */
	boolean arenaSchemeOn() {
		return TouchInputRouter.isActive()
				&& (TouchInputRouter.installedRouter().touchLayout() == TouchLayout.HERO_ARENA)
				&& !this.war3MapViewer.isReplayPlayback();
	}

	/** Whether the player has the control of the game and no menu or screen covers it. */
	private boolean arenaShown() {
		return this.userControlEnabled && !this.cinematicPanel.isVisible() && !this.scoreScreen.isVisible()
				&& !this.smashEscMenu.isVisible();
	}

	/** The teams' bar takes the lists the frame carries; the simulation thread makes them. */
	private void updateArenaRoster() {
		if (arenaSchemeOn()) {
			this.arenaRoster.readFrom(this.commands.frameState(false).arena.roster);
		}
	}

	private ThumbRingView ringView() {
		if (this.ringView == null) {
			this.ringView = new ThumbRingView(this.uiViewport, this.war3MapViewer::isPackageInterface,
					arenaSkin());
		}
		return this.ringView;
	}

	/**
	 * The right edge of the Hero Arena stick in the interface's units, NaN unless the stick stands at the left end of
	 * lines that begin at this left edge and stack up from this bottom.
	 */
	float arenaStickRight(final float left, final float bottom) {
		final float perPixel = this.uiViewport.getWorldWidth() / Math.max(1, this.uiViewport.getScreenWidth());
		final float perPixelY = this.uiViewport.getWorldHeight() / Math.max(1, this.uiViewport.getScreenHeight());
		final float screenLeft = this.uiViewport.getCamera().position.x - (this.uiViewport.getWorldWidth() / 2);
		final float screenBottom = this.uiViewport.getCamera().position.y - (this.uiViewport.getWorldHeight() / 2);
		return screenLeft + (arenaStickRightPixels((left - screenLeft) / perPixel, (bottom - screenBottom) / perPixelY)
				* perPixel);
	}

	/** The same in pixels of the game's viewport, from its left edge and up from its bottom. */
	float arenaStickRightPixels(final float left, final float bottom) {
		if (!arenaSchemeOn()) {
			return Float.NaN;
		}
		ringView().layout(chosenSize());
		this.ringView.box(this.stickBox);
		final float middle = this.stickBox[0] - this.uiViewport.getScreenX();
		final float top = this.uiViewport.getScreenHeight()
				- (this.stickBox[1] - this.stickBox[2] - this.uiViewport.getTopGutterHeight());
		final boolean atLeftEnd = (middle - this.stickBox[2]) < (left + (0.1f * this.uiViewport.getScreenWidth()));
		return atLeftEnd && (top > bottom) ? middle + this.stickBox[2] : Float.NaN;
	}

	/** The left edge of the Hero Arena buttons on the right that reach above this height, NaN where none does. */
	float arenaButtonsLeft(final float bottom) {
		return this.arenaHudOn && (this.arenaHud != null) ? this.arenaHud.buttonsLeft(bottom) : Float.NaN;
	}

	ArenaSkin arenaSkin() {
		if (this.arenaSkin == null) {
			this.arenaSkin = new ArenaSkin(this.rootFrame, this.war3MapViewer.isPackageInterface());
		}
		return this.arenaSkin;
	}

	private HeroArenaBar arenaBar() {
		if (this.arenaBar == null) {
			this.arenaBar = new HeroArenaBar(this.uiViewport, this.war3MapViewer::isPackageInterface,
					this::topBarFramesBottom,
					this.rootFrame.generateFont(0.011f), new HeroArenaBar.Texts() {
						@Override
						public String backIn(final String time) {
							return MeleeUI.this.rootFrame.smashString("SMASH_HERO_ARENA_BACK_IN", "Back in %s")
									.replace("%s", time);
						}

						@Override
						public String dead() {
							return MeleeUI.this.rootFrame.smashString("SMASH_HERO_ARENA_DEAD", "Dead");
						}

						@Override
						public String unknownHero() {
							return MeleeUI.this.rootFrame.smashString("SMASH_HERO_ARENA_UNSEEN", "Not seen yet");
						}

						@Override
						public String levelOf(final int level) {
							return MeleeUI.this.rootFrame.smashString("SMASH_HERO_ARENA_LEVEL", "level %d")
									.replace("%d", Integer.toString(level));
						}
					}, arenaSkin());
		}
		return this.arenaBar;
	}

	/** The lowest edge of the drawn top menu and resource bars in viewport units, NaN while neither is shown. */
	private double topBarFramesBottom() {
		final Rectangle buttons = topBarBounds(this.upperButtonBar);
		final Rectangle resources = topBarBounds(this.resourceBar);
		if ((buttons != null) && (resources != null)) {
			return Math.min(buttons.y, resources.y);
		}
		return buttons != null ? buttons.y : resources != null ? resources.y : Float.NaN;
	}

	/** The left edge of the leftmost drawn bar at the top in viewport units; no text reaches it while none is shown. */
	private float topBarFramesLeft() {
		final Rectangle buttons = topBarBounds(this.upperButtonBar);
		final Rectangle resources = topBarBounds(this.resourceBar);
		return Math.min(buttons != null ? buttons.x : Float.POSITIVE_INFINITY,
				resources != null ? resources.x : Float.POSITIVE_INFINITY);
	}

	private Texture arenaIcon(final War3ID type, final boolean dead) {
		final UnitIconUI ui = this.war3MapViewer.getAbilityDataUI().getUnitUI(type);
		return ui == null ? null : dead ? ui.getIconDisabled() : ui.getIcon();
	}

	/**
	 * The hero the stick walks and the ring brings the camera back to: of the player's heroes the one it selected alone
	 * last, while it lives, else the first living one, else the first.
	 */
	private CUnit arenaHero() {
		return ArenaHeroPick.pick(this.arenaChosenHero, this.localPlayer.getHeroes(), this.arenaHeroCheck);
	}

	private HeroArenaHud arenaHud() {
		if (this.arenaHud == null) {
			this.arenaHud = new HeroArenaHud(this);
		}
		return this.arenaHud;
	}

	/** Whether the Hero Arena console stands in the place of the classic one now. */
	boolean arenaHudOn() {
		return this.arenaHudOn;
	}

	/**
	 * Every frame: the Hero Arena scheme puts its console in the place of the classic one, which stays made and is only
	 * hidden, and gives it back when the scheme is left or a map script takes the interface over.
	 */
	private void updateArenaHud() {
		final boolean on = arenaSchemeOn() && !this.war3MapViewer.scriptUiState.isOriginFramesHidden();
		if (on && this.arenaHudOn && this.arenaHud.holdsFinger() && !arenaShown()) {
			// A menu opened under a finger that rests: its aim and its marks must not stand behind it.
			this.war3MapViewer.whileSimulationHeld(this.arenaHud::cancelPointer);
		}
		if (on != this.arenaHudOn) {
			this.arenaHudOn = on;
			this.arenaWriter.setOn(on);
			this.arenaWriter.setLocalPlayer(this.localPlayer.getId());
			arenaWriterSource();
			this.commands.frames().inputsChanged();
			if (on) {
				arenaHud();
				this.meleeUIMinimap.getDisplayArea(this.arenaHudMinimapBefore);
			}
			else {
				this.arenaHud.cancelPointer();
				this.arenaHud.window().reset();
				this.meleeUIMinimap.setDisplayArea(this.arenaHudMinimapBefore.x, this.arenaHudMinimapBefore.y,
						this.arenaHudMinimapBefore.width, this.arenaHudMinimapBefore.height);
			}
			replaceConsole(on);
			this.infoPanel.positionPortrait();
			this.groups.anchorHeroBar();
			this.groups.positionHeroBar();
			this.meleeUIMinimap.setKeepIconsInside(on);
		}
		if (!on) {
			return;
		}
		this.arenaHud.layout();
		this.arenaHud.minimapBounds(this.arenaHudMinimap);
		this.meleeUIMinimap.setDisplayArea(this.arenaHudMinimap[0], this.arenaHudMinimap[1], this.arenaHudMinimap[2],
				this.arenaHudMinimap[3]);
		this.infoPanel.positionPortrait();
	}

	/** Hides or shows again the frames of the classic console that the Hero Arena console takes the place of. */
	private void replaceConsole(final boolean replaced) {
		if (this.consoleUI instanceof AbstractUIFrame) {
			for (final UIFrame child : ((AbstractUIFrame) this.consoleUI).getChildFrames()) {
				// The top bar, its art and the resources stay; they belong to the console only as frames.
				if ((child != this.resourceBar) && (child != this.upperButtonBar) && !inConsoleTopStrip(child)) {
					replace(child, replaced);
				}
			}
		}
		replace(this.smashSimpleInfoPanel, replaced);
		replace(this.smashCommandButtons, replaced);
		replace(this.inventoryBarFrame, replaced);
		for (final CommandCardIcon[] row : this.commandCard) {
			for (final CommandCardIcon icon : row) {
				if (icon != null) {
					icon.setModelsReplaced(replaced);
				}
			}
		}
		for (final CommandCardIcon[] row : this.inventoryIcons) {
			for (final CommandCardIcon icon : row) {
				if (icon != null) {
					icon.setModelsReplaced(replaced);
				}
			}
		}
	}

	/**
	 * The art of the top bar, which the console's frame holds together with its bottom: a child of the console whose
	 * art lies wholly in the strip along the top of the screen, whatever its name or how the data groups it (a frame of
	 * textures in one skin, loose textures in another).
	 */
	private boolean inConsoleTopStrip(final UIFrame frame) {
		if (frame instanceof AbstractUIFrame) {
			final List<UIFrame> children = ((AbstractUIFrame) frame).getChildFrames();
			if (!children.isEmpty()) {
				for (final UIFrame child : children) {
					if (!inConsoleTopStrip(child)) {
						return false;
					}
				}
				return true;
			}
		}
		if (!(frame instanceof AbstractRenderableFrame)) {
			return false;
		}
		final Rectangle bounds = ((AbstractRenderableFrame) frame).getRenderBounds();
		return (bounds != null) && (bounds.height > 0) && (bounds.y >= (this.uiViewport.getWorldHeight() * 0.88f));
	}

	private static void replace(final UIFrame frame, final boolean replaced) {
		if (frame instanceof AbstractRenderableFrame) {
			((AbstractRenderableFrame) frame).setReplaced(replaced);
		}
	}

	private final ArenaHudModel arenaHudHeld = new ArenaHudModel();

	/**
	 * What the frame says of the unit the Hero Arena console shows, null while the console shows none: nothing is
	 * selected, or the frame is older than the selection. While the console shows the unit selected before and the frame
	 * no longer tells of it, what the last one did.
	 */
	ArenaHudModel arenaHudModel() {
		final ArenaHudModel model = this.commands.frameState(false).arena;
		if ((this.selectedUnit == null) || !model.written) {
			return null;
		}
		final int shown = shownHandle();
		if (model.unit == shown) {
			return model;
		}
		return this.arenaHudHeld.written && (this.arenaHudHeld.unit == shown) ? this.arenaHudHeld : null;
	}

	/** The unit the Hero Arena console shows: the selected one. */
	private CUnit arenaHudUnit() {
		return this.selectedUnit == null ? null : this.selectedUnit.getSimulationUnit();
	}

	/** The portrait's place while the Hero Arena console shows it, null while the classic console does. */
	Rectangle arenaHudPortraitBounds(final Rectangle out) {
		if (!this.arenaHudOn) {
			return null;
		}
		// With nothing selected, as after the hero dies, the portrait has no model and its window would stay black.
		if (this.arenaHud.window().isModal() || ((arenaHudUnit() == null) && (this.deadHeroPortraitUnit == null))) {
			return out.set(0, 0, 0, 0);
		}
		return this.arenaHud.portraitBounds(out);
	}

	/** The hero the Hero Arena console buys for and attacks with. */
	CUnit arenaHudBuyer() {
		return arenaHero();
	}

	@Override
	public boolean touchArenaHud(final PointerEvent.Action action, final int pointer, final float screenX,
			final float screenY, final long timeMillis) {
		if ((action == PointerEvent.Action.DOWN)
				&& (!this.arenaHudOn || !arenaShown() || (this.layoutEditor != null && this.layoutEditor.isActive()))) {
			return false;
		}
		if (this.arenaHud == null) {
			return false;
		}
		// A finger that was on the console when a menu or a cinematic took its place lets go of it.
		return this.arenaHud.pointer(arenaShown() ? action : PointerEvent.Action.CANCEL, pointer, screenX, screenY, timeMillis);
	}

	/**
	 * The Attack button: the hero attacks the target the player chose (the locked one, else an enemy or a gate
	 * selected), else the closest enemy in the search circle, and with no unit there a destructable the attack can hit
	 * (a gate), by an ordinary attack order, which the lock then keeps to as it keeps to one the player gave.
	 */
	void arenaHudAttack() {
		final CUnit hero = arenaHero();
		if ((hero == null) || hero.isDead() || (this.unitOrderListener == null)) {
			return;
		}
		final CAbilityAttack attack = hero.getFirstAbilityOfType(CAbilityAttack.class);
		if (attack == null) {
			return;
		}
		int chosen = this.arenaLock.target();
		CUnit chosenUnit = arenaLockUnit(chosen, this.arenaLock.targetSerial());
		if ((chosen == 0) && (this.selectedUnits.size() == 1)) {
			final CUnit selected = this.selectedUnits.get(0).getSimulationUnit();
			if ((selected != null) && (selected != hero) && !selected.isUnitAlly(this.localPlayer)) {
				chosen = selected.getHandleId();
				chosenUnit = selected;
			}
		}
		boolean chosenAttackable = (chosenUnit != null) && (arenaLockLost(chosenUnit) == null);
		final RenderDestructable selectedDestructable = this.input.selectedDestructable();
		if ((chosen == 0) && (selectedDestructable != null)
				&& arenaCanAttackDestructable(hero, attack, selectedDestructable.getSimulationDestructable())) {
			chosen = selectedDestructable.getSimulationDestructable().getHandleId();
			chosenAttackable = true;
		}
		final boolean heroesOnly = this.arenaExtras.heroesOnly(arenaSettings());
		if (heroesOnly && ((chosenUnit == null) || !chosenUnit.isHero())) {
			chosen = 0;
		}
		final float radius = ArenaAttackPick.radius(arenaAttackRange(hero), arenaSettings().attackReachScale());
		this.arenaCandidates.clear();
		for (final CUnit unit : this.war3MapViewer.simulation.getUnits()) {
			if ((unit == hero) || unit.isDead() || (Math.abs(unit.getX() - hero.getX()) > radius)
					|| (Math.abs(unit.getY() - hero.getY()) > radius) || (arenaLockLost(unit) != null)) {
				continue;
			}
			this.arenaCandidates.add(unit);
		}
		final CSimulation game = this.war3MapViewer.simulation;
		game.getWorldCollision().enumDestructablesInRange(hero.getX(), hero.getY(), radius, (destructable) -> {
			if (arenaCanAttackDestructable(hero, attack, destructable)) {
				this.arenaCandidates.add(destructable);
			}
			return false;
		});
		final int target = ArenaAttackPick.pick(chosen, chosenAttackable, hero.getX(), hero.getY(), radius,
				this.arenaCandidates, heroesOnly);
		TouchInputRouter.debug("arena attack button: target " + target);
		if (target == 0) {
			if (heroesOnly) {
				showInterfaceError(this.localPlayer.getId(),
						this.rootFrame.smashString("SMASH_ARENA_HEROES_NONE", "No enemy hero in reach"));
			}
			return;
		}
		issueArenaAttack(hero, target, 0, 0, false);
	}

	/**
	 * The Last Hit button: the hero attacks the closest enemy unit (no hero, no building) that one hit of its weakest
	 * damage kills, armor and armor class counted, by an ordinary attack order. With none in the circle, the interface
	 * error sound and a short message say so.
	 */
	void arenaHudLastHit() {
		final CUnit hero = arenaHero();
		if ((hero == null) || hero.isDead() || (this.unitOrderListener == null)
				|| (hero.getFirstAbilityOfType(CAbilityAttack.class) == null)) {
			return;
		}
		final int target = arenaLastHitTarget(hero);
		TouchInputRouter.debug("arena last hit button: target " + target);
		if (target == 0) {
			showInterfaceError(this.localPlayer.getId(),
					this.rootFrame.smashString("SMASH_ARENA_LASTHIT_NONE", "No enemy unit low enough"));
			return;
		}
		issueArenaAttack(hero, target, 0, 0, false);
	}

	private int arenaLastHitTarget(final CUnit hero) {
		final List<CUnitAttack> attacks = hero.getCurrentAttacks();
		if ((attacks == null) || attacks.isEmpty()) {
			return 0;
		}
		final CUnitAttack weapon = attacks.get(0);
		final CSimulation game = this.war3MapViewer.simulation;
		final CGameplayConstants constants = game.getGameplayConstants();
		// The weakest roll: each die shows one, plus what buffs and items add to or take from a hit.
		final float weakest = weapon.getMinDamageDisplay() + weapon.getTotalTemporaryDamageBonus();
		final float radius = ArenaAttackPick.radius(arenaAttackRange(hero), arenaSettings().attackReachScale());
		this.arenaCandidates.clear();
		for (final CUnit unit : game.getUnits()) {
			if ((unit == hero) || unit.isDead() || unit.isHero() || unit.isBuilding()
					|| (Math.abs(unit.getX() - hero.getX()) > radius) || (Math.abs(unit.getY() - hero.getY()) > radius)
					|| (arenaLockLost(unit) != null)) {
				continue;
			}
			final float share = ArenaAttackPick.armorShare(unit.getDefense(), constants.getDefenseArmor())
					* constants.getDamageRatioAgainst(weapon.getAttackType(), unit.getDefenseType());
			if (ArenaAttackPick.killable(unit.getLife(), weakest, share)) {
				this.arenaCandidates.add(unit);
			}
		}
		return ArenaAttackPick.pickLastHit(hero.getX(), hero.getY(), radius, this.arenaCandidates);
	}

	/**
	 * Whether the hero's attack order can be given on the destructable: it stands, can be damaged and the hero's
	 * attack is allowed to target it (a gate or rocks for most heroes, a tree only for attacks that hit trees).
	 */
	static boolean arenaCanAttackDestructable(final CSimulation game, final int player, final CUnit hero,
			final CAbilityAttack attack, final CDestructable destructable) {
		if (destructable.isDead() || destructable.isInvulnerable() || destructable.isRemovalQueued()
				|| destructable.isRemovedFromGame()) {
			return false;
		}
		CWidgetAbilityTargetCheckReceiver.INSTANCE.reset();
		attack.checkCanTarget(game, hero, player, OrderIds.attack, false, destructable,
				CWidgetAbilityTargetCheckReceiver.INSTANCE);
		return CWidgetAbilityTargetCheckReceiver.INSTANCE.getTarget() != null;
	}

	private boolean arenaCanAttackDestructable(final CUnit hero, final CAbilityAttack attack,
			final CDestructable destructable) {
		return arenaCanAttackDestructable(this.war3MapViewer.simulation, this.localPlayer.getId(), hero, attack,
				destructable);
	}

	/** Whether an ally of the player is one its hero may deny: alive, in the world, weak and of a kind that can be. */
	static boolean arenaDeniable(final CUnit unit) {
		return !unit.isDead() && !unit.isHidden()
				&& ArenaAttackPick.deniable(unit.isHero(), unit.isIllusion(), unit.isInvulnerable(), unit.isBuilding(),
						arenaTower(unit), unit.getLife(), unit.getMaximumLife());
	}

	/**
	 * Whether minions sent onto the destructable attack it. Each does only when its own attack can hit it, else it
	 * walks there; a tree, which few attacks hit and which stands everywhere, counts as ground.
	 */
	static boolean arenaMinionsAttack(final CDestructable destructable) {
		return !destructable.isDead() && !destructable.isInvulnerable()
				&& !destructable.getDestType().getTargetedAs().contains(CTargetType.TREE);
	}

	/**
	 * The Deny button: the hero attacks the closest unit of the player's side that is under half its life and that its
	 * attack can target, as sliding the Attack button's finger onto it does; a tower too. With none near, the
	 * interface error sound and a short message say so.
	 */
	void arenaHudDeny() {
		final CUnit hero = arenaHero();
		if ((hero == null) || hero.isDead() || (this.unitOrderListener == null)
				|| (hero.getFirstAbilityOfType(CAbilityAttack.class) == null)) {
			return;
		}
		if (!denyArenaAlly(hero, ArenaAttackPick.radius(arenaAttackRange(hero), arenaSettings().attackReachScale()))) {
			showInterfaceError(this.localPlayer.getId(),
					this.rootFrame.smashString("SMASH_ARENA_DENY_NONE", "No ally to deny"));
		}
	}

	private boolean denyArenaAlly(final CUnit hero, final float radius) {
		final CSimulation game = this.war3MapViewer.simulation;
		final CAbilityAttack attack = hero.getFirstAbilityOfType(CAbilityAttack.class);
		this.arenaCandidates.clear();
		for (final CUnit unit : game.getUnits()) {
			if ((unit == hero) || unit.isDead() || unit.isHidden() || !unit.isUnitAlly(this.localPlayer)
					|| (Math.abs(unit.getX() - hero.getX()) > radius) || (Math.abs(unit.getY() - hero.getY()) > radius)
					|| !unit.isVisible(game, this.localPlayer.getId())
					|| !ArenaAttackPick.deniable(unit.isHero(), unit.isIllusion(), unit.isInvulnerable(),
							unit.isBuilding(), arenaTower(unit), unit.getLife(), unit.getMaximumLife())) {
				continue;
			}
			CWidgetAbilityTargetCheckReceiver.INSTANCE.reset();
			attack.checkCanTarget(game, hero, this.localPlayer.getId(), OrderIds.attack, false, unit,
					CWidgetAbilityTargetCheckReceiver.INSTANCE);
			if (CWidgetAbilityTargetCheckReceiver.INSTANCE.getTarget() != null) {
				this.arenaCandidates.add(unit);
			}
		}
		final int ally = ArenaAttackPick.pickDeny(hero.getX(), hero.getY(), radius, this.arenaCandidates);
		TouchInputRouter.debug("arena deny button: deny " + ally);
		if (ally == 0) {
			return false;
		}
		issueArenaAttack(hero, ally, 0, 0, false);
		return true;
	}

	/** A tower: a building that attacks and is neither a base nor a town hall. */
	private static boolean arenaTower(final CUnit unit) {
		if (!unit.isBuilding() || unit.isUnitType(CUnitTypeJass.ANCIENT) || unit.isUnitType(CUnitTypeJass.TOWNHALL)) {
			return false;
		}
		final List<CUnitAttack> attacks = unit.getCurrentAttacks();
		return (attacks != null) && !attacks.isEmpty();
	}

	/**
	 * Attack orders of the Hero Arena console: the hero's, and, with several units selected, those of the other
	 * selected units of the player that can attack, as an ordinary attack order gives them all.
	 */
	private void issueArenaAttack(final CUnit hero, final int targetHandle, final float x, final float y,
			final boolean ground) {
		final int count = this.selectedUnits.size();
		for (int i = -1; i < (count > 1 ? count : 0); i++) {
			final CUnit unit = i < 0 ? hero : this.selectedUnits.get(i).getSimulationUnit();
			if ((unit == null) || ((i >= 0) && ((unit == hero) || unit.isDead() || unit.isHidden()
					|| (unit.getPlayerIndex() != this.localPlayer.getId())))) {
				continue;
			}
			final CAbilityAttack attack = unit.getFirstAbilityOfType(CAbilityAttack.class);
			if (attack == null) {
				continue;
			}
			if (ground) {
				this.unitOrderListener.issuePointOrder(unit.getHandleId(), attack.getHandleId(), OrderIds.attack, x, y,
						false);
			}
			else {
				this.unitOrderListener.issueTargetOrder(unit.getHandleId(), attack.getHandleId(), OrderIds.attack,
						targetHandle, false);
			}
		}
	}

	/** The second tap of a double tap on the Hero Arena Attack button: the hero stops, its swing cancelled. */
	void arenaHudStop() {
		final CUnit hero = arenaHero();
		if ((hero == null) || hero.isDead() || (this.unitOrderListener == null)) {
			return;
		}
		TouchInputRouter.debug("arena attack button: stop");
		this.unitOrderListener.issueImmediateOrder(hero.getHandleId(), 0, OrderIds.stop, false);
	}

	/**
	 * What the Hero Arena Attack button aimed at the window point (pixels, y down) would do, null when the hero cannot
	 * attack; the unit or destructable (a gate) it would attack goes to {@link #arenaAimTarget}.
	 */
	ArenaAttackButton.Aim arenaHudAimAt(final int screenX, final int screenY) {
		this.arenaAimTarget = null;
		final CUnit hero = arenaHero();
		if ((hero == null) || hero.isDead() || (hero.getFirstAbilityOfType(CAbilityAttack.class) == null)) {
			return null;
		}
		final float worldScreenY = this.war3MapViewer.canvas.getHeight() - screenY;
		final RenderWidget picked = this.war3MapViewer.rayPickUnit(screenX, worldScreenY);
		final CWidget widget = picked == null ? null : picked.getSimulationWidget();
		if (widget instanceof CDestructable) {
			// The pick gives the nearest unit or gate under the finger and a tree only when it hits no unit, so a
			// destructable here is the one the player aimed at.
			if (arenaCanAttackDestructable(hero, hero.getFirstAbilityOfType(CAbilityAttack.class),
					(CDestructable) widget)) {
				this.arenaAimTarget = widget;
				return ArenaAttackButton.Aim.ENEMY;
			}
			return ArenaAttackButton.Aim.GROUND;
		}
		final CUnit unit = widget instanceof CUnit ? (CUnit) widget : null;
		final boolean under = (unit != null) && !unit.isDead() && !unit.isHidden();
		final ArenaAttackButton.Aim aim = ArenaAttackButton.aimed(under, unit == hero,
				under && !unit.isUnitAlly(this.localPlayer), under && arenaDeniable(unit));
		if (aim != ArenaAttackButton.Aim.GROUND) {
			this.arenaAimTarget = unit;
		}
		return aim;
	}

	/**
	 * What the button shows while the finger aims, from the frame on screen. Whether an ally may be denied or a gate be
	 * hit comes with the next frame, which is asked for it here; until then {@link #isArenaAimAwaited} and the mark
	 * stays as it was.
	 */
	ArenaAttackButton.Aim arenaHudAimShown(final int screenX, final int screenY,
			final ArenaAttackButton.Aim shownBefore) {
		this.arenaAimAsked = false;
		final RenderWidget picked = this.war3MapViewer.rayPickUnit(screenX,
				this.war3MapViewer.canvas.getHeight() - screenY);
		final ArenaHudModel model = arenaFrame();
		if ((model.schemeHero == 0) || model.schemeHeroDead || !model.schemeHeroAttacks) {
			return null;
		}
		if ((picked instanceof RenderUnit) || (picked == null)) {
			if ((picked == null) || !this.unitView.unit((RenderUnit) picked) || this.unitView.isDead()
					|| this.unitView.isHidden()) {
				return ArenaAttackButton.Aim.GROUND;
			}
			if (!this.unitView.isAllyOfLocal()) {
				return ArenaAttackButton.Aim.ENEMY;
			}
			if (this.unitView.lifeRatio() >= ArenaAttackPick.DENY_LIFE_SHARE) {
				return ArenaAttackButton.Aim.GROUND;
			}
			final CUnit unit = ((RenderUnit) picked).getSimulationUnit();
			return aimFromFrame(model, unit.getHandleId(), unit.getCreationSerial(), model.aimDeniable,
					ArenaAttackButton.Aim.DENY, shownBefore);
		}
		if (picked instanceof RenderDestructable) {
			final CDestructable destructable = ((RenderDestructable) picked).getSimulationDestructable();
			return aimFromFrame(model, destructable.getHandleId(), destructable.getCreationSerial(),
					model.aimHeroAttacks, ArenaAttackButton.Aim.ENEMY, shownBefore);
		}
		return ArenaAttackButton.Aim.GROUND;
	}

	/** What the frame says of the widget aimed at, which it is asked for when it does not say yet. */
	private ArenaAttackButton.Aim aimFromFrame(final ArenaHudModel model, final int handle, final int serial,
			final boolean hit, final ArenaAttackButton.Aim onHit, final ArenaAttackButton.Aim shownBefore) {
		this.arenaAimAsked = true;
		this.arenaWriter.setAim(handle, serial);
		if ((model.aimTarget != handle) || (model.aimSerial != serial)) {
			this.arenaAimAwaited = true;
			return shownBefore == null ? ArenaAttackButton.Aim.GROUND : shownBefore;
		}
		this.arenaAimAwaited = false;
		return hit ? onHit : ArenaAttackButton.Aim.GROUND;
	}

	/** Whether the mark of the last aim waits for the frame that tells what it is on. */
	boolean isArenaAimAwaited() {
		return this.arenaAimAsked && this.arenaAimAwaited;
	}

	/** No finger aims any more: the frames need not tell of its target. */
	void arenaAimEnded() {
		this.arenaAimAsked = false;
		this.arenaWriter.setAim(0, 0);
	}

	private boolean arenaAimAsked;
	private boolean arenaAimAwaited;
	private CWidget arenaAimTarget;

	/**
	 * The Hero Arena Attack button let go over the world after aiming: the enemy there is attacked, an ally under half
	 * its life denied, and on the ground the hero attack-moves to the point.
	 */
	void arenaHudAim(final int screenX, final int screenY) {
		final ArenaAttackButton.Aim aim = arenaHudAimAt(screenX, screenY);
		final CUnit hero = arenaHero();
		if ((aim == null) || (hero == null) || (this.unitOrderListener == null)) {
			return;
		}
		TouchInputRouter.debug("arena attack aim: " + aim);
		if (aim == ArenaAttackButton.Aim.GROUND) {
			final float worldScreenY = this.war3MapViewer.canvas.getHeight() - screenY;
			if (this.war3MapViewer.getClickLocation(clickLocationTemp, screenX, (int) worldScreenY, true, true)) {
				issueArenaAttack(hero, 0, clickLocationTemp.x, clickLocationTemp.y, true);
			}
		}
		else {
			issueArenaAttack(hero, this.arenaAimTarget.getHandleId(), 0, 0, false);
		}
		this.arenaAimTarget = null;
	}

	/** An item carried off the Hero Arena inventory and let go over the world: dropped there, as a click would. */
	void arenaHudDropCarried(final int screenX, final int screenY) {
		if (this.draggingItem == null) {
			return;
		}
		final float worldScreenY = this.war3MapViewer.canvas.getHeight() - screenY;
		touchDown(screenX, screenY, worldScreenY, Input.Buttons.LEFT);
		touchUp(screenX, screenY, worldScreenY, Input.Buttons.LEFT);
	}

	/** The portrait of the Hero Arena console: brings the camera to the hero, as a tap on the ring does. */
	void arenaHudPortraitTapped() {
		touchCenterOnHero();
	}

	/** The units the Attack button chooses from, kept between presses. */
	/** The range of the hero's first attack, 0 for a hero that cannot attack. */
	static float arenaAttackRange(final CUnit hero) {
		final List<CUnitAttack> attacks = hero.getCurrentAttacks();
		return (attacks == null) || attacks.isEmpty() ? 0 : attacks.get(0).getRange();
	}

	private static final class ArenaCandidates implements ArenaAttackPick.Candidates {
		private final List<CWidget> widgets = new ArrayList<>();

		void clear() {
			this.widgets.clear();
		}

		void add(final CWidget widget) {
			this.widgets.add(widget);
		}

		@Override
		public int count() {
			return this.widgets.size();
		}

		@Override
		public int handleId(final int index) {
			return this.widgets.get(index).getHandleId();
		}

		@Override
		public float x(final int index) {
			return this.widgets.get(index).getX();
		}

		@Override
		public float y(final int index) {
			return this.widgets.get(index).getY();
		}

		@Override
		public boolean hero(final int index) {
			final CWidget widget = this.widgets.get(index);
			return (widget instanceof CUnit) && ((CUnit) widget).isHero();
		}

		@Override
		public boolean structure(final int index) {
			final CWidget widget = this.widgets.get(index);
			return (widget instanceof CUnit) && ((CUnit) widget).isBuilding();
		}

		@Override
		public boolean destructable(final int index) {
			return this.widgets.get(index) instanceof CDestructable;
		}
	}

	/** One of the player's heroes selected alone becomes the one the scheme acts for, a copy of the hero as well. */
	private void updateArenaChosenHero() {
		if ((this.selectedUnits.size() != 1) || !arenaSchemeOn()) {
			this.arenaCheckedSelection = null;
			return;
		}
		final RenderUnit selected = this.selectedUnits.get(0);
		if (selected == this.arenaCheckedSelection) {
			return;
		}
		final CUnit unit = selected.getSimulationUnit();
		if (this.war3MapViewer.tryWhileSimulationHeld(() -> chooseArenaHero(unit))) {
			this.arenaCheckedSelection = selected;
		}
	}

	/**
	 * A hero's death clears the selection and so hides the console; when the player's hero lives again and nothing is
	 * selected it is selected as its button on the hero bar would.
	 */
	private void reselectRevivedArenaHero() {
		if (!arenaSchemeOn() || !arenaSettings().on(ArenaSetting.RESELECT_HERO)) {
			this.arenaHeroWasDead = false;
			return;
		}
		final ArenaHudModel model = arenaFrame();
		this.arenaHeroWasDead |= model.chosenHeroDead;
		if (!this.arenaHeroWasDead || (model.schemeHero == 0) || model.schemeHeroDead) {
			return;
		}
		if (!this.selectedUnits.isEmpty()) {
			// The player selected something else meanwhile: that stays.
			this.arenaHeroWasDead = false;
			return;
		}
		if (!arenaShown() || !this.war3MapViewer.scriptUiState.isSelectionEnabled()) {
			return;
		}
		final RenderUnit renderUnit = this.arenaHeroPeer = peerOf(model.schemeHero, this.arenaHeroPeer);
		if (renderUnit == null) {
			return;
		}
		this.arenaHeroWasDead = false;
		selectArenaHero(renderUnit);
	}

	private void selectArenaHero(final RenderUnit renderUnit) {
		final List<RenderWidget> selection = Collections.singletonList(renderUnit);
		notByPlayer(() -> this.input.selectWidgets(selection));
		this.war3MapViewer.doSelectUnit(selection);
	}

	/**
	 * The console shows the selected unit alone. When that is gone and nothing took its place, the hero the stick walks
	 * is selected as its button on the hero bar would, once for each loss (see {@link ArenaLostSelection}). A unit
	 * given away stays selected, so it counts as gone when it was the only one.
	 */
	void selectLostArenaHero(final float deltaTime) {
		final boolean byScript = this.input.takeClearedByScript();
		if (!arenaSchemeOn()) {
			this.arenaLostSelection.reset();
			this.arenaOwnSelected = null;
			return;
		}
		if (this.input.isAnythingSelected() && !isArenaSelectionGivenAway()) {
			this.arenaLostSelection.selected(this.selectedUnit, deltaTime);
			return;
		}
		final ArenaHudModel model = arenaFrame();
		RenderUnit hero = null;
		if (model.schemeHero != 0) {
			hero = this.arenaHeroPeer = peerOf(model.schemeHero, this.arenaHeroPeer);
			if ((hero != null) && model.schemeHeroDead && !arenaSettings().on(ArenaSetting.RESELECT_HERO)) {
				this.arenaLostSelection.leave(hero);
			}
			if ((hero != null) && (!this.unitView.unit(hero) || this.unitView.isDead() || this.unitView.isHidden())) {
				hero = null;
			}
		}
		final boolean allowed = this.arenaHudOn && arenaShown() && this.userUIEnabled
				&& this.cinematics.isInterfaceShown() && this.war3MapViewer.scriptUiState.isSelectionEnabled();
		if (this.arenaLostSelection.lost(byScript, allowed, hero, deltaTime)) {
			selectArenaHero(hero);
		}
	}

	private final ArenaLostSelection<RenderUnit> arenaLostSelection = new ArenaLostSelection<>();
	/** The unit selected alone while the player had its control. */
	private RenderUnit arenaOwnSelected;

	private boolean isArenaSelectionGivenAway() {
		if (this.selectedUnit != this.arenaOwnSelected) {
			this.arenaOwnSelected = null;
		}
		if ((this.selectedUnit == null) || (this.selectedUnits.size() != 1) || !this.unitView.unit(this.selectedUnit)) {
			return false;
		}
		if (this.unitView.isControlledByLocal()) {
			this.arenaOwnSelected = this.selectedUnit;
			return false;
		}
		return this.arenaOwnSelected != null;
	}

	/** What the frame says of the scheme's hero, its locked target and the units the stick walks. */
	private ArenaHudModel arenaFrame() {
		return this.commands.frames().current().arena;
	}

	private RenderUnit arenaHeroPeer;

	/** The render peer of the handle, looked up only when the one known before is not it any more. */
	private RenderUnit peerOf(final int handle, final RenderUnit known) {
		if ((known != null) && (known.getSimulationUnit().getHandleId() == handle)
				&& (this.war3MapViewer.getRenderPeer(known.getSimulationUnit()) == known)) {
			return known;
		}
		return renderUnitOfHandle(handle);
	}

	private void chooseArenaHero(final CUnit unit) {
		if ((unit == null) || (unit == this.arenaChosenHero) || unit.isDead() || !this.arenaHeroCheck.counts(unit)
				|| (unit.getPlayerIndex() != this.localPlayer.getId()) || !this.localPlayer.getHeroes().contains(unit)) {
			return;
		}
		final CUnit before = arenaHero();
		this.arenaChosenHero = unit;
		if (before != unit) {
			// The target the other hero kept to is not this one's.
			dropArenaLock("another hero");
		}
	}

	/** A square of the Hero Arena console's row of a selection of several: that unit alone is selected. */
	void arenaHudSelectOnly(final CUnit unit) {
		final RenderUnit renderUnit = unit == null ? null : this.war3MapViewer.getRenderPeer(unit);
		if ((renderUnit == null) || !this.war3MapViewer.scriptUiState.isSelectionEnabled()) {
			return;
		}
		final List<RenderWidget> selection = Collections.singletonList(renderUnit);
		this.input.selectWidgets(selection);
		this.war3MapViewer.doSelectUnit(selection);
	}

	/** The handle of the player's own hero the bar of the teams shows, whose button is there; 0 without the bar. */
	int arenaBarOwnHero() {
		for (int i = 0; i < this.arenaRoster.allyCount(); i++) {
			final HeroArenaRoster.Slot place = this.arenaRoster.ally(i);
			if (place.mine) {
				return place.heroId;
			}
		}
		return 0;
	}

	/** The own hero's render peer the portrait shows while it is dead and nothing is selected, else null. */
	private RenderUnit deadHeroPortraitUnit;

	/**
	 * While the player's hero is dead and nothing is selected, the portrait keeps showing the hero's own model, as a
	 * picture only: the selection, the sounds and the simulation are not touched. A selection takes the portrait as
	 * always; an empty one gives it back to the hero. Reads the roster copy and the render side's own peers.
	 */
	private void showDeadHeroPortrait() {
		RenderUnit want = null;
		if (this.arenaHudOn && (this.selectedUnit == null)) {
			final HeroArenaRoster.Slot mine = ownArenaSlot();
			if ((mine != null) && mine.known && mine.dead && (mine.heroId != 0)) {
				want = (this.deadHeroPortraitUnit != null) && (this.deadHeroPortraitUnit.getSimulationUnit()
						.getHandleId() == mine.heroId) ? this.deadHeroPortraitUnit : renderUnitOfHandle(mine.heroId);
			}
		}
		if (want != null) {
			this.deadHeroPortraitUnit = want;
			this.portrait.setSelectedUnit(want);
		}
		else if (this.deadHeroPortraitUnit != null) {
			this.deadHeroPortraitUnit = null;
			if (this.selectedUnit == null) {
				this.portrait.setSelectedUnit(null);
			}
		}
	}

	private RenderUnit renderUnitOfHandle(final int handleId) {
		return this.war3MapViewer.getRenderPeerOfHandle(handleId);
	}

	private HeroArenaRoster.Slot ownArenaSlot() {
		for (int i = 0; i < this.arenaRoster.allyCount(); i++) {
			final HeroArenaRoster.Slot place = this.arenaRoster.ally(i);
			if (place.mine) {
				return place;
			}
		}
		return null;
	}

	private boolean arenaFocusKnown;
	private float arenaFocusX;
	private float arenaFocusY;
	private int arenaFocusHandle;
	private RenderUnit arenaFocusPeer;

	/** Whether the frame tells of the units selected now; the last reading is kept while it does not. */
	private boolean arenaFrameSampled;

	/** Before the camera moves: the unit the camera follows and the locked target, from the frame. */
	private void sampleArenaFrame() {
		this.arenaFrameSampled = false;
		if (this.arenaLock.target() == 0) {
			this.arenaLockedUnit = null;
			if (!this.arenaFollow) {
				return;
			}
		}
		if (!arenaSchemeOn()) {
			this.arenaFollow = false;
			dropArenaLock("hero gone");
			return;
		}
		updateArenaLock();
		final UiFrameState state = this.commands.frames().current();
		if (!isSelectionOf(state)) {
			return;
		}
		this.arenaFrameSampled = true;
		final int focus = state.arena.stickFocus();
		this.arenaFocusKnown = focus >= 0;
		if (focus >= 0) {
			this.arenaFocusX = state.arena.stickX[focus];
			this.arenaFocusY = state.arena.stickY[focus];
			this.arenaFocusHandle = state.arena.stickUnit[focus];
			this.arenaFocusPeer = peerOf(this.arenaFocusHandle, this.arenaFocusPeer);
		}
	}

	/** The selection leads the frame, which knows of a change only a step or two later. */
	boolean isSelectionOf(final UiFrameState state) {
		final int count = Math.min(this.selectedUnits.size(), UiFrameState.MAX_SELECTED);
		if (state.selectedCount != count) {
			return false;
		}
		for (int i = 0; i < count; i++) {
			if (state.selected[i] != this.selectedUnits.get(i).getSimulationUnit().getHandleId()) {
				return false;
			}
		}
		return true;
	}

	/** Whether the pick-up buttons over items on the ground are shown: under a touch scheme, game in the player's hands. */
	private boolean itemPickupShown() {
		return itemPickupPossible() && (this.activeCommand == null) && (this.draggingItem == null)
				&& !(this.arenaHudOn && this.arenaHud.window().isModal());
	}

	/** Whether the buttons are shown but for a command, a dragged item or a window that hides them for a moment. */
	boolean itemPickupPossible() {
		return TouchInputRouter.isActive() && arenaShown() && arenaSettings().on(ArenaSetting.ITEM_PICKUP)
				&& !this.war3MapViewer.isReplayPlayback();
	}

	private void renderPathDebug(final SpriteBatch batch) {
		if (this.pathDebug == null) {
			this.pathDebug = new PathDebugOverlay(this);
		}
		this.pathDebug.render(batch);
	}

	private void renderItemPickup(final SpriteBatch batch) {
		final boolean shown = itemPickupShown();
		if (!shown && (this.itemPickupHud == null)) {
			return;
		}
		if (this.itemPickupHud == null) {
			this.itemPickupHud = new ItemPickupHud(this);
		}
		this.itemPickupHud.update(TimeUtils.millis(), shown);
		if (shown) {
			this.itemPickupHud.render(batch);
		}
	}

	@Override
	public boolean touchItemPickup(final PointerEvent.Action action, final int pointer, final float screenX,
			final float screenY) {
		if ((this.itemPickupHud == null) || ((action == PointerEvent.Action.DOWN) && !itemPickupShown())) {
			return false;
		}
		return this.itemPickupHud.pointer(arenaShown() ? action : PointerEvent.Action.CANCEL, pointer, screenX, screenY);
	}

	private void renderArena(final SpriteBatch batch) {
		if (!arenaShown()) {
			return;
		}
		if (this.arenaHudOn) {
			final long now = TimeUtils.millis();
			// The console draws from what the frame says of the unit, its skills, items and the minions.
			this.arenaHud.update(now);
			this.arenaHud.setOwnHero(ownArenaSlot());
			this.arenaHud.render(batch, arenaHudModel(), now);
		}
		if (arenaBarOn()) {
			arenaBar().render(batch, this.arenaRoster, this::arenaIcon, TimeUtils.millis(), this.arenaHeldSlot);
		}
		if ((this.arenaHudOn && this.arenaHud.window().isModal()) || !touchScrollBounds(this.ringBounds)) {
			return;
		}
		ringView().layout(chosenSize());
		Texture heroIcon = null;
		boolean away = false;
		final ArenaHudModel model = arenaFrame();
		if (model.schemeHero != 0) {
			final UnitIconUI ui = this.war3MapViewer.getAbilityDataUI()
					.getUnitUI(model.schemeHeroType);
			heroIcon = ui == null ? null : ui.getIcon();
			clickLocationTemp.set(model.schemeHeroX, model.schemeHeroY, 0);
			final Camera camera = this.war3MapViewer.worldScene.camera;
			camera.worldToScreen(screenCoordsVector, clickLocationTemp);
			this.heroScreenX = screenCoordsVector.x;
			this.heroScreenY = screenCoordsVector.y;
			// Behind the camera the projection mirrors through the middle, so the point says nothing about the way.
			final float[] m = camera.viewProjectionMatrix.val;
			final boolean behind = ((m[3] * clickLocationTemp.x) + (m[7] * clickLocationTemp.y)
					+ (m[11] * clickLocationTemp.z) + m[15]) <= 0;
			ThumbRingView.screenDirection(model.schemeHeroX - this.cameraManager.target.x,
					model.schemeHeroY - this.cameraManager.target.y, camera.directionX.x, camera.directionX.y,
					camera.directionY.x, camera.directionY.y, -camera.directionZ.x, -camera.directionZ.y,
					this.heroDirection);
			final float width = this.uiViewport.getScreenWidth();
			final float height = this.uiViewport.getScreenHeight();
			final float dx = this.heroScreenX - (this.uiViewport.getScreenX() + (width / 2));
			final float dy = this.heroScreenY - (this.uiViewport.getTopGutterHeight() + (height / 2));
			away = behind || (Math.abs(dx) > (width / 2)) || (Math.abs(dy) > (height / 2))
					|| (((dx * dx) + (dy * dy)) > ((height * 0.5f) * (height * 0.5f)));
		}
		this.heroAway = away;
		final boolean held = TouchInputRouter.ringFinger(this.ringFingerPoint);
		this.ringView.render(batch, held, this.ringFingerPoint[0], this.ringFingerPoint[1], heroIcon, away,
				this.heroDirection[0], this.heroDirection[1], TimeUtils.millis());
	}

	/**
	 * The stick moves what the player has selected that it can order to move, and the hero when nothing of the
	 * selection is that, by ordinary move orders to a point ahead of each unit, given again only as the lean turns or as
	 * the last one ages, and a stop order when the stick lets go; the selection is left alone (the hero is selected
	 * only when the stick takes it over) and the camera follows the first unit, gliding back to it when the stick is
	 * used after the camera was swiped away.
	 */
	@Override
	public void touchStick(final float right, final float up, final boolean held) {
		if (this.stick == null) {
			this.stick = new HeroStick(new HeroStick.Orders() {
				@Override
				public void move(final float x, final float y) {
					final List<StickUnit> units = MeleeUI.this.stickUnits;
					if (units.isEmpty() || (MeleeUI.this.unitOrderListener == null)) {
						return;
					}
					final float dx = x - MeleeUI.this.stickAnchorX;
					final float dy = y - MeleeUI.this.stickAnchorY;
					final int count = units.size();
					final int[] unitHandleIds = new int[count];
					final int[] abilityHandleIds = new int[count];
					final float[] xs = new float[count];
					final float[] ys = new float[count];
					int given = 0;
					boolean hasHero = false;
					for (final StickUnit unit : units) {
						if (unit.move == 0) {
							continue;
						}
						unitHandleIds[given] = unit.handle;
						abilityHandleIds[given] = unit.move;
						xs[given] = unit.x + dx;
						ys[given] = unit.y + dy;
						hasHero |= unit.hero;
						given++;
					}
					if (given == 0) {
						return;
					}
					final int[] gates = stickWayGates(unitHandleIds, given, dx, dy);
					MeleeUI.this.arenaOwnOrder = true;
					try {
						int ahead = 0;
						for (int i = 0; i < given; i++) {
							if (gates[i] != 0) {
								MeleeUI.this.unitOrderListener.issueTargetOrder(unitHandleIds[i], abilityHandleIds[i],
										OrderIds.move, gates[i], false);
							}
							else {
								unitHandleIds[ahead] = unitHandleIds[i];
								abilityHandleIds[ahead] = abilityHandleIds[i];
								xs[ahead] = xs[i];
								ys[ahead] = ys[i];
								ahead++;
							}
						}
						given = ahead;
						if (given == 1) {
							MeleeUI.this.unitOrderListener.issuePointOrder(unitHandleIds[0], abilityHandleIds[0],
									OrderIds.move, xs[0], ys[0], false);
						}
						else if (given > 1) {
							MeleeUI.this.unitOrderListener.issueGroupPointOrder(Arrays.copyOf(unitHandleIds, given),
									Arrays.copyOf(abilityHandleIds, given), OrderIds.move, Arrays.copyOf(xs, given),
									Arrays.copyOf(ys, given), false);
						}
					}
					finally {
						MeleeUI.this.arenaOwnOrder = false;
					}
					if (hasHero) {
						MeleeUI.this.arenaLock.steered();
					}
				}

				@Override
				public void stop() {
					if (MeleeUI.this.unitOrderListener == null) {
						return;
					}
					for (final StickUnit unit : MeleeUI.this.stickUnits) {
						stopUnit(unit);
					}
				}

				private void stopUnit(final StickUnit unit) {
					if (unit.hero && resumeArenaAttackOf(unit.handle, false)) {
						return;
					}
					MeleeUI.this.arenaOwnOrder = true;
					try {
						MeleeUI.this.unitOrderListener.issueImmediateOrder(unit.handle, 0, OrderIds.stop, false);
					}
					finally {
						MeleeUI.this.arenaOwnOrder = false;
					}
				}

				@Override
				public boolean busy() {
					if (TimeUtils.millis() < MeleeUI.this.stickSpellUntil) {
						return true;
					}
					for (final StickUnit unit : MeleeUI.this.stickUnits) {
						if (unit.busy) {
							return true;
						}
					}
					return false;
				}

				@Override
				public void letGoWhileBusy() {
					if (MeleeUI.this.unitOrderListener == null) {
						return;
					}
					for (final StickUnit unit : MeleeUI.this.stickUnits) {
						if (!unit.busy) {
							stopUnit(unit);
						}
						else if (unit.hero) {
							// Queued, so the spell the hero is casting is not cut and the attack follows it.
							resumeArenaAttackOf(unit.handle, true);
						}
					}
				}
			});
		}
		final List<StickUnit> driven = (held && arenaSchemeOn() && arenaShown()) ? stickUnitsOfFrame()
				: Collections.<StickUnit>emptyList();
		if (driven.isEmpty()) {
			this.stickDriving = false;
			this.stickGate.release();
			this.stick.release();
			return;
		}
		if (!driven.equals(this.stickUnits)) {
			// Units that are not the ones given orders before get no stop from the old ones' stick.
			this.stick.release();
		}
		this.stickUnits = driven;
		if (!this.stickDriving) {
			this.stickDriving = true;
			playerActed();
			if (stickSelectsHero(driven)) {
				this.war3MapViewer.whileSimulationHeld(this::selectArenaHeroAlone);
			}
		}
		final StickUnit anchor = driven.get(0);
		arenaFollowOn();
		final float centerX = this.uiViewport.getScreenX() + (this.uiViewport.getScreenWidth() / 2);
		final float centerY = this.uiViewport.getTopGutterHeight() + (this.uiViewport.getScreenHeight() / 2);
		this.stickPoint[0] = 0;
		this.stickPointB[0] = 0;
		if (!screenToWorld(Math.round(centerX), Math.round(centerY), this.stickPoint)
				|| !screenToWorld(Math.round(centerX + (right * 200)), Math.round(centerY - (up * 200)),
						this.stickPointB)) {
			// Screen centre or the stick target is off the map: there is no ground direction to walk.
			return;
		}
		this.stickAnchorX = anchor.x;
		this.stickAnchorY = anchor.y;
		this.stick.update(TimeUtils.millis(), this.stickPointB[0] - this.stickPoint[0],
				this.stickPointB[1] - this.stickPoint[1], anchor.x, anchor.y);
	}

	/** The Way Gate the stick leads each unit into, or 0: a walk to a point ahead never goes through one. */
	private int[] stickWayGates(final int[] unitHandles, final int count, final float dx, final float dy) {
		final int[][] gates = new int[1][];
		this.war3MapViewer.whileSimulationHeld(() -> gates[0] = this.stickGate.ahead(this.war3MapViewer.simulation,
				unitHandles, count, dx, dy));
		return gates[0];
	}

	/** What the stick knows of a unit it may walk, from the frame: the units are never read for it. */
	private static final class StickUnit {
		final int handle;
		final boolean hero;
		final boolean drivable;
		final boolean busy;
		final int move;
		final float x;
		final float y;

		StickUnit(final int handle, final boolean hero, final boolean drivable, final boolean busy, final int move,
				final float x, final float y) {
			this.handle = handle;
			this.hero = hero;
			this.drivable = drivable;
			this.busy = busy;
			this.move = move;
			this.x = x;
			this.y = y;
		}

		@Override
		public boolean equals(final Object other) {
			return (other instanceof StickUnit) && (((StickUnit) other).handle == this.handle);
		}

		@Override
		public int hashCode() {
			return this.handle;
		}
	}

	/**
	 * The units the stick walks, by {@link ArenaStickPick} from the frame: the units of the selection it can drive, else
	 * the hero when it can be driven.
	 */
	private List<StickUnit> stickUnitsOfFrame() {
		final ArenaHudModel model = this.commands.frameState(false).arena;
		if (model.stickCount == 0) {
			return Collections.emptyList();
		}
		final List<StickUnit> selection = new ArrayList<>(model.stickCount);
		StickUnit hero = null;
		for (int i = 0; i < model.stickCount; i++) {
			final boolean isHero = model.stickUnit[i] == model.schemeHero;
			final StickUnit unit = new StickUnit(model.stickUnit[i], isHero, model.stickDrivable[i],
					model.stickBusy[i], model.stickMove[i], model.stickX[i], model.stickY[i]);
			if (isHero) {
				hero = unit;
			}
			if (i < model.stickSelected) {
				selection.add(unit);
			}
		}
		return ArenaStickPick.pick(selection, hero, STICK_DRIVABLE);
	}

	private static final ArenaStickPick.Units<StickUnit> STICK_DRIVABLE = unit -> unit.drivable;

	/** Whether the stick has to select the hero first: it walks the hero and the selection does not hold it. */
	private boolean stickSelectsHero(final List<StickUnit> driven) {
		return (driven.size() == 1) && driven.get(0).hero && !selectedHandle(driven.get(0).handle);
	}

	private boolean selectedHandle(final int handle) {
		for (int i = 0; i < this.selectedUnits.size(); i++) {
			if (this.selectedUnits.get(i).getSimulationUnit().getHandleId() == handle) {
				return true;
			}
		}
		return false;
	}

	/** An order of the player that is none of walking, attacking and stopping is a spell or an item: the stick waits for it. */
	private void arenaSpellOrdered(final int orderId) {
		if (this.arenaOwnOrder || OrderIds.interruptsNothing(orderId)) {
			return;
		}
		switch (orderId) {
		case OrderIds.smart:
		case OrderIds.move:
		case OrderIds.attack:
		case OrderIds.attackground:
		case OrderIds.patrol:
		case OrderIds.stop:
		case OrderIds.holdposition:
			return;
		default:
			this.stickSpellUntil = TimeUtils.millis() + STICK_SPELL_HOLD_MS;
		}
	}

	/** The hero of the scheme, when it is the unit, stops walking and attacks the locked target again. */
	private boolean resumeArenaAttackOf(final int handle, final boolean queue) {
		if (!this.arenaLock.isSteered()) {
			return false;
		}
		final boolean[] resumed = new boolean[1];
		this.war3MapViewer.whileSimulationHeld(() -> {
			final CUnit hero = arenaHero();
			resumed[0] = (hero != null) && (hero.getHandleId() == handle) && resumeArenaAttack(hero, queue);
		});
		return resumed[0];
	}

	/** Whether the unit is the player's (or a shared one), alive, and able to move: the stick may walk it. */
	static boolean arenaDrivable(final CSimulation game, final int localPlayer, final CUnit unit) {
		return !unit.isHidden() && !unit.isDead()
				&& ((unit.getPlayerIndex() == localPlayer)
						|| game.getPlayer(unit.getPlayerIndex()).hasAlliance(localPlayer, CAllianceType.SHARED_CONTROL))
				&& (unit.getFirstAbilityOfType(CAbilityMove.class) != null);
	}

	/**
	 * Whether the unit casts a spell or uses an item now, or walks into range for one; its own move, stop, attack and
	 * smart orders are not that, and neither is the backswing after the effect or idling after the cast.
	 */
	static boolean isCarryingOutSpell(final CUnit unit) {
		final com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior behavior = unit
				.getCurrentBehavior();
		if (behavior == null) {
			return false;
		}
		switch (behavior.getBehaviorCategory()) {
		case SPELL:
			return !behavior.isInBackswing();
		case MOVEMENT: {
			final com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder order = unit.getCurrentOrder();
			if (order == null) {
				return false;
			}
			switch (order.getOrderId()) {
			case com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds.move:
			case com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds.stop:
			case com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds.smart:
			case com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds.attack:
			case com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds.attackground:
			case com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds.patrol:
			case com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds.holdposition:
				return false;
			default:
				return true;
			}
		}
		default:
			return false;
		}
	}

	private boolean stickDriving;
	/**
	 * Until when a spell the player ordered counts as being carried out, whether the frame shows it yet or not: the frame
	 * is a step or more behind, and a walk the stick gave in that time would cut the cast before its effect.
	 */
	private volatile long stickSpellUntil;
	private static final long STICK_SPELL_HOLD_MS = 700;
	/** The enemy the hero keeps to in the Hero Arena scheme, and the unit drawn with the lock marker this frame. */
	private final ArenaTargetLock arenaLock = new ArenaTargetLock();
	/** The Hero Arena console, made when the scheme is first used. */
	HeroArenaHud arenaHud;
	/** The optional controls of that console, each off until the player turns it on. */
	final ArenaExtras arenaExtras = new ArenaExtras();
	private final float[] arenaAimWay = new float[2];
	/** The round buttons over items on the ground of the touch schemes, made when first shown. */
	private ItemPickupHud itemPickupHud;
	private PathDebugOverlay pathDebug;
	private ArenaMinions arenaMinions;
	private boolean arenaMinionsOn;
	private boolean arenaHudOn;
	private final Rectangle arenaHudMinimapBefore = new Rectangle();
	private final float[] arenaHudMinimap = new float[4];
	private final ArenaCandidates arenaCandidates = new ArenaCandidates();
	private final ArenaTargetLock.Targets arenaTargets = new ArenaTargetLock.Targets() {
		@Override
		public boolean attackable(final int targetHandleId, final int targetSerial) {
			return arenaLockAttackable(arenaLockUnit(targetHandleId, targetSerial));
		}

		@Override
		public float distance(final int targetHandleId, final int targetSerial) {
			return arenaLockDistance(arenaHero(), arenaLockUnit(targetHandleId, targetSerial));
		}

		@Override
		public float acquisitionRange() {
			final CUnit hero = arenaHero();
			return hero == null ? 0 : hero.getAcquisitionRange();
		}
	};
	/** What the frame says of the locked target, once it was written with it. */
	private final ArenaTargetLock.Targets arenaFrameTargets = new ArenaTargetLock.Targets() {
		@Override
		public boolean known(final int targetHandleId, final int targetSerial) {
			final ArenaHudModel model = arenaFrame();
			return (model.lockTarget == targetHandleId) && (model.lockSerial == targetSerial);
		}

		@Override
		public boolean attackable(final int targetHandleId, final int targetSerial) {
			final String lost = arenaFrame().lockLost;
			if (lost != null) {
				TouchInputRouter.debug("arena lock target: " + lost);
			}
			return lost == null;
		}

		@Override
		public float distance(final int targetHandleId, final int targetSerial) {
			return arenaFrame().lockDistance;
		}

		@Override
		public float acquisitionRange() {
			return arenaFrame().lockRange;
		}
	};
	private RenderUnit arenaLockedUnit;
	/** Set while the stick or the lock gives the hero an order of their own, which the lock must not read as the player's. */
	private boolean arenaOwnOrder;
	private final float[] stickPoint = new float[3];
	private final float[] stickPointB = new float[3];

	@Override
	public boolean touchRing(final float[] out) {
		if (!arenaSchemeOn() || !arenaShown() || (this.ringView == null) || !touchScrollBounds(this.ringBounds)
				|| (this.arenaHudOn && this.arenaHud.window().isModal())) {
			return false;
		}
		this.ringView.layout(chosenSize());
		this.ringView.box(out);
		return true;
	}

	@Override
	public boolean touchMinimapBox(final float[] out) {
		final Rectangle area = this.meleeUIMinimap == null ? null : this.meleeUIMinimap.pressedArea();
		if (area == null) {
			return false;
		}
		final Vector2 corner = this.uiViewport.project(new Vector2(area.x, area.y + area.height));
		out[0] = corner.x;
		out[1] = Gdx.graphics.getHeight() - corner.y;
		this.uiViewport.project(corner.set(area.x + area.width, area.y));
		out[2] = corner.x;
		out[3] = Gdx.graphics.getHeight() - corner.y;
		return true;
	}

	@Override
	public boolean touchCameraAwayFromHero() {
		return this.heroAway;
	}

	@Override
	public void touchCenterOnHero() {
		final ArenaHudModel model = arenaFrame();
		if (model.schemeHero != 0) {
			final int focus = model.stickFocus();
			// Only the camera: a summon or other unit selected for its own orders keeps that selection, and the
			// follow, which tracks the selection's stick unit, would carry the camera back to it.
			this.arenaFollow = !model.schemeHeroDead && (focus >= 0) && (model.stickUnit[focus] == model.schemeHero)
					&& arenaSettings().on(ArenaSetting.CAMERA_FOLLOW);
			this.arenaFollowAsked |= this.arenaFollow;
			this.cameraManager.panToTimed(model.schemeHeroX, model.schemeHeroY, 0.25f);
		}
	}

	@Override
	public boolean touchSelectArenaHero() {
		return arenaSchemeOn() && selectArenaHeroAlone();
	}

	@Override
	public boolean touchClearSelection() {
		if (this.selectedUnits.isEmpty() || !this.war3MapViewer.scriptUiState.isSelectionEnabled()) {
			return false;
		}
		final List<RenderWidget> none = new ArrayList<>(0);
		this.input.selectWidgets(none);
		this.war3MapViewer.doSelectUnit(none);
		return true;
	}

	/** Selects the player's living hero alone, as its hero key does, unless it already is. */
	private boolean selectArenaHeroAlone() {
		final CUnit hero = arenaHero();
		if ((hero == null) || hero.isDead() || !this.war3MapViewer.scriptUiState.isSelectionEnabled()) {
			return false;
		}
		final RenderUnit renderUnit = this.war3MapViewer.getRenderPeer(hero);
		if (renderUnit == null) {
			return false;
		}
		if ((this.selectedUnits.size() != 1) || (this.selectedUnits.get(0) != renderUnit)) {
			final List<RenderWidget> selection = new ArrayList<>(1);
			selection.add(renderUnit);
			this.input.selectWidgets(selection);
			this.war3MapViewer.doSelectUnit(selection);
		}
		return true;
	}

	/** Selects the units and leaves the camera where it is, also when the hero is one of them. */
	void selectArenaQuietly(final List<RenderWidget> units) {
		this.arenaQuietSelection = true;
		try {
			this.input.selectWidgets(units);
		}
		finally {
			this.arenaQuietSelection = false;
		}
	}

	/** With the simulation held: under the Hero Arena scheme the camera goes to the hero when it is one of these. */
	boolean arenaCenterOnHeroOf(final List<RenderWidget> units) {
		final CUnit hero = arenaSchemeOn() ? arenaHero() : null;
		if (hero == null) {
			return false;
		}
		for (final RenderWidget unit : units) {
			if (unit.getSimulationWidget() == hero) {
				arenaFollowOn();
				this.cameraManager.jumpTo(unit.getX(), unit.getY());
				return true;
			}
		}
		return false;
	}

	private boolean arenaQuietSelection;

	/** A selection that a script or the interface makes, which is no action of the player's. */
	void notByPlayer(final Runnable selection) {
		final boolean before = this.arenaOwnOrder;
		this.arenaOwnOrder = true;
		try {
			selection.run();
		}
		finally {
			this.arenaOwnOrder = before;
		}
	}

	/** What the interface orders of itself (the steps of the stick, the way back to the target) is no action. */
	private void playerActed() {
		if (!this.arenaOwnOrder) {
			this.actionRate.acted(Gdx.graphics.getFrameId(), System.nanoTime());
		}
	}

	/** A unit the player gave an order or selected: the hero of the Hero Arena scheme takes the camera back. */
	private void arenaUnitActed(final int unitHandleId) {
		if (!this.arenaFollow && !this.arenaQuietSelection && arenaSchemeOn()) {
			onSimulationSide(() -> {
				final CUnit hero = arenaHero();
				if ((hero != null) && !hero.isDead() && (hero.getHandleId() == unitHandleId)) {
					afterSimulation(this::arenaFollowOn);
				}
			});
		}
	}

	/**
	 * Runs the job between two steps of the simulation, on its thread when it has one and without the render thread
	 * waiting for a step; what the job decides for the interface goes through {@link #afterSimulation}.
	 */
	void onSimulationSide(final Runnable job) {
		if (this.war3MapViewer.isSimulationThreaded()) {
			this.war3MapViewer.postToSimulation(job);
		}
		else {
			job.run();
		}
	}

	/**
	 * An order on a target: the hero sent to attack an enemy locks it, the hero sent to anything else lets the lock go,
	 * and a spell leaves it as it is.
	 */
	private void arenaTargetOrdered(final int unitHandleId, final int abilityHandleId, final int orderId,
			final int targetHandleId) {
		if (this.arenaOwnOrder || !arenaSchemeOn()) {
			return;
		}
		onSimulationSide(() -> arenaTargetOrderedBetweenSteps(unitHandleId, abilityHandleId, orderId, targetHandleId));
	}

	private void arenaTargetOrderedBetweenSteps(final int unitHandleId, final int abilityHandleId, final int orderId,
			final int targetHandleId) {
		final CUnit hero = arenaHero();
		if ((hero == null) || (hero.getHandleId() != unitHandleId)
				|| ((orderId != OrderIds.smart) && (orderId != OrderIds.attack))) {
			return;
		}
		final CAbilityAttack attack = hero.getFirstAbilityOfType(CAbilityAttack.class);
		final CUnit target = this.war3MapViewer.simulation.getUnit(targetHandleId);
		if ((attack != null) && (attack.getHandleId() == abilityHandleId) && (target != null)
				&& !target.isUnitAlly(this.localPlayer)) {
			final String targetName = target.getUnitType().getName();
			final int targetSerial = target.getCreationSerial();
			afterSimulation(() -> {
				if ((this.arenaLock.target() != targetHandleId) || (this.arenaLock.targetSerial() != targetSerial)) {
					TouchInputRouter.debug("arena lock: " + targetHandleId + " " + targetName);
				}
				this.arenaLock.attacked(targetHandleId, targetSerial);
			});
		}
		else {
			afterSimulation(() -> dropArenaLock("order on another target"));
		}
	}

	/** A walk, an attack on the ground, a stop or a hold: the player took the hero off the locked target. */
	private void arenaOtherOrdered(final int unitHandleId, final int orderId) {
		if (this.arenaOwnOrder || !arenaSchemeOn()) {
			return;
		}
		switch (orderId) {
		case OrderIds.smart:
		case OrderIds.move:
		case OrderIds.attack:
		case OrderIds.attackground:
		case OrderIds.patrol:
		case OrderIds.stop:
		case OrderIds.holdposition:
			onSimulationSide(() -> {
				final CUnit hero = arenaHero();
				if ((hero != null) && (hero.getHandleId() == unitHandleId)) {
					afterSimulation(() -> dropArenaLock("order " + orderId));
				}
			});
			break;
		default:
			break;
		}
	}

	private void dropArenaLock(final String why) {
		if (this.arenaLock.target() != 0) {
			TouchInputRouter.debug("arena lock cleared: " + why);
		}
		this.arenaLock.clear();
		this.arenaLockedUnit = null;
	}

	/** Lets go of a locked target the hero can no longer attack, and finds the unit the marker is drawn on. */
	private void updateArenaLock() {
		final int locked = this.arenaLock.target();
		if (locked == 0) {
			return;
		}
		final int lockedSerial = this.arenaLock.targetSerial();
		final ArenaHudModel model = arenaFrame();
		if (this.arenaFrameTargets.known(locked, lockedSerial) && ((model.schemeHero == 0) || model.schemeHeroDead)) {
			dropArenaLock("hero gone");
			return;
		}
		if (!this.arenaLock.check(this.arenaFrameTargets)) {
			this.arenaLockedUnit = null;
			TouchInputRouter.debug("arena lock cleared: target lost at distance " + Math.round(model.lockDistance)
					+ ", acquisition " + Math.round(model.lockRange));
			return;
		}
		final RenderUnit peer = peerOf(locked, this.arenaLockedUnit);
		this.arenaLockedUnit = (peer != null) && (peer.getSimulationUnit().getCreationSerial() == lockedSerial) ? peer
				: null;
	}

	/** The minions of the Hero Arena scheme, made when the scheme is first used. */
	ArenaMinions arenaMinions() {
		if (this.arenaMinions == null) {
			this.arenaMinions = new ArenaMinions(new ArenaMinions.Host() {
				@Override
				public CSimulation simulation() {
					return MeleeUI.this.war3MapViewer.simulation;
				}

				@Override
				public CPlayer localPlayer() {
					return MeleeUI.this.localPlayer;
				}

				@Override
				public CPlayerUnitOrderListener orders() {
					return MeleeUI.this.unitOrderListener;
				}

				@Override
				public void held(final Runnable action) {
					MeleeUI.this.war3MapViewer.whileSimulationHeld(PerfStats.Micro.HOLD_THINK,
							PerfStats.Count.HOLDS_THINK, action);
				}
			});
			this.arenaWriter.setMinions(this.arenaMinions);
		}
		return this.arenaMinions;
	}

	/**
	 * The minions of the Hero Arena scheme think while the scheme is in force, and are forgotten when it is left. The
	 * think itself is made by the thread that runs the steps, with the frame; here the orders it came to are given.
	 */
	private void updateArenaMinions() {
		final boolean scheme = arenaSchemeOn();
		if (scheme != this.arenaSchemeWritten) {
			this.arenaSchemeWritten = scheme;
			this.arenaWriter.setSchemeOn(scheme);
			this.arenaWriter.setLocalPlayer(this.localPlayer.getId());
			this.arenaWriter.setTimerDialogs(this.timerDialogs);
			arenaWriterSource();
			this.commands.frames().inputsChanged();
		}
		final ArenaSettings settings = arenaSettings();
		if (settings != this.arenaSettingsWritten) {
			this.arenaSettingsWritten = settings;
			this.arenaWriter.setSettings(settings);
			this.commands.frames().inputsChanged();
		}
		if (!scheme) {
			if (this.arenaMinionsOn) {
				this.arenaMinionsOn = false;
				this.war3MapViewer.whileSimulationHeld(this.arenaMinions::reset);
			}
			return;
		}
		this.arenaMinionsOn = true;
		final ArenaMinions minions = arenaMinions();
		this.arenaWriter.setChosenHero(this.arenaChosenSource);
		this.arenaWriter.setHero(this.arenaHeroSource, this.arenaLock.target(), this.arenaLock.targetSerial());
		minions.giveQueued(this.minionOrders);
	}

	private final Supplier<CUnit> arenaHeroSource = this::arenaHero;
	private final Supplier<CUnit> arenaChosenSource = () -> this.arenaChosenHero;
	private boolean arenaSchemeWritten;
	private ArenaSettings arenaSettingsWritten = ArenaSettings.DEFAULTS;

	/** The writer of the frame has work while the scheme is in force or its console is up. */
	private void arenaWriterSource() {
		this.commands.frames().writer()
				.setArenaSource(this.arenaSchemeWritten || this.arenaHudOn ? this.arenaWriter : null);
	}

	private void arenaMinionOrdered(final int unitHandleId, final int abilityHandleId, final int orderId) {
		// The minions' own orders are told apart here, where they are given, not when the simulation side sees them.
		if (this.arenaMinionsOn && !this.arenaMinions.isGivingOwnOrders()) {
			onSimulationSide(() -> this.arenaMinions.orderedByPlayer(unitHandleId, abilityHandleId, orderId));
		}
	}

	/**
	 * Where a finger dragged from a minion button of the Hero Arena console points (window pixels, y down): an enemy
	 * there is attacked, anywhere else the minions walk to; the enemy goes to {@link #arenaMinionEnemy}.
	 */
	ArenaAttackButton.Aim arenaMinionAimAt(final int screenX, final int screenY) {
		this.arenaMinionEnemy = null;
		final float worldScreenY = this.war3MapViewer.canvas.getHeight() - screenY;
		final RenderWidget picked = this.war3MapViewer.rayPickUnit(screenX, worldScreenY);
		final CWidget widget = picked == null ? null : picked.getSimulationWidget();
		final CUnit unit = widget instanceof CUnit ? (CUnit) widget : null;
		if ((unit != null) && !unit.isDead() && !unit.isHidden() && !unit.isUnitAlly(this.localPlayer)
				&& unit.isVisible(this.war3MapViewer.simulation, this.localPlayer.getId())) {
			this.arenaMinionEnemy = unit;
			return ArenaAttackButton.Aim.ENEMY;
		}
		if ((widget instanceof CDestructable) && arenaMinionsAttack((CDestructable) widget)) {
			this.arenaMinionEnemy = widget;
			return ArenaAttackButton.Aim.ENEMY;
		}
		return ArenaAttackButton.Aim.GROUND;
	}

	/** As {@link #arenaMinionAimAt}, from the frame on screen, for what is shown while the finger moves. */
	ArenaAttackButton.Aim arenaMinionAimShown(final int screenX, final int screenY,
			final ArenaAttackButton.Aim shownBefore) {
		this.arenaAimAsked = false;
		final RenderWidget picked = this.war3MapViewer.rayPickUnit(screenX,
				this.war3MapViewer.canvas.getHeight() - screenY);
		if (picked instanceof RenderUnit) {
			return this.unitView.unit((RenderUnit) picked) && !this.unitView.isDead() && !this.unitView.isAllyOfLocal()
					&& !this.unitView.isHiddenFromLocal() ? ArenaAttackButton.Aim.ENEMY : ArenaAttackButton.Aim.GROUND;
		}
		if (picked instanceof RenderDestructable) {
			final CDestructable destructable = ((RenderDestructable) picked).getSimulationDestructable();
			final ArenaHudModel model = arenaFrame();
			return aimFromFrame(model, destructable.getHandleId(), destructable.getCreationSerial(),
					model.aimMinionsAttack, ArenaAttackButton.Aim.ENEMY, shownBefore);
		}
		return ArenaAttackButton.Aim.GROUND;
	}

	/**
	 * What a finger of the chain gesture over the world points at (window pixels, y down): the unit, gate or tree the
	 * skill's flags take, as a click on an active command picks it (the pick looks past what the skill does not take),
	 * or null, with the ground under the finger in the first two elements of {@code ground}. With the simulation held.
	 */
	CWidget arenaChainPick(final int screenX, final int screenY, final float[] ground,
			final CWidgetFilterFunction filter) {
		final float worldScreenY = this.war3MapViewer.canvas.getHeight() - screenY;
		if (this.war3MapViewer.getClickLocation(clickLocationTemp, screenX, (int) worldScreenY, true, true)) {
			ground[0] = clickLocationTemp.x;
			ground[1] = clickLocationTemp.y;
		}
		final RenderWidget picked = this.war3MapViewer.rayPickUnit(screenX, worldScreenY, filter);
		return picked == null ? null : picked.getSimulationWidget();
	}

	/** Whether the unit is an ally of the local player; with the simulation held. */
	boolean arenaAllied(final CUnit unit) {
		return unit.isUnitAlly(this.localPlayer);
	}

	private CWidget arenaMinionEnemy;
	private final ArenaHudWriter arenaWriter = new ArenaHudWriter();

	/** A finger dragged from a minion button let go over the world: the minions of the group attack or walk there. */
	void arenaMinionCommand(final War3ID skill, final War3ID type, final int screenX, final int screenY) {
		if (!this.arenaMinionsOn) {
			return;
		}
		this.war3MapViewer.whileSimulationHeld(() -> {
			final ArenaMinions.Group group = skill != null ? this.arenaMinions.groupOf(skill)
					: this.arenaMinions.extraGroupOf(type);
			if (group == null) {
				return;
			}
			final ArenaAttackButton.Aim aim = arenaMinionAimAt(screenX, screenY);
			final float worldScreenY = this.war3MapViewer.canvas.getHeight() - screenY;
			final boolean onMap = this.war3MapViewer.getClickLocation(clickLocationTemp, screenX, (int) worldScreenY,
					true, true);
			TouchInputRouter.debug("arena minion drag: " + aim);
			if (onMap || (aim == ArenaAttackButton.Aim.ENEMY)) {
				this.arenaMinions.command(group, aim == ArenaAttackButton.Aim.ENEMY ? this.arenaMinionEnemy : null,
						clickLocationTemp.x, clickLocationTemp.y);
			}
			this.arenaMinionEnemy = null;
		});
	}

	/** A second tap on a minion button: the minions of the skill, or of the unit type, walk back to the hero. */
	void arenaMinionsRecall(final War3ID skill, final War3ID type) {
		if (!this.arenaMinionsOn) {
			return;
		}
		this.war3MapViewer.whileSimulationHeld(() -> this.arenaMinions
				.recall(skill != null ? this.arenaMinions.groupOf(skill) : this.arenaMinions.extraGroupOf(type)));
	}

	/** A tap on a minion button of the Hero Arena console: its units are selected, for their own commands. */
	void arenaHudSelectGroup(final int[] unitHandles) {
		if ((unitHandles.length == 0) || !this.war3MapViewer.scriptUiState.isSelectionEnabled()) {
			return;
		}
		final List<RenderWidget> selection = new ArrayList<>(unitHandles.length);
		this.war3MapViewer.whileSimulationHeld(() -> {
			for (final int handle : unitHandles) {
				final CUnit unit = this.war3MapViewer.simulation.getUnit(handle);
				final RenderUnit renderUnit = (unit == null) || unit.isDead() ? null
						: this.war3MapViewer.getRenderPeer(unit);
				if (renderUnit != null) {
					selection.add(renderUnit);
				}
			}
		});
		if (selection.isEmpty()) {
			return;
		}
		this.input.selectWidgets(selection);
		this.war3MapViewer.doSelectUnit(selection);
	}

	/** The unit the Hero Arena lock marker is drawn on this frame, or null. */
	RenderUnit arenaLockedUnit() {
		return this.arenaLockedUnit;
	}

	/** Whether the hero can still attack the locked unit: it lives, the player sees it and it can be attacked. */
	private boolean arenaLockAttackable(final CUnit target) {
		final String lost = arenaLockLost(target);
		if (lost != null) {
			TouchInputRouter.debug("arena lock target: " + lost);
			return false;
		}
		return true;
	}

	private CUnit arenaLockUnit(final int handle, final int serial) {
		return arenaLockUnit(this.war3MapViewer.simulation, handle, serial);
	}

	private String arenaLockLost(final CUnit target) {
		return arenaLockLost(this.war3MapViewer.simulation, this.localPlayer.getId(), arenaHero(), target);
	}

	static float arenaLockDistance(final CUnit hero, final CUnit target) {
		return (hero == null) || (target == null) ? Float.MAX_VALUE
				: (float) hero.distance(target.getX(), target.getY());
	}

	/** The unit of a handle and serial, null when the handle names no unit now or a later one. */
	static CUnit arenaLockUnit(final CSimulation game, final int handle, final int serial) {
		final CUnit unit = handle == 0 ? null : game.getUnit(handle);
		return (unit != null) && (unit.getCreationSerial() == serial) ? unit : null;
	}

	/** With the simulation held or on its thread: why the hero cannot attack the target any more, null when it can. */
	static String arenaLockLost(final CSimulation simulation, final int localPlayer, final CUnit hero,
			final CUnit target) {
		if ((hero == null) || hero.isDead()) {
			return "hero dead";
		}
		if ((target == null) || target.isDead()) {
			return "dead";
		}
		if (target.isHidden() || !target.isVisible(simulation, localPlayer)) {
			return "not visible";
		}
		if (target.isInvulnerable() || target.isUnitAlly(simulation.getPlayer(localPlayer))) {
			return "invulnerable or allied";
		}
		final CAbilityAttack attack = hero.getFirstAbilityOfType(CAbilityAttack.class);
		if (attack == null) {
			return "no attack";
		}
		CWidgetAbilityTargetCheckReceiver.INSTANCE.reset();
		attack.checkCanTarget(simulation, hero, localPlayer, OrderIds.attack, false, target,
				CWidgetAbilityTargetCheckReceiver.INSTANCE);
		return CWidgetAbilityTargetCheckReceiver.INSTANCE.getTarget() != null ? null : "attack cannot target";
	}

	/**
	 * The stick let go after walking the hero: it attacks the locked target again with an ordinary attack order,
	 * queued behind a spell the hero is casting.
	 */
	private boolean resumeArenaAttack(final CUnit hero, final boolean queue) {
		if (!arenaSettings().on(ArenaSetting.ATTACK_RESUME)) {
			return false;
		}
		final int[] target = { 0, 0 };
		this.war3MapViewer.whileSimulationHeld(() -> {
			target[0] = this.arenaLock.released(this.arenaTargets);
			final CAbilityAttack attack = hero.getFirstAbilityOfType(CAbilityAttack.class);
			target[1] = attack == null ? 0 : attack.getHandleId();
		});
		if ((target[0] == 0) || (target[1] == 0)) {
			return false;
		}
		TouchInputRouter.debug("arena resume attack: " + target[0] + (queue ? " queued" : ""));
		this.arenaOwnOrder = true;
		try {
			this.unitOrderListener.issueTargetOrder(hero.getHandleId(), target[1], OrderIds.attack, target[0],
					queue);
		}
		finally {
			this.arenaOwnOrder = false;
		}
		return true;
	}

	/** The player pressed the hero's own button: in the Hero Arena scheme that is acting with it too. */
	void arenaHeroButtonPressed(final int heroHandle) {
		if (!arenaSchemeOn()) {
			return;
		}
		this.war3MapViewer.whileSimulationHeld(() -> {
			for (final CUnit hero : this.localPlayer.getHeroes()) {
				if (hero.getHandleId() == heroHandle) {
					chooseArenaHero(hero);
					if (hero == arenaHero()) {
						arenaFollowOn();
					}
					break;
				}
			}
		});
	}

	private void arenaFollowOn() {
		if (!arenaSettings().on(ArenaSetting.CAMERA_FOLLOW)) {
			return;
		}
		this.arenaFollow = true;
		this.arenaFollowAsked = true;
	}

	/**
	 * While the camera follows the hero it glides after it on every frame; a hero that died ends the follow, and a
	 * camera a script ties to a unit is left to the script.
	 */
	private void followArenaHero(final float deltaTime) {
		if (!this.arenaFollow) {
			this.arenaExtras.stopLean();
			return;
		}
		final ArenaSettings settings = arenaSettings();
		if (!arenaSchemeOn() || !settings.on(ArenaSetting.CAMERA_FOLLOW)) {
			this.arenaFollow = false;
			return;
		}
		if (!arenaShown() || (this.cameraManager.getTargetControllerUnit() != null)) {
			return;
		}
		if (!this.arenaFocusKnown) {
			if (this.arenaFrameSampled) {
				this.arenaFollow = false;
			}
			return;
		}
		final boolean asked = this.arenaFollowAsked;
		this.arenaFollowAsked = false;
		if ((this.arenaFollowedHandle != 0) && (this.arenaFocusHandle != this.arenaFollowedHandle) && !asked) {
			// The selection moved to other units (a control group, a minion button) while nothing asked the camera
			// to go along: it stays where it is, as in the other schemes.
			this.arenaFollowedHandle = this.arenaFocusHandle;
			this.arenaFollow = false;
			return;
		}
		this.arenaFollowedHandle = this.arenaFocusHandle;
		float heroX = this.arenaFocusX;
		float heroY = this.arenaFocusY;
		final RenderUnit peer = this.arenaFocusPeer;
		if (peer != null) {
			// The camera trails the hero as it is drawn, which moves smoothly between steps; the game's own position
			// moves a step at a time and made the hero shake against the picture.
			heroX = peer.getX();
			heroY = peer.getY();
		}
		final boolean aiming = (this.arenaHud != null) && this.arenaHud.aimWay(this.arenaAimWay);
		this.arenaExtras.lean(settings, aiming, this.arenaAimWay[0], this.arenaAimWay[1], deltaTime);
		heroX += this.arenaExtras.leanX();
		heroY += this.arenaExtras.leanY();
		final float dx = heroX - this.cameraManager.target.x;
		final float dy = heroY - this.cameraManager.target.y;
		if (((dx * dx) + (dy * dy)) > 1) {
			final float keep = (float) Math.exp(-deltaTime / settings.cameraSeconds());
			this.cameraManager.panToTimed(heroX - (dx * keep), heroY - (dy * keep), 0);
		}
	}

	@Override
	public int touchArenaSlotAt(final int screenX, final int screenY) {
		if (!arenaSchemeOn() || !arenaShown() || (this.arenaBar == null) || !arenaBarOn()) {
			return -1;
		}
		return this.arenaBar.slotAt(this.arenaRoster, screenX, screenY);
	}

	@Override
	public void touchShown(final float screenX, final float screenY, final float radius) {
		if (GameOptions.get().isShowTouchPoint()) {
			this.touchMarker.show(screenX, screenY, radius, System.nanoTime());
		}
	}

	@Override
	public void touchArenaHold(final int slot) {
		this.arenaHeldSlot = slot;
	}

	/** The player's own heroes on the bar do what the hero buttons do; other places of the bar give no order. */
	@Override
	public void touchArenaTap(final int slot) {
		if (!arenaBarActive() || (slot < 0)) {
			return;
		}
		final int index = slot % HeroArenaBar.SIDE_STRIDE;
		if ((slot >= HeroArenaBar.SIDE_STRIDE) || (index >= this.arenaRoster.allyCount())) {
			return;
		}
		final HeroArenaRoster.Slot place = this.arenaRoster.ally(index);
		if (place.mine && place.known && (place.heroId != 0)) {
			// Held by the touch target; the slot is the roster's copy, made while the simulation was held.
			final int handle = place.heroId;
			this.groups.heroButtonPressed(handle, handle, place.dead);
		}
	}

	/** Whether the map has teams' heroes to show and the player has not turned their bar off. */
	private boolean arenaBarOn() {
		return this.arenaRoster.isArena() && arenaSettings().on(ArenaSetting.HERO_BAR);
	}

	/** Whether the bar of the teams' heroes is drawn and so takes the place of the hero buttons. */
	boolean arenaBarActive() {
		return arenaSchemeOn() && arenaShown() && (this.arenaBar != null) && arenaBarOn();
	}

	/** The bottom of the bar of the teams' heroes in viewport units, or NaN while the bar is not shown. */
	float arenaBarBottom() {
		if (!arenaSchemeOn() || !arenaShown() || (this.arenaBar == null) || !arenaBarOn()) {
			return Float.NaN;
		}
		return this.arenaBar.bottom(this.arenaRoster);
	}

	/**
	 * Where the multiboard hangs under the Hero Arena scheme: right of the enemy heroes, level with the top of their
	 * bar.
	 *
	 * @param out the board's top y, the right edge of the enemy heroes and the bottom of the bar, in viewport units
	 * @return false when the bar is not shown
	 */
	boolean arenaBoardSpot(final float[] out) {
		if (!arenaSchemeOn() || !arenaShown() || (this.arenaBar == null) || !arenaBarOn()) {
			return false;
		}
		out[0] = this.arenaBar.top(this.arenaRoster);
		out[1] = this.arenaBar.enemyRight(this.arenaRoster);
		out[2] = this.arenaBar.bottom(this.arenaRoster);
		return true;
	}

	/** How high the console stands in design units: what hangs from the top of the screen ends above it. */
	float consoleTop() {
		return TouchHudGeometry.freeBottom(this.war3MapViewer.isPackageInterface());
	}

	/** How much larger than usual the player wants the interface, as far as the screen can show it. */
	float chosenSize() {
		return this.uiViewport instanceof HudViewport ? ((HudViewport) this.uiViewport).getChosenScale() : 1;
	}

	/** Whether the interface is drawn larger than usual, which leaves less room above the console. */
	boolean isLargerInterface() {
		return (this.uiViewport instanceof HudViewport) && (((HudViewport) this.uiViewport).getScale() > 1);
	}

	/** How high the console's art stands over a stretch of its right edge, in design units; NaN where it has none. */
	float consoleRightTop(final float fromX, final float toX) {
		if (this.arenaHudOn) {
			return this.arenaHud.blockTopDesign(fromX, toX);
		}
		if (toX <= TouchHudGeometry.DESIGN_WIDTH) {
			return Float.NaN;
		}
		return this.consoleSideFill == null ? Float.NaN
				: this.consoleSideFill.rightTop(Math.max(fromX, TouchHudGeometry.DESIGN_WIDTH), toX);
	}

	/** The right and top of the Hero Arena console's minimap frame in design units; false while the classic console is shown. */
	boolean arenaMinimapFrame(final float[] out) {
		if (!this.arenaHudOn) {
			return false;
		}
		this.arenaHud.minimapFrameDesign(out);
		return true;
	}

	/** The y that the Hero Arena scheme's group buttons stay under: the bar's bottom and the shown board's. */
	double arenaTopLimit() {
		float limit = arenaBarBottom();
		if (!Float.isNaN(limit) && this.multiboard.isShowing()) {
			limit = Math.min(limit, this.multiboard.getBottom());
		}
		return limit;
	}

	/** A right click of a mouse on the interface, which no frame took: the Hero Arena console's buttons are no frames. */
	void arenaRightClick(final int screenX, final int screenY) {
		if (this.arenaHudOn && arenaShown() && ((this.layoutEditor == null) || !this.layoutEditor.isActive())) {
			this.arenaHud.rightClick(screenX, screenY);
		}
	}

	/** Whether the point is on the bar of the teams' heroes, where a tap gives no order. */
	boolean isOverArena(final int screenX, final int screenY) {
		if (this.arenaHudOn && arenaShown() && this.arenaHud.covers(screenX, screenY)) {
			return true;
		}
		return arenaSchemeOn() && arenaShown() && (this.arenaBar != null) && arenaBarOn()
				&& this.arenaBar.contains(this.arenaRoster, screenX, screenY);
	}

	@Override
	public boolean mouseMoved(final int screenX, final int screenY, final float worldScreenY) {
		this.input.sendMouseEvent(JassGameEventsWar3.EVENT_PLAYER_MOUSE_MOVE, screenX, screenY, worldScreenY, 0);
		return this.input.mouseMoved(screenX, screenY, worldScreenY);
	}

	public float getHeightRatioCorrection() {
		return this.heightRatioCorrection;
	}

	@Override
	public void queueIconClicked(final int index) {
		this.infoPanel.queueIconClicked(index);
	}

	/**
	 * Takes the red and green pathing square of a building being placed off the ground and frees its texture; a new
	 * one is made for the next building.
	 */
	void releaseBuildingPathingPreview() {
		if (this.cursorModelUnderneathPathingRedGreenSplatModel != null) {
			if (this.placementCursor != null) {
				this.placementCursor.destroy(Gdx.gl30, this.war3MapViewer.terrain.centerOffset);
				this.placementCursor = null;
			}
			this.war3MapViewer.terrain.removeSplatBatchModel(BUILDING_PATHING_PREVIEW_KEY);
			this.cursorModelUnderneathPathingRedGreenSplatModel = null;
		}
		if (this.cursorModelUnderneathPathingRedGreenPixmapTexture != null) {
			this.cursorModelUnderneathPathingRedGreenPixmapTexture.dispose();
			this.cursorModelUnderneathPathingRedGreenPixmapTexture = null;
		}
		if (this.cursorModelUnderneathPathingRedGreenPixmap != null) {
			this.cursorModelUnderneathPathingRedGreenPixmap.dispose();
			this.cursorModelUnderneathPathingRedGreenPixmap = null;
		}
	}

	@Override
	public void dispose() {
		this.heatRelief.restore();
		if (this.layoutEditor != null) {
			this.layoutEditor.dispose();
		}
		if (this.rootFrame != null) {
			this.rootFrame.dispose();
		}
		endLipSync();
		this.shapeRenderer.dispose();
		// made some way into the setup, which a lost context can cut off
		if (this.meleeUIMinimap != null) {
			this.meleeUIMinimap.dispose();
		}
		if (this.cursorModelUnderneathPathingRedGreenPixmapTexture != null) {
			this.cursorModelUnderneathPathingRedGreenPixmapTexture.dispose();
		}
		if (this.cursorModelUnderneathPathingRedGreenPixmap != null) {
			this.cursorModelUnderneathPathingRedGreenPixmap.dispose();
		}
		if (this.cinematicGradientTexture != null) {
			this.cinematicGradientTexture.dispose();
		}
		if (this.arenaBar != null) {
			this.arenaBar.dispose();
		}
		if (this.ringView != null) {
			this.ringView.dispose();
		}
		if (this.arenaHud != null) {
			this.arenaHud.dispose();
		}
		if (this.pathDebug != null) {
			this.pathDebug.dispose();
			this.pathDebug = null;
		}
		if (this.itemPickupHud != null) {
			this.itemPickupHud.dispose();
		}
	}

	@Override
	public GameCameraManager getCameraManager() {
		return this.cameraManager;
	}

	@Override
	public Music playMusic(final String musicField, final boolean random, final int index) {
		return playMusicEx(musicField, random, index, 0, -1);
	}

	@Override
	public Music setMapMusic(final String musicField, final boolean random, final int index) {
		this.mapMusicField = musicField;
		this.mapMusicRandom = random;
		this.mapMusicIndex = index;
		return this.musicPlayer.setDefaultMusic(musicField, random, index);
	}

	@Override
	public void playMapMusic() {
		this.playingMusicField = null;
		this.musicPlayer.playDefaultMusic();
	}

	@Override
	public void playThematicMusic(final String musicField, final int fromMSecs) {
		this.musicPlayer.playThematicMusic(musicField, fromMSecs);
	}

	@Override
	public void endThematicMusic() {
		this.musicPlayer.endThematicMusic();
	}

	@Override
	public Music playMusicEx(final String musicField, final boolean random, final int index, final int fromMSecs,
			final int fadeInMSecs) {
		// Nothing to play stops the music, and the list it stopped is the one that resumes.
		if (musicField != null) {
			this.playingMusicField = musicField;
		}
		return this.musicPlayer.playMusicEx(musicField, random, index, fromMSecs, fadeInMSecs);
	}

	@Override
	public void stopMusic(final boolean fadeOut) {
		this.musicPlayer.stopMusic();
	}

	@Override
	public void resumeMusic() {
		this.musicPlayer.resumeMusic();
	}

	@Override
	public void setMusicVolume(final int volume) {
		this.musicVolume = volume;
		this.musicPlayer.setVolume(volume);
	}

	@Override
	public void setMusicPlayPosition(final int millisecs) {
		this.musicPlayer.setMusicPosition(millisecs);
	}

	@Override
	public void gameClosed() {
		this.musicPlayer.stopMusic();
		CSoundMixer.audible().stopLoops();
	}

	@Override
	public Scene getUiScene() {
		return this.uiScene;
	}

	@Override
	public void scriptSelectUnit(final CUnit unit, final boolean select) {
		afterSimulation(() -> this.input.scriptSelectUnit(unit, select));
	}

	@Override
	public void scriptClearSelection() {
		afterSimulation(() -> this.input.scriptClearSelection());
	}

	@Override
	public void flashQuestDialogButton() {
		this.menus.flashQuestDialogButton();
	}

	@Override
	public void forceQuestDialogUpdate() {
		this.menus.forceQuestDialogUpdate();
	}

	@Override
	public void pingMinimap(final float x, final float y, final float duration) {
		this.minimapPanel.pingMinimap(x, y, duration);
	}

	@Override
	public void pingMinimap(final float x, final float y, final float duration, final int red, final int green,
			final int blue, final boolean extraEffects) {
		this.minimapPanel.pingMinimap(x, y, duration, red, green, blue, extraEffects);
	}

	@Override
	public void setLeaderboard(final CLeaderboard leaderboard) {
		this.messages.setLeaderboard(leaderboard);
	}

	@Override
	public void hideLeaderboard(final CLeaderboard leaderboard) {
		this.messages.hideLeaderboard(leaderboard);
	}

	@Override
	public void removeTimerDialog(final CTimerDialog dialog) {
		this.messages.removeTimerDialog(dialog);
	}

	@Override
	public CTimerDialog createTimerDialog(final CTimer timer) {
		return this.messages.createTimerDialog(timer);
	}

	@Override
	public void displayTimedText(final float x, final float y, final float duration, final String message) {
		this.messages.displayTimedText(x, y, duration, message);
	}

	@Override
	public void clearTextMessages() {
		this.messages.clearTextMessages();
	}

	@Override
	public CScriptDialog createScriptDialog(final GlobalScope globalScope) {
		return this.messages.createScriptDialog(globalScope);
	}

	@Override
	public CScriptDialogButton createScriptDialogButton(final CScriptDialog scriptDialog, final String text,
			final char hotkey) {
		return this.messages.createScriptDialogButton(scriptDialog, text, hotkey);
	}

	/**
	 * The game menu pauses a game with one human player, as in the original game.
	 */
	/**
	 * A game without the network is single player, as in the original (a -loadfile or campaign game pauses for its
	 * menu): the map's other user slots do not make it a multiplayer game.
	 */
	boolean isSinglePlayerGame() {
		return !this.war3MapViewer.isNetworkGame();
	}

	/**
	 * Capture a Bug: the step, the camera and the selected units go to the game's marks file, beside its replay,
	 * for a problem report. Nothing reaches the game.
	 */
	void markThisMoment() {
		final ReplaySession session = this.war3MapViewer.getReplaySession();
		final boolean recorded = session instanceof ReplayRecording;
		final FileHandle file = recorded ? ((ReplayRecording) session).marksFile() : GameMarks.unrecorded();
		final List<GameMarks.Unit> units = new ArrayList<>();
		final int[] tickRead = new int[1];
		final String[] aiReport = new String[1];
		// the units and the step are read between two steps: with the simulation on its own thread they change meanwhile
		this.war3MapViewer.whileSimulationHeld(() -> {
			aiReport[0] = AITrace.report(this.war3MapViewer.simulation);
			for (final RenderUnit renderUnit : this.selectedUnits) {
				final CUnit unit = renderUnit.getSimulationUnit();
				units.add(new GameMarks.Unit(unit.getHandleId(), unit.getTypeId().asStringValue(),
						unit.getPlayerIndex(), unit.getX(), unit.getY(), unit.getLife(), unit.getMaximumLife()));
			}
			tickRead[0] = this.war3MapViewer.simulation.getGameTurnTick();
		});
		final int tick = tickRead[0];
		final int number = this.markedMoments + 1;
		try {
			GameMarks.write(file, number == 1, GameMarks.head(this.war3MapViewer.getMapFileName(), recorded),
					GameMarks.text(number, tick, tick * WarsmashConstants.SIMULATION_STEP_TIME,
							this.cameraManager.target.x, this.cameraManager.target.y, units));
			this.markedMoments = number;
			if (number == 1) {
				BugShot.forget();
				AITrace.forget();
			}
			AITrace.write(aiReport[0], AITrace.file());
			this.bugShotWanted = true;
			// The session log shows where in the game's own lines the player saw the bug.
			Log.info(String.format(Locale.ROOT, "BUG-MARK #%d tick=%d time=%s camera=%.0f,%.0f units=%d map=%s", number,
					tick, gameClock(tick * WarsmashConstants.SIMULATION_STEP_TIME), this.cameraManager.target.x,
					this.cameraManager.target.y, units.size(), this.war3MapViewer.getMapFileName()));
			this.messages.showGameMessage(String.format(Locale.ROOT, this.rootFrame.smashString("SMASH_BUG_CAPTURED", "Bug %d captured (%s)."),
					number, gameClock(tick * WarsmashConstants.SIMULATION_STEP_TIME)), 6);
		}
		catch (final IOException e) {
			Log.error("The moment could not be marked", e);
			this.messages.showGameMessage(this.rootFrame.smashString("SMASH_BUG_FAILED", "The moment could not be marked."), 6);
		}
	}

	/** After the frame is drawn: the screenshot Capture a Bug asked for. */
	@Override
	public void afterFrame() {
		if (this.bugShotWanted) {
			this.bugShotWanted = false;
			BugShot.capture();
		}
	}

	private static String gameClock(final float seconds) {
		final int whole = (int) seconds;
		return String.format(Locale.ROOT, "%d:%02d:%02d", whole / 3600, (whole / 60) % 60, whole % 60);
	}

	/**
	 * A replay played on to a marked moment (a problem report): the camera goes where the player looked, the units the
	 * player had selected are selected, and the replay pauses there, as the playback's options ask.
	 */
	private void showReplayMoment() {
		final float[] look = GameReplays.lookAt();
		if (look != null) {
			this.cameraManager.target.x = look[0];
			this.cameraManager.target.y = look[1];
		}
		final int[] select = GameReplays.selectAtMoment();
		if (select != null) {
			runSimulationDriven(() -> selectUnitsWithCircles(unitsOf(select)));
		}
		if (GameReplays.pauseAtMoment()) {
			if (this.replayPanel == null) {
				this.war3MapViewer.setGamePaused(War3MapViewer.PauseSource.REPLAY, true);
			}
			else if (!this.replayPanel.isPaused()) {
				this.replayPanel.togglePause();
			}
		}
	}

	private boolean gameLeft;

	public void quitMission() {
		// a map can end its game more than once in a step, and the game is left (its result told) only once
		if (this.gameLeft) {
			return;
		}
		this.gameLeft = true;
		endTyping();
		this.war3MapViewer.gameEnded();
		this.exitGameRunnable.run();
	}

	@Override
	public SavedInterfaceState captureInterfaceState() {
		final SavedInterfaceState state = new SavedInterfaceState();
		state.camera = this.cameraManager.capture();
		state.cameraX = this.cameraManager.target.x;
		state.cameraY = this.cameraManager.target.y;
		state.selectedUnitHandleIds = handleIdsOf(this.selectedUnits);
		state.controlGroupHandleIds = new int[this.controlGroups.size()][];
		for (int i = 0; i < this.controlGroups.size(); i++) {
			state.controlGroupHandleIds[i] = handleIdsOf(this.controlGroups.get(i));
		}
		state.userControlEnabled = this.userControlEnabled;
		state.userUIEnabled = this.userUIEnabled;
		state.interfaceShown = this.cinematics.isInterfaceShown();
		state.cinematicPanelsHidden = this.cinematics.isCinematicPanelsHidden();
		state.subtitlesForced = this.cinematics.isSubtitleDisplayOverride();
		this.cinematics.captureScene(state);
		state.cineFilter = this.cineFilter.capture();
		state.cineFilterTexture = this.cineFilter.getTexturePath();
		state.selectionOff = this.selectionOff;
		this.minimapPanel.captureFilters(state);
		state.timerDialogs = MeleeUIMessages.keptTimerDialogs(this.timerDialogs);
		state.scriptDialogs = new ArrayList<>(this.scriptDialogs);
		final CCameraField[] cameraFields = CCameraField.values();
		state.cameraFields = new float[cameraFields.length];
		for (int i = 0; i < cameraFields.length; i++) {
			state.cameraFields[i] = this.cameraManager.getField(cameraFields[i]);
		}
		final Rectangle bounds = this.cameraManager.getCameraBounds();
		if (bounds != null) {
			state.cameraBounds = new float[] { bounds.x, bounds.y, bounds.width, bounds.height };
		}
		state.leaderboard = this.messages.getLeaderboard();
		state.switchedMultiboard = this.multiboard.getSwitchedBoard();
		captureMusic(state);
		captureMusicPlace(state);
		this.messages.captureMessages(state);
		captureChoices(state);
		return state;
	}

	/** What the player chose last or has still to look at. */
	void captureChoices(final SavedInterfaceState state) {
		state.selectionLeadHandleId = this.selectedUnit == null ? 0 : this.selectedUnit.getSimulationUnit().getHandleId();
		state.questsButtonFlashing = ButtonFlash.isRunning(this.questButtonFlashTime);
		final CUnit chosenHero = this.arenaChosenHero;
		state.arenaHeroHandleId = chosenHero == null ? 0 : chosenHero.getHandleId();
		final CUnit target = arenaLockUnit(this.arenaLock.target(), this.arenaLock.targetSerial());
		state.arenaTargetHandleId = target == null ? 0 : target.getHandleId();
		state.selectedQuest = this.questDialog.getSelected();
		state.minimapPings = this.minimapPanel.capturePings();
	}

	void restoreChoices(final SavedInterfaceState state) {
		this.questDialog.setSelected(state.selectedQuest);
		if (state.minimapPings != null) {
			this.minimapPanel.restorePings(state.minimapPings);
		}
		if (state.questsButtonFlashing) {
			this.questButtonFlashTime = 0;
		}
		final CSimulation game = this.war3MapViewer.simulation;
		if (state.arenaHeroHandleId != 0) {
			this.arenaChosenHero = game.getUnit(state.arenaHeroHandleId);
		}
		final CUnit target = state.arenaTargetHandleId == 0 ? null : game.getUnit(state.arenaTargetHandleId);
		if (target != null) {
			// The unit's serial is another one after a load.
			this.arenaLock.attacked(target.getHandleId(), target.getCreationSerial());
		}
		runSimulationDriven(() -> restoreSelection(state.selectedUnitHandleIds, state.selectionLeadHandleId));
	}

	void captureMusic(final SavedInterfaceState state) {
		state.mapMusic = this.mapMusicField;
		state.mapMusicRandom = this.mapMusicRandom;
		state.mapMusicIndex = this.mapMusicIndex;
		state.playingMusic = this.playingMusicField;
		state.musicVolume = this.musicVolume;
		state.musicStopped = this.musicPlayer.isStopped();
	}

	void captureMusicPlace(final SavedInterfaceState state) {
		state.musicPlace = this.musicPlayer.getPlace();
	}

	/** After the music itself, which may be a list to pick any track of. */
	void restoreMusicPlace(final SavedInterfaceState state) {
		if (state.musicPlace != null) {
			this.musicPlayer.goOnFrom(state.musicPlace);
		}
	}

	void restoreMusic(final SavedInterfaceState state) {
		setMusicVolume(state.musicVolume);
		if (state.mapMusic != null) {
			setMapMusic(state.mapMusic, state.mapMusicRandom, state.mapMusicIndex);
		}
		if (state.playingMusic != null) {
			playMusic(state.playingMusic, true, 0);
		}
		if (state.musicStopped) {
			// Only music that plays can be stopped; a resume then has something to go on with.
			if (state.playingMusic == null) {
				playMapMusic();
			}
			stopMusic(false);
		}
	}

	private static int[] handleIdsOf(final List<RenderUnit> units) {
		final int[] handleIds = new int[units.size()];
		for (int i = 0; i < handleIds.length; i++) {
			handleIds[i] = units.get(i).getSimulationUnit().getHandleId();
		}
		return handleIds;
	}

	private List<RenderUnit> unitsOf(final int[] handleIds) {
		return unitsOf(handleIds, this::renderPeerOf, unit -> true);
	}

	private RenderUnit renderPeerOf(final int handleId) {
		final CUnit unit = this.war3MapViewer.simulation.getUnit(handleId);
		return unit == null ? null : this.war3MapViewer.getRenderPeer(unit);
	}

	/** The units of the handles in their order, without those that are gone or not wanted. */
	static <U> List<U> unitsOf(final int[] handleIds, final IntFunction<U> unitOf, final Predicate<U> wanted) {
		final List<U> units = new ArrayList<>();
		if (handleIds != null) {
			for (final int handleId : handleIds) {
				final U unit = unitOf.apply(handleId);
				if ((unit != null) && wanted.test(unit)) {
					units.add(unit);
				}
			}
		}
		return units;
	}

	private boolean selectionSilent;

	/** Whether the selection being made is a loaded game's own, which no unit answers. */
	boolean isSelectionSilent() {
		return this.selectionSilent;
	}

	private void restoreSelection(final int[] handleIds, final int leadHandleId) {
		this.selectionSilent = true;
		try {
			selectUnitsWithCircles(
					unitsOf(handleIds, this::renderPeerOf, unit -> !unit.getSimulationUnit().isDead()));
			for (final RenderUnit unit : this.selectedUnits) {
				if ((unit != this.selectedUnit) && (unit.getSimulationUnit().getHandleId() == leadHandleId)) {
					this.input.selectUnit(unit);
					break;
				}
			}
		}
		finally {
			this.selectionSilent = false;
		}
	}

	/**
	 * A selection that comes from the game's state rather than a click or a command: the interface's selection and the
	 * world's selection circles, as selecting by hand or from a script makes both.
	 */
	private void selectUnitsWithCircles(final List<RenderUnit> units) {
		this.input.selectUnits(units);
		this.war3MapViewer.doSelectUnit(new ArrayList<RenderWidget>(this.selectedUnits));
	}

	@Override
	public void restoreInterfaceState(final SavedInterfaceState state) {
		this.localPlayer.addStateListener(this);
		this.messages.watchSharedControl();
		this.menus.goldChanged();
		this.menus.lumberChanged();
		this.menus.foodChanged();
		this.menus.upkeepChanged();
		if (state.cameraBounds != null) {
			this.cameraManager.setCameraBounds(new Rectangle(state.cameraBounds[0], state.cameraBounds[1],
					state.cameraBounds[2], state.cameraBounds[3]));
		}
		restoreMusic(state);
		restoreMusicPlace(state);
		this.messages.restoreMessages(state);
		if (state.leaderboard != null) {
			setLeaderboard(state.leaderboard);
		}
		this.multiboard.restoreSwitchedBoard(state.switchedMultiboard);
		this.cinematics.forceCinematicSubtitles(state.subtitlesForced);
		this.cinematics.hideCinematicPanels(state.cinematicPanelsHidden);
		this.cinematics.showInterface(state.interfaceShown, 0f);
		this.cinematics.enableUserUI(state.userUIEnabled);
		this.cinematics.restoreScene(state);
		if (state.cineFilter != null) {
			this.cineFilter.restore(state.cineFilterTexture, state.cineFilter);
		}
		this.selectionOff = state.selectionOff;
		this.minimapPanel.restoreFilters(state);
		if (state.timerDialogs != null) {
			for (final CTimerDialog dialog : state.timerDialogs) {
				final UIFrame previous = enterBoardLayer();
				final UIFrame frame;
				try {
					frame = this.rootFrame.createFrame("TimerDialog", this.rootFrame, 0, 0);
				}
				finally {
					leaveBoardLayer(previous);
				}
				dialog.attachFrames(this.rootFrame, frame,
						(StringFrame) this.rootFrame.getFrameByName("TimerDialogValue", 0),
						(StringFrame) this.rootFrame.getFrameByName("TimerDialogTitle", 0));
				this.timerDialogs.add(dialog);
			}
		}
		if (state.scriptDialogs != null) {
			final List<CScriptDialog> byShownOrder = new ArrayList<>(state.scriptDialogs);
			byShownOrder.sort(Comparator.comparingInt(CScriptDialog::getShownOrder));
			final CScriptDialog lastShown = CScriptDialog.shownLast(state.scriptDialogs);
			for (final CScriptDialog dialog : byShownOrder) {
				dialog.setShownOrder(++this.lastScriptDialogShown);
			}
			this.pausingScriptDialog = lastShown;
			for (final CScriptDialog dialog : state.scriptDialogs) {
				final String title = dialog.getTitle();
				final boolean visible = dialog == lastShown;
				final boolean titleLost = dialog.isTitleLost();
				final boolean titleApplied = dialog.isTitleApplied();
				final List<CScriptDialogButton> buttons = new ArrayList<>(dialog.getButtons());
				this.messages.clearDialog(dialog);
				if (title != null) {
					this.messages.setScriptDialogTitle(dialog, title);
				}
				for (final CScriptDialogButton button : buttons) {
					this.messages.attachScriptDialogButton(dialog, button);
					if (button.isQuitButton()) {
						final boolean toScoreScreen = button.isQuitToScoreScreen();
						button.setQuitAction(toScoreScreen, () -> quitByButton(toScoreScreen));
					}
				}
				dialog.setVisible(visible);
				if (visible) {
					this.rootFrame.setFrontFrame(dialog.getScriptDialogFrame());
				}
				if (titleLost) {
					dialog.loseTitle(this.rootFrame, this.uiViewport);
				}
				dialog.setTitleApplied(titleApplied);
			}
		}
		if (state.camera != null) {
			this.cameraManager.restore(state.camera, this::renderPeerOf, this.war3MapViewer::loadModelMdx);
			final LocalUiLink link = this.war3MapViewer.localUiLink();
			if (link != null) {
				link.cameraRestored(state.camera.isShaking());
			}
		}
		else if (state.cameraFields != null) {
			final CCameraField[] cameraFields = CCameraField.values();
			for (int i = 0; i < cameraFields.length; i++) {
				final CCameraField field = cameraFields[i];
				if (Math.abs(this.cameraManager.getField(field) - state.cameraFields[i]) < 0.0001f) {
					continue;
				}
				// The camera reports angles in radians but is set in degrees.
				final boolean angle = (field == CCameraField.ANGLE_OF_ATTACK) || (field == CCameraField.ROTATION)
						|| (field == CCameraField.FIELD_OF_VIEW) || (field == CCameraField.ROLL);
				this.cameraManager.setField(field,
						angle ? (float) Math.toDegrees(state.cameraFields[i]) : state.cameraFields[i], 0);
			}
		}
		if (state.camera == null) {
			this.cameraManager.target.x = state.cameraX;
			this.cameraManager.target.y = state.cameraY;
		}
		if (state.controlGroupHandleIds != null) {
			for (int i = 0; (i < state.controlGroupHandleIds.length) && (i < this.controlGroups.size()); i++) {
				this.controlGroups.set(i, unitsOf(state.controlGroupHandleIds[i]));
			}
		}
		this.cinematics.enableUserControl(state.userControlEnabled);
		restoreChoices(state);
	}

	private String savedReplayName() {
		String map = this.war3MapViewer.getMapFileName().replace('\\', '/');
		map = map.substring(map.lastIndexOf('/') + 1);
		final int dot = map.lastIndexOf('.');
		if (dot > 0) {
			map = map.substring(0, dot);
		}
		return CSaveStorage.safeName(map + " " + new SimpleDateFormat("yyyy-MM-dd HH.mm.ss", Locale.ROOT).format(new Date()));
	}

	/**
	 * Set when what started the game shows its result on its own page, as a launcher does after a campaign mission:
	 * the game then ends without its score screen.
	 */
	public void setReforgedSkin(final boolean reforgedSkin) {
		this.reforgedSkin = reforgedSkin;
	}

	/**
	 * A chat line a recorded player sent, shown when the player whose view the replay shows would have got it: all
	 * players' lines with All Players, else those to everyone, to that player or to the allies of the sender.
	 */
	private void replayChat(final int senderIndex, final int recipient, final int recipientPlayerIndex,
			final String message) {
		if (this.war3MapViewer.isFastForwarding() || (recipient < 0) || (recipient >= MeleeChat.Recipient.values().length)
				|| (this.chat == null)) {
			return;
		}
		final MeleeChat.Recipient kind = MeleeChat.Recipient.values()[recipient];
		final int vision = this.war3MapViewer.getReplayVisionPlayer();
		final CPlayer sender = this.war3MapViewer.simulation.getPlayer(senderIndex);
		boolean shown = vision == War3MapViewer.REPLAY_VISION_ALL_PLAYERS;
		if (!shown) {
			switch (kind) {
			case ALL:
			case OBSERVERS:
				shown = true;
				break;
			case ALLIES:
				shown = (senderIndex == vision) || sender.hasAlliance(vision, CAllianceType.PASSIVE);
				break;
			default:
				shown = (senderIndex == vision) || (recipientPlayerIndex == vision);
				break;
			}
		}
		if (shown) {
			this.chat.showReceived(sender, kind, message);
		}
	}

	/**
	 * A line another player of a LAN game sent, shown to this player when it was meant for them: to everyone, to
	 * their allies, or to them alone.
	 */
	private void receivedChat(final int senderIndex, final int recipient, final int recipientPlayerIndex,
			final String message) {
		final War3MapViewer viewer = this.war3MapViewer;
		final int local = viewer.getLocalPlayerIndex();
		final boolean back = (senderIndex == local) && (this.chat != null) && this.chat.comesBack(message);
		if (!viewer.isLanGame() || (viewer.isFastForwarding() && !back)
				|| (recipient < 0) || (recipient >= MeleeChat.Recipient.values().length)) {
			return;
		}
		Log.warn("LAN: chat line from " + viewer.simulation.getPlayer(senderIndex).getName() + ", shown "
				+ (this.chat != null));
		if (this.chat == null) {
			return;
		}
		final MeleeChat.Recipient kind = MeleeChat.Recipient.values()[recipient];
		final CPlayer sender = viewer.simulation.getPlayer(senderIndex);
		final boolean shown;
		switch (senderIndex == local ? MeleeChat.Recipient.ALL : kind) {
		case ALL:
			shown = true;
			break;
		case ALLIES:
			shown = sender.hasAlliance(local, CAllianceType.PASSIVE);
			break;
		case PLAYER:
			shown = recipientPlayerIndex == local;
			break;
		default:
			shown = false;
			break;
		}
		if (shown) {
			this.chat.showReceived(sender, kind, message);
		}
	}

	/** What the LAN game of this machine knows of the others, or null when this is not a LAN game. */
	LanPlay lanPlay() {
		return this.war3MapViewer.getGameTurnManager() instanceof LockstepTurnManager
				? ((LockstepTurnManager) this.war3MapViewer.getGameTurnManager()).play()
				: null;
	}

	public void setConfiguration(final DataTable configuration) {
		this.configuration = configuration;
	}

	public void setResultShownOutside(final boolean resultShownOutside) {
		this.resultShownOutside = resultShownOutside;
	}

	/**
	 * Whether a game's end leaves its result to the launcher: only a campaign mission has it, on the campaign's page;
	 * any other game, custom or loaded, shows the score screen here before it returns.
	 */
	static boolean resultShownByLauncher(final boolean launcherShowsResult, final int campaign) {
		return launcherShowsResult && (campaign >= 0);
	}

	/** The score screen's own music, from any piece of its list on and round again; whoever has not won hears defeat. */
	static void playScoreMusic(final MusicPlayer player, final Predicate<String> hasSkinField,
			final UnaryOperator<String> skinField, final CPlayerGameResult result, final int gameVersion) {
		final String key = result == CPlayerGameResult.VICTORY ? "VictoryMusic" : "DefeatMusic";
		final String versioned = key + "_V" + gameVersion;
		final String music = hasSkinField.test(versioned) ? skinField.apply(versioned)
				: hasSkinField.test(key) ? skinField.apply(key) : null;
		if (music != null) {
			player.playMusicEx(music, false, (int) (Math.random() * music.split(";").length), 0, -1);
		}
	}

	@Override
	public void endGame(final boolean showScoreScreen) {
		if (this.gameLeft || (showScoreScreen && this.scoreScreen.isVisible())) {
			return;
		}
		if (showScoreScreen
				&& !resultShownByLauncher(this.resultShownOutside, this.war3MapViewer.getCampaign())) {
			this.war3MapViewer.gameEnded();
			gameClosed();
			letGoOfInterface();
			this.cinematics.endForScoreScreen();
			this.war3MapViewer.setWorldHidden(true);
			final ReplaySession replay = this.war3MapViewer.getReplaySession();
			if ((replay instanceof ReplayRecording) && ((ReplayRecording) replay).isSaved()) {
				this.scoreScreen.setReplaySaver(() -> ((ReplayRecording) replay).saveAs(savedReplayName()) != null);
			}
			final boolean leftNetworkGame = this.war3MapViewer.isLanGame()
					&& (this.leftThroughMenu || this.quitByButton);
			if (leftNetworkGame) {
				this.scoreScreen.setLeftNetworkGame();
			}
			this.scoreScreen.show();
			if (this.gameLeft) {
				return;
			}
			playScoreMusic(this.musicPlayer, this.rootFrame::hasSkinField, this.rootFrame::getSkinField,
					MeleeScoreScreen.ownResult(this.localPlayer.getRemovedResult(), leftNetworkGame),
					this.war3MapViewer.getGameData().getGameVersion());
			this.cursorFrame.setVisible(true);
		}
		else {
			quitMission();
		}
	}

	/** A line being written ends with the game, and the on-screen keyboard with it. */
	private void endTyping() {
		this.chat.closeEntry();
		this.menus.setMenuFocus(null);
		takeScriptFocus(null);
	}

	/** Whatever the player was in the middle of ends with the game: only the score screen has the input after it. */
	private void letGoOfInterface() {
		if (this.layoutEditor != null) {
			this.layoutEditor.end();
		}
		endTyping();
		this.minimapSignalTargeting = false;
		this.commands.setDraggingItem(null);
		this.cinematics.enableUserControl(false);
	}

	@Override
	public void destroyDialog(final CScriptDialog dialog) {
		this.messages.destroyDialog(dialog);
	}

	@Override
	public void displayScriptDialog(final CScriptDialog dialog, final boolean flag) {
		this.messages.displayScriptDialog(dialog, flag);
	}

	@Override
	public void setScriptDialogTitle(final CScriptDialog dialog, final String text) {
		this.messages.setScriptDialogTitle(dialog, text);
	}

	/**
	 * A dialog on the screen stops a single player game, but not at once: the game goes on for a few steps first. Every
	 * dialog's part in it is in the simulation's steps, so a replay needs no stop of its own (the click that ends it is
	 * in its record at the step it came at), and a network game, where only some of the machines show a dialog, never
	 * stops.
	 */
	boolean isScriptDialogPause() {
		final CScriptDialog dialog = this.pausingScriptDialog;
		return (dialog != null) && dialog.isVisible() && !this.war3MapViewer.isLanGame()
				&& !this.war3MapViewer.isReplayPlayback() && !localPlayerLeft()
				&& (this.war3MapViewer.simulation.getGameTurnTick() >= (dialog.getShownTick()
						+ SCRIPT_DIALOG_PAUSE_STEPS));
	}

	private static final int LEAVE_WAIT_FRAMES = 300;
	private int leaveWaitFrames = -1;
	private boolean leftThroughMenu;
	private boolean quitByButton;

	@Override
	public void quitByButton(final boolean showScoreScreen) {
		this.quitByButton = true;
		endGame(showScoreScreen);
	}

	/**
	 * Leaving through the game menu is a command, applied in a simulation step (with the simulation on its own thread,
	 * a later one than the click); the score screen takes the local player's result when it opens, so it opens once
	 * the leave has happened.
	 */
	void endGameAfterLeave() {
		this.leftThroughMenu = true;
		this.leaveWaitFrames = 0;
	}

	/**
	 * A player of a LAN game closes its link as it leaves, so the turn with its leaving never comes back to it: there
	 * is nothing to wait for.
	 */
	static boolean opensAfterLeave(final boolean lanGame, final boolean left, final int waitedFrames) {
		return lanGame || left || (waitedFrames >= LEAVE_WAIT_FRAMES);
	}

	private void showScoreScreenAfterLeave() {
		if (this.leaveWaitFrames < 0) {
			return;
		}
		final boolean[] left = new boolean[1];
		this.war3MapViewer.whileSimulationHeld(() -> left[0] = localPlayerLeft());
		if (opensAfterLeave(this.war3MapViewer.isLanGame(), left[0], ++this.leaveWaitFrames)) {
			this.leaveWaitFrames = -1;
			endGame(true);
		}
	}

	/** A player who has lost or left no longer stops the game with a dialog (the defeat dialog of a melee game). */
	private boolean localPlayerLeft() {
		return this.war3MapViewer.simulation.getPlayer(this.war3MapViewer.getLocalPlayerIndex())
				.getRemovedResult() != null;
	}

	@Override
	public void clearDialog(final CScriptDialog dialog) {
		this.messages.clearDialog(dialog);
	}

	@Override
	public void removedUnit(final CUnit whichUnit) {
		afterSimulation(() -> runSimulationDriven(() -> deselectRemovedUnit(whichUnit)));
	}

	@Override
	public void hiddenByScript(final CUnit whichUnit) {
		removedUnit(whichUnit);
	}

	// By the selected peers' units, not the peer of the removed one: when this runs a frame after the removal that peer
	// may be gone already, and its handle may name a unit made since.
	private void deselectRemovedUnit(final CUnit removed) {
		if (this.selectedUnits != null) {
			for (final RenderUnit selected : this.selectedUnits) {
				if (selected.getSimulationUnit() == removed) {
					final List<RenderUnit> newSelectedUnits = new ArrayList<>(this.selectedUnits);
					newSelectedUnits.remove(selected);
					selectUnitsWithCircles(newSelectedUnits);
					return;
				}
			}
		}
		if ((this.selectedUnit != null) && (this.selectedUnit.getSimulationUnit() == removed)) {
			this.input.selectUnit(null);
		}
	}

	@Override
	public void removedItem(final CItem whichItem) {
		this.input.dropGoneWidgetSelection();
	}

	@Override
	public void onHide() {
		this.timeIndicator.setVisible(false);
		this.cursorFrame.setVisible(false);
		this.showing = false;
	}

	@Override
	public void onShow() {
		this.timeIndicator.setVisible(true);
		this.cursorFrame.setVisible(true);
		this.showing = true;
	}

	@Override
	public void showInterface(final boolean show, final float fadeDuration) {
		this.cinematics.showInterface(show, fadeDuration);
	}

	@Override
	public void originFramesShown() {
		this.cinematics.restoreInterfaceVisibility();
	}

	@Override
	public void enableUserUI(final boolean enable) {
		this.cinematics.enableUserUI(enable);
	}

	@Override
	public CineFilter getCineFilter() {
		return this.cinematics.getCineFilter();
	}

	@Override
	public void setCinematicScene(final int portraitUnitId, final CPlayerColor color, final String speakerTitle,
			final String text, final float sceneDuration, final float voiceoverDuration) {
		this.cinematics.setCinematicScene(portraitUnitId, color, speakerTitle, text, sceneDuration, voiceoverDuration);
	}

	@Override
	public void dialogueSoundStarted(final String soundPath) {
		lipSync().soundStarted(soundPath);
	}

	/** Lists the faces' animations of spoken lines while the map loads, which the first line did before. */
	public void prepareLipSync() {
		lipSync().prepare();
	}

	/** The most kinds of unit whose first selection is read ahead. */
	private static final int WARM_SELECTION_KINDS = 8;
	/** The most time the read-ahead takes, so that it never lengthens a game's start by more than a few percent. */
	private static final long WARM_SELECTION_BUDGET_NANOS = 600_000_000L;

	/** Draws nothing; it only notes the sub menus the card offers (the build menu, a hero's skills, a spell book). */
	static final class CardMenus implements CommandButtonListener {
		private final Set<Integer> orderIds = new LinkedHashSet<>();

		/** Has each menu noted made too, as long as there is time. */
		void warm(final BooleanSupplier timeLeft, final IntConsumer menu) {
			for (final int orderId : this.orderIds) {
				if (!timeLeft.getAsBoolean()) {
					return;
				}
				menu.accept(orderId);
			}
		}

		@Override
		public void commandButton(final int buttonPositionX, final int buttonPositionY, final Texture icon,
				final int abilityHandleId, final int orderId, final int autoCastOrderId, final boolean active,
				final boolean autoCastActive, final boolean menuButton, final String tip, final String uberTip,
				final char hotkey, final int goldCost, final int lumberCost, final int foodCost, final int manaCost,
				final float cooldownRemaining, final float cooldownMax, final int numberOverlay) {
			// a disabled button names no order
			if (menuButton && (orderId != 0)) {
				this.orderIds.add(orderId);
			}
		}

		@Override
		public void buff(final Texture icon, final int level, final String tip, final String uberTip,
				final boolean positive, final boolean leveled) {
		}

		@Override
		public void timedLifeBar(final int level, final String toolTip, final float durationRemaining,
				final float durationMax) {
		}
	}

	/**
	 * The first tap on one of the player's units reads, in the frame of the tap, what a game otherwise reads only
	 * then: the icons of the unit's command card (read on first use to keep a game's load short), the bars over it
	 * and the top of its model. Reading them for one unit of each kind the player starts with, behind the loading
	 * screen, keeps the first taps of a game from stalling for a few hundred milliseconds. In the time left after
	 * that, the menus those cards open are read too.
	 */
	public void warmSelection() {
		this.war3MapViewer.whileSimulationHeld(this::warmSelectionUnits);
		for (final SimpleStatusBarFrame bar : this.hpBarFrames) {
			bar.setVisible(false);
		}
		this.hpBarFrameIndex = 0;
		this.heroBarIndex = 0;
		this.tooltips.hideUnusedHeroBars();
		this.tooltips.hideUnusedMineCounters();
		this.tooltips.hideUnusedLockMarker();
	}

	/** The height of ordinary floating text. */
	private static final float TEXT_TAG_WARM_HEIGHT = 0.024f;
	/** The most time the letters of the map's language take of a game's start. */
	private static final long LETTERS_BUDGET_NANOS = 400_000_000L;

	/**
	 * What the first floating text, the first hero, the first letters of the map's language and the first opening of the
	 * windows would each hold a frame up for, done behind the loading screen.
	 */
	public void prepareFirstUses() {
		final long start = System.nanoTime();
		// the glyphs are of one size, whatever the text's height
		this.rootFrame.textTagFont(TEXT_TAG_WARM_HEIGHT);
		this.tooltips.prepareLevelFonts(this.war3MapViewer.simulation.getGameplayConstants().getMaxHeroLevel());
		if (GameOptions.get().isGoldmineCounter()) {
			this.tooltips.prepareMineCounters();
		}
		this.questDialog.prepare();
		this.messageLog.prepare();
		this.chat.prepare();
		this.allianceDialog.prepare();
		this.gameMenu.prepare();
		this.rootFrame.prepareMapLetters(LETTERS_BUDGET_NANOS);
		PerfStats.setupPart("first uses of the interface", start);
	}

	private void warmSelectionUnits() {
		final long start = System.nanoTime();
		final BooleanSupplier timeLeft = () -> (System.nanoTime() - start) <= WARM_SELECTION_BUDGET_NANOS;
		final Set<War3ID> kinds = new HashSet<>();
		final Map<RenderUnit, CardMenus> menus = new LinkedHashMap<>();
		final int localPlayerIndex = this.war3MapViewer.getLocalPlayerIndex();
		for (final RenderWidget widget : this.war3MapViewer.widgets) {
			if (!(widget instanceof RenderUnit)) {
				continue;
			}
			final RenderUnit unit = (RenderUnit) widget;
			final CUnit simulationUnit = unit.getSimulationUnit();
			if ((simulationUnit.getPlayerIndex() != localPlayerIndex) || simulationUnit.isHidden()
					|| !kinds.add(simulationUnit.getTypeId())) {
				continue;
			}
			final CardMenus cardMenus = new CardMenus();
			warmCard(unit, 0, cardMenus, localPlayerIndex);
			if (menus.isEmpty()) {
				this.portrait.prepare(unit);
			}
			menus.put(unit, cardMenus);
			this.tooltips.positionUnitBars(unit);
			if ((kinds.size() >= WARM_SELECTION_KINDS) || !timeLeft.getAsBoolean()) {
				break;
			}
		}
		menus.forEach((unit, cardMenus) -> cardMenus.warm(timeLeft,
				orderId -> warmCard(unit, orderId, new CardMenus(), localPlayerIndex)));
	}

	private void warmCard(final RenderUnit unit, final int subMenuOrderId, final CardMenus listener,
			final int localPlayerIndex) {
		unit.populateCommandCard(this.war3MapViewer.simulation, this.rootFrame, listener,
				this.war3MapViewer.getAbilityDataUI(), subMenuOrderId, false, localPlayerIndex);
	}

	void endLipSync() {
		if (this.lipSync != null) {
			this.lipSync.dispose();
		}
	}

	PortraitLipSync lipSync() {
		if (this.lipSync == null) {
			this.lipSync = new PortraitLipSync(this.war3MapViewer.faceFxLibrary(), this.war3MapViewer.dataSource);
		}
		return this.lipSync;
	}

	@Override
	public void endCinematicScene() {
		this.cinematics.endCinematicScene();
	}

	@Override
	public void forceCinematicSubtitles(final boolean value) {
		this.cinematics.forceCinematicSubtitles(value);
	}

	@Override
	public void hideCinematicPanels(final boolean hide) {
		this.cinematics.hideCinematicPanels(hide);
	}

	public boolean getCreepCampFilterState() {
		return this.minimapPanel.isCreepCampsOn();
	}

	public void setCreepCampFilterState(final boolean shown) {
		this.minimapPanel.setCreepCampFilterState(shown);
	}

	public void enableMinimapFilterButtons(final boolean ally, final boolean creep) {
		this.minimapPanel.enableFilterButtons(ally, creep);
	}

	public void displayLoadDialog() {
		this.menus.displayLoadDialog();
	}

	public void enableSelect(final boolean state, final boolean ui) {
		setSelectionBits(SELECT_OFF, !state, SELECT_UI_OFF, !ui);
	}

	public void enableDragSelect(final boolean state, final boolean ui) {
		setSelectionBits(DRAG_SELECT_OFF, !state, DRAG_SELECT_UI_OFF, !ui);
	}

	public void enablePreSelect(final boolean state, final boolean ui) {
		setSelectionBits(PRE_SELECT_OFF, !state, PRE_SELECT_UI_OFF, !ui);
		if (!isSelectionOn(PRE_SELECT_UI_OFF)) {
			this.war3MapViewer.clearUnitMouseOverHighlight();
		}
	}

	private void setSelectionBits(final int stateBit, final boolean stateOff, final int uiBit, final boolean uiOff) {
		this.selectionOff = (this.selectionOff & ~(stateBit | uiBit)) | (stateOff ? stateBit : 0)
				| (uiOff ? uiBit : 0);
	}

	boolean isSelectionOn(final int offBit) {
		// BlzEnableSelections(false, ...) stops the player's click and box selection.
		if (((offBit & (SELECT_OFF | DRAG_SELECT_OFF)) != 0) && !this.war3MapViewer.scriptUiState.isSelectionEnabled()) {
			return false;
		}
		return (this.selectionOff & offBit) == 0;
	}

	@Override
	public void enableUserControl(final boolean value) {
		this.cinematics.enableUserControl(value);
	}
}
