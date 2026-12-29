package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld.FIGHTER;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** A spell that counts what it made still knows it after its caster was silenced. */
class SummonsAfterSilenceTest {
	private static final class Caster extends ContinuedGame.Story {
		private final String code;

		private Caster(final String code) {
			this.code = code;
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			return "[ymak]" + FIGHTER + "acquire=0\ntype=\nHP=900\nmanaN=900\nmana0=900\nabilList=Aspl\n[ysum]" + FIGHTER
					+ "acquire=0\nHP=300\nabilList=\n[yliv]" + FIGHTER + "acquire=0\ntype=\nHP=300\n";
		}

		@Override
		String abilities() {
			return "[Aspl]\ncode=" + this.code
					+ "\nlevels=1\nRng1=1500\nCost1=10\nCool1=1\nArea1=900\nDur1=60\nHeroDur1=60\nUnitID1=ysum\nBuffID1=Bsum\n"
					+ "targs1=ground,air,organic,enemy,friend,neutral,self,alive,dead,vuln,invu\n"
					+ (this.code.equals("AOsf") ? "DataB1=2\n"
							: this.code.equals("AUcb") ? "DataA1=2\nDataB1=0\nDataC1=ysum\nDataD1=ysum\nDataE1=2\n"
									: "DataA1=1\nDataB1=1\nDataC1=ysum\nDataD1=ysum\nDataE1=2\nDataF1=1\n");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("ymak", 0, 1000, 1000);
				for (int i = 0; i < 3; i++) {
					game.place("yliv", 1, 1100 + (i * 60), 1100);
				}
			}
			if (step == 2) {
				for (int i = 0; i < 3; i++) {
					game.unit("yliv", 1, i).kill(game.game);
				}
			}
		}
	}

	private static int alive(final ContinuedGame game) {
		int alive = 0;
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			if (unit.getTypeId().equals(War3ID.fromString("ysum")) && !unit.isDead() && !unit.isRemovedFromGame()) {
				alive++;
			}
		}
		return alive;
	}

	private static void silence(final ContinuedGame game, final int until) {
		final CUnit caster = game.unit("ymak", 0, 0);
		final StateModBuff silence = new StateModBuff(StateModBuffType.DISABLE_SPELLS, 1);
		caster.addStateModBuff(silence);
		caster.computeUnitState(game.game, StateModBuffType.DISABLE_SPELLS);
		game.playTo(until);
		caster.removeStateModBuff(silence);
		caster.computeUnitState(game.game, StateModBuffType.DISABLE_SPELLS);
	}

	private static void cast(final ContinuedGame game, final int order, final int until) {
		final CUnit caster = game.unit("ymak", 0, 0);
		final int spell = ContinuedGame.ability(caster, "Aspl");
		final CPlayerUnitOrderExecutor player = new CPlayerUnitOrderExecutor(game.game, 0);
		if (order == OrderIds.carrionscarabs) {
			player.issueTargetOrder(caster.getHandleId(), spell, order, corpse(game).getHandleId(), false);
		}
		else {
			player.issueImmediateOrder(caster.getHandleId(), spell, order, false);
		}
		game.playTo(until);
	}

	private static CUnit corpse(final ContinuedGame game) {
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			if (unit.getTypeId().equals(War3ID.fromString("yliv")) && !unit.isRemovedFromGame()) {
				return unit;
			}
		}
		throw new IllegalStateException("no corpse left");
	}

	private static void check(final String code, final int order) throws IOException {
		final ContinuedGame game = new ContinuedGame(new Caster(code));
		// Fresh bodies; they lie for a while before a spell can use them.
		game.playTo(100);
		cast(game, order, 200);
		assertEquals(2, alive(game), code);
		silence(game, 210);
		cast(game, order, 310);
		assertEquals(2, alive(game), code);
		game.close();
	}

	@Test
	void theNewWolvesTakeThePlaceOfTheOldOnes() throws IOException {
		check("AOsf", OrderIds.spiritwolf);
	}

	@Test
	void theNewBeetlesCountWithTheOldOnes() throws IOException {
		check("AUcb", OrderIds.carrionscarabs);
	}

	@Test
	void theNewSpiritsOfVengeanceCountWithTheOldOnes() throws IOException {
		check("Avng", OrderIds.vengeance);
	}
}
