package com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

/**
 * A script that answers an order event or a target check with an order of its own runs a second order while the
 * first one is between its checks and its start. The two must not share what they checked: the first order started
 * with the point of the second one (a ClassCastException from AbilityPointTarget to CWidget) when they did.
 */
class OrderReceiversReentrancyTest {
	private static final int ABILITY = 7;
	private static final int WIDGET = 9;

	static final class TestSimulation extends CSimulation {
		CAbility ability;
		CWidget widget;

		TestSimulation() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
					null);
		}

		@Override
		public CAbility getAbility(final int handleId) {
			return this.ability;
		}

		@Override
		public CWidget getWidget(final int handleId) {
			return this.widget;
		}
	}

	static final class TestUnit extends CUnit {
		TestUnit() {
			super(0, 0, 0f, 0f, 0f, null, 0f, 0f, 0, 0f, 0, 0, 0, 0, null);
		}

		@Override
		public CBehavior pollNextOrderBehavior(final CSimulation game) {
			return null;
		}

		@Override
		public boolean goesOnWithOrder(final COrder order, final CAbility ability) {
			return true;
		}

		@Override
		public void endChannelBeforeRecast(final CSimulation game, final CAbility ability) {
		}

		@Override
		public void fireOrderEvents(final CSimulation game, final COrderNoTarget order) {
		}

		@Override
		public void fireOrderEvents(final CSimulation game, final COrderTargetPoint order) {
		}

		@Override
		public void fireOrderEvents(final CSimulation game, final COrderTargetWidget order) {
		}
	}

	@Test
	void widgetOrderStartsOnItsOwnTargetWhenAScriptOrdersDuringTheCheck() {
		final TestSimulation game = TestObjects.allocate(TestSimulation.class);
		final TestUnit caster = TestObjects.allocate(TestUnit.class);
		final CWidget widget = TestObjects.allocate(CUnit.class);
		final AbilityPointTarget point = new AbilityPointTarget(5, 6);
		game.widget = widget;
		final Object[] startedWith = new Object[2];
		final COrderTargetPoint inner = new COrderTargetPoint(0, ABILITY, 1, point, false);
		game.ability = (CAbility) Proxy.newProxyInstance(CAbility.class.getClassLoader(), new Class<?>[] { CAbility.class },
				(proxy, method, args) -> {
					switch (method.getName()) {
					case "checkCanUse":
						((AbilityActivationReceiver) args[5]).useOk();
						return null;
					case "checkCanTarget":
						if (args[5] instanceof CWidget) {
							((AbilityTargetCheckReceiver<CWidget>) args[6]).targetOk((CWidget) args[5]);
							inner.begin(game, caster);
						}
						else {
							((AbilityTargetCheckReceiver<AbilityPointTarget>) args[6])
									.targetOk((AbilityPointTarget) args[5]);
						}
						return null;
					case "begin":
						startedWith[args[5] instanceof CWidget ? 0 : 1] = args[5];
						return null;
					default:
						return null;
					}
				});

		new COrderTargetWidget(0, ABILITY, 1, WIDGET, false).begin(game, caster);

		assertSame(widget, startedWith[0]);
		assertSame(point, startedWith[1]);
	}
}
