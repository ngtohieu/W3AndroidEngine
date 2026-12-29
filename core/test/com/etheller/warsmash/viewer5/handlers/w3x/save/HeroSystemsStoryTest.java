package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/**
 * A hero's talents, worn items, backpack and tomes, used by a player and asked about and changed by a script: in both
 * languages, saved at any step and replayed.
 */
class HeroSystemsStoryTest {
	private static final int END = 330;
	private static final int COMMANDS = 13;

	private static final String[] SCRIPT = { "native ConvertPlayerUnitEvent takes integer i returns playerunitevent",
			"native TriggerRegisterPlayerUnitEvent takes trigger t, player p, playerunitevent e, boolexpr f returns event",
			"native GetTriggerUnit takes nothing returns unit", "native GetManipulatedItem takes nothing returns item",
			"native GetItemTypeId takes item i returns integer",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native CreateItem takes integer id, real x, real y returns item",
			"native RemoveItem takes item i returns nothing", "native KillUnit takes unit u returns nothing",
			"native UnitAddItem takes unit u, item i returns boolean",
			"native UnitRemoveItem takes unit u, item i returns nothing",
			"native UnitUseItem takes unit u, item i returns boolean",
			"native UnitHasItem takes unit u, item i returns boolean",
			"native GetHeroAgi takes unit u, boolean bonuses returns integer",
			"native SetHeroLevel takes unit u, integer level, boolean show returns nothing",
			"native SelectHeroSkill takes unit u, integer a returns nothing",
			"native GetUnitAbilityLevel takes unit u, integer id returns integer",
			"native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real r, boolean p, code c returns nothing",
			"native BlzResetUnitTalents takes unit u returns nothing",
			"native BlzUnitEquipItem takes unit u, item i returns boolean",
			"native BlzIsItemEquipped takes item i returns boolean", "native BlzIsItemInBag takes item i returns boolean",
			"native BlzUnitItemInBagSlot takes unit u, integer s returns item",
			"native BlzUnitExtendedInventorySize takes unit u returns integer", "globals", "integer count = 0", "unit hero = null",
			"item array thing", "endglobals", "function B2S takes boolean b returns string", "if b then", "return \"y\"", "endif",
			"return \"n\"", "endfunction", "function Moved takes nothing returns nothing",
			"call Say(\"item \" + I2S(GetItemTypeId(GetManipulatedItem())))",
			"endfunction", "function Look takes nothing returns nothing", "local integer i = 0",
			"local string s = \"agi \" + I2S(GetHeroAgi(hero, true)) + \" talents \" + I2S(GetUnitAbilityLevel(hero, 'ATe2')) + I2S(GetUnitAbilityLevel(hero, 'ATe5')) + \" skill \" + I2S(GetUnitAbilityLevel(hero, 'AHds')) + I2S(GetUnitAbilityLevel(hero, 'AHd2')) + \" bag \" + I2S(BlzUnitExtendedInventorySize(hero))",
			"loop", "exitwhen i > 12", "if BlzUnitItemInBagSlot(hero, i) != null then",
			"set s = s + \" \" + I2S(i) + \"=\" + I2S(GetItemTypeId(BlzUnitItemInBagSlot(hero, i)))", "endif", "set i = i + 1",
			"endloop", "set i = 0", "loop", "exitwhen i > 5",
			"set s = s + \" \" + B2S(BlzIsItemEquipped(thing[i])) + B2S(BlzIsItemInBag(thing[i])) + B2S(UnitHasItem(hero, thing[i]))",
			"set i = i + 1", "endloop", "call Say(s)", "endfunction", "function Next takes nothing returns nothing",
			"set count = count + 1", "if count == 5 then", "call BlzResetUnitTalents(hero)", "elseif count == 8 then",
			"call Say(B2S(BlzUnitEquipItem(hero, thing[2])) + B2S(UnitUseItem(hero, thing[4])))", "elseif count == 9 then",
			"call UnitRemoveItem(hero, thing[1])", "elseif count == 11 then", "call RemoveItem(thing[3])",
			"elseif count == 12 then", "call UnitRemoveItem(hero, thing[0])", "elseif count == 13 then",
			"call UnitAddItem(hero, thing[0])", "elseif count == 15 then", "call KillUnit(hero)", "endif", "call Look()", "endfunction",
			"function main takes nothing returns nothing", "local trigger t = CreateTrigger()", "EVENTS",
			"call TriggerAddAction(t, function Moved)", "set hero = CreateUnit(Player(0), 'Xh05', 1000, 1000, 0)",
			"call SetHeroLevel(hero, 5, false)", "call SelectHeroSkill(hero, 'AHds')", "set thing[0] = CreateItem('xb01', 1000, 900)",
			"set thing[1] = CreateItem('xr01', 1000, 900)", "set thing[2] = CreateItem('xh01', 1000, 900)",
			"set thing[3] = CreateItem('xr01', 1000, 900)", "set thing[4] = CreateItem('xt02', 1000, 900)",
			"set thing[5] = CreateItem('xt01', 1000, 900)", "call UnitAddItem(hero, thing[0])", "call UnitAddItem(hero, thing[1])",
			"call UnitAddItem(hero, thing[2])", "call UnitAddItem(hero, thing[3])", "call UnitAddItem(hero, thing[4])",
			"call UnitAddItem(hero, thing[5])", "call TimerStart(CreateTimer(), 1, true, function Next)", "endfunction", "" };

	/**
	 * After each second the hero's agility, the levels of the two talents, of the skill and of what a talent puts in its
	 * place, the places of slots and backpack together with what they hold, and of the six things whether it is worn, in the
	 * bag and with the hero.
	 */
	private static final String[] TOLD = { "0: item xb01",
			"0: item xr01",
			"0: item xh01",
			"0: item xr01",
			"0: item xt02",
			"0: item xt01",
			"0: item xt01",
			"20: agi 22 talents 00 skill 10 bag 36 0=xb01 1=xr01 2=xh01 3=xr01 4=xt02 nyy nyy nyy nyy nyy nnn",
			"40: agi 22 talents 00 skill 01 bag 36 0=xb01 1=xr01 2=xh01 3=xr01 4=xt02 nyy nyy nyy nyy nyy nnn",
			"52: item xr01",
			"60: agi 22 talents 00 skill 01 bag 36 0=xb01 2=xh01 3=xr01 4=xt02 nyy yny nyy nyy nyy nnn",
			"70: item xr01",
			"80: agi 19 talents 00 skill 01 bag 36 0=xb01 4=xt02 7=xh01 nyy yny nyy yny nyy nnn",
			"100: agi 22 talents 00 skill 10 bag 36 0=xb01 4=xh01 7=xt02 nyy yny nyy yny nyy nnn",
			"120: agi 32 talents 10 skill 10 bag 36 0=xb01 4=xh01 7=xt02 nyy yny nyy yny nyy nnn",
			"140: agi 32 talents 10 skill 10 bag 36 0=xb01 4=xh01 5=xt02 nyy yny nyy yny nyy nnn",
			"145: item xh01",
			"160: item xt02",
			"160: ny",
			"160: agi 32 talents 10 skill 10 bag 36 0=xb01 nyy yny yny yny nnn nnn",
			"180: item xr01",
			"180: item xr01",
			"180: agi 229 talents 11 skill 10 bag 36 0=xb01 nyy nnn yny yny nnn nnn",
			"190: item xh01",
			"200: agi 226 talents 11 skill 10 bag 36 0=xb01 8=xh01 nyy nnn nyy yny nnn nnn",
			"220: item xr01",
			"220: item xr01",
			"220: agi 223 talents 11 skill 10 bag 36 0=xb01 6=xh01 nyy nnn nyy nnn nnn nnn",
			"240: item xb01",
			"240: item xh01",
			"240: agi 223 talents 11 skill 10 bag 6 nnn nnn nnn nnn nnn nnn",
			"260: item xb01",
			"260: agi 223 talents 11 skill 10 bag 36 0=xb01 nyy nnn nnn nnn nnn nnn",
			"280: agi 223 talents 11 skill 10 bag 36 0=xb01 nyy nnn nnn nnn nnn nnn",
			"300: item xb01",
			"300: agi 223 talents 11 skill 10 bag 6 nnn nnn nnn nnn nnn nnn",
			"320: agi 223 talents 11 skill 10 bag 6 nnn nnn nnn nnn nnn nnn" };

	private static final class Told extends SameScriptBothWays.Told {
		private final HeroSystemsWorld.Story data = new HeroSystemsWorld.Story();
		private final boolean played;

		/** @param played whether the player gives orders; in a replay they come from there */
		Told(final boolean played) {
			super(told());
			this.played = played;
		}

		private static String told() {
			final StringBuilder events = new StringBuilder();
			for (final JassGameEventsWar3 event : new JassGameEventsWar3[] { JassGameEventsWar3.EVENT_PLAYER_UNIT_PICKUP_ITEM,
					JassGameEventsWar3.EVENT_PLAYER_UNIT_DROP_ITEM, JassGameEventsWar3.EVENT_PLAYER_UNIT_EQUIP_ITEM,
					JassGameEventsWar3.EVENT_PLAYER_UNIT_UNEQUIP_ITEM }) {
				events.append(events.length() == 0 ? "" : "\n").append("call TriggerRegisterPlayerUnitEvent(t, Player(0), ")
						.append("ConvertPlayerUnitEvent(").append(event.getEventId()).append("), null)");
			}
			return String.join("\n", SCRIPT).replace("EVENTS", events);
		}

		@Override
		String units() {
			return this.data.units();
		}

		@Override
		String items() {
			return this.data.items();
		}

		@Override
		String abilities() {
			return this.data.abilities();
		}

		@Override
		String misc() {
			return this.data.misc();
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (!this.played || (step < 30)) {
				return;
			}
			final CUnit hero = step < 300 ? game.unit("Xh05", 0, 0) : null;
			switch (step) {
			case 30:
				choose(game, hero, 0, 2);
				break;
			case 45:
				move(game, hero, OrderIds.stowItem(3), "xr01", 0);
				break;
			case 50:
				game.order(hero, "CAbilityMove", OrderIds.move, 1500, 1300, false);
				break;
			case 52:
				move(game, hero, OrderIds.equipItem(5), "xr01", 0);
				break;
			case 65:
				move(game, hero, OrderIds.stowItem(1), "xh01", 0);
				break;
			case 70:
				move(game, hero, OrderIds.equipItem(4), "xr01", 1);
				break;
			case 85:
				move(game, hero, OrderIds.stowItem(1), "xt02", 0);
				break;
			case 110:
				choose(game, hero, 0, 1);
				break;
			case 125:
				move(game, hero, OrderIds.itemDragFirst(false) + 5, "xt02", 0);
				break;
			case 145:
				move(game, hero, OrderIds.equipItem(0), "xh01", 0);
				break;
			case 170:
				choose(game, hero, 1, 1);
				break;
			case 190:
				move(game, hero, OrderIds.stowItem(2), "xh01", 0);
				break;
			case 210:
				move(game, hero, OrderIds.stowItem(0), "xh01", 0);
				break;
			default:
				break;
			}
		}

		private static void choose(final ContinuedGame game, final CUnit hero, final int tier, final int entry) {
			final int talents = CAbilityTalents.of(hero).getHandleId();
			game.command(0, player -> player.issueImmediateOrder(hero.getHandleId(), talents, OrderIds.talentChoice(tier, entry),
					false));
		}

		private static void move(final ContinuedGame game, final CUnit hero, final int order, final String type,
				final int number) {
			int left = number;
			for (final CItem item : game.game.getItems()) {
				if (item.getTypeId().equals(War3ID.fromString(type)) && (left-- == 0)) {
					game.command(0, player -> player.issueTargetOrder(hero.getHandleId(), hero.getInventoryData().getHandleId(),
							order, item.getHandleId(), false));
				}
			}
		}
	}

	@Test
	void theScriptFindsWhatThePlayerDid() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Told(true));
		game.playTo(END);
		assertEquals(String.join("\n", TOLD), SameScriptBothWays.withTypeNames(game.said));
		game.close();
	}

	@Test
	void bothLanguagesTellTheSameAndSoDoesASave() throws IOException {
		SameScriptBothWays.assertAlike(() -> new Told(true), END, 25, 47, 60, 75, 115, 185, 250);
	}

	@Test
	void aSaveFromAnyStepGoesOnTheSameWay() throws IOException {
		assertEquals("", ContinuedGame.differences(new Told(true), 1, END - 20, 7, END));
	}

	@Test
	void theReplayGoesTheSameWay() throws IOException {
		ReplayedStory.assertGoesTheSameWay(new Told(true), new Told(false), END, COMMANDS);
	}
}
