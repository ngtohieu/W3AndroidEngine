package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityView;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CWidgetAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.PointAbilityTargetCheckReceiver;

/**
 * Which of the selected units carry out an order of the command card, the best one first. An order meant for one unit
 * goes to the first, any other order to all of them in this sequence. Only the device of the player who gives the
 * order asks; what it finds goes out as ordinary orders.
 */
final class OrderTakers {
	/** A unit that can take the order, with the ability and the target it takes it with. */
	static final class Taker {
		final CUnit unit;
		final CAbilityView ability;
		/** The widget the order goes to, or null for one on the point or without a target. */
		CWidget widget;
		float x;
		float y;
		boolean held;
		int orders;
		int sameOrders;
		boolean shownSubgroup;
		int distance;

		Taker(final CUnit unit, final CAbilityView ability) {
			this.unit = unit;
			this.ability = ability;
		}
	}

	private static final Comparator<Taker> BEST_FIRST = (a, b) -> {
		int order = Boolean.compare(a.held, b.held);
		if (order == 0) {
			order = Boolean.compare(a.widget == null, b.widget == null);
		}
		if (order == 0) {
			order = Integer.compare(a.orders, b.orders);
		}
		if (order == 0) {
			order = Integer.compare(a.sameOrders, b.sameOrders);
		}
		if (order == 0) {
			order = Boolean.compare(b.shownSubgroup, a.shownSubgroup);
		}
		if (order == 0) {
			order = Integer.compare(a.distance, b.distance);
		}
		if (order == 0) {
			order = Integer.compare(a.unit.getCreationSerial(), b.unit.getCreationSerial());
		}
		if (order == 0) {
			// The units of a loaded game have no serial.
			order = Integer.compare(a.unit.getHandleId(), b.unit.getHandleId());
		}
		return order;
	};

	private final CSimulation game;
	private final int playerIndex;
	private final int orderId;
	private final CUnit shown;
	private final CAbilityView shownAbility;
	private final CWidget widget;
	private final AbilityPointTarget point;
	private final boolean autocast;

	/**
	 * @param shown        the unit whose command it is, with its ability
	 * @param widget       the clicked widget, or null
	 * @param point        the clicked point, the one under the widget, or null for an order without a target
	 * @param autocast     whether the order turns the autocast on or off, which needs no mana and no cooldown
	 */
	OrderTakers(final CSimulation game, final int playerIndex, final int orderId, final CUnit shown,
			final CAbilityView shownAbility, final CWidget widget, final AbilityPointTarget point,
			final boolean autocast) {
		this.game = game;
		this.playerIndex = playerIndex;
		this.orderId = orderId;
		this.shown = shown;
		this.shownAbility = shownAbility;
		this.widget = widget;
		this.point = point;
		this.autocast = autocast;
	}

	/** The units that carry the order out, the best first: only that one when the order is meant for one unit. */
	List<Taker> choose(final List<CUnit> selected) {
		final List<Taker> takers = find(selected);
		takers.sort(BEST_FIRST);
		return this.shownAbility.isUniqueCast() ? takers.subList(0, 1) : takers;
	}

	/**
	 * The units that can take the order: the shown one, then the others as they are selected. When none has what it
	 * costs, all that may be given it, so that the order is refused as one for a single unit is.
	 */
	List<Taker> find(final List<CUnit> selected) {
		final List<Taker> ready = new ArrayList<>();
		final List<Taker> refused = new ArrayList<>();
		final Taker first = taker(this.shown, this.shownAbility);
		add(first == null ? withoutCheck() : first, first != null, ready, refused);
		for (final CUnit unit : selected) {
			// Measured: of selected workers those of the shown subgroup take a build order.
			if ((unit == this.shown)
					|| ((this.shownAbility instanceof AbstractCAbilityBuild) && !isOfShownSubgroup(unit))) {
				continue;
			}
			Taker taker = null;
			boolean usable = false;
			for (final CAbility ability : unit.getAbilities()) {
				if (ability.isSwitchedOff()) {
					continue;
				}
				final Taker with = taker(unit, ability);
				if (with != null) {
					final boolean withUsable = canUse(this.game, this.playerIndex, this.orderId, unit, ability);
					if ((taker == null) || isBetter(with, withUsable, taker, usable)) {
						taker = with;
						usable = withUsable;
					}
				}
			}
			if (taker != null) {
				add(taker, true, ready, refused);
			}
		}
		return ready.isEmpty() ? refused : ready;
	}

	/** Of the abilities of one unit: one it can use now, then one that takes the widget itself, then the later one. */
	private static boolean isBetter(final Taker with, final boolean withUsable, final Taker than,
			final boolean thanUsable) {
		if (withUsable != thanUsable) {
			return withUsable;
		}
		return (with.widget != null) || (than.widget == null);
	}

	private void add(final Taker taker, final boolean allowed, final List<Taker> ready, final List<Taker> refused) {
		final CUnit unit = taker.unit;
		taker.held = unit.isHoldingOrdersBack();
		final boolean usable = allowed && (this.autocast || canUse(this.game, this.playerIndex, this.orderId, unit, taker.ability)
				// What a held unit is given waits until it is free, and is checked then.
				|| (taker.held && !this.shownAbility.isUniqueCast()));
		final int current = unit.getCurrentOrderId();
		taker.orders = current == 0 ? 0 : 1;
		taker.sameOrders = current == this.orderId ? 1 : 0;
		for (final COrder order : unit.getOrderQueue()) {
			taker.orders++;
			if ((order != null) && (order.getOrderId() == this.orderId)) {
				taker.sameOrders++;
			}
		}
		taker.shownSubgroup = isOfShownSubgroup(unit);
		if (this.point != null) {
			final double dx = unit.getX() - this.point.x;
			final double dy = unit.getY() - this.point.y;
			taker.distance = (int) Math.sqrt((dx * dx) + (dy * dy));
		}
		(usable ? ready : refused).add(taker);
	}

	private boolean isOfShownSubgroup(final CUnit unit) {
		return unit.getUnitType() == this.shown.getUnitType();
	}

	/** The shown unit with the target as it was clicked: the order itself tells the player what is wrong with it. */
	private Taker withoutCheck() {
		final Taker taker = new Taker(this.shown, this.shownAbility);
		taker.widget = this.widget;
		if (this.point != null) {
			taker.x = this.point.x;
			taker.y = this.point.y;
		}
		return taker;
	}

	/** The unit with the target its ability accepts, or null when it accepts none of them. */
	private Taker taker(final CUnit unit, final CAbilityView ability) {
		final Taker taker = new Taker(unit, ability);
		if (this.point == null) {
			final BooleanAbilityTargetCheckReceiver<Void> receiver = BooleanAbilityTargetCheckReceiver
					.<Void>getInstance().reset();
			ability.checkCanTargetNoTarget(this.game, unit, this.playerIndex, this.orderId, false, receiver);
			return receiver.isTargetable() ? taker : null;
		}
		if (this.widget != null) {
			final CWidgetAbilityTargetCheckReceiver receiver = CWidgetAbilityTargetCheckReceiver.INSTANCE.reset();
			ability.checkCanTarget(this.game, unit, this.playerIndex, this.orderId, false, this.widget, receiver);
			if (receiver.getTarget() != null) {
				taker.widget = receiver.getTarget();
				return taker;
			}
			if (unit == this.widget) {
				// The rest of a group sent to one of its own units goes to it; that unit goes nowhere.
				return null;
			}
		}
		final PointAbilityTargetCheckReceiver receiver = PointAbilityTargetCheckReceiver.INSTANCE.reset();
		ability.checkCanTarget(this.game, unit, this.playerIndex, this.orderId, false, this.point, receiver);
		if (receiver.getTarget() == null) {
			return null;
		}
		taker.x = receiver.getTarget().getX();
		taker.y = receiver.getTarget().getY();
		return taker;
	}

	static boolean canUse(final CSimulation game, final int playerIndex, final int orderId, final CUnit unit,
			final CAbilityView ability) {
		final BooleanAbilityActivationReceiver receiver = BooleanAbilityActivationReceiver.INSTANCE.reset();
		ability.checkCanUse(game, unit, playerIndex, orderId, false, receiver);
		return receiver.isOk();
	}
}
