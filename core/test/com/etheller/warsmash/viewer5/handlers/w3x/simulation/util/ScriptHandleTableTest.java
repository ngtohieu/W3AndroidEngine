package com.etheller.warsmash.viewer5.handlers.w3x.simulation.util;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;

class ScriptHandleTableTest {
	private static final int BASE = 0x100000;
	/** Above the ids that have one array for them all. */
	private static final int FIRST = BASE + (1 << 21);

	@Test
	void blocksOfIdsThatWereAllGivenBackAreLetGo() {
		final ScriptHandleTable table = new ScriptHandleTable(BASE);
		final int kept = 40;
		for (int i = 0; i < 500000; i++) {
			table.put(0, FIRST + i, "handle " + i);
			// every tenth of the first thousand stays, of the later ones only the last few
			if ((i >= kept) && (((i - kept) % 10 != 0) || (i > 1000))) {
				table.remove(0, (FIRST + i) - kept);
			}
		}
		for (int i = 0; i < 500000; i++) {
			final Object found = table.get(0, FIRST + i);
			if (((i % 10) == 0 && i <= 960) || (i >= (500000 - kept))) {
				assertSame(String.class, found.getClass());
				assertTrue(found.equals("handle " + i));
			}
			else {
				assertNull(found, "at " + i);
			}
		}
		int blocks = 0;
		for (final Object[] block : (Object[][]) TestObjects.get(table, "slots")) {
			blocks += block == null ? 0 : 1;
		}
		assertTrue(blocks <= 20, "blocks " + blocks);
	}
}
