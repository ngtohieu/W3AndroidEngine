package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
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
import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CJassProjectile;

/**
 * The scripts the engine ships declare its natives; the engine code reads the arguments by number, so nothing but a
 * wrong result in a game shows that the two disagree. Every declared native is called with arguments that note how
 * they are read: each one that is read must be declared, and as the type it is read as.
 */
@NoSurvivedErrors.Expected("Natives called in a world without data, map or interface")
class NativeRegistryDeclarationsTest {
	/** What a native did with its arguments over all calls. */
	private static final class Reads {
		final NativeDeclaration declaration;
		final TreeSet<Integer> read = new TreeSet<>();
		final TreeSet<String> wrong = new TreeSet<>();

		Reads(final NativeDeclaration declaration) {
			this.declaration = declaration;
		}

		private void visited(final int index, final JassValueVisitor<?> visitor) {
			final String type = this.declaration.types.get(index);
			final String as = typeReadBy(visitor);
			final boolean fits = (as == null) || as.equals(type)
					|| (as.equals("handle") && NativeDeclaration.isHandle(type));
			if (!fits) {
				this.wrong.add("argument " + index + " (" + type + " " + this.declaration.parameterNames.get(index)
						+ ") is read as " + as);
			}
		}

		private static String typeReadBy(final JassValueVisitor<?> visitor) {
			if (visitor instanceof IntegerJassValueVisitor) {
				return "integer";
			}
			if (visitor instanceof RealJassValueVisitor) {
				return "real";
			}
			if (visitor instanceof StringJassValueVisitor) {
				return "string";
			}
			if (visitor instanceof BooleanJassValueVisitor) {
				return "boolean";
			}
			if (visitor instanceof CodeJassValueVisitor) {
				return "code";
			}
			if (visitor instanceof ObjectJassValueVisitor) {
				return "handle";
			}
			return null;
		}
	}

	/** The arguments of one call. */
	private static final class Arguments extends AbstractList<JassValue> {
		final Reads reads;
		final HandleJassType handle;
		final Object[] objects;
		int lastObject = -1;
		boolean flag;
		int number;
		String text = "";

		Arguments(final Reads reads, final HandleJassType handle) {
			this.reads = reads;
			this.handle = handle;
			this.objects = new Object[reads.declaration.types.size()];
			Arrays.fill(this.objects, new Object());
		}

		@Override
		public int size() {
			return this.objects.length;
		}

		@Override
		public JassValue get(final int index) {
			if ((index < 0) || (index >= size())) {
				this.reads.wrong.add("argument " + index + " is read, " + size() + " are declared");
				throw new IndexOutOfBoundsException("argument " + index);
			}
			this.reads.read.add(index);
			final JassValue value = value(index);
			return new JassValue() {
				@Override
				public <TYPE> TYPE visit(final JassValueVisitor<TYPE> visitor) {
					Arguments.this.reads.visited(index, visitor);
					if (visitor instanceof ObjectJassValueVisitor) {
						Arguments.this.lastObject = index;
					}
					return value.visit(visitor);
				}
			};
		}

		private JassValue value(final int index) {
			switch (this.reads.declaration.types.get(index)) {
			case "integer":
				return IntegerJassValue.of(this.number);
			case "real":
				return RealJassValue.of(this.number);
			case "string":
				return StringJassValue.of(this.text);
			case "boolean":
				return BooleanJassValue.of(this.flag);
			default:
				return new HandleJassValue(this.handle, this.objects[index]);
			}
		}
	}

	/** An object of an interface or abstract class the natives take, or null. */
	private static Object implementationOf(final Class<?> type) {
		for (final Object object : new Object[] { TestObjects.allocate(CUnit.class),
				TestObjects.allocate(CJassProjectile.class),
				TestObjects.allocate(CAbilityAbilityBuilderActiveNoTarget.class), EnumSet.noneOf(CTargetType.class) }) {
			if (type.isInstance(object)) {
				return object;
			}
		}
		return null;
	}

	private static void call(final JassFunction function, final Arguments arguments, final GlobalScope globals) {
		final TriggerExecutionScope scope = TestObjects.allocate(TriggerExecutionScope.class);
		for (int attempt = 0; attempt < 14; attempt++) {
			try {
				function.call(arguments, globals, scope);
				return;
			}
			catch (final ClassCastException exc) {
				// The class a handle holds is learnt from the cast the native makes on a plain object.
				final java.util.regex.Matcher matcher = NativeNullHandlesTest.CAST
						.matcher(String.valueOf(exc.getMessage()));
				if (!matcher.find() || !matcher.group(1).equals("java.lang.Object") || (arguments.lastObject < 0)) {
					return;
				}
				try {
					arguments.objects[arguments.lastObject] = NativeNullHandlesTest
							.instanceOf(Class.forName(matcher.group(2)));
					if (arguments.objects[arguments.lastObject] == null) {
						arguments.objects[arguments.lastObject] = implementationOf(Class.forName(matcher.group(2)));
					}
				}
				catch (final ClassNotFoundException missing) {
					return;
				}
			}
			catch (final Throwable exc) {
				// The test's simulation is empty: a native that needs more of it ends here, after it read arguments.
				return;
			}
		}
	}

	private static Reads probe(final NativeDeclaration declaration, final JassFunction function,
			final GlobalScope globals) {
		final Reads reads = new Reads(declaration);
		final Arguments arguments = new Arguments(reads, globals.getHandleType("handle"));
		for (int variant = 0; variant < 8; variant++) {
			arguments.flag = (variant & 1) != 0;
			arguments.number = (variant & 2) != 0 ? 1 : 0;
			arguments.text = (variant & 4) != 0 ? "hfoo" : "";
			call(function, arguments, globals);
		}
		return reads;
	}

	/** The program of the interface script, whose natives are not those of the game's scripts. */
	static JassProgram registerInterfaceNatives() throws Exception {
		final JassProgram program = new JassProgram();
		final Constructor<?> constructor = Class.forName(Jass2.class.getName() + "$JUIEnvironment")
				.getDeclaredConstructors()[0];
		constructor.setAccessible(true);
		constructor.newInstance(program, null, null, null, null, null);
		return program;
	}

	/** The natives of these declarations that have no engine code. */
	private static Set<String> withoutCode(final JassProgram program, final List<NativeDeclaration> declarations) {
		final Set<String> names = new TreeSet<>();
		for (final NativeDeclaration declaration : declarations) {
			if (program.getJassNativeManager().getUndeclaredNative(declaration.name) == null) {
				names.add(declaration.name);
			}
		}
		return names;
	}

	/** Where the engine code reads other arguments than these declare. */
	private static Set<String> misread(final JassProgram program, final List<NativeDeclaration> declarations,
			final boolean unreadToo) {
		final Set<String> problems = new TreeSet<>();
		for (final NativeDeclaration declaration : declarations) {
			final JassFunction function = program.getJassNativeManager().getUndeclaredNative(declaration.name);
			if (function == null) {
				continue;
			}
			final Reads reads = probe(declaration, function, program.getGlobalScope());
			for (final String wrong : reads.wrong) {
				problems.add(declaration.name + ": " + wrong);
			}
			for (int i = 0; unreadToo && (i < declaration.types.size()); i++) {
				if (!reads.read.contains(i)) {
					problems.add(declaration.name + ": argument " + i + " is never read");
				}
			}
		}
		return problems;
	}

	private static Set<String> setOf(final String... names) {
		return new TreeSet<>(Arrays.asList(names));
	}

	static List<NativeDeclaration> gameDeclarations() throws Exception {
		final List<NativeDeclaration> declarations = new ArrayList<>();
		for (final String file : new String[] { "abilitiesCommon.j", "abilitiesCommon3.j", "abilitiesDefaults.j" }) {
			declarations.addAll(NativeDeclaration.inScript(file));
		}
		return declarations;
	}

	/**
	 * What newer editors' scripts call and older game data does not declare. The Convert natives among them need no
	 * code: the program makes a constant converter of such a declaration itself.
	 */
	static List<NativeDeclaration> supplementDeclarations() {
		final List<NativeDeclaration> declarations = NativeDeclaration.inText(CommonSupplement.missingFrom(""));
		declarations.removeIf(declaration -> declaration.name.startsWith("Convert"));
		return declarations;
	}

	/** Declared but never written: a call does nothing and reads as nothing. */
	private static final Set<String> GAME_NATIVES_WITHOUT_CODE = setOf(
			// the script says itself that this one is not bound: there is nothing to free
			"DestroyTargetTypes",
			// needs the unit's rendered model to play an animation by its index
			"SetUnitAnimationByIndexEx");

	private static final Set<String> MISREAD_GAME_NATIVES = setOf(
			// Java frees these objects itself.
			"DestroyAbilityBehavior: argument 0 is never read", "DestroyAbilityTargetVisitor: argument 0 is never read",
			"DestroyAbstractRangedBehavior: argument 0 is never read", "DestroyPrimaryTags: argument 0 is never read",
			"DestroyRangedBehavior: argument 0 is never read", "DestroySecondaryTags: argument 0 is never read");

	@Test
	void everyNativeOfTheAbilityScriptsHasCode() throws Exception {
		final List<NativeDeclaration> declarations = gameDeclarations();
		assertTrue(declarations.size() > 400, declarations.size() + " declarations found");
		assertEquals(GAME_NATIVES_WITHOUT_CODE,
				withoutCode(NativeNullHandlesTest.registerNatives(), declarations));
	}

	@Test
	void everyNativeOfTheInterfaceScriptHasCode() throws Exception {
		final List<NativeDeclaration> declarations = NativeDeclaration.inScript("common.jui");
		assertEquals(36, declarations.size());
		assertEquals(setOf(), withoutCode(registerInterfaceNatives(), declarations));
	}

	@Test
	void everyNativeOfTheSupplementHasCode() throws Exception {
		// Made by ConfigNatives from the map's settings, which this test does not have.
		assertEquals(setOf("GetBJMaxPlayerSlots", "GetBJMaxPlayers", "GetBJPlayerNeutralExtra",
				"GetBJPlayerNeutralVictim", "GetPlayerNeutralAggressive", "GetPlayerNeutralPassive",
				"SetEnemyStartLocPrio", "SetEnemyStartLocPrioCount", "SetPlayerRaceSkin"),
				withoutCode(NativeNullHandlesTest.registerNatives(), supplementDeclarations()));
	}

	@Test
	void abilityNativesReadTheirArgumentsAsDeclared() throws Exception {
		assertEquals(MISREAD_GAME_NATIVES,
				misread(NativeNullHandlesTest.registerNatives(), gameDeclarations(), true));
	}

	@Test
	void interfaceNativesReadTheirArgumentsAsDeclared() throws Exception {
		assertEquals(setOf(),
				misread(registerInterfaceNatives(), NativeDeclaration.inScript("common.jui"), true));
	}

	/** Many of these end early in the empty test simulation, so an argument that is not read says nothing. */
	@Test
	void supplementNativesReadTheirArgumentsAsDeclared() throws Exception {
		assertEquals(setOf(), misread(NativeNullHandlesTest.registerNatives(), supplementDeclarations(), false));
	}

	@Test
	void aDeclarationThatDoesNotFitTheCodeIsFound() throws Exception {
		final JassProgram program = NativeNullHandlesTest.registerNatives();
		final String fitting = "native StringListGet takes stringlist whichList, integer index returns string";
		assertEquals(setOf(), misread(program, NativeDeclaration.inText(fitting), true));
		assertEquals(setOf("StringListGet: argument 1 is read, 1 are declared"), misread(program,
				NativeDeclaration.inText(fitting.replace(", integer index", "")), true));
		assertEquals(setOf("StringListGet: argument 2 is never read"), misread(program,
				NativeDeclaration.inText(fitting.replace("index", "index, boolean more")), true));
		assertEquals(setOf("StringListGet: argument 1 (string index) is read as integer"), misread(program,
				NativeDeclaration.inText(fitting.replace("integer", "string")), true));
	}
}
