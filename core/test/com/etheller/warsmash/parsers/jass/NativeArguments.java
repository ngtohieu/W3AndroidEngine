package com.etheller.warsmash.parsers.jass;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.InstructionCodeJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.JassValueVisitor;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.CodeJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** The arguments of one call: each is of the kind the native reads it as, and remembers that it was read. */
final class NativeArguments {
	static final int MOST_ARGUMENTS = 24;

	final HandleJassType handle;
	final Object[] objects = new Object[MOST_ARGUMENTS];
	/** The class the native took the object for, null while it was not taken for any. */
	final String[] asked = new String[MOST_ARGUMENTS];
	final boolean[] nothing = new boolean[MOST_ARGUMENTS];
	final int[] numbers = new int[MOST_ARGUMENTS];
	final float[] reals = new float[MOST_ARGUMENTS];
	final String[] texts = new String[MOST_ARGUMENTS];
	final boolean flag;
	CUnit unit;
	final Set<Integer> objectsRead = new TreeSet<>();
	final Set<Integer> numbersRead = new TreeSet<>();
	final Set<Integer> realsRead = new TreeSet<>();
	final Set<Integer> textsRead = new TreeSet<>();
	final Set<Integer> codeRead = new TreeSet<>();
	final Set<Integer> flagsRead = new TreeSet<>();
	/** The objects read as such, where objectsRead also has those only asked for their type. */
	final Set<Integer> handlesRead = new TreeSet<>();
	final List<JassValue> values = new ArrayList<>();
	int lastObject = -1;

	NativeArguments(final HandleJassType handle, final int number, final boolean flag, final CUnit unit) {
		this.handle = handle;
		this.flag = flag;
		this.unit = unit;
		Arrays.fill(this.numbers, number);
		Arrays.fill(this.reals, 1200);
		Arrays.fill(this.texts, "some");
		for (int i = 0; i < MOST_ARGUMENTS; i++) {
			final int index = i;
			this.objects[i] = new Object();
			this.values.add(new JassValue() {
				@Override
				public <TYPE> TYPE visit(final JassValueVisitor<TYPE> visitor) {
					return read(index, visitor);
				}
			});
		}
	}

	<TYPE> TYPE read(final int index, final JassValueVisitor<TYPE> visitor) {
		if (visitor instanceof IntegerJassValueVisitor) {
			this.numbersRead.add(index);
			return visitor.accept(IntegerJassValue.of(this.numbers[index]));
		}
		if (visitor instanceof RealJassValueVisitor) {
			this.realsRead.add(index);
			return visitor.accept(RealJassValue.of(this.reals[index]));
		}
		if (visitor instanceof StringJassValueVisitor) {
			this.textsRead.add(index);
			return visitor.accept(new StringJassValue(this.texts[index]));
		}
		if (visitor instanceof BooleanJassValueVisitor) {
			this.flagsRead.add(index);
			return visitor.accept(BooleanJassValue.of(this.flag));
		}
		if (visitor instanceof CodeJassValueVisitor) {
			this.codeRead.add(index);
			// a function that has ended before its first instruction
			return visitor.accept(new InstructionCodeJassValue(-1));
		}
		if (visitor instanceof ObjectJassValueVisitor) {
			this.handlesRead.add(index);
		}
		this.objectsRead.add(index);
		this.lastObject = index;
		return visitor.accept(new HandleJassValue(this.handle, this.nothing[index] ? null : this.objects[index]));
	}

	/** Which argument holds the object of this class a cast failed on: the last one read, else the first such. */
	int wronglyTyped(final String className) {
		if (holds(this.lastObject, className)) {
			return this.lastObject;
		}
		for (final int index : this.objectsRead) {
			if (holds(index, className)) {
				return index;
			}
		}
		return -1;
	}

	private boolean holds(final int index, final String className) {
		return (index != -1) && (this.objects[index] != null)
				&& this.objects[index].getClass().getName().equals(className);
	}
}
