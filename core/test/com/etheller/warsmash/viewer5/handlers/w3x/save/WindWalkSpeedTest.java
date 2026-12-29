package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/** Wind Walk passes the limit the constants set for bonuses, but not the greatest speed there is. */
class WindWalkSpeedTest {
	private static float speed(final String share, final String... type) throws Exception {
		final String[] fields = new String[type.length + 2];
		fields[0] = "spd=300";
		fields[1] = "abilList=AOwk";
		System.arraycopy(type, 0, fields, 2, type.length);
		final SpellStage stage = new SpellStage("AOwk").with("AOwk", "DataB1=" + share).unitType("u001", fields)
				.constants("MaxUnitSpeed=400", "MinUnitSpeed=100").start();
		final CUnit unit = stage.place("u001", 0, 1000, 1000);
		stage.order(unit, "AOwk", OrderIds.windwalk);
		stage.play(20);
		final float speed = unit.getSpeed();
		stage.play(60);
		assertEquals(300, unit.getSpeed());
		stage.game.close();
		return speed;
	}

	@Test
	void aFastHeroWalksAt510() throws Exception {
		assertEquals(510, speed("0.7"), 0.01);
		assertEquals(522, speed("0.9"), 0.01);
		assertEquals(450, speed("0.9", "maxSpd=450"), 0.01);
	}

	@Test
	void otherBonusesKeepTheLimit() throws Exception {
		final SpellStage stage = new SpellStage("AOwk").unitType("u001", "spd=300")
				.constants("MaxUnitSpeed=400", "MinUnitSpeed=100").start();
		final CUnit unit = stage.place("u001", 0, 1000, 1000);
		unit.addNonStackingStatBuff(stage.game.game,
				new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, "bloodlust", 0.7f));
		assertEquals(400, unit.getSpeed(), 0.01);
		stage.game.close();
	}
}
