package com.etheller.warsmash.util;

import java.util.ArrayList;
import java.util.List;

public class SlkFile {
	/**
	 * How many empty places the cells of a table may leave before them, many times what the largest one does: a damaged
	 * file can put a cell into row or column two billions.
	 */
	private static final int MAX_EMPTY = 1 << 22;

	public List<List<Object>> rows = new ArrayList<>();
	private int empty;

	public SlkFile(final String buffer) {
		if (buffer != null) {
			this.load(buffer);
		}
	}

	public void load(final String buffer) {
		if (!buffer.startsWith("ID")) {
			throw new RuntimeException("WrongMagicNumber");
		}

		int x = 0;
		int y = 0;
		int lineNumber = 0;
		for (final String line : buffer.split("\n")) {
			lineNumber++;
			// The B command is supposed to define the total number of columns and rows,
			// however in UbetSplatData.slk it gives wrong information
			// Therefore, just ignore it, since JavaScript arrays grow as they want either
			// way
			if (!line.startsWith("B")) {
				for (final String token : line.split(";")) {
					if (token.isEmpty()) {
						continue;
					}
					final char op = token.charAt(0);
					final String valueString = token.substring(1).trim();
					final Object value;

					if (op == 'X') {
						x = coordinate(valueString, lineNumber);
					}
					else if (op == 'Y') {
						y = coordinate(valueString, lineNumber);
					}
					else if (op == 'K') {
						grow(this.rows, y, lineNumber);
						if (this.rows.get(y) == null) {
							this.rows.set(y, new ArrayList<>());
						}

						if (valueString.isEmpty()) {
							value = null;
						}
						else if ((valueString.length() > 1) && (valueString.charAt(0) == '"')) {
							value = valueString.substring(1, valueString.length() - 1);
						}
						else if ("TRUE".equals(valueString)) {
							value = true;
						}
						else if ("FALSE".equals(valueString)) {
							value = false;
						}
						else {
							value = number(valueString, lineNumber);
						}

						final List<Object> row = this.rows.get(y);
						grow(row, x, lineNumber);
						row.set(x, value);
					}
				}
			}
		}
	}

	private void grow(final List<?> list, final int index, final int lineNumber) {
		final int missing = (index + 1) - list.size();
		if (missing > (MAX_EMPTY - this.empty)) {
			throw damaged("a cell far outside the table", lineNumber);
		}
		for (int i = 0; i < missing; i++) {
			list.add(null);
			this.empty++;
		}
	}

	/** The place, from 0, that an X or Y gives. */
	private static int coordinate(final String value, final int lineNumber) {
		int place = 0;
		try {
			place = Integer.parseInt(value);
		}
		catch (final NumberFormatException e) {
			// no place, as 0 is none
		}
		if (place < 1) {
			throw damaged("the place " + value, lineNumber);
		}
		return place - 1;
	}

	private static float number(final String value, final int lineNumber) {
		try {
			return Float.parseFloat(value);
		}
		catch (final NumberFormatException e) {
			throw damaged("no number: " + value, lineNumber);
		}
	}

	private static IllegalArgumentException damaged(final String what, final int lineNumber) {
		return new IllegalArgumentException("The SLK table is damaged in line " + lineNumber + ": " + what);
	}
}
