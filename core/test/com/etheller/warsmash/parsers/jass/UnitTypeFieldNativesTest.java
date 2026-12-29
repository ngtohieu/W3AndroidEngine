package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.EnumSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

/** The fields of a unit's type a script gives to one unit. */
class UnitTypeFieldNativesTest {
	private final NativeTestWorld world = new NativeTestWorld();
	private final CUnit unit = unit();
	private final CUnit other = unit();

	UnitTypeFieldNativesTest() throws Exception {
	}

	private CUnit unit() {
		return this.world.game.createUnit(War3ID.fromString("x001"), 0, 500, 500, 0);
	}

	private JassValue call(final String name, final CUnit unit, final String field, final JassValue... value) {
		final JassValue[] arguments = new JassValue[2 + value.length];
		arguments[0] = new HandleJassValue(null, unit);
		arguments[1] = new HandleJassValue(null, new ConvertedConstant("unitfield", War3ID.fromString(field).getValue()));
		System.arraycopy(value, 0, arguments, 2, value.length);
		return this.world.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(arguments),
				this.world.program.getGlobalScope(), null);
	}

	private int integer(final CUnit unit, final String field) {
		return call("BlzGetUnitIntegerField", unit, field).visit(IntegerJassValueVisitor.getInstance());
	}

	private boolean set(final String field, final int value) {
		return call("BlzSetUnitIntegerField", this.unit, field, IntegerJassValue.of(value))
				.visit(BooleanJassValueVisitor.getInstance());
	}

	@Test
	void wholeNumbersAreReadBackAndBelongToTheOneUnit() {
		for (final String field : new String[] { "ubba", "ubdi", "ubsi", "ulba", "ulbd", "ulbs" }) {
			for (final int value : new int[] { 7, 0, -3, Integer.MAX_VALUE }) {
				final int before = integer(this.other, field);
				assertEquals(true, set(field, value), field);
				assertEquals(value, integer(this.unit, field), field);
				assertEquals(before, integer(this.other, field), field);
			}
		}
		assertEquals(Integer.MAX_VALUE, this.unit.getGoldBountyAwardedBase());
		assertEquals(Integer.MAX_VALUE, this.unit.getLumberBountyAwardedSides());
	}

	@Test
	void regenerationAndArmorAreTheValuesOfCommonJ() {
		assertEquals(1, integer(this.unit, "uhrt"));
		set("uhrt", 4);
		assertEquals(CRegenType.NIGHT, this.unit.getLifeRegenType());
		set("uarm", 5);
		assertEquals("Stone", this.unit.getArmorType());
		assertEquals(5, integer(this.unit, "uarm"));
		for (final int unknown : new int[] { -1, 6, 1000 }) {
			assertEquals(false, set("uhrt", unknown));
			assertEquals(false, set("uarm", unknown));
		}
		assertEquals(CRegenType.NIGHT, this.unit.getLifeRegenType());
		assertEquals("Stone", this.unit.getArmorType());
	}

	@Test
	void realsAreReadBack() {
		for (final String field : new String[] { "udtm", "uamn", "ucpt", "ucbs" }) {
			assertEquals(true, call("BlzSetUnitRealField", this.unit, field, RealJassValue.of(2.5f))
					.visit(BooleanJassValueVisitor.getInstance()));
			assertEquals(2.5f, call("BlzGetUnitRealField", this.unit, field)
					.visit(RealJassValueVisitor.getInstance()).floatValue());
		}
		assertEquals(2.5f, this.unit.getDeathTime());
		assertEquals(2.5f, this.unit.getMinimumAttackRange());
	}

	private static final String[] KEPT_INTEGERS = { "upra", "uori", "utar", "utyp", "ufor", "uept", "ucar", "upar",
			"upap", "ulfi", "ulfo" };
	private static final String[] KEPT_REALS = { "usir", "upri", "ussc", "uslz", "ushx", "ushy", "ushw", "ushh", "umxp",
			"umxr", "uerd", "ufrd", "uble", "uocc", "uimz", "uisz", "ulpx", "ulpy", "ulpz", "ulsz", "ustp", "uagp",
			"uinp" };
	private static final String[] KEPT_BOOLEANS = { "usew", "uscb", "ushr", "ubdg", "ulos", "unbm" };

	private float real(final CUnit unit, final String field) {
		return call("BlzGetUnitRealField", unit, field).visit(RealJassValueVisitor.getInstance()).floatValue();
	}

	private boolean bool(final CUnit unit, final String field) {
		return call("BlzGetUnitBooleanField", unit, field).visit(BooleanJassValueVisitor.getInstance());
	}

	private String text(final CUnit unit, final String field) {
		return call("BlzGetUnitStringField", unit, field).visit(StringJassValueVisitor.getInstance());
	}

	@Test
	void whatNothingElseReadsIsKeptForItsGetter() {
		for (final String field : KEPT_INTEGERS) {
			final int before = integer(this.other, field);
			assertEquals(true, set(field, 2), field);
			assertEquals(2, integer(this.unit, field), field);
			assertEquals(before, integer(this.other, field), field);
		}
		for (final String field : KEPT_REALS) {
			final float before = real(this.other, field);
			for (final float value : new float[] { 7.5f, 0, -300, 1e30f }) {
				assertEquals(true, call("BlzSetUnitRealField", this.unit, field, RealJassValue.of(value))
						.visit(BooleanJassValueVisitor.getInstance()), field);
				assertEquals(value, real(this.unit, field), field);
			}
			assertEquals(before, real(this.other, field), field);
		}
		for (final String field : KEPT_BOOLEANS) {
			final boolean before = bool(this.other, field);
			for (final boolean value : new boolean[] { true, false, !before }) {
				call("BlzSetUnitBooleanField", this.unit, field, BooleanJassValue.of(value));
				assertEquals(value, bool(this.unit, field), field);
			}
			assertEquals(before, bool(this.other, field), field);
		}
		for (final String field : new String[] { "ushu", "uubs" }) {
			for (final String value : new String[] { "ShadowFlyer", "", "_" }) {
				call("BlzSetUnitStringField", this.unit, field, new StringJassValue(value));
				assertEquals(value, text(this.unit, field), field);
			}
		}
		this.world.game.update();
	}

	@Test
	void aFieldNoScriptSetHasTheValueOfTheType() {
		final CUnitType type = this.unit.getUnitType();
		assertEquals(type.getImpactZ(), real(this.unit, "uimz"));
		assertEquals(this.unit.getCurrentSightRadius(this.world.game), real(this.unit, "usir"));
		this.unit.getTargetedAs().clear();
		this.unit.getTargetedAs().addAll(EnumSet.of(CTargetType.GROUND, CTargetType.STRUCTURE, CTargetType.BRIDGE));
		assertEquals(2 + 8 + 1024, integer(this.unit, "utar"));
		this.unit.getClassifications().clear();
		assertEquals(0, integer(this.unit, "utyp"));
		this.unit.getClassifications().addAll(EnumSet.of(CUnitClassification.GIANT, CUnitClassification.TOWNHALL,
				CUnitClassification.TAUREN));
		assertEquals(1 + 64 + 2048, integer(this.unit, "utyp"));
	}

	@Test
	void whatIsNoAttributeAndNoFlagsIsRefused() {
		for (final int value : new int[] { -1, 0, 4 }) {
			assertEquals(false, set("upra", value));
		}
		assertEquals(false, set("utar", -1));
		assertEquals(false, set("utyp", -1));
	}
}
