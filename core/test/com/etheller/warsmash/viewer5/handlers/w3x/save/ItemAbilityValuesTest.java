package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonuses;

/** What a script set on an ability of an item belongs to that item, whoever carries it. */
class ItemAbilityValuesTest {
	private static final int RING = War3ID.fromString("AIab").getValue();

	private static ContinuedGame begun() throws IOException {
		final ContinuedGame game = ScriptedAbilities.withFields(new ContinuedGame(new ItemsInTheirEventsTest.Bag() {
			@Override
			String abilities() {
				return super.abilities() + "\n[AIn3]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=0\nDataC1=0\nDataD1=1\nDataE1=1\n"
						+ "[AIss]\ncode=AIss\nlevels=1\nDataA1=0.2\n";
			}

			@Override
			String units() {
				return super.units() + "\n[Xh04]\n" + OldSaveWorld.FIGHTER + "\nabilList=AIn3";
			}

			@Override
			String items() {
				return super.items() + "[xi11]\nHP=75\ndroppable=1\nclass=Permanent\nequipment=ring\nabilList=AIab\n"
						+ "[xi12]\nHP=75\ndroppable=1\nusable=1\nclass=Permanent\nabilList=AIhe\n";
			}

			@Override
			String script() {
				return String.join("\n", "type ability extends handle", "type abilityreallevelfield extends handle",
						"native ConvertAbilityRealLevelField takes integer i returns abilityreallevelfield",
						"native BlzGetItemAbility takes item i, integer id returns ability",
						"native BlzItemAddAbility takes item i, integer id returns boolean",
						"native BlzItemRemoveAbility takes item i, integer id returns boolean",
						"native BlzUnitEquipItem takes unit u, item i returns boolean",
						"native BlzGetUnitAbility takes unit u, integer id returns ability",
						"native BlzGetAbilityRealLevelField takes ability a, abilityreallevelfield f, integer level returns real",
						"native GetHeroAgi takes unit u, boolean bonuses returns integer",
						"native BlzSetAbilityRealLevelField takes ability a, abilityreallevelfield f, integer level, real value returns boolean",
						"function SetData takes item i, integer id, real value returns nothing",
						"call BlzSetAbilityRealLevelField(BlzGetItemAbility(i, id), ConvertAbilityRealLevelField('f000'), 0, value)",
						"endfunction", "") + super.script();
			}
		}));
		game.playTo(2);
		return game;
	}

	private static CItem item(final ContinuedGame game, final String type) {
		return game.game.createItem(War3ID.fromString(type), 1000, 1000);
	}

	private static int agility(final ContinuedGame game, final CUnit hero) {
		return Integer.parseInt(game.call("GetHeroAgi", hero, true).toString());
	}

	private static void setData(final ContinuedGame game, final CItem item, final int ability, final float value) {
		final GlobalScope scope = game.game.getGlobalScope();
		final List<JassValue> arguments = List.of(new HandleJassValue((HandleJassType) scope.parseType("item"), item),
				IntegerJassValue.of(ability), RealJassValue.of(value));
		scope.runThreadUntilCompletion(scope.createThread("SetData", arguments, TriggerExecutionScope.EMPTY));
	}

	private static void give(final ContinuedGame game, final CUnit hero, final CItem item) {
		assertTrue(ItemsInTheirEventsTest.flag(game.call("UnitAddItem", hero, item)));
	}

	@Test
	void aBonusAScriptSetGoesWithTheItemToTheNextHero() throws IOException {
		final ContinuedGame game = begun();
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		final CUnit other = game.place("Xh01", 0, 1400, 1000);
		final int bare = agility(game, hero);
		final CItem ring = item(game, "xi01");
		give(game, hero, ring);
		assertEquals(bare + 3, agility(game, hero));
		setData(game, ring, RING, 20f);
		assertEquals(bare + 20, agility(game, hero));
		game.call("UnitRemoveItem", hero, ring);
		assertEquals(bare, agility(game, hero));
		for (final CUnit next : new CUnit[] { other, hero, other }) {
			give(game, next, ring);
			assertEquals(bare + 20, agility(game, next));
			assertEquals(bare, agility(game, next == hero ? other : hero));
		}
		// Another item of the type keeps what the data says.
		give(game, hero, item(game, "xi01"));
		assertEquals(bare + 3, agility(game, hero));
		game.close();
	}

	@Test
	void whatIsSetOnTheGroundWorksForWhoTakesOrWearsIt() throws IOException {
		for (final boolean worn : new boolean[] { false, true }) {
			final ContinuedGame game = begun();
			final CUnit hero = game.place("Xh01", 0, 1000, 1000);
			final int bare = agility(game, hero);
			final CItem ring = item(game, "xi11");
			setData(game, ring, RING, 7f);
			if (worn) {
				assertTrue(ItemsInTheirEventsTest.flag(game.call("BlzUnitEquipItem", hero, ring)));
			}
			else {
				give(game, hero, ring);
			}
			assertEquals(bare + 7, agility(game, hero));
			game.close();
		}
	}

	@Test
	void aCarrierThatCannotUseItemsKeepsThemAsTheyAre() throws IOException {
		final ContinuedGame game = begun();
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		final CUnit mule = game.place("Xh04", 0, 1100, 1000);
		final int bare = agility(game, hero);
		final CItem ring = item(game, "xi01");
		setData(game, ring, RING, 9f);
		give(game, mule, ring);
		give(game, hero, ring);
		assertEquals(bare + 9, agility(game, hero));
		give(game, mule, ring);
		game.call("BlzItemRemoveAbility", ring, RING);
		give(game, hero, ring);
		assertEquals(bare, agility(game, hero));
		give(game, mule, ring);
		game.call("BlzItemAddAbility", ring, RING);
		give(game, hero, ring);
		assertEquals(bare + 3, agility(game, hero));
		game.close();
	}

	@Test
	void anItemThatHealsHealsAsMuchAsTheScriptSaid() throws IOException {
		final int heal = War3ID.fromString("AIhe").getValue();
		for (final String type : new String[] { "xi12", "xi04" }) {
			final ContinuedGame game = begun();
			final CUnit hero = game.place("Xh01", 0, 1000, 1000);
			hero.setLife(game.game, 100);
			final CItem potion = item(game, type);
			setData(game, potion, heal, 40f);
			give(game, hero, potion);
			if (type.equals("xi12")) {
				game.call("UnitUseItem", hero, potion);
			}
			game.playTo(4);
			assertEquals(140, hero.getLife(), 2, type);
			game.close();
		}
	}

	private static String field(final ContinuedGame game, final CUnit unit, final int ability, final String way,
			final JassValue... value) {
		final List<JassValue> arguments = new ArrayList<>(List.of(game.call("BlzGetUnitAbility", unit, ability),
				game.call("ConvertAbilityRealLevelField", War3ID.fromString("f000").getValue()), IntegerJassValue.of(0)));
		arguments.addAll(List.of(value));
		final GlobalScope scope = game.game.getGlobalScope();
		return scope.getNativeById(scope.getNativeId("Blz" + way + "AbilityRealLevelField"))
				.call(arguments, scope, TriggerExecutionScope.EMPTY).toString();
	}

	/** Maps give a unit such an ability and work out its armor against spells from what they read there. */
	@Test
	void aScriptReadsAndSetsHowMuchSpellDamageAUnitDoesNotTake() throws IOException {
		final ContinuedGame game = begun();
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		final int id = War3ID.fromString("AIss").getValue();
		assertTrue(ItemsInTheirEventsTest.flag(game.call("UnitAddAbility", hero, id)));
		assertEquals(0.2f, Float.parseFloat(field(game, hero, id, "Get")), 0.0001);
		assertEquals(0.2f, CUnitBonuses.get(hero, CUnitBonus.SPELL_DAMAGE_TAKEN_SHARE), 0.0001);
		field(game, hero, id, "Set", RealJassValue.of(0.35f));
		assertEquals(0.35f, Float.parseFloat(field(game, hero, id, "Get")), 0.0001);
		assertEquals(0.35f, CUnitBonuses.get(hero, CUnitBonus.SPELL_DAMAGE_TAKEN_SHARE), 0.0001);
		game.close();
	}
}
