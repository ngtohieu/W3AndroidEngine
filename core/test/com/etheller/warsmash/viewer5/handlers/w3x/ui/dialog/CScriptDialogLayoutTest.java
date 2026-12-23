package com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;

/** The measured layout: a box as tall as its content, 0.015 under the title and 0.004 between the buttons. */
class CScriptDialogLayoutTest {
	private static final float TOP = 0.4f;
	private static final float TITLE_INSET = 0.030f;
	private static final float TITLE = 0.015f;

	private static final class Box extends SimpleFrame {
		private Box() {
			super("ScriptDialog", null);
			this.renderBounds.set(0, 0, 0.2f, TOP);
		}

		@Override
		public void positionBounds(final GameUI gameUI, final Viewport viewport) {
			this.renderBounds.height = getAssignedHeight();
		}
	}

	private static float boxHeight(final int buttons) {
		final Box box = new Box();
		final StringFrame title = TestObjects.allocate(StringFrame.class);
		float bottom = TOP - TITLE_INSET - TITLE;
		TestObjects.set(title, "renderBounds", new Rectangle(0, bottom, 0.1f, TITLE));
		final SimpleFrame last = new SimpleFrame("ScriptDialogButton", null);
		for (int i = 0; i < buttons; i++) {
			bottom -= (i == 0 ? CScriptDialog.FIRST_BUTTON_GAP : CScriptDialog.BUTTON_GAP) + CScriptDialog.BUTTON_HEIGHT;
		}
		TestObjects.set(last, "renderBounds", new Rectangle(0, bottom, 0.1f, CScriptDialog.BUTTON_HEIGHT));
		CScriptDialog.fitBox(null, null, box, title, last);
		return box.getAssignedHeight();
	}

	@Test
	void theGapsAreTheMeasuredOnes() {
		assertEquals(0.034f, CScriptDialog.BUTTON_HEIGHT);
		assertEquals(0.015f, CScriptDialog.FIRST_BUTTON_GAP);
		assertEquals(0.004f, CScriptDialog.BUTTON_GAP);
	}

	@Test
	void theBoxIsAsTallAsItsContent() {
		assertEquals(0.124f, boxHeight(1), 0.00001f);
		assertEquals(0.162f, boxHeight(2), 0.00001f);
		assertEquals(0.200f, boxHeight(3), 0.00001f);
	}
}
