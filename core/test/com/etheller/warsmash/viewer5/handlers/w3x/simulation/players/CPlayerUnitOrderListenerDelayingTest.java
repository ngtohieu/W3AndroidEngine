package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class CPlayerUnitOrderListenerDelayingTest {
	@Test
	void inputsGivenWhilePublishingWaitForTheNextStep() {
		final List<String> calls = new ArrayList<>();
		final CPlayerUnitOrderListenerDelaying[] delaying = new CPlayerUnitOrderListenerDelaying[1];
		final CPlayerUnitOrderListener delegate = (CPlayerUnitOrderListener) Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, args) -> {
					calls.add(method.getName());
					// A skipped cinematic makes the script select units for the local player.
					if ("issueGuiPlayerEvent".equals(method.getName())) {
						delaying[0].selectUnits(new int[0], new int[] { 1 });
					}
					return null;
				});
		delaying[0] = new CPlayerUnitOrderListenerDelaying(delegate);

		delaying[0].issueImmediateOrder(1, 2, 3, false);
		delaying[0].issueGuiPlayerEvent(4);
		delaying[0].publishDelayedActions();
		assertEquals(List.of("issueImmediateOrder", "issueGuiPlayerEvent"), calls);

		delaying[0].publishDelayedActions();
		assertEquals(List.of("issueImmediateOrder", "issueGuiPlayerEvent", "selectUnits"), calls);

		delaying[0].publishDelayedActions();
		assertEquals(3, calls.size());
	}

	@Test
	void aScriptsMenuAnswersInAPausedGameWhileOrdersWaitForAStep() {
		final List<String> calls = new ArrayList<>();
		final CPlayerUnitOrderListenerDelaying delaying = new CPlayerUnitOrderListenerDelaying(
				(CPlayerUnitOrderListener) Proxy.newProxyInstance(getClass().getClassLoader(),
						new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, args) -> {
							calls.add(method.getName());
							return null;
						}));

		delaying.issueImmediateOrder(1, 2, 3, false);
		delaying.frameEvent(1, 1, 0, "");
		delaying.publishFrameEvents();
		assertEquals(List.of("frameEvent"), calls);

		delaying.publishDelayedActions();
		assertEquals(List.of("frameEvent", "issueImmediateOrder"), calls);
	}

	@Test
	void aFrameEventThatCausesAnotherLeavesItToTheNextTime() {
		final int[] events = new int[1];
		final CPlayerUnitOrderListenerDelaying[] delaying = new CPlayerUnitOrderListenerDelaying[1];
		delaying[0] = new CPlayerUnitOrderListenerDelaying(
				(CPlayerUnitOrderListener) Proxy.newProxyInstance(getClass().getClassLoader(),
						new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, args) -> {
							assertTrue(++events[0] < 10, "the pause's work never ends");
							// a script that sets a slider in the event of its change
							delaying[0].frameEvent(1, 1, 0, "");
							return null;
						}));

		delaying[0].frameEvent(1, 1, 0, "");
		delaying[0].frameEvent(2, 1, 0, "");
		delaying[0].publishFrameEvents();
		assertEquals(2, events[0]);
		delaying[0].publishFrameEvents();
		assertEquals(4, events[0]);
	}
}
