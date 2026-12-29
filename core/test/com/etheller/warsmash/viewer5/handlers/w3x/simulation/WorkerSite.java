package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** Workers beside a building, stepped as the simulation steps them: units first, then the timers of the step. */
final class WorkerSite {
	static final float STEP = WarsmashConstants.SIMULATION_STEP_TIME;

	final Site game = TestObjects.allocate(Site.class);
	final CPlayer player = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null);
	final CUnit building;
	final List<Worker> workers = new ArrayList<>();
	/** Whether the building is updated too, which finishes its construction. */
	boolean buildingUpdates;

	WorkerSite(final int maxLife, final int time, final int gold, final int lumber) {
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "addedTimers", new ArrayList<CTimer>());
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "cheatBuildSpeed", 1f);
		TestObjects.set(this.game, "queuedRequirementUpdates", new HashMap<>());
		TestObjects.set(this.game, "postUpdateCallbacks", new ArrayList<>());
		TestObjects.set(this.game, "spellEffectListeners", new ArrayList<>());
		TestObjects.set(this.game, "simulationRenderController", ignoring(SimulationRenderController.class));
		this.game.player = this.player;
		setResources(1000, 1000);
		final CUnitType type = type(0f, 0f);
		TestObjects.set(type, "building", true);
		TestObjects.set(type, "typeId", War3ID.fromString("hhou"));
		TestObjects.set(type, "repairTime", time);
		TestObjects.set(type, "buildTime", time);
		TestObjects.set(type, "goldRepairCost", gold);
		TestObjects.set(type, "lumberRepairCost", lumber);
		TestObjects.set(type, "upgradesUsed", new ArrayList<>());
		TestObjects.set(type, "dependencyOr", new ArrayList<>());
		TestObjects.set(this.game, "unitData", new OneType(type));
		this.building = new Building(maxLife, type);
	}

	private static CUnitType type(final float castPoint, final float turnRate) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "castPoint", castPoint);
		TestObjects.set(type, "turnRate", turnRate);
		return type;
	}

	void setResources(final int gold, final int lumber) {
		TestObjects.set(this.player, "gold", gold);
		TestObjects.set(this.player, "lumber", lumber);
	}

	int goldPaid() {
		return 1000 - this.player.getGold();
	}

	int lumberPaid() {
		return 1000 - this.player.getLumber();
	}

	/** The building as a Peasant leaves it: under construction, and only workers build it. */
	void startConstruction() {
		this.building.setConstructing(true);
		this.building.setConstructingPaused(true);
		this.building.setLife(this.game, this.building.getMaximumLife() * 0.1f);
	}

	/** Repair cost ratio 0.35, repair time ratio 1.5, power build cost 0.15 and speed 0.6. */
	Worker human(final float castPoint) {
		return add(castPoint, new CAbilityHumanRepair(50, War3ID.fromString("Ahrp"), War3ID.fromString("Ahrp"),
				EnumSet.noneOf(CTargetType.class), 0f, 0.15f, 0.6f, 0.35f, 1.5f, 50f));
	}

	Worker other(final float castPoint) {
		return add(castPoint, new CAbilityRepair(50, War3ID.fromString("Arep"), War3ID.fromString("Arep"),
				EnumSet.noneOf(CTargetType.class), 0f, 0.35f, 1.5f, 50f));
	}

	private Worker add(final float castPoint, final AbstractCAbilityRepair ability) {
		final Worker worker = new Worker(100 + this.workers.size(), type(castPoint, 0f), ability);
		ability.onAdd(this.game, worker);
		this.workers.add(worker);
		return worker;
	}

	void step() {
		if (this.buildingUpdates) {
			CUnitUpdate.update(this.building, this.game);
		}
		for (final Worker worker : this.workers) {
			if (worker.current != null) {
				worker.beginBehavior(this.game, worker.current.update(this.game));
			}
		}
		TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
		this.game.fireDueTimers();
	}

	void steps(final int count) {
		for (int i = 0; i < count; i++) {
			step();
		}
	}

	void seconds(final double seconds) {
		steps((int) Math.round(seconds / STEP));
	}

	/** The game time at the start of the next step. */
	double now() {
		return this.game.getGameTurnTick() * (double) STEP;
	}

	static final class Site extends CSimulation {
		CPlayer player;

		Site() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
					null);
		}

		@Override
		public CPlayer getPlayer(final int index) {
			return this.player;
		}
	}

	private static Object ignoring(final Class<?> type) {
		return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, arguments) -> null);
	}

	private static final class OneType extends CUnitData {
		private final CUnitType type;

		OneType(final CUnitType type) {
			super(null, null, null, null, null, 0, 1);
			this.type = type;
		}

		@Override
		public CUnitType getUnitType(final War3ID rawcode) {
			return this.type;
		}

		@Override
		public List<War3ID> getUpgradedFromTypeIds(final War3ID typeId) {
			return List.of();
		}
	}

	private static class StandingUnit extends CUnit {
		StandingUnit(final int handleId, final int life, final CUnitType type) {
			super(handleId, 0, 0f, 0f, life, War3ID.fromString("hfoo"), 0f, 0f, life, 0f, 0, 0, 0, 0, type);
			setUnitAnimationListener((CUnitAnimationListener) ignoring(CUnitAnimationListener.class));
		}
	}

	private static final class Building extends StandingUnit {
		Building(final int life, final CUnitType type) {
			super(1, life, type);
		}

		@Override
		public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
				final Set<CTargetType> targetsAllowed) {
			return true;
		}

		@Override
		public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
				final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
			return true;
		}
	}

	/** A worker whose orders only hold its repair. */
	final class Worker extends StandingUnit {
		final AbstractCAbilityRepair ability;
		CBehavior current;
		boolean beside = true;

		Worker(final int handleId, final CUnitType type, final AbstractCAbilityRepair ability) {
			super(handleId, 100, type);
			this.ability = ability;
		}

		void repair(final CUnit target) {
			beginBehavior(WorkerSite.this.game,
					this.ability.begin(WorkerSite.this.game, this, 0, this.ability.getBaseOrderId(), false, target));
		}

		void buildOwn(final CUnit target) {
			beginBehavior(WorkerSite.this.game,
					this.ability.beginOwnBuilding(WorkerSite.this.game, this, 0, target));
		}

		void stop() {
			beginBehavior(WorkerSite.this.game, null);
		}

		boolean isBusy() {
			return this.current != null;
		}

		@Override
		public CBehavior getCurrentBehavior() {
			return this.current;
		}

		@Override
		public void beginBehavior(final CSimulation game, final CBehavior behavior) {
			if (behavior != this.current) {
				if (this.current != null) {
					this.current.end(game, false);
				}
				this.current = behavior;
				if (behavior != null) {
					behavior.begin(game);
				}
			}
		}

		@Override
		public CBehavior pollNextOrderBehavior(final CSimulation game) {
			return null;
		}

		@Override
		public boolean isMovementDisabled() {
			return true;
		}

		@Override
		public boolean canReach(final AbilityTarget target, final float range) {
			return this.beside;
		}

		@Override
		public void fireBehaviorChangeEvent(final CSimulation game, final CBehavior behavior, final boolean ongoing) {
		}
	}
}
