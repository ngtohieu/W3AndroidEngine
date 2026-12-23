package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifier;

/** What an effect shows a player ends with the effect, whatever becomes of the units in it meanwhile. */
class SightSourcesTest {
	private static final int CASTER = 0;
	private static final int VICTIM = 1;
	private static final int THIRD = 2;
	/** More steps than any of the effects lasts. */
	private static final int OVER = 260;

	static final class Spells extends ContinuedGame.Story {
		private static final String QUIET = String.join("\n", OldSaveWorld.FIGHTER, "acquire=0");
		private static final String[] CASTS = { "Afae", "AIso" };

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			return String.join("\n", "[x001]", QUIET, "weapsOn=0", "[x002]", QUIET, "manaN=2000", "mana0=2000",
					"abilList=" + String.join(",", CASTS), "");
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder();
			for (final String id : CASTS) {
				text.append("[" + id + "]\ncode=" + id + "\nlevels=1\nRng1=900\nDur1=10\nHeroDur1=10\nArea1=300\n"
						+ "BuffID1=Bx01\nDataA1=3\nDataB1=0\nDataC1=9\ntargs1=ground,enemy,mechanical\n");
			}
			return text.toString();
		}
	}

	private ContinuedGame story;
	private CSimulation game;
	private CUnit caster;
	private CUnit victim;

	@BeforeEach
	void begin() throws IOException {
		this.story = new ContinuedGame(new Spells());
		this.game = this.story.game;
		this.story.playTo(1);
		this.caster = this.story.place("x002", CASTER, 800, 800);
		this.victim = this.story.place("x001", VICTIM, 1100, 800);
		step(16);
	}

	@AfterEach
	void end() {
		this.story.close();
	}

	private void step(final int steps) throws IOException {
		this.story.playTo(this.game.getGameTurnTick() + steps);
	}

	private void cast(final String ability, final int order) throws IOException {
		for (final CAbility with : this.caster.getAbilities()) {
			if (with.getAlias().toString().equals(ability)) {
				new CPlayerUnitOrderExecutor(this.game, CASTER).issueTargetOrder(this.caster.getHandleId(),
						with.getHandleId(), order, this.victim.getHandleId(), false);
				break;
			}
		}
		step(40);
	}

	private int shownTo(final int player) {
		return this.game.getPlayer(player).getFogModifiers(false).size()
				+ this.game.getPlayer(player).getFogModifiers(true).size();
	}

	private boolean sees(final int player, final CUnit unit) {
		return this.game.getPlayer(player).getFogOfWar().isVisible(this.game, this.game.getPathingGrid(), unit.getX(),
				unit.getY());
	}

	private void moveAway(final CUnit unit) {
		unit.setPoint(3600, 3600, this.game.getWorldCollision(), this.game.getRegionManager());
	}

	@Test
	void theSightOfASpellEndsWithItThoughItsCasterWasGivenAway() throws IOException {
		cast("Afae", OrderIds.faeriefire);
		moveAway(this.victim);
		step(16);
		assertTrue(sees(CASTER, this.victim));
		this.caster.changeOwner(this.game, THIRD, true);
		step(16);
		assertTrue(sees(CASTER, this.victim), "the spell goes on");
		step(OVER);
		assertFalse(sees(CASTER, this.victim));
		assertEquals(0, shownTo(CASTER));
	}

	@Test
	void theHolderOfATrappedSoulIsLetGoWhenItIsRemoved() throws IOException {
		cast("AIso", OrderIds.itemsoultrap);
		assertTrue(sees(VICTIM, this.caster));
		this.game.removeUnit(this.caster);
		step(20);
		assertEquals(0, shownTo(VICTIM));
	}

	@Test
	void theHolderOfATrappedSoulIsRevealedOnlyWhileItIsTrapped() throws IOException {
		cast("AIso", OrderIds.itemsoultrap);
		step(OVER);
		assertTrue(sees(VICTIM, this.caster));
		this.game.removeUnit(this.victim);
		step(20);
		assertFalse(sees(VICTIM, this.caster));
		assertEquals(0, shownTo(VICTIM));
	}

	private void attack() {
		assertTrue(this.caster.order(this.game, OrderIds.attack, this.victim));
	}

	@Test
	void anAttackerGivenToItsTargetsOwnerIsNoLongerRevealed() throws IOException {
		attack();
		step(30);
		assertEquals(1, shownTo(VICTIM));
		this.caster.changeOwner(this.game, VICTIM, true);
		step(20);
		assertEquals(0, shownTo(VICTIM));
	}

	@Test
	void aUnitGivenAwayIsRevealedToItsFormerOwnerWhenItAttacksHim() throws IOException {
		this.caster.setPoint(1000, 800, this.game.getWorldCollision(), this.game.getRegionManager());
		this.caster.setFacing(0);
		this.victim.changeOwner(this.game, THIRD, true);
		this.caster.changeOwner(this.game, VICTIM, true);
		this.victim.changeOwner(this.game, CASTER, true);
		attack();
		step(30);
		assertEquals(1, shownTo(CASTER));
	}

	/** In a save of an older version a unit given to the player it attacked is still on that player's list. */
	@Test
	void theRevealAnOlderSaveLeftWithTheOwnerGoesWithTheUnit() throws IOException {
		final CFogModifier left = (CFogModifier) TestObjects.get(this.caster, "attackFogMod");
		this.game.getPlayer(CASTER).addFogModifer(this.game, left, false);
		this.caster.changeOwner(this.game, THIRD, true);
		step(20);
		assertEquals(0, shownTo(CASTER));
	}
}
