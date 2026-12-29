package com.etheller.warsmash.launcher;

/** Maps as the catalog reads them, for the tests of the pages. */
public final class TestMaps {
	private TestMaps() {
	}

	/** @param types who plays each slot: 1 a user, 2 a computer */
	public static GameCatalog.MapDetails withSlots(final boolean fixed, final int... types) {
		final GameCatalog.MapDetails details = new GameCatalog.MapDetails("Maps/test.w3x");
		details.fixedSettings = fixed;
		details.customForces = fixed;
		for (int i = 0; i < types.length; i++) {
			details.slots.add(new GameCatalog.Slot(i, types[i], 1, "Player " + i));
		}
		return details;
	}
}
