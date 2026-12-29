package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** A burrow with no worker around refuses Battle Stations, a Meat Wagon with no corpse around refuses to load one. */
class NothingAroundTest {
	private static boolean ordered(final SpellStage stage, final CUnit unit, final int order) {
		return stage.game.call("IssueImmediateOrderById", unit, order).visit(BooleanJassValueVisitor.getInstance());
	}

	@Test
	void battleStations() throws Exception {
		final SpellStage stage = new SpellStage()
				.ability("Ax08", "Abun", "DataA1=4", "Rng1=100", "targs1=ground,friend,player")
				.ability("Ax09", "Abtl", "DataB1=1", "Area1=900", "UnitID1=u002")
				.unitType("u001", "abilList=Ax08,Ax09", "movetp=", "isbldg=1").unitType("u002", "type=peon").start();
		final CUnit burrow = stage.place("u001", 0, 1000, 1000);
		stage.place("u002", 0, 3000, 1000);
		stage.play(5);
		assertFalse(ordered(stage, burrow, OrderIds.battlestations));
		final CUnit worker = stage.place("u002", 0, 1500, 1000);
		stage.play(5);
		assertTrue(ordered(stage, burrow, OrderIds.battlestations));
		assertEquals(OrderIds.smart, worker.getCurrentOrderId());
		stage.play(1);
		// The only one is on its way already.
		assertFalse(ordered(stage, burrow, OrderIds.battlestations));
		stage.game.close();
	}

	@Test
	void getCorpse() throws Exception {
		final SpellStage stage = new SpellStage().ability("Ax08", "Amtc", "DataA1=4", "DataB1=0", "DataC1=1")
				.ability("Ax09", "Amel", "Area1=600", "Rng1=200", "targs1=ground,dead,organic,enemy,friend,neutral")
				.unitType("u001", "abilList=Ax08,Ax09").unitType("u002").start();
		final CUnit wagon = stage.place("u001", 0, 1000, 1000);
		stage.play(5);
		assertFalse(ordered(stage, wagon, OrderIds.loadcorpse));
		stage.place("u002", 0, 1200, 1000).kill(stage.game.game);
		stage.play(100);
		assertTrue(ordered(stage, wagon, OrderIds.loadcorpse));
		stage.game.close();
	}
}
