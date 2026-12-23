package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Item tables without the item asked for: nothing comes out, nothing is drawn and nothing breaks. */
class OddItemTablesTest {
	private static final class Story extends ContinuedGame.Story {
		private final String randomItem;
		private final String calls;

		/** Only an item of a type that is marked for random picks can be drawn. */
		private Story(final boolean randomItem, final String... calls) {
			this.randomItem = randomItem ? "1" : "0";
			this.calls = String.join("\n", calls);
		}

		@Override
		String units() {
			return "[Xh01]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nabilList=AInv\n"
					+ "Propernames=First\nnameCount=1\n";
		}

		@Override
		String items() {
			return "[xr01]\nHP=75\ndroppable=1\nLevel=3\noldLevel=2\nclass=Permanent\npickRandom=" + this.randomItem
					+ "\n[xw01]\nHP=75\ndroppable=1\nabilList=AIri\nusable=1\nuses=2\nperishable=1\nclass=Charged\n[xo01]\nHP=75\n"
					+ "abilList=none,Xnon,toolong\nclass=\nLevel=\npickRandom=\n";
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String abilities() {
			return "[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=0\nDataC1=1\nDataD1=1\nDataE1=1\n"
					+ "[AIri]\ncode=AIri\nlevels=1\nRng1=500\ntargs1=item\n";
		}

		@Override
		String script() {
			return String.join("\n", "type itemtype extends handle", "type itempool extends handle",
					"native ConvertItemType takes integer i returns itemtype", "native I2S takes integer i returns string",
					"native ChooseRandomItem takes integer level returns integer",
					"native ChooseRandomItemEx takes itemtype t, integer level returns integer",
					"native CreateItem takes integer id, real x, real y returns item",
					"native GetItemTypeId takes item i returns integer", "native CreateItemPool takes nothing returns itempool",
					"native ItemPoolAddItemType takes itempool p, integer id, real weight returns nothing",
					"native ItemPoolRemoveItemType takes itempool p, integer id returns nothing",
					"native PlaceRandomItem takes itempool p, real x, real y returns item", "globals",
					"itempool pool = CreateItemPool()", "endglobals", "function Id takes integer id returns nothing",
					"call Say(I2S(id))", "endfunction", "function main takes nothing returns nothing", this.calls,
					"endfunction", "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("Xh01", 0, 1000, 1000);
			}
			else if (step == 2) {
				final CUnit hero = game.unit("Xh01", 0, 0);
				hero.getInventoryData().giveItem(game.game, hero, game.game.createItem(War3ID.fromString("xw01"), 1000, 1000),
						0, false);
				game.game.createItem(War3ID.fromString("xo01"), 1100, 1000);
			}
			else if (step == 4) {
				game.order(game.unit("Xh01", 0, 0), "AInv", OrderIds.itemuse00, game.game.getItems().get(1).getHandleId(),
						false);
			}
		}
	}

	private static List<String> said(final ContinuedGame game) {
		return game.said.stream().map(said -> said.substring(said.indexOf(' ') + 1)).collect(Collectors.toList());
	}

	/** What the generator gives next after the calls, against a game that made none. */
	private static void drawsNothing(final String... calls) throws IOException {
		final ContinuedGame asked = new ContinuedGame(new Story(false, calls));
		final ContinuedGame silent = new ContinuedGame(new Story(false));
		asked.playTo(3);
		silent.playTo(3);
		assertEquals(List.of(), said(asked).stream().filter(said -> !said.equals("0")).collect(Collectors.toList()));
		assertEquals(silent.game.getItems().size(), asked.game.getItems().size());
		assertEquals(silent.game.getSeededRandom().nextInt(), asked.game.getSeededRandom().nextInt());
		asked.close();
		silent.close();
	}

	@Test
	void aTableWithoutTheItemGivesNoneAndDrawsNothing() throws IOException {
		drawsNothing("call Id(ChooseRandomItem(2))", "call Id(ChooseRandomItem(-1))", "call Id(ChooseRandomItem(99))",
				"call Id(ChooseRandomItemEx(ConvertItemType(0), 3))", "call Id(ChooseRandomItemEx(ConvertItemType(1), 99))",
				"call Id(ChooseRandomItemEx(null, 3))", "call Id(GetItemTypeId(PlaceRandomItem(pool, 500, 500)))",
				"call Id(GetItemTypeId(PlaceRandomItem(null, 500, 500)))", "call Id(GetItemTypeId(CreateItem('none', 500, 500)))",
				"call Id(GetItemTypeId(CreateItem(0, 500, 500)))", "call Id(GetItemTypeId(CreateItem(-1, 500, 500)))");
	}

	@Test
	void aPoolOfUnknownItems() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Story(false, "call ItemPoolAddItemType(pool, 'none', 1)",
				"call ItemPoolAddItemType(pool, 0, 1)", "call Id(GetItemTypeId(PlaceRandomItem(pool, 500, 500)))",
				"call ItemPoolRemoveItemType(pool, 'gone')", "call ItemPoolAddItemType(pool, 'xr01', -5)",
				"call Id(GetItemTypeId(PlaceRandomItem(pool, 500, 500)))",
				"call Id(GetItemTypeId(CreateItem('xo01', 500, 500)))"));
		game.playTo(3);
		assertEquals(List.of("0", "0", String.valueOf(War3ID.fromString("xo01").getValue())), said(game));
		game.close();
	}

	/** The spell that makes another item of an item, with nothing to choose from and with something. */
	@Test
	void anItemStaysWhatItIsWithoutAnyRandomItem() throws IOException {
		for (final boolean random : new boolean[] { false, true }) {
			final ContinuedGame game = new ContinuedGame(new Story(random));
			game.playTo(3);
			final CUnit hero = game.unit("Xh01", 0, 0);
			final CItem target = game.game.getItems().get(1);
			game.playTo(40);
			assertEquals(random ? "xr01" : "xo01", target.getTypeId().toString());
			assertEquals(1, hero.getInventoryData().getItemInSlot(0).getCharges());
			game.close();
		}
	}
}
