package com.etheller.warsmash.viewer5.handlers.w3x.ui.mapsetup;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.DataTable;

class MapListContainerTest {
	/** Without the configuration a list cannot use the kept one, and opened every map each time the menu was made. */
	@Test
	void everyListOfTheMenuIsMadeFromTheKeptOne() {
		for (final Constructor<?> constructor : MapListContainer.class.getConstructors()) {
			assertTrue(Arrays.asList(constructor.getParameterTypes()).contains(DataTable.class), constructor.toString());
		}
	}
}
