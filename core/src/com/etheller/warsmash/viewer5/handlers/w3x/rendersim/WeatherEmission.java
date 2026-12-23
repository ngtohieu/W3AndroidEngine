package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.gdx.math.Vector3;

/**
 * The births of a weather effect: each square of the map it covers in view counts its own, at the table's rate, and
 * carries over the fraction. The number is not random.
 */
final class WeatherEmission {
	/** A square of the map with this weather. */
	static final class Square {
		private final int column;
		private final int row;
		private final float x;
		private final float y;
		private final float z;
		private final float share;
		private float count;
		private int pending;

		/**
		 * @param x     the middle of the square
		 * @param z     the height the particles are born at
		 * @param share the part of the rate this weather has here, beside the other types on the square
		 */
		Square(final int column, final int row, final float x, final float y, final float z, final float share) {
			this.column = column;
			this.row = row;
			this.x = x;
			this.y = y;
			this.z = z;
			this.share = share;
		}
	}

	private List<Square> squares = new ArrayList<>();
	private int next;

	/** The squares from now on; those that were there before go on counting. */
	void set(final List<Square> squares) {
		for (final Square square : squares) {
			for (final Square old : this.squares) {
				if ((old.column == square.column) && (old.row == square.row)) {
					square.count = old.count;
					break;
				}
			}
		}
		this.squares = squares;
		this.next = 0;
	}

	/**
	 * @param seconds the frame's length
	 * @param rate    the births in a second on a square with no other weather
	 * @param maximum the most births in a second on one square
	 */
	int births(final float seconds, final float rate, final float maximum) {
		int births = 0;
		for (int i = 0, n = this.squares.size(); i < n; i++) {
			final Square square = this.squares.get(i);
			square.count += Math.min(rate * square.share, maximum) * seconds;
			square.pending = (int) square.count;
			square.count -= square.pending;
			births += square.pending;
		}
		this.next = 0;
		return births;
	}

	/** The middle of the square the next of the births just counted belongs to. */
	void place(final Vector3 out) {
		Square square = this.squares.get(this.next);
		while (square.pending == 0) {
			this.next++;
			square = this.squares.get(this.next);
		}
		square.pending--;
		out.set(square.x, square.y, square.z);
	}
}
