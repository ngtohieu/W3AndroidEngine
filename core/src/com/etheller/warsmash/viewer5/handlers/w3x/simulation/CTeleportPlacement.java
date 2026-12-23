package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;

/** Where the units of a Mass Teleport stand: the free-cell search of {@link CUnitPlacement}, which may find nothing. */
public final class CTeleportPlacement {
	private CTeleportPlacement() {
	}

	/**
	 * The point itself when the unit fits there, otherwise the middle of the first free cell round it on its cliff
	 * level; null when there is none.
	 *
	 * @param walkable only a place the unit could walk to from the point counts
	 */
	public static float[] findPlace(final CSimulation game, final CUnit unit, final float askedX, final float askedY,
			final boolean walkable) {
		if (unit.movement.pathingDisabled) {
			return new float[] { askedX, askedY };
		}
		final PathingGrid grid = game.getPathingGrid();
		final float x = Math.max(grid.getWorldXFromCorner(0),
				Math.min(grid.getWorldXFromCorner(grid.getWidth() - 1), askedX));
		final float y = Math.max(grid.getWorldYFromCorner(0),
				Math.min(grid.getWorldYFromCorner(grid.getHeight() - 1), askedY));
		if (unit.placement.collisionRectangle != null) {
			CWidget.tempRect.set(unit.placement.collisionRectangle);
		}
		else {
			CWidget.tempRect.setSize(16, 16);
		}
		final CWorldCollision collision = game.getWorldCollision();
		final float size = unit.getUnitType().getCollisionSize();
		final MovementType type = unit.getMovementType();
		if (CUnitPlacement.fitsAt(unit, x, y, collision, grid, size, type)) {
			return new float[] { x, y };
		}
		final boolean onFoot = walkable && (type != MovementType.FLY) && (type != MovementType.DISABLED);
		final CTerrainData terrain = game.getTerrainData();
		final int level = terrain.getNearestLayerHeight(x, y);
		return CUnitPlacement.firstFreeCellBeyond(x, y, 0,
				(cellX, cellY) -> !CUnitPlacement.blockedByUnit(unit, cellX + 16f, cellY + 16f, collision, grid, size, type)
						&& grid.isPathable(cellX, cellY, type, size)
						&& (terrain.getNearestLayerHeight(cellX + 16f, cellY + 16f) == level)
						&& (!onFoot || game.canWalkBetween(unit, x, y, cellX + 16f, cellY + 16f)));
	}

	/**
	 * Whether a unit that was to go along still can: a trigger on a unit that landed before it may have killed it, removed
	 * it or put it into a transport.
	 */
	public static boolean canStillGo(final CUnit unit) {
		return !unit.isDead() && !unit.isRemovedFromGame() && !unit.isRemovalPending() && !unit.isLoaded();
	}

	/** Moves the unit to a place found by {@link #findPlace}. */
	public static void put(final CSimulation game, final CUnit unit, final float[] place) {
		CUnitPlacement.setPoint(unit, place[0], place[1], game.getWorldCollision(), game.getRegionManager());
		game.unitRepositioned(unit);
	}
}
