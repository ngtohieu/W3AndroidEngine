package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorTargetUnitVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorHoldPosition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * The ground effects that hurt the units standing in them (Flame Strike, Blizzard, Inferno, Starfall, Death and
 * Decay), and the way a computer player's units step out of them.
 *
 * Measured on 1.29: a unit of a computer player without an AI script that stands in such an area once it has hurt
 * for a moment walks 700 away, and does so again when it is still in it after it got there; it leaves away from the
 * caster of another player's spell, and goes on towards the centre of its own spell.
 */
public class CHarmfulAreas {
	/**
	 * Measured on 1.29 for a computer player without an AI script, whatever hurt the unit; by the rule of the units with a
	 * script it would be the range of the source and 100 more, which is 700 only for a source with a range of 600.
	 */
	private static final float ESCAPE_DISTANCE = 700;
	private static final int THINK_TICKS = CTimer.wholeSteps(1.0f / 3);
	/** Measured on 1.29: a run from an attacker that the unit's attack cannot hurt lasts 1.35 s, then it thinks again. */
	private static final int SHORT_RUN_TICKS = CTimer.wholeSteps(1.35f);

	public static final class Area {
		private final CUnit source;
		private final float x;
		private final float y;
		private final float radius;
		private int hurtTick;
		private final int firstHurtTick;
		private final int endTick;
		private final boolean hurtOnly;
		private final boolean stay;

		private Area(final CUnit source, final float x, final float y, final float radius, final int hurtTick,
				final int endTick, final boolean hurtOnly, final boolean stay) {
			this.source = source;
			this.x = x;
			this.y = y;
			this.radius = radius;
			this.hurtTick = hurtTick;
			this.firstHurtTick = hurtTick - 1;
			this.endTick = endTick;
			this.hurtOnly = hurtOnly;
			this.stay = stay;
		}
	}

	private static final class Escape {
		private int nextThinkTick;
		private float directionX;
		private float directionY;
		private boolean escaping;
		private boolean returning;
		private boolean stopped;
		private int returnTick;
		private float homeX;
		private float homeY;
		private float restoreSpeed = -1;
		private boolean speedRaised;
		private int cutTick = -1;
	}

	private final List<Area> areas = new ArrayList<>();
	private final Map<CUnit, Escape> escapes = new HashMap<>();
	private int pruneTick = -1;

	public Area add(final CSimulation game, final CUnit source, final float x, final float y, final float radius,
			final float hurtDelay, final float duration) {
		return add(game, source, x, y, radius, hurtDelay, duration, false);
	}

	/**
	 * An area whose damage spares some units (Starfall hurts only what its caster sees) sends away only the units it
	 * hurt.
	 */
	public Area add(final CSimulation game, final CUnit source, final float x, final float y, final float radius,
			final float hurtDelay, final float duration, final boolean hurtOnly) {
		return add(game, source, x, y, radius, hurtDelay, duration, hurtOnly, false);
	}

	/**
	 * Measured on 1.29: the rocks of a Volcano are answered by an attack on its caster and send nobody away, so a
	 * stay area counts as hurting for that answer but never makes a unit step out.
	 */
	public Area add(final CSimulation game, final CUnit source, final float x, final float y, final float radius,
			final float hurtDelay, final float duration, final boolean hurtOnly, final boolean stay) {
		final int tick = game.getGameTurnTick();
		// Only a computer player's units clear the list as they walk, and a game may have none.
		this.areas.removeIf((ended) -> (tick >= ended.endTick) || ended.source.isRemovedFromGame());
		// A unit that is hit answers the hit on its next update, so the area sends nobody away before that.
		final Area area = new Area(source, x, y, radius, tick + CTimer.wholeSteps(hurtDelay) + 1,
				tick + CTimer.wholeSteps(duration), hurtOnly, stay);
		// Without a computer player's unit to look at them, nothing else drops the ones that are over.
		this.areas.removeIf((over) -> tick >= over.endTick);
		this.areas.add(area);
		return area;
	}

	/** An area that makes nobody leave until {@link #arm} says when its damage starts to send units away. */
	public Area addUnarmed(final CSimulation game, final CUnit source, final float x, final float y,
			final float radius, final float duration) {
		final Area area = add(game, source, x, y, radius, 0, duration, false);
		area.hurtTick = Integer.MAX_VALUE;
		return area;
	}

	public void arm(final CSimulation game, final Area area, final float hurtDelay) {
		area.hurtTick = game.getGameTurnTick() + CTimer.wholeSteps(hurtDelay);
	}

	/** Whether the unit stands in an area of this source, whose damage draws no answer or run from it. */
	public boolean hurtsUnit(final CSimulation game, final CUnit unit, final CUnit source) {
		final int tick = game.getGameTurnTick();
		for (final Area area : this.areas) {
			if ((area.source == source) && (tick < area.endTick) && !source.isRemovedFromGame() && !source.isDead()
					&& ((StrictMath.hypot(unit.getX() - area.x, unit.getY() - area.y)
							- unit.getUnitType().getCollisionSize()) <= area.radius)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Called every tick for a computer player's unit; orders it out of the area it stands in.
	 */
	public void stepOut(final CSimulation game, final CUnit unit) {
		if (this.areas.isEmpty() && this.escapes.isEmpty()) {
			return;
		}
		final int tick = game.getGameTurnTick();
		if (this.areas.isEmpty() && (tick != this.pruneTick)) {
			this.pruneTick = tick;
			this.escapes.keySet().removeIf((gone) -> gone.isDead() || gone.isRemovedFromGame());
		}
		final Escape escape = this.escapes.get(unit);
		if ((escape != null) && (escape.cutTick >= 0) && (tick >= escape.cutTick)) {
			escape.cutTick = -1;
			final CBehavior running = unit.getCurrentBehavior();
			if (escape.escaping && !escape.returning && !escape.stopped && (running != null)
					&& (running.getBehaviorCategory() == CBehaviorCategory.MOVEMENT)) {
				unit.performDefaultBehavior(game);
				unit.acquisition.nextIdleAutocastScanTick = tick;
				unit.acquisition.nextIdleAcquireScanTick = tick;
				escape.nextThinkTick = tick + 1;
			}
		}
		if ((escape != null) && (tick < escape.nextThinkTick)) {
			return;
		}
		Area inside = null;
		for (final Iterator<Area> iterator = this.areas.iterator(); iterator.hasNext();) {
			final Area area = iterator.next();
			if ((tick >= area.endTick) || area.source.isRemovedFromGame() || area.source.isDead()) {
				// Measured: a spell goes with its caster; a unit that is removed or dies leaves no area behind (a
				// caster that is only ordered to stop leaves it).
				iterator.remove();
			}
			else if ((tick >= area.hurtTick) && (inside == null) && !area.stay
					&& (!area.hurtOnly || (unit.aggro.lastHurtTick >= area.firstHurtTick))
					&& ((StrictMath.hypot(unit.getX() - area.x, unit.getY() - area.y)
							- unit.getUnitType().getCollisionSize()) <= area.radius)
					&& (!isFriendly(game, area, unit) || isDrivenOutByFriend(area, unit))) {
				inside = area;
			}
		}
		final CBehavior behavior = unit.getCurrentBehavior();
		if (isStunned(behavior)) {
			// Measured: a stunned unit gives no escape order; an order given now would start when the stun ends.
			return;
		}
		final boolean idle = (behavior == null) || (behavior.getBehaviorCategory() == CBehaviorCategory.IDLE);
		if (inside == null) {
			if (escape != null) {
				if (escape.escaping && !escape.returning && idle && escape.stopped) {
					// Measured: a script's stop ends the run without the walk back; the unit stays where it stopped
					// and a later run goes on from the same place. Only the home is kept; the speed raised for the
					// run is given back now.
					if (escape.speedRaised) {
						escape.speedRaised = false;
						unit.setSpeed(escape.restoreSpeed);
					}
					return;
				}
				if (escape.escaping && !escape.returning && idle) {
					// Measured: a unit that walked the whole way out walks back to where it stood.
					escape.returning = true;
					escape.returnTick = tick;
					unit.order(game, OrderIds.attack, new AbilityPointTarget(escape.homeX, escape.homeY), true);
				}
				else if (!escape.escaping || !(escape.escaping && (behavior != null)
						&& (behavior.getBehaviorCategory() == CBehaviorCategory.MOVEMENT))) {
					if (escape.speedRaised) {
						unit.setSpeed(escape.restoreSpeed);
					}
					this.escapes.remove(unit);
				}
			}
			return;
		}
		if (behavior != null) {
			final CBehaviorCategory category = behavior.getBehaviorCategory();
			// Measured: a unit that has a target to fight keeps at it, and one on hold position never leaves.
			if ((category == CBehaviorCategory.SPELL) || (category == CBehaviorCategory.BUILD)
					|| (category == CBehaviorCategory.ATTACK) || (behavior instanceof CBehaviorHoldPosition)
					|| ((behavior == unit.moveBehavior) && ((unit.moveBehavior.getRangedBehavior() instanceof CBehaviorAttack)
								|| isWalkingToCast(unit.moveBehavior.getRangedBehavior())))) {
				return;
			}
		}
		// Measured: walking back into the area it fled, the unit runs again only after it is hurt once more.
		if ((escape != null) && escape.returning && (unit.aggro.lastHurtTick < escape.returnTick)) {
			return;
		}
		final Escape current = (escape != null) ? escape : new Escape();
		this.escapes.put(unit, current);
		current.nextThinkTick = tick + THINK_TICKS;
		if (current.returning) {
			current.returning = false;
			current.escaping = false;
		}
		if (current.escaping && !current.stopped && (behavior != null)
				&& (behavior.getBehaviorCategory() == CBehaviorCategory.MOVEMENT)) {
			return;
		}
		float fromX = unit.getX() - inside.source.getX();
		float fromY = unit.getY() - inside.source.getY();
		if (isFriendly(game, inside, unit)) {
			fromX = unit.getX() - inside.x;
			fromY = unit.getY() - inside.y;
		}
		if (inside.source == unit) {
			fromX = inside.x - unit.getX();
			fromY = inside.y - unit.getY();
		}
		current.cutTick = -1;
		beginEscape(game, unit, current, fromX, fromY, escapeDistance(game, unit, inside.source));
	}

	/**
	 * Measured on 1.29: a computer player's unit without an AI script that is hit by something it cannot hit back (an
	 * unreachable or invulnerable attacker, a spell's caster) runs the same 700 away from it and walks back when it is
	 * there, instead of the short run of a unit of a human player.
	 */
	public void runFrom(final CSimulation game, final CUnit unit, final CUnit source, final boolean shortRun) {
		final int tick = game.getGameTurnTick();
		Escape current = this.escapes.get(unit);
		if (current == null) {
			current = new Escape();
			this.escapes.put(unit, current);
		}
		current.nextThinkTick = tick + THINK_TICKS;
		if (current.returning) {
			current.returning = false;
			current.escaping = false;
		}
		final CBehavior behavior = unit.getCurrentBehavior();
		if (current.escaping && !current.stopped && (behavior != null)
				&& (behavior.getBehaviorCategory() == CBehaviorCategory.MOVEMENT)) {
			return;
		}
		beginEscape(game, unit, current, unit.getX() - source.getX(), unit.getY() - source.getY(),
				escapeDistance(game, unit, source));
		current.cutTick = shortRun ? (tick + SHORT_RUN_TICKS) : -1;
	}

	private static float escapeDistance(final CSimulation game, final CUnit unit, final CUnit source) {
		if ((source == unit) || (game.getPlayer(unit.getPlayerIndex()).getAiScript() == null)) {
			return ESCAPE_DISTANCE;
		}
		return CUnitFlight.computerDistance(game, unit, source);
	}

	/** Measured (1.29): a unit on its way to a spell target keeps the order; the area does not send it away. */
	private static boolean isWalkingToCast(final CBehavior ranged) {
		return (ranged != null) && (ranged.getBehaviorCategory() == CBehaviorCategory.SPELL);
	}

	private static boolean isFriendly(final CSimulation game, final Area area, final CUnit unit) {
		return (area.source != unit) && game.getPlayer(unit.getPlayerIndex()).hasAlliance(area.source.getPlayerIndex(),
				CAllianceType.PASSIVE);
	}

	/** Only a hero that was hurt leaves the spell of a friend, and not one the friend aims at. */
	private static boolean isDrivenOutByFriend(final Area area, final CUnit unit) {
		final CBehavior aim = area.source.getCurrentBehavior();
		return (unit.getHeroData() != null) && (unit.aggro.lastHurtTick >= area.firstHurtTick)
				&& ((aim == null) || (aim.visit(BehaviorTargetUnitVisitor.INSTANCE) != unit));
	}

	private static boolean isStunned(final CBehavior behavior) {
		return (behavior != null) && (behavior.getHighlightOrderId() == OrderIds.stunned);
	}

	/** A stop order given to a unit on its way out: it stays where it stopped without walking back. */
	public void onStopped(final CUnit unit) {
		final Escape current = this.escapes.get(unit);
		if ((current != null) && current.escaping && !current.returning) {
			current.stopped = true;
		}
	}

	private void beginEscape(final CSimulation game, final CUnit unit, final Escape current, float fromX,
			float fromY, final float distance) {
		if (!current.escaping) {
			current.escaping = true;
			current.homeX = unit.getX();
			current.homeY = unit.getY();
			final float length = (float) StrictMath.hypot(fromX, fromY);
			if (length < 1) {
				fromX = (float) StrictMath.cos(StrictMath.toRadians(unit.getFacing()));
				fromY = (float) StrictMath.sin(StrictMath.toRadians(unit.getFacing()));
			}
			else {
				fromX /= length;
				fromY /= length;
			}
			current.directionX = fromX;
			current.directionY = fromY;
		}
		current.stopped = false;
		// Measured: a unit whose speed was set to 0 still walks out of the area.
		if (!current.speedRaised && (unit.getSpeed() <= 0) && !unit.isMovementDisabled()
				&& (unit.getUnitType().getSpeed() > 0)) {
			current.restoreSpeed = unit.getBaseSpeed();
			current.speedRaised = true;
			unit.setSpeed(unit.getUnitType().getSpeed());
		}
		unit.order(game, OrderIds.move, new AbilityPointTarget(unit.getX() + (current.directionX * distance),
				unit.getY() + (current.directionY * distance)), true);
	}
}
