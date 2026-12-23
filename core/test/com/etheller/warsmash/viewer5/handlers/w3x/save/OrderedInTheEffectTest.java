package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * What a script does to a caster in the events its own spell brings about, entering a region or doing damage, holds: the
 * cast ends once and does not take the unit back.
 */
class OrderedInTheEffectTest {
	private static final float THERE = 2400;

	/** The caster is given a line of script when it comes into the region round the place, or when its spell hurts. */
	private static final class Story extends ContinuedGameTest.Scripted {
		private final String spell;
		private final String castPoint;

		Story(final String spell, final String line, final String castPoint) {
			super("native GetEventDamageSource takes nothing returns unit",
					"native SetUnitPosition takes unit u, real x, real y returns nothing",
					"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event",
					"native ConvertUnitEvent takes integer i returns unitevent",
					"native IssuePointOrderById takes unit u, integer i, real x, real y returns boolean", "globals",
					"unit c = null", "unit e = null", "boolean done = false", "endglobals",
					"function Act takes unit u returns nothing", "if u == c and not done then", "set done = true", line,
					"endif", "endfunction", "function In takes nothing returns nothing", "call Act(GetTriggerUnit())",
					"endfunction", "function Hurt takes nothing returns nothing", "call Act(GetEventDamageSource())",
					"endfunction", "function Hear takes nothing returns nothing", "local trigger b = CreateTrigger()",
					"call TriggerRegisterUnitEvent(b, e, ConvertUnitEvent(52))", "call TriggerAddAction(b, function Hurt)",
					"endfunction", "function main takes nothing returns nothing", "local region r = CreateRegion()",
					"local trigger a = CreateTrigger()", "call RegionAddRect(r, Rect(2200, 800, 2700, 1200))",
					"call TriggerRegisterEnterRegion(a, r, null)", "call TriggerAddAction(a, function In)",
					"call TimerStart(CreateTimer(), 0.3, false, function Hear)", "endfunction");
			this.spell = spell;
			this.castPoint = castPoint;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			final String unit = OldSaveWorld.FIGHTER.replace("castpt=0.3", "castpt=" + this.castPoint)
					+ "\nacquire=0\nmanaN=900\nmana0=900\n";
			return "[x001]\n" + unit + "[x002]\n" + unit + "abilList=AEbl,AHmt,AHbz,AHtc,AOeq\n";
		}

		@Override
		String abilities() {
			final String targets = "\nlevels=1\nCost1=1\nCool1=0\n"
					+ "targs1=ground,air,structure,friend,self,player,neutral,organic,mechanical,vuln,invu,enemies\n";
			return "[AEbl]\ncode=AEbl" + targets + "DataA1=9000\nRng1=9000\nDur1=0.33\nHeroDur1=0.33\n[AHmt]\ncode=AHmt"
					+ targets + "DataA1=3\nDataB1=0.6\nDataC1=1\nArea1=300\nRng1=9000\n[AHbz]\ncode=AHbz" + targets
					+ "Rng1=400\nCast1=1\nArea1=300\nDataA1=6\nDataB1=20\nDataC1=3\nDataD1=0.5\nDataE1=0.5\nDataF1=100\n"
					+ "[AHtc]\ncode=AHtc" + targets + "DataA1=20\nArea1=300\nDur1=1\nHeroDur1=1\n[AOeq]\ncode=AOeq" + targets
					+ "Rng1=400\nArea1=300\nDur1=8\nHeroDur1=8\nDataA1=1\nDataB1=20\nDataC1=0.5\nDataD1=300\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 3) {
				game.game.getGlobalScope().setGlobal("c", unit(game, game.place("x002", 0, 700, 1000)));
				game.game.getGlobalScope().setGlobal("e", unit(game, game.place("x001", 1, THERE, 1000)));
			}
			else if (step == 4) {
				game.place("x001", 0, THERE, 1100);
			}
			else if (step == 10) {
				cast(game, game.unit("x002", 0, 0), game.unit("x001", 1, 0));
			}
		}

		private void cast(final ContinuedGame game, final CUnit caster, final CUnit enemy) {
			switch (this.spell) {
			case "blink":
				game.order(caster, "AEbl", OrderIds.blink, THERE, 1000, false);
				break;
			case "mass teleport":
				game.order(caster, "AHmt", OrderIds.massteleport, game.unit("x001", 0, 0).getHandleId(), false);
				break;
			case "thunder clap":
				caster.setPointAndCheckUnstuck(THERE - 100, 1300, game.game);
				enemy.setPointAndCheckUnstuck(THERE, 1300, game.game);
				game.order(caster, "AHtc", OrderIds.thunderclap, false);
				break;
			case "blizzard":
				game.order(caster, "AHbz", OrderIds.blizzard, 1300, 1000, false);
				break;
			default:
				throw new IllegalArgumentException(this.spell);
			}
		}

		private static JassValue unit(final ContinuedGame game, final CUnit unit) {
			return new HandleJassValue((HandleJassType) game.game.getGlobalScope().parseType("unit"), unit);
		}
	}

	@ParameterizedTest
	@CsvSource({ "blink", "mass teleport", "thunder clap" })
	void anOrderGivenWhileTheSpellTakesEffectIsCarriedOut(final String spell) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Story(spell, "call IssuePointOrderById(c, " + OrderIds.move + ", 2400, 1700)", "0.3"));
		game.playTo(150);
		final CUnit caster = game.unit("x002", 0, 0);
		assertEquals(1700, caster.getY(), 40);
		assertEquals(THERE, caster.getX(), 40);
		game.close();
	}

	@ParameterizedTest
	@CsvSource({ "blink", "mass teleport", "thunder clap" })
	void aPlaceGivenWhileTheSpellTakesEffectIsKept(final String spell) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Story(spell, "call SetUnitPosition(c, 1500, 1700)", "0.3"));
		game.playTo(80);
		final CUnit caster = game.unit("x002", 0, 0);
		assertEquals("1500.0,1700.0", caster.getX() + "," + caster.getY());
		assertEquals(0, caster.getCurrentOrderId());
		game.close();
	}

	@ParameterizedTest
	@CsvSource({ "0", "0.01", "0.3" })
	void aChannelBeginsAfterAWalkIntoRange(final String castPoint) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Story("blizzard", "", castPoint));
		game.playTo(10);
		final CUnit caster = game.unit("x002", 0, 0);
		boolean channelled = false;
		for (int step = 11; step < 80; step++) {
			game.playTo(step);
			final CBehavior behavior = caster.getCurrentBehavior();
			channelled |= (behavior != null) && behavior.isChanneling();
		}
		assertTrue(channelled);
		assertEquals(899, caster.getMana(), "paid once");
		assertEquals(OrderIds.blizzard, caster.getCurrentOrderId());
		game.close();
	}
}
