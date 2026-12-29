package com.etheller.warsmash.parsers.lua;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

import com.etheller.interpreter.ast.util.CAllocatedHandle;
import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.interpreter.ast.util.HandleReferences;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;

/**
 * The engine objects a Lua script holds. A script sees one value per object (a light userdata carrying the number
 * given here), so handles compare equal and work as table keys, as in the game. The numbers follow the order the
 * script first met the objects, which is the same on every run, and a number is never given to a second object.
 *
 * The script holds an object until the game destroys it. The number then stays with the script, which may still hold
 * it, but names no object any more: natives take it as a null handle, and GetHandleId still gives the id the object
 * had.
 *
 * A script that holds an object holds it for good, so its id is never given to another one, unless the script is
 * transpiled JASS: its variables count the handles they point at, as the interpreter's do, so the id of a destroyed
 * handle goes back to the handle table at the end of the step once nothing points at it. The next object made may
 * take it and gets a number of its own.
 */
final class LuaHandles {
	private final List<HandleJassValue> values = new ArrayList<>();
	private final Map<Object, Integer> ids = new IdentityHashMap<>();
	/**
	 * The numbers of constants the script has under a second type that has nothing to do with the first: an event's
	 * number is an event of the game, of a player and of a unit alike.
	 */
	private final Map<HandleJassType, Map<Object, Integer>> otherTypes = new IdentityHashMap<>();
	/** The handle id each released number had; 0 for a number that is held or whose object had none. */
	private int[] releasedIds = new int[256];
	/** One null handle per type stands in the list for the objects of that type that were destroyed. */
	private final Map<HandleJassType, HandleJassValue> destroyed = new IdentityHashMap<>();
	/** The number a destroyed object had, by its handle id; an entry goes stale when the id is given to another object. */
	private final Map<Integer, Released> releasedByHandleId = new HashMap<>();
	private static final int FIRST_CLEANING = 1024;
	/** How many entries the map above has when the ones of no use are looked for again. */
	private int nextCleaning = FIRST_CLEANING;
	private int live;
	private boolean reuseIds;

	/** The script counts its own references to handles (transpiled JASS), so destroyed handles give their ids back. */
	void setReuseIds(final boolean reuseIds) {
		this.reuseIds = reuseIds;
	}

	/** The number of the object, given on first use; the object is kept until the game destroys it. */
	long idOf(final HandleJassValue handle) {
		final Object javaValue = handle.getJavaValue();
		Integer id = this.ids.get(javaValue);
		if (id == null) {
			if (javaValue instanceof CHandle) {
				// A destroyed object the game still hands out (a corpse in a group) keeps the number it had.
				final int handleId = ((CHandle) javaValue).getHandleId();
				final Released before = this.releasedByHandleId.get(handleId);
				if (before != null) {
					if (before.names(javaValue)) {
						return before.number;
					}
					this.releasedByHandleId.remove(handleId);
				}
			}
			this.values.add(handle);
			this.live++;
			if (!this.reuseIds && (javaValue instanceof CAllocatedHandle)) {
				HandleReferences.keepId((CAllocatedHandle) javaValue);
			}
			id = this.values.size();
			this.ids.put(javaValue, id);
			return id;
		}
		final HandleJassType held = this.values.get(id - 1).getType();
		return held == handle.getType() ? id : idAsWell(handle, id, held);
	}

	/**
	 * The number of an object the script got as a value of another type before. The more exact type counts from then on:
	 * a unit a trigger told of as a widget is a unit to every native.
	 */
	private int idAsWell(final HandleJassValue handle, final int id, final HandleJassType held) {
		final HandleJassType type = handle.getType();
		if (held.isAssignableFrom(type)) {
			this.values.set(id - 1, handle);
			return id;
		}
		if (type.isAssignableFrom(held) || !(handle.getJavaValue() instanceof Enum)) {
			return id;
		}
		final Map<Object, Integer> ofType = this.otherTypes.computeIfAbsent(type, key -> new IdentityHashMap<>());
		Integer other = ofType.get(handle.getJavaValue());
		if (other == null) {
			this.values.add(handle);
			this.live++;
			other = this.values.size();
			ofType.put(handle.getJavaValue(), other);
		}
		return other;
	}

	/** An object the script destroyed was given to it once more: its number names it again. */
	void giveAgain(final HandleJassValue handle) {
		final Object javaValue = handle.getJavaValue();
		if (!(javaValue instanceof CHandle) || this.ids.containsKey(javaValue)) {
			return;
		}
		final int handleId = ((CHandle) javaValue).getHandleId();
		final Released before = this.releasedByHandleId.get(handleId);
		if ((before != null) && before.names(javaValue)) {
			this.releasedByHandleId.remove(handleId);
			this.releasedIds[before.number - 1] = 0;
			this.values.set(before.number - 1, handle);
			this.ids.put(javaValue, before.number);
			this.live++;
		}
	}

	/** The handle with this number, or null for none (a number whose object was destroyed has none). */
	HandleJassValue get(final long id) {
		if ((id < 1) || (id > this.values.size())) {
			return null;
		}
		final HandleJassValue handle = this.values.get((int) id - 1);
		return handle == null || handle.getJavaValue() == null ? null : handle;
	}

	/** The handle with this number, a null handle of its type once the object is destroyed; null for no such number. */
	HandleJassValue valueOf(final long id) {
		return (id >= 1) && (id <= this.values.size()) ? this.values.get((int) id - 1) : null;
	}

	/** The game object of the number, a destroyed one while the game still holds it; null for none. */
	Object objectOf(final long id) {
		if ((id < 1) || (id > this.values.size())) {
			return null;
		}
		final Object held = this.values.get((int) id - 1).getJavaValue();
		if (held != null) {
			return held;
		}
		final int handleId = releasedHandleId(id);
		final Released released = handleId > 0 ? this.releasedByHandleId.get(handleId) : null;
		return (released != null) && (released.number == id) && (released.object != null) ? released.object.get() : null;
	}

	/** The same object as a value of the type, if the type accepts it. */
	HandleJassValue as(final long id, final HandleJassType type) {
		final HandleJassValue handle = get(id);
		if ((handle == null) || type.isAssignableFrom(handle.getType())) {
			return handle;
		}
		return null;
	}

	/** True for a number that was given to an object the game has destroyed since. */
	boolean isReleased(final long id) {
		return (id >= 1) && (id <= this.values.size()) && (get(id) == null);
	}

	/** The handle id the destroyed object of the number had, 0 if unknown. */
	int releasedHandleId(final long id) {
		return (id >= 1) && (id <= this.releasedIds.length) ? this.releasedIds[(int) id - 1] : 0;
	}

	/**
	 * The game destroyed the object: the script no longer holds it. Its number stays taken.
	 *
	 * @return true if the script held the object
	 */
	boolean release(final Object javaValue) {
		return release(javaValue, object -> object instanceof CHandle ? ((CHandle) object).getHandleId() : 0);
	}

	/** @param handleIds gives the id a script reads of the object */
	boolean release(final Object javaValue, final ToIntFunction<Object> handleIds) {
		final Integer id = this.ids.remove(javaValue);
		if (id == null) {
			return false;
		}
		final HandleJassValue held = this.values.get(id - 1);
		// The type stays, so a saved game and the natives still know what the number was.
		this.values.set(id - 1, this.destroyed.computeIfAbsent(held.getType(), type -> new HandleJassValue(type, null)));
		if (id > this.releasedIds.length) {
			this.releasedIds = Arrays.copyOf(this.releasedIds, Math.max(id, this.releasedIds.length * 2));
		}
		final int handleId = handleIds.applyAsInt(javaValue);
		this.releasedIds[id - 1] = handleId;
		if (handleId > 0) {
			this.releasedByHandleId.put(handleId, new Released(id, javaValue));
			if (this.releasedByHandleId.size() >= this.nextCleaning) {
				// An object that nothing holds any more cannot be given to the script again. Which ones these are by now
				// is up to the garbage collector, but nothing can ask for them.
				this.releasedByHandleId.values().removeIf(Released::isGoneForGood);
				this.nextCleaning = Math.max(FIRST_CLEANING, this.releasedByHandleId.size() * 2);
			}
		}
		this.live--;
		return true;
	}

	/** The handles in the order of their numbers; a destroyed object's place holds a null handle of its type. */
	List<HandleJassValue> snapshot() {
		return new ArrayList<>(this.values);
	}

	/** The handle ids of the destroyed objects by number, for a save. */
	int[] snapshotReleasedIds() {
		return Arrays.copyOf(this.releasedIds, this.values.size());
	}

	/** Takes the handles of a saved game; their numbers are the positions in the list. */
	void restore(final List<HandleJassValue> saved, final int[] savedReleasedIds) {
		this.values.clear();
		this.ids.clear();
		this.otherTypes.clear();
		this.values.addAll(saved);
		this.live = 0;
		for (int i = 0; i < saved.size(); i++) {
			final Object javaValue = saved.get(i).getJavaValue();
			if (javaValue != null) {
				if (this.ids.putIfAbsent(javaValue, i + 1) != null) {
					this.otherTypes.computeIfAbsent(saved.get(i).getType(), key -> new IdentityHashMap<>())
							.put(javaValue, i + 1);
				}
				this.live++;
			}
		}
		this.releasedIds = new int[Math.max(256, saved.size())];
		this.releasedByHandleId.clear();
		if (savedReleasedIds != null) {
			System.arraycopy(savedReleasedIds, 0, this.releasedIds, 0,
					Math.min(savedReleasedIds.length, this.releasedIds.length));
			for (int i = 0; i < saved.size(); i++) {
				if (this.releasedIds[i] > 0) {
					this.releasedByHandleId.put(this.releasedIds[i], new Released(i + 1, null));
				}
			}
		}
	}

	/** After a load: the destroyed object whose id was not given back yet; the script may hold its number. */
	void notReturned(final Object javaValue) {
		final Released released = this.releasedByHandleId.get(((CHandle) javaValue).getHandleId());
		if (released != null) {
			this.releasedByHandleId.put(((CHandle) javaValue).getHandleId(), new Released(released.number, javaValue));
		}
	}

	/**
	 * A destroyed object's number; the object is not kept alive. One from a saved game is known by its id only, which a
	 * new object may have been given since: that one is not destroyed.
	 */
	private static final class Released {
		final int number;
		final WeakReference<Object> object;

		Released(final int number, final Object object) {
			this.number = number;
			this.object = object == null ? null : new WeakReference<>(object);
		}

		boolean isGoneForGood() {
			return (this.object != null) && (this.object.get() == null);
		}

		boolean names(final Object candidate) {
			return this.object == null
					? (candidate instanceof CAllocatedHandle) && ((CAllocatedHandle) candidate).isHandleReleased()
					: this.object.get() == candidate;
		}
	}

	/** The numbers given so far, destroyed objects included. */
	int size() {
		return this.values.size();
	}

	/** The held objects by handle type, the largest groups first; for the memory log. */
	String heldByType() {
		final Map<String, Integer> counts = new HashMap<>();
		for (final HandleJassValue handle : this.values) {
			if ((handle != null) && (handle.getJavaValue() != null)) {
				counts.merge(handle.getType().getName(), 1, Integer::sum);
			}
		}
		final List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
		sorted.sort((a, b) -> b.getValue() - a.getValue());
		final StringBuilder text = new StringBuilder();
		for (int i = 0; (i < sorted.size()) && (i < 6); i++) {
			text.append(i == 0 ? "" : ", ").append(sorted.get(i).getKey()).append(' ').append(sorted.get(i).getValue());
		}
		return text.toString();
	}

	/** The objects the script holds now. */
	int liveSize() {
		return this.live;
	}
}
