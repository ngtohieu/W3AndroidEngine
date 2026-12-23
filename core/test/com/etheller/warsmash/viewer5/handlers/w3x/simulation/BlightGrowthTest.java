package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.blight.CAbilityBlight;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

/** When the blight of a building grows: by one amount every interval of exact game time, the first at once. */
class BlightGrowthTest {
	private static final int FIRST_TICK = 100;
	private static final War3ID ID = War3ID.fromString("Abli");

	private final BlightTestGame map = new BlightTestGame();
	private final CSimulation game = this.map.game;
	private final CUnit building = TestObjects.allocate(CUnit.class);
	/** The step the game is at. */
	private int tick = FIRST_TICK;

	BlightGrowthTest() throws IOException {
	}

	private static CAbilityBlight blight(final float area, final float interval) {
		return new CAbilityBlight(1, ID, ID, true, 64f, area, interval);
	}

	/** Runs that many steps; what the blight grew to in each of them: "hundredths since the start: radius in tiles". */
	private List<String> run(final CAbilityBlight ability, final int steps) {
		final List<String> growth = new ArrayList<>();
		for (int i = 0; i < steps; i++) {
			this.map.setTick(++this.tick);
			final int before = CBlight.getBlightCornerRadius(ability.getCurrentRadius());
			this.game.fireDueTimers();
			ability.onTick(this.game, this.building);
			final int after = CBlight.getBlightCornerRadius(ability.getCurrentRadius());
			if (after != before) {
				growth.add(((this.tick - FIRST_TICK) * 5) + ": " + after);
			}
		}
		return growth;
	}

	@Test
	void theFirstGrowthIsAtOnceAndTheRestInTheStepOfTheirTime() {
		this.map.setTick(this.tick);
		final CAbilityBlight ability = blight(768f, 0.08f);
		ability.onAdd(this.game, this.building);
		assertEquals("4: -128, -128 .. 128, 128", this.map.blight());
		assertEquals(64f, ability.getCurrentRadius());
		// 0.16, 0.32, 0.48, 0.64 and 0.80 s, each in the step that covers it
		assertEquals(Arrays.asList("20: 2", "35: 3", "50: 4", "65: 5", "80: 6"), run(ability, 60));
		assertEquals(0, this.game.getActiveTimers().size());
	}

	@Test
	void anAreaOf960EndsAtEightTiles() {
		this.map.setTick(this.tick);
		final CAbilityBlight ability = blight(960f, 0.08f);
		ability.onAdd(this.game, this.building);
		final List<String> growth = run(ability, 60);
		assertEquals("115: 8", growth.get(growth.size() - 1));
	}

	@Test
	void theGrowthIsMadeAtItsExactTime() {
		this.map.setTick(this.tick);
		final CAbilityBlight ability = blight(256f, 0.08f);
		ability.onAdd(this.game, this.building);
		final List<Long> thousandths = new ArrayList<>();
		final CTimer clock = new CTimer() {
			@Override
			protected boolean isExactTiming() {
				return true;
			}

			@Override
			public void onFire(final CSimulation simulation) {
				if (ability.getCurrentRadius() > 128f) {
					thousandths.add(Math.round((CTimer.currentTime(simulation) - (FIRST_TICK * 0.05)) * 1000));
					kill(simulation);
				}
			}
		};
		clock.setTimeoutTime(0.01f);
		clock.startRepeatingTimerWithDelay(this.game, 0.01f);
		run(ability, 10);
		// The clock looks every 0.01 s: grown at 0.16 it sees it at 0.17, not at the end of the step at 0.20.
		assertEquals(Arrays.asList(170L), thousandths);
	}

	@Test
	void aBuildingThatIsLostStopsGrowingAndOneThatLivesAgainGoesOn() {
		this.map.setTick(this.tick);
		final CAbilityBlight ability = blight(768f, 0.08f);
		ability.onAdd(this.game, this.building);
		run(ability, 4);
		ability.onDeath(this.game, this.building);
		final String left = this.map.blight();
		for (int i = 0; i < 20; i++) {
			this.map.setTick(++this.tick);
			this.game.fireDueTimers();
		}
		assertEquals(left, this.map.blight());
		run(ability, 40);
		assertEquals(768f, ability.getCurrentRadius());
	}

	@Test
	void aDisabledAbilityDoesNotGrow() {
		this.map.setTick(this.tick);
		final CAbilityBlight ability = blight(768f, 0.08f);
		ability.onAdd(this.game, this.building);
		ability.onRemove(this.game, this.building);
		assertEquals(0, this.game.getActiveTimers().size());
	}
}
