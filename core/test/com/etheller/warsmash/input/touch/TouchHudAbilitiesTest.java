package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.TouchHudLayout.Element;

/** The block of round buttons of the Hero Arena console in the layout: moved, resized and kept like the stick. */
class TouchHudAbilitiesTest {
	private static final float LEFT = -0.1f;
	private static final float RIGHT = 0.9f;
	private static final float TOP = 0.6f;
	private static final float FREE_BOTTOM = 0.126f;
	private static final float FREE_TOP = 0.585f;
	/** Where the console puts the block on a tablet, in design units: right bottom corner, under the classic console's top. */
	private static final float[] BLOCK = { 0.62f, 0.01f, 0.25f, 0.24f };

	private static TouchHudEditor editor() {
		final TouchHudEditor editor = new TouchHudEditor(new TouchHudLayout(), LEFT, RIGHT, TOP, FREE_BOTTOM, FREE_TOP);
		editor.setUsual(Element.ABILITIES, BLOCK[0], BLOCK[1], BLOCK[2], BLOCK[3]);
		editor.restrictTo(Element.STICK, Element.ABILITIES);
		return editor;
	}

	@Test
	void theBlockMayStandUnderTheClassicConsolesTop() {
		final TouchHudLayout layout = new TouchHudLayout();
		final float[] out = new float[4];
		layout.place(Element.ABILITIES, BLOCK, LEFT, RIGHT, FREE_BOTTOM, FREE_TOP, out);
		assertEquals(BLOCK[1], out[1], 1e-6f, "the usual place is kept though it is under the free band");
		assertTrue(layout.isUsual());
	}

	@Test
	void aDragMovesTheBlockAndKeepsItOnTheScreen() {
		final TouchHudEditor editor = editor();
		assertTrue(editor.press(BLOCK[0] + 0.1f, BLOCK[1] + 0.1f));
		assertEquals(Element.ABILITIES, editor.selected());
		editor.drag(BLOCK[0] + 0.0f, BLOCK[1] + 0.15f);
		editor.release();
		final float[] at = editor.rect(Element.ABILITIES);
		assertEquals(BLOCK[0] - 0.1f, at[0], 1e-4f);
		assertEquals(BLOCK[1] + 0.05f, at[1], 1e-4f);
		assertTrue(editor.press(at[0] + 0.1f, at[1] + 0.1f));
		editor.drag(at[0] + 0.1f, -1);
		editor.drag(10, -1);
		editor.release();
		final float[] clamped = editor.rect(Element.ABILITIES);
		assertEquals(0, clamped[1], 1e-4f, "down to the screen's bottom, not to the free band");
		assertEquals(RIGHT, clamped[0] + clamped[2], 1e-4f);
	}

	@Test
	void theHandleResizesTheBlockWithinItsLimits() {
		final TouchHudEditor editor = editor();
		assertTrue(editor.press(BLOCK[0] + 0.1f, BLOCK[1] + 0.1f));
		editor.release();
		final float[] handle = new float[2];
		editor.handle(Element.ABILITIES, handle);
		assertTrue(editor.press(handle[0], handle[1]));
		assertTrue(editor.isDragging());
		final float[] before = editor.rect(Element.ABILITIES).clone();
		final float anchorRight = before[0] + before[2];
		editor.drag(anchorRight - (BLOCK[2] * 1.3f), handle[1]);
		editor.release();
		assertEquals(1.3f, editor.layout().scale(Element.ABILITIES), 1e-3f);
		final float[] after = editor.rect(Element.ABILITIES);
		assertEquals(anchorRight, after[0] + after[2], 1e-4f, "the right edge stays");
		editor.press(handle[0], handle[1]);
		editor.handle(Element.ABILITIES, handle);
		assertTrue(editor.press(handle[0], handle[1]));
		editor.drag(LEFT - 5, handle[1]);
		editor.release();
		assertTrue(editor.layout().scale(Element.ABILITIES) <= TouchHudLayout.ABILITIES_MAX_SCALE + 1e-6f);
	}

	@Test
	void theMovedBlockIsKeptAndReadBackLikeTheStick() {
		final TouchHudEditor editor = editor();
		assertTrue(editor.press(BLOCK[0] + 0.1f, BLOCK[1] + 0.1f));
		editor.drag(BLOCK[0] + 0.05f, BLOCK[1] + 0.12f);
		editor.release();
		final TouchHudLayout layout = editor.layout();
		layout.set(Element.ABILITIES, layout.offsetX(Element.ABILITIES), layout.offsetY(Element.ABILITIES), 1.2f);
		assertFalse(layout.isUsual(Element.ABILITIES));
		final String stored = layout.toIni();
		assertTrue(stored.contains("A:"), stored);
		final TouchHudLayout read = TouchHudLayout.parse(stored);
		assertEquals(layout, read);
		assertEquals(1.2f, read.scale(Element.ABILITIES), 1e-4f);
		assertTrue(TouchHudLayout.parse(new TouchHudLayout().toIni()).isUsual(Element.ABILITIES),
				"layouts saved before the block keep it in its usual place");
	}

	@Test
	void theLauncherEditorsLeaveTheBlockAlone() {
		final TouchHudEditor editor = new TouchHudEditor(new TouchHudLayout(), LEFT, RIGHT, TOP, FREE_BOTTOM, FREE_TOP);
		editor.restrictTo(Element.GROUPS, Element.SHIFT, Element.IDLE, Element.HEROES);
		assertFalse(editor.isEditable(Element.ABILITIES));
		editor.reset();
		assertTrue(editor.layout().isUsual(Element.ABILITIES));
	}

	@Test
	void mirrorIsOfferedOnlyWhereAnEditedButtonMoves() {
		assertFalse(editor().canMirror(), "the stick and the block keep their side");
		final TouchHudEditor buttons = editor();
		buttons.restrictTo(Element.GROUPS, Element.SHIFT, Element.IDLE, Element.HEROES);
		assertTrue(buttons.canMirror());
	}
}
