package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandCodec;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.protocol.LanData.CmdEntry;
import net.warsmash.lan.protocol.LanData.PresenceEntry;
import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.protocol.LanProtocol;

/** The lockstep rule of the game's steps, against a fake host and a fake game. */
class LockstepTurnManagerTest {
	private static final int INTERVAL = 4;

	private static final class FakeTurns implements LockstepTurnManager.Turns {
		final List<TurnData> queue = new ArrayList<TurnData>();
		final List<Integer> processed = new ArrayList<Integer>();
		final Map<Integer, Integer> checksums = new HashMap<Integer, Integer>();
		int polls;
		int leaves;
		final List<Boolean> pauseReports = new ArrayList<Boolean>();

		@Override
		public void simPaused(final boolean paused) {
			this.pauseReports.add(paused);
		}

		@Override
		public TurnData poll() {
			this.polls++;
			return this.queue.isEmpty() ? null : this.queue.remove(0);
		}

		@Override
		public void processed(final int turn) {
			this.processed.add(turn);
		}

		@Override
		public void checksum(final int tick, final int crc) {
			this.checksums.put(tick, crc);
		}

		@Override
		public void leave() {
			this.leaves++;
		}

		boolean catching;
		int catchTotal;
		int received = -1;
		int caughtUpCalls;
		int tickAtCaughtUp = -1;
		java.util.function.IntSupplier tickSource = () -> -1;

		@Override
		public boolean catchingUp() {
			return this.catching;
		}

		@Override
		public int catchUpTotal() {
			return this.catchTotal;
		}

		@Override
		public int received() {
			return this.received;
		}

		@Override
		public void caughtUp() {
			this.caughtUpCalls++;
			this.tickAtCaughtUp = this.tickSource.getAsInt();
			this.catching = false;
		}

		@Override
		public int queuedSteps() {
			int steps = 0;
			for (final TurnData t : this.queue) {
				steps += t.steps;
			}
			return steps;
		}
	}

	private static final class FakeGame implements LockstepTurnManager.Game {
		int tick;
		int checksumCalls;
		boolean ended;
		boolean paused;
		final Map<Integer, CPlayerCommandCodec.Encoder> players = new HashMap<Integer, CPlayerCommandCodec.Encoder>();
		final Map<Integer, Integer> slotOfParticipant = new HashMap<Integer, Integer>();
		final List<String> notes = new ArrayList<String>();
		final List<String> events = new ArrayList<String>();

		@Override
		public int tick() {
			return this.tick;
		}

		@Override
		public int checksum() {
			this.checksumCalls++;
			return 1000 + this.tick;
		}

		@Override
		public boolean ended() {
			return this.ended;
		}

		@Override
		public boolean simPaused() {
			return this.paused;
		}

		@Override
		public CPlayerUnitOrderListener player(final int slot) {
			if (slot > 3) {
				return null;
			}
			return this.players.computeIfAbsent(slot, s -> new CPlayerCommandCodec.Encoder());
		}

		@Override
		public void note(final int slot, final String note) {
			this.notes.add(this.tick + " " + slot + " " + note);
		}

		@Override
		public int slotOf(final int participant) {
			return this.slotOfParticipant.getOrDefault(participant, -1);
		}
	}

	private final FakeTurns turns = new FakeTurns();
	private final FakeGame game = new FakeGame();
	private long nanos = -7_000_000_000L;
	private final LockstepTurnManager manager = new LockstepTurnManager(this.turns, this.game, INTERVAL,
			() -> this.nanos);

	private static TurnData turn(final int n, final int steps, final CmdEntry... commands) {
		return new TurnData(n, steps, Arrays.asList(commands), new ArrayList<PresenceEntry>());
	}

	/** What the viewer does each frame: steps while the manager allows. Returns the steps made. */
	private int frame() {
		int made = 0;
		while (this.manager.getLatestCompletedTurn() >= this.game.tick) {
			this.game.tick++;
			this.manager.turnCompleted(this.game.tick);
			made++;
		}
		return made;
	}

	private static byte[] move(final float x, final float y) {
		final CPlayerCommandCodec.Encoder encoder = new CPlayerCommandCodec.Encoder();
		encoder.issuePointOrder(7, 8, 851971, x, y, false);
		return encoder.take();
	}

	@Test
	void aGameTheHostSaysIsNotTheOthersIsDroppedWithoutLeavingAndTakesNoMoreTurns() {
		final LanGameSetup setup = new LanGameSetup();
		final LanPlay play = new LanPlay(setup, 1, new net.warsmash.lan.protocol.LanTimings(), v -> {
		}, () -> 0L);
		this.manager.setPlay(play);
		final int[] restarts = { 0 };
		this.manager.setRestarter(() -> restarts[0]++);
		this.turns.queue.add(turn(0, 2));
		assertEquals(2, frame());
		play.onResync(LanProtocol.RESYNC_DESYNC, 40);
		this.turns.queue.add(turn(1, 2));
		assertEquals(0, frame(), "no step after the request");
		assertEquals(1, restarts[0]);
		assertEquals(1, this.turns.queue.size(), "the turn belongs to the new game");
		frame();
		assertEquals(1, restarts[0], "asked for once");
		this.game.ended = true;
		this.manager.turnCompleted(this.game.tick);
		assertEquals(0, this.turns.leaves, "the player did not leave the LAN game");
	}

	@Test
	void noStepWithoutATurn() {
		assertEquals(0, frame());
		assertEquals(0, this.game.tick);
		assertTrue(this.manager.getLatestCompletedTurn() < this.game.tick);
	}

	@Test
	void aTurnAllowsExactlyItsSteps() {
		this.turns.queue.add(turn(0, 2));
		assertEquals(2, frame());
		assertEquals(2, this.game.tick);
		assertEquals(0, frame());
		this.turns.queue.add(turn(1, 2));
		this.turns.queue.add(turn(2, 2));
		assertEquals(4, frame());
		assertEquals(6, this.game.tick);
		assertEquals(3, this.manager.turnsApplied());
	}

	@Test
	void commandsAreAppliedOnceBeforeTheFirstStepOfTheirTurn() {
		final byte[] a = move(1, 2);
		final byte[] b = move(3, 4);
		this.turns.queue.add(turn(0, 2, new CmdEntry(1, 1, a), new CmdEntry(0, 1, b), new CmdEntry(1, 2, b)));
		this.manager.getLatestCompletedTurn();
		assertEquals(0, this.game.tick);
		assertArrayEquals(concat(a, b), this.game.players.get(1).take());
		assertArrayEquals(b, this.game.players.get(0).take());
		this.manager.getLatestCompletedTurn();
		this.manager.getLatestCompletedTurn();
		assertFalse(this.game.players.get(1).take().length > 0, "a turn is applied once");
		assertEquals(1, this.manager.turnsApplied());
	}

	private static byte[] concat(final byte[] a, final byte[] b) {
		final byte[] both = Arrays.copyOf(a, a.length + b.length);
		System.arraycopy(b, 0, both, a.length, b.length);
		return both;
	}

	@Test
	void aSlotWithoutAPlayerIsSkipped() {
		this.turns.queue.add(turn(0, 2, new CmdEntry(9, 1, move(1, 1))));
		assertEquals(2, frame());
		assertTrue(this.game.players.isEmpty());
	}

	@Test
	void aBrokenCommandDoesNotStopTheGame() {
		this.turns.queue.add(turn(0, 2, new CmdEntry(0, 1, new byte[] { 99 }), new CmdEntry(1, 2, move(5, 5))));
		assertEquals(2, frame());
		assertTrue(this.game.players.get(1).take().length > 0);
	}

	@Test
	void theHostHearsOfATurnAfterItsLastStep() {
		this.turns.queue.add(turn(0, 2));
		this.turns.queue.add(turn(1, 2));
		frame();
		assertEquals(Arrays.asList(0, 1), this.turns.processed);
	}

	@Test
	void checksumsAreSentAtTheInterval() {
		for (int n = 0; n < 4; n++) {
			this.turns.queue.add(turn(n, 2));
		}
		frame();
		assertEquals(2, this.turns.checksums.size());
		assertEquals(1004, this.turns.checksums.get(4));
		assertEquals(1008, this.turns.checksums.get(8));
		assertEquals(2, this.game.checksumCalls);
	}

	@Test
	void theRecordingAndTheHostShareOneChecksum() {
		this.turns.queue.add(turn(0, 2));
		this.turns.queue.add(turn(1, 2));
		this.manager.checksumFunction();
		frame();
		// the function a recording uses answers from the value the host was sent
		final int before = this.game.checksumCalls;
		assertEquals(1004, this.manager.checksumFunction().applyAsInt(null));
		assertEquals(before, this.game.checksumCalls);
	}

	@Test
	void aPlayerWhoLeftEndsUpLeavingTheGame() {
		this.game.slotOfParticipant.put(5, 2);
		final List<PresenceEntry> presence = new ArrayList<PresenceEntry>();
		presence.add(new PresenceEntry(5, LanProtocol.PRESENCE_LEFT));
		presence.add(new PresenceEntry(6, LanProtocol.PRESENCE_ABSENT));
		this.turns.queue.add(new TurnData(0, 2, new ArrayList<CmdEntry>(), presence));
		frame();
		final CPlayerCommandCodec.Encoder encoder = this.game.players.get(2);
		assertArrayEquals(new byte[] { CPlayerCommandCodec.LEAVE_GAME }, encoder.take());
		assertEquals(1, this.game.players.size());
	}

	@Test
	void anEndedGameLeavesOnce() {
		this.turns.queue.add(turn(0, 2));
		this.turns.queue.add(turn(1, 2));
		this.game.ended = true;
		frame();
		assertEquals(1, this.turns.leaves);
	}

	@Test
	void aTurnWithNoStepsIsConsumedAndTheNextIsWaitedFor() {
		this.turns.queue.add(turn(0, 0));
		this.turns.queue.add(turn(1, 2));
		assertEquals(2, frame());
		assertEquals(2, this.manager.turnsApplied());
	}

	@Test
	void theTickListenerSeesEveryStep() {
		final List<Integer> ticks = new ArrayList<Integer>();
		this.manager.setTickListener(ticks::add);
		this.turns.queue.add(turn(0, 2));
		frame();
		assertEquals(Arrays.asList(1, 2), ticks);
	}

	@Test
	void aPausedGameTakesTurnsWithoutStepsAndTellsTheHost() {
		this.turns.queue.add(turn(0, 2));
		assertEquals(2, frame());
		this.game.paused = true;
		this.turns.queue.add(turn(1, 0, new CmdEntry(0, 1, move(1, 2))));
		this.manager.whilePaused();
		assertEquals(Arrays.asList(true), this.turns.pauseReports);
		assertTrue(this.game.players.get(0).take().length > 0, "the command of a turn without steps is applied");
		assertEquals(Arrays.asList(0, 1), this.turns.processed);
		assertEquals(2, this.game.tick);
		this.game.paused = false;
		this.manager.whilePaused();
		assertEquals(Arrays.asList(true, false), this.turns.pauseReports);
		this.turns.queue.add(turn(2, 2));
		assertEquals(2, frame());
	}

	@Test
	void aTurnWithStepsSentBeforeTheStopRunsAfterIt() {
		this.turns.queue.add(turn(0, 2));
		frame();
		this.game.paused = true;
		this.turns.queue.add(turn(1, 2, new CmdEntry(0, 1, move(1, 2))));
		this.turns.queue.add(turn(2, 0));
		this.manager.whilePaused();
		assertEquals(2, this.game.tick);
		assertTrue(this.game.players.get(0).take().length > 0, "its commands are applied during the stop");
		this.game.paused = false;
		assertEquals(2, frame());
		assertEquals(4, this.game.tick);
		assertEquals(0, frame());
	}

	@Test
	void aTurnThatComesLateDuringTheStopIsAppliedOnce() {
		this.turns.queue.add(turn(0, 2));
		frame();
		this.game.paused = true;
		this.manager.whilePaused();
		this.turns.queue.add(turn(1, 0, new CmdEntry(0, 1, move(3, 4))));
		this.manager.whilePaused();
		this.manager.whilePaused();
		assertTrue(this.game.players.get(0).take().length > 0);
		assertFalse(this.game.players.get(0).take().length > 0, "applied once");
	}

	@Test
	void aLostHostLeavesTheGameAndTheGamePlaysOnForAMoment() {
		final net.warsmash.lan.LanGameSetup setup = new net.warsmash.lan.LanGameSetup();
		setup.hostOrder = new int[] { 7 };
		final LanPlay play = new LanPlay(setup, 8, new net.warsmash.lan.protocol.LanTimings(), vote -> {
		}, () -> 0L);
		this.manager.setPlay(play);
		this.game.slotOfParticipant.put(7, 1);
		this.turns.queue.add(turn(0, 2));
		assertEquals(2, frame());
		play.onDisconnected("closed by host");
		final int steps = frame();
		assertTrue(steps > 0 && steps < 100, "the game plays a few steps alone: " + steps);
		assertTrue(this.game.players.get(1).take().length > 0, "the host's player leaves the game");
		assertEquals(0, frame());
	}

	@Test
	void aRejoinerReportsCaughtUpOnlyAfterTheArchiveAndWithinFourTurnsOfTheLiveOnes() {
		this.turns.catching = true;
		this.turns.catchTotal = 5;
		for (int i = 0; i < 9; i++) {
			this.turns.queue.add(turn(i, 2));
		}
		this.turns.received = 8;
		this.turns.tickSource = () -> this.game.tick;
		frame();
		assertEquals(1, this.turns.caughtUpCalls);
		// turn 4 is the first with at most four behind it (8 received); its steps are made first: 5 turns of 2 steps
		assertEquals(10, this.turns.tickAtCaughtUp);
		assertTrue(this.turns.processed.contains(4));
	}

	@Test
	void anEmptyArchiveIsCaughtUpAtOnce() {
		this.turns.catching = true;
		this.turns.catchTotal = 0;
		this.turns.received = -1;
		frame();
		assertEquals(1, this.turns.caughtUpCalls);
	}

	@Test
	void pausesOfThePastAreNotReportedWhileCatchingUpButThePresentOneIs() {
		this.turns.catching = true;
		this.turns.catchTotal = 100;
		this.turns.received = 200;
		this.turns.queue.add(turn(0, 0));
		this.game.paused = true;
		this.manager.whilePaused();
		assertTrue(this.turns.pauseReports.isEmpty());
		this.turns.catching = false;
		this.manager.whilePaused();
		assertEquals(Arrays.asList(true), this.turns.pauseReports);
	}

	@Test
	void zeroStepTurnsOfAPauseInTheArchiveAreAllPlayedThroughWithoutStepping() {
		this.turns.catching = true;
		this.turns.catchTotal = 40;
		this.turns.received = 41;
		this.turns.queue.add(turn(0, 2));
		this.game.paused = true;
		for (int i = 1; i < 30; i++) {
			this.turns.queue.add(turn(i, 0));
		}
		this.manager.whilePaused();
		assertEquals(30, this.manager.turnsApplied());
		assertTrue(this.turns.queue.isEmpty());
	}

	@Test
	void aLongPauseInTheArchiveIsPlayedThroughInFewFramesWhileCatchingUp() {
		this.turns.catching = true;
		this.turns.catchTotal = 6001;
		this.turns.received = 6002;
		this.turns.queue.add(turn(0, 2));
		this.game.paused = true;
		for (int i = 1; i < 6000; i++) {
			this.turns.queue.add(turn(i, 0));
		}
		this.manager.whilePaused();
		assertEquals(4096, this.manager.turnsApplied());
		this.manager.whilePaused();
		assertEquals(6000, this.manager.turnsApplied());
		assertTrue(this.turns.queue.isEmpty());
	}

	@Test
	void aPauseOfTheLiveGameTakesNoMoreThanAFewTurnsPerFrame() {
		this.game.paused = true;
		for (int i = 0; i < 200; i++) {
			this.turns.queue.add(turn(i, 0));
		}
		this.manager.whilePaused();
		assertEquals(64, this.manager.turnsApplied());
	}

	@Test
	void theBacklogIsTheReleasedStepsNotYetPlayedWithoutPauseTurns() {
		this.turns.queue.add(turn(0, 2));
		this.turns.queue.add(turn(1, 0));
		this.turns.queue.add(turn(2, 2));
		assertEquals(4, this.manager.backlogSteps());
		this.manager.getLatestCompletedTurn();
		assertEquals(4, this.manager.backlogSteps(), "a turn taken but not played is still behind");
		this.game.tick++;
		this.manager.turnCompleted(this.game.tick);
		assertEquals(3, this.manager.backlogSteps());
		frame();
		assertEquals(0, this.manager.backlogSteps());
	}

	@Test
	void extraStepsStartAboveSixOneAtATimeAndStopAtTwo() {
		for (int n = 0; n < 3; n++) {
			this.turns.queue.add(turn(n, 2));
		}
		assertEquals(0, this.manager.extraSteps(), "six steps behind is ordinary jitter");
		this.turns.queue.add(turn(3, 2));
		for (int backlog = 8; backlog > 2; backlog--) {
			assertEquals(backlog, this.manager.backlogSteps());
			assertEquals(1, this.manager.extraSteps(), "still behind below the start");
			assertTrue(this.manager.isBehind());
			step();
			waitMillis(90);
			assertEquals(0, this.manager.extraSteps(), "the next one is not due yet");
			waitMillis(10);
		}
		assertEquals(0, this.manager.extraSteps());
		assertFalse(this.manager.isBehind());
	}

	@Test
	void extraStepsAboveTenComeEachFrameUntilTwoAreLeft() {
		for (int n = 0; n < 6; n++) {
			this.turns.queue.add(turn(n, 2));
		}
		assertEquals(LockstepTurnManager.MAX_EXTRA_STEPS_PER_FRAME, this.manager.extraSteps());
		assertTrue(this.manager.isBehind());
		for (int i = 0; i < 8; i++) {
			step();
		}
		assertEquals(4, this.manager.backlogSteps());
		assertEquals(2, this.manager.extraSteps(), "still behind below the start");
		step();
		assertEquals(1, this.manager.extraSteps());
		step();
		assertEquals(0, this.manager.extraSteps());
		assertFalse(this.manager.isBehind());
	}

	private void waitMillis(final long millis) {
		this.nanos += millis * 1_000_000L;
	}

	/** Five steps wait: three turns of two, one step of which is played. */
	private void fiveStepsBehind() {
		for (int n = 0; n < 3; n++) {
			this.turns.queue.add(turn(n, 2));
		}
		step();
		assertEquals(5, this.manager.backlogSteps());
	}

	@Test
	void aBacklogThatStaysIsEasedOffToTwoOneStepAtATime() {
		fiveStepsBehind();
		assertEquals(0, this.manager.extraSteps());
		waitMillis(590);
		assertEquals(0, this.manager.extraSteps());
		assertFalse(this.manager.isBehind());
		waitMillis(10);
		assertEquals(1, this.manager.extraSteps());
		assertTrue(this.manager.isBehind());
		step();
		assertEquals(4, this.manager.backlogSteps());
		assertEquals(0, this.manager.extraSteps(), "the next one is not due yet");
		waitMillis(240);
		assertEquals(0, this.manager.extraSteps());
		waitMillis(10);
		assertEquals(1, this.manager.extraSteps());
		step();
		waitMillis(250);
		assertEquals(1, this.manager.extraSteps());
		step();
		assertEquals(2, this.manager.backlogSteps());
		assertEquals(0, this.manager.extraSteps());
		assertFalse(this.manager.isBehind());
		waitMillis(60_000);
		assertEquals(0, this.manager.extraSteps(), "two steps may wait for good");
	}

	@Test
	void threeStepsAreTheLeastThatCountAsWaiting() {
		this.turns.queue.add(turn(0, 2));
		this.turns.queue.add(turn(1, 2));
		step();
		assertEquals(3, this.manager.backlogSteps());
		assertEquals(0, this.manager.extraSteps());
		waitMillis(600);
		assertEquals(1, this.manager.extraSteps());
	}

	@Test
	void aBacklogThatChangesAboveTwoIsStillWaiting() {
		fiveStepsBehind();
		assertEquals(0, this.manager.extraSteps());
		waitMillis(300);
		step();
		step();
		assertEquals(3, this.manager.backlogSteps());
		assertEquals(0, this.manager.extraSteps());
		this.turns.queue.add(turn(3, 2));
		waitMillis(300);
		assertEquals(1, this.manager.extraSteps());
	}

	@Test
	void aDipToTwoStartsTheTimeAnew() {
		fiveStepsBehind();
		assertEquals(0, this.manager.extraSteps());
		waitMillis(590);
		for (int i = 0; i < 3; i++) {
			step();
		}
		assertEquals(2, this.manager.backlogSteps());
		assertEquals(0, this.manager.extraSteps());
		this.turns.queue.add(turn(3, 2));
		assertEquals(0, this.manager.extraSteps());
		waitMillis(590);
		assertEquals(0, this.manager.extraSteps());
		waitMillis(10);
		assertEquals(1, this.manager.extraSteps());
	}

	@Test
	void aDipCountsAlsoWhenTheNextTurnIsThereBeforeTheExtraStepsAreAskedFor() {
		fiveStepsBehind();
		assertEquals(0, this.manager.extraSteps());
		waitMillis(590);
		for (int i = 0; i < 3; i++) {
			step();
		}
		this.turns.queue.add(turn(3, 2));
		waitMillis(10);
		assertEquals(0, this.manager.extraSteps());
		waitMillis(600);
		assertEquals(1, this.manager.extraSteps());
	}

	@Test
	void aPauseMakesNoExtraStepsAndStartsTheTimeAnew() {
		fiveStepsBehind();
		assertEquals(0, this.manager.extraSteps());
		waitMillis(590);
		this.game.paused = true;
		assertEquals(0, this.manager.extraSteps());
		waitMillis(600);
		assertEquals(0, this.manager.extraSteps());
		this.game.paused = false;
		assertEquals(0, this.manager.extraSteps());
		waitMillis(590);
		assertEquals(0, this.manager.extraSteps());
		waitMillis(10);
		assertEquals(1, this.manager.extraSteps());
	}

	@Test
	void aPauseDuringWhichNoExtraStepsAreAskedForStartsTheTimeAnew() {
		fiveStepsBehind();
		assertEquals(0, this.manager.extraSteps());
		waitMillis(100);
		this.game.paused = true;
		this.manager.whilePaused();
		this.game.paused = false;
		waitMillis(590);
		assertEquals(0, this.manager.extraSteps());
		waitMillis(600);
		assertEquals(1, this.manager.extraSteps());
	}

	@Test
	void sevenStepsStartTheExtraStepsAtOnce() {
		for (int n = 0; n < 4; n++) {
			this.turns.queue.add(turn(n, 2));
		}
		step();
		assertEquals(7, this.manager.backlogSteps());
		assertEquals(1, this.manager.extraSteps());
	}

	@Test
	void aPausedGameMakesNoExtraSteps() {
		for (int n = 0; n < 8; n++) {
			this.turns.queue.add(turn(n, 2));
		}
		this.game.paused = true;
		assertEquals(0, this.manager.extraSteps());
		this.game.paused = false;
		assertEquals(LockstepTurnManager.MAX_EXTRA_STEPS_PER_FRAME, this.manager.extraSteps());
	}

	@Test
	void aRejoinerPlayingTheGameThroughHasNoBacklog() {
		this.turns.catching = true;
		for (int n = 0; n < 8; n++) {
			this.turns.queue.add(turn(n, 2));
		}
		assertEquals(0, this.manager.backlogSteps());
		assertEquals(0, this.manager.extraSteps());
		waitMillis(60_000);
		assertEquals(0, this.manager.extraSteps());
	}

	/** One step, as the viewer makes it when the manager allows it; false when it does not. */
	private boolean step() {
		if (this.manager.getLatestCompletedTurn() < this.game.tick) {
			return false;
		}
		this.game.tick++;
		this.manager.turnCompleted(this.game.tick);
		return true;
	}

	/**
	 * A game drawn at 60 frames a second against a host that releases a two step turn every 100 ms: the frame time
	 * gives a step every third frame, as the viewer's time accumulator does, then the extra steps follow.
	 *
	 * @return the backlog after each frame
	 */
	private int[] play(final int frames, final int startTurn, final boolean extra, final List<String> log) {
		final int[] backlog = new int[frames];
		int nextTurn = startTurn;
		for (int f = 0; f < frames; f++) {
			if ((f % 6) == 0) {
				this.turns.queue.add(turn(nextTurn, 2, new CmdEntry(nextTurn & 1, nextTurn, move(nextTurn, f))));
				nextTurn++;
			}
			if ((f % 3) == 0) {
				step();
				drain(log);
			}
			final int more = this.manager.extraSteps();
			if (extra) {
				for (int i = 0; (i < more) && step(); i++) {
					drain(log);
				}
			}
			backlog[f] = this.manager.backlogSteps();
		}
		return backlog;
	}

	/** Notes the commands applied before the step just made, with the step, in the order they were applied. */
	private void drain(final List<String> log) {
		for (int slot = 0; slot < 2; slot++) {
			final CPlayerCommandCodec.Encoder encoder = this.game.players.get(slot);
			if (encoder != null) {
				final byte[] bytes = encoder.take();
				if (bytes.length > 0) {
					log.add(this.game.tick + ":" + slot + ":" + Arrays.toString(bytes));
				}
			}
		}
	}

	@Test
	void aGameThatFellBehindDrainsItsBacklogWithinAFewFrames() {
		for (int n = 0; n < 10; n++) {
			this.turns.queue.add(turn(n, 2));
		}
		assertEquals(20, this.manager.backlogSteps(), "a stand-still of a second left ten turns waiting");
		final int[] backlog = play(240, 10, true, new ArrayList<String>());
		int drainedAt = -1;
		for (int f = 0; f < backlog.length; f++) {
			if (backlog[f] <= LockstepTurnManager.CATCH_UP_UNTIL_STEPS) {
				drainedAt = f;
				break;
			}
		}
		assertTrue(drainedAt >= 0 && drainedAt <= 12, "drained at frame " + drainedAt);
		for (int f = 60; f < backlog.length; f++) {
			assertTrue(backlog[f] <= LockstepTurnManager.CATCH_UP_ABOVE_STEPS,
					"backlog " + backlog[f] + " at frame " + f);
		}
		assertFalse(this.manager.isBehind());
	}

	@Test
	void withoutExtraStepsTheBacklogNeverDrains() {
		for (int n = 0; n < 10; n++) {
			this.turns.queue.add(turn(n, 2));
		}
		final int[] backlog = play(240, 10, false, new ArrayList<String>());
		for (int f = 0; f < backlog.length; f++) {
			assertTrue(backlog[f] >= 18, "backlog " + backlog[f] + " at frame " + f);
		}
	}

	@Test
	void extraStepsChangeNeitherTheCommandsNorTheChecksums() {
		final List<String> paced = new ArrayList<String>();
		for (int n = 0; n < 10; n++) {
			this.turns.queue.add(turn(n, 2, new CmdEntry(n & 1, n, move(n, -n))));
		}
		play(300, 10, true, paced);
		final int pacedTick = this.game.tick;
		final Map<Integer, Integer> pacedSums = new HashMap<Integer, Integer>(this.turns.checksums);
		final List<Integer> pacedAcks = new ArrayList<Integer>(this.turns.processed);

		final FakeTurns otherTurns = new FakeTurns();
		final FakeGame otherGame = new FakeGame();
		final LockstepTurnManager other = new LockstepTurnManager(otherTurns, otherGame, INTERVAL);
		final List<String> plain = new ArrayList<String>();
		for (int n = 0; n < 10; n++) {
			otherTurns.queue.add(turn(n, 2, new CmdEntry(n & 1, n, move(n, -n))));
		}
		// the same turns, every step at the frame pace only
		int nextTurn = 10;
		for (int f = 0; f < 300; f++) {
			if ((f % 6) == 0) {
				otherTurns.queue.add(turn(nextTurn, 2, new CmdEntry(nextTurn & 1, nextTurn, move(nextTurn, f))));
				nextTurn++;
			}
		}
		while (other.getLatestCompletedTurn() >= otherGame.tick && otherGame.tick < pacedTick) {
			otherGame.tick++;
			other.turnCompleted(otherGame.tick);
			for (int slot = 0; slot < 2; slot++) {
				final CPlayerCommandCodec.Encoder encoder = otherGame.players.get(slot);
				if (encoder != null) {
					final byte[] bytes = encoder.take();
					if (bytes.length > 0) {
						plain.add(otherGame.tick + ":" + slot + ":" + Arrays.toString(bytes));
					}
				}
			}
		}
		assertEquals(pacedTick, otherGame.tick);
		assertEquals(plain, paced);
		assertEquals(otherTurns.checksums, pacedSums);
		assertEquals(otherTurns.processed, pacedAcks);
		assertTrue(paced.size() > 40);
	}

	@Test
	void theHostHearsThatAGameItKnowsAsPausedRunsWhenItIsCaughtUp() {
		this.turns.catching = true;
		this.turns.catchTotal = 100;
		this.turns.received = 200;
		this.turns.queue.add(turn(0, 0));
		this.manager.whilePaused();
		assertTrue(this.turns.pauseReports.isEmpty());
		this.turns.catching = false;
		this.manager.whilePaused();
		assertEquals(Arrays.asList(false), this.turns.pauseReports);
	}

	@Test
	void theGameIsToldOnceThatItIsSharedAndWhoIsAwayFromIt() {
		this.game.slotOfParticipant.put(5, 2);
		final int[] states = { LanProtocol.PRESENCE_ABSENT, LanProtocol.PRESENCE_REJOINING,
				LanProtocol.PRESENCE_PLAYING, LanProtocol.PRESENCE_LEFT };
		for (int n = 0; n < states.length; n++) {
			final List<PresenceEntry> presence = new ArrayList<PresenceEntry>();
			presence.add(new PresenceEntry(5, states[n]));
			this.turns.queue.add(new TurnData(n, 1, new ArrayList<CmdEntry>(), presence));
		}
		frame();
		assertEquals(Arrays.asList("0 0 shared", "0 2 away", "1 2 away", "2 2 back"), this.game.notes);
	}
}
