package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/** What spells cast at once do to the walk of their caster. */
class WalkAndInstantSpellTest {
	private static final int OWN = 0;

	static final class Walkers extends ContinuedGame.Story {
		private static final String PEACEFUL = String.join("\n", OldSaveWorld.FIGHTER, "acquire=0", "sight=2000",
				"nsight=2000", "weapsOn=0", "manaN=2000", "mana0=2000");

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			return String.join("\n", "[x001]", PEACEFUL, "abilList=AEim,Ahea", "");
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder();
			for (final String id : new String[] { "AEim", "Ahea" }) {
				text.append("[" + id + "]\ncode=" + id + "\nlevels=1\nRng1=700\nDur1=30\nHeroDur1=30\nArea1=200\nBuffID1=B"
						+ id.substring(1) + "\nDataA1=0.3\nDataB1=0.3\nDataC1=1\ntargs1="
						+ (id.equals("Ahea") ? "ground,friend\n" : "ground,enemy\n"));
			}
			return text.toString();
		}
	}

	private ContinuedGame story;

	@BeforeEach
	void begin() throws IOException {
		this.story = new ContinuedGame(new Walkers());
		this.story.playTo(1);
	}

	@AfterEach
	void end() {
		this.story.close();
	}

	private void step(final int steps) throws IOException {
		this.story.playTo(this.story.game.getGameTurnTick() + steps);
	}

	private void order(final CUnit unit, final String name, final int order) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability.getAlias().toString().equals(name)) {
				new CPlayerUnitOrderExecutor(this.story.game, unit.getPlayerIndex()).issueImmediateOrder(unit.getHandleId(),
						ability.getHandleId(), order, false);
				return;
			}
		}
	}

	@Test
	void immolationTurnedOnEndsTheWalk() throws IOException {
		final CUnit unit = this.story.place("x001", OWN, 1000, 1000);
		assertTrue(unit.order(this.story.game, OrderIds.move, new AbilityPointTarget(2500, 1000)));
		step(20);
		order(unit, "Ahea", OrderIds.healon);
		step(5);
		assertSame(unit.getMoveBehavior(), unit.getCurrentBehavior(), "switching an autocast on ends no walk");
		order(unit, "AEim", OrderIds.immolation);
		assertSame(unit.getStopBehavior(), unit.getCurrentBehavior());
		assertTrue(unit.order(this.story.game, OrderIds.move, new AbilityPointTarget(2500, 1000)));
		step(20);
		order(unit, "AEim", OrderIds.unimmolation);
		assertSame(unit.getMoveBehavior(), unit.getCurrentBehavior(), "turning it off ends no walk");
	}
}
