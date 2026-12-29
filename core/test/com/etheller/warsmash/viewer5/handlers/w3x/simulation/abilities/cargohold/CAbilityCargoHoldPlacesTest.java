package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

class CAbilityCargoHoldPlacesTest {
	private final CAbilityCargoHold hold = new CAbilityCargoHold(1, null, null, 8, 0, 0,
			EnumSet.noneOf(CTargetType.class));
	private final CUnit transport = TestObjects.allocate(CUnit.class);
	private final CUnit a = TestObjects.allocate(CUnit.class);
	private final CUnit b = TestObjects.allocate(CUnit.class);
	private final CUnit c = TestObjects.allocate(CUnit.class);
	private final CUnit d = TestObjects.allocate(CUnit.class);
	private final CUnit e = TestObjects.allocate(CUnit.class);

	private void loadFour() {
		for (final CUnit unit : new CUnit[] { this.a, this.b, this.c, this.d }) {
			this.hold.addUnit(this.transport, unit);
		}
	}

	private void assertAboard(final CUnit... expected) {
		for (int i = 0; i < expected.length; i++) {
			assertSame(expected[i], this.hold.getUnit(i), "place " + i);
		}
	}

	@Test
	void theNextToBoardTakesTheLowestFreePlace() {
		loadFour();
		this.hold.removeUnit(this.b);
		this.hold.removeUnit(this.c);
		this.hold.addUnit(this.transport, this.e);
		assertAboard(this.a, this.e, this.d);
		this.hold.addUnit(this.transport, this.b);
		this.hold.addUnit(this.transport, this.c);
		assertAboard(this.a, this.e, this.b, this.d, this.c);
	}

	@Test
	void thePlacesCloseUpWhenTheUnloadLineEmpties() {
		loadFour();
		this.hold.startUnloadingAll();
		this.hold.removeUnit(this.b);
		this.hold.stopUnloadingAll();
		this.hold.addUnit(this.transport, this.e);
		assertAboard(this.a, this.c, this.d, this.e);
	}

	/** The data of a custom map can give a hold any capacity. */
	@Test
	void aHoldOfMoreThanSixtyFourEmpties() {
		for (int i = 0; i < 70; i++) {
			this.hold.addUnit(this.transport, TestObjects.allocate(CUnit.class));
		}
		assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
			while (!this.hold.isEmpty()) {
				this.hold.removeUnitAtIndex(this.transport, 0);
			}
		});
		loadFour();
		assertAboard(this.a, this.b, this.c, this.d);
	}

	@Test
	void aPassengerPastTheSixtyFourthLeavesTheFirstPlacesAsTheyAre() {
		loadFour();
		for (int i = 0; i < 66; i++) {
			this.hold.addUnit(this.transport, TestObjects.allocate(CUnit.class));
		}
		this.hold.removeUnit(this.b);
		this.hold.removeUnitAtIndex(this.transport, 67);
		this.hold.addUnit(this.transport, this.b);
		assertAboard(this.a, this.b, this.c, this.d);
		this.hold.addUnit(this.transport, this.e);
		assertTrue(this.hold.contains(this.e));
		assertAboard(this.a, this.b, this.c, this.d);
	}
}
