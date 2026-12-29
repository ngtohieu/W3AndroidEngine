package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;

/**
 * The Way Gates of the map and the pathing cells each of them marks with its number, which tell a path search where it
 * may enter one. A gate that is switched off, or has no destination yet, marks its cells all the same.
 */
public final class CWayGates {
	private static final int MOST_GATES = 255;

	/** A gate and where it stood when its cells were marked. */
	private static final class Gate {
		private final CUnit unit;
		private final CAbilityWayGate ability;
		private final int number;
		private boolean marked;
		private float x;
		private float y;

		private Gate(final CUnit unit, final CAbilityWayGate ability, final int number) {
			this.unit = unit;
			this.ability = ability;
			this.number = number;
		}
	}

	private final List<Gate> gates = new ArrayList<>();
	/** The number of the gate each cell belongs to, 0 for none; made with the first gate. */
	private byte[] cells;

	/** The gates of a game in which nobody has kept them so far, from the units there are. */
	static CWayGates of(final CSimulation game) {
		final CWayGates wayGates = new CWayGates();
		for (final CUnit unit : game.getUnits()) {
			for (final CAbility ability : unit.getAbilities()) {
				if (ability instanceof CAbilityWayGate) {
					wayGates.add(unit, (CAbilityWayGate) ability);
				}
			}
		}
		return wayGates;
	}

	public void add(final CUnit unit, final CAbilityWayGate ability) {
		for (final Gate gate : this.gates) {
			if (gate.ability == ability) {
				// the list was made of the units there are just now, and the new gate is on one
				return;
			}
		}
		int number = 1;
		while (indexOfNumber(number) >= 0) {
			number++;
		}
		if (number <= MOST_GATES) {
			this.gates.add(new Gate(unit, ability, number));
		}
	}

	public void remove(final PathingGrid grid, final CAbilityWayGate ability) {
		for (int i = 0; i < this.gates.size(); i++) {
			if (this.gates.get(i).ability == ability) {
				clear(grid, this.gates.remove(i));
				return;
			}
		}
	}

	/** Brings the marks up to where the gates stand now; a dead one has none. */
	public void update(final PathingGrid grid) {
		for (int i = 0; i < this.gates.size(); i++) {
			final Gate gate = this.gates.get(i);
			final CUnit unit = gate.unit;
			if (unit.isRemovedFromGame()) {
				clear(grid, gate);
				this.gates.remove(i--);
			}
			else if (unit.isDead()) {
				clear(grid, gate);
			}
			else if (!gate.marked || (gate.x != unit.getX()) || (gate.y != unit.getY())) {
				clear(grid, gate);
				mark(grid, gate);
			}
		}
	}

	private void mark(final PathingGrid grid, final Gate gate) {
		if (this.cells == null) {
			this.cells = new byte[grid.getWidth() * grid.getHeight()];
		}
		gate.marked = true;
		gate.x = gate.unit.getX();
		gate.y = gate.unit.getY();
		fill(grid, gate, 0, gate.number, true);
	}

	/** The cells another gate has too go back to the last of those. */
	private void clear(final PathingGrid grid, final Gate gate) {
		if (gate.marked) {
			gate.marked = false;
			fill(grid, gate, gate.number, 0, false);
			for (int i = this.gates.size() - 1; i >= 0; i--) {
				final Gate other = this.gates.get(i);
				if (other.marked) {
					fill(grid, other, 0, other.number, false);
				}
			}
		}
	}

	private void fill(final PathingGrid grid, final Gate gate, final int from, final int to, final boolean all) {
		final float halfWidth = gate.ability.getTeleportAreaWidth() / 2;
		final float halfHeight = gate.ability.getTeleportAreaHeight() / 2;
		final int maxX = Math.min(grid.getWidth() - 1, grid.getCellX(gate.x + halfWidth));
		final int maxY = Math.min(grid.getHeight() - 1, grid.getCellY(gate.y + halfHeight));
		for (int y = Math.max(0, grid.getCellY(gate.y - halfHeight)); y <= maxY; y++) {
			for (int x = Math.max(0, grid.getCellX(gate.x - halfWidth)); x <= maxX; x++) {
				final int cell = (y * grid.getWidth()) + x;
				if (all || (this.cells[cell] == (byte) from)) {
					this.cells[cell] = (byte) to;
				}
			}
		}
	}

	private int indexOfNumber(final int number) {
		for (int i = 0; i < this.gates.size(); i++) {
			if (this.gates.get(i).number == number) {
				return i;
			}
		}
		return -1;
	}

	public boolean isEmpty() {
		return this.gates.isEmpty();
	}

	public int size() {
		return this.gates.size();
	}

	public CUnit getUnit(final int index) {
		return this.gates.get(index).unit;
	}

	public CAbilityWayGate getAbility(final int index) {
		return this.gates.get(index).ability;
	}

	/** Whether an open gate, whichever way it leads, joins two units by less than the straight line between them. */
	public boolean areJoined(final PathingGrid grid, final CUnit unit, final CUnit other) {
		final float straight = length(unit.getX() - other.getX(), unit.getY() - other.getY());
		for (final Gate gate : this.gates) {
			if (gate.ability.isOpenTo(grid, gate.unit, unit.getMovementType())
					&& ((distanceThrough(gate, unit, other) < straight)
							|| (distanceThrough(gate, other, unit) < straight))) {
				return true;
			}
		}
		return false;
	}

	private static float distanceThrough(final Gate gate, final CUnit from, final CUnit to) {
		final float dx = Math.abs(from.getX() - gate.unit.getX()) - (gate.ability.getTeleportAreaWidth() / 2);
		final float dy = Math.abs(from.getY() - gate.unit.getY()) - (gate.ability.getTeleportAreaHeight() / 2);
		return length(Math.max(0, dx), Math.max(0, dy)) + length(to.getX() - gate.ability.getDestination().x,
				to.getY() - gate.ability.getDestination().y);
	}

	private static float length(final float dx, final float dy) {
		return (float) Math.sqrt((dx * dx) + (dy * dy));
	}

	/** The number of the gate whose rectangle the cell lies in, 0 for none. */
	public int getNumberAt(final PathingGrid grid, final int cellX, final int cellY) {
		if ((this.cells == null) || (cellX < 0) || (cellY < 0) || (cellX >= grid.getWidth())
				|| (cellY >= grid.getHeight())) {
			return 0;
		}
		return this.cells[(cellY * grid.getWidth()) + cellX] & 0xFF;
	}
}
