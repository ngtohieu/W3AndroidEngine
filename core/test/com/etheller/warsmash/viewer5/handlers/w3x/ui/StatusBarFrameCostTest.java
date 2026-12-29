package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleStatusBarFrame;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.NoTexture;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** The bars over the units in view: where they are, and that a frame of them makes nothing new. */
class StatusBarFrameCostTest {
	private static final int UNITS = 60;
	private static final float TOP = 120;
	private Runnable restoreDriver;
	private Field currentOptions;
	private Object previousOptions;
	private MeleeUI ui;
	private MeleeUITooltips tooltips;
	private UnitFrameState units;
	private Camera camera;

	@BeforeEach
	void unitsInView() throws ReflectiveOperationException {
		this.restoreDriver = new NoDrawing().install();
		final Constructor<GameOptions> options = GameOptions.class.getDeclaredConstructor();
		options.setAccessible(true);
		this.currentOptions = GameOptions.class.getDeclaredField("current");
		this.currentOptions.setAccessible(true);
		this.previousOptions = this.currentOptions.get(null);
		this.currentOptions.set(null, options.newInstance());

		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		this.camera = new Camera();
		this.camera.viewport(new Rectangle(0, 0, 600, 600));
		this.camera.ortho(-300, 300, -300, 300, -1000, 1000);
		this.camera.update();
		viewer.worldScene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(viewer.worldScene, "camera", this.camera);
		viewer.units = new ArrayList<>();

		final SimFrame frame = TestObjects.allocate(SimFrame.class);
		TestObjects.set(frame, "units", new UnitFrameState());
		this.units = frame.units;
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		model.ok = true;
		TestObjects.set(model, "sequences", new ArrayList<Sequence>());
		model.getSequences().add(TestObjects.allocate(Sequence.class));
		TestObjects.set(model, "standingPoints", new float[][] { { 0, 0, TOP, 10, 5, TOP / 2 } });
		for (int i = 0; i < UNITS; i++) {
			final int row = this.units.addRow();
			this.units.handle[row] = i + 1;
			this.units.flags[row] = UnitFrameState.SELECTABLE | UnitFrameState.VISIBLE_TO_LOCAL
					| ((i % 2) == 0 ? UnitFrameState.HAS_MANA : 0) | ((i % 5) == 0 ? UnitFrameState.HERO_BAR : 0);
			this.units.hpFraction[row] = i / (float) UNITS;
			this.units.manaFraction[row] = 0.5f;
			this.units.heroLevel[row] = 150 + i;
			final CUnit unit = TestObjects.allocate(CUnit.class);
			TestObjects.set(unit, "handleId", i + 1);
			final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
			TestObjects.set(instance, "model", model);
			final com.badlogic.gdx.math.Matrix4 world = new com.badlogic.gdx.math.Matrix4()
					.setToTranslation(x(i), y(i), 0);
			TestObjects.set(instance, "worldMatrix", world);
			TestObjects.set(instance, "worldScale", new Vector3(1, 1, 1));
			final RenderUnit render = TestObjects.allocate(RenderUnit.class);
			TestObjects.set(render, "simulationUnit", unit);
			TestObjects.set(render, "handleId", i + 1);
			TestObjects.set(render, "instance", instance);
			TestObjects.set(render, "location", new float[] { x(i), y(i), 0 });
			TestObjects.set(render, "selectionScale", 40f);
			viewer.units.add(render);
		}
		final PresentationClock clock = clock(frame);
		TestObjects.set(viewer, "presentation", clock);

		final GameUI root = TestObjects.allocate(GameUI.class);
		TestObjects.set(root, "childFrames", new ArrayList<>());
		TestObjects.set(root, "renderBounds", new Rectangle(0, 0, 600, 600));
		TestObjects.set(root, "nameToFrame", new HashMap<>());
		TestObjects.set(root, "namedByContext", new HashMap<>());
		TestObjects.set(root, "nameStamps", new HashMap<>());
		TestObjects.set(root, "skin", new Element("skin", null));
		TestObjects.set(root, "missingTextures", new HashMap<>());
		final Map<String, Object> textures = new HashMap<>();
		for (final String path : new String[] { "SimpleHpBarConsole_V0", "SimpleHpBarConsole", "Textures\\Black32.blp",
				"Textures\\white.blp",
				"HeroFrameBackground", "HeroFrameLevelBackground" }) {
			textures.put(path, NoTexture.make());
		}
		final Element skin = (Element) TestObjects.get(root, "skin");
		for (final String path : textures.keySet()) {
			skin.setField(path, path);
		}
		TestObjects.set(root, "pathToTexture", textures);
		TestObjects.set(root, "fileToTexture", new HashMap<>());

		this.ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(this.ui, "war3MapViewer", viewer);
		TestObjects.set(this.ui, "rootFrame", root);
		final HudViewport viewport = new HudViewport(600, 600, new OrthographicCamera());
		viewport.setWorldSize(600, 600);
		viewport.setScreenBounds(0, 0, 600, 600);
		// The camera's own update needs libGDX's native code.
		viewport.getCamera().combined.setToOrtho2D(0, 0, 600, 600);
		viewport.getCamera().invProjectionView.set(viewport.getCamera().combined).inv();
		TestObjects.set(this.ui, "uiViewport", viewport);
		TestObjects.set(this.ui, "unitView", new UnitFrameView(viewer));
		TestObjects.set(this.ui, "hpBarFrames", new ArrayList<>());
		TestObjects.set(this.ui, "dragSelectPreviewUnits", new HashSet<>());
		TestObjects.set(this.ui, "topHudTemp", new Rectangle());
		TestObjects.set(this.ui, "consoleUI", new SimpleFrame("ConsoleUI", root));
		TestObjects.set(this.ui, "multiboard", TestObjects.allocate(MeleeUIMultiboard.class));
		this.tooltips = new MeleeUITooltips(this.ui);
		final BitmapFont[][] fonts = (BitmapFont[][]) TestObjects.get(this.tooltips, "levelFonts");
		for (final BitmapFont[] sizes : fonts) {
			java.util.Arrays.fill(sizes, TestObjects.allocate(BitmapFont.class));
		}
		TestObjects.set(this.tooltips, "mineFont", TestObjects.allocate(BitmapFont.class));
	}

	/** One frame for ever; the interface asks for it several times a unit. */
	private static PresentationClock clock(final SimFrame frame) {
		return (PresentationClock) Proxy.newProxyInstance(PresentationClock.class.getClassLoader(),
				new Class<?>[] { PresentationClock.class }, (proxy, method, args) -> frame);
	}

	@AfterEach
	void restore() throws ReflectiveOperationException {
		this.currentOptions.set(null, this.previousOptions);
		this.restoreDriver.run();
	}

	private static float x(final int i) {
		return ((i % 10) * 50) - 230;
	}

	private static float y(final int i) {
		return ((i / 10) * 40) - 100;
	}

	private void frame() {
		this.ui.hpBarFrameIndex = 0;
		this.ui.heroBarIndex = 0;
		this.tooltips.showStatusBars(true);
		for (int i = this.ui.hpBarFrameIndex; i < this.ui.hpBarFrames.size(); i++) {
			this.ui.hpBarFrames.get(i).setVisible(false);
		}
		this.tooltips.hideUnusedHeroBars();
		this.tooltips.hideUnusedMineCounters();
	}

	/** A gold mine: neutral, invulnerable, and used by so many of the player's workers. */
	private void mine(final int row, final int workers) {
		this.units.flags[row] &= ~(UnitFrameState.HAS_MANA | UnitFrameState.HERO_BAR);
		this.units.targetClass[row] = UnitFrameState.TARGET_NEUTRAL | UnitFrameState.TARGET_INVULNERABLE;
		this.units.mineWorkers[row] = workers;
	}

	/** What the boxes under the gold mines say, by the row of the mine they stand under. */
	private Map<Integer, String> mineBoxes() {
		final Map<Integer, String> shown = new java.util.TreeMap<>();
		for (final Object counter : (List<?>) TestObjects.get(this.tooltips, "mineCounters")) {
			if (!((AbstractUIFrame) TestObjects.get(counter, "frame")).isVisible()) {
				continue;
			}
			final Rectangle box = ((com.etheller.warsmash.parsers.fdf.frames.TextureFrame) TestObjects.get(counter,
					"rim")).getRenderBounds();
			assertEquals(600 * 0.028f, box.height, 0.001f);
			for (int i = 0; i < UNITS; i++) {
				// the selection circle is 40 across and the box lies in its lower part
				if ((Math.abs((300 + x(i)) - (box.x + (box.width / 2))) < 1)
						&& (Math.abs(MeleeUITooltips.mineCounterTop(300 + y(i), 20) - (box.y + box.height)) < 1)) {
					shown.put(i, (String) TestObjects.get(TestObjects.get(counter, "text"), "text"));
				}
			}
		}
		return shown;
	}

	@Test
	void aGoldMineShowsTheWorkersOfThePlayerUnderIt() {
		mine(12, 3);
		mine(23, 0);
		mine(34, 11);
		GameOptions.get().setGoldmineCounter(true);
		// without the bars of the units, and without the mine being selected or under the mouse
		this.ui.hpBarFrameIndex = 0;
		this.tooltips.showStatusBars(false);
		this.tooltips.hideUnusedMineCounters();
		assertEquals(Map.of(12, "3/5", 34, "11/5"), mineBoxes());
		assertEquals(0, this.ui.hpBarFrameIndex);

		this.units.mineWorkers[12] = 4;
		this.units.mineWorkers[34] = 0;
		this.units.mineWorkers[23] = 1;
		frame();
		assertEquals(Map.of(12, "4/5", 23, "1/5"), mineBoxes());
		this.units.flags[12] &= ~UnitFrameState.VISIBLE_TO_LOCAL;
		this.units.flags[23] |= UnitFrameState.DEAD;
		frame();
		assertEquals(Map.of(), mineBoxes());
	}

	@Test
	void theWorkersAreNotShownWithTheOptionOff() {
		mine(12, 3);
		GameOptions.get().setGoldmineCounter(false);
		frame();
		assertEquals(Map.of(), mineBoxes());
	}

	/** The mines move over the screen, as they do while the camera scrolls. */
	@Test
	void theCountersOfTheGoldMinesAllocateNothing() {
		for (int i = 1; i < UNITS; i += 6) {
			mine(i, 1 + (i % 7));
		}
		GameOptions.get().setGoldmineCounter(true);
		frame();
		assertEquals(10, mineBoxes().size());
		assertEquals(0, AllocatedBytes.perRun(() -> {
			for (int i = 0; i < UNITS; i++) {
				this.ui.war3MapViewer.units.get(i).location[0] += 0.001f;
			}
			frame();
		}));
	}

	@Test
	void aFrameAllocatesNothing() {
		final long bytes = AllocatedBytes.perRun(this::frame);
		assertEquals(UNITS / 5, this.ui.heroBarIndex);
		assertEquals(0, bytes);
	}

	/** The mana bar is under the health bar, and both follow the unit from frame to frame. */
	@Test
	void theBarsHangOverTheTopOfTheirUnits() {
		frame();
		for (int shift = 0; shift < 3; shift++) {
			int bar = 0;
			for (int i = 0; i < UNITS; i++) {
				if ((i % 5) == 0) {
					continue;
				}
				final boolean mana = (i % 2) == 0;
				final SimpleStatusBarFrame health = this.ui.hpBarFrames.get(bar++);
				assertTrue(health.isVisible());
				final Rectangle bounds = health.getRenderBounds();
				final float bottom = bounds.y;
				assertEquals(600 - 300 + x(i) - 300 + 300 + (shift * 5), bounds.x + (bounds.width / 2) + 0f, 1.01f);
				assertEquals(i / (float) UNITS, health.getValue());
				if (mana) {
					final SimpleStatusBarFrame below = this.ui.hpBarFrames.get(bar++);
					assertEquals(bounds.x, below.getRenderBounds().x);
					assertEquals(bottom - 16, below.getRenderBounds().y, 0.001f);
					assertEquals(0.5f, below.getValue());
				}
			}
			final List<RenderUnit> shown = this.ui.war3MapViewer.units;
			for (final RenderUnit unit : shown) {
				unit.location[0] += 5;
				unit.getInstance().worldMatrix.val[12] += 5;
			}
			frame();
		}
	}

	@Test
	void aHeroThatGetsManaGetsTheTallerBox() {
		frame();
		final List<?> bars = (List<?>) TestObjects.get(this.tooltips, "heroBars");
		final Object second = bars.get(1);
		final AbstractUIFrame whole = (AbstractUIFrame) TestObjects.get(second, "frame");
		assertFalse(((SimpleStatusBarFrame) TestObjects.get(second, "mana")).isVisible());
		final Rectangle gold = ((com.etheller.warsmash.parsers.fdf.frames.TextureFrame) TestObjects.get(second, "gold"))
				.getRenderBounds();
		final Rectangle health = ((SimpleStatusBarFrame) TestObjects.get(second, "health")).getRenderBounds();
		assertTrue(whole.isVisible());
		assertEquals(16 + 6, gold.height, 0.001f);
		assertEquals(health.x - 16 - 3, gold.x, 0.001f);
		this.units.flags[5] |= UnitFrameState.HAS_MANA;
		this.units.heroLevel[5] = 9;
		frame();
		assertEquals(32 + 6, gold.height, 0.001f);
		assertEquals(health.x - 32 - 3, gold.x, 0.001f);
		assertEquals("9", TestObjects.get(TestObjects.get(second, "text"), "text"));
		this.units.flags[5] &= ~UnitFrameState.HAS_MANA;
		frame();
		assertEquals(16 + 6, gold.height, 0.001f);
	}

	/** A batch that only takes the pictures. */
	private static final class Taken extends SpriteBatch {
		private int drawn;

		@Override
		public void draw(final TextureRegion region, final float x, final float y, final float width,
				final float height) {
			this.drawn++;
		}

		@Override
		public void setColor(final Color tint) {
		}

		@Override
		public void setColor(final float r, final float g, final float b, final float a) {
		}

		@Override
		public void flush() {
		}
	}

	@Test
	void drawingFramesAllocatesNothing() {
		frame();
		final SimpleFrame all = new SimpleFrame("All", null);
		for (final SimpleStatusBarFrame bar : this.ui.hpBarFrames) {
			all.add(bar);
			bar.setParent(all);
		}
		final Taken batch = TestObjects.allocate(Taken.class);
		assertEquals(0, AllocatedBytes.perRun(() -> all.render(batch, null, null)));
		assertTrue(batch.drawn > 0);
	}
}
