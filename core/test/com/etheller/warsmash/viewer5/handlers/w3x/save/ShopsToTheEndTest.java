package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.commandbuttons.CommandCardActivationReceiverPreviewCallback;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellItems;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.paladin.CAbilityDivineShield;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

/** Shops, camps and taverns whose buyers, goods and own existence change at every moment. */
class ShopsToTheEndTest {
	private static final int PASSIVE = 15;
	/** The shop looks for its first buyers two seconds after it was made. */
	private static final int OPEN = 45;
	private static final String SOLD = "271";
	private static final String DROPPED = "48";
	private static final String ORDERED = "38";
	private static final String[] GOODS = { "xs01", "x0h1", "xs02", "xs03", "x0h2", "xs01", "Xh05" };

	private static class Shop extends ContinuedGame.Story {
		private final String event;
		private final String act;

		private Shop() {
			this(SOLD, "DoNothing()");
		}

		private Shop(final String event, final String act) {
			this.event = event;
			this.act = act;
		}

		@Override
		String units() {
			final String fighter = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nHP=5000\nlumbercost=10\nstockMax=2\nstockRegen=";
			final String hero = fighter.replace("stockMax=2", "stockMax=1") + "3\nSTR=22\nAGI=13\nINT=17"
					+ "\nSTRplus=2\nAGIplus=1.5\nINTplus=1.7\nPrimary=STR\nmanaN=100\nPropernames=First\nnameCount=1"
					+ "\nabilList=AInv\n";
			final String shop = "\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure"
					+ "\npathTex=own4\nHP=1500\nabilList=Aneu,";
			return "[Xh01]" + hero + "[Xh05]" + hero + "[x0h1]" + fighter + "4\nstockStart=0\n[x0h2]" + fighter
					+ "4\nstockStart=1\nstockInitial=1\n[x0s1]" + shop + "Apit\nSellitems=xs01,xs02,xs03,xs01\nSellunits=x0h1,x0h2,Xh05\n"
					+ "[x0s2]" + shop + "Asud\nSellunits=x0h2\n[x0s4]" + shop + "Asud\nSellunits=x0h1\n[x0b9]" + shop + "\n[x0s5]"
					+ shop.replace("own4", "yard12") + "Asud\nSellunits=x0h1\n";
		}

		@Override
		String items() {
			final String common = "\nHP=75\ndroppable=1\nsellable=1\npawnable=1\nLevel=1\nstockMax=3\nstockRegen=2\n";
			return "[xs01]" + common + "goldcost=100\nlumbercost=5\nabilList=AIde\nclass=Permanent\n[xs02]" + common
					+ "goldcost=50\nlumbercost=5\nabilList=AIhe\nusable=1\nuses=1\nstackMax=3\nperishable=1\nstockStart=1\n"
					+ "stockInitial=1\n[xs03]" + common
					+ "goldcost=70\nabilList=AIxm\nusable=1\npowerup=1\nuses=1\nperishable=1\n[xs09]" + common
					+ "goldcost=10\nabilList=AIde\n";
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String misc() {
			return "EnableItemStacking=1\nItemStacking=1\nPawnItemRate=0.5\nPawnItemRange=300\nItemSaleAggroRange=600\n"
					+ "UnitSaleAggroRange=600\nFoodCeiling=100\n";
		}

		@Override
		String abilities() {
			return String.join("\n", "[Aneu]", "code=Aneu", "levels=1", "DataA1=600", "DataB1=1", "DataC1=1", "DataD1=1",
					"[Apit]", "code=Apit", "levels=1", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=0",
					"DataC1=1", "DataD1=1", "DataE1=1", "[AIhe]", "code=AIhe", "levels=1", "DataA1=150", "Cool1=1.2",
					"[AIde]", "code=AIde", "levels=1", "DataA1=4", "[AIxm]", "code=AIxm", "levels=1", "DataA1=1",
					"DataB1=1", "DataC1=1", "");
		}

		@Override
		String script() {
			return String.join("\n", "native RemoveUnit takes unit u returns nothing",
					"native UnitRemoveAbility takes unit u, integer a returns boolean",
					"native KillUnit takes unit u returns nothing",
					"native SetPlayerTechMaxAllowed takes player p, integer t, integer m returns nothing",
					"native GetBuyingUnit takes nothing returns unit",
					"native FirstOfGroup takes group g returns unit", "native CreateGroup takes nothing returns group",
					"native GroupEnumUnitsOfPlayer takes group g, player p, boolexpr f returns nothing",
					"function DoNothing takes nothing returns nothing", "endfunction",
					"function First takes integer p returns unit", "local group g = CreateGroup()",
					"call GroupEnumUnitsOfPlayer(g, Player(p), null)", "return FirstOfGroup(g)", "endfunction",
					"function Other takes nothing returns unit", "return First(1)", "endfunction",
					"native GetUnitTypeId takes unit u returns integer",
					"native GroupRemoveUnit takes group g, unit u returns nothing",
					"function Needed takes nothing returns unit", "local group g = CreateGroup()", "local unit u",
					"call GroupEnumUnitsOfPlayer(g, Player(0), null)", "loop", "set u = FirstOfGroup(g)",
					"exitwhen GetUnitTypeId(u) == 'x0b9'", "call GroupRemoveUnit(g, u)", "endloop", "return u", "endfunction",
					"function Act takes nothing returns nothing", "call " + this.act, "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call TriggerRegisterPlayerUnitEvent(t, Player(15), ConvertPlayerUnitEvent(" + this.event + "), null)",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(" + this.event + "), null)",
					"call TriggerAddAction(t, function Act)", "call HearAllUnits()", "endfunction", "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0s1", PASSIVE, 1000, 1000);
				for (int player = 0; player < 2; player++) {
					game.game.getPlayer(player).setGold(3000);
					game.game.getPlayer(player).setLumber(300);
					game.game.getPlayer(player).setUnitFoodMade(game.place("x0b9", player, 300 + (3000 * player), 300), 90);
					game.place("Xh01", player, 1200, 900 + (200 * player));
				}
			}
		}
	}

	/** Two heroes buy, pawn, walk away and come back until the shop dies. */
	private static final class Trade extends Shop {
		@Override
		void before(final int step, final ContinuedGame game) {
			super.before(step, game);
			if ((step < 30) || (step > 170)) {
				return;
			}
			final CUnit shop = game.unit("x0s1", PASSIVE, 0);
			final CUnit hero = game.unit("Xh01", 0, 0);
			if ((step % 4) == 0) {
				buy(game, 0, shop, GOODS[(step / 4) % GOODS.length]);
				buy(game, 1, shop, GOODS[(step / 4) % GOODS.length]);
			}
			if (((step % 25) == 20) && (hero.getInventoryData().getItemInSlot(0) != null)) {
				hand(game, hero, hero.getInventoryData().getItemInSlot(0), shop);
			}
			if ((step == 100) || (step == 130)) {
				game.order(hero, "CAbilityMove", OrderIds.move, step == 100 ? 1900 : 1200, 900, false);
			}
			if (step == 170) {
				shop.kill(game.game);
			}
		}
	}

	private static void buy(final ContinuedGame game, final int player, final CUnit shop, final String what) {
		final War3ID type = War3ID.fromString(what);
		for (final CAbility ability : shop.getAbilities()) {
			if (((ability instanceof CAbilitySellItems) && ((CAbilitySellItems) ability).getItemsSold().contains(type))
					|| ((ability instanceof CAbilitySellUnits)
							&& ((CAbilitySellUnits) ability).getUnitsSold().contains(type))) {
				game.command(player, orders -> orders.issueImmediateOrder(shop.getHandleId(), ability.getHandleId(),
						type.getValue(), false));
				return;
			}
		}
		throw new IllegalStateException("no " + what + " for sale");
	}

	private static void hand(final ContinuedGame game, final CUnit from, final CItem item, final CUnit to) {
		game.command(from.getPlayerIndex(),
				orders -> orders.issueDropItemAtTargetOrder(from.getHandleId(), from.getInventoryData().getHandleId(),
						OrderIds.dropitem, item.getHandleId(), to.getHandleId(), false));
	}

	private static Object[] rings(final CAbilityNeutralBuilding building) {
		return (Object[]) TestObjects.get(building, "selectedPlayerUnitFx");
	}

	/** A tavern whose hero is not there yet and asks for a building the buyer does not have. */
	private static final class LateTavern extends Shop {
		@Override
		String items() {
			return super.items()
					+ "[xs08]\nHP=75\nstockMax=1\nstockStart=60\nstockRegen=5\nabilList=AIde\nRequires=x0s2\n";
		}

		@Override
		String abilities() {
			return super.abilities() + "[AHds]\ncode=AHds\nlevels=1\nCool1=35\nDur1=15\nCost1=25\nBuffID1=BHds\n";
		}

		@Override
		String units() {
			return super.units() + "[x0h9]\n" + OldSaveWorld.FIGHTER + "\nstockMax=1\nstockStart=60\nstockRegen=5\n"
					+ "Requires=x0s2\n[x0s9]\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\ntargType=structure"
					+ "\nHP=1500\nabilList=Aneu,Asud,Apit\nSellunits=x0h9\nMakeitems=xs08\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			super.before(step, game);
			if (step == 1) {
				game.place("x0s9", PASSIVE, -1000, -1000);
			}
		}
	}

	private static float shownCooldown(final ContinuedGame game, final CAbility ability, final CUnit unit,
			final int orderId) {
		final CommandCardActivationReceiverPreviewCallback preview = new CommandCardActivationReceiverPreviewCallback()
				.setup(game.game.getUnitData(), game.game.getUpgradeData(), null);
		ability.checkCanUse(game.game, unit, 0, orderId, false, preview.reset());
		return preview.getCooldownRemaining();
	}

	@Test
	void aButtonThatCannotBeUsedStillShowsTheStockComing() throws IOException {
		final ContinuedGame game = new ContinuedGame(new LateTavern());
		game.playTo(OPEN);
		final CUnit tavern = game.unit("x0s9", PASSIVE, 0);
		int checked = 0;
		for (final CAbility ability : tavern.getAbilities()) {
			if (ability instanceof CAbilitySellUnits) {
				assertTrue(shownCooldown(game, ability, tavern, War3ID.fromString("x0h9").getValue()) > 0);
				checked++;
			}
		}
		assertEquals(1, checked);
		for (final CAbility ability : tavern.getAbilities()) {
			if (ability instanceof CAbilitySellItems) {
				assertTrue(shownCooldown(game, ability, tavern, War3ID.fromString("xs08").getValue()) > 0);
				checked++;
			}
		}
		assertEquals(2, checked);
		game.close();
	}

	@Test
	void aSpellThatIsSwitchedOffStillShowsItsCooldown() throws IOException {
		final ContinuedGame game = new ContinuedGame(new LateTavern());
		game.playTo(OPEN);
		final CUnit hero = game.unit("Xh01", 0, 0);
		final CAbilityDivineShield spell = new CAbilityDivineShield(987654, War3ID.fromString("AHds"));
		hero.beginCooldown(game.game, spell.getCooldownKey(), 35);
		spell.setDisabled(true, CAbilityDisableType.ABILITYINTERNAL);
		assertTrue(shownCooldown(game, spell, hero, OrderIds.divineshield) > 0);
		// The same spell as the game data make it, which is another class of ability.
		final CAbility data = game.game.getAbilityData().createAbility(War3ID.fromString("AHds"),
				game.game.getHandleIdAllocator().createId());
		hero.add(game.game, data);
		hero.beginCooldown(game.game, War3ID.fromString("AHds"), 35);
		data.setDisabled(true, CAbilityDisableType.ABILITYINTERNAL);
		assertTrue(shownCooldown(game, data, hero, OrderIds.divineshield) > 0);
		game.close();
	}

	@Test
	void anItemWhoseBuyerIsGoneLiesWhereItWasMade() throws IOException {
		for (final String act : new String[] { "RemoveUnit(GetBuyingUnit())", "UnitRemoveAbility(GetBuyingUnit(), 'AInv')" }) {
			final ContinuedGame game = new ContinuedGame(new Shop(SOLD, act) {
				@Override
				void before(final int step, final ContinuedGame played) {
					super.before(step, played);
					if (step == OPEN) {
						buy(played, 0, played.unit("x0s1", PASSIVE, 0), "xs01");
					}
				}
			});
			game.playTo(OPEN + 5);
			assertEquals(2900, game.game.getPlayer(0).getGold(), act);
			assertEquals(1, game.game.getItems().size(), act);
			assertNull(game.item(0).getContainedUnit(), act);
			assertFalse(game.item(0).isHidden() || game.item(0).isDead(), act);
			game.close();
		}
	}

	@Test
	void aHeroWithNoRoomIsNotSoldAnItemThatWouldLie() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Shop(SOLD, "DoNothing()") {
			@Override
			void before(final int step, final ContinuedGame played) {
				super.before(step, played);
				if (step == 2) {
					final CUnit hero = played.unit("Xh01", 0, 0);
					for (int i = 0; i < 6; i++) {
						hero.getInventoryData().giveItem(played.game, hero,
								played.game.createItem(War3ID.fromString("xs01"), hero.getX(), hero.getY()), false);
					}
				}
				if (step == OPEN) {
					buy(played, 0, played.unit("x0s1", PASSIVE, 0), "xs01");
				}
			}
		});
		game.playTo(OPEN + 5);
		assertEquals(3000, game.game.getPlayer(0).getGold());
		assertEquals(6, game.game.getItems().size());
		game.close();
	}

	@Test
	void anItemHandedToAHeroThatLosesItsInventoryStays() throws IOException {
		for (final String act : new String[] { "RemoveUnit(Other())", "UnitRemoveAbility(Other(), 'AInv')" }) {
			final ContinuedGame game = new ContinuedGame(new Shop(DROPPED, act) {
				@Override
				void before(final int step, final ContinuedGame played) {
					super.before(step, played);
					if (step == 2) {
						final CUnit hero = played.unit("Xh01", 0, 0);
						hero.getInventoryData().giveItem(played.game, hero,
								played.game.createItem(War3ID.fromString("xs01"), 1100, 900), false);
						played.game.getPlayer(0).setAlliance(1, CAllianceType.PASSIVE, true);
						played.game.getPlayer(1).setAlliance(0, CAllianceType.PASSIVE, true);
						// The first unit of the other player is its hero.
						played.game.removeUnit(played.unit("x0b9", 1, 0));
					}
					if (step == 5) {
						hand(played, played.unit("Xh01", 0, 0), played.item(0), played.unit("Xh01", 1, 0));
					}
				}
			});
			game.playTo(60);
			assertNull(game.item(0).getContainedUnit(), act);
			assertFalse(game.item(0).isHidden(), act);
			game.close();
		}
	}

	@Test
	void theBuyersOfAShopThatEndsAreLetGo() throws IOException {
		for (final String end : new String[] { "kill", "remove", "ability" }) {
			final ContinuedGame game = new ContinuedGame(new Shop());
			game.playTo(OPEN);
			final CUnit shop = game.unit("x0s1", PASSIVE, 0);
			final CAbilityNeutralBuilding building = shop.getNeutralBuildingData();
			assertNotNull(rings(building)[0]);
			assertNotNull(rings(building)[1]);
			if (end.equals("kill")) {
				shop.kill(game.game);
			}
			else if (end.equals("remove")) {
				game.game.removeUnit(shop);
			}
			else {
				shop.remove(game.game, building);
			}
			game.playTo(OPEN + 1);
			for (int player = 0; player < 2; player++) {
				assertNull(rings(building)[player], end);
				assertNull(building.getPatron(player), end);
			}
			game.close();
		}
	}

	@Test
	void aBuyerThatChangedHandsIsLetGo() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Shop());
		game.playTo(OPEN);
		final CAbilityNeutralBuilding building = game.unit("x0s1", PASSIVE, 0).getNeutralBuildingData();
		final CUnit lost = building.getPatron(0);
		final CUnit second = game.place("Xh01", 0, 1300, 1000);
		lost.changeOwner(game.game, 1, true);
		game.playTo(OPEN + 45);
		assertSame(second, building.getPatron(0));
		game.close();
	}

	@Test
	void aShopOfAnotherTypeHasTheStockOfThatType() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Shop());
		game.playTo(5);
		final CUnit camp = game.place("x0s2", PASSIVE, 2000, 2000);
		game.playTo(10);
		camp.setTypeId(game.game, War3ID.fromString("x0s4"), true);
		int stocks = 0;
		for (final CAbility ability : camp.getAbilities()) {
			if (ability instanceof CAbilitySellUnits) {
				stocks++;
			}
		}
		assertEquals(1, stocks);
		final CAbilitySellUnits stock = game.game.getUnitStock(camp, false);
		assertEquals("[x0h1]", stock.getUnitsSold().toString());
		assertEquals(2, stock.getStock(War3ID.fromString("x0h1")));
		game.close();
	}

	@Test
	void theSlotsOfAllShopsCountForThoseMadeInTheSameStep() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Shop() {
			@Override
			void before(final int step, final ContinuedGame played) {
				super.before(step, played);
				if (step == 1) {
					played.game.setAllItemTypeSlots(3);
				}
			}
		});
		game.playTo(5);
		final CAbilitySellItems stock = game.game.getItemStock(game.unit("x0s1", PASSIVE, 0), false);
		stock.addToStock(game.game, War3ID.fromString("xs09"), 1, 1);
		assertEquals(3, stock.getItemsSold().size());
		game.close();
	}

	@Test
	void goodsOfAScriptDoNotKeepTheShopsOwnOut() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Shop());
		game.playTo(5);
		final CUnit shop = game.unit("x0s1", PASSIVE, 0);
		final CAbilitySellItems items = game.game.getItemStock(shop, false);
		final Map<?, ?> stock = (Map<?, ?>) TestObjects.get(items, "itemToSellState");
		// As a change of the technology of its player does while the shop is built, and a script right after it.
		stock.clear();
		items.addToStock(game.game, War3ID.fromString("xs09"), 1, 1);
		items.onAdd(game.game, shop);
		assertEquals(4, stock.size());
		assertEquals(1, items.getStock(War3ID.fromString("xs09")));
		game.close();
	}

	@Test
	void aStockThatIsSwitchedOffForAWhileIsKept() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Shop() {
			@Override
			void before(final int step, final ContinuedGame played) {
				super.before(step, played);
				if (step == OPEN) {
					final CUnit shop = played.unit("x0s1", PASSIVE, 0);
					buy(played, 0, shop, "xs01");
					buy(played, 0, shop, "x0h1");
				}
			}
		});
		game.playTo(OPEN + 1);
		final CUnit shop = game.unit("x0s1", PASSIVE, 0);
		final CAbilitySellItems items = game.game.getItemStock(shop, false);
		final CAbilitySellUnits units = game.game.getUnitStock(shop, false);
		for (final CAbility ability : new CAbility[] { items, units }) {
			ability.setDisabled(true, CAbilityDisableType.TRIGGER);
		}
		// As a change of the technology of its player does.
		shop.checkDisabledAbilities(game.game, true);
		for (final CAbility ability : new CAbility[] { items, units }) {
			ability.setDisabled(false, CAbilityDisableType.TRIGGER);
		}
		shop.checkDisabledAbilities(game.game, false);
		assertEquals(2, items.getStock(War3ID.fromString("xs01")));
		assertEquals(1, items.getStock(War3ID.fromString("xs02")));
		assertEquals(1, units.getStock(War3ID.fromString("x0h1")));
		game.close();
	}

	@Test
	void theLastPieceGoesToTheFirstWhoAsks() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Shop() {
			@Override
			void before(final int step, final ContinuedGame played) {
				super.before(step, played);
				if (step == OPEN) {
					final CUnit shop = played.unit("x0s1", PASSIVE, 0);
					for (final String what : new String[] { "xs02", "Xh05" }) {
						buy(played, 1, shop, what);
						buy(played, 0, shop, what);
					}
				}
			}
		});
		game.playTo(OPEN + 1);
		final CAbilityInventory first = game.unit("Xh01", 1, 0).getInventoryData();
		assertEquals("xs02", first.getItemInSlot(0).getTypeId().toString());
		assertNull(game.unit("Xh01", 0, 0).getInventoryData().getItemInSlot(0));
		assertNotNull(game.unit("Xh05", 1, 0));
		assertEquals(3000, game.game.getPlayer(0).getGold());
		assertEquals(300, game.game.getPlayer(0).getLumber());
		game.close();
	}

	/** Between the click and the purchase the buyer or its player can no longer have it: nothing is paid or taken. */
	@Test
	void aRefusedPurchaseCostsNothing() throws IOException {
		final Map<String, BiConsumer<ContinuedGame, CUnit>> reasons = new LinkedHashMap<>();
		reasons.put("gold", (game, hero) -> game.game.getPlayer(0).setGold(49));
		reasons.put("lumber", (game, hero) -> game.game.getPlayer(0).setLumber(4));
		reasons.put("dead", (game, hero) -> hero.kill(game.game));
		reasons.put("removed", (game, hero) -> game.game.removeUnit(hero));
		reasons.put("hidden", (game, hero) -> hero.setHidden(true));
		reasons.put("forbidden", (game, hero) -> {
			for (final String what : GOODS) {
				game.game.getPlayer(0).setTechtreeMaxAllowed(War3ID.fromString(what), 0);
			}
		});
		reasons.put("food", (game, hero) -> game.game.getPlayer(0).setUnitFoodMade(game.unit("x0b9", 0, 0), 0));
		reasons.put("full", (game, hero) -> {
			for (int i = 0; i < 6; i++) {
				hero.getInventoryData().giveItem(game.game, hero, game.game.createItem(War3ID.fromString("xs09"), 0, 0),
						false);
			}
		});
		for (final Map.Entry<String, BiConsumer<ContinuedGame, CUnit>> reason : reasons.entrySet()) {
			final String name = reason.getKey();
			final int[] paid = new int[2];
			final ContinuedGame game = new ContinuedGame(new Shop() {
				@Override
				void before(final int step, final ContinuedGame played) {
					super.before(step, played);
					if (step == OPEN) {
						final CUnit shop = played.unit("x0s1", PASSIVE, 0);
						if (!name.equals("food")) {
							buy(played, 0, shop, "xs01");
							buy(played, 0, shop, "xs02");
						}
						if (!name.equals("full")) {
							buy(played, 0, shop, "x0h1");
							buy(played, 0, shop, "Xh05");
						}
						reason.getValue().accept(played, played.unit("Xh01", 0, 0));
						paid[0] = played.game.getPlayer(0).getGold();
						paid[1] = played.game.getPlayer(0).getLumber();
					}
				}
			});
			game.playTo(OPEN + 1);
			final CUnit shop = game.unit("x0s1", PASSIVE, 0);
			assertEquals(paid[0], game.game.getPlayer(0).getGold(), name);
			assertEquals(paid[1], game.game.getPlayer(0).getLumber(), name);
			assertEquals(3, game.game.getItemStock(shop, false).getStock(War3ID.fromString("xs01")), name);
			assertEquals(1, game.game.getItemStock(shop, false).getStock(War3ID.fromString("xs02")), name);
			assertEquals(2, game.game.getUnitStock(shop, false).getStock(War3ID.fromString("x0h1")), name);
			assertEquals(1, game.game.getUnitStock(shop, false).getStock(War3ID.fromString("Xh05")), name);
			game.close();
		}
	}

	/** A shop of the first player's own that makes its goods, a transport, a Sorceress and a hero with a requirement. */
	private static class Market extends Shop {
		private Market() {
		}

		private Market(final String event, final String act) {
			super(event, act);
		}

		@Override
		String units() {
			return super.units().replace("[Xh05]", "[Xh05]\nRequires=x0b9").replace("abilList=AInv", "abilList=AInv\ncargoSize=1")
					+ "[x0z1]\n" + OldSaveWorld.FIGHTER.replace("movetp=foot", "movetp=fly")
					+ "\nacquire=0\nmoveHeight=200\nabilList=Acar,Aloa,Adro\n[x006]\n" + OldSaveWorld.FIGHTER
					+ "\nacquire=0\nmanaN=400\nmana0=400\nabilList=Aply\n[x007]\n" + OldSaveWorld.FIGHTER
					+ "\n[x0s6]\nisbldg=1\ndefType=fort\ncollision=72\nsight=900\nnsight=600\ntargType=structure"
					+ "\npathTex=own4\nHP=1500\nabilList=Aneu\nMakeitems=xs01,xs02,xs10\n[x0s7]\nisbldg=1\ndefType=fort"
					+ "\ncollision=72\nsight=900\nnsight=600\ntargType=structure\npathTex=own4\nHP=1500\nabilList=Aneu"
					+ "\nMakeitems=xs03\n";
		}

		@Override
		String items() {
			return super.items() + "[xs10]\nHP=75\nLevel=1\nstockMax=1\nstockRegen=1\ngoldcost=10\nabilList=AIde\nRequires=x0b9\n";
		}

		@Override
		String abilities() {
			final String targets = "targs1=ground,air,friend,enemy,player,neutral,organic,mechanical,vuln\n";
			return super.abilities() + "[Acar]\ncode=Acar\nlevels=1\nDataA1=8\nDur1=0.1\nRng1=150\n" + targets
					+ "[Aloa]\ncode=Aloa\nlevels=1\nRng1=250\n" + targets + "[Adro]\ncode=Adro\nlevels=1\nRng1=250\n"
					+ targets + "[Aply]\ncode=Aply\nlevels=1\nRng1=900\nDur1=3\nHeroDur1=3\nCast1=0.1\nDataA1=9\n"
					+ "DataB1=x007\nDataC1=x007\nDataD1=x007\nDataE1=x007\nBuffID1=Bply\n" + targets;
		}
	}

	private interface Before {
		void step(int step, ContinuedGame game);
	}

	private static ContinuedGame market(final Before before) throws IOException {
		return market(SOLD, "DoNothing()", before);
	}

	private static ContinuedGame market(final String event, final String act, final Before before) throws IOException {
		return new ContinuedGame(new Market(event, act) {
			@Override
			void before(final int step, final ContinuedGame played) {
				super.before(step, played);
				before.step(step, played);
			}
		});
	}

	private static int goods(final ContinuedGame game, final String type) {
		int count = 0;
		for (final CItem item : game.game.getItems()) {
			if (item.getTypeId().toString().equals(type)) {
				count++;
			}
		}
		return count;
	}

	private static int units(final ContinuedGame game, final String type) {
		int count = 0;
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			if (unit.getTypeId().toString().equals(type)) {
				count++;
			}
		}
		return count;
	}

	private static int gold(final ContinuedGame game) {
		return game.game.getPlayer(0).getGold();
	}

	@Test
	void aPolymorphedBuyerPaysForWhatItGets() throws IOException {
		final boolean[] changed = new boolean[1];
		final ContinuedGame game = market((step, played) -> {
			if (step == 1) {
				played.place("x006", 1, 1300, 900);
			}
			if (step == OPEN) {
				played.order(played.unit("x006", 1, 0), "Aply", OrderIds.polymorph,
						played.unit("Xh01", 0, 0).getHandleId(), false);
			}
			if ((step > OPEN) && (step < (OPEN + 60)) && ((step % 10) == 0)) {
				changed[0] |= played.unit("Xh01", 0, 0).isUnitType(CUnitTypeJass.POLYMORPHED);
				buy(played, 0, played.unit("x0s1", PASSIVE, 0), "xs01");
			}
		});
		game.playTo(OPEN + 80);
		assertEquals(true, changed[0]);
		assertEquals(3000 - (100 * goods(game, "xs01")), gold(game));
		game.close();
	}

	/** Bought at each step while the buyer boards: outside it gets the item, inside nothing is paid. */
	@Test
	void aBuyerThatBoardsATransportBuysNothingInside() throws IOException {
		final int[] inside = new int[] { -1, -1 };
		final ContinuedGame game = market((step, played) -> {
			if (step == 1) {
				played.place("x0z1", 0, 1300, 900);
			}
			if (step == OPEN) {
				played.order(played.unit("x0z1", 0, 0), "Aloa", OrderIds.load,
						played.unit("Xh01", 0, 0).getHandleId(), false);
			}
			if ((step >= OPEN) && (step < (OPEN + 30))) {
				if ((inside[0] < 0) && (played.unit("Xh01", 0, 0).getLoadedIn() != null)) {
					inside[0] = goods(played, "xs01");
					inside[1] = gold(played);
				}
				buy(played, 0, played.unit("x0s1", PASSIVE, 0), "xs01");
			}
		});
		game.playTo(OPEN + 35);
		assertEquals(1, game.unit("x0z1", 0, 0).getCargoData().getCargoCount());
		assertEquals(inside[0], goods(game, "xs01"));
		assertEquals(inside[1], gold(game));
		assertEquals(3000 - (100 * inside[0]), gold(game));
		game.close();
	}

	@Test
	void aHeroWhoseRequirementIsLostIsNotHired() throws IOException {
		for (final boolean lost : new boolean[] { false, true }) {
			final ContinuedGame game = market((step, played) -> {
				if (step == 1) {
					played.game.getPlayer(0).addTechtreeUnlocked(played.game, War3ID.fromString("x0b9"));
				}
				if (step == OPEN) {
					buy(played, 0, played.unit("x0s1", PASSIVE, 0), "Xh05");
					if (lost) {
						played.unit("x0b9", 0, 0).kill(played.game);
						// The hero uses no more food than before.
						played.game.getPlayer(0).setFoodCap(90);
					}
				}
			});
			game.playTo(OPEN + 2);
			assertEquals(lost ? 0 : 1, units(game, "Xh05"));
			assertEquals(lost ? 3000 : 2900, gold(game));
			game.close();
		}
	}

	/** What the trigger of the order itself forbids is not sold either. */
	@Test
	void whatTheTriggerOfTheOrderForbidsIsNotSold() throws IOException {
		final String[][] cases = { { "Xh05", "KillUnit(Needed())" }, { "xs01", "SetPlayerTechMaxAllowed(Player(0), 'xs01', 0)" },
				{ "xs10", "KillUnit(Needed())" } };
		for (final String[] one : cases) {
			for (final String act : new String[] { "DoNothing()", one[1] }) {
				final ContinuedGame game = market(ORDERED, act, (step, played) -> {
					if (step == 1) {
						played.place("x0s6", 0, 1200, 1500);
						played.place("Xh01", 0, 1300, 1400);
						played.place("x0b9", 0, 600, 1500);
						played.game.getPlayer(0).addTechtreeUnlocked(played.game, War3ID.fromString("x0b9"));
					}
					if (step == OPEN) {
						buy(played, 0, one[0].equals("xs10") ? played.unit("x0s6", 0, 0) : played.unit("x0s1", PASSIVE, 0),
								one[0]);
						played.game.getPlayer(0).setFoodCap(180);
					}
				});
				game.playTo(OPEN + 2);
				final boolean sold = act.equals("DoNothing()");
				assertEquals(sold ? 1 : 0, units(game, one[0]) + goods(game, one[0]), one[0] + " " + act);
				assertEquals(sold ? (one[0].equals("xs10") ? 2990 : 2900) : 3000, gold(game), one[0] + " " + act);
				game.close();
			}
		}
	}

	@Test
	void theLimitsOfHeroesHoldForOrdersOfTheSameStep() throws IOException {
		for (final String limited : new String[] { "HERO", "Xh05" }) {
			final ContinuedGame game = market((step, played) -> {
				if (step == 1) {
					played.game.getPlayer(0).addTechtreeUnlocked(played.game, War3ID.fromString("x0b9"));
				}
				if (step == OPEN) {
					played.game.getPlayer(0).setTechtreeMaxAllowed(War3ID.fromString(limited),
							played.game.getPlayer(0).getHeroes().size() + 1);
					if (limited.equals("Xh05")) {
						played.game.getPlayer(0).setTechtreeMaxAllowed(War3ID.fromString(limited), 1);
					}
					final CUnit shop = played.unit("x0s1", PASSIVE, 0);
					played.game.getUnitStock(shop, false).addToStock(played.game, War3ID.fromString("Xh05"), 3, 3);
					for (int i = 0; i < 3; i++) {
						buy(played, 0, shop, "Xh05");
					}
				}
			});
			game.playTo(OPEN + 2);
			assertEquals(1, units(game, "Xh05"), limited);
			assertEquals(2900, gold(game), limited);
			assertEquals(2, game.game.getUnitStock(game.unit("x0s1", PASSIVE, 0), false).getStock(War3ID.fromString("Xh05")));
			game.close();
		}
	}

	/**
	 * Measured on 1.29: units hired at a camp in the open appear a step of 64 further out, on both axes, than the ground
	 * the camp stands on asks for: outside the whole picture of its pathing, the border that is walked on too, as units
	 * trained in a building do.
	 */
	@Test
	void unitsHiredAppearOutsideTheBorderOfTheCamp() throws IOException {
		final ContinuedGame game = market((step, played) -> {
			if (step == 1) {
				played.place("x0s5", PASSIVE, 2048, 2048);
				played.place("Xh01", 0, 2048, 2400);
			}
			if (step == OPEN) {
				buy(played, 0, played.unit("x0s5", PASSIVE, 0), "x0h1");
				buy(played, 0, played.unit("x0s5", PASSIVE, 0), "x0h1");
			}
		});
		game.playTo(OPEN + 1);
		final CUnit camp = game.unit("x0s5", PASSIVE, 0);
		assertEquals("2048.0 2048.0", camp.getX() + " " + camp.getY());
		final CUnit first = game.unit("x0h1", 0, 0);
		final CUnit second = game.unit("x0h1", 0, 1);
		assertEquals("-176.0 -208.0", (first.getX() - camp.getX()) + " " + (first.getY() - camp.getY()));
		assertEquals(-208f, second.getY() - camp.getY());
		game.close();
	}

	/** With no free ground around the camp the unit comes out beyond what stands there. */
	@Test
	void aUnitHiredWithNoFreeGroundComesOutWhereItCanStand() throws IOException {
		final ContinuedGame game = market((step, played) -> {
			if (step == 1) {
				for (int x = -2; x <= 2; x++) {
					for (int y = -2; y <= 2; y++) {
						if ((x != 0) || (y != 0)) {
							played.place("x0b9", PASSIVE, 1000 + (x * 128), 1000 + (y * 128));
						}
					}
				}
			}
			if (step == OPEN) {
				buy(played, 0, played.unit("x0s1", PASSIVE, 0), "x0h1");
				buy(played, 0, played.unit("x0s1", PASSIVE, 0), "x0h1");
			}
		});
		game.playTo(OPEN + 3);
		assertEquals(2, units(game, "x0h1"));
		assertEquals(2800, gold(game));
		final CUnit first = game.unit("x0h1", 0, 0);
		final CUnit second = game.unit("x0h1", 0, 1);
		for (final CUnit unit : new CUnit[] { first, second }) {
			assertEquals(true, Math.max(Math.abs(unit.getX() - 1000), Math.abs(unit.getY() - 1000)) > 300,
					unit.getX() + "/" + unit.getY());
			assertEquals(true, game.game.getPathingGrid().isPathable(unit.getX(), unit.getY(), unit.getMovementType(),
					unit.getUnitType().getCollisionSize()));
		}
		assertEquals(true, Math.hypot(first.getX() - second.getX(), first.getY() - second.getY()) > 16);
		game.close();
	}

	private static CAbilitySellItems made(final CUnit shop) {
		return shop.getFirstAbilityOfType(CAbilitySellItems.class);
	}

	/** The goods a player's own shop makes: a stock like others, of the new type after an upgrade, kept when switched off. */
	@Test
	void whatAnOwnShopMakesIsAStockLikeOthers() throws IOException {
		final ContinuedGame game = market((step, played) -> {
			if (step == 1) {
				played.place("x0s6", 0, 1200, 1500);
				played.place("Xh01", 0, 1300, 1400);
			}
			if (step == OPEN) {
				for (final String what : new String[] { "xs01", "xs02", "xs02", "xs10" }) {
					buy(played, 0, played.unit("x0s6", 0, 0), what);
				}
			}
		});
		game.playTo(OPEN + 2);
		final CUnit shop = game.unit("x0s6", 0, 0);
		final CAbilitySellItems stock = made(shop);
		assertEquals(true, stock.isMakeItems());
		assertNull(game.game.getItemStock(shop, false));
		assertEquals(2850, gold(game));
		assertEquals(1, goods(game, "xs01"));
		assertEquals(1, goods(game, "xs02"));
		assertEquals(0, goods(game, "xs10"));
		assertEquals(2, stock.getStock(War3ID.fromString("xs01")));
		stock.setDisabled(true, CAbilityDisableType.TRIGGER);
		shop.checkDisabledAbilities(game.game, true);
		stock.setDisabled(false, CAbilityDisableType.TRIGGER);
		shop.checkDisabledAbilities(game.game, false);
		assertEquals(2, stock.getStock(War3ID.fromString("xs01")));
		shop.setTypeId(game.game, War3ID.fromString("x0s7"), true);
		int stocks = 0;
		for (final CAbility ability : shop.getAbilities()) {
			if (ability instanceof CAbilitySellItems) {
				stocks++;
			}
		}
		assertEquals(1, stocks);
		assertEquals("[xs03]", made(shop).getItemsSold().toString());
		game.close();
	}

	/** A game saved before the shop kept whose its buyers were: the one it had chosen stays and buys. */
	@Test
	void aBuyerChosenInAnOlderSaveIsKept() throws IOException {
		final Shop story = new Shop() {
			@Override
			void before(final int step, final ContinuedGame played) {
				super.before(step, played);
				if (step == (OPEN + 2)) {
					buy(played, 0, played.unit("x0s1", PASSIVE, 0), "xs01");
				}
			}
		};
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(OPEN);
		final CAbilityNeutralBuilding saved = game.unit("x0s1", PASSIVE, 0).getNeutralBuildingData();
		assertNotNull(saved.getPatron(0));
		TestObjects.set(saved, "selectedPlayerUnitOwner", null);
		final ContinuedGame loaded = game.savedAndLoaded();
		game.close();
		final CAbilityNeutralBuilding building = loaded.unit("x0s1", PASSIVE, 0).getNeutralBuildingData();
		final CUnit buyer = loaded.unit("Xh01", 0, 0);
		assertSame(buyer, building.getPatron(0));
		loaded.playTo(OPEN + 45);
		assertSame(buyer, building.getPatron(0));
		assertSame(buyer, loaded.item(0).getContainedUnit());
		assertEquals(2900, gold(loaded));
		buyer.changeOwner(loaded.game, 1, true);
		loaded.playTo(OPEN + 90);
		assertNull(building.getPatron(0));
		loaded.close();
	}

	@Test
	void theSameAfterASaveAtAnyStep() throws IOException {
		assertEquals("", ContinuedGame.differences(new Trade(), 2, 175, 1, 190));
	}
}
