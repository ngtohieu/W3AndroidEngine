package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

class ActionRateTest {
	private static final long SECOND = 1_000_000_000L;

	@Test
	void whatComesInOneFrameIsOneAction() {
		final ActionRate rate = new ActionRate();
		rate.acted(7, SECOND);
		rate.acted(7, SECOND);
		rate.acted(8, SECOND);
		assertEquals(2, rate.perMinute(SECOND));
	}

	@Test
	void onlyTheLastSixtySecondsCount() {
		// the clock may start anywhere, also below 0
		for (final long start : new long[] { -30 * SECOND, 0, 5_000 * SECOND }) {
			final ActionRate rate = new ActionRate();
			assertEquals(0, rate.perMinute(start));
			for (int i = 0; i < 180; i++) {
				rate.acted(2 * i, start + (i * SECOND));
				rate.acted((2 * i) + 1, start + (i * SECOND));
			}
			final long last = start + (179 * SECOND);
			assertEquals(120, rate.perMinute(last));
			assertEquals(60, rate.perMinute(last + (30 * SECOND)));
			assertEquals(0, rate.perMinute(last + (60 * SECOND)));
		}
	}

	@Test
	void whatTheInterfaceOrdersOfItselfIsNoAction() {
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		final ActionRate rate = new ActionRate();
		TestObjects.set(ui, "actionRate", rate);
		final Graphics before = Gdx.graphics;
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(), new Class<?>[] { Graphics.class },
				(proxy, method, arguments) -> 5L);
		try {
			TestObjects.set(ui, "arenaOwnOrder", true);
			TestObjects.call(ui, "playerActed", new Class<?>[0]);
			assertEquals(0, rate.perMinute(System.nanoTime()));
			TestObjects.set(ui, "arenaOwnOrder", false);
			TestObjects.call(ui, "playerActed", new Class<?>[0]);
			assertEquals(1, rate.perMinute(System.nanoTime()));
		}
		finally {
			Gdx.graphics = before;
		}
	}

	@Test
	void theStickWaitsForASpellButNotForAnOrderTheWalkGoesOnWith() {
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		final int[] walksOn = { OrderIds.move, OrderIds.talentChoice(0, 0), OrderIds.talentChoice(59, 15), OrderIds.equipItem(8),
			OrderIds.stowItem(0), OrderIds.stowItem(999), OrderIds.itemDragFirst(false), OrderIds.itemDragFirst(true) + 8 };
		for (final int order : walksOn) {
			TestObjects.call(ui, "arenaSpellOrdered", new Class<?>[] { int.class }, order);
			assertEquals(0L, TestObjects.get(ui, "stickSpellUntil"), "order " + order);
		}
		for (final int order : new int[] { OrderIds.holybolt, OrderIds.itemUseFirst(false), OrderIds.itemUseFirst(true) + 8 }) {
			TestObjects.set(ui, "stickSpellUntil", 0L);
			TestObjects.call(ui, "arenaSpellOrdered", new Class<?>[] { int.class }, order);
			assertTrue((long) TestObjects.get(ui, "stickSpellUntil") > 0, "order " + order);
		}
	}

	/** A map that keeps the hero selected by a timer would otherwise count for the player every time. */
	@Test
	void whatAScriptSelectsIsNoAction() {
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		final ActionRate rate = new ActionRate();
		TestObjects.set(ui, "actionRate", rate);
		final MeleeUIInput input = new MeleeUIInput(ui);
		final CPlayerUnitOrderListener game = nothing(CPlayerUnitOrderListener.class);
		TestObjects.set(ui, "unitOrderListener", new ArenaOrderWatch(game, unit -> {
		}, nothing(ArenaOrderWatch.Orders.class), () -> TestObjects.call(ui, "playerActed", new Class<?>[0])));
		final RenderUnit unit = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(unit, "simulationUnit", TestObjects.allocate(CUnit.class));
		ui.selectedUnits = new ArrayList<>(Collections.singletonList(unit));
		final Graphics before = Gdx.graphics;
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(), new Class<?>[] { Graphics.class },
				(proxy, method, arguments) -> 5L);
		try {
			input.scriptClearSelection();
			assertEquals(0, ui.selectedUnits.size());
			assertEquals(0, rate.perMinute(System.nanoTime()));
			ui.unitOrderListener.selectUnits(new int[0], new int[] { 1 });
			assertEquals(1, rate.perMinute(System.nanoTime()));
		}
		finally {
			Gdx.graphics = before;
		}
	}

	private static <T> T nothing(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, arguments) -> null));
	}
}
