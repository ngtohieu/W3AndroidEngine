package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** The order a unit with Defend gives itself when it is polymorphed. */
class DefendWhenPolymorphedTest {
	private final AutocastRig rig = new AutocastRig();
	private final List<Integer> orders = new ArrayList<>();
	private final CUnit unit = new CUnit(1, 0, 0, 0, 100, War3ID.fromString("hfoo"), 0, 100,
			100, 0, 0, 270, 522, 0, AutocastRig.type(600, 0, 0)) {
		@Override
		public void fireOrderEvents(final CSimulation game, final COrderNoTarget order) {
			DefendWhenPolymorphedTest.this.orders.add(order.getOrderId());
		}
	};

	DefendWhenPolymorphedTest() {
		this.unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		this.unit.setUnitSpecificAttacks(new ArrayList<>());
	}

	private CAbility give(final String file, final String id) {
		return this.rig.give(this.unit, file, id, 0, 0, EnumSet.noneOf(CTargetType.class));
	}

	private StateModBuff polymorph() {
		final StateModBuff buff = new StateModBuff(StateModBuffType.POLYMORPHED, 1);
		this.unit.addStateModBuff(buff);
		this.unit.computeUnitState(this.rig.game, StateModBuffType.POLYMORPHED);
		return buff;
	}

	private void end(final StateModBuff buff) {
		this.unit.removeStateModBuff(buff);
		this.unit.computeUnitState(this.rig.game, StateModBuffType.POLYMORPHED);
	}

	@Test
	void defendIsOrderedOffAtTheStartOnlyThoughItWasNotOn() {
		give("reactions", "Adef");
		final StateModBuff hex = polymorph();
		assertEquals(List.of(OrderIds.undefend), this.orders);
		end(hex);
		assertEquals(1, this.orders.size());
	}

	@Test
	void aSecondSpellOnTopGivesNoOrderAndOneAfterTheFirstDoes() {
		give("reactions", "Adef");
		final StateModBuff first = polymorph();
		final StateModBuff second = polymorph();
		assertEquals(1, this.orders.size());
		end(first);
		end(second);
		polymorph();
		assertEquals(List.of(OrderIds.undefend, OrderIds.undefend), this.orders);
	}

	@Test
	void theResearchDoesNotMatterButAnotherReasonDoes() {
		final CAbility defend = give("reactions", "Adef");
		defend.setDisabled(true, CAbilityDisableType.REQUIREMENTS);
		end(polymorph());
		assertEquals(1, this.orders.size());
		defend.setDisabled(true, CAbilityDisableType.TRIGGER);
		polymorph();
		assertEquals(1, this.orders.size());
	}

	@Test
	void aDeathOrdersDefendOffUnlessItWasAlreadyDisabled() {
		final CAbility defend = give("reactions", "Adef");
		CUnitStats.orderAbilitiesOff(this.unit, this.rig.game);
		assertEquals(List.of(OrderIds.undefend), this.orders);
		defend.setDisabled(true, CAbilityDisableType.DISABLED_EFFECT);
		CUnitStats.orderAbilitiesOff(this.unit, this.rig.game);
		assertEquals(1, this.orders.size());
	}

	@Test
	void magicDefenseGivesItsOwnOrderAndOtherSpellsNone() {
		give("reactions", "Amdf");
		give("humanUnitActives", "Ahea");
		polymorph();
		assertEquals(List.of(OrderIds.magicundefense), this.orders);
	}
}
