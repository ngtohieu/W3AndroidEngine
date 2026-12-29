package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** The bars over the units of the world: where they stand, and what they cost while nothing on the screen changes. */
class WorldStatusBarsTest {
	private static final int UNITS = 60;
	private static final int HERO = 30;
	private static final float INSET = 3;

	private static final class SmallTexture extends Texture {
		private SmallTexture() {
			super((String) null);
		}

		@Override
		public int getWidth() {
			return 64;
		}

		@Override
		public int getHeight() {
			return 64;
		}
	}

	private final SimFrame frame = new SimFrame();
	private final List<RenderUnit> units = new ArrayList<>();
	private final List<SimpleStatusBarFrame> bars = new ArrayList<>();
	private Graphics graphicsBefore;
	private Object optionsBefore;
	private Camera camera;
	private MeleeUI ui;
	private GameUI root;
	private MeleeUITooltips tooltips;

	@BeforeEach
	void setUp() {
		this.graphicsBefore = Gdx.graphics;
		final GameOptions options = TestObjects.allocate(GameOptions.class);
		TestObjects.set(options, "values", new HashMap<>());
		this.optionsBefore = TestObjects.get(options, "current");
		TestObjects.set(options, "current", options);
		final Object width = 1000;
		final Object height = 100;
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Graphics.class },
				(proxy, method, args) -> method.getName().endsWith("Width") ? width : height);

		this.camera = TestObjects.allocate(Camera.class);
		TestObjects.set(this.camera, "rect", new Rectangle(0, 0, 1000, 100));
		TestObjects.set(this.camera, "viewProjectionMatrix", new Matrix4());
		final Scene scene = TestObjects.allocate(com.etheller.warsmash.viewer5.WorldScene.class);
		TestObjects.set(scene, "camera", this.camera);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "worldScene", scene);
		TestObjects.set(viewer, "presentation", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { PresentationClock.class }, (proxy, method, args) -> this.frame));

		this.root = TestObjects.allocate(GameUI.class);
		TestObjects.set(this.root, "renderBounds", new Rectangle(0, 0, 1000, 100));
		TestObjects.set(this.root, "visible", true);
		TestObjects.set(this.root, "childFrames", new ArrayList<>());
		TestObjects.set(this.root, "nameToFrame", new HashMap<>());
		TestObjects.set(this.root, "nameStamps", new HashMap<>());
		TestObjects.set(this.root, "namedByContext", new HashMap<>());
		final Element skin = new Element("skin", null);
		skin.setField("HeroFrameBackground", "gold");
		skin.setField("HeroFrameLevelBackground", "back");
		TestObjects.set(this.root, "skin", skin);
		final Map<String, Texture> textures = new HashMap<>();
		textures.put("SimpleHpBarConsole", TestObjects.allocate(SmallTexture.class));
		textures.put("Textures\\Black32.blp", TestObjects.allocate(SmallTexture.class));
		textures.put("gold", TestObjects.allocate(SmallTexture.class));
		textures.put("back", TestObjects.allocate(SmallTexture.class));
		TestObjects.set(this.root, "pathToTexture", textures);

		final ExtendViewport viewport = new ExtendViewport(1000, 100) {
			@Override
			public Vector2 unproject(final Vector2 screenCoords) {
				return screenCoords.set(screenCoords.x, 100 - screenCoords.y);
			}
		};
		this.ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(this.ui, "war3MapViewer", viewer);
		TestObjects.set(this.ui, "rootFrame", this.root);
		TestObjects.set(this.ui, "uiViewport", viewport);
		TestObjects.set(this.ui, "worldFrameFullScreen", true);
		TestObjects.set(this.ui, "unitView", new UnitFrameView(viewer));
		this.tooltips = new MeleeUITooltips(this.ui);

		final MdxModel model = TestObjects.allocate(MdxModel.class);
		TestObjects.set(model, "sequences", new ArrayList<>());
		final Map<MdxModel, Float> tops = new java.util.WeakHashMap<>();
		tops.put(model, 0.2f);
		TestObjects.set(this.tooltips, "modelTops", tops);
		for (final BitmapFont[] fonts : (BitmapFont[][]) TestObjects.get(this.tooltips, "levelFonts")) {
			Arrays.fill(fonts, TestObjects.allocate(BitmapFont.class));
		}
		final SimpleFrame layer = new SimpleFrame("bars", this.root);
		for (int i = 0; i < UNITS; i++) {
			this.units.add(unit(i, model));
			this.bars.add(new SimpleStatusBarFrame("health" + i, layer, true, true, INSET));
			this.bars.add(new SimpleStatusBarFrame("mana" + i, layer, true, true, INSET));
		}
	}

	private RenderUnit unit(final int index, final MdxModel model) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "handleId", index + 1);
		final int row = this.frame.units.addRow();
		this.frame.units.handle[row] = index + 1;
		this.frame.units.flags[row] = UnitFrameState.HAS_MANA | (index == HERO ? UnitFrameState.HERO_BAR : 0);
		this.frame.units.heroLevel[row] = 1;
		this.frame.units.hpFraction[row] = 0.75f;
		this.frame.units.manaFraction[row] = 0.5f;
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		TestObjects.set(instance, "model", model);
		TestObjects.set(instance, "worldScale", new Vector3(1, 1, 1));
		final RenderUnit render = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(render, "simulationUnit", unit);
		TestObjects.set(render, "instance", instance);
		TestObjects.set(render, "selectionScale", 256f);
		TestObjects.set(render, "location", new float[] { (index / (float) UNITS) - 0.5f, 0, 0 });
		return render;
	}

	@AfterEach
	void tearDown() {
		Gdx.graphics = this.graphicsBefore;
		TestObjects.set(TestObjects.allocate(GameOptions.class), "current", this.optionsBefore);
	}

	private Rectangle heroPart(final String name) {
		final Object bar = ((List<?>) TestObjects.get(this.tooltips, "heroBars")).get(0);
		return ((AbstractRenderableFrame) TestObjects.get(bar, name)).getRenderBounds();
	}

	private void frame() {
		this.ui.heroBarIndex = 0;
		this.tooltips.positionHeroBar(this.units.get(HERO));
		for (int i = 0; i < UNITS; i++) {
			this.tooltips.positionHealthBar(this.bars.get(2 * i), this.units.get(i), 1f);
			this.tooltips.positionManaBar(this.bars.get((2 * i) + 1), this.units.get(i), 1f);
		}
	}

	private static void assertBounds(final float x, final float y, final float width, final float height,
			final Rectangle bounds) {
		assertEquals(x, bounds.x, 0.01f);
		assertEquals(y, bounds.y, 0.01f);
		assertEquals(width, bounds.width, 0.01f);
		assertEquals(height, bounds.height, 0.01f);
	}

	private com.badlogic.gdx.graphics.Color barColor(final int bar) {
		return (com.badlogic.gdx.graphics.Color) TestObjects.get(this.bars.get(bar).getBarFrame(), "color");
	}

	@Test
	void aHeroHiddenByAScriptHasNoBar() {
		final RenderUnit hero = this.units.get(HERO);
		TestObjects.set(this.ui.war3MapViewer, "units", new ArrayList<>(Arrays.asList(hero)));
		TestObjects.set(this.ui, "dragSelectPreviewUnits", new java.util.HashSet<>());
		this.frame.units.flags[HERO] |= UnitFrameState.VISIBLE_TO_LOCAL | UnitFrameState.SELECTABLE;
		this.ui.heroBarIndex = 0;
		this.tooltips.showStatusBars(false);
		assertEquals(1, this.ui.heroBarIndex);

		this.frame.units.flags[HERO] |= UnitFrameState.HIDDEN;
		this.ui.heroBarIndex = 0;
		this.tooltips.showStatusBars(false);
		assertEquals(0, this.ui.heroBarIndex);
	}

	/** The bar, the name and the circle under the pointer go by this. */
	@Test
	void aUnitTouchedBeforeItWentAboardIsNotUnderThePointerAnyMore() {
		final RenderUnit passenger = this.units.get(0);
		this.frame.units.flags[0] |= UnitFrameState.VISIBLE_TO_LOCAL | UnitFrameState.SELECTABLE;
		final MeleeUIInput input = new MeleeUIInput(this.ui);
		assertTrue(input.isUnitSelectable(passenger));

		this.frame.units.flags[0] |= UnitFrameState.HIDDEN;
		assertFalse(input.isUnitSelectable(passenger));
	}

	@Test
	void teamColoredBarsTakeTheColourTheOwnerIsShownWithAndKeepTheLengthOfTheLife() {
		TestObjects.set(this.tooltips, "teamBarColors", new TeamBarColors(
				index -> index == 1 ? new float[] { 0, 0.42f, 1 } : new float[] { 1, 0.03f, 0.03f }));
		frame();
		assertEquals(0.5f, barColor(0).r, 0.01f);
		assertEquals(1f, barColor(0).g, 0.01f);
		final com.badlogic.gdx.graphics.Color mana = new com.badlogic.gdx.graphics.Color(barColor(1));
		final Rectangle length = new Rectangle(this.bars.get(0).getBarFrame().getRenderBounds());

		GameOptions.get().setTeamColoredHealthBars(true);
		frame();
		assertEquals(1f, barColor(0).r, 0.01f);
		assertEquals(0.03f, barColor(0).g, 0.01f);
		assertEquals(length, this.bars.get(0).getBarFrame().getRenderBounds());
		assertEquals(mana, barColor(1));

		// the colour changed, as SetPlayerColor and SetUnitColor change it
		TestObjects.set(this.units.get(0), "shownTeamColor", 1);
		frame();
		assertEquals(1f, barColor(0).b, 0.01f);
		assertEquals(0f, barColor(0).r, 0.01f);
	}

	@Test
	void darkTeamColoursAreLightenedForTheBlackBarAndBlackTurnsGrey() {
		final float[][] team = { { 0, 0, 195 / 255f }, { 0, 0, 0 }, { 0, 0, 0 }, { 0, 0, 0 }, { 0, 0, 0 },
				{ 0, 0, 0 }, { 0, 0, 0 }, { 1, 0.99f, 0 }, { 0.58f, 0.59f, 0.59f } };
		final TeamBarColors colors = new TeamBarColors(index -> team[index]);
		assertEquals(TeamBarColors.MIN_LUMA, TeamBarColors.luma(colors.get(0)), 0.001f);
		assertEquals(colors.get(0)[0], colors.get(0)[1], 0.001f);
		assertEquals(0.58f, colors.get(1)[0], 0.001f);
		assertEquals(0.99f, colors.get(7)[1], 0.001f);
	}

	@Test
	void theBarsFollowTheirUnit() {
		frame();
		// 256 * 1.5 * 100 / 1440 wide, whatever the width of the interface, the middle of the unit at 0.25 of the width
		final float width = 26.6667f;
		final SimpleStatusBarFrame health = this.bars.get(30);
		final SimpleStatusBarFrame mana = this.bars.get(31);
		assertBounds(375 - (width / 2), 50 + 4 + 16, width, 16, health.getRenderBounds());
		assertBounds(375 - (width / 2), 50 + 4, width, 16, mana.getRenderBounds());
		assertBounds(375 - (width / 2), 70, width, 16, health.getBorderFrame().getRenderBounds());
		assertBounds(378 - (width / 2), 73, (width - 6) * 0.75f, 10, health.getBarFrame().getRenderBounds());

		this.frame.units.hpFraction[15] = 0.5f;
		this.units.get(15).location[0] = 0;
		frame();
		assertBounds(500 - (width / 2), 70, width, 16, health.getRenderBounds());
		assertBounds(503 - (width / 2), 73, (width - 6) * 0.5f, 10, health.getBarFrame().getRenderBounds());
		assertBounds(500 - (width / 2), 54, width, 16, mana.getRenderBounds());

		this.root.getRenderBounds().x = 40;
		frame();
		assertBounds(540 - (width / 2), 70, width, 16, health.getRenderBounds());
		assertBounds(543 - (width / 2), 73, (width - 6) * 0.5f, 10, health.getBarFrame().getRenderBounds());
	}

	@Test
	void theGoldFrameAndTheLevelFollowTheHero() {
		frame();
		// Two bars of 16 with the level box as high left of them, and the frame 3 around all of it.
		final Rectangle health = heroPart("health");
		assertBounds(health.x - 32, health.y - 16, 32, 32, heroPart("back"));
		assertBounds(health.x - 35, health.y - 19, health.width + 38, 38, heroPart("gold"));
		final float x = health.x;
		this.units.get(HERO).location[0] = 0.25f;
		this.frame.units.heroLevel[HERO] = 2;
		frame();
		assertEquals(x + 125, health.x, 0.01f);
		assertBounds(health.x - 32, health.y - 16, 32, 32, heroPart("text"));
		assertBounds(health.x - 35, health.y - 19, health.width + 38, 38, heroPart("gold"));
		assertEquals("2", TestObjects.get(TestObjects.get(((List<?>) TestObjects.get(this.tooltips, "heroBars")).get(0),
				"text"), "text"));
		this.frame.units.flags[HERO] = UnitFrameState.HERO_BAR;
		frame();
		assertBounds(health.x - 16, health.y, 16, 16, heroPart("back"));
		assertBounds(health.x - 19, health.y - 3, health.width + 22, 22, heroPart("gold"));
	}

	@Test
	void theBarsLeaveNoGarbage() {
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		for (int i = 0; i < 5; i++) {
			frame();
		}
		final long before = threads.getThreadAllocatedBytes(thread);
		frame();
		final long still = threads.getThreadAllocatedBytes(thread) - before;
		this.units.forEach(unit -> unit.location[0] += 0.01f);
		final long beforeMoving = threads.getThreadAllocatedBytes(thread);
		frame();
		final long moving = threads.getThreadAllocatedBytes(thread) - beforeMoving;
		assertTrue(still < 1024, still + " bytes in a frame");
		assertTrue(moving < 1024, moving + " bytes in a frame with every bar moved");
	}
}
