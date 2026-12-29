package com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** How high the box of a dialog is and where its content starts, for a title of one line and 0 to 3 buttons. */
class CScriptDialogLayoutTest {
	private static void assertBox(final float height, final float inset, final float content) {
		assertEquals(height, CScriptDialog.boxHeight(content), 0.00001f);
		assertEquals(inset, CScriptDialog.titleInset(content), 0.00001f);
	}

	@Test
	void theBoxIsAWholeNumberOfTilesAroundItsContent() {
		assertBox(0.096f, 0.030f, 0.086f);
		assertBox(0.144f, 0.042f, 0.120f);
		assertBox(0.192f, 0.0475f, 0.157f);
		assertBox(0.240f, 0.053f, 0.194f);
		assertBox(0.144f, 0.030f, 0.144f);
	}
}
