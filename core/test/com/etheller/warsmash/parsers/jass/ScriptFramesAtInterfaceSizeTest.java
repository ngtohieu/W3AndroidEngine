package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.SetPoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderCommands;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.InterfaceStage;

/**
 * With a larger interface chosen, what a map's script puts on the screen stands, is drawn and is pressed where it is at
 * the usual size, and what it hangs on a part of the game's interface goes with that part.
 */
class ScriptFramesAtInterfaceSizeTest {
	private static final int[][] SCREENS = { { 1600, 720 }, { 1480, 924 }, { 2560, 1080 } };
	private InterfaceStage stage;
	private FrameNatives natives;
	private JassProgram program;

	@AfterEach
	void close() {
		if (this.stage != null) {
			this.stage.close();
			this.stage = null;
		}
	}

	private void start(final int[] screen, final float size) {
		close();
		this.stage = new InterfaceStage(screen[0], screen[1], size);
		TestObjects.set(this.stage.root, "renderScale", 1f);
		TestObjects.set(this.stage.root, "renderAlpha", 1f);
		TestObjects.set(this.stage.root, "framePointToAssignment", new EnumMap<>(FramePoint.class));
		TestObjects.set(this.stage.root, "spriteFrames", new ArrayList<>());
		TestObjects.set(this.stage.root, "renderedTo", Integer.MAX_VALUE);
		this.natives = TestObjects.allocate(FrameNatives.class);
		this.program = new JassProgram();
		TestObjects.set(this.natives, "program", this.program);
		TestObjects.set(this.natives, "viewer", this.stage.viewer);
		TestObjects.set(this.natives, "uiViewport", this.stage.viewport);
		TestObjects.set(this.natives, "keep", new FrameKeep());
		TestObjects.set(this.natives, "reads", new FrameReadCache());
		TestObjects.set(this.natives, "commands", new RenderCommands(TestObjects.allocate(LocalUiLink.class)));
		TestObjects.call(this.natives, "registerLayout", new Class<?>[0]);
	}

	private void call(final String name, final Object... arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			if (argument instanceof UIFrame) {
				values.add(new HandleJassValue(null, argument));
			}
			else if (argument instanceof FramePoint) {
				values.add(new HandleJassValue(null, new ConvertedConstant(
						"framepointtype", ((FramePoint) argument).ordinal())));
			}
			else {
				values.add(RealJassValue.of((Float) argument));
			}
		}
		this.program.getJassNativeManager().getUndeclaredNative(name).call(values, null, null);
		this.natives.flushLayout();
	}

	/** A frame a press finds, which notes where it is drawn. */
	private static final class Button extends SimpleFrame {
		private final float[] drawn = new float[4];

		Button(final UIFrame parent) {
			super("button", parent);
		}

		@Override
		public UIFrame getFrameChildUnderMouse(final float x, final float y) {
			final UIFrame child = super.getFrameChildUnderMouse(x, y);
			return (child == null) && this.renderBounds.contains(x, y) ? this : child;
		}

		@Override
		protected void internalRender(final SpriteBatch batch, final BitmapFont font, final GlyphLayout layout) {
			final Vector3 low = new Vector3(this.renderBounds.x, this.renderBounds.y, 0)
					.mul(batch.getTransformMatrix());
			final Vector3 high = new Vector3(this.renderBounds.x + this.renderBounds.width,
					this.renderBounds.y + this.renderBounds.height, 0).mul(batch.getTransformMatrix());
			this.drawn[0] = low.x;
			this.drawn[1] = low.y;
			this.drawn[2] = high.x;
			this.drawn[3] = high.y;
			super.internalRender(batch, font, layout);
		}
	}

	private static class Batch extends SpriteBatch {
		private Matrix4 matrix;

		@Override
		public Matrix4 getTransformMatrix() {
			return this.matrix;
		}

		@Override
		public void setTransformMatrix(final Matrix4 transform) {
			this.matrix.set(transform);
		}
	}

	private Button made(final UIFrame parent) {
		final Button button = new Button(parent);
		((com.etheller.warsmash.parsers.fdf.frames.AbstractUIFrame) parent).add(button);
		button.setScriptMade();
		return button;
	}

	/** Where the frame is drawn on the screen, as shares of its width and height. */
	private float[] onScreen(final Button button) {
		final Batch batch = TestObjects.allocate(Batch.class);
		batch.matrix = new Matrix4();
		this.stage.root.render(batch, null, null);
		assertTrue(batch.matrix.val[Matrix4.M00] == 1, "the batch is put back");
		final float width = this.stage.viewport.getWorldWidth();
		final float left = (this.stage.viewport.getMinWorldWidth() - width) / 2;
		final float height = this.stage.viewport.getWorldHeight();
		return new float[] { (button.drawn[0] - left) / width, button.drawn[1] / height,
				(button.drawn[2] - left) / width, button.drawn[3] / height };
	}

	private UIFrame pressed(final float u, final float v) {
		final float width = this.stage.viewport.getWorldWidth();
		final float left = (this.stage.viewport.getMinWorldWidth() - width) / 2;
		return this.stage.root.getFrameChildUnderMouse(left + (u * width),
				v * this.stage.viewport.getWorldHeight());
	}

	private UIFrame pressedMiddle(final float[] place) {
		return pressed((place[0] + place[2]) / 2, (place[1] + place[3]) / 2);
	}

	/** A part of the game's own interface, a command button's place at the lower right. */
	private SimpleFrame commandButton() {
		final GameUI root = this.stage.root;
		final SimpleFrame part = new SimpleFrame("CommandButton_0", root);
		part.addSetPoint(new SetPoint(FramePoint.BOTTOMRIGHT, root, FramePoint.BOTTOMRIGHT,
				-GameUI.convertX(this.stage.viewport, 0.02f), GameUI.convertY(this.stage.viewport, 0.02f)));
		part.setWidth(GameUI.convertX(this.stage.viewport, 0.04f));
		part.setHeight(GameUI.convertY(this.stage.viewport, 0.04f));
		root.add(part);
		part.positionBounds(root, this.stage.viewport);
		return part;
	}

	private Button placed(final float x, final float y) {
		final Button button = made(this.stage.root);
		call("BlzFrameSetSize", button, 0.08f, 0.03f);
		call("BlzFrameSetAbsPoint", button, FramePoint.CENTER, x, y);
		return button;
	}

	private static void assertPlace(final float[] expected, final float[] actual, final String what) {
		for (int i = 0; i < 4; i++) {
			assertEquals(expected[i], actual[i], 0.0005f, what + " " + Arrays.toString(expected) + " != "
					+ Arrays.toString(actual));
		}
	}

	@Test
	void framesOnTheScreenStayWhereTheyAreAtTheUsualSize() {
		for (final int[] screen : SCREENS) {
			final float[][] usual = new float[4][];
			for (final float size : new float[] { 1, 1.5f, 2 }) {
				start(screen, size);
				final Button top = placed(0.4f, 0.55f);
				final Button middle = placed(0.3f, 0.3f);
				final Button corner = made(this.stage.root);
				call("BlzFrameSetSize", corner, 0.06f, 0.03f);
				call("BlzFrameSetPoint", corner, FramePoint.TOPRIGHT, this.stage.root, FramePoint.TOPRIGHT, -0.01f,
						-0.01f);
				final Button child = made(top);
				call("BlzFrameSetSize", child, 0.02f, 0.02f);
				call("BlzFrameSetPoint", child, FramePoint.TOP, top, FramePoint.BOTTOM, 0f, 0f);
				final Button[] buttons = { top, middle, corner, child };
				for (int i = 0; i < buttons.length; i++) {
					final float[] place = onScreen(buttons[i]);
					final String what = screen[0] + " at " + size + " button " + i;
					if (size == 1) {
						usual[i] = place;
						assertFalse(buttons[i].isOnField());
					}
					else {
						assertPlace(usual[i], place, what);
					}
					assertTrue((place[1] >= 0) && (place[3] <= 1), what + " is on the screen");
					assertSame(buttons[i], pressedMiddle(place), what);
				}
			}
		}
	}

	@Test
	void aFrameHungOnACommandButtonGoesWithIt() {
		for (final int[] screen : SCREENS) {
			start(screen, 2);
			final SimpleFrame part = commandButton();
			final Button hung = made(this.stage.root);
			call("BlzFrameSetSize", hung, 0.04f, 0.02f);
			call("BlzFrameSetPoint", hung, FramePoint.BOTTOM, part, FramePoint.TOP, 0f, 0f);
			assertFalse(hung.isOnField());
			final float[] place = onScreen(hung);
			assertSame(hung, pressedMiddle(place));
			assertEquals((part.getRenderBounds().width) / this.stage.viewport.getWorldWidth(), place[2] - place[0],
					0.0005f, "as wide as the button, which is at the chosen size");
			// inside a part and with no point of its own it goes with the part as well
			final Button held = made(part);
			assertFalse(held.isOnField());
		}
	}

	@Test
	void aFrameThatMovesBetweenTheTwoIsRightAtOnce() {
		start(SCREENS[0], 1.5f);
		final SimpleFrame part = commandButton();
		final Button button = placed(0.4f, 0.55f);
		final Button follower = made(button);
		call("BlzFrameSetSize", follower, 0.02f, 0.02f);
		assertTrue(button.isOnField() && follower.isOnField());
		call("BlzFrameClearAllPoints", button);
		call("BlzFrameSetPoint", button, FramePoint.BOTTOM, part, FramePoint.TOP, 0f, 0f);
		assertFalse(button.isOnField() || follower.isOnField());
		assertSame(follower, pressedMiddle(onScreen(follower)));
		call("BlzFrameClearAllPoints", button);
		call("BlzFrameSetAbsPoint", button, FramePoint.CENTER, 0.4f, 0.55f);
		assertTrue(button.isOnField() && follower.isOnField());
		assertSame(follower, pressedMiddle(onScreen(follower)));
		// a dialog puts the game's interface back to the usual size, and nothing of the script's moves
		final float[] large = onScreen(button);
		this.stage.viewport.setUnscaled(true);
		this.stage.root.updateRootBounds();
		assertFalse(button.isOnField());
		assertPlace(large, onScreen(button), "with a dialog open");
	}

	@Test
	void aPartOfTheGameThatAScriptPutsOnTheScreenIsOnTheFieldAndItsOtherPartsAreNot() {
		start(SCREENS[0], 2);
		final SimpleFrame part = commandButton();
		final SimpleFrame other = commandButton();
		assertFalse(part.isOnField());
		call("BlzFrameClearAllPoints", part);
		call("BlzFrameSetAbsPoint", part, FramePoint.CENTER, 0.4f, 0.55f);
		assertTrue(part.isOnField());
		assertFalse(other.isOnField());
		final float zoom = this.stage.viewport.getFieldZoom();
		assertEquals(this.stage.viewport.getScale(), zoom, 0.001f);
		assertTrue(zoom > 1.5f);
		assertEquals(GameUI.convertY(this.stage.viewport, 0.55f) / zoom, AbstractRenderableFrame.toHudY(part,
				part.getFramePointY(FramePoint.CENTER)), 0.01f);
	}
}
