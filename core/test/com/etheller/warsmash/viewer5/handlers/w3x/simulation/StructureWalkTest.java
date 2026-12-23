package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;

/** What a creep knows of the walks round it when the ground changes. */
class StructureWalkTest {
	private static final int CELLS = 160;
	private static final float CREEP = 2480;

	private final PathingGrid grid = grid();
	private final CStructureWalk walk = new CStructureWalk();

	private static PathingGrid grid() {
		try {
			final War3MapWpm wpm = new War3MapWpm(null);
			wpm.getSize()[0] = CELLS;
			wpm.getSize()[1] = CELLS;
			wpm.setPathing(new short[CELLS * CELLS]);
			return new PathingGrid(wpm, new float[] { 0, 0 });
		}
		catch (final IOException exc) {
			throw new IllegalStateException(exc);
		}
	}

	private static CUnit unit(final float x, final float y, final float collisionSize, final int footprint) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		TestObjects.set(type, "collisionSize", collisionSize);
		if (footprint > 0) {
			final int[] pixels = new int[footprint * footprint];
			Arrays.fill(pixels, 0xFFFF00FF);
			TestObjects.set(type, "buildingPathingPixelMap", new ArgbImage(footprint, footprint, pixels));
		}
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "acquisition", new CUnitAcquisitionState());
		TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		TestObjects.set(unit, "movement", new CUnitMovementState());
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
		return unit;
	}

	private void block(final int minX, final int minY, final int maxX, final int maxY, final boolean blocked) {
		for (int y = minY; y <= maxY; y++) {
			for (int x = minX; x <= maxX; x++) {
				this.grid.setCellPathing(x, y, blocked ? PathingFlags.UNWALKABLE : 0);
			}
		}
	}

	@Test
	void aTreeOffTheWayDoesNotMakeTheCreepSearchForTheStructureAgain() {
		final CUnit creep = unit(CREEP, CREEP, 16, 0);
		final CUnit hall = unit(CREEP - 1200, CREEP, 72, 8);
		final int cell = this.grid.getCellX(CREEP);
		block(cell - 16, cell - 40, cell - 15, cell + 40, true);
		assertEquals(false, this.walk.isShort(this.grid, creep, hall, true));
		// trees beyond the creep
		for (int i = 0; i < 40; i++) {
			block(cell + 14, cell + i, cell + 14, cell + i, true);
		}
		assertEquals(false, this.walk.isShort(this.grid, creep, hall, false));
		// one that falls, but the row behind it still stands
		block(cell - 16, cell, cell - 16, cell, false);
		assertEquals(false, this.walk.isShort(this.grid, creep, hall, false));
		block(cell - 16, cell, cell - 15, cell + 1, false);
		assertNull(this.walk.isShort(this.grid, creep, hall, false));
	}

	@Test
	void aTreeWhereNoWayLeadsDoesNotMakeTheCreepSearchTheWaysToUnitsAgain() {
		final CUnit creep = unit(CREEP, CREEP, 16, 0);
		final CUnit wisp = unit(CREEP - 600, CREEP, 16, 0);
		final int cell = this.grid.getCellX(CREEP);
		block(cell - 9, 0, cell - 8, CELLS - 1, true);
		this.walk.searchUnitWays(this.grid, creep);
		block(cell - 25, cell, cell - 25, cell, true);
		assertTrue(!this.walk.needsUnitWays(this.grid, creep, wisp));
		block(cell - 9, cell, cell - 9, cell, false);
		assertTrue(this.walk.needsUnitWays(this.grid, creep, wisp));
	}

	/** Whatever changes, what the creep still knows is what one that looks for the first time finds out. */
	@Test
	void whatIsStillKnownAfterAChangeIsRight() {
		final Random random = new Random(3);
		int known = 0;
		for (int map = 0; map < 25; map++) {
			block(0, 0, CELLS - 1, CELLS - 1, false);
			for (int i = 0; i < 45; i++) {
				final int x = random.nextInt(CELLS - 30);
				final int y = random.nextInt(CELLS - 30);
				final boolean wide = random.nextBoolean();
				block(x, y, x + (wide ? 25 : 1), y + (wide ? 1 : 25), true);
			}
			final float collisionSize = new float[] { 0, 8, 16, 31, 32, 48 }[random.nextInt(6)];
			final CUnit creep = unit(CREEP + random.nextInt(64), CREEP + random.nextInt(64), collisionSize, 0);
			final List<CUnit> targets = new ArrayList<>();
			for (int i = 0; i < 12; i++) {
				final double angle = random.nextDouble() * 2 * Math.PI;
				final double distance = 700 + (random.nextDouble() * 850);
				targets.add(unit(Math.round((CREEP + (Math.cos(angle) * distance)) / 64) * 64,
						Math.round((CREEP + (Math.sin(angle) * distance)) / 64) * 64, 16, i < 6 ? 4 + random.nextInt(9) : 0));
			}
			for (int change = 0; change < 40; change++) {
				final int x = random.nextInt(CELLS - 3);
				final int y = random.nextInt(CELLS - 3);
				block(x, y, x + 2, y + 2, random.nextBoolean());
				final CUnit newcomer = unit(creep.getX(), creep.getY(), collisionSize, 0);
				for (final CUnit target : targets) {
					if (target.getUnitType().getBuildingPathingPixelMap() == null) {
						if (this.walk.needsUnitWays(this.grid, creep, target)) {
							this.walk.searchUnitWays(this.grid, creep);
						}
						else {
							known++;
						}
						if (newcomer.acquisition.structureWalks == null) {
							this.walk.searchUnitWays(this.grid, newcomer);
						}
						assertEquals(this.walk.isShortToUnit(this.grid, newcomer, target),
								this.walk.isShortToUnit(this.grid, creep, target));
						continue;
					}
					final Boolean kept = this.walk.isShort(this.grid, creep, target, false);
					final Boolean found = this.walk.isShort(this.grid, unit(creep.getX(), creep.getY(), collisionSize, 0),
							target, true);
					assertNotNull(found);
					if (kept != null) {
						known++;
						assertEquals(found, kept);
					}
					this.walk.isShort(this.grid, creep, target, true);
				}
			}
		}
		assertTrue(known > 3000, known + " known");
	}

	@Test
	void theCellsAUnitFitsOnAreThoseItCouldWalkTo() {
		final Random random = new Random(5);
		for (int y = 0; y < CELLS; y++) {
			for (int x = 0; x < CELLS; x++) {
				this.grid.setCellPathing(x, y, random.nextInt(6) > 0 ? 0
						: random.nextBoolean() ? PathingFlags.UNWALKABLE : PathingFlags.UNWALKABLE | PathingFlags.UNSWIMABLE);
			}
		}
		final int size = 30;
		final boolean[] pathable = new boolean[size * size];
		for (final MovementType type : MovementType.values()) {
			for (final float collisionSize : new float[] { 0, 8, 16, 31, 32, 48, 72 }) {
				for (final int first : new int[] { -20, 60, CELLS - 10 }) {
					this.grid.findPathableCells(first, first + 3, size, type, collisionSize, pathable);
					for (int i = 0; i < pathable.length; i++) {
						assertEquals(this.grid.isPathable(this.grid.getWorldX(first + (i % size)),
								this.grid.getWorldY(first + 3 + (i / size)), type, collisionSize), pathable[i]);
					}
				}
			}
		}
	}
}
