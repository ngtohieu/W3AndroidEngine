package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ClassicHudSizesTest {
	/** At 1280x720 the panel is 216 pixels wide; the original's queue slots are 35.3 apart, their rows 35 and 78 up. */
	@Test
	void theClassicQueueSlotsAreTheOriginals() {
		assertEquals(35.3f, (40 * 216 * MeleeUIInfoPanel.queueScaleX(false)) / 256, 0.3f);
		assertEquals(35f, (38.5f * 216 * MeleeUIInfoPanel.queueScaleY(false)) / 256, 0.6f);
		assertEquals(78.5f, (85 * 216 * MeleeUIInfoPanel.queueScaleY(false)) / 256, 0.6f);
	}

	/** 768 pixels high: the original's name and bars stand 8 pixels under the FDF's, "Status:" 4 under ours. */
	@Test
	void theClassicTopLinesAndStatusStandWhereTheOriginalsDo() {
		assertEquals(8f, (MeleeUIInfoPanel.topLinesDrop(false) * 768) / 0.6f, 0.5f);
		assertEquals(4.5f, ((0.017f - MeleeUIInfoPanel.statusBottom(false) - (MeleeUIInfoPanel.statusHeight(false) / 2))
				* 768) / 0.6f, 0.5f);
		assertEquals(0f, MeleeUIInfoPanel.topLinesDrop(true));
		assertEquals(0.012f, MeleeUIInfoPanel.statusBottom(true));
	}

	@Test
	void theClassicMessageLettersAreTheOriginalsSize() {
		assertEquals(0.89f, MeleeUIMessages.gameMessageGlyphScale(false), 0.001f);
		assertEquals(0.8f, MeleeUIMessages.gameMessageGlyphScale(true), 0.001f);
	}
}
