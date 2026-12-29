package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.etheller.warsmash.testing.AllocatedBytes;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.triggers.UnitGroup;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;

class SavedObjectGraphTest {

	enum Kind {
		FOOTMAN, KNIGHT, GRYPHON
	}

	static final class External {
		final String name;

		External(final String name) {
			this.name = name;
		}
	}

	static final class Dropped {
	}

	static final class OldBuild {
		int orderId;
	}

	static class MovedBase {
		int orderId;
	}

	static final class NewBuild extends MovedBase {
	}

	static final class OldPlaced {
		int value;
	}

	static final class NewPlaced {
		int value;
		boolean unset = true;
	}

	static final class PlacedHolder {
		Object placed;
	}

	static final class OldWidth {
		int texture;
		short[] overlay;
	}

	static final class NewWidth {
		byte texture;
		byte[] overlay;
	}

	static class OldBehavior {
		int target;
	}

	static class NewBehavior {
		int target;
		boolean throughFog;
	}

	static final class OldAnonMaker {
		static Object make(final int kept) {
			return new OldBehavior() {
				final int captured = kept;
			};
		}
	}

	static final class NewAnonMaker {
		static Object make(final int kept) {
			return new NewBehavior() {
				final int captured = kept;
			};
		}
	}

	static final class OldHolder {
		String name;
		Map<String, Integer> counts;
		int orderId;
		Map<String, Integer> shared;
	}

	static final class Part {
		final Map<String, Integer> counts = new HashMap<>();
		int orderId;
		final List<String> added = new ArrayList<>();
	}

	static final class NewHolder {
		String name;
		@SavedComponent
		final Part part = new Part();
		Map<String, Integer> shared;
	}

	static final class OldCached {
		String name;
		Map<String, Integer> cache;
		int cacheTick;
		Map<String, Integer> shared;
	}

	static final class NewCached {
		String name;
		@SavedTransient
		Map<String, Integer> cache;
		@SavedTransient
		int cacheTick;
		Map<String, Integer> shared;
	}

	static final class Mover {
		int id;
	}

	static final class Turns {
		final Map<Mover, int[]> withdrawn = new IdentityHashMap<>();
		Mover kept;
	}

	static final class Key {
		int id;

		Key(final int id) {
			this.id = id;
		}

		@Override
		public int hashCode() {
			return this.id;
		}

		@Override
		public boolean equals(final Object obj) {
			return (obj instanceof Key) && (((Key) obj).id == this.id);
		}
	}

	static class Base {
		int baseValue;
	}

	static final class Thing extends Base {
		int intValue;
		long longValue;
		float floatValue;
		double doubleValue;
		boolean booleanValue;
		char charValue;
		byte byteValue;
		short shortValue;
		Integer boxed;
		String name;
		Kind kind;
		Class<?> type;
		int[] ints;
		float[][] grid;
		Object[] mixed;
		Thing self;
		Thing other;
		List<Thing> list;
		LinkedList<String> linked;
		Map<String, Integer> hashMap;
		LinkedHashMap<String, Thing> linkedMap;
		Set<Key> keys;
		Map<Key, String> keyed;
		EnumMap<Kind, Integer> enumMap;
		EnumSet<Kind> enumSet;
		External external;
		Dropped dropped;
		Runnable lambda;
	}

	private static class Rules implements SavedObjectGraph.Rules {
		private final Map<String, Object> externals = new HashMap<>();
		private final List<String> droppedFields = new ArrayList<>();

		@Override
		public String externalName(final Object object) {
			return object instanceof External ? ((External) object).name : null;
		}

		@Override
		public boolean isInPlace(final Object object) {
			return false;
		}

		@Override
		public boolean isDropped(final Object object) {
			return object instanceof Dropped;
		}

		@Override
		public Object replace(final Object object) {
			return object;
		}

		@Override
		public Object resolveExternal(final String name) {
			return this.externals.get(name);
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
			this.droppedFields.add(field);
		}
	}

	private static Object roundTrip(final Object root, final Rules writeRules, final Rules readRules)
			throws IOException {
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(writeRules, bodies);
			writer.writeRoot(root);
		}
		final byte[] table = writer.finishTable();
		SavedObjectGraph.checkClassesMatch(table);
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			return new SavedObjectGraph.Reader(readRules, table, bodies).readRoot();
		}
	}

	private static byte[] bytes(final Object root, final Rules rules) throws IOException {
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(rules, bodies);
			writer.writeRoot(root);
		}
		final ByteArrayOutputStream all = new ByteArrayOutputStream();
		all.write(writer.finishTable());
		all.write(bodyBytes.toByteArray());
		return all.toByteArray();
	}

	/** The table of written objects grows several times on the way, and starts at its full size the second time. */
	@Test
	public void manyObjectsKeepTheirIdentityAndTheirBytes() throws IOException {
		final List<Object> root = new ArrayList<>();
		for (int i = 0; i < 120_000; i++) {
			final External[] pair = new External[0];
			root.add(pair);
			if ((i % 3) == 0) {
				root.add(root.get(i / 2));
			}
		}
		final byte[] first = bytes(root, new Rules());
		assertArrayEquals(first, bytes(root, new Rules()));
		final List<?> read = (List<?>) roundTrip(root, new Rules(), new Rules());
		assertEquals(root.size(), read.size());
		final Map<Object, Object> readOf = new IdentityHashMap<>();
		final Map<Object, Object> writtenOf = new IdentityHashMap<>();
		for (int i = 0; i < root.size(); i++) {
			final Object known = readOf.putIfAbsent(root.get(i), read.get(i));
			assertTrue((known == null) || (known == read.get(i)));
			final Object written = writtenOf.putIfAbsent(read.get(i), root.get(i));
			assertTrue((written == null) || (written == root.get(i)));
		}
	}

	/** The units a group was given since it was last read find their places after a load as they would have before. */
	@Test
	public void aUnitGroupSavedBeforeItIsReadComesBackInOrder() throws IOException {
		final UnitGroup group = new UnitGroup(1);
		for (final int slot : new int[] { 4, 9, 2, 7, 12, 1, 3, 11, 8, 5, 6, 10 }) {
			final CUnit unit = TestObjects.allocate(CUnit.class);
			unit.setSlot(slot);
			group.add(unit);
			if (slot == 9) {
				assertEquals(2, group.size());
			}
		}
		final List<Integer> read = new ArrayList<>();
		for (final CUnit unit : (UnitGroup) roundTrip(group, new Rules(), new Rules())) {
			read.add(unit.getSlot());
		}
		assertEquals(Arrays.asList(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12), read);
	}

	@Test
	public void aUnitGroupOfAFewUnitsSavedBeforeItIsReadComesBackInOrder() throws IOException {
		for (final int count : new int[] { 1, 3, 8 }) {
			final UnitGroup group = new UnitGroup(1);
			final List<Integer> slots = new ArrayList<>();
			for (int i = 0; i < count; i++) {
				final CUnit unit = TestObjects.allocate(CUnit.class);
				unit.setSlot((i * 5) % 8);
				slots.add(unit.getSlot());
				group.add(unit);
			}
			Collections.sort(slots);
			assertEquals(slots, slots((UnitGroup) roundTrip(group, new Rules(), new Rules())));
			assertEquals(slots, slots(group));
		}
	}

	/** A hero goes in front of what is there, so the units of a group must not be put in their places a second time. */
	@Test
	public void heroesOfAUnitGroupKeepTheirOrder() throws IOException {
		final CUnitType paladin = heroType(true);
		final CUnitType archmage = heroType(true);
		final CUnitType footman = heroType(false);
		for (final CUnitType second : new CUnitType[] { paladin, archmage }) {
			for (final boolean read : new boolean[] { false, true }) {
				final UnitGroup group = new UnitGroup(1);
				group.add(unit(footman, 5));
				group.add(unit(paladin, 1));
				group.add(unit(second, 2));
				group.add(unit(footman, 3));
				if (read) {
					assertEquals(4, group.size());
				}
				final UnitGroup loaded = (UnitGroup) roundTrip(group, new Rules(), new Rules());
				assertEquals(Arrays.asList(2, 1, 3, 5), slots(group));
				assertEquals(Arrays.asList(2, 1, 3, 5), slots(loaded));
				// and what comes later finds its place
				loaded.add(unit(loaded.get(2).getUnitType(), 4));
				assertEquals(Arrays.asList(2, 1, 3, 4, 5), slots(loaded));
				assertTrue(loaded.contains(loaded.get(4)));
			}
		}
	}

	private static CUnitType heroType(final boolean hero) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "hero", hero);
		return type;
	}

	private static CUnit unit(final CUnitType type, final int slot) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		unit.setSlot(slot);
		return unit;
	}

	private static List<Integer> slots(final UnitGroup group) {
		final List<Integer> slots = new ArrayList<>();
		for (final CUnit unit : group) {
			slots.add(unit.getSlot());
		}
		return slots;
	}

	private static Thing sample(final External external) {
		final Thing thing = new Thing();
		thing.baseValue = -7;
		thing.intValue = 42;
		thing.longValue = Long.MIN_VALUE + 3;
		thing.floatValue = 0.1f;
		thing.doubleValue = Math.PI;
		thing.booleanValue = true;
		thing.charValue = 'Ž';
		thing.byteValue = -128;
		thing.shortValue = 31000;
		thing.boxed = 1234567;
		thing.name = "Arthas ąčęėįšųūž";
		thing.kind = Kind.KNIGHT;
		thing.type = Thing.class;
		thing.ints = new int[] { 3, 1, 4, 1, 5 };
		thing.grid = new float[][] { { 1.5f, -2f }, { Float.NaN } };
		final Thing other = new Thing();
		other.name = "other";
		other.other = thing;
		thing.self = thing;
		thing.other = other;
		thing.mixed = new Object[] { "text", 7, other, null, Kind.GRYPHON };
		thing.list = new ArrayList<>(Arrays.asList(other, thing, other));
		thing.linked = new LinkedList<>(Arrays.asList("c", "a", "b"));
		thing.hashMap = new HashMap<>();
		for (int i = 0; i < 50; i++) {
			thing.hashMap.put("key" + i, i * i);
		}
		thing.linkedMap = new LinkedHashMap<>();
		thing.linkedMap.put("z", other);
		thing.linkedMap.put("a", thing);
		thing.linkedMap.put("m", null);
		thing.keys = new HashSet<>(Arrays.asList(new Key(5), new Key(17), new Key(2)));
		thing.keyed = new HashMap<>();
		thing.keyed.put(new Key(9), "nine");
		thing.enumMap = new EnumMap<>(Kind.class);
		thing.enumMap.put(Kind.GRYPHON, 3);
		thing.enumMap.put(Kind.FOOTMAN, 1);
		thing.enumSet = EnumSet.of(Kind.FOOTMAN, Kind.GRYPHON);
		thing.external = external;
		thing.dropped = new Dropped();
		thing.lambda = () -> {
		};
		return thing;
	}

	@Test
	void roundTripKeepsFieldsAndSharedReferences() throws IOException {
		final External savedExternal = new External("player0");
		final External loadedExternal = new External("player0");
		final Thing thing = sample(savedExternal);
		final Rules writeRules = new Rules();
		final Rules readRules = new Rules();
		readRules.externals.put("player0", loadedExternal);

		final Thing loaded = (Thing) roundTrip(thing, writeRules, readRules);

		assertNotSame(thing, loaded);
		assertEquals(-7, loaded.baseValue);
		assertEquals(42, loaded.intValue);
		assertEquals(Long.MIN_VALUE + 3, loaded.longValue);
		assertEquals(Float.floatToIntBits(0.1f), Float.floatToIntBits(loaded.floatValue));
		assertEquals(Double.doubleToLongBits(Math.PI), Double.doubleToLongBits(loaded.doubleValue));
		assertTrue(loaded.booleanValue);
		assertEquals('Ž', loaded.charValue);
		assertEquals(-128, loaded.byteValue);
		assertEquals(31000, loaded.shortValue);
		assertEquals(Integer.valueOf(1234567), loaded.boxed);
		assertEquals(thing.name, loaded.name);
		assertSame(Kind.KNIGHT, loaded.kind);
		assertSame(Thing.class, loaded.type);
		assertArrayEquals(thing.ints, loaded.ints);
		assertEquals(2, loaded.grid.length);
		assertArrayEquals(thing.grid[0], loaded.grid[0]);
		assertTrue(Float.isNaN(loaded.grid[1][0]));

		// an object referenced from several places comes back as one object
		assertSame(loaded, loaded.self);
		assertSame(loaded, loaded.other.other);
		assertEquals("other", loaded.other.name);
		assertSame(loaded.other, loaded.mixed[2]);
		assertEquals("text", loaded.mixed[0]);
		assertEquals(7, loaded.mixed[1]);
		assertNull(loaded.mixed[3]);
		assertSame(Kind.GRYPHON, loaded.mixed[4]);
		assertEquals(3, loaded.list.size());
		assertSame(loaded.other, loaded.list.get(0));
		assertSame(loaded, loaded.list.get(1));
		assertSame(loaded.other, loaded.list.get(2));

		assertEquals(Arrays.asList("c", "a", "b"), loaded.linked);
		assertEquals(thing.hashMap, loaded.hashMap);
		assertEquals(Arrays.asList("z", "a", "m"), new ArrayList<>(loaded.linkedMap.keySet()));
		assertSame(loaded.other, loaded.linkedMap.get("z"));
		assertSame(loaded, loaded.linkedMap.get("a"));
		assertTrue(loaded.linkedMap.containsKey("m"));
		assertEquals(thing.keys, loaded.keys);
		assertTrue(loaded.keys.contains(new Key(17)));
		assertEquals("nine", loaded.keyed.get(new Key(9)));
		assertEquals(thing.enumMap, loaded.enumMap);
		assertEquals(Arrays.asList(Kind.FOOTMAN, Kind.GRYPHON), new ArrayList<>(loaded.enumMap.keySet()));
		assertEquals(thing.enumSet, loaded.enumSet);

		// objects the rules name are the loading game's own
		assertSame(loadedExternal, loaded.external);
		// dropped and unstorable references are left out and reported
		assertNull(loaded.dropped);
		assertNull(loaded.lambda);
		assertTrue(writeRules.droppedFields.contains("dropped"));
		assertTrue(writeRules.droppedFields.contains("lambda"));
	}

	@Test
	void aFieldMovedUpIntoASuperclassKeepsItsValue() throws IOException {
		final OldBuild old = new OldBuild();
		old.orderId = 7;
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(new Rules(), bodies);
			writer.writeRoot(old);
		}
		// The save of an engine where the field was still declared by the class itself.
		final String table = new String(writer.finishTable(), StandardCharsets.ISO_8859_1).replace("$OldBuild",
				"$NewBuild");
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			final Object loaded = new SavedObjectGraph.Reader(new Rules(), table.getBytes(StandardCharsets.ISO_8859_1),
					bodies).readRoot();
			assertEquals(7, ((NewBuild) loaded).orderId);
		}
	}

	private static byte[][] savedAs(final Object old, final String... renames) throws IOException {
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(new Rules(), bodies);
			writer.writeRoot(old);
		}
		String table = new String(writer.finishTable(), StandardCharsets.ISO_8859_1);
		for (int i = 0; i < renames.length; i += 2) {
			table = table.replace(renames[i], renames[i + 1]);
		}
		return new byte[][] { table.getBytes(StandardCharsets.ISO_8859_1), bodyBytes.toByteArray() };
	}

	private static Object readSaved(final byte[][] saved) throws IOException {
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(saved[1]))) {
			return new SavedObjectGraph.Reader(new Rules(), saved[0], bodies).readRoot();
		}
	}

	/** Which of its constructors a class names first is up to the machine. */
	static final class CopyingList extends ArrayList<String> {
		CopyingList(final int size, final List<String> from) {
			this(size);
			addAll(from.subList(0, from.size()));
		}

		CopyingList(final int size) {
			super(size);
		}
	}

	@Test
	void aListThatCanAlsoBeMadeFromAnotherOneComesBack() throws IOException {
		final CopyingList list = new CopyingList(2, java.util.Arrays.asList("a", "b"));
		assertEquals(list, roundTrip(list, new Rules(), new Rules()));
	}

	@Test
	void wholeNumbersStoredNarrowerKeepTheirValues() throws IOException {
		final OldWidth old = new OldWidth();
		old.texture = 12;
		old.overlay = new short[] { 0, 3, 127, -2 };
		// The save of an engine that still kept these as an int and a short array.
		final byte[][] saved = savedAs(old, "$OldWidth", "$NewWidth");
		SavedObjectGraph.checkClassesMatch(saved[0]);
		final NewWidth loaded = (NewWidth) readSaved(saved);
		assertEquals(12, loaded.texture);
		assertArrayEquals(new byte[] { 0, 3, 127, -2 }, loaded.overlay);

		old.texture = 300;
		assertThrows(IOException.class, () -> readSaved(savedAs(old, "$OldWidth", "$NewWidth")));
	}

	@Test
	void anInPlaceObjectWhoseSaveLacksAFieldIsReported() throws IOException {
		final PlacedHolder holder = new PlacedHolder();
		final OldPlaced old = new OldPlaced();
		old.value = 9;
		holder.placed = old;
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(new PlacedRules(null), bodies);
			writer.writeRoot(holder);
		}
		final String table = new String(writer.finishTable(), StandardCharsets.ISO_8859_1).replace("$OldPlaced",
				"$NewPlaced");
		final NewPlaced existing = new NewPlaced();
		final PlacedRules readRules = new PlacedRules(existing);
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			final PlacedHolder loaded = (PlacedHolder) new SavedObjectGraph.Reader(readRules,
					table.getBytes(StandardCharsets.ISO_8859_1), bodies).readRoot();
			assertSame(existing, loaded.placed);
		}
		assertEquals(9, existing.value);
		assertEquals(new HashSet<>(Arrays.asList("unset")), readRules.missing.get(existing));
	}

	private static final class PlacedRules extends Rules {
		private final Object existing;
		private final Map<Object, Set<String>> missing = new IdentityHashMap<>();

		PlacedRules(final Object existing) {
			this.existing = existing;
		}

		@Override
		public String externalName(final Object object) {
			return (object instanceof OldPlaced) || (object instanceof NewPlaced) ? "placed" : null;
		}

		@Override
		public boolean isInPlace(final Object object) {
			return (object instanceof OldPlaced) || (object instanceof NewPlaced);
		}

		@Override
		public Object resolveExternal(final String name) {
			return this.existing;
		}

		@Override
		public void inPlaceFieldsMissing(final Object object, final Set<String> fieldNames) {
			this.missing.put(object, new HashSet<>(fieldNames));
		}
	}

	@Test
	void anAnonymousClassLoadsWhenOnlyItsSuperclassGainedAField() throws IOException {
		final byte[][] saved = savedAs(OldAnonMaker.make(5), "$OldAnonMaker", "$NewAnonMaker", "$OldBehavior",
				"$NewBehavior");
		SavedObjectGraph.checkClassesMatch(saved[0]);
		final NewBehavior loaded = (NewBehavior) readSaved(saved);
		assertEquals(NewAnonMaker.make(0).getClass(), loaded.getClass());
		assertEquals(false, loaded.throughFog);
	}

	@Test
	void fieldsSplitOffIntoAComponentKeepTheirValues() throws IOException {
		final OldHolder old = new OldHolder();
		old.name = "Thrall";
		old.counts = new HashMap<>();
		old.counts.put("STACK", 3);
		old.orderId = 7;
		old.shared = old.counts;
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(new Rules(), bodies);
			writer.writeRoot(old);
		}
		// The save of an engine where the part's fields were still the holder's own.
		final byte[] table = new String(writer.finishTable(), StandardCharsets.ISO_8859_1)
				.replace("$OldHolder", "$NewHolder").getBytes(StandardCharsets.ISO_8859_1);
		SavedObjectGraph.checkClassesMatch(table);
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			final NewHolder loaded = (NewHolder) new SavedObjectGraph.Reader(new Rules(), table, bodies).readRoot();
			assertEquals("Thrall", loaded.name);
			assertEquals(7, loaded.part.orderId);
			assertEquals(Integer.valueOf(3), loaded.part.counts.get("STACK"));
			assertSame(loaded.shared, loaded.part.counts);
			assertTrue(loaded.part.added.isEmpty());
		}

		final NewHolder current = new NewHolder();
		current.part.orderId = 9;
		current.part.counts.put("aura", 2);
		final NewHolder reloaded = (NewHolder) roundTrip(current, new Rules(), new Rules());
		assertNotSame(current.part, reloaded.part);
		assertEquals(9, reloaded.part.orderId);
		assertEquals(Integer.valueOf(2), reloaded.part.counts.get("aura"));
	}

	@Test
	void aFieldThatBecameATransientCacheIsReadAndLeftOutOfOldSaves() throws IOException {
		final OldCached old = new OldCached();
		old.name = "Jaina";
		old.cache = new HashMap<>();
		old.cache.put("footman", 4);
		old.cacheTick = 90;
		old.shared = old.cache;
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(new Rules(), bodies);
			writer.writeRoot(old);
		}
		// The save of an engine that still stored the cache.
		final byte[] table = new String(writer.finishTable(), StandardCharsets.ISO_8859_1)
				.replace("$OldCached", "$NewCached").getBytes(StandardCharsets.ISO_8859_1);
		SavedObjectGraph.checkClassesMatch(table);
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			final NewCached loaded = (NewCached) new SavedObjectGraph.Reader(new Rules(), table, bodies).readRoot();
			assertEquals("Jaina", loaded.name);
			assertNull(loaded.cache);
			assertEquals(0, loaded.cacheTick);
			assertEquals(Integer.valueOf(4), loaded.shared.get("footman"));
		}

		final NewCached current = new NewCached();
		current.name = "Uther";
		current.cache = new HashMap<>();
		current.cacheTick = 5;
		final NewCached reloaded = (NewCached) roundTrip(current, new Rules(), new Rules());
		assertEquals("Uther", reloaded.name);
		assertNull(reloaded.cache);
		assertEquals(0, reloaded.cacheTick);
	}

	@Test
	void identityMapsWithPlainKeysAreStored() throws IOException {
		final Turns turns = new Turns();
		turns.kept = new Mover();
		turns.kept.id = 4;
		turns.withdrawn.put(turns.kept, new int[] { 7, 2 });
		final Turns loaded = (Turns) roundTrip(turns, new Rules(), new Rules());
		assertTrue(loaded.withdrawn instanceof IdentityHashMap);
		assertEquals(4, loaded.kept.id);
		assertArrayEquals(new int[] { 7, 2 }, loaded.withdrawn.get(loaded.kept));
	}

	@Test
	void numberedJassClassesFollowTheFormatOfTheSave() {
		final String environment = "com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment$";
		final String observer = "com.etheller.warsmash.parsers.jass.PlayerNatives$ObserverTimer";
		assertEquals("com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerExpireTriggerEvent",
				SavedObjectGraph.classNameInFormat(environment + "8", 2));
		assertEquals(observer, SavedObjectGraph.classNameInFormat(environment + "9", 2));
		assertEquals(observer, SavedObjectGraph.classNameInFormat(environment + "8", 4));
		assertEquals(observer, SavedObjectGraph.classNameInFormat(environment + "8", 6));
		assertEquals("com.etheller.warsmash.parsers.jass.TriggerNatives$TickEventRegistration",
				SavedObjectGraph.classNameInFormat(environment + "14", 2));
		assertEquals("com.etheller.warsmash.parsers.jass.TriggerNatives$UnitTickEventRegistration",
				SavedObjectGraph.classNameInFormat(environment + "14", 6));
		assertEquals(environment + "9", SavedObjectGraph.classNameInFormat(environment + "9", 6));
	}

	@Test
	void savingTheLoadedGraphGivesTheSameBytes() throws IOException {
		final Rules rules = new Rules();
		final External external = new External("player0");
		rules.externals.put("player0", external);
		final Thing thing = sample(external);
		thing.lambda = null;
		thing.dropped = null;
		final Thing loaded = (Thing) roundTrip(thing, rules, rules);
		assertArrayEquals(bytes(thing, rules), bytes(loaded, rules));
	}

	private static byte[] bytesThrough(final Object root, final Rules rules, final boolean fast) throws IOException {
		final SavedObjectGraph.Bytes bodyBytes = new SavedObjectGraph.Bytes(16);
		final SavedObjectGraph.Writer writer;
		final java.io.DataOutput bodies = fast ? new SavedObjectGraph.BytesData(bodyBytes)
				: new DataOutputStream(bodyBytes);
		writer = new SavedObjectGraph.Writer(rules, bodies);
		writer.writeRoot(root);
		if (bodies instanceof DataOutputStream) {
			((DataOutputStream) bodies).flush();
		}
		final ByteArrayOutputStream all = new ByteArrayOutputStream();
		all.write(writer.finishTable());
		all.write(bodyBytes.toByteArray());
		return all.toByteArray();
	}

	@Test
	void fastBodyStreamWritesTheBytesOfDataOutputStream() throws IOException {
		final ByteArrayOutputStream plain = new ByteArrayOutputStream();
		final SavedObjectGraph.Bytes fast = new SavedObjectGraph.Bytes(1);
		try (DataOutputStream a = new DataOutputStream(plain)) {
			final SavedObjectGraph.BytesData b = new SavedObjectGraph.BytesData(fast);
			for (final java.io.DataOutput out : new java.io.DataOutput[] { a, b }) {
				out.writeInt(0x01020304);
				out.writeInt(-2);
				out.writeLong(0x0102030405060708L);
				out.writeLong(Long.MIN_VALUE + 5);
				out.writeFloat(1.5f);
				out.writeFloat(Float.NaN);
				out.writeDouble(-3.25);
				out.writeShort(-3);
				out.writeShort(0x12345);
				out.writeChar('x');
				out.writeByte(200);
				out.writeBoolean(true);
				out.writeBoolean(false);
				out.writeUTF("abc");
				out.write(new byte[] { 1, 2, 3 });
			}
			a.flush();
		}
		assertArrayEquals(plain.toByteArray(), fast.toByteArray());
	}

	@Test
	void chunkedBytesKeepEveryByteAcrossChunkEnds() throws IOException {
		final ByteArrayOutputStream plain = new ByteArrayOutputStream();
		final SavedObjectGraph.Bytes chunked = new SavedObjectGraph.Bytes(1);
		final java.util.Random random = new java.util.Random(7);
		try (DataOutputStream a = new DataOutputStream(plain)) {
			final SavedObjectGraph.BytesData b = new SavedObjectGraph.BytesData(chunked);
			for (int i = 0; i < 20000; i++) {
				final int kind = random.nextInt(5);
				final int value = random.nextInt();
				for (final java.io.DataOutput out : new java.io.DataOutput[] { a, b }) {
					switch (kind) {
					case 0:
						out.writeInt(value);
						break;
					case 1:
						out.writeShort(value);
						break;
					case 2:
						out.writeByte(value);
						break;
					case 3:
						out.writeLong(((long) value << 32) | (value & 0xFFFFFFFFL));
						break;
					default:
						out.write(new byte[(value & 0x7FFFFFFF) % 3000]);
						break;
					}
				}
			}
			a.flush();
		}
		assertArrayEquals(plain.toByteArray(), chunked.toByteArray());
		assertEquals(plain.size(), chunked.size());
		final ByteArrayOutputStream copied = new ByteArrayOutputStream();
		chunked.writeTo(copied);
		assertArrayEquals(plain.toByteArray(), copied.toByteArray());
	}

	@Test
	void takenBytesFollowTheOnesBeforeAndReleaseWhileWritten() throws IOException {
		final java.util.Random random = new java.util.Random(11);
		final byte[] first = new byte[70000];
		final byte[] second = new byte[1500000];
		final byte[] third = new byte[123];
		random.nextBytes(first);
		random.nextBytes(second);
		random.nextBytes(third);
		final SavedObjectGraph.Bytes head = new SavedObjectGraph.Bytes(16);
		head.write(first, 0, first.length);
		final SavedObjectGraph.Bytes other = new SavedObjectGraph.Bytes(1);
		other.write(second, 0, second.length);
		head.take(other);
		assertEquals(0, other.size());
		head.write(third, 0, third.length);
		final ByteArrayOutputStream expected = new ByteArrayOutputStream();
		expected.write(first);
		expected.write(second);
		expected.write(third);
		assertEquals(expected.size(), head.size());
		assertArrayEquals(expected.toByteArray(), head.toByteArray());
		final ByteArrayOutputStream written = new ByteArrayOutputStream();
		head.writeToAndRelease(written);
		assertArrayEquals(expected.toByteArray(), written.toByteArray());
		assertEquals(0, head.size());
	}

	@Test
	void bytesCompressedWhileWrittenUnzipToTheBytesWritten() throws IOException {
		final java.util.Random random = new java.util.Random(5);
		final ByteArrayOutputStream plain = new ByteArrayOutputStream();
		final SavedObjectGraph.Bytes streamed = new SavedObjectGraph.Bytes(1 << 18);
		final SavedObjectGraph.GzipPipe pipe = new SavedObjectGraph.GzipPipe();
		try {
			streamed.streamTo(pipe);
			final SavedObjectGraph.BytesData b = new SavedObjectGraph.BytesData(streamed);
			try (DataOutputStream a = new DataOutputStream(plain)) {
				for (int i = 0; i < 400000; i++) {
					final int value = random.nextInt(1000);
					a.writeInt(value);
					b.writeInt(value);
					if ((i % 1000) == 0) {
						final byte[] bytes = new byte[random.nextInt(5000)];
						random.nextBytes(bytes);
						a.write(bytes);
						b.write(bytes);
					}
				}
			}
			streamed.finishStream();
			assertEquals(plain.size(), streamed.size());
			final byte[] unzipped = new java.util.zip.GZIPInputStream(
					new ByteArrayInputStream(pipe.finish().toByteArray())).readAllBytes();
			assertArrayEquals(plain.toByteArray(), unzipped);
		}
		finally {
			pipe.abort();
		}
	}

	@Test
	void abortedCompressionStopsItsThread() throws IOException, InterruptedException {
		final SavedObjectGraph.Bytes streamed = new SavedObjectGraph.Bytes(1 << 18);
		final SavedObjectGraph.GzipPipe pipe = new SavedObjectGraph.GzipPipe();
		streamed.streamTo(pipe);
		streamed.write(new byte[1 << 20], 0, 1 << 20);
		pipe.abort();
		for (final Thread thread : Thread.getAllStackTraces().keySet()) {
			if (thread.getName().equals("Save compression")) {
				thread.join(5000);
				assertTrue(!thread.isAlive());
			}
		}
	}

	@Test
	void aClassIsAskedOnceWhetherItsObjectsAreReplacedOrDropped() throws IOException {
		final int[] asked = new int[4];
		final Rules rules = new Rules() {
			@Override
			public boolean mayReplace(final Class<?> type) {
				asked[0] += type == int[].class ? 1 : 0;
				return false;
			}

			@Override
			public boolean mayDrop(final Class<?> type) {
				asked[1] += type == int[].class ? 1 : 0;
				return false;
			}

			@Override
			public Object replace(final Object object) {
				asked[2]++;
				return super.replace(object);
			}

			@Override
			public boolean isDropped(final Object object) {
				asked[3]++;
				return super.isDropped(object);
			}
		};
		final Object[] many = new Object[500];
		for (int i = 0; i < many.length; i++) {
			many[i] = new int[] { i };
		}
		new SavedObjectGraph.Writer(rules, new DataOutputStream(new ByteArrayOutputStream())).writeRoot(many);
		assertArrayEquals(new int[] { 1, 1, 0, 0 }, asked);
	}

	@Test
	void wholeArraysAreWrittenAsTheirSingleValuesAcrossTheEndsOfChunks() throws IOException {
		final java.util.Random random = new java.util.Random(9);
		final ByteArrayOutputStream plain = new ByteArrayOutputStream();
		final DataOutputStream expected = new DataOutputStream(plain);
		final SavedObjectGraph.Bytes bytes = new SavedObjectGraph.Bytes(64);
		final SavedObjectGraph.BytesData written = new SavedObjectGraph.BytesData(bytes);
		for (int round = 0; round < 60; round++) {
			final int[] ints = random.ints(random.nextInt(3000)).toArray();
			final float[] floats = new float[random.nextInt(3000)];
			for (int i = 0; i < floats.length; i++) {
				floats[i] = Float.intBitsToFloat(random.nextInt());
			}
			for (final int value : ints) {
				expected.writeInt(value);
			}
			expected.writeByte(round);
			for (final float value : floats) {
				expected.writeFloat(value);
			}
			written.writeInts(ints);
			written.writeByte(round);
			written.writeFloats(floats);
		}
		assertEquals(plain.size(), bytes.size());
		assertArrayEquals(plain.toByteArray(), bytes.toByteArray());
	}

	@Test
	void tableInChunksIsTheTableInOneArray() throws IOException {
		final External external = new External("player0");
		final Thing thing = sample(external);
		final Rules rules = new Rules();
		final SavedObjectGraph.Writer first = new SavedObjectGraph.Writer(rules,
				new DataOutputStream(new ByteArrayOutputStream()));
		first.writeRoot(thing);
		final SavedObjectGraph.Writer second = new SavedObjectGraph.Writer(rules,
				new DataOutputStream(new ByteArrayOutputStream()));
		second.writeRoot(thing);
		assertArrayEquals(first.finishTable(), second.finishTableBytes().toByteArray());
	}

	@Test
	void savedBytesDoNotDependOnTheBodyStream() throws IOException {
		final External external = new External("player0");
		final Thing thing = sample(external);
		final Rules rules = new Rules();
		final byte[] plain = bytesThrough(thing, rules, false);
		final byte[] fast = bytesThrough(thing, new Rules(), true);
		assertArrayEquals(plain, fast);
		// To compare with an older build: run with -Dsavedgraph.golden=<hex sha-256 printed by that build>.
		final String hash = sha256(fast);
		System.out.println("savedgraph sample sha256 " + hash);
		final String golden = System.getProperty("savedgraph.golden");
		if (golden != null) {
			assertEquals(golden, hash);
		}
	}

	private static String sha256(final byte[] data) {
		try {
			final byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(data);
			final StringBuilder hex = new StringBuilder();
			for (final byte b : digest) {
				hex.append(String.format("%02x", b));
			}
			return hex.toString();
		}
		catch (final java.security.NoSuchAlgorithmException exc) {
			throw new IllegalStateException(exc);
		}
	}

	/** A count that a file with right checksums gives, which its bytes cannot hold. */
	@Test
	void aCountTheBodiesCannotHoldIsNotAllocated() throws IOException {
		for (final Object root : new Object[] { new int[] { 1, 2, 3 }, new HashSet<>(Arrays.asList("a", "b", "c")) }) {
			final ByteArrayOutputStream bodies = new ByteArrayOutputStream();
			final byte[] table;
			try (DataOutputStream out = new DataOutputStream(bodies)) {
				final SavedObjectGraph.Writer writer = new SavedObjectGraph.Writer(new Rules(), out);
				writer.writeRoot(root);
				table = writer.finishTable();
			}
			final byte[] objects = bodies.toByteArray();
			final byte[] counted = root instanceof int[] ? table : objects;
			boolean forged = false;
			for (int i = 0; (i <= (counted.length - 4)) && !forged; i++) {
				// the length is the last of the table, and the count the first of the bodies after the root's number
				final int at = root instanceof int[] ? counted.length - 4 - i : i;
				if ((counted[at] == 0) && (counted[at + 1] == 0) && (counted[at + 2] == 0) && (counted[at + 3] == 3)) {
					counted[at] = 3;
					forged = true;
				}
			}
			assertTrue(forged);
			final long bytes = AllocatedBytes.perRun(() -> assertThrows(IOException.class, () -> SavedObjectGraph.Reader
					.incremental(new Rules(), new SavedObjectGraph.Table(table, 11), new ByteArrayInputStream(objects),
							objects.length)
					.advance(Long.MAX_VALUE)));
			assertTrue(bytes < 1_000_000L, bytes + " bytes");
		}
	}
}
