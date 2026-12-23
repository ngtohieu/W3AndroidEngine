package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CPlatformData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackNormal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CDestructableData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitRace;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** A flat map of 256 x 256 pathing cells with the real simulation, creeps, a hall and a few units of player 0. */
abstract class SimulationTestWorld {
	static final int CELLS = 256;
	static final float SIZE = CELLS * 32f;
	static final int PLAYERS = 16;
	static final int OWNER = 0;
	static final int CREEPS = PLAYERS - 4;
	static final War3ID HALL = War3ID.fromString("htow");
	static final War3ID TOWER = War3ID.fromString("hgtw");
	static final War3ID GNOLL = War3ID.fromString("ngno");
	static final War3ID FLYER = War3ID.fromString("nndk");
	static final War3ID MURLOC = War3ID.fromString("nmrl");
	static final War3ID GIANT = War3ID.fromString("nstw");
	static final War3ID STRONG = War3ID.fromString("nogl");
	static final War3ID WISP = War3ID.fromString("ewsp");
	static final War3ID ZEPPELIN = War3ID.fromString("nzep");
	static final int HALL_CELLS = 8;
	/** On the lines between the pathing squares of 64, as a hall stands. */
	static final float HALL_X = 2048;
	static final float HALL_Y = 4096;
	static final int SECOND = 20;
	private static final String SILENT = "silent ";

	final Map<War3ID, CUnitType> types = new HashMap<>();
	final Map<War3ID, CDestructableType> destructableTypes = new HashMap<>();
	CSimulation game;
	PathingGrid grid;

	final class Types extends CUnitData {
		private Types() {
			super(null, null, null, null, null, 0, 1);
		}

		@Override
		public CUnitType getUnitType(final War3ID rawcode) {
			return SimulationTestWorld.this.types.get(rawcode);
		}

		@Override
		public List<War3ID> getUpgradedFromTypeIds(final War3ID typeId) {
			return List.of();
		}

		@Override
		public float[] getTintingColor(final War3ID rawcode) {
			return new float[] { 1, 1, 1, 1 };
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
		public float getProjectileLaunchX(final War3ID typeId) {
			return 0;
		}

		@Override
		public float getProjectileLaunchY(final War3ID typeId) {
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
			addAbilities(simulation, unit, unitTypeInstance.getTypeId());
			for (final War3ID ability : unitTypeInstance.getAbilityList()) {
				unit.add(simulation, newAbility(ability, handleIdAllocator.createHandleId()));
			}
		}

		@Override
		public void applyPlayerUpgradesToUnit(final CSimulation simulation, final int playerIndex,
				final CUnitType unitTypeInstance, final CUnit unit) {
		}

		@Override
		public void unapplyPlayerUpgradesToUnit(final CSimulation simulation, final int playerIndex,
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
			final List<CUnitAttack> attacks = new ArrayList<>();
			type.getAttacks().forEach((attack) -> attacks.add(attack.copy()));
			unit.setUnitSpecificAttacks(attacks);
			unit.setUnitSpecificCurrentAttacks(attacks);
			return unit;
		}
	}

	private final class DestructableTypes extends CDestructableData {
		private DestructableTypes() {
			super(null, null);
		}

		@Override
		public boolean hasType(final War3ID typeId) {
			return SimulationTestWorld.this.destructableTypes.containsKey(typeId);
		}

		@Override
		public CDestructableType getUnitType(final War3ID rawcode) {
			return SimulationTestWorld.this.destructableTypes.get(rawcode);
		}

		@Override
		public CDestructable create(final CSimulation simulation, final War3ID typeId, final float x, final float y,
				final HandleIdAllocator handleIdAllocator, final PathingGrid.RemovablePathingMapInstance pathingInstance,
				final PathingGrid.RemovablePathingMapInstance pathingInstanceDeath) {
			final CDestructableType type = getUnitType(typeId);
			return new CDestructable(handleIdAllocator.createHandleId(), x, y, type.getMaxLife(), type, pathingInstance,
					pathingInstanceDeath);
		}
	}

	private final class AbilityData extends CAbilityData {
		private AbilityData() {
			super(null, 0, null);
		}

		@Override
		public CAbilityType<?> getAbilityType(final War3ID alias) {
			return null;
		}

		@Override
		public CAbility createAbility(final War3ID ability, final int handleId) {
			return newAbility(ability, handleId);
		}

		@Override
		public GameObject getEditorData(final String id) {
			return null;
		}
	}

	/** An ability a type has in its ability list. */
	CAbility newAbility(final War3ID ability, final int handleId) {
		throw new IllegalArgumentException(ability.toString());
	}

	/** The abilities a unit of the type has besides moving and attacking. */
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
	}

	/** Does nothing, and every part of it that it gives away does nothing either. */
	static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> silentAnswer(proxy, method, args)));
	}

	private static Object silentAnswer(final Object proxy, final Method method, final Object[] args) {
		switch (method.getName()) {
		case "equals":
			return proxy == args[0];
		case "hashCode":
			return System.identityHashCode(proxy);
		default:
			final Class<?> result = method.getReturnType();
			return result.isInterface() ? silent(result)
					: result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
		}
	}

	@BeforeEach
	void setUp() throws IOException {
		type(HALL, true, 0, 0, 0);
		type(TOWER, true, 0, 0, 700);
		type(GNOLL, false, 1, 500, 100);
		type(MURLOC, false, 3, 200, 100);
		type(GIANT, false, 7, 200, 100);
		type(STRONG, false, 7, 500, 100);
		type(WISP, false, 1, 0, 0);
		TestObjects.set(type(ZEPPELIN, false, 1, 0, 0), "movementType", MovementType.FLY);
		TestObjects.set(this.types.get(ZEPPELIN), "targetedAs", EnumSet.of(CTargetType.AIR));
		TestObjects.set(type(FLYER, false, 3, 500, 300), "movementType", MovementType.FLY);
		makeGame();
	}

	CUnitType type(final War3ID id, final boolean building, final int level, final float acquisition,
			final int attackRange) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		for (final String list : new String[] { "attacks", "upgradesUsed", "dependencyOr", "abilityList",
				"structuresBuilt", "requirements", "unitsTrained", "researchesAvailable", "upgradesTo", "itemsSold",
				"itemsMade", "unitsSold" }) {
			TestObjects.set(type, list, new ArrayList<>());
		}
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(building ? CTargetType.STRUCTURE : CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "typeId", id);
		TestObjects.set(type, "unitRace", CUnitRace.HUMAN);
		TestObjects.set(type, "lifeRegenType", CRegenType.NONE);
		TestObjects.set(type, "movementType", building ? MovementType.DISABLED : MovementType.FOOT);
		TestObjects.set(type, "collisionSize", building ? 72f : 16f);
		TestObjects.set(type, "defaultAcquisitionRange", acquisition);
		TestObjects.set(type, "turnRate", 0.5f);
		TestObjects.set(type, "propWindow", 60f);
		TestObjects.set(type, "buildTime", 60);
		TestObjects.set(type, "level", level);
		TestObjects.set(type, "speed", building ? 0 : 270);
		TestObjects.set(type, "building", building);
		TestObjects.set(type, "canSleep", !building);
		if (building) {
			final int[] pixels = new int[HALL_CELLS * HALL_CELLS];
			Arrays.fill(pixels, 0xFFFF00FF);
			TestObjects.set(type, "buildingPathingPixelMap", new ArgbImage(HALL_CELLS, HALL_CELLS, pixels));
		}
		if (attackRange > 0) {
			TestObjects.set(type, "attacksEnabled", 1);
			type.getAttacks().add(new CUnitAttackNormal(0.3f, 0.3f, CAttackType.NORMAL, 1.5f, 0, 1, 1, 0, attackRange, 0,
					true, EnumSet.of(CTargetType.GROUND, CTargetType.STRUCTURE), "", CWeaponType.NORMAL,
					EnumSet.noneOf(SecondaryTag.class)));
		}
		this.types.put(id, type);
		return type;
	}

	void makeGame() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		this.game = TestObjects.allocate(CSimulation.class);
		for (final String list : new String[] { "units", "newUnits", "removedUnits", "destructables", "removedDestructables",
				"projectiles", "newProjectiles", "unitInRangeEvents", "addedTimers", "addedOnTickTriggers",
				"removedOnTickTriggers", "postUpdateCallbacks", "runningPostUpdateCallbacks", "scriptTextTags",
				"timeOfDayVariableEvents", "gameStateVariableEvents", "spellEffectListeners" }) {
			TestObjects.set(this.game, list, new ArrayList<>());
		}
		TestObjects.set(this.game, "onTickTriggers", new LinkedList<>());
		for (final String map : new String[] { "handleIdToUnit", "handleIdToItem", "handleIdToDestructable",
				"handleIdToAbility", "startTypeLastIndices", "queuedRequirementUpdates", "flyHeightChanges",
				"facingTurns" }) {
			TestObjects.set(this.game, map, new HashMap<>());
		}
		final Rectangle map = new Rectangle(0, 0, SIZE, SIZE);
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "cheatBuildSpeed", 1f);
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "terrainDeformations", new CTerrainDeformations());
		TestObjects.set(this.game, "unitSlots", new CUnitSlots());
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(map, 64f));
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "regionManager", new CRegionManager(map, this.grid));
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "platformData", new CPlatformData());
		TestObjects.set(this.game, "globalScope", new JassProgram().getGlobalScope());
		TestObjects.set(this.game, "unitData", new Types());
		TestObjects.set(this.game, "destructableData", new DestructableTypes());
		TestObjects.set(this.game, "destructableChanges", new CDestructableChanges());
		TestObjects.set(this.game, "ownedTreeSet", new HashSet<>());
		final AbilityData abilityData = TestObjects.allocate(AbilityData.class);
		TestObjects.set(abilityData, "this$0", this);
		TestObjects.set(this.game, "abilityData", abilityData);
		TestObjects.set(this.game.getUnitData(), "abilityData", abilityData);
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
					if (method.getName().equals("createItem")) {
						return this.game.internalCreateItem((War3ID) args[1], (Float) args[2], (Float) args[3]);
					}
					if (method.getName().equals("createDestructable")) {
						return spawn((War3ID) args[0], (Float) args[1], (Float) args[2], (Float) args[3]);
					}
					return silentAnswer(proxy, method, args);
				}));
		TestObjects.set(this.game, "commandErrorListener", silent(CommandErrorListener.class));
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "gameDayLength", 480f);
		TestObjects.set(constants, "gameDayHours", 24f);
		TestObjects.set(constants, "dawnTimeGameHours", 6f);
		TestObjects.set(constants, "duskTimeGameHours", 18f);
		TestObjects.set(constants, "guardDistance", 600f);
		TestObjects.set(constants, "maxGuardDistance", 1000f);
		TestObjects.set(constants, "guardReturnTime", 5f);
		TestObjects.set(constants, "attackHalfAngle", 0.5f);
		TestObjects.set(constants, "maxUnitSpeed", 400f);
		TestObjects.set(constants, "maxBldgSpeed", 400f);
		TestObjects.set(constants, "upkeepUsage", new int[0]);
		TestObjects.set(constants, "upkeepGoldTax", new float[] { 0f });
		TestObjects.set(constants, "upkeepLumberTax", new float[] { 0f });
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

	CUnit create(final War3ID type, final int owner, final float x, final float y) {
		final CUnit unit = this.game.createUnit(type, owner, x, y, 270);
		return unit;
	}

	/** A type of trees, gates and the like. The pathing is what it closes while it stands and once it is dead, or null. */
	CDestructableType destructableType(final War3ID id, final CTargetType targetedAs, final float life,
			final float occluderHeight, final ArgbImage pathing, final ArgbImage deathPathing) {
		final CDestructableType type = new CDestructableType(id, id.toString(), life, EnumSet.of(targetedAs), "Wood", 0, 0, 0,
				0, occluderHeight, pathing, deathPathing);
		this.destructableTypes.put(id, type);
		return type;
	}

	/** Cells closed to walking and building. */
	static ArgbImage closed(final int columns, final int rows) {
		final int[] pixels = new int[columns * rows];
		Arrays.fill(pixels, 0xFFFF00FF);
		return new ArgbImage(columns, rows, pixels);
	}

	CDestructable destructable(final War3ID type, final float x, final float y) {
		return this.game.createDestructable(type, x, y, 270, 1, 0);
	}

	private CDestructable spawn(final War3ID id, final float x, final float y, final float facing) {
		final CDestructableType type = this.destructableTypes.get(id);
		final PathingGrid.RemovablePathingMapInstance pathing = type.getPathingPixelMap() == null ? null
				: this.grid.createRemovablePathingOverlayTexture(x, y, (int) facing, type.getPathingPixelMap());
		if (pathing != null) {
			pathing.add();
		}
		return this.game.internalCreateDestructable(id, x, y, pathing, type.getPathingDeathPixelMap() == null ? null
				: this.grid.createRemovablePathingOverlayTexture(x, y, (int) facing, type.getPathingDeathPixelMap()));
	}

	CUnit creep(final War3ID type, final float distance) {
		return create(type, CREEPS, HALL_X + distance, HALL_Y);
	}

	CUnit hall() {
		return create(HALL, OWNER, HALL_X, HALL_Y);
	}

	static CUnit targetOf(final CUnit creep) {
		return creep.getCurrentBehavior() == creep.getStopBehavior() ? null
				: (CUnit) creep.getAttackBehavior().getTarget();
	}

	void run(final int steps) {
		for (int i = 0; i < steps; i++) {
			this.game.update();
		}
	}

	String describe(final CUnit worker) {
		return worker.getHandleId() + " at " + worker.getX() + "," + worker.getY() + (worker.isHidden() ? " hidden" : "")
				+ (worker.isPaused() ? " paused" : "") + (worker.isInvulnerable() ? " invulnerable" : "") + " "
				+ (worker.getCurrentBehavior() == null ? "dead" : worker.getCurrentBehavior().getClass().getSimpleName());
	}

	String describe(final List<CUnit> workers) {
		final StringBuilder state = new StringBuilder("gold " + this.game.getPlayer(OWNER).getGold()
				+ " lumber " + this.game.getPlayer(OWNER).getLumber());
		workers.forEach((worker) -> state.append(", ").append(describe(worker)));
		return state.toString();
	}

	/** Shown, to be hurt, idle, and it obeys. */
	void assertFree(final List<CUnit> workers, final String when) {
		for (final CUnit worker : workers) {
			if (worker.isDead() || worker.isRemovedFromGame()) {
				continue;
			}
			assertFalse(worker.isHidden() || worker.isPaused() || worker.isInvulnerable(), when + ": " + describe(worker));
			assertTrue(worker.isIdleForAttack(), when + ": " + describe(worker));
			final float x = worker.getX();
			assertTrue(worker.order(this.game, OrderIds.move,
					new AbilityPointTarget(x + 700, 2000)), when);
		}
		run(SECOND);
		for (final CUnit worker : workers) {
			assertTrue(worker.isDead() || worker.isRemovedFromGame()
					|| (worker.getCurrentBehavior() == worker.getMoveBehavior()), when + ": " + describe(worker));
		}
	}

	void setDay(final boolean day) {
		TestObjects.set(this.game, "currentGameDayTimeElapsed", day ? 240f : 0f);
		TestObjects.set(this.game, "daytime", day);
	}

	/** Trees from the first to the last cell, both included. */
	void trees(final int minX, final int minY, final int maxX, final int maxY) {
		for (int y = minY; y <= maxY; y++) {
			for (int x = minX; x <= maxX; x++) {
				this.grid.setCellPathing(x, y, PathingFlags.UNWALKABLE);
			}
		}
	}

	/** Trees across the way between the hall and a creep, this many cells to either side of it. */
	void treeLine(final int half) {
		final int x = this.grid.getCellX(HALL_X + 700);
		final int y = this.grid.getCellY(HALL_Y);
		trees(x, y - half, x + 1, y + half);
	}

	/** What else of the map's data the game refers to. */
	void notSavedToo(final Map<String, Object> notSaved) {
	}

	/** Saves the game and goes on with the loaded one. What the map and its data hold is not saved. */
	void saveAndLoad() throws IOException {
		final Map<String, Object> notSaved = new HashMap<>();
		for (final String field : new String[] { "simulationRenderController", "unitData", "abilityData", "gameplayConstants",
				"globalScope", "terrainData", "commandErrorListener", "destructableData", "itemData" }) {
			notSaved.put(field, TestObjects.get(this.game, field));
		}
		notSavedToo(notSaved);
		this.types.forEach((id, type) -> notSaved.put(id.toString(), type));
		this.destructableTypes.forEach((id, type) -> notSaved.put("destructable " + id, type));
		// as in a real save, where the constants of a class come back by their names
		for (final Field field : CUnit.class.getDeclaredFields()) {
			if (field.getType() == StateModBuff.class && Modifier.isStatic(field.getModifiers())) {
				field.setAccessible(true);
				try {
					notSaved.put(field.getName(), field.get(null));
				}
				catch (final IllegalAccessException e) {
					throw new IllegalStateException(e);
				}
			}
		}
		final SavedObjectGraph.Rules rules = new SavedObjectGraph.Rules() {
			@Override
			public String externalName(final Object object) {
				for (final Map.Entry<String, Object> entry : notSaved.entrySet()) {
					if (entry.getValue() == object) {
						return entry.getKey();
					}
				}
				return Proxy.isProxyClass(object.getClass()) ? SILENT + object.getClass().getInterfaces()[0].getName() : null;
			}

			@Override
			public boolean isInPlace(final Object object) {
				return false;
			}

			@Override
			public boolean isDropped(final Object object) {
				return false;
			}

			@Override
			public Object replace(final Object object) {
				return object;
			}

			@Override
			public Object resolveExternal(final String name) {
				if (name.startsWith(SILENT)) {
					try {
						return silent(Class.forName(name.substring(SILENT.length())));
					}
					catch (final ClassNotFoundException e) {
						throw new IllegalStateException(e);
					}
				}
				return notSaved.get(name);
			}

			@Override
			public void reportDropped(final Class<?> holder, final String field, final Object object) {
			}
		};
		final ByteArrayOutputStream saved = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer = new SavedObjectGraph.Writer(rules, new DataOutputStream(saved));
		this.game.getHandleIdAllocator().beginSave();
		writer.writeRoot(this.game);
		this.game = (CSimulation) new SavedObjectGraph.Reader(rules, writer.finishTable(),
				new DataInputStream(new ByteArrayInputStream(saved.toByteArray()))).readRoot();
		TestObjects.set(this.game, "simulationRenderController", notSaved.get("simulationRenderController"));
		TestObjects.set(this.game, "commandErrorListener", notSaved.get("commandErrorListener"));
		TestObjects.set(this.game, "destructableChanges", new CDestructableChanges());
		this.grid = this.game.getPathingGrid();
		for (final CUnit unit : this.game.getUnitsIncludingNew()) {
			unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		}
	}
}
