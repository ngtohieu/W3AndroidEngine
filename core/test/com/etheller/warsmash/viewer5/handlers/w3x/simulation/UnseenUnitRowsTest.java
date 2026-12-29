package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.Field;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;

/** What a frame says of the units the player does not see is taken over from the frame before, all others are read. */
class UnseenUnitRowsTest {
	private static final int UNITS = 200;
	private static final int STEPS = 300;

	private final StepBenchWorld world = new StepBenchWorld(UNITS);
	private final SimFrame[] frames = { new SimFrame(), new SimFrame() };

	UnseenUnitRowsTest() throws IOException {
	}

	private SimFrame write(final SimFrameWriter writer, final int step) {
		final SimFrame frame = this.frames[step & 1];
		frame.units.clear();
		frame.projectiles.clear();
		frame.items.clear();
		writer.write(this.world.game, frame);
		return frame;
	}

	@Test
	void unitsInTheFogAreRarelyWrittenWhole() {
		// A player with nobody on the map.
		final SimFrameWriter writer = new SimFrameWriter(null, 5);
		long rows = 0;
		for (int step = 0; step < STEPS; step++) {
			this.world.step();
			rows += write(writer, step).units.count;
		}
		assertTrue(writer.getWholeUnitRows() < (rows / 4), writer.getWholeUnitRows() + " of " + rows);
	}

	/** Units come out of the fog, go into it, die and are made meanwhile. */
	@Test
	void everyRowTheScreenShowsIsAsIfWrittenAnew() throws IllegalAccessException {
		final SimFrameWriter writer = new SimFrameWriter(null, 0);
		final CSimulation game = this.world.game;
		CUnit own = null;
		for (final CUnit unit : game.getUnits()) {
			own = (own == null) && (unit.getPlayerIndex() == 0) ? unit : own;
		}
		final CUnit jumper = this.world.unit(StepBenchWorld.CARRIER, 1, 200, 200);
		boolean unseen = false;
		int appeared = 0;
		for (int step = 0; step < STEPS; step++) {
			this.world.step();
			if ((step % 30) == 29) {
				final boolean away = ((step / 30) & 1) != 0;
				jumper.setPoint(away ? 200 : own.getX() + 100, away ? 200 : own.getY(), game.getWorldCollision(),
						game.getRegionManager());
				jumper.setLife(game, jumper.getLife() - 1000000);
			}
			final SimFrame frame = write(writer, step);
			final SimFrame fresh = new SimFrame();
			new SimFrameWriter(null, 0).write(this.world.game, fresh);
			final UnitFrameState before = this.frames[(step + 1) & 1].units;
			assertEquals(fresh.units.count, frame.units.count);
			for (int row = 0; row < fresh.units.count; row++) {
				if (!fresh.units.has(row, UnitFrameState.VISIBLE_TO_LOCAL | UnitFrameState.BUILDING)) {
					unseen = true;
					assertUnseenRow(fresh.units, frame.units, row, step);
					continue;
				}
				final int last = before.indexOf(fresh.units.handle[row]);
				if ((last >= 0) && !before.has(last, UnitFrameState.VISIBLE_TO_LOCAL | UnitFrameState.BUILDING)) {
					appeared++;
				}
				assertSameRow(fresh.units, frame.units, row, step);
			}
		}
		assertTrue(unseen);
		assertTrue(appeared > 0, "no unit came out of the fog");
	}

	private static void assertUnseenRow(final UnitFrameState expected, final UnitFrameState actual, final int row,
			final int step) {
		assertEquals(expected.handle[row], actual.handle[row], "handle in step " + step);
		assertEquals(expected.serial[row], actual.serial[row], "serial in step " + step);
		assertEquals(expected.typeId[row], actual.typeId[row], "typeId in step " + step);
		assertEquals(expected.owner[row], actual.owner[row], "owner in step " + step);
		assertEquals(expected.x[row], actual.x[row], "x in step " + step);
		assertEquals(expected.y[row], actual.y[row], "y in step " + step);
		assertEquals(expected.z[row], actual.z[row], "z in step " + step);
		assertEquals(expected.facing[row], actual.facing[row], "facing in step " + step);
		assertEquals(expected.life[row], actual.life[row], "life in step " + step);
		final int read = UnitFrameState.HIDDEN | UnitFrameState.DEAD | UnitFrameState.VISIBLE_TO_LOCAL;
		assertEquals(expected.flags[row] & read, actual.flags[row] & read, "flags in step " + step);
	}

	private static void assertSameRow(final UnitFrameState expected, final UnitFrameState actual, final int row,
			final int step) throws IllegalAccessException {
		for (final Field column : UnitFrameState.class.getFields()) {
			if (!column.getType().isArray()) {
				continue;
			}
			// More than one number a unit has only its path, of which as many count as the row says.
			final boolean path = "path".equals(column.getName());
			final int width = path ? UnitFrameState.PATH_POINTS * 2 : 1;
			final int used = path ? expected.pathCount[row] * 2 : 1;
			for (int i = 0; i < used; i++) {
				assertEquals(Array.get(column.get(expected), (row * width) + i),
						Array.get(column.get(actual), (row * width) + i), column.getName() + " in step " + step);
			}
		}
	}
}
