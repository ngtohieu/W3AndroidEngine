package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.firelord;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CPlayerStateListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;

/** A Lava Spawn splits at the first of its half-second checks once the delay after its last needed hit is over. */
class LavaSpawnSplitTest {
	private static final War3ID ID = War3ID.fromString("Alav");
	private static final int FIRST_TICK = 103;
	private static final int DELAY_TICKS = 100;

	private static class Simulation extends CSimulation {
		private List<String> created;

		private Simulation() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
		}

		@Override
		public CUnit createUnitSimple(final War3ID typeId, final int playerIndex, final float x, final float y,
				final float facing) {
			this.created.add(typeId + " " + x + " " + y + " @" + getGameTurnTick());
			return null;
		}
	}

	private static String splitAfterHitAt(final int hitTick) {
		final Simulation game = TestObjects.allocate(Simulation.class);
		game.created = new ArrayList<>();
		TestObjects.set(game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(game, "simulationRenderController", new NoRenderController(null));
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "scores", new int[64]);
		TestObjects.set(player, "stateNotifier", new CPlayerStateListener.CPlayerStateNotifier());
		TestObjects.set(game, "players", new ArrayList<>(Collections.singletonList(player)));
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		final CUnit spawn = new CUnit(1, 0, 320f, 448f, 100f, War3ID.fromString("nlv1"), 0f, 0f, 100, 0f, 0, 270, 522, 0,
				type);
		final CBuffLavaSpawn buff = new CBuffLavaSpawn(2, ID, spawn, 60f, DELAY_TICKS * 0.05f, 2, 1f, 0f, 3, 1);
		for (int tick = 0; tick < (hitTick + 200); tick++) {
			TestObjects.set(game, "gameTurnTick", FIRST_TICK + tick);
			if (tick == 0) {
				buff.onAdd(game, spawn);
			}
			else {
				buff.onTick(game, spawn);
			}
			if ((tick == (hitTick - 1)) || (tick == hitTick)) {
				buff.onHit(game, spawn, null, null, 10f, null);
			}
			if (!game.created.isEmpty()) {
				assertEquals(1, game.created.size());
				assertEquals("nlv1 320.0 448.0 @" + (FIRST_TICK + tick), game.created.get(0));
				return String.valueOf(tick - hitTick);
			}
		}
		return "none";
	}

	private static int ticksToSplit(final int hitTick) {
		return Integer.parseInt(splitAfterHitAt(hitTick));
	}

	@Test
	void theSplitWaitsForTheNextHalfSecondOfItsSpawn() {
		assertEquals(DELAY_TICKS, ticksToSplit(30), "the delay ends right at a check");
		assertEquals(DELAY_TICKS + 9, ticksToSplit(31), "the delay ends just after a check");
		assertEquals(DELAY_TICKS + 4, ticksToSplit(36));
		assertEquals(DELAY_TICKS + 1, ticksToSplit(39));
	}
}
