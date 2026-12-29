package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWayGates;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;

/** The open Way Gates one path search may go through, as they were when it began. */
public final class WayGateEdges {
	static final double COST = 1;

	private final CWayGates gates;
	final int count;
	private final CUnit[] units;
	final float[] minX;
	final float[] minY;
	final float[] maxX;
	final float[] maxY;
	final float[] toX;
	final float[] toY;
	/** The cells of each area, its first and last column and row, and the cell the gate leads to. */
	private final int[] cells;
	/** The least there can be left to the goal from where each gate leads, through other gates too. */
	private final double[] rest;

	private WayGateEdges(final CWayGates gates, final PathingGrid grid, final int[] open, final int count, final float goalX,
			final float goalY) {
		this.gates = gates;
		this.count = count;
		this.units = new CUnit[count];
		this.minX = new float[count];
		this.minY = new float[count];
		this.maxX = new float[count];
		this.maxY = new float[count];
		this.toX = new float[count];
		this.toY = new float[count];
		this.rest = new double[count];
		this.cells = new int[count * 6];
		for (int i = 0; i < count; i++) {
			final CUnit unit = gates.getUnit(open[i]);
			final CAbilityWayGate ability = gates.getAbility(open[i]);
			final float halfWidth = ability.getTeleportAreaWidth() / 2;
			final float halfHeight = ability.getTeleportAreaHeight() / 2;
			this.units[i] = unit;
			this.minX[i] = unit.getX() - halfWidth;
			this.minY[i] = unit.getY() - halfHeight;
			this.maxX[i] = unit.getX() + halfWidth;
			this.maxY[i] = unit.getY() + halfHeight;
			this.toX[i] = ability.getDestination().x;
			this.toY[i] = ability.getDestination().y;
			this.cells[i * 6] = grid.getCellX(this.minX[i]);
			this.cells[(i * 6) + 1] = grid.getCellY(this.minY[i]);
			this.cells[(i * 6) + 2] = grid.getCellX(this.maxX[i]);
			this.cells[(i * 6) + 3] = grid.getCellY(this.maxY[i]);
			this.cells[(i * 6) + 4] = grid.getCellX(this.toX[i]);
			this.cells[(i * 6) + 5] = grid.getCellY(this.toY[i]);
			this.rest[i] = length(goalX - this.toX[i], goalY - this.toY[i]);
		}
		boolean nearer = true;
		while (nearer) {
			nearer = false;
			for (int i = 0; i < count; i++) {
				final double through = estimate(this.toX[i], this.toY[i]);
				if (through < this.rest[i]) {
					this.rest[i] = through;
					nearer = true;
				}
			}
		}
	}

	/** Null when no gate is open to a unit that moves like that. */
	public static WayGateEdges of(final CWayGates gates, final PathingGrid grid, final MovementType movementType,
			final float goalX, final float goalY) {
		if (gates.isEmpty() || (movementType == MovementType.FLY)
				|| (movementType == MovementType.DISABLED)) {
			return null;
		}
		gates.update(grid);
		final int[] open = new int[gates.size()];
		int count = 0;
		for (int i = 0; i < open.length; i++) {
			if (gates.getAbility(i).isOpenTo(grid, gates.getUnit(i), movementType)) {
				open[count++] = i;
			}
		}
		return (count == 0) ? null : new WayGateEdges(gates, grid, open, count, goalX, goalY);
	}

	public int size() {
		return this.count;
	}

	public int getMinCellX(final int edge) {
		return this.cells[edge * 6];
	}

	public int getMinCellY(final int edge) {
		return this.cells[(edge * 6) + 1];
	}

	public int getMaxCellX(final int edge) {
		return this.cells[(edge * 6) + 2];
	}

	public int getMaxCellY(final int edge) {
		return this.cells[(edge * 6) + 3];
	}

	public int getToCellX(final int edge) {
		return this.cells[(edge * 6) + 4];
	}

	public int getToCellY(final int edge) {
		return this.cells[(edge * 6) + 5];
	}

	/** The least there can be left to the goal from a point through a gate. */
	double estimate(final float x, final float y) {
		double least = Double.MAX_VALUE;
		for (int i = 0; i < this.count; i++) {
			final double through = distanceToArea(i, x, y) + COST + this.rest[i];
			if (through < least) {
				least = through;
			}
		}
		return least;
	}

	/** Whether a way of a length between two points could touch the area of a gate that leads on by a shorter one. */
	boolean mayShorten(final int edge, final float fromX, final float fromY, final float toX, final float toY,
			final double most) {
		final double there = distanceToArea(edge, fromX, fromY);
		return ((there + distanceToArea(edge, toX, toY)) < most) && ((there + COST + this.rest[edge]) < most);
	}

	double distanceToArea(final int edge, final float x, final float y) {
		return length(Math.max(0, Math.max(this.minX[edge] - x, x - this.maxX[edge])),
				Math.max(0, Math.max(this.minY[edge] - y, y - this.maxY[edge])));
	}

	/**
	 * The first gate from a number on that a unit can enter at a point, -1 for none. A cell is marked by one gate only,
	 * which may be closed or lead elsewhere while another in the same place does not.
	 */
	int edgeAt(final PathingGrid grid, final float x, final float y, final int from) {
		if (this.gates.getNumberAt(grid, grid.getCellX(x), grid.getCellY(y)) != 0) {
			for (int i = from; i < this.count; i++) {
				// a unit is only taken inside the area itself, which ends within the last of its cells
				if (isInArea(i, x, y)) {
					return i;
				}
			}
		}
		return -1;
	}

	public boolean isInArea(final int edge, final float x, final float y) {
		return (x >= this.minX[edge]) && (x <= this.maxX[edge]) && (y >= this.minY[edge]) && (y <= this.maxY[edge]);
	}

	public CWayGatePoint point(final int edge, final float x, final float y) {
		return new CWayGatePoint(x, y, this.units[edge], this.toX[edge], this.toY[edge]);
	}

	/** The least there can be left to the goal from where a gate leads. */
	double estimateBehind(final int edge) {
		return this.rest[edge];
	}

	private static double length(final double dx, final double dy) {
		return Math.sqrt((dx * dx) + (dy * dy));
	}
}
