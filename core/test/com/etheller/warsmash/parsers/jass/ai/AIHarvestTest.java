package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityAcolyteHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

/** How the computer player deals its workers out to gold and lumber. */
class AIHarvestTest {
	private static final int GOLD = AIHarvest.GOLD;
	private static final int WOOD = AIHarvest.WOOD;
	private static final int US = 1;

	/** Takes every order at once and remembers it. */
	private static final class Worker extends CUnit {
		private List<String> orders;
		private boolean aboard;
		private CBehavior gathering;
		private CBehavior behavior;

		Worker() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public boolean isGuardPositionRemoved() {
			return false;
		}

		@Override
		public boolean isLoaded() {
			return this.aboard;
		}

		@Override
		public CBehavior getCurrentBehavior() {
			return this.behavior;
		}

		@Override
		public COrder getCurrentOrder() {
			return null;
		}

		@Override
		public void fireOrderEvents(final CSimulation game, final COrderNoTarget order) {
		}

		@Override
		public void order(final CSimulation game, final COrder order, final boolean queue) {
			order(game, order.getOrderId(), null);
		}

		@Override
		public boolean order(final CSimulation simulation, final int orderId, final AbilityTarget target) {
			if (orderId == OrderIds.harvest) {
				if (this.aboard) {
					return false;
				}
				this.orders.add(target instanceof CUnit ? "gold" : "wood");
				final CAbilityHarvest harvest = getFirstAbilityOfType(CAbilityHarvest.class);
				if (harvest != null) {
					harvest.setLastHarvestTarget((CWidget) target);
				}
				this.behavior = this.gathering;
			}
			else {
				this.orders.add("order " + orderId);
				this.behavior = null;
			}
			return true;
		}
	}

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final AIController ai = TestObjects.allocate(AIController.class);
	private final List<CUnit> units = new ArrayList<>();
	private final List<CDestructable> trees = new ArrayList<>();
	private CUnit mine;

	@BeforeEach
	void makeTown() {
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "destructables", this.trees);
		TestObjects.set(this.ai, "simulation", this.game);
		TestObjects.set(this.ai, "playerIndex", US);
		TestObjects.set(this.ai, "attackCaptain", new AICaptain());
		TestObjects.set(this.ai, "defenseCaptain", new AICaptain());
		for (final String list : Arrays.asList("towns", "buildJobs", "harvestRequests")) {
			TestObjects.set(this.ai, list, new ArrayList<>());
		}
		TestObjects.set(this.ai, "harvestJobs", new LinkedHashMap<>());
		TestObjects.set(this.ai, "harvestLeftoverWisps", new LinkedHashMap<>());
		TestObjects.set(this.ai, "harvestUnsent", new LinkedHashSet<>());
		TestObjects.set(this.ai, "townTrees", new HashMap<>());
		TestObjects.set(this.ai, "townTreesTick", new HashMap<>());
		this.ai.ticks = 100;
		final CDestructableType treeType = TestObjects.allocate(CDestructableType.class);
		TestObjects.set(treeType, "targetedAs", EnumSet.of(CTargetType.TREE));
		final CDestructable tree = TestObjects.allocate(CDestructable.class);
		TestObjects.set(tree, "destType", treeType);
		TestObjects.set(tree, "life", 50f);
		this.trees.add(tree);
		this.mine = mine(0);
		this.ai.towns.add(new AITown(0, 0, 0, this.mine));
	}

	private static CUnit mine(final float x) {
		final CUnit mine = TestObjects.allocate(CUnit.class);
		final CAbilityGoldMine gold = TestObjects.allocate(CAbilityGoldMine.class);
		gold.setGold(10000);
		TestObjects.set(mine, "abilities", new ArrayList<CAbility>(Arrays.asList(gold)));
		TestObjects.set(mine, "life", 100f);
		TestObjects.set(mine, "x", x);
		return mine;
	}

	private void expandTo(final float x) {
		this.ai.towns.add(new AITown(1, x, 0, mine(x)));
	}

	private Worker worker(final Class<? extends CAbility> gathers, final CUnitClassification... classes) {
		final Worker worker = TestObjects.allocate(Worker.class);
		worker.orders = new ArrayList<>();
		final CBehaviorHarvest behavior = TestObjects.allocate(CBehaviorHarvest.class);
		worker.gathering = behavior;
		final CAbility ability = TestObjects.allocate(gathers);
		if (ability instanceof CAbilityHarvest) {
			TestObjects.set(ability, "goldCapacity", 10);
			TestObjects.set(ability, "lumberCapacity", 10);
		}
		TestObjects.set(worker, "abilities", new ArrayList<CAbility>(Arrays.asList(ability)));
		final EnumSet<CUnitClassification> classifications = EnumSet.noneOf(CUnitClassification.class);
		classifications.addAll(Arrays.asList(classes));
		TestObjects.set(worker, "classifications", classifications);
		TestObjects.set(worker, "life", 100f);
		TestObjects.set(worker, "playerIndex", US);
		TestObjects.set(worker, "handleId", 1000 + this.units.size());
		this.units.add(worker);
		return worker;
	}

	private Worker worker() {
		return worker(CAbilityHarvest.class, CUnitClassification.PEON);
	}

	/** The oldest first, each made later than the one before. */
	private Worker[] workers(final int count) {
		final Worker[] workers = new Worker[count];
		for (int i = 0; i < count; i++) {
			workers[i] = worker();
		}
		return workers;
	}

	/** Each call as resource, town, number. */
	private void round(final int[]... calls) {
		this.ai.clearHarvestAI();
		calls(calls);
	}

	private void calls(final int[]... calls) {
		for (final int[] call : calls) {
			if (call[0] == GOLD) {
				this.ai.harvestGold(call[1], call[2]);
			}
			else {
				this.ai.harvestWood(call[1], call[2]);
			}
		}
		this.ai.ticks += 20;
		AIHarvest.assignHarvesters(this.ai);
	}

	private Worker[] miners(final int count) {
		final Worker[] workers = workers(count);
		round(gold(0, count));
		for (final Worker worker : workers) {
			assertEquals(Arrays.asList("gold"), worker.orders);
			worker.orders.clear();
		}
		return workers;
	}

	private static int[] gold(final int town, final int peons) {
		return new int[] { GOLD, town, peons };
	}

	private static int[] wood(final int town, final int peons) {
		return new int[] { WOOD, town, peons };
	}

	/** What each worker was told since, the oldest first: "-" for nothing. */
	private static String told(final Worker... workers) {
		final StringBuilder told = new StringBuilder();
		for (final Worker worker : workers) {
			told.append(told.length() == 0 ? "" : " ")
					.append(worker.orders.isEmpty() ? "-" : String.join("+", worker.orders));
			worker.orders.clear();
		}
		return told.toString();
	}

	private static void load(final Worker worker, final ResourceType type) {
		worker.getFirstAbilityOfType(CAbilityHarvest.class).setCarriedResources(type, 5);
	}

	@Test
	void theSameNumberAgainOrdersNobody() {
		final Worker[] workers = miners(5);
		round(gold(0, 5));
		assertEquals("- - - - -", told(workers));
	}

	@Test
	void theOldestGoToTheOtherResource() {
		final Worker[] workers = miners(5);
		round(gold(0, 3), wood(0, 2));
		assertEquals("wood wood - - -", told(workers));
	}

	@Test
	void aWorkerTakenWithALoadIsStoppedAndSentByALaterRound() {
		final Worker[] workers = miners(5);
		load(workers[0], ResourceType.GOLD);
		round(gold(0, 3), wood(0, 2));
		assertEquals("order 852660 wood - - -", told(workers));
		assertEquals(5, this.ai.harvestJobs.size(), "the one stopped counts for wood");
		for (int i = 0; i < 30; i++) {
			this.ai.ticks += 20;
			AIHarvest.assignHarvesters(this.ai);
		}
		calls(gold(0, 1));
		assertEquals("- - - - -", told(workers), "it stands there without a new round");
		round(gold(0, 3), wood(0, 2));
		assertEquals("wood - - - -", told(workers));
	}

	@Test
	void aLumberCarrierDoesNotWalkToTheMineWithItsLoad() {
		final Worker[] workers = workers(3);
		round(wood(0, 3));
		told(workers);
		load(workers[2], ResourceType.LUMBER);
		round(gold(0, 2), wood(0, 1));
		assertEquals("- gold order 852660", told(workers));
	}

	/** Three made after the start of the game, and five while the map was loading. */
	@Test
	void workersFromTheStartAreTakenNewestFirstToo() {
		final Worker[] workers = workers(8);
		final int[] lastOfType = { 4 };
		for (int i = 0; i < 5; i++) {
			workers[i].setStartCreation(i, lastOfType);
		}
		round(gold(0, 5), wood(0, 3));
		assertEquals("wood wood wood gold gold gold gold gold", told(workers));
	}

	@Test
	void theFirstRoundsOfFiveWorkersFromTheStart() {
		final Worker[] workers = workers(5);
		final int[] lastOfType = { 4 };
		for (int i = 0; i < 5; i++) {
			workers[i].setStartCreation(i, lastOfType);
		}
		round();
		assertEquals("gold gold gold gold gold", told(workers), "nobody asked for them, so they mine");
		load(workers[2], ResourceType.GOLD);
		TestObjects.set(workers[1], "hidden", true);
		round(wood(0, 1), gold(0, 2), wood(0, 5));
		assertEquals("wood - - - wood", told(workers), "two mine already, one of them with a load");
		TestObjects.set(workers[1], "hidden", false);
		load(workers[0], ResourceType.LUMBER);
		round(wood(0, 1), gold(0, 4), wood(0, 9));
		assertEquals("order 852660 - - - -", told(workers));
	}

	@Test
	void anotherWorkerGoesToWoodForTheOneInsideTheMine() {
		final Worker[] workers = miners(5);
		TestObjects.set(workers[4], "hidden", true);
		load(workers[3], ResourceType.GOLD);
		round(wood(0, 2), gold(0, 3));
		assertEquals("- - wood order 852660 -", told(workers));
		assertEquals(5, this.ai.harvestJobs.size(), "the one inside counts for gold");
	}

	@Test
	void aWorkerThatMinesWithoutAJobKeepsItsRoundWithTheGold() {
		final Worker[] workers = miners(4);
		round();
		round();
		told(workers);
		load(workers[0], ResourceType.GOLD);
		TestObjects.set(workers[1], "hidden", true);
		load(workers[3], ResourceType.LUMBER);
		calls(gold(0, 4));
		calls(gold(0, 4), wood(0, 1));
		assertEquals("- - - order 852660", told(workers));
		assertEquals(4, this.ai.harvestJobs.size());
	}

	@Test
	void aWorkerOfAnotherMineIsStillSentToThisOne() {
		expandTo(5000);
		final Worker[] workers = miners(2);
		round();
		round();
		told(workers);
		load(workers[0], ResourceType.GOLD);
		round(gold(1, 2));
		assertEquals("order 852660 gold", told(workers));
	}

	@Test
	void anIdleWorkerWithGoldIsStillSentToWood() {
		final Worker[] workers = miners(1);
		load(workers[0], ResourceType.GOLD);
		workers[0].behavior = null;
		round(wood(0, 1));
		assertEquals("wood", told(workers));
	}

	@Test
	void aLoweredNumberOrdersNobody() {
		final Worker[] workers = miners(5);
		round(gold(0, 3));
		assertEquals("- - - - -", told(workers));
		assertFalse(this.ai.harvestJobs.containsKey(workers[0]));
		assertFalse(this.ai.harvestJobs.containsKey(workers[1]));
		assertEquals(3, this.ai.harvestJobs.size());
	}

	@Test
	void theIdleOneGetsWhatIsLeft() {
		final Worker[] workers = miners(5);
		workers[4].behavior = null;
		round(gold(0, 4), wood(0, 1));
		assertEquals("- - - - wood", told(workers));
	}

	@Test
	void anIdleWorkerIsNotPreferred() {
		final Worker[] workers = miners(5);
		workers[0].behavior = null;
		round(wood(0, 1), gold(0, 4));
		assertEquals("gold - - - wood", told(workers));
	}

	@Test
	void ordersAreGivenInsideTheCall() {
		final Worker[] workers = workers(2);
		this.ai.clearHarvestAI();
		this.ai.harvestGold(0, 1);
		assertEquals("- gold", told(workers));
		this.ai.harvestWood(0, 1);
		assertEquals("wood -", told(workers));
	}

	@Test
	void callsBeforeTheTownsAreKnownAreMadeUpFor() {
		final Worker[] workers = workers(3);
		final List<AITown> towns = new ArrayList<>(this.ai.towns);
		this.ai.towns.clear();
		this.ai.ticks = 0;
		this.ai.clearHarvestAI();
		this.ai.harvestGold(0, 2);
		this.ai.harvestWood(0, 1);
		assertEquals("- - -", told(workers));
		this.ai.towns.addAll(towns);
		this.ai.ticks = 5;
		AIHarvest.assignHarvesters(this.ai);
		assertEquals("wood gold gold", told(workers));
	}

	@Test
	void workersWithoutTheJobLastRoundAreTakenAfterThoseWithIt() {
		final Worker[] workers = miners(5);
		round(gold(0, 3));
		final Worker newest = worker();
		round(gold(0, 4));
		assertEquals("- - - - - gold", told(workers[0], workers[1], workers[2], workers[3], workers[4], newest));
		assertFalse(this.ai.harvestJobs.containsKey(workers[0]));
	}

	@Test
	void aWorkerWithTheHandleOfOneThatIsGoneIsStillTheNewest() {
		final Worker[] workers = workers(3);
		for (int i = 0; i < workers.length; i++) {
			workers[i].setCreationOrder(i + 1);
		}
		TestObjects.set(workers[2], "handleId", 900);
		round(gold(0, 1), wood(0, 2));
		assertEquals("wood wood gold", told(workers));
	}

	@Test
	void aLumberCarrierCountsForWoodWithoutTheOldJob() {
		final Worker[] workers = workers(3);
		round(wood(0, 3));
		round();
		round();
		told(workers);
		load(workers[0], ResourceType.LUMBER);
		round(wood(0, 1));
		assertEquals("- - -", told(workers));
		assertTrue(this.ai.harvestJobs.containsKey(workers[0]));
	}

	@Test
	void theCallsShareTheWorkersInTheirOrder() {
		expandTo(5000);
		final Worker[] workers = miners(9);
		round(gold(0, 4), wood(0, 1), gold(0, 1), wood(0, 1), gold(1, 2), wood(0, 10));
		// Newest first: four stay, one to wood, one stays, one to wood, and the last two to the new town.
		assertEquals("gold gold wood - wood - - - -", told(workers));
		// The next round holds everyone where they are.
		round(gold(0, 4), wood(0, 1), gold(0, 1), wood(0, 1), gold(1, 2), wood(0, 10));
		assertEquals("- - - - - - - - -", told(workers));
	}

	@Test
	void goldIsLeftWhereTheMineIsNotOurs() {
		final Worker[] workers = workers(2);
		round(wood(0, 2));
		told(workers);
		round(gold(1, 1), gold(4, 1), gold(-1, 1));
		assertEquals("- -", told(workers));
		assertTrue(this.ai.harvestJobs.isEmpty());
	}

	@Test
	void aTownWithAHigherNumberIsServedToo() {
		this.ai.towns.add(new AITown(4, 0, 0, mine(0)));
		this.ai.towns.add(new AITown(5, 0, 0, mine(0)));
		final Worker[] workers = workers(3);
		round(gold(4, 1), wood(5, 1), gold(0, 1));
		assertEquals("gold wood gold", told(workers));
		assertEquals(4, this.ai.harvestJobs.get(workers[2])[1]);
		round(gold(4, 1), wood(5, 1), gold(0, 1));
		assertEquals("- - -", told(workers));
	}

	@Test
	void acolytesNeedAHauntedMine() {
		final Worker acolyte = worker(CAbilityAcolyteHarvest.class, CUnitClassification.PEON);
		round(gold(0, 1));
		assertEquals("-", told(acolyte));
		assertTrue(this.ai.harvestJobs.isEmpty());
	}

	@Test
	void aWispComesOutOfTheEntangledMineForLumber() {
		final Worker older = worker(CAbilityWispHarvest.class, CUnitClassification.PEON);
		final Worker newer = worker(CAbilityWispHarvest.class, CUnitClassification.PEON);
		final Worker tangled = worker(CAbilityWispHarvest.class);
		this.units.remove(tangled);
		final CAbilityEntangledMine overlay = TestObjects.allocate(CAbilityEntangledMine.class);
		TestObjects.set(overlay, "parentGoldMineUnit", this.mine);
		TestObjects.set(overlay, "parentGoldMineAbility", this.mine.getGoldMineData());
		final CAbilityCargoHold hold = TestObjects.allocate(CAbilityCargoHold.class);
		final List<CUnit> inside = new ArrayList<>();
		TestObjects.set(hold, "cargoUnits", inside);
		TestObjects.set(tangled, "abilities", new ArrayList<CAbility>(Arrays.asList(overlay, hold)));
		this.ai.towns.get(0).setOverlay(tangled);
		round(gold(0, 2));
		assertEquals("gold gold", told(older, newer));
		for (final Worker wisp : new Worker[] { older, newer }) {
			inside.add(wisp);
			wisp.aboard = true;
			wisp.behavior = null;
			TestObjects.set(wisp, "hidden", true);
		}
		round(gold(0, 1), wood(0, 1));
		assertEquals("- -", told(older, newer));
		assertEquals("order " + OrderIds.unload, told(tangled));
		inside.remove(older);
		older.aboard = false;
		TestObjects.set(older, "hidden", false);
		this.ai.ticks += 20;
		AIHarvest.assignHarvesters(this.ai);
		assertEquals("wood -", told(older, newer));
	}

	@Test
	void aWorkerLeavesTheCaptainButAFighterInTheAttackGroupStays() {
		final Worker peon = worker();
		final Worker ghoul = worker(CAbilityHarvest.class);
		this.ai.defenseCaptain.addMember(peon);
		this.ai.attackCaptain.addMember(ghoul);
		round(wood(0, 2));
		assertEquals("wood -", told(peon, ghoul));
		assertFalse(this.ai.defenseCaptain.isMember(peon));
		assertTrue(this.ai.attackCaptain.isMember(ghoul));
	}
}
