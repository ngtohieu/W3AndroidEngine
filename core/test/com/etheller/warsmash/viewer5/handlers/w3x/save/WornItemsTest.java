package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** Items a script puts on a hero and an inventory that waits for its research: in both languages, saved and replayed. */
class WornItemsTest {
	private static final int END = 260;

	private static final String[] SCRIPT = { "type equipmentType extends handle", "type loadoutslot extends handle",
			"native ConvertEquipmentType takes integer i returns equipmentType",
			"native ConvertLoadoutSlot takes integer i returns loadoutslot",
			"native ConvertPlayerUnitEvent takes integer i returns playerunitevent",
			"native TriggerRegisterPlayerUnitEvent takes trigger t, player p, playerunitevent e, boolexpr f returns event",
			"native GetTriggerUnit takes nothing returns unit", "native GetUnitTypeId takes unit u returns integer",
			"native GetItemTypeId takes item i returns integer",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native CreateItem takes integer id, real x, real y returns item",
			"native RemoveItem takes item i returns nothing", "native KillUnit takes unit u returns nothing",
			"native UnitAddItem takes unit u, item i returns boolean",
			"native UnitRemoveItem takes unit u, item i returns nothing",
			"native UnitHasItem takes unit u, item i returns boolean",
			"native GetHeroAgi takes unit u, boolean bonuses returns integer",
			"native SetPlayerTechResearched takes player p, integer id, integer level returns nothing",
			"native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real r, boolean p, code c returns nothing",
			"native BlzGetEquippedItem takes nothing returns item", "native BlzGetUnequippedItem takes nothing returns item",
			"native BlzIsItemEquipped takes item i returns boolean", "native BlzIsItemInBag takes item i returns boolean",
			"native BlzGetItemEquipmentType takes item i returns equipmentType",
			"native BlzUnitEquipItem takes unit u, item i returns boolean",
			"native BlzUnitUnequipItem takes unit u, item i returns nothing",
			"native BlzUnitUnequipItemFromSlot takes unit u, loadoutslot s returns item",
			"native BlzUnitHasAnyItemEquipped takes unit u returns boolean",
			"native BlzUnitHasItemEquipmentOfType takes unit u, equipmentType t returns boolean",
			"native BlzUnitHasLoadoutSlotEmpty takes unit u, loadoutslot s returns boolean",
			"native BlzUnitItemInEquipmentSlot takes unit u, loadoutslot s returns item",
			"native BlzUnitItemInBagSlot takes unit u, integer s returns item",
			"native BlzUnitExtendedInventorySize takes unit u returns integer", "globals", "integer count = 0", "unit hero = null",
			"unit bearer = null", "item array thing", "endglobals", "function B2S takes boolean b returns string", "if b then",
			"return \"y\"", "endif", "return \"n\"", "endfunction", "function PutOn takes nothing returns nothing",
			"call Say(\"on \" + I2S(GetUnitTypeId(GetTriggerUnit())) + \" \" + I2S(GetItemTypeId(BlzGetEquippedItem())))",
			"endfunction", "function TookOff takes nothing returns nothing",
			"call Say(\"off \" + I2S(GetUnitTypeId(GetTriggerUnit())) + \" \" + I2S(GetItemTypeId(BlzGetUnequippedItem())))",
			"endfunction", "function Look takes nothing returns nothing", "local integer i = 0",
			"local string s = \"agi \" + I2S(GetHeroAgi(hero, true)) + \" \"", "loop", "exitwhen i > 8",
			"set s = s + I2S(GetItemTypeId(BlzUnitItemInEquipmentSlot(hero, ConvertLoadoutSlot(i)))) + B2S(BlzUnitHasLoadoutSlotEmpty(hero, ConvertLoadoutSlot(i))) + B2S(BlzUnitHasItemEquipmentOfType(hero, ConvertEquipmentType(i + 1))) + \" \"",
			"set i = i + 1", "endloop", "set i = 0", "loop", "exitwhen i > 5",
			"set s = s + I2S(GetItemTypeId(BlzUnitItemInBagSlot(hero, i))) + B2S(BlzIsItemEquipped(thing[i])) + B2S(BlzIsItemInBag(thing[i])) + B2S(UnitHasItem(hero, thing[i])) + \" \"",
			"set i = i + 1", "endloop", "call Say(s + B2S(BlzUnitHasAnyItemEquipped(hero)))", "endfunction",
			"function Bag takes nothing returns nothing",
			"call Say(\"bag \" + I2S(BlzUnitExtendedInventorySize(bearer)) + B2S(UnitAddItem(bearer, thing[4])) + B2S(BlzUnitEquipItem(bearer, thing[5])))",
			"endfunction", "function Next takes nothing returns nothing", "set count = count + 1", "if count == 1 then",
			"call Say(B2S(BlzUnitEquipItem(hero, thing[0])) + B2S(BlzUnitEquipItem(hero, thing[1])) + B2S(BlzUnitEquipItem(hero, thing[2])))",
			"elseif count == 2 then", "call UnitAddItem(hero, thing[3])", "call Say(B2S(BlzUnitEquipItem(hero, thing[3])))", "call Bag()",
			"elseif count == 3 then", "call BlzUnitUnequipItem(hero, thing[0])",
			"call Say(B2S(BlzUnitEquipItem(hero, thing[2])))", "elseif count == 4 then",
			"call Say(I2S(GetItemTypeId(BlzUnitUnequipItemFromSlot(hero, ConvertLoadoutSlot(5)))))",
			"call SetPlayerTechResearched(Player(0), 'Rx01', 1)", "call Bag()", "elseif count == 5 then",
			"call UnitRemoveItem(hero, thing[3])", "elseif count == 6 then", "call RemoveItem(thing[2])", "elseif count == 7 then",
			"call Say(B2S(BlzUnitEquipItem(hero, thing[3])) + B2S(BlzUnitEquipItem(hero, thing[1])))", "elseif count == 9 then",
			"call KillUnit(hero)", "call KillUnit(bearer)", "endif", "call Look()", "endfunction",
			"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
			"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(ON), null)", "call TriggerAddAction(t, function PutOn)",
			"set t = CreateTrigger()", "call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(OFF), null)",
			"call TriggerAddAction(t, function TookOff)", "set hero = CreateUnit(Player(0), 'Xh01', 1000, 1000, 0)",
			"set bearer = CreateUnit(Player(0), 'x009', 1300, 1000, 0)", "set thing[0] = CreateItem('xi11', 1000, 900)",
			"set thing[1] = CreateItem('xi11', 1050, 900)", "set thing[2] = CreateItem('xi11', 1100, 900)",
			"set thing[3] = CreateItem('xi12', 1150, 900)", "set thing[4] = CreateItem('xi01', 1300, 900)",
			"set thing[5] = CreateItem('xi12', 1350, 900)", "call TimerStart(CreateTimer(), 1, true, function Next)",
			"endfunction", "" };

	/**
	 * After each second: the nine places for worn items (what is there, whether it is free, whether the hero wears one of
	 * the type with that number) and the six things (what the bag has there, then whether the thing is worn, in a bag, with
	 * the hero).
	 */
	private static final String[] TOLD = {
			"20: on Xh01 xi11",
			"20: on Xh01 xi11",
			"20: yyn",
			"20: agi 19 0yn 0yn 0yn 0yn xi11ny xi11nn 0yn 0yn 0yy 0yny 0yny 0nnn 0nnn 0nnn 0nnn y",
			"40: on Xh01 xi12",
			"40: y",
			"40: bag 0nn",
			"40: agi 22 xi12ny 0yn 0yn 0yn xi11ny xi11nn 0yn 0yn 0yy 0yny 0yny 0nnn 0yny 0nnn 0nnn y",
			"60: off Xh01 xi11",
			"60: on Xh01 xi11",
			"60: y",
			"60: agi 25 xi12ny 0yn 0yn 0yn xi11ny xi11nn 0yn 0yn 0yy xi11nyy 0yny 0yny 0yny 0nnn 0nnn y",
			"80: off Xh01 xi11",
			"80: xi11",
			"80: on x009 xi12",
			"80: bag 2yy",
			"80: agi 25 xi12ny 0yn 0yn 0yn xi11ny 0yn 0yn 0yn 0yy xi11nyy 0nyy 0yny xi11yny 0nyn 0ynn y",
			"100: off Xh01 xi12",
			"100: agi 22 0yn 0yn 0yn 0yn xi11ny 0yn 0yn 0yn 0yy xi11nyy 0nyy 0yny xi11nnn 0nyn 0ynn y",
			"120: off Xh01 xi11",
			"120: agi 16 0yn 0yn 0yn 0yn 0yn 0yn 0yn 0yn 0yn xi11nnn 0nyy 0nnn 0nnn 0nyn 0ynn n",
			"140: on Xh01 xi12",
			"140: on Xh01 xi11",
			"140: yy",
			"140: agi 19 xi12ny 0yn 0yn 0yn xi11ny 0yn 0yn 0yn 0yy 0nnn 0yny 0nnn 0yny 0nyn 0ynn y",
			"160: agi 19 xi12ny 0yn 0yn 0yn xi11ny 0yn 0yn 0yn 0yy 0nnn 0yny 0nnn 0yny 0nyn 0ynn y",
			"180: off Xh01 xi12",
			"180: off Xh01 xi11",
			"180: off x009 xi12",
			"180: agi 13 0yn 0yn 0yn 0yn 0yn 0yn 0yn 0yn 0yn 0nnn 0nnn 0nnn 0nnn 0nnn 0nnn n" };

	private static final class Dressed extends SameScriptBothWays.Told {
		private final boolean played;

		/** @param played whether the player gives orders; in a replay they come from there */
		Dressed(final boolean played) {
			super(String.join("\n", SCRIPT)
					.replace("(ON)", "(" + JassGameEventsWar3.EVENT_PLAYER_UNIT_EQUIP_ITEM.getEventId() + ")").replace("(OFF)", "(" + JassGameEventsWar3.EVENT_PLAYER_UNIT_UNEQUIP_ITEM.getEventId() + ")"));
			this.played = played;
		}

		@Override
		String units() {
			return String.join("\n", "[Xh01]", OldSaveWorld.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17", "Primary=STR",
					"manaN=100", "Propernames=First", "nameCount=1", "abilList=AInv", "[x009]", OldSaveWorld.FIGHTER, "acquire=0",
					"abilList=Aihn", "");
		}

		@Override
		String items() {
			final String carried = "\nHP=75\ndroppable=1\nclass=Permanent\n";
			return "[xi01]" + carried + "[xi11]" + carried + "equipment=ring\nabilList=AIab\n[xi12]" + carried
					+ "equipment=head\nabilList=AIab\n";
		}

		@Override
		String abilities() {
			return String.join("\n", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1", "DataE1=1",
					"[Aihn]", "code=AInv", "levels=1", "DataA1=2", "DataB1=1", "DataC1=1", "DataD1=1", "DataE1=1", "checkDep=1", "Requires=Rx01",
					"[AIab]", "code=AIab", "levels=1", "DataA1=3", "DataB1=2", "DataC1=1", "");
		}

		@Override
		String upgrades() {
			return "[Rx01]\nclass=melee\nmaxlevel=1\ntimebase=1\nrace=human\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (!this.played || (step < 30)) {
				return;
			}
			final CUnit hero = game.unit("Xh01", 0, 0);
			if (step == 30) {
				game.order(hero, "CAbilityMove", OrderIds.move, 1200, 1100, false);
			}
			else if (step == 70) {
				final CItem carried = hero.getInventoryData().getItemInSlot(0);
				game.order(hero, "CAbilityInventory", OrderIds.itemdrag03, carried.getHandleId(), false);
			}
			else if (step == 110) {
				final CItem carried = hero.getInventoryData().getItemInSlot(3);
				final int inventory = hero.getInventoryData().getHandleId();
				game.command(0, player -> player.issueDropItemAtPointOrder(hero.getHandleId(), inventory, OrderIds.dropitem,
						carried.getHandleId(), 1300, 1300, false));
			}
		}
	}

	@Test
	void theScriptFindsTheItemsWhereTheyAre() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Dressed(true));
		game.playTo(END);
		assertEquals(String.join("\n", TOLD),
				SameScriptBothWays.withTypeNames(game.said.subList(0, game.said.size() - 4)));
		game.close();
	}

	@Test
	void bothLanguagesTellTheSameAndSoDoesASave() throws IOException {
		SameScriptBothWays.assertAlike(() -> new Dressed(true), END, 25, 50, 75, 105, 170);
	}

	@Test
	void aSaveFromAnyStepGoesOnTheSameWay() throws IOException {
		assertEquals("", ContinuedGame.differences(new Dressed(true), 1, END - 20, 13, END));
	}

	@Test
	void theReplayGoesTheSameWay() throws IOException {
		ReplayedStory.assertGoesTheSameWay(new Dressed(true), new Dressed(false), END, 3);
	}
}
