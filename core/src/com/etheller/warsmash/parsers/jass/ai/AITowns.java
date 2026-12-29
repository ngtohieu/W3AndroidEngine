package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.AIUnits.distance;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/**
 * The computer player's towns: finding them around its gold mines and halls, what each one owns, and the next
 * expansion the scripts ask for.
 */
final class AITowns {
	private static final float TOWN_RADIUS = 1500f;
	private static final int EXPANSION_KEEP_TICKS = CTimer.wholeSteps(10);
	private static final int EXPANSION_LEAST_GOLD = 600;
	private static final float EXPANSION_RANGE = 20000f;
	private static final float EXPANSION_FOE_RADIUS = 1500f;
	/** A town hall or a haunted mine this near a gold mine makes it somebody's. */
	private static final float SETTLED_RADIUS = 1200f;

	private AITowns() {
	}

	static void initTowns(final AIController ai) {
		float[] start = ai.player.getStartLocation();
		// A map can found a player's first town away from its start location (and next to another player's mine);
		// the town is where its hall stands.
		final List<CUnit> units = ai.simulation.viewUnitsIncludingNew();
		final CUnit hall = findOwnHallNear(ai, units, start[0], start[1]);
		if (hall != null) {
			start = new float[] { hall.getX(), hall.getY() };
		}
		final CUnit mine = findGoldMineNear(units, start[0], start[1], 1600f);
		ai.towns.add(new AITown(0, start[0], start[1], mine));
		refreshTowns(ai, units);
		if (!ai.attackCaptain.isHomeSet()) {
			AIAttack.resetCaptainLocations(ai);
		}
	}

	private static CUnit findGoldMineNear(final List<CUnit> units, final float x, final float y, final float radius) {
		CUnit best = null;
		float bestDistance = radius;
		for (final CUnit unit : units) {
			if (!unit.isDead() && (unit.getGoldMineData() != null) && (unit.getOverlayedGoldMineData() == null)) {
				final float d = distance(x, y, unit.getX(), unit.getY());
				if (d < bestDistance) {
					bestDistance = d;
					best = unit;
				}
			}
		}
		return best;
	}

	private static CUnit findOwnHallNear(final AIController ai, final List<CUnit> units, final float x,
			final float y) {
		CUnit best = null;
		float bestDistance = Float.MAX_VALUE;
		for (final CUnit unit : units) {
			if (ai.isOurs(unit) && unit.isBuilding() && !unit.isDead()
					&& unit.getClassifications().contains(CUnitClassification.TOWNHALL)) {
				final float d = distance(x, y, unit.getX(), unit.getY());
				if (d < bestDistance) {
					bestDistance = d;
					best = unit;
				}
			}
		}
		return best;
	}

	private static CUnit findOverlayOn(final List<CUnit> overlays, final CUnit mine) {
		if (mine == null) {
			return null;
		}
		for (final CUnit unit : overlays) {
			if (!unit.isDead() && ((unit.getOverlayedGoldMineData().getParentGoldMineUnit() == mine)
							|| (distance(unit.getX(), unit.getY(), mine.getX(), mine.getY()) < 64))) {
				return unit;
			}
		}
		return null;
	}

	static void refreshTowns(final AIController ai) {
		refreshTowns(ai, ai.simulation.getUnits());
	}

	/** Also with the units made in this very step, which a script may have placed just before it asks. */
	static void refreshTownsNow(final AIController ai) {
		refreshTowns(ai, ai.simulation.viewUnitsIncludingNew());
	}

	private static void refreshTowns(final AIController ai, final List<CUnit> units) {
		// The few units the towns ask for, found in one pass over the match's units rather than two for each town.
		final List<CUnit> overlays = new ArrayList<>(0);
		final List<CUnit> halls = new ArrayList<>(0);
		for (final CUnit unit : units) {
			if (unit.getOverlayedGoldMineData() != null) {
				overlays.add(unit);
			}
			if (isHallOf(ai, unit)) {
				halls.add(unit);
			}
		}
		for (final AITown town : ai.towns) {
			CUnit mine = town.getMine();
			if ((mine == null) || ai.isGone(mine)) {
				mine = findGoldMineNear(units, town.getX(), town.getY(), town.getId() == 0 ? 1600f : 400f);
				town.setMine(mine);
			}
			town.setOverlay(findOverlayOn(overlays, mine));
			town.setHall(findHallNear(halls, town));
		}
		for (final CUnit unit : units) {
			if (!ai.isOurs(unit) || !unit.isBuilding()) {
				continue;
			}
			final boolean hall = unit.getClassifications().contains(CUnitClassification.TOWNHALL);
			final boolean overlay = unit.getOverlayedGoldMineData() != null;
			if ((!hall && !overlay) || (townOf(ai, unit.getX(), unit.getY()) != -1)) {
				continue;
			}
			final CUnit mine = overlay ? unit.getOverlayedGoldMineData().getParentGoldMineUnit()
					: findGoldMineNear(units, unit.getX(), unit.getY(), 1000f);
			if (mine == null) {
				continue;
			}
			final int id;
			if ((ai.pendingExpansion != null) && (ai.pendingExpansion.getMine() == mine)) {
				id = ai.pendingExpansion.getId();
				ai.pendingExpansion = null;
			}
			else {
				id = nextTownId(ai);
			}
			final AITown town = new AITown(id, mine.getX(), mine.getY(), mine);
			town.setOverlay(findOverlayOn(overlays, mine));
			town.setHall(findHallNear(halls, town));
			ai.towns.add(town);
		}
	}

	private static int nextTownId(final AIController ai) {
		int id = 0;
		for (final AITown town : ai.towns) {
			id = Math.max(id, town.getId() + 1);
		}
		if (ai.pendingExpansion != null) {
			id = Math.max(id, ai.pendingExpansion.getId() + 1);
		}
		return id;
	}

	private static boolean isHallOf(final AIController ai, final CUnit unit) {
		return ai.isOurs(unit) && unit.getClassifications().contains(CUnitClassification.TOWNHALL);
	}

	private static CUnit findHallNear(final List<CUnit> halls, final AITown town) {
		CUnit best = null;
		float bestDistance = 1100f;
		for (final CUnit unit : halls) {
			final float d = distance(town.getX(), town.getY(), unit.getX(), unit.getY());
			if (d < bestDistance) {
				bestDistance = d;
				best = unit;
			}
		}
		return best;
	}

	static AITown getTown(final AIController ai, final int id) {
		for (final AITown town : ai.towns) {
			if (town.getId() == id) {
				return town;
			}
		}
		return null;
	}

	static int townOf(final AIController ai, final float x, final float y) {
		int best = -1;
		float bestDistance = TOWN_RADIUS;
		for (final AITown town : ai.towns) {
			final float d = Math.min(distance(x, y, town.getX(), town.getY()),
					distance(x, y, town.getCenterX(), town.getCenterY()));
			if (d < bestDistance) {
				bestDistance = d;
				best = town.getId();
			}
		}
		return best;
	}

	static boolean ownsOverlay(final AIController ai, final AITown town) {
		return (town.getOverlay() != null) && (town.getOverlay().getPlayerIndex() == ai.playerIndex);
	}

	static boolean townHasMine(final AIController ai, final int id) {
		final AITown town = getTown(ai, id);
		if ((town == null) || (town.getMine() == null) || (town.getGold() <= 0)) {
			return false;
		}
		return (town.getOverlay() == null) || ownsOverlay(ai, town);
	}

	static boolean townHasHall(final AIController ai, final int id) {
		final AITown town = getTown(ai, id);
		return (town != null) && (town.getHall() != null) && !ai.isGone(town.getHall());
	}

	private static boolean isMineOwned(final AIController ai, final AITown town) {
		return (town.getMine() != null) && (town.getGold() > 0)
				&& (townHasHall(ai, town.getId()) || ownsOverlay(ai, town))
				&& ((town.getOverlay() == null) || ownsOverlay(ai, town));
	}

	static int getMinesOwned(final AIController ai) {
		int count = 0;
		for (final AITown town : ai.towns) {
			if (isMineOwned(ai, town)) {
				count++;
			}
		}
		return count;
	}

	static int getGoldOwned(final AIController ai) {
		int gold = 0;
		for (final AITown town : ai.towns) {
			if (isMineOwned(ai, town)) {
				gold += town.getGold();
			}
		}
		return gold;
	}

	static int townWithMine(final AIController ai) {
		int best = -1;
		for (final AITown town : ai.towns) {
			if (isMineOwned(ai, town) && ((best == -1) || (town.getId() < best))) {
				best = town.getId();
			}
		}
		return best;
	}

	static AITown townNeedingOverlay(final AIController ai) {
		for (final AITown town : ai.towns) {
			if ((town.getMine() != null) && (town.getOverlay() == null) && (town.getGold() > 0)) {
				return town;
			}
		}
		return null;
	}

	/** One pass over the units for everything the choice of an expansion looks at. */
	private static final class ExpansionScan {
		final List<CUnit> mines = new ArrayList<>();
		/** Town halls and haunted mines, of any player. */
		final List<CUnit> settlements = new ArrayList<>();
		final List<CUnit> opponents = new ArrayList<>();

		ExpansionScan(final AIController ai) {
			for (final CUnit unit : ai.simulation.getUnits()) {
				if (unit.isDead()) {
					continue;
				}
				// The mines of the map as it began; one a script makes later is not known.
				if ((unit.getGoldMineData() != null) && (unit.getOverlayedGoldMineData() == null)
						&& unit.isMadeBeforeStart()) {
					this.mines.add(unit);
				}
				if (unit.getClassifications().contains(CUnitClassification.TOWNHALL)
						|| (unit.getOverlayedGoldMineData() instanceof CAbilityBlightedGoldMine)) {
					this.settlements.add(unit);
				}
				if (ai.isEnemy(unit) && !ai.simulation.isNeutralPlayer(unit.getPlayerIndex())) {
					this.opponents.add(unit);
				}
			}
		}
	}

	/**
	 * The mine with the shortest walk from the town hall among those no unit of a hostile player stands by (creeps do
	 * not matter), else among those with such units, else the nearest of those no way leads to. The answer stands for a
	 * while, and as long as a worker is on its way to build there.
	 */
	static int getNextExpansion(final AIController ai) {
		final AITown last = ai.pendingExpansion;
		if ((last != null) && !ai.isGone(last.getMine()) && (AIConstruction.isBuilderOnTheWayTo(ai, last)
				|| (((ai.ticks - ai.expansionTick) < EXPANSION_KEEP_TICKS)
						&& (last.getMine().getGold() > EXPANSION_LEAST_GOLD)))) {
			return last.getId();
		}
		ai.pendingExpansion = null;
		final AITown home = getTown(ai, 0);
		if (home == null) {
			return -1;
		}
		final CUnit mine = chooseExpansion(ai, home.getCenterX(), home.getCenterY());
		if (mine == null) {
			return -1;
		}
		ai.expansionTick = ai.ticks;
		ai.pendingExpansion = (last != null) && (last.getMine() == mine) ? last
				: new AITown(nextTownId(ai), mine.getX(), mine.getY(), mine);
		return ai.pendingExpansion.getId();
	}

	private static CUnit chooseExpansion(final AIController ai, final float homeX, final float homeY) {
		final ExpansionScan scan = new ExpansionScan(ai);
		final List<CUnit> quiet = new ArrayList<>();
		final List<CUnit> watched = new ArrayList<>();
		for (final CUnit mine : scan.mines) {
			if (isExpansionAvailable(ai, mine, scan, homeX, homeY)) {
				(isAnyNear(scan.opponents, mine, EXPANSION_FOE_RADIUS) ? watched : quiet).add(mine);
			}
		}
		if (quiet.isEmpty() && watched.isEmpty()) {
			return null;
		}
		// The search from the captain's place in the town is made ahead (AIWalking.warm), one from the hall would not be.
		final AICaptain captain = ai.attackCaptain;
		final boolean captainInTown = captain.isHomeSet()
				&& (distance(homeX, homeY, captain.getHomeX(), captain.getHomeY()) < TOWN_RADIUS);
		final float fromX = captainInTown ? captain.getHomeX() : homeX;
		final float fromY = captainInTown ? captain.getHomeY() : homeY;
		final AIWalking walking = AIWalking.of(ai, fromX, fromY);
		CUnit best = AIMapKnowledge.nearestBuilding(quiet, walking, fromX, fromY);
		if (best == null) {
			best = AIMapKnowledge.nearestBuilding(watched, walking, fromX, fromY);
		}
		if (best != null) {
			return best;
		}
		float bestDistance = Float.MAX_VALUE;
		for (final CUnit mine : scan.mines) {
			if (quiet.contains(mine) || watched.contains(mine)) {
				final float d = distance(homeX, homeY, mine.getX(), mine.getY());
				if (d < bestDistance) {
					bestDistance = d;
					best = mine;
				}
			}
		}
		return best;
	}

	private static boolean isExpansionAvailable(final AIController ai, final CUnit mine, final ExpansionScan scan,
			final float homeX, final float homeY) {
		if ((mine.getGold() <= EXPANSION_LEAST_GOLD)
				|| (distance(homeX, homeY, mine.getX(), mine.getY()) > EXPANSION_RANGE)) {
			return false;
		}
		for (final AITown town : ai.towns) {
			if (town.getMine() == mine) {
				return false;
			}
		}
		return !isAnyNear(scan.settlements, mine, SETTLED_RADIUS);
	}

	private static boolean isAnyNear(final List<CUnit> units, final CUnit mine, final float radius) {
		for (final CUnit unit : units) {
			if (distance(unit.getX(), unit.getY(), mine.getX(), mine.getY()) < radius) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The first enemy by the mine of the next expansion, however strong, creeps included.
	 */
	static CUnit getExpansionFoe(final AIController ai) {
		if (getNextExpansion(ai) == -1) {
			return null;
		}
		final AITown town = ai.pendingExpansion;
		// The first in the order of a search of the place, not the oldest unit.
		final CUnit[] found = { null };
		ai.simulation.getWorldCollision().enumUnitsOrCorpsesInRect(new Rectangle(town.getX() - EXPANSION_FOE_RADIUS,
				town.getY() - EXPANSION_FOE_RADIUS, EXPANSION_FOE_RADIUS * 2, EXPANSION_FOE_RADIUS * 2), (unit) -> {
					if (!unit.isDead() && !unit.isHidden() && ai.isEnemy(unit) && !unit.isInvulnerable()
							&& (distance(town.getX(), town.getY(), unit.getX(),
									unit.getY()) <= EXPANSION_FOE_RADIUS)) {
						found[0] = unit;
						return true;
					}
					return false;
				});
		return found[0];
	}

	static CUnit getExpansionPeon(final AIController ai) {
		if (ai.pendingExpansion == null) {
			return null;
		}
		return AIConstruction.findBuilder(ai, null, ai.pendingExpansion.getX(), ai.pendingExpansion.getY(), -1, true);
	}

	static boolean setExpansion(final AIController ai, final CUnit peon, final int typeId) {
		final CUnitType type = ai.simulation.getUnitData().getUnitType(new War3ID(typeId));
		if ((ai.pendingExpansion == null) || (peon == null) || (type == null) || !ai.isOurs(peon)) {
			return false;
		}
		final AbilityPointTarget location = AIConstruction.findTownStructureLocation(ai, type, peon,
				ai.pendingExpansion);
		if (location == null) {
			return false;
		}
		return AIConstruction.orderBuild(ai, peon, type, location, ai.pendingExpansion.getId());
	}
}
