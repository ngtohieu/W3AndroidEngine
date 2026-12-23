package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.AIUnits.distance;
import static com.etheller.warsmash.parsers.jass.ai.AIUnits.isIdle;
import static com.etheller.warsmash.parsers.jass.ai.AIZeppelins.isAboard;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CGroupMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * The attack captain: who it takes, where it gathers, how it is driven to its target through the stage point, when
 * it gives up and retreats.
 */
final class AIAttack {
	private static final float HOME_RADIUS = 900f;
	private static final float ATTACK_HOME_MINE_DISTANCE = 1075f;
	/** How near its middle is to its home or its goal when a group counts as there: twice 500 squared and 5000. */
	private static final float ARRIVED_RADIUS = 710.6f;
	private static final float GATHERED_RADIUS = 1200f;
	private static final float STAGE_REACHED_RADIUS = 250f;
	private static final int STAGE_WAIT_TICKS = 70;
	private static final float GATHER_RADIUS = 400f;
	private static final float ENGAGE_RADIUS = 340f;
	private static final float CREEP_ENGAGE_RADIUS = 550f;
	private static final float ATTACKER_RADIUS = 1200f;
	private static final float GOAL_ATTACK_RADIUS = 900f;
	private static final int CAMPAIGN_NEXT_TARGET_READINESS = 50;
	/**
	 * Measured: with SetIgnoreInjured(true) a unit below half its life is left out of the assault group (a member is
	 * taken out of it) and is taken in again at half, with no further margin.
	 */
	private static final float INJURED_LIFE = 0.5f;
	private static final float HERO_FLEE_LIFE = 0.25f;
	private static final int GIVE_UP_TICKS = CTimer.wholeSteps(60);
	private static final int SUICIDE_DEPART_TICKS = CTimer.wholeSteps(7.5f);
	private static final War3ID[] SIEGE_UNITS = { War3ID.fromString("ushd"), War3ID.fromString("umtw"),
			War3ID.fromString("hmtm"), War3ID.fromString("hmtt"), War3ID.fromString("ebal"),
			War3ID.fromString("ocat") };
	private static final int STUCK_LOOK_TICKS = CTimer.wholeSteps(1);
	private static final int STUCK_LOOKS = 3;
	private static final int HOME_WALK_PAUSE_TICKS = CTimer.wholeSteps(5);
	private static final float LOST_MEMBER_POINTS = 400f;
	private static final float OUTMATCHED = 0.6f;
	private static final float OUTMATCHED_HEROES = 1.5f;
	private static final float LOW_HERO_LIFE = 0.4f;
	private static final float LESSER_ENEMY_WEIGHT = 0.9f;
	private static final float FAR_TARGET_DISTANCE = 800f;
	private static final float COMBAT_RADIUS = 500f;
	private static final float RING_LEAVE = 1000f;
	private static final float RING_ENTER = 800f;
	private static final float RING_PER_MEMBER = 25f;

	private AIAttack() {
	}

	static void resetCaptainLocations(final AIController ai) {
		final AITown town = AITowns.getTown(ai, 0);
		final float[] start = ai.player.getStartLocation();
		final CUnit hall = town == null ? null : town.getHall();
		final CUnit mine = town == null ? null : town.getMine();
		final float hallX = hall == null ? start[0] : hall.getX();
		final float hallY = hall == null ? start[1] : hall.getY();
		if (mine == null) {
			ai.attackCaptain.setHome(hallX, hallY);
			ai.defenseCaptain.setHome(hallX, hallY);
			return;
		}
		if (hall == null) {
			ai.attackCaptain.setHome(mine.getX(), mine.getY());
			ai.defenseCaptain.setHome(mine.getX(), mine.getY());
			return;
		}
		// Measured: the defense home halfway to the mine; the attack home on the line from the mine through the
		// town hall, a fixed way from the mine (about 1075 whatever the hall's own distance to it). Reading the rule
		// gives 300 beyond the hall instead, the same place for a mine 775 away only; the measurement is kept.
		final float offsetX = (mine.getX() - hallX) / 2;
		final float offsetY = (mine.getY() - hallY) / 2;
		ai.defenseCaptain.setHome(hallX + offsetX, hallY + offsetY);
		final float mineDistance = distance(hallX, hallY, mine.getX(), mine.getY());
		if ((mineDistance < 1) || (mineDistance > ATTACK_HOME_MINE_DISTANCE)) {
			ai.attackCaptain.setHome(hallX - offsetX, hallY - offsetY);
			return;
		}
		final float scale = ATTACK_HOME_MINE_DISTANCE / mineDistance;
		ai.attackCaptain.setHome(mine.getX() + ((hallX - mine.getX()) * scale),
				mine.getY() + ((hallY - mine.getY()) * scale));
	}

	private static boolean isInjured(final AIController ai, final CUnit unit) {
		return ai.injured.contains(unit) || (unit.getLife() < (unit.getMaxLife() * INJURED_LIFE));
	}

	/**
	 * Measured: AddAssault takes a ghoul that holds a harvest job as well; the job goes with it.
	 */
	private static boolean canJoinAssault(final AIController ai, final CUnit unit) {
		return ai.isGuardCandidate(unit) && !unit.isIllusion() && !ai.isBuildJobWorker(unit)
				&& !ai.ignoredUnits.contains(unit);
	}

	/** The injured are taken last, and with SetIgnoreInjured(true) not at all: they are left to rest and count as there. */
	static boolean addAssault(final AIController ai, final int qty, final int typeIdValue) {
		dropLostMembers(ai);
		final War3ID typeId = new War3ID(typeIdValue);
		int got = 0;
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			if (unit.getTypeId().equals(typeId)) {
				got++;
			}
		}
		got = claimForAssault(ai, qty, typeId, got, false);
		if (!ai.ignoreInjured) {
			got = claimForAssault(ai, qty, typeId, got, true);
			ai.attackCaptain.addRequestResult(got >= qty);
			return got >= qty;
		}
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (unit.getTypeId().equals(typeId) && canJoinAssault(ai, unit) && !ai.attackCaptain.isMember(unit)
					&& isInjured(ai, unit)) {
				ai.injured.add(unit);
			}
		}
		int resting = 0;
		for (final CUnit unit : ai.injured) {
			if (unit.getTypeId().equals(typeId) && !ai.attackCaptain.isMember(unit)) {
				resting++;
			}
		}
		final boolean satisfied = (got + resting) >= qty;
		ai.attackCaptain.addRequestResult(satisfied);
		return satisfied;
	}

	/** @return how many of the type the group has then */
	private static int claimForAssault(final AIController ai, final int qty, final War3ID typeId, final int have,
			final boolean injured) {
		int got = have;
		for (final CUnit unit : ai.attackCaptain.getPreviousMembers()) {
			if (got >= qty) {
				return got;
			}
			if (unit.getTypeId().equals(typeId) && canJoinAssault(ai, unit) && !ai.attackCaptain.isMember(unit)
					&& (isInjured(ai, unit) == injured)) {
				joinAssault(ai, unit);
				got++;
			}
		}
		if (got >= qty) {
			return got;
		}
		for (final CUnit unit : AIUnits.inClaimOrder(ai)) {
			if (got >= qty) {
				break;
			}
			if (unit.getTypeId().equals(typeId) && canJoinAssault(ai, unit) && !unit.isConstructing()
					&& !ai.attackCaptain.isMember(unit) && (isInjured(ai, unit) == injured)) {
				AIDefense.leavePost(ai, unit);
				ai.defenseCaptain.removeMember(unit);
				joinAssault(ai, unit);
				got++;
			}
		}
		return got;
	}

	private static void joinAssault(final AIController ai, final CUnit unit) {
		ai.injured.remove(unit);
		ai.attackCaptain.addMember(unit);
		ai.withoutPlace.add(unit);
	}

	static void removeInjuries(final AIController ai) {
		// Measured: it takes nothing out of the group unless SetIgnoreInjured(true) was called.
		if (!ai.ignoreInjured) {
			return;
		}
		for (final Iterator<CUnit> iterator = ai.attackCaptain.memberIterator(); iterator.hasNext();) {
			final CUnit unit = iterator.next();
			if (unit.getLife() < (unit.getMaxLife() * INJURED_LIFE)) {
				iterator.remove();
				ai.injured.add(unit);
			}
		}
	}

	static void removeSiege(final AIController ai) {
		for (final Iterator<CUnit> iterator = ai.attackCaptain.memberIterator(); iterator.hasNext();) {
			final CUnit unit = iterator.next();
			for (final War3ID siege : SIEGE_UNITS) {
				if (siege.equals(unit.getTypeId())) {
					iterator.remove();
					break;
				}
			}
		}
	}

	private static boolean isGathered(final AIController ai, final CUnit unit) {
		return distance(unit.getX(), unit.getY(), ai.attackCaptain.getHomeX(),
				ai.attackCaptain.getHomeY()) < GATHERED_RADIUS;
	}

	static boolean isCaptainFull(final AIController ai) {
		if (!ai.attackCaptain.isRequestsFull()) {
			return false;
		}
		if (!ai.attackCaptain.hasGoal() && !(ai.isCampaign() && isInCombat(ai))) {
			for (final CUnit unit : ai.attackCaptain.getMembers()) {
				if (!isGathered(ai, unit)) {
					return false;
				}
			}
		}
		return true;
	}

	/** Heroes do not count; each unit lost since the group was at its largest does, as one of this much missing. */
	static int getCaptainReadinessHP(final AIController ai) {
		pruneMembers(ai);
		float present = 1;
		float full = 1 + (LOST_MEMBER_POINTS * ai.attackCaptain.getUnitsLost());
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			if (unit.getHeroData() == null) {
				present += unit.getLife();
				full += unit.getMaxLife();
			}
		}
		return (int) ((present * 100) / full);
	}

	static int getCaptainReadinessMa(final AIController ai) {
		pruneMembers(ai);
		float present = 1;
		float full = 1 + (LOST_MEMBER_POINTS * ai.attackCaptain.getUnitsLost());
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			if (unit.getHeroData() == null) {
				present += unit.getMana();
				full += unit.getMaximumMana();
			}
		}
		return (int) ((present * 100) / full);
	}

	private static int meanLife(final AIController ai) {
		final List<CUnit> members = ai.attackCaptain.getMembers();
		if (members.isEmpty()) {
			return 0;
		}
		float sum = 0;
		for (final CUnit unit : members) {
			sum += unit.getLife() / unit.getMaxLife();
		}
		return (int) ((sum * 100) / members.size());
	}

	/**
	 * Whether the enemies seen around the group are too strong for it: levels weighed by the life left, creeps and
	 * structures a little less, sleeping creeps not at all. Heroes are weighed apart; weaker ones than the enemy's, all
	 * badly hurt, make the group give way sooner. Heroes alone count as fighters among the units, or they would give way
	 * to anything. That a hero then weighs four and half its level, that only a group in a fight looks, and that only
	 * enemies seen and awake count is our own choice, not measured.
	 */
	private static boolean isOutmatched(final AIController ai) {
		final float[] strength = new float[2];
		final float[] heroes = new float[2];
		final float[] heroFighters = new float[2];
		final boolean[] fitHero = new boolean[1];
		final float x = ai.attackCaptain.getCenterX();
		final float y = ai.attackCaptain.getCenterY();
		ai.simulation.getWorldCollision().enumUnitsInRange(x, y, ATTACKER_RADIUS, (unit) -> {
			final boolean enemy = ai.isEnemy(unit);
			final boolean ours = unit.getPlayerIndex() == ai.playerIndex;
			if (unit.isDead() || unit.isHidden() || !(enemy || ours || (!ai.simulation.isNeutralPlayer(unit.getPlayerIndex())
					&& ai.player.hasAlliance(unit.getPlayerIndex(), CAllianceType.PASSIVE)))) {
				return false;
			}
			if (enemy && (unit.isNaturallyAsleep() || !unit.isVisible(ai.simulation, ai.playerIndex))) {
				return false;
			}
			final int side = enemy ? 1 : 0;
			final float life = unit.getLife() / unit.getMaxLife();
			if (unit.getHeroData() != null) {
				final int level = unit.getHeroData().getHeroLevel();
				heroes[side] += level * life;
				heroFighters[side] += (4 + (level / 2)) * life;
				fitHero[0] |= ours && (life > LOW_HERO_LIFE);
				return false;
			}
			float weight = unit.getUnitType().getLevel() * life;
			if (enemy && (unit.isBuilding() || ai.simulation.isNeutralAggressive(unit.getPlayerIndex()))) {
				weight *= LESSER_ENEMY_WEIGHT;
			}
			strength[side] += weight;
			return false;
		});
		if ((strength[0] == 0) && (heroFighters[0] > 0)) {
			strength[0] = heroFighters[0];
			strength[1] += heroFighters[1];
		}
		return (strength[1] > 0) && ((strength[0] <= (OUTMATCHED * strength[1]))
				|| ((heroes[0] < heroes[1]) && !fitHero[0] && (strength[0] <= (OUTMATCHED_HEROES * strength[1]))));
	}

	static boolean isCaptainAtGoal(final AIController ai) {
		pruneMembers(ai);
		// Measured: a captain whose group has been wiped out reports itself at its goal.
		if (ai.attackCaptain.getMembers().isEmpty()) {
			return true;
		}
		if (!ai.attackCaptain.hasGoal()) {
			return isCaptainHome(ai);
		}
		return distance(ai.attackCaptain.getCenterX(), ai.attackCaptain.getCenterY(), ai.attackCaptain.getGoalX(),
				ai.attackCaptain.getGoalY()) <= ARRIVED_RADIUS;
	}

	static boolean isCaptainHome(final AIController ai) {
		pruneMembers(ai);
		return distance(ai.attackCaptain.getCenterX(), ai.attackCaptain.getCenterY(), ai.attackCaptain.getHomeX(),
				ai.attackCaptain.getHomeY()) <= ARRIVED_RADIUS;
	}

	/** A worker chopping a tree strikes it with the attack behavior, but that is no fight. */
	private static boolean isFighting(final CUnit unit) {
		final CBehavior behavior = unit.getCurrentBehavior();
		return (behavior instanceof CBehaviorAttack)
				&& (((CBehaviorAttack) behavior).getTarget().visit(AbilityTargetVisitor.UNIT) != null);
	}

	/**
	 * What the scripts ask: whether the captain remembers an enemy to fight, blows or not. Enemies are noticed once a
	 * look, but one that is gone is no fight from that moment. What the group itself does goes by {@link #isInCombat}.
	 */
	static boolean isCaptainInCombat(final AIController ai, final boolean attackCaptain) {
		pruneMembers(ai);
		final AICaptain captain = attackCaptain ? ai.attackCaptain : ai.defenseCaptain;
		captain.forgetFightTargetsIf((enemy) -> !canBeFought(ai, enemy));
		return !captain.getMembers().isEmpty() && (captain.getFightTarget() != null);
	}

	private static boolean canBeFought(final AIController ai, final CUnit enemy) {
		return ai.isEnemy(enemy) && !enemy.isRemovedFromGame() && !enemy.isInvulnerable();
	}

	private static void updateFight(final AIController ai, final AICaptain captain) {
		final boolean attack = captain == ai.attackCaptain;
		if (attack && captain.isGoingHome() && isCaptainHome(ai)) {
			captain.setGoingHome(false);
		}
		if (captain.getMembers().isEmpty() || captain.isGoingHome()) {
			captain.clearFight();
			return;
		}
		captain.forgetFightTargetsIf((enemy) -> !canBeFought(ai, enemy));
		final boolean look = (ai.ticks % STUCK_LOOK_TICKS) == 0;
		final CUnit present = captain.getFightTarget();
		if (look && (present != null) && (!captain.hasGoal()
				|| (distance(present.getX(), present.getY(), captain.getCenterX(), captain.getCenterY()) > FAR_TARGET_DISTANCE))) {
			captain.lookAtFarTarget(() -> canAnyStrike(captain, ai, present));
		}
		for (final CUnit unit : captain.getMembers()) {
			if (!captain.takesReports() && (unit.getHeroData() == null)) {
				continue;
			}
			final CUnit enemy = targetOf(unit);
			if ((enemy != null) && (enemy != captain.getFightTarget()) && canBeFought(ai, enemy)) {
				captain.reportEnemy(enemy, unit);
			}
		}
		final CUnit seen = !attack ? ai.threat : captain.takesReports() ? nearestEnemyToFight(ai) : null;
		if ((seen != null) && canBeFought(ai, seen) && (attack || (captain.getFightTarget() == null))) {
			captain.reportEnemy(seen, null);
		}
		if (look && attack && (captain.getFightTarget() == null) && (captain.getGoalUnit() != null)
				&& canBeFought(ai, captain.getGoalUnit()) && isCaptainAtGoal(ai)) {
			captain.reportEnemy(captain.getGoalUnit(), null);
		}
	}

	/** The nearest enemy the attack group takes on by its own look besides the one it fights; others count once a member goes for them. */
	private static CUnit nearestEnemyToFight(final AIController ai) {
		final CUnit present = ai.attackCaptain.getFightTarget();
		final CUnit[] nearest = new CUnit[1];
		final float[] best = { Float.MAX_VALUE };
		final float x = ai.attackCaptain.getCenterX();
		final float y = ai.attackCaptain.getCenterY();
		ai.simulation.getWorldCollision().enumUnitsInRange(x, y, CREEP_ENGAGE_RADIUS, (unit) -> {
			if ((unit.getPlayerIndex() == ai.playerIndex) || (unit == present)) {
				return false;
			}
			final float away = distance(x, y, unit.getX(), unit.getY());
			if ((away < best[0])
					&& ((away <= ENGAGE_RADIUS) || ai.simulation.isNeutralAggressive(unit.getPlayerIndex()))
					&& canBeFought(ai, unit) && !unit.isNaturallyAsleep() && unit.isVisible(ai.simulation, ai.playerIndex)
					&& canAnyAttack(ai, unit)) {
				best[0] = away;
				nearest[0] = unit;
			}
			return false;
		});
		return nearest[0];
	}

	private static boolean canAnyStrike(final AICaptain captain, final AIController ai, final CUnit enemy) {
		for (final CUnit unit : captain.getMembers()) {
			for (final CUnitAttack attack : unit.getCurrentAttacks()) {
				if (unit.canReach(enemy, attack.getRange())
						&& enemy.canBeTargetedBy(ai.simulation, unit, attack.getTargetsAllowed())) {
					return true;
				}
			}
		}
		return false;
	}

	static boolean isInCombat(final AIController ai) {
		pruneMembers(ai);
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			if (isFighting(unit)) {
				return true;
			}
		}
		final List<CUnit> members = ai.attackCaptain.getMembers();
		final int checks = Math.min(members.size(), 8);
		for (int i = 0; i < checks; i++) {
			final CUnit member = members.get((i * members.size()) / checks);
			if (enemyNear(ai, member.getX(), member.getY(), COMBAT_RADIUS) != null) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Measured: the group marches with the AI move, which walks past enemies. Enemy units beside the way are left
	 * alone (one 230 from the group's centre was taken on, ones 365 and 640 away were not); a creep camp about 500
	 * from the centre was taken on, but a camp asleep at night is walked past. Once it fights, the members still
	 * marching are switched to attack-move.
	 */
	private static boolean isEngaged(final AIController ai) {
		final AICaptain attack = ai.attackCaptain;
		final List<CUnit> members = attack.getMembers();
		if (members.isEmpty()) {
			return false;
		}
		for (final CUnit unit : members) {
			if (isFighting(unit)) {
				return true;
			}
		}
		final float x = attack.getCenterX();
		final float y = attack.getCenterY();
		if (enemyNear(ai, x, y, ENGAGE_RADIUS) != null) {
			return true;
		}
		final boolean[] creep = new boolean[1];
		ai.simulation.getWorldCollision().enumUnitsInRange(x, y, CREEP_ENGAGE_RADIUS, (unit) -> {
			if (ai.isEnemy(unit) && ai.simulation.isNeutralAggressive(unit.getPlayerIndex())
					&& !unit.isNaturallyAsleep() && unit.isVisible(ai.simulation, ai.playerIndex)) {
				creep[0] = true;
				return true;
			}
			return false;
		});
		if (creep[0]) {
			return true;
		}
		final boolean[] attacked = new boolean[1];
		ai.simulation.getWorldCollision().enumUnitsInRange(x, y, ATTACKER_RADIUS, (unit) -> {
			if (ai.isEnemy(unit) && (unit.getCurrentBehavior() instanceof CBehaviorAttack)
					&& attack.isMember(((CBehaviorAttack) unit.getCurrentBehavior()).getTarget())) {
				attacked[0] = true;
				return true;
			}
			return false;
		});
		return attacked[0];
	}

	/**
	 * Members that have come up to the target they were sent against are striking it, not fighting their way past
	 * enemies. Measured on 1.29: a melee wave sent against a town hall stays until the hall has fallen.
	 */
	private static boolean isAtGoalUnit(final AIController ai) {
		final CUnit goalUnit = ai.attackCaptain.getGoalUnit();
		if (goalUnit == null) {
			return false;
		}
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			if (distance(unit.getX(), unit.getY(), goalUnit.getX(), goalUnit.getY()) < GOAL_ATTACK_RADIUS) {
				return true;
			}
		}
		return false;
	}

	private static boolean regularEnemyNear(final AIController ai, final float x, final float y, final float radius) {
		final boolean[] found = new boolean[1];
		ai.simulation.getWorldCollision().enumUnitsInRange(x, y, radius, (unit) -> {
			if (ai.isEnemy(unit) && !ai.simulation.isNeutralAggressive(unit.getPlayerIndex())
					&& unit.isVisible(ai.simulation, ai.playerIndex)) {
				found[0] = true;
				return true;
			}
			return false;
		});
		return found[0];
	}

	private static CUnit nearestCreepToCentre(final AIController ai) {
		final float x = ai.attackCaptain.getCenterX();
		final float y = ai.attackCaptain.getCenterY();
		final CUnit[] found = new CUnit[1];
		final float[] best = { Float.MAX_VALUE };
		ai.simulation.getWorldCollision().enumUnitsInRange(x, y, CREEP_ENGAGE_RADIUS, (other) -> {
			if (ai.isEnemy(other) && ai.simulation.isNeutralAggressive(other.getPlayerIndex()) && !other.isDead()
					&& !other.isNaturallyAsleep() && other.isVisible(ai.simulation, ai.playerIndex)) {
				final float d = distance(x, y, other.getX(), other.getY());
				if (d < best[0]) {
					best[0] = d;
					found[0] = other;
				}
			}
			return false;
		});
		return found[0];
	}

	/**
	 * A group that has killed the creep it picked does not stand about while the rest of the camp is alive: members
	 * left without an order take on the nearest creep of it, as the group did when it met the camp.
	 */
	private static void finishCamp(final AIController ai) {
		final AICaptain attack = ai.attackCaptain;
		CUnit target = null;
		for (final CUnit unit : attack.getMembers()) {
			if (isAboard(ai, unit) || unit.getUnitType().getAttacks().isEmpty() || !isIdle(unit)) {
				continue;
			}
			if (target == null) {
				target = nearestCreepToCentre(ai);
				if ((target == null) || regularEnemyNear(ai, attack.getCenterX(), attack.getCenterY(), ENGAGE_RADIUS)) {
					return;
				}
			}
			unit.order(ai.simulation, OrderIds.attack, target);
		}
	}

	/** A creep asleep at night is no fight until something wakes it. */
	private static CUnit enemyNear(final AIController ai, final float x, final float y, final float radius) {
		final CUnit[] found = new CUnit[1];
		ai.simulation.getWorldCollision().enumUnitsInRange(x, y, radius, (unit) -> {
			if (ai.isEnemy(unit) && !unit.isNaturallyAsleep() && unit.isVisible(ai.simulation, ai.playerIndex)) {
				found[0] = unit;
				return true;
			}
			return false;
		});
		return found[0];
	}

	static void attackMoveKill(final AIController ai, final CUnit target) {
		if ((target == null) || ai.isGone(target)) {
			return;
		}
		dropLostMembers(ai);
		if (ai.unreachable.contains(target)) {
			retreat(ai);
			return;
		}
		if (isAcrossWater(ai, target.getX(), target.getY())) {
			captainGoHome(ai);
			return;
		}
		ai.attackCaptain.setGoal(target, target.getX(), target.getY());
		ai.attackCaptain.setRetreating(false);
		driveAttackCaptain(ai);
	}

	static void attackMoveXY(final AIController ai, final float x, final float y) {
		dropLostMembers(ai);
		if (isAcrossWater(ai, x, y)) {
			captainGoHome(ai);
			return;
		}
		ai.attackCaptain.setGoal(null, x, y);
		ai.attackCaptain.setRetreating(false);
		driveAttackCaptain(ai);
	}

	/**
	 * The attack group leaves what it is at for an attack on a town, its own or an ally's; with a goal it goes on to that
	 * one afterwards. Two units or less come only from home, and a wave sent to its death does not turn back.
	 */
	static void defendTown(final AIController ai, final CUnit threat, final AbilityPointTarget target) {
		pruneMembers(ai);
		final AICaptain attack = ai.attackCaptain;
		if ((attack.hasGoal() && ((ai.suicideTarget != null)
				|| ((attack.getGoalUnit() != null) && (attack.getGoalUnit() == ai.getMegaTarget())))) || ((attack.size() <= 2) && !isCaptainHome(ai))
				|| !canAnyAttack(ai, threat)) {
			return;
		}
		attack.setRetreating(false);
		attack.setGoingHome(false);
		for (final CUnit unit : attack.getMembers()) {
			if (!isAboard(ai, unit) && !AIDefense.isTeleporting(unit)
					&& !(unit.getCurrentBehavior() instanceof CBehaviorAttack)
					&& !AIUnits.isAttackMovingTo(ai, unit, target) && unit.order(ai.simulation, OrderIds.attack, target)) {
				// Not to be called home on its way; it goes there once it stands idle.
				ai.gatherOrdered.add(unit);
			}
		}
	}

	private static boolean canAnyAttack(final AIController ai, final CUnit threat) {
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			for (final CUnitAttack attack : unit.getCurrentAttacks()) {
				if (threat.canBeTargetedBy(ai.simulation, unit, attack.getTargetsAllowed())) {
					return true;
				}
			}
		}
		return false;
	}

	static void captainGoHome(final AIController ai) {
		goHome(ai, OrderIds.move);
	}

	private static void goHome(final AIController ai, final int orderId) {
		dropLostMembers(ai);
		ai.attackCaptain.clearGoal();
		ai.attackCaptain.setGoingHome(true);
		ai.gatherOrdered.addAll(orderGroup(ai, ai.attackCaptain.getMembers(), orderId, ai.attackCaptain.getHomeX(),
				ai.attackCaptain.getHomeY()));
	}

	/**
	 * Measured: the captain's group takes a gather, retreat or home order together, each unit going for its place in
	 * a formation around the point, as a player's group does. Twelve walk together, in the order of the group, and each
	 * twelve make a formation of their own.
	 */
	private static List<CUnit> orderGroup(final AIController ai, final List<CUnit> members, final int orderId,
			final float x, final float y) {
		final List<CUnit> taken = new ArrayList<>();
		final List<CUnit> all = new ArrayList<>(members);
		for (int from = 0; from < all.size(); from += CGroupMove.MAX_SCRIPT_GROUP_ORDER_UNITS) {
			final List<CUnit> walkers = all.subList(from,
					Math.min(all.size(), from + CGroupMove.MAX_SCRIPT_GROUP_ORDER_UNITS));
			CGroupMove.order(ai.simulation, walkers, orderId, x, y, (unit, slotX, slotY) -> {
				if (unit.order(ai.simulation, orderId, new AbilityPointTarget(slotX, slotY))) {
					taken.add(unit);
					return true;
				}
				return false;
			});
		}
		return taken;
	}

	static boolean suicidePlayer(final AIController ai, final CPlayer target, final boolean checkFull,
			final boolean buildings) {
		if ((target == null) || (checkFull && !isCaptainFull(ai))) {
			return false;
		}
		final CUnit unit = nearestUnitOf(ai, target.getId(), buildings);
		if (unit == null) {
			return false;
		}
		// Measured: the group sets out about 7.7 s after the call, gathered at home or not.
		ai.departTick = ai.ticks + SUICIDE_DEPART_TICKS;
		attackMoveKill(ai, unit);
		ai.suicideTarget = target;
		ai.suicideBuildings = buildings;
		return true;
	}

	static void captainVs(final AIController ai, final CPlayer target, final boolean buildings) {
		if (target != null) {
			final CUnit unit = nearestUnitOf(ai, target.getId(), buildings);
			if (unit != null) {
				attackMoveKill(ai, unit);
			}
		}
	}

	/**
	 * Measured on 1.29: SuicideUnit goes for the building nearest that player's start location (its main town), not
	 * for one nearer the attackers.
	 */
	private static CUnit mainBuildingOf(final AIController ai, final int ownerIndex) {
		if (ownerIndex >= ai.simulation.getGameData().getMaxPlayers()) {
			return null;
		}
		final float[] start = ai.simulation.getPlayer(ownerIndex).getStartLocation();
		if (start == null) {
			return nearestUnitOf(ai, ownerIndex, true);
		}
		return nearestUnitOf(ai, ownerIndex, true, start[0], start[1]);
	}

	private static CUnit nearestUnitOf(final AIController ai, final int ownerIndex, final boolean buildings) {
		return nearestUnitOf(ai, ownerIndex, buildings, ai.attackCaptain.getCenterX(), ai.attackCaptain.getCenterY());
	}

	private static CUnit nearestUnitOf(final AIController ai, final int ownerIndex, final boolean buildings,
			final float x, final float y) {
		CUnit best = null;
		float bestScore = Float.MAX_VALUE;
		for (final CUnit unit : ai.simulation.getUnits()) {
			if ((unit.getPlayerIndex() != ownerIndex) || unit.isDead() || unit.isHidden()) {
				continue;
			}
			if (buildings && !unit.isBuilding()) {
				continue;
			}
			float score = distance(x, y, unit.getX(), unit.getY());
			if (buildings && unit.getClassifications().contains(CUnitClassification.TOWNHALL)) {
				score -= 2000;
			}
			if (score < bestScore) {
				bestScore = score;
				best = unit;
			}
		}
		return best;
	}

	static void suicideUnit(final AIController ai, final int count, final int typeIdValue, final int targetPlayer) {
		final War3ID typeId = new War3ID(typeIdValue);
		int sent = 0;
		for (final CUnit unit : AIUnits.inClaimOrder(ai)) {
			if (sent >= count) {
				break;
			}
			if (ai.isArmyUnit(unit) && unit.getTypeId().equals(typeId)) {
				final CUnit target = targetPlayer >= 0 ? mainBuildingOf(ai, targetPlayer)
						: AIMapKnowledge.getEnemyBase(ai);
				if (target != null) {
					// Measured on 1.29: the unit is first given up by the AI (an order 851982 signal) and never
					// walks back to a guard post nor is sent again, so a campaign loop that calls this over and
					// over orders each unit once.
					unit.fireOrderEvents(ai.simulation,
							new COrderNoTarget(unit.getPlayerIndex(), 0, OrderIds._unknown851982, false));
					unit.removeGuardPosition();
					ai.attackCaptain.removeMember(unit);
					ai.defenseCaptain.removeMember(unit);
					unit.order(ai.simulation, OrderIds.attack, new AbilityPointTarget(target.getX(), target.getY()));
					sent++;
				}
			}
		}
	}

	/** Before an order between two looks: a member may have died or gone to another player in this very step. */
	static void dropLostMembers(final AIController ai) {
		for (final Iterator<CUnit> iterator = ai.attackCaptain.memberIterator(); iterator.hasNext();) {
			final CUnit unit = iterator.next();
			if (!ai.isOurs(unit) || (unit.isHidden() && !isAboard(ai, unit))) {
				iterator.remove();
			}
		}
	}

	static void pruneMembers(final AIController ai) {
		dropLostMembers(ai);
		ai.injured.removeIf((unit) -> !ai.isOurs(unit) || (unit.getLife() >= (unit.getMaxLife() * INJURED_LIFE)));
	}

	static void updateCaptains(final AIController ai) {
		pruneMembers(ai);
		ai.attackCaptain.forgetRemovedPreviousMembers();
		ai.attackCaptain.forgetOrders();
		ai.homeWalks.keySet().removeIf((unit) -> !ai.attackCaptain.isMember(unit));
		final AICaptain attack = ai.attackCaptain;
		if ((attack.getGoalUnit() != null) && (attack.getGoalUnit().isDead() || attack.getGoalUnit().isHidden())) {
			// Measured: a SuicidePlayer wave does not turn back when its target falls; it goes on to the next
			// building (or unit) of that player.
			final CUnit next = ai.suicideTarget == null ? null
					: nearestUnitOf(ai, ai.suicideTarget.getId(), ai.suicideBuildings);
			// Measured with a campaign AI: a wave worn down below half its life goes home once its target is down.
			if ((next != null) && !ai.unreachable.contains(next) && !isAcrossWater(ai, next.getX(), next.getY())
					&& (!ai.isCampaign() || (meanLife(ai) >= CAMPAIGN_NEXT_TARGET_READINESS))) {
				attack.setGoal(next, next.getX(), next.getY());
			}
			else {
				attack.clearGoal();
			}
		}
		final AbilityPointTarget home = new AbilityPointTarget(attack.getHomeX(), attack.getHomeY());
		for (final Iterator<CUnit> iterator = attack.memberIterator(); iterator.hasNext();) {
			final CUnit unit = iterator.next();
			// Other units only step back for a moment after a hit (CUnitFlight) and stay in the group.
			if ((unit.getHeroData() != null) && ai.heroesFlee && (unit.getLife() < (unit.getMaxLife() * HERO_FLEE_LIFE))) {
				iterator.remove();
				ai.injured.add(unit);
				unit.order(ai.simulation, OrderIds.move, home);
			}
		}
		if (ai.groupsFlee && attack.hasGoal() && !attack.getMembers().isEmpty()
				&& ((ai.ticks % STUCK_LOOK_TICKS) == 0) && isInCombat(ai) && isOutmatched(ai)) {
			retreat(ai);
		}
		if (attack.isRetreating() && isCaptainHome(ai) && ((ai.ticks - ai.retreatTick) > 100)) {
			attack.setRetreating(false);
		}
		if (attack.isRetreating() && ((ai.ticks % STUCK_LOOK_TICKS) == 0)) {
			// A member that has lost its way stands there, and the retreat lasts until the group is home.
			final List<CUnit> standing = new ArrayList<>();
			for (final CUnit unit : attack.getMembers()) {
				if (isIdle(unit) && !isAboard(ai, unit) && canWalkHomeAgain(ai, unit)
						&& (distance(unit.getX(), unit.getY(), attack.getHomeX(), attack.getHomeY()) >= GATHER_RADIUS)) {
					standing.add(unit);
				}
			}
			sendHome(ai, standing, OrderIds.move);
		}
		if (attack.hasGoal() && (attack.getGoalUnit() == null) && !attack.getMembers().isEmpty()
				&& (distance(attack.getCenterX(), attack.getCenterY(), attack.getGoalX(),
						attack.getGoalY()) <= ARRIVED_RADIUS)
				&& !isInCombat(ai)) {
			// Measured: a group that has reached a point goal walks home with the plain move.
			goHome(ai, OrderIds.move);
		}
		// Measured with a melee AI: a group that took on enemies on its way and has finished them does not go on to its
		// goal; it retreats home at once. Only the wave of a campaign AI sent with a suicide order goes on; one sent
		// with AttackMoveXY retreats as well. Enemies it has not fought do not hold it
		// back: a member that already walks up to one would keep the whole group out of the retreat.
		if (!(ai.isCampaign() && (ai.suicideTarget != null)) && attack.hasGoal() && !attack.getMembers().isEmpty()
				&& (ai.fightGeneration == attack.getGeneration()) && !isEngaged(ai) && !isAtGoalUnit(ai)) {
			retreat(ai);
		}
		final boolean departing = attack.hasGoal() && (ai.ticks < ai.departTick);
		if (attack.hasGoal() && !departing) {
			checkStuck(ai);
		}
		if (attack.hasGoal() && !departing) {
			callBackStragglers(ai);
			driveAttackCaptain(ai);
		}
		// Measured: the members beside a fight that goes on after the target has died stay and finish the camp; the
		// group gathers once the fight is over. Those far from it are sent to gather sooner (gatherStandingMembers).
		else if (!attack.isRetreating() && !isInCombat(ai)) {
			ai.gatherOrdered.removeIf((unit) -> !attack.isMember(unit));
			final List<CUnit> gathering = new ArrayList<>();
			for (final CUnit unit : attack.getMembers()) {
				if (isFighting(unit)) {
					continue;
				}
				if (!ai.gatherOrdered.contains(unit) || (isIdle(unit) && canWalkHomeAgain(ai, unit)
						&& (distance(unit.getX(), unit.getY(), home.x, home.y) >= GATHER_RADIUS))) {
					gathering.add(unit);
				}
			}
			ai.gatherOrdered.addAll(sendHome(ai, gathering, OrderIds.AImove));
		}
		else if (ai.isCampaign() && !attack.isRetreating()) {
			// Measured with a campaign AI: a group on its way to gather that meets enemies turns on them with an
			// attack-move and walks on to its place once they are gone; the AI move alone would walk it on through
			// them. A melee AI keeps walking.
			for (final CUnit unit : attack.getMembers()) {
				if (!isAboard(ai, unit) && !unit.getUnitType().getAttacks().isEmpty()
						&& ai.gatherOrdered.contains(unit) && AIUnits.isAIMoving(unit)
						&& unit.order(ai.simulation, OrderIds.attack, home)) {
					ai.gatherOrdered.remove(unit);
				}
			}
		}
		if (!attack.hasGoal() && !attack.isRetreating() && !attack.getMembers().isEmpty()) {
			finishCamp(ai);
			if (((ai.ticks % STUCK_LOOK_TICKS) == 0) && isInCombat(ai)) {
				gatherStandingMembers(ai);
			}
		}
		if (attack.hasGoal() && !departing) {
			ai.gatherOrdered.clear();
			ai.homeWalks.clear();
			// Measured: with SetTargetHeroes the group splits between the enemy in front and the hero, so the
			// shared target applies only without it.
			if (ai.targetHeroes) {
				lookForHeroes(ai);
			}
			else {
				focusFire(ai);
			}
		}
		for (final CUnit unit : ai.injured) {
			if (isIdle(unit) && (distance(unit.getX(), unit.getY(), home.x, home.y) > HOME_RADIUS)) {
				unit.order(ai.simulation, OrderIds.move, home);
			}
		}
		AIDefense.updateDefense(ai);
		updateFight(ai, attack);
		updateFight(ai, ai.defenseCaptain);
	}

	/**
	 * Units that cannot get any closer to their target keep trying to path to it; they are sent to attack-move
	 * instead, and a target the whole group cannot reach is given up so the scripts move on. A group that
	 * stands without attacking gives up at the third look, one look a second.
	 */
	private static void checkStuck(final AIController ai) {
		final AICaptain attack = ai.attackCaptain;
		ai.lastPositions.keySet().removeIf((unit) -> !attack.isMember(unit));
		final AbilityPointTarget goal = new AbilityPointTarget(attack.getGoalX(), attack.getGoalY());
		for (final CUnit unit : attack.getMembers()) {
			if (isAboard(ai, unit)) {
				ai.goalProgressTick = ai.ticks;
				ai.groupActive = true;
				continue;
			}
			float[] last = ai.lastPositions.get(unit);
			if (last == null) {
				last = new float[] { unit.getX(), unit.getY(), 0 };
				ai.lastPositions.put(unit, last);
				ai.groupActive = true;
				continue;
			}
			if (!ai.groupActive && ((unit.getCurrentBehavior() instanceof CBehaviorAttack) || isWaitingForPath(unit)
					|| isHeldUp(unit) || (distance(last[0], last[1], unit.getX(), unit.getY()) >= 8))) {
				ai.groupActive = true;
			}
			final boolean moving = (unit.getCurrentBehavior() instanceof CBehaviorMove)
					&& !isWaitingForPath(unit);
			if (moving && (distance(last[0], last[1], unit.getX(), unit.getY()) < 8)) {
				last[2]++;
			}
			else {
				last[2] = 0;
			}
			last[0] = unit.getX();
			last[1] = unit.getY();
			if ((last[2] > 0) && ((last[2] % 6) == 0) && ((attack.getGoalUnit() == null) || (distance(unit.getX(),
					unit.getY(), attack.getGoalUnit().getX(), attack.getGoalUnit().getY()) >= 900))) {
				unit.order(ai.simulation, OrderIds.stop, null);
				unit.order(ai.simulation, OrderIds.attack, goal);
				attack.markOrdered(unit);
			}
		}
		final float goalDistance = distance(attack.getCenterX(), attack.getCenterY(), goal.x, goal.y);
		if ((ai.goalProgressGeneration != attack.getGeneration()) || (goalDistance < (ai.bestGoalDistance - 150))) {
			ai.goalProgressGeneration = attack.getGeneration();
			ai.bestGoalDistance = goalDistance;
			ai.goalProgressTick = ai.ticks;
			ai.groupActive = true;
		}
		else if (isInCombat(ai)) {
			ai.goalProgressTick = ai.ticks;
		}
		if ((ai.ticks % STUCK_LOOK_TICKS) == 0) {
			ai.stuckLooks = ai.groupActive || attack.getMembers().isEmpty() || isWaitingAtStage(ai) ? 0
					: ai.stuckLooks + 1;
			ai.groupActive = false;
		}
		if ((ai.stuckLooks >= STUCK_LOOKS) || ((ai.ticks - ai.goalProgressTick) > GIVE_UP_TICKS)) {
			ai.stuckLooks = 0;
			if ((attack.getGoalUnit() != null)
					&& ai.simulation.isNeutralAggressive(attack.getGoalUnit().getPlayerIndex())) {
				ai.unreachable.add(attack.getGoalUnit());
			}
			ai.lastPositions.clear();
			retreat(ai);
		}
	}

	/** The member the group is around: the one with the least way to all others, of equals the nearest to the goal. */
	static CUnit leadOf(final AICaptain captain) {
		final List<CUnit> members = captain.getMembers();
		final float[] ways = new float[members.size()];
		for (int i = 0; i < ways.length; i++) {
			final CUnit unit = members.get(i);
			for (int j = i + 1; j < ways.length; j++) {
				final float way = distance(unit.getX(), unit.getY(), members.get(j).getX(), members.get(j).getY());
				ways[i] += way;
				ways[j] += way;
			}
		}
		CUnit lead = null;
		float leadWay = 0;
		float leadGoal = 0;
		for (int i = 0; i < ways.length; i++) {
			final CUnit unit = members.get(i);
			final float goal = captain.hasGoal()
					? distance(unit.getX(), unit.getY(), captain.getGoalX(), captain.getGoalY()) : 0;
			if ((lead == null) || (ways[i] < leadWay) || ((ways[i] == leadWay) && (goal < leadGoal))) {
				lead = unit;
				leadWay = ways[i];
				leadGoal = goal;
			}
		}
		return lead;
	}

	/**
	 * A member drawn off out of the ring around the group is called back with the plain move, unless it strikes what
	 * the group fights; it takes the group's order again once it is back in. When more than a tenth of a group at no
	 * fight is outside, the whole group is ordered on in formation instead. Members left outside since the group set
	 * out are on their way as it is.
	 */
	private static void callBackStragglers(final AIController ai) {
		final AICaptain attack = ai.attackCaptain;
		ai.stragglers.removeIf((unit) -> !attack.isMember(unit));
		final int count = attack.size();
		final boolean settingOut = ai.ringGeneration != attack.getGeneration();
		ai.ringGeneration = attack.getGeneration();
		if (ai.stragglers.isEmpty() && isTogether(attack, RING_LEAVE + (RING_PER_MEMBER * count))) {
			return;
		}
		final CUnit lead = leadOf(attack);
		final List<CUnit> left = new ArrayList<>();
		CUnit fought = null;
		for (final CUnit unit : attack.getMembers()) {
			final float away = distance(unit.getX(), unit.getY(), lead.getX(), lead.getY());
			if (away > (RING_LEAVE + (RING_PER_MEMBER * count))) {
				if (!isAboard(ai, unit) && ai.stragglers.add(unit) && !settingOut) {
					left.add(unit);
				}
			}
			else {
				if (fought == null) {
					fought = targetOf(unit);
				}
				if ((away < (RING_ENTER + (RING_PER_MEMBER * count))) && ai.stragglers.remove(unit)
						&& (unit.getCurrentOrder() != null) && (unit.getCurrentOrder().getOrderId() == OrderIds.move)) {
					attack.forgetOrder(unit);
				}
			}
		}
		if ((fought == null) && !left.isEmpty() && ((ai.stragglers.size() * 10) > count)) {
			// One whose way to the goal is still being searched is left out: a new order would put its search last again.
			for (final CUnit unit : attack.getMembers()) {
				if (!isWaitingForPath(unit) || (unit.getCurrentOrder() == null)
						|| (unit.getCurrentOrder().getOrderId() == OrderIds.move)) {
					attack.forgetOrder(unit);
				}
			}
			return;
		}
		for (final CUnit unit : left) {
			if (((fought == null) || (targetOf(unit) != fought)) && !AIDefense.isTeleporting(unit)
					&& unit.order(ai.simulation, OrderIds.move, new AbilityPointTarget(lead.getX(), lead.getY()))) {
				attack.markOrdered(unit);
			}
		}
	}

	/**
	 * Members that stand out of reach of a fight the group is still in without a goal go to gather, as the whole group
	 * does after it: the fight may move on across the map for minutes. Those beside it stay and finish the camp.
	 */
	private static void gatherStandingMembers(final AIController ai) {
		final AICaptain attack = ai.attackCaptain;
		final List<CUnit> gathering = new ArrayList<>();
		for (final CUnit unit : attack.getMembers()) {
			if (isIdle(unit) && !isAboard(ai, unit) && !AIDefense.isTeleporting(unit) && canWalkHomeAgain(ai, unit)
					&& (distance(unit.getX(), unit.getY(), attack.getHomeX(), attack.getHomeY()) >= GATHER_RADIUS)
					&& (enemyNear(ai, unit.getX(), unit.getY(), COMBAT_RADIUS) == null) && !isFightNear(attack, unit)) {
				gathering.add(unit);
			}
		}
		ai.gatherOrdered.addAll(sendHome(ai, gathering, OrderIds.AImove));
	}

	private static List<CUnit> sendHome(final AIController ai, final List<CUnit> members, final int orderId) {
		final List<CUnit> taken = orderGroup(ai, members, orderId, ai.attackCaptain.getHomeX(),
				ai.attackCaptain.getHomeY());
		for (final CUnit unit : taken) {
			ai.homeWalks.put(unit, ai.ticks);
		}
		return taken;
	}

	/** A unit that is held fast is not sent, and one that stands idle again after its walk home only after a pause. */
	private static boolean canWalkHomeAgain(final AIController ai, final CUnit unit) {
		final Integer sent = ai.homeWalks.get(unit);
		return !unit.isMovementDisabled() && !unit.isPaused()
				&& ((sent == null) || ((ai.ticks - sent) >= HOME_WALK_PAUSE_TICKS));
	}

	private static boolean isFightNear(final AICaptain captain, final CUnit unit) {
		for (final CUnit other : captain.getMembers()) {
			if (isFighting(other)
					&& (distance(unit.getX(), unit.getY(), other.getX(), other.getY()) <= COMBAT_RADIUS)) {
				return true;
			}
		}
		return false;
	}

	/** Whether no two members can be farther apart than this, told from the outermost of them alone. */
	private static boolean isTogether(final AICaptain captain, final float apart) {
		float left = Float.MAX_VALUE;
		float right = -Float.MAX_VALUE;
		float bottom = Float.MAX_VALUE;
		float top = -Float.MAX_VALUE;
		for (final CUnit unit : captain.getMembers()) {
			left = Math.min(left, unit.getX());
			right = Math.max(right, unit.getX());
			bottom = Math.min(bottom, unit.getY());
			top = Math.max(top, unit.getY());
		}
		return captain.getMembers().isEmpty() || (((right - left) + (top - bottom)) <= apart);
	}

	/** The unit this one attacks or walks up to for that; null for none. */
	static CUnit targetOf(final CUnit unit) {
		CBehavior behavior = unit.getCurrentBehavior();
		if (behavior instanceof CBehaviorMove) {
			behavior = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		return behavior instanceof CBehaviorAttack
				? ((CBehaviorAttack) behavior).getTarget().visit(AbilityTargetVisitor.UNIT) : null;
	}

	/** A unit that casts or channels, is stunned, asleep or cannot leave its place stands without being stuck. */
	private static boolean isHeldUp(final CUnit unit) {
		final CBehavior behavior = unit.getCurrentBehavior();
		return ((behavior != null) && (behavior.getBehaviorCategory() == CBehaviorCategory.SPELL))
				|| unit.isStunnedBySpell() || ((unit.getMoveBehavior() != null) && unit.isMovementDisabled());
	}

	private static boolean isWaitingForPath(final CUnit unit) {
		return (unit.getCurrentBehavior() instanceof CBehaviorMove)
				&& ((CBehaviorMove) unit.getCurrentBehavior()).isPathfindingActive();
	}

	private static boolean isWaitingAtStage(final AIController ai) {
		final int generation = ai.attackCaptain.getGeneration();
		return ai.stagePointSet && (ai.attackCaptain.getGoalUnit() != null) && (ai.stageArrivedGeneration == generation)
				&& (ai.stagePassedGeneration != generation);
	}

	private static void retreat(final AIController ai) {
		final AICaptain attack = ai.attackCaptain;
		attack.clearGoal();
		attack.setRetreating(true);
		attack.setGoingHome(true);
		ai.retreatTick = ai.ticks;
		orderGroup(ai, attack.getMembers(), OrderIds.move, attack.getHomeX(), attack.getHomeY());
	}

	private static void driveAttackCaptain(final AIController ai) {
		if (ai.ticks < ai.departTick) {
			return;
		}
		final AICaptain attack = ai.attackCaptain;
		final boolean viaStage = updateStagePhase(ai);
		final CUnit goalUnit = viaStage ? null : attack.getGoalUnit();
		final AbilityPointTarget goal = viaStage ? new AbilityPointTarget(ai.stageX, ai.stageY)
				: new AbilityPointTarget(attack.getGoalX(), attack.getGoalY());
		ai.orderedTargets.keySet().removeIf((unit) -> !attack.isMember(unit));
		final boolean footReachable = ai.simulation.getPathingGrid().isPathable(goal.x, goal.y,
				MovementType.FOOT);
		final AbilityPointTarget home = new AbilityPointTarget(attack.getHomeX(), attack.getHomeY());
		final boolean engaged = isEngaged(ai);
		if (engaged) {
			ai.fightGeneration = attack.getGeneration();
		}
		final boolean waitsAtLaboratory = !engaged && AIZeppelins.isAtLaboratory(ai);
		final List<CUnit> toGoal = new ArrayList<>();
		final List<CUnit> toHome = new ArrayList<>();
		for (final CUnit unit : attack.getMembers()) {
			if (isAboard(ai, unit)) {
				continue;
			}
			// Sleeping creeps are not picked up by attack-move, so the target itself is attacked once close; an awake
			// camp is taken on through the nearest-creep rule below, as members sent at its strongest creep chase it
			// out of the camp and leave the rest standing. A player's building is left to the attack-move:
			// measured, the group takes on the workers and soldiers around it first and never orders its town hall.
			if ((goalUnit != null) && ai.simulation.isNeutralAggressive(goalUnit.getPlayerIndex())
					&& goalUnit.isNaturallyAsleep()
					&& (distance(unit.getX(), unit.getY(), goalUnit.getX(), goalUnit.getY()) < GOAL_ATTACK_RADIUS)) {
				if ((unit.getCurrentBehavior() instanceof CBehaviorAttack)
						|| ((ai.orderedTargets.get(unit) == goalUnit) && !isIdle(unit) && !isStuck(ai, unit))) {
					continue;
				}
				if (unit.order(ai.simulation, OrderIds.attack, goalUnit)) {
					ai.simulation.onSentAgainst(unit, goalUnit);
					ai.orderedTargets.put(unit, goalUnit);
					attack.markOrdered(unit);
					continue;
				}
			}
			if (waitsAtLaboratory && !attack.needsOrder(unit)) {
				continue;
			}
			final boolean amphibiousHome = !ai.amphibious && !footReachable && isAmphibious(unit);
			if (!attack.needsOrder(unit) && !isIdle(unit)
					&& !(engaged && !amphibiousHome && AIUnits.isAIMoving(unit))) {
				continue;
			}
			ai.orderedTargets.remove(unit);
			(amphibiousHome ? toHome : toGoal).add(unit);
		}
		for (final CUnit unit : orderGroup(ai, toHome, OrderIds.AImove, home.x, home.y)) {
			attack.markOrdered(unit);
		}
		if (engaged && !toGoal.isEmpty()) {
			// Measured: a group that meets a creep camp on its way picks one creep, the nearest to its centre, and
			// every member attacks it; an attack-move would pass a sleeping camp by.
			final CUnit target = nearestCreepToCentre(ai);
			// Other enemies beside the camp are left to the attack-move.
			if ((target != null) && !regularEnemyNear(ai, attack.getCenterX(), attack.getCenterY(), ENGAGE_RADIUS)) {
				for (final Iterator<CUnit> iterator = toGoal.iterator(); iterator.hasNext();) {
					final CUnit unit = iterator.next();
					if (unit.order(ai.simulation, OrderIds.attack, target)) {
						ai.simulation.onSentAgainst(unit, target);
						ai.orderedTargets.put(unit, target);
						attack.markOrdered(unit);
						iterator.remove();
					}
				}
			}
		}
		final int goalOrder = engaged ? OrderIds.attack : OrderIds.AImove;
		final List<CUnit> taken = orderGroup(ai, toGoal, goalOrder, goal.x, goal.y);
		for (final CUnit unit : taken) {
			attack.markOrdered(unit);
		}
		if (goalOrder != OrderIds.AImove) {
			toGoal.removeAll(taken);
			for (final CUnit unit : orderGroup(ai, toGoal, OrderIds.AImove, goal.x, goal.y)) {
				attack.markOrdered(unit);
			}
		}
	}

	/**
	 * Measured: once a member of the group strikes an enemy, every member that is still on its way, whatever it would
	 * have found itself, attacks that same enemy; members that already fight, or stand idle after a kill, choose
	 * their own. Only members that have the enemy within their acquisition range are taken so far: a member far behind
	 * that left its place in the formation to run at an enemy it cannot see made the group's way drift from the
	 * original's (D-1329 first try), and the reach of the rule is not measured.
	 */
	private static void focusFire(final AIController ai) {
		CUnit lead = null;
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			final CBehavior behavior = unit.getCurrentBehavior();
			if (!(behavior instanceof CBehaviorAttack) || !((CBehaviorAttack) behavior).isWithinRange(ai.simulation)) {
				continue;
			}
			final CUnit target = ((CBehaviorAttack) behavior).getTarget().visit(AbilityTargetVisitor.UNIT);
			if ((target != null) && !target.isDead() && ai.isEnemy(target)
					&& !ai.simulation.isNeutralAggressive(target.getPlayerIndex())) {
				lead = target;
				break;
			}
		}
		if (lead == null) {
			return;
		}
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			if (isAboard(ai, unit) || unit.getUnitType().getAttacks().isEmpty()
					|| (unit.getCurrentBehavior() instanceof CBehaviorAttack) || isIdle(unit)
					|| (unit.getCurrentOrder() == null)
					|| (unit.getCurrentOrder().getTarget(ai.simulation) == lead)) {
				continue;
			}
			final int order = unit.getCurrentOrder().getOrderId();
			if (((order == OrderIds.AImove) || (order == OrderIds.attack))
					&& (distance(unit.getX(), unit.getY(), lead.getX(), lead.getY()) <= unit.getAcquisitionRange())
					&& unit.order(ai.simulation, OrderIds.attack, lead)) {
				ai.simulation.onSentAgainst(unit, lead);
				ai.attackCaptain.markOrdered(unit);
			}
		}
	}

	/**
	 * Measured: members still closing in on their target switch to an enemy hero near them; those already striking
	 * finish their target first. It is the look of the unit itself and no order.
	 */
	private static void lookForHeroes(final AIController ai) {
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			final CUnit target = isAboard(ai, unit) ? null : targetOf(unit);
			if (target != null) {
				unit.turnToHero(ai.simulation, target);
			}
		}
	}

	private static boolean updateStagePhase(final AIController ai) {
		final AICaptain attack = ai.attackCaptain;
		if (!ai.stagePointSet || (attack.getGoalUnit() == null)
				|| (ai.stagePassedGeneration == attack.getGeneration())) {
			return false;
		}
		if (ai.stageArrivedGeneration == attack.getGeneration()) {
			if ((ai.ticks - ai.stageArrivedTick) < STAGE_WAIT_TICKS) {
				return true;
			}
			ai.stagePassedGeneration = attack.getGeneration();
			attack.clearOrders();
			return false;
		}
		for (final CUnit unit : attack.getMembers()) {
			if (distance(unit.getX(), unit.getY(), ai.stageX, ai.stageY) < STAGE_REACHED_RADIUS) {
				ai.stageArrivedGeneration = attack.getGeneration();
				ai.stageArrivedTick = ai.ticks;
				break;
			}
		}
		return true;
	}

	/**
	 * Measured: without SetAmphibious a group with amphibious units plans over land only, water as shallow as a ford
	 * included; a target on land it cannot reach that way sends the whole group home at once.
	 */
	private static boolean isAcrossWater(final AIController ai, final float x, final float y) {
		if (ai.amphibious) {
			return false;
		}
		pruneMembers(ai);
		boolean amphibious = false;
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			amphibious |= isAmphibious(unit);
		}
		if (!amphibious) {
			return false;
		}
		final AILand land = AILand.of(ai);
		final int goalMass = land.massNear(x, y, 64f);
		if (goalMass == -1) {
			return false;
		}
		final int groupMass = land.massNear(ai.attackCaptain.getCenterX(), ai.attackCaptain.getCenterY(), 400f);
		return (groupMass != -1) && (groupMass != goalMass);
	}

	private static boolean isAmphibious(final CUnit unit) {
		return unit.getUnitType().getMovementType() == MovementType.AMPHIBIOUS;
	}

	private static boolean isStuck(final AIController ai, final CUnit unit) {
		final float[] last = ai.lastPositions.get(unit);
		return (last != null) && (last[2] >= 6);
	}
}
