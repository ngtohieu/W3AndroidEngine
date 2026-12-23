package com.etheller.warsmash.input.touch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

/** What the fingers mean does not depend on how fast the frames come: a slow one works off many of their moments. */
class SlowFrameGestureTest {
	private static final long LONGEST = 1200;
	private static final int GAMES = 1500;

	private static void finger(final TouchStage stage, final int id, final PointerEvent.Action action, final float x,
			final float y, final long time) {
		if (time <= LONGEST) {
			stage.finger(id, action, x, y, 1000 + time);
		}
	}

	/** The clicks of the moments, posted one by one, with a frame every so many milliseconds. */
	private static List<String> play(final TouchLayout layout, final long frame, final Consumer<TouchStage> setUp,
			final Object[]... moments) {
		final TouchStage stage = new TouchStage();
		stage.start(TouchSettings.defaults(1f, ControlScheme.TOUCH), layout);
		try {
			setUp.accept(stage);
			int next = 0;
			for (long time = 0; time <= (LONGEST + frame); time++) {
				while ((next < moments.length) && (((Integer) moments[next][4]) == time)) {
					final Object[] m = moments[next++];
					finger(stage, (Integer) m[0], (PointerEvent.Action) m[1], (Integer) m[2], (Integer) m[3], time);
				}
				if ((time % frame) == 0) {
					stage.frame(1000 + time);
				}
			}
			final List<String> out = new ArrayList<>(stage.clicks);
			if ((stage.cameraX != 0) || (stage.cameraY != 0)) {
				out.add("camera moved");
			}
			assertTrue(!TouchInputRouter.shiftShown() || !VirtualModifiers.isShiftDown());
			return out;
		}
		finally {
			stage.end();
		}
	}

	private static Object[] at(final int id, final PointerEvent.Action action, final int x, final int y,
			final int time) {
		return new Object[] { id, action, x, y, time };
	}

	private static Object[] down(final int x, final int y, final int time) {
		return at(0, PointerEvent.Action.DOWN, x, y, time);
	}

	private static Object[] move(final int x, final int y, final int time) {
		return at(0, PointerEvent.Action.MOVE, x, y, time);
	}

	private static Object[] up(final int x, final int y, final int time) {
		return at(0, PointerEvent.Action.UP, x, y, time);
	}

	private static void same(final List<String> expected, final TouchLayout layout, final Consumer<TouchStage> setUp,
			final Object[]... moments) {
		for (final long frame : new long[] { 5, 16, 33, 100, 150, 200, 300, 600 }) {
			assertEquals(expected, play(layout, frame, setUp, moments), layout + " with a frame every " + frame + " ms");
		}
	}

	private static void nothing(final TouchStage stage) {
	}

	@Test
	void aHeldFingerGivesTheOrderThoughItLiftsInTheSameFrame() {
		same(List.of("R 500,400"), TouchLayout.CLASSIC, SlowFrameGestureTest::nothing, down(500, 400, 10),
				up(500, 400, 330));
	}

	@Test
	void aHeldFingerThatMovesOnLaterHasGivenTheOrder() {
		same(List.of("R 500,400"), TouchLayout.CLASSIC, SlowFrameGestureTest::nothing, down(500, 400, 10),
				move(600, 400, 330), up(600, 400, 350));
	}

	@Test
	void aHeldButtonShowsItsTipAndIsNotPushed() {
		same(List.of(), TouchLayout.DOUBLE_TAP, SlowFrameGestureTest::nothing, down(1250, 850, 10),
				up(1250, 850, 330));
	}

	@Test
	void aTapOnAButtonPushesIt() {
		same(List.of("button 1"), TouchLayout.DOUBLE_TAP, SlowFrameGestureTest::nothing, down(1250, 850, 10),
				up(1250, 850, 280));
	}

	@Test
	void aQuickTapIsAnOrderAndASlowOneSelects() {
		same(List.of("R 500,400"), TouchLayout.SMART, stage -> stage.world = PointKind.ENEMY, down(500, 400, 10),
				up(500, 400, 90));
		same(List.of("L 500,400"), TouchLayout.SMART, stage -> stage.world = PointKind.ENEMY, down(500, 400, 10),
				up(500, 400, 10 + (int) TouchSettings.DEFAULT_BOX_HOLD_MS + 5));
	}

	@Test
	void twoTapsAreADoubleTapByTheirOwnTimes() {
		same(List.of("L 500,400", "R 500,400"), TouchLayout.DOUBLE_TAP, SlowFrameGestureTest::nothing,
				down(500, 400, 10), up(500, 400, 60), down(502, 400, 300), up(502, 400, 340));
		same(List.of("L 500,400", "L 502,400"), TouchLayout.DOUBLE_TAP, SlowFrameGestureTest::nothing,
				down(500, 400, 10), up(500, 400, 60), down(502, 400, 330), up(502, 400, 370));
	}

	@Test
	void twoTapsOnAnEnemyAreADoubleTapByTheirOwnTimes() {
		same(List.of("R 500,400"), TouchLayout.DOUBLE_TAP, stage -> stage.world = PointKind.ENEMY, down(500, 400, 10),
				up(500, 400, 60), down(502, 400, 300), up(502, 400, 340));
		same(List.of("L 500,400", "L 502,400"), TouchLayout.DOUBLE_TAP, stage -> stage.world = PointKind.ENEMY,
				down(500, 400, 10), up(500, 400, 60), down(502, 400, 330), up(502, 400, 370));
	}

	@Test
	void theCameraOrTheBoxIsChosenByHowLongTheFingerRested() {
		same(List.of("camera moved"), TouchLayout.DOUBLE_TAP, SlowFrameGestureTest::nothing, down(500, 400, 10),
				move(560, 400, 60), move(600, 400, 80), up(600, 400, 100));
		final int rested = 10 + (int) TouchSettings.DEFAULT_BOX_HOLD_MS + 5;
		same(List.of("box 500,400 to 600,400"), TouchLayout.DOUBLE_TAP, SlowFrameGestureTest::nothing,
				down(500, 400, 10), move(560, 400, rested), move(600, 400, rested + 10), up(600, 400, rested + 20));
	}

	@Test
	void aLiftFarFromTheLastMoveEndsADragAndNoTap() {
		same(List.of("box 500,400 to 600,400"), TouchLayout.CLASSIC, SlowFrameGestureTest::nothing,
				down(500, 400, 10), up(600, 400, 60));
	}

	@Test
	void aDragOffAButtonPushesNothing() {
		same(List.of(), TouchLayout.CLASSIC, SlowFrameGestureTest::nothing, down(1250, 850, 10), move(1250, 700, 60),
				up(1250, 700, 90));
	}

	@Test
	void twoFingersThatMovedAndCameBackAreNoTap() {
		same(List.of("camera moved"), TouchLayout.CLASSIC, stage -> stage.command = true,
				at(0, PointerEvent.Action.DOWN, 500, 400, 10), at(1, PointerEvent.Action.DOWN, 700, 400, 20),
				at(0, PointerEvent.Action.MOVE, 560, 400, 60), at(1, PointerEvent.Action.MOVE, 760, 400, 60),
				at(0, PointerEvent.Action.MOVE, 503, 400, 110), at(1, PointerEvent.Action.MOVE, 703, 400, 110),
				at(0, PointerEvent.Action.UP, 503, 400, 160), at(1, PointerEvent.Action.UP, 703, 400, 160));
	}

	@Test
	void aSpellAimedByAHeldFingerIsCastWhereItLifts() {
		same(List.of("cast 500,400"), TouchLayout.DOUBLE_TAP, stage -> stage.command = true, down(500, 400, 10),
				up(500, 400, 330));
	}

	@Test
	void theScreenLearnsHowLongAgoTheFingerActed() {
		final List<Long> ages = new ArrayList<>();
		final TouchStage stage = new TouchStage() {
			@Override
			public boolean touchDown(final int x, final int y, final int pointer, final int button) {
				ages.add(TouchInputRouter.inputAgeMillis());
				return super.touchDown(x, y, pointer, button);
			}
		};
		stage.start(TouchSettings.defaults(1f, ControlScheme.TOUCH), TouchLayout.CLASSIC);
		try {
			stage.finger(0, PointerEvent.Action.DOWN, 500, 400, 1010);
			stage.finger(0, PointerEvent.Action.UP, 500, 400, 1060);
			stage.finger(0, PointerEvent.Action.DOWN, 500, 400, 1200);
			stage.finger(0, PointerEvent.Action.UP, 500, 400, 1250);
			stage.frame(1300);
			assertEquals(List.of(240L, 50L), ages);
			assertEquals(0, TouchInputRouter.inputAgeMillis());
		}
		finally {
			stage.end();
		}
	}

	@Test
	void aLiftThatArrivesWhileTheFrameIsBusyComesBeforeTheHold() {
		final TouchStage[] busy = new TouchStage[1];
		final TouchStage stage = new TouchStage() {
			@Override
			public boolean touchDown(final int x, final int y, final int pointer, final int button) {
				if (this.clock.get() < 1500) {
					// Working off this click takes long, and meanwhile the finger comes down again and lifts.
					busy[0].clock.set(1500);
				}
				return super.touchDown(x, y, pointer, button);
			}
		};
		busy[0] = stage;
		stage.start(TouchSettings.defaults(1f, ControlScheme.TOUCH), TouchLayout.CLASSIC);
		try {
			stage.finger(0, PointerEvent.Action.DOWN, 500, 400, 1000);
			stage.finger(0, PointerEvent.Action.UP, 500, 400, 1050);
			stage.finger(0, PointerEvent.Action.DOWN, 700, 400, 1100);
			stage.frame(1110);
			stage.finger(0, PointerEvent.Action.UP, 700, 400, 1200);
			stage.frame(1510);
			assertEquals(List.of("L 500,400", "L 700,400"), stage.clicks);
		}
		finally {
			stage.end();
		}
	}

	/** Up to three fingers at random, without a word on what they should mean: only that it is the same for any frame. */
	private static List<PointerEvent> randomFingers(final Random random) {
		final List<PointerEvent> events = new ArrayList<>();
		final float[][] down = new float[3][];
		float lastX = 500;
		float lastY = 300;
		long time = 1000;
		for (int i = 0; i < 30; i++) {
			time += 1 + random.nextInt(random.nextInt(4) == 0 ? 400 : 60);
			final int id = random.nextInt(3);
			final boolean near = random.nextInt(2) == 0;
			final float x = near ? lastX + random.nextInt(8) : random.nextInt(TouchStage.WIDTH);
			final float y = near ? lastY + random.nextInt(8) : random.nextInt(TouchStage.HEIGHT);
			if (down[id] == null) {
				if ((id > 0) && (random.nextInt(3) > 0)) {
					continue;
				}
				down[id] = new float[] { x, y };
				events.add(event(id, PointerEvent.Action.DOWN, x, y, time));
			}
			else if (random.nextInt(2) == 0) {
				down[id] = new float[] { x, y };
				events.add(event(id, PointerEvent.Action.MOVE, x, y, time));
				final int other = random.nextInt(3);
				if ((other != id) && (down[other] != null)) {
					down[other][0] += random.nextInt(60) - 30;
					down[other][1] += random.nextInt(60) - 30;
					events.add(event(other, PointerEvent.Action.MOVE, down[other][0], down[other][1], time));
				}
			}
			else {
				events.add(event(id, random.nextInt(12) == 0 ? PointerEvent.Action.CANCEL : PointerEvent.Action.UP,
						down[id][0], down[id][1], time));
				down[id] = null;
			}
			lastX = x;
			lastY = y;
		}
		return events;
	}

	private static PointerEvent event(final int id, final PointerEvent.Action action, final float x, final float y,
			final long time) {
		return new PointerEvent(id, PointerEvent.Tool.FINGER, action, x, y, 0, 1, 10, 0, time);
	}

	private static List<String> play(final long seed, final int frame) {
		final Random random = new Random(seed);
		final TouchStage stage = new TouchStage();
		final TouchSettings settings = TouchSettings.defaults(1f, ControlScheme.TOUCH);
		// The camera scrolls on by the frames while a finger rests at the edge, as it should.
		settings.edgeScrollZonePx = 0;
		stage.start(settings, TouchLayout.values()[random.nextInt(TouchLayout.values().length)]);
		try {
			stage.world = random.nextBoolean() ? PointKind.GROUND : PointKind.ENEMY;
			stage.command = random.nextInt(4) == 0;
			stage.building = stage.command && random.nextBoolean();
			final List<PointerEvent> events = randomFingers(random);
			int next = 0;
			final long end = events.get(events.size() - 1).timeMillis + 1000;
			for (long time = 1000; time <= (end + frame); time += frame) {
				while ((next < events.size()) && (events.get(next).timeMillis <= time)) {
					stage.router.post(events.get(next++));
				}
				stage.frame(time);
			}
			final List<String> out = new ArrayList<>(stage.clicks);
			out.add("camera " + Math.round(stage.cameraX) + "," + Math.round(stage.cameraY));
			return out;
		}
		finally {
			stage.end();
		}
	}

	@Test
	void anyFingersMeanTheSameWithEveryFrameRate() {
		for (long seed = 0; seed < GAMES; seed++) {
			final List<String> fast = play(seed, 1);
			for (final int frame : new int[] { 16, 100, 300 }) {
				assertEquals(fast, play(seed, frame), "game " + seed + " with a frame every " + frame + " ms");
			}
		}
	}
}
