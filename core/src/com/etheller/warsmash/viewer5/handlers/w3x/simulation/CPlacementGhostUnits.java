package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.QuadtreeIntersector;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/**
 * The units that colour the cells under the ghost of a building the player places. Only the picture asks this, never the
 * build order: the ghost does not give away a unit the player cannot see, and it warns of the player's own units that
 * cannot step aside.
 */
public final class CPlacementGhostUnits {
	private final QuadtreeIntersector<CUnit> anyUnit = this::isInTheWay;
	private final QuadtreeIntersector<CUnit> unitWithoutMovement = (unit) -> CWorldCollision
			.isOnlyEnumerated(unit) && isInTheWay(unit);
	private CSimulation simulation;
	private CUnit builder;
	private int playerIndex;

	public CPlacementGhostUnits reset(final CSimulation simulation, final CUnit builder, final int playerIndex) {
		this.simulation = simulation;
		this.builder = builder;
		this.playerIndex = playerIndex;
		return this;
	}

	/** The pathing flags the units in the area add for the ghost. */
	public short getPathing(final Rectangle area, final CWorldCollision collision) {
		short pathing = 0;
		if (collision.intersectsGroundOrSeaUnit(area, this.anyUnit)
				|| collision.intersectsEnumeratedUnit(area, this.unitWithoutMovement)) {
			pathing |= PathingFlags.UNBUILDABLE | PathingFlags.UNWALKABLE | PathingFlags.UNSWIMABLE;
		}
		if (collision.intersectsAirUnit(area, this.anyUnit)) {
			pathing |= PathingFlags.UNFLYABLE;
		}
		return pathing;
	}

	private boolean isInTheWay(final CUnit unit) {
		if ((unit == this.builder) || !CWorldCollision.isKeepingStructuresOff(unit)) {
			return false;
		}
		final int owner = unit.getPlayerIndex();
		if ((owner == this.playerIndex) || this.simulation.getPlayer(owner).hasAlliance(this.playerIndex,
				CAllianceType.SHARED_CONTROL)) {
			return !canStepAside(unit);
		}
		return unit.isVisible(this.simulation, this.playerIndex);
	}

	/** Sleep alone, or a single pause alone, does not hold a unit in its place. */
	static boolean canStepAside(final CUnit unit) {
		if (unit.isMovementDisabled()) {
			return false;
		}
		boolean asleep = false;
		int pauses = 0;
		for (final StateModBuff buff : unit.stateModBuffs) {
			if (buff.getValue() == 0) {
				continue;
			}
			if (buff.getBuffType() == StateModBuffType.STUN) {
				return false;
			}
			if (buff.getBuffType() == StateModBuffType.SLEEPING) {
				asleep = true;
			}
			else if (buff.getBuffType() == StateModBuffType.PAUSED) {
				pauses++;
			}
		}
		return (pauses + (asleep ? 1 : 0)) <= 1;
	}
}
