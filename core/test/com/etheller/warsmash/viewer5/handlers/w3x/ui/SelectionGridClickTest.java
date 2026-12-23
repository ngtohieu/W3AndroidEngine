package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class SelectionGridClickTest {
	private static final String A = "footman A";
	private static final String B = "footman B";
	private static final String C = "knight C";
	private static final List<String> SELECTED = Arrays.asList(A, B, C);

	private static String type(final String unit) {
		return unit.substring(0, unit.indexOf(' '));
	}

	private static List<String> click(final String clicked, final String active, final boolean shift,
			final boolean control) {
		return SelectionGridClick.selectionAfter(SELECTED, clicked, shift, control,
				type(clicked).equals(active), unit -> type(unit).equals(type(clicked)));
	}

	@Test
	void aUnitOfTheActiveSubgroupIsSelectedAloneWithOneClick() {
		assertEquals(Arrays.asList(A), click(A, "footman", false, false));
		assertEquals(Arrays.asList(B), click(B, "footman", false, false));
	}

	@Test
	void aUnitOfAnotherSubgroupOnlyMakesItActive() {
		assertNull(click(C, "footman", false, false));
		assertEquals(Arrays.asList(C), click(C, "knight", false, false));
	}

	@Test
	void shiftTakesTheUnitOutOfAnySubgroup() {
		assertEquals(Arrays.asList(A, C), click(B, "footman", true, false));
		assertEquals(Arrays.asList(A, B), click(C, "footman", true, false));
	}

	private static String lead(final String lead, final String... selection) {
		return SelectionGridClick.leadAfter(Arrays.asList(selection), lead, unit -> type(unit).equals(type(lead)));
	}

	@Test
	void theActiveSubgroupStaysWhileOneOfItsTypeIsSelected() {
		assertEquals(C, lead(C, B, C));
		assertEquals("knight D", lead(C, A, B, "knight D"));
		assertEquals(B, lead(B, A, B, C));
		assertEquals(B, lead(A, B, C));
		assertEquals(A, lead(C, A, B));
		assertNull(lead(A));
	}

	@Test
	void shiftAndControlTakeTheWholeSubgroupOfTheUnitOut() {
		assertEquals(Arrays.asList(C), click(A, "footman", true, true));
		assertEquals(Arrays.asList(A, B), click(C, "footman", true, true));
	}

	@Test
	void controlKeepsTheWholeSubgroupOfTheUnit() {
		assertEquals(Arrays.asList(C), click(C, "footman", false, true));
		assertEquals(Arrays.asList(A, B), click(A, "knight", false, true));
	}
}
