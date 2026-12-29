package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

public abstract class CFogModifier {
	// Measured on 1.29: the whole fog (units, modifiers, shared vision) is recomputed every 0.4 s from game start.
	public static final float FOG_UPDATE_TIME = 0.4f;

	/** The radius of a reveal in cells: only whole ones count, where a unit's sight is rounded. */
	protected static int getRevealCells(final float radius) {
		return (int) (radius / CPlayerFogOfWar.GRID_STEP);
	}

	/** Shows what the unit sees from where it is, by the rule of a unit's own sight. */
	protected static void showSightOf(final CUnit unit, final int cells, final CSimulation game,
			final CPlayerFogOfWar fogOfWar) {
		final MovementType movementType = unit.getMovementType();
		final boolean flying = movementType == MovementType.FLY;
		final float x = unit.getX();
		final float y = unit.getY();
		show(x, y, cells, flying,
				flying ? 0 : game.getTerrainData().getViewerLevel(x, y, movementType == MovementType.FLOAT),
				unit.getPathingInstance(), game, fogOfWar);
	}

	/** Shows the whole circle, over everything that stands in the way. */
	protected static void showCircle(final float x, final float y, final int cells, final CSimulation game,
			final CPlayerFogOfWar fogOfWar) {
		show(x, y, cells, true, 0, null, game, fogOfWar);
	}

	private static void show(final float x, final float y, final int cells, final boolean flying, final int level,
			final RemovablePathingMapInstance own, final CSimulation game, final CPlayerFogOfWar fogOfWar) {
		final int indexX = game.getPathingGrid().getFogOfWarIndexX(x);
		final int indexY = game.getPathingGrid().getFogOfWarIndexY(y);
		fogOfWar.setVisible(indexX, indexY, CFogState.VISIBLE);
		final CSightHeights heights = game.getSightHeights();
		final int count = heights.look(indexX, indexY, cells, level, flying, own);
		fogOfWar.showCells(heights.getFirstCells(), heights.getMasks(), count);
	}

	private boolean sharedVision = true;
	/** Its place among the fog modifiers of all players, in the order they were made. */
	private int place;
	private boolean scripted;

	/** Whether a script made it. */
	public boolean isScripted() {
		return this.scripted;
	}

	public void setScripted() {
		this.scripted = true;
	}

	public int getPlace() {
		return this.place;
	}

	public void setPlace(final int place) {
		this.place = place;
	}

	public void setEnabled(final boolean enabled) {
	}

	public void setSharedVision(final boolean sharedVision) {
		this.sharedVision = sharedVision;
	}

	public boolean isSharedVision() {
		return this.sharedVision;
	}

	/** Whether a modifier made with the shared vision flag acts on the allies as well as on its owner. */
	public boolean isSharedWithAllies() {
		return false;
	}

	/**
	 * Measured on 1.29: a modifier sets its state once when it is created, started or not.
	 */
	public void applyNow(final CSimulation game, final CPlayer player) {
	}

	public void onAdd(final CSimulation game, final CPlayer player) {
	}

	public void onRemove(final CSimulation game, final CPlayer player) {
	}

	public abstract void update(final CSimulation game, final CPlayer player, final PathingGrid pathingGrid,
			final CPlayerFogOfWar fogOfWar);
}
