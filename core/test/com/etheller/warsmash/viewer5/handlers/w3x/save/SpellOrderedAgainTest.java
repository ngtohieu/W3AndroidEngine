package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;

/**
 * A caster that gets the order for the spell it casts once more, on another target near by or out of range: queued, from
 * its player during the cast, or from a script in an event of the cast. The second cast has its own target.
 */
class SpellOrderedAgainTest {
	/** The second order is queued behind the first. */
	private static final int QUEUED = 0;
	/** The player gives it two seconds after the first. */
	private static final int LATER = 1;

	/** Those that find nothing to do on a healthy enemy, and those that silence or use up their caster. */
	private static final Set<String> ONCE = Set.of("AIdc", "AOhw", "Ahea", "Anhe", "ANsi", "Adtn");

	private static String play(final String id, final int when, final float distance) throws Exception {
		final boolean point = BehaviorSpells.KINDS.get(id).equals("NORMAL_POINTTARGET");
		final SpellStage stage = new SpellStage(id);
		stage.lasting(4);
		stage.with(id, "Cool1=0");
		stage.start();
		final CUnit caster = stage.place(BehaviorSpells.caster(id), 0, 1000, 1000);
		final CUnit one = stage.place(BehaviorSpells.PLAIN, 1, 1300, 1000);
		final CUnit two = stage.place(BehaviorSpells.PLAIN, 1, 1000, 1000 + distance);
		stage.play(3);
		final CAbility ability = BehaviorSpells.ability(caster, id);
		final int order = ((AbilityBuilderActiveAbility) ability).getUICastOrderId();
		final int[] effects = new int[1];
		final boolean[] ordered = new boolean[1];
		final List<Object> targets = new ArrayList<>();
		stage.game.listener = what -> {
			final String[] words = what.split(" ");
			if (!words[0].equals("event") || !words[3].equals(String.valueOf(caster.getHandleId()))) {
				return;
			}
			final int event = Integer.parseInt(words[1]);
			if (event == SpellStage.EFFECT) {
				effects[0]++;
				final Map<?, ?> store = (Map<?, ?>) TestObjects.get(ability, "localStore");
				targets.add(store.get((point ? ABLocalStoreKeys.ABILITYTARGETEDLOCATION : ABLocalStoreKeys.ABILITYTARGETEDUNIT)
						+ TestObjects.get(ability, "castId")));
			}
			if ((event == when) && !ordered[0]) {
				ordered[0] = true;
				if (point) {
					caster.order(stage.game.game, order, new AbilityPointTarget(two.getX(), two.getY()));
				}
				else {
					caster.order(stage.game.game, order, two);
				}
			}
		};
		stage.orders.add(() -> BehaviorSpells.order(stage.game, caster, id, one, false));
		if (when == QUEUED) {
			stage.orders.add(() -> BehaviorSpells.order(stage.game, caster, id, two, true));
		}
		try {
			if (when == LATER) {
				stage.play(40);
				stage.orders.add(() -> BehaviorSpells.order(stage.game, caster, id, two, false));
			}
			stage.play(400);
		}
		catch (final RuntimeException e) {
			return e + " " + e.getStackTrace()[0];
		}
		finally {
			stage.game.close();
		}
		if (targets.isEmpty()) {
			return "no cast";
		}
		final Object last = targets.get(targets.size() - 1);
		if (last == null) {
			return "without its target, " + targets.size() + " casts";
		}
		if (point ? ((AbilityPointTarget) last).getY() < 1100 : last != two) {
			return "not on the second target, " + targets.size() + " casts";
		}
		return "";
	}

	@Test
	void theSecondCastHasItsOwnTarget() throws Exception {
		final List<String> failed = new ArrayList<>();
		for (final String id : BehaviorSpells.active()) {
			if (!BehaviorSpells.KINDS.get(id).matches("NORMAL_(UNIT|POINT)TARGET") || ONCE.contains(id)) {
				continue;
			}
			for (final int when : new int[] { QUEUED, LATER, SpellStage.CHANNEL, SpellStage.CAST, SpellStage.EFFECT, SpellStage.FINISH,
					SpellStage.ENDCAST }) {
				for (final float distance : new float[] { 300, 750 }) {
					final String wrong = play(id, when, distance);
					if (!wrong.isEmpty()) {
						failed.add(id + " " + when + " " + distance + ": " + wrong);
					}
				}
			}
		}
		assertEquals("", String.join("\n", failed));
	}

	/** Aerial Shackles on one enemy after the other: the first is free as soon as the caster turns to the second. */
	@Test
	void aChannelOrderedOnAnotherTargetLetsGoOfTheFirst() throws Exception {
		for (final int later : new int[] { 14, 40 }) {
			for (final float distance : new float[] { 300, 750 }) {
				final SpellStage stage = new SpellStage("Amls");
				stage.lasting(20);
				stage.with("Amls", "Cool1=0");
				stage.start();
				final CUnit caster = stage.place(BehaviorSpells.caster("Amls"), 0, 1000, 1000);
				final CUnit one = stage.place(BehaviorSpells.PLAIN, 1, 1300, 1000);
				final CUnit two = stage.place(BehaviorSpells.PLAIN, 1, 1000, 1000 + distance);
				stage.play(3);
				final String free = BehaviorSpells.state(one).toString();
				stage.orders.add(() -> BehaviorSpells.order(stage.game, caster, "Amls", one, false));
				stage.play(later);
				stage.orders.add(() -> BehaviorSpells.order(stage.game, caster, "Amls", two, false));
				stage.play(100);
				assertEquals(free, BehaviorSpells.state(one).toString(), later + " steps, " + distance);
				assertNotEquals(free, BehaviorSpells.state(two).toString());
				stage.game.close();
			}
		}
	}
}
