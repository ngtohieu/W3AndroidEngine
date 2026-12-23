package com.etheller.warsmash.parsers.jass.triggers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;

class UnitGroupTest {

	private static CUnit unit(final int handleId) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "handleId", handleId);
		// as for units made after the start: the newest has the lowest
		unit.setSlot(-handleId);
		return unit;
	}

	private static CUnitType type(final boolean hero) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "hero", hero);
		return type;
	}

	private static List<Integer> handleIds(final Iterable<CUnit> units) {
		final List<Integer> ids = new ArrayList<>();
		for (final CUnit unit : units) {
			ids.add(unit.getHandleId());
		}
		return ids;
	}

	@Test
	void keepsUnitsNewestFirstWhateverTheAddOrder() {
		final UnitGroup group = new UnitGroup(1);
		for (final int handleId : new int[] { 105, 101, 110, 103, 108, 102 }) {
			group.add(unit(handleId));
		}
		assertEquals(Arrays.asList(110, 108, 105, 103, 102, 101), handleIds(group));
		assertEquals(110, group.get(0).getHandleId());
	}

	@Test
	void unitsMadeBeforeTheStartComeAfterLaterOnesGroupedByType() {
		final CUnitType typeA = type(false);
		final CUnitType typeB = type(false);
		final List<CUnit> made = new ArrayList<>();
		for (final CUnitType type : new CUnitType[] { typeA, typeB, typeA, typeB, typeA }) {
			final CUnit unit = unit(10 + made.size());
			unit.setSlot(1 + made.size());
			TestObjects.set(unit, "unitType", type);
			made.add(unit);
		}
		made.add(unit(20));
		TestObjects.set(made.get(5), "unitType", typeA);
		// a search of the whole game offers the newest first
		final UnitGroup group = new UnitGroup(1);
		for (int i = made.size() - 1; i >= 0; i--) {
			group.add(made.get(i));
		}
		assertEquals(Arrays.asList(20, 10, 12, 14, 11, 13), handleIds(group));
	}

	@Test
	void addAllKeepsTheSameOrder() {
		final UnitGroup group = new UnitGroup(1);
		group.add(unit(104));
		group.addAll(Arrays.asList(unit(101), unit(107), unit(103)));
		assertEquals(Arrays.asList(107, 104, 103, 101), handleIds(group));
	}

	@Test
	void copyForForGroupHasTheSameOrder() {
		final UnitGroup group = new UnitGroup(1);
		for (final int handleId : new int[] { 3, 9, 1, 7 }) {
			group.add(unit(handleId));
		}
		assertEquals(handleIds(group), handleIds(new ArrayList<>(group)));
	}

	@Test
	void removedUnitsLeaveTheGroup() {
		final UnitGroup group = new UnitGroup(1);
		final CUnit removed = unit(105);
		group.add(unit(101));
		group.add(removed);
		group.add(unit(109));
		TestObjects.set(removed, "removedFromGame", true);
		UnitGroup.unitRemoved();
		assertEquals(2, group.size());
		assertFalse(group.contains(removed));
		assertEquals(Arrays.asList(109, 101), handleIds(group));
		assertEquals(Arrays.asList(109, 101), handleIds(new ArrayList<>(group)));
	}

	@Test
	void emptyAfterAllMembersAreRemoved() {
		final UnitGroup group = new UnitGroup(1);
		final CUnit only = unit(100);
		group.add(only);
		assertFalse(group.isEmpty());
		TestObjects.set(only, "removedFromGame", true);
		UnitGroup.unitRemoved();
		assertTrue(group.isEmpty());
	}

	@Test
	void aUnitThatIsInTheGroupStaysOnceWhereItIs() {
		for (final int size : new int[] { 3, 200 }) {
			final UnitGroup group = new UnitGroup(1);
			final CUnit[] units = new CUnit[size];
			for (int i = 0; i < size; i++) {
				units[i] = unit(100 + i);
				group.add(units[i]);
			}
			final List<Integer> before = handleIds(group);
			assertEquals(size, before.size());
			for (final CUnit unit : units) {
				group.add(unit);
			}
			assertEquals(size, group.size());
			assertEquals(before, handleIds(group));
		}
	}

	@Test
	void manyUnitsStandWhereAWalkOverTheGroupWouldPutThem() {
		final java.util.Random random = new java.util.Random(19);
		for (int round = 0; round < 3000; round++) {
			final CUnitType[] types = new CUnitType[1 + random.nextInt(6)];
			for (int i = 0; i < types.length; i++) {
				types[i] = type(random.nextInt(4) == 0);
			}
			final UnitGroup group = new UnitGroup(1);
			final ListGroup old = new ListGroup();
			final int size = 1 + random.nextInt(60);
			for (int i = 0; i < size; i++) {
				if (!old.isEmpty() && (random.nextInt(12) == 0)) {
					group.add(old.get(random.nextInt(old.size())));
					continue;
				}
				final CUnit unit = unit(1 + i);
				unit.setSlot(((i * 37) % 61) - 30);
				TestObjects.set(unit, "unitType", types[random.nextInt(types.length)]);
				group.add(unit);
				old.add(unit);
				if (random.nextInt(25) == 0) {
					assertEquals(handleIds(old), handleIds(group));
				}
				if (random.nextInt(40) == 0) {
					final CUnit removed = old.get(random.nextInt(old.size()));
					old.remove(removed);
					group.remove(removed);
				}
			}
			assertEquals(handleIds(old), handleIds(group));
		}
	}

	/** A save or the interface may read a group at any time, on one computer only. */
	@Test
	void theOrderDoesNotDependOnWhenTheGroupIsRead() {
		final CUnitType typeA = type(false);
		final CUnitType typeB = type(false);
		final List<List<Integer>> orders = new ArrayList<>();
		for (final boolean read : new boolean[] { true, false }) {
			final CUnit[] units = { unit(1), unit(2), unit(3) };
			for (final CUnit unit : units) {
				TestObjects.set(unit, "unitType", typeA);
			}
			TestObjects.set(units[2], "unitType", typeB);
			final UnitGroup group = new UnitGroup(1);
			group.add(units[0]);
			group.add(units[2]);
			group.add(units[1]);
			if (read) {
				assertEquals(3, group.size());
			}
			TestObjects.set(units[1], "unitType", typeB);
			UnitGroup.unitTypeChanged();
			orders.add(handleIds(group));
		}
		assertEquals(Arrays.asList(2, 1, 3), orders.get(0));
		assertEquals(orders.get(0), orders.get(1));
	}

	/** The group as it was before the membership index: a plain list with linear scans and a prune on every read. */
	private static final class ListGroup extends ArrayList<CUnit> {
		@Override
		public boolean add(final CUnit unit) {
			int index = unit.getUnitType().isHero() ? 0 : super.size();
			for (int i = 0; i < super.size(); i++) {
				final CUnit other = super.get(i);
				if ((other.getUnitType() == unit.getUnitType()) && (other.getSlot() > unit.getSlot())) {
					index = i;
					break;
				}
			}
			super.add(index, unit);
			return true;
		}

		void prune() {
			removeIf(unit -> unit.isRemovedFromGame());
		}
	}

	@Test
	void membershipIndexMatchesTheListUnderRandomOperations() {
		final java.util.Random random = new java.util.Random(7);
		final CUnit[] pool = new CUnit[120];
		final CUnitType[] types = { type(false), type(false), type(true), type(false), type(true) };
		for (int i = 0; i < pool.length; i++) {
			pool[i] = unit(100 + i);
			pool[i].setSlot(((i * 77) % 241) - 100);
			TestObjects.set(pool[i], "unitType", types[random.nextInt(types.length)]);
		}
		final UnitGroup group = new UnitGroup(1);
		final ListGroup old = new ListGroup();
		for (int step = 0; step < 8000; step++) {
			final CUnit unit = pool[random.nextInt(pool.length)];
			switch (random.nextInt(12)) {
			case 0:
			case 1:
			case 2:
			case 9:
			case 10:
			case 11:
				if (!group.contains(unit)) {
					group.add(unit);
				}
				if (!old.contains(unit)) {
					old.add(unit);
				}
				break;
			case 3:
			case 4:
				assertEquals(old.remove(unit), group.remove(unit));
				break;
			case 5:
				if (!old.isEmpty()) {
					final int index = random.nextInt(old.size());
					assertEquals(old.remove(index), group.remove(index));
				}
				break;
			case 6: {
				final UnitGroup other = new UnitGroup(2);
				final ListGroup otherOld = new ListGroup();
				for (int i = 0; i < 6; i++) {
					final CUnit added = pool[random.nextInt(pool.length)];
					if (!other.contains(added)) {
						other.add(added);
						otherOld.add(added);
					}
				}
				group.removeAll(other);
				old.removeAll(otherOld);
				break;
			}
			case 7:
				if (random.nextInt(8) == 0) {
					TestObjects.set(unit, "unitType", types[random.nextInt(types.length)]);
					UnitGroup.unitTypeChanged();
				}
				else if (random.nextInt(25) == 0) {
					old.clear();
					group.clear();
				}
				else if (!unit.isRemovedFromGame() && (random.nextInt(12) == 0)) {
					TestObjects.set(unit, "removedFromGame", true);
					UnitGroup.unitRemoved();
					old.prune();
				}
				break;
			default:
				break;
			}
			old.prune();
			assertEquals(old.size(), group.size());
			assertEquals(old.isEmpty(), group.isEmpty());
			assertEquals(handleIds(old), handleIds(group));
			for (final CUnit probe : pool) {
				assertEquals(old.contains(probe), group.contains(probe));
				assertEquals(old.indexOf(probe), group.indexOf(probe));
			}
			if (!old.isEmpty()) {
				assertEquals(old.get(0), group.get(0));
				assertEquals(old.get(old.size() - 1), group.get(group.size() - 1));
			}
		}
	}
}
