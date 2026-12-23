package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;

/** The fields of an item's type a script reads and gives to one item. */
class ItemTypeFieldNativesTest {
	private final NativeTestWorld world = new NativeTestWorld();

	ItemTypeFieldNativesTest() throws Exception {
	}

	private CItem item(final String armorType) {
		final CItemType type = TestObjects.allocate(CItemType.class);
		TestObjects.set(type, "armorType", armorType);
		return new CItem(900, 0, 0, 75, War3ID.fromString("i001"), type);
	}

	private JassValue call(final String name, final CItem item, final String field, final JassValue... value) {
		final JassValue[] arguments = new JassValue[2 + value.length];
		arguments[0] = new HandleJassValue(null, item);
		arguments[1] = new HandleJassValue(null, new ConvertedConstant("itemfield", War3ID.fromString(field).getValue()));
		System.arraycopy(value, 0, arguments, 2, value.length);
		return this.world.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(arguments),
				this.world.program.getGlobalScope(), null);
	}

	private int integer(final CItem item, final String field) {
		return call("BlzGetItemIntegerField", item, field).visit(IntegerJassValueVisitor.getInstance());
	}

	@Test
	void theArmorTypeIsNumberedAsCommonJDoes() {
		final String[] types = { "", "Flesh", "Metal", "Wood", "Ethereal", "Stone" };
		for (int i = 0; i < types.length; i++) {
			assertEquals(i, integer(item(types[i]), "iarm"), types[i]);
		}
		assertEquals(3, integer(item("wood"), "iarm"));
		for (final String unknown : new String[] { null, "_", "-", "Cheese" }) {
			assertEquals(0, integer(item(unknown), "iarm"), unknown);
		}
	}

	@Test
	void whatNothingElseReadsIsKeptForItsGetter() {
		final CItem item = item("Wood");
		final CItem other = item("Wood");
		for (final String field : new String[] { "ilev", "ihtp", "icid", "ipri", "iarm" }) {
			final int before = integer(other, field);
			for (final int value : new int[] { 5, 0 }) {
				assertEquals(true, call("BlzSetItemIntegerField", item, field, IntegerJassValue.of(value))
						.visit(BooleanJassValueVisitor.getInstance()), field);
				assertEquals(value, integer(item, field), field);
			}
			assertEquals(before, integer(other, field), field);
		}
		for (final int unknown : new int[] { -1, 6 }) {
			assertEquals(false, call("BlzSetItemIntegerField", item, "iarm", IntegerJassValue.of(unknown))
					.visit(BooleanJassValueVisitor.getInstance()));
		}
		for (final String field : new String[] { "ifil", "iico" }) {
			call("BlzSetItemStringField", item, field, new StringJassValue("Any.mdl"));
			assertEquals("Any.mdl",
					call("BlzGetItemStringField", item, field).visit(StringJassValueVisitor.getInstance()));
		}
	}
}
