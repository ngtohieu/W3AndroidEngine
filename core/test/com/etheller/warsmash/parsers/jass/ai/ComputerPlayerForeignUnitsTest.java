package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.orderOf;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.run;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.ai.ComputerPlayersEconomyTest.Match;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;

/**
 * Units a computer player gets without making them: given by a trigger, a spell or a rescue (all three change the
 * owner), hired, summoned, raised again, and the heroes of a tavern. They come while its group is on the march.
 */
class ComputerPlayerForeignUnitsTest {
	private static final int SECOND = ComputerPlayersEnduranceTest.SECOND;
	private static final War3ID TIMED_LIFE = War3ID.fromString("BHwe");

	private Match match;
	private AIController ai;
	private CUnit shop;

	@BeforeEach
	void onTheMarch() throws Exception {
		this.match = new Match(0, true);
		this.match.game.getPlayer(1).setAiScript(null);
		this.ai = this.match.sides[0].ai;
		run(this.match.game, SECOND);
		this.ai.createCaptains();
		for (int i = 0; i < 4; i++) {
			unit("ha01", 0, 1700 + (i * 60), 1000);
		}
		this.shop = unit("tavn", 15, 2000, 1700);
		unit("altr", 0, 1700, 1700);
		for (int i = 0; i < 6; i++) {
			unit("farm", 0, 600 + (i * 150), 1900);
		}
		this.match.game.getPlayer(0).setGold(9000);
		this.match.game.getPlayer(0).setLumber(9000);
		run(this.match.game, 5 * SECOND);
		assertTrue(this.ai.addAssault(4, id("ha01")));
		this.ai.attackMoveXY(4000, 1200);
		run(this.match.game, 2 * SECOND);
	}

	private static int id(final String id) {
		return War3ID.fromString(id).getValue();
	}

	private CUnit unit(final String type, final int player, final float x, final float y) {
		return ComputerPlayerNativesTest.unit(this.match.game, type, player, x, y);
	}

	private CUnit given(final String type, final float x, final float y) {
		final CUnit unit = unit(type, 1, x, y);
		run(this.match.game, 1);
		unit.changeOwner(this.match.game, 0, true);
		return unit;
	}

	private CUnit bought(final String type) {
		final int before = this.match.game.getUnitsIncludingNew().size();
		this.shop.getFirstAbilityOfType(CAbilitySellUnits.class).beginNoTarget(this.match.game, this.shop, 0, id(type),
				false);
		final List<CUnit> units = this.match.game.getUnitsIncludingNew();
		assertEquals(before + 1, units.size(), type + " is sold");
		return units.get(units.size() - 1);
	}

	private void assertCounted(final String type, final int count) {
		assertEquals(count, this.ai.getUnitCount(id(type), false), type);
		assertEquals(count, this.ai.getUnitCount(id(type), true), type + " done");
	}

	@Test
	void givenAndHiredUnitsDefendUntilTheScriptAsksForThem() {
		final CUnit soldier = given("ha01", 1500, 1400);
		final CUnit creep = given("crp1", 1900, 1300);
		final CUnit hired = bought("merc");
		run(this.match.game, SECOND);
		assertCounted("ha01", 5);
		assertCounted("crp1", 1);
		assertCounted("merc", 1);
		assertEquals(1, this.ai.getTownUnitCount(id("merc"), 0, true));
		for (final CUnit unit : new CUnit[] { soldier, creep, hired }) {
			assertTrue(this.ai.defenseCaptain.isMember(unit), unit.getTypeId() + " waits with the defenders");
			assertFalse(this.ai.attackCaptain.isMember(unit), unit.getTypeId() + " does not run after the wave");
		}
		this.ai.initAssault();
		assertTrue(this.ai.addAssault(5, id("ha01")));
		assertTrue(this.ai.addAssault(1, id("crp1")));
		assertTrue(this.ai.addAssault(1, id("merc")));
		assertTrue(this.ai.attackCaptain.isMember(hired));
		// Later ones are not the computer player's to replace, and one nobody trains does not hold the script up.
		hired.setLife(this.match.game, 0);
		run(this.match.game, 5 * SECOND);
		assertCounted("merc", 0);
		assertFalse(this.ai.addAssault(1, id("merc")));
		assertFalse(this.ai.setProduce(1, id("merc"), -1));
		assertTrue(this.ai.setProduce(1, id("work"), -1), "the next in the list is made");
	}

	@Test
	void aWorkerAndAHallThatWereGivenAreUsed() {
		final CUnit worker = given("work", 1400, 1300);
		given("hall", 2000, 4800);
		this.ai.harvestWood(0, 20);
		run(this.match.game, 3 * SECOND);
		assertCounted("work", 6);
		assertCounted("hall", 2);
		assertTrue(this.ai.harvestJobs.containsKey(worker));
		assertFalse(this.ai.defenseCaptain.isMember(worker));
		assertEquals(2, this.ai.towns.size(), "a hall beside a mine makes a town");
		assertEquals(1, this.ai.getTownUnitCount(id("hall"), 1, true));
	}

	@Test
	void summonedUnitsFollowTheWaveOrStay() {
		final CUnit follows = unit("welm", 0, 1500, 1300);
		follows.add(this.match.game, new CBuffTimedLife(this.match.game.getHandleIdAllocator().createId(), TIMED_LIFE, 20,
				false, false));
		run(this.match.game, SECOND);
		assertCounted("welm", 1);
		assertTrue(this.ai.attackCaptain.isMember(follows));
		this.ai.setGroupTimedLife(false);
		final CUnit stays = unit("welm", 0, 1500, 1300);
		stays.add(this.match.game, new CBuffTimedLife(this.match.game.getHandleIdAllocator().createId(), TIMED_LIFE, 20,
				false, false));
		run(this.match.game, SECOND);
		assertEquals("none", orderOf(stays));
		this.ai.initAssault();
		this.ai.addAssault(2, id("welm"));
		assertFalse(this.ai.attackCaptain.isMember(stays));
		run(this.match.game, 25 * SECOND);
		assertCounted("welm", 0);
		assertTrue(this.ai.ignoredUnits.isEmpty());
	}

	@Test
	void aRaisedUnitBeginsAgainAmongTheDefenders() {
		final CUnit fallen = this.ai.attackCaptain.getMembers().get(0);
		fallen.setLife(this.match.game, 0);
		run(this.match.game, SECOND);
		assertCounted("ha01", 3);
		assertFalse(this.ai.attackCaptain.isMember(fallen));
		fallen.resurrect(this.match.game);
		run(this.match.game, SECOND);
		assertCounted("ha01", 4);
		assertTrue(this.ai.defenseCaptain.isMember(fallen));
		this.ai.initAssault();
		assertTrue(this.ai.addAssault(4, id("ha01")));
	}

	@Test
	void aHeroOfTheTavernLearnsFetchesItemsAndRisesAtTheAltar() {
		this.match.game.getPlayer(0).setTechtreeMaxAllowed(War3ID.fromString("HERO"), 1);
		// Nothing the wave wakes on its way is to call the hero away.
		ComputerPlayerNativesTest.loseEverything(this.match.game, 12, false);
		final CUnit hero = bought("NHro");
		run(this.match.game, SECOND);
		assertCounted("NHro", 1);
		assertEquals(0, hero.getHeroData().getSkillPoints(), "it takes a skill of its own when the script names another");
		assertFalse(this.ai.setProduce(1, id("Hero"), -1), "it takes the place of a hero of the altar");
		for (int i = 0; (i < 60) && !(AIUnits.isIdle(hero) && (hero.getY() < 1300)); i++) {
			run(this.match.game, SECOND);
		}
		final CItem item = this.match.game.createItem(War3ID.fromString("ring"), hero.getX(), hero.getY() + 300);
		run(this.match.game, 8 * SECOND);
		assertEquals(item, hero.getInventoryData().getItemInSlot(0));

		hero.setLife(this.match.game, 0);
		run(this.match.game, 5 * SECOND);
		assertCounted("NHro", 0);
		assertFalse(this.ai.setProduce(1, id("Hero"), -1), "a fallen hero keeps its place");
		assertTrue(this.ai.setProduce(1, id("NHro"), -1));
		assertEquals(1, this.ai.getUnitCount(id("NHro"), false), "on its way back");
		assertEquals(0, this.ai.getUnitCount(id("NHro"), true));
		run(this.match.game, 120 * SECOND);
		assertFalse(hero.isDead());
		assertCounted("NHro", 1);
		assertTrue(this.ai.defenseCaptain.isMember(hero));

		// Brought back at the tavern instead: there the hero stands up with no altar in between.
		hero.setLife(this.match.game, 0);
		run(this.match.game, 5 * SECOND);
		hero.reviveHeroAt(this.match.game, this.shop, 0.5f, 0, 0);
		run(this.match.game, SECOND);
		assertNotNull(hero.getHeroData());
		assertCounted("NHro", 1);
		assertTrue(this.ai.defenseCaptain.isMember(hero));
		assertEquals(1, this.ai.player.getHeroCount(this.match.game, true));
	}
}
