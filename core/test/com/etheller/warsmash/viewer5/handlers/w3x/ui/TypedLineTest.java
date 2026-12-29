package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.input.touch.OnscreenKeyboard;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GestureEndTest.World;

/** A text box a map's script made is seen while the on-screen keyboard covers the place the script gave it. */
class TypedLineTest {
	@TempDir
	Path saves;
	private World world;
	private MeleeUI ui;
	private SimpleFrame window;
	private EditBoxFrame box;
	private final SpriteBatch batch = TestObjects.allocate(SpriteBatch.class);
	private final List<Rectangle> drawn = new ArrayList<>();

	/** The ground of the box, which notes where it is drawn. */
	private final class Ground extends AbstractRenderableFrame {
		private Ground() {
			super("Ground", TypedLineTest.this.box);
		}

		@Override
		protected void innerPositionBounds(final GameUI gameUI, final Viewport viewport) {
		}

		@Override
		protected void internalRender(final SpriteBatch batch, final BitmapFont baseFont, final GlyphLayout glyphLayout) {
			final Rectangle at = TypedLineTest.this.box.getRenderBounds();
			final Vector3 low = new Vector3(at.x, at.y, 0).mul(batch.getTransformMatrix());
			final Vector3 high = new Vector3(at.x + at.width, at.y + at.height, 0).mul(batch.getTransformMatrix());
			TypedLineTest.this.drawn.add(new Rectangle(low.x, low.y, high.x - low.x, high.y - low.y));
		}
	}

	@BeforeEach
	void open() throws IOException {
		this.world = new World(this.saves, HudStage.Data.WIDE, TouchLayout.SMART);
		this.ui = this.world.ui;
		TestObjects.set(this.batch, "transformMatrix", new Matrix4());
		this.ui.rootFrame.setRenderScale(1);
		this.window = new SimpleFrame("Window", this.ui.rootFrame);
		this.box = new EditBoxFrame("Box", this.window, 0, Color.WHITE);
		this.box.setControlBackdrop(new Ground());
		this.window.add(this.box);
		this.ui.rootFrame.add(this.window);
		this.world.fingers.pass(16);
		place(0.3f);
	}

	@AfterEach
	void close() {
		this.world.close();
		OnscreenKeyboard.setCoveredHeightPixels(0);
		OnscreenKeyboard.setTextFieldFocused(false);
	}

	/** @param up how far up the screen the box stands */
	private void place(final float up) {
		final Viewport viewport = this.ui.uiViewport;
		final float bottom = viewport.getCamera().position.y - (viewport.getWorldHeight() / 2);
		final Rectangle at = new Rectangle(viewport.getCamera().position.x - (viewport.getWorldWidth() / 8),
				bottom + (viewport.getWorldHeight() * up), viewport.getWorldWidth() / 4, viewport.getWorldHeight() / 25);
		this.window.getRenderBounds().set(at);
		this.box.getRenderBounds().set(at);
	}

	private static void keyboard(final float part) {
		OnscreenKeyboard.setCoveredHeightPixels(Math.round(part * Gdx.graphics.getHeight()));
	}

	/** A frame of the game: where the box is drawn at its own place, then where over everything else. */
	private Rectangle[] frame() {
		this.ui.input.typedLine.follow();
		final GlyphLayout layout = new GlyphLayout();
		final Rectangle[] places = new Rectangle[2];
		this.drawn.clear();
		this.window.render(this.batch, null, layout);
		places[0] = this.drawn.isEmpty() ? null : this.drawn.remove(0);
		this.ui.input.typedLine.render(this.batch, layout);
		places[1] = this.drawn.isEmpty() ? null : this.drawn.remove(0);
		assertTrue(this.drawn.isEmpty());
		assertEquals(new Matrix4().toString(), this.batch.getTransformMatrix().toString());
		return places;
	}

	private void atItsPlace() {
		final Rectangle[] places = frame();
		final Rectangle own = this.box.getRenderBounds();
		assertEquals(own.x, places[0].x, 0.01f);
		assertEquals(own.y, places[0].y, 0.01f);
		assertEquals(own.width, places[0].width, 0.01f);
		assertEquals(own.height, places[0].height, 0.01f);
		assertNull(places[1]);
	}

	private Rectangle raised() {
		final Rectangle[] places = frame();
		assertNull(places[0]);
		assertEquals(HudScreen.keyboardTop(this.ui.uiViewport), places[1].y, 0.01f);
		return places[1];
	}

	@Test
	void theBoxIsDrawnOverTheKeyboardAndStaysWhereItIsForTheScript() {
		final Rectangle own = new Rectangle(this.box.getRenderBounds());
		atItsPlace();
		this.ui.setScriptFocus(this.box, true);
		atItsPlace();
		keyboard(0.5f);
		final Rectangle at = raised();
		assertEquals(own.x, at.x, 0.01f);
		assertEquals(own.width, at.width, 0.01f);
		assertEquals(own, this.box.getRenderBounds());
		// Enter puts the keyboard away and leaves the box the focus
		keyboard(0);
		atItsPlace();
	}

	@Test
	void aBoxOverTheKeyboardStaysThere() {
		place(0.6f);
		this.ui.setScriptFocus(this.box, true);
		keyboard(0.5f);
		atItsPlace();
	}

	@Test
	void itIsDrawnAtTheScaleOfItsWindow() {
		this.window.setRenderScale(0.5f);
		final float width = this.box.getRenderBounds().width;
		this.ui.setScriptFocus(this.box, true);
		keyboard(0.5f);
		assertEquals(width / 2, raised().width, 0.01f);
	}

	@Test
	void itGoesBackWhenTheBoxIsLeftHiddenOrDestroyed() {
		keyboard(0.5f);
		this.ui.setScriptFocus(this.box, true);
		raised();
		this.ui.keyDown(Input.Keys.ESCAPE);
		atItsPlace();
		this.ui.setScriptFocus(this.box, true);
		raised();
		this.ui.setScriptFocus(this.box, false);
		atItsPlace();
		this.ui.setScriptFocus(this.box, true);
		raised();
		this.window.setVisible(false);
		final Rectangle[] hidden = frame();
		assertNull(hidden[0]);
		assertNull(hidden[1]);
		assertNull(this.ui.scriptFocus);
		this.window.setVisible(true);
		atItsPlace();
		this.ui.setScriptFocus(this.box, true);
		raised();
		// as BlzDestroyFrame does
		this.box.setVisible(false);
		this.window.remove(this.box);
		assertNull(frame()[1]);
		assertNull(this.ui.scriptFocus);
	}

	/** Between a script's call and the next frame's update. */
	@Test
	void aBoxLeftInTheMiddleOfAFrameIsDrawnNowhereElse() {
		keyboard(0.5f);
		this.ui.setScriptFocus(this.box, true);
		raised();
		this.ui.setScriptFocus(this.box, false);
		this.drawn.clear();
		this.ui.input.typedLine.render(this.batch, new GlyphLayout());
		assertTrue(this.drawn.isEmpty());
	}

	@Test
	void aTapOnTheRaisedBoxIsForTheBox() {
		this.world.select("own");
		this.ui.setScriptFocus(this.box, true);
		keyboard(0.5f);
		final Rectangle at = raised();
		this.world.fingers.answered();
		final float[] middle = this.world.fingers.pixels(at.x + (at.width / 2), at.y + (at.height / 2));
		for (int i = 0; i < 2; i++) {
			this.world.fingers.down(0, middle);
			this.world.fingers.up(0, middle);
			this.world.fingers.pass(600);
		}
		assertSame(this.box, this.ui.scriptFocus);
		assertEquals("[]", this.world.fingers.answered().toString());
		this.world.fingers.down(0, this.world.spot(5));
		this.world.fingers.up(0, this.world.spot(5));
		assertNull(this.ui.scriptFocus);
	}
}
