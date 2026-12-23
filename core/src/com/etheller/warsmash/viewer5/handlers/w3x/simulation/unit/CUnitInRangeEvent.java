package com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit;

import java.util.LinkedHashSet;
import java.util.Set;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.scope.trigger.TriggerBooleanExpression;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * TriggerRegisterUnitInRange. Measured on 1.29: fires once when a unit comes within range and again only after it has
 * left; GetTriggerUnit is the coming unit and GetEventTargetUnit stays null.
 */
public final class CUnitInRangeEvent extends RemovableTriggerEvent {
	private final GlobalScope globalScope;
	/** Null once it has left the game. */
	private CUnit center;
	private final float range;
	private final Trigger trigger;
	private final TriggerBooleanExpression filter;
	private Set<CUnit> inRange = new LinkedHashSet<>();
	// Units that come in range together fire in enumeration order, not in identity hash order.
	private Set<CUnit> swap = new LinkedHashSet<>();
	private final CSimulation simulation;

	public CUnitInRangeEvent(final GlobalScope globalScope, final CSimulation simulation, final CUnit center,
			final float range, final Trigger trigger, final TriggerBooleanExpression filter) {
		super(trigger);
		this.globalScope = globalScope;
		this.simulation = simulation;
		this.center = center;
		this.range = range;
		this.trigger = trigger;
		this.filter = filter;
	}

	@Override
	public void remove() {
		this.simulation.removeUnitInRangeEvent(this);
	}

	public CUnit getCenter() {
		return this.center;
	}

	@Override
	public boolean isGone() {
		return this.center == null;
	}

	/** The unit has left the game, and with it this event. */
	public void centerGone() {
		this.center = null;
		this.inRange.clear();
		this.trigger.eventGone();
	}

	public void update(final CSimulation game) {
		if (this.center.isRemovedFromGame()) {
			this.trigger.removeEvent(this);
			return;
		}
		if (this.center.isDead()) {
			this.inRange.clear();
			this.swap.clear();
			return;
		}
		game.getWorldCollision().enumUnitsInRange(this.center.getX(), this.center.getY(), this.range, (unit) -> {
			if ((unit != this.center) && !unit.isDead()) {
				this.swap.add(unit);
			}
			return false;
		});
		for (final CUnit unit : this.swap) {
			// The trigger may be destroyed by its run for the unit before.
			if (!this.inRange.contains(unit) && game.hasUnitInRangeEvent(this)) {
				final CommonTriggerExecutionScope filterScope = CommonTriggerExecutionScope
						.filterScope(com.etheller.interpreter.ast.scope.TriggerExecutionScope.EMPTY, unit);
				final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.simpleUnitScope(
						JassGameEventsWar3.EVENT_UNIT_TARGET_IN_RANGE, this.trigger, unit,
						game.getPlayer(unit.getPlayerIndex()));
				this.globalScope.queueTrigger(this.filter, filterScope, this.trigger, scope, scope);
			}
		}
		final Set<CUnit> previous = this.inRange;
		this.inRange = this.swap;
		// Emptied now rather than at the next update, so a unit removed meanwhile is not kept by it.
		previous.clear();
		this.swap = previous;
	}
}
