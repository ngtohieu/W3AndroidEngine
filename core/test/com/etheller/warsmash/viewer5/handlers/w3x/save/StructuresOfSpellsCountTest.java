package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a player has and the food it uses with a structure that a tree or an item made, from its start to its end. */
class StructuresOfSpellsCountTest {
	private static final int PASSIVE = 15;
	private static final int END = 80;

	private static final class Grove extends ContinuedGame.Story {
		private final int order;
		private final String type;
		private final String end;

		private Grove(final int order, final String end) {
			this.order = order;
			this.type = order == OrderIds.itemtinystructures ? "x0b1" : "x0m3";
			this.end = end;
		}

		@Override
		String units() {
			final String building = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure"
					+ "\ntype=mechanical\npathTex=own4\nHP=1500\nrace=human\ndeath=2\nbldtm=1\nfused=2\nfmade=3\nabilList=";
			return "[x001]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nabilList=AIbl\n[x0t1]" + building + "Aent\n[x0m1]"
					+ building + "Agld\n[x0m3]" + building + "Aegm\n[x0b1]" + building + "\n";
		}

		@Override
		String abilities() {
			return String.join("\n", "[Aent]", "code=Aent", "levels=1", "Rng1=1200", "UnitID1=x0m3",
					"targs1=ground,structure,neutral", "[AIbl]", "code=AIbl", "levels=1", "Rng1=800", "Dur1=1",
					"UnitID1=x0b1", "targs1=ground", "[Agld]", "code=Agld", "levels=1", "DataA1=300", "DataB1=0.6",
					"DataC1=1", "[Aegm]", "code=Aegm", "levels=1", "DataA1=10", "DataB1=0.4", "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0t1", 0, 1000, 1000);
				game.place("x0m1", PASSIVE, 1500, 1000);
				game.place("x001", 0, 1000, 1500);
			}
			if (step == 5) {
				if (this.order == OrderIds.itemtinystructures) {
					game.unit("x001", 0, 0).order(game.game, this.order, new AbilityPointTarget(1300, 1600));
				}
				else {
					game.unit("x0t1", 0, 0).order(game.game, this.order, game.unit("x0m1", PASSIVE, 0));
				}
			}
			if (step == END) {
				final CUnit made = game.unit(this.type, 0, 0);
				switch (this.end) {
				case "killed":
					made.kill(game.game);
					break;
				case "removed":
					game.game.removeUnit(made);
					break;
				default:
					made.changeOwner(game.game, 1, true);
					break;
				}
			}
		}

		/** The food used and made, those that stand and those in progress. */
		String books(final ContinuedGame game, final int player) {
			final War3ID id = War3ID.fromString(this.type);
			return game.game.getPlayer(player).getFoodUsed() + " " + game.game.getPlayer(player).getFoodCap() + " "
					+ game.game.getPlayer(player).getTechtreeUnlocked(id) + " "
					+ game.game.getPlayer(player).getTechtreeInProgress(id);
		}
	}

	@Test
	void theBooksOfTheirPlayersAreRightAllTheTime() throws IOException {
		for (final int order : new int[] { OrderIds.entangle, OrderIds.entangleinstant, OrderIds.itemtinystructures }) {
			for (final String end : new String[] { "killed", "removed", "given" }) {
				final Grove grove = new Grove(order, end);
				final ContinuedGame game = new ContinuedGame(grove);
				final String name = order + " " + end;
				game.playTo(15);
				assertEquals(order == OrderIds.entangleinstant ? "2 3 1 0" : "2 0 0 1", grove.books(game, 0), name);
				game.playTo(END);
				assertEquals("2 3 1 0", grove.books(game, 0), name);
				game.playTo(END + 5);
				assertEquals("0 0 0 0", grove.books(game, 0), name);
				assertEquals(end.equals("given") ? "2 3 1 0" : "0 0 0 0", grove.books(game, 1), name);
				game.close();
			}
		}
	}
}
