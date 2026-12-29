package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CPrimaryAttribute;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CUnitState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** What a unit has regenerated, as a script reads it, from the exact moment it was made. */
class NewUnitRegenerationTest {
	private static final War3ID TYPE = War3ID.fromString("hmpr");
	private static final float MANA_PER_SECOND = 0.85f;
	private static final float LIFE_PER_SECOND = 2f;
	private static final float START_LIFE = 100f;
	private static final float START_MANA = 50f;
	private static final int MAXIMUM = 200;
	private static final double TOLERANCE = 0.001;

	/** A script timer: it expires at its exact time, which may lie inside a step. */
	private static final class ExactTimer extends CTimer {
		private final Runnable callback;

		private ExactTimer(final Runnable callback) {
			this.callback = callback;
		}

		@Override
		protected boolean isExactTiming() {
			return true;
		}

		@Override
		public void onFire(final CSimulation simulation) {
			this.callback.run();
		}
	}

	private static final class OneType extends CUnitData {
		private final CUnitType type = TestObjects.allocate(CUnitType.class);
		private int handles = 1;

		private OneType() {
			super(null, null, null, null, null, 0, 1);
			TestObjects.set(this.type, "classifications", EnumSet.noneOf(CUnitClassification.class));
			TestObjects.set(this.type, "targetedAs", EnumSet.noneOf(CTargetType.class));
			TestObjects.set(this.type, "defenseType", CDefenseType.NORMAL);
			TestObjects.set(this.type, "attacks", new ArrayList<>());
			TestObjects.set(this.type, "upgradesUsed", new ArrayList<>());
			TestObjects.set(this.type, "dependencyOr", new ArrayList<>());
			TestObjects.set(this.type, "typeId", TYPE);
			TestObjects.set(this.type, "lifeRegenType", CRegenType.ALWAYS);
			TestObjects.set(this.type, "manaRegen", MANA_PER_SECOND);
			TestObjects.set(this.type, "buildTime", 60);
		}

		@Override
		public CUnitType getUnitType(final War3ID rawcode) {
			return this.type;
		}

		@Override
		public List<War3ID> getUpgradedFromTypeIds(final War3ID typeId) {
			return List.of();
		}

		@Override
		public int getShadowImageCount(final War3ID typeId) {
			return 0;
		}

		@Override
		public void addDefaultAbilitiesToUnit(final CSimulation simulation, final HandleIdAllocator handleIdAllocator,
				final CUnitType type, final boolean resetMana, final int manaInitial, final int speed,
				final CUnit unit) {
		}

		@Override
		public void applyPlayerUpgradesToUnit(final CSimulation simulation, final int playerIndex,
				final CUnitType type, final CUnit unit) {
		}

		@Override
		public boolean hasUberSplat(final War3ID typeId) {
			return false;
		}

		@Override
		public CUnit create(final CSimulation simulation, final int playerIndex, final War3ID typeId, final float x,
				final float y, final float facing, final ArgbImage buildingPathingPixelMap,
				final HandleIdAllocator handleIdAllocator, final int editorConfigHitPointPercent,
				final int editorConfigManaAmount) {
			final CUnit unit = new CUnit(this.handles++, playerIndex, x, y, START_LIFE, typeId, facing, START_MANA,
					MAXIMUM, LIFE_PER_SECOND, MAXIMUM, 270, 522, 0, this.type) {
				@Override
				public void nudgeAround(final CSimulation simulation, final CUnit structure) {
				}

				@Override
				public void placeTrainedUnit(final CSimulation simulation, final CUnit trainer,
						final AbilityTarget rallyPoint) {
				}
			};
			unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
			unit.setUnitSpecificAttacks(new ArrayList<>());
			return unit;
		}
	}

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final OneType types = new OneType();
	private CUnit unit;

	NewUnitRegenerationTest() {
		TestObjects.set(this.game, "unitSlots", new CUnitSlots());
		for (final String list : new String[] { "units", "newUnits", "removedUnits", "removedDestructables",
				"projectiles", "newProjectiles", "unitInRangeEvents", "addedTimers", "addedOnTickTriggers",
				"removedOnTickTriggers", "postUpdateCallbacks", "runningPostUpdateCallbacks", "scriptTextTags",
				"timeOfDayVariableEvents", "gameStateVariableEvents" }) {
			TestObjects.set(this.game, list, new ArrayList<>());
		}
		TestObjects.set(this.game, "onTickTriggers", new LinkedList<>());
		for (final String map : new String[] { "handleIdToUnit", "handleIdToAbility", "startTypeLastIndices",
				"queuedRequirementUpdates" }) {
			TestObjects.set(this.game, map, new HashMap<>());
		}
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "flyHeightChanges", new HashMap<>());
		TestObjects.set(this.game, "facingTurns", new HashMap<>());
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "cheatBuildSpeed", 1f);
		TestObjects.set(this.game, "timeOfDayScale", 1f);
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "terrainDeformations", new CTerrainDeformations());
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 1024, 1024), 32));
		TestObjects.set(this.game, "pathfindingProcessors", new CPathfindingProcessor[0]);
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "globalScope", new JassProgram().getGlobalScope());
		TestObjects.set(this.game, "unitData", this.types);
		TestObjects.set(this.game, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> "createUnit".equals(method.getName())
								? this.game.internalCreateUnit(TYPE, 0, 512, 512, 0, null, -1, -1)
								: null));
		TestObjects.set(this.game, "deferNewUnitFog", true);
		TestObjects.set(this.game, "seededRandom", new java.util.Random(1));
		final War3MapWpm wpm = openGround();
		final PathingGrid grid = new PathingGrid(wpm, new float[] { 0, 0 });
		TestObjects.set(this.game, "pathingGrid", grid);
		TestObjects.set(this.game, "regionManager", new CRegionManager(new Rectangle(0, 0, 1024, 1024), grid));
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "gameDayLength", 480f);
		TestObjects.set(constants, "gameDayHours", 24f);
		TestObjects.set(constants, "dawnTimeGameHours", 6f);
		TestObjects.set(constants, "duskTimeGameHours", 18f);
		TestObjects.set(this.game, "gameplayConstants", constants);
		TestObjects.set(this.game, "players",
				new ArrayList<>(List.of(new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null))));
	}

	private static War3MapWpm openGround() {
		try {
			final War3MapWpm wpm = new War3MapWpm(null);
			wpm.getSize()[0] = 32;
			wpm.getSize()[1] = 32;
			wpm.setPathing(new short[32 * 32]);
			return wpm;
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private void create() {
		this.unit = this.game.internalCreateUnit(TYPE, 0, 512, 512, 0, null, -1, -1);
	}

	private void at(final double time, final Runnable callback) {
		new ExactTimer(callback).startAt(this.game, time);
	}

	private void run(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.game.update();
		}
	}

	private float read(final CUnitState state) {
		return this.unit.getScriptUnitState(this.game, state);
	}

	/** The mana and life gained at each of the times after the unit is made at the given one. */
	private static double[][] gained(final double createdAt, final Consumer<NewUnitRegenerationTest> made,
			final double... after) {
		final NewUnitRegenerationTest test = new NewUnitRegenerationTest();
		final double[][] gained = new double[2][after.length];
		if (createdAt == 0) {
			test.create();
			made.accept(test);
		}
		else {
			test.at(createdAt, () -> {
				test.create();
				made.accept(test);
			});
		}
		for (int i = 0; i < after.length; i++) {
			final int index = i;
			test.at(createdAt + after[i], () -> {
				gained[0][index] = test.read(CUnitState.MANA) - START_MANA;
				gained[1][index] = test.read(CUnitState.LIFE) - START_LIFE;
			});
		}
		test.run(60);
		return gained;
	}

	private static double[][] gained(final double createdAt, final double... after) {
		return gained(createdAt, test -> {
		}, after);
	}

	@Test
	void manaGrowsFromTheMomentTheUnitIsMade() {
		final double[] after = { 0.01, 0.02, 0.05, 0.1, 1.0 };
		final double[] expected = { 0.009, 0.017, 0.043, 0.085, 0.850 };
		for (final double createdAt : new double[] { 0, 0.5, 0.51, 0.532, 0.549 }) {
			assertArrayNear(expected, gained(createdAt, after)[0], "mana of a unit made at " + createdAt);
		}
	}

	@Test
	void lifeGrowsFromTheMomentTheUnitIsMade() {
		final double[] after = { 0.01, 0.02, 0.05, 0.1, 1.0 };
		final double[] expected = { 0.02, 0.04, 0.1, 0.2, 2 };
		for (final double createdAt : new double[] { 0, 0.5, 0.51, 0.532, 0.549 }) {
			assertArrayNear(expected, gained(createdAt, after)[1], "life of a unit made at " + createdAt);
		}
	}

	@Test
	void whatAScriptWritesToANewUnitGrowsFromThen() {
		final NewUnitRegenerationTest test = new NewUnitRegenerationTest();
		final double[] read = new double[4];
		test.at(0.51, test::create);
		test.at(0.53, () -> {
			test.unit.setUnitState(test.game, CUnitState.MANA, 20);
			read[0] = test.read(CUnitState.MANA);
			read[1] = test.read(CUnitState.LIFE);
		});
		test.at(0.54, () -> read[2] = test.read(CUnitState.MANA));
		test.at(1.03, () -> read[3] = test.read(CUnitState.MANA));
		test.run(30);
		assertArrayNear(new double[] { 20, START_LIFE + 0.04, 20.0085, 20.425 }, read, "written at 0.53");
	}

	@Test
	void aUnitUnderConstructionGainsNothing() {
		final double[][] gained = gained(0.51, test -> {
			test.unit.setConstructing(true);
			TestObjects.set(TestObjects.get(test.unit, "production"), "constructingPaused", true);
		}, 0.01, 0.02, 0.2);
		assertArrayNear(new double[3], gained[0], "mana");
		assertArrayNear(new double[3], gained[1], "life");
	}

	@Test
	void theMaximumIsTheLimit() {
		final double[][] gained = gained(0.51, test -> {
			test.unit.setUnitState(test.game, CUnitState.MANA, MAXIMUM - 0.01f);
			test.unit.setUnitState(test.game, CUnitState.LIFE, MAXIMUM);
		}, 0.03, 0.2);
		assertArrayNear(new double[] { MAXIMUM - START_MANA, MAXIMUM - START_MANA }, gained[0], "mana");
		assertArrayNear(new double[] { MAXIMUM - START_LIFE, MAXIMUM - START_LIFE }, gained[1], "life");
	}

	@Test
	void lifeThatOnlyGrowsAtNightDoesNotGrowByDay() {
		for (final CRegenType type : new CRegenType[] { CRegenType.DAY, CRegenType.NIGHT }) {
			final double[][] gained = gained(0.51, test -> {
				TestObjects.set(test.types.type, "lifeRegenType", type);
				TestObjects.set(test.game, "currentGameDayTimeElapsed", 240f);
				TestObjects.set(test.game, "daytime", true);
			}, 0.02, 0.2);
			final boolean grows = type == CRegenType.DAY;
			assertArrayNear(new double[] { grows ? 0.04 : 0, grows ? 0.4 : 0 }, gained[1], "life by day, " + type);
		}
	}

	@Test
	void aPausedNewUnitGainsAsItsUpdatesGive() {
		final double[][] gained = gained(0.51, test -> {
			test.unit.setPaused(true, this.game);
			test.unit.stats.manaRegenIntelligenceBonus = MANA_PER_SECOND;
			test.unit.stats.currentManaRegenPerTick *= 2;
		}, 0.02, 0.24);
		// A paused unit's updates give a whole step at a time.
		assertArrayNear(new double[] { 0.017, 0.24 * MANA_PER_SECOND }, gained[0], "mana");
	}

	@Test
	void aUnitOfTheMapHasNoShareBeforeTheFirstStep() {
		create();
		this.game.unitsLoaded();
		run(20);
		assertEquals(START_MANA + MANA_PER_SECOND, this.unit.getMana(), TOLERANCE);
		assertEquals(START_LIFE + LIFE_PER_SECOND, this.unit.getLife(), TOLERANCE);
	}

	@Test
	void aUnitRemovedInTheStepItIsMadeInStaysAsItIs() {
		at(0.51, () -> {
			create();
			this.game.removeUnit(this.unit);
		});
		run(15);
		assertEquals(START_MANA, this.unit.getMana());
		assertEquals(START_LIFE, this.unit.getLife());
	}

	@Test
	void aTrainedUnitRegeneratesInTheStepItIsDoneIn() {
		create();
		final CUnit trainer = this.unit;
		this.game.unitsLoaded();
		TestObjects.set(this.types.type, "buildTime", 1);
		CUnitProduction.setBuildQueueItem(trainer, this.game, 0, TYPE, QueueItemType.UNIT);
		trainer.production.queuedUnitFoodPaid = true;
		run(19);
		assertEquals(1, this.game.getUnits().size());
		trainer.production.constructionProgress = 1;
		run(1);
		assertEquals(2, this.game.getUnits().size());
		this.unit = this.game.getUnits().get(1);
		assertEquals(START_LIFE + 0.1, this.unit.getLife(), TOLERANCE);
		assertEquals(START_MANA + 0.0425, this.unit.getMana(), TOLERANCE);
		run(1);
		assertEquals(START_LIFE + 0.2, this.unit.getLife(), TOLERANCE);
		assertEquals(START_MANA + 0.085, this.unit.getMana(), TOLERANCE);
	}

	@Test
	void aSummonedUnitAndAnIllusionRegenerateInTheStepTheyAreMadeIn() {
		create();
		final CUnit caster = this.unit;
		this.game.unitsLoaded();
		for (final boolean illusion : new boolean[] { false, true }) {
			final CUnit[] made = new CUnit[1];
			this.game.runAfterStep(() -> made[0] = illusion
					? CIllusions.create(this.game, caster, 0, 512, 512, 0, 0, 1, 60, TYPE)
					: this.game.createUnit(TYPE, 0, 512, 512, 0));
			run(1);
			this.unit = made[0];
			final float madeWith = this.unit.getLife();
			for (int step = 1; step <= 3; step++) {
				run(1);
				assertEquals(madeWith + (step * 0.1), this.unit.getLife(), TOLERANCE, "illusion " + illusion);
			}
		}
	}

	/** A dead hero, and the building that revives it, before or after it in the unit list. */
	private CUnit hero(final boolean altarFirst) {
		TestObjects.set(this.types.type, "primaryAttribute", CPrimaryAttribute.STRENGTH);
		TestObjects.set(this.types.type, "heroProperNames", List.of());
		create();
		final CUnit first = this.unit;
		create();
		final CUnit altar = altarFirst ? first : this.unit;
		this.unit = altarFirst ? this.unit : first;
		this.unit.add(this.game, new CAbilityHero(900, List.<War3ID>of()));
		// no attributes: what the hero gains is its type's own
		this.unit.stats.currentLifeRegenPerTick = LIFE_PER_SECOND * WarsmashConstants.SIMULATION_STEP_TIME;
		this.unit.stats.currentManaRegenPerTick = MANA_PER_SECOND * WarsmashConstants.SIMULATION_STEP_TIME;
		this.game.unitsLoaded();
		this.unit.life = 0;
		this.unit.death.deathTurnTick = this.game.getGameTurnTick();
		return altar;
	}

	@Test
	void aRevivedHeroRegeneratesInTheStepItComesBackIn() {
		for (final boolean altarFirst : new boolean[] { true, false }) {
			final NewUnitRegenerationTest test = new NewUnitRegenerationTest();
			final CUnit altar = test.hero(altarFirst);
			final CUnit hero = test.unit;
			final int[] revivedIn = { -1 };
			altar.add(test.game, new CBuffTimedLife(901, TYPE, 60, false) {
				@Override
				public void onTick(final CSimulation game, final CUnit caster) {
					if (revivedIn[0] < 0) {
						revivedIn[0] = game.getGameTurnTick();
						hero.reviveHeroAt(game, altar, START_LIFE / hero.getMaximumLife(),
								START_MANA / hero.getMaximumMana(), 0);
					}
				}
			});
			test.run(1);
			assertEquals(0, revivedIn[0]);
			for (int step = 1; step <= 3; step++) {
				final double[] read = new double[2];
				read[0] = test.read(CUnitState.LIFE) - START_LIFE;
				read[1] = test.read(CUnitState.MANA) - START_MANA;
				assertArrayNear(new double[] { step * 0.1, step * 0.0425 }, read,
						"altar first " + altarFirst + ", step " + step);
				test.run(1);
			}
			assertEquals(START_LIFE + 0.4, hero.getLife(), TOLERANCE);
			assertEquals(START_MANA + 0.17, hero.getMana(), TOLERANCE);
		}
	}

	@Test
	void aHeroAScriptRevivesGrowsFromThatMoment() {
		hero(true);
		final CUnit hero = this.unit;
		TestObjects.set(this.game.getGameplayConstants(), "heroReviveManaFactor", START_MANA / hero.getMaximumMana());
		final double[] life = new double[3];
		final double[] mana = new double[3];
		at(0.51, () -> {
			hero.reviveHeroAtPoint(this.game, 512, 512, false);
			hero.setLife(this.game, START_LIFE);
		});
		final double[] after = { 0.02, 0.1, 0.5 };
		for (int i = 0; i < after.length; i++) {
			final int index = i;
			at(0.51 + after[i], () -> {
				life[index] = read(CUnitState.LIFE) - START_LIFE;
				mana[index] = read(CUnitState.MANA) - START_MANA;
			});
		}
		run(30);
		assertArrayNear(new double[] { 0.04, 0.2, 1 }, life, "life");
		assertArrayNear(new double[] { 0.017, 0.085, 0.425 }, mana, "mana");
	}

	@Test
	void aHeroKilledRightAfterItsRevivalGainsNothing() {
		final CUnit altar = hero(false);
		run(1);
		this.unit.reviveHeroAt(this.game, altar, 1, START_MANA / this.unit.getMaximumMana(), 0);
		this.unit.life = 0;
		run(1);
		assertEquals(0, this.unit.life);
		assertEquals(START_MANA, this.unit.getMana(), TOLERANCE);
		assertEquals(START_MANA, read(CUnitState.MANA), TOLERANCE);
	}

	@Test
	void aFinishedBuildingRegeneratesFromTheStepAfterTheLastOfItsConstruction() {
		create();
		this.game.unitsLoaded();
		final CUnit building = this.unit;
		building.setConstructing(true);
		TestObjects.set(this.types.type, "buildTime", 1);
		building.production.constructionProgress = 1;
		run(1);
		final float share = MAXIMUM * (1 - WarsmashConstants.BUILDING_CONSTRUCT_START_LIFE) * 0.05f;
		assertEquals(START_LIFE + share, building.getLife(), TOLERANCE, "the last step gives the construction's life only");
		run(1);
		assertEquals(START_LIFE + share + 0.1, building.getLife(), TOLERANCE);
		assertEquals(START_MANA + 0.0425, building.getMana(), TOLERANCE);
	}

	private static void assertArrayNear(final double[] expected, final double[] actual, final String what) {
		for (int i = 0; i < expected.length; i++) {
			assertEquals(expected[i], actual[i], TOLERANCE, what + ", value " + i);
		}
	}
}
