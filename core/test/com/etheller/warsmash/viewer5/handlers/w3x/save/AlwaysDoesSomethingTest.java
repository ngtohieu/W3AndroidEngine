package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** A living unit always does something, if only to stand: spells that change what it does find it doing nothing else. */
class AlwaysDoesSomethingTest {
	private static final int TRAIN = War3ID.fromString("u002").getValue();

	private static SpellStage stage() throws Exception {
		final SpellStage stage = new SpellStage("AOwk", "Aivs").with("AOwk", "Dur1=20", "HeroDur1=20").with("Aivs", "Dur1=20", "HeroDur1=20")
				.unitType("u001", "abilList=AOwk", "Trains=u002").unitType("u002", "bldtm=20", "abilList=Aivs").start();
		final CPlayer player = stage.game.game.getPlayer(0);
		player.setGold(5000);
		player.setLumber(5000);
		player.setFoodCapCeiling(100);
		player.setFoodCap(100);
		return stage;
	}

	/** The orders of the queue are done at once; each spell takes effect in one of the steps around them. */
	@Test
	void afterACancelItIsMadeInvisibleLikeAnyOther() throws Exception {
		for (final boolean ownSpell : new boolean[] { true, false }) {
			for (int wait = 0; wait < 30; wait++) {
				final SpellStage stage = stage();
				final CUnit unit = stage.place("u001", 0, 1000, 1000);
				final CUnit caster = stage.place("u002", 0, 1200, 1000);
				stage.play(2);
				stage.order(unit, "CAbilityQueue", TRAIN);
				stage.play(2);
				assertNotNull(unit.getBuildQueue()[0]);
				if (ownSpell) {
					stage.order(unit, "AOwk", OrderIds.windwalk);
				}
				else {
					stage.order(caster, "Aivs", OrderIds.invisibility, unit);
				}
				stage.play(wait);
				stage.order(unit, "CAbilityQueue", OrderIds.cancel);
				stage.play(1);
				assertEquals(null, unit.getBuildQueue()[0]);
				assertSame(unit.getStopBehavior(), unit.getCurrentBehavior());
				stage.play(60);
				assertTrue(!unit.isVisible(stage.game.game, 1), ownSpell + " " + wait);
				stage.game.close();
			}
		}
	}

	@Test
	void broughtBackFromTheDeadItStands() throws Exception {
		final SpellStage stage = stage();
		final CUnit unit = stage.place("u001", 0, 1000, 1000);
		final CUnit caster = stage.place("u002", 0, 1200, 1000);
		stage.play(2);
		unit.kill(stage.game.game);
		stage.play(5);
		unit.resurrect(stage.game.game);
		assertSame(unit.getStopBehavior(), unit.getCurrentBehavior());
		stage.order(caster, "Aivs", OrderIds.invisibility, unit);
		stage.play(60);
		assertTrue(!unit.isVisible(stage.game.game, 1));
		stage.game.close();
	}

	/** An order that is done at once and was waiting in the queue does not hold up those after it. */
	@Test
	void aTrainingAmongWaitingOrdersLetsTheNextOneCome() throws Exception {
		final SpellStage stage = stage();
		final CUnit unit = stage.place("u001", 0, 1000, 1000);
		stage.play(2);
		stage.orders.add(() -> stage.game.order(unit, "CAbilityMove", OrderIds.move, 1100, 1000, false));
		stage.orders.add(() -> stage.game.order(unit, "CAbilityQueue", TRAIN, true));
		stage.orders.add(() -> stage.game.order(unit, "CAbilityMove", OrderIds.move, 1400, 1000, true));
		stage.play(80);
		assertNotNull(unit.getBuildQueue()[0]);
		assertEquals(1400, unit.getX(), 20);
		stage.game.close();
	}

	/** The stun of a dead unit begins and ends like that of a living one; brought back later it stands. */
	@Test
	void aStunThatCameAndWentWhileItWasDeadLeavesNothing() throws Exception {
		final SpellStage stage = stage();
		final CUnit unit = stage.place("u001", 0, 1000, 1000);
		stage.play(2);
		unit.kill(stage.game.game);
		final StateModBuff stun = new StateModBuff(StateModBuffType.STUN, 1);
		unit.addStateModBuff(stun);
		unit.computeUnitState(stage.game.game, StateModBuffType.STUN);
		unit.removeStateModBuff(stun);
		unit.computeUnitState(stage.game.game, StateModBuffType.STUN);
		unit.resurrect(stage.game.game);
		stage.play(3);
		assertSame(unit.getStopBehavior(), unit.getCurrentBehavior());
		stage.game.close();
	}

	@Test
	void givenLifeWhileItsLastWorkEndsItStands() throws Exception {
		final SpellStage stage = stage();
		final CUnit unit = stage.place("u001", 0, 1000, 1000);
		stage.play(2);
		unit.addBehaviorChangeListener((game, changed, before, next, ongoing) -> {
			if (unit.isDead()) {
				unit.setLife(game, 100);
			}
		});
		unit.kill(stage.game.game);
		assertEquals(100, unit.getLife());
		assertSame(unit.getStopBehavior(), unit.getCurrentBehavior());
		stage.game.close();
	}

	/** What waited behind its order neither begins nor is told of in the step in which a script takes it away. */
	@Test
	void takenAwayByAScriptItStandsForTheRestOfTheStep() throws Exception {
		final SpellStage stage = stage();
		final CUnit unit = stage.place("u001", 0, 1000, 1000);
		stage.play(2);
		stage.orders.add(() -> stage.game.order(unit, "CAbilityMove", OrderIds.move, 1500, 1000, false));
		stage.orders.add(() -> stage.game.order(unit, "CAbilityMove", OrderIds.move, 1500, 1500, true));
		stage.play(3);
		assertEquals(1, stage.steps(unit, SpellStage.POINT_ORDER).size());
		stage.game.call("RemoveUnit", unit);
		assertSame(unit.getStopBehavior(), unit.getCurrentBehavior());
		assertSame(unit.getStopBehavior(), unit.getCurrentBehavior().update(stage.game.game));
		assertEquals(1, stage.steps(unit, SpellStage.POINT_ORDER).size());
		stage.play(2);
		assertTrue(unit.isRemovedFromGame());
		stage.game.close();
	}
}
