package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** Heroes a script levels, strips, teaches, kills and brings back. */
class HeroesByScriptTest {
	private static final class Heroes extends ContinuedGame.Story {
		private CUnit revivedInItsStart;

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			final CUnit hero = this.revivedInItsStart;
			if (what.equals("start") && (hero != null)) {
				this.revivedInItsStart = null;
				game.call("ReviveHero", hero, 1500f, 1500f, false);
			}
		}

		@Override
		String units() {
			final String hero = String.join("\n", OldSaveWorld.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17",
					"STRplus=2.7", "AGIplus=1.5", "INTplus=1.8", "Primary=STR", "manaN=100", "Propernames=First,Second",
					"nameCount=2", "fused=5", "goldcost=400", "bldtm=4", "");
			return String.join("\n", "[Xh01]", hero + "heroAbilList=AHs1,AHs2", "[Xh02]", hero + "heroAbilList=AHs1,AHs2",
					"[x001]", OldSaveWorld.FIGHTER, "acquire=0", "[x0b4]", "isbldg=1", "defType=fort", "collision=72",
					"sight=900", "nsight=600", "targType=structure", "type=mechanical", "pathTex=own4", "race=human",
					"death=2", "HP=1500", "Revive=1");
		}

		@Override
		String abilities() {
			return String.join("\n", "[AHs1]", "code=AIab", "hero=1", "levels=3", "reqLevel=1", "levelSkip=2", "DataA1=1", "DataA2=2",
					"DataA3=3", "[AHs2]", "code=AIab", "hero=1", "levels=3", "reqLevel=1", "levelSkip=2", "DataB1=1", "DataB2=2", "DataB3=3");
		}

		@Override
		String misc() {
			return String.join("\n", "ReviveBaseFactor=1", "ReviveTimeFactor=1", "ReviveMaxTimeFactor=2",
					"HeroMaxReviveTime=120", "ReviveMaxFactor=4", "FoodCeiling=100", "ReviveRefundRate=1", "HeroReviveLifeFactor=1");
		}

		@Override
		String script() {
			return String.join("\n", "native SetHeroLevel takes unit u, integer n, boolean b returns nothing",
					"native AddHeroXP takes unit u, integer n, boolean b returns nothing",
					"native UnitModifySkillPoints takes unit u, integer n returns boolean",
					"native UnitStripHeroLevel takes unit u, integer n returns boolean",
					"native SelectHeroSkill takes unit u, integer id returns nothing",
					"native UnitRemoveAbility takes unit u, integer id returns boolean",
					"native ReviveHero takes unit u, real x, real y, boolean b returns boolean",
					"native KillUnit takes unit u returns nothing", "native RemoveUnit takes unit u returns nothing",
					"function Start takes nothing returns nothing", "call Say(\"start\")", "endfunction",
					"function Finish takes nothing returns nothing", "call Say(\"finish\")", "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent("
							+ JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_START.getEventId() + "), null)",
					"call TriggerAddAction(t, function Start)", "set t = CreateTrigger()",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent("
							+ JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_FINISH.getEventId() + "), null)",
					"call TriggerAddAction(t, function Finish)", "set t = null", "endfunction", "");
		}
	}

	private static final int S1 = War3ID.fromString("AHs1").getValue();
	private static final int S2 = War3ID.fromString("AHs2").getValue();

	private static String state(final CUnit hero) {
		final CAbilityHero data = hero.getHeroData();
		return data.getHeroLevel() + " xp " + data.getXp() + " points " + data.getSkillPoints() + " skills "
				+ hero.getAbilityLevel(new War3ID(S1)) + "/" + hero.getAbilityLevel(new War3ID(S2)) + " attributes "
				+ data.getStrength().getCurrent() + "/" + data.getAgility().getCurrent() + "/"
				+ data.getIntelligence().getCurrent() + " life " + hero.getMaximumLife() + " mana " + hero.getMaximumMana();
	}

	private static ContinuedGame game(final Heroes story) throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(2);
		return game;
	}

	@Test
	void levelsGoneUpAndDownLeaveNothing() throws IOException {
		final ContinuedGame game = game(new Heroes());
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		assertEquals("1 xp 0 points 1 skills 0/0 attributes 22/13/17 life 1150 mana 355", state(hero));
		game.call("SetHeroLevel", hero, 3, true);
		assertEquals("3 xp 500 points 3 skills 0/0 attributes 27/16/20 life 1275 mana 400", state(hero));
		game.call("SetHeroLevel", hero, 2, true);
		assertEquals("3 xp 500 points 3 skills 0/0 attributes 27/16/20 life 1275 mana 400", state(hero));
		game.call("SelectHeroSkill", hero, S1);
		game.call("SelectHeroSkill", hero, S2);
		game.call("SelectHeroSkill", hero, S1);
		game.call("SelectHeroSkill", hero, S1);
		assertEquals("3 xp 500 points 0 skills 2/1 attributes 27/18/21 life 1275 mana 415", state(hero));
		// Beyond the highest level the hero keeps the experience that one starts at.
		game.call("AddHeroXP", hero, 1000000, true);
		game.call("SetHeroLevel", hero, 50, true);
		assertEquals("10 xp 5400 points 3 skills 2/1 attributes 46/28/34 life 1750 mana 610", state(hero));
		hero.kill(game.game);
		assertTrue(((BooleanJassValue) game.call("ReviveHero", hero, 1000f, 1000f, false)).getValue());
		assertEquals("10 xp 5400 points 3 skills 2/1 attributes 46/28/34 life 1750 mana 610", state(hero));
		game.call("UnitStripHeroLevel", hero, 100);
		assertEquals("1 xp 0 points 0 skills 0/0 attributes 22/13/17 life 1150 mana 355", state(hero));
		game.call("UnitModifySkillPoints", hero, -100);
		assertEquals(0, hero.getHeroData().getSkillPoints());
	}

	@Test
	void aSkillAScriptTakesAwayIsNotLearnedAnyMore() throws IOException {
		final ContinuedGame game = game(new Heroes());
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		game.call("SetHeroLevel", hero, 3, true);
		game.call("SelectHeroSkill", hero, S1);
		game.call("SelectHeroSkill", hero, S1);
		game.call("SelectHeroSkill", hero, S2);
		game.call("UnitRemoveAbility", hero, S1);
		final String without = "3 xp 500 points 0 skills 0/1 attributes 27/16/21 life 1275 mana 415";
		assertEquals(without, state(hero));
		hero.setTypeId(game.game, War3ID.fromString("x001"), false);
		hero.setTypeId(game.game, War3ID.fromString("Xh01"), false);
		assertEquals(without, state(hero));
		// Only the points of the skill it still has come back.
		hero.getHeroData().retrain(game.game, hero);
		assertEquals("3 xp 500 points 1 skills 0/0 attributes 27/16/20 life 1275 mana 400", state(hero));
		game.call("SelectHeroSkill", hero, S1);
		assertEquals("3 xp 500 points 0 skills 1/0 attributes 27/17/20 life 1275 mana 400", state(hero));
	}

	private static CUnit altar(final ContinuedGame game, final float y) {
		final CUnit altar = game.place("x0b4", 0, 600, y);
		game.game.getPlayer(0).setUnitFoodMade(altar, 40);
		game.game.getPlayer(0).setGold(5000);
		game.game.getPlayer(0).setLumber(5000);
		return altar;
	}

	private static int counted(final ContinuedGame game) {
		return game.game.getPlayer(0).getTechtreeUnlocked(War3ID.fromString("Xh01"));
	}

	@Test
	void aHeroAScriptBringsBackLeavesTheQueueOfItsAltar() throws IOException {
		final ContinuedGame game = game(new Heroes());
		final CUnit altar = altar(game, 1024);
		final CUnit first = game.place("Xh01", 0, 1000, 1000);
		final CUnit second = game.place("Xh01", 0, 1200, 1000);
		final int counted = counted(game);
		first.kill(game.game);
		second.kill(game.game);
		game.playTo(100);
		altar.queueRevivingHero(game.game, first);
		altar.queueRevivingHero(game.game, second);
		game.playTo(110);
		game.call("ReviveHero", first, 2000f, 2000f, false);
		assertFalse(first.isDead());
		assertEquals(10, game.game.getPlayer(0).getFoodUsed());
		game.playTo(400);
		assertFalse(second.isDead());
		assertEquals(2000, first.getX(), 1);
		assertEquals(10, game.game.getPlayer(0).getFoodUsed());
		assertEquals(counted, counted(game));
	}

	@Test
	void anAltarWhoseHeroAScriptRemovesGoesOnWithTheNext() throws IOException {
		final ContinuedGame game = game(new Heroes());
		final CUnit altar = altar(game, 1024);
		final CUnit first = game.place("Xh01", 0, 1000, 1000);
		final CUnit second = game.place("Xh01", 0, 1200, 1000);
		first.kill(game.game);
		second.kill(game.game);
		game.playTo(100);
		altar.queueRevivingHero(game.game, first);
		altar.queueRevivingHero(game.game, second);
		game.playTo(110);
		game.call("RemoveUnit", first);
		game.playTo(400);
		assertFalse(second.isDead());
		assertEquals(5, game.game.getPlayer(0).getFoodUsed());
	}

	@Test
	void aHeroRevivedInTheEventOfItsRevivalIsRevivedOnce() throws IOException {
		final Heroes story = new Heroes();
		final ContinuedGame game = game(story);
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		final int counted = counted(game);
		hero.kill(game.game);
		game.playTo(100);
		story.revivedInItsStart = hero;
		game.call("ReviveHero", hero, 2000f, 2000f, false);
		assertEquals(1500, hero.getX(), 1);
		assertEquals(counted, counted(game));
		assertEquals("[100: start, 100: start, 100: finish]", game.said.toString());
	}
}
