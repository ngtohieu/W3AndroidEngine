package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CHarmfulAreas;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CPlayerStateListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainDeformations;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderDupe;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.definitions.impl.CAbilityTypeDefinitionAbilityTemplateBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** A small game for the building blocks of abilities: units, timers and the abilities of the behavior files. */
public final class BuilderBench {
	public static final int CAST_ID = 1;

	public final CSimulation game;
	public final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, 4096, 4096), 64f);
	public final Map<String, Object> store = new HashMap<>();
	public final List<BenchUnit> created = new ArrayList<>();
	/** Who sent each missile, in order. */
	public final List<CUnit> missileSources = new ArrayList<>();
	/** What the game asked the picture to show: the call, then its values. */
	public final List<List<Object>> drawn = new ArrayList<>();
	/** When there is a list, missiles wait in it for their hit instead of arriving at once. */
	public List<Runnable> flying;
	private final CPlayer player = TestObjects.allocate(CPlayer.class);
	public final Random random = new Random(1);
	public AbilityBuilderConfiguration config;
	private final Map<String, AbilityBuilderConfiguration> configs = new HashMap<>();
	/** The cast range an action gave the ability. */
	public float castRange;
	/** The object data and the cooldown of the abilities made next. */
	public final Map<String, String> fields = new HashMap<>();
	public float cooldown;
	/** The data fields of the levels above the first when they differ. */
	public String[] laterLevels;
	private final HandleIdAllocator handles = new HandleIdAllocator();
	private static final int START_TICK = 100;
	private int tick = START_TICK;
	private Map<String, AbilityBuilderParser> parsers;

	public BuilderBench() {
		final BenchSimulation game = TestObjects.allocate(BenchSimulation.class);
		game.bench = this;
		this.game = game;
		makeCollections(CSimulation.class, game);
		makeCollections(CPlayer.class, this.player);
		TestObjects.set(this.player, "stateNotifier", new CPlayerStateListener.CPlayerStateNotifier());
		TestObjects.set(this.player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.player, "scores", new int[64]);
		TestObjects.set(this.player, "alliances", new EnumSet<?>[] { EnumSet.allOf(CAllianceType.class) });
		TestObjects.set(game, "worldCollision", this.collision);
		TestObjects.set(game, "handleIdAllocator", this.handles);
		TestObjects.set(game, "seededRandom", this.random);
		TestObjects.set(game, "gameTurnTick", this.tick);
		TestObjects.set(game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		TestObjects.set(game, "gameData", new GameDataConstants(29, null, 16, null, false, false, false, 0, false, false));
		final BenchUnitData unitData = TestObjects.allocate(BenchUnitData.class);
		unitData.types = new HashMap<>();
		TestObjects.set(game, "unitData", unitData);
		TestObjects.set(game, "pathingGrid", TestObjects.allocate(OpenGround.class));
		TestObjects.set(game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(game, "terrainDeformations", new CTerrainDeformations());
		TestObjects.set(game, "timerQueue", new CTimerQueue());
		TestObjects.set(game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(game, "addedTimers", new ArrayList<CTimer>());
		TestObjects.set(game, "simulationRenderController",
				Proxy.newProxyInstance(SimulationRenderController.class.getClassLoader(),
						new Class<?>[] { SimulationRenderController.class },
						(proxy, method, arguments) -> {
							final List<Object> call = new ArrayList<>(Arrays.asList(method.getName()));
							call.addAll(Arrays.asList(arguments == null ? new Object[0] : arguments));
							this.drawn.add(call);
							return method.getReturnType().isInterface() ? quiet(method.getReturnType()) : null;
						}));
	}

	/** A drawn part whose calls do nothing. */
	private static Object quiet(final Class<?> type) {
		return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, arguments) -> null);
	}

	/** What is made without its constructor has none of its lists and maps yet. */
	private static <T> void makeCollections(final Class<T> type, final T object) {
		try {
			for (final Field field : type.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers())) {
					continue;
				}
				field.setAccessible(true);
				if (field.getType() == List.class) {
					field.set(object, new ArrayList<>());
				}
				else if (field.getType() == Map.class) {
					field.set(object, new HashMap<>());
				}
				else if (field.getType() == LongMap.class) {
					field.set(object, new LongMap<>());
				}
				else if (field.getType() == Set.class) {
					field.set(object, new HashSet<>());
				}
			}
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
	}

	public static CUnitType unitType() {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "dependencyOr", new ArrayList<>());
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		return type;
	}

	@SuppressWarnings("unchecked")
	public BenchUnit unit(final float x, final float y) {
		final BenchUnit unit = new BenchUnit(this.handles.createHandleId(), x, y);
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		unit.setVertexColor(new float[] { 1, 1, 1, 1 });
		TestObjects.set(unit, "unitSpecificAttacks", new ArrayList<>());
		TestObjects.set(TestObjects.get(unit, "orders"), "currentBehavior", TestObjects.get(unit, "stopBehavior"));
		this.collision.addUnit(unit);
		((Map<Integer, CUnit>) TestObjects.get(this.game, "handleIdToUnit")).put(unit.getHandleId(), unit);
		return unit;
	}

	/** An action, condition or value from its text in a behavior file; quotes may be single ones. */
	public static <T> T json(final Class<T> type, final String text) {
		return AbilityBuilderGsonBuilder.create().fromJson(text, type);
	}

	/** Reads the ability from the behavior files; the data fields are A, B, ... of its only level. */
	public void ability(final String id, final float area, final float duration, final String... data) {
		this.config = config(id);
		final War3ID alias = War3ID.fromString(id);
		this.store.put(ABLocalStoreKeys.ALIAS, alias);
		this.store.put(ABLocalStoreKeys.CODE, alias);
		this.store.put(ABLocalStoreKeys.CURRENTLEVEL, 1);
		this.store.put(ABLocalStoreKeys.ISABILITYLEVELED, false);
		this.store.put(ABLocalStoreKeys.ISABILITYMAGIC, true);
		this.store.put(ABLocalStoreKeys.ISABILITYPHYSICAL, false);
		this.store.put(ABLocalStoreKeys.LEVELDATA,
				Collections.singletonList(new CAbilityTypeAbilityBuilderLevelData(EnumSet.noneOf(CTargetType.class),
						area, 600, 0, 0, duration, duration,
						Arrays.asList(War3ID.fromString("Bfir"), War3ID.fromString("Bsec"), War3ID.fromString("Bthi")),
						Arrays.asList(War3ID.fromString("Xfir")), 0, Arrays.asList(data), War3ID.fromString("hfoo"),
						null)));
		this.store.put(ABLocalStoreKeys.ABILITY,
				Proxy.newProxyInstance(AbilityBuilderActiveAbility.class.getClassLoader(),
						new Class<?>[] { AbilityBuilderActiveAbility.class }, (proxy, method, arguments) -> {
							switch (method.getName()) {
							case "getArea":
								return area;
							case "setCastRange":
								this.castRange = (Float) arguments[0];
								return null;
							case "getCastTime":
								return 1f;
							case "getConfig":
								return this.config;
							case "getAlias":
							case "getCode":
								return alias;
							case "getTargetsAllowed":
								return EnumSet.noneOf(CTargetType.class);
							case "isMagic":
								return true;
							case "isPhysical":
							case "isUniversal":
								return false;
							case "equals":
								return proxy == arguments[0];
							case "hashCode":
								return 1;
							case "toString":
								return id;
							default:
								throw new UnsupportedOperationException(method.getName());
							}
						}));
	}

	/** An ability of the behavior files as the game makes it, on the unit; the data fields are A, B, ... of each level. */
	public CAbility realAbility(final String id, final BenchUnit unit, final int levels, final String... data) {
		final CAbility ability = abilityType(id, id, levels, data).createAbility(this.handles.createHandleId());
		unit.add(this.game, ability);
		return ability;
	}

	/** The type the game makes from a behavior for an ability of the object data. */
	public CAbilityTypeAbilityBuilder abilityType(final String id, final String aliasId, final int levels,
			final String... data) {
		this.config = this.configs.computeIfAbsent(id, this::config);
		final War3ID alias = War3ID.fromString(aliasId);
		final List<CAbilityTypeAbilityBuilderLevelData> levelData = new ArrayList<>();
		for (int i = 0; i < levels; i++) {
			levelData.add(new CAbilityTypeAbilityBuilderLevelData(EnumSet.noneOf(CTargetType.class), 200, 600, 0, this.cooldown,
					10, 10, Arrays.asList(War3ID.fromString("Bfir"), War3ID.fromString("Bsec"), War3ID.fromString("Bthi")),
					Arrays.asList(War3ID.fromString("Xfir")), 0,
					Arrays.asList((i > 0) && (this.laterLevels != null) ? this.laterLevels : data),
					War3ID.fromString("hfoo"), null));
		}
		final Element editorData = new Element(id, new DataTable(null));
		this.fields.forEach(editorData::setField);
		return new CAbilityTypeAbilityBuilder(alias, alias, editorData, levelData, this.config);
	}

	/** An ability the behavior files make from a template, of a type the game knows; its object data are the fields. */
	@SuppressWarnings("unchecked")
	public CLevelingAbility templateAbility(final String id) {
		final War3ID alias = War3ID.fromString(id);
		final Element editorData = new Element(id, new DataTable(null));
		editorData.setField("code", id);
		this.fields.forEach(editorData::setField);
		final CAbilityType<?> type = new CAbilityTypeDefinitionAbilityTemplateBuilder(parsers().get(id)).createAbilityType(alias,
				editorData);
		final CAbilityData abilityData = TestObjects.allocate(CAbilityData.class);
		TestObjects.set(abilityData, "aliasToAbilityType", new HashMap<>(Collections.singletonMap(alias, type)));
		TestObjects.set(this.game, "abilityData", abilityData);
		return (CLevelingAbility) type.createAbility(this.handles.createHandleId());
	}

	/** The ids of all abilities of the behavior files. */
	public static List<String> ids() {
		final List<String> ids = new ArrayList<>(parsers().keySet());
		Collections.sort(ids);
		return ids;
	}

	private static Map<String, AbilityBuilderParser> parsers() {
		final Map<String, AbilityBuilderParser> parsers = new HashMap<>();
		try (DirectoryStream<Path> files = Files.newDirectoryStream(Path.of("assets/abilityBehaviors"), "*.json")) {
			for (final Path file : files) {
				try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
					for (final AbilityBuilderParser parser : AbilityBuilderGsonBuilder.create()
							.fromJson(reader, AbilityBuilderFile.class).getAbilityList()) {
						for (final AbilityBuilderDupe dupe : parser.getIds()) {
							parsers.put(dupe.getId(), parser);
						}
					}
				}
			}
		}
		catch (final IOException exc) {
			throw new IllegalStateException(exc);
		}
		return parsers;
	}

	private AbilityBuilderConfiguration config(final String id) {
		if (this.parsers == null) {
			this.parsers = parsers();
		}
		final Map<String, AbilityBuilderParser> parsers = this.parsers;
		final AbilityBuilderParser parser = parsers.get(id);
		if (parser.getParentId() != null) {
			parser.updateFromParent(parsers.get(parser.getParentId()));
		}
		for (final AbilityBuilderDupe dupe : parser.getIds()) {
			if (dupe.getId().equals(id)) {
				return new AbilityBuilderConfiguration(parser, dupe);
			}
		}
		throw new IllegalArgumentException(id);
	}

	public void run(final List<ABAction> actions, final CUnit caster) {
		for (final ABAction action : actions) {
			action.runAction(this.game, caster, this.store, CAST_ID);
		}
	}

	public void run(final String action, final CUnit caster) {
		json(ABAction.class, action).runAction(this.game, caster, this.store, CAST_ID);
	}

	/** Runs the timers of this many game steps. */
	public void steps(final int count) {
		for (int i = 0; i < count; i++) {
			TestObjects.set(this.game, "gameTurnTick", ++this.tick);
			TestObjects.call(this.game, "fireDueTimers", new Class<?>[0]);
		}
	}

	/** A unit that keeps the damage it is dealt, by game step, instead of taking it. */
	public final class BenchUnit extends CUnit {
		public final List<Integer> damageSteps = new ArrayList<>();
		public final List<Float> damages = new ArrayList<>();
		public final List<Boolean> unanswered = new ArrayList<>();
		public boolean blocksSpells;
		public boolean killed;
		public int reachesAsked;

		private BenchUnit(final int handleId, final float x, final float y) {
			super(handleId, 0, x, y, 100f, War3ID.fromString("hfoo"), 0f, 50f, 100, 1f, 50, 270, 522, 0, unitType());
		}

		@Override
		public float damage(final CSimulation simulation, final CUnit source, final CDamageFlags flags,
				final CAttackType attackType, final CDamageType damageType, final String weaponSoundType,
				final float damage) {
			this.damageSteps.add(BuilderBench.this.tick - START_TICK);
			this.damages.add(damage);
			this.unanswered.add(flags.isUnanswered());
			return damage;
		}

		@Override
		public boolean canReach(final AbilityTarget target, final float range) {
			this.reachesAsked++;
			return super.canReach(target, range);
		}

		/** Only the id: the rest of a unit type comes from the object data. */
		@Override
		public void setTypeId(final CSimulation game, final War3ID typeId, final boolean keepRatios,
				final boolean updateArt) {
			TestObjects.set(this, "typeId", typeId);
		}

		@Override
		public void kill(final CSimulation simulation) {
			this.killed = true;
		}

		@Override
		public boolean checkForAbilityEffectReaction(final CSimulation simulation, final CUnit source,
				final CAbility ability) {
			return !this.blocksSpells;
		}
	}

	private static final class OpenGround extends PathingGrid {
		private OpenGround() {
			super(null, null);
		}

		@Override
		public boolean isPathable(final float x, final float y, final PathingType pathingType) {
			return true;
		}

		@Override
		public boolean isPathable(final float x, final float y, final MovementType pathingType) {
			return true;
		}
	}

	/** Every id is a unit type of its own. */
	private static final class BenchUnitData extends CUnitData {
		private Map<War3ID, CUnitType> types;

		private BenchUnitData() {
			super(null, null, null, null, null, 0, 0);
		}

		@Override
		public float[] getTintingColor(final War3ID rawcode) {
			return new float[] { 1, 1, 1, 1 };
		}

		@Override
		public CUnitType getUnitType(final War3ID typeId) {
			return this.types.computeIfAbsent(typeId, id -> {
				final CUnitType type = unitType();
				TestObjects.set(type, "typeId", id);
				return type;
			});
		}
	}

	/** Every missile of an ability arrives at once. */
	private static final class BenchSimulation extends CSimulation {
		private BuilderBench bench;

		private BenchSimulation() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
		}

		@Override
		public CPlayer getPlayer(final int index) {
			return this.bench.player;
		}

		@Override
		public CUnit createUnitSimple(final War3ID typeId, final int playerIndex, final float x, final float y,
				final float facing) {
			final BenchUnit unit = this.bench.unit(x, y);
			this.bench.created.add(unit);
			return unit;
		}

		@Override
		public boolean isTerrainWalkable(final float x, final float y) {
			return true;
		}

		@Override
		public void unitSummoned(final CUnit summoner, final CUnit summoned) {
		}

		@Override
		public void removeUnit(final CUnit unit) {
		}

		@Override
		public CAbilityProjectile createProjectile(final CUnit source, final War3ID spellAlias, final float launchX,
				final float launchY, final float launchFacing, final Float speed, final Boolean homing,
				final AbilityTarget target, final CAbilityProjectileListener projectileListener, final double hitQuantum,
				final int spellHitEvents) {
			this.bench.missileSources.add(source);
			final CAbilityProjectile projectile = TestObjects.allocate(CAbilityProjectile.class);
			projectileListener.onLaunch(this, projectile, target);
			if (this.bench.flying == null) {
				projectileListener.onHit(this, projectile, target);
			}
			else {
				this.bench.flying.add(() -> projectileListener.onHit(this, projectile, target));
			}
			return projectile;
		}
	}
}
