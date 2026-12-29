package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityRally;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;

/** A script may name any level of an ability, whatever its data has. */
class AbilityLevelOutsideTest {
	private static final String COPY = "Q000";
	private static final int[] LEVELS = { 3, 100, Integer.MAX_VALUE, 0, -1, Integer.MIN_VALUE };

	/** Its two levels have numbers; the script asks for others. */
	private static ContinuedGame game(final String id) throws IOException {
		return ScriptedAbilities.withFields(new ContinuedGame(new ScriptedAbilities(id) {
			@Override
			String script() {
				return super.script() + "native GetUnitAbilityLevel takes unit u, integer id returns integer\n"
						+ "native SetAbilityLevel takes unit u, ability a, integer level returns integer\n"
						+ function("SetOwn", "call SetAbilityLevel(u, BlzGetUnitAbility(u, id), R2I(value))")
						+ function("ReadBack", "local ability a = BlzGetUnitAbility(u, id)",
								"call BlzSetAbilityRealLevelField(a, ConvertAbilityRealLevelField(field), R2I(value), 5)",
								"call BlzSetAbilityIntegerLevelField(a, ConvertAbilityIntegerLevelField(field), R2I(value), 5)",
								"call BlzSetAbilityStringLevelField(a, ConvertAbilityStringLevelField(field), R2I(value), \"x\")");
			}

			private String function(final String name, final String... body) {
				return "function " + name + " takes unit u, integer id, integer field, real value returns nothing\n"
						+ String.join("\n", body) + "\nendfunction\n";
			}
		}.copy(COPY)));
	}

	@Test
	void aLevelOutsideTheDataIsTheNearestOneItHas() throws IOException {
		final TreeMap<String, String> wrong = new TreeMap<>();
		for (final String id : ScriptedAbilities.everyId()) {
			final ContinuedGame game = game(id);
			try {
				final CUnit unit = game.place(ScriptedAbilities.CARRIER, 0, 1000, 1000);
				ScriptedAbilities.call(game, "Learn", unit, COPY, null, 0);
				final CAbility ability = BehaviorSpells.ability(unit, COPY);
				if (!(ability instanceof CLevelingAbility)) {
					continue;
				}
				// A rally point has no levels of its own.
				final int highest = ability instanceof CAbilityRally ? 1 : 2;
				for (final int level : LEVELS) {
					ScriptedAbilities.call(game, "SetOwn", unit, COPY, null, level);
					final int is = ((CLevelingAbility) ability).getLevel();
					if (is != (level > 2 ? highest : 1)) {
						wrong.put(id, level + " gave " + is);
					}
					for (int field = 0; field < 19; field++) {
						ScriptedAbilities.call(game, "ReadBack", unit, COPY, String.format("f%03d", field), level);
					}
				}
				game.playTo(6);
			}
			catch (final RuntimeException exc) {
				Throwable cause = exc;
				while (cause.getCause() != null) {
					cause = cause.getCause();
				}
				wrong.put(id, cause + " " + (cause.getStackTrace().length > 0 ? cause.getStackTrace()[0] : ""));
			}
			finally {
				game.close();
			}
		}
		assertEquals(new TreeMap<>(), wrong);
	}

	@Test
	void aLevelSetAfterRaisingPastTheDataIsTheOneRead() throws IOException {
		final ContinuedGame game = game("AHbz");
		try {
			final CUnit unit = game.place(ScriptedAbilities.CARRIER, 0, 1000, 1000);
			ScriptedAbilities.call(game, "Learn", unit, COPY, null, 0);
			for (int i = 0; i < 3; i++) {
				ScriptedAbilities.call(game, "Raise", unit, COPY, null, 0);
			}
			final int id = War3ID.fromString(COPY).getValue();
			assertEquals("3", game.call("GetUnitAbilityLevel", unit, id).toString());
			ScriptedAbilities.call(game, "SetOwn", unit, COPY, null, 1);
			assertEquals("1", game.call("GetUnitAbilityLevel", unit, id).toString());
		}
		finally {
			game.close();
		}
	}
}
