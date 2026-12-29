package com.etheller.warsmash.viewer5.handlers.w3x.simthread;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CPlayerStateListener.CPlayerStateNotifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapFlag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;

class SimThreadTest {
	private static final Duration LIMIT = Duration.ofSeconds(60);

	@AfterEach
	void forgetTheThreads() {
		// the guard keeps the thread a game started; the other tests run their simulations on the test thread
		SimThreadGuard.reset();
	}

	private abstract static class Steps implements SimThread.Stepper {
		@Override
		public void idle() {
		}
	}

	/** Serves the simulation thread's calls as the render thread does each frame, until a failure comes out. */
	private static RuntimeException serveUntilFailure(final SimThread thread) {
		final long end = System.nanoTime() + LIMIT.toNanos();
		while (System.nanoTime() < end) {
			try {
				thread.serve();
			}
			catch (final RuntimeException e) {
				return e;
			}
			Thread.onSpinWait();
		}
		fail("the simulation thread's failure never reached the render thread");
		return null;
	}

	@Test
	void aCallWhoseCatchUpFailsEndsWithThatFailureOnBothThreads() {
		assertTimeoutPreemptively(LIMIT, () -> {
			final SimThread[] holder = new SimThread[1];
			final AtomicInteger answers = new AtomicInteger();
			holder[0] = new SimThread(new Steps() {
				@Override
				public int step(final int pendingSteps) {
					holder[0].callOnRender(() -> 42);
					answers.incrementAndGet();
					return SimThread.STEPPED;
				}
			});
			final SimThread thread = holder[0];
			final NullPointerException playing = new NullPointerException("a frame could not be played");
			thread.setBeforeCall(() -> {
				throw playing;
			});
			thread.start();
			thread.grant(1, 10);
			assertSame(playing, serveUntilFailure(thread));
			// the step that waited for the call did not go on, and the thread does not keep the render thread waiting
			assertSame(playing, assertThrows(NullPointerException.class, thread::hold));
			assertSame(playing, assertThrows(NullPointerException.class, thread::serve));
			assertTrue(answers.get() == 0);
			assertTrue(thread.shutdown(1000));
		});
	}

	@Test
	void aHoldAskedForInAStepNeverWaitsForTheStepItself() {
		assertTimeoutPreemptively(LIMIT, () -> {
			final SimThread[] holder = new SimThread[1];
			final AtomicBoolean passed = new AtomicBoolean();
			final CountDownLatch done = new CountDownLatch(1);
			holder[0] = new SimThread(new Steps() {
				@Override
				public int step(final int pendingSteps) {
					// a dialog's quit button, applied as a command in the step, once asked for exactly this
					try {
						holder[0].hold();
						holder[0].release();
						passed.set(holder[0].tryHold());
						holder[0].release();
					}
					finally {
						done.countDown();
					}
					return SimThread.STEPPED;
				}
			});
			final SimThread thread = holder[0];
			thread.start();
			thread.grant(1, 10);
			if (SimThreadGuard.ENABLED) {
				// the checks flag the hold instead of letting it pass, so that the tests find who asks for it
				final RuntimeException failure = serveUntilFailure(thread);
				assertTrue(failure.getMessage().contains("simulation thread"), failure.getMessage());
			}
			else {
				done.await();
				assertTrue(passed.get());
			}
			assertTrue(thread.shutdown(1000));
		});
	}

	@Test
	void aHoldThatWaitsForAStepPlaysTheCatchUpInTheCallersOwnFrame() {
		assertTimeoutPreemptively(LIMIT, () -> {
			final SimThread[] holder = new SimThread[1];
			final CountDownLatch inStep = new CountDownLatch(1);
			holder[0] = new SimThread(new Steps() {
				@Override
				public int step(final int pendingSteps) {
					inStep.countDown();
					holder[0].callOnRender(() -> 1);
					return SimThread.STEPPED;
				}
			});
			final SimThread thread = holder[0];
			final AtomicBoolean caughtUpInHold = new AtomicBoolean();
			thread.setBeforeCall(() -> {
				for (final StackTraceElement frame : Thread.currentThread().getStackTrace()) {
					if ("hold".equals(frame.getMethodName())) {
						caughtUpInHold.set(true);
					}
				}
			});
			thread.start();
			thread.grant(1, 10);
			inStep.await();
			// a step runs: a try takes nothing and plays nothing, which is what code drawn inside a pass must use
			assertFalse(thread.tryHold());
			assertFalse(caughtUpInHold.get());
			// a hold waits for the step, and so plays what the render side is behind with where it was called
			thread.hold();
			assertTrue(caughtUpInHold.get());
			thread.release();
			assertTrue(thread.shutdown(1000));
		});
	}

	@Test
	void theGuardRejectsAWaitWhileTheInterfaceIsDrawn() {
		Assumptions.assumeTrue(SimThreadGuard.ENABLED);
		assertThrows(IllegalStateException.class, () -> SimThreadGuard.drawnTooEarly("blocking simulation hold"));
	}

	@Test
	void aFailedStepIsThrownOnTheRenderThreadAndNoStepFollows() {
		assertTimeoutPreemptively(LIMIT, () -> {
			final AtomicInteger steps = new AtomicInteger();
			final IllegalStateException broken = new IllegalStateException("a step failed");
			final SimThread thread = new SimThread(new Steps() {
				@Override
				public int step(final int pendingSteps) {
					steps.incrementAndGet();
					throw broken;
				}
			});
			thread.start();
			thread.grant(5, 10);
			assertSame(broken, serveUntilFailure(thread));
			assertSame(broken, assertThrows(IllegalStateException.class, () -> thread.grant(1, 10)));
			assertSame(broken, assertThrows(IllegalStateException.class, thread::tryHold));
			assertSame(broken, assertThrows(IllegalStateException.class, () -> thread.run(() -> {
			})));
			assertTrue(steps.get() == 1);
			assertTrue(thread.shutdown(1000));
		});
	}

	@Test
	void aFailedIdleWorkIsThrownOnTheRenderThread() {
		assertTimeoutPreemptively(LIMIT, () -> {
			final IllegalArgumentException broken = new IllegalArgumentException("a command failed");
			final SimThread thread = new SimThread(new SimThread.Stepper() {
				@Override
				public int step(final int pendingSteps) {
					return SimThread.STEPPED;
				}

				@Override
				public void idle() {
					throw broken;
				}
			});
			thread.start();
			assertSame(broken, serveUntilFailure(thread));
			assertTrue(thread.shutdown(1000));
		});
	}

	@Test
	void aFailedRenderCallFailsTheStepThatMadeIt() {
		assertTimeoutPreemptively(LIMIT, () -> {
			final SimThread[] holder = new SimThread[1];
			final UnsupportedOperationException refused = new UnsupportedOperationException("the render side refused");
			holder[0] = new SimThread(new Steps() {
				@Override
				public int step(final int pendingSteps) {
					holder[0].callOnRender(() -> {
						throw refused;
					});
					return SimThread.STEPPED;
				}
			});
			final SimThread thread = holder[0];
			thread.start();
			thread.grant(1, 10);
			assertSame(refused, serveUntilFailure(thread));
			assertTrue(thread.shutdown(1000));
		});
	}

	@Test
	void shutdownWaitsForTheStepThatRuns() {
		assertTimeoutPreemptively(LIMIT, () -> {
			final AtomicBoolean inStep = new AtomicBoolean();
			final AtomicBoolean stepEnded = new AtomicBoolean();
			final SimThread[] holder = new SimThread[1];
			holder[0] = new SimThread(new Steps() {
				@Override
				public int step(final int pendingSteps) {
					inStep.set(true);
					try {
						Thread.sleep(300);
					}
					catch (final InterruptedException e) {
						Thread.currentThread().interrupt();
					}
					// a call made late in the step is still served while the render thread waits for the end
					holder[0].callOnRender(() -> 1);
					stepEnded.set(true);
					return SimThread.STEPPED;
				}
			});
			final SimThread thread = holder[0];
			thread.start();
			thread.grant(1, 10);
			while (!inStep.get()) {
				Thread.onSpinWait();
			}
			assertFalse(thread.shutdown(50));
			assertTrue(stepEnded.get());
			assertFalse(thread.isBusy());
		});
	}

	@Test
	void shutdownFromTheCallTheThreadWaitsOnFailsInsteadOfWaiting() {
		assertTimeoutPreemptively(LIMIT, () -> {
			final SimThread[] holder = new SimThread[1];
			final AtomicReference<RuntimeException> refused = new AtomicReference<>();
			holder[0] = new SimThread(new Steps() {
				@Override
				public int step(final int pendingSteps) {
					holder[0].callOnRender(() -> {
						try {
							holder[0].shutdown(1000);
						}
						catch (final IllegalStateException e) {
							refused.set(e);
						}
						return null;
					});
					return SimThread.STEPPED;
				}
			});
			final SimThread thread = holder[0];
			thread.start();
			thread.grant(1, 10);
			final long end = System.nanoTime() + LIMIT.toNanos();
			while ((refused.get() == null) && (System.nanoTime() < end)) {
				thread.serve();
				Thread.onSpinWait();
			}
			assertTrue(refused.get() != null);
			assertTrue(thread.shutdown(1000));
		});
	}

	private static CSimulation gameWithGold(final int gold) {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "gameData", GameDataConstants.current());
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < WarsmashConstants.MAX_PLAYERS; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "scores", new int[CPlayerScore.VALUES.length]);
			TestObjects.set(player, "stateNotifier", new CPlayerStateNotifier());
			TestObjects.set(player, "gold", gold);
			players.add(player);
		}
		TestObjects.set(game, "players", players);
		final War3MapConfig mapConfig = TestObjects.allocate(War3MapConfig.class);
		TestObjects.set(mapConfig, "mapFlagToEnabled", new EnumMap<CMapFlag, Boolean>(CMapFlag.class));
		TestObjects.set(game, "mapConfig", mapConfig);
		return game;
	}

	@Test
	void aRecordedGameQuitFromTheRenderThreadWritesItsLastChecksumOnlyWhileTheSimulationIsHeld() throws IOException {
		Assumptions.assumeTrue(SimThreadGuard.ENABLED);
		final Thread simulation = new Thread(() -> {
		}, "simulation");
		SimThreadGuard.registerSim(simulation);
		SimThreadGuard.registerGl(Thread.currentThread());
		try {
			// the steps are the simulation thread's: the guard sees them as made there
			SimThreadGuard.renderHoldsSimulation(true);
			final CSimulation game = gameWithGold(5);
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			final CReplayHeader header = new CReplayHeader("test", "abc1234", false, "Maps/Test.w3x", 0x1234abcd, 4096,
					0x5eed, 1L, 1337, 0, 1.0f, CMapDifficulty.NORMAL, 20, Collections.emptyList(), null);
			final CReplayRecorder recorder = new CReplayRecorder(game, new CReplayWriter(bytes, header), 20,
					g -> g.getGameTurnTick());
			for (int i = 0; i < 36; i++) {
				TestObjects.set(game, "gameTurnTick", game.getGameTurnTick() + 1);
				recorder.afterStep();
			}
			SimThreadGuard.renderHoldsSimulation(false);

			assertThrows(IllegalStateException.class, recorder::gameEnded);
			assertFalse(recorder.isEnded());

			SimThreadGuard.renderHoldsSimulation(true);
			recorder.gameEnded();
			SimThreadGuard.renderHoldsSimulation(false);
			assertTrue(recorder.isEnded());
			final CReplay replay = CReplay.read(new ByteArrayInputStream(bytes.toByteArray()));
			assertTrue(replay.getFinalChecksum() != null);
			assertTrue(replay.getFinalChecksum().getTick() == 36);
		}
		finally {
			SimThreadGuard.renderHoldsSimulation(false);
		}
	}
}
