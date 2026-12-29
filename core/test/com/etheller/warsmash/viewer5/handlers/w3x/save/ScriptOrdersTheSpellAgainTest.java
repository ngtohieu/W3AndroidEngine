package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * A script that orders the spell its unit casts, on the same or another target. Measured on 1.29: from the turn to the
 * target to the end of the cast time the order is taken and does nothing, in the channel it is refused, and the cast or
 * the channel goes on; the same for a cast the unit took up by itself.
 */
class ScriptOrdersTheSpellAgainTest {
	private enum Aim {
		NONE, POINT, UNIT
	}

	private static final int[] EVENTS = { SpellStage.ORDER, SpellStage.POINT_ORDER, SpellStage.TARGET_ORDER };
	private static final int[] CAST_EVENTS = { SpellStage.CHANNEL, SpellStage.CAST, SpellStage.EFFECT, SpellStage.FINISH,
			SpellStage.ENDCAST };

	private static final class Scene extends SpellStage {
		private CUnit caster;
		private CUnit first;
		private CUnit second;

		private Scene(final String id) throws IOException {
			this(id, 1300, 1000, id.equals("Ahea") ? 1 : 60);
		}

		/** The caster looks along x at first. */
		private Scene(final String id, final float firstX, final float firstY, final int cooldown)
				throws IOException {
			super(id);
			lasting(5);
			if (KINDS.containsKey(id)) {
				with(id, "Cost1=10", "Cool1=" + cooldown);
			}
			else {
				ability(id, id, "Rng1=600", "Dur1=2", "HeroDur1=2", "Area1=200", "Cost1=10", "Cool1=" + cooldown, "Cast1=" + (id.equals("AHbz") ? 1 : 0), "BuffID1=B001",
						"targs1=ground,friend,enemy,organic,nonself", "Missilespeed=900", "DataA1=4", "DataB1=20", "DataC1=1",
						"DataD1=0", "DataE1=0", "DataF1=1000");
			}
			unitType("x0a1", "castpt=0.5", "castbsw=1", "abilList=" + id, id.equals("Ahea") ? "acquire=600" : "");
			start();
			this.caster = place("x0a1", 0, 1000, 1000);
			final int player = id.equals("AHhb") || id.equals("Ahea") ? 0 : 1;
			this.first = place(PLAIN, player, firstX, firstY);
			this.second = place(PLAIN, player, 1000, 1300);
			play(3);
			this.first.setLife(this.game.game, 100);
			this.second.setLife(this.game.game, 100);
		}

		@Override
		String script() {
			return "native IssueTargetOrderById takes unit u, integer o, widget w returns boolean\n"
					+ "native IssuePointOrderById takes unit u, integer o, real x, real y returns boolean\n"
					+ "native IssueImmediateOrderById takes unit u, integer o returns boolean\n"
					+ "native UnitResetCooldown takes unit u returns nothing\n";
		}

		private boolean order(final int order, final boolean point, final CUnit at) {
			return ((BooleanJassValue) (point
					? this.game.call("IssuePointOrderById", this.caster, order, at.getX(), at.getY())
					: this.game.call("IssueTargetOrderById", this.caster, order, at))).getValue();
		}

		private boolean order(final int order, final Aim aim, final CUnit at) {
			return aim == Aim.NONE ? orderAlone(order) : order(order, aim == Aim.POINT, at);
		}

		private boolean orderAlone(final int order) {
			return ((BooleanJassValue) this.game.call("IssueImmediateOrderById", this.caster, order)).getValue();
		}

		private List<List<Integer>> told() {
			final List<List<Integer>> told = new ArrayList<>();
			for (final int event : CAST_EVENTS) {
				told.add(steps(this.caster, event));
			}
			return told;
		}

		private String result() {
			final List<Integer> orders = new ArrayList<>();
			for (final int event : EVENTS) {
				orders.addAll(steps(this.caster, event));
			}
			return "orders " + orders + " " + told() + " mana " + this.caster.getMana() + " " + this.first.getLife() + " " + this.second.getLife() + " "
					+ state(this.first) + " " + state(this.second);
		}
	}

	/** The cast by itself, and with an order more so many steps after the first, on another target and on the same. */
	private static void check(final String id, final int order, final boolean point, final int later, final boolean taken)
			throws IOException {
		final List<String> results = new ArrayList<>();
		for (int again = 0; again < 3; again++) {
			final Scene scene = new Scene(id);
			assertTrue(scene.order(order, point, scene.first), id);
			scene.play(later);
			assertEquals(1, scene.steps(scene.caster, SpellStage.CHANNEL).size(), id);
			assertEquals(taken ? 0 : 1, scene.steps(scene.caster, SpellStage.EFFECT).size(), id);
			assertEquals(0, scene.steps(scene.caster, SpellStage.ENDCAST).size(), id);
			if (again > 0) {
				assertEquals(taken, scene.order(order, point, again == 1 ? scene.second : scene.first), id);
			}
			scene.play(200);
			assertEquals(Arrays.asList(1, 1, 1, 1, 1), Arrays.asList(scene.told().stream().map(List::size).toArray()), id);
			results.add(scene.result());
			scene.game.close();
		}
		assertEquals(results.get(0), results.get(1), id);
		assertEquals(results.get(0), results.get(2), id);
	}

	@Test
	void inTheCastTimeTheOrderIsTakenAndDoesNothing() throws IOException {
		check("AHhb", OrderIds.holybolt, false, 6, true);
		check("AHtb", OrderIds.thunderbolt, false, 6, true);
		check("Aslo", OrderIds.slow, false, 6, true);
		check("Amls", OrderIds.magicleash, false, 6, true);
	}

	@Test
	void soItIsWhileTheUnitStillTurnsToTheTarget() throws IOException {
		final List<String> results = new ArrayList<>();
		for (final boolean again : new boolean[] { false, true }) {
			final Scene scene = new Scene("AHtb", 700, 1000, 0);
			assertTrue(scene.order(OrderIds.thunderbolt, false, scene.first));
			scene.play(1);
			assertEquals(0, scene.steps(scene.caster, SpellStage.CHANNEL).size());
			if (again) {
				assertTrue(scene.order(OrderIds.thunderbolt, false, scene.second));
			}
			scene.play(60);
			assertEquals(1, scene.steps(scene.caster, SpellStage.EFFECT).size());
			results.add(scene.result());
			scene.game.close();
		}
		assertEquals(results.get(0), results.get(1));
	}

	@Test
	void inTheChannelTheOrderIsRefusedAndTheChannelGoesOn() throws IOException {
		check("AHbz", OrderIds.blizzard, true, 30, false);
		check("AOeq", OrderIds.earthquake, true, 30, false);
		check("Amls", OrderIds.magicleash, false, 30, false);
	}

	/** The same with the spell ready again and with it cooling down. */
	private static void checkChannel(final String id, final int order, final Aim aim) throws IOException {
		for (final boolean ready : new boolean[] { true, false }) {
			final List<String> results = new ArrayList<>();
			for (final boolean again : new boolean[] { false, true }) {
				final Scene scene = new Scene(id, 1300, 1000, 60);
				assertTrue(scene.order(order, aim, scene.first), id);
				scene.play(30);
				assertEquals(1, scene.steps(scene.caster, SpellStage.EFFECT).size(), id);
				assertEquals(0, scene.steps(scene.caster, SpellStage.ENDCAST).size(), id);
				if (ready) {
					scene.game.call("UnitResetCooldown", scene.caster);
				}
				if (again) {
					assertFalse(scene.order(order, aim, scene.second), id);
				}
				scene.play(200);
				assertEquals(1, scene.steps(scene.caster, SpellStage.ENDCAST).size(), id);
				results.add(scene.result());
				scene.game.close();
			}
			assertEquals(results.get(0), results.get(1), id + " " + ready);
		}
	}

	@Test
	void soItIsWithoutATargetAndWhileTheSpellCoolsDown() throws IOException {
		checkChannel("AEsf", OrderIds.starfall, Aim.NONE);
		checkChannel("AEtq", OrderIds.tranquility, Aim.NONE);
		checkChannel("AHbz", OrderIds.blizzard, Aim.POINT);
		checkChannel("Amls", OrderIds.magicleash, Aim.UNIT);
	}

	@Test
	void aCastTheUnitTookUpByItselfIsNotReplaced() throws IOException {
		final Scene scene = new Scene("Ahea");
		scene.second.setLife(scene.game.game, scene.second.getMaximumLife());
		assertTrue(scene.orderAlone(OrderIds.healon));
		int waited = 0;
		while (scene.steps(scene.caster, SpellStage.CHANNEL).isEmpty() && (waited++ < 100)) {
			scene.play(1);
		}
		final List<Integer> healOrders = scene.steps(scene.caster, SpellStage.TARGET_ORDER);
		assertEquals(1, healOrders.size());
		assertTrue(healOrders.get(0) <= scene.steps(scene.caster, SpellStage.CHANNEL).get(0));
		assertEquals(0, scene.steps(scene.caster, SpellStage.EFFECT).size());
		scene.second.setLife(scene.game.game, 100);
		final float life = scene.first.getLife();
		assertTrue(scene.order(OrderIds.heal, false, scene.second));
		scene.play(30);
		assertEquals(1, scene.steps(scene.caster, SpellStage.EFFECT).size());
		assertTrue(scene.orderAlone(OrderIds.healoff));
		scene.play(200);
		assertEquals(1, scene.steps(scene.caster, SpellStage.TARGET_ORDER).size());
		assertEquals(1, scene.steps(scene.caster, SpellStage.EFFECT).size());
		assertTrue(scene.first.getLife() > (life + 20));
		assertEquals(100, scene.second.getLife(), 5);
		assertEquals(0, (scene.caster.getCurrentOrder() == null ? 0 : scene.caster.getCurrentOrder().getOrderId()));
		scene.game.close();
	}

	@Test
	void anOrderedHealGoesOnWithoutAnOrderEventMore() throws IOException {
		final Scene scene = new Scene("Ahea");
		assertTrue(scene.order(OrderIds.heal, false, scene.first));
		scene.play(150);
		assertTrue(scene.steps(scene.caster, SpellStage.EFFECT).size() > 2);
		assertEquals(1, scene.steps(scene.caster, SpellStage.TARGET_ORDER).size());
		assertEquals(OrderIds.heal, (scene.caster.getCurrentOrder() == null ? 0 : scene.caster.getCurrentOrder().getOrderId()));
		scene.game.close();
	}

	/** The last of two orders in one step counts. */
	@Test
	void inTheStepOfTheOrderAnotherTargetIsTaken() throws IOException {
		final Scene scene = new Scene("AHtb");
		assertTrue(scene.order(OrderIds.thunderbolt, false, scene.first));
		assertTrue(scene.order(OrderIds.thunderbolt, false, scene.second));
		scene.play(60);
		assertEquals(1, scene.steps(scene.caster, SpellStage.EFFECT).size());
		assertTrue(scene.second.getLife() < 99);
		scene.game.close();
	}

	/** A channelled spell without a cooldown in its data ends and begins anew. */
	@Test
	void aChannelWithoutACooldownBeginsAnew() throws IOException {
		final Scene scene = new Scene("AHbz", 1300, 1000, 0);
		assertTrue(scene.order(OrderIds.blizzard, true, scene.first));
		scene.play(30);
		assertTrue(scene.order(OrderIds.blizzard, true, scene.second));
		scene.play(200);
		assertEquals(2, scene.steps(scene.caster, SpellStage.EFFECT).size());
		assertEquals(2, scene.steps(scene.caster, SpellStage.ENDCAST).size());
		scene.game.close();
	}

	/** A click of the player still turns the caster to the new target. */
	@Test
	void thePlayersOrderIsAnotherMatter() throws IOException {
		final Scene scene = new Scene("AHtb");
		assertTrue(scene.order(OrderIds.thunderbolt, false, scene.first));
		scene.play(6);
		scene.order(scene.caster, "AHtb", OrderIds.thunderbolt, scene.second);
		scene.play(60);
		assertEquals(2, scene.steps(scene.caster, SpellStage.CHANNEL).size());
		assertEquals(1, scene.steps(scene.caster, SpellStage.EFFECT).size());
		assertTrue(scene.second.getLife() < 99);
		scene.game.close();
	}
}
