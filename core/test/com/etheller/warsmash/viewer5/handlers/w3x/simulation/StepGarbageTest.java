package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerSelection;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CExactExpiry;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** What a step does again and again leaves nothing for the garbage collector. */
class StepGarbageTest {
	@Test
	void aBuffThatGoesOnMakesNothing() {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final CBuffStun buff = new CBuffStun(1, War3ID.fromString("Xbuf"), 60);
		assertEquals(0, AllocatedBytes.perRun(() -> buff.onTick(game, null)));
	}

	@Test
	void oneEndAfterAnotherUsesTheSameTimer() {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "timerQueue", new CTimerQueue());
		TestObjects.set(game, "addedTimers", new ArrayList<>());
		TestObjects.set(game, "timerFiringExactTime", Double.NaN);
		final CExactExpiry expiry = new CExactExpiry();
		final int[] ends = new int[1];
		final CExactExpiry.Action end = simulation -> ends[0]++;
		final long made = AllocatedBytes.perRun(() -> {
			TestObjects.set(game, "gameTurnTick", 100);
			expiry.start(game, 0.02);
			expiry.check(game, end);
			expiry.cancel(game);
			expiry.start(game, 0.03);
			expiry.check(game, end);
			TestObjects.set(game, "gameTurnTick", 101);
			game.fireDueTimers();
		});
		final long bare = AllocatedBytes.perRun(() -> {
			TestObjects.set(game, "gameTurnTick", 100);
			TestObjects.set(game, "gameTurnTick", 101);
			game.fireDueTimers();
		});
		assertEquals(24, ends[0], "each time once, the cancelled one never");
		// Less than a timer; the queue may make a little of its own.
		assertTrue((made - bare) < 48, (made - bare) + " bytes");
	}

	@Test
	void aCallForHelpGathersTheNeighboursInAListThatIsThere() throws IOException {
		final CSimulation game = new StepBenchWorld(100).game;
		CUnit caller = null;
		for (final CUnit unit : game.getUnits()) {
			if ((unit.getPlayerIndex() == 0) && (unit.helpersInRange(game, 600).size() > 10)) {
				caller = unit;
				break;
			}
		}
		final CUnit self = caller;
		CUnit enemy = null;
		for (final CUnit unit : game.getUnits()) {
			if (unit.getPlayerIndex() == 1) {
				enemy = unit;
				break;
			}
		}
		final CUnit attacker = enemy;
		final long made = AllocatedBytes.perRun(() -> CUnitAggro.summonHelpers(self, game, attacker, 600));
		assertTrue(made < 100, made + " bytes");
	}

	@Test
	void aLookAtTheRequirementsOfUnitsCopiesNoLists() throws IOException {
		final CSimulation game = new StepBenchWorld(100).game;
		assertEquals(0, AllocatedBytes.perRun(() -> {
			for (int i = 0; i < game.getUnits().size(); i++) {
				game.getUnits().get(i).checkDisabledAbilities(game, true);
			}
		}));
	}

	@Test
	void aStepOfAnEmptyMapMakesNextToNothing() throws IOException {
		final CSimulation game = new StepBenchWorld(0).game;
		final long made = AllocatedBytes.perRun(game::update);
		assertTrue(made < 200, made + " bytes");
	}

	@Test
	void askingWhatAUnitSuffersMakesNothing() {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		final List<StateModBuff> states = new ArrayList<>();
		TestObjects.set(unit, "stateModBuffs", states);
		states.add(new StateModBuff(StateModBuffType.ETHEREAL, 0));
		states.add(new StateModBuff(StateModBuffType.SLEEPING, 1));
		final boolean[] suffers = new boolean[4];
		assertEquals(0, AllocatedBytes.perRun(() -> {
			suffers[0] = unit.isUnitType(CUnitTypeJass.SNARED);
			suffers[1] = unit.isUnitType(CUnitTypeJass.POLYMORPHED);
			suffers[2] = unit.isUnitType(CUnitTypeJass.SLEEPING);
			suffers[3] = unit.isUnitType(CUnitTypeJass.ETHEREAL);
		}));
		assertArrayEquals(new boolean[] { false, false, true, false }, suffers);
	}

	@Test
	void aHitOnAUnitNothingListensToCopiesNoLists() {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "illusionState", new CUnitIllusionState());
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(unit, "evasionListeners", new ArrayList<>());
		TestObjects.set(unit, "attackProjReactionListeners", new ArrayList<>());
		TestObjects.set(unit, "behaviorChangeListeners", new ArrayList<>());
		assertEquals(0, AllocatedBytes.perRun(() -> {
			CUnitDamage.checkForMiss(unit, game, null, true, true, null, null, 1, 0);
			CUnitDamage.checkForAttackProjReaction(unit, game, null, null);
			unit.fireBehaviorChangeEvent(game, null, true);
		}));
	}

	@Test
	void gatheringTheUnitsInTheWayMakesNothing() {
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, 1024, 1024), 64);
		final List<CUnit> found = new ArrayList<>();
		final Rectangle area = new Rectangle(100, 100, 200, 200);
		assertEquals(0,
				AllocatedBytes.perRun(() -> collision.collectFootprintCandidates(area, true, 1, null, found)));
	}

	@Test
	void playersWithoutASelectionMakeNothing() {
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "selection", new CPlayerSelection());
			players.add(player);
		}
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "players", players);
		assertEquals(0, AllocatedBytes.perRun(game::updateSelections));
	}

	@Test
	void anEventNobodyListensToMakesNothing() {
		final List<Object> registered = new ArrayList<>();
		assertEquals(0, AllocatedBytes.perRun(() -> {
			for (final Object listener : CEventLists.firing(registered)) {
				throw new IllegalStateException(listener.toString());
			}
			for (final Object listener : CEventLists.firingNewestFirst(registered)) {
				throw new IllegalStateException(listener.toString());
			}
		}));
	}
}
