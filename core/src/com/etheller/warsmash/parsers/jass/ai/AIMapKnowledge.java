package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.AIUnits.distance;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CCreepCamps;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;

/**
 * What the computer player knows of the map beyond its own towns: creep camps, the opponents' bases and expansions,
 * and how strong the opponents' armies are.
 */
final class AIMapKnowledge {
	/**
	 * Measured: a Murloc this close to a neutral structure (a Murloc Hut) is in no camp and is never named; the same
	 * kinds farther off, and a Forest Troll at the same distance, are in one.
	 */
	private static final float STRUCTURE_CREEP_DISTANCE = 190f;
	private static final War3ID[] STRUCTURE_CREEPS = { War3ID.fromString("nmrl"), War3ID.fromString("nmrm"),
			War3ID.fromString("nmrr") };

	private AIMapKnowledge() {
	}

	/** One of the camps of {@link CCreepCamps} with the creeps that are alive and shown, as of one tick. */
	static final class Camp {
		final List<CUnit> members = new ArrayList<>();
		int level;
		boolean flyers;
		/** The creep the camp is named by: the first one still alive in the order of the camp's places. */
		CUnit first;
		float x;
		float y;
	}

	/**
	 * Measured: a creep belongs to the camp it was placed in wherever it stands; ones drawn away from their camp by a
	 * fight, or moved by a script, do not become camps of their own. The way to a camp is that to its creeps' spots.
	 */
	private static float spotX(final CUnit creep) {
		return creep.isGuarding() ? creep.getGuardX() : creep.getX();
	}

	private static float spotY(final CUnit creep) {
		return creep.isGuarding() ? creep.getGuardY() : creep.getY();
	}

	private static boolean isStructureCreep(final CUnit creep, final List<CUnit> structures) {
		boolean kind = false;
		for (final War3ID typeId : STRUCTURE_CREEPS) {
			kind |= typeId.equals(creep.getUnitType().getTypeId());
		}
		if (!kind) {
			return false;
		}
		for (final CUnit structure : structures) {
			if (distance(spotX(creep), spotY(creep), structure.getX(), structure.getY()) < STRUCTURE_CREEP_DISTANCE) {
				return true;
			}
		}
		return false;
	}

	/** The camps do not change within a tick, so the list is made once per tick and reused. */
	static List<Camp> campsOf(final AIController ai) {
		final int tick = ai.simulation.getGameTurnTick();
		if ((ai.campCache != null) && (ai.campCacheTick == tick)) {
			return ai.campCache;
		}
		final List<CUnit> structures = new ArrayList<>();
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (!unit.isDead() && !unit.isHidden() && unit.isBuilding()
					&& ai.simulation.isNeutralPassive(unit.getPlayerIndex())) {
				structures.add(unit);
			}
		}
		final CCreepCamps creepCamps = ai.simulation.creepCamps();
		final List<Camp> camps = new ArrayList<>();
		for (int i = 0; i < creepCamps.size(); i++) {
			final Camp result = new Camp();
			final List<CUnit> camp = result.members;
			for (final CUnit creep : creepCamps.living(ai.simulation, i)) {
				if (creep.isHidden() || isStructureCreep(creep, structures)) {
					continue;
				}
				camp.add(creep);
				if ((result.first == null) && !creep.isInvulnerable()) {
					result.first = creep;
				}
			}
			if (result.first == null) {
				continue;
			}
			float x = 0;
			float y = 0;
			for (final CUnit member : camp) {
				final boolean flyer = member.getUnitType().getMovementType() == PathingGrid.MovementType.FLY;
				result.level += flyer ? 2 * campLevel(member) : campLevel(member);
				result.flyers |= flyer;
				x += spotX(member);
				y += spotY(member);
			}
			result.x = x / camp.size();
			result.y = y / camp.size();
			camps.add(result);
		}
		ai.campCache = camps;
		ai.campCacheTick = tick;
		return camps;
	}

	/** What a creep adds to the level of its camp; one that flies adds it twice. */
	private static int campLevel(final CUnit creep) {
		final CAbilityHero hero = creep.getHeroData();
		return hero != null ? hero.getHeroLevel() + 1 : Math.max(0, creep.getUnitType().getLevel());
	}

	/** Whether the player can see one of the camp's creeps at least, as far as their invisibility goes. */
	private static boolean isKnown(final AIController ai, final Camp camp) {
		for (final CUnit member : camp.members) {
			if ((member.getInvisLevels() == 0) || member.isRevealedTo(ai.playerIndex)
					|| member.isVisible(ai.simulation, ai.playerIndex)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Measured: the camps come in the order of how far their creeps have to be walked to from the town, on the average
	 * of the creeps still alive; a camp across the map's pathing, which has no way, counts by its straight distance.
	 */
	private static float campDistance(final Camp camp, final AIWalking walking, final float homeX,
			final float homeY) {
		float sum = 0;
		for (final CUnit member : camp.members) {
			final float walk = walking.distanceTo(spotX(member), spotY(member));
			sum += walk >= 0 ? walk : distance(homeX, homeY, spotX(member), spotY(member));
		}
		return sum / camp.members.size();
	}

	/** A camp that may be chosen, one below the minimum level, and one above the maximum or with flyers not wanted. */
	static final int QUALIFIED = 0;
	static final int TOO_WEAK = 1;
	static final int REFUSED = 2;
	/** A camp this much farther than a refused one is out of the question. */
	static final float REFUSED_CAMP_MARGIN = 200f;

	static CUnit getCreepCamp(final AIController ai, final int minLevel, final int maxLevel, final boolean flyersOk) {
		final float homeX = ai.attackCaptain.getHomeX();
		final float homeY = ai.attackCaptain.getHomeY();
		List<CUnit> enemyBuildings = null;
		final List<Camp> camps = new ArrayList<>();
		boolean anyToChoose = false;
		for (final Camp camp : campsOf(ai)) {
			boolean reachable = true;
			for (final CUnit member : camp.members) {
				reachable &= !ai.unreachable.contains(member);
			}
			if (!reachable || !isKnown(ai, camp)) {
				continue;
			}
			if (enemyBuildings == null) {
				enemyBuildings = enemyBuildings(ai);
			}
			if (nearEnemyBase(enemyBuildings, camp.x, camp.y)) {
				continue;
			}
			camps.add(camp);
			anyToChoose |= kindOf(camp, minLevel, maxLevel, flyersOk) != REFUSED;
		}
		if (!anyToChoose) {
			return null;
		}
		final int[] kinds = new int[camps.size()];
		final float[] bounds = new float[kinds.length];
		for (int i = 0; i < kinds.length; i++) {
			kinds[i] = kindOf(camps.get(i), minLevel, maxLevel, flyersOk);
			bounds[i] = leastWalk(camps.get(i), homeX, homeY);
		}
		final AIWalking walking = AIWalking.of(ai, homeX, homeY);
		final int chosen = choose(kinds, bounds, (index) -> {
			final Camp camp = camps.get(index);
			if (walking.distanceTo(spotX(camp.first), spotY(camp.first), 0) < 0) {
				return -1;
			}
			return campDistance(camp, walking, homeX, homeY);
		});
		return chosen < 0 ? null : camps.get(chosen).first;
	}

	private static int kindOf(final Camp camp, final int minLevel, final int maxLevel, final boolean flyersOk) {
		if ((camp.level > maxLevel) || (camp.flyers && !flyersOk)) {
			return REFUSED;
		}
		return camp.level < minLevel ? TOO_WEAK : QUALIFIED;
	}

	/**
	 * The nearest camp that qualifies, or else the nearest of those too weak: these are only a fallback and never take
	 * the place of one that qualifies. A camp more than {@link #REFUSED_CAMP_MARGIN} farther than the nearest refused
	 * one is not chosen, which may leave a weak one or none at all.
	 *
	 * @param bounds for each camp a distance its walk is not shorter than
	 * @return the index of the camp, or -1
	 */
	static int choose(final int[] kinds, final float[] bounds, final CampWalk walk) {
		for (int kind = QUALIFIED; kind <= TOO_WEAK; kind++) {
			final boolean[] left = new boolean[kinds.length];
			for (int i = 0; i < kinds.length; i++) {
				left[i] = kinds[i] != kind;
			}
			final int nearest = nearest(bounds, left, walk);
			// The nearest of its kind stands for all of them: when it is too far, so is every other.
			if ((nearest >= 0) && !isBehindRefused(kinds, bounds, walk, walk.to(nearest))) {
				return nearest;
			}
		}
		return -1;
	}

	/** Only a refused camp whose bound is near enough can be in the way, so the others are not walked to. */
	private static boolean isBehindRefused(final int[] kinds, final float[] bounds, final CampWalk walk,
			final float distance) {
		for (int i = 0; i < kinds.length; i++) {
			if ((kinds[i] == REFUSED) && ((bounds[i] + REFUSED_CAMP_MARGIN) < (distance + 1f))) {
				final float refused = walk.to(i);
				if ((refused >= 0) && ((refused + REFUSED_CAMP_MARGIN) < distance)) {
					return true;
				}
			}
		}
		return false;
	}

	interface CampWalk {
		/** @return how far the camp at the index is to be walked to, or a negative number where no way leads there */
		float to(int index);
	}

	/**
	 * The walks are what costs time, so they are asked for by rising bound, until no camp left can be as near as the
	 * best one found.
	 *
	 * @param bounds for each camp a distance its walk is not shorter than
	 * @return the index of the camp with the shortest walk, the first of equal ones, or -1 when none can be reached
	 */
	static int nearest(final float[] bounds, final CampWalk walk) {
		return nearest(bounds, new boolean[bounds.length], walk);
	}

	/** @param visited the camps left out from the start; the ones walked to are added */
	private static int nearest(final float[] bounds, final boolean[] visited, final CampWalk walk) {
		int best = -1;
		float bestDistance = Float.MAX_VALUE;
		while (true) {
			int next = -1;
			for (int i = 0; i < bounds.length; i++) {
				if (!visited[i] && ((next < 0) || (bounds[i] < bounds[next]))) {
					next = i;
				}
			}
			if ((next < 0) || (bounds[next] > (bestDistance + 1f))) {
				return best;
			}
			visited[next] = true;
			final float d = walk.to(next);
			if ((d >= 0) && ((d < bestDistance) || ((d == bestDistance) && (next < best)))) {
				bestDistance = d;
				best = next;
			}
		}
	}

	/**
	 * A walk is never shorter than the straight line between the cells it joins. On each axis those lie this far from the
	 * town and the creep at most: a search is used again for a town that has moved a little, its start is the open cell
	 * near the town, its end the one near the creep, and either place is up to half a cell from the middle of its own.
	 * Half as much again covers the diagonal.
	 */
	private static final float WALK_SLACK = 1.5f * (AIWalking.HOME_SLACK
			+ ((AIWalking.HOME_OPEN_CELLS + AIWalking.NEAREST_OPEN_CELLS + 1) * AIWalking.CELL));

	/** What the walk to the camp comes to at least, by the straight distances. */
	private static float leastWalk(final Camp camp, final float homeX, final float homeY) {
		float sum = 0;
		for (final CUnit member : camp.members) {
			sum += distance(homeX, homeY, spotX(member), spotY(member));
		}
		return leastWalk(sum / camp.members.size());
	}

	/** What a walk, or the mean of several, comes to at least by its (mean) straight distance. */
	static float leastWalk(final float straight) {
		return straight - WALK_SLACK;
	}

	private static List<CUnit> enemyBuildings(final AIController ai) {
		final List<CUnit> buildings = new ArrayList<>();
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (!unit.isDead() && unit.isBuilding() && ai.isOpponent(unit.getPlayerIndex())) {
				buildings.add(unit);
			}
		}
		return buildings;
	}

	private static boolean nearEnemyBase(final List<CUnit> buildings, final float x, final float y) {
		for (final CUnit unit : buildings) {
			if (distance(x, y, unit.getX(), unit.getY()) < 1500) {
				return true;
			}
		}
		return false;
	}

	static boolean creepsOnMap(final AIController ai) {
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (!unit.isDead() && ai.simulation.isNeutralAggressive(unit.getPlayerIndex())) {
				return true;
			}
		}
		return false;
	}

	static CUnit getEnemyBase(final AIController ai) {
		// Measured: asked in the run that started the search, with no wait between, there is no answer yet.
		if (ai.enemyBaseSearchTick == ai.simulation.getGameTurnTick()) {
			return null;
		}
		if ((ai.enemyBase == null) || ai.isGone(ai.enemyBase) || !ai.isOpponent(ai.enemyBase.getPlayerIndex())) {
			ai.enemyBase = findEnemyBase(ai, -1);
		}
		return ai.enemyBase;
	}

	/**
	 * Measured: the opponent's building nearest to our town, a town hall no better than any other; with none left,
	 * one of its units.
	 *
	 * @param onlyPlayer -1 for the nearest opponent
	 */
	static CUnit findEnemyBase(final AIController ai, final int onlyPlayer) {
		final AITown home = AITowns.getTown(ai, 0);
		final float[] start = ai.player.getStartLocation();
		final float hx = home == null ? start[0] : home.getX();
		final float hy = home == null ? start[1] : home.getY();
		CUnit best = null;
		float bestDistance = Float.MAX_VALUE;
		CUnit bestUnit = null;
		float bestUnitDistance = Float.MAX_VALUE;
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (unit.isDead() || !ai.isOpponent(unit.getPlayerIndex())
					|| ((onlyPlayer != -1) && (unit.getPlayerIndex() != onlyPlayer))) {
				continue;
			}
			final float d = distance(hx, hy, unit.getX(), unit.getY());
			if (unit.isBuilding()) {
				if (d < bestDistance) {
					bestDistance = d;
					best = unit;
				}
			}
			else if (!unit.isHidden() && (d < bestUnitDistance)) {
				bestUnitDistance = d;
				bestUnit = unit;
			}
		}
		return best != null ? best : bestUnit;
	}

	/**
	 * The town hall with the shortest walk from the attack captain's home, among those of opponents that have more than
	 * one. An opponent with a single hall has no expansion, wherever it stands.
	 */
	static CUnit getEnemyExpansion(final AIController ai) {
		final List<CUnit> halls = new ArrayList<>();
		final int[] owned = new int[ai.simulation.getGameData().getMaxPlayers()];
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (!unit.isDead() && unit.getClassifications().contains(CUnitClassification.TOWNHALL)
					&& ai.isOpponent(unit.getPlayerIndex())) {
				halls.add(unit);
				owned[unit.getPlayerIndex()]++;
			}
		}
		halls.removeIf((hall) -> owned[hall.getPlayerIndex()] < 2);
		if (halls.isEmpty()) {
			return null;
		}
		final float homeX = ai.attackCaptain.getHomeX();
		final float homeY = ai.attackCaptain.getHomeY();
		return nearestBuilding(halls, AIWalking.of(ai, homeX, homeY), homeX, homeY);
	}

	/** Half the footprint of a gold mine or a town hall, and two cells more for the ground beside it. */
	private static final int BUILDING_CELLS = 10;
	private static final float MOST_WALK = 5000 * AIWalking.CELL;
	private static final float BUILDING_WALK_SLACK = 1.5f * (AIWalking.HOME_SLACK
			+ ((AIWalking.HOME_OPEN_CELLS + BUILDING_CELLS + 1) * AIWalking.CELL));

	/**
	 * @return the gold mine or town hall with the shortest walk to the ground beside it, the first of equal ones, or
	 *         null when no way leads to any
	 */
	static CUnit nearestBuilding(final List<CUnit> buildings, final AIWalking walking, final float homeX,
			final float homeY) {
		final float[] bounds = new float[buildings.size()];
		for (int i = 0; i < bounds.length; i++) {
			bounds[i] = distance(homeX, homeY, buildings.get(i).getX(), buildings.get(i).getY()) - BUILDING_WALK_SLACK;
		}
		final int nearest = nearest(bounds, (index) -> {
			final CUnit building = buildings.get(index);
			final float walk = walking.distanceBeside(building.getX(), building.getY(), BUILDING_CELLS);
			return walk > MOST_WALK ? -1 : walk;
		});
		return nearest < 0 ? null : buildings.get(nearest);
	}

	/** The only buildings whose strength counts, and only those of an enemy. */
	private static final Map<War3ID, Integer> BUILDING_POWER = new HashMap<>();
	static {
		BUILDING_POWER.put(War3ID.fromString("hgtw"), 3);
		BUILDING_POWER.put(War3ID.fromString("hctw"), 3);
		BUILDING_POWER.put(War3ID.fromString("owtw"), 3);
		BUILDING_POWER.put(War3ID.fromString("etrp"), 3);
		BUILDING_POWER.put(War3ID.fromString("uzg1"), 3);
		BUILDING_POWER.put(War3ID.fromString("otrb"), 1);
		BUILDING_POWER.put(War3ID.fromString("unp1"), 4);
		BUILDING_POWER.put(War3ID.fromString("unp2"), 4);
	}

	/**
	 * Measured: the unit levels added up, a hero counting 4 + half its level, on either side.
	 */
	private static int power(final CUnit unit, final boolean opponent) {
		if (unit.isBuilding()) {
			return opponent ? BUILDING_POWER.getOrDefault(unit.getTypeId(), 0) : 0;
		}
		if (AIUnits.isWorkerType(unit)) {
			return 0;
		}
		final CAbilityHero heroData = unit.getHeroData();
		return heroData != null ? 4 + (heroData.getHeroLevel() / 2) : unit.getUnitType().getLevel();
	}

	/**
	 * Measured: zero for campaign and melee scripts alike, with the opponent's army unseen, in sight, beside our base,
	 * with a hero and with creeps around.
	 */
	static int getEnemyPower(final AIController ai) {
		return 0;
	}

	/**
	 * An opponent far weaker than we are is worth an all-out attack on its main building, as long as we and our allies
	 * outweigh all opponents together. Measured: only a building is ever the target; an opponent left with peasants
	 * alone gives none.
	 */
	static CUnit getMegaTarget(final AIController ai) {
		final int players = ai.simulation.getGameData().getMaxPlayers() - 4;
		final boolean[] opponents = new boolean[players];
		for (int i = 0; i < players; i++) {
			opponents[i] = ai.isOpponent(i);
		}
		// The script itself may play for a neutral player, whose index is past those of the others.
		final int[] powers = new int[ai.simulation.getGameData().getMaxPlayers()];
		for (final CUnit unit : ai.simulation.getUnits()) {
			final int owner = unit.getPlayerIndex();
			if (!unit.isDead()) {
				powers[owner] += power(unit, (owner < players) && opponents[owner]);
			}
		}
		final int ours = powers[ai.playerIndex];
		if (ours < 20) {
			return null;
		}
		int friends = ai.playerIndex < players ? 0 : ours;
		int enemies = 0;
		for (int i = 0; i < players; i++) {
			if (opponents[i]) {
				enemies += powers[i];
			}
			else if (!ai.isEnemyPlayer(i)) {
				friends += powers[i];
			}
		}
		if (enemies >= friends) {
			return null;
		}
		for (int i = 0; i < players; i++) {
			if (opponents[i] && ((powers[i] * 2) < ours)) {
				final CUnit main = mainBuilding(ai, i);
				if (main != null) {
					return main;
				}
			}
		}
		return null;
	}

	/** The player's town hall nearest its start location, or without a hall its haunted gold mine nearest to there. */
	private static CUnit mainBuilding(final AIController ai, final int owner) {
		final float[] start = ai.simulation.getPlayer(owner).getStartLocation();
		CUnit hall = null;
		float hallDistance = Float.MAX_VALUE;
		CUnit mine = null;
		float mineDistance = Float.MAX_VALUE;
		for (final CUnit unit : ai.simulation.getUnits()) {
			if ((unit.getPlayerIndex() != owner) || unit.isDead() || !unit.isBuilding()) {
				continue;
			}
			final float d = start == null ? 0 : distance(start[0], start[1], unit.getX(), unit.getY());
			if (unit.getClassifications().contains(CUnitClassification.TOWNHALL)) {
				if (d < hallDistance) {
					hallDistance = d;
					hall = unit;
				}
			}
			else if ((d < mineDistance) && (unit.getOverlayedGoldMineData() instanceof CAbilityBlightedGoldMine)) {
				mineDistance = d;
				mine = unit;
			}
		}
		return hall != null ? hall : mine;
	}

	static boolean isTowered(final AIController ai, final CUnit target) {
		if (target == null) {
			return false;
		}
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (!unit.isDead() && unit.isBuilding() && !unit.isConstructing()
					&& ai.isEnemyPlayer(unit.getPlayerIndex()) && !unit.getUnitType().getAttacks().isEmpty()
					&& (distance(unit.getX(), unit.getY(), target.getX(), target.getY()) < 1000)) {
				return true;
			}
		}
		return false;
	}
}
