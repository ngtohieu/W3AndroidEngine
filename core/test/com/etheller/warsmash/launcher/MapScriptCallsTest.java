package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** A map script that calls what the game data's common.j lacks is found before the game starts. */
class MapScriptCallsTest {
	private static final Set<String> COMMON = MapScriptCalls.names((
			"native CreateUnit takes player p returns unit\nconstant native GetTriggerUnit takes nothing returns unit\n"
					+ "function BJDebugMsg takes string s returns nothing\nendfunction\n").getBytes(StandardCharsets.ISO_8859_1));

	private static String firstUndefined(final String script, final Set<String> declared) {
		return MapScriptCalls.firstUndefined(script.getBytes(StandardCharsets.ISO_8859_1), declared);
	}

	@Test
	void callsOfDeclaredFunctionsAreFine() {
		assertNull(firstUndefined("function main takes nothing returns nothing\n"
				+ "  call CreateUnit(null)\n  if (GetTriggerUnit() == null) then\n  endif\n"
				+ "  call helper()\nendfunction\nfunction helper takes nothing returns nothing\nendfunction\n",
				COMMON));
	}

	@Test
	void aFunctionOfNewerDataIsNamed() {
		assertEquals("UnitExtendedInventorySize", firstUndefined("function f takes nothing returns nothing\n"
				+ "  local integer i = UnitExtendedInventorySize(GetTriggerUnit())\nendfunction\n", COMMON));
	}

	@Test
	void commentsAndStringsAreNotCalls() {
		assertNull(firstUndefined("function f takes nothing returns nothing\n"
				+ "  // call Missing(1)\n  call BJDebugMsg(\"Missing(2)\")\nendfunction\n", COMMON));
	}

	@Test
	void aStringOverSeveralLinesIsNotCalls() {
		assertNull(firstUndefined("function f takes nothing returns nothing\n"
				+ "  call BJDebugMsg(\"have an ability with this base order (\"+\"x\"+\").\n"
				+ "        Use -override.\")\n  set s=\"Misc[7]\nNifty(Useful in most maps)[8]\nRPG[9]\"\n"
				+ "  call BJDebugMsg(\"a \\\"q\\\" Quoted(1)\r Line(2)\")\nendfunction\n", COMMON));
	}

	@Test
	void aCallAfterAStringOverSeveralLinesIsStillFound() {
		assertEquals("BlzSetItemColor", firstUndefined("function f takes nothing returns nothing\n"
				+ "  set s=\"first\nsecond order (x)\"\n  call BlzSetItemColor(null, 1)\nendfunction\n", COMMON));
	}

	@Test
	void aCommentAfterAMultiLineStringIsNotACall() {
		assertNull(firstUndefined("function f takes nothing returns nothing\n"
				+ "  set s=\"a\nb\" // Missing(1)\n  call BJDebugMsg(s)\nendfunction\n", COMMON));
	}

	@Test
	void theFirstCallOfTheScriptIsNamed() {
		assertEquals("Newer", firstUndefined("function f takes nothing returns nothing\n  call CreateUnit(Newer (1))\n"
				+ "  call Other()\n  call Newer(2)\nendfunction\n", COMMON));
	}

	@Test
	void onlyWholeLinesDeclare() {
		assertEquals(new HashSet<>(Arrays.asList("a", "b", "c", "d")), MapScriptCalls.names(("\tconstant  native a takes\r"
				+ "function\tb\nx function no\nnative 1no\nfunctionno\nconstant constant native no\n\"\nnative no\"\n"
				+ "native // c\nfunction c\u0085native d//").getBytes(StandardCharsets.ISO_8859_1)));
	}

	@Test
	void numbersAndHexValuesAreNotNames() {
		assertNull(firstUndefined("function f takes nothing returns nothing\n  set i = $FF (1) + 0x1F(2)\nendfunction",
				COMMON));
	}

	@Test
	void aScriptOfManyNamesKeepsThemAll() {
		final StringBuilder script = new StringBuilder();
		final Set<String> declared = new HashSet<>();
		for (int i = 0; i < 5000; i++) {
			script.append("function f").append(i).append(" takes nothing returns nothing\n  call f").append(4999 - i)
					.append("()\nendfunction\n");
			declared.add("f" + i);
		}
		assertEquals(declared, MapScriptCalls.names(script.toString().getBytes(StandardCharsets.ISO_8859_1)));
		assertNull(firstUndefined(script.toString(), COMMON));
		assertEquals("g7", firstUndefined(script + "call g7()\ncall g8()\ncall g7()\n", COMMON));
	}
}
