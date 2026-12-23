package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class SlkFileTest {
	@Test
	void emptyCellHoldsNothing() {
		final SlkFile file = new SlkFile("ID;P\nC;X1;Y1;K\"a\"\nC;X2;K\nC;X3;K2.5\n");
		assertEquals("a", file.rows.get(0).get(0));
		assertNull(file.rows.get(0).get(1));
		assertEquals(2.5f, file.rows.get(0).get(2));
	}

	/** A cell of an impossible row or column would take gigabytes for the empty ones before it. */
	@Test
	void aCellFarOutsideTheTableIsRefused() {
		for (final String cell : Arrays.asList("C;X1;Y2147483647;K1", "C;X2147483647;Y1;K1", "C;X9999999;Y1;K1",
				"C;X1;Y9999999;K1", "C;X0;Y1;K1", "C;X1;Y-1;K1", "C;X99999999999;K1")) {
			assertThrows(IllegalArgumentException.class, () -> new SlkFile("ID;P\n" + cell + "\n"), cell);
		}
	}

	/** Many cells, each within reach, are no way around that. */
	@Test
	void manyFarCellsAreRefusedTogether() {
		final StringBuilder text = new StringBuilder("ID;P\n");
		for (int row = 1; row <= 5000; row++) {
			text.append("C;X4000;Y").append(row).append(";K1\n");
		}
		assertThrows(IllegalArgumentException.class, () -> new SlkFile(text.toString()));
	}

	@Test
	void anEmptyLineIsNoDamage() {
		assertEquals("a", new SlkFile("ID;P\n\nC;X1;Y1;K\"a\"\n").rows.get(0).get(0));
	}

	@Test
	void aTableCutOrChangedAnywhereReadsOrIsRefusedByName() {
		final String text = "ID;PWXL;N;E\nB;X3;Y3;D0\nC;Y1;X1;K\"code\"\nC;X2;K\"AnimationEventCode\"\n"
				+ "C;Y2;X1;K\"one\"\nC;X2;K\"AAAA\"\nC;X3;K1.5\nC;Y3;X1;KTRUE\nE\n";
		for (int at = 3; at < text.length(); at++) {
			read(text.substring(0, at));
			for (final String other : Arrays.asList("", "\"", ";", "\n", "-1", "2147483647", "K", "X", "Y9999999", "\0")) {
				read(text.substring(0, at) + other + text.substring(at + 1));
			}
		}
	}

	private static void read(final String text) {
		try {
			new MappedData(text);
		}
		catch (final IllegalArgumentException e) {
			assertEquals(IllegalArgumentException.class, e.getClass(), text);
		}
	}
}
