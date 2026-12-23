package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/** A unit killed while a spell is cast, by it or on it, stays dead whatever life the spell gives. */
class HealedDeadLifeTest extends LifeWorld {
	private static final String HERO_AND_UNIT_SPELLS = "AHhb AUdc AUdp ANhs AHdr ANdr AEtq AUls Aabs Ambt Aeat AIhe AIre"
			+ " AIha AIra AHbz AHfs AUdd";
	private static final JassGameEventsWar3[] EVENTS = { JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL,
			JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT };
	/** Steps after the order at which the unit dies, 0 for in one of the events. */
	private static final int[] STEPS = { 0, 0, 0, 4, 9 };

	@Test
	void aUnitKilledDuringASpellStaysDead() throws Throwable {
		final List<String> ids = AbilityLifeTest.abilityIds();
		ids.addAll(Arrays.asList(HERO_AND_UNIT_SPELLS.split(" ")));
		final World story = new World(ids, 3);
		newWorld(story);
		final List<String> faults = new ArrayList<>();
		int casts = 0;
		for (final String id : ids) {
			for (int who = 0; who < 3; who++) {
				for (int when = 0; when < STEPS.length; when++) {
					if (this.uses > 40) {
						newWorld(story);
					}
					final CUnit[] units = { this.world.place("Xh01", 0, 700, 1000), this.world.place("x001", 0, 1000, 1000),
							this.world.place("x001", 1, 850, 1200) };
					steps(2);
					final CAbility spell = add(units[0], War3ID.fromString(id));
					for (final CUnit unit : units) {
						unit.setLife(this.world.game, 1000);
						unit.setMana(1000);
					}
					final CUnit victim = units[who];
					final boolean[] died = new boolean[1];
					final Runnable kill = () -> {
						if (!victim.isDead() && !died[0]) {
							died[0] = true;
							victim.kill(this.world.game);
						}
					};
					if (STEPS[when] == 0) {
						units[0].addEvent(new CWidgetEvent(null, units[0], null, EVENTS[when], null) {
							@Override
							public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
								kill.run();
							}
						});
					}
					if (!cast(units[0], spell, units[Math.max(who, 1)])) {
						clear("");
						break;
					}
					casts++;
					boolean rose = died[0] && !victim.isDead();
					for (int i = 1; i < 40; i++) {
						steps(1);
						if (i == STEPS[when]) {
							kill.run();
						}
						rose |= died[0] && !victim.isDead() && !victim.isRemovedFromGame();
					}
					if (rose) {
						faults.add(id + " unit " + who + " " + (STEPS[when] == 0 ? EVENTS[when] : "step " + STEPS[when]));
					}
					clear("");
				}
			}
		}
		assertEquals("", String.join("\n", faults));
		assertTrue(casts > 2000, "casts " + casts);
	}
}
