package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.StringBundle;

/** Damaged tables end in a named error or lose only what is damaged. */
class DataTableDamagedTest {
	private static ByteArrayInputStream stream(final String text) {
		return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
	}

	@Test
	void aTextFieldBeforeTheFirstSectionIsSkipped() throws Exception {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readTXT(stream("Name=lost\r\n[hfoo]\r\nName=Footman\r\n"), true);
		assertEquals("Footman", table.get("hfoo").getField("Name"));
	}

	@Test
	void aCutSlkTableIsAnIOException() {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		assertThrows(IOException.class, () -> table.readSLK(stream("ID;PWXL;N;E\r\n")));
	}

	/** The names of the columns are kept by their number, which would take gigabytes for an impossible one. */
	@Test
	void anImpossibleColumnIsAnIOException() {
		for (final String cells : new String[] { "C;X2147483647;Y1;K\"a\"", "C;Y1;X2147483647;K\"a\"",
				"C;X1;Y1;K\"a\"\r\nC;X100000000;K\"b\"" }) {
			final DataTable table = new DataTable(StringBundle.EMPTY);
			assertThrows(IOException.class,
					() -> table.readSLK(stream("ID;PWXL;N;E\r\nB;X3;Y3;D0\r\n" + cells + "\r\nE\r\n")), cells);
		}
	}

	@Test
	void anImpossibleNumberOfColumnsIsNotTakenAtItsWord() throws Exception {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readSLK(stream("ID;PWXL;N;E\r\nB;X2147483647;Y3;D0\r\nC;Y1;X1;K\"id\"\r\nC;X2;K\"hp\"\r\n"
				+ "C;Y2;X1;K\"hfoo\"\r\nC;X2;K420\r\nE\r\n"));
		assertEquals("420", table.get("hfoo").getField("hp"));
	}
}
