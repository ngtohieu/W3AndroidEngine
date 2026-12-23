package com.etheller.interpreter.ast.util;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.interpreter.ast.definition.JassDefinitionBlock;
import com.etheller.interpreter.ast.definition.JassFunctionDefinitionBlock;
import com.etheller.interpreter.ast.definition.JassGlobalsDefinitionBlock;
import com.etheller.interpreter.ast.definition.JassNativeDefinitionBlock;
import com.etheller.interpreter.ast.definition.JassTypeDefinitionBlock;
import com.etheller.interpreter.ast.execution.instruction.ArithmeticInstruction;
import com.etheller.interpreter.ast.execution.instruction.ArrayAssignmentInstruction;
import com.etheller.interpreter.ast.execution.instruction.ArrayReferenceInstruction;
import com.etheller.interpreter.ast.execution.instruction.BeginFunctionInstruction;
import com.etheller.interpreter.ast.execution.instruction.BranchInstruction;
import com.etheller.interpreter.ast.execution.instruction.ConditionalBranchInstruction;
import com.etheller.interpreter.ast.execution.instruction.DeclareLocalArrayInstruction;
import com.etheller.interpreter.ast.execution.instruction.DeclareUninitializedLocalInstruction;
import com.etheller.interpreter.ast.execution.instruction.DoNothingInstruction;
import com.etheller.interpreter.ast.execution.instruction.GlobalAssignmentInstruction;
import com.etheller.interpreter.ast.execution.instruction.GlobalReferenceInstruction;
import com.etheller.interpreter.ast.execution.instruction.HandleIdAsIntegerInstruction;
import com.etheller.interpreter.ast.execution.instruction.IntegerAsHandleInstruction;
import com.etheller.interpreter.ast.execution.instruction.IntegerBitsAsRealInstruction;
import com.etheller.interpreter.ast.execution.instruction.InvertedConditionalBranchInstruction;
import com.etheller.interpreter.ast.execution.instruction.JassInstruction;
import com.etheller.interpreter.ast.execution.instruction.JumpInstruction;
import com.etheller.interpreter.ast.execution.instruction.LocalAssignmentInstruction;
import com.etheller.interpreter.ast.execution.instruction.LocalReferenceInstruction;
import com.etheller.interpreter.ast.execution.instruction.NativeInstruction;
import com.etheller.interpreter.ast.execution.instruction.NegateInstruction;
import com.etheller.interpreter.ast.execution.instruction.NewStackFrameInstruction;
import com.etheller.interpreter.ast.execution.instruction.NotInstruction;
import com.etheller.interpreter.ast.execution.instruction.ParameterAsRealInstruction;
import com.etheller.interpreter.ast.execution.instruction.PeekInstruction;
import com.etheller.interpreter.ast.execution.instruction.PopInstruction;
import com.etheller.interpreter.ast.execution.instruction.PushLiteralInstruction;
import com.etheller.interpreter.ast.execution.instruction.ReturnInstruction;
import com.etheller.interpreter.ast.execution.instruction.SetDebugLineNoInstruction;
import com.etheller.interpreter.ast.execution.instruction.TypeCheckInstruction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.Scope;
import com.etheller.interpreter.ast.value.ArrayJassType;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.DummyJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.InstructionCodeJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;

/**
 * The scripts of a map as one program compiled them, for another program that loads the same files: the game's after
 * the lobby's. Compiling the same files from an empty program gives the same functions, globals and natives the same
 * numbers, so the instructions are taken as they are; only the handle types in some of them belong to their program
 * and are changed for the new one's. Everything that a program keeps and changes (its globals, natives and types) is
 * made anew.
 */
public final class CompiledScripts {
	/** The instructions that hold nothing of the program they were compiled in. */
	private static final Set<Class<?>> PROGRAM_INDEPENDENT = new HashSet<>(Arrays.asList(ArithmeticInstruction.class,
			ArrayAssignmentInstruction.class, ArrayReferenceInstruction.class, BeginFunctionInstruction.class,
			BranchInstruction.class, ConditionalBranchInstruction.class, DoNothingInstruction.class,
			GlobalAssignmentInstruction.class, GlobalReferenceInstruction.class, HandleIdAsIntegerInstruction.class,
			IntegerBitsAsRealInstruction.class, InvertedConditionalBranchInstruction.class, JumpInstruction.class,
			LocalAssignmentInstruction.class, LocalReferenceInstruction.class, NativeInstruction.class,
			NegateInstruction.class, NewStackFrameInstruction.class, NotInstruction.class,
			ParameterAsRealInstruction.class, PeekInstruction.class, PopInstruction.class, ReturnInstruction.class,
			SetDebugLineNoInstruction.class));

	/** The definitions of each file in the order they were loaded, without what is in the functions. */
	private final List<List<JassDefinitionBlock>> files;
	private final List<JassInstruction> instructions;
	/** The program the list is of may run more scripts later; those come after these. */
	private final int instructionCount;
	/** The instructions that hold a handle type, or an array type, of the program they were compiled in. */
	private final Map<JassInstruction, JassType> typed;
	private final Map<String, Integer> functionInstructionPtrs;
	private final boolean numberReadAsHandle;

	private CompiledScripts(final List<List<JassDefinitionBlock>> files, final List<JassInstruction> instructions,
			final Map<JassInstruction, JassType> typed, final Map<String, Integer> functionInstructionPtrs,
			final boolean numberReadAsHandle) {
		this.numberReadAsHandle = numberReadAsHandle;
		this.files = files;
		this.instructions = instructions;
		this.instructionCount = instructions.size();
		this.typed = typed;
		this.functionInstructionPtrs = functionInstructionPtrs;
	}

	/**
	 * The definitions of a file as {@link #of} needs them, taken before the file is compiled.
	 *
	 * @return null for a file with definitions that only compiling makes (structs, libraries)
	 */
	public static List<JassDefinitionBlock> outline(final List<JassDefinitionBlock> blocks) {
		final List<JassDefinitionBlock> outline = new ArrayList<>(blocks.size());
		for (final JassDefinitionBlock block : blocks) {
			if (block.getClass() == JassFunctionDefinitionBlock.class) {
				outline.add(((JassFunctionDefinitionBlock) block).withoutStatements());
			}
			else if (block.getClass() == JassGlobalsDefinitionBlock.class) {
				outline.add(((JassGlobalsDefinitionBlock) block).withoutValues());
			}
			else if ((block.getClass() == JassNativeDefinitionBlock.class)
					|| (block.getClass() == JassTypeDefinitionBlock.class)) {
				outline.add(block);
			}
			else {
				return null;
			}
		}
		return outline;
	}

	/**
	 * @param files the outlines of all the program has loaded
	 * @return what the program compiled, or null if it cannot run in another program
	 */
	static CompiledScripts of(final List<List<JassDefinitionBlock>> files, final GlobalScope scope,
			final Map<String, Integer> functionInstructionPtrs) {
		final Map<JassInstruction, JassType> typed = new IdentityHashMap<>();
		for (final JassInstruction instruction : scope.getInstructions()) {
			if (PROGRAM_INDEPENDENT.contains(instruction.getClass())) {
				continue;
			}
			if (instruction instanceof PushLiteralInstruction) {
				if (!isProgramIndependent(((PushLiteralInstruction) instruction).getValue())) {
					return null;
				}
				continue;
			}
			final JassType type;
			if (instruction instanceof TypeCheckInstruction) {
				type = ((TypeCheckInstruction) instruction).getType();
			}
			else if (instruction instanceof DeclareLocalArrayInstruction) {
				type = ((DeclareLocalArrayInstruction) instruction).getArrayType();
			}
			else if (instruction instanceof IntegerAsHandleInstruction) {
				type = ((IntegerAsHandleInstruction) instruction).getType();
			}
			else if (instruction instanceof DeclareUninitializedLocalInstruction) {
				final JassValue value = ((DeclareUninitializedLocalInstruction) instruction).getStartingValue();
				if (!(value instanceof HandleJassValue)) {
					if (!isProgramIndependent(value)) {
						return null;
					}
					continue;
				}
				type = ((HandleJassValue) value).getType();
			}
			else {
				return null;
			}
			typed.put(instruction, type);
		}
		return new CompiledScripts(files, scope.getInstructions(), typed, functionInstructionPtrs,
				scope.isNumberReadAsHandle());
	}

	private static boolean isProgramIndependent(final JassValue value) {
		return (value == null) || (value instanceof IntegerJassValue) || (value instanceof RealJassValue)
				|| (value instanceof StringJassValue) || (value instanceof BooleanJassValue)
				|| (value instanceof InstructionCodeJassValue) || (value instanceof DummyJassValue);
	}

	/** The definitions of each file in the order they were loaded, without what is in the functions. */
	public List<List<JassDefinitionBlock>> getFiles() {
		return this.files;
	}

	/** Makes what compiling the files in this program, which has none yet, would make. */
	void defineIn(final Scope scope, final GlobalScope globalScope, final JassProgram program) {
		for (final List<JassDefinitionBlock> blocks : this.files) {
			for (final JassDefinitionBlock block : blocks) {
				if (block instanceof JassFunctionDefinitionBlock) {
					((JassFunctionDefinitionBlock) block).declare(scope, globalScope);
				}
				else if (block instanceof JassGlobalsDefinitionBlock) {
					((JassGlobalsDefinitionBlock) block).declare(scope);
				}
				else {
					block.define(scope, program);
				}
			}
		}
		final Map<JassInstruction, JassInstruction> own = new IdentityHashMap<>();
		for (final Map.Entry<JassInstruction, JassType> entry : this.typed.entrySet()) {
			final JassInstruction instruction = withType(entry.getKey(), typeIn(globalScope, entry.getValue()));
			if (instruction != entry.getKey()) {
				own.put(entry.getKey(), instruction);
			}
		}
		if (this.numberReadAsHandle) {
			globalScope.noteNumberReadAsHandle();
		}
		globalScope.setCompiled(this.instructions, this.instructionCount, this.functionInstructionPtrs);
		final List<JassInstruction> ownInstructions = globalScope.getInstructions();
		if (!own.isEmpty()) {
			for (int i = 0; i < ownInstructions.size(); i++) {
				final JassInstruction instruction = ownInstructions.get(i);
				if (!PROGRAM_INDEPENDENT.contains(instruction.getClass())) {
					final JassInstruction ownInstruction = own.get(instruction);
					if (ownInstruction != null) {
						ownInstructions.set(i, ownInstruction);
					}
				}
			}
		}
	}

	private static JassType typeIn(final GlobalScope scope, final JassType type) {
		if (type instanceof ArrayJassType) {
			return scope.parseArrayType(((ArrayJassType) type).getPrimitiveType().getName());
		}
		return scope.parseType(type.getName());
	}

	private static JassInstruction withType(final JassInstruction instruction, final JassType type) {
		if (instruction instanceof TypeCheckInstruction) {
			return ((TypeCheckInstruction) instruction).getType() == type ? instruction
					: new TypeCheckInstruction(type);
		}
		if (instruction instanceof DeclareLocalArrayInstruction) {
			return new DeclareLocalArrayInstruction((ArrayJassType) type);
		}
		if (instruction instanceof IntegerAsHandleInstruction) {
			return new IntegerAsHandleInstruction((HandleJassType) type);
		}
		return new DeclareUninitializedLocalInstruction(type.getNullValue());
	}
}
