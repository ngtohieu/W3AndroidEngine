package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The order scripts read on a unit in the events of the end of its training, and after them. */
class OrderOfATrainedUnitTest {
	private static final class Barracks extends ContinuedGame.Story {
		private final String answer;
		private final boolean rally;
		private CUnit barracks;

		Barracks(final String answer, final boolean rally) {
			this.answer = answer;
			this.rally = rally;
		}

		@Override
		String units() {
			return String.join("\n", "[x001]", OldSaveWorld.FIGHTER.replace("bldtm=20", "bldtm=2"), "acquire=0", "[x0b1]",
					"isbldg=1", "defType=fort", "collision=72", "sight=900", "nsight=600", "targType=structure",
					"type=mechanical", "pathTex=own4", "race=human", "death=2", "HP=1500", "fmade=50", "Trains=x001");
		}

		@Override
		String script() {
			return String.join("\n", "globals", "unit made", "endglobals",
					"native GetTrainedUnit takes nothing returns unit",
					"native GetUnitCurrentOrder takes unit u returns integer",
					"native TriggerSleepAction takes real seconds returns nothing",
					"native IssueImmediateOrderById takes unit u, integer id returns boolean",
					"native IssuePointOrderById takes unit u, integer id, real x, real y returns boolean",
					"function Read takes string when returns nothing",
					"call Say(when + \" \" + I2S(GetUnitCurrentOrder(made)))", "endfunction",
					"function Trained takes nothing returns nothing", "set made = GetTrainedUnit()",
					"call Read(\"finished\")", this.answer, "call Read(\"answered\")", "call TriggerSleepAction(0.2)",
					"call Read(\"later\")", "endfunction", "function main takes nothing returns nothing",
					"local trigger t = CreateTrigger()",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(34), null)",
					"call TriggerAddAction(t, function Trained)", "endfunction", "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				this.barracks = game.place("x0b1", 0, 1200, 1200);
				game.game.getPlayer(0).setUnitFoodMade(this.barracks, 50);
				game.game.getPlayer(0).setGold(1000);
				if (this.rally) {
					game.call("IssuePointOrderById", this.barracks, OrderIds.setrally, 2400f, 1800f);
				}
				game.call("IssueImmediateOrderById", this.barracks, War3ID.fromString("x001").getValue());
			}
		}
	}

	private static List<String> read(final String answer, final boolean rally) throws Exception {
		final ContinuedGame game = new ContinuedGame(new Barracks(answer, rally));
		game.playTo(80);
		final List<String> read = new ArrayList<>();
		for (final String said : game.said) {
			read.add(said.substring(said.indexOf(' ') + 1));
		}
		game.close();
		return read;
	}

	@Test
	void theRallyOrderIsNotSeenBeforeTheEventIsOver() throws Exception {
		assertEquals(List.of("finished 0", "answered 0", "later " + OrderIds.smart), read("", true));
	}

	@Test
	void anOrderGivenInTheEventIsSeenAtOnce() throws Exception {
		assertEquals(List.of("finished 0", "answered " + OrderIds.attack, "later " + OrderIds.attack),
				read("call IssuePointOrderById(made, " + OrderIds.attack + ", 1200, 2400)", true));
	}

	@Test
	void withoutARallyPointThereIsNoOrder() throws Exception {
		assertEquals(List.of("finished 0", "answered 0", "later 0"), read("", false));
	}
}
