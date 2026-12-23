package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.units.CAbilityShadowmeld;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** When a unit with Shadowmeld (fade 1.5 s, day and night 2.5 s, action 0.5 s) goes out of sight and shows again. */
class ShadowmeldTest {
	private static final int START_TICK = 100;
	private static final CBehavior IDLE = behavior(CBehaviorCategory.IDLE);
	private static final CBehavior WALK = behavior(CBehaviorCategory.MOVEMENT);

	private CSimulation simulation;
	private TestUnit unit;
	private CAbilityShadowmeld ability;
	private int tick;

	@BeforeEach
	void setUp() {
		this.tick = START_TICK;
		this.simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.simulation, "gameTurnTick", this.tick);
		this.unit = TestObjects.allocate(TestUnit.class);
		this.unit.test = this;
		this.unit.changes = new ArrayList<>();
		TestObjects.set(this.unit, "life", 100f);
		try {
			final Constructor<?> orders = Class.forName(CUnit.class.getPackage().getName() + ".CUnitOrderState")
					.getDeclaredConstructor();
			orders.setAccessible(true);
			TestObjects.set(this.unit, "orders", orders.newInstance());
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
		behave(IDLE);
		this.ability = new CAbilityShadowmeld(1, War3ID.fromString("Ashm"));
		TestObjects.set(this.ability, "fadeDuration", 1.5f);
		TestObjects.set(this.ability, "dayNightDuration", 2.5f);
		TestObjects.set(this.ability, "actionDuration", 0.5f);
	}

	private static CBehavior behavior(final CBehaviorCategory category) {
		return (CBehavior) Proxy.newProxyInstance(CBehavior.class.getClassLoader(), new Class<?>[] { CBehavior.class },
				(proxy, method, arguments) -> method.getName().equals("getBehaviorCategory") ? category : null);
	}

	private void behave(final CBehavior behavior) {
		TestObjects.set(TestObjects.get(this.unit, "orders"), "currentBehavior", behavior);
	}

	private void order(final int orderId) {
		final COrder order = new COrderNoTarget(0, 0, orderId, false);
		TestObjects.set(TestObjects.get(this.unit, "orders"), "lastStartedOrder", order);
	}

	private void day(final boolean day) {
		TestObjects.set(this.simulation, "daytime", day);
	}

	/** Runs the unit's steps up to the given time after the start. */
	private void runTo(final double seconds) {
		while ((this.tick - START_TICK) < Math.round(seconds * 20)) {
			this.ability.onTick(this.simulation, this.unit);
			this.tick++;
			TestObjects.set(this.simulation, "gameTurnTick", this.tick);
		}
	}

	private String seconds() {
		return String.format(Locale.ROOT, "%.2f", (this.tick - START_TICK) / 20.0);
	}

	private void assertChanges(final String... changes) {
		assertEquals(Arrays.asList(changes), this.unit.changes);
	}

	@Test
	void aUnitMadeAtNightFadesWithTheFadeTime() {
		runTo(10);
		assertChanges("1.50 hidden");
	}

	@Test
	void aUnitThatStopsAtNightFadesWithoutAnotherWait() {
		behave(WALK);
		runTo(3);
		behave(IDLE);
		runTo(10);
		assertChanges("4.55 hidden");
	}

	@Test
	void aStandingUnitFadesSlowlyAtDuskAndShowsAtDawn() {
		day(true);
		runTo(4);
		assertChanges();
		day(false);
		runTo(10);
		assertChanges("6.50 hidden");
		day(true);
		runTo(12);
		assertChanges("6.50 hidden", "10.00 shown");
	}

	@Test
	void aUnitThatWalkedThroughDuskFadesWithTheFadeTime() {
		day(true);
		behave(WALK);
		runTo(1);
		day(false);
		runTo(3);
		behave(IDLE);
		runTo(10);
		assertChanges("4.55 hidden");
	}

	@Test
	void anAbilityUsedInPlaceShowsItAndAddsTheActionTime() {
		runTo(3);
		behave(WALK);
		runTo(3.2);
		behave(IDLE);
		runTo(10);
		assertChanges("1.50 hidden", "3.00 shown", "5.00 hidden");
	}

	@Test
	void anActionLongerThanItsWaitAddsNothing() {
		runTo(3);
		behave(WALK);
		runTo(4);
		behave(IDLE);
		runTo(10);
		assertChanges("1.50 hidden", "3.00 shown", "5.55 hidden");
	}

	@Test
	void anOrderCarriedOutStandingShowsIt() {
		runTo(3);
		order(OrderIds.holdposition);
		runTo(10);
		assertChanges("1.50 hidden", "3.00 shown", "5.00 hidden");
	}

	@Test
	void aStopLeavesItHidden() {
		runTo(3);
		order(OrderIds.stop);
		runTo(10);
		assertChanges("1.50 hidden");
	}

	@Test
	void anOrderGivenBeforeALoadIsNotANewOne() {
		runTo(3);
		order(OrderIds.holdposition);
		// As read from a save made before the orders were watched.
		TestObjects.set(this.ability, "orderSeen", false);
		TestObjects.set(this.ability, "lastSeenOrder", null);
		runTo(10);
		assertChanges("1.50 hidden");
	}

	@Test
	void theHideOrderStillTakesTheFadeTimeAlone() {
		behave(WALK);
		runTo(3);
		order(OrderIds.ambush);
		this.ability.checkBeforeQueue(this.simulation, this.unit, 0, OrderIds.ambush, false, null);
		behave(IDLE);
		runTo(10);
		assertChanges("4.50 hidden");
	}

	@Test
	void aDeadUnitIsNotHidden() {
		runTo(3);
		TestObjects.set(this.unit, "life", 0f);
		runTo(10);
		assertChanges("1.50 hidden", "3.00 shown");
	}

	/** Notes when it goes out of sight and shows again. */
	private static class TestUnit extends CUnit {
		private ShadowmeldTest test;
		private List<String> changes;

		private TestUnit() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public void addStateModBuff(final StateModBuff listener) {
			this.changes.add(this.test.seconds() + " hidden");
		}

		@Override
		public void removeStateModBuff(final StateModBuff listener) {
			this.changes.add(this.test.seconds() + " shown");
		}

		@Override
		public void computeUnitState(final CSimulation game, final StateModBuffType type) {
		}
	}
}
