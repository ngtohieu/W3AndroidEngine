package com.etheller.warsmash.units.custom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

/**
 * String table headers as 1.29 reads them, measured with damaged map string tables like the Reforged campaign locale
 * files ("STRING <text>3", a byte order mark encoded twice).
 */
class WTSFileHeaderTest {
	private static WTSFile parse(final byte[] prefix, final String... entries) throws Exception {
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(prefix);
		for (int i = 0; i < entries.length; i += 2) {
			out.write((entries[i] + "\r\n{\r\n" + entries[i + 1] + "\r\n}\r\n\r\n").getBytes(StandardCharsets.UTF_8));
		}
		return new WTSFile(new ByteArrayInputStream(out.toByteArray()));
	}

	@Test
	void aByteOrderMarkEncodedTwiceKeepsTheFirstEntry() throws Exception {
		final byte[] twice = { (byte) 0xC3, (byte) 0xAF, (byte) 0xC2, (byte) 0xBB, (byte) 0xC2, (byte) 0xBF };
		final WTSFile wts = parse(twice, "STRING 1", "Player 1", "STRING 2", "Force 1");
		assertEquals("Player 1", wts.get(1));
		assertEquals("Force 1", wts.get(2));
	}

	@Test
	void theKeyIsTheFirstDigitsAfterTheWord() throws Exception {
		final WTSFile wts = parse(new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF }, //
				"STRING 0", "Zero", //
				"STRING 120abc", "Twelve", //
				"STRING Por decreto real3", "Header", //
				"STRING  140", "Forty", //
				"junkSTRING 160", "Junk", //
				"STRING170", "NoSpace", //
				"STRING -190", "Minus", //
				"STRING abc210", "TextThenDigits", //
				"STRING x22y33", "TwoNumbers", //
				"STRING 240 250", "SpaceBetween", //
				"STRING\t260", "Tab", //
				"STRING abc", "NoDigits", //
				"STRING 270", "After");
		assertEquals("Zero", wts.get(0));
		assertEquals("Twelve", wts.get(120));
		assertEquals("Header", wts.get(3));
		assertEquals("Forty", wts.get(140));
		assertEquals("Junk", wts.get(160));
		assertNull(wts.get(170));
		assertEquals("Minus", wts.get(190));
		assertEquals("TextThenDigits", wts.get(210));
		assertEquals("TwoNumbers", wts.get(22));
		assertNull(wts.get(33));
		assertEquals("SpaceBetween", wts.get(240));
		assertNull(wts.get(250));
		assertEquals("Tab", wts.get(260));
		assertEquals("After", wts.get(270));
	}

	@Test
	void theFirstEntryOfAKeyStays() throws Exception {
		final WTSFile wts = parse(new byte[0], "STRING 150", "First", "STRING 150", "Second",
				"STRING 3", "Player 2", "STRING Text3", "Header");
		assertEquals("First", wts.get(150));
		assertEquals("Player 2", wts.get(3));
	}

	@Test
	void theLettersOfAnotherScriptAreListedTheMostFrequentFirst() throws Exception {
		final WTSFile wts = parse(new byte[0], "STRING 1", "Abc \u0434\u0430, \u0434", "STRING 2", "\u00e4 \u0434\u0430 ~");
		assertEquals("\u0434\u0430\u00e4", wts.foreignLetters());
	}

	@Test
	void linesBetweenTheHeaderAndTheTextAreSkipped() throws Exception {
		final WTSFile wts = new WTSFile(new ByteArrayInputStream(
				"STRING 200\r\nZ\r\n{\r\nLineBetween\r\n}\r\n".getBytes(StandardCharsets.UTF_8)));
		assertEquals("LineBetween", wts.get(200));
	}
}
