package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.AIUnits.canHarvestGold;
import static com.etheller.warsmash.parsers.jass.ai.AIUnits.canHarvestLumber;
import static com.etheller.warsmash.parsers.jass.ai.AIUnits.distance;
import static com.etheller.warsmash.parsers.jass.ai.AIUnits.isBuilding;
import static com.etheller.warsmash.parsers.jass.ai.AIUnits.isIdle;
import static com.etheller.warsmash.parsers.jass.ai.AIUnits.isWorkerType;
import static com.etheller.warsmash.parsers.jass.ai.AIUnits.minesFromOverlay;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityEntangleGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbstractCBehaviorRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

/**
 * The computer player's workers: the gold and lumber jobs the scripts ask for, per town, and the repairs.
 */
final class AIHarvest {
	static final int GOLD = 0;
	static final int WOOD = 1;
	private static final int TREE_CACHE_TICKS = CTimer.wholeSteps(20);
	/** The first tick with refreshed towns, see AIController.update. */
	private static final int FIRST_PASS_TICK = 5;
	private static final int SETTLE_TICKS = 5;
	private static final int LEFTOVER_RETRY_TICKS = CTimer.wholeSteps(30);
	private static final int LEFTOVER_STEP_TICKS = CTimer.wholeSteps(2);
	private static final int REPAIR_TICKS = CTimer.wholeSteps(2);
	private static final float REPAIR_MISSING_LIFE = 10f;
	private static final float REPAIR_MOVABLE_RANGE = 1500f;

	private AIHarvest() {
	}

	/**
	 * A call deals its workers out at once. It first counts the workers that did this job in the round before
	 * and still gather, which gives no order, and then takes others, newest first, whatever they gather; only one
	 * inside the mine is not taken for lumber. A worker no call counts any more goes on with what it does.
	 */
	static void harvest(final AIController ai, final int resource, final int town, final int peons) {
		ai.harvestPassPending = true;
		ai.harvestCallTick = ai.ticks;
		if (ai.harvestRequests.isEmpty()) {
			beginRound(ai);
		}
		final int[] call = { resource, town, Math.max(peons, 0) };
		keep(ai, call);
		// The mines and the units of the map are not known before the first look at the towns.
		if (ai.ticks >= FIRST_PASS_TICK) {
			deal(ai, call);
		}
	}

	/**
	 * A script that never clears its calls repeats them for ever, so the calls for one job are kept as one. Until the
	 * first look at the towns deals them their order counts and only equal ones in a row are; after it they only tell
	 * which jobs are asked for.
	 */
	private static void keep(final AIController ai, final int[] call) {
		final List<int[]> kept = ai.harvestRequests;
		final int first = ai.ticks >= FIRST_PASS_TICK ? 0 : Math.max(kept.size() - 1, 0);
		for (int i = kept.size() - 1; i >= first; i--) {
			final int[] same = kept.get(i);
			if ((same.length == call.length) && (same[0] == call[0]) && (same[1] == call[1])
					&& ((same[2] > 0) || (call[2] == 0))) {
				same[2] = (int) Math.min((long) same[2] + call[2], Integer.MAX_VALUE);
				return;
			}
		}
		kept.add(call);
	}

	/**
	 * The jobs of this round are in harvestJobs. Those of the round before stand at the head of harvestRequests, which a
	 * ClearHarvestAI empties: as a call for nobody with the worker's handle id behind it.
	 */
	private static void beginRound(final AIController ai) {
		for (final Map.Entry<CUnit, int[]> entry : ai.harvestJobs.entrySet()) {
			final int[] job = entry.getValue();
			ai.harvestRequests.add(new int[] { job[0], job[1], 0, entry.getKey().getHandleId() });
		}
		ai.harvestJobs.clear();
	}

	private static void deal(final AIController ai, final int[] call) {
		final int resource = call[0];
		final int town = call[1];
		int wanted = call[2];
		final AITown aiTown = AITowns.getTown(ai, town);
		if ((wanted == 0) || (aiTown == null) || ((resource == GOLD) && !AITowns.townHasMine(ai, town))) {
			return;
		}
		final List<CUnit> workers = new ArrayList<>();
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (!ai.harvestJobs.containsKey(unit) && canBeDealt(ai, unit)
					&& (resource == WOOD ? canHarvestLumber(unit) : canMine(unit, aiTown))) {
				workers.add(unit);
			}
		}
		if (workers.isEmpty()) {
			return;
		}
		workers.sort(AIHarvest::newestFirst);
		final Map<Integer, int[]> lastJobs = new HashMap<>();
		for (final int[] request : ai.harvestRequests) {
			if (request.length <= 3) {
				break;
			}
			lastJobs.put(request[3], request);
		}
		for (final CUnit worker : workers) {
			if (wanted == 0) {
				return;
			}
			if (!isGathering(ai, worker)) {
				continue;
			}
			final int[] last = lastJobs.get(worker.getHandleId());
			final int home = last != null ? last[1] : AITowns.townOf(ai, worker.getX(), worker.getY());
			if ((home == town) && (((last != null) && (last[0] == resource))
					|| ((resource == WOOD) && carriesLumber(worker)))) {
				ai.harvestJobs.put(worker, new int[] { resource, town });
				wanted--;
			}
		}
		for (final CUnit worker : workers) {
			if (wanted == 0) {
				return;
			}
			if (ai.harvestJobs.containsKey(worker)
					|| (!isGathering(ai, worker) && (worker.isHidden() || !isFree(worker)))
					|| ((resource == WOOD) && isInMine(worker))) {
				continue;
			}
			ai.harvestJobs.put(worker, new int[] { resource, town });
			wanted--;
			ai.attackCaptain.removeMember(worker);
			ai.defenseCaptain.removeMember(worker);
			if ((resource == GOLD) && isGathering(ai, worker) && worksAtMine(worker, aiTown)) {
				continue;
			}
			if (isGathering(ai, worker) && isCarrying(worker)) {
				stop(ai, worker);
			}
			else {
				send(ai, worker, resource, town);
			}
		}
	}

	/** Measured: here those made while the map was loading are taken newest first too, unlike in a unit group. */
	private static int newestFirst(final CUnit a, final CUnit b) {
		if (a.isMadeBeforeStart() != b.isMadeBeforeStart()) {
			return a.isMadeBeforeStart() ? 1 : -1;
		}
		return a.isMadeBeforeStart() ? Integer.compare(b.getStartCreationIndex(), a.getStartCreationIndex())
				: CUnit.compareCreation(b, a);
	}

	/**
	 * Measured: a worker taken off its work with a load gets this order, counts for the new job and stands idle until a
	 * call of a later round sends it.
	 */
	private static void stop(final AIController ai, final CUnit worker) {
		final COrderNoTarget order = new COrderNoTarget(ai.playerIndex, 0, OrderIds._returnresources, false);
		worker.fireOrderEvents(ai.simulation, order);
		worker.order(ai.simulation, order, false);
	}

	private static void send(final AIController ai, final CUnit worker, final int resource, final int town) {
		final CUnit mine = mineHolding(ai, worker);
		if (mine != null) {
			if ((resource == GOLD) && (mine == AITowns.getTown(ai, town).getOverlay())) {
				return;
			}
			// It comes out on the next step and is sent off from there.
			mine.order(ai.simulation, OrderIds.unload, worker);
		}
		ai.harvestUnsent.add(worker);
		if (mine == null) {
			orderHarvest(ai, worker, resource, town);
		}
	}

	/**
	 * Units of the attack group that are no workers, like Ghouls, are left with it.
	 */
	private static boolean canBeDealt(final AIController ai, final CUnit unit) {
		return ai.isOurs(unit) && (canHarvestGold(unit) || canHarvestLumber(unit)) && !unit.isGuardPositionRemoved()
				&& !ai.isBuildJobWorker(unit) && (isWorkerType(unit) || !ai.attackCaptain.isMember(unit));
	}

	private static boolean canDo(final AIController ai, final CUnit worker, final int resource, final int town) {
		if (resource == WOOD) {
			return canHarvestLumber(worker);
		}
		return AITowns.townHasMine(ai, town) && canMine(worker, AITowns.getTown(ai, town));
	}

	/**
	 * @param town one with a mine we can use
	 */
	private static boolean canMine(final CUnit worker, final AITown town) {
		return canHarvestGold(worker) && (minesFromOverlay(worker) == (town.getOverlay() != null));
	}

	/**
	 * On its way to a resource, at it (also inside the mine) or bringing it home.
	 */
	private static boolean isGathering(final AIController ai, final CUnit worker) {
		if (mineHolding(ai, worker) != null) {
			return true;
		}
		if (isIdle(worker)) {
			return false;
		}
		final COrder order = worker.getCurrentOrder();
		return isGatherOrder(worker.getCurrentBehavior().getHighlightOrderId())
				|| ((order != null) && isGatherOrder(order.getOrderId()));
	}

	private static boolean isGatherOrder(final int orderId) {
		return (orderId == OrderIds.harvest) || (orderId == OrderIds.returnresources)
				|| (orderId == OrderIds.acolyteharvest) || (orderId == OrderIds.wispharvest);
	}

	/**
	 * @return the entangled mine the Wisp is in, or null
	 */
	private static CUnit mineHolding(final AIController ai, final CUnit worker) {
		if (!worker.isLoaded()) {
			return null;
		}
		for (final AITown town : ai.towns) {
			final CUnit overlay = town.getOverlay();
			if ((overlay != null) && (overlay.getCargoData() != null) && overlay.getCargoData().contains(worker)) {
				return overlay;
			}
		}
		return null;
	}

	/** Inside a gold mine it mines with its own hands, not one it is loaded into. */
	private static boolean isInMine(final CUnit worker) {
		return worker.isHidden() && !isIdle(worker) && (worker.getFirstAbilityOfType(CAbilityHarvest.class) != null);
	}

	private static boolean isCarrying(final CUnit worker) {
		final CAbilityHarvest harvest = worker.getFirstAbilityOfType(CAbilityHarvest.class);
		return (harvest != null) && (harvest.getCarriedResourceAmount() > 0);
	}

	/**
	 * On its rounds between this town's mine and the hall: on the way, waiting, inside or bringing gold home. Measured:
	 * the calls for gold and lumber a script repeats leave it at that.
	 */
	private static boolean worksAtMine(final CUnit worker, final AITown town) {
		final CAbilityHarvest harvest = worker.getFirstAbilityOfType(CAbilityHarvest.class);
		return (harvest != null) && (town.getMine() != null) && (harvest.getLastHarvestTarget() == town.getMine())
				&& !harvest.isCycleForgotten() && !carriesLumber(worker);
	}

	private static boolean carriesLumber(final CUnit worker) {
		final CAbilityHarvest harvest = worker.getFirstAbilityOfType(CAbilityHarvest.class);
		return isCarrying(worker) && (harvest.getCarriedResourceType() == ResourceType.LUMBER);
	}

	/**
	 * Measured: idle workers no call asked for mine gold, but a Wisp goes to the trees.
	 */
	static void assignHarvesters(final AIController ai) {
		if (ai.ticks == FIRST_PASS_TICK) {
			for (final int[] call : ai.harvestRequests) {
				deal(ai, call);
			}
		}
		final List<CUnit> workers = new ArrayList<>();
		int withJob = 0;
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (ai.isOurs(unit) && !unit.isGuardPositionRemoved() && !ai.isBuildJobWorker(unit)
					&& !ai.attackCaptain.isMember(unit) && (canHarvestGold(unit) || canHarvestLumber(unit))) {
				workers.add(unit);
				if (ai.harvestJobs.containsKey(unit)) {
					withJob++;
				}
			}
		}
		entangleWantedMines(ai, workers);
		// A script sets its requests over several calls that may run in different ticks.
		final boolean settled = ai.harvestPassPending && ((ai.ticks - ai.harvestCallTick) >= SETTLE_TICKS);
		if (settled && ai.harvestRequests.isEmpty()) {
			beginRound(ai);
		}
		if (withJob != ai.harvestJobs.size()) {
			ai.harvestJobs.keySet().retainAll(new HashSet<>(workers));
		}
		if (!ai.harvestUnsent.isEmpty()) {
			ai.harvestUnsent.retainAll(ai.harvestJobs.keySet());
		}
		if (!ai.harvestLeftoverWisps.isEmpty()) {
			ai.harvestLeftoverWisps.keySet().retainAll(workers);
		}
		if (settled) {
			ai.harvestPassPending = false;
			for (final CUnit worker : workers) {
				if (!ai.harvestJobs.containsKey(worker) && !worker.isHidden() && isFree(worker)
						&& isWorkerType(worker)) {
					final int town = canDo(ai, worker, GOLD, 0) ? 0 : Math.max(AITowns.townWithMine(ai), 0);
					// Measured: a leftover Wisp does not enter the Entangled Mine, it goes to the trees.
					if (isWisp(worker)) {
						if (canDo(ai, worker, WOOD, town)) {
							ai.harvestLeftoverWisps.put(worker, new int[] { ai.ticks, 0, ai.ticks });
							orderHarvest(ai, worker, WOOD, town);
						}
					}
					else if (canDo(ai, worker, GOLD, town)) {
						orderHarvest(ai, worker, GOLD, town);
					}
				}
			}
		}
		// Orders the town cannot carry out yet (no trees or mine known) are given again until the worker sets off.
		for (final Iterator<CUnit> iterator = ai.harvestUnsent.iterator(); iterator.hasNext();) {
			final CUnit worker = iterator.next();
			final int[] job = ai.harvestJobs.get(worker);
			if ((!isIdle(worker) && !worker.isLoaded()) || (job == null)) {
				iterator.remove();
			}
			else if (!worker.isHidden()) {
				orderHarvest(ai, worker, job[0], job[1]);
			}
		}
		// A Wisp whose tree turned out unreachable stands idle after its retargets; it is sent on to the next trees for
		// a while.
		for (final Iterator<Map.Entry<CUnit, int[]>> iterator = ai.harvestLeftoverWisps.entrySet()
				.iterator(); iterator.hasNext();) {
			final Map.Entry<CUnit, int[]> entry = iterator.next();
			if ((ai.ticks - entry.getValue()[0]) > LEFTOVER_RETRY_TICKS) {
				iterator.remove();
			}
			else if (isIdle(entry.getKey()) && !entry.getKey().isHidden()
					&& ((ai.ticks - entry.getValue()[2]) >= LEFTOVER_STEP_TICKS)) {
				entry.getValue()[2] = ai.ticks;
				orderHarvest(ai, entry.getKey(), WOOD, Math.max(AITowns.townWithMine(ai), 0), ++entry.getValue()[1]);
			}
		}
		if ((ai.ticks % REPAIR_TICKS) == FIRST_PASS_TICK) {
			workers.removeIf((worker) -> AIUnits.getRepairAbility(worker) == null);
			finishBuilding(ai, workers);
			assignRepair(ai, workers);
		}
	}

	/**
	 * Gold asked for at a mine not entangled yet: the Tree of Life by it is told to, until it can.
	 */
	private static void entangleWantedMines(final AIController ai, final List<CUnit> workers) {
		for (final int[] call : ai.harvestRequests) {
			if ((call[0] != GOLD) || (call[2] == 0)) {
				continue;
			}
			final AITown town = AITowns.getTown(ai, call[1]);
			if ((town == null) || (town.getMine() == null) || (town.getGold() <= 0) || (town.getOverlay() != null)) {
				continue;
			}
			for (final CUnit worker : workers) {
				if (isWisp(worker)) {
					entangle(ai, town);
					break;
				}
			}
		}
	}

	/**
	 * Idle, or a worker busy with something other than gathering, like the walk of a freshly made one.
	 */
	private static boolean isFree(final CUnit worker) {
		return isIdle(worker) || (isWorkerType(worker) && (currentResource(worker) == -1) && !isBuilding(worker)
				&& !(worker.getCurrentBehavior() instanceof CBehaviorHarvest)
				&& !(worker.getCurrentBehavior() instanceof CBehaviorReturnResources));
	}

	private static int currentResource(final CUnit worker) {
		final CAbilityHarvest harvest = worker.getFirstAbilityOfType(CAbilityHarvest.class);
		if (harvest == null) {
			return -1;
		}
		final CWidget target = harvest.getLastHarvestTarget();
		if (target instanceof CDestructable) {
			return WOOD;
		}
		return target instanceof CUnit ? GOLD : -1;
	}

	private static void orderHarvest(final AIController ai, final CUnit worker, final int resource,
			final int townId) {
		orderHarvest(ai, worker, resource, townId, 0);
	}

	private static void orderHarvest(final AIController ai, final CUnit worker, final int resource, final int townId,
			final int skipTrees) {
		final AITown town = AITowns.getTown(ai, townId);
		if ((town == null) || isStuckWithLoad(ai, worker, resource)) {
			return;
		}
		if (resource == GOLD) {
			if (minesFromOverlay(worker)) {
				if (AITowns.ownsOverlay(ai, town)) {
					orderHarvestTarget(ai, worker, town.getOverlay());
				}
			}
			else if (town.getMine() != null) {
				orderHarvestTarget(ai, worker, town.getMine());
			}
			return;
		}
		final List<CDestructable> trees = getTrees(ai, town);
		int tries = 0;
		int skipped = 0;
		for (final Iterator<CDestructable> iterator = trees.iterator(); iterator.hasNext() && (tries < 6);) {
			final CDestructable tree = iterator.next();
			if (tree.isDead()) {
				iterator.remove();
				continue;
			}
			if (skipped < skipTrees) {
				skipped++;
				continue;
			}
			tries++;
			if (orderHarvestTarget(ai, worker, tree)) {
				return;
			}
		}
	}

	/**
	 * It has to bring its load home before it can gather this, and no building takes the load: the order would end as
	 * soon as it is at the tree or the mine, and be given again for ever.
	 */
	private static boolean isStuckWithLoad(final AIController ai, final CUnit worker, final int resource) {
		final CAbilityHarvest harvest = worker.getFirstAbilityOfType(CAbilityHarvest.class);
		if ((harvest == null) || (harvest.getCarriedResourceAmount() <= 0)) {
			return false;
		}
		final boolean full = resource == GOLD ? harvest.getCarriedResourceType() == ResourceType.GOLD
				: (harvest.getCarriedResourceType() == ResourceType.LUMBER)
						&& (harvest.getCarriedResourceAmount() >= harvest.getLumberCapacity());
		return full && (harvest.getBehaviorReturnResources().findNearestDropoffPoint(ai.simulation) == null);
	}

	private static boolean isWisp(final CUnit worker) {
		return worker.getFirstAbilityOfType(CAbilityWispHarvest.class) != null;
	}

	/**
	 * An idle worker that carries a load takes the order as well: gold is lost at the first chop. Only where the target is
	 * refused does it bring the load home first and go on to the target from there.
	 */
	private static boolean orderHarvestTarget(final AIController ai, final CUnit worker, final CWidget target) {
		if (worker.order(ai.simulation, OrderIds.harvest, target)) {
			return true;
		}
		final CAbilityHarvest harvest = worker.getFirstAbilityOfType(CAbilityHarvest.class);
		if ((harvest == null) || (harvest.getCarriedResourceAmount() <= 0)) {
			return false;
		}
		harvest.setLastHarvestTarget(target);
		return worker.order(ai.simulation, OrderIds.returnresources, null);
	}

	private static void entangle(final AIController ai, final AITown town) {
		final int entangleOrder = OrderIdUtils.getOrderId("entangleinstant");
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (ai.isOurs(unit) && AIUnits.isReady(unit)
					&& unit.getClassifications().contains(CUnitClassification.TOWNHALL)
					&& (distance(unit.getX(), unit.getY(), town.getMine().getX(), town.getMine().getY()) < 1200)
					&& !wouldWalk(unit, town.getMine())) {
				unit.order(ai.simulation, entangleOrder, town.getMine());
				return;
			}
		}
	}

	/** The computer's halls stay where they stand; only a player sends one to a mine out of its reach. */
	private static boolean wouldWalk(final CUnit hall, final CUnit mine) {
		final CAbilityEntangleGoldMine entangle = hall.getFirstAbilityOfType(CAbilityEntangleGoldMine.class);
		return hall.isUprooted() || ((entangle != null) && entangle.uprootsFor(hall, mine));
	}

	private static List<CDestructable> getTrees(final AIController ai, final AITown town) {
		final Integer cachedTick = ai.townTreesTick.get(town.getId());
		List<CDestructable> trees = ai.townTrees.get(town.getId());
		if ((trees == null) || (cachedTick == null) || ((ai.ticks - cachedTick) > TREE_CACHE_TICKS)
				|| trees.isEmpty()) {
			trees = new ArrayList<>();
			final float cx = town.getCenterX();
			final float cy = town.getCenterY();
			for (final CDestructable destructable : ai.simulation.getDestructables()) {
				if (!destructable.isDead() && destructable.getDestType().getTargetedAs().contains(CTargetType.TREE)
						&& (distance(cx, cy, destructable.getX(), destructable.getY()) < 2500)) {
					trees.add(destructable);
				}
			}
			trees.sort((a, b) -> Float.compare(distance(cx, cy, a.getX(), a.getY()),
					distance(cx, cy, b.getX(), b.getY())));
			ai.townTrees.put(town.getId(), trees);
			ai.townTreesTick.put(town.getId(), ai.ticks);
		}
		return trees;
	}

	/**
	 * A building whose builder is gone gets one idle worker to go on with it. The buildings that build themselves are
	 * never without a builder.
	 */
	private static void finishBuilding(final AIController ai, final List<CUnit> workers) {
		CUnit idle = null;
		for (final CUnit worker : workers) {
			if (isIdle(worker) && !worker.isHidden() && ((idle == null) || UnitGroup.precedes(worker, idle))) {
				idle = worker;
			}
		}
		if (idle == null) {
			return;
		}
		final int repair = AIUnits.getRepairAbility(idle).getBaseOrderId();
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (ai.isOurs(unit) && unit.isConstructing() && !unit.isUpgrading() && unit.isConstructingPaused()
					&& (unit.getWorker() == null) && idle.order(ai.simulation, repair, unit)) {
				return;
			}
		}
	}

	/**
	 * One worker at a time mends what has the least life left: buildings anywhere, and with SetPeonsRepair also
	 * machines near the worker.
	 */
	private static void assignRepair(final AIController ai, final List<CUnit> workers) {
		if (workers.isEmpty()) {
			return;
		}
		for (final CUnit worker : workers) {
			if (isRepairing(worker)) {
				return;
			}
		}
		final CUnit anyWorker = workers.get(0);
		final Set<CTargetType> repairable = AIUnits.getRepairAbility(anyWorker).getTargetsAllowed();
		final List<CUnit> damaged = new ArrayList<>();
		for (final CUnit unit : ai.simulation.getUnits()) {
			if (ai.isOurs(unit) && ((unit.getMaxLife() - unit.getLife()) > REPAIR_MISSING_LIFE)
					&& (unit.isBuilding() || ai.peonsRepair) && !unit.isConstructing() && !unit.isHidden()
					&& unit.canBeTargetedBy(ai.simulation, anyWorker, repairable)) {
				damaged.add(unit);
			}
		}
		damaged.sort((a, b) -> Float.compare(a.getLife(), b.getLife()));
		for (final CUnit unit : damaged) {
			final CUnit worker = repairWorkerFor(ai, workers, unit);
			if ((worker != null)
					&& worker.order(ai.simulation, AIUnits.getRepairAbility(worker).getBaseOrderId(), unit)) {
				return;
			}
		}
	}

	private static boolean isRepairing(final CUnit worker) {
		if (!(worker.getCurrentBehavior() instanceof AbstractCBehaviorRepair)) {
			return false;
		}
		final AbilityTarget target = ((AbstractCBehaviorRepair) worker.getCurrentBehavior()).getTarget();
		return (target instanceof CUnit) && !((CUnit) target).isConstructing();
	}

	/** The nearest one that is idle or gathers lumber; where there is none (Acolytes), the nearest that mines gold. */
	private static CUnit repairWorkerFor(final AIController ai, final List<CUnit> workers, final CUnit unit) {
		final CUnit worker = nearestRepairer(ai, workers, unit, false);
		return worker != null ? worker : nearestRepairer(ai, workers, unit, true);
	}

	private static CUnit nearestRepairer(final AIController ai, final List<CUnit> workers, final CUnit unit,
			final boolean miners) {
		CUnit best = null;
		float bestDistance = unit.isBuilding() ? Float.MAX_VALUE : REPAIR_MOVABLE_RANGE;
		for (final CUnit worker : workers) {
			if (worker.isHidden() || worker.isLoaded()) {
				continue;
			}
			if (!isIdle(worker)) {
				final int[] job = ai.harvestJobs.get(worker);
				if (!isGathering(ai, worker) || (((job == null) || (job[0] == GOLD)) != miners)) {
					continue;
				}
			}
			final float d = distance(worker.getX(), worker.getY(), unit.getX(), unit.getY());
			if (d < bestDistance) {
				bestDistance = d;
				best = worker;
			}
		}
		return best;
	}
}
