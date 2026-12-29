package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.util.JassStrings;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericDoNothing;

/** Numbers and texts of a script that would make a list or a string of billions of elements. */
class ScriptSizeLimitsTest {
	private final NativeTestWorld world = new NativeTestWorld();
	private final AbstractCAbility ability = new CAbilityGenericDoNothing(War3ID.fromString("AHtb"),
			War3ID.fromString("AHtb"), 1);

	ScriptSizeLimitsTest() throws Exception {
	}

	private JassValue call(final String name, final Object... arguments) {
		final JassValue[] values = new JassValue[arguments.length];
		for (int i = 0; i < arguments.length; i++) {
			values[i] = arguments[i] instanceof Integer ? IntegerJassValue.of((Integer) arguments[i])
					: arguments[i] instanceof String ? new StringJassValue((String) arguments[i])
							: new HandleJassValue(null, arguments[i]);
		}
		return this.world.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(values),
				this.world.program.getGlobalScope(), null);
	}

	private String text(final String name, final Object... arguments) {
		return call(name, arguments).visit(StringJassValueVisitor.getInstance());
	}

	private boolean done(final String name, final Object... arguments) {
		return call(name, arguments).visit(BooleanJassValueVisitor.getInstance());
	}

	private void field(final Object natives, final String id, final String column, final String slk) {
		final Element row = new Element(id, new DataTable(null));
		row.setField("field", column);
		row.setField("slk", slk);
		row.setField("index", "0");
		row.setField("repeat", "4");
		try {
			final Class<?> type = Class.forName("com.etheller.warsmash.parsers.jass.AbilityFieldNatives$Meta");
			final java.lang.reflect.Constructor<?> made = type.getDeclaredConstructor(Element.class);
			made.setAccessible(true);
			@SuppressWarnings("unchecked")
			final Map<String, Object> known = (Map<String, Object>) TestObjects.get(natives, "metaById");
			known.put(id, made.newInstance(row));
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	@Test
	void aListOfAnAbilityFieldGrowsToNoIndexFarPastEveryList() throws Exception {
		final java.lang.reflect.Constructor<?> made = AbilityFieldNatives.class.getDeclaredConstructors()[0];
		made.setAccessible(true);
		final Object natives = made.newInstance(this.world.program, this.world.viewer);
		TestObjects.set(natives, "metaById", new HashMap<>());
		field(natives, "uni1", "UnitID", "AbilityData");
		field(natives, "tip1", "Tip", "Profile");
		TestObjects.call(natives, "registerLevel", new Class<?>[0]);
		TestObjects.call(natives, "registerLevelArray", new Class<?>[0]);
		final Object units = new ConvertedConstant("abilitystringlevelarrayfield", War3ID.fromString("uni1").getValue());
		final Object tip = new ConvertedConstant("abilitystringlevelfield", War3ID.fromString("tip1").getValue());
		TestObjects.set(this.ability, "scriptFields", new HashMap<>());
		this.ability.setScriptField("UnitID1#list", "hfoo");

		assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
			assertTrue(done("BlzSetAbilityStringLevelArrayField", this.ability, units, 0, 3, "hkni"));
			assertEquals("hfoo,,,hkni", this.ability.getScriptField("UnitID1#list"));
			assertFalse(done("BlzSetAbilityStringLevelArrayField", this.ability, units, 0, Integer.MAX_VALUE, "hkni"));
			assertFalse(done("BlzSetAbilityStringLevelArrayField", this.ability, units, 0, 100000000, "hkni"));
			assertEquals("hfoo,,,hkni", this.ability.getScriptField("UnitID1#list"));
			assertEquals("hkni", text("BlzGetAbilityStringLevelArrayField", this.ability, units, 0, 3));
			assertEquals("", text("BlzGetAbilityStringLevelArrayField", this.ability, units, 0, Integer.MAX_VALUE));

			assertTrue(done("BlzSetAbilityStringLevelField", this.ability, tip, 99, "of level 100"));
			assertEquals("of level 100", text("BlzGetAbilityStringLevelField", this.ability, tip, 99));
			assertFalse(done("BlzSetAbilityStringLevelField", this.ability, tip, Integer.MAX_VALUE, "of none"));
		});
	}

	@Test
	void textsPutTogetherStopGrowing() {
		assertTimeoutPreemptively(Duration.ofSeconds(60), () -> {
			final String names = String.join(",", java.util.Collections.nCopies(20000, "one,two"));
			String grown = names;
			for (int i = 0; i < 6; i++) {
				grown = text("JNStringReplace", grown, "one", grown);
				assertTrue(grown.length() <= JassStrings.LONGEST);
			}
			assertEquals(JassStrings.LONGEST, grown.length());
			for (int i = 0; i < 40; i++) {
				grown = text("JNStringInsert", grown, 1, grown);
			}
			assertEquals(JassStrings.LONGEST, grown.length());
			assertEquals("", text("JNStringSplit", names, names + ",", 1));
			assertEquals("two", text("JNStringSplit", names, ",", 39999));
		});
	}

	@Test
	void splittingAndReplacingAreWhatTheyWere() {
		for (final String value : new String[] { "", "a", "a,b", ",", ",,a,", "aaaa", "a.b.c", "abab" }) {
			for (final String part : new String[] { ",", "a", "aa", ".", "ab", "zz" }) {
				assertEquals(value.replace(part, "<a>"), text("JNStringReplace", value, part, "<a>"));
				final String[] parts = value.split(Pattern.quote(part), -1);
				for (int i = 0; i < 6; i++) {
					assertEquals(i < parts.length ? parts[i] : "", text("JNStringSplit", value, part, i),
							value + " by " + part + " at " + i);
				}
			}
		}
	}
}
