package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.AIUnits.distance;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.moonwell.CAbilityMoonWell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * Where the injured rest: a well fills only who stands within its reach, and the captain's home, where they are sent, is
 * seldom that near to one.
 */
final class AIMoonWells {
	/** Well inside the reach, so that one that has to stop short of its place still is within it. */
	private static final float REACH_USED = 0.5f;
	/** Measured on 1.29: hurt at the start, a unit at home in no attack group sets out for the well in the 16th second. */
	private static final int HOME_LOOK_TICKS = CTimer.wholeSteps(16);

	private AIMoonWells() {
	}

	/**
	 * Measured on 1.29: a computer player with an AI script has Replenish Mana and Life cast itself from the start, one
	 * without a script leaves it off. Once per well, so that a map that turns it off again keeps it off.
	 */
	static void turnOnReplenish(final AIController ai) {
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (ai.isOurs(unit) && unit.isBuilding() && AIUnits.isReady(unit) && (wellOf(unit) != null)
					&& ai.wellsTurnedOn.add(unit)) {
				wellOf(unit).setAutoCastOn(ai.simulation, unit, true, true);
			}
		}
	}

	/** Measured on 1.29: the hurt that stand about at home go too, though no attack group ever asked for them. */
	static void sendHurtAtHome(final AIController ai) {
		if ((ai.ticks % HOME_LOOK_TICKS) != 0) {
			return;
		}
		final List<CUnit> wells = wellsOf(ai);
		if (wells.isEmpty()) {
			return;
		}
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (isHurtAtHome(ai, unit) && !ai.injured.contains(unit) && AIUnits.isIdle(unit)
					&& AIAttack.canWalkHomeAgain(ai, unit)) {
				final CUnit well = nearestWellWithEnergy(ai, unit, wells);
				if ((well != null) && isNearHome(ai, unit, well) && !isBeside(well, unit)) {
					walkBeside(ai, well, unit);
				}
			}
		}
	}

	private static boolean isHurtAtHome(final AIController ai, final CUnit unit) {
		return AIAttack.isLifeLow(unit) && ai.isArmyUnit(unit) && !ai.attackCaptain.isMember(unit)
				&& (unit.getMovementType() != MovementType.FLY);
	}

	/** A guard far out on the map stays at its post. */
	private static boolean isNearHome(final AIController ai, final CUnit unit, final CUnit well) {
		return (distance(unit.getX(), unit.getY(), well.getX(), well.getY()) <= AIAttack.HOME_RADIUS)
				|| (ai.attackCaptain.isHomeSet() && (distance(unit.getX(), unit.getY(), ai.attackCaptain.getHomeX(),
						ai.attackCaptain.getHomeY()) <= AIAttack.HOME_RADIUS));
	}

	/** Measured on 1.29: on its way to the well the unit reads no order, and none is announced. */
	private static void walkBeside(final AIController ai, final CUnit well, final CUnit unit) {
		unit.beginBehavior(ai.simulation, unit.getMoveBehavior().reset(OrderIds.move, placeBeside(well, unit)), true);
	}

	/** The injured that stand about go to a well that can fill them; without one, home. */
	static void sendInjured(final AIController ai, final AbilityPointTarget home) {
		List<CUnit> wells = null;
		for (final CUnit unit : ai.injured) {
			if (!AIUnits.isIdle(unit) || !AIAttack.canWalkHomeAgain(ai, unit)) {
				continue;
			}
			if (wells == null) {
				wells = wellsOf(ai);
			}
			final CUnit well = nearestWellWithEnergy(ai, unit, wells);
			if (well == null ? isBesideWell(ai, unit, wells) : isBeside(well, unit)) {
				continue;
			}
			AbilityPointTarget place = null;
			if (well != null) {
				place = placeBeside(well, unit);
			}
			else if (distance(unit.getX(), unit.getY(), home.x, home.y) > AIAttack.HOME_RADIUS) {
				place = home;
			}
			if ((place != null) && unit.order(ai.simulation, OrderIds.move, place)) {
				ai.homeWalks.put(unit, ai.ticks);
			}
		}
	}

	/** On its way to a well or beside one: not to be called back to its place before it is filled. */
	static boolean isUnderCare(final AIController ai, final CUnit unit) {
		final boolean injured = ai.injured.contains(unit);
		if (!injured && !isHurtAtHome(ai, unit)) {
			return false;
		}
		final List<CUnit> wells = wellsOf(ai);
		if (isBesideWell(ai, unit, wells)) {
			return true;
		}
		final CUnit well = nearestWellWithEnergy(ai, unit, wells);
		return (well != null) && (injured || isNearHome(ai, unit, well));
	}

	private static List<CUnit> wellsOf(final AIController ai) {
		final List<CUnit> wells = new ArrayList<>();
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (ai.isOurs(unit) && unit.isBuilding() && AIUnits.isReady(unit) && (wellOf(unit) != null)) {
				wells.add(unit);
			}
		}
		return wells;
	}

	private static CAbilityMoonWell wellOf(final CUnit unit) {
		return unit.getFirstAbilityOfType(CAbilityMoonWell.class);
	}

	private static boolean isBeside(final CUnit well, final CUnit unit) {
		return well.canReach(unit, wellOf(well).getCastRange());
	}

	/** One that has run dry but gains energy fills who stands there bit by bit. */
	private static boolean isBesideWell(final AIController ai, final CUnit unit, final List<CUnit> wells) {
		for (final CUnit well : wells) {
			if (((well.getMana() > 0) || (well.getManaRegen() > 0)) && isBeside(well, unit)
					&& wellOf(well).replenishesByItself(ai.simulation, well, unit)) {
				return true;
			}
		}
		return false;
	}

	private static CUnit nearestWellWithEnergy(final AIController ai, final CUnit unit, final List<CUnit> wells) {
		CUnit nearest = null;
		float best = Float.MAX_VALUE;
		for (final CUnit well : wells) {
			final CAbilityMoonWell ability = wellOf(well);
			final float away = distance(unit.getX(), unit.getY(), well.getX(), well.getY());
			if ((away < best) && ability.hasEnergyToSpare(well)
					&& ability.replenishesByItself(ai.simulation, well, unit)) {
				best = away;
				nearest = well;
			}
		}
		return nearest;
	}

	private static AbilityPointTarget placeBeside(final CUnit well, final CUnit unit) {
		final float away = distance(unit.getX(), unit.getY(), well.getX(), well.getY());
		final float reach = well.getUnitType().getCollisionSize()
				+ (wellOf(well).getCastRange() * REACH_USED);
		final float share = away > reach ? reach / away : 1;
		return new AbilityPointTarget(well.getX() + ((unit.getX() - well.getX()) * share),
				well.getY() + ((unit.getY() - well.getY()) * share));
	}
}
