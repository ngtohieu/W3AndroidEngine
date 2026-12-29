package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** A simulation of two players with just enough in it for buildings that train, upgrade, change hands and die. */
class ProductionTestGame extends CSimulation {
	static final War3ID PEASANT = War3ID.fromString("hpea");
	static final War3ID FOOTMAN = War3ID.fromString("hfoo");
	static final War3ID RIFLEMAN = War3ID.fromString("hrif");
	static final War3ID TOWN_HALL = War3ID.fromString("htow");
	static final War3ID KEEP = War3ID.fromString("hkee");
	static final float BUILD_SECONDS = 2;

	private static final class UnitTypes extends CUnitData {
		private Map<War3ID, CUnitType> types;

		private UnitTypes() {
			super(null, null, null, null, null, 0, 1);
		}

		@Override
		public CUnitType getUnitType(final War3ID rawcode) {
			return this.types.get(rawcode);
		}

		@Override
		public int getShadowImageCount(final War3ID typeId) {
			return 0;
		}

		@Override
		public float[] getTintingColor(final War3ID typeId) {
			return new float[] { 1, 1, 1, 1 };
		}

		@Override
		public void addMissingDefaultAbilitiesToUnit(final CSimulation simulation,
				final HandleIdAllocator handleIdAllocator, final CUnitType unitTypeInstance, final boolean resetMana,
				final int manaInitial, final float speed, final CUnit unit) {
			final List<CUnitAttack> attacks = new ArrayList<>();
			for (final CUnitAttack attack : unitTypeInstance.getAttacks()) {
				attacks.add(attack.copy());
			}
			unit.setUnitSpecificAttacks(attacks);
		}
	}

	/** Stays where it is made: there is no pathing here. */
	private static final class PlacedUnit extends CUnit {
		private PlacedUnit(final int handleId, final CUnitType type) {
			super(handleId, 0, 0f, 0f, 100f, type.getTypeId(), 0f, 0f, 100, 0f, 0, 0, 522, 0, type);
		}

		@Override
		public void placeTrainedUnit(final CSimulation simulation, final CUnit trainer, final AbilityTarget rallyPoint) {
		}

		@Override
		public void reviveHeroAt(final CSimulation simulation, final CUnit reviver, final float lifeFactor,
				final float manaFactor, final float manaStart) {
			getHeroData().setReviving(false);
		}

		@Override
		public void orderIdleByEngine(final CSimulation game) {
		}
	}

	private Map<War3ID, CUnitType> types;
	private List<String> log;
	private int lastHandleId;

	private ProductionTestGame() {
		super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
				null);
	}

	static ProductionTestGame create() {
		final ProductionTestGame game = TestObjects.allocate(ProductionTestGame.class);
		game.types = new HashMap<>();
		game.log = new ArrayList<>();
		TestObjects.set(game, "unitSlots", new CUnitSlots());
		for (final String list : new String[] { "units", "newUnits", "removedUnits", "postUpdateCallbacks" }) {
			TestObjects.set(game, list, new ArrayList<>());
		}
		for (final String map : new String[] { "handleIdToUnit", "handleIdToAbility", "queuedRequirementUpdates",
				"flyHeightChanges", "facingTurns" }) {
			TestObjects.set(game, map, new HashMap<>());
		}
		TestObjects.set(game, "sharedVisions", new LongMap<>());
		TestObjects.set(game, "unitInRangeEvents", new ArrayList<>());
		TestObjects.set(game, "gameTurnTick", 100);
		TestObjects.set(game, "seededRandom", new Random(1));
		TestObjects.set(game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(game, "cheatBuildSpeed", 1f);
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "trainRefundRate", 1f);
		TestObjects.set(game, "gameplayConstants", constants);
		TestObjects.set(game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 1024, 1024), 32));
		TestObjects.set(game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(game, "computerCasting", TestObjects.allocate(CComputerCasting.class));
		TestObjects.set(game, "upgradeData", new CUpgradeData(null, new DataTable(null), null, 1));
		TestObjects.set(game, "simulationRenderController", Proxy.newProxyInstance(
				ProductionTestGame.class.getClassLoader(), new Class<?>[] { SimulationRenderController.class },
				(proxy, method, args) -> null));
		TestObjects.set(game, "commandErrorListener", Proxy.newProxyInstance(
				ProductionTestGame.class.getClassLoader(), new Class<?>[] { CommandErrorListener.class },
				(proxy, method, args) -> {
					if ("showInterfaceError".equals(method.getName())) {
						game.log.add((String) args[1]);
					}
					return null;
				}));
		final UnitTypes unitTypes = new UnitTypes();
		unitTypes.types = game.types;
		TestObjects.set(unitTypes, "upgradeData", game.getUpgradeData());
		TestObjects.set(game, "unitData", unitTypes);
		TestObjects.set(game, "players", new ArrayList<>(
				List.of(new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null),
						new CPlayer(null, new float[2], new War3MapConfigPlayer(1, 1), null))));
		game.player().initFoodCapCeiling(100);
		game.player().setGold(1000);
		game.addType(PEASANT, 75, 1);
		game.addType(FOOTMAN, 135, 2);
		game.addType(RIFLEMAN, 205, 3);
		game.addType(TOWN_HALL, 385, 0);
		game.addType(KEEP, 320, 0);
		return game;
	}

	private void addType(final War3ID id, final int gold, final int food) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "typeId", id);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", new ArrayList<>());
		for (final String list : new String[] { "requirements", "dependencyOr", "upgradesUsed", "abilityList" }) {
			TestObjects.set(type, list, Collections.emptyList());
		}
		TestObjects.set(type, "goldCost", gold);
		TestObjects.set(type, "foodUsed", food);
		TestObjects.set(type, "buildTime", (int) BUILD_SECONDS);
		this.types.put(id, type);
	}

	@Override
	public CUnit createUnit(final War3ID typeId, final int playerIndex, final float x, final float y,
			final float facing) {
		return addUnit(typeId);
	}

	CPlayer player() {
		return getPlayer(0);
	}

	/** What was told to the player and what {@link #note} noted, in order. */
	List<String> log() {
		return this.log;
	}

	CUnit addUnit(final War3ID typeId) {
		final CUnit unit = new PlacedUnit(++this.lastHandleId, getUnitData().getUnitType(typeId));
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		getUnits().add(unit);
		return unit;
	}

	/** A finished building of the player, counted as such. */
	CUnit addBuilding(final War3ID typeId) {
		final CUnit building = addUnit(typeId);
		player().addTechtreeUnlocked(this, typeId);
		return building;
	}

	CUnit addTrainer(final War3ID... trained) {
		final CUnit trainer = addBuilding(TOWN_HALL);
		trainer.add(this, new CAbilityQueue(1000 + this.lastHandleId, List.of(trained), Collections.emptyList()));
		return trainer;
	}

	/** Orders a unit as a click on its button does; what was refused, or null. */
	String train(final CUnit trainer, final War3ID typeId) {
		final CAbilityQueue queue = trainer.getFirstAbilityOfType(CAbilityQueue.class);
		final String[] refused = { "no answer" };
		final AbilityActivationReceiver receiver = (AbilityActivationReceiver) Proxy.newProxyInstance(
				ProductionTestGame.class.getClassLoader(), new Class<?>[] { AbilityActivationReceiver.class },
				(proxy, method, args) -> {
					refused[0] = "useOk".equals(method.getName()) ? null
							: "activationCheckFailed".equals(method.getName()) ? (String) args[0] : method.getName();
					return null;
				});
		queue.checkCanUse(this, trainer, 0, typeId.getValue(), false, receiver);
		if (refused[0] == null) {
			queue.beginNoTarget(this, trainer, 0, typeId.getValue(), false);
		}
		return refused[0];
	}

	void update(final CUnit unit, final float seconds) {
		for (int i = Math.round(seconds / WarsmashConstants.SIMULATION_STEP_TIME); i > 0; i--) {
			unit.update(this);
		}
	}

	void on(final CUnit unit, final JassGameEventsWar3 unitEvent, final Runnable action) {
		unit.addEvent(new CWidgetEvent(null, unit, null, unitEvent, null) {
			@Override
			public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
				action.run();
			}
		});
	}

	void note(final CUnit unit, final JassGameEventsWar3 unitEvent) {
		unit.addEvent(new CWidgetEvent(null, unit, null, unitEvent, null) {
			@Override
			public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
				ProductionTestGame.this.log.add(unitEvent.name().substring("EVENT_".length()));
			}
		});
	}

	void note(final JassGameEventsWar3 playerEvent) {
		player().addEvent(new CPlayerEvent(null, player(), null, playerEvent, null) {
			@Override
			public void fire(final CUnit unit, final TriggerExecutionScope scope) {
				ProductionTestGame.this.log.add(playerEvent.name().substring("EVENT_".length()) + " gold "
						+ player().getGold());
			}
		});
	}
}
