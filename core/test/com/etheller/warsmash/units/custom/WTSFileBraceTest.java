package com.etheller.warsmash.units.custom;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/**
 * The braces of a string table entry as 1.29 reads them: white space may stand before the opening brace (the Spanish
 * Reforged campaign tables have " {"), and the text ends at the first closing brace, wherever it stands.
 */
class WTSFileBraceTest {
	private static WTSFile parse(final String text) throws Exception {
		return new WTSFile(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void whiteSpaceBeforeTheOpeningBraceKeepsTheNextEntries() throws Exception {
		final WTSFile wts = parse("STRING 58\r\n {\r\n\u00a1Derrota!\r\n}\r\n\r\nSTRING 116\r\n{\r\nCairne\r\n}\r\n\r\n"
				+ "STRING 117\r\n\t{\r\nTwo\r\n}\r\n");
		assertEquals("\u00a1Derrota!", wts.get(58));
		assertEquals("Cairne", wts.get(116));
		assertEquals("Two", wts.get(117));
	}

	@Test
	void theTextEndsAtTheFirstClosingBrace() throws Exception {
		final WTSFile wts = parse("STRING 1\r\n{\r\nSix\r\n }\r\n\r\nSTRING 2\r\n{\r\nAb}cd\r\n}\r\n\r\n"
				+ "STRING 3\r\n{\r\nA{b\r\n}\r\n\r\nSTRING 4\r\n{Text\r\n}\r\n\r\nSTRING 5\r\n{\r\nEnd}\r\n\r\n"
				+ "STRING 6\r\n{\r\nLine1\r\nLine2\r\n\r\n}\r\n\r\nSTRING 7\r\n{ lead\r\nTen\r\n}\r\n");
		assertEquals("Six\r\n ", wts.get(1));
		assertEquals("Ab", wts.get(2));
		assertEquals("A{b", wts.get(3));
		assertEquals("Text", wts.get(4));
		assertEquals("End", wts.get(5));
		assertEquals("Line1\r\nLine2\r\n", wts.get(6));
		assertEquals(" lead\r\nTen", wts.get(7));
	}
}
