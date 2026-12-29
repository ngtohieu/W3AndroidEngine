package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a script learns of Mirror Image: the end of the cast at its effect, and the food of the images. */
class MirrorImageScriptTest {
	private static int food(final SpellStage stage, final CUnit unit) {
		return stage.game.call("GetUnitFoodUsed", unit).visit(IntegerJassValueVisitor.getInstance());
	}

	/** Measured on 1.29: the order is taken and current in the event, gone right after it, and the walk before is over. */
	@Test
	void anOrderGivenAtTheEndOfTheCastIsForgotten() throws Exception {
		final List<String> inEvent = new ArrayList<>();
		final CUnit[] caster = new CUnit[1];
		final SpellStage stage = new SpellStage() {
			@Override
			String script() {
				return super.script()
						+ "native IssuePointOrderById takes unit u, integer id, real x, real y returns boolean\n";
			}

			@Override
			void whileSaid(final String what, final ContinuedGame game) {
				if (what.startsWith("event " + SpellStage.ENDCAST + " ")) {
					final Object taken = game.call("IssuePointOrderById", caster[0], OrderIds.move, 3000f, 1000f);
					inEvent.add(((BooleanJassValue) taken).getValue() + " " + caster[0].getCurrentOrderId());
				}
			}
		}.ability("AOmi", "AOmi", "DataA1=2", "DataB1=0", "DataC1=2", "DataD1=0.5", "Dur1=4", "HeroDur1=4", "Cost1=10",
				"Cool1=1", "BuffID1=BOmi", "Missilespeed=1000").unitType("u001", "abilList=AOmi").start();
		caster[0] = stage.place("u001", 0, 1000, 1000);
		stage.play(1);
		stage.game.call("IssuePointOrderById", caster[0], OrderIds.move, 3000f, 1000f);
		stage.play(5);
		stage.order(caster[0], "AOmi", OrderIds.mirrorimage);
		while (inEvent.isEmpty()) {
			stage.play(1);
		}
		assertEquals(List.of("true " + OrderIds.move), inEvent);
		assertEquals(0, caster[0].getCurrentOrderId());
		stage.play(25);
		assertFalse(caster[0].isHidden());
		final float x = caster[0].getX();
		stage.play(40);
		assertEquals(x, caster[0].getX());
		assertEquals(0, caster[0].getCurrentOrderId());
		int images = 0;
		for (final CUnit unit : stage.game.game.getUnits()) {
			images += unit.isIllusion() && !unit.isDead() ? 1 : 0;
		}
		assertEquals(2, images);
		stage.game.close();
	}

	@Test
	void theCastIsToldOverAtItsEffectAndImagesAnswerTheirFood() throws Exception {
		final SpellStage stage = new SpellStage()
				.ability("AOmi", "AOmi", "DataA1=2", "DataB1=0", "DataC1=2", "DataD1=0.5", "Dur1=4", "HeroDur1=4",
						"Cost1=10", "Cool1=1", "BuffID1=BOmi", "Missilespeed=1000")
				.unitType("u001", "abilList=AOmi", "fused=5").start();
		final CUnit caster = stage.place("u001", 0, 1000, 1000);
		stage.game.game.getPlayer(0).setUnitFoodUsed(caster, 5);
		assertEquals(5, food(stage, caster));
		stage.play(1);
		final int before = stage.game.game.getPlayer(0).getFoodUsed();
		for (int cast = 0; cast < 2; cast++) {
			stage.order(caster, "AOmi", OrderIds.mirrorimage);
			stage.play(9);
			assertTrue(caster.isHidden());
			stage.play(21);
			assertFalse(caster.isHidden());
			int images = 0;
			for (final CUnit unit : stage.game.game.getUnits()) {
				if (unit.isIllusion() && !unit.isDead()) {
					images++;
					assertEquals(5, food(stage, unit));
				}
			}
			assertEquals(2, images);
			assertEquals(before, stage.game.game.getPlayer(0).getFoodUsed());
		}
		assertEquals(List.of(), stage.steps(caster, SpellStage.FINISH));
		assertEquals(stage.steps(caster, SpellStage.EFFECT), stage.steps(caster, SpellStage.ENDCAST));
		assertEquals(2, stage.steps(caster, SpellStage.ENDCAST).size());
		stage.game.close();
	}
}
