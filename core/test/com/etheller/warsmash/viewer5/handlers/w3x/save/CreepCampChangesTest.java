package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a script does to the first creep of a camp, asleep, idle or chasing, and what the camp does afterwards. */
class CreepCampChangesTest {
	private static final int HOSTILE = 12;
	private static final int SECOND = 20;

	private enum Change {
		NO_GUARD("call RemoveGuardPosition(c)", "call SetDay(true)"),
		GUARD_TAKEN_AGAIN("call RemoveGuardPosition(c)", "call RecycleGuardPosition(c)"),
		NO_CREEP_GUARD("call SetUnitCreepGuard(c, false)", "call SetUnitCreepGuard(c, true)"),
		GIVEN_AND_TAKEN("call SetUnitOwner(c, Player(1), true)", "call SetUnitOwner(c, Player(12), true)"),
		PAUSED("call PauseUnit(c, true)", "call PauseUnit(c, false)"),
		HIDDEN("call ShowUnit(c, false)", "call ShowUnit(c, true)"),
		PLACED("call SetUnitPosition(c, 2500, 2500)", "call SetDay(true)"),
		MOVED_ALONG_X("call SetUnitX(c, 2500)", "call SetDay(true)"),
		HOME_BUILT_OVER("call CreateUnit(Player(12), 'x0b1', 1500, 1500, 0)", "call SetDay(true)"),
		NO_SLEEP("call RemoveGuardPosition(c)", "call UnitAddSleep(c, false)"),
		KILLED("call KillUnit(c)", "call CreateUnit(Player(12), 'x001', 1500, 1500, 0)"),
		REMOVED("call RemoveUnit(c)", "call CreateUnit(Player(12), 'x001', 1500, 1500, 0)");

		private final String first;
		private final String second;

		Change(final String first, final String second) {
			this.first = first;
			this.second = second;
		}
	}

	private static class Camp extends ContinuedGameTest.Scripted {
		private final boolean attacked;

		Camp(final boolean day, final boolean attacked, final String first, final String second) {
			super("native SetFloatGameState takes fgamestate w, real v returns nothing",
					"native ConvertFGameState takes integer i returns fgamestate",
					"native RemoveGuardPosition takes unit u returns nothing",
					"native RecycleGuardPosition takes unit u returns nothing",
					"native SetUnitCreepGuard takes unit u, boolean b returns nothing",
					"native SetUnitOwner takes unit u, player p, boolean c returns nothing",
					"native PauseUnit takes unit u, boolean b returns nothing",
					"native ShowUnit takes unit u, boolean b returns nothing",
					"native SetUnitPosition takes unit u, real x, real y returns nothing",
					"native SetUnitX takes unit u, real x returns nothing",
					"native UnitAddSleep takes unit u, boolean b returns nothing", //
					"globals", "unit c = null", "unit d = null", "unit e = null", "endglobals",
					"function SetDay takes boolean day returns nothing", "if day then",
					"call SetFloatGameState(ConvertFGameState(2), 12)", "else",
					"call SetFloatGameState(ConvertFGameState(2), 0.5)", "endif", "endfunction",
					"function First takes nothing returns nothing", first, "endfunction",
					"function Second takes nothing returns nothing", second, "endfunction",
					"function main takes nothing returns nothing", "call SetDay(" + day + ")",
					"set c = CreateUnit(Player(12), 'x001', 1500, 1500, 0)",
					"set d = CreateUnit(Player(12), 'x001', 1500, 1600, 0)",
					"call TimerStart(CreateTimer(), 3, false, function First)",
					"call TimerStart(CreateTimer(), 8, false, function Second)", "endfunction");
			this.attacked = attacked;
		}

		@Override
		String units() {
			return super.units().replace("acquire=600", "acquire=300\ncanSleep=1") + String.join("\n", "[x0b1]", "isbldg=1",
					"HP=1500", "defType=fort", "collision=72", "sight=900", "nsight=600", "targType=structure",
					"pathTex=own4", "");
		}

		@Override
		String misc() {
			return String.join("\n", "GuardDistance=300", "MaxGuardDistance=500", "GuardReturnTime=2", "CallForHelp=100",
					"CreepCallForHelp=100");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x001", 0, 1000, 1600);
			}
			if (this.attacked && (step == SECOND)) {
				attack(game);
			}
			if (this.attacked && (step == (3 * SECOND))) {
				game.order(game.unit("x001", 0, 0), "CAbilityMove", OrderIds.move, 200, 1500, false);
			}
		}

		static void attack(final ContinuedGame game) {
			game.order(game.unit("x001", 0, 0), "CAbilityAttack", OrderIds.attack,
					((CUnit) game.global("d")).getHandleId(), false);
		}
	}

	@ParameterizedTest
	@EnumSource(Change.class)
	void goesOnTheSameAfterALoad(final Change change) throws IOException {
		for (final boolean day : new boolean[] { false, true }) {
			for (final boolean attacked : new boolean[] { false, true }) {
				assertEquals("", ContinuedGame.differences(new Camp(day, attacked, change.first, change.second), 55, 175, 20,
						400), "day " + day + ", attacked " + attacked);
			}
		}
	}

	@Test
	void aSleepingCreepWithoutAGuardPlaceWakesAtDaybreak() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Camp(false, false, Change.NO_GUARD.first, Change.NO_GUARD.second));
		final int daybreak = 8 * SECOND;
		game.playTo(daybreak - 2);
		assertTrue(((CUnit) game.global("d")).isNaturallyAsleep());
		game.playTo(daybreak + 3);
		assertFalse(((CUnit) game.global("d")).isNaturallyAsleep());
		assertFalse(((CUnit) game.global("c")).isNaturallyAsleep());
		game.close();
	}

	private static boolean isFighting(final CUnit unit) {
		return (unit.getCurrentBehavior() instanceof CBehaviorAttack)
				|| ((unit.getCurrentBehavior() instanceof CBehaviorMove)
						&& (((CBehaviorMove) unit.getCurrentBehavior()).getRangedBehavior() instanceof CBehaviorAttack));
	}

	/** The unit after the attack on the creep that was second in the camp. */
	private static boolean answersTheAttack(final String first, final String second, final String who) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Camp(true, false, first, second) {
			@Override
			void before(final int step, final ContinuedGame game) {
				super.before(step, game);
				if (step == (9 * SECOND)) {
					attack(game);
				}
			}
		});
		boolean answered = false;
		for (int step = 9 * SECOND; step < (13 * SECOND); step++) {
			game.playTo(step);
			answered |= isFighting((CUnit) game.global(who));
		}
		assertTrue(isFighting((CUnit) game.global("d")));
		game.close();
		return answered;
	}

	@Test
	void aNewCreepJoinsTheCampWhoseFirstWasGivenAway() throws IOException {
		assertTrue(answersTheAttack("call SetUnitOwner(c, Player(1), true)\ncall SetUnitPosition(c, 3500, 3500)",
				"set e = CreateUnit(Player(12), 'x001', 1900, 1600, 0)", "e"));
	}

	@Test
	void aCreepGivenAwayAndBackFarOffIsNoLongerOfItsOldCamp() throws IOException {
		assertFalse(answersTheAttack("call SetUnitOwner(c, Player(1), true)\ncall SetUnitPosition(c, 3500, 3500)",
				"call SetUnitOwner(c, Player(12), true)", "c"));
	}

	@Test
	void aCreepGivenAwayAndBackOnTheSpotIsOfTheCampAgain() throws IOException {
		assertTrue(answersTheAttack("call SetUnitOwner(c, Player(1), true)\ncall SetUnitX(c, 1900)",
				"call SetUnitOwner(c, Player(12), true)", "c"));
	}

	@Test
	void theFirstOfTheCampAnswersWhileItIsThere() throws IOException {
		assertTrue(answersTheAttack("call SetUnitX(c, 1900)", "", "c"));
	}
}
