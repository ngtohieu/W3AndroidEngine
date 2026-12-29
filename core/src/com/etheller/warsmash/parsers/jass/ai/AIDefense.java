package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.AIUnits.distance;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.parsers.jass.ai.AIController.AIGuardPost;
import com.etheller.warsmash.parsers.jass.ai.AIController.AIReplacement;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityBattleStations;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldBurrow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

/**
 * Units that stay home: guard posts and guard positions, the defense captain and the threats to our towns.
 */
final class AIDefense {
	private static final float THREAT_RADIUS = 825f;
	/**
	 * Measured on 1.29: the defenders set out 3 to 5 s after an enemy comes into view more than 800 from the town, but 0.12
	 * to 0.45 s after it is there when it is nearer.
	 */
	private static final int THREAT_ANSWER_TICKS = CTimer.wholeSteps(3);
	private static final float NEAR_THREAT_DISTANCE = 800f;
	private static final float BURROW_ALARM_TIME = 10;
	private static final int NONE = 0;
	private static final int ARMED = 1;
	private static final int FIGHTING = 2;
	private static final float GUARD_RETURN_DISTANCE = 50f;
	private static final float DEFENDER_RETURN_DISTANCE = 100f;
	private static final float DEFENDER_CROWD_DISTANCE = 400f;
	private static final float DEFENDER_WALK_GAIN = 32f;
	/** How long the defense, having answered one hit, leaves further ones alone at most. */
	static final int PULSE_TICKS = CTimer.wholeSteps(2);
	private static final int NO_WAY_PAUSE_TICKS = CTimer.wholeSteps(5);
	/** In pauses of the first length. */
	private static final int NO_WAY_LONGEST_PAUSE = 6;
	private static final float SAME_STAND_DISTANCE = 128f;
	private static final float SERIOUS_BUILDING_LIFE = 0.6f;
	private static final int REPLACEMENT_PAUSE_TICKS = CTimer.wholeSteps(10);
	private static final float SERIOUS_RADIUS = 1200f;
	private static final int SERIOUS_LEVELS = 8;
	private static final float THREAT_WALK_LIMIT = 5000f;
	private static final float HOME_ITEM_RANGE = 1000f;
	private static final int MISSED_ITEM_PAUSE_TICKS = CTimer.wholeSteps(30);
	private static final float PATH_ITEM_RANGE = 400f;
	private static final float TELEPORT_HOME_DISTANCE = 5000f;
	private static final float TELEPORT_HOME_LIFE = 0.7f;

	private AIDefense() {
	}

	private static AIGuardPost nearestFreePost(final AIController ai, final CUnit unit) {
		AIGuardPost best = null;
		float bestDistance = Float.MAX_VALUE;
		for (final AIGuardPost post : ai.guardPosts) {
			if (post.typeId.equals(unit.getTypeId()) && ((post.unit == null) || ai.isGone(post.unit))) {
				final float d = distance(unit.getX(), unit.getY(), post.x, post.y);
				if (d < bestDistance) {
					bestDistance = d;
					best = post;
				}
			}
		}
		return best;
	}

	static boolean isTimedLife(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CBuffTimedLife) {
				return true;
			}
		}
		return false;
	}

	/** A unit given to another player (SetUnitOwner, rescue, Charm) is no longer the AI's to send back to its place. */
	private static void forgetUnitsNoLongerOurs(final AIController ai) {
		final Iterator<CUnit> units = ai.guardPositions.keySet().iterator();
		while (units.hasNext()) {
			final CUnit unit = units.next();
			if (unit.getPlayerIndex() != ai.playerIndex) {
				leavePost(ai, unit);
				ai.ownPlaces.remove(unit);
				units.remove();
			}
		}
	}

	static void leavePost(final AIController ai, final CUnit unit) {
		for (final AIGuardPost post : ai.guardPosts) {
			if (post.unit == unit) {
				post.unit = null;
			}
		}
	}

	/**
	 * Measured: units the player has when the AI starts keep their place as their guard position. Later ones do the
	 * same until the script has called StopGathering (InitAI does); after that they go at once to a free guard post
	 * of their type, nearest first, and the rest join the defense captain at its home.
	 */
	static void placeNewUnits(final AIController ai) {
		forgetUnitsNoLongerOurs(ai);
		// A script can remove a unit alive, which leaves it with its life.
		ai.guardPositions.keySet().removeIf(ai::isGone);
		ai.itemHomes.keySet().removeIf((unit) -> !ai.isOurs(unit));
		ai.sentFromStand.keySet().removeIf(ai::isGone);
		forgetGone(ai, ai.ownPlaces);
		forgetGone(ai, ai.withoutPlace);
		forgetGone(ai, ai.ignoredUnits);
		forgetGone(ai, ai.unreachable);
		updateReplacements(ai);
		// Units made in the step the AI starts are not in getUnits yet but still count as existing before it.
		for (final CUnit unit : ai.unitsSeen ? ai.simulation.getUnits() : ai.simulation.getUnitsIncludingNew()) {
			if (!ai.isGuardCandidate(unit) || ai.guardPositions.containsKey(unit)) {
				continue;
			}
			ai.guardPositions.put(unit, new float[] { unit.getX(), unit.getY() });
			if (!ai.unitsSeen && (unit.getHeroData() != null)) {
				ai.ignoredHeroes.add(unit);
			}
			if (!ai.unitsSeen && (unit.getHeroData() == null)) {
				ai.replacements.add(new AIReplacement(unit));
			}
			if (ai.unitsSeen && takeReplacement(ai, unit)) {
				continue;
			}
			if (!ai.unitsSeen || !ai.gatheringStopped) {
				ai.ownPlaces.add(unit);
				continue;
			}
			if (ai.attackCaptain.isMember(unit)) {
				continue;
			}
			if (isTimedLife(unit)) {
				// Measured: a summoned unit that appears later joins the attack group on its way, or, without
				// GroupTimedLife, stays where it is and counts as ignored.
				if (!ai.groupTimedLife) {
					ai.ignoredUnits.add(unit);
					continue;
				}
				if (ai.attackCaptain.hasGoal()) {
					ai.attackCaptain.addMember(unit);
					continue;
				}
			}
			place(ai, unit);
		}
		ai.unitsSeen = true;
		produceReplacements(ai);
	}

	private static void forgetGone(final AIController ai, final Collection<CUnit> units) {
		if (!units.isEmpty()) {
			units.removeIf(ai::isGone);
		}
	}

	private static void place(final AIController ai, final CUnit unit) {
		final AIGuardPost post = nearestFreePost(ai, unit);
		if (post != null) {
			post.unit = unit;
			ai.guardPositions.put(unit, new float[] { post.x, post.y });
			unit.order(ai.simulation, OrderIds.attack, new AbilityPointTarget(post.x, post.y));
		}
		else if (ai.isArmyUnit(unit)) {
			joinDefense(ai, unit);
		}
	}

	/**
	 * A unit the attack group has let go and that stands idle walks back to its own place; one without takes a free
	 * guard post of its type or joins the defenders. Injured ones rest first.
	 */
	static void placeIdleUnits(final AIController ai) {
		if (!ai.gatheringStopped) {
			return;
		}
		for (final Iterator<CUnit> units = ai.withoutPlace.iterator(); units.hasNext();) {
			final CUnit unit = units.next();
			if (unit.isDead() || !ai.isOurs(unit) || unit.isGuardPositionRemoved()
					|| ai.defenseCaptain.isMember(unit)) {
				units.remove();
			}
			else if (!ai.attackCaptain.isMember(unit) && !ai.injured.contains(unit) && ai.isArmyUnit(unit)
					&& AIUnits.isIdle(unit)) {
				units.remove();
				if (ai.ownPlaces.contains(unit)) {
					final float[] position = ai.guardPositions.get(unit);
					if (distance(unit.getX(), unit.getY(), position[0], position[1]) > GUARD_RETURN_DISTANCE) {
						unit.order(ai.simulation, OrderIds.attack, new AbilityPointTarget(position[0], position[1]));
					}
				}
				else {
					place(ai, unit);
				}
			}
		}
	}

	/**
	 * Measured: a unit the player had when the AI started is trained again as soon as it dies, as many times as the
	 * replacement count allows (three unless the script says otherwise), and the new one walks to its place.
	 * Structures are not rebuilt this way. One place asks at most once in ten seconds.
	 */
	static void updateReplacements(final AIController ai) {
		for (final AIReplacement replacement : ai.replacements) {
			if (!replacement.pending && (replacement.unit != null) && replacement.unit.isDead()
					&& (ai.ticks >= replacement.nextAskTick)) {
				replacement.unit = null;
				if (replacement.used < ai.replacementCount) {
					replacement.nextAskTick = ai.ticks + REPLACEMENT_PAUSE_TICKS;
					replacement.used++;
					replacement.pending = true;
				}
			}
		}
	}

	private static void produceReplacements(final AIController ai) {
		// Asked for once a type: a second request in the same step gets the same answer, or finds the unit in production.
		List<War3ID> asked = null;
		for (final AIReplacement replacement : ai.replacements) {
			if (!replacement.pending || ((asked != null) && asked.contains(replacement.typeId))) {
				continue;
			}
			if (asked == null) {
				asked = new ArrayList<>();
			}
			asked.add(replacement.typeId);
			if (!isInProduction(ai, replacement.typeId)) {
				AIProduction.setProduce(ai, 1, replacement.typeId.getValue(), -1);
			}
		}
	}

	private static boolean isInProduction(final AIController ai, final War3ID typeId) {
		return AIProduction.getUnitCount(ai, typeId.getValue(), false) > AIProduction.getUnitCount(ai,
				typeId.getValue(), true);
	}

	private static boolean takeReplacement(final AIController ai, final CUnit unit) {
		for (final AIReplacement replacement : ai.replacements) {
			if (replacement.pending && replacement.typeId.equals(unit.getTypeId())) {
				replacement.pending = false;
				replacement.unit = unit;
				ai.guardPositions.put(unit, new float[] { replacement.x, replacement.y });
				ai.ownPlaces.add(unit);
				unit.order(ai.simulation, OrderIds.attack, new AbilityPointTarget(replacement.x, replacement.y));
				return true;
			}
		}
		return false;
	}

	/**
	 * Measured: every unit outside the captains that has wandered off walks back to its guard position, attack-moving,
	 * even if a script had ordered it away; fighting units finish first. Those whose attack is switched off stay.
	 */
	static void returnGuardPosts(final AIController ai) {
		forgetUnitsNoLongerOurs(ai);
		for (final Map.Entry<CUnit, float[]> entry : ai.guardPositions.entrySet()) {
			final CUnit unit = entry.getKey();
			final float[] position = entry.getValue();
			if (unit.isDead() || unit.isHidden() || unit.isGuardPositionRemoved() || ai.attackCaptain.isMember(unit)
					|| ai.defenseCaptain.isMember(unit)
					|| (unit.getCurrentBehavior() instanceof CBehaviorAttack) || unit.isDisableAttacks()
					|| (distance(unit.getX(), unit.getY(), position[0], position[1]) <= GUARD_RETURN_DISTANCE)
					|| AIMoonWells.isUnderCare(ai, unit)) {
				continue;
			}
			holdPause(ai, unit);
			final AbilityPointTarget post = new AbilityPointTarget(position[0], position[1]);
			if (!AIUnits.isAttackMovingTo(ai, unit, post) && !foundNoWay(ai, unit, post.x, post.y)) {
				unit.order(ai.simulation, OrderIds.attack, post);
			}
		}
	}

	/**
	 * To be asked before an order to go there. One that was sent there twice and is still about where it stood, no
	 * nearer, has no way: every try costs a search of all the ground it can reach, so the next comes only after a pause,
	 * longer after each further try.
	 */
	private static boolean foundNoWay(final AIController ai, final CUnit unit, final float x, final float y) {
		final float[] sent = ai.sentFromStand.get(unit);
		float tries = 0;
		if ((sent != null) && AIUnits.isIdle(unit) && (distance(sent[2], sent[3], x, y) < DEFENDER_WALK_GAIN)
				&& (distance(sent[0], sent[1], unit.getX(), unit.getY()) < SAME_STAND_DISTANCE)
				&& (distance(unit.getX(), unit.getY(), x, y) > (distance(sent[0], sent[1], x, y) - DEFENDER_WALK_GAIN))) {
			tries = Math.min(sent[5] + 1, NO_WAY_LONGEST_PAUSE);
			if ((sent[5] > 0) && ((ai.ticks - sent[4]) < (NO_WAY_PAUSE_TICKS * sent[5]))) {
				return true;
			}
		}
		ai.sentFromStand.put(unit, new float[] { unit.getX(), unit.getY(), x, y, ai.ticks, tries });
		return false;
	}

	/** The pause counts from where the try ends, which in a crowd can take longer than the pause itself. */
	private static void holdPause(final AIController ai, final CUnit unit) {
		final float[] sent = ai.sentFromStand.get(unit);
		if ((sent != null) && !AIUnits.isIdle(unit)) {
			sent[4] = ai.ticks;
		}
	}

	/**
	 * Measured: a defender leaves its guard post or place for the defense home of that moment; a later SetCaptainHome
	 * does not move it.
	 */
	private static void joinDefense(final AIController ai, final CUnit unit) {
		leavePost(ai, unit);
		ai.ownPlaces.remove(unit);
		ai.defenseCaptain.addMember(unit);
		final float x = ai.defenseCaptain.getHomeX();
		final float y = ai.defenseCaptain.getHomeY();
		ai.guardPositions.put(unit, new float[] { x, y });
		unit.order(ai.simulation, OrderIds.AImove, new AbilityPointTarget(x, y));
	}

	/**
	 * Measured: AddDefenders claims units at once, also ones the player had from the start, and is false without one.
	 */
	static boolean addDefenders(final AIController ai, final int qty, final int typeIdValue) {
		final War3ID typeId = new War3ID(typeIdValue);
		final List<CUnit> members = ai.defenseCaptain.getMembers();
		int got = 0;
		for (final CUnit unit : members) {
			if (!unit.isDead() && unit.getTypeId().equals(typeId)) {
				got++;
			}
		}
		for (final CUnit unit : AIUnits.inClaimOrder(ai)) {
			if (got >= qty) {
				break;
			}
			if (unit.getTypeId().equals(typeId) && ai.isArmyUnit(unit) && !unit.isConstructing()
					&& !ai.defenseCaptain.isMember(unit) && !ai.attackCaptain.isMember(unit)) {
				joinDefense(ai, unit);
				got++;
			}
		}
		return got >= qty;
	}

	/**
	 * Measured: a hostile unit near a town is a threat once the computer player sees it. One behind a line of trees or in
	 * a ring of them is not noticed, nor is one beyond the radius (a Footman 800 away was noticed, one 850 away was not).
	 * A creep counts only once it is on the move or fighting; one that stands idle does not, however near. Paused units
	 * are not threats, and neither is a ground unit that no ground unit can walk to from the town. Fights further out
	 * are left alone.
	 */
	private static CUnit findThreat(final AIController ai) {
		CUnit best = null;
		float bestDistance = Float.MAX_VALUE;
		for (final AITown town : ai.towns) {
			if (town.getHall() == null) {
				continue;
			}
			final float x = town.getCenterX();
			final float y = town.getCenterY();
			final CUnit[] found = new CUnit[1];
			final float[] foundDistance = { THREAT_RADIUS };
			final AIWalking walking = AIWalking.of(ai, x, y);
			ai.simulation.getWorldCollision().enumUnitsInRange(x, y, THREAT_RADIUS, (unit) -> {
				if (ai.isEnemy(unit) && !unit.isPaused() && unit.isVisible(ai.simulation, ai.playerIndex)
						&& !(ai.simulation.isNeutralAggressive(unit.getPlayerIndex()) && AIUnits.isIdle(unit))
						&& (isAirborneOrAfloat(unit) || (walking.distanceTo(unit.getX(), unit.getY()) >= 0))) {
					final float d = distance(x, y, unit.getX(), unit.getY());
					if (d < foundDistance[0]) {
						foundDistance[0] = d;
						found[0] = unit;
					}
				}
				return false;
			});
			if ((found[0] != null) && (foundDistance[0] < bestDistance)) {
				bestDistance = foundDistance[0];
				best = found[0];
			}
		}
		return best;
	}

	private static boolean isNearTown(final AIController ai, final CUnit threat) {
		for (final AITown town : ai.towns) {
			if ((town.getHall() != null) && (distance(town.getCenterX(), town.getCenterY(), threat.getX(),
					threat.getY()) <= NEAR_THREAT_DISTANCE)) {
				return true;
			}
		}
		return false;
	}

	private static boolean isAirborneOrAfloat(final CUnit unit) {
		return unit.getUnitType().getMovementType() != MovementType.FOOT;
	}

	/**
	 * A hero of the attack group that another player's attack on the town finds far from home, and who is not badly
	 * hurt, returns with Mass Teleport or a Scroll of Town Portal and brings the group along.
	 */
	private static void teleportHeroHome(final AIController ai) {
		if (ai.simulation.isNeutralPlayer(ai.threat.getPlayerIndex())) {
			return;
		}
		CUnit hall = null;
		for (final AITown town : ai.towns) {
			if ((town.getHall() != null) && !town.getHall().isDead()
					&& ((hall == null) || (ai.threat.distance(town.getHall()) < ai.threat.distance(hall)))) {
				hall = town.getHall();
			}
		}
		if (hall == null) {
			return;
		}
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			if (unit.getHeroData() == null) {
				continue;
			}
			if (isTeleporting(unit)) {
				return;
			}
			if ((unit.distance(hall) > TELEPORT_HOME_DISTANCE)
					&& (unit.getLife() >= (unit.getMaximumLife() * TELEPORT_HOME_LIFE))
					&& ai.simulation.teleportHome(unit, hall)) {
				return;
			}
		}
	}

	static boolean isTeleporting(final CUnit unit) {
		return (unit.getHeroData() != null) && (unit.getCurrentBehavior() != null)
				&& (unit.getCurrentBehavior().getBehaviorCategory() == CBehaviorCategory.SPELL);
	}

	private static boolean isAttackIdle(final AIController ai) {
		return !ai.attackCaptain.hasGoal() && !ai.attackCaptain.isRetreating();
	}

	/** A hit may be answered again; the last one is over once no defender fights or is on its way to it any more. */
	static void pulse(final AIController ai) {
		ai.defenseSpent = false;
		manBurrows(ai);
		if (ai.hitThreat != null) {
			for (final CUnit unit : ai.defenseCaptain.getMembers()) {
				if (ai.isOurs(unit) && ((unit.getCurrentBehavior() instanceof CBehaviorAttack)
						|| (!AIUnits.isIdle(unit) && (unit.getCurrentOrder() != null)
								&& (unit.getCurrentOrder().getOrderId() == OrderIds.attack)))) {
					return;
				}
			}
			ai.hitThreat = null;
		}
	}

	/**
	 * Measured on 1.29: workers run into a burrow an armed enemy comes near, attacking or not, and leave 10 to 12 s after
	 * the last alarm, also with an enemy still there that does nothing. A burrow the computer player did not man itself
	 * keeps who is inside.
	 */
	static void manBurrows(final AIController ai) {
		final List<CUnit> units = ai.simulation.getUnits();
		final int now = ai.simulation.getGameTurnTick();
		for (int i = 0, n = units.size(); i < n; i++) {
			final CUnit burrow = units.get(i);
			if (!ai.isOurs(burrow) || (burrow.getFirstAbilityOfType(CAbilityBattleStations.class) == null)
					|| burrow.isConstructingOrUpgrading()) {
				continue;
			}
			final int danger = dangerNear(ai, units, burrow);
			int[] quietSince = (ai.alarmedBurrows == null) ? null : ai.alarmedBurrows.get(burrow);
			if ((danger == FIGHTING) || ((danger == ARMED) && (quietSince == null))) {
				// Its workers are never idle, so the order a player gives would call nobody.
				final CAbilityCargoHoldBurrow hold = burrow.getFirstAbilityOfType(CAbilityCargoHoldBurrow.class);
				if (hold != null) {
					burrow.getFirstAbilityOfType(CAbilityBattleStations.class).summon(ai.simulation, burrow, hold,
							true);
					if (quietSince == null) {
						if (ai.alarmedBurrows == null) {
							ai.alarmedBurrows = new LinkedHashMap<>();
						}
						quietSince = new int[1];
						ai.alarmedBurrows.put(burrow, quietSince);
					}
					quietSince[0] = now;
				}
			}
			else if (quietSince != null) {
				final boolean released = quietSince[0] < 0;
				if (!released && (((now - quietSince[0]) * WarsmashConstants.SIMULATION_STEP_TIME) >= BURROW_ALARM_TIME)) {
					burrow.order(ai.simulation, OrderIds.standdown, null);
					turnBackLateWorkers(ai, units, burrow);
					quietSince[0] = -1;
				}
				if ((quietSince[0] < 0) && (danger == NONE)) {
					ai.alarmedBurrows.remove(burrow);
				}
			}
		}
	}

	/** One that came in after the others were let out would stay inside until the next alarm. */
	private static void turnBackLateWorkers(final AIController ai, final List<CUnit> units, final CUnit burrow) {
		for (int i = 0, n = units.size(); i < n; i++) {
			final CUnit worker = units.get(i);
			if (ai.isOurs(worker) && CAbilityBattleStations.isRunningTo(worker, burrow)) {
				worker.order(ai.simulation, OrderIds.stop, null);
				worker.backToWork(ai.simulation, ResourceType.GOLD);
			}
		}
	}

	private static int dangerNear(final AIController ai, final List<CUnit> units, final CUnit burrow) {
		int danger = NONE;
		for (int i = 0, n = units.size(); i < n; i++) {
			final CUnit unit = units.get(i);
			if ((distance(burrow.getX(), burrow.getY(), unit.getX(), unit.getY()) <= THREAT_RADIUS) && ai.isEnemy(unit)
					&& !unit.isBuilding() && !unit.isInvulnerable() && (unit.getFirstAbilityOfType(CAbilityAttack.class) != null)
					&& !unit.getCurrentAttacks().isEmpty()) {
				// One that would hit but stands too far off, as when it holds its position, does nothing; nor does one
				// that only turns to a worker that passes by, or that is stopped in the middle of its attack.
				if ((unit.getCurrentBehavior() instanceof final CBehaviorAttack attack)
						&& (unit.getCooldownEndTime() >= ai.simulation.getGameTurnTick())
						&& attack.isWithinRange(ai.simulation)) {
					return FIGHTING;
				}
				danger = ARMED;
			}
		}
		return danger;
	}

	/**
	 * A hit on one of our units reaches the computer player through a building, a worker or a guard post's unit within
	 * the call's range. The defenders go to the place the attacker is at; the attack group and those of allied computer
	 * players come too if it is serious: the building is badly damaged or the enemies there are strong. A hit on a
	 * worker never is.
	 */
	static void answerCall(final AIController ai, final AIController.CallForHelp call) {
		final CUnit attacker = call.attacker;
		if (ai.defenseSpent || !ai.isEnemy(attacker) || !ai.defenseCaptain.isHomeSet()) {
			return;
		}
		if (call.victim.getPlayerIndex() != ai.playerIndex) {
			answerAlly(ai, call);
			return;
		}
		final boolean[] passed = new boolean[2];
		ai.simulation.getWorldCollision().enumUnitsInRange(call.victim.getX(), call.victim.getY(), call.radius,
				(unit) -> {
					if (!ai.isOurs(unit) || unit.isHidden()) {
						return false;
					}
					if (unit.isBuilding()) {
						passed[0] = true;
						passed[1] |= unit.getLife() < (unit.getMaxLife() * SERIOUS_BUILDING_LIFE);
					}
					else if (AIUnits.isWorkerType(unit)) {
						passed[0] |= !AIUnits.isBuilding(unit);
					}
					else {
						passed[0] |= holdsGuardPost(ai, unit);
					}
					return passed[1];
				});
		if (!passed[0]) {
			return;
		}
		final CUnit current = ai.hitThreat;
		final boolean threatened = (current != null) && ai.isEnemy(current);
		final float x = ai.defenseCaptain.getCenterX();
		final float y = ai.defenseCaptain.getCenterY();
		if (threatened && (distance(x, y, attacker.getX(), attacker.getY()) > distance(x, y, current.getX(),
				current.getY()))) {
			return;
		}
		ai.defenseSpent = true;
		if (!threatened || ((attacker != current) && isWorseThreat(ai, attacker, current, x, y))) {
			ai.hitThreat = attacker;
		}
		ai.threat = ai.hitThreat;
		final AbilityPointTarget target = new AbilityPointTarget(ai.threat.getX(), ai.threat.getY());
		ai.defenseCaptain.removeMembersIf((unit) -> !ai.isArmyUnit(unit));
		for (final CUnit unit : ai.defenseCaptain.getMembers()) {
			if (!(unit.getCurrentBehavior() instanceof CBehaviorAttack)
					&& !AIUnits.isAttackMovingTo(ai, unit, target)) {
				unit.order(ai.simulation, OrderIds.attack, target);
			}
		}
		if (AIUnits.isWorkerType(call.victim) || (!passed[1] && !areStrongEnemiesAt(ai, attacker))) {
			return;
		}
		if (isAttackIdle(ai)) {
			teleportHeroHome(ai);
		}
		AIAttack.defendTown(ai, ai.threat, target);
		for (int i = 0; i < ai.simulation.getGameData().getMaxPlayers(); i++) {
			final CPlayer other = ai.simulation.getPlayer(i);
			if ((i != ai.playerIndex) && (other.getAiScript() != null) && !other.getAiScript().isPaused()
					&& ai.player.hasAlliance(i, CAllianceType.PASSIVE)
					&& other.hasAlliance(ai.playerIndex, CAllianceType.PASSIVE) && !ai.isCampaign()) {
				AIAttack.defendTown(other.getAiScript().getController(), ai.threat, target);
			}
		}
	}

	/**
	 * With SetDefendPlayer the calls of allied players count too, passed on by the same units, and what hit them brings
	 * the attack group.
	 */
	private static void answerAlly(final AIController ai, final AIController.CallForHelp call) {
		final int owner = call.victim.getPlayerIndex();
		final JassAIEnvironment script = ai.simulation.getPlayer(owner).getAiScript();
		final boolean[] passed = new boolean[1];
		ai.simulation.getWorldCollision().enumUnitsInRange(call.victim.getX(), call.victim.getY(), call.radius,
				(unit) -> {
					if ((unit.getPlayerIndex() == owner) && !unit.isDead() && !unit.isHidden()) {
						passed[0] = unit.isBuilding() || (AIUnits.isWorkerType(unit) ? !AIUnits.isBuilding(unit)
								: ((script != null) && holdsGuardPost(script.getController(), unit)));
					}
					return passed[0];
				});
		if (passed[0]) {
			ai.defenseSpent = true;
			AIAttack.defendTown(ai, call.attacker,
					new AbilityPointTarget(call.attacker.getX(), call.attacker.getY()));
		}
	}

	private static boolean holdsGuardPost(final AIController ai, final CUnit unit) {
		return ai.guardPositions.containsKey(unit) && !unit.isGuardPositionRemoved() && !ai.attackCaptain.isMember(unit)
				&& !ai.defenseCaptain.isMember(unit);
	}

	/** A hero before other units, else the one with the shorter way to the defenders; one out of reach is the last. */
	private static boolean isWorseThreat(final AIController ai, final CUnit attacker, final CUnit current,
			final float x, final float y) {
		final boolean hero = attacker.getHeroData() != null;
		if (hero != (current.getHeroData() != null)) {
			return hero;
		}
		final AIWalking ways = AIWalking.borrow(ai, x, y);
		final boolean shorter = wayTo(ways, attacker) < wayTo(ways, current);
		AIWalking.giveBack(ai, ways, THREAT_WALK_LIMIT);
		return shorter;
	}

	private static float wayTo(final AIWalking ways, final CUnit unit) {
		final float way = ways.distanceWithin(unit.getX(), unit.getY(), THREAT_WALK_LIMIT);
		return way < 0 ? Float.MAX_VALUE : way;
	}

	private static boolean areStrongEnemiesAt(final AIController ai, final CUnit threat) {
		final int[] levels = new int[1];
		ai.simulation.getWorldCollision().enumUnitsInRange(threat.getX(), threat.getY(), SERIOUS_RADIUS, (unit) -> {
			if (ai.isEnemy(unit) && !unit.isInvulnerable()) {
				levels[0] += unit.getHeroData() != null ? 4 + (unit.getHeroData().getHeroLevel() / 2)
						: unit.getUnitType().getLevel();
			}
			return levels[0] > SERIOUS_LEVELS;
		});
		return levels[0] > SERIOUS_LEVELS;
	}

	/** An enemy that shows itself between two looks of the captains is not left waiting for the next one. */
	static void lookForNewThreat(final AIController ai) {
		if ((ai.threat == null) && (findThreat(ai) != null)) {
			updateDefense(ai);
		}
	}

	static void updateDefense(final AIController ai) {
		ai.defenseCaptain.removeMembersIf((unit) -> !ai.isArmyUnit(unit));
		if ((ai.hitThreat != null) && !ai.isEnemy(ai.hitThreat)) {
			ai.hitThreat = null;
		}
		if (ai.hitThreat != null) {
			// The captains have their orders since the hit.
			ai.threat = ai.hitThreat;
			ai.threatAnswerTick = 0;
			return;
		}
		ai.threat = findThreat(ai);
		if (ai.threat == null) {
			ai.threatAnswerTick = -1;
		}
		else {
			if (ai.threatAnswerTick < 0) {
				ai.threatAnswerTick = ai.ticks + THREAT_ANSWER_TICKS;
			}
			if ((ai.ticks < ai.threatAnswerTick) && !isNearTown(ai, ai.threat)) {
				return;
			}
			ai.threatAnswerTick = 0;
		}
		final List<CUnit> defenders = ai.defenseCaptain.getMembers();
		if (ai.threat != null) {
			// Measured: the defenders attack-move halfway from their home to the threat, so they take on what comes
			// within reach there and leave idle creeps further out alone. Ones still on their way to the defense
			// home go to that point with the AI move instead and attack-move once they stand.
			final AbilityPointTarget target = new AbilityPointTarget(
					(ai.defenseCaptain.getHomeX() + ai.threat.getX()) / 2,
					(ai.defenseCaptain.getHomeY() + ai.threat.getY()) / 2);
			for (final CUnit unit : defenders) {
				holdPause(ai, unit);
				if (AIUnits.isAIMoving(unit)) {
					redirectAIMove(ai, unit, target);
				}
				else if (!(unit.getCurrentBehavior() instanceof CBehaviorAttack)
						&& !AIUnits.isAttackMovingTo(ai, unit, target) && !foundNoWay(ai, unit, target.x, target.y)) {
					unit.order(ai.simulation, OrderIds.attack, target);
				}
			}
			if (isAttackIdle(ai) && !ai.attackCaptain.getMembers().isEmpty() && areStrongEnemiesAt(ai, ai.threat)) {
				teleportHeroHome(ai);
				for (final CUnit unit : ai.attackCaptain.getMembers()) {
					if (!isTeleporting(unit) && !(unit.getCurrentBehavior() instanceof CBehaviorAttack)
							&& !AIUnits.isAttackMovingTo(ai, unit, target)
							&& !foundNoWay(ai, unit, target.x, target.y)) {
						unit.order(ai.simulation, OrderIds.attack, target);
					}
				}
			}
			return;
		}
		ai.defenderReturns.keySet().removeIf((unit) -> !ai.defenseCaptain.isMember(unit));
		for (final CUnit unit : defenders) {
			holdPause(ai, unit);
			final float[] place = ai.guardPositions.get(unit);
			if ((place == null) || !AIUnits.isIdle(unit)) {
				continue;
			}
			final float away = distance(unit.getX(), unit.getY(), place[0], place[1]);
			if ((away > DEFENDER_RETURN_DISTANCE) && !isBesideCrowdAtHome(ai, unit, away)
					&& !AIMoonWells.isUnderCare(ai, unit) && !foundNoWay(ai, unit, place[0], place[1])) {
				ai.defenderReturns.put(unit, away);
				// Measured: back home with the AI move, walking past enemies.
				unit.order(ai.simulation, OrderIds.AImove, new AbilityPointTarget(place[0], place[1]));
			}
		}
	}

	/** All defenders have the same place: one whose last walk back brought it no nearer stands beside the others there. */
	private static boolean isBesideCrowdAtHome(final AIController ai, final CUnit unit, final float away) {
		final Float before = ai.defenderReturns.get(unit);
		return (before != null) && (away <= DEFENDER_CROWD_DISTANCE)
				&& (Math.abs(away - before) < DEFENDER_WALK_GAIN);
	}

	private static void redirectAIMove(final AIController ai, final CUnit unit, final AbilityPointTarget target) {
		final AbilityTarget current = unit.getCurrentOrder().getTarget(ai.simulation);
		if ((current == null) || (distance(current.getX(), current.getY(), target.x, target.y) > 1f)) {
			unit.order(ai.simulation, OrderIds.AImove, target);
		}
	}

	/**
	 * Measured: with SetHeroesTakeItems a hero at home fetches the items lying around its place, up to about a
	 * thousand away, and on the march picks up those close to its way; without it items are left alone. Heroes the
	 * player had when the AI started never fetch one, even an item right beside them.
	 */
	static void takeItems(final AIController ai) {
		ai.missedItems.values().removeIf((missed) -> (ai.ticks - missed) >= MISSED_ITEM_PAUSE_TICKS);
		for (final CUnit hero : ai.simulation.getUnits()) {
			if (!ai.isOurs(hero) || hero.isHidden() || (hero.getHeroData() == null) || ai.ignoredHeroes.contains(hero)
					|| isOnItsWayToFight(hero) || isFetchingItem(hero) || !hasFreeSlot(hero)) {
				continue;
			}
			final boolean marching = isOnTheMarch(ai, hero);
			if (marching && ai.attackCaptain.isRetreating() && AIAttack.isInCombat(ai)) {
				continue;
			}
			// The items around home are those around the place the hero had before it fetched any.
			final float[] place = ai.itemHomes.containsKey(hero) ? ai.itemHomes.get(hero)
					: ai.guardPositions.get(hero);
			final float x = marching || (place == null) ? hero.getX() : place[0];
			final float y = marching || (place == null) ? hero.getY() : place[1];
			final float range = marching ? PATH_ITEM_RANGE : HOME_ITEM_RANGE;
			CItem best = null;
			float bestDistance = range;
			for (final CItem item : ai.simulation.getItems()) {
				if (!isLying(item) || ai.missedItems.containsKey(item)) {
					continue;
				}
				final float d = distance(x, y, item.getX(), item.getY());
				if (d < bestDistance) {
					bestDistance = d;
					best = item;
				}
			}
			if ((best != null) && hero.order(ai.simulation, OrderIds.getitem, best)) {
				ai.itemFetchers.add(hero);
				ai.itemsSought.put(hero, best);
				if (!marching && (place != null)) {
					ai.itemHomes.putIfAbsent(hero, place);
				}
			}
		}
	}

	/**
	 * Measured: a hero at home that has fetched an item stays where it picked it up instead of walking back to its
	 * place.
	 */
	static void settleItemFetchers(final AIController ai) {
		for (final Iterator<CUnit> iterator = ai.itemFetchers.iterator(); iterator.hasNext();) {
			final CUnit hero = iterator.next();
			if (!ai.isOurs(hero) || hero.isDead()) {
				iterator.remove();
				ai.itemsSought.remove(hero);
			}
			else if (!isFetchingItem(hero)) {
				iterator.remove();
				final CItem item = ai.itemsSought.remove(hero);
				if ((item != null) && isLying(item) && AIUnits.isIdle(hero)) {
					ai.missedItems.put(item, ai.ticks);
				}
				if (!isOnTheMarch(ai, hero) && ai.guardPositions.containsKey(hero)) {
					ai.guardPositions.put(hero, new float[] { hero.getX(), hero.getY() });
				}
			}
		}
	}

	/**
	 * The way home is part of the march: the creep the group was sent against is often dead, and the goal with it, before
	 * the rest of its camp, and what the camp drops lies far from home.
	 */
	private static boolean isOnTheMarch(final AIController ai, final CUnit hero) {
		if (!ai.attackCaptain.isMember(hero)) {
			return false;
		}
		final float[] place = ai.itemHomes.containsKey(hero) ? ai.itemHomes.get(hero) : ai.guardPositions.get(hero);
		return ai.attackCaptain.hasGoal() || ((place != null)
				&& (distance(hero.getX(), hero.getY(), place[0], place[1]) > HOME_ITEM_RANGE));
	}

	/** Told by the order too: a hero that chases an enemy walks like any other, by itself even without an order. */
	private static boolean isOnItsWayToFight(final CUnit hero) {
		return (hero.getCurrentBehavior() instanceof CBehaviorAttack) || (!AIUnits.isIdle(hero)
				&& ((hero.getCurrentOrder() == null) || (hero.getCurrentOrder().getOrderId() == OrderIds.attack)));
	}

	/** Told by the order: on the way to the item the behavior is that of any walk. */
	private static boolean isFetchingItem(final CUnit hero) {
		return !AIUnits.isIdle(hero) && (hero.getCurrentOrder() != null)
				&& (hero.getCurrentOrder().getOrderId() == OrderIds.getitem);
	}

	private static boolean isLying(final CItem item) {
		return !item.isDead() && !item.isHidden() && (item.getContainedUnit() == null);
	}

	private static boolean hasFreeSlot(final CUnit hero) {
		final CAbilityInventory inventory = hero.getInventoryData();
		if (inventory == null) {
			return false;
		}
		for (int i = 0; i < inventory.getItemCapacity(); i++) {
			if (inventory.getItemInSlot(i) == null) {
				return true;
			}
		}
		return inventory.getFreeBackpackPlace(hero) >= 0;
	}
}
