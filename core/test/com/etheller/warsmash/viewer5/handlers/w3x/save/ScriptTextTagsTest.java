package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The numbers of the floating texts scripts make, and what a save keeps of them. */
class ScriptTextTagsTest {
	private static final String NATIVES = String.join("\n", "type texttag extends handle",
			"native CreateTextTag takes nothing returns texttag", "native DestroyTextTag takes texttag t returns nothing",
			"native SetTextTagPermanent takes texttag t, boolean flag returns nothing",
			"native SetTextTagLifespan takes texttag t, real lifespan returns nothing",
			"native SetTextTagVelocity takes texttag t, real x, real y returns nothing",
			"native SetTextTagVisibility takes texttag t, boolean flag returns nothing",
			"native GetLocalPlayer takes nothing returns player", "native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real timeout, boolean periodic, code c returns nothing",
			"native LocalValue takes nothing returns real", "");

	private final List<ContinuedGame> games = new ArrayList<>();

	@AfterEach
	void close() {
		this.games.forEach(ContinuedGame::close);
	}

	private ContinuedGame game(final String... script) throws IOException {
		final ContinuedGame game = new ContinuedGame(story(script));
		this.games.add(game);
		return game;
	}

	private static ContinuedGame.Story story(final String... script) {
		return new ContinuedGame.Story() {
			@Override
			String script() {
				return NATIVES + String.join("\n", script) + "\n";
			}
		};
	}

	@Test
	void destroyingATagThatIsGoneLeavesALaterOneItsNumber() throws IOException {
		final ContinuedGame game = game("globals", "texttag old", "texttag later", "endglobals",
				"function Late takes nothing returns nothing", "set later = CreateTextTag()",
				"call Say(\"later \" + I2S(GetHandleId(later)))", "call DestroyTextTag(old)", "call DestroyTextTag(old)",
				"call Say(\"next \" + I2S(GetHandleId(CreateTextTag())))",
				"call Say(\"another \" + I2S(GetHandleId(CreateTextTag())))", "endfunction",
				"function main takes nothing returns nothing", "set old = CreateTextTag()",
				"call Say(\"old \" + I2S(GetHandleId(old)))", "call SetTextTagPermanent(old, false)",
				"call SetTextTagLifespan(old, 0.2)", "call TimerStart(CreateTimer(), 0.5, false, function Late)",
				"endfunction");
		game.playTo(15);
		assertEquals(Arrays.asList("old 99", "later 99", "next 98", "another 97"), told(game));
		assertEquals(3, game.game.getScriptTextTags().size());
	}

	/** A map makes the texts of one player on that player's machine only, more of them than there are numbers. */
	@Test
	void textsMadeForOnePlayerOnlyKeepTheMachinesEqual() throws IOException {
		final List<List<String>> told = new ArrayList<>();
		final List<Integer> checksums = new ArrayList<>();
		for (int machine = 0; machine < 2; machine++) {
			final ContinuedGame game = game("function Later takes nothing returns nothing",
					"call Say(\"timer \" + I2S(GetHandleId(CreateTimer())))", "endfunction",
					"function main takes nothing returns nothing", "local integer i = 0", "loop", "exitwhen i == 300",
					"if LocalValue() > 1000 then", "call CreateTextTag()", "endif", "set i = i + 1", "endloop",
					"call Say(\"timer \" + I2S(GetHandleId(CreateTimer())))",
					"call TimerStart(CreateTimer(), 0.5, false, function Later)", "endfunction");
			game.localValue = machine * 10000;
			game.playTo(15);
			assertEquals(machine * 300, game.game.getScriptTextTags().size());
			told.add(told(game));
			checksums.add(game.checksum());
		}
		assertEquals(told.get(0), told.get(1));
		assertEquals(checksums.get(0), checksums.get(1));
	}

	@Test
	void aHundredAndMoreTagsGoOnInALoadedGame() throws IOException {
		final String differences = ContinuedGame.differences(story("globals", "texttag array tags", "integer made = 0",
				"endglobals", "function ModuloInteger takes integer a, integer b returns integer",
				"return a - (a / b) * b", "endfunction", "function More takes nothing returns nothing", "local integer i = 0", "loop", "exitwhen i == 17",
				"if made >= 140 then", "call DestroyTextTag(tags[made - 140])", "endif", "set tags[made] = CreateTextTag()",
				"call SetTextTagVelocity(tags[made], 0, 0.03)", "if ModuloInteger(made, 3) == 0 then",
				"call SetTextTagPermanent(tags[made], false)", "call SetTextTagLifespan(tags[made], 0.35)", "endif",
				"call Say(I2S(GetHandleId(tags[made])))", "set made = made + 1", "set i = i + 1", "endloop", "endfunction",
				"function main takes nothing returns nothing",
				"call TimerStart(CreateTimer(), 0.1, true, function More)", "endfunction"), 3, 43, 5, 60);
		assertEquals("", differences);
	}

	private static List<String> told(final ContinuedGame game) {
		final List<String> told = new ArrayList<>();
		for (final String line : game.said) {
			told.add(line.substring(line.indexOf(": ") + 2));
		}
		return told;
	}
}
