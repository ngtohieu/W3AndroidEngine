package com.etheller.interpreter.ast.function;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.TreeSet;

import com.etheller.interpreter.ast.definition.JassParameterDefinition;
import com.etheller.interpreter.ast.scope.Scope;
import com.etheller.interpreter.ast.type.JassTypeToken;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.util.Log;

public class JassNativeManager {
	private final Map<String, JassFunction> nameToNativeCode;
	private final Set<String> registeredNativeNames = new HashSet<>();
	private BiFunction<String, JassFunction, JassFunction> wrapper;
	private boolean noGame;
	private final Set<String> reportedWithoutGame = new HashSet<>();
	/** Natives a script declared that have no engine code, not yet reported. */
	private final Set<String> declaredWithoutCode = new TreeSet<>();

	public JassNativeManager() {
		this.nameToNativeCode = new HashMap<>();
	}

	/**
	 * The lobby's script phase runs the map's scripts before there is a game. A native that needs one (a unit, a
	 * player's resources, the camera) has nothing to act on there and reads as nothing, as the natives of the game
	 * do for a handle that is not there; the natives that need no game are made for that phase.
	 */
	public void setNoGame(final boolean noGame) {
		this.noGame = noGame;
	}

	/** The natives a script called in the lobby's phase that had no code for it, as they were called first. */
	public Set<String> getNativesCalledWithoutGame() {
		return java.util.Collections.unmodifiableSet(this.reportedWithoutGame);
	}

	public void createNative(final String name, final JassFunction nativeCode) {
		this.nameToNativeCode.put(name, this.wrapper == null ? nativeCode : this.wrapper.apply(name, nativeCode));
	}

	/** Natives created from now on are wrapped by this (or left as they are for null); how a native is called is its business. */
	public void setNativeWrapper(final BiFunction<String, JassFunction, JassFunction> wrapper) {
		this.wrapper = wrapper;
	}

	/**
	 * Native code created by the engine that common.j has not declared (yet), or null.
	 */
	public JassFunction getUndeclaredNative(final String name) {
		return this.nameToNativeCode.get(name);
	}

	/** The names of the natives the engine made code for that no script declared (so far). */
	public java.util.Set<String> getUndeclaredNativeNames() {
		return new java.util.TreeSet<>(this.nameToNativeCode.keySet());
	}

	public void registerNativeCode(final int lineNo, final String sourceFile, final String name,
			final List<JassParameterDefinition> parameterDefinitions, final JassTypeToken returnTypeToken,
			final Scope globals) {
		if (this.registeredNativeNames.contains(name)) {
			Log.warn("Native already registered: " + name);
			return;
//			throw new RuntimeException("Native already registered: " + name);
		}
		JassFunction nativeCode = this.nameToNativeCode.remove(name);
		final List<JassParameter> parameters = JassParameterDefinition.resolve(parameterDefinitions, globals);
		final JassType returnType = returnTypeToken.resolve(globals);
		if ((nativeCode == null) && isConstantConverter(name, parameters, returnType)) {
			nativeCode = createConstantConverter((HandleJassType) returnType);
		}
		if ((nativeCode == null) && this.noGame) {
			nativeCode = nativeWithoutGame(name, returnType);
		}
		if (nativeCode == null) {
			this.declaredWithoutCode.add(name);
		}
		globals.defineFunction(lineNo, sourceFile, name,
				new NativeJassFunction(parameters, returnType, name, nativeCode));
		this.registeredNativeNames.add(name);
	}

	private JassFunction nativeWithoutGame(final String name, final JassType returnType) {
		return (arguments, globalScope, triggerScope) -> {
			if (this.reportedWithoutGame.add(name)) {
				Log.info("Native " + name + " needs a running game; it reads as nothing before the game starts.");
			}
			return returnType.getNullValue();
		};
	}

	/**
	 * Convert* natives only map an integer to a typed constant. Those the engine does not implement still
	 * return a distinct constant per value, so scripts that store them in globals keep working.
	 */
	private static boolean isConstantConverter(final String name, final List<JassParameter> parameters,
			final JassType returnType) {
		return name.startsWith("Convert") && (parameters.size() == 1)
				&& (parameters.get(0).getType() == JassType.INTEGER) && (returnType instanceof HandleJassType);
	}

	private JassFunction createConstantConverter(final HandleJassType returnType) {
		return (arguments, globalScope, triggerScope) -> convertedConstant(returnType,
				arguments.get(0).visit(IntegerJassValueVisitor.getInstance()));
	}

	/** The constant Convert<Type>(value) gives, for natives that hand a script one of those constants. */
	public HandleJassValue convertedConstant(final HandleJassType type, final int value) {
		return type.getConvertedConstant(value);
	}

	/**
	 * Logs the natives the scripts loaded so far declare that the engine has no code for: a call to one does nothing
	 * and reads as nothing, so the list says what a map may be missing.
	 */
	public void checkUnregisteredNatives() {
		if (!this.declaredWithoutCode.isEmpty()) {
			Log.info("Natives declared without engine code (" + this.declaredWithoutCode.size() + "): "
					+ String.join(", ", this.declaredWithoutCode));
			this.declaredWithoutCode.clear();
		}
	}
}
