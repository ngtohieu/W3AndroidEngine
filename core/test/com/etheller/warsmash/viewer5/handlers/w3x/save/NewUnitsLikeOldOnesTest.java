package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;

/**
 * A unit has the same numbers, levels and autocast whether it was there before an upgrade was researched or came after
 * it by training, from a script, from another player or out of another type.
 */
class NewUnitsLikeOldOnesTest {
	private static final War3ID TECH = War3ID.fromString("Rx01");
	private static final War3ID SPELL_TECH = War3ID.fromString("Rx02");
	private static final War3ID PRIEST = War3ID.fromString("x001");

	private static final class Camp extends ContinuedGame.Story {
		@Override
		String units() {
			final String man = OldSaveWorld.FIGHTER.replace("bldtm=20", "bldtm=1")
					+ "\nacquire=0\nupgrades=Rx01,Rx02\nmanaN=200\nmana0=200\ndefUp=2\ngoldcost=1\n";
			return String.join("\n", "[x001]", man, "abilList=Ahea,Ahar\nauto=Ahea", "[x002]", man, "abilList=Ahar",
					"[x0b1]", "isbldg=1", "defType=fort", "collision=72", "sight=900", "nsight=600", "targType=structure",
					"type=mechanical", "pathTex=own4", "race=human", "death=2", "HP=1500", "fmade=50", "Trains=x001");
		}

		@Override
		String upgrades() {
			return String.join("\n", "[Rx01]", "class=melee", "maxlevel=3", "goldbase=1", "timebase=1", "race=human",
					"effect1=ratx", "base1=2", "mod1=3", "effect2=rhpx", "base2=50", "mod2=25", "effect3=rarm",
					"effect4=rmnx", "base4=40", "mod4=30", "[Rx02]", "class=caster", "maxlevel=3", "goldbase=1",
					"timebase=1", "race=human", "effect1=rlev", "base1=1", "mod1=1", "code1=Ahea", "effect2=rlum",
					"base2=10", "mod2=10", "effect3=rmvx", "base3=10", "mod3=5", "effect4=ratr", "base4=20", "mod4=15");
		}

		@Override
		String abilities() {
			return String.join("\n", "[Ahea]", "code=Ahea", "levels=4", "DataA1=25", "DataA2=35", "DataA3=45", "DataA4=55",
					"Cost1=5", "Cost2=5", "Cost3=5", "Cost4=5", "Rng1=250", "Rng2=250", "Rng3=250", "Rng4=250", "Cool1=1",
					"Cool2=1", "Cool3=1", "Cool4=1", "targs1=ground,friend", "targs2=ground,friend", "targs3=ground,friend",
					"targs4=ground,friend", "[Ahar]", "code=Ahar", "levels=1", "DataA1=1", "DataB1=10", "DataC1=5", "Rng1=116",
					"Dur1=0.5", "targs1=ground,tree,structure");
		}

		@Override
		String script() {
			return String.join("\n", "native SetPlayerTechResearched takes player p, integer id, integer n returns nothing",
					"native SetUnitOwner takes unit u, player p, boolean color returns nothing",
					"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
					"native IssueImmediateOrderById takes unit u, integer id returns boolean",
					"function main takes nothing returns nothing", "endfunction", "");
		}
	}

	private static CUnit newest(final ContinuedGame game, final War3ID type) {
		CUnit newest = null;
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			if (unit.getTypeId().equals(type)) {
				newest = unit;
			}
		}
		return newest;
	}

	private static String numbers(final CUnit unit) {
		final StringBuilder numbers = new StringBuilder();
		numbers.append("life ").append(unit.getMaximumLife()).append(" mana ").append(unit.getMaximumMana())
				.append(" speed ").append(unit.getSpeed()).append(" armor ").append(unit.getCurrentDefenseDisplay()).append(" + ")
				.append(unit.getTemporaryDefenseBonus());
		for (final CUnitAttack attack : unit.getUnitSpecificAttacks()) {
			numbers.append(" attack ").append(attack.getMinDamageDisplay()).append('-').append(attack.getMaxDamageDisplay())
					.append(" range ").append(attack.getRange());
		}
		final TreeSet<String> abilities = new TreeSet<>();
		for (final CAbility ability : unit.getAbilities()) {
			String text = ability.getClass().getSimpleName();
			if (ability instanceof CLevelingAbility) {
				text += " level " + ((CLevelingAbility) ability).getLevel();
			}
			if (ability instanceof CAutocastAbility) {
				text += " autocast " + ((CAutocastAbility) ability).isAutoCastOn();
			}
			abilities.add(text);
		}
		return numbers.append(' ').append(abilities).toString();
	}

	@Test
	void unitsAreAlikeHoweverTheyCame() throws IOException {
		final List<String> wrong = new ArrayList<>();
		String plain = null;
		// the levels a script sets one after the other, the last one stays; a second digit is the level of the spell upgrade
		for (final int[] levels : new int[][] { { 0 }, { 1 }, { 3 }, { 1, 2, 3 }, { 3, 1 }, { 2, 0 }, { 3, 0, 2 } }) {
			final ContinuedGame game = new ContinuedGame(new Camp());
			game.playTo(3);
			final CUnit old = game.place("x001", 0, 900, 900);
			final CUnit barracks = game.place("x0b1", 0, 1400, 1400);
			game.game.getPlayer(0).setUnitFoodMade(barracks, 50);
			game.game.getPlayer(0).setGold(500);
			game.playTo(6);
			for (final int level : levels) {
				game.game.getPlayer(0).setTechResearched(game.game, TECH, level);
				game.game.getPlayer(0).setTechResearched(game.game, SPELL_TECH, level);
			}
			final String name = "levels " + levels[levels.length - 1] + " of " + levels.length + " ";
			final String expected = numbers(old);
			if (plain == null) {
				plain = expected;
			}
			else if (levels[levels.length - 1] == 0) {
				assertEquals(plain, expected, name + "after losing them");
			}
			else {
				assertNotEquals(plain, expected, "the upgrades do nothing");
			}
			game.call("CreateUnit", game.game.getPlayer(0), PRIEST.getValue(), 700f, 900f, 0f);
			same(wrong, name + "by script", expected, newest(game, PRIEST));
			game.call("CreateUnit", game.game.getPlayer(1), PRIEST.getValue(), 700f, 700f, 0f);
			final CUnit foreign = newest(game, PRIEST);
			game.call("SetUnitOwner", foreign, game.game.getPlayer(0), true);
			same(wrong, name + "from another player", expected, foreign);
			game.call("SetUnitOwner", foreign, game.game.getPlayer(1), true);
			same(wrong, name + "and given back", plain, foreign);
			game.call("IssueImmediateOrderById", barracks, PRIEST.getValue());
			game.playTo(50);
			final CUnit trained = newest(game, PRIEST);
			if (trained == foreign) {
				wrong.add(name + "nothing was trained");
			}
			same(wrong, name + "trained", expected, trained);
			same(wrong, name + "the old one later", expected, old);
			old.setTypeId(game.game, War3ID.fromString("x002"), true);
			old.setTypeId(game.game, PRIEST, true);
			same(wrong, name + "out of another type", expected, old);
			for (final int level : new int[] { 3, 1 }) {
				game.game.getPlayer(0).setTechResearched(game.game, TECH, level);
				game.game.getPlayer(0).setTechResearched(game.game, SPELL_TECH, level);
				same(wrong, name + "then " + level, numbers(trained), old);
			}
		}
		assertEquals("", String.join("\n", wrong));
	}

	private static void same(final List<String> wrong, final String name, final String expected, final CUnit unit) {
		final String found = numbers(unit);
		if (!expected.equals(found)) {
			wrong.add(name + ":\n  " + expected + "\n  " + found);
		}
	}
}
