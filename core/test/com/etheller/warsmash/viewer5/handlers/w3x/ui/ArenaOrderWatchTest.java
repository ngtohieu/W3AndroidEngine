package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/**
 * The Hero Arena camera learns from the player's input which units were acted with; the input itself must still reach
 * the game, network and replay unchanged.
 */
class ArenaOrderWatchTest {
	private final List<String> passed = new ArrayList<>();
	private final List<Object[]> passedArguments = new ArrayList<>();
	private final List<Integer> acted = new ArrayList<>();
	private int actions;

	private CPlayerUnitOrderListener watch() {
		final CPlayerUnitOrderListener delegate = (CPlayerUnitOrderListener) Proxy.newProxyInstance(
				CPlayerUnitOrderListener.class.getClassLoader(), new Class<?>[] { CPlayerUnitOrderListener.class },
				(proxy, method, args) -> {
					this.passed.add(method.getName());
					this.passedArguments.add(args == null ? new Object[0] : args);
					return null;
				});
		return new ArenaOrderWatch(delegate, this.acted::add, new ArenaOrderWatch.Orders() {
			@Override
			public void targetOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
					final int targetHandleId) {
			}

			@Override
			public void otherOrder(final int unitHandleId, final int abilityHandleId, final int orderId) {
			}
		}, () -> this.actions++);
	}

	private static Object sample(final Class<?> type, final int index) {
		if (type == int.class) {
			return 10 + index;
		}
		if (type == float.class) {
			return 1.5f + index;
		}
		if (type == boolean.class) {
			return true;
		}
		if (type == String.class) {
			return "s" + index;
		}
		if (type == int[].class) {
			return new int[] { 20 + index, 30 + index };
		}
		if (type == float[].class) {
			return new float[] { 2.5f, 3.5f };
		}
		throw new AssertionError(type.toString());
	}

	@Test
	void everyInputReachesTheGameOnceAndUnchanged() throws Exception {
		final CPlayerUnitOrderListener watch = watch();
		for (final Method method : CPlayerUnitOrderListener.class.getMethods()) {
			if (Modifier.isStatic(method.getModifiers())) {
				continue;
			}
			// A default method left to the interface would split a group order into single ones.
			assertEquals(ArenaOrderWatch.class, ArenaOrderWatch.class
					.getMethod(method.getName(), method.getParameterTypes()).getDeclaringClass(), method.getName());
			final Class<?>[] types = method.getParameterTypes();
			final Object[] args = new Object[types.length];
			for (int i = 0; i < types.length; i++) {
				args[i] = sample(types[i], i);
			}
			this.passed.clear();
			this.passedArguments.clear();
			method.invoke(watch, args);
			assertEquals(List.of(method.getName()), this.passed);
			assertArrayEquals(args, this.passedArguments.get(0), method.getName());
		}
	}

	@Test
	void ordersAndSelectionsTellTheUnitsActedWith() {
		final CPlayerUnitOrderListener watch = watch();
		watch.issueTargetOrder(1, 0, 0, 99, false);
		watch.issuePointOrder(2, 0, 0, 0, 0, false);
		watch.issueImmediateOrder(3, 0, 0, false);
		watch.issueDropItemAtPointOrder(4, 0, 0, 98, 0, 0, false);
		watch.issueDropItemAtTargetOrder(5, 0, 0, 97, 96, false);
		watch.issueGroupPointOrder(new int[] { 6, 7 }, new int[] { 0, 0 }, 0, new float[2], new float[2], false);
		watch.selectUnits(new int[] { 95 }, new int[] { 8 });
		assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8), this.acted);
		assertEquals(7, this.actions, "one for each order and selection, however many units");
		watch.unitCancelTrainingItem(5, 0);
		assertEquals(8, this.actions);
		watch.chatMessage(0, 0, "hi");
		watch.minimapSignal(1, 1);
		watch.mouseEvent(1, 1, 1, 1);
		watch.keyEvent(1, 1, true);
		assertEquals(8, this.actions);
	}

	@Test
	void ordersAreToldWithTheirKindAfterTheyReachedTheGame() {
		final List<String> orders = new ArrayList<>();
		final CPlayerUnitOrderListener delegate = (CPlayerUnitOrderListener) Proxy.newProxyInstance(
				CPlayerUnitOrderListener.class.getClassLoader(), new Class<?>[] { CPlayerUnitOrderListener.class },
				(proxy, method, args) -> {
					orders.add("game " + method.getName());
					return null;
				});
		final CPlayerUnitOrderListener watch = new ArenaOrderWatch(delegate, this.acted::add,
				new ArenaOrderWatch.Orders() {
					@Override
					public void targetOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
							final int targetHandleId) {
						orders.add("target " + unitHandleId + " " + abilityHandleId + " " + orderId + " "
								+ targetHandleId);
					}

					@Override
					public void otherOrder(final int unitHandleId, final int abilityHandleId, final int orderId) {
						orders.add("other " + unitHandleId + " " + abilityHandleId + " " + orderId);
					}
				}, () -> {
				});
		watch.issueTargetOrder(1, 2, 3, 99, false);
		watch.issuePointOrder(4, 5, 6, 0, 0, false);
		watch.issueImmediateOrder(7, 8, 9, false);
		watch.issueGroupPointOrder(new int[] { 10, 11 }, new int[] { 12, 13 }, 14, new float[2], new float[2], false);
		watch.selectUnits(new int[0], new int[] { 15 });
		assertEquals(List.of("game issueTargetOrder", "target 1 2 3 99", "game issuePointOrder", "other 4 5 6",
				"game issueImmediateOrder", "other 7 8 9", "game issueGroupPointOrder", "other 10 12 14",
				"other 11 13 14", "game selectUnits"), orders);
	}

	@Test
	void otherInputTellsNoUnit() {
		final CPlayerUnitOrderListener watch = watch();
		watch.chatMessage(0, 0, "hi");
		watch.unitCancelTrainingItem(5, 0);
		watch.selectUnits(new int[] { 5 }, new int[0]);
		watch.minimapSignal(1, 1);
		assertTrue(this.acted.isEmpty(), this.acted.toString());
	}
}
