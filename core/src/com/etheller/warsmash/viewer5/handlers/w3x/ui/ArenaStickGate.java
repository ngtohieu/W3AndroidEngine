package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.utils.IntMap;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;

/**
 * The Way Gate the walk stick leans into. The stick walks by orders to a point ahead, and such a way takes a gate only
 * when that shortens it, so near a gate the order must name the gate.
 */
final class ArenaStickGate {
	/** How far before the gate's area a lean already takes it. */
	static final float APPROACH = 200f;
	/** How far beside the area the lean may point. */
	static final float SIDE = 48f;
	/** The gates this near where the last one led are left alone, or the lean would take the unit straight back. */
	static final float EXIT = 600f;
	/** No unit walks this far between two orders of the stick: one that came as far was put there. */
	static final float JUMP = 200f;

	/** The gate a unit was last sent to. */
	private static final class Way {
		private CUnit gate;
		private float exitX;
		private float exitY;
		/** Where the unit was when it was last asked about. */
		private float lastX;
		private float lastY;
		/** The unit came out at the other end; until then the order to the gate has to be given again. */
		private boolean through;

		private void follow(final float x, final float y) {
			this.through |= (Math.hypot(x - this.lastX, y - this.lastY) > JUMP) && (Math.hypot(x - this.exitX,
					y - this.exitY) < Math.hypot(x - this.gate.getX(), y - this.gate.getY()));
			this.lastX = x;
			this.lastY = y;
		}
	}

	/** By the handle of the unit: of several the stick walks, each comes to the gate in its own time. */
	private final IntMap<Way> ways = new IntMap<>();

	/** The stick was let go: every gate counts again. */
	void release() {
		this.ways.clear();
	}

	static boolean isOpenGate(final CUnit unit) {
		final CAbilityWayGate wayGate = unit.getFirstAbilityOfType(CAbilityWayGate.class);
		return (wayGate != null) && !wayGate.isDisabled() && (wayGate.getDestination() != null) && !unit.isDead();
	}

	/** Whether a lean along (dx, dy) from the unit runs into the area around a gate at (relX, relY) from it. */
	static boolean leansInto(final float dx, final float dy, final float relX, final float relY,
			final float halfArea) {
		final float length = (float) Math.sqrt((dx * dx) + (dy * dy));
		if (length <= 0f) {
			return false;
		}
		final float along = ((relX * dx) + (relY * dy)) / length;
		final float beside = Math.abs((relX * dy) - (relY * dx)) / length;
		return (along >= 0f) && (along <= (halfArea + APPROACH)) && (beside <= (halfArea + SIDE));
	}

	private final List<CUnit> gates = new ArrayList<>();

	/** For each of the walking units, by their handles, the handle of the nearest such gate, or 0. */
	int[] ahead(final CSimulation game, final int[] walkers, final int count, final float dx, final float dy) {
		this.gates.clear();
		for (final CUnit unit : game.getUnits()) {
			if (unit.getFirstAbilityOfType(CAbilityWayGate.class) != null) {
				this.gates.add(unit);
			}
		}
		final int[] ahead = new int[count];
		if (!this.gates.isEmpty()) {
			for (int i = 0; i < count; i++) {
				ahead[i] = ahead(game, game.getUnit(walkers[i]), dx, dy);
			}
			this.gates.clear();
		}
		return ahead;
	}

	private int ahead(final CSimulation game, final CUnit walker, final float dx, final float dy) {
		if (walker == null) {
			return 0;
		}
		Way way = this.ways.get(walker.getHandleId());
		if (way != null) {
			way.follow(walker.getX(), walker.getY());
		}
		CUnit best = null;
		CAbilityWayGate bestGate = null;
		float bestDistance = Float.MAX_VALUE;
		for (final CUnit unit : this.gates) {
			final CAbilityWayGate wayGate = unit.getFirstAbilityOfType(CAbilityWayGate.class);
			if ((unit == walker)
					|| !wayGate.isOpenTo(game.getPathingGrid(), unit, walker.getMovementType())) {
				continue;
			}
			if ((way != null) && way.through
					&& (Math.hypot(unit.getX() - way.exitX, unit.getY() - way.exitY) <= EXIT)) {
				continue;
			}
			final float relX = unit.getX() - walker.getX();
			final float relY = unit.getY() - walker.getY();
			final float distance = (relX * relX) + (relY * relY);
			final float halfArea = Math.max(wayGate.getTeleportAreaWidth(), wayGate.getTeleportAreaHeight()) / 2;
			if ((distance < bestDistance) && leansInto(dx, dy, relX, relY, halfArea)) {
				best = unit;
				bestGate = wayGate;
				bestDistance = distance;
			}
		}
		if (best == null) {
			return 0;
		}
		if (way == null) {
			way = new Way();
			this.ways.put(walker.getHandleId(), way);
		}
		way.gate = best;
		way.exitX = bestGate.getDestination().x;
		way.exitY = bestGate.getDestination().y;
		way.lastX = walker.getX();
		way.lastY = walker.getY();
		way.through = false;
		return best.getHandleId();
	}
}
