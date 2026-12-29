package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * Two players buy items, units and heroes at one shop in the same step, and one has its dead hero awakened, while a
 * script interferes inside the events of just that. Whatever it does, a thing is paid once and there once, and what the
 * players count is what there is.
 */
class ShopsInTheirEventsTest {
	private static final int PASSIVE = 15;
	private static final int ALL_GOLD = 100000;
	private static final War3ID ITEM = War3ID.fromString("xi01");
	private static final War3ID SOLDIER = War3ID.fromString("x001");
	private static final War3ID HERO = War3ID.fromString("Xh02");

	private enum Act {
		NOTHING, KILL_SHOP, REMOVE_SHOP, HIDE_SHOP, PAUSE_SHOP, GIVE_SHOP, OTHER_SHOP, KILL_BUYER, REMOVE_BUYER, GIVE_BUYER,
		FILL_BUYER, KILL_SOLD, REMOVE_SOLD, GIVE_SOLD, BUY_AGAIN, NO_GOLD, NO_LUMBER, FULL_FOOD, NO_FOOD_CAP, NO_STOCK,
		OFF_THE_SHELF, REMOVE_DEAD_HERO, REVIVE_DEAD_HERO, NO_MAXIMUM
	}

	private static final JassGameEventsWar3[] EVENTS = { JassGameEventsWar3.EVENT_PLAYER_UNIT_SELL,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_SELL_ITEM, JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_ORDER,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_TARGET_ORDER, JassGameEventsWar3.EVENT_PLAYER_UNIT_PICKUP_ITEM,
			JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_FINISH };
	private static final String[] STATES = { "gold 1", "lumber 2", "cap 4", "used 5" };

	static class Market extends ContinuedGame.Story {
		@Override
		String units() {
			final String goods = OldSaveWorld.FIGHTER
					+ "\nacquire=0\nlumbercost=10\nfmade=1\nstockMax=3\nstockRegen=5\nstockStart=0\nstockInitial=1\n";
			final String hero = String.join("\n", goods, "STR=22", "AGI=13", "INT=17", "Primary=STR", "manaN=100",
					"Propernames=First", "nameCount=1", "abilList=AInv", "");
			final String shop = String.join("\n", "isbldg=1", "defType=fort", "collision=72", "sight=900", "nsight=600",
					"targType=structure", "type=mechanical", "pathTex=own4", "race=human", "death=2", "HP=1500", "");
			return String.join("\n", "[x001]", goods, "[Xh01]", hero, "[Xh02]", hero, "[x0s1]", shop,
					"abilList=Aneu,Aawa", "Sellitems=xi01", "Sellunits=x001,Xh02", "[x0s2]", shop, "abilList=Aneu");
		}

		@Override
		String items() {
			return "[xi01]\nHP=75\ndroppable=1\nsellable=1\npawnable=1\nLevel=1\ngoldcost=100\nlumbercost=5\nclass=Permanent\n"
					+ "stockMax=3\nstockRegen=5\nstockStart=0\nstockInitial=1\n";
		}

		@Override
		String abilities() {
			return String.join("\n", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1",
					"DataE1=1", "[Aneu]", "code=Aneu", "levels=1", "DataA1=900", "DataB1=1", "DataC1=1", "DataD1=0",
					"[Aawa]", "code=Aawa", "levels=1");
		}

		@Override
		String misc() {
			return String.join("\n", "FoodCeiling=100", "DissipateTime=1", "AwakenBaseFactor=1", "AwakenMaxFactor=1",
					"HeroAwakenLifeFactor=1");
		}

		@Override
		String script() {
			final StringBuilder script = new StringBuilder(String.join("\n", "type playerstate extends handle",
					"type limitop extends eventid", "native ConvertPlayerState takes integer i returns playerstate",
					"native ConvertLimitOp takes integer i returns limitop",
					"native TriggerRegisterPlayerStateEvent takes trigger t, player p, playerstate s, limitop o, real v returns event",
					"native KillUnit takes unit u returns nothing", "native RemoveUnit takes unit u returns nothing",
					"native PauseUnit takes unit u, boolean b returns nothing",
					"native ShowUnit takes unit u, boolean b returns nothing",
					"native SetUnitOwner takes unit u, player p, boolean color returns nothing",
					"native UnitAddItem takes unit u, item i returns boolean", "native RemoveItem takes item i returns nothing",
					"native IssueNeutralImmediateOrderById takes player p, unit u, integer id returns boolean",
					"native IssueNeutralTargetOrderById takes player p, unit u, integer id, widget t returns boolean",
					"native SetPlayerTechMaxAllowed takes player p, integer id, integer n returns nothing",
					"native AddItemToStock takes unit u, integer i, integer n, integer m returns nothing",
					"native AddUnitToStock takes unit u, integer i, integer n, integer m returns nothing",
					"native AddItemToAllStock takes integer i, integer n, integer m returns nothing",
					"native AddUnitToAllStock takes integer i, integer n, integer m returns nothing",
					"native RemoveItemFromStock takes unit u, integer i returns nothing",
					"native SetItemTypeSlots takes unit u, integer n returns nothing",
					"native SetAllItemTypeSlots takes integer n returns nothing",
					"native SetAllUnitTypeSlots takes integer n returns nothing",
					"native GetSoldUnit takes nothing returns unit", "native GetSoldItem takes nothing returns item",
					"native ReviveHero takes unit u, real x, real y, boolean b returns boolean", "",
					"function OnEvent takes nothing returns nothing",
					"call Say(\"event \" + I2S(GetHandleId(GetTriggerEventId())) + \" \" + I2S(GetHandleId(GetTriggerUnit())))",
					"endfunction", ""));
			final StringBuilder main = new StringBuilder("function main takes nothing returns nothing\nlocal trigger t\n"
					+ "set t = CreateTrigger()\ncall TriggerAddAction(t, function OnEvent)\n");
			for (final JassGameEventsWar3 event : EVENTS) {
				for (final int player : new int[] { 0, 1, PASSIVE }) {
					main.append("call TriggerRegisterPlayerUnitEvent(t, Player(").append(player)
							.append("), ConvertPlayerUnitEvent(").append(event.getEventId()).append("), null)\n");
				}
			}
			for (final String state : STATES) {
				final String[] name = state.split(" ");
				script.append("function On").append(name[0]).append(" takes nothing returns nothing\ncall Say(\"")
						.append(state).append("\")\nendfunction\n");
				main.append("set t = CreateTrigger()\ncall TriggerAddAction(t, function On").append(name[0])
						.append(")\ncall TriggerRegisterPlayerStateEvent(t, Player(0), ConvertPlayerState(").append(name[1])
						.append("), ConvertLimitOp(4), -1.0)\n");
			}
			return script.append(main).append("set t = null\nendfunction\n").toString();
		}
	}

	static CUnit put(final ContinuedGame game, final String type, final int owner, final float x, final float y) {
		final CUnit unit = game.place(type, owner, x, y);
		final CPlayer player = game.game.getPlayer(owner);
		player.setUnitFoodUsed(unit, unit.getUnitType().getFoodUsed());
		player.setUnitFoodMade(unit, unit.getUnitType().getFoodMade());
		player.addTechtreeUnlocked(game.game, unit.getTypeId());
		return unit;
	}

	private static final class Scene extends Market {
		private final String event;
		private final int time;
		private final Act act;
		private int heard;
		private boolean acted;
		private CUnit shop;
		private final CUnit[] buyers = new CUnit[2];
		private CUnit dead;
		/** The script ended the shop, or took the goods or the right to them, before the sale of an order began. */
		private boolean nothingLeft;
		private final List<String> sales = new ArrayList<>();
		private boolean removedWhilePaid;
		private int spent;
		private int foodUsedMoved;
		private int foodCapMoved;
		private int revivedByScript;
		private int itemsByScript;
		private final Map<String, Integer> count = new LinkedHashMap<>();

		Scene(final String event, final int time, final Act act) {
			this.event = event;
			this.time = time;
			this.act = act;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				this.shop = game.place("x0s1", PASSIVE, 1200, 1200);
				for (int i = 0; i < 2; i++) {
					game.game.getPlayer(i).setGold(ALL_GOLD);
					game.game.getPlayer(i).setLumber(ALL_GOLD);
					game.game.getPlayer(i).setFoodCap(100);
					this.buyers[i] = put(game, "Xh01", i, 900 + (600 * i), 1200);
				}
				this.dead = put(game, "Xh01", 0, 600, 600);
			}
			if (step == 3) {
				this.dead.kill(game.game);
			}
			if (step == 130) {
				for (int i = 0; i < 2; i++) {
					buyAll(game, i);
				}
				game.call("IssueNeutralTargetOrderById", game.game.getPlayer(0), this.shop, OrderIds.awaken, this.dead);
			}
		}

		private void buyAll(final ContinuedGame game, final int player) {
			for (final War3ID goods : new War3ID[] { ITEM, SOLDIER, HERO, ITEM }) {
				game.call("IssueNeutralImmediateOrderById", game.game.getPlayer(player), this.shop, goods.getValue());
			}
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			final String[] said = what.split(" ");
			String name = said[0];
			if (name.equals("event")) {
				for (final JassGameEventsWar3 event : EVENTS) {
					if (event.getHandleId() == Integer.parseInt(said[1])) {
						name = event.name();
					}
				}
				this.count.merge(name, 1, Integer::sum);
				if (this.nothingLeft && name.contains("SELL")) {
					this.sales.add(name + " after the order lost what it needs");
				}
			}
			if (this.acted || (game.game.getGameTurnTick() < 130) || !name.equals(this.event)
					|| (++this.heard < this.time)) {
				return;
			}
			this.acted = true;
			act(game);
			this.nothingLeft = name.endsWith("ISSUED_ORDER") && (this.time == 1)
					&& ((this.act == Act.KILL_SHOP) || (this.act == Act.REMOVE_SHOP));
		}

		private CUnit lastSold(final ContinuedGame game) {
			CUnit sold = null;
			for (final CUnit unit : game.game.getUnitsIncludingNew()) {
				if (!unit.isDead() && !unit.isBuilding() && (unit != this.buyers[0]) && (unit != this.buyers[1])) {
					sold = unit;
				}
			}
			return sold;
		}

		private void act(final ContinuedGame game) {
			final CSimulation simulation = game.game;
			final CPlayer player = simulation.getPlayer(0);
			final CUnit sold = lastSold(game);
			switch (this.act) {
			case KILL_SHOP:
				game.call("KillUnit", this.shop);
				break;
			case REMOVE_SHOP:
				game.call("RemoveUnit", this.shop);
				break;
			case HIDE_SHOP:
				game.call("ShowUnit", this.shop, false);
				break;
			case PAUSE_SHOP:
				game.call("PauseUnit", this.shop, true);
				break;
			case GIVE_SHOP:
				game.call("SetUnitOwner", this.shop, simulation.getPlayer(1), true);
				break;
			case OTHER_SHOP:
				this.shop.setTypeId(simulation, War3ID.fromString("x0s2"), true);
				break;
			case KILL_BUYER:
				game.call("KillUnit", this.buyers[0]);
				break;
			case REMOVE_BUYER:
				game.call("RemoveUnit", this.buyers[0]);
				break;
			case GIVE_BUYER:
				game.call("SetUnitOwner", this.buyers[0], simulation.getPlayer(1), true);
				break;
			case FILL_BUYER:
				for (int i = 0; i < 6; i++) {
					this.itemsByScript++;
					final CItem item = simulation.createItem(ITEM, 900, 900);
					game.call("UnitAddItem", this.buyers[0], item);
				}
				break;
			case KILL_SOLD:
				if (sold != null) {
					game.call("KillUnit", sold);
				}
				break;
			case REMOVE_SOLD:
				if (sold != null) {
					game.call("RemoveUnit", sold);
				}
				break;
			case GIVE_SOLD:
				if (sold != null) {
					game.call("SetUnitOwner", sold, simulation.getPlayer(1), true);
				}
				break;
			case BUY_AGAIN:
				buyAll(game, 0);
				break;
			case NO_GOLD:
				this.spent += player.getGold();
				player.setGold(0);
				break;
			case NO_LUMBER:
				player.setLumber(0);
				break;
			case FULL_FOOD:
				this.foodUsedMoved = 200 - player.getFoodUsed();
				player.setFoodUsed(200);
				break;
			case NO_FOOD_CAP:
				this.foodCapMoved = -player.getFoodCap();
				player.setFoodCap(0);
				break;
			case NO_STOCK:
				game.call("AddItemToStock", this.shop, ITEM.getValue(), 0, 3);
				game.call("AddUnitToStock", this.shop, SOLDIER.getValue(), 0, 3);
				break;
			case OFF_THE_SHELF:
				game.call("RemoveItemFromStock", this.shop, ITEM.getValue());
				break;
			case REMOVE_DEAD_HERO:
				this.removedWhilePaid = !this.dead.isDead();
				game.call("RemoveUnit", this.dead);
				break;
			case REVIVE_DEAD_HERO:
				if (this.dead.isDead()) {
					this.revivedByScript++;
					game.call("ReviveHero", this.dead, 600f, 600f, false);
				}
				break;
			case NO_MAXIMUM:
				for (final War3ID goods : new War3ID[] { ITEM, SOLDIER, HERO }) {
					game.call("SetPlayerTechMaxAllowed", player, goods.getValue(), 0);
				}
				break;
			default:
				break;
			}
		}

		private int count(final JassGameEventsWar3 event) {
			return this.count.getOrDefault(event.name(), 0);
		}

		List<String> wrong(final ContinuedGame game) {
			final List<String> wrong = new ArrayList<>(this.sales);
			int gold = 0;
			for (int number = 0; number < 2; number++) {
				final CPlayer player = game.game.getPlayer(number);
				gold += player.getGold();
				int used = number == 0 ? this.foodUsedMoved : 0;
				int made = 100 + (number == 0 ? this.foodCapMoved : 0);
				final Map<War3ID, Integer> types = new LinkedHashMap<>();
				for (final War3ID type : new War3ID[] { SOLDIER, HERO, War3ID.fromString("Xh01") }) {
					types.put(type, 0);
				}
				for (final CUnit unit : game.game.getUnitsIncludingNew()) {
					if ((unit.getPlayerIndex() != number) || unit.isDead() || unit.isBuilding()) {
						continue;
					}
					used += unit.getUnitType().getFoodUsed();
					made += unit.getUnitType().getFoodMade();
					types.merge(unit.getTypeId(), 1, Integer::sum);
				}
				check(wrong, "food used of " + number, used, player.getFoodUsed());
				check(wrong, "food made of " + number, made, player.getFoodCap());
				for (final Map.Entry<War3ID, Integer> type : types.entrySet()) {
					check(wrong, "count of " + type.getKey() + " of " + number, type.getValue(),
							player.getTechtreeUnlocked(type.getKey()));
				}
			}
			final int units = count(JassGameEventsWar3.EVENT_PLAYER_UNIT_SELL);
			if (this.removedWhilePaid && (count(JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_FINISH) == 0)) {
				this.spent += 100;
			}
			final int items = count(JassGameEventsWar3.EVENT_PLAYER_UNIT_SELL_ITEM);
			final int awakened = count(JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_FINISH) - this.revivedByScript;
			check(wrong, "gold (" + units + " units " + items + " items " + awakened + " awakened)",
					(2 * ALL_GOLD) - this.spent - (100 * (units + items + awakened)), gold);
			int there = 0;
			for (final CItem item : game.game.getItems()) {
				there += 1;
				final CUnit holder = item.getContainedUnit();
				if (holder != null) {
					final CAbilityInventory inventory = holder.getInventoryData();
					if ((inventory == null) || (inventory.getSlot(item) < 0)) {
						wrong.add("an item is held by one that has it not");
					}
				}
			}
			if ((this.act != Act.REMOVE_BUYER)) {
				check(wrong, "items", items + this.itemsByScript, there);
			}
			return wrong;
		}

		private static void check(final List<String> wrong, final String what, final int expected, final int found) {
			if (expected != found) {
				wrong.add(what + " " + found + " instead of " + expected);
			}
		}
	}

	@Test
	void undisturbedEachGetsWhatItPaysFor() throws IOException {
		final Scene scene = new Scene("none", 1, Act.NOTHING);
		final ContinuedGame game = new ContinuedGame(scene);
		game.playTo(200);
		assertEquals(List.of(), scene.wrong(game));
		assertEquals("4 units, 3 items, 1 awakened", scene.count(JassGameEventsWar3.EVENT_PLAYER_UNIT_SELL) + " units, "
				+ scene.count(JassGameEventsWar3.EVENT_PLAYER_UNIT_SELL_ITEM) + " items, "
				+ scene.count(JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_FINISH) + " awakened");
	}

	@Test
	void whateverAScriptDoesAllIsPaidAndThereOnce() throws IOException {
		final List<String> events = new ArrayList<>();
		for (final JassGameEventsWar3 event : EVENTS) {
			events.add(event.name());
		}
		for (final String state : STATES) {
			events.add(state.split(" ")[0]);
		}
		final List<String> wrong = new ArrayList<>();
		int scenes = 0;
		for (final String event : events) {
			for (final Act act : Act.values()) {
				for (int time = 1; time <= 9; time++) {
					final Scene scene = new Scene(event, time, act);
					final String name = event + " " + time + " " + act;
					try {
						final ContinuedGame game = new ContinuedGame(scene);
						game.playTo(200);
						if (!scene.acted) {
							break;
						}
						scenes++;
						for (final String fault : scene.wrong(game)) {
							wrong.add(name + ": " + fault);
						}
					}
					catch (final RuntimeException | StackOverflowError e) {
						wrong.add(name + ": " + e + " at " + e.getStackTrace()[0] + " " + e.getStackTrace()[1]);
					}
				}
			}
		}
		assertEquals("", String.join("\n", wrong));
		assertTrue(scenes > 800, "only " + scenes + " scenes came about");
	}

	/** Sold by both types of shop, and one more of each that scripts put on the shelf. */
	private static class Shelves extends Market {
		private CUnit shop;
		private CUnit buyer;

		@Override
		String items() {
			return super.items() + super.items().replace("xi01", "xi02").replace("stockRegen=5", "stockRegen=3");
		}

		@Override
		void placed(final ContinuedGame game) {
			this.shop = game.place("x0s1", PASSIVE, 1200, 1200);
			this.buyer = put(game, "Xh01", 0, 900, 1200);
			for (int i = 0; i < 2; i++) {
				game.game.getPlayer(i).setGold(3000);
				game.game.getPlayer(i).setLumber(3000);
				game.game.getPlayer(i).setFoodCap(100);
			}
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			final CUnit at = game.unit("x0s1", PASSIVE, 0);
			if (step == 50) {
				game.call("AddItemToStock", at, War3ID.fromString("xi02").getValue(), 1, 4);
				game.call("AddUnitToStock", at, SOLDIER.getValue(), 2, 5);
			}
			if ((step == 60) || (step == 62) || (step == 90) || (step == 130)) {
				for (final War3ID goods : new War3ID[] { ITEM, War3ID.fromString("xi02"), SOLDIER }) {
					game.call("IssueNeutralImmediateOrderById", game.game.getPlayer(0), at, goods.getValue());
				}
			}
			if (step == 100) {
				game.call("RemoveItemFromStock", at, War3ID.fromString("xi02").getValue());
			}
			if (step == 120) {
				game.call("AddItemToStock", at, War3ID.fromString("xi02").getValue(), 0, 2);
			}
		}
	}

	@Test
	void savedAmongItsSalesAShopGoesOnAsBefore() throws IOException {
		assertEquals("", ContinuedGame.differences(new Shelves(), 49, 133, 1, 320));
	}

	@Test
	void whatAScriptDoesForAllShopsHoldsForOneMadeJustBefore() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Shelves() {
			@Override
			String units() {
				return super.units().replace("abilList=Aneu,Aawa", "abilList=Aneu,Aawa,Asid,Asud");
			}
		});
		game.playTo(5);
		final CUnit shop = game.place("x0s1", PASSIVE, 1800, 1200);
		game.call("AddItemToAllStock", War3ID.fromString("xi02").getValue(), 2, 2);
		game.call("AddUnitToAllStock", War3ID.fromString("Xh01").getValue(), 1, 1);
		assertEquals(2, game.game.getItemStock(shop, false).getStock(War3ID.fromString("xi02")));
		assertEquals(1, game.game.getUnitStock(shop, false).getStock(War3ID.fromString("Xh01")));
		final CUnit limited = game.place("x0s1", PASSIVE, 1800, 1800);
		game.call("SetAllItemTypeSlots", 1);
		game.call("SetAllUnitTypeSlots", 2);
		game.call("AddItemToStock", limited, War3ID.fromString("xi02").getValue(), 2, 2);
		game.call("AddUnitToStock", limited, War3ID.fromString("Xh01").getValue(), 2, 2);
		assertEquals(0, game.game.getItemStock(limited, false).getStock(War3ID.fromString("xi02")));
		assertEquals(0, game.game.getUnitStock(limited, false).getStock(War3ID.fromString("Xh01")));
	}
}
