package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;

/**
 * What GetPlayerTechCount and GetPlayerTechResearched count for a player with one hall, one keep, two castles, an
 * altar, a living and a dead hero and two levels of an upgrade. Their last argument, whether only the type itself
 * counts, makes no difference: it is not known what it leaves out in 1.29.
 */
class TechCountNativesTest {
	private static final String HALL = "x0h1";
	private static final String KEEP = "x0h2";
	private static final String CASTLE = "x0h3";
	private static final String ALTAR = "x0a1";

	private static final Object[][] COUNTS = {
			// the type, and the types that name it as what they stand for
			{ HALL, 4 }, { KEEP, 3 }, { CASTLE, 2 }, { ALTAR, 1 },
			// tech equivalents
			{ "TALT", 1 }, { "TWN1", 4 }, { "TWN2", 3 }, { "TWN3", 2 },
			// the living heroes, the levels of an upgrade, a type the player has none of
			{ "HERO", 1 }, { "Rx01", 2 }, { "x001", 0 },
	};

	private static final class Counting extends ContinuedGame.Story {
		@Override
		String units() {
			final String building = OldSaveWorld.FIGHTER + "\nweapsOn=0\nisbldg=1\n";
			return String.join("\n", "[" + HALL + "]", building, "[" + KEEP + "]", building + "DependencyOr=" + HALL,
					"[" + CASTLE + "]", building + "DependencyOr=" + HALL + "," + KEEP, "[" + ALTAR + "]", building,
					"[x001]", OldSaveWorld.FIGHTER, "[Xh01]", OldSaveWorld.FIGHTER, "STR=22", "AGI=13", "INT=17",
					"Primary=STR", "Propernames=First", "nameCount=1", "");
		}

		@Override
		String upgrades() {
			return "[Rx01]\nmaxlevel=3\n";
		}

		@Override
		String script() {
			final StringBuilder counts = new StringBuilder();
			for (final Object[] row : COUNTS) {
				for (final String only : new String[] { "false", "true" }) {
					counts.append("call Say(\"").append(row[0]).append(' ').append(only)
							.append(" \" + I2S(GetPlayerTechCount(Player(0), '").append(row[0]).append("', ").append(only)
							.append(")))\nif GetPlayerTechResearched(Player(0), '").append(row[0]).append("', ")
							.append(only).append(") then\ncall Say(\"").append(row[0]).append(' ').append(only)
							.append(" has\")\nendif\n");
				}
			}
			return String.join("\n", "type event extends agent", "type triggeraction extends agent",
					"native CreateUnit takes player p, integer i, real x, real y, real face returns unit",
					"native KillUnit takes unit u returns nothing",
					"native SetPlayerTechResearched takes player p, integer i, integer level returns nothing",
					"native GetPlayerTechCount takes player p, integer i, boolean only returns integer",
					"native GetPlayerTechResearched takes player p, integer i, boolean only returns boolean",
					"native TriggerRegisterTimerEvent takes trigger t, real timeout, boolean periodic returns event",
					"function Count takes nothing returns nothing", counts + "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call CreateUnit(Player(0), '" + HALL + "', 200, 200, 0)",
					"call CreateUnit(Player(0), '" + KEEP + "', 400, 200, 0)",
					"call CreateUnit(Player(0), '" + CASTLE + "', 600, 200, 0)",
					"call CreateUnit(Player(0), '" + CASTLE + "', 800, 200, 0)",
					"call CreateUnit(Player(0), '" + ALTAR + "', 200, 600, 0)",
					"call CreateUnit(Player(1), '" + HALL + "', 1200, 1200, 0)",
					"call CreateUnit(Player(0), 'Xh01', 400, 600, 0)",
					"call KillUnit(CreateUnit(Player(0), 'Xh01', 600, 600, 0))",
					"call SetPlayerTechResearched(Player(0), 'Rx01', 2)", "call TriggerRegisterTimerEvent(t, 1, false)",
					"call TriggerAddAction(t, function Count)", "endfunction", "");
		}
	}

	private static List<War3ID> ids(final String... names) {
		return Arrays.stream(names).map(War3ID::fromString).collect(java.util.stream.Collectors.toList());
	}

	@Test
	void theLastArgumentLeavesNothingOut() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Counting());
		final Map<War3ID, List<War3ID>> equivalents = new HashMap<>();
		equivalents.put(War3ID.fromString("TALT"), ids(ALTAR));
		equivalents.put(War3ID.fromString("TWN1"), ids(HALL, KEEP, CASTLE));
		equivalents.put(War3ID.fromString("TWN2"), ids(KEEP, CASTLE));
		equivalents.put(War3ID.fromString("TWN3"), ids(CASTLE));
		game.game.getUnitData().setTechEquivalents(equivalents);
		game.playTo(40);
		game.close();
		final StringBuilder said = new StringBuilder();
		for (final String line : game.said) {
			said.append(line.substring(line.indexOf(' ') + 1)).append('\n');
		}
		final StringBuilder expected = new StringBuilder();
		for (final Object[] row : COUNTS) {
			for (final String only : new String[] { "false", "true" }) {
				expected.append(row[0]).append(' ').append(only).append(' ').append(row[1]).append('\n');
				if ((Integer) row[1] > 0) {
					expected.append(row[0]).append(' ').append(only).append(" has\n");
				}
			}
		}
		assertEquals(expected.toString(), said.toString());
	}
}
