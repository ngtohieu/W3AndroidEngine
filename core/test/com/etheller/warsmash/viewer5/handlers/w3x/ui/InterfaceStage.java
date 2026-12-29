package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Array;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.DynamicFontGeneratorHolder;
import com.etheller.warsmash.parsers.fdf.FontGeneratorHolder;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.Resource;
import com.etheller.warsmash.viewer5.SceneLightManager;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidgetFilterFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CTrackable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuestLog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

/**
 * The parts of the interface that show a map's boards, timers, dialogs and quests, on a screen of a given size without
 * a graphics card. The frame files are plain ones made for the tests; the places the engine gives itself are its own.
 */
public final class InterfaceStage implements AutoCloseable {
	public static final String ICON = "icon.blp";
	private static final String FRAMES = String.join("\n", //
			"Frame \"FRAME\" \"Multiboard\" {", //
			"  Frame \"GLUETEXTBUTTON\" \"MultiboardMinimizeButton\" { Width 0.024, Height 0.024,", //
			"    SetPoint TOPRIGHT, \"Multiboard\", TOPRIGHT, 0, 0, }", //
			"  Frame \"BACKDROP\" \"MultiboardTitleBackdrop\" { Height 0.024,", //
			"    Frame \"TEXT\" \"MultiboardTitle\" { FrameFont \"MasterFont\", 0.011, \"\", } }", //
			"  Frame \"BACKDROP\" \"MultiboardBackdrop\" {", //
			"    SetPoint TOPLEFT, \"MultiboardTitleBackdrop\", BOTTOMLEFT, 0, 0,", //
			"    SetPoint TOPRIGHT, \"MultiboardMinimizeButton\", BOTTOMRIGHT, 0, 0, }", //
			"  Frame \"FRAME\" \"MultiboardListContainer\" { }", //
			"}", //
			"Frame \"FRAME\" \"Leaderboard\" {", //
			"  Frame \"BACKDROP\" \"LeaderboardBackdrop\" { SetAllPoints,", //
			"    Frame \"TEXT\" \"LeaderboardTitle\" { FrameFont \"MasterFont\", 0.011, \"\",", //
			"      SetPoint TOPLEFT, \"LeaderboardBackdrop\", TOPLEFT, 0.02, -0.014, } }", //
			"}", //
			"Frame \"FRAME\" \"TimerDialog\" { Width 0.17, Height 0.028,", //
			"  Frame \"BACKDROP\" \"TimerDialogBackdrop\" { SetAllPoints, }", //
			"  Frame \"TEXT\" \"TimerDialogValue\" { FrameFont \"MasterFont\", 0.011, \"\",", //
			"    SetPoint RIGHT, \"TimerDialogBackdrop\", RIGHT, -0.01, 0, }", //
			"  Frame \"TEXT\" \"TimerDialogTitle\" { FrameFont \"MasterFont\", 0.011, \"\",", //
			"    SetPoint LEFT, \"TimerDialogBackdrop\", LEFT, 0.01, 0, }", //
			"}", //
			"Frame \"DIALOG\" \"ScriptDialog\" { Width 0.3, Height 0.1, DialogBackdrop \"ScriptDialogBackdrop\",", //
			"  Frame \"BACKDROP\" \"ScriptDialogBackdrop\" { }", //
			"  Frame \"TEXT\" \"ScriptDialogText\" { Width 0.25, FrameFont \"MasterFont\", 0.015, \"\",", //
			"    FontJustificationH JUSTIFYCENTER, SetPoint TOP, \"ScriptDialog\", TOP, 0, -0.03, }", //
			"}", //
			"Frame \"GLUETEXTBUTTON\" \"ScriptDialogButton\" { Width 0.24, Height 0.034,", //
			"  ButtonText \"ScriptDialogButtonText\",", //
			"  Frame \"TEXT\" \"ScriptDialogButtonText\" { FrameFont \"MasterFont\", 0.013, \"\",", //
			"    FontColor 0.99 0.827 0.0705 1.0, FontHighlightColor 1.0 1.0 1.0 1.0, } }", //
			"Frame \"FRAME\" \"QuestDialog\" { Width 0.48, Height 0.46,", //
			"  Frame \"BACKDROP\" \"QuestBackdrop\" { SetAllPoints, }", //
			"  Frame \"TEXT\" \"QuestTitleValue\" { FrameFont \"MasterFont\", 0.011, \"\", }", //
			"  Frame \"TEXT\" \"QuestSubtitleValue\" { FrameFont \"MasterFont\", 0.011, \"\", }", //
			"  Frame \"FRAME\" \"QuestMainContainer\" { Width 0.2, Height 0.105,", //
			"    SetPoint TOPLEFT, \"QuestDialog\", TOPLEFT, 0.02, -0.06, }", //
			"  Frame \"FRAME\" \"QuestOptionalContainer\" { Width 0.2, Height 0.105,", //
			"    SetPoint TOPLEFT, \"QuestDialog\", TOPLEFT, 0.25, -0.06, }", //
			"  Frame \"TEXT\" \"QuestDetailsTitle\" { FrameFont \"MasterFont\", 0.011, \"\",", //
			"    SetPoint TOPLEFT, \"QuestDialog\", TOPLEFT, 0.02, -0.19, }", //
			"  Frame \"FRAME\" \"QuestItemListContainer\" { Width 0.41, Height 0.052,", //
			"    SetPoint TOPLEFT, \"QuestDialog\", TOPLEFT, 0.02, -0.21, }", //
			"  Frame \"BACKDROP\" \"QuestDisplayBackdrop\" { Width 0.44, Height 0.14,", //
			"    SetPoint TOPLEFT, \"QuestDialog\", TOPLEFT, 0.02, -0.28,", //
			"    Frame \"TEXTAREA\" \"QuestDisplay\" { TextAreaLineHeight 0.013, TextAreaMaxLines 128,", //
			"      SetPoint TOPLEFT, \"QuestDisplayBackdrop\", TOPLEFT, 0.01, -0.01,", //
			"      TextAreaScrollBar \"QuestDisplayBar\", Frame \"SCROLLBAR\" \"QuestDisplayBar\" { Width 0.012, } } }", //
			"  Frame \"GLUETEXTBUTTON\" \"QuestAcceptButton\" { Width 0.1, Height 0.03,", //
			"    SetPoint BOTTOM, \"QuestDialog\", BOTTOM, 0, 0.01, }", //
			"}", //
			"Frame \"SCROLLBAR\" \"QuestMainListScrollBar\" { Width 0.012, Height 0.1, }", //
			"Frame \"SCROLLBAR\" \"QuestOptionalListScrollBar\" { Width 0.012, Height 0.1, }", //
			"Frame \"SCROLLBAR\" \"QuestItemListScrollBar\" { Width 0.012, Height 0.052, }", //
			"Frame \"FRAME\" \"QuestItemListItem\" { Height 0.013,", //
			"  Frame \"TEXT\" \"QuestItemListItemTitle\" { FrameFont \"MasterFont\", 0.011, \"\",", //
			"    FontDisabledColor 0.5 0.5 0.5 1.0, } }", //
			"Frame \"FRAME\" \"QuestListItem\" { Height 0.035,", //
			"  Frame \"BACKDROP\" \"QuestListItemIconContainer\" { Width 0.035, Height 0.035, }", //
			"  Frame \"BUTTON\" \"QuestListItemButton\" { Width 0.165, Height 0.033, }", //
			"  Frame \"TEXT\" \"QuestListItemComplete\" { FrameFont \"MasterFont\", 0.009, \"\", }", //
			"  Frame \"TEXT\" \"QuestListItemTitle\" { FrameFont \"MasterFont\", 0.011, \"\", } }", //
			"Frame \"BACKDROP\" \"QuestButtonBackdropTemplate\" { }", //
			"Frame \"BACKDROP\" \"QuestButtonPushedBackdropTemplate\" { }", //
			"Frame \"BACKDROP\" \"QuestButtonDisabledPushedBackdropTemplate\" { }", //
			"Frame \"HIGHLIGHT\" \"QuestButtonMouseOverHighlightTemplate\" { }", //
			"");

	public final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
	public final GameUI root = TestObjects.allocate(GameUI.class);
	public final CSimulation simulation = TestObjects.allocate(CSimulation.class);
	public final War3MapViewer viewer = TestObjects.allocate(Viewer.class);
	public final HudViewport viewport = new HudViewport(1600, 1200, new OrthographicCamera() {
		@Override
		public void update(final boolean updateFrustum) {
			// its matrices need the native library; the places of the frames do not need them
		}
	});
	final MeleeUIMessages messages = new MeleeUIMessages(this.ui);
	final MeleeUIMultiboard multiboard = new MeleeUIMultiboard(this.ui);
	final List<CTimerDialog> timerDialogs = new ArrayList<>();
	final List<CScriptDialog> scriptDialogs = new ArrayList<>();
	private final Graphics graphicsBefore = Gdx.graphics;
	private final GL20 glBefore = Gdx.gl;

	public InterfaceStage(final int screenWidth, final int screenHeight, final float interfaceSize) {
		this(screenWidth, screenHeight, interfaceSize, "", new Element("skin", null));
	}

	/**
	 * @param moreFrames frame definitions beside the stage's own
	 * @param skin what the names of the interface's pictures and models stand for
	 */
	InterfaceStage(final int screenWidth, final int screenHeight, final float interfaceSize, final String moreFrames,
			final Element skin) {
		Gdx.graphics = nothing(Graphics.class);
		Gdx.gl = nothing(GL20.class);
		this.viewport.setRequestedScale(interfaceSize);
		this.viewport.update(screenWidth, screenHeight, false);
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		try {
			GameUI.readTOCFile(files(moreFrames), templates, "stage.toc");
		}
		catch (final IOException exc) {
			throw new IllegalStateException(exc);
		}
		final Letters letters = new Letters();
		final HashMap<String, Texture> textures = new HashMap<>();
		final Texture icon = TestObjects.allocate(Texture.class);
		TestObjects.set(icon, "data", nothing(TextureData.class));
		textures.put(ICON, icon);
		TestObjects.set(this.root, "renderBounds", new Rectangle());
		TestObjects.set(this.root, "childFrames", new ArrayList<>());
		TestObjects.set(this.root, "visible", true);
		TestObjects.set(this.root, "glyphLayout", new GlyphLayout());
		TestObjects.set(this.root, "viewport", this.viewport);
		TestObjects.set(this.root, "fontParam", new FreeTypeFontParameter());
		TestObjects.set(this.root, "fontGenerator", letters);
		TestObjects.set(this.root, "dynamicFontGeneratorHolder", new DynamicFontGeneratorHolder(null, null) {
			@Override
			public FontGeneratorHolder getFontGenerator(final String font) {
				return letters;
			}
		});
		TestObjects.set(this.root, "dataSource", files(moreFrames));
		TestObjects.set(this.root, "skin", skin);
		TestObjects.set(this.root, "templates", templates);
		TestObjects.set(this.root, "nameToFrame", new HashMap<>());
		TestObjects.set(this.root, "namedByContext", new HashMap<>());
		TestObjects.set(this.root, "nameStamps", new ConcurrentHashMap<>());
		TestObjects.set(this.root, "pathToTexture", textures);
		TestObjects.set(this.root, "fileToTexture", new HashMap<>());
		TestObjects.set(this.root, "missingTextures", new HashMap<>());
		TestObjects.set(this.root, "focusableFrames", new ArrayList<>());
		this.root.updateRootBounds();
		TestObjects.set(this.simulation, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.simulation, "questLog", new CQuestLog());
		TestObjects.set(this.viewer, "gameUI", this.root);
		((Viewer) this.viewer).done = new ArrayList<>();
		((Viewer) this.viewer).things = new LinkedHashMap<>();
		((Viewer) this.viewer).chosen = new ArrayList<>();
		((Viewer) this.viewer).lit = new ArrayList<>();
		this.viewer.simulation = this.simulation;
		TestObjects.set(this.ui, "heatRelief", new HeatRelief(null));
		TestObjects.set(this.ui, "rootFrame", this.root);
		TestObjects.set(this.ui, "uiViewport", this.viewport);
		TestObjects.set(this.ui, "war3MapViewer", this.viewer);
		TestObjects.set(this.ui, "cinematics", new MeleeUICinematics(this.ui));
		TestObjects.set(this.ui, "messages", this.messages);
		TestObjects.set(this.ui, "multiboard", this.multiboard);
		TestObjects.set(this.ui, "groups", new MeleeUIControlGroups(this.ui));
		TestObjects.set(this.ui, "heroPanels", new HeroPanels(this.ui));
		TestObjects.set(this.ui, "teamResources", new MeleeUITeamResources(this.ui));
		TestObjects.set(this.ui, "timerDialogs", this.timerDialogs);
		TestObjects.set(this.ui, "timerDialogSlots", new HashMap<>());
		TestObjects.set(this.ui, "scriptDialogs", this.scriptDialogs);
		final MeleeUIMenus menus = TestObjects.allocate(MeleeUIMenus.class);
		TestObjects.set(menus, "ui", this.ui);
		TestObjects.set(this.ui, "menus", menus);
		TestObjects.set(this.ui, "questButtonFlashTime", -1f);
	}

	/** The log of the quests, which has frames of its own from here on. */
	public MeleeQuestDialog questDialog() {
		if (this.ui.questDialog == null) {
			TestObjects.set(this.root, "skin", undiscoveredIcon());
			this.ui.questDialog = new MeleeQuestDialog(this.root, this.viewport, this.simulation.getQuestLog(),
					Runnable::run);
		}
		return this.ui.questDialog;
	}

	private static Element undiscoveredIcon() {
		final Element skin = new Element("skin", null);
		skin.setField("UndiscoveredQuestIcon", ICON);
		return skin;
	}

	public boolean isQuestButtonFlashing() {
		return this.ui.questButtonFlashTime >= 0;
	}

	/** Whether a dialog on the screen stops a single player game some steps after it came up. */
	public boolean isStoppedByDialog() {
		TestObjects.set(this.simulation, "gameTurnTick", this.simulation.getGameTurnTick() + 1000);
		return this.ui.isScriptDialogPause();
	}

	/** One frame of the interface, as far as these parts take part in it. */
	public void frame() {
		this.multiboard.update(this.simulation.getShownMultiboard());
		this.messages.updateLeaderboard();
		this.messages.layoutTimerDialogs();
		if (this.ui.questDialog != null) {
			this.ui.questDialog.update();
		}
	}

	/** The part of the interface's units that is on the screen. */
	public Rectangle screen() {
		final float width = this.viewport.getWorldWidth();
		return new Rectangle((this.viewport.getMinWorldWidth() - width) / 2, 0, width, this.viewport.getWorldHeight());
	}

	@Override
	public void close() {
		Gdx.graphics = this.graphicsBefore;
		Gdx.gl = this.glBefore;
		((FontGeneratorHolder) TestObjects.get(this.root, "fontGenerator")).dispose();
	}

	static <T> T nothing(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, arguments) -> {
					final Class<?> result = method.getReturnType();
					return result == int.class ? (Object) 0
							: result == float.class ? (Object) 0f : result == boolean.class ? (Object) false : null;
				}));
	}

	private static DataSource files(final String moreFrames) {
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[] { DataSource.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("getResourceAsStream")) {
						final String text = "stage.toc".equals(arguments[0]) ? "stage.fdf"
								: "stage.fdf".equals(arguments[0]) ? FRAMES + moreFrames : null;
						return text == null ? null : new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
					}
					if (method.getName().equals("has")) {
						return "stage.fdf".equals(arguments[0]);
					}
					return method.getReturnType() == boolean.class ? (Object) false
							: method.getReturnType() == int.class ? (Object) 0 : null;
				});
	}

	/** Shows no world and knows no models, so a frame that has one stands without it. */
	static final class Viewer extends War3MapViewer {
		/** What the interface has done in the world, in order; a look at what is under the pointer is not in it. */
		List<String> done;
		/** What stands in the world, each at the window pixel (y up) it is seen at, which is its world point too. */
		Map<RenderWidget, Vector2> things;
		/** What was selected last, as the world shows it. */
		List<RenderWidget> chosen;
		/** What has the circle of the pointer over it. */
		List<RenderWidget> lit;

		private Viewer() {
			super(null, null, null, null);
		}

		@Override
		public Resource load(final String src, final PathSolver pathSolver, final Object solverParams) {
			return null;
		}

		@Override
		public SceneLightManager createPortraitLightManager() {
			return nothing(SceneLightManager.class);
		}

		@Override
		public void setReplayVision(final int playerIndex, final boolean fogShown) {
		}

		@Override
		public boolean getClickLocation(final Vector3 out, final int screenX, final int screenY,
				final boolean intersectWithWater, final boolean pushResultZAboveWater) {
			this.done.add("point " + screenX + "," + screenY);
			out.set(screenX, screenY, 0);
			return true;
		}

		@Override
		public boolean getClickLocationOnZPlane(final Vector3 out, final int screenX, final int screenY,
				final float worldZ) {
			out.set(screenX, screenY, worldZ);
			return true;
		}

		/** The thing at the point; the game's own picking, by its models, is not needed to tell what a press does. */
		private RenderWidget thing(final float x, final float y, final float reach, final CWidgetFilterFunction filter) {
			RenderWidget nearest = null;
			float nearestDistance = Float.MAX_VALUE;
			for (final Map.Entry<RenderWidget, Vector2> thing : this.things.entrySet()) {
				final float distance = thing.getValue().dst(x, y);
				if ((distance <= reach) && (distance < nearestDistance)
						&& filter.call(thing.getKey().getSimulationWidget())) {
					nearest = thing.getKey();
					nearestDistance = distance;
				}
			}
			return nearest;
		}

		@Override
		public RenderWidget rayPickUnit(final float x, final float y) {
			return rayPickUnit(x, y, CWidgetFilterFunction.ACCEPT_ALL);
		}

		@Override
		public RenderWidget rayPickUnit(final float x, final float y, final CWidgetFilterFunction filter) {
			return thing(x, y, 20, filter);
		}

		@Override
		public RenderWidget pickNearestTree(final float x, final float y, final float tolerancePx,
				final CWidgetFilterFunction filter) {
			return null;
		}

		@Override
		public RenderWidget pickNearestUnit(final float x, final float y, final float tolerancePx,
				final CWidgetFilterFunction filter) {
			return thing(x, y, 20 + tolerancePx, filter);
		}

		@Override
		public void enumPresentedUnitsInRect(final Rectangle rect, final Consumer<RenderUnit> callback) {
			for (final Map.Entry<RenderWidget, Vector2> thing : this.things.entrySet()) {
				if ((thing.getKey() instanceof RenderUnit) && rect.contains(thing.getValue())) {
					callback.accept((RenderUnit) thing.getKey());
				}
			}
		}

		@Override
		public void doSelectUnit(final List<RenderWidget> units) {
			this.chosen = new ArrayList<>(units);
		}

		@Override
		public void doUnselectUnit(final RenderWidget widget) {
			this.chosen.remove(widget);
		}

		@Override
		public void showUnitMouseOverHighlight(final RenderWidget unit) {
			this.lit.add(unit);
		}

		@Override
		public void clearUnitMouseOverHighlight(final RenderWidget unit) {
			this.lit.remove(unit);
		}

		@Override
		public void showConfirmation(final Vector3 position, final float red, final float green, final float blue) {
		}

		@Override
		public float getWalkableRenderHeight(final float x, final float y) {
			return 0;
		}

		@Override
		public void showTargetFeedback(final RenderWidget widget) {
		}

		@Override
		public CTrackable rayPickTrackable(final float x, final float y) {
			return null;
		}

		@Override
		public void clearUnitMouseOverHighlight() {
			this.lit.clear();
		}
	}

	/** Letters half as wide as their size, about what the game's font has. */
	private static final class Letters extends FontGeneratorHolder {
		/** Weak, as the engine lists every font maker until it is disposed, and not every stage is closed. */
		private final Map<BitmapFont, Integer> fonts = Collections.synchronizedMap(new WeakHashMap<>());
		private final Map<Integer, BitmapFont> bySize = new HashMap<>();

		Letters() {
			super("letters", null);
		}

		@Override
		public BitmapFont generateFont(final FreeTypeFontParameter parameter) {
			return this.bySize.computeIfAbsent(parameter.size, this::make);
		}

		private BitmapFont make(final int size) {
			final BitmapFont.BitmapFontData data = new BitmapFont.BitmapFontData() {
				/** Read once, as the glyphs of a real font are, so that a measured frame has only its own garbage. */
				private final Map<Character, BitmapFont.Glyph> known = new HashMap<>();

				@Override
				public BitmapFont.Glyph getGlyph(final char ch) {
					BitmapFont.Glyph glyph = this.known.get(ch);
					if (glyph == null) {
						glyph = make(ch);
						this.known.put(ch, glyph);
					}
					return glyph;
				}

				private BitmapFont.Glyph make(final char ch) {
					final BitmapFont.Glyph glyph = new BitmapFont.Glyph();
					glyph.id = ch;
					glyph.xadvance = size / 2;
					glyph.width = ch == ' ' ? 0 : size / 2;
					glyph.height = size;
					return glyph;
				}
			};
			data.lineHeight = size;
			data.capHeight = size * 0.7f;
			data.down = -size;
			final BitmapFont font = new BitmapFont(data, Array.with(new TextureRegion()), true);
			this.fonts.put(font, size);
			return font;
		}

		@Override
		public void dispose() {
			final List<?> live = (List<?>) TestObjects.get(this, "LIVE");
			synchronized (live) {
				live.remove(this);
			}
		}

		@Override
		public boolean made(final BitmapFont font) {
			return this.fonts.containsKey(font);
		}
	}
}
