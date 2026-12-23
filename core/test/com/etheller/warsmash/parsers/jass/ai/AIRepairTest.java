package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.CBehaviorHumanRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What the computer player's workers mend and which buildings left half done they go on with. */
class AIRepairTest {
	private static final int US = 1;

	private static final class Thing extends CUnit {
		private String name;
		private int fullLife;
		private boolean mendable;
		private boolean constructing;
		private boolean waitsForBuilder;
		private CUnit builder;
		private CBehavior behavior;

		Thing() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public int getMaximumLife() {
			return this.fullLife;
		}

		@Override
		public float getMaxLife() {
			return this.fullLife;
		}

		@Override
		public boolean isConstructing() {
			return this.constructing;
		}

		@Override
		public boolean isUpgrading() {
			return false;
		}

		@Override
		public boolean isConstructingPaused() {
			return this.waitsForBuilder;
		}

		@Override
		public CUnit getWorker() {
			return this.builder;
		}

		@Override
		public boolean isGuardPositionRemoved() {
			return false;
		}

		@Override
		public boolean isLoaded() {
			return false;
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
		public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
				final Set<CTargetType> targetsAllowed) {
			return this.mendable;
		}

		@Override
		public boolean order(final CSimulation simulation, final int orderId, final AbilityTarget target) {
			if (orderId != OrderIds.repair) {
				return false;
			}
			this.behavior = repairing((CWidget) target);
			return true;
		}
	}

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final AIController ai = TestObjects.allocate(AIController.class);
	private final List<CUnit> units = new ArrayList<>();
	private final List<Thing> workers = new ArrayList<>();

	@BeforeEach
	void makeTown() {
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "destructables", new ArrayList<>());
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
	}

	private static CBehavior repairing(final CWidget target) {
		final CBehavior behavior = TestObjects.allocate(CBehaviorHumanRepair.class);
		TestObjects.set(behavior, "target", target);
		TestObjects.set(behavior, "ability", TestObjects.allocate(CAbilityHumanRepair.class));
		return behavior;
	}

	private Thing thing(final String name, final float x, final int life, final int fullLife,
			final CAbility... abilities) {
		final Thing thing = TestObjects.allocate(Thing.class);
		thing.name = name;
		thing.fullLife = fullLife;
		thing.mendable = true;
		TestObjects.set(thing, "abilities", new ArrayList<>(Arrays.asList(abilities)));
		TestObjects.set(thing, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(thing, "life", (float) life);
		TestObjects.set(thing, "playerIndex", US);
		TestObjects.set(thing, "handleId", 1000 + this.units.size());
		TestObjects.set(thing, "x", x);
		this.units.add(thing);
		return thing;
	}

	private Thing building(final String name, final float x, final int life, final int fullLife) {
		final Thing building = thing(name, x, life, fullLife);
		TestObjects.set(building, "structure", true);
		return building;
	}

	private Thing worker(final String name, final float x) {
		final CAbilityHarvest harvest = TestObjects.allocate(CAbilityHarvest.class);
		TestObjects.set(harvest, "goldCapacity", 10);
		TestObjects.set(harvest, "lumberCapacity", 10);
		final CAbilityHumanRepair repair = TestObjects.allocate(CAbilityHumanRepair.class);
		TestObjects.set(repair, "targetsAllowed", EnumSet.noneOf(CTargetType.class));
		final Thing worker = thing(name, x, 220, 220, harvest, repair);
		worker.getClassifications().add(CUnitClassification.PEON);
		this.workers.add(worker);
		return worker;
	}

	private Thing gatherer(final String name, final float x, final int resource) {
		final Thing worker = worker(name, x);
		worker.behavior = TestObjects.allocate(CBehaviorHarvest.class);
		TestObjects.set(worker.behavior, "abilityHarvest", worker.getFirstAbilityOfType(CAbilityHarvest.class));
		this.ai.harvestJobs.put(worker, new int[] { resource, 0 });
		return worker;
	}

	/** Who works at what after the next two seconds. */
	private String afterTheNextBeat() {
		for (int i = 0; i < 2; i++) {
			this.ai.ticks = (((this.ai.ticks / 20) + 1) * 20) + 5;
			AIHarvest.assignHarvesters(this.ai);
		}
		final StringBuilder jobs = new StringBuilder();
		for (final Thing worker : this.workers) {
			if (worker.behavior instanceof CBehaviorHumanRepair) {
				jobs.append(jobs.length() == 0 ? "" : ", ").append(worker.name).append(" at ")
						.append(((Thing) ((CBehaviorHumanRepair) worker.behavior).getTarget()).name);
			}
		}
		return jobs.toString();
	}

	@Test
	void theBuildingWithTheLeastLifeIsMendedThoughNoScriptAskedForIt() {
		gatherer("peasant", 0, AIHarvest.WOOD);
		building("hall", 100, 900, 1500);
		building("farm", 200, 480, 500);
		assertEquals("peasant at farm", afterTheNextBeat());
	}

	@Test
	void aScratchIsLeft() {
		gatherer("peasant", 0, AIHarvest.WOOD);
		final Thing farm = building("farm", 200, 490, 500);
		assertEquals("", afterTheNextBeat());
		TestObjects.set(farm, "life", 489f);
		assertEquals("peasant at farm", afterTheNextBeat());
	}

	@Test
	void machinesNearbyAreMendedOnlyWhenTheScriptWantsIt() {
		gatherer("peasant", 0, AIHarvest.WOOD);
		final Thing mortar = thing("mortar", 1600, 50, 360);
		assertEquals("", afterTheNextBeat());
		this.ai.peonsRepair = true;
		assertEquals("", afterTheNextBeat(), "too far off");
		TestObjects.set(mortar, "x", 1400f);
		assertEquals("peasant at mortar", afterTheNextBeat());
	}

	@Test
	void aBuildingIsMendedHoweverFarOffAndSoldiersAreNot() {
		this.ai.peonsRepair = true;
		gatherer("peasant", 0, AIHarvest.WOOD);
		thing("footman", 100, 20, 420).mendable = false;
		building("tower", 6000, 300, 500);
		assertEquals("peasant at tower", afterTheNextBeat());
	}

	@Test
	void theBaseIsMendedWhileItIsAttacked() {
		gatherer("peasant", 0, AIHarvest.WOOD);
		building("hall", 100, 900, 1500);
		this.ai.threat = thing("grunt", 300, 700, 700);
		assertEquals("peasant at hall", afterTheNextBeat());
	}

	@Test
	void oneWorkerMendsAtATimeAndABuilderIsNone() {
		gatherer("near", 0, AIHarvest.WOOD);
		gatherer("far", -500, AIHarvest.WOOD);
		final Thing barracks = building("barracks", 100, 100, 1500);
		barracks.constructing = true;
		barracks.waitsForBuilder = true;
		final Thing builder = worker("builder", 100);
		builder.behavior = repairing(barracks);
		barracks.builder = builder;
		building("hall", 100, 900, 1500);
		building("farm", 100, 300, 500);
		assertEquals("near at farm, builder at barracks", afterTheNextBeat());
		assertEquals("near at farm, builder at barracks", afterTheNextBeat());
	}

	@Test
	void aMinerMendsOnlyWhereNobodyElseCan() {
		gatherer("miner", 90, AIHarvest.GOLD);
		final Thing farm = building("farm", 100, 300, 500);
		final Thing chopper = gatherer("chopper", -900, AIHarvest.WOOD);
		assertEquals("chopper at farm", afterTheNextBeat());
		this.units.remove(chopper);
		this.workers.remove(chopper);
		assertEquals("miner at farm", afterTheNextBeat());
		assertEquals(300f, farm.getLife());
	}

	@Test
	void anIdleWorkerGoesOnWithABuildingWhoseBuilderIsGone() {
		final Thing barracks = building("barracks", 100, 100, 1500);
		barracks.constructing = true;
		barracks.waitsForBuilder = true;
		gatherer("miner", 50, AIHarvest.GOLD);
		assertEquals("", afterTheNextBeat(), "nobody is idle");
		final Thing idle = worker("idle", 900);
		assertEquals("idle at barracks", afterTheNextBeat());
		idle.behavior = null;
		barracks.builder = idle;
		assertEquals("", afterTheNextBeat(), "it has a builder");
		barracks.builder = null;
		barracks.waitsForBuilder = false;
		assertEquals("", afterTheNextBeat(), "it builds itself");
	}
}
