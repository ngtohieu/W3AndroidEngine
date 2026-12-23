package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;

/** The unit on the screen turns as the facing that scripts read does, at every frame rate. */
class DrawnTurnTest {
	private static final int TICKS = 120;

	/** The facing GetUnitFacing gives at each 0.03 s of a turn from one facing to another. */
	private static float[] scriptFacings(final int curve, final float from, final float to) throws Exception {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		type.setOrientationInterpolation(curve);
		final Class<?> statsClass = Class.forName(CUnit.class.getPackage().getName() + ".CUnitStatsState");
		final Constructor<?> makeStats = statsClass.getDeclaredConstructor();
		makeStats.setAccessible(true);
		final Object stats = makeStats.newInstance();
		TestObjects.set(stats, "drawnFacing", from);
		TestObjects.set(stats, "drawnFacingTick", 0);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "stats", stats);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "facing", to);
		final Class<?> unitUpdate = Class.forName(CUnit.class.getPackage().getName() + ".CUnitUpdate");
		final Method tickAt = unitUpdate.getDeclaredMethod("drawnFacingTick", double.class);
		tickAt.setAccessible(true);
		final Method update = unitUpdate.getDeclaredMethod("updateDrawnFacing", CUnit.class, int.class);
		update.setAccessible(true);
		final float[] facings = new float[TICKS + 1];
		for (int tick = 0; tick <= TICKS; tick++) {
			update.invoke(null, unit, tickAt.invoke(null, tick * 0.03));
			facings[tick] = (Float) TestObjects.get(stats, "drawnFacing");
		}
		return facings;
	}

	private static float apart(final float a, final float b) {
		final float apart = Math.abs(a - b) % 360;
		return Math.min(apart, 360 - apart);
	}

	@Test
	void theUnitTurnsAsScriptsReadItAtEveryFrameRate() throws Exception {
		for (int curve = 0; curve < OrientationInterpolation.VALUES.length; curve++) {
			for (final float to : new float[] { 5, 90, 179, 200, 300 }) {
				final float[] expected = scriptFacings(curve, 0, to);
				for (final int framesInATick : new int[] { 1, 2, 4 }) {
					final DrawnTurn turn = new DrawnTurn();
					turn.set(0);
					for (int tick = 1; tick <= TICKS; tick++) {
						float facing = 0;
						for (int frame = 0; frame < framesInATick; frame++) {
							facing = turn.turn(OrientationInterpolation.VALUES[curve], to,
									DrawnTurn.TICK / framesInATick);
						}
						assertTrue(apart(expected[tick], facing) < 0.001f, "curve " + curve + " to " + to + ", "
								+ framesInATick + " frames in a tick, tick " + tick + ": " + facing + " for "
								+ expected[tick]);
					}
				}
			}
		}
	}

	@Test
	void aLongFrameTakesEveryTickInIt() {
		final OrientationInterpolation curve = OrientationInterpolation.OI3;
		final DrawnTurn each = new DrawnTurn();
		final DrawnTurn one = new DrawnTurn();
		float facing = 0;
		for (int tick = 0; tick < 8; tick++) {
			facing = each.turn(curve, 120, DrawnTurn.TICK);
		}
		assertEquals(facing, one.turn(curve, 120, 8 * DrawnTurn.TICK), 0.001f);
	}

	@Test
	void theFramesBetweenTwoTicksGoTheWayEvenly() {
		final DrawnTurn turn = new DrawnTurn();
		final OrientationInterpolation curve = OrientationInterpolation.OI1;
		final float half = turn.turn(curve, 90, DrawnTurn.TICK / 2);
		final float whole = turn.turn(curve, 90, DrawnTurn.TICK / 2);
		assertTrue(half > 0);
		assertEquals(whole / 2, half, 0.0001f);
	}

	@Test
	void aSetFacingEndsTheTurn() {
		final DrawnTurn turn = new DrawnTurn();
		turn.turn(OrientationInterpolation.OI1, 90, 0.1f);
		turn.set(200);
		assertEquals(200f, turn.turn(OrientationInterpolation.OI1, 200, 0.1f));
	}
}
