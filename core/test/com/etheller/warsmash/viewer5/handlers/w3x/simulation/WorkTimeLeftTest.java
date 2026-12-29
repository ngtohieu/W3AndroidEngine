package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;

/** The rest of the time the info panel of a building tells, at the rate its work goes on, and none while it stands. */
class WorkTimeLeftTest {
	private static final int BUILD_TIME = 60;

	private final UiFrameState state = new UiFrameState();
	private CSimulation game;
	private CUnit unit;
	private UiFrameWriter writer;
	private int tick = 1000;

	@BeforeEach
	void setUp() throws IOException, ReflectiveOperationException {
		this.game = new StepBenchWorld(20).game;
		final AbilityDataUI pictures = TestObjects.allocate(AbilityDataUI.class);
		for (final Field field : AbilityDataUI.class.getDeclaredFields()) {
			if (Map.class.isAssignableFrom(field.getType())) {
				TestObjects.set(pictures, field.getName(), new HashMap<>());
			}
		}
		this.writer = new UiFrameWriter(pictures, new FrameTemplateEnvironment(), new DataTable(StringBundle.EMPTY), null, 0);
		for (final CUnit candidate : this.game.getUnits()) {
			if ((candidate.getPlayerIndex() == 0) && !candidate.isBuilding()) {
				this.unit = candidate;
			}
		}
		TestObjects.set(this.unit.getUnitType(), "buildTime", BUILD_TIME);
		final long[] keys = { UiFrameWriter.unitKey(this.unit.getHandleId(), this.unit.getCreationSerial()) };
		this.writer.setSelection(keys, 1, this.unit.getHandleId());
	}

	/** The steps of the game in which the work goes on at the rate, and what the panel is told after the last. */
	private float after(final int steps, final float rate) {
		for (int i = 0; i < steps; i++) {
			this.tick++;
			this.unit.production.constructionProgress += WarsmashConstants.SIMULATION_STEP_TIME * rate;
			TestObjects.set(this.game, "gameTurnTick", this.tick);
			this.writer.write(this.game, this.state, 0);
		}
		return this.state.active.queueSecondsLeft;
	}

	private void train() {
		this.unit.getBuildQueue()[0] = this.unit.getTypeId();
		this.unit.getBuildQueueTypes()[0] = QueueItemType.UNIT;
	}

	@Test
	void theTimeOfATrainedUnitRunsToItsEndAndOnToTheNext() {
		train();
		assertEquals(50, after(200, 1), 0.01f);
		assertEquals(50 / 60f, 1 - this.state.active.queueProgress, 0.01f);
		// written again within the same step
		this.writer.write(this.game, this.state, 0);
		assertEquals(50, this.state.active.queueSecondsLeft, 0.01f);
		this.unit.production.constructionProgress = 0;
		assertEquals(BUILD_TIME, after(1, 0), 0.01f);
	}

	@Test
	void aQueueThatStandsTellsNoTime() {
		train();
		after(200, 1);
		assertEquals(0, after(1, 0), 0);
		assertEquals(50, after(1, 1), 0.1f);
	}

	@Test
	void aBuildingTellsTheTimeAtTheRateOfThoseWhoBuildIt() {
		this.unit.production.constructing = true;
		assertEquals(50, after(200, 1), 0.01f);
		assertEquals(25, after(1, 2), 0.1f, "helped");
		assertEquals(0, after(1, 0), 0, "nobody builds");
	}

	@Test
	void theRateOfAWhileAgoIsNotTheRateNow() {
		train();
		after(200, 1);
		this.writer.setSelection(new long[0], 0, 0);
		this.writer.write(this.game, this.state, 0);
		// it stood half of the time
		this.tick += 1000;
		this.unit.production.constructionProgress += 25;
		final long[] keys = { UiFrameWriter.unitKey(this.unit.getHandleId(), this.unit.getCreationSerial()) };
		this.writer.setSelection(keys, 1, this.unit.getHandleId());
		assertEquals(0, after(1, 1), 0);
		assertEquals(25, after(1, 1), 0.2f);
	}
}
