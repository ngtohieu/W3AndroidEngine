package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathfindingProcessor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** A game reduced to units that walk: the ground, the units on it, their path searches and the game steps. */
public final class WalkingWorld {
	/** Told of what happens within a step. */
	public interface Watcher {
		/** The units have moved and asked; the searches of the step come next. */
		void asked(int tick);

		/** The searches of a player have had their turn. */
		void searched(int player);
	}

	public final CSimulation simulation = TestObjects.allocate(CSimulation.class);
	private final List<CUnit> units = new ArrayList<>();
	private final List<Boolean> walking = new ArrayList<>();
	private Watcher watcher;
	private int tick;

	public WalkingWorld(final int cells, final short[] pathing) throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = cells;
		wpm.getSize()[1] = cells;
		wpm.setPathing(pathing);
		final Rectangle bounds = new Rectangle(0, 0, cells * 32f, cells * 32f);
		TestObjects.set(this.simulation, "pathingGrid", new PathingGrid(wpm, new float[] { 0, 0 }));
		TestObjects.set(this.simulation, "terrainData",
				new CTerrainData(CTerrainDataTest.map(2, 2, (x, y) -> 2, (x, y) -> 0, (x, y) -> 0), 'L'));
		TestObjects.set(this.simulation, "worldCollision", new CWorldCollision(bounds, 64f));
		TestObjects.set(this.simulation, "regionManager",
				new CRegionManager(bounds, this.simulation.getPathingGrid()));
		TestObjects.set(this.simulation, "simulationRenderController",
				Proxy.newProxyInstance(WalkingWorld.class.getClassLoader(),
						new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> null));
		TestObjects.set(this.simulation, "pathfindingProcessors", new CPathfindingProcessor[16]);
		TestObjects.set(this.simulation, "wayGates", new CWayGates());
		TestObjects.set(this.simulation, "unitSlots", new CUnitSlots());
		TestObjects.set(this.simulation, "players",
				new ArrayList<>(Collections.nCopies(16, TestObjects.allocate(CPlayer.class))));
	}

	/** A unit whose turn rate is in radians a unit tick and whose propulsion window is in radians, as in the data. */
	public CUnit unit(final float x, final float y, final float facing, final int speed, final float collisionSize,
			final float turnRate, final float propWindow) {
		return unit(0, x, y, facing, speed, collisionSize, turnRate, propWindow);
	}

	public CUnit unit(final int owner, final float x, final float y, final float facing, final int speed,
			final float collisionSize, final float turnRate, final float propWindow) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "movementType", PathingGrid.MovementType.FOOT);
		TestObjects.set(type, "collisionSize", collisionSize);
		TestObjects.set(type, "speed", speed);
		TestObjects.set(type, "turnRate", turnRate);
		TestObjects.set(type, "propWindow", (float) StrictMath.toDegrees(propWindow));
		final CUnit unit = new CUnit(this.units.size() + 1, owner, x, y, 100f, War3ID.fromString("hfoo"), facing, 0f, 100,
				0f, 0, speed, 522, 0, type);
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		unit.setMoveBehavior(new CBehaviorMove(unit));
		unit.orders.defaultBehavior = new CBehaviorStop(unit);
		this.simulation.getWorldCollision().addUnit(unit);
		this.units.add(unit);
		this.walking.add(false);
		return unit;
	}

	public void order(final CUnit unit, final AbilityTarget target) {
		unit.getMoveBehavior().reset(OrderIds.move, target);
		unit.orders.currentBehavior = unit.getMoveBehavior();
		this.walking.set(this.units.indexOf(unit), true);
	}

	/** The unit is taken off its walk, as when it dies or turns on somebody beside it. */
	public void halt(final CUnit unit) {
		if (isWalking(unit)) {
			unit.beginBehavior(this.simulation, unit.orders.defaultBehavior, true);
			this.walking.set(this.units.indexOf(unit), false);
		}
	}

	/** The unit is off the map without its order having ended, as in a transport. */
	public void leave(final CUnit unit) {
		this.walking.set(this.units.indexOf(unit), false);
		this.simulation.getWorldCollision().removeUnit(unit);
	}

	/** What the unit does from now on, without an order ending. */
	public static void setBehavior(final CUnit unit, final CBehavior behavior) {
		unit.orders.currentBehavior = behavior;
	}

	public void watch(final Watcher watcher) {
		this.watcher = watcher;
	}

	public boolean isWalking(final CUnit unit) {
		return this.walking.get(this.units.indexOf(unit));
	}

	/** How many path searches the units have asked for. */
	public int searches() {
		int searches = 0;
		for (final CPathfindingProcessor processor : this.simulation.getPathfindingProcessors()) {
			searches += processor == null ? 0 : processor.getPathfindJobId();
		}
		return searches;
	}

	/** One game step; returns how many units are still on their way. */
	public int step() {
		TestObjects.set(this.simulation, "gameTurnTick", this.tick);
		int left = 0;
		for (int i = 0; i < this.units.size(); i++) {
			if (this.walking.get(i)) {
				final CBehavior move = this.units.get(i).getMoveBehavior();
				final CBehavior next = move.update(this.simulation);
				final boolean goesOn = next == move;
				this.units.get(i).orders.currentBehavior = next;
				this.walking.set(i, goesOn);
				left += goesOn ? 1 : 0;
			}
		}
		if (this.watcher != null) {
			this.watcher.asked(this.tick);
		}
		final CPathfindingProcessor[] processors = this.simulation.getPathfindingProcessors();
		for (int i = 0; i < processors.length; i++) {
			if (processors[i] != null) {
				processors[i].update(this.simulation);
				if (this.watcher != null) {
					this.watcher.searched(i);
				}
			}
		}
		this.tick++;
		return left;
	}
}
