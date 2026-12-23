package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * Two heroes pick up, use, drop, hand over and lose items, while a script does something to them in one of the item
 * events or the hero changes: an item is in one place, and the unit has what the items it holds give, no more.
 */
class ItemsStayInOnePlaceTest {
	private static final int END = 230;
	private static final String DROP = "48";
	private static final String PICK_UP = "49";
	private static final String USE = "50";
	private static final String SPELL_ENDCAST = "276";
	/** What the script does with the item i of the event and its unit u; other is the second hero. */
	private static final String[] ACTS = { "RemoveItem(i)", "SetItemPosition(i, 1500, 1500)", "UnitRemoveItem(u, i)",
			"UnitAddItem(other, i)", "UnitDropItemSlot(u, i, 5)", "MoveAway(u, i)", "SetItemCharges(i, 0)",
			"SetItemVisible(i, false)", "KillUnit(u)", "RemoveUnit(u)", "UnitRemoveItemFromSlot(u, 0)", "DropAll(u)" };
	private static final List<String> ITEM_ABILITIES = List.of("AIhe", "AIab", "AIde", "AIml", "AIat", "AHtb", "AHbz");

	private static class Scene extends ContinuedGame.Story {
		private String event = DROP;
		private String act = "DoNothing()";
		/** The hero becomes this type before that step. */
		private String form;
		private int formStep = -1;

		@Override
		String units() {
			final String hero = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nSTR=22\nAGI=13\nINT=17\nSTRplus=2\nAGIplus=1.5"
					+ "\nINTplus=1.7\nPrimary=STR\nmanaN=100\nPropernames=First\nnameCount=1\nabilList=";
			return "[x001]\n" + OldSaveWorld.FIGHTER + "\nacquire=0\nHP=5000\n[Xh01]" + hero + "AInv\n[Xh02]" + hero
					+ "\n[Xh03]" + hero + "Xinv\n";
		}

		@Override
		String items() {
			final String common = "\nHP=75\ndroppable=1\nsellable=1\npawnable=1\nLevel=1\ngoldcost=100\n";
			return "[xr01]" + common + "abilList=AIab,AIde\nclass=Permanent\n[xr02]" + common + "abilList=AIml,AIat\n"
					+ "class=Permanent\n[xc01]" + common + "abilList=AIhe\nusable=1\nuses=3\nperishable=1\n[xc02]" + common
					+ "abilList=AHtb\nusable=1\nuses=1\nperishable=1\n[xc03]" + common
					+ "abilList=AHbz\nusable=1\nuses=1\nperishable=1\n";
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String abilities() {
			final String inventory = "\ncode=AInv\nlevels=1\nDataB1=0\nDataC1=1\nDataD1=1\nDataE1=1\nDataA1=";
			return "[AInv]" + inventory + "6\n[Xinv]" + inventory + "2\n" + String.join("\n", "[AIhe]", "code=AIhe",
					"levels=1", "DataA1=150", "Cool1=1.2", "[AIab]", "code=AIab", "levels=1", "DataA1=3", "DataB1=2",
					"DataC1=1", "[AIde]", "code=AIde", "levels=1", "DataA1=4", "[AIml]", "code=AIml", "levels=1",
					"DataA1=200", "[AIat]", "code=AIat", "levels=1", "DataA1=9", "[AHtb]", "code=AHtb", "levels=1",
					"Rng1=600", "Dur1=1", "HeroDur1=1", "DataA1=10", "Missilespeed=300", "MissileHoming=1",
					"targs1=ground,enemy,neutral", "BuffID1=BPSE", "[AHbz]", "code=AHbz", "levels=1", "Rng1=800", "Cast1=1",
					"Area1=200", "DataA1=3", "DataB1=3", "DataC1=6", "DataD1=0.5", "DataF1=150", "targs1=ground,enemy",
					"BuffID1=BHbd,BHbz", "EfctID1=XHbz", "");
		}

		@Override
		String script() {
			return String.join("\n", "native GetManipulatedItem takes nothing returns item",
					"native UnitItemInSlot takes unit u, integer s returns item",
					"native RemoveItem takes item i returns nothing",
					"native SetItemPosition takes item i, real x, real y returns nothing",
					"native UnitRemoveItem takes unit u, item i returns nothing",
					"native UnitAddItem takes unit u, item i returns boolean",
					"native UnitAddItemById takes unit u, integer i returns item",
					"native UnitDropItemSlot takes unit u, item i, integer s returns boolean",
					"native SetItemCharges takes item i, integer c returns nothing",
					"native SetItemVisible takes item i, boolean b returns nothing",
					"native KillUnit takes unit u returns nothing", "native RemoveUnit takes unit u returns nothing",
					"native UnitRemoveItemFromSlot takes unit u, integer s returns item",
					"native FirstOfGroup takes group g returns unit", "native CreateGroup takes nothing returns group",
					"native GroupEnumUnitsOfPlayer takes group g, player p, boolexpr f returns nothing",
					"native GroupRemoveUnit takes group g, unit u returns nothing",
					"native GetUnitTypeId takes unit u returns integer", //
					"globals", "boolean busy = false", "endglobals", //
					"function DoNothing takes nothing returns nothing", "endfunction", //
					"function MoveAway takes unit u, item i returns nothing", "if UnitItemInSlot(u, 0) == i then",
					"call UnitDropItemSlot(u, i, 4)", "else", "call UnitDropItemSlot(u, i, 0)", "endif", "endfunction", //
					"function DropAll takes unit u returns nothing", "local integer s = 0", "loop", "exitwhen s > 5",
					"call UnitRemoveItemFromSlot(u, s)", "set s = s + 1", "endloop", "endfunction", //
					"function OtherOf takes unit u returns unit", "local group g = CreateGroup()", "local unit o",
					"call GroupEnumUnitsOfPlayer(g, Player(0), null)", "loop", "set o = FirstOfGroup(g)",
					"exitwhen o == null", "call GroupRemoveUnit(g, o)",
					"if o != u and GetUnitTypeId(o) == 'Xh01' then", "return o", "endif", "endloop", "return null",
					"endfunction", //
					"function Act takes nothing returns nothing", "local unit u = GetTriggerUnit()",
					"local item i = GetManipulatedItem()", "local unit other = OtherOf(u)", "if busy then",
					"call Say(\"again\")", "return", "endif", "set busy = true",
					"if i == null then", "set i = UnitItemInSlot(u, 2)", "endif", "call " + this.act, "set busy = false",
					"endfunction", //
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(" + this.event + "), null)",
					"call TriggerAddAction(t, function Act)", "call HearAllUnits()", "endfunction", "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("Xh01", 0, 1000, 1000);
				game.place("Xh01", 0, 1000, 1400);
				game.place("x001", 1, 1500, 1000);
				final String[] near = { "xr01", "xr02", "xc01", "xc02" };
				for (int i = 0; i < near.length; i++) {
					game.game.createItem(War3ID.fromString(near[i]), 1050, 900 + (i * 40));
				}
				game.game.createItem(War3ID.fromString("xc03"), 1000, 1450);
				return;
			}
			final CUnit first = hero(game, 0);
			final CUnit second = hero(game, 1);
			if (step == this.formStep) {
				first.setTypeId(game.game, War3ID.fromString(this.form), true);
			}
			if (step == 3) {
				for (final CItem item : new ArrayList<>(game.game.getItems())) {
					final CUnit hero = item.getY() < 1300 ? first : second;
					game.order(hero, "AInv", OrderIds.getitem, item.getHandleId(), hero == first);
				}
			}
			else if ((step == 60) && holds(first)) {
				first.setLife(game.game, 100);
				use(game, first, "xc01", null, 0, 0);
			}
			else if ((step == 66) && (game.unit("x001", 1, 0) != null)) {
				use(game, first, "xc02", game.unit("x001", 1, 0), 0, 0);
			}
			else if (step == 90) {
				use(game, second, "xc03", null, 1500, 1000);
			}
			else if (step == 95) {
				drop(game, first, "xr01", null);
			}
			else if (step == 110) {
				drop(game, first, "xr02", second);
			}
			else if (step == 130) {
				final CItem item = item(game, "xr01");
				for (final CUnit hero : new CUnit[] { first, second }) {
					if (holds(hero) && (item != null) && !item.isHidden()) {
						game.order(hero, hero.getInventoryData().getAlias().toString(), OrderIds.getitem,
								item.getHandleId(), false);
					}
				}
			}
			else if (step == 180) {
				if ((first != null) && !first.isDead()) {
					first.kill(game.game);
				}
				if (second != null) {
					game.game.removeUnit(second);
				}
			}
		}
	}

	private static boolean holds(final CUnit hero) {
		return (hero != null) && !hero.isDead() && (hero.getInventoryData() != null);
	}

	private static CUnit hero(final ContinuedGame game, final int index) {
		int found = 0;
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			if (unit.isHero() && (unit.getPlayerIndex() == 0) && (found++ == index)) {
				return unit;
			}
		}
		return null;
	}

	private static CItem item(final ContinuedGame game, final String type) {
		for (final CItem item : game.game.getItems()) {
			if (item.getTypeId().toString().equals(type)) {
				return item;
			}
		}
		return null;
	}

	private static void use(final ContinuedGame game, final CUnit hero, final String type, final CWidget target,
			final float x, final float y) {
		final CItem item = item(game, type);
		if (!holds(hero) || (item == null) || (item.getContainedUnit() != hero)) {
			return;
		}
		final String ability = hero.getInventoryData().getAlias().toString();
		final int order = OrderIds.itemuse00 + hero.getInventoryData().getSlot(item);
		if (target != null) {
			game.order(hero, ability, order, target.getHandleId(), false);
		}
		else if (x > 0) {
			game.order(hero, ability, order, x, y, false);
		}
		else {
			game.order(hero, ability, order, false);
		}
	}

	private static void drop(final ContinuedGame game, final CUnit hero, final String type, final CUnit receiver) {
		final CItem item = item(game, type);
		if (!holds(hero) || (item == null) || (item.getContainedUnit() != hero)) {
			return;
		}
		final int inventory = hero.getInventoryData().getHandleId();
		if (receiver == null) {
			game.game.getDefaultPlayerUnitOrderExecutor(0).issueDropItemAtPointOrder(hero.getHandleId(), inventory,
					OrderIds.dropitem, item.getHandleId(), 1100, 1200, false);
		}
		else {
			game.game.getDefaultPlayerUnitOrderExecutor(0).issueDropItemAtTargetOrder(hero.getHandleId(), inventory,
					OrderIds.dropitem, item.getHandleId(), receiver.getHandleId(), false);
		}
	}

	@SuppressWarnings("unchecked")
	private static String faults(final ContinuedGame game) {
		final StringBuilder faults = new StringBuilder();
		final Map<CItem, CUnit> held = new IdentityHashMap<>();
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			final CAbilityInventory inventory = unit.getInventoryData();
			final Set<CAbility> given = Collections.newSetFromMap(new IdentityHashMap<>());
			int strength = 0;
			int defense = 0;
			for (int slot = 0; (inventory != null) && (slot < inventory.getItemCapacity()); slot++) {
				final List<CAbility> abilities = ((List<CAbility>[]) TestObjects.get(inventory, "itemsHeldAbilities"))[slot];
				given.addAll(abilities);
				final CItem item = inventory.getItemInSlot(slot);
				if (item == null) {
					if (!abilities.isEmpty()) {
						faults.append("empty slot gives something; ");
					}
					continue;
				}
				if ((held.put(item, unit) != null) || item.isRemoved() || item.isDead() || !item.isHidden()
						|| (item.getContainedUnit() != unit) || (item.getContainedInventory() != inventory)) {
					faults.append(item.getTypeId()).append(" is not only here; ");
				}
				if (abilities.size() != item.getAbilityIds().size()) {
					faults.append(item.getTypeId()).append(" gives ").append(abilities.size()).append("; ");
				}
				if (item.getTypeId().toString().equals("xr01")) {
					strength++;
					defense += 4;
				}
			}
			for (final CAbility ability : unit.getAbilities()) {
				if (!given.remove(ability) && ITEM_ABILITIES.contains(String.valueOf(ability.getAlias()))) {
					faults.append(unit.getTypeId()).append(" keeps ").append(ability.getAlias()).append("; ");
				}
			}
			if (!given.isEmpty()) {
				faults.append(unit.getTypeId()).append(" misses something; ");
			}
			if ((unit.getHeroData() != null) && ((unit.getHeroData().getStrength().getBonus() != strength)
					|| (unit.getTemporaryDefenseBonus() != defense))) {
				faults.append("bonus ").append(unit.getHeroData().getStrength().getBonus()).append(" and ")
						.append(unit.getTemporaryDefenseBonus()).append("; ");
			}
		}
		for (final CItem item : game.game.getItems()) {
			final boolean goneWithHolder = (item.getContainedUnit() != null)
					&& item.getContainedUnit().isRemovedFromGame();
			if (!held.containsKey(item) && (item.getContainedUnit() != null) && !goneWithHolder) {
				faults.append(item.getTypeId()).append(" is nowhere; ");
			}
		}
		return faults.toString();
	}

	private static void play(final Scene scene, final String name, final List<String> faults) throws IOException {
		final ContinuedGame game = new ContinuedGame(scene);
		String found = "";
		for (int step = 1; (step <= END) && found.isEmpty(); step++) {
			game.playTo(step);
			found = faults(game);
			if (!found.isEmpty()) {
				faults.add(name + ", step " + step + ": " + found);
			}
		}
		game.close();
	}

	@Test
	void whateverAScriptDoesInAnItemEvent() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (final String event : new String[] { DROP, PICK_UP, USE, SPELL_ENDCAST }) {
			for (final String act : ACTS) {
				final Scene scene = new Scene();
				scene.event = event;
				scene.act = act;
				play(scene, event + " " + act, faults);
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	/** The spell of an item that is used up ends with it, and a script then gives the unit another item. */
	@Test
	void anItemGivenWhileTheAbilitiesOfTheLastOneGo() throws IOException {
		final Scene scene = new Scene();
		scene.event = SPELL_ENDCAST;
		scene.act = "UnitAddItemById(u, 'xr01')";
		final List<String> faults = new ArrayList<>();
		play(scene, scene.act, faults);
		assertEquals("", String.join("\n", faults));
	}

	/** A form without an inventory drops the items, one with another inventory too; both also on the way to an item. */
	@Test
	void aHeroThatBecomesOneWithoutThisInventory() throws IOException {
		final List<String> faults = new ArrayList<>();
		for (final String form : new String[] { "Xh02", "Xh03" }) {
			for (final int step : new int[] { 4, 5, 7, 12, 61, 67, 70, 97, 112 }) {
				final Scene scene = new Scene();
				scene.form = form;
				scene.formStep = step;
				play(scene, form + " in step " + step, faults);
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	/** The event of an item comes once, also when the script lets go of another and then of this one again. */
	@Test
	void anItemIsDroppedOnce() throws IOException {
		final Scene scene = new Scene();
		scene.act = "DropAll(u)";
		final ContinuedGame game = new ContinuedGame(scene);
		game.playTo(40);
		final CUnit hero = hero(game, 0);
		final CAbilityInventory inventory = hero.getInventoryData();
		assertNotNull(inventory.getItemInSlot(3));
		game.said.clear();
		inventory.dropItem(game.game, hero, 3, 1100, 1200, false);
		assertEquals(3, game.said.stream().filter(said -> said.endsWith("again")).count(), game.said.toString());
		assertNull(inventory.getItemInSlot(3));
		game.close();
	}

	@Test
	void anItemThatBecomesAnotherStaysInItsSlot() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Scene());
		game.playTo(40);
		final CUnit hero = hero(game, 0);
		final CItem item = hero.getInventoryData().getItemInSlot(2);
		item.setTypeId(game.game, War3ID.fromString("xr01"));
		assertSame(item, hero.getInventoryData().getItemInSlot(2));
		assertEquals("", faults(game));
		game.close();
	}

	@Test
	void theSameAfterASaveAtAnyMoment() throws IOException {
		assertEquals("", ContinuedGame.differences(new Scene(), 2, 190, 4, END));
	}
}
