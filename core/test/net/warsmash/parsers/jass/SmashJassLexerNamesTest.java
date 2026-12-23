package net.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.StringReader;

import org.junit.jupiter.api.Test;

/** The names of a script are each kept once, and the places of its errors are counted in lines and characters. */
class SmashJassLexerNamesTest {
	private static final int NAMES = 5000;

	@Test
	void aNameReadAgainIsTheSameString() throws IOException {
		final StringBuilder script = new StringBuilder();
		for (int round = 0; round < 2; round++) {
			for (int i = 0; i < NAMES; i++) {
				// "Aa" and "BB" have the same hash
				script.append("udg_").append(i).append((i % 2) == 0 ? "Aa" : "BB").append(i / 2).append(' ');
			}
		}
		final SmashJassLexer lexer = new SmashJassLexer(new StringReader(script.toString()));
		final String[] names = new String[NAMES];
		for (int i = 0; i < NAMES; i++) {
			assertEquals(SmashJassParser.Lexer.ID, lexer.yylex());
			names[i] = (String) lexer.getLVal();
			assertEquals("udg_" + i + ((i % 2) == 0 ? "Aa" : "BB") + (i / 2), names[i]);
		}
		for (int i = 0; i < NAMES; i++) {
			assertEquals(SmashJassParser.Lexer.ID, lexer.yylex());
			assertSame(names[i], lexer.getLVal());
		}
	}

	@Test
	void namesOfTheSameHashStayApart() throws IOException {
		final SmashJassLexer lexer = new SmashJassLexer(new StringReader("xAa xBB xAa"));
		for (final String expected : new String[] { "xAa", "xBB", "xAa" }) {
			lexer.yylex();
			assertEquals(expected, lexer.getLVal());
		}
	}

	@Test
	void errorsNameTheirLineAndColumn() {
		assertError("4:2: Unexpected character '?'", "a\r\nb\n\r\t ?");
		assertError("2:10: Unexpected character '?'", "\n\"\uD83D\uDE00\u0105\u4e00\"  \t ?");
		assertError("2:1: Unexpected character '?'", "\"a\u2028\"?");
		assertError("4:3: Unexpected character '?'", "a /* b\n c\r\n\n*/ ?");
		assertError("1:0: Missing digits in '0x'", "0x");
	}

	private static void assertError(final String message, final String script) {
		final SmashJassLexer lexer = new SmashJassLexer(new StringReader(script));
		assertEquals(message, assertThrows(IllegalStateException.class, () -> {
			while (lexer.yylex() != SmashJassParser.Lexer.YYEOF) {
				// on to the error
			}
		}).getMessage());
	}
}
