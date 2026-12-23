package com.etheller.warsmash.parsers.jass;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import com.badlogic.gdx.Gdx;
import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.util.JassStrings;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCacheSync;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/**
 * The natives that custom map platforms (DzAPI, the JASS API plugins behind the Chinese maps' Dz, EX and JN natives,
 * and the bit operations they bring) add to the game, for the maps that declare them in their own script. A game
 * without that platform has no server to talk to and no window to hook, so the natives read what a game alone
 * would: no account data, no pressed keys, the player as the host. The natives that only compute (bit operations,
 * strings, conversions, the clock) do compute; account values are kept for the length of the game, so that what a
 * map sets it reads back; data a map syncs between players goes to every machine as that of BlzSendSyncData does. The
 * rest of the family has no code and reads as nothing, as any declared native without code does.
 */
final class PlatformNatives {
	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
	private final JassProgram program;
	private final War3MapViewer viewer;
	private final CSimulation simulation;
	private final ScriptDataSender sender;

	private PlatformNatives(final JassProgram program, final War3MapViewer viewer, final WarsmashUI ui) {
		this.program = program;
		this.viewer = viewer;
		this.simulation = viewer.simulation;
		this.sender = new ScriptDataSender(viewer, ui);
	}

	/** Whether a native of this name is one a map platform provides, so that a map's script may declare it. */
	static boolean provides(final String name) {
		for (final String prefix : new String[] { "Dz", "EX", "JN" }) {
			if (name.startsWith(prefix) && (name.length() > prefix.length())
					&& Character.isUpperCase(name.charAt(prefix.length()))) {
				return true;
			}
		}
		for (final String known : new String[] { "BitAnd", "BitOr", "BitXor", "BitShiftL", "BitShiftR",
				"IsHostPlayer", "IsReplayMode" }) {
			if (known.equals(name)) {
				return true;
			}
		}
		return false;
	}

	static void register(final JassProgram program, final War3MapViewer viewer, final WarsmashUI ui) {
		final PlatformNatives natives = new PlatformNatives(program, viewer, ui);
		natives.registerBits();
		natives.registerStrings();
		natives.registerSystem();
		natives.registerAccounts();
		natives.registerSync();
		natives.registerUnits();
	}

	private void add(final String name, final JassFunction function) {
		this.program.getJassNativeManager().createNative(name, function);
	}

	private static int integer(final List<JassValue> arguments, final int index) {
		return arguments.get(index).visit(IntegerJassValueVisitor.getInstance());
	}

	private static double real(final List<JassValue> arguments, final int index) {
		return arguments.get(index).visit(RealJassValueVisitor.getInstance());
	}

	private static boolean bool(final List<JassValue> arguments, final int index) {
		return arguments.get(index).visit(BooleanJassValueVisitor.getInstance());
	}

	private static String string(final List<JassValue> arguments, final int index) {
		final JassValue value = arguments.get(index);
		final String text = value == null ? null : value.visit(StringJassValueVisitor.getInstance());
		return text == null ? "" : text;
	}

	private static JassValue text(final String value) {
		return StringJassValue.of(JassStrings.cut(value));
	}

	/** Every place of the old text by the new one, as far as a string of a script reaches. */
	private static String replace(final String value, final String old, final String with) {
		final StringBuilder replaced = new StringBuilder();
		int from = 0;
		for (int at = value.indexOf(old); (at >= 0)
				&& (replaced.length() <= JassStrings.LONGEST); at = value.indexOf(old, from)) {
			replaced.append(value, from, at).append(with);
			from = at + old.length();
		}
		return replaced.append(value, from, value.length()).toString();
	}

	private static String part(final String value, final String separator, final int index) {
		int from = 0;
		for (int i = 0; i < index; i++) {
			final int at = value.indexOf(separator, from);
			if (at < 0) {
				return "";
			}
			from = at + separator.length();
		}
		final int end = value.indexOf(separator, from);
		return value.substring(from, end < 0 ? value.length() : end);
	}

	private void registerBits() {
		add("BitAnd", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(integer(arguments, 0) & integer(arguments, 1)));
		add("BitOr", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(integer(arguments, 0) | integer(arguments, 1)));
		add("BitXor", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(integer(arguments, 0) ^ integer(arguments, 1)));
		add("BitShiftL", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(integer(arguments, 0) << integer(arguments, 1)));
		add("BitShiftR", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(integer(arguments, 0) >>> integer(arguments, 1)));
		add("JNI2R", (arguments, globalScope, triggerScope) -> RealJassValue
				.of(Float.intBitsToFloat(integer(arguments, 0))));
		add("JNR2I", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(Float.floatToRawIntBits((float) real(arguments, 0))));
		add("DzGetColor", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(((integer(arguments, 0) & 0xFF) << 24) | ((integer(arguments, 1) & 0xFF) << 16)
						| ((integer(arguments, 2) & 0xFF) << 8) | (integer(arguments, 3) & 0xFF)));
	}

	private void registerStrings() {
		add("JNStringLength", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(string(arguments, 0).length()));
		add("JNStringTrim", (arguments, globalScope, triggerScope) -> text(string(arguments, 0).trim()));
		add("JNStringTrimStart", (arguments, globalScope, triggerScope) -> {
			final String value = string(arguments, 0);
			int start = 0;
			while ((start < value.length()) && (value.charAt(start) <= ' ')) {
				start++;
			}
			return text(value.substring(start));
		});
		add("JNStringTrimEnd", (arguments, globalScope, triggerScope) -> {
			final String value = string(arguments, 0);
			int end = value.length();
			while ((end > 0) && (value.charAt(end - 1) <= ' ')) {
				end--;
			}
			return text(value.substring(0, end));
		});
		add("JNStringContains", (arguments, globalScope, triggerScope) -> BooleanJassValue
				.of(string(arguments, 0).contains(string(arguments, 1))));
		add("JNStringPos", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(string(arguments, 0).indexOf(string(arguments, 1))));
		add("JNStringCount", (arguments, globalScope, triggerScope) -> {
			final String value = string(arguments, 0);
			final String part = string(arguments, 1);
			int count = 0;
			if (!part.isEmpty()) {
				for (int at = value.indexOf(part); at >= 0; at = value.indexOf(part, at + part.length())) {
					count++;
				}
			}
			return IntegerJassValue.of(count);
		});
		add("JNStringSub", (arguments, globalScope, triggerScope) -> {
			final String value = string(arguments, 0);
			final int start = Math.max(0, Math.min(value.length(), integer(arguments, 1)));
			final int length = Math.max(0, integer(arguments, 2));
			return text(value.substring(start, (int) Math.min(value.length(), (long) start + length)));
		});
		add("JNStringInsert", (arguments, globalScope, triggerScope) -> {
			final String value = string(arguments, 0);
			final int at = Math.max(0, Math.min(value.length(), integer(arguments, 1)));
			return text(value.substring(0, at) + string(arguments, 2) + value.substring(at));
		});
		add("JNStringReplace", (arguments, globalScope, triggerScope) -> {
			final String old = string(arguments, 1);
			return text(old.isEmpty() ? string(arguments, 0) : replace(string(arguments, 0), old, string(arguments, 2)));
		});
		add("JNStringReverse", (arguments, globalScope, triggerScope) -> text(
				new StringBuilder(string(arguments, 0)).reverse().toString()));
		add("JNStringSplit", (arguments, globalScope, triggerScope) -> {
			final String separator = string(arguments, 1);
			final int index = integer(arguments, 2);
			if (separator.isEmpty() || (index < 0)) {
				return text("");
			}
			return text(part(string(arguments, 0), separator, index));
		});
		add("JNStringRegex", (arguments, globalScope, triggerScope) -> {
			final int group = integer(arguments, 2);
			try {
				final Matcher matcher = Pattern.compile(string(arguments, 1)).matcher(string(arguments, 0));
				if (matcher.find() && (group >= 0) && (group <= matcher.groupCount())) {
					final String found = matcher.group(group);
					return text(found == null ? "" : found);
				}
			}
			catch (final PatternSyntaxException e) {
				Log.info("JNStringRegex: " + e.getDescription());
			}
			return text("");
		});
		add("JNStringToBase64", (arguments, globalScope, triggerScope) -> text(
				Base64.getEncoder().encodeToString(string(arguments, 0).getBytes(StandardCharsets.UTF_8))));
		add("JNStringFromBase64", (arguments, globalScope, triggerScope) -> {
			try {
				return text(new String(Base64.getDecoder().decode(string(arguments, 0).trim()),
						StandardCharsets.UTF_8));
			}
			catch (final IllegalArgumentException e) {
				return text("");
			}
		});
	}

	private void registerSystem() {
		add("IsHostPlayer", (arguments, globalScope, triggerScope) -> BooleanJassValue.TRUE);
		add("IsReplayMode", (arguments, globalScope, triggerScope) -> BooleanJassValue
				.of(this.viewer.isReplayPlayback()));
		// The clock counts on from the game's start with the game's time (see CGameStartTime), the same on every
		// machine of the game and in its replay.
		for (final String name : new String[] { "JNGetLocalUnixTime", "JNServerUnixTime" }) {
			add(name, (arguments, globalScope, triggerScope) -> IntegerJassValue.of((int) secondsNow()));
		}
		for (final String name : new String[] { "JNGetLocalDateTime", "JNServerTime" }) {
			add(name, (arguments, globalScope, triggerScope) -> text(DATE_TIME.format(LocalDateTime
					.ofEpochSecond(secondsNow() + this.simulation.getStartTimeZoneOffset(), 0, ZoneOffset.UTC))));
		}
		add("DzGetLocale", (arguments, globalScope, triggerScope) -> text(
				this.viewer.replayedLocalText(GameLanguage.inGame())));
		add("DzIsWindowActive", (arguments, globalScope, triggerScope) -> BooleanJassValue.TRUE);
		add("DzGetWindowWidth", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(this.viewer.replayedLocalInt(Gdx.graphics == null ? 0 : Gdx.graphics.getWidth())));
		add("DzGetWindowHeight", (arguments, globalScope, triggerScope) -> IntegerJassValue
				.of(this.viewer.replayedLocalInt(Gdx.graphics == null ? 0 : Gdx.graphics.getHeight())));
		add("DzExecuteFunc", (arguments, globalScope, triggerScope) -> {
			final Integer function = globalScope.getUserFunctionInstructionPtr(string(arguments, 0));
			if (function != null) {
				globalScope.runThreadUntilSleep(globalScope.createThread(function, triggerScope));
			}
			return null;
		});
		// The writes the platforms make into the game's own memory have nothing to write to.
		add("JNMemorySetByte", (arguments, globalScope, triggerScope) -> null);
		add("JNMemorySetInteger", (arguments, globalScope, triggerScope) -> null);
		add("JNMemorySetReal", (arguments, globalScope, triggerScope) -> null);
		add("JNMemorySetString", (arguments, globalScope, triggerScope) -> null);
		add("DzSetMemory", (arguments, globalScope, triggerScope) -> null);
	}

	private long secondsNow() {
		return this.simulation.getStartTime()
				.secondsAfter(this.simulation.getGameTurnTick() * WarsmashConstants.SIMULATION_STEP_TIME);
	}

	/**
	 * The values a map keeps on the platform's server by user, character, score and map. There is no server, so they
	 * last for the game only; what is not set reads as 0, false or the empty string.
	 */
	private void registerAccounts() {
		for (final String family : new String[] { "User", "Character" }) {
			final String prefix = "JNObject" + family;
			add(prefix + "SetInt", (arguments, globalScope, triggerScope) -> {
				store(family, arguments, IntegerJassValue.of(integer(arguments, 2)));
				return null;
			});
			add(prefix + "GetInt", (arguments, globalScope, triggerScope) -> {
				final Object value = accounts().get(key(family, arguments));
				return IntegerJassValue.of(value instanceof Integer ? (Integer) value : 0);
			});
			add(prefix + "SetReal", (arguments, globalScope, triggerScope) -> {
				store(family, arguments, RealJassValue.of(real(arguments, 2)));
				return null;
			});
			add(prefix + "GetReal", (arguments, globalScope, triggerScope) -> {
				final Object value = accounts().get(key(family, arguments));
				return RealJassValue.of(value instanceof Double ? (Double) value : 0);
			});
			add(prefix + "SetString", (arguments, globalScope, triggerScope) -> {
				store(family, arguments, text(string(arguments, 2)));
				return null;
			});
			add(prefix + "GetString", (arguments, globalScope, triggerScope) -> {
				final Object value = accounts().get(key(family, arguments));
				return text(value instanceof String ? (String) value : "");
			});
			add(prefix + "SetBoolean", (arguments, globalScope, triggerScope) -> {
				store(family, arguments, BooleanJassValue.of(bool(arguments, 2)));
				return null;
			});
			add(prefix + "GetBoolean", (arguments, globalScope, triggerScope) -> BooleanJassValue
					.of(Boolean.TRUE.equals(accounts().get(key(family, arguments)))));
			add(prefix + "RemoveField", (arguments, globalScope, triggerScope) -> {
				accounts().remove(key(family, arguments));
				return null;
			});
			add(prefix + "ClearField", (arguments, globalScope, triggerScope) -> {
				final String start = family + "|" + string(arguments, 0) + "|";
				accounts().keySet().removeIf(name -> name.startsWith(start));
				return null;
			});
		}
		add("JNObjectScoreSet", (arguments, globalScope, triggerScope) -> {
			accounts().put(key("Score", arguments), integer(arguments, 2));
			return null;
		});
		add("JNObjectScoreAdd", (arguments, globalScope, triggerScope) -> {
			final Object value = accounts().get(key("Score", arguments));
			accounts().put(key("Score", arguments), (value instanceof Integer ? (Integer) value : 0)
					+ integer(arguments, 2));
			return null;
		});
		add("JNObjectScoreGet", (arguments, globalScope, triggerScope) -> {
			final Object value = accounts().get(key("Score", arguments));
			return IntegerJassValue.of(value instanceof Integer ? (Integer) value : 0);
		});
	}

	private Map<String, Object> accounts() {
		return this.simulation.getPlatformData().getAccounts();
	}

	private static String key(final String family, final List<JassValue> arguments) {
		return family + "|" + string(arguments, 0) + "|" + string(arguments, 1);
	}

	private void store(final String family, final List<JassValue> arguments, final JassValue value) {
		final Object stored;
		if (value instanceof IntegerJassValue) {
			stored = ((IntegerJassValue) value).getValue();
		}
		else if (value instanceof RealJassValue) {
			stored = ((RealJassValue) value).getValue();
		}
		else if (value instanceof StringJassValue) {
			stored = ((StringJassValue) value).getValue();
		}
		else {
			stored = value.visit(BooleanJassValueVisitor.getInstance());
		}
		accounts().put(key(family, arguments), stored);
	}

	/**
	 * DzSyncData sends a string to the handlers of its prefix on every machine, which get it in one step as a command of
	 * the player who sent it; so does the one player of a game alone.
	 */
	private void registerSync() {
		add("DzTriggerRegisterSyncData", (arguments, globalScope, triggerScope) -> {
			final Trigger trigger = arguments.get(0).visit(ObjectJassValueVisitor.<Trigger>getInstance());
			if (trigger != null) {
				this.simulation.getPlatformData().addSyncTrigger(string(arguments, 1), trigger);
			}
			return null;
		});
		add("DzSyncData", (arguments, globalScope, triggerScope) -> {
			if (this.sender.canSend()) {
				for (final String chunk : CGameCacheSync.scriptData(string(arguments, 0), string(arguments, 1))) {
					this.sender.send(CGameCacheSync.PREFIX, chunk);
				}
			}
			return null;
		});
		add("DzGetTriggerSyncData", (arguments, globalScope, triggerScope) -> {
			final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.of(triggerScope);
			return text(scope.getSyncData() == null ? "" : scope.getSyncData());
		});
		add("DzGetTriggerSyncPlayer", (arguments, globalScope, triggerScope) -> {
			final CommonTriggerExecutionScope scope = CommonTriggerExecutionScope.of(triggerScope);
			return new HandleJassValue(globalScope.getHandleType("player"),
					scope.getSyncData() == null ? null : scope.getTriggeringPlayer());
		});
	}

	private void registerUnits() {
		add("DzSetUnitPosition", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = arguments.get(0).visit(ObjectJassValueVisitor.<CUnit>getInstance());
			if (unit != null) {
				unit.setRegionEventsDeferred(true);
				unit.setPointAndCheckUnstuck((float) real(arguments, 1), (float) real(arguments, 2), this.simulation);
				unit.setRegionEventsDeferred(false);
			}
			return null;
		});
		add("EXPauseUnit", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = arguments.get(0).visit(ObjectJassValueVisitor.<CUnit>getInstance());
			if (unit != null) {
				unit.pauseByScript(bool(arguments, 1), this.simulation);
			}
			return null;
		});
		add("EXSetUnitFacing", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = arguments.get(0).visit(ObjectJassValueVisitor.<CUnit>getInstance());
			if (unit != null) {
				this.simulation.setUnitFacingTimed(unit, (float) real(arguments, 1), 0);
			}
			return null;
		});
	}
}
