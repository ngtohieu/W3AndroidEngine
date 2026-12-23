package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

import java.io.IOException;
import java.util.Random;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

/** Maps and units for the tests of the two-stage search. */
final class SearchMaps {
	static final float CELL = 32f;
	static final short WALL = (short) (PathingFlags.UNWALKABLE | PathingFlags.UNBUILDABLE);

	private SearchMaps() {
	}

	static PathingGrid grid(final int width, final int height, final short[] pathing) {
		try {
			final War3MapWpm wpm = new War3MapWpm(null);
			wpm.getSize()[0] = width;
			wpm.getSize()[1] = height;
			wpm.setPathing(pathing);
			return new PathingGrid(wpm, new float[] { 0, 0 });
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
	}

	/** A map drawn in cells, the top row last in the game's directions; '#' is a wall. */
	static PathingGrid drawn(final String... rowsFromTheTop) {
		final int height = rowsFromTheTop.length;
		final int width = rowsFromTheTop[0].length();
		final short[] pathing = new short[width * height];
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < width; x++) {
				pathing[(y * width) + x] = rowsFromTheTop[height - 1 - y].charAt(x) == '#' ? WALL : 0;
			}
		}
		return grid(width, height, pathing);
	}

	/** A map drawn in squares of two by two cells. */
	static PathingGrid drawnSquares(final String... rowsFromTheTop) {
		final String[] rows = new String[rowsFromTheTop.length * 2];
		for (int i = 0; i < rows.length; i++) {
			final StringBuilder row = new StringBuilder();
			for (final char c : rowsFromTheTop[i / 2].toCharArray()) {
				row.append(c).append(c);
			}
			rows[i] = row.toString();
		}
		return drawn(rows);
	}

	/** Ways of two cells between walls of two cells, every place reached from every other in one way only. */
	static short[] maze(final Random random, final int size) {
		final short[] pathing = new short[size * size];
		java.util.Arrays.fill(pathing, WALL);
		final int rooms = size / 4;
		final boolean[] seen = new boolean[rooms * rooms];
		final int[] stack = new int[rooms * rooms];
		int depth = 1;
		seen[0] = true;
		open(pathing, size, 0, 0);
		while (depth > 0) {
			final int room = stack[depth - 1];
			final int x = room % rooms;
			final int y = room / rooms;
			final int first = random.nextInt(4);
			boolean moved = false;
			for (int i = 0; (i < 4) && !moved; i++) {
				final int direction = (first + i) % 4;
				final int dx = direction == 0 ? 1 : direction == 1 ? -1 : 0;
				final int dy = direction == 2 ? 1 : direction == 3 ? -1 : 0;
				final int nx = x + dx;
				final int ny = y + dy;
				if ((nx >= 0) && (ny >= 0) && (nx < rooms) && (ny < rooms) && !seen[(ny * rooms) + nx]) {
					seen[(ny * rooms) + nx] = true;
					open(pathing, size, (x * 4) + (dx * 2), (y * 4) + (dy * 2));
					open(pathing, size, nx * 4, ny * 4);
					stack[depth++] = (ny * rooms) + nx;
					moved = true;
				}
			}
			if (!moved) {
				depth--;
			}
		}
		return pathing;
	}

	private static void open(final short[] pathing, final int size, final int x, final int y) {
		pathing[(y * size) + x] = 0;
		pathing[(y * size) + x + 1] = 0;
		pathing[((y + 1) * size) + x] = 0;
		pathing[((y + 1) * size) + x + 1] = 0;
	}

	/** Blocks of trees, single cells and walls with gaps, more or less of them. */
	static short[] random(final Random random, final int width, final int height) {
		final short[] pathing = new short[width * height];
		final double single = random.nextDouble() * 0.04;
		for (int i = 0; i < pathing.length; i++) {
			if (random.nextDouble() < single) {
				pathing[i] = WALL;
			}
		}
		final int blocks = random.nextInt((width * height) / 80);
		for (int i = 0; i < blocks; i++) {
			fill(pathing, width, height, random.nextInt(width), random.nextInt(height), 1 + random.nextInt(5),
					1 + random.nextInt(5), WALL);
		}
		final int walls = random.nextInt(5);
		for (int i = 0; i < walls; i++) {
			if (random.nextBoolean()) {
				final int x = random.nextInt(width);
				fill(pathing, width, height, x, 0, 2, height, WALL);
				fill(pathing, width, height, x, random.nextInt(height), 2, random.nextInt(6), (short) 0);
			}
			else {
				final int y = random.nextInt(height);
				fill(pathing, width, height, 0, y, width, 2, WALL);
				fill(pathing, width, height, random.nextInt(width), y, random.nextInt(6), 2, (short) 0);
			}
		}
		return pathing;
	}

	static void fill(final short[] pathing, final int width, final int height, final int x, final int y,
			final int across, final int up, final short value) {
		for (int cellY = y; cellY < Math.min(y + up, height); cellY++) {
			for (int cellX = x; cellX < Math.min(x + across, width); cellX++) {
				pathing[(cellY * width) + cellX] = value;
			}
		}
	}

	static CWorldCollision collision(final PathingGrid grid) {
		return new CWorldCollision(new Rectangle(0, 0, grid.getWidth() * CELL, grid.getHeight() * CELL), 64f);
	}

	static CUnit unit(final float x, final float y, final float radius) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", radius);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "placement", state("CUnitPlacementState"));
		TestObjects.set(unit, "death", state("CUnitDeathState"));
		TestObjects.set(unit, "movement", state("CUnitMovementState"));
		TestObjects.set(unit, "orders", state("CUnitOrderState"));
		TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		TestObjects.set(unit, "playerIndex", 0);
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
		return unit;
	}

	private static Object state(final String name) {
		try {
			final java.lang.reflect.Constructor<?> constructor = Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation." + name)
					.getDeclaredConstructor();
			constructor.setAccessible(true);
			return constructor.newInstance();
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}
}
