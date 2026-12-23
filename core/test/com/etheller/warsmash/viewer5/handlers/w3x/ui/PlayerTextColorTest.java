package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PlayerTextColorTest {
	/** The text colours as they have always been; yellow and orange are not those of the launcher. */
	private static final String TEXT = "ff0303 0042ff 1ce6b9 540081 fffc01 feba0e 20c000 e55bb0 959697 7ebff1 106246 4e2a04 "
			+ "9b0000 0000c3 00eaff be00fe ebcd87 f8a48b bfff80 dcb9eb 504f55 ebf0ff 00781e a46f33";

	@Test
	void theTextColoursOfThePlayers() {
		final String[] text = TEXT.split(" ");
		for (int i = 0; i < text.length; i++) {
			assertEquals(text[i], MeleeChat.playerTextHex(i));
			assertEquals((int) Long.parseLong(text[i] + "ff", 16), MeleeChat.playerTextColorRgba(i));
		}
		for (final int none : new int[] { -1, text.length }) {
			assertEquals("959697", MeleeChat.playerTextHex(none));
			assertEquals(0x959697ff, MeleeChat.playerTextColorRgba(none));
		}
	}
}
