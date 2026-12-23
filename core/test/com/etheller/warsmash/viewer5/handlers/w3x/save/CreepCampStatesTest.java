package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What becomes of a camp while one of its two creeps is polymorphed, put to sleep, snared, cycloned or paused. */
class CreepCampStatesTest {
	private static final int SECOND = 20;
	private static final int END = 40 * SECOND;

	private enum State {
		FREE(null, 0), POLYMORPHED("Aply", OrderIds.polymorph), ASLEEP("AUsl", OrderIds.sleep),
		SNARED("Aens", OrderIds.ensnare), CYCLONED("Acyc", OrderIds.cyclone), PAUSED(null, 0);

		private final String spell;
		private final int order;

		State(final String spell, final int order) {
			this.spell = spell;
			this.order = order;
		}
	}

	/** What the camp is at when the state comes over its first creep. */
	private enum Moment {
		AT_REST(80), AT_NIGHT(80), IN_CHASE(130), ON_THE_WAY_HOME(240), AT_REST_AND_HIT(80), AT_NIGHT_AND_HIT(80);

		/** The step of the cast; what holds the creep ends eight seconds later. */
		private final int held;

		Moment(final int held) {
			this.held = held;
		}
	}

	private static final class Camp extends ContinuedGameTest.Scripted {
		private final State state;
		private final Moment moment;

		Camp(final State state, final Moment moment) {
			super("native SetFloatGameState takes fgamestate w, real v returns nothing",
					"native ConvertFGameState takes integer i returns fgamestate",
					"native SetUnitState takes unit u, unitstate s, real v returns nothing",
					"native ConvertUnitState takes integer i returns unitstate",
					"native PauseUnit takes unit u, boolean b returns nothing", "globals", "unit c = null", "unit d = null",
					"unit h = null", "unit s = null", "endglobals", "function Hold takes nothing returns nothing",
					state == State.PAUSED ? "call PauseUnit(c, true)" : "",
					"call SetUnitState(c, ConvertUnitState(0), 100)", "endfunction",
					"function LetGo takes nothing returns nothing", state == State.PAUSED ? "call PauseUnit(c, false)" : "",
					"endfunction", "function Day takes nothing returns nothing",
					"call SetFloatGameState(ConvertFGameState(2), 12)", "endfunction",
					"function main takes nothing returns nothing",
					"call SetFloatGameState(ConvertFGameState(2), " + (moment.name().startsWith("AT_NIGHT") ? "0.5" : "12") + ")",
					"set c = CreateUnit(Player(12), 'x001', 1500, 1500, 0)",
					"set d = CreateUnit(Player(12), 'x001', 1500, 1600, 0)",
					"set s = CreateUnit(Player(12), 'x00c', 3700, 3700, 0)",
					"set h = CreateUnit(Player(0), 'x00h', 500, 1600, 0)",
					"call TimerStart(CreateTimer(), " + (moment.held / (float) SECOND) + ", false, function Hold)",
					"call TimerStart(CreateTimer(), " + ((moment.held / (float) SECOND) + 8) + ", false, function LetGo)",
					"call TimerStart(CreateTimer(), 20, false, function Day)", "endfunction");
			this.state = state;
			this.moment = moment;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String fighter = OldSaveWorld.FIGHTER;
			return "[x001]\n" + fighter + "\nacquire=300\ncanSleep=1\nregenHP=1\nregenType=always\n[x00h]\n" + fighter
					+ "\nacquire=0\nHP=9000\nnsight=1400\n[x00c]\n" + fighter
					+ "\nacquire=0\nweapsOn=0\nmanaN=900\nmana0=900\nabilList=Aply,AUsl,Aens,Acyc\n[x006]\n" + fighter
					+ "\nweapsOn=0\nacquire=0\n";
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder();
			for (final String id : new String[] { "Aply", "AUsl", "Aens", "Acyc" }) {
				text.append("[" + id + "]\ncode=" + id + "\nlevels=1\nCost1=0\nCool1=0\nRng1=9000\nDur1=8\nHeroDur1=8\n"
						+ "targs1=ground,air,friend,self,player,organic,mechanical,vuln,invu\nBuffID1=B" + id.substring(1) + "\n"
						+ (id.equals("Aply") ? "DataA1=9\nDataB1=x006\nDataC1=x006\nDataD1=x006\nDataE1=x006\n" : "DataA1=0\n"));
			}
			return text.toString();
		}

		@Override
		String misc() {
			return String.join("\n", "GuardDistance=300", "MaxGuardDistance=500", "GuardReturnTime=2", "CallForHelp=600",
					"CreepCallForHelp=600");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			final CUnit hero = (CUnit) game.global("h");
			if ((step == this.moment.held) && (this.state.spell != null)) {
				game.order((CUnit) game.global("s"), this.state.spell, this.state.order,
						((CUnit) game.global("c")).getHandleId(), false);
			}
			// Who chases runs after the hero from the start; else the second creep is attacked while the first is held.
			final int attack = (this.moment == Moment.IN_CHASE) || (this.moment == Moment.ON_THE_WAY_HOME) ? 1
					
					: this.moment.held + (2 * SECOND);
			if (step == attack) {
				game.order(hero, "CAbilityAttack", OrderIds.attack,
						((CUnit) game.global(this.moment.name().endsWith("HIT") ? "c" : "d")).getHandleId(), false);
			}
			if (step == (attack + 100)) {
				game.order(hero, "CAbilityMove", OrderIds.move, 100, 1600, false);
			}
		}
	}

	private static boolean isFighting(final CUnit unit) {
		return (unit.getCurrentBehavior() instanceof CBehaviorAttack)
				|| ((unit.getCurrentBehavior() instanceof CBehaviorMove)
						&& (((CBehaviorMove) unit.getCurrentBehavior()).getRangedBehavior() instanceof CBehaviorAttack));
	}

	@ParameterizedTest
	@EnumSource(State.class)
	void theCampFightsWalksHomeAndHeals(final State state) throws IOException {
		final Set<String> wrong = new LinkedHashSet<>();
		for (final Moment moment : Moment.values()) {
			final ContinuedGame game = new ContinuedGame(new Camp(state, moment));
			game.playTo(moment.held + (2 * SECOND));
			final CUnit held = (CUnit) game.global("c");
			final CUnit mate = (CUnit) game.global("d");
			final boolean unharmed = held.isInvulnerable();
			boolean mateFought = false;
			float life = held.getLife();
			for (int step = game.game.getGameTurnTick() + 1; step < END; step++) {
				game.playTo(step);
				mateFought |= isFighting(mate);
				if (!moment.name().endsWith("HIT") && (held.getLife() <= life)) {
					wrong.add(moment + ": does not heal");
				}
				life = held.getLife();
			}
			if (!mateFought && !unharmed && (moment != Moment.ON_THE_WAY_HOME)) {
				wrong.add(moment + ": the other creep did not fight");
			}
			for (final CUnit unit : new CUnit[] { held, mate }) {
				final String who = moment + ": " + (unit == held ? "the held" : "the other") + " creep ";
				if ((unit.getCurrentOrderId() != 0) || isFighting(unit) || unit.isPaused()
						|| unit.isMovementDisabled() || unit.isNaturallyAsleep()) {
					wrong.add(who + "is not idle and awake");
				}
				// Measured on 1.29: a creep whose attack is taken away while it chases stays where it is.
				final boolean stays = (state == State.POLYMORPHED) && (moment == Moment.IN_CHASE) && (unit == held);
				final double fromHome = Math.hypot(unit.getX() - 1500, unit.getY() - (unit == held ? 1500 : 1600));
				if (!stays && (fromHome > 60)) {
					wrong.add(who + "is " + fromHome + " from home");
				}
			}
			game.close();
		}
		assertEquals("", String.join("\n", wrong));
	}

	@ParameterizedTest
	@EnumSource(State.class)
	void goesOnTheSameAfterALoad(final State state) throws IOException {
		for (final Moment moment : Moment.values()) {
			assertEquals("", ContinuedGame.differences(new Camp(state, moment), moment.held + 5, moment.held + 230, 25, 500),
					moment.toString());
		}
	}
}
