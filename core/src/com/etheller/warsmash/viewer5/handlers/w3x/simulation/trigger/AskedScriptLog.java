package com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.etheller.interpreter.ast.execution.JassStackFrame;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.execution.ScriptWatch;
import com.etheller.interpreter.ast.execution.instruction.AllocateArrayInstruction;
import com.etheller.interpreter.ast.execution.instruction.AllocateInstruction;
import com.etheller.interpreter.ast.execution.instruction.ArrayAssignmentInstruction;
import com.etheller.interpreter.ast.execution.instruction.DeclareLocalArrayInstruction;
import com.etheller.interpreter.ast.execution.instruction.GlobalAssignmentInstruction;
import com.etheller.interpreter.ast.execution.instruction.JassInstruction;
import com.etheller.interpreter.ast.execution.instruction.NativeInstruction;
import com.etheller.interpreter.ast.execution.instruction.SetStructMemberInstruction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.GlobalScopeAssignable;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.JassTypeGettingValueVisitor;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;

/**
 * The interface of one player's machine asks an ability's script whether it can be used, and at what. What such a
 * script changes is changed on that machine only, and the players' games are no longer the same. This logs what does,
 * once for each function and native or variable; what happens stays the same.
 */
public final class AskedScriptLog implements ScriptWatch {
	/** The natives that only read or calculate; a handle that one of them makes is seen by the ids to come. */
	private static final Pattern READERS = Pattern.compile("(Blz|EX|JN|Dz)?(Get(?!Random)|Is|Has|Have|Can|Convert)[A-Z0-9].*"
			+ "|(Unit|Timer|CameraSetup|Player|Version|Skin|Warsmash|Group|BlzGroup|HandleList|StringList|JNObjectUser"
			+ "|JNObjectCharacter|PrimaryTags|SecondaryTags|TargetTypes)(Get|Is|Has|Can|Contains|Any|Size)([A-Z].*)?"
			+ "|[A-Z][A-Za-z]*2[A-Z][A-Za-z]*|JNString.*|JNServer.*|String(Case|Hash|Length)|(Blz)?Bit[A-Z].*"
			+ "|Load([A-Z][A-Za-z]*Handle|Integer|Real|Boolean|Str)|(Pass|Fail)(Target|Usable)Check.*|Parse[A-Z].*"
			+ "|Display.*|Debug.*|LogError|(Blz)?GroupUnitAt|For(Group|Force)|(Dz)?ExecuteFunc|(Unit|Widget)Alive"
			+ "|(Unit|Ability|Order)Id|UnitInventory(Count|Size)|UnitItemInSlot|UnitCountBuffsEx|UnitIgnoreAlarmToggled"
			+ "|A?(Sin|Cos|Tan)|Atan2|Pow|SquareRoot|MathRound|SubString|FourCC|And|Or|Not|Condition|Filter|Rect"
			+ "|RectFromLoc|Location|Player|FirstOfGroup|LocalStoreContainsKey|HeroGlowIsAllowedOnUnit|BlzForceHasPlayer"
			+ "|BlzPixelToFrame.|VersionCompatible|VersionSupported|MeleeDifficulty|CheckUnitForAbility.*Reaction");

	/** What a function they run changes is logged by itself. */
	private static final Pattern RUNNING_SCRIPT = Pattern.compile("For(Group|Force)|(Dz)?ExecuteFunc");

	private final HandleIdAllocator handles;
	private final Map<String, Boolean> readers = new HashMap<>();
	private final Set<List<Object>> logged = new HashSet<>();
	private final List<String> lines = new ArrayList<>();
	/** The arrays and structs the scripts made since the question; to fill them changes nothing. */
	private final Set<Object> own = Collections.newSetFromMap(new IdentityHashMap<>());

	public AskedScriptLog(final HandleIdAllocator handles) {
		this.handles = handles;
	}

	/** Watches the scope's scripts until {@link #answered}, which takes what this gives. */
	public ScriptWatch asked(final GlobalScope scope) {
		final ScriptWatch before = scope.setScriptWatch(this);
		if (before == null) {
			this.own.clear();
		}
		return before;
	}

	public void answered(final GlobalScope scope, final ScriptWatch before) {
		scope.setScriptWatch(before);
	}

	/** What was logged so far. */
	public List<String> getLines() {
		return this.lines;
	}

	@Override
	public void run(final JassInstruction instruction, final JassThread thread) {
		if (instruction instanceof NativeInstruction) {
			// the frame of the call is gone after it
			final JassStackFrame caller = thread.stackFrame.stackBase;
			final String nativeName = thread.globalScope.getNativeById(((NativeInstruction) instruction).getNativeId())
					.getName();
			final long before = beforeNative();
			instruction.run(thread);
			if (isChange(nativeName, before)) {
				log(functionOf(caller), "calls ", nativeName);
			}
			return;
		}
		if (instruction instanceof GlobalAssignmentInstruction) {
			final int globalId = ((GlobalAssignmentInstruction) instruction).getGlobalId();
			log(functionOf(thread.stackFrame), "sets the global ", thread.globalScope.getGlobalName(globalId));
		}
		else if (instruction instanceof ArrayAssignmentInstruction) {
			final JassValue array = thread.stackFrame.getLast(2);
			if (!this.own.contains(array)) {
				log(functionOf(thread.stackFrame), "sets an element of ", arrayName(thread.globalScope, array));
			}
		}
		else if (instruction instanceof SetStructMemberInstruction) {
			final JassValue struct = thread.stackFrame.getLast(0);
			if ((struct != null) && !this.own.contains(struct)) {
				log(functionOf(thread.stackFrame), "sets a member of a ",
						struct.visit(JassTypeGettingValueVisitor.getInstance()).getName());
			}
		}
		instruction.run(thread);
		if ((instruction instanceof DeclareLocalArrayInstruction) || (instruction instanceof AllocateArrayInstruction)
				|| (instruction instanceof AllocateInstruction)) {
			this.own.add(thread.stackFrame.getLast(0));
		}
	}

	/** The ids to come: a new handle takes the next one or one that is free. */
	@Override
	public long beforeNative() {
		return ((long) this.handles.getNextHandleId() << 32)
				^ ((this.handles.getNextId() * 1000003L) + this.handles.getFreeHandleIdCount());
	}

	@Override
	public void afterNative(final String function, final String nativeName, final long before) {
		if (isChange(nativeName, before)) {
			log(function, "calls ", nativeName);
		}
	}

	private boolean isChange(final String nativeName, final long before) {
		return !this.readers.computeIfAbsent(nativeName, name -> READERS.matcher(name).matches())
				|| ((before != beforeNative()) && !RUNNING_SCRIPT.matcher(nativeName).matches());
	}

	private static String functionOf(final JassStackFrame innermost) {
		JassStackFrame frame = innermost;
		while ((frame != null) && (frame.functionNameMetaData == null)) {
			frame = frame.stackBase;
		}
		return frame == null ? "a script" : frame.functionNameMetaData.getName();
	}

	private static String arrayName(final GlobalScope scope, final JassValue array) {
		final List<GlobalScopeAssignable> globals = scope.getIndexedGlobals();
		for (int i = 0; i < globals.size(); i++) {
			if (globals.get(i).getValue() == array) {
				return scope.getGlobalName(i);
			}
		}
		return "an array";
	}

	private void log(final String function, final String does, final String what) {
		if (this.logged.add(Arrays.asList(function, does, what))) {
			final String line = function + " " + does + what;
			this.lines.add(line);
			Log.warn("A script the interface asks changes the game on this machine only: " + line);
		}
	}
}
