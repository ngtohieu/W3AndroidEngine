package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.util.HandleReferences;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/** The id of a unit that is gone stays the script's, the unit itself goes with its last holder. */
class GoneUnitTest {
	private static CUnit unit(final HandleIdAllocator allocator) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		return new CUnit(allocator.createHandleId(), 3, 10, 20, 100f, War3ID.fromString("hfoo"), 0f, 50f, 100, 1f, 50,
				270, 522, 0, type);
	}

	private static void remove(final HandleIdAllocator allocator, final CUnit unit) {
		TestObjects.set(unit, "removedFromGame", true);
		allocator.release(unit);
		allocator.endStep();
	}

	private static Object entry(final HandleIdAllocator allocator, final int id) {
		return TestObjects.call(allocator, "scriptHandles", new Class<?>[0]) == null ? null
				: ((com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ScriptHandleTable) TestObjects
						.call(allocator, "scriptHandles", new Class<?>[0])).get(0, id);
	}

	@Test
	void aHeldUnitIsFoundAsItself() {
		final HandleIdAllocator allocator = new HandleIdAllocator();
		final CUnit unit = unit(allocator);
		final int id = allocator.handleIdOf(unit);
		unit.keepHandleId();
		remove(allocator, unit);
		assertTrue(entry(allocator, id) instanceof GoneUnit);
		assertSame(unit, allocator.handleOfId(id, "unit"));
		assertEquals(id, allocator.handleIdOf(unit));
		assertTrue(entry(allocator, id) instanceof GoneUnit);
		allocator.beginSave();
		allocator.endSave();
		assertSame(unit, allocator.handleOfId(id, "unit"));
	}

	@Test
	void anIdNothingElseHoldsReadsAsAUnitThatIsGone() throws InterruptedException {
		final HandleIdAllocator allocator = new HandleIdAllocator();
		CUnit unit = unit(allocator);
		final int id = allocator.handleIdOf(unit);
		unit.keepHandleId();
		remove(allocator, unit);
		final WeakReference<CUnit> left = new WeakReference<>(unit);
		unit = null;
		for (int i = 0; (i < 50) && (left.get() != null); i++) {
			System.gc();
			Thread.sleep(10);
		}
		assertNull(left.get());
		final CUnit first = (CUnit) allocator.handleOfId(id, "unit");
		assertTrue(first.isGoneFromGame() && first.isHidden() && first.isDead());
		assertEquals(id, allocator.handleIdOf(first));
		assertEquals(War3ID.fromString("hfoo"), first.getTypeId());
		assertEquals(3, first.getPlayerIndex());
		assertSame(first, allocator.handleOfId(id, "unit"));
		allocator.release(first);
		allocator.endStep();
		assertTrue(id != allocator.createHandleId());
		assertSame(first, allocator.handleOfId(id, "unit"));
	}

	@Test
	void anIdThatIsNotKeptIsFreedAsBefore() {
		final HandleIdAllocator allocator = new HandleIdAllocator();
		final CUnit unit = unit(allocator);
		final int id = allocator.handleIdOf(unit);
		HandleReferences.change(unit, 1);
		remove(allocator, unit);
		assertSame(unit, entry(allocator, id));
		HandleReferences.change(unit, -1);
		allocator.endStep();
		assertNull(allocator.handleOfId(id, "unit"));
		assertEquals(id, allocator.createHandleId());
	}

	@Test
	void aUnitGoneBeforeTheGameWasLoadedIsLetGoToo() {
		final HandleIdAllocator allocator = new HandleIdAllocator();
		final CUnit unit = unit(allocator);
		final int id = allocator.handleIdOf(unit);
		TestObjects.set(unit, "removedFromGame", true);
		unit.keepHandleId();
		assertSame(unit, entry(allocator, id));
		allocator.endStep();
		assertTrue(entry(allocator, id) instanceof GoneUnit);
	}

	/**
	 * A sleeping script may ask a gone unit for its id when the id was given back already. What the number then stands for
	 * must not hang on whether the unit is still in memory.
	 */
	@Test
	void aUnitAskedForItsIdAfterItWasFreedIsNotFoundByIt() {
		final HandleIdAllocator allocator = new HandleIdAllocator();
		final CUnit unit = unit(allocator);
		final int id = allocator.handleIdOf(unit);
		remove(allocator, unit);
		assertNull(allocator.handleOfId(id, "unit"));
		assertEquals(id, allocator.handleIdOf(unit));
		assertNull(entry(allocator, id));
		assertNull(allocator.handleOfId(id, "unit"));
		final CUnit next = unit(allocator);
		assertEquals(id, allocator.handleIdOf(next));
		assertEquals(id, allocator.handleIdOf(unit));
		assertSame(next, allocator.handleOfId(id, "unit"));
	}
}
