package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Orders a map script gives a unit while the engine is in the middle of an order or of the end of a spell of it. */
class OrdersInEventsTest {
	private static final int POINT_ORDER = 39;
	private static final int SPELL_FINISH = 275;
	private static final int SPELL_ENDCAST = 276;

	private static final int GOLD = 500;
	private static final int BUILD = War3ID.fromString("x0b1").getValue();

	/** The unit is ordered in step 5; the first event of that number runs the script's answer. */
	private static final class Answers extends ContinuedGame.Story {
		private final int event;
		private final String answer;
		final List<Runnable> next = new ArrayList<>();

		private Answers(final int event, final String... answer) {
			this.event = event;
			this.answer = String.join("\n", answer);
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			return "[x0h1]\n" + OldSaveWorld.FIGHTER
					+ "\nrace=human\nregenHP=0\nacquire=0\nHP=900\nmanaN=900\nmana0=900\nabilList=Atcl\nBuilds=x0b1\n"
					+ "[x0b1]\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=900\ntargType=structure\n"
					+ "pathTex=own4\nHP=500\nrace=human\ngoldcost=100\nbldtm=20\npreventPlace=unbuildable\n";
		}

		@Override
		String abilities() {
			return "[Atcl]\ncode=AHtc\nlevels=1\nCost1=5\nArea1=100\nDur1=1\nHeroDur1=1\nDataA1=1\nDataC1=0.5\nDataD1=0.5\n"
					+ "targs1=ground,enemy\nBuffID1=BHtc\n";
		}

		@Override
		String script() {
			return String.join("\n", "", "globals", "integer answers = 0", "endglobals",
					"native IssueImmediateOrder takes unit u, string o returns boolean",
					"native IssuePointOrder takes unit u, string o, real x, real y returns boolean",
					"native GetUnitCurrentOrder takes unit u returns integer",
					"native PauseUnit takes unit u, boolean f returns nothing",
					"native KillUnit takes unit u returns nothing",
					"function Answer takes nothing returns nothing", "if answers > 0 then", "return", "endif",
					"set answers = 1", this.answer, "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call HearAllUnits()",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(" + this.event + "), null)",
					"call TriggerAddAction(t, function Answer)", "endfunction", "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.getPlayer(0).setGold(GOLD);
				game.place("x0h1", 0, 1500, 1500);
			}
			this.next.forEach(Runnable::run);
			this.next.clear();
		}
	}

	private Answers story;
	private ContinuedGame game;
	private CUnit unit;

	private void begin(final int event, final String... answer) throws Exception {
		this.story = new Answers(event, answer);
		this.game = new ContinuedGame(this.story);
		this.game.playTo(5);
		this.unit = this.game.unit("x0h1", 0, 0);
	}

	private void move(final float x, final float y, final boolean queue) {
		this.story.next.add(() -> this.game.order(this.unit, "CAbilityMove", OrderIds.move, x, y, queue));
	}

	private void clap() {
		this.story.next.add(() -> this.game.order(this.unit, "Atcl", OrderIds.thunderclap, false));
	}

	private void build(final boolean queue) {
		this.story.next.add(() -> this.game.order(this.unit, "CAbilityHumanBuild", BUILD, 2048, 1792, queue));
	}

	private void assertAt(final float x, final float y) {
		assertTrue(Math.hypot(this.unit.getX() - x, this.unit.getY() - y) < 32,
				this.unit.getX() + "," + this.unit.getY());
	}

	@Test
	void aMoveGivenInTheFinishOrEndcastEventIsCarriedOut() throws Exception {
		for (final int event : new int[] { SPELL_FINISH, SPELL_ENDCAST }) {
			begin(event, "call IssuePointOrder(GetTriggerUnit(), \"move\", 1300, 1300)");
			clap();
			this.game.playTo(100);
			assertAt(1300, 1300);
			this.game.close();
		}
	}

	@Test
	void aStopOrAHoldGivenInTheFinishEventReplacesTheOrderThatWaited() throws Exception {
		for (final String order : new String[] { "stop", "holdposition" }) {
			begin(SPELL_FINISH, "call IssueImmediateOrder(GetTriggerUnit(), \"" + order + "\")");
			clap();
			move(1700, 1700, true);
			this.game.playTo(100);
			assertAt(1500, 1500);
			this.game.close();
		}
	}

	@Test
	void aBuildThatWaitedForTheSpellPaysBackWhenAnotherOrderReplacesIt() throws Exception {
		begin(SPELL_FINISH, "call IssueImmediateOrder(GetTriggerUnit(), \"stop\")");
		clap();
		build(true);
		this.game.playTo(100);
		assertEquals(GOLD, this.game.game.getPlayer(0).getGold());
		assertAt(1500, 1500);
		this.game.close();
	}

	@Test
	void theOrderThatGoesOnAfterItsEventIsTheCurrentOne() throws Exception {
		begin(POINT_ORDER, "call PauseUnit(GetTriggerUnit(), true)",
				"call IssueImmediateOrder(GetTriggerUnit(), \"stop\")", "call PauseUnit(GetTriggerUnit(), false)");
		move(1900, 1500, false);
		this.game.playTo(10);
		assertTrue(this.unit.isMoving());
		assertEquals(OrderIds.move, this.unit.getCurrentOrderId());
		this.game.close();
	}

	@Test
	void aHoldOrPatrolGivenInTheEventOfAnotherOrderLeavesNothingBehind() throws Exception {
		for (final String answer : new String[] { "call IssueImmediateOrder(GetTriggerUnit(), \"holdposition\")",
				"call IssuePointOrder(GetTriggerUnit(), \"patrol\", 1300, 1300)" }) {
			begin(POINT_ORDER, answer);
			move(1700, 1500, false);
			move(1700, 1700, true);
			this.game.playTo(100);
			assertAt(1700, 1700);
			assertEquals(0, this.unit.getCurrentOrderId());
			this.game.close();
		}
	}

	@Test
	void aBuilderKilledInTheEventOfItsBuildOrderPaysNothing() throws Exception {
		begin(POINT_ORDER, "call KillUnit(GetTriggerUnit())");
		build(false);
		this.game.playTo(20);
		assertTrue(this.unit.isDead());
		assertNull(this.unit.getCurrentBehavior());
		assertEquals(GOLD, this.game.game.getPlayer(0).getGold());
		this.game.close();
	}
}
