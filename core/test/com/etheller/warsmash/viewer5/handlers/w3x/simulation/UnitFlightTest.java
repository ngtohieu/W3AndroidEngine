package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.jass.ai.AIController;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityReturnResources;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbstractCBehaviorRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitRace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;

/** Who runs from what hurt it, how far and under which order, and at which lives a computer player's units step back. */
class UnitFlightTest {
	private static final int CELLS = 256;
	private static final float SIZE = CELLS * 32f;
	private static final int PLAYERS = 16;
	private static final int OWNER = 0;
	private static final War3ID GRUNT = War3ID.fromString("ogru");
	private static final War3ID FOOTMAN = War3ID.fromString("hfoo");
	private static final War3ID RIFLEMAN = War3ID.fromString("hrif");
	private static final War3ID ARCHMAGE = War3ID.fromString("Hamg");
	private static final War3ID PRIEST = War3ID.fromString("nopr");
	private static final War3ID PEASANT = War3ID.fromString("hpea");
	private static final War3ID MINE = War3ID.fromString("ngol");
	private static final War3ID HALL = War3ID.fromString("htow");
	private static final int COMPUTER = 1;
	private static final float X = 4096;
	private static final float Y = 4096;
	private static final int SECOND = 20;

	private final Map<War3ID, CUnitType> types = new HashMap<>();
	private CSimulation game;
	private PathingGrid grid;

	private final class Types extends CUnitData {
		private Types() {
			super(null, null, null, null, null, 0, 1);
		}

		@Override
		public CUnitType getUnitType(final War3ID rawcode) {
			return UnitFlightTest.this.types.get(rawcode);
		}

		@Override
		public List<War3ID> getUpgradedFromTypeIds(final War3ID typeId) {
			return List.of();
		}

		@Override
		public boolean hasUberSplat(final War3ID typeId) {
			return false;
		}

		@Override
		public int getShadowImageCount(final War3ID typeId) {
			return 0;
		}

		@Override
		public void addDefaultAbilitiesToUnit(final CSimulation simulation, final HandleIdAllocator handleIdAllocator,
				final CUnitType unitTypeInstance, final boolean resetMana, final int manaInitial, final int speed,
				final CUnit unit) {
			if (!unitTypeInstance.isBuilding()) {
				unit.add(simulation, new CAbilityMove(handleIdAllocator.createHandleId()));
			}
			if (!unitTypeInstance.getAttacks().isEmpty()) {
				unit.add(simulation, new CAbilityAttack(handleIdAllocator.createHandleId()));
			}
		}

		@Override
		public void applyPlayerUpgradesToUnit(final CSimulation simulation, final int playerIndex,
				final CUnitType unitTypeInstance, final CUnit unit) {
		}

		@Override
		public CUnit create(final CSimulation simulation, final int playerIndex, final War3ID typeId, final float x,
				final float y, final float facing, final ArgbImage buildingPathingPixelMap,
				final HandleIdAllocator handleIdAllocator, final int editorConfigHitPointPercent,
				final int editorConfigManaAmount) {
			final CUnitType type = getUnitType(typeId);
			final CUnit unit = new CUnit(handleIdAllocator.createHandleId(), playerIndex, x, y, 1000, typeId, facing, 0,
					1000, 0, 0, type.getSpeed(), 522, 0, type);
			unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
			unit.setUnitSpecificAttacks(type.getAttacks());
			unit.setUnitSpecificCurrentAttacks(type.getAttacks());
			return unit;
		}
	}

	@BeforeEach
	void setUp() throws IOException {
		type(GRUNT, 100);
		type(FOOTMAN, 90);
		type(RIFLEMAN, 400);
		type(ARCHMAGE, 600);
		type(PRIEST, 0);
		type(MINE, 0);
		type(HALL, 0);
		makeGame();
	}

	private CUnitType type(final War3ID id, final int attackRange) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		for (final String list : new String[] { "attacks", "upgradesUsed", "dependencyOr", "abilityList",
				"structuresBuilt", "requirements" }) {
			TestObjects.set(type, list, new ArrayList<>());
		}
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "typeId", id);
		TestObjects.set(type, "unitRace", CUnitRace.HUMAN);
		TestObjects.set(type, "lifeRegenType", CRegenType.NONE);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "defaultAcquisitionRange", 500f);
		TestObjects.set(type, "turnRate", 0.5f);
		TestObjects.set(type, "propWindow", 60f);
		TestObjects.set(type, "buildTime", 60);
		TestObjects.set(type, "speed", 270);
		TestObjects.set(type, "canFlee", true);
		if (attackRange > 0) {
			TestObjects.set(type, "attacksEnabled", 1);
			type.getAttacks().add(new CUnitAttackNormal(0.3f, 0.3f, CAttackType.NORMAL, 1.5f, 0, 1, 1, 0, attackRange, 0,
					true, EnumSet.of(CTargetType.GROUND, CTargetType.STRUCTURE), "", CWeaponType.NORMAL,
					EnumSet.noneOf(SecondaryTag.class)));
		}
		this.types.put(id, type);
		return type;
	}

	private void makeGame() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		this.game = TestObjects.allocate(CSimulation.class);
		for (final String list : new String[] { "units", "newUnits", "removedUnits", "removedDestructables",
				"projectiles", "newProjectiles", "unitInRangeEvents", "addedTimers", "addedOnTickTriggers",
				"removedOnTickTriggers", "postUpdateCallbacks", "runningPostUpdateCallbacks", "scriptTextTags",
				"timeOfDayVariableEvents", "gameStateVariableEvents", "spellEffectListeners" }) {
			TestObjects.set(this.game, list, new ArrayList<>());
		}
		TestObjects.set(this.game, "onTickTriggers", new LinkedList<>());
		for (final String map : new String[] { "handleIdToUnit", "handleIdToAbility", "startTypeLastIndices",
				"queuedRequirementUpdates", "flyHeightChanges", "facingTurns" }) {
			TestObjects.set(this.game, map, new HashMap<>());
		}
		final Rectangle map = new Rectangle(0, 0, SIZE, SIZE);
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "cheatBuildSpeed", 1f);
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "unitSlots", new CUnitSlots());
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(map, 64f));
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "regionManager", new CRegionManager(map, this.grid));
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "terrainDeformations", new CTerrainDeformations());
		TestObjects.set(this.game, "globalScope", new JassProgram().getGlobalScope());
		TestObjects.set(this.game, "unitData", new Types());
		TestObjects.set(this.game, "terrainData", TestObjects.allocate(CTerrainData.class));
		TestObjects.set(this.game, "seededRandom", new Random(1));
		TestObjects.set(this.game, "combatRandom", new Random(1));
		final GameDataConstants gameData = TestObjects.allocate(GameDataConstants.class);
		TestObjects.set(gameData, "maxPlayers", PLAYERS);
		TestObjects.set(this.game, "gameData", gameData);
		TestObjects.set(this.game, "simulationRenderController", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
					if (method.getName().equals("createUnit")) {
						final War3ID id = (War3ID) args[1];
						return this.game.internalCreateUnit(id, (Integer) args[2], (Float) args[3], (Float) args[4],
								(Float) args[5], this.types.get(id).getBuildingPathingPixelMap(), -1, -1);
					}
					final Class<?> result = method.getReturnType();
					return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
				}));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "gameDayLength", 480f);
		TestObjects.set(constants, "gameDayHours", 24f);
		TestObjects.set(constants, "dawnTimeGameHours", 6f);
		TestObjects.set(constants, "duskTimeGameHours", 18f);
		TestObjects.set(constants, "guardDistance", 600f);
		TestObjects.set(constants, "maxGuardDistance", 1000f);
		TestObjects.set(constants, "guardReturnTime", 5f);
		TestObjects.set(constants, "attackHalfAngle", 0.5f);
		final float[][] damageTable = new float[CAttackType.values().length][CDefenseType.values().length];
		for (final float[] row : damageTable) {
			Arrays.fill(row, 1f);
		}
		TestObjects.set(constants, "damageBonusTable", damageTable);
		TestObjects.set(this.game, "gameplayConstants", constants);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < PLAYERS; i++) {
			final CPlayer player = new CPlayer(null, new float[2], new War3MapConfigPlayer(i, PLAYERS), null);
			TestObjects.set(player, "fogOfWar", new CPlayerFogOfWar(this.grid));
			player.setAlliance(i, CAllianceType.PASSIVE, true);
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);
		TestObjects.set(this.game, "pathfindingProcessors", new CPathfindingProcessor[PLAYERS]);
	}

	private CUnit create(final War3ID type, final int owner, final float x, final float y) {
		return this.game.createUnit(type, owner, x, y, 270);
	}

	/** One that never strikes by itself: the hits of these tests are given by hand. */
	private CUnit attacker(final War3ID type, final float x) {
		final CUnit attacker = create(type, OWNER, x, Y);
		TestObjects.set(TestObjects.get(attacker, "auto"), "autoAttack", false);
		return attacker;
	}

	private void run(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.game.update();
		}
	}

	/** Lets the second player be a computer's, with a script that has the given switches on, or none. */
	private void computer(final boolean script, final boolean unitsFlee, final boolean heroesFlee) {
		final CPlayer player = this.game.getPlayer(COMPUTER);
		player.setController(CMapControl.COMPUTER);
		if (script) {
			final AIController controller = new AIController(this.game, null, COMPUTER);
			controller.setUnitsFlee(unitsFlee);
			controller.setHeroesFlee(heroesFlee);
			final JassAIEnvironment ai = TestObjects.allocate(JassAIEnvironment.class);
			TestObjects.set(ai, "controller", controller);
			TestObjects.set(ai, "paused", true);
			player.setAiScript(ai);
		}
	}

	private void hit(final CUnit unit, final CUnit source, final float lifeAfter) {
		unit.setLife(this.game, lifeAfter + 5);
		unit.damage(this.game, source, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL, null, 5f);
		assertEquals(lifeAfter, unit.getLife(), 0.01);
	}

	/** How far a unit wants to run from a hit that leaves it this life; 0 when it does not run. */
	private float run(final CUnit unit, final CUnit source, final float lifeAfter) {
		final float fromX = unit.getX();
		final float fromY = unit.getY();
		hit(unit, source, lifeAfter);
		run(1);
		if ((unit.getCurrentBehavior() != unit.getMoveBehavior())
				|| (unit.getMoveBehavior().getHighlightOrderId() != OrderIds.move)
				|| (unit.getMoveBehavior().getRangedBehavior() != null)) {
			return 0;
		}
		final AbilityTarget target = unit.getMoveBehavior().getTarget();
		return (float) StrictMath.hypot(target.getX() - fromX, target.getY() - fromY);
	}

	/** A computer player's unit that fights an attacker 90 to its left. */
	private float runOf(final War3ID type, final War3ID attackerType, final float lifeAfter) {
		final CUnit unit = create(type, COMPUTER, X, Y);
		final CUnit attacker = attacker(attackerType, X - 90);
		run(10);
		if (type != PRIEST) {
			unit.order(this.game, OrderIds.attack, attacker);
		}
		final float distance = run(unit, attacker, lifeAfter);
		this.game.removeUnit(unit);
		this.game.removeUnit(attacker);
		run(1);
		return distance;
	}

	@Test
	void aFootmanStepsBackFromAGruntAtSomeLivesOnly() {
		computer(true, true, false);
		assertEquals(0, runOf(FOOTMAN, GRUNT, 250));
		assertEquals(200, runOf(FOOTMAN, GRUNT, 205), 1);
		assertEquals(0, runOf(FOOTMAN, GRUNT, 215));
		assertEquals(0, runOf(FOOTMAN, GRUNT, 170));
		assertEquals(200, runOf(FOOTMAN, GRUNT, 120), 1);
		assertEquals(200, runOf(FOOTMAN, GRUNT, 305), 1);
		assertEquals(200, runOf(FOOTMAN, GRUNT, 605), 1);
		assertEquals(0, runOf(FOOTMAN, GRUNT, 705));
	}

	@Test
	void theStepsAboveThreeHundredNeedALongRangeOrACloseAttacker() {
		computer(true, true, false);
		assertEquals(0, runOf(FOOTMAN, RIFLEMAN, 305));
		assertEquals(500, runOf(FOOTMAN, RIFLEMAN, 205), 1);
		assertEquals(500, runOf(RIFLEMAN, RIFLEMAN, 305), 1);
	}

	@Test
	void withoutTheSwitchItFightsOn() {
		computer(true, false, true);
		assertEquals(0, runOf(FOOTMAN, GRUNT, 120));
		assertEquals(0, runOf(FOOTMAN, GRUNT, 205));
	}

	@Test
	void anIllusionASummonedUnitAndAUnitThatCannotFleeFightOn() {
		computer(true, true, false);
		this.types.get(FOOTMAN).getClassifications().add(CUnitClassification.SUMMONED);
		assertEquals(0, runOf(FOOTMAN, GRUNT, 120));
		this.types.get(FOOTMAN).getClassifications().clear();
		TestObjects.set(this.types.get(FOOTMAN), "canFlee", false);
		assertEquals(0, runOf(FOOTMAN, GRUNT, 120));
	}

	@Test
	void aUnitThatRunsIsNotSentAgainByTheNextHit() {
		computer(true, true, false);
		final CUnit unit = create(FOOTMAN, COMPUTER, X, Y);
		final CUnit attacker = attacker(GRUNT, X - 90);
		run(10);
		assertEquals(200, run(unit, attacker, 120), 1);
		run(5);
		assertTrue(unit.getX() > (X + 20), "at " + unit.getX());
		final float goal = unit.getMoveBehavior().getTarget().getX();
		hit(unit, attacker, 100);
		run(1);
		assertEquals(goal, unit.getMoveBehavior().getTarget().getX());
		run(2 * SECOND);
		assertTrue(unit.getCurrentOrderId() != OrderIds.move, "back in the fight");
	}

	@Test
	void aUnitOfAPlayerThatCannotFightBackRunsThreeHundred() {
		final CUnit unit = create(PRIEST, COMPUTER, X, Y);
		final CUnit attacker = attacker(GRUNT, X - 90);
		run(10);
		hit(unit, attacker, 500);
		run(8 * SECOND);
		assertEquals(X + 300, unit.getX(), 50);
	}

	@Test
	void aComputersUnitThatCannotFightBackRunsOutOfReachUnderAMove() {
		computer(true, false, false);
		assertEquals(200, runOf(PRIEST, GRUNT, 500), 1);
	}

	@Test
	void aComputersUnitWithoutAScriptRunsSevenHundredWhateverHitIt() {
		computer(false, false, false);
		assertEquals(700, runOf(PRIEST, ARCHMAGE, 500), 1);
		assertEquals(700, runOf(PRIEST, PRIEST, 500), 1);
		assertEquals(700, runOf(PRIEST, GRUNT, 500), 1);
	}

	@Test
	void anAttackerWithoutAnAttackIsRunFromThreeHundred() {
		computer(true, false, false);
		assertEquals(300, runOf(PRIEST, PRIEST, 500), 1);
	}

	@Test
	void aUnitOnTheSpotOfItsAttackerRunsAhead() {
		computer(true, false, false);
		final CUnit unit = create(PRIEST, COMPUTER, X, Y);
		final CUnit attacker = attacker(GRUNT, X + 500);
		run(10);
		attacker.setPoint(unit.getX(), unit.getY(), this.game.getWorldCollision(), this.game.getRegionManager());
		assertEquals(300, run(unit, attacker, 500), 1);
		assertEquals(Y - 300, unit.getMoveBehavior().getTarget().getY(), 1);
	}

	@Test
	void aFootmanAndAHeroOfAPlayerThatCanFightBackDoNotRun() {
		for (final boolean isHero : new boolean[] { false, true }) {
			final CUnit unit = isHero ? hero(FOOTMAN, COMPUTER, X) : create(FOOTMAN, COMPUTER, X, Y);
			TestObjects.set(TestObjects.get(unit, "auto"), "autoAttack", true);
			final CUnit attacker = attacker(GRUNT, X - 90);
			run(10);
			for (int i = 0; i < 5; i++) {
				hit(unit, attacker, 500 - (90 * i));
				run(SECOND);
				// the attacker, which does not answer, runs from it
				assertEquals(attacker.getX(), unit.getX(), 200);
				assertTrue(unit.getX() <= X);
			}
			this.game.removeUnit(unit);
			this.game.removeUnit(attacker);
			run(1);
		}
	}

	@Test
	void aPlayersHeroThatCannotFightBackRunsAsFarAsAnyUnit() {
		final CUnit unit = hero(PRIEST, COMPUTER, X);
		TestObjects.set(TestObjects.get(unit, "auto"), "autoAttack", true);
		final CUnit attacker = attacker(GRUNT, X - 90);
		run(10);
		hit(unit, attacker, 500);
		run(8 * SECOND);
		assertEquals(X + 300, unit.getX(), 50);
	}

	@Test
	void aComputersHeroRunsAsFarFromAnAttackerWithoutAnAttack() {
		computer(true, false, false);
		final CUnit unit = hero(PRIEST, COMPUTER, X);
		TestObjects.set(TestObjects.get(unit, "auto"), "autoAttack", true);
		final CUnit attacker = attacker(PRIEST, X - 90);
		run(10);
		assertEquals(1200, run(unit, attacker, 500), 1);
	}

	@Test
	void aUnitOnAnAttackMoveWalksOn() {
		final CUnit unit = create(FOOTMAN, COMPUTER, X, Y);
		final CUnit attacker = attacker(GRUNT, X + 700);
		TestObjects.set(TestObjects.get(attacker, "invulnerability"), "invulnerable", true);
		run(10);
		unit.order(this.game, OrderIds.attack, new AbilityPointTarget(X, Y + 1500));
		run(5);
		hit(unit, attacker, 500);
		run(SECOND);
		assertEquals(X, unit.getX(), 1);
		assertTrue(unit.getY() > (Y + 100), "at " + unit.getY());
	}

	@Test
	void aUnitLeavesABurningAreaFromWhereItStands() {
		computer(false, false, false);
		leavesArea(700, 700);
		computer(true, false, false);
		// only a campaign script's units step out by themselves
		this.game.getPlayer(COMPUTER).getAiScript().getController().setCampaign(true);
		leavesArea(700, 200);
	}

	private void leavesArea(final float fromArchmage, final float fromGrunt) {
		for (final War3ID casterType : new War3ID[] { ARCHMAGE, GRUNT }) {
			final CUnit unit = create(PRIEST, COMPUTER, X, Y);
			final CUnit caster = create(casterType, OWNER, X - 600, Y);
			// The middle of the area is on the other side of the unit than the caster.
			this.game.getHarmfulAreas().add(this.game, caster, X + 60, Y, 200, 0, 1);
			run(3);
			assertEquals(X + (casterType == ARCHMAGE ? fromArchmage : fromGrunt), unit.getMoveBehavior().getTarget().getX(), 1);
			this.game.removeUnit(unit);
			this.game.removeUnit(caster);
			run(2 * SECOND);
		}
	}

	@Test
	void aComputerUnitWithoutAWeaponStandsThroughTheFirstShards() {
		computer(false, false, false);
		final CUnit unit = create(PRIEST, COMPUTER, X, Y);
		final CUnit caster = create(ARCHMAGE, OWNER, X - 600, Y);
		run(10);
		// Not armed: no unit steps out of it yet, so the run is the answer to the hit.
		this.game.getHarmfulAreas().addUnarmed(this.game, caster, X, Y, 200, 3);
		hit(unit, caster, 500);
		run(SECOND);
		assertEquals(X, unit.getX(), 1);
	}

	@Test
	void theSpellOfAFriendSendsNoCommonUnitAway() {
		computer(false, false, false);
		final CUnit unit = create(PRIEST, COMPUTER, X, Y);
		final CUnit caster = create(ARCHMAGE, COMPUTER, X - 600, Y);
		this.game.getHarmfulAreas().add(this.game, caster, X, Y, 200, 0, 1);
		run(3);
		assertEquals(unit.getStopBehavior(), unit.getCurrentBehavior());
	}

	private CUnit hero(final War3ID type, final int owner, final float x) {
		final CUnit unit = create(type, owner, x, Y);
		unit.getAbilities().add(TestObjects.allocate(CAbilityHero.class));
		TestObjects.set(TestObjects.get(unit, "auto"), "autoAttack", false);
		return unit;
	}

	@Test
	void aHeroHurtByTheSpellOfAFriendLeavesTheMiddleOfIt() {
		computer(false, false, false);
		final CUnit unit = hero(FOOTMAN, COMPUTER, X);
		final CUnit caster = create(ARCHMAGE, COMPUTER, X - 600, Y);
		run(10);
		this.game.getHarmfulAreas().add(this.game, caster, X + 60, Y, 200, 0, 2);
		run(5);
		assertEquals(unit.getStopBehavior(), unit.getCurrentBehavior());
		hit(unit, caster, 900);
		run(8);
		assertEquals(X - 700, unit.getMoveBehavior().getTarget().getX(), 1);
	}

	@Test
	void aHeroStepsBackByItsOwnSwitch() {
		computer(true, false, true);
		final CUnit unit = hero(ARCHMAGE, COMPUTER, X);
		final CUnit grunt = attacker(GRUNT, X - 90);
		final CUnit enemyHero = hero(FOOTMAN, OWNER, X + 90);
		run(10);
		assertEquals(0, run(unit, grunt, 800));
		assertEquals(0, run(unit, grunt, 450));
		assertEquals(200, run(unit, grunt, 405), 1);
		unit.order(this.game, OrderIds.stop, null);
		run(1);
		assertEquals(190, run(unit, enemyHero, 800), 1);
	}

	@Test
	void aHeroBelowTwoHundredLifeStepsBackAfterEveryHit() {
		computer(true, false, true);
		final CUnit unit = hero(ARCHMAGE, COMPUTER, X);
		final CUnit grunt = attacker(GRUNT, X - 90);
		run(10);
		assertEquals(200, run(unit, grunt, 190), 1);
		unit.order(this.game, OrderIds.stop, null);
		run(1);
		assertEquals(200, run(unit, grunt, 150), 1);
	}

	/** A computer player's worker on its way to a gold mine 600 to its right. */
	private CUnit miner() {
		computer(true, true, false);
		final CUnitType type = type(PEASANT, 90);
		type.getClassifications().add(CUnitClassification.PEON);
		final CUnit mine = create(MINE, OWNER, X + 600, Y);
		mine.add(this.game, new CAbilityGoldMine(this.game.getHandleIdAllocator().createHandleId(), MINE, MINE, 10000, 1, 1));
		mine.setPaused(true, this.game);
		final CUnit worker = create(PEASANT, COMPUTER, X, Y);
		worker.add(this.game, new CAbilityHarvest(this.game.getHandleIdAllocator().createHandleId(), PEASANT, PEASANT, 1, 10,
				10, 100, 1));
		run(10);
		assertTrue(worker.order(this.game, OrderIds.harvest, mine));
		run(5);
		return worker;
	}

	private static boolean gathers(final CUnit worker) {
		return (worker.getCurrentBehavior() != null)
				&& (worker.getCurrentBehavior().getHighlightOrderId() == OrderIds.harvest);
	}

	@Test
	void aWorkerGoesBackToItsMineAfterEveryRun() {
		final CUnit worker = miner();
		final CUnit attacker = attacker(GRUNT, X - 90);
		for (int i = 0; i < 2; i++) {
			assertTrue(gathers(worker));
			hit(worker, attacker, 120);
			run(2);
			assertEquals(OrderIds.move, worker.getCurrentBehavior().getHighlightOrderId());
			run(SECOND);
		}
		assertTrue(gathers(worker));
	}

	@Test
	void aWorkerWithALoadBringsItHomeAfterItsRun() {
		final CUnit worker = miner();
		final CUnit attacker = attacker(GRUNT, X - 90);
		final CUnit hall = create(HALL, COMPUTER, X - 1500, Y);
		hall.add(this.game, new CAbilityReturnResources(this.game.getHandleIdAllocator().createHandleId(), HALL, HALL,
				EnumSet.of(ResourceType.GOLD)));
		hall.setPaused(true, this.game);
		worker.getFirstAbilityOfType(CAbilityHarvest.class).setCarriedResources(ResourceType.GOLD, 10);
		hit(worker, attacker, 120);
		run(2 * SECOND);
		assertEquals(OrderIds.returnresources, worker.getCurrentBehavior().getHighlightOrderId());
	}

	@Test
	void aWorkerWhoseHarvestAScriptRenewsOnItsRunStands() {
		final CUnit worker = miner();
		hit(worker, attacker(GRUNT, X - 90), 120);
		run(2);
		worker.remove(this.game, worker.getFirstAbilityOfType(CAbilityHarvest.class));
		worker.add(this.game, new CAbilityHarvest(this.game.getHandleIdAllocator().createHandleId(), PEASANT, PEASANT, 1,
				10, 10, 100, 1));
		run(4 * SECOND);
		assertEquals(worker.getStopBehavior(), worker.getCurrentBehavior());
	}

	@Test
	void aWorkerThatLostItsRepairWhileItRepairsRunsToo() {
		final CUnit worker = builder();
		final CUnit hall = create(HALL, COMPUTER, X + 100, Y);
		hall.setLife(this.game, 100);
		run(10);
		assertTrue(worker.order(this.game, OrderIds.repair, hall));
		run(SECOND);
		worker.remove(this.game, worker.getFirstAbilityOfType(CAbilityHumanRepair.class));
		hit(worker, attacker(GRUNT, X - 90), 120);
		run(2);
		assertEquals(OrderIds.move, worker.getCurrentBehavior().getHighlightOrderId());
		run(6 * SECOND);
		assertEquals(worker.getStopBehavior(), worker.getCurrentBehavior());
	}

	@Test
	void aWorkerSentSomewhereElseOnItsRunForgetsItsMine() {
		final CUnit worker = miner();
		hit(worker, attacker(GRUNT, X - 90), 120);
		run(2);
		worker.order(this.game, OrderIds.move, new AbilityPointTarget(X, Y + 200));
		run(4 * SECOND);
		assertEquals(worker.getStopBehavior(), worker.getCurrentBehavior());
	}

	/** A computer player's Peasant beside a hall of its own. */
	private CUnit builder() {
		computer(true, true, false);
		final CUnitType type = type(PEASANT, 90);
		type.getClassifications().add(CUnitClassification.PEON);
		TestObjects.set(type, "typeId", PEASANT);
		TestObjects.set(this.types.get(HALL), "repairTime", 60);
		TestObjects.set(this.types.get(HALL), "building", true);
		final CUnit worker = create(PEASANT, COMPUTER, X, Y);
		worker.add(this.game, new CAbilityHumanRepair(this.game.getHandleIdAllocator().createHandleId(), PEASANT, PEASANT,
				EnumSet.of(CTargetType.GROUND, CTargetType.STRUCTURE), 0f, 0.15f, 0.6f, 0.35f, 1.5f, 128f));
		return worker;
	}

	private void runsAndReturnsTo(final CUnit worker, final CUnit hall) {
		assertTrue(worker.getCurrentBehavior() instanceof AbstractCBehaviorRepair);
		hit(worker, attacker(GRUNT, X - 90), 120);
		run(2);
		assertEquals(OrderIds.move, worker.getCurrentBehavior().getHighlightOrderId());
		run(6 * SECOND);
		assertTrue(worker.getCurrentBehavior() instanceof AbstractCBehaviorRepair);
		assertEquals(hall, ((AbstractCBehaviorRepair) worker.getCurrentBehavior()).getTarget());
	}

	@Test
	void aWorkerGoesBackToItsRepairAfterItsRun() {
		final CUnit worker = builder();
		final CUnit hall = create(HALL, COMPUTER, X + 100, Y);
		hall.setLife(this.game, 100);
		run(10);
		assertTrue(worker.order(this.game, OrderIds.repair, hall));
		run(SECOND);
		runsAndReturnsTo(worker, hall);
		assertTrue(hall.getLife() > 101);
	}

	@Test
	void aWorkerGoesBackToTheBuildingItStartedAfterItsRun() {
		final CUnit worker = builder();
		final CUnit hall = create(HALL, COMPUTER, X + 100, Y);
		hall.setConstructing(true);
		hall.setConstructingPaused(true);
		run(10);
		// as after its order to place the building, which stays its last order
		worker.order(this.game, OrderIds.move, new AbilityPointTarget(X + 10, Y));
		worker.beginBehavior(this.game, worker.getFirstAbilityOfType(CAbilityHumanRepair.class).beginOwnBuilding(this.game,
				worker, COMPUTER, hall));
		run(SECOND);
		assertEquals(worker, hall.getWorker());
		runsAndReturnsTo(worker, hall);
		assertEquals(worker, hall.getWorker());
		assertEquals(0, hall.getPowerWorkers());
	}
}
