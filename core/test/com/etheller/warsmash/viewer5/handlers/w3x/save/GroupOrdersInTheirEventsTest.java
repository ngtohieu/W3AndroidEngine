package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;

/** A trigger that answers the orders of a group empties the group in the middle of them. */
class GroupOrdersInTheirEventsTest {
	private static final class Group extends ContinuedGame.Story {
		private final String type;
		private final String order;

		private Group(final String type, final String order) {
			this.type = type;
			this.order = order;
		}

		@Override
		String units() {
			return "[x001]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nbldtm=1\nfused=0\n[x0h1]\nisbldg=1\ndefType=fort"
					+ "\ncollision=72\nsight=900\nnsight=600\ntargType=structure\ntype=mechanical\npathTex=own4"
					+ "\nHP=1500\nrace=human\ndeath=2\nTrains=x001\n";
		}

		@Override
		String script() {
			return String.join("\n", "type group extends agent", "native CreateGroup takes nothing returns group",
					"native GroupClear takes group g returns nothing",
					"native GroupEnumUnitsOfPlayer takes group g, player p, boolexpr f returns nothing",
					"native GroupImmediateOrder takes group g, string order returns boolean",
					"native GroupImmediateOrderById takes group g, integer order returns boolean",
					"native TriggerRegisterTimerEvent takes trigger t, real after, boolean periodic returns event",
					"globals", "group units = CreateGroup()", "endglobals", "function Ordered takes nothing returns nothing",
					"call Say(\"ordered\")", "call GroupClear(units)", "endfunction",
					"function Give takes nothing returns nothing", "call GroupEnumUnitsOfPlayer(units, Player(0), null)",
					"if " + this.order + " then", "call Say(\"all have it\")", "endif", "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(38), null)",
					"call TriggerAddAction(t, function Ordered)", "set t = CreateTrigger()",
					"call TriggerRegisterTimerEvent(t, 0.5, false)", "call TriggerAddAction(t, function Give)",
					"endfunction", "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.getPlayer(0).setGold(1000);
				for (int i = 0; i < 3; i++) {
					game.place(this.type, 0, 1000, 1000 + (i * 500));
				}
			}
		}
	}

	private static ContinuedGame played(final String type, final String order) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Group(type, order));
		game.playTo(60);
		assertEquals(3, game.said.stream().filter((line) -> line.endsWith(" ordered")).count(), order);
		assertTrue(game.said.stream().anyMatch((line) -> line.endsWith("all have it")), order);
		return game;
	}

	@Test
	void everyBuildingOfTheGroupTrains() throws IOException {
		final ContinuedGame game = played("x0h1", "GroupImmediateOrderById(units, 'x001')");
		assertEquals(700, game.game.getPlayer(0).getGold());
		assertEquals(3, game.game.getPlayer(0).getTechtreeUnlocked(War3ID.fromString("x001")));
		game.close();
	}

	@Test
	void everyUnitOfTheGroupGetsTheNamedOrder() throws IOException {
		played("x001", "GroupImmediateOrder(units, \"holdposition\")").close();
	}
}
