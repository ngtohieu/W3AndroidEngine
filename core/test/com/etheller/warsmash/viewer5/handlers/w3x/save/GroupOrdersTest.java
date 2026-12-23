package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** One script order to a whole group whose triggers change the group on the way. */
class GroupOrdersTest {
	private static final int UNITS = 24;
	private static final int MOST_WITH_A_PLACE = 12;

	private static final class Grouped extends ContinuedGame.Story {
		private final String order;
		private final String answer;

		private Grouped(final String order, final String answer) {
			this.order = order;
			this.answer = answer;
		}

		@Override
		String units() {
			return "[x0h1]\n" + OldSaveWorld.FIGHTER + "\nrace=human\nacquire=0\nHP=900\n"
					+ "[x0b1]\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=900\ntargType=structure\n"
					+ "pathTex=own4\nHP=500\nrace=human\n";
		}

		@Override
		String script() {
			return String.join("\n", "", "globals", "group g = null", "boolean answered = false", "endglobals",
					"native CreateGroup takes nothing returns group",
					"native GroupClear takes group g returns nothing",
					"native GroupRemoveUnit takes group g, unit u returns nothing",
					"native GroupEnumUnitsOfPlayer takes group g, player p, boolexpr f returns nothing",
					"native GroupImmediateOrder takes group g, string o returns boolean",
					"native GroupImmediateOrderById takes group g, integer o returns boolean",
					"native GroupPointOrder takes group g, string o, real x, real y returns boolean",
					"native KillUnit takes unit u returns nothing", "native RemoveUnit takes unit u returns nothing",
					"native TriggerRegisterTimerEvent takes trigger t, real r, boolean b returns event",
					"function Answer takes nothing returns nothing", "if not answered then", "set answered = true",
					this.answer, "endif", "endfunction", "function Go takes nothing returns nothing",
					"call GroupEnumUnitsOfPlayer(g, Player(0), null)", "if " + this.order + " then",
					"call Say(\"taken\")", "endif", "endfunction", "function main takes nothing returns nothing",
					"local trigger t = CreateTrigger()", "local integer i = 38", "set g = CreateGroup()",
					"call HearAllUnits()", "call TriggerRegisterTimerEvent(t, 1.0, false)",
					"call TriggerAddAction(t, function Go)", "set t = CreateTrigger()", "loop", "exitwhen i > 40",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(i), null)",
					"set i = i + 1", "endloop", "call TriggerAddAction(t, function Answer)", "endfunction", "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0b1", 0, 1024, 1024);
				for (int i = 0; i < UNITS; i++) {
					game.place("x0h1", 0, 1400 + (70 * (i % 6)), 1400 + (70 * (i / 6)));
				}
			}
		}
	}

	private static int withOrder(final ContinuedGame game, final int orderId) {
		int with = 0;
		for (final CUnit unit : game.game.getUnits()) {
			if (unit.getCurrentOrderId() == orderId) {
				with++;
			}
		}
		return with;
	}

	private static ContinuedGame played(final String order, final String answer) throws Exception {
		final ContinuedGame game = new ContinuedGame(new Grouped(order, answer));
		game.playTo(25);
		assertTrue(game.said.stream().anyMatch(line -> line.contains("taken")), order + " " + answer);
		return game;
	}

	@Test
	void everyUnitTakesAnImmediateOrderWhoseTriggerChangesTheGroup() throws Exception {
		for (final String order : new String[] { "GroupImmediateOrder(g, \"holdposition\")",
				"GroupImmediateOrderById(g, " + OrderIds.holdposition + ")" }) {
			for (final String answer : new String[] { "call GroupRemoveUnit(g, GetTriggerUnit())", "call GroupClear(g)",
					"call GroupEnumUnitsOfPlayer(g, Player(1), null)" }) {
				final ContinuedGame game = played(order, answer);
				assertEquals(UNITS, withOrder(game, OrderIds.holdposition), order + " " + answer);
				game.close();
			}
		}
	}

	@Test
	void theOthersTakeAnOrderWhoseTriggerRemovesOrKillsOne() throws Exception {
		for (final String answer : new String[] { "call RemoveUnit(GetTriggerUnit())",
				"call KillUnit(GetTriggerUnit())" }) {
			final ContinuedGame game = played("GroupImmediateOrder(g, \"holdposition\")", answer);
			assertEquals(UNITS - 1, withOrder(game, OrderIds.holdposition), answer);
			game.close();
			final ContinuedGame walking = played("GroupPointOrder(g, \"move\", 2200, 1500)", answer);
			assertEquals(MOST_WITH_A_PLACE - 1, withOrder(walking, OrderIds.move), answer);
			walking.close();
		}
	}

	@Test
	void theWalkersGoToPlacesOfTheirOwnAroundThePoint() throws Exception {
		final ContinuedGame game = played("GroupPointOrder(g, \"move\", 2200, 1500)", "");
		final List<CUnit> walkers = new ArrayList<>();
		for (final CUnit unit : game.game.getUnits()) {
			if (unit.getCurrentOrderId() == OrderIds.move) {
				walkers.add(unit);
			}
		}
		assertEquals(MOST_WITH_A_PLACE, walkers.size());
		game.playTo(400);
		for (int i = 0; i < walkers.size(); i++) {
			for (int j = 0; j < i; j++) {
				final CUnit one = walkers.get(i);
				final CUnit other = walkers.get(j);
				assertTrue(Math.hypot(one.getX() - other.getX(), one.getY() - other.getY()) > 60, i + " " + j);
			}
		}
		game.close();
	}
}
