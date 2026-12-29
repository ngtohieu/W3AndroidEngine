package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Measured on 1.29: a fog modifier a script makes in the game shows its state once, started or not, from the next step
 * until the next update of the whole fog; one destroyed in the step it was made in shows nothing.
 */
class FogModifierMadeInTheGameTest {
	private static final int END = 60;
	private static final int MASKED = 1;
	private static final int FOGGED = 2;
	private static final int VISIBLE = 4;

	/** Says at each step how a place stands to three players, the second of whom the first shares his vision with. */
	private static ContinuedGame.Story story(final int step, final String... made) {
		final List<String> lines = new ArrayList<>(List.of("type alliancetype extends handle",
				"native ConvertAllianceType takes integer i returns alliancetype",
				"native SetPlayerAlliance takes player p, player q, alliancetype a, boolean b returns nothing",
				"native CreateFogModifierRadius takes player p, fogstate s, real x, real y, real r, boolean shared, boolean after returns fogmodifier",
				"native IsVisibleToPlayer takes real x, real y, player p returns boolean",
				"native IsFoggedToPlayer takes real x, real y, player p returns boolean",
				"native SetFogStateRect takes player p, fogstate s, rect r, boolean shared returns nothing",
				"globals", "integer count = 0", "fogmodifier m", "fogmodifier n", "endglobals",
				"function At takes player p returns string", "if IsVisibleToPlayer(3400, 3400, p) then", "return \"v\"",
				"elseif IsFoggedToPlayer(3400, 3400, p) then", "return \"f\"", "endif", "return \"m\"", "endfunction",
				"function Tick takes nothing returns nothing", "set count = count + 1",
				"call Say(At(Player(0)) + At(Player(1)) + At(Player(2)))", "if count == " + step + " then"));
		lines.addAll(List.of(made));
		lines.addAll(List.of("call Say(\"made\" + At(Player(0)) + At(Player(1)) + At(Player(2)))", "endif", "endfunction",
				"function main takes nothing returns nothing",
				"call SetPlayerAlliance(Player(0), Player(1), ConvertAllianceType(5), true)",
				"call TimerStart(CreateTimer(), 0.05, true, function Tick)", "endfunction"));
		return new ContinuedGameTest.Scripted(lines.toArray(new String[0]));
	}

	private static String create(final boolean round, final int state) {
		return round ? "CreateFogModifierRadius(Player(0), ConvertFogState(" + state + "), 3400, 3400, 500, false, false)"
				: "CreateFogModifierRect(Player(0), ConvertFogState(" + state + "), Rect(3000, 3000, 3800, 3800), false, false)";
	}

	/** The states a player's place goes through, each with the number of steps it lasts; the last without. */
	private static List<String> play(final ContinuedGame.Story story, final int player) throws IOException {
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(END);
		final List<String> runs = new ArrayList<>();
		char last = 0;
		int length = 0;
		for (final String line : game.said) {
			final String what = line.substring(line.indexOf(' ') + 1);
			if (what.startsWith("made")) {
				// nothing yet in the step itself
				assertEquals(last, what.charAt(4 + player), line);
				continue;
			}
			if (what.charAt(player) != last) {
				if (last != 0) {
					runs.add("" + last + length);
				}
				last = what.charAt(player);
				length = 0;
			}
			length++;
		}
		runs.add("" + last);
		game.close();
		return runs;
	}

	@Test
	void oneLeftAloneShowsItsPlaceOnceAndLeavesItFogged() throws IOException {
		for (final boolean round : new boolean[] { false, true }) {
			final List<Integer> lengths = new ArrayList<>();
			for (int step = 17; step < 25; step++) {
				final ContinuedGame.Story story = story(step, "set m = " + create(round, VISIBLE));
				for (int player = 0; player < 2; player++) {
					final List<String> runs = play(story, player);
					// from 0.05 s after the call
					assertEquals("m" + step, runs.get(0), runs.toString());
					assertEquals(3, runs.size(), runs.toString());
					assertEquals("f", runs.get(2));
					if (player == 0) {
						lengths.add(Integer.parseInt(runs.get(1).substring(1)));
					}
				}
				assertEquals(List.of("m"), play(story, 2));
			}
			// until the update of the whole fog, every 0.4 s, which comes after the script's timer in its step
			lengths.sort(null);
			assertEquals(List.of(2, 3, 4, 5, 6, 7, 8, 9), lengths);
		}
	}

	@Test
	void oneDestroyedInTheSameStepShowsNothing() throws IOException {
		for (final boolean round : new boolean[] { false, true }) {
			for (final int state : new int[] { VISIBLE, FOGGED }) {
				for (final String started : new String[] { "", "call FogModifierStart(m)" }) {
					for (int step = 17; step < 25; step++) {
						assertEquals(List.of("m"),
								play(story(step, "set m = " + create(round, state), started, "call DestroyFogModifier(m)"), 0));
					}
				}
			}
		}
	}

	@Test
	void theOtherStatesAreSetOnceToo() throws IOException {
		for (final boolean round : new boolean[] { false, true }) {
			assertEquals(List.of("m20", "f"), play(story(20, "set m = " + create(round, FOGGED)), 0));
			assertEquals(List.of("m20", "f"), play(story(20, "set m = " + create(round, VISIBLE), "set n = " + create(round, FOGGED)), 0));
			// of several made in one step the last decides
			assertEquals(3, play(story(20, "set n = " + create(round, FOGGED), "set m = " + create(round, VISIBLE)), 0).size());
			assertEquals(List.of("m"), play(story(20, "set m = " + create(round, VISIBLE), "set n = " + create(round, MASKED)), 0));
		}
	}

	@Test
	void oneThatWaitsSurvivesASave() throws IOException {
		for (int step = 17; step < 25; step++) {
			for (final int state : new int[] { VISIBLE, FOGGED }) {
				assertEquals("", ContinuedGame.differences(story(step, "set m = " + create(false, state),
						"set n = " + create(true, VISIBLE), "call DestroyFogModifier(n)"), step - 3, step + 4, 1, 45));
			}
		}
	}
}
