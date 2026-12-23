package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.Element;

class CreepCampsTest {
	private static final float LINK = 832;
	private final CreepCamps camps = new CreepCamps();

	private static CreepCamps.Creep creep(final int handle, final float x, final int level) {
		return new CreepCamps.Creep(handle, 1, x, 0, level, false);
	}

	private String shown() {
		final StringBuilder marks = new StringBuilder();
		for (final CreepCamps.Camp camp : this.camps.getCamps()) {
			marks.append((int) camp.x).append(':').append(camp.getLevels()).append(' ');
		}
		return marks.toString().trim();
	}

	@Test
	void theMarkStandsWhereTheFirstCreepWasPlaced() {
		this.camps.start(Arrays.asList(creep(1, 100, 5), creep(2, 500, 4), creep(3, 1300, 1)), LINK);
		assertEquals("100:10", shown());
	}

	@Test
	void aCampHasTwelveCreepsAtMost() {
		final List<CreepCamps.Creep> heap = new ArrayList<>();
		for (int i = 0; i < 13; i++) {
			heap.add(creep(i, 100 + i, 1));
		}
		this.camps.start(heap, LINK);
		assertEquals("100:12 112:1", shown());
	}

	@Test
	void aCreepJoinsTheNearestCamp() {
		this.camps.start(Arrays.asList(creep(1, 0, 1), creep(2, 1000, 10), creep(3, 700, 5)), LINK);
		assertEquals("0:1 1000:15", shown());
	}

	@Test
	void theLinkDistanceItselfStillLinks() {
		this.camps.start(Arrays.asList(creep(1, 0, 1), creep(2, 832, 1), creep(3, 1665, 1)), LINK);
		assertEquals("0:2 1665:1", shown());
	}

	@Test
	void aCampKeepsItsMarkUntilItIsSeenEmpty() {
		final CreepCamps.Creep first = creep(1, 0, 5);
		final CreepCamps.Creep second = creep(2, 100, 5);
		this.camps.start(Arrays.asList(first, second), LINK);
		this.camps.update(Collections.singletonList(second), LINK);
		this.camps.forgetEmpty((camp) -> true);
		assertEquals("0:10", shown());
		// Its last creep chases somebody far away.
		this.camps.update(Collections.singletonList(creep(2, 5000, 5)), LINK);
		this.camps.forgetEmpty((camp) -> true);
		assertEquals("0:10", shown());
		this.camps.update(Collections.emptyList(), LINK);
		this.camps.forgetEmpty((camp) -> false);
		assertEquals("0:10", shown());
		this.camps.forgetEmpty((camp) -> true);
		assertEquals("", shown());
	}

	@Test
	void creepsMadeLaterOpenAWeakCampOrJoinTheOneThere() {
		final CreepCamps.Creep first = creep(1, 0, 5);
		this.camps.start(Collections.singletonList(first), LINK);
		this.camps.update(Arrays.asList(first, creep(2, 300, 20), creep(3, 4000, 20)), LINK);
		assertEquals("0:5 4000:0", shown());
		// The creeps of the first camp died out of sight; others are made at its mark.
		this.camps.update(Collections.singletonList(creep(3, 4000, 20)), LINK);
		this.camps.update(Arrays.asList(creep(3, 4000, 20), creep(4, 200, 20)), LINK);
		this.camps.forgetEmpty((camp) -> true);
		assertEquals("0:5 4000:0", shown());
	}

	@Test
	void aHiddenCreepOpensNoCampBeforeItIsShownAndKeepsItsOwn() {
		this.camps.update(Collections.singletonList(new CreepCamps.Creep(1, 1, 0, 0, 1, true)), LINK);
		assertEquals("", shown());
		this.camps.update(Collections.singletonList(creep(1, 0, 1)), LINK);
		this.camps.update(Collections.singletonList(new CreepCamps.Creep(1, 1, 0, 0, 1, true)), LINK);
		this.camps.forgetEmpty((camp) -> true);
		assertEquals("0:0", shown());
	}

	@Test
	void aHiddenCreepAmongTheFirstHasNoMark() {
		final CreepCamps.Creep hidden = new CreepCamps.Creep(1, 1, 0, 0, 5, true);
		final CreepCamps.Creep shown = creep(2, 5000, 6);
		this.camps.start(Arrays.asList(hidden, shown), LINK);
		this.camps.update(Arrays.asList(hidden, shown), LINK);
		assertEquals("5000:6", shown());
		this.camps.update(Arrays.asList(creep(1, 0, 5), shown), LINK);
		assertEquals("5000:6 0:0", shown());
	}

	private static final class RecordingFrame extends SpriteFrame {
		private float speed;
		private int sequence;

		private RecordingFrame() {
			super(null, null, null, null);
		}

		@Override
		public void setAnimationSpeed(final float speedRatio) {
			this.speed = speedRatio;
		}

		@Override
		public void setSequence(final int index) {
			this.sequence = index;
		}
	}

	@Test
	void aMarkWithANewModelStartsToPulse() {
		final RecordingFrame frame = TestObjects.allocate(RecordingFrame.class);
		frame.sequence = -1;
		MeleeUIMinimapPanel.startPulse(frame, 0.5f);
		assertEquals(0.5f, frame.speed);
		assertEquals(0, frame.sequence);
	}

	@Test
	void theMarksPulseAtTheSpeedOfTheData() {
		assertEquals(0.5f, MeleeUIMinimapPanel.creepCampPulseSpeed(null));
		assertEquals(0.25f, MeleeUIMinimapPanel.creepCampPulseSpeed(speed("0.25")));
		assertEquals(2f, MeleeUIMinimapPanel.creepCampPulseSpeed(speed("5")));
		assertEquals(0f, MeleeUIMinimapPanel.creepCampPulseSpeed(speed("-1")));
	}

	private static Element speed(final String value) {
		final Element minimap = new Element("Minimap", null);
		minimap.setField("MinimapCampPulseScale", value);
		return minimap;
	}
}
