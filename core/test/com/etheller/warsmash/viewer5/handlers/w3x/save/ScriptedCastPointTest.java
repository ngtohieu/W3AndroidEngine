package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** The time before and after the effect of a cast that a script gives to one unit (UNIT_RF_CAST_POINT, _BACK_SWING). */
class ScriptedCastPointTest {
	private static final String COPY = "Q000";

	private static ContinuedGame game(final String id) throws IOException {
		return ScriptedAbilities.withFields(new ContinuedGame(new ScriptedAbilities(id) {
			@Override
			String script() {
				return super.script() + String.join("\n", "type unitrealfield extends handle",
						"native ConvertUnitRealField takes integer i returns unitrealfield",
						"native BlzSetUnitRealField takes unit u, unitrealfield f, real value returns boolean",
						"function SetUnit takes unit u, integer id, integer field, real value returns nothing",
						"call BlzSetUnitRealField(u, ConvertUnitRealField(field), value)", "endfunction", "");
			}
		}.copy(COPY, "Cool1", "50", "Cool2", "50", "Cast1", "0", "Cast2", "0", "Cost1", "0", "Cost2", "0")));
	}

	/** The steps from the order to the effect, and from there to the end of the cast. */
	@SuppressWarnings("unchecked")
	private static int[] cast(final String id, final float castPoint, final float backswing) throws IOException {
		final ContinuedGame game = game(id);
		try {
			final CUnit caster = game.place(ScriptedAbilities.CARRIER, 0, 1000, 1000);
			game.place(ScriptedAbilities.CARRIER, 1, 1150, 1000);
			ScriptedAbilities.call(game, "Learn", caster, COPY, null, 0);
			if (castPoint >= 0) {
				ScriptedAbilities.call(game, "SetUnit", caster, COPY, "ucpt", castPoint);
				ScriptedAbilities.call(game, "SetUnit", caster, COPY, "ucbs", backswing);
			}
			game.playTo(20);
			final CAbility ability = BehaviorSpells.ability(caster, COPY);
			ScriptedAbilities.use(game, caster, COPY, 1000, 1000);
			((List<Runnable>) TestObjects.get(game, "orders")).forEach(Runnable::run);
			final int[] steps = new int[2];
			final War3ID alias = War3ID.fromString(COPY);
			int tick = 20;
			while (caster.getCooldownRemainingTicks(game.game, ability, alias) <= 0) {
				game.playTo(++tick);
				assertTrue(++steps[0] < 200, id + " has no effect");
			}
			while (caster.getCurrentBehavior().getHighlightOrderId() != OrderIds.stop) {
				game.playTo(++tick);
				if (++steps[1] >= 200) {
					break;
				}
			}
			return steps;
		}
		finally {
			game.close();
		}
	}

	@Test
	void aCastTakesTheTimeTheScriptSet() throws IOException {
		for (final String id : new String[] { "AHtb", "AHtc", "AOcl", "Aslo", "AOsh" }) {
			final int[] none = cast(id, 0, 0);
			assertEquals(22, cast(id, 1.1f, 0)[0] - none[0], id);
			assertEquals(22, cast(id, 0, 1.1f)[1] - none[1], 1, id);
		}
	}

	@Test
	void theTimesAreTheUnitsOwnAndNeverNegative() throws IOException {
		final ContinuedGame game = game("AHtc");
		final CUnit caster = game.place(ScriptedAbilities.CARRIER, 0, 1000, 1000);
		ScriptedAbilities.call(game, "SetUnit", caster, COPY, "ucpt", 1.5f);
		ScriptedAbilities.call(game, "SetUnit", caster, COPY, "ucbs", 0.75f);
		assertEquals(1.5f, caster.getCastPoint());
		assertEquals(0.75f, caster.getCastBackswingPoint());
		ScriptedAbilities.call(game, "SetUnit", caster, COPY, "ucpt", -3);
		assertEquals(0, caster.getCastPoint());
		game.close();
	}
}
