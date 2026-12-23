package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;

/** The script functions Sin, Cos and SquareRoot, called as a script calls them. */
class JassMathTest {
	private static final Object[][] SINES = { { 0.0, 0x00000000 }, { 0.0625, 0x3D7FD7A0 }, { 0.125, 0x3DFF549A },
			{ 0.3125, 0x3E9D6870 }, { 0.5, 0x3EF577E6 }, { 1.0, 0x3F576AD1 }, { 1.00006103515625, 0x3F576CF2 },
			{ 1.00091552734375, 0x3F578AF2 }, { 1.5, 0x3F7F5BD7 }, { 2.0, 0x3F68C797 }, { 4.0, 0xBF41BDE4 },
			{ 10.0, 0xBF0B451D }, { -1.0, 0xBF576A9A }, { 1000.0, 0x3F53A9B6 }, { -3.0, 0xBE10827A } };
	private static final Object[][] COSINES = { { 0.0, 0x3F7FFFFF }, { 0.0625, 0x3F7F8004 }, { 0.5, 0x3F60A912 },
			{ 1.0, 0x3F0A50F7 }, { 1.5625, 0x3C07E98E }, { 2.0, 0xBED511AE }, { 3.0, 0xBF7D7029 },
			{ 5.0, 0x3E913C54 }, { 10.0, 0xBF56CD4B }, { 100.0, 0x3F5CC0D2 }, { -1.0, 0x3F0A514C } };

	private static final JassProgram PROGRAM = new JassProgram();
	static {
		ConversionNatives.registerConversionAndStringNatives(PROGRAM, null);
	}

	private static double call(final String name, final double argument) {
		return PROGRAM.getJassNativeManager().getUndeclaredNative(name)
				.call(Collections.singletonList(RealJassValue.of(argument)), PROGRAM.getGlobalScope(),
						TriggerExecutionScope.EMPTY)
				.visit(RealJassValueVisitor.getInstance());
	}

	private static void assertBits(final String name, final Object[][] cases) {
		for (final Object[] one : cases) {
			final double result = call(name, (Double) one[0]);
			assertEquals(Integer.toHexString((Integer) one[1]), Integer.toHexString(Float.floatToRawIntBits((float) result)),
					name + "(" + one[0] + ")");
		}
	}

	@Test
	void sineToTheLastBit() {
		assertBits("Sin", SINES);
	}

	@Test
	void cosineToTheLastBit() {
		assertBits("Cos", COSINES);
	}

	@Test
	void largeAngles() {
		assertEquals(0.042938252, call("Sin", 100000), 1e-6);
		assertEquals(-0.471396704, call("Sin", 1e6), 1e-6);
		assertEquals(0.999999936, call("Sin", 1e7), 1e-6);
		assertEquals(0.881921216, call("Cos", 1e6), 1e-6);
		assertEquals(0.881921216, call("Cos", -1e6), 1e-6);
	}

	/** Such an angle is a whole number of turns to the table, on both sides of the 64-bit integer range too. */
	@Test
	void anglesPastTheIntegerRange() {
		for (final double angle : new double[] { 1e9, 1e15, 1e30, -1e15, -1e30, Float.MAX_VALUE }) {
			assertEquals(0.0, call("Sin", angle), "Sin(" + angle + ")");
			assertEquals((double) Math.nextDown(1f), call("Cos", angle), "Cos(" + angle + ")");
		}
	}

	@Test
	void squareRootOfTinyAndNegativeNumbersIsZero() {
		for (final double value : new double[] { -4, -0.0005, -1e30, 0, 0.0005, Math.nextDown(0.001f) }) {
			assertEquals(0.0, call("SquareRoot", value), "SquareRoot(" + value + ")");
		}
	}

	@Test
	void squareRootOfOtherNumbers() {
		assertEquals((double) (float) Math.sqrt(0.001f), call("SquareRoot", 0.001f));
		assertEquals((double) (float) Math.sqrt(2), call("SquareRoot", 2));
		assertEquals(256.0, call("SquareRoot", 65536));
	}

	@Test
	void tableEntries() {
		assertEquals(0, JassMath.tableSine(0));
		assertEquals(1518500249, JassMath.tableSine(512));
		assertEquals(2147483647, JassMath.tableSine(1024));
	}
}
