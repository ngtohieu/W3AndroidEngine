package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.COrderButton.JassOrderButtonType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

/** An order to an ability written in a script, whose buttons the script may take away in the event of that order. */
class CAbilityJassOrderTest {
	private static final int ORDER = 852500;

	private static final class Button extends CAbilityOrderButtonJass {
		private Button(final JassOrderButtonType type) {
			super(9, ORDER);
			setType(type);
		}

		@Override
		public void checkCanUse(final CSimulation game, final CUnit unit, final CommonTriggerExecutionScope scope,
				final AbilityActivationReceiver receiver) {
			receiver.useOk();
		}

		@Override
		public void checkTarget(final CSimulation game, final CUnit unit, final CommonTriggerExecutionScope scope,
				final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
			receiver.targetOk(target);
		}

		@Override
		public void checkTargetLoc(final CSimulation game, final CUnit unit, final CommonTriggerExecutionScope scope,
				final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
			receiver.targetOk(target);
		}

		@Override
		public void checkTargetNoTarget(final CSimulation game, final CUnit unit,
				final CommonTriggerExecutionScope scope, final AbilityTargetCheckReceiver<Void> receiver) {
			receiver.targetOk(null);
		}
	}

	private static final class Caster extends CUnit {
		private Runnable inOrderEvent;
		private int nextOrders;

		private Caster(final CUnitType type) {
			super(1, 0, 0f, 0f, 100f, War3ID.fromString("Hblm"), 0f, 0f, 100, 0f, 0, 270, 522, 0, type);
		}

		@Override
		public void fireOrderEvents(final CSimulation game, final COrderNoTarget order) {
			this.inOrderEvent.run();
		}

		@Override
		public void fireOrderEvents(final CSimulation game, final COrderTargetPoint order) {
			this.inOrderEvent.run();
		}

		@Override
		public void fireOrderEvents(final CSimulation game, final COrderTargetWidget order) {
			this.inOrderEvent.run();
		}

		@Override
		public CBehavior pollNextOrderBehavior(final CSimulation game) {
			this.nextOrders++;
			return getStopBehavior();
		}
	}

	private static CUnitType unitType() {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		return type;
	}

	@Test
	void anOrderWhoseButtonIsTakenAwayInItsEventEnds() {
		final Map<COrder, JassOrderButtonType> orders = Map.of( //
				new COrderNoTarget(0, 5, ORDER, false), JassOrderButtonType.INSTANT_NO_TARGET, //
				new COrderTargetPoint(0, 5, ORDER, new AbilityPointTarget(10, 20), false),
				JassOrderButtonType.POINT_TARGET, //
				new COrderTargetWidget(0, 5, ORDER, 1, false), JassOrderButtonType.UNIT_TARGET);
		for (final Map.Entry<COrder, JassOrderButtonType> order : orders.entrySet()) {
			final CSimulation game = TestObjects.allocate(CSimulation.class);
			final Caster caster = new Caster(unitType());
			final CAbilityJass ability = new CAbilityJass(5, War3ID.fromString("Ajas"), null);
			final Button button = new Button(order.getValue());
			ability.addJassOrder(button);
			TestObjects.set(caster, "abilities", List.of(ability));
			TestObjects.set(game, "handleIdToAbility", new HashMap<Integer, CAbility>(Map.of(5, ability)));
			TestObjects.set(game, "handleIdToUnit", new HashMap<Integer, CUnit>(Map.of(1, caster)));
			caster.inOrderEvent = () -> ability.removeJassOrder(button);
			assertSame(caster.getStopBehavior(), order.getKey().begin(game, caster), order.getValue().name());
			assertEquals(1, caster.nextOrders, order.getValue().name());
		}
	}
}
