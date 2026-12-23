package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemMonsterLure;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;

/** The ward of a Monster Lure draws the creeps for as long as it stands, and not after a script has removed it. */
class MonsterLureWardTest {
	private static final class Game extends CSimulation {
		private CUnit ward;

		private Game() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
					null);
		}

		@Override
		public CUnit createUnitSimple(final War3ID typeId, final int playerIndex, final float x, final float y,
				final float facing) {
			return this.ward;
		}

		@Override
		public void unitSummoned(final CUnit summoner, final CUnit summoned) {
		}

		@Override
		public boolean isNeutralAggressive(final int playerIndex) {
			return true;
		}
	}

	private final Game game = TestObjects.allocate(Game.class);
	private final List<Integer> pulls = new ArrayList<>();

	private CUnit unit(final int handleId, final float x) {
		return new CUnit(handleId, 0, x, 0, 100f, War3ID.fromString("nogr"), 0f, 0f, 100, 0f, 100, 270, 522, 0,
				AutocastRig.type(0, 0, 0)) {
			@Override
			public boolean order(final CSimulation simulation, final int orderId, final AbilityTarget target) {
				MonsterLureWardTest.this.pulls.add(simulation.getGameTurnTick());
				return true;
			}

			@Override
			public boolean isMovementDisabled() {
				return handleId == 1;
			}
		};
	}

	private void step(final int steps) {
		for (int i = 0; i < steps; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
		}
	}

	@Test
	void aRemovedWardDrawsNoMoreCreeps() {
		TestObjects.set(this.game, "timerFiringExactTime", Double.NaN);
		TestObjects.set(this.game, "addedTimers", new ArrayList<>());
		TestObjects.set(this.game, "timerQueue", new CTimerQueue());
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "handleIdToAbility", new java.util.HashMap<>());
		TestObjects.set(this.game, "simulationRenderController", new NoRenderController(null));
		TestObjects.set(this.game, "worldCollision",
				new CWorldCollision(new Rectangle(-4096, -4096, 8192, 8192), 128));
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "scores", new int[64]);
		TestObjects.set(player, "stateNotifier", new CPlayerStateListener.CPlayerStateNotifier());
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(player)));
		this.game.ward = unit(1, 0);
		this.game.getWorldCollision().addUnit(unit(2, 100));
		final CAbilityItemMonsterLure lure = new CAbilityItemMonsterLure(20, War3ID.fromString("AImo"));
		TestObjects.set(lure, "lureInterval", 1f);
		TestObjects.set(lure, "areaOfEffect", 500f);
		TestObjects.set(lure, "buffId", War3ID.fromString("Btst"));
		lure.doEffect(this.game, unit(3, 0), new AbilityPointTarget(0, 0));
		step(45);
		assertEquals(2, this.pulls.size());
		TestObjects.set(this.game.ward, "removedFromGame", true);
		step(100);
		assertEquals(2, this.pulls.size());
	}
}
