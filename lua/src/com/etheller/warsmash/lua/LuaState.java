package com.etheller.warsmash.lua;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * One Lua 5.3 state (the engine's patched copy: deterministic iteration order, no finalizers, no io, no package).
 *
 * <p>
 * The stack API follows the Lua C API: indexes are 1-based from the bottom, negative ones count from the top. A
 * state is used by one thread at a time. Only table operations without metamethods are offered; code that may run
 * Lua ({@link #call}, {@link #display}) is protected, so a Lua error is always a {@link LuaException}.
 */
public final class LuaState implements AutoCloseable {
	public static final int TYPE_NONE = -1;
	public static final int TYPE_NIL = 0;
	public static final int TYPE_BOOLEAN = 1;
	public static final int TYPE_LIGHTUSERDATA = 2;
	public static final int TYPE_NUMBER = 3;
	public static final int TYPE_STRING = 4;
	public static final int TYPE_TABLE = 5;
	public static final int TYPE_FUNCTION = 6;
	public static final int TYPE_USERDATA = 7;
	public static final int TYPE_THREAD = 8;
	/**
	 * The pseudo-index of the registry (LUA_REGISTRYINDEX with the 32-bit int of every platform): a table that only the
	 * engine reaches, for its own values that scripts must not see.
	 */
	public static final int REGISTRY_INDEX = -1_001_000;

	private static final int NO_MEMORY = Integer.MIN_VALUE;
	private static final int STATUS_FINISHED = 0;
	private static final int STATUS_YIELDED = 1;
	private static final int STATUS_NO_ROOM = 100;
	/** How many arguments cross with the call of a Java function; what is behind them is read from the stack. */
	private static final int PASSED = 16;
	/** The type of an integer among the passed ones, which have four bits. */
	private static final int PASSED_INTEGER = 9;
	/** What a function returns whose one result is in {@link #values}: this and the type as passed. */
	private static final int PLAIN_RESULT = Integer.MIN_VALUE + 1;

	private final List<LuaFunction> functions = new ArrayList<>();
	private final Map<LuaFunction, Integer> functionIds = new IdentityHashMap<>();
	private long state; // native context
	private long current; // the Lua thread the Java code is working on: the main thread, or a coroutine during a callback
	/** The arguments of a Java function by value, or its one result; memory the native side has too. */
	private final ByteBuffer values;
	private int argumentCount;
	private long argumentTypes;
	private int firstResult;
	private int depth;
	private long clockTime;
	private int clockZone;
	private double clock = Double.NaN;
	private Throwable pending;
	private LuaRandomSource randomSource;
	private Consumer<String> printHandler;

	public LuaState() {
		this(0);
	}

	/** True if the native Lua library can be loaded on this system. */
	public static boolean isSupported() {
		try {
			LuaNative.load();
			return true;
		}
		catch (final LinkageError | RuntimeException e) {
			return false;
		}
	}

	/**
	 * @param memoryLimitBytes limit of the memory the state may use, 0 for none; scripts that exceed it get a Lua
	 *                         "not enough memory" error
	 */
	public LuaState(final long memoryLimitBytes) {
		LuaNative.load();
		this.state = nNew(this, memoryLimitBytes);
		if (this.state == 0) {
			throw new IllegalStateException("Cannot create a Lua state");
		}
		this.current = nMain(this.state);
		this.values = nValues(this.state).order(ByteOrder.nativeOrder());
	}

	@Override
	public void close() {
		if (this.state != 0) {
			nClose(this.state);
			this.state = 0;
			this.current = 0;
			this.functions.clear();
			this.functionIds.clear();
		}
	}

	private long handle() {
		if (this.state == 0) {
			throw new IllegalStateException("The Lua state is closed");
		}
		return this.current;
	}

	// --- engine hooks

	/** Makes {@code math.random} read the engine's generator; {@code null} returns to the built-in deterministic one. */
	public void setRandomSource(final LuaRandomSource source) {
		this.randomSource = source;
		handle();
		nSetRandomHook(this.state, source != null);
	}

	/** Where {@code print} writes; the default is standard output. */
	public void setPrintHandler(final Consumer<String> handler) {
		this.printHandler = handler;
	}

	/** The values of {@code os.time()} (seconds) and {@code os.clock()}, taken from the game, not from the machine. */
	public void setClock(final long timeSeconds, final double clockSeconds) {
		setClock(timeSeconds, 0, clockSeconds);
	}

	/**
	 * @param zoneOffsetSeconds how far the local time of {@code os.date} and {@code os.time{...}} is ahead of UTC
	 */
	public void setClock(final long timeSeconds, final int zoneOffsetSeconds, final double clockSeconds) {
		handle();
		if ((clockSeconds != this.clock) || (timeSeconds != this.clockTime) || (zoneOffsetSeconds != this.clockZone)) {
			this.clock = clockSeconds;
			this.clockTime = timeSeconds;
			this.clockZone = zoneOffsetSeconds;
			nSetTime(this.state, timeSeconds, zoneOffsetSeconds, clockSeconds);
		}
	}

	public void setMemoryLimit(final long bytes) {
		handle();
		nSetMemoryLimit(this.state, bytes);
	}

	public long getMemoryUsed() {
		handle();
		return nMemoryUsed(this.state);
	}

	public void collectGarbage() {
		nCollect(handle());
	}

	// --- chunks and calls

	/** Compiles a text chunk and pushes it as a function. {@code chunkName}: "=name" shows as name, "@file" as a file. */
	public void load(final String code, final String chunkName) {
		load(code.getBytes(StandardCharsets.UTF_8), chunkName);
	}

	public void load(final byte[] code, final String chunkName) {
		final byte[] error = nLoad(handle(), code, chunkName.getBytes(StandardCharsets.UTF_8));
		if (error != null) {
			throw new LuaSyntaxException(new String(error, StandardCharsets.UTF_8));
		}
	}

	/**
	 * Calls the function that lies below its {@code argumentCount} arguments on the stack; they are replaced by the
	 * results ({@code resultCount}, or all of them for {@link #MULTIPLE_RESULTS}).
	 */
	public void call(final int argumentCount, final int resultCount) {
		final long thread = handle();
		if (this.depth == 0) {
			this.pending = null;
		}
		this.depth++;
		final byte[] error;
		try {
			error = nCall(this.state, thread, argumentCount, resultCount, this.depth == 1);
		}
		finally {
			this.depth--;
		}
		throwError(error);
	}

	private void throwError(final byte[] error) {
		if (error != null) {
			final Throwable cause = this.pending;
			this.pending = null;
			throw new LuaException(new String(error, StandardCharsets.UTF_8), cause);
		}
	}

	/** Calls the kept function (see {@link #reference}) with one integer, for no result. */
	public void callReference(final int reference, final long argument) {
		final long thread = handle();
		if (this.depth == 0) {
			this.pending = null;
		}
		this.depth++;
		final byte[] error;
		try {
			error = nCallReference(this.state, thread, reference, argument, this.depth == 1);
		}
		finally {
			this.depth--;
		}
		throwError(error);
	}

	/** Keeps the value on top of the stack for the engine and pops it; {@link #pushReference} pushes it again. */
	public int reference() {
		checkStack(2);
		final int reference = nReference(handle());
		if (reference == NO_REFERENCE) {
			throw outOfMemory();
		}
		return reference;
	}

	private static final int NO_REFERENCE = -2;

	public void releaseReference(final int reference) {
		checkStack(2);
		nReleaseReference(handle(), reference);
	}

	public void pushReference(final int reference) {
		if (!nPushReference(handle(), reference)) {
			throw new LuaException("stack overflow");
		}
	}

	public static final int MULTIPLE_RESULTS = -1;

	/**
	 * Limits the Lua instructions one {@link #call} or {@link #resume} from Java may run (nested ones share the
	 * budget of the outer one); past it the running code gets the error "operation limit", which the script can
	 * catch but not outrun, because the budget is not renewed until the outer call ends. The limit is counted in
	 * instructions, not time, so it is the same on every machine. 0 removes it. Set it before the coroutines are
	 * created; checking it makes the interpreter slower (a few tens of percent).
	 */
	public void setOperationLimit(final long instructions) {
		handle();
		nSetOperationLimit(this.state, instructions);
	}

	// --- coroutines

	/** Pops the function on top of the stack into a new coroutine; its first resume starts the function. */
	public LuaCoroutine newCoroutine() {
		return newCoroutine(nNewCoroutine(this.state, handle()));
	}

	/** A new coroutine of the function at the index of the kept table (see {@link #reference}). */
	public LuaCoroutine newCoroutineOf(final int tableReference, final long index) {
		return newCoroutine(nNewCoroutineOf(this.state, handle(), tableReference, index));
	}

	private LuaCoroutine newCoroutine(final boolean made) {
		if (!made) {
			throw new LuaException("cannot create a coroutine (not enough memory, or no function on the stack)");
		}
		return new LuaCoroutine(this.values.getLong(0), (int) this.values.getLong(8));
	}

	/**
	 * Resumes the coroutine with the {@code argumentCount} values on top of the stack, which are taken from it. Returns
	 * how many values were pushed in their place: the ones the coroutine yielded (it is then suspended; check
	 * {@link LuaCoroutine#isFinished()}) or returned. An error in the coroutine throws a {@link LuaException} whose
	 * message has the traceback and whose cause is the Java exception that caused it, if there was one.
	 */
	public int resume(final LuaCoroutine coroutine, final int argumentCount) {
		return resume(coroutine, argumentCount, false);
	}

	/**
	 * Resumes the coroutine without a value. If it finishes, the first of its results is there for {@link #firstType}
	 * and the like, until Lua runs again, and nothing is on the stack but one that is a text or an object of Lua; what
	 * a coroutine yields is on the stack as {@link #resume(LuaCoroutine, int)} has it.
	 *
	 * @return how many values are on the stack
	 */
	public int resumeForFirstResult(final LuaCoroutine coroutine) {
		return resume(coroutine, 0, true);
	}

	/** The type of the first result of the coroutine that finished last. */
	public int firstType() {
		return this.firstResult == PASSED_INTEGER ? TYPE_NUMBER : this.firstResult;
	}

	public boolean isFirstInteger() {
		return this.firstResult == PASSED_INTEGER;
	}

	/** The first result that is an integer or a light userdata; a boolean is 1 or 0. */
	public long firstInteger() {
		return this.values.getLong(0);
	}

	/** The first result that is a number but no integer. */
	public double firstNumber() {
		return this.values.getDouble(0);
	}

	private int resume(final LuaCoroutine coroutine, final int argumentCount, final boolean takeFirst) {
		final long thread = handle();
		if (coroutine.finished || coroutine.released) {
			pop(argumentCount);
			throw new LuaException("cannot resume dead coroutine");
		}
		if (this.depth == 0) {
			this.pending = null;
		}
		this.depth++;
		final long result;
		try {
			result = nResume(this.state, thread, coroutine.thread, argumentCount, this.depth == 1, takeFirst);
		}
		finally {
			this.depth--;
		}
		final int status = (int) (result & 0xFF);
		if (status == STATUS_FINISHED) {
			coroutine.finished = true;
			if (takeFirst) {
				this.firstResult = (int) (result >> 8);
				return (this.firstResult >= TYPE_STRING) && (this.firstResult != PASSED_INTEGER) ? 1 : 0;
			}
			return (int) (result >> 8);
		}
		if (status == STATUS_YIELDED) {
			return (int) (result >> 8);
		}
		if (status == STATUS_NO_ROOM) {
			throw new LuaException("stack overflow");
		}
		coroutine.finished = true;
		final byte[] error = nCoroutineError(thread, coroutine.thread);
		final Throwable cause = this.pending;
		this.pending = null;
		throw new LuaException(new String(error, StandardCharsets.UTF_8), cause);
	}

	/** Lets the state forget the coroutine (its memory is freed by a later collection). */
	public void release(final LuaCoroutine coroutine) {
		if (!coroutine.released) {
			coroutine.released = true;
			if (this.state != 0) {
				nReleaseCoroutine(handle(), coroutine.ref);
			}
		}
	}

	/**
	 * For a {@link LuaFunction} to end with {@code return lua.yield(n)}: suspends the running coroutine, handing the
	 * {@code n} values on top of the stack to whoever resumed it; the values passed to the next resume become the
	 * results of the Java function's call. Outside a coroutine the call becomes a Lua error. Works through
	 * {@code pcall}, metamethods and iterators of the script, but not through Java frames in between.
	 */
	public int yield(final int resultCount) {
		return -2 - resultCount;
	}

	/** Compiles and runs a chunk, leaving nothing on the stack. */
	public void run(final String code, final String chunkName) {
		load(code, chunkName);
		call(0, 0);
	}

	/** The text of the value as {@code tostring} makes it. */
	public String display(final int index) {
		this.pending = null;
		return new String(nToDisplay(this.state, handle(), index), StandardCharsets.UTF_8);
	}

	// --- persistence

	/**
	 * The Lua values the value at {@code valueIndex} leads to (tables, closures, strings, and suspended coroutines,
	 * also those suspended inside a Java function) as bytes; {@link #unpersist} makes an equal value from them, in
	 * this or another state. Java functions are written as their registration id, so the other state has to
	 * register the same functions in the same order, and the functions of the standard libraries by name.
	 * {@code permanentsIndex} may be a table of object to name pairs for values that must not be written out
	 * (the other state is given the same names, with the values it wants in their place), or 0 for none.
	 * Running coroutines, userdata and the memory limit's state are not persisted.
	 */
	public byte[] persist(final int valueIndex, final int permanentsIndex) {
		return persist(valueIndex, permanentsIndex, objectCount());
	}

	/** @param objects {@link #objectCount} from before the table of the permanents was made */
	public byte[] persist(final int valueIndex, final int permanentsIndex, final long objects) {
		final long thread = handle();
		final byte[] bytes = nPersist(this.state, thread, valueIndex, permanentsIndex, objects);
		if (bytes == null) {
			throw new LuaException(new String(nTakeError(this.state), StandardCharsets.UTF_8));
		}
		return bytes;
	}

	public byte[] persist(final int valueIndex) {
		return persist(valueIndex, 0);
	}

	/**
	 * Pushes the value that {@link #persist} wrote. {@code permanentsIndex}: the table the persisting side gave, with
	 * the same keys naming the replacement values here (as object to name pairs, like on that side), or 0.
	 */
	public void unpersist(final byte[] data, final int permanentsIndex) {
		unpersist(data, permanentsIndex, objectCount());
	}

	/** @param objects {@link #objectCount} from before the table of the permanents was made */
	public void unpersist(final byte[] data, final int permanentsIndex, final long objects) {
		final long thread = handle();
		checkStack(1);
		if (!nUnpersist(this.state, thread, data, permanentsIndex, objects)) {
			throw new LuaException(new String(nTakeError(this.state), StandardCharsets.UTF_8));
		}
	}

	public void unpersist(final byte[] data) {
		unpersist(data, 0);
	}

	/**
	 * How many tables, functions and coroutines have been the key of a table. Each has a number by which tables find it, so
	 * the order of a table depends on it: {@link #persist} takes back those its own tables gave.
	 */
	public long objectCount() {
		return nObjects(handle());
	}

	/** Pushes a new table with the content of the one at the index, in the same order, and its metatable. */
	public void copyTable(final int index) {
		checkStack(3);
		if (!nCopyTable(handle(), index)) {
			throw outOfMemory();
		}
	}

	/** Each of the two tables gets what the other had, in its order; the metatables stay. */
	public void exchangeTables(final int one, final int other) {
		nExchangeTables(handle(), one, other);
	}

	/** Pushes the metatable of the value; false, and nothing pushed, if it has none. */
	public boolean getMetatable(final int index) {
		checkStack(1);
		return nGetMetatable(handle(), index);
	}

	/** Gives the value the table (or nil) on top as its metatable and pops it; all strings have one together. */
	public void setMetatable(final int index) {
		nSetMetatable(handle(), index);
	}

	// --- Java functions

	/** Pushes a function that calls {@code function}; the same function object always gets the same id. */
	public void pushFunction(final LuaFunction function) {
		Integer id = this.functionIds.get(function);
		if (id == null) {
			id = this.functions.size();
			this.functions.add(function);
			this.functionIds.put(function, id);
		}
		checkStack(1);
		if (!nPushFunction(handle(), id)) {
			throw outOfMemory();
		}
	}

	public void register(final String name, final LuaFunction function) {
		pushFunction(function);
		setGlobal(name);
	}

	// called by the native bridge
	@SuppressWarnings("unused")
	private int dispatch(final int id, final long thread, final int count, final long types) {
		final long saved = this.current;
		this.current = thread;
		this.argumentCount = count;
		this.argumentTypes = types;
		try {
			return this.functions.get(id).call(this);
		}
		catch (final Throwable t) {
			this.pending = t;
			final String text;
			if (t instanceof LuaNativeError) {
				text = new String(nWhere(thread), StandardCharsets.UTF_8) + t.getMessage();
			}
			else if (t instanceof LuaException) {
				text = t.getMessage();
			}
			else {
				text = String.valueOf(t);
			}
			if (!nCheckStack(thread, 2) || !nPushBytes(thread, text.getBytes(StandardCharsets.UTF_8))) {
				return NO_MEMORY;
			}
			return -1;
		}
		finally {
			this.current = saved;
		}
	}

	// --- the arguments of the running Java function, which came with the call. They are there until Lua code or another
	// Java function runs, or the function changes what lies there on its stack: it reads them first.

	public int argumentCount() {
		return this.argumentCount;
	}

	private int passedType(final int index) {
		return (int) (this.argumentTypes >>> ((index - 1) << 2)) & 0xF;
	}

	/** As {@link #type} for the argument with this number, counted from 1. */
	public int argumentType(final int index) {
		if (index > this.argumentCount) {
			return TYPE_NONE;
		}
		if (index > PASSED) {
			return type(index);
		}
		final int type = passedType(index);
		return type == PASSED_INTEGER ? TYPE_NUMBER : type;
	}

	public boolean isIntegerArgument(final int index) {
		return index > PASSED ? isInteger(index) : passedType(index) == PASSED_INTEGER;
	}

	/** As {@link #toInteger} for the argument. */
	public long integerArgument(final int index) {
		if ((index <= PASSED) && (passedType(index) == PASSED_INTEGER)) {
			return this.values.getLong((index - 1) << 3);
		}
		return toInteger(index);
	}

	/** As {@link #toNumber} for the argument. */
	public double numberArgument(final int index) {
		if (index <= PASSED) {
			final int type = passedType(index);
			if (type == PASSED_INTEGER) {
				// the numbers of this Lua have 32 bits, which a large integer is rounded to
				return (float) this.values.getLong((index - 1) << 3);
			}
			if (type == TYPE_NUMBER) {
				return this.values.getDouble((index - 1) << 3);
			}
		}
		return toNumber(index);
	}

	/** As {@link #toBoolean} for the argument. */
	public boolean booleanArgument(final int index) {
		if (index > this.argumentCount) {
			return false;
		}
		if (index > PASSED) {
			return toBoolean(index);
		}
		final int type = passedType(index);
		return (type != TYPE_NIL) && ((type != TYPE_BOOLEAN) || (this.values.getLong((index - 1) << 3) != 0));
	}

	/** As {@link #toLightUserdata} for the argument. */
	public long lightUserdataArgument(final int index) {
		if (index > PASSED) {
			return toLightUserdata(index);
		}
		return (index <= this.argumentCount) && (passedType(index) == TYPE_LIGHTUSERDATA)
				? this.values.getLong((index - 1) << 3) : 0;
	}

	// --- for a Java function to end with: its one result, which crosses with the return

	public int returnNil() {
		return PLAIN_RESULT + TYPE_NIL;
	}

	public int returnBoolean(final boolean value) {
		this.values.putLong(0, value ? 1 : 0);
		return PLAIN_RESULT + TYPE_BOOLEAN;
	}

	public int returnInteger(final long value) {
		this.values.putLong(0, value);
		return PLAIN_RESULT + PASSED_INTEGER;
	}

	public int returnNumber(final double value) {
		this.values.putDouble(0, value);
		return PLAIN_RESULT + TYPE_NUMBER;
	}

	public int returnLightUserdata(final long id) {
		this.values.putLong(0, id);
		return PLAIN_RESULT + TYPE_LIGHTUSERDATA;
	}

	@SuppressWarnings("unused")
	private long randomHook() {
		return this.randomSource.nextLong();
	}

	@SuppressWarnings("unused")
	private void printHook(final byte[] text) {
		final String string = new String(text, StandardCharsets.UTF_8);
		if (this.printHandler != null) {
			this.printHandler.accept(string);
		}
		else {
			System.out.print(string);
		}
	}

	@SuppressWarnings("unused")
	private void setPending(final Throwable throwable) {
		this.pending = throwable;
	}

	// --- stack

	public int getTop() {
		return nGetTop(handle());
	}

	public void setTop(final int index) {
		final int grow = index - getTop();
		if (grow > 0) {
			checkStack(grow);
		}
		nSetTop(handle(), index);
	}

	public void pop(final int count) {
		nSetTop(handle(), -count - 1);
	}

	public void pushValue(final int index) {
		checkStack(1);
		nPushValue(handle(), index);
	}

	public void remove(final int index) {
		nRemove(handle(), index);
	}

	public void checkStack(final int extra) {
		if (!nCheckStack(handle(), extra)) {
			throw new LuaException("stack overflow");
		}
	}

	private static LuaException outOfMemory() {
		return new LuaException("not enough memory");
	}

	private static int checked(final int type) {
		if (type == -2) {
			throw outOfMemory();
		}
		return type;
	}

	// --- push

	public void pushNil() {
		checkStack(1);
		nPushNil(handle());
	}

	public void pushBoolean(final boolean value) {
		checkStack(1);
		nPushBoolean(handle(), value);
	}

	public void pushInteger(final long value) {
		checkStack(1);
		nPushInteger(handle(), value);
	}

	public void pushNumber(final double value) {
		checkStack(1);
		nPushNumber(handle(), value);
	}

	public void pushString(final String value) {
		pushBytes(value.getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * Pushes a light userdata: an id that is a value of its own, equal to every other light userdata of the same id,
	 * usable as a table key and kept by {@link #persist}. The id must fit in a pointer of the platform (32 bits at
	 * least).
	 */
	public void pushLightUserdata(final long id) {
		checkStack(1);
		nPushLightUserdata(handle(), id);
	}

	/** The id of the light userdata at the index, or 0 if the value is not one. */
	public long toLightUserdata(final int index) {
		return nToLightUserdata(handle(), index);
	}

	/** Pushes the coroutine, which must not be released. */
	public void pushCoroutine(final LuaCoroutine coroutine) {
		if (coroutine.released) {
			throw new LuaException("the coroutine is released");
		}
		checkStack(1);
		nPushCoroutine(handle(), coroutine.ref);
	}

	/**
	 * The coroutine at the index as a {@link LuaCoroutine}, for one that {@link #unpersist} made; null if the value
	 * is not a coroutine. The coroutine counts as unfinished.
	 */
	public LuaCoroutine toCoroutine(final int index) {
		final long[] out = new long[2];
		if (!nToCoroutine(this.state, handle(), index, out)) {
			return null;
		}
		return new LuaCoroutine(out[0], (int) out[1]);
	}

	/** True if the coroutine is the one the running Lua code belongs to. */
	public boolean isRunning(final LuaCoroutine coroutine) {
		return this.current == coroutine.thread;
	}

	public void pushBytes(final byte[] value) {
		checkStack(1);
		if (!nPushBytes(handle(), value)) {
			throw outOfMemory();
		}
	}

	// --- read

	public int type(final int index) {
		return nType(handle(), index);
	}

	public boolean isNil(final int index) {
		return type(index) <= TYPE_NIL;
	}

	public boolean toBoolean(final int index) {
		return nToBoolean(handle(), index);
	}

	/** True for an integer subtype number (as {@code math.type(x) == "integer"}). */
	public boolean isInteger(final int index) {
		return nIsInteger(handle(), index);
	}

	/** True for a number or a string that converts to one. */
	public boolean isNumber(final int index) {
		return nIsNumber(handle(), index);
	}

	/** The integer value of a number or numeric string; 0 for other values. */
	public long toInteger(final int index) {
		return nToInteger(handle(), index);
	}

	public double toNumber(final int index) {
		return nToNumber(handle(), index);
	}

	/** The string or number at the index as text (a number is converted in place); {@code null} for other types. */
	public String toStringValue(final int index) {
		final byte[] bytes = nToBytes(handle(), index);
		return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
	}

	public byte[] toBytes(final int index) {
		return nToBytes(handle(), index);
	}

	public long rawLength(final int index) {
		return nRawLen(handle(), index);
	}

	// --- tables (raw: no metamethods)

	public void newTable() {
		checkStack(1);
		if (!nNewTable(handle())) {
			throw outOfMemory();
		}
	}

	/** Pushes {@code table[name]} of the table at the index and returns its type. */
	public int getField(final int index, final String name) {
		checkStack(1);
		return checked(nRawGetField(handle(), index, name.getBytes(StandardCharsets.UTF_8)));
	}

	/** {@code table[name] = top} for the table at the index; pops the value. */
	public void setField(final int index, final String name) {
		checkStack(1);
		if (!nRawSetField(handle(), index, name.getBytes(StandardCharsets.UTF_8))) {
			throw outOfMemory();
		}
	}

	public int getIndex(final int index, final long key) {
		checkStack(1);
		return nRawGetI(handle(), index, key);
	}

	/** {@code table[key] = top}; pops the value. */
	public void setIndex(final int index, final long key) {
		checkStack(1);
		if (!nRawSetI(handle(), index, key)) {
			throw outOfMemory();
		}
	}

	/** Replaces the key on top by {@code table[key]}; returns the type of the value. */
	public int getTable(final int index) {
		return nRawGet(handle(), index);
	}

	/** {@code table[key] = value} with the key and the value on top; pops both. */
	public void setTable(final int index) {
		checkStack(1);
		if (!nRawSet(handle(), index)) {
			throw outOfMemory();
		}
	}

	public int getGlobal(final String name) {
		checkStack(2);
		return checked(nGetGlobal(handle(), name.getBytes(StandardCharsets.UTF_8)));
	}

	/** Sets the global to the value on top and pops it. */
	public void setGlobal(final String name) {
		checkStack(2);
		if (!nSetGlobal(handle(), name.getBytes(StandardCharsets.UTF_8))) {
			throw outOfMemory();
		}
	}

	// --- native

	private static native long nNew(LuaState self, long memoryLimit);

	private static native long nMain(long state);

	private static native ByteBuffer nValues(long state);

	private static native void nClose(long state);

	private static native void nSetRandomHook(long state, boolean on);

	private static native void nSetTime(long state, long seconds, int zoneOffset, double clock);

	private static native long nMemoryUsed(long state);

	private static native void nSetMemoryLimit(long state, long limit);

	private static native void nCollect(long thread);

	private static native byte[] nLoad(long thread, byte[] code, byte[] name);

	private static native byte[] nCall(long state, long thread, int arguments, int results, boolean resetBudget);

	private static native void nSetOperationLimit(long state, long limit);

	private static native boolean nIsNumber(long thread, int index);

	private static native byte[] nWhere(long thread);

	private static native boolean nNewCoroutine(long state, long thread);

	private static native boolean nNewCoroutineOf(long state, long thread, int table, long index);

	private static native int nReference(long thread);

	private static native void nReleaseReference(long thread, int reference);

	private static native boolean nPushReference(long thread, int reference);

	private static native byte[] nCallReference(long state, long thread, int reference, long argument,
			boolean resetBudget);

	private static native void nReleaseCoroutine(long thread, int ref);

	private static native long nResume(long state, long from, long coroutine, int arguments, boolean resetBudget,
			boolean takeFirst);

	private static native byte[] nCoroutineError(long from, long coroutine);

	private static native byte[] nPersist(long state, long thread, int index, int permanents, long objects);

	private static native boolean nUnpersist(long state, long thread, byte[] data, int permanents, long objects);

	private static native long nObjects(long thread);

	private static native boolean nCopyTable(long thread, int index);

	private static native void nExchangeTables(long thread, int one, int other);

	private static native boolean nGetMetatable(long thread, int index);

	private static native void nSetMetatable(long thread, int index);

	private static native byte[] nTakeError(long state);

	private static native byte[] nToDisplay(long state, long thread, int index);

	private static native int nGetTop(long thread);

	private static native void nSetTop(long thread, int index);

	private static native boolean nCheckStack(long thread, int extra);

	private static native void nPushValue(long thread, int index);

	private static native void nRemove(long thread, int index);

	private static native void nPushNil(long thread);

	private static native void nPushBoolean(long thread, boolean value);

	private static native void nPushInteger(long thread, long value);

	private static native void nPushNumber(long thread, double value);

	private static native void nPushLightUserdata(long thread, long value);

	private static native long nToLightUserdata(long thread, int index);

	private static native void nPushCoroutine(long thread, int ref);

	private static native boolean nToCoroutine(long state, long thread, int index, long[] out);

	private static native boolean nPushBytes(long thread, byte[] value);

	private static native boolean nPushFunction(long thread, int id);

	private static native int nType(long thread, int index);

	private static native boolean nToBoolean(long thread, int index);

	private static native boolean nIsInteger(long thread, int index);

	private static native long nToInteger(long thread, int index);

	private static native double nToNumber(long thread, int index);

	private static native byte[] nToBytes(long thread, int index);

	private static native long nRawLen(long thread, int index);

	private static native boolean nNewTable(long thread);

	private static native int nRawGetField(long thread, int index, byte[] name);

	private static native boolean nRawSetField(long thread, int index, byte[] name);

	private static native int nRawGetI(long thread, int index, long key);

	private static native boolean nRawSetI(long thread, int index, long key);

	private static native int nRawGet(long thread, int index);

	private static native boolean nRawSet(long thread, int index);

	private static native int nGetGlobal(long thread, byte[] name);

	private static native boolean nSetGlobal(long thread, byte[] name);
}
