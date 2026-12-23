package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.util.StringBundle;

/**
 * The natives between text and numbers, called as a script calls them. The rules are the ones measured in the
 * original game; {@code JassNumbersTest} and {@code JassStringsTest} hold the values.
 */
class TextAndNumberNativesTest {
	private final JassProgram program = new JassProgram();
	private final List<String> wrong = new ArrayList<>();

	TextAndNumberNativesTest() {
		final GameUI gameUI = TestObjects.allocate(GameUI.class);
		final WTS mapStrings = key -> key == 0 ? "" : key == 7 ? "Quest \u0105" : null;
		final FrameTemplateEnvironment templates = new FrameTemplateEnvironment();
		templates.setStringResolver(value -> WTS.resolve(mapStrings, value));
		templates.addDecoratedString("GAMEOVER_QUIT", "|cffffffffq|ruit Game");
		templates.addDecoratedString("PLAIN", "Plain");
		templates.addDecoratedString("EMPTY", "");
		TestObjects.set(gameUI, "templates", templates);
		TestObjects.set(gameUI, "mapStrings", mapStrings);
		TestObjects.set(gameUI, "dataSource", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { DataSource.class }, (proxy, method, args) -> new ByteArrayInputStream(
						("[Hotkeys]\nKEYED='C'\nBOTH='N'\nBOTH:deDE='W'\nONLY:deDE='B'\nBOTH:frFR='S'\n"
								+ "BROKEN='K'\nBROKEN:deDE=\n").getBytes(StandardCharsets.UTF_8))));
		ConversionNatives.registerConversionAndStringNatives(this.program, gameUI);
	}

	private static JassValue value(final Object argument) {
		if (argument instanceof Integer) {
			return IntegerJassValue.of((Integer) argument);
		}
		if (argument instanceof Double) {
			return RealJassValue.of((Double) argument);
		}
		if (argument instanceof Boolean) {
			return BooleanJassValue.of((Boolean) argument);
		}
		return new StringJassValue((String) argument);
	}

	private void check(final Object expected, final String name, final Object... arguments) {
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			values.add(value(argument));
		}
		final JassValue result = this.program.getJassNativeManager().getUndeclaredNative(name).call(values,
				this.program.getGlobalScope(), TriggerExecutionScope.EMPTY);
		final Object given = result instanceof IntegerJassValue ? (Object) ((IntegerJassValue) result).getValue()
				: result instanceof RealJassValue ? (Object) ((RealJassValue) result).getValue()
						: ((StringJassValue) result).getValue();
		if ((expected == null) ? (given != null) : !expected.equals(given)) {
			this.wrong.add(name + Arrays.toString(arguments) + " gave " + given + ", not " + expected);
		}
	}

	private void allRight() {
		assertEquals("", String.join("\n", this.wrong));
	}

	private static String repeat(final String text, final int times) {
		final StringBuilder builder = new StringBuilder();
		for (int i = 0; i < times; i++) {
			builder.append(text);
		}
		return builder.toString();
	}

	@Test
	void textToInteger() {
		for (final String nothing : new String[] { null, "", " ", "-", "+", "+-5", "--5", "- 5", "x5", ".5", "0x1F", "$1F",
				"\u00a05", "\u0665", "'hfoo'" }) {
			check(0, "S2I", nothing);
		}
		check(5, "S2I", "+5");
		check(-5, "S2I", " \t\r\n-5 ");
		check(17, "S2I", "017");
		check(12, "S2I", "12.9");
		check(1, "S2I", "1e9");
		check(3, "S2I", "3\u0105");
		check(Integer.MAX_VALUE, "S2I", "2147483648");
		check(Integer.MIN_VALUE, "S2I", "-2147483648");
		check(Integer.MAX_VALUE, "S2I", repeat("9", 100000));
		check(1, "S2I", repeat("0", 100000) + "1");
		allRight();
	}

	@Test
	void textToReal() {
		for (final String nothing : new String[] { null, "", " 1", "\t1", "-", "+", ".", "-.", "--1", "x", "0x10", "e5",
				"inf", "nan", "-0", "," }) {
			check(0.0, "S2R", nothing);
		}
		check(3.0, "S2R", "3");
		check(-3.0, "S2R", "-3.");
		check(1.0, "S2R", "1e5");
		check(1.0, "S2R", "1,5");
		check(17.0, "S2R", "017");
		check(2.0, "S2R", repeat("0", 1000) + "2");
		assertTimeoutPreemptively(Duration.ofSeconds(20), () -> check(0.0, "S2R", "0." + repeat("0", 20000) + "1"));
		allRight();
	}

	@Test
	void numbersToText() {
		check("0", "I2S", 0);
		check("-2147483648", "I2S", Integer.MIN_VALUE);
		check("2147483647", "I2S", Integer.MAX_VALUE);
		check("0.000", "R2S", 0.0);
		check("0.000", "R2S", -0.0);
		check("0.000", "R2S", Double.NaN);
		check("-1.500", "R2S", -1.5);
		check("inf", "R2S", Double.POSITIVE_INFINITY);
		check("-inf", "R2S", Double.NEGATIVE_INFINITY);
		check("1.5", "R2SW", 1.5, 0, -7);
		check("1.500", "R2SW", 1.5, -100, 3);
		check("1.500", "R2SW", 1.5, Integer.MIN_VALUE, 3);
		check("     1.5", "R2SW", 1.5, 7, 1);
		check("1.500000000", "R2SW", 1.5, 0, 99);
		for (final int number : new int[] { 0, 1, -1, 7, 16777216, -16777216, Integer.MAX_VALUE, Integer.MIN_VALUE }) {
			check(number, "S2I", Integer.toString(number));
		}
		allRight();
	}

	@Test
	void partsOfTexts() {
		check(null, "SubString", null, 0, 1);
		check("", "SubString", "", 0, 5);
		check("abc", "SubString", "abc", 0, Integer.MAX_VALUE);
		check("abc", "SubString", "abc", Integer.MIN_VALUE, Integer.MAX_VALUE);
		check("", "SubString", "abc", Integer.MAX_VALUE, Integer.MAX_VALUE);
		check("", "SubString", "abc", 3, 4);
		check("\u0105", "SubString", "a\u0105\u65e5", 1, 3);
		check("\u65e5", "SubString", "a\u0105\u65e5", 3, 6);
		check(0, "StringLength", new Object[] { null });
		check(0, "StringLength", "");
		check(2, "StringLength", "\\n");
		check(6, "StringLength", "a\u0105\u65e5");
		check(4, "StringLength", "\ud83d\ude00");
		check(200000, "StringLength", repeat("\u0105", 100000));
		check(null, "StringCase", null, true);
		check("", "StringCase", "", true);
		check("A\u0105\u00dfI", "StringCase", "a\u0105\u00dfi", true);
		check("a\u0104i\u0130", "StringCase", "A\u0104I\u0130", false);
		check(0, "StringHash", new Object[] { null });
		check(0, "StringHash", "");
		allRight();
	}

	@Test
	void aHotkeyOfTheGamesLanguageGoesBeforeThePlainOne() {
		final DataTable ini = new DataTable(StringBundle.EMPTY);
		check((int) 'N', "GetLocalizedHotkey", "BOTH");
		check(0, "GetLocalizedHotkey", "ONLY");
		ini.put(GameLanguage.SECTION, new Element(GameLanguage.SECTION, ini));
		ini.get(GameLanguage.SECTION).setField(GameLanguage.KEY_LOCALE, "dede");
		GameLanguage.useInGame(ini);
		try {
			check((int) 'W', "GetLocalizedHotkey", "BOTH");
			check((int) 'B', "GetLocalizedHotkey", "ONLY");
			check((int) 'C', "GetLocalizedHotkey", "KEYED");
			check((int) 'K', "GetLocalizedHotkey", "BROKEN");
			check((int) 'Q', "GetLocalizedHotkey", "GAMEOVER_QUIT");
		}
		finally {
			GameLanguage.useInGame(new DataTable(null));
		}
		allRight();
	}

	@Test
	void textsOfTheMapAndTheInterface() {
		check(null, "GetLocalizedString", new Object[] { null });
		check("", "GetLocalizedString", "");
		check("Plain", "GetLocalizedString", "PLAIN");
		check("no such \u0105", "GetLocalizedString", "no such \u0105");
		check("Quest \u0105", "GetLocalizedString", "TRIGSTR_007");
		check("", "GetLocalizedString", "TRIGSTR_");
		check("", "GetLocalizedString", "TRIGSTR_99999999999999999999");
		check(0, "GetLocalizedHotkey", new Object[] { null });
		check(0, "GetLocalizedHotkey", "");
		check((int) 'C', "GetLocalizedHotkey", "KEYED");
		check((int) 'Q', "GetLocalizedHotkey", "GAMEOVER_QUIT");
		check((int) 'P', "GetLocalizedHotkey", "PLAIN");
		check(0, "GetLocalizedHotkey", "EMPTY");
		check(0, "GetLocalizedHotkey", "no such key");
		check(0, "GetLocalizedHotkey", "TRIGSTR_007");
		check(8, "StringLength", "TRIGSTR_007");
		check("QUEST \u0105", "StringCase", "TRIGSTR_007", true);
		allRight();
	}
}
