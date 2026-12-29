package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;

/** A unit that holds its position still does when Hex on it is over; one on its way has no order any more. */
class HoldAfterHexTest {
	private SpellStage stage;
	private CUnit victim;

	private void hexed(final int order) throws Exception {
		this.stage = new SpellStage("AOhx").with("AOhx", "Dur1=2", "HeroDur1=2",
				"DataB1=u001\nDataC1=u001\nDataD1=u001\nDataE1=u001\ntargs1=ground,air,enemy,neutral,organic")
				.unitType("u001", "spd=100").unitType("u002", "acquire=800", "rangeN1=100", "spd=270", "race=human")
				.start();
		final CUnit caster = this.stage.place(BehaviorSpells.caster("AOhx"), 0, 1000, 1000);
		this.victim = this.stage.place("u002", 1, 1300, 1000);
		this.stage.orders.add(() -> {
			if (order == OrderIds.move) {
				this.victim.order(this.stage.game.game, order,
						new AbilityPointTarget(1300, 3000));
			}
			else {
				this.victim.order(this.stage.game.game, order, null);
			}
		});
		this.stage.play(3);
		this.stage.orders.add(() -> BehaviorSpells.order(this.stage.game, caster, "AOhx", this.victim, false));
		for (int i = 0; (i < 60) && !this.victim.isUnitType(CUnitTypeJass.POLYMORPHED); i++) {
			this.stage.play(1);
		}
		assertTrue(this.victim.isUnitType(CUnitTypeJass.POLYMORPHED));
		for (int i = 0; (i < 100) && this.victim.isUnitType(CUnitTypeJass.POLYMORPHED); i++) {
			this.stage.play(1);
		}
		assertFalse(this.victim.isUnitType(CUnitTypeJass.POLYMORPHED));
	}

	@Test
	void itStillHoldsItsPosition() throws Exception {
		hexed(OrderIds.holdposition);
		assertTrue(this.victim.getCurrentBehavior() == this.victim.getHoldPositionBehavior());
		final float x = this.victim.getX();
		this.stage.play(60);
		assertEquals(x, this.victim.getX(), 1f);
		assertTrue(this.victim.getCurrentBehavior() == this.victim.getHoldPositionBehavior());
		this.stage.game.close();
	}

	@Test
	void aWalkIsOver() throws Exception {
		hexed(OrderIds.move);
		final float y = this.victim.getY();
		this.stage.play(20);
		// It goes back to the enemy it saw before.
		assertTrue(this.victim.getY() < y);
		this.stage.game.close();
	}
}
