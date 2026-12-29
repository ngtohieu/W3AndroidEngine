package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.moonwell.CAbilityMoonWell;

/** Hurt units of a computer player that has Moon Wells. */
class ComputerMoonWellTest {
	private static final int SECOND = 20;
	private static final War3ID WELL = War3ID.fromString("xWel");
	private static final War3ID FIGHTER = AIPlayersWorld.id('a', "Foo");
	private static final War3ID HERO = AIPlayersWorld.id('a', "Her");
	private static final float HOME_X = 6000;
	private static final float HOME_Y = 6900;
	/** Too far for a unit at home to be filled there. */
	private static final float WELL_X = HOME_X + 800;

	private AIPlayersWorld world;
	private AIController ai;

	private void start(final String... lines) throws Exception {
		this.world = AIPlayersWorld.withScripts("function main takes nothing returns nothing\ncall StopGathering()\n"
				+ "call SetCaptainHome(3, " + HOME_X + ", " + HOME_Y + ")\ncall SetIgnoreInjured(true)\n"
				+ "call SetHeroesFlee(true)\n" + "call Sleep(3)\n" + String.join("\n", lines) + "\nendfunction\n", null);
		this.ai = this.world.ai.get(0).getController();
		for (final CUnit unit : new ArrayList<>(this.world.game.getUnitsIncludingNew())) {
			if (this.world.game.isNeutralAggressive(unit.getPlayerIndex())) {
				this.world.game.removeUnit(unit);
			}
		}
		seconds(1);
	}

	@AfterEach
	void noCallWasBroken() {
		assertEquals(0, this.world.ai.get(0).errors());
	}

	private void seconds(final int seconds) {
		for (int i = 0; i < (seconds * SECOND); i++) {
			this.world.game.update();
		}
	}

	private CUnit well(final float x, final float energy) {
		final CUnit well = this.world.game.createUnit(WELL, 0, x, HOME_Y, 270);
		well.setMana(energy);
		assertTrue(well.getFirstAbilityOfType(CAbilityMoonWell.class).isAutoCastOn());
		return well;
	}

	private CUnit hurt(final War3ID type, final float share) {
		final CUnit unit = this.world.game.createUnit(type, 0, HOME_X, HOME_Y, 0);
		unit.setLife(this.world.game, unit.getMaximumLife() * share);
		return unit;
	}

	private static float share(final CUnit unit) {
		return unit.getLife() / unit.getMaximumLife();
	}

	private static float fromHome(final CUnit unit) {
		return AIUnits.distance(unit.getX(), unit.getY(), HOME_X, HOME_Y);
	}

	private String tell(final CUnit unit) {
		return unit.getX() + "," + unit.getY() + " life " + unit.getLife() + " of " + unit.getMaximumLife() + " injured "
				+ this.ai.injured.contains(unit) + " attack " + this.ai.attackCaptain.isMember(unit) + " defense "
				+ this.ai.defenseCaptain.isMember(unit) + " " + unit.getCurrentBehavior() + " order "
				+ (unit.getCurrentOrder() == null ? 0 : unit.getCurrentOrder().getOrderId());
	}

	@Test
	void anInjuredUnitWalksFromHomeToAWellAndIsFilled() throws Exception {
		start("call InitAssault()", "call AddAssault(1, @foo)");
		final CUnit well = well(WELL_X, 300);
		final CUnit unit = hurt(FIGHTER, 0.3f);
		seconds(12);
		assertEquals(1, share(unit), 0.02f);
		assertTrue(well.getMana() < 300);
	}

	@Test
	void aHeroTakenOutAsInjuredIsFilledAsWell() throws Exception {
		start("call InitAssault()", "call AddAssault(1, @her)");
		well(WELL_X, 400);
		final CUnit hero = hurt(HERO, 1);
		seconds(4);
		assertTrue(this.ai.attackCaptain.isMember(hero));
		hero.setLife(this.world.game, hero.getMaximumLife() * 0.2f);
		this.ai.ignoreInjured = true;
		AIAttack.removeInjuries(this.ai);
		seconds(12);
		assertEquals(1, share(hero), 0.02f, tell(hero));
	}

	@Test
	void anEmptyWellIsPassedByForOneFartherOffWithEnergy() throws Exception {
		start("call InitAssault()", "call AddAssault(1, @foo)");
		final CUnit empty = well(WELL_X, 0);
		final CUnit full = well(HOME_X - 1100, 300);
		final CUnit unit = hurt(FIGHTER, 0.3f);
		seconds(14);
		assertEquals(1, share(unit), 0.02f);
		assertTrue(empty.getMana() < 10);
		assertTrue(full.getMana() < 300);
	}

	@Test
	void withoutEnergyTheInjuredStayAtHome() throws Exception {
		start("call InitAssault()", "call AddAssault(1, @foo)");
		well(WELL_X, 0);
		final CUnit unit = hurt(FIGHTER, 0.3f);
		seconds(14);
		assertTrue(fromHome(unit) < 200, tell(unit));
	}

	@Test
	void anInjuredDefenderIsNotCalledBackBeforeItIsFilledAndThenGoesHome() throws Exception {
		start("call AddDefenders(1, @foo)", "call InitAssault()", "call AddAssault(2, @foo)");
		final CUnit well = well(WELL_X, 60);
		final CUnit unit = hurt(FIGHTER, 0.1f);
		seconds(3);
		assertTrue(this.ai.defenseCaptain.isMember(unit));
		for (int i = 0; i < 12; i++) {
			seconds(1);
			assertTrue((i < 3) || (fromHome(unit) > 400), i + " " + tell(unit) + " " + well.getMana());
		}
		assertTrue(share(unit) < 0.5f);
		well.setMana(300);
		seconds(4);
		assertEquals(1, share(unit), 0.02f);
		seconds(8);
		assertTrue(fromHome(unit) < 200, tell(unit));
	}

	/** Measured on 1.29: made by the map and 832 from the well, no wave ever asked for it. */
	private CUnit madeByTheMap(final War3ID type, final float x) {
		return this.world.game.createUnit(type, 0, x, HOME_Y, 0);
	}

	private void startWithoutWaves() throws Exception {
		this.world = AIPlayersWorld.withScripts("function main takes nothing returns nothing\ncall SetIgnoreInjured(true)\n"
				+ "call SetCaptainHome(3, " + HOME_X + ", " + HOME_Y + ")\nloop\ncall Sleep(3)\ncall ReturnGuardPosts()\n"
				+ "endloop\nendfunction\n", null);
		this.ai = this.world.ai.get(0).getController();
		for (final CUnit unit : new ArrayList<>(this.world.game.getUnitsIncludingNew())) {
			if (this.world.game.isNeutralAggressive(unit.getPlayerIndex())) {
				this.world.game.removeUnit(unit);
			}
		}
	}

	@Test
	void aHurtUnitThatNoWaveAskedForGoesToTheWellWithoutAnOrder() throws Exception {
		startWithoutWaves();
		final CUnit well = well(HOME_X + 832, 300);
		final CUnit unit = madeByTheMap(FIGHTER, HOME_X);
		unit.setLife(this.world.game, unit.getMaximumLife() * 0.25f);
		seconds(15);
		assertEquals(0, fromHome(unit), 1, tell(unit));
		boolean ordered = false;
		for (int i = 0; (i < (8 * SECOND)) && (share(unit) < 0.5f); i++) {
			this.world.game.update();
			ordered |= (share(unit) < 0.5f) && (unit.getCurrentOrder() != null);
		}
		assertEquals(1, share(unit), 0.02f, tell(unit));
		assertTrue(well.getMana() < 300);
		assertFalse(ordered);
		assertFalse(this.ai.attackCaptain.isMember(unit));
	}

	@Test
	void onlyTheHurtOnTheGroundAtHomeGoToTheWell() throws Exception {
		startWithoutWaves();
		well(HOME_X + 832, 300);
		final CUnit sound = madeByTheMap(FIGHTER, HOME_X);
		final CUnit flyer = madeByTheMap(AIPlayersWorld.id('a', "Fly"), HOME_X - 100);
		final CUnit worker = madeByTheMap(AIPlayersWorld.id('a', "Wor"), HOME_X - 200);
		final CUnit guard = madeByTheMap(FIGHTER, HOME_X - 1200);
		sound.setLife(this.world.game, sound.getMaximumLife() * 0.8f);
		for (final CUnit unit : new CUnit[] { flyer, worker, guard }) {
			unit.setLife(this.world.game, unit.getMaximumLife() * 0.25f);
		}
		seconds(40);
		assertEquals(0, fromHome(sound), 1, tell(sound));
		assertEquals(100, fromHome(flyer), 1, tell(flyer));
		assertEquals(200, fromHome(worker), 1, tell(worker));
		assertEquals(1200, fromHome(guard), 1, tell(guard));
	}

	/** Measured on 1.29: the data gives a new well no autocast, the computer player with a script turns it on. */
	@Test
	void theComputerPlayerTurnsReplenishOnOnceForEachWell() throws Exception {
		startWithoutWaves();
		final CUnit well = this.world.game.createUnit(WELL, 0, WELL_X, HOME_Y, 270);
		final CAbilityMoonWell replenish = well.getFirstAbilityOfType(CAbilityMoonWell.class);
		replenish.setAutoCastOn(this.world.game, well, false, true);
		seconds(1);
		assertTrue(replenish.isAutoCastOn());
		replenish.setAutoCastOn(this.world.game, well, false, true);
		seconds(2);
		assertFalse(replenish.isAutoCastOn(), "a map that turns it off keeps it off");
	}
}
