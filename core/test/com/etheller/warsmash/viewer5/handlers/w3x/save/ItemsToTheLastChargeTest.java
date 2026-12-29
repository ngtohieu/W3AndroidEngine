package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BiConsumer;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.lua.LuaRandomSource;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** Items whose holder, receiver, shop or place changes while scripts hear of them. */
class ItemsToTheLastChargeTest {
	private static final int PASSIVE = 15;

	/** Does something once, in the first event of a kind. */
	private static class Heard extends ItemsInTheirEventsTest.Bag {
		private String event = "";
		private BiConsumer<ContinuedGame, CItem> act;
		private int times;

		void in(final String event, final BiConsumer<ContinuedGame, CItem> act) {
			this.event = "EVENT_PLAYER_UNIT_" + event + "_ITEM";
			this.act = act;
			this.times = 1;
		}

		@Override
		String script() {
			return String.join("\n", "native UnitAddItemById takes unit u, integer id returns item",
					"native IssuePointOrderById takes unit u, integer order, real x, real y returns boolean",
					"native SetUnitPosition takes unit u, real x, real y returns nothing", "") + super.script();
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			final String[] said = what.split(" ");
			if (said[0].equals(this.event) && (this.times-- > 0)) {
				this.act.accept(game, (CItem) game.game.getWidget(Integer.parseInt(said[2])));
			}
		}
	}

	private final Heard story = new Heard();

	private ContinuedGame begun() throws IOException {
		final ContinuedGame game = new ContinuedGame(this.story);
		game.playTo(2);
		return game;
	}

	private static CItem item(final ContinuedGame game, final String type) {
		return game.game.createItem(War3ID.fromString(type), 1000, 1000);
	}

	private static CItem given(final ContinuedGame game, final CUnit unit, final String type) {
		final CItem item = item(game, type);
		assertTrue(flag(game.call("UnitAddItem", unit, item)));
		return item;
	}

	private static boolean flag(final JassValue value) {
		return ItemsInTheirEventsTest.flag(value);
	}

	private static void assertLies(final ContinuedGame game, final CItem item, final float x, final float y) {
		assertNull(ItemsInTheirEventsTest.fault(game, false));
		assertNull(item.getContainedUnit());
		assertFalse(item.isHidden());
		assertFalse(item.isRemoved());
		assertEquals(x, item.getX(), 80);
		assertEquals(y, item.getY(), 80);
	}

	@Test
	void anItemIsNotHandedToAnInventoryThatWentInItsDrop() throws IOException {
		for (final boolean byOrder : new boolean[] { true, false }) {
			final ContinuedGame game = begun();
			final CUnit hero = game.place("Xh01", 0, 1000, 1000);
			final CUnit other = game.place("Xh01", 0, 1100, 1000);
			final CItem ring = given(game, hero, "xi01");
			this.story.in("DROP", (now, item) -> now.call("UnitRemoveAbility", other, War3ID.fromString("AInv").getValue()));
			if (byOrder) {
				game.call("UnitDropItemTarget", hero, ring, other);
				game.playTo(20);
			}
			else {
				assertFalse(flag(game.call("UnitAddItem", other, ring)));
			}
			assertLies(game, ring, byOrder ? 1000 : 1100, 1000);
			game.close();
		}
	}

	@Test
	void aRemovedUnitTakesNoItem() throws IOException {
		final ContinuedGame game = begun();
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		final CUnit other = game.place("Xh01", 0, 1400, 1000);
		final CItem ring = given(game, hero, "xi01");
		final CItem lying = item(game, "xi01");
		// Back to the unit that goes: it goes with it.
		this.story.in("DROP", (now, item) -> now.call("UnitAddItem", hero, item));
		game.call("RemoveUnit", hero);
		assertTrue(ring.isRemoved());
		assertFalse(flag(game.call("UnitAddItem", hero, lying)));
		assertLies(game, lying, 1000, 1000);
		final CItem carried = given(game, other, "xi01");
		assertFalse(flag(game.call("UnitAddItem", hero, carried)));
		assertEquals(other, carried.getContainedUnit());
		final int before = game.game.getItems().size();
		game.call("UnitAddItemById", hero, War3ID.fromString("xi01").getValue());
		assertEquals(before, game.game.getItems().size());
		game.playTo(10);
		assertFalse(flag(game.call("UnitAddItem", hero, lying)));
		assertLies(game, lying, 1000, 1000);
		game.close();
	}

	@Test
	void aRemovedUnitPutsNothingOn() throws IOException {
		final ContinuedGame game = new ContinuedGame(new ItemsInTheirEventsTest.Bag() {
			@Override
			String items() {
				return super.items() + "[xi11]\nHP=75\ndroppable=1\nclass=Permanent\nequipment=ring\n";
			}

			@Override
			String script() {
				return "native BlzUnitEquipItem takes unit u, item i returns boolean\n" + super.script();
			}
		});
		game.playTo(2);
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		final CUnit other = game.place("Xh01", 0, 1400, 1000);
		final CItem ring = item(game, "xi11");
		game.call("RemoveUnit", hero);
		assertFalse(flag(game.call("BlzUnitEquipItem", hero, ring)));
		assertNull(ring.getContainedUnit());
		assertTrue(flag(game.call("BlzUnitEquipItem", other, ring)));
		assertEquals(other, ring.getContainedUnit());
		game.close();
	}

	@Test
	void anItemGivenWhileAFormTakesTheInventoryLiesAtTheUnit() throws IOException {
		for (final String form : new String[] { "Xh02", "Xh03" }) {
			final ContinuedGame game = begun();
			final CUnit hero = game.place("Xh01", 0, 1000, 1000);
			given(game, hero, "xi02");
			final CItem second = given(game, hero, "xi02");
			final CItem ring = item(game, "xi01");
			this.story.in("DROP", (now, item) -> assertFalse((item == second) && flag(now.call("UnitAddItem", hero, ring))));
			this.story.times = 2;
			hero.setTypeId(game.game, War3ID.fromString(form), false);
			assertLies(game, ring, 1000, 1000);
			game.close();
		}
	}

	@Test
	void whatAnIllusionHasNoPlaceForIsNotLeftOnTheGround() throws IOException {
		final ContinuedGame game = begun();
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		for (int i = 0; i < 6; i++) {
			given(game, hero, "xi01");
		}
		this.story.in("PICKUP", (now, item) -> {
			if (item.getContainedUnit() != hero) {
				now.call("UnitAddItem", item.getContainedUnit(), item(now, "xi02"));
			}
		});
		final int before = game.game.getItems().size();
		final CUnit image = CIllusions.create(game.game, hero, 0, 1000, 1100, 0, 0, 1, 2, War3ID.fromString("BIil"));
		assertTrue(image.isIllusion());
		for (final CItem item : game.game.getItems()) {
			assertTrue(item.getContainedUnit() != null, item.getTypeId() + " lies");
		}
		assertEquals(before + 6, game.game.getItems().size());
		game.close();
	}

	@Test
	void anItemRemovedInItsDropIsNotPutDownAgain() throws IOException {
		final ContinuedGame game = begun();
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		final CItem ring = given(game, hero, "xi01");
		this.story.in("DROP", (now, item) -> now.call("RemoveItem", item));
		game.call("SetItemPosition", ring, 1500f, 1500f);
		final List<CItem> found = new ArrayList<>();
		game.game.getWorldCollision().enumItemsInRect(game.game.getEntireMapBounds(), item -> !found.add(item));
		assertTrue(found.isEmpty());
		assertTrue(ring.isRemoved());
		game.close();
	}

	/** The order a script gives in the event the last one ends with is the one the unit goes on with. */
	@Test
	void anOrderFromTheEventOfADropHolds() throws IOException {
		final StringBuilder lost = new StringBuilder();
		for (final String way : new String[] { "point", "unit", "shop DROP", "shop PAWN", "feet" }) {
			final ContinuedGame game = begun();
			final CUnit hero = game.place("Xh01", 0, 1000, 1000);
			final CUnit other = game.place("Xh01", 0, 1100, 1000);
			final CUnit bare = game.place("Xh03", 0, 1000, 1100);
			final CUnit shop = game.place("x0p1", PASSIVE, 1000, 800);
			final CItem ring = given(game, hero, "xi01");
			game.playTo(4);
			this.story.in(way.endsWith("PAWN") ? "PAWN" : "DROP",
					(now, item) -> assertTrue(flag(now.call("IssuePointOrderById", hero, OrderIds.move, 1700f, 1500f))));
			if (way.equals("point")) {
				game.call("UnitDropItemPoint", hero, ring, 1050f, 1050f);
			}
			else {
				game.call("UnitDropItemTarget", hero, ring, way.equals("unit") ? other : way.equals("feet") ? bare : shop);
			}
			game.playTo(100);
			if (hero.distance(1700, 1500) > 100) {
				lost.append(way).append(' ');
			}
			assertTrue((ring.getContainedUnit() == null) != way.equals("unit"), way);
			game.close();
		}
		assertEquals("", lost.toString());
	}

	/** What is left of a stack when the hero goes lies where it was, and an item that went into it whole is gone. */
	@Test
	void anItemThatStacksOnAHeroRemovedInTheEventGoesNowhereElse() throws IOException {
		for (final int charges : new int[] { 2, 3 }) {
			final ContinuedGame game = begun();
			final CUnit hero = game.place("Xh01", 0, 1000, 1000);
			final CItem stack = given(game, hero, "xi03");
			game.call("SetItemCharges", stack, charges - 1);
			final CItem item = item(game, "xi03");
			this.story.in("STACK", (now, stacked) -> now.call("RemoveUnit", hero));
			game.call("UnitAddItem", hero, item);
			assertTrue(stack.isRemoved());
			assertNull(item.getContainedUnit());
			assertEquals(charges == 2, item.isRemoved());
			assertNull(ItemsInTheirEventsTest.fault(game, false));
			game.close();
		}
	}

	@Test
	void anItemMovedWhileTheInventoryEmptiesIsDroppedToo() throws IOException {
		for (final String way : new String[] { "form", "ability", "RemoveUnit" }) {
			final ContinuedGame game = begun();
			final CUnit hero = game.place("Xh01", 0, 1000, 1000);
			final List<CItem> items = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				items.add(given(game, hero, "xi01"));
			}
			final CItem last = items.get(3);
			final CAbilityInventory inventory = hero.getInventoryData();
			this.story.in("DROP", (now, item) -> {
				if (item == items.get(1)) {
					inventory.moveItemToSlot(last, 0);
				}
			});
			this.story.times = 2;
			if (way.equals("form")) {
				hero.setTypeId(game.game, War3ID.fromString("Xh03"), false);
			}
			else if (way.equals("ability")) {
				game.call("UnitRemoveAbility", hero, War3ID.fromString("AInv").getValue());
			}
			else {
				game.call("RemoveUnit", hero);
			}
			for (final CItem item : items) {
				assertNull(item.getContainedUnit(), way);
				assertEquals(way.equals("RemoveUnit"), item.isRemoved());
			}
			game.close();
		}
	}

	@Test
	void aFormThatChangesInTheDropsOfALostInventoryCountsBonusesOnce() throws IOException {
		for (final String form : new String[] { "Xh01", "Xh02", "Xh03" }) {
			final ContinuedGame game = begun();
			final CUnit hero = game.place("Xh01", 0, 1000, 1000);
			given(game, hero, "xi01");
			given(game, hero, "xi01");
			this.story.in("DROP", (now, item) -> hero.setTypeId(now.game, War3ID.fromString(form), false));
			game.call("UnitRemoveAbility", hero, War3ID.fromString("AInv").getValue());
			assertNull(ItemsInTheirEventsTest.fault(game, false), form);
			game.close();
		}
	}

	private static final String[] ITEM_EVENTS = { "DROP", "PICKUP", "USE", "STACK", "PAWN" };

	/** Says of every item event what a script can read there, and of every item in the middle of the map its name, in turn. */
	private static class Read extends ItemsInTheirEventsTest.Bag {
		private final boolean lua;
		private final List<CWidget> met = new ArrayList<>();
		private final List<String> heard = new ArrayList<>();
		private BiConsumer<ContinuedGame, String> act = (game, what) -> {
		};

		Read(final boolean lua) {
			this.lua = lua;
		}

		@Override
		String script() {
			final StringBuilder script = new StringBuilder(String.join("\n", "type rect extends agent",
					"type filterfunc extends boolexpr", "native Filter takes code c returns filterfunc",
					"native Rect takes real x, real y, real xx, real yy returns rect",
					"native EnumItemsInRect takes rect r, boolexpr f, code c returns nothing",
					"native GetEnumItem takes nothing returns item", "native GetFilterItem takes nothing returns item",
					"native GetItemTypeId takes item i returns integer", "native GetItemCharges takes item i returns integer",
					"native SetItemVisible takes item i, boolean b returns nothing",
					"native ExecuteFunc takes string s returns nothing", "")).append(natives());
			if (this.lua) {
				return script.append("function main takes nothing returns nothing\nendfunction\n").toString();
			}
			script.append(String.join("\n", "function Filtered takes nothing returns boolean",
					"call Say(\"filter \" + I2S(GetHandleId(GetFilterItem())))", "return true", "endfunction",
					"function Found takes nothing returns nothing",
					"call Say(\"enum \" + I2S(GetHandleId(GetEnumItem())))", "endfunction",
					"function Search takes nothing returns nothing",
					"call EnumItemsInRect(Rect(800.0, 800.0, 1300.0, 1300.0), Filter(function Filtered), function Found)",
					"endfunction", "function Heard takes nothing returns nothing",
					"call Say(\"heard \" + I2S(GetHandleId(GetTriggerEventId())) + \" \" + I2S(GetHandleId(GetTriggerUnit())) + \" \" + I2S(GetHandleId(GetManipulatedItem())) + \" \" + I2S(GetItemTypeId(GetManipulatedItem())) + \" \" + I2S(GetItemCharges(GetManipulatedItem())))",
					"endfunction", "function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call TriggerAddAction(t, function Heard)", ""));
			for (final String event : ITEM_EVENTS) {
				script.append("call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(").append(id(event))
						.append("), null)\n");
			}
			return script.append("set t = null\nendfunction\n").toString();
		}

		private String natives() {
			final String all = super.script();
			return all.substring(0, all.indexOf("function "));
		}

		private static int id(final String event) {
			return event(event).getEventId();
		}

		private static JassGameEventsWar3 event(final String event) {
			return JassGameEventsWar3.valueOf("EVENT_PLAYER_UNIT_" + event + "_ITEM");
		}

		String chunk() {
			final StringBuilder chunk = new StringBuilder(String.join("\n", "function Filtered()",
					"Say('filter ' .. GetHandleId(GetFilterItem())) return true end",
					"function Found() Say('enum ' .. GetHandleId(GetEnumItem())) end",
					"function Search() EnumItemsInRect(Rect(800.0, 800.0, 1300.0, 1300.0), Filter(Filtered), Found) end",
					"local t = CreateTrigger()", "TriggerAddAction(t, function()",
					"local item = GetManipulatedItem()",
					"Say('heard ' .. GetHandleId(GetTriggerEventId()) .. ' ' .. GetHandleId(GetTriggerUnit()) .. ' ' .. GetHandleId(item) .. ' ' .. GetItemTypeId(item) .. ' ' .. GetItemCharges(item))",
					"end)", ""));
			for (final String event : ITEM_EVENTS) {
				chunk.append("TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(").append(id(event))
						.append("), nil)\n");
			}
			return chunk.toString();
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			// The items in the order they were met: Lua keeps the numbers of handles from being used again for longer.
			final String[] words = what.split(" ");
			final int at = words[0].equals("heard") ? 3 : 1;
			final CWidget item = game.game.getWidget(Integer.parseInt(words[at]));
			if (!this.met.contains(item)) {
				this.met.add(item);
			}
			words[at] = "item " + this.met.indexOf(item);
			this.heard.add(String.join(" ", words));
			this.act.accept(game, what);
		}
	}

	private static final LuaEnvironment.Host SILENT = new LuaEnvironment.Host() {
		@Override
		public LuaRandomSource random() {
			return () -> 4;
		}

		@Override
		public void print(final String text) {
		}

		@Override
		public double gameSeconds() {
			return 0;
		}

		@Override
		public long startTimeSeconds() {
			return 1_000_000;
		}
	};

	private static void search(final ContinuedGame game) {
		final GlobalScope scope = game.game.getGlobalScope();
		scope.runThreadUntilCompletion(
				scope.createThread(scope.getUserFunctionInstructionPtr("Search"), TriggerExecutionScope.EMPTY));
	}

	/** @return what a script in the language hears and finds while items are removed, given, moved and made there */
	private static List<String> read(final boolean inLua) throws IOException {
		final Read story = new Read(inLua);
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(2);
		final GlobalScope scope = game.game.getGlobalScope();
		final LuaEnvironment lua = inLua ? new LuaEnvironment(scope, SILENT) : null;
		if (inLua) {
			lua.runNow(lua.loadChunk(story.chunk().getBytes(StandardCharsets.UTF_8), "map"));
		}
		final Runnable search = inLua
				? () -> lua.runNow(lua.loadChunk("Search()".getBytes(StandardCharsets.UTF_8), "search"))
				: () -> search(game);
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		final CUnit other = game.place("Xh01", 0, 1050, 1000);
		final CUnit shop = game.place("x0p1", PASSIVE, 1000, 750);
		given(game, hero, "xi01");
		final CItem charged = given(game, hero, "xi03");
		given(game, hero, "xi03");
		hero.setLife(game.game, 50);
		assertTrue(flag(game.call("UnitUseItem", hero, charged)));
		game.call("UnitAddItem", other, charged);
		game.call("UnitDropItemTarget", hero, hero.getInventoryData().getItemInSlot(0), shop);
		game.playTo(40);
		final List<CItem> lying = new ArrayList<>();
		for (int i = 0; i < 12; i++) {
			lying.add(game.game.createItem(War3ID.fromString("xi01"), 900 + (30 * i), 1000));
		}
		final int[] times = new int[1];
		final int[] depth = new int[1];
		story.act = (now, what) -> {
			if (!what.startsWith("enum") && !what.startsWith("filter")) {
				return;
			}
			final int time = times[0]++;
			if (time == 1) {
				now.call("RemoveItem", now.game.getWidget(Integer.parseInt(what.substring(what.indexOf(' ') + 1))));
				now.call("RemoveItem", lying.get(11));
			}
			else if (time == 4) {
				now.call("UnitAddItem", hero, lying.get(10));
				now.call("SetItemPosition", lying.get(9), 1900f, 1900f);
				now.call("SetItemVisible", lying.get(8), false);
				lying.add(now.game.createItem(War3ID.fromString("xi01"), 1010, 1010));
			}
			else if ((time == 7) && (depth[0]++ == 0)) {
				search.run();
			}
			else if (time == 12) {
				now.call("UnitRemoveItem", hero, lying.get(10));
			}
		};
		search.run();
		search.run();
		game.call("SetItemVisible", lying.get(8), true);
		assertNull(ItemsInTheirEventsTest.fault(game, false));
		if (inLua) {
			lua.close();
		}
		game.close();
		return story.heard;
	}

	@Test
	void bothScriptLanguagesHearAndFindTheSame() throws IOException {
		final List<String> jass = read(false);
		assertEquals(String.join("\n", jass), String.join("\n", read(true)));
		for (final String event : ITEM_EVENTS) {
			assertTrue(jass.stream().anyMatch(what -> what.contains("heard " + Read.event(event).getHandleId() + " ")), event + " " + jass);
		}
	}

	/** The items of an area come in one order on both sides of a save, whatever was moved, made and taken before it. */
	@Test
	void itemsAreFoundInTheSameOrderFromASave() throws IOException {
		assertEquals("", ContinuedGame.differences(new Read(false) {
			@Override
			void before(final int step, final ContinuedGame game) {
				if (step == 1) {
					game.place("Xh01", 0, 1000, 1000);
					for (int i = 0; i < 40; i++) {
						item(game, "xi01");
					}
				}
				if (step < 3) {
					return;
				}
				final Random random = new Random(step);
				for (int i = 0; i < 6; i++) {
					final CItem item = game.game.getItems().get(random.nextInt(game.game.getItems().size()));
					switch (random.nextInt(5)) {
					case 0:
						game.call("UnitAddItem", game.unit("Xh01", 0, 0), item);
						break;
					case 1:
						game.call("RemoveItem", item);
						item(game, "xi03");
						break;
					case 2:
						game.call("SetItemVisible", item, random.nextBoolean());
						break;
					default:
						game.call("SetItemPosition", item, 700f + random.nextInt(700), 700f + random.nextInt(700));
						break;
					}
				}
				search(game);
			}
		}, 3, 40, 4, 50));
	}

	private static int buy(final ContinuedGame game, final CUnit shop, final int player, final String type) {
		final int gold = game.game.getPlayer(player).getGold();
		game.call("IssueNeutralImmediateOrderById", game.game.getPlayer(player), shop, War3ID.fromString(type).getValue());
		return gold - game.game.getPlayer(player).getGold();
	}

	private static int stock(final ContinuedGame game, final CUnit shop) {
		return game.game.getItemStock(shop, true).getStock(War3ID.fromString("xi01"));
	}

	@Test
	void aShopSellsWhatItHasAndTheRestocksComeInTime() throws IOException {
		final ContinuedGame game = new ContinuedGame(new ShopsInTheirEventsTest.Market());
		game.playTo(2);
		final CUnit shop = game.place("x0s1", PASSIVE, 1200, 1200);
		final List<CUnit> buyers = new ArrayList<>();
		for (int i = 0; i < 2; i++) {
			game.game.getPlayer(i).setGold(10000);
			game.game.getPlayer(i).setLumber(10000);
			buyers.add(ShopsInTheirEventsTest.put(game, "Xh01", i, 900 + (600 * i), 1200));
		}
		final int item = War3ID.fromString("xi01").getValue();
		game.playTo(130);
		game.call("AddItemToStock", shop, item, 1, 3);
		// The last one for two in one step: the first pays and has it.
		assertEquals(100, buy(game, shop, 0, "xi01"));
		assertEquals(0, buy(game, shop, 1, "xi01"));
		assertEquals(0, stock(game, shop));
		assertEquals("xi01", buyers.get(0).getInventoryData().getItemInSlot(0).getTypeId().toString());
		assertNull(buyers.get(1).getInventoryData().getItemInSlot(0));
		final List<Integer> restocked = new ArrayList<>();
		int before = 0;
		for (int step = 131; step < 530; step++) {
			game.playTo(step);
			if (stock(game, shop) != before) {
				before = stock(game, shop);
				restocked.add(step);
			}
		}
		assertEquals(3, before);
		assertEquals(3, restocked.size());
		assertEquals(100, restocked.get(1) - restocked.get(0));
		assertEquals(100, restocked.get(2) - restocked.get(1));
		// Counts as far as a script may go, and types there are none of.
		for (final int[] count : new int[][] { { -1, 3, -1 }, { Integer.MIN_VALUE, 3, Integer.MIN_VALUE }, { 5, 3, 3 }, { 5, -1, -1 },
				{ Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE } }) {
			game.call("AddItemToStock", shop, item, count[0], count[1]);
			assertEquals(count[2], stock(game, shop));
			assertEquals(count[2] > 0 ? 100 : 0, buy(game, shop, 1, "xi01"));
		}
		game.call("AddItemToStock", shop, War3ID.fromString("zzzz").getValue(), 3, 3);
		assertEquals(0, buy(game, shop, 1, "zzzz"));
		game.call("RemoveItemFromStock", shop, War3ID.fromString("zzzz").getValue());
		game.playTo(600);
		game.close();
	}
}
