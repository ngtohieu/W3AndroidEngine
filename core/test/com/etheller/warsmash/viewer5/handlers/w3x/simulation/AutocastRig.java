package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.moonwell.CAbilityMoonWell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityWeb;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveUnitTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderGenericActive;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.AbilityBuilderGsonBuilder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderDupe;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderFile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CPlayerStateListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** A small open field with units that cast the autocast abilities of the shipped ability files, stepped tick by tick. */
final class AutocastRig {
	static final War3ID BUFF = War3ID.fromString("Btst");
	/** The last four are the neutral players. */
	private static final int PLAYERS = 8;
	private static final Map<String, Object[]> CONFIGS = new HashMap<>();

	static final class Game extends CSimulation {
		private Game() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
					null);
		}

		@Override
		public boolean isUnitVisionShared(final CUnit unit, final CPlayer player) {
			return true;
		}
	}

	static final class NoAbilityData extends CAbilityData {
		private NoAbilityData() {
			super(null, 0, null);
		}

		@Override
		public GameObject getEditorData(final String alias) {
			return null;
		}
	}

	/** A unit that notes when its casts begin, take effect and end; its walks only take it to its target. */
	static final class Unit extends CUnit {
		final List<String> log = new ArrayList<>();
		private Unit(final int handleId, final int playerIndex, final float x, final float y, final CUnitType type) {
			super(handleId, playerIndex, x, y, 100, War3ID.fromString("hmpr"), 0, 100, 100, 0, 1000, 270, 522, 0, type);
		}

		@Override
		public void fireSpellEvents(final CSimulation game, final JassGameEventsWar3 event, final CAbility ability,
				final AbilityTarget target) {
			this.log.add(event.name().substring("EVENT_UNIT_SPELL_".length()) + "@" + game.getGameTurnTick()
					+ ((target instanceof CUnit) ? " " + ((CUnit) target).getHandleId() : ""));
		}

		List<String> casts() {
			final List<String> casts = new ArrayList<>();
			for (final String line : this.log) {
				if (line.startsWith("CHANNEL@")) {
					casts.add(line.substring("CHANNEL@".length()));
				}
			}
			return casts;
		}
	}

	final Game game = TestObjects.allocate(Game.class);
	final List<Unit> units = new ArrayList<>();
	private final Map<Integer, CAbility> abilities = new HashMap<>();
	private final Map<Integer, CUnit> unitsById = new HashMap<>();
	private int nextHandleId = 1;

	AutocastRig() {
		this("");
	}

	AutocastRig(final String misc) {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try {
			table.readTXT(new ByteArrayInputStream(
					("[Misc]\nSpellCastRangeBuffer=300\n" + misc).getBytes(StandardCharsets.UTF_8)), true);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
		set("gameTurnTick", 100);
		set("timerFiringExactTime", Double.NaN);
		set("addedTimers", new ArrayList<>());
		set("spellEffectListeners", new ArrayList<>());
		set("eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		set("gameplayConstants", new CGameplayConstants(table));
		set("handleIdAllocator", new HandleIdAllocator());
		set("abilityData", TestObjects.allocate(NoAbilityData.class));
		set("gameData", TestObjects.allocate(GameDataConstants.class));
		set("handleIdToAbility", this.abilities);
		final PathingGrid pathingGrid = TestObjects.allocate(PathingGrid.class);
		TestObjects.set(pathingGrid, "centerOffset", new float[] { 0, 0 });
		set("pathingGrid", pathingGrid);
		set("worldCollision", new CWorldCollision(new Rectangle(-4096, -4096, 8192, 8192), 64f));
		set("simulationRenderController", quiet(SimulationRenderController.class));
		set("projectiles", new ArrayList<>());
		set("channelOrderTakesPoint", new HashMap<>());
		set("newProjectiles", new ArrayList<>());
		set("units", this.units);
		set("computerCasting", new CComputerCasting());
		set("newUnits", new ArrayList<>());
		set("handleIdToUnit", this.unitsById);
		set("seededRandom", new java.util.Random(1));
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < PLAYERS; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			final EnumSet<?>[] alliances = new EnumSet<?>[PLAYERS];
			for (int j = 0; j < PLAYERS; j++) {
				alliances[j] = (i == j) ? EnumSet.allOf(CAllianceType.class) : EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "alliances", alliances);
			TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
			TestObjects.set(player, "disabledAbilities", new java.util.HashSet<>());
			TestObjects.set(player, "stateNotifier", new CPlayerStateListener.CPlayerStateNotifier());
			players.add(player);
		}
		set("players", players);
	}

	private void set(final String field, final Object value) {
		TestObjects.set(this.game, field, value);
	}

	private static <T> T quiet(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> method.getReturnType().isInterface() ? quiet(method.getReturnType()) : null));
	}

	void ally(final int player, final int other, final CAllianceType... types) {
		((EnumSet<?>[]) TestObjects.get(this.game.getPlayer(player), "alliances"))[other] = (types.length == 0)
				? EnumSet.noneOf(CAllianceType.class)
				: EnumSet.copyOf(Arrays.asList(types));
	}

	static CUnitType type(final float acquisition, final float castPoint, final float backswing) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "defaultAcquisitionRange", acquisition);
		TestObjects.set(type, "attacks", Collections.emptyList());
		TestObjects.set(type, "turnRate", 3.2f);
		TestObjects.set(type, "castPoint", castPoint);
		TestObjects.set(type, "castBackswingPoint", backswing);
		return type;
	}

	Unit unit(final int player, final float x, final float y, final CUnitType type) {
		final Unit unit = new Unit(this.nextHandleId++, player, x, y, type);
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		unit.setMoveBehavior(new CBehaviorMove(unit));
		unit.setUnitSpecificAttacks(new ArrayList<>());
		this.units.add(unit);
		this.unitsById.put(unit.getHandleId(), unit);
		this.game.getWorldCollision().addUnit(unit);
		unit.beginBehavior(this.game, (CBehavior) TestObjects.get(unit, "stopBehavior"));
		return unit;
	}

	Unit unit(final int player, final float x, final float lifeShare) {
		final Unit unit = unit(player, x, 0, type(600, 0, 0));
		unit.setLife(this.game, 100 * lifeShare);
		return unit;
	}

	/** Gives the unit an ability of the shipped files with its autocast on; one without a target list needs no target. */
	CAbilityAbilityBuilderGenericActive give(final CUnit unit, final String file, final String id, final float range,
			final float cooldown, final EnumSet<CTargetType> targets, final String... data) {
		final Object[] config = config(file, id);
		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(targets, 0, range, 0,
				cooldown, 10, 10, Collections.singletonList(BUFF), Collections.<War3ID>emptyList(), 1,
				(data.length == 0) ? Arrays.asList("25", "0", "0", "0", "0") : Arrays.asList(data), null,
				Collections.emptyList());
		final List<CAbilityTypeAbilityBuilderLevelData> levels = Collections.singletonList(level);
		final Map<String, Object> store = new LinkedHashMap<>();
		final War3ID rawcode = War3ID.fromString(id);
		store.put(ABLocalStoreKeys.ABILITYEDITORDATA, new Element(id, new DataTable(null)));
		store.put(ABLocalStoreKeys.LEVELDATA, levels);
		store.put(ABLocalStoreKeys.CURRENTLEVEL, 1);
		store.put(ABLocalStoreKeys.ALIAS, rawcode);
		store.put(ABLocalStoreKeys.CODE, rawcode);
		final AbilityBuilderConfiguration configuration = (AbilityBuilderConfiguration) config[0];
		return add(unit, targets.isEmpty()
				? new CAbilityAbilityBuilderActiveNoTarget(this.nextHandleId++, rawcode, rawcode, levels, configuration,
						store)
				: new CAbilityAbilityBuilderActiveUnitTarget(this.nextHandleId++, rawcode, rawcode, levels,
						configuration, store));
	}

	private <T extends CAbility & CAutocastAbility> T add(final CUnit unit, final T ability) {
		this.abilities.put(ability.getHandleId(), ability);
		unit.add(this.game, ability);
		ability.setAutoCastOn(this.game, unit, true, true);
		return ability;
	}

	CAbilityWeb web(final CUnit unit, final float range) {
		final CAbilityWeb web = new CAbilityWeb(this.nextHandleId++, War3ID.fromString("Aweb")) {
			@Override
			public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
				return false;
			}
		};
		TestObjects.set(web, "targetsAllowed", EnumSet.of(CTargetType.GROUND, CTargetType.ENEMIES));
		TestObjects.set(web, "requirements", Collections.emptyList());
		TestObjects.set(web, "airBuffId", BUFF);
		TestObjects.set(web, "groundBuffId", BUFF);
		TestObjects.set(web, "projectileSpeed", 500f);
		TestObjects.set(web, "manaCost", 10);
		web.setCastRange(range);
		return add(unit, web);
	}

	CAbilityHumanRepair repair(final CUnit unit) {
		return add(unit, new CAbilityHumanRepair(this.nextHandleId++, War3ID.fromString("Ahrp"),
				War3ID.fromString("Ahrp"), EnumSet.of(CTargetType.GROUND, CTargetType.FRIEND), 0, 0, 0, 0, 1, 90));
	}

	CAbilityMoonWell moonWell(final CUnit unit) {
		final CAbilityMoonWell well = new CAbilityMoonWell(this.nextHandleId++, War3ID.fromString("Ambt"));
		TestObjects.set(well, "targetsAllowed", EnumSet.of(CTargetType.GROUND, CTargetType.FRIEND));
		TestObjects.set(well, "requirements", Collections.emptyList());
		TestObjects.set(well, "hitPointsGained", 0.5f);
		TestObjects.set(well, "manaGained", 0.5f);
		well.setCastRange(500);
		return add(unit, well);
	}

	static Object[] config(final String file, final String id) {
		return CONFIGS.computeIfAbsent(file + id, key -> {
			try (Reader reader = Files.newBufferedReader(Paths.get("assets/abilityBehaviors", file + ".json"),
					StandardCharsets.UTF_8)) {
				final Map<String, AbilityBuilderParser> parsers = new HashMap<>();
				for (final AbilityBuilderParser parser : AbilityBuilderGsonBuilder.create()
						.fromJson(reader, AbilityBuilderFile.class).getAbilityList()) {
					if (parsers.containsKey(parser.getParentId())) {
						parser.updateFromParent(parsers.get(parser.getParentId()));
					}
					for (final AbilityBuilderDupe dupe : parser.getIds()) {
						parsers.put(dupe.getId(), parser);
						if (dupe.getId().equals(id)) {
							return new Object[] { new AbilityBuilderConfiguration(parser, dupe) };
						}
					}
				}
			}
			catch (final IOException e) {
				throw new IllegalStateException(e);
			}
			throw new IllegalArgumentException(key);
		});
	}

	CAbilityAbilityBuilderGenericActive heal(final CUnit unit) {
		return give(unit, "humanUnitActives", "Ahea", 250, 1, EnumSet.of(CTargetType.GROUND, CTargetType.FRIEND, CTargetType.SELF));
	}

	int tick() {
		return this.game.getGameTurnTick();
	}

	void step(final int steps) {
		for (int i = 0; i < steps; i++) {
			set("gameTurnTick", tick() + 1);
			for (final Unit unit : this.units) {
				final CBehavior current = unit.getCurrentBehavior();
				if (current instanceof CBehaviorMove) {
					walk(unit, ((CBehaviorMove) current).getRangedBehavior());
				}
				else if (current != null) {
					unit.beginBehavior(this.game, current.update(this.game));
				}
			}
		}
	}

	/** A straight walk of 20 a step: how a unit finds its way is not what these tests are about. */
	private void walk(final Unit unit, final CRangedBehavior goal) {
		if (goal.isWithinRange(this.game)) {
			unit.beginBehavior(this.game, unit.finishMoveBehavior(this.game, goal));
			return;
		}
		final double angle = unit.angleTo(goal.getTarget());
		place(unit, unit.getX() + (float) (20 * Math.cos(angle)), unit.getY() + (float) (20 * Math.sin(angle)));
	}

	/** The unit stands attacking the other one for as long as the test runs. */
	void fight(final Unit unit, final CUnit victim) {
		unit.beginBehavior(this.game, (CBehavior) Proxy.newProxyInstance(CRangedBehavior.class.getClassLoader(),
				new Class<?>[] { CRangedBehavior.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "update":
						return proxy;
					case "getHighlightOrderId":
						return OrderIds.attack;
					case "getTarget":
						return victim;
					case "getBehaviorCategory":
						return CBehaviorCategory.ATTACK;
					case "isWithinRange":
					case "interruptable":
						return true;
					case "equals":
						return proxy == args[0];
					default:
						return method.getReturnType() == boolean.class ? false : null;
					}
				}));
	}

	void place(final Unit unit, final float x, final float y) {
		final float shiftX = x - unit.getX();
		final float shiftY = y - unit.getY();
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
		this.game.getWorldCollision().translate(unit, shiftX, shiftY);
	}
}
