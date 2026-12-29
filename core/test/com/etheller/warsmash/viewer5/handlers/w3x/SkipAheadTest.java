package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.locks.LockSupport;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.lan.LanRejoin;
import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;

/** A game that skipped ahead without drawing shows, and is, the same as one that drew every step. */
class SkipAheadTest {
	private static final int START = 300;

	/** The columns of a state, each cut to its rows. */
	private static List<String> rows(final Object state, final boolean numbered) throws Exception {
		final int count = state.getClass().getField("count").getInt(state);
		final List<String> columns = new ArrayList<>();
		for (final Field field : state.getClass().getFields()) {
			if (!field.getType().isArray() || Modifier.isStatic(field.getModifiers())) {
				continue;
			}
			if (field.getName().equals("serial") || field.getName().equals("targetSerial")
					|| (!numbered && field.getName().equals("handle"))) {
				// counted over all the games of a process; the numbers of missiles count those that were shown
				continue;
			}
			final Object array = field.get(state);
			final StringBuilder column = new StringBuilder(field.getName());
			final int each = field.getName().equals("path") ? UnitFrameState.PATH_POINTS * 2 : 1;
			for (int i = 0; i < (count * each); i++) {
				if ((each == 1) || ((i % each) < (((UnitFrameState) state).pathCount[i / each] * 2))) {
					column.append(' ').append(Array.get(array, i));
				}
			}
			columns.add(column.toString());
		}
		columns.add("rows " + count);
		return columns;
	}

	private static void describe(final List<String> all, final SimFrame frame) throws Exception {
		assertTrue(frame.units.count > 10);
		all.add("frame " + frame.tick + " " + frame.gameTimeMillis + " " + frame.timeOfDay);
		all.addAll(rows(frame.units, true));
		all.addAll(rows(frame.items, true));
		for (int row = frame.trees.nextRow(-1); row >= 0; row = frame.trees.nextRow(row)) {
			all.add("tree " + frame.trees.handle(row) + " " + frame.trees.x(row) + " " + frame.trees.y(row) + " "
					+ frame.trees.life(row) + " " + frame.trees.flags(row));
		}
		all.addAll(rows(frame.projectiles, false));
	}

	/** All there is to see and to compare at the step reached and the five drawn after it. */
	private static List<String> reached(final SimThreadMode mode, final int steps, final boolean skip) throws Exception {
		final SkippingGame game = new SkippingGame(mode);
		try {
			if (skip) {
				// several frames of the skip, each with a few steps
				game.skipTo(START + steps, 300_000L);
			}
			else {
				for (int i = 0; i < steps; i++) {
					game.drawnStep();
				}
			}
			final List<String> all = new ArrayList<>();
			for (int after = 0; after < 5; after++) {
				game.hold();
				all.add("step " + game.game.getGameTurnTick() + " " + SimulationChecksum.compute(game.game));
				all.addAll(game.shown());
				all.add(game.animations.toString());
				game.release();
				if (mode.usesFrames()) {
					describe(all, game.ring().latest());
				}
				game.drawnStep();
			}
			if (mode.usesFrames()) {
				describe(all, game.shownFrame());
			}
			return all;
		}
		finally {
			game.close();
		}
	}

	@ParameterizedTest
	@EnumSource(SimThreadMode.class)
	void theGameAndThePictureAreThoseOfAGameThatDrewEveryStep(final SimThreadMode mode) throws Exception {
		final StringBuilder everything = new StringBuilder();
		for (final int steps : new int[] { 1, 2, 7, 40, 55, 130, 400 }) {
			final List<String> drawn = reached(mode, steps, false);
			final List<String> skipped = reached(mode, steps, true);
			for (int i = 0; i < drawn.size(); i++) {
				assertEquals(drawn.get(i), skipped.get(i), mode + ", " + steps + " steps, line " + i);
			}
			assertEquals(drawn.size(), skipped.size());
			everything.append(drawn);
		}
		assertTrue(everything.indexOf("spawnProjectileArt") > 0, "a missile in the air");
		assertTrue(everything.indexOf("spawnPersistent") > 0, "the art of a buff");
	}

	/** The next game of the process has a render thread of its own. */
	@ParameterizedTest
	@EnumSource(SimThreadMode.class)
	void aClosedGameLeavesNoRenderThreadBehind(final SimThreadMode mode) throws Exception {
		new SkippingGame(mode).close();
		final Throwable[] wrong = new Throwable[1];
		final Thread other = new Thread(SimThreadGuard::assertGl);
		other.setUncaughtExceptionHandler((thread, exc) -> wrong[0] = exc);
		other.start();
		other.join();
		assertNull(wrong[0]);
	}

	private static List<String> moments(final SkippingGame game) {
		final List<String> moments = new ArrayList<>(game.calls);
		moments.removeIf(call -> !call.startsWith("spawnDamageSound") && !call.startsWith("spawnTemporary")
				&& !call.startsWith("createInstantAttackEffect"));
		return moments;
	}

	/** The sounds and effects of a moment that come from the last step skipped on. */
	private static List<String> momentsAfter(final SimThreadMode mode, final boolean skip) throws Exception {
		final SkippingGame game = new SkippingGame(mode);
		try {
			if (skip) {
				game.skipTo(START + 400, 300_000L);
			}
			else {
				for (int i = 0; i < 399; i++) {
					game.drawnStep();
				}
				assertTrue(moments(game).size() > 10, "the skipped part has some");
				game.calls.clear();
				game.drawnStep();
			}
			for (int i = 0; i < 40; i++) {
				game.drawnStep();
			}
			return moments(game);
		}
		finally {
			game.close();
		}
	}

	/** What was seen for a moment in the skipped part does not come afterwards. */
	@ParameterizedTest
	@EnumSource(SimThreadMode.class)
	void whatIsOverIsNotShownAfterwards(final SimThreadMode mode) throws Exception {
		final List<String> drawn = momentsAfter(mode, false);
		assertTrue(!drawn.isEmpty());
		assertEquals(drawn, momentsAfter(mode, true));
	}

	private static long allocated() {
		final com.sun.management.ThreadMXBean threads =
				(com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
		long all = 0;
		for (final long bytes : threads.getThreadAllocatedBytes(threads.getAllThreadIds())) {
			all += Math.max(0, bytes);
		}
		return all;
	}

	/** With 12 units, most of them idle after the fight. It was 2.4 KB while every player's selection was looked at. */
	@ParameterizedTest
	@EnumSource(SimThreadMode.class)
	void aSkippedStepLeavesLittleGarbage(final SimThreadMode mode) throws Exception {
		final SkippingGame game = new SkippingGame(mode);
		game.silent = true;
		try {
			game.skipTo(START + 6000, 40_000_000L);
			final long before = allocated();
			game.skipTo(START + 12000, 40_000_000L);
			final long each = (allocated() - before) / 6000;
			System.out.println("a skipped step leaves " + each + " bytes, " + mode);
			assertTrue(each < 1700, each + " bytes a step");
		}
		finally {
			game.close();
		}
	}

	/** Floating texts live in game time in a skip too, so those of the skipped part neither pile up nor come at once. */
	@ParameterizedTest
	@EnumSource(SimThreadMode.class)
	void floatingTextsOfTheSkippedPartAreGoneOrAsOldAsTheyWouldBe(final SimThreadMode mode) throws Exception {
		final SkippingGame game = new SkippingGame(mode);
		try {
			final TextTag early = new TextTag(new Vector3(), new Vector2(), "early", Color.WHITE, 3, 2, 10, 0);
			final TextTag lasting = new TextTag(new Vector3(), new Vector2(), "lasting", Color.WHITE, 100, 90, 10, 0);
			game.viewer.textTags.add(early);
			game.viewer.textTags.add(lasting);
			game.skipTo(START + 200, 1_000_000L);
			assertEquals(Collections.singletonList(lasting), game.viewer.textTags);
			assertEquals(90f, lasting.getRemainingLife(), 0.01f);
		}
		finally {
			game.close();
		}
	}

	/** Steps of 20 ms, as in a big battle on a slow device: with the wait for a 60 Hz screen, still within 100 ms. */
	@ParameterizedTest
	@EnumSource(SimThreadMode.class)
	void noStepIsBegunThatWouldEndPastTheFrame(final SimThreadMode mode) throws Exception {
		final SkippingGame game = new SkippingGame(mode);
		try {
			game.viewer.gameTurnManager = new GameTurnManager() {
				@Override
				public int getLatestCompletedTurn() {
					return Integer.MAX_VALUE;
				}

				@Override
				public void turnCompleted(final int gameTurnTick) {
					// a wake left over from the hand-over to the game's thread ends the first park at once
					final long end = System.nanoTime() + 20_000_000L;
					for (long left = 20_000_000L; left > 0; left = end - System.nanoTime()) {
						LockSupport.parkNanos(left);
					}
				}

				@Override
				public void framesSkipped(final float skippedCount) {
				}
			};
			// at most three steps a frame
			assertTrue(game.skipTo(START + 12, LanRejoin.FRAME_NANOS) >= 4);
		}
		finally {
			game.close();
		}
	}
}
