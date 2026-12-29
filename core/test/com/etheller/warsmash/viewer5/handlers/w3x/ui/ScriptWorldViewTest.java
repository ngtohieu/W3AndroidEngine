package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** Where the world is drawn, and which points count as in it, when a script has taken over the interface. */
class ScriptWorldViewTest {
	private static final int[][] SCREENS = { { 1024, 768 }, { 1600, 900 }, { 2400, 1080 } };

	private final GL20 glBefore = Gdx.gl;
	private final Graphics graphicsBefore = Gdx.graphics;

	@BeforeEach
	void viewportsHaveAContext() {
		Gdx.gl = (GL20) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { GL20.class },
				(proxy, method, args) -> null);
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Graphics.class },
				(proxy, method, args) -> method.getReturnType() == int.class ? 0 : null);
	}

	@AfterEach
	void restoreContext() {
		Gdx.gl = this.glBefore;
		Gdx.graphics = this.graphicsBefore;
	}

	/** @param frame the script's world frame in units of the 4:3 design, null while the script made none */
	private static Rectangle view(final int width, final int height, final float interfaceSize, final Rectangle frame) {
		SimpleFrame worldFrame = null;
		if (frame != null) {
			worldFrame = new SimpleFrame("WorldFrame", null);
			worldFrame.getRenderBounds().set(frame.x * 2000, frame.y * 2000, frame.width * 2000, frame.height * 2000);
		}
		return viewOf(width, height, interfaceSize, worldFrame);
	}

	private static Rectangle viewOf(final int width, final int height, final float interfaceSize,
			final SimpleFrame worldFrame) {
		return viewOf(width, height, interfaceSize, worldFrame, true);
	}

	private static Rectangle viewOf(final int width, final int height, final float interfaceSize,
			final SimpleFrame worldFrame, final boolean originHidden) {
		final OrthographicCamera camera = new OrthographicCamera() {
			@Override
			public void update() {
				// its matrices need the native library
			}
		};
		final HudViewport viewport = new HudViewport(1600, 1200, camera);
		viewport.setRequestedScale(interfaceSize);
		viewport.update(width, height, false);
		viewport.centerOnDesign(camera);
		assertEquals(0, viewport.getScreenX(), "the interface leaves no bar beside it");
		assertEquals(0, viewport.getScreenY(), "the interface leaves no bar under it");

		final ScriptUiState state = new ScriptUiState();
		state.setOriginFramesHidden(originHidden);
		state.setWorldFrame(worldFrame);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "scriptUiState", state);
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(ui, "war3MapViewer", viewer);
		TestObjects.set(ui, "uiViewport", viewport);
		TestObjects.set(ui, "worldFrameWidth", width);
		TestObjects.set(ui, "uiViewRect", new Rectangle());
		TestObjects.set(ui, "scriptWorldRectNow", new Rectangle());
		TestObjects.set(ui, "worldFrameHeight", height);
		return (Rectangle) TestObjects.call(ui, "scriptWorldRectangle", new Class<?>[0]);
	}

	@Test
	void withoutAWorldFrameTheWorldFillsTheScreen() {
		for (final int[] screen : SCREENS) {
			assertEquals(new Rectangle(0, 0, screen[0], screen[1]), view(screen[0], screen[1], 1, null));
		}
	}

	@Test
	void aWorldFrameOnlyAskedForChangesNothing() {
		for (final int[] screen : SCREENS) {
			final SimpleFrame root = new SimpleFrame("Root", null);
			final SimpleFrame asked = new SimpleFrame("WorldFrame", root);
			asked.setSetAllPoints(true);
			asked.getRenderBounds().set(0, 0, 1600, 1200);
			assertEquals(new Rectangle(0, 0, screen[0], screen[1]), viewOf(screen[0], screen[1], 1, asked));
			asked.addSetPoint(new SetPoint(FramePoint.TOPLEFT, root, FramePoint.TOPLEFT, 0, 0));
			assertEquals((screen[1] * 4) / 3, viewOf(screen[0], screen[1], 1, asked).width, "placed by the script");
		}
	}

	@Test
	void aPlacedWorldFrameMovesTheWorldWithTheInterfaceShown() {
		final SimpleFrame root = new SimpleFrame("Root", null);
		final SimpleFrame worldFrame = new SimpleFrame("WorldFrame", root);
		worldFrame.setSetAllPoints(true);
		worldFrame.getRenderBounds().set(0, 0, 1600, 1200);
		assertEquals(null, viewOf(1600, 1200, 1, worldFrame, false), "only asked for: the console keeps its strip");
		worldFrame.addSetPoint(new SetPoint(FramePoint.BOTTOMLEFT, root, FramePoint.BOTTOMLEFT, 0, 0));
		worldFrame.addSetPoint(new SetPoint(FramePoint.TOPRIGHT, root, FramePoint.TOPRIGHT, 0, 0));
		assertEquals(new Rectangle(0, 0, 1600, 1200), viewOf(1600, 1200, 1, worldFrame, false));
		worldFrame.getRenderBounds().set(0, 0, 1600, 1200);
		assertEquals(new Rectangle(0, 0, 2400, 1080), viewOf(2400, 1080, 1, worldFrame, false),
				"a frame across the design keeps the world across a wide screen");
	}

	@Test
	void theWorldFrameIsUnderTheInterfaceButOverTheWorldsBars() {
		final SimpleFrame root = new SimpleFrame("Root", null);
		final SimpleFrame bars = new SimpleFrame("SmashWorldBars", root);
		final SimpleFrame console = new SimpleFrame("ConsoleUI", root);
		final SimpleFrame worldFrame = new SimpleFrame("WorldFrame", root);
		root.add(bars);
		root.add(console);
		root.add(worldFrame);
		root.placeLowest(worldFrame, "SmashWorldBars");
		assertEquals(java.util.List.of(bars, worldFrame, console), root.getChildFrames());
	}

	@Test
	void aFrameOverTheDesignLeavesRoomAtBothSides() {
		final Rectangle design = new Rectangle(0, 0, 0.8f, 0.6f);
		assertEquals(new Rectangle(0, 0, 1024, 768), view(1024, 768, 1, design));
		assertEquals(new Rectangle(200, 0, 1200, 900), view(1600, 900, 1, design));
		assertEquals(new Rectangle(480, 0, 1440, 1080), view(2400, 1080, 1, design));
	}

	@Test
	void aSmallerFrameKeepsItsPlaceInTheDesign() {
		final Rectangle frame = new Rectangle(0.2f, 0.15f, 0.4f, 0.3f);
		assertEquals(new Rectangle(256, 192, 512, 384), view(1024, 768, 1, frame));
		assertEquals(new Rectangle(500, 225, 600, 450), view(1600, 900, 1, frame));
		assertEquals(new Rectangle(840, 270, 720, 540), view(2400, 1080, 1, frame));
	}

	@Test
	void aLargerInterfaceEnlargesTheFrameFromTheBottomMiddle() {
		final Rectangle frame = new Rectangle(0.2f, 0.15f, 0.4f, 0.3f);
		assertEquals(new Rectangle(840 - 72, 324, 864, 648), view(2400, 1080, 1.2f, frame));
	}

	@Test
	void pointsBesideTheScriptsFrameAreNotInTheWorld() {
		for (final int[] screen : SCREENS) {
			final Rectangle view = view(screen[0], screen[1], 1, new Rectangle(0.2f, 0.15f, 0.4f, 0.3f));
			final float middle = screen[1] / 2f;
			assertTrue(WorldViewRect.contains(view, screen[1], screen[0] / 2f, middle));
			assertFalse(WorldViewRect.contains(view, screen[1], view.x - 1, middle));
			assertFalse(WorldViewRect.contains(view, screen[1], view.x + view.width + 1, middle));
			assertFalse(WorldViewRect.contains(view, screen[1], screen[0] / 2f, 1));
			assertFalse(WorldViewRect.contains(view, screen[1], screen[0] / 2f, screen[1] - 1));
		}
	}
}
