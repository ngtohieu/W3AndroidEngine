package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.AutocastType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CCreepCastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.moonwell.CAbilityMoonWell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.sappers.CAbilityKaboom;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CBuffEnsnare;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderGenericActive;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.BehaviorTargetUnitVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorApproachEnemy;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * Target acquisition and autocast for a unit: the idle and attack scans, the creep spell cast, and the ranking of candidates.
 */
final class CUnitAcquisition {
	private CUnitAcquisition() {
	}

	transient static AutoAttackTargetFinderEnum autoAttackTargetFinderEnum = new AutoAttackTargetFinderEnum();

	transient static AutocastTargetFinderEnum autocastTargetFinderEnum = new AutocastTargetFinderEnum();

	/**
	 * Measured on 1.29: a caster looks for the target of its autocast as far as its unit type acquires targets, plus its
	 * own collision size and the target's, between the centres: a Paladin (500) heals at 560 and not at 570, a Shaman
	 * (600) reaches 640 and not 650, a Sorceress (700) 740 and not 750, and a range set by a script changes nothing. The
	 * units of Neutral Hostile look at least this far.
	 */
	private static final float HOSTILE_AUTOCAST_RANGE = 600f;

	/** How far a Moon Well looks, from edge to edge; how far it gives is up to its own range. */
	private static final float MOON_WELL_SEARCH_RANGE = 600f;

	/**
	 * Measured on 1.29: a unit that cannot move (holding its position) casts its autocast spell only on a target
	 * close to it - a Priest heals a hurt ally 295 away between the centres, never one 300 away, whatever the target's
	 * size (Footman and Knight alike).
	 */
	private static final float HOLD_AUTOCAST_RANGE = 300f;

	// Measured (1.29): a caster looks for an autocast target the moment after it is made, then every 3 s while no look
	// casts, also when the caster has something else to do, and again as soon as the spell's cooldown ends (Spell Steal,
	// Web, Heal).
	static final int AUTOCAST_IDLE_RESCAN_TICKS = CTimer.wholeSteps(3.0f);

	// Measured (1.29): the look after one that casts comes at least this many seconds later.
	private static final int AUTOCAST_MIN_CAST_TICKS = CTimer.wholeSteps(1.0f);

	// Measured (1.29): Frost Armor takes a friend within a moment of an attack's hit, so its caster cannot wait for
	// the 3 s beat. A hit stays news for one look.
	private static final int HIT_LOOK_TICKS = CTimer.wholeSteps(0.1f);

	// Measured (1.29): an idle unit looks for something to attack every half second, not every step. A new unit
	// first looks up to half a second after it is made, at its own phase; an order, or the end of one, makes it look
	// at once. Changing the acquisition range does not.
	static final int IDLE_ACQUIRE_SCAN_TICKS = CTimer.wholeSteps(0.5f);

	// Measured (1.29): a unit that takes a target it finds no way to at all takes the next one about a second later,
	// half of it spent on the attempt, which ends at once here.
	static final int NO_WAY_LOOK_TICKS = CTimer.wholeSteps(0.8f);
	private static final int HELD_LOOK_IN_RANGE_TICKS = 3;

	static boolean autoAcquireTargets(final CUnit self, final CSimulation game, final boolean disableMove) {
		return autoAcquireTargets(self, game, disableMove, true);
	}

	static boolean autoAcquireTargets(final CUnit self, final CSimulation game, final boolean disableMove, final boolean attack) {
		return autoAcquireTargets(self, game, disableMove, attack, false);
	}

	// Measured (1.29): an Ancient of War told to train or research in a fight strikes no more, here while it does so.
	private static boolean autoAcquireTargets(final CUnit self, final CSimulation game, final boolean disableMove,
			final boolean attack, final boolean holdPosition) {
		// Cinematic maps park hostile units hidden among the player's (ShowUnit false); hidden units carry out
		// script orders but never pick targets themselves.
		if (self.hidden) {
			return false;
		}
		final boolean autocast = lookForDueAutocast(self, game, disableMove);
		if (!autocast) {
			if (attack && self.auto.autoAttack && !self.isBuildQueueActive()) {
				return autoAcquireAttackTargets(self, game, disableMove, holdPosition);
			}
		}
		return autocast;
	}

	/**
	 * Measured on 1.29: Heal is cast 0.04 to 0.09 s after an enemy's blow hits an ally in range, not at the next look of
	 * its clock. A caster that is hit itself waits for the clock.
	 */
	static void callHealers(final CUnit hit, final CSimulation game, final CUnit attacker) {
		if (hit.getLife() >= hit.getMaximumLife()) {
			return;
		}
		for (final CUnit healer : game.getAutocasters()) {
			if (healer.auto.autoCast && (healer.autocastAbility != null) && (healer != hit)
					&& (healer.autocastAbility.getAutocastType() == AutocastType.LOWESTHP)
					&& healer.canReach(hit, AutocastTargetFinderEnum.autocastRange(game, healer))) {
				final CPlayer owner = game.getPlayer(healer.getPlayerIndex());
				if (owner.hasAlliance(hit.getPlayerIndex(), CAllianceType.PASSIVE)
						&& !owner.hasAlliance(attacker.getPlayerIndex(), CAllianceType.PASSIVE)) {
					healer.acquisition.allyHitTick = game.getGameTurnTick();
				}
			}
		}
	}

	private static boolean isLookForHitAllyDue(final CUnit self, final CSimulation game) {
		final int tick = game.getGameTurnTick();
		final int since = tick - self.acquisition.allyHitTick;
		return (self.acquisition.allyHitTick != 0) && (since > 0) && (since <= HIT_LOOK_TICKS)
				&& (tick >= self.acquisition.allyHitLooksFromTick);
	}

	static boolean isAutocastLookDue(final CUnit self, final CSimulation game) {
		return (game.getGameTurnTick() >= self.acquisition.nextIdleAutocastScanTick) || isLookForHitAllyDue(self, game);
	}

	/** To be asked every step: a look acts only on its own beat. */
	static boolean lookForDueAutocast(final CUnit self, final CSimulation game, final boolean disableMove) {
		return !self.hidden && self.auto.autoCast && (self.autocastAbility != null)
				&& isAutocastLookDue(self, game)
				&& lookForAutocastTarget(self, game, disableMove);
	}

	/**
	 * {@link #autoAcquireTargets} for a unit standing idle or holding its position: it looks for something to attack
	 * only when its scan is due. A unit holding its position (the one that cannot move) takes only what it can hit
	 * from where it stands.
	 */
	static boolean autoAcquireIdleTargets(final CUnit self, final CSimulation game, final boolean disableMove) {
		final int tick = game.getGameTurnTick();
		final boolean due = tick >= self.acquisition.nextIdleAcquireScanTick;
		if (due) {
			self.acquisition.nextIdleAcquireScanTick = tick + IDLE_ACQUIRE_SCAN_TICKS;
		}
		else if (((self.acquisition.idleLookHeldUntilTick - tick) > 0) && self.auto.autoAttack && !self.hidden
				&& !self.isBuildQueueActive() && (((self.acquisition.idleLookHeldUntilTick - tick) % HELD_LOOK_IN_RANGE_TICKS) == 0)
				&& autoAcquireAttackTargets(self, game, disableMove, true)) {
			// Measured (1.29): only a target it would have to walk to waits; one within its attack range is taken at once.
			return true;
		}
		return autoAcquireTargets(self, game, disableMove, due, disableMove)
				|| (due && !disableMove && approachEnemy(self, game));
	}

	private static final War3ID GHOST = War3ID.fromString("Agho");

	/**
	 * A ghost without a weapon (a Shade) goes for enemies all the same: its ability leaves it the look for targets, or
	 * takes it away, by its first field.
	 */
	private static boolean approachEnemy(final CUnit self, final CSimulation game) {
		if (!self.getCurrentAttacks().isEmpty() || !self.auto.autoAttack || self.hidden || self.isMovementDisabled()
				|| (self.getCurrentBehavior() != self.stopBehavior) || !isGhost(self)) {
			return false;
		}
		final CUnit enemy = findEnemyToApproach(self, game);
		if (enemy == null) {
			return false;
		}
		self.beginBehavior(game, new CBehaviorApproachEnemy(self).reset(game, enemy), true);
		return true;
	}

	private static boolean isGhost(final CUnit unit) {
		final List<CAbility> abilities = unit.getAbilities();
		for (int i = 0, n = abilities.size(); i < n; i++) {
			if (GHOST.equals(abilities.get(i).getCode())) {
				return true;
			}
		}
		return false;
	}

	static CUnit findEnemyToApproach(final CUnit self, final CSimulation game) {
		if (self.acquisition.ghostApproachOff) {
			return null;
		}
		final CPlayer owner = game.getPlayer(self.playerIndex);
		final float range = self.acquisitionRange;
		final CUnit[] best = new CUnit[1];
		final int[] bestRank = new int[1];
		final double[] bestDistance = new double[1];
		game.getWorldCollision().enumUnitsInRange(self.getX(), self.getY(), range, (unit) -> {
			if (owner.hasAlliance(unit.getPlayerIndex(), CAllianceType.PASSIVE) || !unit.isAutoTargetable()
					|| unit.isHidden() || unit.isDead() || unit.isInvulnerable()
					// a ward new enough to be seen still does not draw it
					|| unit.getClassifications().contains(CUnitClassification.WARD)
					|| unit.isUnitType(CUnitTypeJass.SLEEPING) || !self.canReach(unit, range)
					|| !unit.isVisible(game, self.playerIndex)) {
				return false;
			}
			final int rank = acquireRank(game, self, unit);
			final double distance = self.distanceSquaredNoCollision(unit.getX(), unit.getY());
			if ((best[0] == null) || (rank > bestRank[0]) || ((rank == bestRank[0]) && ((distance < bestDistance[0])
					|| ((distance == bestDistance[0]) && takenFirstOnTie(unit, best[0]))))) {
				best[0] = unit;
				bestRank[0] = rank;
				bestDistance[0] = distance;
			}
			return false;
		});
		return best[0];
	}

	// A crowd round a unit only some can stand at takes it again and again: the search, the costly part, is made anew
	// this often while neither the unit nor its target has moved far.
	private static final int UNREACHABLE_SEARCH_TICKS = CTimer.wholeSteps(5f);
	private static final float UNREACHABLE_SAME_PLACE_SQUARED = 128f * 128f;

	private static final int UNREACHABLE_UNITS_KEPT = 8;

	static void rememberUnreachable(final CUnit self, final CSimulation game, final CUnit target) {
		final CUnitAcquisitionState state = self.acquisition;
		if (state.unreachableUnits == null) {
			state.unreachableUnits = new ArrayList<>();
		}
		final int tick = game.getGameTurnTick();
		final int handleId = target.getHandleId();
		state.unreachableUnits.removeIf((known) -> (tick >= known.untilTick) || (known.handleId == handleId));
		if (state.unreachableUnits.size() >= UNREACHABLE_UNITS_KEPT) {
			state.unreachableUnits.remove(0);
		}
		state.unreachableUnits.add(
				new CUnitAcquisitionState.UnreachableUnit(tick + UNREACHABLE_SEARCH_TICKS,
						game.getPathingGrid().getOverlayVersion(), self, target));
	}

	/**
	 * Measured: a creep whose enemy stands behind a closed wall stays at the wall and goes for it as soon as the wall
	 * opens. It does so while it sees the enemy in its acquisition range and both keep their places.
	 */
	static boolean waitsForUnreachable(final CUnit self, final CSimulation game) {
		if ((self.acquisition.unreachableUnits == null) || !self.aggro.guarding || !self.aggro.guardEngaged
				|| !self.auto.autoAttack || (self.getAttackBehavior() == null)
				|| !(self.getAttackBehavior().getTarget() instanceof CUnit)) {
			return false;
		}
		final CUnit target = (CUnit) self.getAttackBehavior().getTarget();
		final CUnitAcquisitionState.UnreachableUnit known = findUnreachable(self, target);
		return (known != null) && haveStayed(known, self, target) && !target.isDead() && !target.isHidden()
				&& !target.isRemovedFromGame() && !target.isInvulnerable() && target.isAutoTargetable()
				&& !game.getPlayer(self.playerIndex).hasAlliance(target.playerIndex, CAllianceType.PASSIVE)
				&& self.canReach(target, self.acquisitionRange) && target.isVisible(game, self.playerIndex)
				&& (CUnitAggro.distanceFromGuardSpot(self) <= game.getGameplayConstants().getGuardDistance());
	}

	/** Once the ground has changed, the next look goes for the units no way was found to before. */
	static void noticeOpenedGround(final CUnit self, final CSimulation game) {
		final int groundVersion = game.getPathingGrid().getOverlayVersion();
		for (final CUnitAcquisitionState.UnreachableUnit known : self.acquisition.unreachableUnits) {
			if (known.groundVersion != groundVersion) {
				known.groundVersion = groundVersion;
				known.untilTick = game.getGameTurnTick();
			}
		}
	}

	private static CUnitAcquisitionState.UnreachableUnit findUnreachable(final CUnit self, final CUnit target) {
		final List<CUnitAcquisitionState.UnreachableUnit> units = self.acquisition.unreachableUnits;
		if (units != null) {
			final int handleId = target.getHandleId();
			for (int i = 0, n = units.size(); i < n; i++) {
				if (units.get(i).handleId == handleId) {
					return units.get(i);
				}
			}
		}
		return null;
	}

	static boolean hasFoundNoWayTo(final CUnit self, final CUnit target) {
		final CUnitAcquisitionState.UnreachableUnit known = findUnreachable(self, target);
		return (known != null) && haveStayed(known, self, target);
	}

	private static boolean haveStayed(final CUnitAcquisitionState.UnreachableUnit known, final CUnit self,
			final CUnit target) {
		return (self.distanceSquaredNoCollision(known.fromX, known.fromY) <= UNREACHABLE_SAME_PLACE_SQUARED)
				&& (target.distanceSquaredNoCollision(known.x, known.y) <= UNREACHABLE_SAME_PLACE_SQUARED);
	}

	static boolean isKnownUnreachable(final CUnit self, final CSimulation game, final CUnit target) {
		final CUnitAcquisitionState.UnreachableUnit known = findUnreachable(self, target);
		return (known != null) && (game.getGameTurnTick() < known.untilTick) && haveStayed(known, self, target);
	}

	/** A creep that is idle or on its way home again did not get to the unit it left its place for. */
	private static void giveUpFarUnit(final CUnit self) {
		final CUnitAcquisitionState state = self.acquisition;
		final CUnit unit = state.farUnit;
		state.farUnit = null;
		if (unit.isDead() || (self.getAttackBehavior() == null) || (self.getAttackBehavior().getTarget() != unit)) {
			return;
		}
		if (state.givenUpUnits == null) {
			state.givenUpUnits = new ArrayList<>();
		}
		state.givenUpUnits.removeIf((givenUp) -> !hasStayed(givenUp) || (givenUp.unit == unit));
		state.givenUpUnits.add(new CUnitAcquisitionState.GivenUpUnit(unit));
	}

	private static boolean hasStayed(final CUnitAcquisitionState.GivenUpUnit givenUp) {
		return !givenUp.unit.isDead() && !givenUp.unit.isRemovedFromGame() && (givenUp.unit
				.distanceSquaredNoCollision(givenUp.x, givenUp.y) <= UNREACHABLE_SAME_PLACE_SQUARED);
	}

	private static void forgetGoneUnits(final CUnitAcquisitionState state) {
		state.givenUpUnits.removeIf((givenUp) -> givenUp.unit.isDead() || givenUp.unit.isRemovedFromGame());
		if (state.givenUpUnits.isEmpty()) {
			state.givenUpUnits = null;
		}
	}

	private static boolean hasGivenUp(final CUnit self, final CUnit unit) {
		if (self.acquisition.givenUpUnits != null) {
			for (final CUnitAcquisitionState.GivenUpUnit givenUp : self.acquisition.givenUpUnits) {
				if (givenUp.unit == unit) {
					return hasStayed(givenUp);
				}
			}
		}
		return false;
	}

	static void rememberCastGivenUp(final CUnit self, final CSimulation game, final CUnit target) {
		final CUnitAcquisitionState state = self.acquisition;
		state.castGivenUpUntilTick = game.getGameTurnTick() + UNREACHABLE_SEARCH_TICKS;
		state.castGivenUpHandleId = target.getHandleId();
		state.castGivenUpFromX = self.getX();
		state.castGivenUpFromY = self.getY();
		state.castGivenUpX = target.getX();
		state.castGivenUpY = target.getY();
	}

	/** Whether the unit gave up its walk to cast on the target a short while ago, and neither has moved far since. */
	static boolean isCastGivenUp(final CUnit self, final CSimulation game, final CUnit target) {
		final CUnitAcquisitionState state = self.acquisition;
		return (game.getGameTurnTick() < state.castGivenUpUntilTick) && (state.castGivenUpHandleId == target.getHandleId())
				&& (self.distanceSquaredNoCollision(state.castGivenUpFromX, state.castGivenUpFromY) <= UNREACHABLE_SAME_PLACE_SQUARED)
				&& (target.distanceSquaredNoCollision(state.castGivenUpX, state.castGivenUpY) <= UNREACHABLE_SAME_PLACE_SQUARED);
	}

	static boolean isIdleLookDue(final CUnit self, final CSimulation game) {
		return game.getGameTurnTick() >= self.acquisition.nextIdleAcquireScanTick;
	}

	/** Whether the unit was told to hold its position: whatever it takes on, it does not walk to it. */
	private static boolean holdsPosition(final CUnit self) {
		return (self.holdPositionBehavior != null) && (self.orders.defaultBehavior == self.holdPositionBehavior);
	}

	/** Attacks an enemy the unit can hit from where it stands, if there is one. */
	static boolean takeTargetInReach(final CUnit self, final CSimulation game) {
		return !self.hidden && self.auto.autoAttack && autoAcquireAttackTargets(self, game, holdsPosition(self), true);
	}

	/** The same look of a unit on its way back from a target it lost (measured on 1.29). */
	static void lookForTargetOnWayBack(final CUnit self, final CSimulation game) {
		final int tick = game.getGameTurnTick();
		if (tick < self.acquisition.nextIdleAcquireScanTick) {
			return;
		}
		self.acquisition.nextIdleAcquireScanTick = tick + IDLE_ACQUIRE_SCAN_TICKS;
		if (!self.hidden && self.auto.autoAttack) {
			autoAcquireAttackTargets(self, game, false);
		}
	}

	/**
	 * Measured (1.29): a creep with spells starts its fight, and so thinks of its spells, as soon as an enemy is sent to
	 * attack it; without spells, or when an enemy only comes near, it looks at its own phase.
	 */
	static void onAttackOrdered(final CUnit self, final CSimulation game, final CUnit attacker) {
		if ((attacker != self) && game.castsCreepSpells(self.playerIndex) && !self.isDead()
				&& !game.getPlayer(self.playerIndex).hasAlliance(attacker.playerIndex, CAllianceType.PASSIVE)) {
			for (final CAbility ability : self.abilities) {
				if (!ability.isDisabled() && CCreepCastAbility.isCreepSpell(ability)) {
					self.acquisition.nextIdleAcquireScanTick = Math.min(self.acquisition.nextIdleAcquireScanTick, game.getGameTurnTick());
					if (isWalkingToStructure(self, game)) {
						self.acquisition.creepCastFighting = false;
					}
					return;
				}
			}
		}
	}

	// Measured (1.29): a creep on its way to a structure it sees from afar begins its fight, and so its thinking, when an
	// enemy is sent against it, not when it set out.
	private static boolean isWalkingToStructure(final CUnit self, final CSimulation game) {
		CBehavior behavior = self.orders.currentBehavior;
		if (behavior instanceof CBehaviorMove) {
			behavior = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		if (!(behavior instanceof CBehaviorAttack)) {
			return false;
		}
		final CUnit target = behavior.visit(BehaviorTargetUnitVisitor.INSTANCE);
		return (target != null) && target.isBuilding() && !((CBehaviorAttack) behavior).isWithinRange(game);
	}

	/**
	 * A new unit's first scan, from the step it is made to just under a scan period away: one uniform draw when the unit
	 * is made, so units made together look at phases of their own that differ from game to game (measured: 0 to 0.5 s,
	 * mean a quarter second, no tie to the unit's handle or creation order).
	 */
	static int firstIdleAcquireScanDelay(final CSimulation game) {
		return (int) (game.getCombatRandom().nextFloat() * IDLE_ACQUIRE_SCAN_TICKS);
	}

	/**
	 * The autocast look of a unit whose look may be due. The looks go on while the unit is busy or its autocast is off;
	 * one that fell in such a time is over, and the next comes at the same beat.
	 */
	static boolean lookForAutocastTarget(final CUnit self, final CSimulation game, final boolean disableMove) {
		final int tick = game.getGameTurnTick();
		final int nextScanTick = self.acquisition.nextIdleAutocastScanTick;
		if (tick < nextScanTick) {
			self.acquisition.allyHitTick = 0;
			if (autocastCooldownTicks(self, game) > 0) {
				return false;
			}
			scheduleLookAfterCast(self, game);
			if (autoAcquireAutocastTargets(self, game, disableMove)) {
				return true;
			}
			self.acquisition.nextIdleAutocastScanTick = nextScanTick;
			return false;
		}
		final boolean waitsForHit = self.autocastAbility.getAutocastType() == AutocastType.BEINGATTACKED;
		final int late = waitsForHit ? 0
				: (tick - self.acquisition.nextIdleAutocastScanTick) % AUTOCAST_IDLE_RESCAN_TICKS;
		// Turned on after the unit's own update of that step, the look at once is the one of the next step.
		if ((late != 0) && !((late == 1) && (self.acquisition.autocastLookAtOnceTick == (tick - 1)))) {
			self.acquisition.nextIdleAutocastScanTick = tick + (AUTOCAST_IDLE_RESCAN_TICKS - late);
			return false;
		}
		final int cooldownTicks = autocastCooldownTicks(self, game);
		if (cooldownTicks > 0) {
			self.acquisition.nextIdleAutocastScanTick = tick + Math.min(cooldownTicks, AUTOCAST_IDLE_RESCAN_TICKS);
			return false;
		}
		// before the order: the cast may begin inside it
		scheduleLookAfterCast(self, game);
		final float mana = self.getMana();
		if (autoAcquireAutocastTargets(self, game, disableMove)) {
			if (self.autocastAbility instanceof CAbilityMoonWell) {
				if (self.getMana() < mana) {
					// It has filled its target inside the order and goes on with the next one at once.
					restartAutocastLooks(self, game);
				}
				else {
					// It had nothing to give: that is a look that casts nothing.
					self.acquisition.nextIdleAutocastScanTick = tick + AUTOCAST_IDLE_RESCAN_TICKS;
				}
			}
			return true;
		}
		self.acquisition.nextIdleAutocastScanTick = tick
				+ (waitsForHit ? HIT_LOOK_TICKS : AUTOCAST_IDLE_RESCAN_TICKS);
		return false;
	}

	/** Measured (1.29): the look after a cast comes when the cast and the longer of backswing and cooldown are over. */
	private static void scheduleLookAfterCast(final CUnit self, final CSimulation game) {
		self.acquisition.nextIdleAutocastScanTick = game.getGameTurnTick() + castPeriodTicks(self);
		self.acquisition.allyHitLooksFromTick = game.getGameTurnTick() + AUTOCAST_MIN_CAST_TICKS;
	}

	private static int castPeriodTicks(final CUnit self) {
		final CAutocastAbility ability = self.autocastAbility;
		float castingTime = 0;
		float cooldown = 0;
		if (ability instanceof CAbilityAbilityBuilderGenericActive) {
			final CAbilityAbilityBuilderGenericActive spell = (CAbilityAbilityBuilderGenericActive) ability;
			castingTime = spell.ignoreCastTime() ? 0 : spell.getCastTime();
			cooldown = spell.getCooldown();
		}
		else if (ability instanceof CAbilitySpellBase) {
			castingTime = ((CAbilitySpellBase) ability).getCastingTime();
			cooldown = ((CAbilitySpellBase) ability).getCooldown();
		}
		final float period = castingTime + self.getCastPoint() + Math.max(self.getCastBackswingPoint(), cooldown);
		return Math.max(CTimer.ceilSteps(period), AUTOCAST_MIN_CAST_TICKS);
	}

	/** An autocast begins: its period counts from here, after the walk and the turn to the target. */
	static void onAutocastBegins(final CUnit self, final CSimulation game, final CAbility ability) {
		if (ability == self.autocastAbility) {
			scheduleLookAfterCast(self, game);
		}
	}

	/** Measured (1.29): the looks start again, the first at once, when the unit is made and when an ordered cast ends. */
	static void restartAutocastLooks(final CUnit self, final CSimulation game) {
		self.acquisition.nextIdleAutocastScanTick = game.getGameTurnTick() + 1;
	}

	/**
	 * The looks for the autocast ability of a unit just made or that just got it, null for none. Measured on 1.29: a new
	 * Avatar of Vengeance gives its first order after 3 s.
	 */
	static void startAutocastLooks(final CUnit self, final CSimulation game, final CAutocastAbility ability) {
		if ((ability != null) && (ability.getBaseOrderId() == OrderIds.vengeance)) {
			self.acquisition.nextIdleAutocastScanTick = game.getGameTurnTick() + AUTOCAST_IDLE_RESCAN_TICKS;
		}
		else {
			restartAutocastLooks(self, game);
		}
	}

	/**
	 * What a unit took up by itself is over: it looks again on the next step, the first it is free on, but not sooner
	 * after the job began than after any cast. A spell on cooldown puts that look off by itself.
	 */
	static void lookAtEndOfAutocast(final CUnit self, final CSimulation game, final CBehavior ended) {
		int next = self.acquisition.nextIdleAutocastScanTick;
		if ((self.autocastAbility != null)
				&& (self.autocastAbility.getBaseOrderId() == ended.getHighlightOrderId())) {
			next += AUTOCAST_MIN_CAST_TICKS - castPeriodTicks(self);
		}
		self.acquisition.nextIdleAutocastScanTick = Math.max(next, game.getGameTurnTick() + 1);
	}

	static int autocastCooldownTicks(final CUnit self, final CSimulation game) {
		if (self.autocastAbility instanceof AbilityBuilderAbility) {
			return (int) ((AbilityBuilderAbility) self.autocastAbility).getCooldownRemainingTicks(game, self);
		}
		if (self.autocastAbility instanceof CAbilitySpellBase) {
			return self.getCooldownRemainingTicks(game, ((CAbilitySpellBase) self.autocastAbility).getCooldownKey());
		}
		return 0;
	}

	static boolean autoAcquireAutocastTargets(final CUnit self, final CSimulation game, final boolean disableMove) {
		if ((self.autocastAbility != null) && !self.autocastAbility.isDisabled()
				&& self.autocastAbility.getAutocastType() != AutocastType.NOAUTOCASTBEHAVIOR
				&& !isCastByCreepRules(self, game)) {
			if (self.autocastAbility.getAutocastType() == AutocastType.NOTARGET) {
				final BooleanAbilityTargetCheckReceiver<Void> booleanTargetReceiver = new BooleanAbilityTargetCheckReceiver<Void>();
				self.autocastAbility.checkCanAutoTargetNoTarget(game, self, self.playerIndex,
						self.autocastAbility.getBaseOrderId(), booleanTargetReceiver);
				if (booleanTargetReceiver.isTargetable()
						&& !isTooWeakFor(self, self.autocastAbility.getBaseOrderId())) {
					return self.order(game, self.autocastAbility.getBaseOrderId(), null, true);
				}
			} else if (self.autocastAbility.getAutocastType() != AutocastType.NONE) {
				if (self.placement.collisionRectangle != null) {
					CWidget.tempRect.set(self.placement.collisionRectangle);
				} else {
					CWidget.tempRect.set(self.getX(), self.getY(), 0, 0);
				}
				autocastTargetFinderEnum.reset(game, self, self.autocastAbility, disableMove);
				final float halfSize = autocastTargetFinderEnum.searchRange;
				CWidget.tempRect.x -= halfSize;
				CWidget.tempRect.y -= halfSize;
				CWidget.tempRect.width += halfSize * 2;
				CWidget.tempRect.height += halfSize * 2;
				// The search for the nearest enemy takes no unit of an owner the caster is passive toward, so a crowd of
				// them is left out. Not for the abilities from data: their conditions can draw random numbers, keep
				// values and search the world themselves, so each unit is still asked about, from a list.
				if ((self.autocastAbility.getAutocastType() == AutocastType.NEARESTENEMY)
						&& !(self.autocastAbility instanceof AbilityBuilderAbility)) {
					game.getWorldCollision().enumUnitsInRectReadOnly(CWidget.tempRect, autocastTargetFinderEnum,
							CUnitAggro.passiveOwners(game, game.getPlayer(self.playerIndex)));
				} else {
					game.getWorldCollision().enumUnitsInRect(CWidget.tempRect, autocastTargetFinderEnum);
				}
				final CUnit target = autocastTargetFinderEnum.finish();
				if (target != null) {
					return self.order(game, self.autocastAbility.getBaseOrderId(), target, true);
				}
			}
		}
		return false;
	}

	/**
	 * The creeps' own variant of a spell their type casts by itself: what was measured of their casts, with the autocast
	 * on, is in {@link CCreepCasting}, and the look for targets would cast it a second time.
	 */
	private static boolean isCastByCreepRules(final CUnit self, final CSimulation game) {
		final War3ID named = self.getUnitType().getDefaultAutocastAbility();
		if ((named == null) || !game.castsCreepSpells(self.playerIndex)) {
			return false;
		}
		final CAbility spell = (CAbility) self.autocastAbility;
		return named.equals(spell.getCode()) && !named.equals(spell.getAlias()) && CCreepCastAbility.isCreepSpell(spell);
	}

	static boolean autoAcquireAttackTargets(final CUnit self, final CSimulation game, final boolean disableMove) {
		return autoAcquireAttackTargets(self, game, disableMove, false, false);
	}

	/**
	 * The scan of a creep made at night: a structure it would only wake for does not count yet. Measured on 1.29: it
	 * counts the distance between the centres, an enemy 559 away is left to a creep with the default range of 500 while
	 * one 400 away is fought.
	 */
	static boolean autoAcquireAttackTargetsInOwnRange(final CUnit self, final CSimulation game,
			final boolean disableMove) {
		autoAttackTargetFinderEnum.centerReach = true;
		try {
			return autoAcquireAttackTargets(self, game, disableMove, false, true);
		}
		finally {
			autoAttackTargetFinderEnum.centerReach = false;
		}
	}

	/** The look of a creep about to fall asleep. */
	static boolean takeTargetInOwnRange(final CUnit self, final CSimulation game) {
		return autoAcquireAttackTargets(self, game, self.isMovementDisabled(), false, true);
	}

	private static boolean autoAcquireAttackTargets(final CUnit self, final CSimulation game, final boolean disableMove,
			final boolean attackRangeOnly) {
		return autoAcquireAttackTargets(self, game, disableMove, attackRangeOnly, false);
	}

	private static boolean autoAcquireAttackTargets(final CUnit self, final CSimulation game, final boolean disableMove,
			final boolean attackRangeOnly, final boolean ownRangeOnly) {
		if (self.acquisition.farUnit != null) {
			giveUpFarUnit(self);
		}
		if (self.acquisition.givenUpUnits != null) {
			forgetGoneUnits(self.acquisition);
		}
		if (goesForEnemies(self)) {
			if (self.placement.collisionRectangle != null) {
				CWidget.tempRect.set(self.placement.collisionRectangle);
			} else {
				CWidget.tempRect.set(self.getX(), self.getY(), 0, 0);
			}
			float halfSize = self.acquisitionRange;
			if (attackRangeOnly) {
				for (final CUnitAttack attack : self.getCurrentAttacks()) {
					halfSize = Math.max(halfSize, attack.getRange());
				}
			}
			CWidget.tempRect.x -= halfSize;
			CWidget.tempRect.y -= halfSize;
			CWidget.tempRect.width += halfSize * 2;
			CWidget.tempRect.height += halfSize * 2;
			if (self.priorityAttackTargets != null) {
				game.getWorldCollision().enumUnitsInRectReadOnly(CWidget.tempRect,
						autoAttackTargetFinderEnum.reset(game, self, disableMove, self.priorityAttackTargets, attackRangeOnly).ownRange(true),
						CUnitAggro.passiveOwners(game, game.getPlayer(self.playerIndex)));
				if (autoAttackTargetFinderEnum.attackNearest()) {
					return true;
				}
			}
			game.getWorldCollision().enumUnitsInRectReadOnly(CWidget.tempRect,
					autoAttackTargetFinderEnum.reset(game, self, disableMove, null, attackRangeOnly).ownRange(true),
					CUnitAggro.passiveOwners(game, game.getPlayer(self.playerIndex)));
			// Only a structure is seen from farther than the acquisition range, and only when nothing was found.
			if (!attackRangeOnly && !ownRangeOnly && !disableMove && (autoAttackTargetFinderEnum.nearestTarget == null)) {
				final CUnit target = CCreepStructures.nearest(game, self);
				// that look used this finder too
				autoAttackTargetFinderEnum.reset(game, self, disableMove, null, false);
				if (target != null) {
					self.acquisition.farUnit = target.isBuilding() ? null : target;
					autoAttackTargetFinderEnum.ownRange(false).call(target);
				}
			}
			return autoAttackTargetFinderEnum.attackNearest();
		}
		return false;
	}

	static final float CREEP_FAR_STRUCTURE_MIN_ACQUISITION = 300f;
	private static final int CREEP_FAR_STRUCTURE_MIN_LEVEL = 7;

	// Measured on 1.29: a creep of level 7 or more (an Ogre Lord with 200 took a Great Hall 900 away) or with an acquisition
	// range of 300 or more goes for a structure from afar; a lower one with 200 to 275 (the creeps a map places at its camps)
	// takes a structure only within that range (a Murloc with 250 left a Town Hall 532 away alone, with 300 took one 900 away). Only a creep at its place that can leave it looks that far, not one a
	// script sends across the map.
	static boolean seesStructuresFarAway(final CSimulation game, final CUnit self) {
		return self.aggro.guarding && !CUnitAggro.isAttackMoving(self)
				&& (self.orders.defaultBehavior != self.patrolBehavior) && game.isNeutralAggressive(self.playerIndex)
				&& ((self.acquisitionRange >= CREEP_FAR_STRUCTURE_MIN_ACQUISITION)
						|| (self.getUnitType().getLevel() >= CREEP_FAR_STRUCTURE_MIN_LEVEL))
				&& !self.isMovementDisabled();
	}

	/** Not a worker, nor a unit in a form without weapons. */
	private static boolean goesForEnemies(final CUnit self) {
		return !self.getCurrentAttacks().isEmpty() && !self.classifications.contains(CUnitClassification.PEON);
	}

	/** Whether the unit could take the other one by itself if its acquisition range were as given. */
	static boolean canTakeWithin(final CSimulation game, final CUnit self, final CUnit target, final float range) {
		if (!goesForEnemies(self)) {
			return false;
		}
		autoAttackTargetFinderEnum.reset(game, self, false, null, false).reach = range;
		autoAttackTargetFinderEnum.call(target);
		return autoAttackTargetFinderEnum.nearestTarget != null;
	}

	// Measured (1.29): a unit that attacks what it took on its own looks again every half second, between swings, and
	// turns to an enemy of a better rank (see acquireRank) that stands within a range that follows its default
	// acquisition range as RETARGET_SLOPE * (range - RETARGET_BASE), counted between the edges (Footman 500: 315 between
	// centers, Rifleman 600: 450, Archer 800: 725). Attack orders keep their target; the range does not follow
	// SetUnitAcquireRange.
	static final int RETARGET_SCAN_TICKS = CTimer.wholeSteps(0.5f);
	static final float RETARGET_BASE = 315f;
	static final float RETARGET_SLOPE = 1.37f;

	static boolean reacquireBetterTarget(final CUnit self, final CSimulation game, final CUnit current,
			final boolean disableMove) {
		return reacquireBetterTarget(self, game, current, disableMove, false);
	}

	/** The look of a unit sent at heroes that is still on its way to another target. */
	static boolean turnToHero(final CUnit self, final CSimulation game, final CUnit current) {
		return !isRealHero(current) && !canAttackFromHere(self, game, current)
				&& reacquireBetterTarget(self, game, current, self.isMovementDisabled(), true);
	}

	/**
	 * Measured: a creep that follows an attacker far away turns to another enemy that is near, one 100 to 200 away always
	 * and one 300 away sometimes, which is about as far as a unit looks between its swings. One that was only brought
	 * along by its camp, not attacked by the enemy it goes for, keeps that enemy.
	 */
	static void leaveFarTargetForNearOne(final CUnit self, final CSimulation game) {
		if (!self.aggro.guarding || !game.isNeutralAggressive(self.playerIndex)
				|| (game.getGameTurnTick() < self.acquisition.nextRetargetScanTick)
				|| (self.getCurrentOrder() instanceof COrderTargetWidget)) {
			return;
		}
		final CUnit current = self.moveBehavior.getRangedBehavior().getTarget().visit(AbilityTargetVisitor.UNIT);
		if ((current == null) || (current.getHandleId() != self.aggro.lastHitterId) || current.isBuilding()
				|| self.canReach(current, retargetReach(self))) {
			return;
		}
		reacquireTarget(self, game, current, self.isMovementDisabled(), false, (RANK_FIGHTER << PREFERENCE_BITS) - 1);
	}

	private static float retargetReach(final CUnit self) {
		return RETARGET_SLOPE * (self.unitType.getDefaultAcquisitionRange() - RETARGET_BASE);
	}

	private static boolean reacquireBetterTarget(final CUnit self, final CSimulation game, final CUnit current,
			final boolean disableMove, final boolean heroesOnly) {
		if (game.getGameTurnTick() < self.acquisition.nextRetargetScanTick) {
			return false;
		}
		final int currentRank = heroesOnly ? (RANK_ATTACKER | ATTACKS_ME | ATTACKS_MY_SIDE)
				: (acquireRank(game, self, current) | ATTACKS_ME | ATTACKS_MY_SIDE);
		// The preferences of a computer's unit never take it from a target it holds.
		return reacquireTarget(self, game, current, disableMove, heroesOnly,
				(currentRank << PREFERENCE_BITS) | ALL_PREFERENCES);
	}

	private static boolean reacquireTarget(final CUnit self, final CSimulation game, final CUnit current,
			final boolean disableMove, final boolean heroesOnly, final int minRank) {
		final int tick = game.getGameTurnTick();
		self.acquisition.nextRetargetScanTick = tick + RETARGET_SCAN_TICKS;
		if (self.hidden || current.isDead() || self.getCurrentAttacks().isEmpty()
				|| self.classifications.contains(CUnitClassification.PEON) || !self.auto.autoAttack) {
			return false;
		}
		final float reach = retargetReach(self);
		if (reach <= 0) {
			return false;
		}
		if (!heroesOnly && (minRank >= (RANK_ATTACKER << PREFERENCE_BITS))) {
			return false;
		}
		if (self.placement.collisionRectangle != null) {
			CWidget.tempRect.set(self.placement.collisionRectangle);
		} else {
			CWidget.tempRect.set(self.getX(), self.getY(), 0, 0);
		}
		final float halfSize = reach + 64f;
		CWidget.tempRect.x -= halfSize;
		CWidget.tempRect.y -= halfSize;
		CWidget.tempRect.width += halfSize * 2;
		CWidget.tempRect.height += halfSize * 2;
		final boolean holds = holdsPosition(self);
		autoAttackTargetFinderEnum.reset(game, self, disableMove || holds, null, holds);
		autoAttackTargetFinderEnum.reach = reach;
		autoAttackTargetFinderEnum.minRank = minRank;
		autoAttackTargetFinderEnum.retarget = true;
		autoAttackTargetFinderEnum.heroesFirst = heroesOnly;
		game.getWorldCollision().enumUnitsInRectReadOnly(CWidget.tempRect, autoAttackTargetFinderEnum,
				CUnitAggro.passiveOwners(game, game.getPlayer(self.playerIndex)));
		return autoAttackTargetFinderEnum.attackNearest();
	}

	/**
	 * Turns to an enemy of the kinds this unit prefers when one is in acquisition range; false if there is none.
	 */
	static boolean acquirePriorityAttackTarget(final CUnit self, final CSimulation game, final boolean disableMove) {
		if ((self.priorityAttackTargets == null) || self.getCurrentAttacks().isEmpty()) {
			return false;
		}
		if (self.placement.collisionRectangle != null) {
			CWidget.tempRect.set(self.placement.collisionRectangle);
		} else {
			CWidget.tempRect.set(self.getX(), self.getY(), 0, 0);
		}
		final float halfSize = self.acquisitionRange;
		CWidget.tempRect.x -= halfSize;
		CWidget.tempRect.y -= halfSize;
		CWidget.tempRect.width += halfSize * 2;
		CWidget.tempRect.height += halfSize * 2;
		final boolean holds = holdsPosition(self);
		game.getWorldCollision().enumUnitsInRectReadOnly(CWidget.tempRect,
				autoAttackTargetFinderEnum.reset(game, self, disableMove || holds, self.priorityAttackTargets, holds)
						.ownRange(true),
				CUnitAggro.passiveOwners(game, game.getPlayer(self.playerIndex)));
		return autoAttackTargetFinderEnum.attackNearest();
	}

	static boolean isPriorityAttackTarget(final CUnit unit, final EnumSet<CTargetType> priorityTargets) {
		return (priorityTargets.contains(CTargetType.AIR) && unit.isUnitType(CUnitTypeJass.FLYING))
				|| (priorityTargets.contains(CTargetType.GROUND) && !unit.isBuilding()
						&& unit.isUnitType(CUnitTypeJass.GROUND))
				|| (priorityTargets.contains(CTargetType.STRUCTURE) && unit.isBuilding());
	}

	/**
	 * A badly wounded unit is not strengthened by an autocast, nor is a dying one marked. Not so for Inner Fire, measured
	 * (1.29): a Knight with 100 life left gets it.
	 */
	private static boolean isTooWeakFor(final CUnit unit, final int orderId) {
		final float share;
		switch (orderId) {
		case OrderIds.bloodlust:
		case OrderIds.frostarmor:
		case OrderIds.frenzy:
			share = 0.3f;
			break;
		case OrderIds.faeriefire:
			share = 0.1f;
			break;
		default:
			return false;
		}
		return unit.getLife() <= (unit.getMaximumLife() * share);
	}

	static final class AutocastTargetFinderEnum implements CUnitEnumFunction {
		final BooleanAbilityTargetCheckReceiver<CWidget> targetCheckReceiver = new BooleanAbilityTargetCheckReceiver<CWidget>();
		CSimulation game;
		CUnit source;
		CAutocastAbility ability;
		AutocastType type;
		int orderId;
		/** The Moon Well and the sappers look in their own way, without the filters of the spells. */
		private boolean unfiltered;
		boolean centerReach;
		private boolean moonWell;
		/** How far the look goes, the caster's own collision size included. */
		float searchRange;
		/** The farthest edge a caster rooted to its place casts to; negative for one that can walk. */
		private float rootedReach;
		private double castReachSquared;
		private boolean castRangeFirst;
		private boolean farthest;
		private boolean lifeShare;
		/** An ability from data that takes the nearest enemy is asked about the friends too. */
		private boolean asksAboutEveryUnit;

		CUnit currentUnitTarget;
		private boolean currentInCastRange;
		private double comparisonValue;

		/** Units other casters of the player are casting the same spell on; listed once, when first asked for. */
		private final Set<CUnit> claimed = Collections.newSetFromMap(new IdentityHashMap<>());
		private boolean claimsListed;

		AutocastTargetFinderEnum reset(final CSimulation game, final CUnit source,
				final CAutocastAbility ability, final boolean disableMove) {
			this.game = game;
			this.source = source;
			this.ability = ability;
			this.type = ability.getAutocastType();
			this.orderId = ability.getBaseOrderId();
			this.farthest = (this.type == AutocastType.FARTHESTVALID)
					|| (this.type == AutocastType.FARTHESTATTACKINGENEMY) || (this.type == AutocastType.FARTHESTINFIGHT);
			this.lifeShare = this.type == AutocastType.LOWESTHP;
			this.castRangeFirst = this.farthest || this.lifeShare;
			this.asksAboutEveryUnit = (this.type == AutocastType.NEARESTENEMY)
					&& (ability instanceof AbilityBuilderAbility);
			this.unfiltered = (this.orderId == OrderIds.recharge) || (ability instanceof CAbilityKaboom);
			final float castRange = castRange(ability);
			final float castReach = castRange + source.getUnitType().getCollisionSize();
			this.castReachSquared = (double) castReach * castReach;
			this.centerReach = disableMove;
			this.moonWell = ability instanceof CAbilityMoonWell;
			this.searchRange = disableMove ? HOLD_AUTOCAST_RANGE
					: this.moonWell ? MOON_WELL_SEARCH_RANGE : autocastRange(game, source);
			this.rootedReach = (!this.unfiltered && source.isMovementDisabled()) ? castRange : -1;

			this.currentUnitTarget = null;
			this.currentInCastRange = false;
			this.comparisonValue = Double.NaN;
			this.claimsListed = false;
			return this;
		}

		private static float autocastRange(final CSimulation game, final CUnit source) {
			final CUnitType type = source.getUnitType();
			final float range = type.getDefaultAcquisitionRange();
			return (game.isNeutralAggressive(source.getPlayerIndex()) ? Math.max(range, HOSTILE_AUTOCAST_RANGE) : range)
					+ type.getCollisionSize();
		}

		private static float castRange(final CAutocastAbility ability) {
			if (ability instanceof AbilityBuilderAbility) {
				return ((AbilityBuilderAbility) ability).getCastRange();
			}
			if (ability instanceof CAbilitySpellBase) {
				return ((CAbilitySpellBase) ability).getCastRange();
			}
			if (ability instanceof AbstractCAbilityRepair) {
				return ((AbstractCAbilityRepair) ability).getCastRange();
			}
			return 0;
		}

		/** The target the look found; the caster itself is tried last, when nothing else was. */
		CUnit finish() {
			if ((this.currentUnitTarget == null) && this.castRangeFirst) {
				consider(this.source);
			}
			this.claimed.clear();
			return this.currentUnitTarget;
		}

		@Override
		public boolean call(final CUnit unit) {
			if ((unit != this.source) || !this.castRangeFirst) {
				consider(unit);
			}
			return false;
		}

		private void consider(final CUnit unit) {
			// Which units match is cheap to tell and leaves the fewest of them.
			if (!this.asksAboutEveryUnit && !matchesType(unit)) {
				return;
			}
			if (!unit.isAutoTargetable() || unit.isHidden() || !isInSearchRange(unit)) {
				return;
			}
			if (this.asksAboutEveryUnit && (!isTargetable(unit) || !matchesType(unit))) {
				return;
			}
			final boolean inCastRange = !this.castRangeFirst || (this.source
					.distanceSquaredNoCollision(unit.getX(), unit.getY()) <= this.castReachSquared);
			final double value;
			if (this.type == AutocastType.HIGESTHP) {
				value = -(unit.getLife() / unit.getMaximumLife());
			}
			else if (this.lifeShare && inCastRange) {
				value = unit.getLife() / unit.getMaximumLife();
			}
			else {
				final double distance = this.source.distance(unit);
				value = (this.farthest && inCastRange) ? -distance : distance;
			}
			// The ability's own check is the costly part, so only a unit better than the best so far gets it.
			if (isBetter(unit, inCastRange, value) && (this.unfiltered || passesFilters(unit))
					&& (this.asksAboutEveryUnit || isTargetable(unit))) {
				this.currentUnitTarget = unit;
				this.currentInCastRange = inCastRange;
				this.comparisonValue = value;
			}
		}

		private boolean isInSearchRange(final CUnit unit) {
			return isNearEnough(unit) && ((this.rootedReach < 0) || this.source.canReach(unit, this.rootedReach));
		}

		private boolean isNearEnough(final CUnit unit) {
			if (this.moonWell && !this.centerReach) {
				return this.source.canReach(unit, this.searchRange);
			}
			final double distanceSquared = this.source.distanceSquaredNoCollision(unit.getX(), unit.getY());
			if (this.centerReach) {
				return distanceSquared < (this.searchRange * this.searchRange);
			}
			final double reach = this.searchRange + unit.getUnitType().getCollisionSize();
			return distanceSquared <= (reach * reach);
		}

		private boolean isBetter(final CUnit unit, final boolean inCastRange, final double value) {
			if (this.currentUnitTarget == null) {
				return true;
			}
			if (inCastRange != this.currentInCastRange) {
				return inCastRange;
			}
			return (value < this.comparisonValue)
					|| ((value == this.comparisonValue) && takenFirstOnTie(unit, this.currentUnitTarget));
		}

		private boolean isTargetable(final CUnit unit) {
			this.targetCheckReceiver.reset();
			this.ability.checkCanAutoTarget(this.game, this.source, this.source.playerIndex, this.orderId, unit,
					this.targetCheckReceiver);
			return this.targetCheckReceiver.isTargetable();
		}

		private boolean matchesType(final CUnit unit) {
			switch (this.type) {
			case ATTACKINGALLY: {
				final CRangedBehavior attack = isCastOnWalkingAttacker(unit) ? attackOrWalkToIt(unit) : attackOf(unit);
				return (attack != null) && isPassive(attackedUnit(attack));
			}
			case ATTACKINGENEMY: {
				final CRangedBehavior attack = attackOf(unit);
				return (attack != null) && !isPassive(attackedUnit(attack));
			}
			// Measured (1.29): a paused unit that is attacked keeps its answer to it but is no fighter for these two.
			case FARTHESTATTACKINGENEMY: {
				final CRangedBehavior attack = unit.isPaused() ? null : attackOf(unit);
				return (attack != null) && !isPassive(attackedUnit(attack));
			}
			case FARTHESTINFIGHT: {
				final CRangedBehavior attack = unit.isPaused() ? null : attackOf(unit);
				return (attack != null) && attack.isWithinRange(this.game);
			}
			case ATTACKTARGETING:
				return isAttackable(unit);
			case BEINGATTACKED:
				return (unit.aggro.lastAttackHitTick != 0)
						&& ((this.game.getGameTurnTick() - unit.aggro.lastAttackHitTick) <= HIT_LOOK_TICKS);
			case LOWESTHP:
				return unit.getLife() < unit.getMaximumLife();
			case NEARESTENEMY:
				return !isPassive(unit);
			case HIGESTHP:
			case FARTHESTVALID:
			case NEARESTVALID:
				return true;
			default:
				return false;
			}
		}

		private boolean isPassive(final CUnit unit) {
			return this.game.getPlayer(this.source.getPlayerIndex()).hasAlliance(unit.getPlayerIndex(),
					CAllianceType.PASSIVE);
		}

		/** What the unit does when it is attacking a unit, or null. */
		private static CRangedBehavior attackOf(final CUnit unit) {
			final CBehavior behavior = unit.getCurrentBehavior();
			if (!(behavior instanceof CRangedBehavior) || ((behavior.getHighlightOrderId() != OrderIds.attack)
							&& (behavior.getHighlightOrderId() != OrderIds.attackonce))
					|| (attackedUnit((CRangedBehavior) behavior) == null)) {
				return null;
			}
			return (CRangedBehavior) behavior;
		}

		/** Measured: Slow and Faerie Fire take an enemy in cast range that still walks to the unit it attacks. */
		private boolean isCastOnWalkingAttacker(final CUnit unit) {
			return ((this.orderId == OrderIds.slow) || (this.orderId == OrderIds.faeriefire))
					&& (this.source.distanceSquaredNoCollision(unit.getX(), unit.getY()) <= this.castReachSquared);
		}

		private static CRangedBehavior attackOrWalkToIt(final CUnit unit) {
			final CBehavior behavior = unit.getCurrentBehavior();
			if (behavior instanceof CBehaviorMove) {
				final CRangedBehavior walkingFor = ((CBehaviorMove) behavior).getRangedBehavior();
				return (walkingFor instanceof CBehaviorAttack) && (attackedUnit(walkingFor) != null) ? walkingFor : null;
			}
			return attackOf(unit);
		}

		private static CUnit attackedUnit(final CRangedBehavior attack) {
			return attack.getTarget().visit(AbilityTargetVisitor.UNIT);
		}

		private boolean isAttackable(final CUnit unit) {
			if (!isPassive(unit) && !unit.isDead() && !unit.isInvulnerable()
					&& !unit.isUnitType(CUnitTypeJass.SLEEPING)
					// one that holds its position still minds the range a script set
					&& (!this.centerReach || this.source.canReach(unit, this.source.acquisitionRange))
					&& (this.source.distance(unit) >= this.source.getMinimumAttackRange())) {
				for (final CUnitAttack attack : this.source.getCurrentAttacks()) {
					if (unit.canBeTargetedBy(this.game, this.source, attack.getTargetsAllowed())) {
						return true;
					}
				}
			}
			return false;
		}

		private boolean passesFilters(final CUnit unit) {
			final CPlayer player = this.game.getPlayer(this.source.getPlayerIndex());
			switch (this.orderId) {
			// Measured on 1.29: Slow and Faerie Fire go by themselves only on an enemy that is attacking or on its way to
			// attack, never on one that stands, walks past or is paused.
			case OrderIds.slow:
				if (unit.isPaused() || unit.isMovementDisabled() || unit.isUnitType(CUnitTypeJass.SLEEPING)
						|| (this.game.isNeutralPlayer(unit.getPlayerIndex())
								&& (player.getController() == CMapControl.COMPUTER))) {
					return false;
				}
				break;
			case OrderIds.web:
				if (unit.isUnitType(CUnitTypeJass.SNARED) || unit.isUnitType(CUnitTypeJass.SLEEPING)) {
					return false;
				}
				break;
			case OrderIds.faeriefire:
				if (unit.isPaused() || unit.isUnitType(CUnitTypeJass.SLEEPING)) {
					return false;
				}
				break;
			case OrderIds.curse:
			case OrderIds.parasite:
				if (unit.isUnitType(CUnitTypeJass.SLEEPING)) {
					return false;
				}
				break;
			case OrderIds.innerfire:
			case OrderIds.bloodlust:
			case OrderIds.frostarmor:
				if (unit.isIllusion() && !this.game.getGameplayConstants().isIllusionsGetAutocast()) {
					return false;
				}
				break;
			default:
				break;
			}
			if (((unit != this.source) || (this.orderId != OrderIds.frostarmor)) && isTooWeakFor(unit, this.orderId)) {
				return false;
			}
			return (this.ability instanceof AbstractCAbilityRepair) || !isClaimed(unit);
		}

		/**
		 * Measured (1.29): two casters of one player do not cast the same spell on one unit; from the moment one sets
		 * out for it until its cast ends and its missile lands, the others look elsewhere.
		 */
		private boolean isClaimed(final CUnit unit) {
			if (!this.claimsListed) {
				this.claimsListed = true;
				final int player = this.source.getPlayerIndex();
				for (final CUnit other : this.game.getAutocasters()) {
					if ((other.getPlayerIndex() == player) && (other != this.source)) {
						claimTargetOf(other);
					}
				}
				claimTargetsOfMissiles(this.game.getProjectiles());
				claimTargetsOfMissiles(this.game.getPendingProjectiles());
			}
			return this.claimed.contains(unit);
		}

		private void claimTargetOf(final CUnit caster) {
			CBehavior behavior = caster.getCurrentBehavior();
			if (behavior instanceof CBehaviorMove) {
				behavior = ((CBehaviorMove) behavior).getRangedBehavior();
			}
			if ((behavior != null) && (behavior.getHighlightOrderId() == this.orderId) && hasSameSpell(caster)) {
				final CUnit target = behavior.visit(BehaviorTargetUnitVisitor.INSTANCE);
				if (target != null) {
					this.claimed.add(target);
				}
			}
		}

		private void claimTargetsOfMissiles(final List<CEffect> effects) {
			for (int i = 0, n = effects.size(); i < n; i++) {
				if (effects.get(i) instanceof CAbilityProjectile) {
					final CAbilityProjectile missile = (CAbilityProjectile) effects.get(i);
					final CUnit caster = missile.getSource();
					if ((caster != null) && (caster.getPlayerIndex() == this.source.getPlayerIndex())
							&& isSameSpell(caster, missile.getSpellAlias())) {
						final CUnit target = missile.getTarget().visit(AbilityTargetVisitor.UNIT);
						if (target != null) {
							this.claimed.add(target);
						}
					}
				}
			}
		}

		/** Whether the caster's ability of that rawcode is the spell the source casts. */
		private boolean isSameSpell(final CUnit caster, final War3ID alias) {
			final List<CAbility> abilities = caster.getAbilities();
			for (int i = 0, n = abilities.size(); i < n; i++) {
				final CAbility other = abilities.get(i);
				if ((other instanceof CAutocastAbility)
						&& (((CAutocastAbility) other).getBaseOrderId() == this.orderId)
						&& Objects.equals(other.getAlias(), alias)) {
					return true;
				}
			}
			return false;
		}

		private boolean hasSameSpell(final CUnit caster) {
			final List<CAbility> abilities = caster.getAbilities();
			for (int i = 0, n = abilities.size(); i < n; i++) {
				final CAbility other = abilities.get(i);
				if ((other instanceof CAutocastAbility)
						&& (((CAutocastAbility) other).getBaseOrderId() == this.orderId)) {
					return true;
				}
			}
			return false;
		}
	}

	static final class AutoAttackTargetFinderEnum implements CUnitEnumFunction {
		CSimulation game;
		CUnit source;
		CPlayer sourceOwner;
		boolean disableMove;
		EnumSet<CTargetType> priorityTargets;
		boolean attackRangeOnly;
		boolean ownRangeOnly;
		boolean foundAnyTarget;
		CUnit nearestTarget;
		CUnitAttack nearestTargetAttack;
		double nearestTargetDistance;
		int nearestTargetRank;
		float reach;
		int minRank;
		boolean centerReach;
		/** The source already holds a target it took itself and only changes it for a better one. */
		boolean retarget;
		private boolean heroesFirst;

		/** A creep or a computer player's unit, which of equal enemies takes one not yet held fast. */
		private boolean picky;
		/** A picky unit whose own attack poisons, which of equal enemies takes one not yet poisoned. */
		private boolean poisoner;

		/** The unit walks back from a target it lost; it does not turn round again for one it just found no way to. */
		private boolean wayBack;

		/** The source cannot walk, so what its weapons do not reach from its place is no target. */
		private boolean fixed;

		AutoAttackTargetFinderEnum reset(final CSimulation game, final CUnit source,
				final boolean disableMove, final EnumSet<CTargetType> priorityTargets, final boolean attackRangeOnly) {
			this.game = game;
			this.source = source;
			this.disableMove = disableMove;
			this.sourceOwner = game.getPlayer(source.getPlayerIndex());
			this.retarget = false;
			this.priorityTargets = priorityTargets;
			this.attackRangeOnly = attackRangeOnly;
			this.ownRangeOnly = false;
			this.foundAnyTarget = false;
			this.nearestTarget = null;
			this.nearestTargetAttack = null;
			this.nearestTargetDistance = Double.MAX_VALUE;
			this.nearestTargetRank = Integer.MIN_VALUE;
			this.reach = 0;
			this.minRank = Integer.MIN_VALUE;
			this.wayBack = CUnitAggro.isReturningFromLostTarget(source);
			this.fixed = !attackRangeOnly && (disableMove || (source.getMoveBehavior() == null));
			this.heroesFirst = isSentAtHeroes(game, source);
			this.picky = game.isNeutralAggressive(source.getPlayerIndex())
					|| CUnitFlight.isComputerControlled(game, source);
			this.poisoner = this.picky && CUnitTypes.hasPoisonAttack(source);
			return this;
		}

		AutoAttackTargetFinderEnum ownRange(final boolean ownRangeOnly) {
			this.ownRangeOnly = ownRangeOnly;
			return this;
		}

		/**
		 * Attacks the target the enumeration found, as the original game picks it: the best ranked, then the
		 * nearest.
		 */
		boolean attackNearest() {
			if (this.nearestTarget != null) {
				// The events below run triggers that may look for targets with this same finder.
				final CSimulation game = this.game;
				final CUnit source = this.source;
				final CUnit target = this.nearestTarget;
				final CBehaviorAttack attackBehavior = source.getAttackBehavior();
				// read before the reset, which takes the walk back for the walk to the target
				final boolean fromIdle = CUnitAggro.fightsFromItsPost(source);
				final CBehavior reset = attackBehavior.reset(game, OrderIds.attack, this.nearestTargetAttack, target,
						this.disableMove, CBehaviorAttackListener.DO_NOTHING);
				// A unit that swaps the target it holds for a better one goes on without the reaction wait of a new
				// fight: the switch follows the look by the same time whatever the look's phase.
				final CBehavior attack = this.retarget ? reset : attackBehavior.delayFirstSwing(game, reset);
				attackBehavior.markAutoAcquired();
				source.beginBehavior(game, attack, true);
				CUnitAggro.beginPostFight(source, fromIdle);
				this.foundAnyTarget = true;
				source.fireAcquiredTargetEvents(game, target);
				source.alertCreeps(game, target);
				return true;
			}
			return this.foundAnyTarget;
		}

		private float acquisitionRangeFor(final CUnit target) {
			// The wide look is only given a target already found near enough.
			return this.ownRangeOnly ? this.source.acquisitionRange : (CCreepStructures.RANGE * 2);
		}

		@Override
		public boolean call(final CUnit unit) {
			// Friends stand in most of the leaves that hold an enemy, and this is the cheapest thing to know of a unit.
			if (this.sourceOwner.hasAlliance(unit.getPlayerIndex(), CAllianceType.PASSIVE)) {
				return false;
			}
			if ((this.priorityTargets != null) && !isPriorityAttackTarget(unit, this.priorityTargets)) {
				return false;
			}
			// Taking a target it has no way to again at once would only be another search.
			if ((this.wayBack || this.source.aggro.guarding) && isKnownUnreachable(this.source, this.game, unit)) {
				return false;
			}
			if (hasGivenUp(this.source, unit)) {
				return false;
			}
			if (unit.isAutoTargetable() && !unit.isHidden() && !this.source.isHidden()
					&& (this.source.getAttackBehavior() != null)
					&& !this.source.getFirstAbilityOfType(CAbilityAttack.class).isDisabled()) {
				// TODO this "attack behavior null" check was added for some weird Root edge
				// case with NE, maybe
				// refactor it later
				if (!unit.isDead() && !unit.isInvulnerable() && !unit.isUnitType(CUnitTypeJass.SLEEPING)) {
					final int rank = ((this.heroesFirst && isRealHero(unit) ? HERO_RANK
							: acquireRank(this.game, this.source, unit)) << PREFERENCE_BITS)
							| (this.picky ? preferences(unit, this.poisoner) : 0);
					if ((rank <= this.minRank) || (rank < this.nearestTargetRank)) {
						return false;
					}
					final double distance = StrictMath
							.sqrt(this.source.distanceSquaredNoCollision(unit.getX(), unit.getY()));
					if ((rank == this.nearestTargetRank) && (distance > this.nearestTargetDistance)) {
						return false;
					}
					final List<CUnitAttack> attacks = this.source.getCurrentAttacks();
					for (int i = 0; i < attacks.size(); i++) {
						final CUnitAttack attack = attacks.get(i);
						final float range = this.attackRangeOnly ? attack.getRange()
								: ((this.reach > 0) ? this.reach : acquisitionRangeFor(unit));
						if ((this.centerReach ? (this.source.distanceSquaredNoCollision(unit.getX(), unit.getY()) <= (range * range))
										: this.source.canReach(unit, range))
								&& (!this.fixed || this.source.canReach(unit, attack.getRange()))
								&& (this.attackRangeOnly || !isTooFarForCreep(this.game, this.source, unit))
								&& unit.canBeTargetedBy(this.game, this.source, attack.getTargetsAllowed())
								&& (this.source.distance(unit) >= this.source.getMinimumAttackRange())) {
							if (!(unit.isUnitType(CUnitTypeJass.ETHEREAL)
									&& (attack.getAttackType() != CAttackType.MAGIC)
									&& (attack.getAttackType() != CAttackType.SPELLS))
									&& !(this.game.getGameplayConstants().isMagicImmuneResistsDamage()
											&& unit.isUnitType(CUnitTypeJass.MAGIC_IMMUNE)
											&& (attack.getAttackType() == CAttackType.MAGIC))) {
								if ((rank > this.nearestTargetRank) || (distance < this.nearestTargetDistance)
										|| takenFirstOnTie(unit, this.nearestTarget)) {
									this.nearestTarget = unit;
									this.nearestTargetAttack = attack;
									this.nearestTargetDistance = distance;
									this.nearestTargetRank = rank;
								}
								return false;
							}
						}
					}
				}
			}
			return false;
		}
	}

	// Measured: of enemies at exactly the same distance between centers, the one whose cell of a square grid comes first
	// is taken: cells of 256, grid lines 32 inside the world coordinates, walked row by row from the lowest y and the
	// lowest x. Inside one cell the unit made last is taken.
	static final float TIE_CELL_OFFSET = 32f;
	static final float TIE_CELL_SIZE = 256f;

	static boolean takenFirstOnTie(final CUnit candidate, final CUnit current) {
		int order = cellOrder(candidate.getY(), current.getY());
		if (order == 0) {
			order = cellOrder(candidate.getX(), current.getX());
		}
		if (order == 0) {
			return candidate.getCreationOrder() > current.getCreationOrder();
		}
		return order < 0;
	}

	private static int cellOrder(final float a, final float b) {
		return Double.compare(StrictMath.floor((a - TIE_CELL_OFFSET) / TIE_CELL_SIZE),
				StrictMath.floor((b - TIE_CELL_OFFSET) / TIE_CELL_SIZE));
	}

	// Measured (1.29): an idle unit takes a Neutral Hostile unit that is not paused (a creep, at its camp or alone) only
	// within the creep's own acquisition range, counted between the edges of the two units as the creep counts it for
	// its own targets, whatever the acquisition range of the unit (an Archer 300 away from a creep with 200 is left alone);
	// any other enemy, and a paused creep, within the whole range.
	static boolean isTooFarForCreep(final CSimulation game, final CUnit source, final CUnit target) {
		return game.isNeutralAggressive(target.getPlayerIndex()) && !target.isPaused()
				&& (source.distance(target) > target.acquisitionRange);
	}

	// The ranks of a target, compared as one number; of equal ranks the nearer target is taken. The two lowest bits
	// order targets of the same rank; they never take the unit from a target it holds.
	private static final int ATTACKS_MY_SIDE = 1;
	private static final int ATTACKS_ME = 1 << 1;
	/** A fighter whose target is another enemy of the unit: after everything else, buildings included. */
	private static final int RANK_BUSY = 0;
	private static final int RANK_BUILDING = 1 << 2;
	/** Unarmed or paused. */
	private static final int RANK_HARMLESS = 2 << 2;
	private static final int RANK_TOWER = 3 << 2;
	private static final int RANK_WORKER = 4 << 2;
	private static final int RANK_FIGHTER = 5 << 2;
	private static final int RANK_ATTACKER = 6 << 2;
	// Below the ranks: what only a creep or a computer player's unit minds.
	private static final int NOT_POISONED = 1 << 1;
	private static final int NOT_HELD_FAST = 1;
	private static final int PREFERENCE_BITS = 2;
	private static final int ALL_PREFERENCES = (1 << PREFERENCE_BITS) - 1;
	/** That of a hero for the units a computer player sends at heroes. */
	private static final int HERO_RANK = 7 << 2;

	/**
	 * Measured on 1.29 (enemies that stand still until the unit looks): an idle unit picking a target in its
	 * acquisition range takes, before any nearer one, a unit that is attacking it or one of its allies (a Neutral
	 * Hostile creep does not) while the one it attacks can be reached within the unit's acquisition range, then the
	 * nearest other unit that can fight; a hero, a unit it could hit from where it stands or one that could hit it has no lead. After these come workers,
	 * then a tower that can hit it, then units that cannot fight (unarmed, paused), then other buildings, and last a
	 * unit busy attacking another of its enemies.
	 */
	private static boolean isSentAtHeroes(final CSimulation game, final CUnit unit) {
		final JassAIEnvironment ai = game.getPlayer(unit.getPlayerIndex()).getAiScript();
		return (ai != null) && ai.getController().isSentAtHeroes(unit);
	}

	private static final War3ID ROOTS = War3ID.fromString("BEer");
	private static final War3ID CREEP_ROOTS = War3ID.fromString("Benr");
	private static final War3ID SEAWEED_ROOTS = War3ID.fromString("Benw");

	private static int preferences(final CUnit target, final boolean poisoner) {
		int preferences = poisoner && !CUnitTypes.isPoisoned(target) ? NOT_POISONED : 0;
		final List<CAbility> abilities = target.getAbilities();
		for (int i = 0, n = abilities.size(); i < n; i++) {
			final CAbility ability = abilities.get(i);
			if ((ability instanceof CBuffEnsnare) || ((ability instanceof CBuff) && isRootsBuff(ability.getAlias()))) {
				return preferences;
			}
		}
		return preferences | NOT_HELD_FAST;
	}

	/** Entangling Roots, the hero's and the creeps'. */
	private static boolean isRootsBuff(final War3ID buff) {
		return ROOTS.equals(buff) || CREEP_ROOTS.equals(buff) || SEAWEED_ROOTS.equals(buff);
	}

	private static boolean isRealHero(final CUnit unit) {
		return (unit.getHeroData() != null) && !unit.isIllusion();
	}

	static int acquireRank(final CSimulation game, final CUnit source, final CUnit target) {
		if (target.isBuilding()) {
			return !target.isConstructingOrUpgrading() && target.canAttackFromHere(game, source) ? RANK_TOWER
					: RANK_BUILDING;
		}
		if (target.isPaused() || (target.getAttackBehavior() == null) || target.getCurrentAttacks().isEmpty()) {
			return RANK_HARMLESS;
		}
		final boolean worker = target.getClassifications().contains(CUnitClassification.PEON);
		final CUnit attacked = attackedUnit(target);
		if (attacked == null) {
			return worker ? RANK_WORKER : RANK_FIGHTER;
		}
		if ((attacked != source) && !game.getPlayer(source.getPlayerIndex()).hasAlliance(attacked.getPlayerIndex(),
				CAllianceType.PASSIVE)) {
			return worker ? RANK_WORKER : RANK_BUSY;
		}
		if (game.isNeutralAggressive(source.getPlayerIndex()) || !source.canReach(attacked, source.acquisitionRange)) {
			return worker ? RANK_WORKER : RANK_FIGHTER;
		}
		return (worker ? RANK_WORKER : RANK_ATTACKER)
				| ((attacked == source) ? ATTACKS_ME | ATTACKS_MY_SIDE : ATTACKS_MY_SIDE);
	}

	private static CUnit attackedUnit(final CUnit attacker) {
		CBehavior behavior = attacker.getCurrentBehavior();
		if (behavior instanceof CBehaviorMove) {
			behavior = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		return (behavior instanceof CBehaviorAttack) ? behavior.visit(BehaviorTargetUnitVisitor.INSTANCE) : null;
	}

	static boolean canAttackFromHere(final CUnit self, final CSimulation game, final CUnit target) {
		if (self.paused || self.isDisableAttacks() || (self.attackBehavior == null)) {
			return false;
		}
		for (final CUnitAttack attack : self.getCurrentAttacks()) {
			if (self.canReach(target, attack.getRange()) && target.canBeTargetedBy(game, self, attack.getTargetsAllowed())) {
				return true;
			}
		}
		return false;
	}

}
