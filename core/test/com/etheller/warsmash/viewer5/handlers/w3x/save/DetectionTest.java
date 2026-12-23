package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;

/** An invisible unit is seen as long as something detects it, and an order on it lasts no longer. */
class DetectionTest {
	private static final int OWN = 0;
	private static final int ENEMY = 1;
	private static final int THIRD = 2;
	/** More steps than two fog updates are apart. */
	private static final int UPDATED = 10;

	static final class Detectors extends ContinuedGame.Story {
		private static final String PEACEFUL = String.join("\n", OldSaveWorld.FIGHTER, "acquire=0", "sight=1000",
				"nsight=1000", "weapsOn=0", "cargoSize=1");

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			return String.join("\n", "[x001]", PEACEFUL, "abilList=Apiv", "[x002]", PEACEFUL, "manaN=2000", "mana0=2000",
					"abilList=Afae,AItb,Aply", "[x003]", PEACEFUL, "abilList=Adet", "[x004]", OldSaveWorld.FIGHTER,
					"acquire=0", "sight=1000", "nsight=1000", "[x005]", PEACEFUL, "abilList=Acar,Aloa", "[x006]", PEACEFUL,
					"");
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder();
			for (final String id : new String[] { "Afae", "AItb", "Aply", "Adet", "Apiv", "Acar", "Aloa" }) {
				text.append("[" + id + "]\ncode=" + id + "\nlevels=1\nRng1=900\nDur1=5\nHeroDur1=5\nArea1=600\nBuffID1=B"
						+ id.substring(1) + "\nDataA1=3\n"
						+ (id.equals("Aply") ? "DataB1=x006\nDataC1=x006\nDataD1=x006\nDataE1=x006\n" : "DataB1=0\n")
						+ "targs1=ground,enemy,friend,self,mechanical,player\n");
			}
			return text.toString();
		}
	}

	private ContinuedGame story;
	private CSimulation game;
	private CUnit unseen;

	@BeforeEach
	void begin() throws IOException {
		this.story = new ContinuedGame(new Detectors());
		this.game = this.story.game;
		this.story.playTo(1);
		this.unseen = this.story.place("x001", ENEMY, 1500, 1000);
		this.story.place("x006", OWN, 1200, 1200);
		step(150);
		assertTrue(this.unseen.getInvisLevels() != 0);
		assertFalse(isSeenBy(OWN));
	}

	@AfterEach
	void end() {
		this.story.close();
	}

	private void step(final int steps) throws IOException {
		this.story.playTo(this.game.getGameTurnTick() + steps);
	}

	private boolean isSeenBy(final int player) {
		return this.unseen.isVisible(this.game, player);
	}

	private void order(final CUnit unit, final String name, final int order, final CUnit target) {
		int with = 0;
		for (final CAbility ability : unit.getAbilities()) {
			if (ability.getAlias().toString().equals(name)) {
				with = ability.getHandleId();
			}
		}
		final CPlayerUnitOrderExecutor player = new CPlayerUnitOrderExecutor(this.game, unit.getPlayerIndex());
		if (target == null) {
			player.issueImmediateOrder(unit.getHandleId(), with, order, false);
		}
		else {
			player.issueTargetOrder(unit.getHandleId(), with, order, target.getHandleId(), false);
		}
	}

	private CUnit detector() throws IOException {
		final CUnit detector = this.story.place("x003", OWN, 1200, 1000);
		step(UPDATED);
		assertTrue(isSeenBy(OWN));
		return detector;
	}

	@Test
	void trueSightGoesWithTheOwnerOfTheUnit() throws IOException {
		final CUnit detector = detector();
		detector.changeOwner(this.game, THIRD, true);
		step(UPDATED);
		assertFalse(isSeenBy(OWN));
		assertTrue(isSeenBy(THIRD));
		detector.kill(this.game);
		step(UPDATED);
		assertFalse(isSeenBy(THIRD));
	}

	/** An item that is dropped takes its ability with it. */
	@Test
	void trueSightEndsWithItsAbility() throws IOException {
		final CUnit detector = detector();
		for (final CAbility ability : List.copyOf(detector.getAbilities())) {
			if (ability.getAlias().toString().equals("Adet")) {
				detector.remove(this.game, ability);
			}
		}
		step(UPDATED);
		assertFalse(isSeenBy(OWN));
	}

	@Test
	void trueSightIsOffWhilePolymorphed() throws IOException {
		final CUnit detector = detector();
		final CUnit caster = this.story.place("x002", ENEMY, 1200, 1300);
		step(UPDATED);
		order(caster, "Aply", OrderIds.polymorph, detector);
		step(30);
		assertFalse(isSeenBy(OWN));
		step(120);
		assertTrue(isSeenBy(OWN));
	}

	@Test
	void aLoadedOrRemovedUnitDetectsNothing() throws IOException {
		final CUnit detector = detector();
		final CUnit transport = this.story.place("x005", OWN, 1100, 1000);
		step(UPDATED);
		order(transport, "Aloa", OrderIds.load, detector);
		step(140);
		assertTrue(detector.isHidden());
		assertFalse(isSeenBy(OWN));
		final CUnit other = detector();
		this.game.removeUnit(other);
		step(UPDATED);
		assertFalse(isSeenBy(OWN));
	}

	@Test
	void anAttackOnADustedUnitEndsWithTheDust() throws IOException {
		final CUnit user = this.story.place("x002", OWN, 1200, 1000);
		final CUnit fighter = this.story.place("x004", OWN, 1384, 1000);
		step(UPDATED);
		order(user, "AItb", OrderIds.itemdustofappearance, null);
		step(UPDATED);
		assertTrue(isSeenBy(OWN));
		assertFalse(isSeenBy(THIRD));
		assertTrue(fighter.order(this.game, OrderIds.attack, this.unseen));
		user.changeOwner(this.game, THIRD, true);
		step(40);
		assertTrue(isSeenBy(OWN), "the dust stays that of the player who used it");
		assertSame(fighter.getAttackBehavior(), fighter.getCurrentBehavior());
		step(200);
		assertFalse(isSeenBy(OWN));
		assertSame(fighter.getStopBehavior(), fighter.getCurrentBehavior());
		final float life = this.unseen.getLife();
		step(60);
		assertTrue(this.unseen.getLife() >= life);
	}

	@Test
	void faerieFireOnAUnitThatTurnsInvisibleShowsItWhileItLasts() throws IOException {
		final CUnit detector = detector();
		final CUnit caster = this.story.place("x002", OWN, 1200, 1100);
		step(UPDATED);
		order(caster, "Afae", OrderIds.faeriefire, this.unseen);
		step(20);
		detector.kill(this.game);
		step(UPDATED);
		assertTrue(isSeenBy(OWN));
		step(120);
		assertFalse(isSeenBy(OWN));
	}
}
