package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityAcolyteHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A worker a script pauses stands, and works on when the pause is over. */
class PausedWorkAnimationTest {
	private final WorkerSite site = new WorkerSite(100, 10, 0, 0);
	private String shown = "";

	private WorkerSite.Worker watched(final float castPoint) {
		final WorkerSite.Worker worker = this.site.human(castPoint);
		worker.setUnitAnimationListener((CUnitAnimationListener) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CUnitAnimationListener.class }, (proxy, method, arguments) -> {
					if (method.getName().equals("playAnimation") && (arguments[1] instanceof PrimaryTag)) {
						this.shown = arguments[1] + " " + arguments[2];
					}
					return method.getReturnType() == boolean.class ? false : null;
				}));
		worker.setPathingDisabled(true);
		return worker;
	}

	private WorkerSite.Worker repairing(final float castPoint) {
		this.site.building.setLife(this.site.game, 50);
		final WorkerSite.Worker worker = watched(castPoint);
		worker.repair(this.site.building);
		this.site.step();
		assertEquals("STAND [WORK]", this.shown);
		return worker;
	}

	private void assertStandsWhilePaused(final WorkerSite.Worker worker) {
		final CBehavior work = worker.current;
		worker.pauseByScript(true, this.site.game);
		assertEquals("STAND []", this.shown);
		worker.pauseByScript(false, this.site.game);
		assertSame(work, worker.current);
		this.site.step();
		assertSame(work, worker.current);
		assertEquals("STAND [WORK]", this.shown);
	}

	@Test
	void aRepairingWorkerStands() {
		assertStandsWhilePaused(repairing(0f));
	}

	@Test
	void aWorkerThatHasJustRaisedItsHammerStands() {
		assertStandsWhilePaused(repairing(1f));
	}

	@Test
	void aCountedPauseIsAPauseToo() {
		final WorkerSite.Worker worker = repairing(0f);
		worker.pauseCounted(true, this.site.game);
		assertEquals("STAND []", this.shown);
		worker.pauseCounted(false, this.site.game);
		this.site.step();
		assertEquals("STAND [WORK]", this.shown);
	}

	@Test
	void theAnimationAScriptSetStays() {
		final WorkerSite.Worker worker = repairing(0f);
		final Object orders = TestObjects.get(worker, "orders");
		TestObjects.set(orders, "lastStartedOrder", new COrderNoTarget(0, 0, OrderIds.repair, false));
		worker.holdScriptAnimation();
		this.shown = "SPELL";
		worker.pauseByScript(true, this.site.game);
		assertEquals("SPELL", this.shown);
	}

	@Test
	void anAcolyteAtItsMineStands() {
		final War3ID id = War3ID.fromString("Aaha");
		final CAbilityBlightedGoldMine mine = new CAbilityBlightedGoldMine(60, id, id, 10, 5f, 5, 0f);
		mine.onAdd(this.site.game, this.site.building);
		TestObjects.set(this.site.building, "abilities", new ArrayList<>(Arrays.asList(mine)));
		final WorkerSite.Worker acolyte = watched(0f);
		final CAbilityAcolyteHarvest harvest = new CAbilityAcolyteHarvest(61, id, id, 50f, 0f);
		harvest.onAdd(this.site.game, acolyte);
		acolyte.beginBehavior(this.site.game,
				harvest.begin(this.site.game, acolyte, 0, OrderIds.acolyteharvest, false, this.site.building));
		this.site.step();
		assertEquals("STAND []", this.shown);
		this.site.seconds(0.3);
		assertEquals("STAND [WORK]", this.shown);
		assertStandsWhilePaused(acolyte);
	}
}
