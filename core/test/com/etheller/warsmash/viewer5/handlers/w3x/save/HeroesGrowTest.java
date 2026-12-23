package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitStateListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CStoredUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** Heroes on their way from the first level to the last: experience, skills, attributes, other types, the game cache. */
class HeroesGrowTest {
	private static class Heroes extends ContinuedGame.Story {
		private final String misc;
		/** What a script does in the event it tells of. */
		private Runnable whenDead;

		private Heroes(final String... misc) {
			this.misc = String.join("\n", misc);
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String hero = String.join("\n", OldSaveWorld.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17",
					"STRplus=2.7", "AGIplus=1.5", "INTplus=1.8", "manaN=100", "regenMana=0.7", "nameCount=1", "fused=5",
					"");
			return String.join("\n", "[Xh01]", hero + "Primary=STR", "Propernames=First", "abilList=AInv",
					"heroAbilList=AHs1,AHs2,AHs3", "[Xh02]", hero + "Primary=AGI", "Propernames=Other", "abilList=AInv",
					"heroAbilList=AHs2", "[x001]", OldSaveWorld.FIGHTER, "acquire=0", "[x0tw]", "isbldg=1",
					"defType=fort", "collision=36", "targType=structure", "pathTex=own4", "HP=500", "type=mechanical",
					"level=1", "race=human", "death=2");
		}

		@Override
		String items() {
			return String.join("\n", "[xi01]", "HP=75", "droppable=1", "abilList=AI01", "class=Permanent", "[xi02]",
					"HP=75", "droppable=1", "abilList=AI02", "class=Permanent", "[xi03]", "HP=75", "droppable=1",
					"abilList=AI03", "class=PowerUp", "powerup=1", "usable=1", "uses=1", "perishable=1");
		}

		@Override
		String abilities() {
			final String skill = "\ncode=AIab\nhero=1\nlevels=3\nreqLevel=1\nlevelSkip=2";
			return String.join("\n", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1",
					"DataE1=1", "[AHs1]" + skill, "DataA1=1", "DataA2=2", "DataA3=3", "[AHs2]" + skill, "DataB1=1",
					"DataB2=2", "DataB3=3", "[AHs3]", "code=AIab", "hero=1", "levels=1", "reqLevel=6", "DataC1=5",
					"[AI01]", "code=AIab", "levels=1", "DataA1=6", "DataB1=5", "DataC1=4", "[AI02]", "code=AIab",
					"levels=1", "DataA1=-7", "DataB1=-3", "DataC1=-40", "[AI03]", "code=AIem", "levels=1", "DataA1=100", "[Aamk]", "code=Aamk", "levels=3", "DataA1=3",
					"DataB1=4", "DataC1=5", "DataA2=6", "DataB2=8", "DataC2=10", "DataA3=9", "DataB3=12", "DataC3=15");
		}

		@Override
		String misc() {
			return String.join("\n", "HeroReviveLifeFactor=1", "FoodCeiling=100", "GrantNormalXPFormulaA=1",
					"GrantNormalXPFormulaB=5", "GrantNormalXPFormulaC=5", "GrantHeroXPFormulaA=1",
					"GrantHeroXPFormulaC=100", "SummonedKillFactor=0.5", this.misc);
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			if (what.equals("dead") && (this.whenDead != null)) {
				this.whenDead.run();
			}
		}

		@Override
		String script() {
			final StringBuilder script = new StringBuilder();
			for (final String declared : new String[] { "SetHeroLevel takes unit u, integer n, boolean b returns nothing",
					"AddHeroXP takes unit u, integer n, boolean b returns nothing",
					"SetHeroXP takes unit u, integer n, boolean b returns nothing",
					"SuspendHeroXP takes unit u, boolean b returns nothing",
					"UnitModifySkillPoints takes unit u, integer n returns boolean",
					"UnitStripHeroLevel takes unit u, integer n returns boolean",
					"SelectHeroSkill takes unit u, integer id returns nothing",
					"UnitAddAbility takes unit u, integer id returns boolean",
					"UnitRemoveAbility takes unit u, integer id returns boolean",
					"UnitMakeAbilityPermanent takes unit u, boolean b, integer id returns boolean",
					"ReviveHero takes unit u, real x, real y, boolean b returns boolean",
					"KillUnit takes unit u returns nothing", "RemoveUnit takes unit u returns nothing",
					"ShowUnit takes unit u, boolean b returns nothing",
					"UnitAddItem takes unit u, item i returns boolean",
					"UnitRemoveItem takes unit u, item i returns nothing",
					"SetHeroStr takes unit u, integer n, boolean b returns nothing",
					"SetHeroAgi takes unit u, integer n, boolean b returns nothing",
					"SetHeroInt takes unit u, integer n, boolean b returns nothing",
					"SetUnitOwner takes unit u, player p, boolean b returns nothing",
					"SetPlayerHandicapXP takes player p, real r returns nothing" }) {
				script.append("native ").append(declared).append('\n');
			}
			return script.append(String.join("\n", "function Dead takes nothing returns nothing", "call Say(\"dead\")",
					"endfunction", "function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent("
							+ JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH.getEventId() + "), null)",
					"call TriggerAddAction(t, function Dead)", "call HearAllUnits()", "set t = null", "endfunction", ""))
					.toString();
		}
	}

	private static int id(final String id) {
		return War3ID.fromString(id).getValue();
	}

	private static ContinuedGame game(final Heroes story) throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(2);
		return game;
	}

	private static CItem item(final ContinuedGame game, final String type) {
		return game.game.createItem(War3ID.fromString(type), 600, 600);
	}

	private static void turnInto(final ContinuedGame game, final CUnit hero, final String type) {
		hero.setTypeId(game.game, War3ID.fromString(type), false);
	}

	private static String state(final CUnit hero) {
		final CAbilityHero data = hero.getHeroData();
		return data.getHeroLevel() + " xp " + data.getXp() + " points " + data.getSkillPoints() + " skills "
				+ hero.getAbilityLevel(War3ID.fromString("AHs1")) + hero.getAbilityLevel(War3ID.fromString("AHs2"))
				+ hero.getAbilityLevel(War3ID.fromString("AHs3"));
	}

	/** All that comes of the attributes. */
	private static String numbers(final CUnit hero) {
		final CAbilityHero data = hero.getHeroData();
		final CUnitAttack attack = hero.getUnitSpecificAttacks().get(0);
		final Object stats = TestObjects.get(hero, "stats");
		return data.getStrength().getDisplayText() + " " + data.getAgility().getDisplayText() + " "
				+ data.getIntelligence().getDisplayText() + " life " + hero.getMaximumLife() + " mana "
				+ hero.getMaximumMana() + " damage " + attack.getMinDamageDisplay() + " "
				+ attack.getTotalTemporaryDamageBonus() + " every " + attack.getCooldownTime() + " armour "
				+ hero.getCurrentDefenseDisplay() + " " + hero.getTemporaryDefenseBonus() + " regeneration "
				+ TestObjects.get(stats, "currentLifeRegenPerTick") + " "
				+ TestObjects.get(stats, "currentManaRegenPerTick");
	}

	private static int dead(final ContinuedGame game) {
		int count = 0;
		for (final String said : game.said) {
			if (said.endsWith(": dead")) {
				count++;
			}
		}
		return count;
	}

	/** The experience two heroes get of a unit that dies beside the first of them. */
	private static String experience(final boolean global, final String how) throws IOException {
		final ContinuedGame game = game(new Heroes("GlobalExperience=" + (global ? 1 : 0)));
		final boolean ally = how.contains("ally");
		final boolean far = how.contains("far");
		final CUnit first = game.place("Xh01", 0, far ? 3800 : 1000, far ? 3800 : 1000);
		final CUnit second = game.place("Xh02", ally ? 2 : 0, far ? 3700 : 1100, far ? 3800 : 1100);
		if (ally) {
			game.game.getPlayer(0).setAlliance(2, CAllianceType.PASSIVE, true);
			game.game.getPlayer(2).setAlliance(0, CAllianceType.PASSIVE, true);
			game.game.getPlayer(0).setAlliance(2, CAllianceType.SHARED_XP, how.contains("sharing"));
		}
		final CUnit killer = game.place(how.contains("by tower") ? "x0tw" : "x001", 0, 1050, 1000);
		final CUnit victim = game.place(how.startsWith("hero") ? "Xh02" : how.startsWith("building") ? "x0tw" : "x001",
				how.startsWith("own") ? 0 : how.startsWith("creep") ? 12 : 1, 1200, 1000);
		game.playTo(4);
		if (how.startsWith("illusion")) {
			victim.makeIllusion(game.game, 1, 1, War3ID.fromString("BIil"));
		}
		if (how.startsWith("summoned")) {
			victim.addClassification(CUnitClassification.SUMMONED);
		}
		if (how.contains("second dead")) {
			game.call("KillUnit", second);
		}
		if (how.contains("second hidden")) {
			game.call("ShowUnit", second, false);
		}
		if (how.contains("second suspended")) {
			game.call("SuspendHeroXP", second, true);
		}
		if (how.contains("second at the top")) {
			game.call("SetHeroLevel", second, 10, false);
		}
		if (how.contains("half")) {
			game.call("SetPlayerHandicapXP", game.game.getPlayer(0), 0.5f);
		}
		if (how.contains("by one gone")) {
			game.call("RemoveUnit", killer);
			game.playTo(8);
		}
		final int before = first.getHeroData().getXp();
		final int secondBefore = second.getHeroData().getXp();
		victim.setLife(game.game, 1);
		victim.damage(game.game, killer, new CGenericDamageFlags(true, false),
				CAttackType.NORMAL, CDamageType.NORMAL, null, 50);
		assertTrue(victim.isDead());
		final String gained = (first.getHeroData().getXp() - before) + "+" + (second.getHeroData().getXp() - secondBefore);
		game.close();
		return gained;
	}

	@Test
	void experienceGoesToTheHeroesNear() throws IOException {
		assertEquals("20+20", experience(false, "unit"));
		assertEquals("50+50", experience(false, "hero"));
		assertEquals("10+10", experience(false, "summoned"));
		assertEquals("16+16", experience(false, "creep"));
		assertEquals("12+12", experience(false, "building"));
		assertEquals("0+0", experience(false, "illusion"));
		assertEquals("0+0", experience(false, "own unit"));
		assertEquals("0+0", experience(false, "unit by tower"));
		assertEquals("20+20", experience(false, "unit by one gone"));
		assertEquals("40+0", experience(false, "unit, second of an ally"));
		assertEquals("20+20", experience(false, "unit, second of an ally sharing"));
		assertEquals("40+0", experience(false, "unit, second dead"));
		assertEquals("40+0", experience(false, "unit, second hidden"));
		assertEquals("40+0", experience(false, "unit, second suspended"));
		assertEquals("40+0", experience(false, "unit, second at the top"));
		assertEquals("10+10", experience(false, "unit, half"));
		assertEquals("0+0", experience(false, "unit, both far"));
		assertEquals("20+20", experience(true, "unit, both far"));
	}

	@Test
	void aTomeGivesAllItsExperienceWhateverTheHandicap() throws IOException {
		final ContinuedGame game = game(new Heroes());
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		game.call("SetPlayerHandicapXP", game.game.getPlayer(0), 0.5f);
		game.call("UnitAddItem", hero, item(game, "xi03"));
		assertEquals(100, hero.getHeroData().getXp());
		assertEquals("10+10", experience(false, "unit, half"));
	}

	@Test
	void hugeExperienceIsCountedToThePoint() throws IOException {
		final ContinuedGame game = game(new Heroes("NeedHeroXP=20000001"));
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		game.call("SetHeroLevel", hero, 2, true);
		assertEquals("2 xp 20000001 points 2 skills 000", state(hero));
		game.call("AddHeroXP", hero, 2, true);
		assertEquals(20000003, hero.getHeroData().getXp());
		game.call("AddHeroXP", hero, Integer.MIN_VALUE, true);
		game.call("SetHeroXP", hero, 20000005, true);
		assertEquals("2 xp 20000005 points 2 skills 000", state(hero));
		game.call("AddHeroXP", hero, Integer.MAX_VALUE, true);
		assertEquals(10, hero.getHeroData().getHeroLevel());
	}

	@Test
	void aHeroWithoutLifeLeftDiesOnceAndStaysDead() throws IOException {
		for (final int strength : new int[] { -24, -25, -1000 }) {
			final ContinuedGame game = game(new Heroes());
			final CUnit hero = game.place("Xh01", 0, 1000, 1000);
			game.playTo(4);
			game.call("SetHeroStr", hero, -23, true);
			assertEquals(25, hero.getMaximumLife());
			assertFalse(hero.isDead());
			game.call("SetHeroStr", hero, strength, true);
			assertTrue(hero.isDead());
			assertEquals(1, dead(game));
			game.call("SetHeroStr", hero, strength - 1, true);
			game.call("SetHeroLevel", hero, 3, true);
			game.call("SetHeroStr", hero, 27, true);
			assertTrue(hero.isDead());
			assertEquals(1275, hero.getMaximumLife());
			game.playTo(30);
			assertTrue(hero.isDead());
			assertEquals(1, dead(game));
			assertTrue(((BooleanJassValue) game.call("ReviveHero", hero, 1000f, 1000f, false)).getValue());
			assertEquals(1275, hero.getLife());
			game.close();
		}
	}

	@Test
	void aHeroDiesOfWhatItCarries() throws IOException {
		final ContinuedGame game = game(new Heroes());
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		game.call("UnitAddItem", hero, item(game, "xi02"));
		assertFalse(hero.isDead());
		assertEquals(150, hero.getLife());
		game.call("UnitAddItem", hero, item(game, "xi02"));
		assertTrue(hero.isDead());
		assertEquals(1, dead(game));
	}

	@Test
	void attributesSetInTheDeathTheyBringAreKept() throws IOException {
		final Heroes story = new Heroes();
		final ContinuedGame game = game(story);
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		final CUnit other = game.place("Xh01", 0, 1300, 1000);
		story.whenDead = () -> game.call("SetHeroAgi", hero, 60, true);
		game.call("SetHeroStr", hero, -100, true);
		assertEquals(1, dead(game));
		game.call("SetHeroAgi", other, 60, true);
		assertEquals(other.getCurrentDefenseDisplay(), hero.getCurrentDefenseDisplay());
		game.call("SetHeroStr", hero, 22, true);
		assertEquals(numbers(other), numbers(hero));
	}

	@Test
	void attributesOfABuffEndInAnotherFormToo() throws IOException {
		final ContinuedGame game = game(new Heroes());
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		final String bare = numbers(hero);
		game.call("UnitAddAbility", hero, id("Aamk"));
		game.call("UnitMakeAbilityPermanent", hero, true, id("Aamk"));
		final String blessed = numbers(hero);
		turnInto(game, hero, "x001");
		game.call("UnitRemoveAbility", hero, id("Aamk"));
		turnInto(game, hero, "Xh01");
		assertEquals(bare, numbers(hero));
		turnInto(game, hero, "x001");
		game.call("UnitAddAbility", hero, id("Aamk"));
		game.call("UnitMakeAbilityPermanent", hero, true, id("Aamk"));
		turnInto(game, hero, "Xh01");
		assertEquals(blessed, numbers(hero));
	}

	@Test
	void skillsForgottenInAnotherFormTakeTheirBonusOnce() throws IOException {
		final ContinuedGame game = game(new Heroes());
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		game.call("SetHeroLevel", hero, 6, true);
		final String bare = numbers(hero);
		for (final String skill : new String[] { "AHs1", "AHs1", "AHs2", "AHs3" }) {
			game.call("SelectHeroSkill", hero, id(skill));
		}
		assertEquals("6 xp 2000 points 2 skills 211", state(hero));
		turnInto(game, hero, "x001");
		hero.getHeroData().retrain(game.game, hero);
		turnInto(game, hero, "Xh01");
		assertEquals("6 xp 2000 points 6 skills 000", state(hero));
		assertEquals(bare, numbers(hero));
	}

	@Test
	void theInterfaceIsToldOfAttributesAndSkillLevels() throws IOException {
		final ContinuedGame game = game(new Heroes());
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		final List<String> told = new ArrayList<>();
		hero.addStateListener((CUnitStateListener) Proxy.newProxyInstance(HeroesGrowTest.class.getClassLoader(),
				new Class<?>[] { CUnitStateListener.class }, (proxy, method, args) -> {
					if (method.getDeclaringClass() == Object.class) {
						return method.getName().equals("equals") ? (Object) (proxy == args[0]) : (Object) 1;
					}
					told.add(method.getName());
					return null;
				}));
		game.playTo(6);
		game.call("SetHeroLevel", hero, 5, true);
		game.call("SelectHeroSkill", hero, id("AHs1"));
		for (final Object[] change : new Object[][] { { "SelectHeroSkill", id("AHs1") }, { "SetHeroStr", 40 },
				{ "SetHeroAgi", 40 }, { "SetHeroInt", 40 } }) {
			told.clear();
			if (change[0].equals("SelectHeroSkill")) {
				game.call("SelectHeroSkill", hero, change[1]);
			}
			else {
				game.call((String) change[0], hero, change[1], true);
			}
			assertTrue(told.contains("heroStatsChanged"), change[0] + " " + told);
		}
	}

	@Test
	void attributesComeBackToTheSameNumbersInEveryOrder() throws IOException {
		for (int seed = 0; seed < 6; seed++) {
			final ContinuedGame game = game(new Heroes());
			final CUnit hero = game.place("Xh01", 0, 600, 600);
			final CUnit twin = game.place("Xh01", 0, 3400, 3400);
			final Random random = new Random(seed);
			final CItem[] items = { item(game, "xi01"), item(game, "xi02"), item(game, "xi01") };
			boolean blessed = false;
			for (int i = 0; i < 300; i++) {
				final int what = random.nextInt(14);
				if (what < 3) {
					if (hero.getInventoryData() != null) {
						game.call(hero.getInventoryData().getSlot(items[what]) >= 0 ? "UnitRemoveItem" : "UnitAddItem", hero,
								items[what]);
					}
				}
				else if (what < 6) {
					game.call(new String[] { "SetHeroStr", "SetHeroAgi", "SetHeroInt" }[what - 3], hero,
							60 + random.nextInt(200), true);
				}
				else if (what == 6) {
					game.call("SetHeroLevel", hero, 1 + random.nextInt(10), true);
				}
				else if (what == 7) {
					game.call("UnitStripHeroLevel", hero, random.nextInt(3));
				}
				else if (what == 8) {
					game.call("SelectHeroSkill", hero, id("AHs" + (1 + random.nextInt(3))));
				}
				else if (what < 11) {
					game.call(blessed ? "UnitRemoveAbility" : "UnitAddAbility", hero, id("Aamk"));
					blessed = !blessed;
					if (blessed) {
						game.call("UnitMakeAbilityPermanent", hero, true, id("Aamk"));
					}
				}
				else if (what == 11) {
					turnInto(game, hero, new String[] { "Xh01", "Xh02", "x001" }[random.nextInt(3)]);
				}
				else if (what == 12) {
					game.call("SetUnitOwner", hero, game.game.getPlayer(random.nextInt(2)), true);
				}
				else {
					hero.getHeroData().retrain(game.game, hero);
				}
				assertFalse(hero.isDead());
				if ((i % 20) == 0) {
					game.playTo(game.game.getGameTurnTick() + 1);
				}
			}
			turnInto(game, hero, "Xh01");
			game.call("SetUnitOwner", hero, game.game.getPlayer(0), true);
			game.call("SetHeroStr", hero, 300, true);
			if (blessed) {
				game.call("UnitRemoveAbility", hero, id("Aamk"));
			}
			for (final CItem item : items) {
				if (hero.getInventoryData().getSlot(item) >= 0) {
					game.call("UnitRemoveItem", hero, item);
				}
			}
			for (final CUnit one : new CUnit[] { hero, twin }) {
				one.getHeroData().retrain(game.game, one);
				game.call("SetHeroLevel", one, 10, true);
				game.call("SetHeroStr", one, 50, true);
				game.call("SetHeroAgi", one, 40, true);
				game.call("SetHeroInt", one, 45, true);
			}
			assertEquals(numbers(twin), numbers(hero), "seed " + seed);
			assertEquals("[" + twin + ", " + hero + "]", game.game.getPlayerHeroes(0).toString());
			game.close();
		}
	}

	@Test
	void aStoredHeroComesBackInTheNextMission() throws IOException {
		final byte[] caches = CGameCache.snapshot();
		final byte[][] written = new byte[1][];
		CGameCache.setDisk(new CGameCache.Disk() {
			@Override
			public byte[] read() {
				return written[0];
			}

			@Override
			public boolean write(final byte[] bytes) {
				written[0] = bytes;
				return true;
			}
		});
		try {
			final ContinuedGame game = game(new Heroes());
			final CUnit hero = game.place("Xh01", 0, 1000, 1000);
			game.call("SetHeroLevel", hero, 10, true);
			for (final String skill : new String[] { "AHs1", "AHs1", "AHs3" }) {
				game.call("SelectHeroSkill", hero, id(skill));
			}
			game.call("SetHeroStr", hero, 80, true);
			game.call("UnitAddItem", hero, item(game, "xi01"));
			final CGameCache cache = new CGameCache("Heroes.w3v");
			assertTrue(cache.storeUnit("mission", "hero", new CStoredUnit(hero)));
			assertTrue(cache.save());
			CGameCache.reloadAllFromDisk();
			final CStoredUnit stored = new CGameCache("Heroes.w3v").getUnit("mission", "hero");
			final ContinuedGame next = game(new Heroes());
			final CUnit restored = stored.restore(next.game, 0, 1000, 1000, 0);
			assertEquals(state(hero), state(restored));
			assertEquals(numbers(hero), numbers(restored));
			assertEquals("[" + restored + "]", next.game.getPlayerHeroes(0).toString());
			// A mission with a lower last level: the experience is what that level starts at.
			final ContinuedGame lower = game(new Heroes("MaxHeroLevel=5"));
			final CUnit cut = stored.restore(lower.game, 0, 1000, 1000, 0);
			assertEquals("5 xp 1400 points 4 skills 201", state(cut));
			game.close();
			next.close();
			lower.close();
		}
		finally {
			CGameCache.setDisk(null);
			CGameCache.restoreSnapshot(caches);
		}
	}

	private static final class Life extends Heroes {
		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("Xh01", 0, 600, 600);
				game.place("Xh01", 0, 900, 600);
				game.place("Xh02", 0, 1200, 600);
				item(game, "xi01");
				item(game, "xi02");
				return;
			}
			if ((step < 5) || (step > 75) || ((step % 5) != 0)) {
				return;
			}
			// Between the steps 40 and 50 the first one is of another type.
			final CUnit second = game.unit("Xh01", 0, (step == 45) || (step == 50) || (step > 60) ? 0 : 1);
			final CUnit hero = step < 45 ? game.unit("Xh01", 0, 0) : null;
			switch (step) {
			case 5:
				game.call("SetHeroLevel", hero, 4, true);
				game.call("SelectHeroSkill", hero, id("AHs1"));
				game.call("AddHeroXP", second, 250, true);
				break;
			case 10:
				game.call("UnitAddItem", hero, game.item(0));
				game.call("SelectHeroSkill", hero, id("AHs1"));
				game.call("SetPlayerHandicapXP", game.game.getPlayer(0), 0.5f);
				break;
			case 15:
				game.call("UnitAddAbility", hero, id("Aamk"));
				game.call("UnitMakeAbilityPermanent", hero, true, id("Aamk"));
				game.call("SuspendHeroXP", second, true);
				break;
			case 20:
				game.call("KillUnit", game.place("x001", 1, 700, 700));
				game.call("SetHeroStr", hero, 60, true);
				break;
			case 25:
				game.call("UnitStripHeroLevel", hero, 2);
				hero.getHeroData().retrain(game.game, hero);
				break;
			case 30:
				game.call("KillUnit", second);
				game.call("SetHeroLevel", second, 6, true);
				break;
			case 35:
				game.call("SetHeroLevel", hero, 10, true);
				game.call("SelectHeroSkill", hero, id("AHs3"));
				break;
			case 40:
				game.call("ReviveHero", second, 900f, 700f, false);
				turnInto(game, hero, "x001");
				break;
			case 45:
				game.call("AddHeroXP", game.unit("x001", 0, 0), -300, true);
				game.call("UnitRemoveAbility", game.unit("x001", 0, 0), id("Aamk"));
				break;
			case 50:
				turnInto(game, game.unit("x001", 0, 0), "Xh01");
				break;
			case 55:
				new CStoredUnit(game.unit("Xh01", 0, 0)).restore(game.game, 0, 1500, 700, 0);
				break;
			case 60:
				game.call("SetUnitOwner", second, game.game.getPlayer(1), true);
				break;
			case 65:
				game.call("SetHeroStr", game.unit("Xh01", 0, 0), -200, true);
				break;
			case 70:
				game.call("SetHeroStr", game.unit("Xh01", 0, 0), 30, true);
				game.call("RemoveUnit", game.unit("Xh02", 0, 0));
				break;
			default:
				game.call("ReviveHero", game.unit("Xh01", 0, 0), 900f, 900f, false);
				break;
			}
		}
	}

	@Test
	void heroesGoOnTheSameFromASave() throws IOException {
		assertEquals("", ContinuedGame.differences(new Life(), 4, 80, 4, 110));
	}
}
