package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

class LanSelectScriptTest {
	private final List<String> sent = new ArrayList<>();

	private static CUnit unit(final int handleId, final int player, final String rawcode, final float life) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		return new CUnit(handleId, player, 0, 0, life, War3ID.fromString(rawcode), 0f, 50f, 100, 1f, 50, 270, 522, 0,
				type);
	}

	/** Plays the steps the way the run does and notes what was sent as "step -deselected +selected". */
	private void play(final LanSelectScript script, final int from, final int to, final List<CUnit> units) {
		for (int tick = from; tick <= to; tick++) {
			final int now = tick;
			if (script.isDue(tick)) {
				script.step(tick, units, (deselected, selected) -> this.sent
						.add(now + " -" + Arrays.toString(deselected) + " +" + Arrays.toString(selected)));
			}
		}
	}

	private static void assertEntry(final LanSelectScript.Entry entry, final int step, final String type,
			final int times) {
		assertEquals(step, entry.step);
		assertEquals(War3ID.fromString(type), entry.type);
		assertEquals(times, entry.times);
	}

	@Test
	void entriesAreReadInTheOrderOfTheirSteps() {
		final LanSelectScript one = LanSelectScript.parse("120:Hpal");
		assertEquals(1, one.entries().size());
		assertEntry(one.entries().get(0), 120, "Hpal", 1);

		final LanSelectScript three = LanSelectScript.parse("300:n000:2, 20:hfoo:1,100:Obla");
		assertEquals(3, three.entries().size());
		assertEntry(three.entries().get(0), 20, "hfoo", 1);
		assertEntry(three.entries().get(1), 100, "Obla", 1);
		assertEntry(three.entries().get(2), 300, "n000", 2);
	}

	@Test
	void badTextIsRefusedWithTheReason() {
		for (final String[] bad : new String[][] { { "", "it is not <step>:<rawcode>[:<times>]" },
				{ "20", "it is not <step>:<rawcode>[:<times>]" }, { "20:hfoo:1:1", "it is not" },
				{ "20:hfoo,", "it is not" }, { "x:hfoo", "\"x\" is not a number" }, { "-1:hfoo", "negative" },
				{ "20:hfo", "4 characters" }, { "20:hfoo:3", "1 or 2 times" }, { "20:hfoo:two", "not a number" },
				{ "20:hfoo:2,24:hpea", "step 24 comes before the double selection of step 20" } }) {
			final String message = assertThrows(IllegalArgumentException.class, () -> LanSelectScript.parse(bad[0]),
					bad[0]).getMessage();
			assertTrue(message.contains(bad[1]), message);
		}
	}

	@Test
	void theLivingUnitOfTheTypeWithTheLowestHandleIsChosenWhoeverOwnsIt() {
		final CUnit wanted = unit(7, 15, "Hpal", 100f);
		final List<CUnit> units = Arrays.asList(unit(9, 0, "Hpal", 100f), unit(3, 0, "Hpal", 0f),
				unit(2, 0, "hfoo", 100f), wanted, unit(8, 1, "Hpal", 100f));
		assertSame(wanted, LanSelectScript.choose(units, War3ID.fromString("Hpal")));
		assertNull(LanSelectScript.choose(units, War3ID.fromString("Obla")));
	}

	@Test
	void theSecondSelectionComesFourStepsAfterTheFirst() {
		play(LanSelectScript.parse("10:Hpal:2,20:hfoo"), 1, 30,
				Arrays.asList(unit(5, 15, "Hpal", 100f), unit(6, 0, "hfoo", 100f)));
		assertEquals(Arrays.asList("10 -[] +[5]", "14 -[5] +[]", "14 -[] +[5]", "20 -[5] +[6]"), this.sent);
	}

	@Test
	void aTypeNobodyHasSendsNothingAndIsNotAskedAgain() {
		final LanSelectScript script = LanSelectScript.parse("10:Hpal:2,15:hfoo");
		play(script, 1, 14, Collections.emptyList());
		assertTrue(this.sent.isEmpty());
		assertFalse(script.isDue(14));
		play(script, 15, 30, Arrays.asList(unit(5, 15, "Hpal", 100f), unit(6, 0, "hfoo", 100f)));
		assertEquals(Collections.singletonList("15 -[] +[6]"), this.sent);
	}
}
