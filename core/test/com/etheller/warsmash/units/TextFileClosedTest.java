package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.ClosingStream;
import com.etheller.warsmash.units.custom.WTSFile;
import com.etheller.warsmash.util.StringBundle;

/** The text files of the game data and of a map are closed by what reads them, whether or not they can be read. */
class TextFileClosedTest {
	private static byte[] bytes(final String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}

	@Test
	void ofATable() throws IOException {
		final byte[] file = bytes("[hfoo]\r\nName=Footman\r\n");
		final ClosingStream whole = ClosingStream.of(file);
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readTXT(whole, true);
		assertEquals("Footman", table.get("hfoo").getField("Name"));
		assertTrue(whole.closed);

		final ClosingStream broken = ClosingStream.breakingAfter(file);
		assertThrows(IOException.class, () -> new DataTable(StringBundle.EMPTY).readTXT(broken, true));
		assertTrue(broken.closed, "after a failed reading");
	}

	@Test
	void ofTheStringsOfAMap() throws IOException {
		final byte[] file = bytes("STRING 1\r\n{\r\nFootman\r\n}\r\n");
		final ClosingStream whole = ClosingStream.of(file);
		assertEquals("Footman", new WTSFile(whole).get(1));
		assertTrue(whole.closed);

		final ClosingStream broken = ClosingStream.breakingAfter(file);
		assertThrows(IOException.class, () -> new WTSFile(broken));
		assertTrue(broken.closed, "after a failed reading");
	}
}
