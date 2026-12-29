package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * A power up that carries an ability and is not "actively used" is how custom maps sell goods: the buyer takes it, the
 * map's pick-up trigger hands out the real item, and the power up itself is gone.
 */
class PowerUpPickupTest {
	private static class Shelf extends ContinuedGame.Story {
		private final List<String> heard = new ArrayList<>();
		private CUnit taker;
		private CItem wanted;

		@Override
		void before(final int step, final ContinuedGame game) {
			// The player only orders what the hero already sees.
			if ((step == 40) && (this.wanted != null)) {
				game.order(this.taker, "AInv", OrderIds.getitem, this.wanted.getHandleId(), false);
			}
		}

		@Override
		String units() {
			return String.join("\n", "[Xh01]",
					String.join("\n", OldSaveWorld.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17", "Primary=STR",
							"manaN=100", "Propernames=First", "nameCount=1", "abilList=AInv"));
		}

		@Override
		String items() {
			return "[xp01]\nHP=75\nLevel=1\nabilList=AIxm\npowerup=1\nclass=PowerUp\n[xp02]\nHP=75\nLevel=1\n"
					+ "abilList=AIab\npowerup=1\nclass=PowerUp\n[xp03]\nHP=75\nLevel=1\nabilList=AIhe\npowerup=1\n"
					+ "usable=1\nclass=PowerUp\n";
		}

		@Override
		String abilities() {
			return String.join("\n", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1",
					"DataE1=1", "[AIxm]", "code=AIxm", "levels=1", "DataA1=1", "DataB1=1", "DataC1=1", "[AIab]",
					"code=AIab", "levels=1", "DataA1=3", "DataB1=2", "DataC1=1", "[AIhe]", "code=AIhe", "levels=1",
					"DataA1=10", "Cool1=60");
		}

		@Override
		String script() {
			return String.join("\n", "native UnitAddItem takes unit u, item i returns boolean",
					"function OnPick takes nothing returns nothing", "call Say(\"picked\")", "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call TriggerAddAction(t, function OnPick)",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent("
							+ JassGameEventsWar3.EVENT_PLAYER_UNIT_PICKUP_ITEM.getEventId() + "), null)",
					"set t = null", "endfunction");
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			if (what.equals("picked")) {
				this.heard.add(what);
			}
		}
	}

	private final Shelf story = new Shelf();

	private void assertTaken(final CUnit hero, final CItem item) {
		assertEquals(1, this.story.heard.size(), "pick-up events");
		assertEquals(true, item.isDead(), "the power up is gone");
		final CAbilityInventory inventory = hero.getInventoryData();
		for (int i = 0; i < inventory.getItemCapacity(); i++) {
			assertNull(inventory.getItemInSlot(i));
		}
		this.story.heard.clear();
	}

	@Test
	void aScriptGivesIt() throws IOException {
		final ContinuedGame game = new ContinuedGame(this.story);
		game.playTo(2);
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		for (final String type : new String[] { "xp01", "xp02" }) {
			final CItem item = game.game.createItem(War3ID.fromString(type), 1000, 1000);
			assertEquals(true, ItemsInTheirEventsTest.flag(game.call("UnitAddItem", hero, item)), type);
			assertTaken(hero, item);
			// The tome acts; the bonus an item gives while it is carried does not.
			assertEquals(23, hero.getHeroData().getStrength().getCurrent(), type);
			assertEquals(14, hero.getHeroData().getAgility().getCurrent(), type);
		}
	}

	@Test
	void aRuneActsThoughItsAbilityIsCoolingDown() throws IOException {
		final ContinuedGame game = new ContinuedGame(this.story);
		game.playTo(2);
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		for (int i = 0; i < 2; i++) {
			hero.setLife(game.game, 20);
			final CItem item = game.game.createItem(War3ID.fromString("xp03"), 1000, 1000);
			hero.beginCooldown(game.game, War3ID.fromString("AIhe"), 60);
			game.call("UnitAddItem", hero, item);
			assertTaken(hero, item);
			assertEquals(30, hero.getLife(), 0.5f);
		}
	}

	@Test
	void theHeroIsOrderedToTakeIt() throws IOException {
		final ContinuedGame game = new ContinuedGame(this.story);
		game.playTo(2);
		this.story.taker = game.place("Xh01", 0, 1000, 1000);
		final CItem item = game.game.createItem(War3ID.fromString("xp01"), 1000, 1000);
		this.story.wanted = item;
		game.playTo(100);
		assertTaken(this.story.taker, item);
	}
}
