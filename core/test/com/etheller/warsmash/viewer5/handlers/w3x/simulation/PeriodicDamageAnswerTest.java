package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage.phoenix.CAbilityPhoenixFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.alchemist.CBuffAcidBomb;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.brewmaster.CBuffBreathOfFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** A unit answers the hit that puts a lasting damage on it, and not the damage that follows. */
class PeriodicDamageAnswerTest extends SimulationTestWorld {
	private static final War3ID VICTIM = War3ID.fromString("hpea");
	private static final War3ID BUFF = War3ID.fromString("Bfir");

	private CUnit source;
	private CUnit victim;

	private void start() throws Exception {
		TestObjects.set(type(VICTIM, false, 1, 0, 0), "canFlee", true);
		makeGame();
		this.game.getPlayer(OWNER).setAlliance(OWNER + 1, CAllianceType.PASSIVE, false);
		this.game.getPlayer(OWNER + 1).setAlliance(OWNER, CAllianceType.PASSIVE, false);
		this.source = create(VICTIM, OWNER + 1, 2560, 2560);
		this.victim = create(VICTIM, OWNER, 2460, 2560);
		run(1);
	}

	/** The damage of these seconds does not move the unit. */
	private void assertUnanswered(final int seconds) {
		final float x = this.victim.getX();
		final float y = this.victim.getY();
		final float life = this.victim.getLife();
		run(seconds * SECOND);
		assertTrue(this.victim.getLife() < life, "the damage goes on");
		assertEquals(x, this.victim.getX());
		assertEquals(y, this.victim.getY());
	}

	private void assertAnswered(final int seconds) {
		final float x = this.victim.getX();
		run(seconds * SECOND);
		assertNotEquals(x, this.victim.getX(), "it runs");
	}

	@Test
	void theBombIsAnsweredAndItsAcidIsNot() throws Exception {
		start();
		this.victim.add(this.game, (CAbility) new CBuffAcidBomb(this.game.getHandleIdAllocator().createId(), BUFF, 30, this.source, 5, 1,
				0, 0, 0));
		assertAnswered(5);
		assertUnanswered(8);
	}

	/** The tick at which the unit hit may next call its friends; a call moves it on. */
	private int nextCall() {
		return (Integer) TestObjects.get(this.victim.aggro, "nextCallForHelpTick");
	}

	@Test
	void theAcidThatGoesOnCallsNoFriends() throws Exception {
		start();
		this.victim.add(this.game, (CAbility) new CBuffAcidBomb(this.game.getHandleIdAllocator().createId(), BUFF, 30,
				this.source, 5, 1, 0, 0, 0));
		run(5 * SECOND);
		final int called = nextCall();
		assertNotEquals(0, called, "the bomb calls them");
		run(8 * SECOND);
		assertEquals(called, nextCall());
	}

	@Test
	void anUnansweredHitThatCallsForHelpDoesSo() throws Exception {
		start();
		final CSpellDamageFlags flags = new CSpellDamageFlags();
		flags.setUnanswered(true);
		this.victim.damage(this.game, this.source, flags, CAttackType.SPELLS, CDamageType.MAGIC, null, 5);
		assertEquals(0, nextCall());
		flags.setHelpCalledUnanswered(true);
		this.victim.damage(this.game, this.source, flags, CAttackType.SPELLS, CDamageType.MAGIC, null, 5);
		assertNotEquals(0, nextCall());
	}

	@Test
	void theBurningOfABreathOfFireIsNotAnswered() throws Exception {
		start();
		this.victim.add(this.game,
				(CAbility) new CBuffBreathOfFire(this.game.getHandleIdAllocator().createId(), BUFF, 30, this.source, 5));
		assertUnanswered(8);
	}

	@Test
	void neitherTheHitOfAPhoenixFireNorItsBurningIsAnswered() throws Exception {
		start();
		final CAbilityPhoenixFire fire = new CAbilityPhoenixFire(this.game.getHandleIdAllocator().createHandleId(), BUFF,
				BUFF, 5, 5, 600, 1, 30, BUFF, EnumSet.of(CTargetType.GROUND));
		TestObjects.call(fire, "ignite", new Class<?>[] { CSimulation.class, CUnit.class, CUnit.class }, this.game,
				this.source, this.victim);
		assertUnanswered(8);
	}
}
