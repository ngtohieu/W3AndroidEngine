package com.etheller.interpreter.ast.function;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.etheller.interpreter.ast.debug.JassException;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.GoneFromGame;
import com.etheller.interpreter.ast.util.JassSettings;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.UnknownEnumHandle;
import com.etheller.interpreter.ast.value.visitor.JassTypeGettingValueVisitor;
import com.etheller.warsmash.util.Log;

public class NativeJassFunction {
	private final List<JassParameter> parameters;
	private final JassType returnType;
	private final String name;
	private final JassFunction implementation;
	/** The script functions a call that did nothing was reported for; null until the first one. */
	private Set<String> reportedFunctions;
	/** The indexes of the arguments that read as null once their unit left the game or their handle was destroyed. */
	private final int[] goneParameters;

	public NativeJassFunction(final List<JassParameter> parameters, final JassType returnType, final String name,
			final JassFunction impl) {
		this.parameters = parameters;
		this.returnType = returnType;
		this.name = name;
		this.implementation = impl;
		int count = 0;
		for (final JassParameter parameter : parameters) {
			if (isReadAsNullWhenGone(parameter.getType())) {
				count++;
			}
		}
		this.goneParameters = new int[count];
		count = 0;
		for (int i = 0; i < parameters.size(); i++) {
			if (isReadAsNullWhenGone(parameters.get(i).getType())) {
				this.goneParameters[count++] = i;
			}
		}
	}

	/** Not a lightning, a quest or an effect: measured, they answer the same after they were destroyed. */
	private static boolean isReadAsNullWhenGone(final JassType type) {
		if (!(type instanceof HandleJassType)) {
			return false;
		}
		switch (type.getName()) {
		case "unit":
		case "widget":
		case "group":
		case "force":
		case "timer":
		case "trigger":
		case "rect":
		case "region":
		case "location":
		case "unitpool":
		case "itempool":
		case "fogmodifier":
		case "dialog":
		case "timerdialog":
		case "defeatcondition":
		case "leaderboard":
		case "multiboard":
			return true;
		default:
			return false;
		}
	}

	public List<JassParameter> getParameters() {
		return this.parameters;
	}

	public JassType getReturnType() {
		return this.returnType;
	}

	public String getName() {
		return this.name;
	}

	public JassFunction getImplementation() {
		return this.implementation;
	}

	public final JassValue call(final List<JassValue> arguments, final GlobalScope globalScope,
			final TriggerExecutionScope triggerScope) {
		if (arguments.size() != this.parameters.size()) {
			throw new JassException(globalScope, "Invalid number of arguments passed to function: " + arguments.size()
					+ " != " + this.parameters.size(), null);
		}
		for (int i = 0; i < this.parameters.size(); i++) {
			final JassParameter parameter = this.parameters.get(i);
			JassValue argument = arguments.get(i);
			if ((argument == null) && hasNullValueType(parameter.getType())) {
				// An element of a handle array that was never written, or a null string, reads as a raw null; the
				// natives test for a null handle or string value, not for a missing value.
				argument = parameter.getType().getNullValue();
				try {
					arguments.set(i, argument);
				}
				catch (final UnsupportedOperationException e) {
					// A fixed list of arguments from Java: the native still reads this copy through the list.
					return callWithNullHandle(arguments, i, globalScope, triggerScope);
				}
			}
			if (!parameter.matchesType(argument)) {
				if ((parameter == null) || (argument == null)) {
					reportIgnored("has no value for its argument " + parameter.getIdentifier(), globalScope, null);
					return this.returnType.getNullValue();
				}
				Log.warn(
						parameter.getType() + " != " + argument.visit(JassTypeGettingValueVisitor.getInstance()));
				throw new JassException(globalScope,
						"Invalid type " + argument.visit(JassTypeGettingValueVisitor.getInstance()).getName()
								+ " for specified argument " + parameter.getType().getName(),
						null);
			}
		}
		if (this.implementation == null) {
			reportIgnored("was declared but has no code in the engine", globalScope, null);
			return this.returnType.getNullValue();
		}
		try {
			final JassValue result = this.implementation.call(withoutGone(arguments), globalScope, triggerScope);
			// A native declared with a result whose code gives none: 0, false or null, and not a missing value, which
			// ends a JASS thread where it is used and is an error to Lua's own functions.
			return (result == null) && (this.returnType != JassType.NOTHING) ? this.returnType.getNullValue() : result;
		}
		catch (final NullPointerException | IndexOutOfBoundsException e) {
			if (!JassSettings.CONTINUE_EXECUTING_ON_ERROR) {
				throw e;
			}
			// The original's natives ignore a null handle or an index out of range; one that this engine does not
			// check must not end the whole script thread (a cinematic would stop halfway).
			reportIgnored("failed on a null value or an index out of range", globalScope, e);
			return this.returnType.getNullValue();
		}
		catch (final ClassCastException e) {
			// Measured (1.29): a native given an enum value the game has no constant for reads
			// it as 0 or false and changes nothing.
			if (!hasUnknownEnum(arguments)) {
				if (!JassSettings.CONTINUE_EXECUTING_ON_ERROR || !hasHandle(arguments)) {
					throw e;
				}
				// A handle of another kind than the native reads (kept in an integer table and read back as the
				// wrong type) counts as none, so the script goes on.
				reportIgnored("got a handle of the wrong kind", globalScope, e);
			}
			return this.returnType.getNullValue();
		}
	}

	/**
	 * Measured on 1.29: a unit the game removed no longer is anything to the natives; every native that takes the handle
	 * as a unit or a widget reads it as null (no position, no owner, no abilities, no order, no damage dealt, nothing
	 * saved in a hashtable). A destroyed handle is as good as none in the same way.
	 */
	private List<JassValue> withoutGone(final List<JassValue> arguments) {
		List<JassValue> result = arguments;
		for (final int index : this.goneParameters) {
			final JassValue argument = arguments.get(index);
			if ((argument instanceof HandleJassValue) && (((HandleJassValue) argument)
					.getJavaValue() instanceof GoneFromGame)
					&& ((GoneFromGame) ((HandleJassValue) argument).getJavaValue()).isGoneFromGame()) {
				if (result == arguments) {
					result = new java.util.ArrayList<>(arguments);
				}
				result.set(index, this.parameters.get(index).getType().getNullValue());
			}
		}
		return result;
	}

	private static boolean hasNullValueType(final JassType type) {
		return (type instanceof HandleJassType) || (type == JassType.STRING);
	}

	private JassValue callWithNullHandle(final List<JassValue> arguments, final int nullIndex,
			final GlobalScope globalScope, final TriggerExecutionScope triggerScope) {
		final List<JassValue> copy = new java.util.ArrayList<>(arguments);
		for (int i = nullIndex; i < copy.size(); i++) {
			if ((copy.get(i) == null) && hasNullValueType(this.parameters.get(i).getType())) {
				copy.set(i, this.parameters.get(i).getType().getNullValue());
			}
		}
		return call(copy, globalScope, triggerScope);
	}

	private static boolean hasHandle(final List<JassValue> arguments) {
		for (final JassValue argument : arguments) {
			if ((argument instanceof HandleJassValue) && (((HandleJassValue) argument).getJavaValue() != null)) {
				return true;
			}
		}
		return false;
	}

	private static boolean hasUnknownEnum(final List<JassValue> arguments) {
		for (final JassValue argument : arguments) {
			if ((argument instanceof HandleJassValue)
					&& (((HandleJassValue) argument).getJavaValue() instanceof UnknownEnumHandle)) {
				return true;
			}
		}
		return false;
	}

	/** Logs a call that did nothing, once for each script function that makes it: maps make some thousands of times. */
	private synchronized void reportIgnored(final String reason, final GlobalScope globalScope,
			final RuntimeException failure) {
		final JassThread thread = globalScope == null ? null : globalScope.getCurrentThread();
		final String function = thread == null ? null : thread.getRunningFunctionName();
		final boolean first = this.reportedFunctions == null;
		if (first) {
			this.reportedFunctions = new HashSet<>();
		}
		if (!this.reportedFunctions.add(String.valueOf(function))) {
			return;
		}
		Log.error("Native " + this.name + " " + reason + "; the call is ignored"
				+ (function == null ? "" : ": in " + thread.describeCallStack() + " at line " + thread.getRunningLine()));
		if (first && (failure != null)) {
			Log.error(failure);
		}
	}
}
