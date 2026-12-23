package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The key marks in the titles of translated game data. */
class TranslatedKeyMarkTest {
	@Test
	void aKeyInFullWidthBracketsIsReplacedWhereItIs() {
		assertEquals("\u5723\u5149\uFF08|cffffcc00Q|r\uFF09 - [Level 1]",
				CustomKeys.retip("\u5723\u5149\uFF08|cffffcc00T|r\uFF09 - [Level 1]", "T", "Q"));
	}

	@Test
	void aLetterWhoseLowerCaseIsLongerMovesNoMark() {
		assertEquals("\u0130\u0130 Hareket (|cffffcc00Q|r)",
				CustomKeys.retip("\u0130\u0130 Hareket (|CFFFFCC00M|R)", "M", "Q").replace("|CFFFFCC00", "|cffffcc00")
						.replace("|R", "|r"));
		assertEquals("\u0130\u0130 Hareket (|cffffcc00Q|r)",
				CustomKeys.titled("\u0130\u0130 Hareket (|cffffcc00M|r)", "M", "Q"));
	}
}
