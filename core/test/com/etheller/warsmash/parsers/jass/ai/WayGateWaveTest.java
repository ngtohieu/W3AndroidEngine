package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.neutral.CAbilityWayGate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;

/** Waves of a computer player against a base behind a hedge that only a Way Gate leads past. */
class WayGateWaveTest {
	private static final int SECOND = 20;
	private static final int WAVE = 30;
	private static final float HEDGE = 6720;
	private static final War3ID FIGHTER = AIPlayersWorld.id('a', "Foo");

	private AIPlayersWorld world;
	private final List<CUnit> wave = new ArrayList<>();
	private CUnit target;

	private AIController start(final String send, final boolean gates, final boolean open) throws Exception {
		this.world = AIPlayersWorld.withScripts("function main takes nothing returns nothing\n"
				+ "call SetCampaignAI()\n"
				+ "call StopGathering()\ncall SetGroupsFlee(true)\ncall SetCaptainHome(3, 6144, 9700)\ncall Sleep(3)\ncall InitAssault()\n"
				+ "call AddAssault(" + WAVE + ", @foo)\n" + send + "\nendfunction\n", null);
		for (final CUnit unit : new ArrayList<>(this.world.game.getUnitsIncludingNew())) {
			if (this.world.game.isNeutralAggressive(unit.getPlayerIndex())) {
				this.world.game.removeUnit(unit);
			}
			else if ((unit.getPlayerIndex() == 1) && unit.isBuilding()) {
				this.target = unit;
			}
		}
		this.world.hedge(HEDGE);
		if (gates) {
			gates(open);
		}
		for (int i = 0; i < WAVE; i++) {
			this.wave.add(this.world.game.createUnit(FIGHTER, 0, 5950 + ((i % 4) * 80), 9600 + ((i / 4) * 80), 270));
		}
		return this.world.ai.get(0).getController();
	}

	private void gates(final boolean open) {
		final CUnit gate = this.world.game.createUnit(War3ID.fromString("xGat"), 15, 9000, 8500, 270);
		final CUnit other = this.world.game.createUnit(War3ID.fromString("xGat"), 15, 3000, 5000, 270);
		link(gate, 3000, 4800, open);
		link(other, 9000, 8700, open);
	}

	private static void link(final CUnit gate, final float x, final float y, final boolean open) {
		final CAbilityWayGate ability = gate.getFirstAbilityOfType(CAbilityWayGate.class);
		ability.setDestination(new AbilityPointTarget(x, y));
		ability.setGateEnabled(open);
	}

	static long looked() throws ReflectiveOperationException {
		final Field points = PerfStats.class.getDeclaredField("pathIterations");
		points.setAccessible(true);
		return points.getLong(null);
	}

	private void seconds(final int seconds) {
		for (int i = 0; i < (seconds * SECOND); i++) {
			this.world.game.update();
		}
	}

	private long past() {
		return this.wave.stream().filter((unit) -> unit.getY() < HEDGE).count();
	}

	private void goesThroughAndOnToItsTarget(final String send) throws Exception {
		start(send, true, true);
		seconds(55);
		assertEquals(WAVE, past());
		seconds(40);
		assertTrue(this.target.getLife() < this.target.getMaximumLife(), "life left " + this.target.getLife());
	}

	@Test
	void aWaveGoesThroughAnOpenGateAndOnToItsTarget() throws Exception {
		goesThroughAndOnToItsTarget("call AttackMoveXY(6144, 1744)");
	}

	@Test
	void aSuicideWaveGoesThroughAnOpenGateAndOnToItsTarget() throws Exception {
		goesThroughAndOnToItsTarget("call SuicidePlayer(Player(1), false)");
	}

	/** Without a pause between the tries such a wave had about five times as much looked at. */
	private void givesUpSoon(final String send, final boolean gates) throws Exception {
		final AIController ai = start(send, gates, false);
		final long before = looked();
		seconds(75);
		assertEquals(0, past());
		assertFalse(ai.attackCaptain.hasGoal());
		final long looked = looked() - before;
		assertTrue(looked < 1_000_000, "points looked at " + looked);
	}

	@Test
	void aWaveBeforeAClosedGateDoesNotSearchOnAndOn() throws Exception {
		givesUpSoon("call AttackMoveXY(6144, 1744)", true);
	}

	@Test
	void aSuicideWaveBeforeAClosedGateDoesNotSearchOnAndOn() throws Exception {
		givesUpSoon("call SuicidePlayer(Player(1), false)", true);
	}

	@Test
	void aWaveWithoutAnyWayToItsTargetDoesNotSearchOnAndOn() throws Exception {
		givesUpSoon("call AttackMoveXY(6144, 1744)", false);
	}
}
