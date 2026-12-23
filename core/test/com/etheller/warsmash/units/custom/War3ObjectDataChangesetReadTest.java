package com.etheller.warsmash.units.custom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.google.common.io.LittleEndianDataInputStream;

/** Object editor files (war3map.w3u and the like) as the game reads them, also when tools leave junk in them. */
class War3ObjectDataChangesetReadTest {
	private static final byte[] NONE = { 0, 0, 0, 0 };
	private static final byte[] FF = { -1, -1, -1, -1 };
	private static final byte[] CONTROL = { 1, 0x7F, (byte) 0x80, 0x1F };

	private static final class Writer {
		private final ByteArrayOutputStream out = new ByteArrayOutputStream();

		Writer i(final int value) {
			final byte[] bytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array();
			this.out.write(bytes, 0, 4);
			return this;
		}

		Writer id(final String id) {
			return bytes(id.getBytes(StandardCharsets.US_ASCII));
		}

		Writer bytes(final byte[] bytes) {
			this.out.write(bytes, 0, bytes.length);
			return this;
		}

		Writer string(final String value) {
			bytes(value.getBytes(StandardCharsets.UTF_8));
			this.out.write(0);
			return this;
		}

		Writer intChange(final String field, final int value, final byte[] extra) {
			return id(field).i(0).i(value).bytes(extra);
		}

		Writer stringChange(final String field, final String value, final byte[] extra) {
			return id(field).i(3).string(value).bytes(extra);
		}

		byte[] build() {
			return this.out.toByteArray();
		}
	}

	private static War3ObjectDataChangeset load(final byte[] file) throws Exception {
		final War3ObjectDataChangeset changeset = new War3ObjectDataChangeset('u');
		changeset.load(new LittleEndianDataInputStream(new ByteArrayInputStream(file)), null, false);
		return changeset;
	}

	private static Change change(final ObjectMap map, final String object, final String field) {
		return map.get(War3ID.fromString(object)).getChanges().get(War3ID.fromString(field)).get(0);
	}

	/** Protector tools write FF FF FF FF (or other bytes) as the id that closes each change; 1.29 reads past it. */
	@Test
	void theIdClosingAChangeIsNotLookedAt() throws Exception {
		final byte[] file = new Writer().i(2) //
				.i(1).id("hfoo").bytes(NONE).i(2) //
				.stringChange("unam", "Probe Footman", FF).intChange("uhpm", 321, FF) //
				.i(2) //
				.id("hfoo").id("h000").i(2).stringChange("unam", "Probe A", FF).intChange("uhpm", 456, CONTROL) //
				.id("hfoo").id("h001").i(2).stringChange("unam", "Probe B", NONE).intChange("uhpm", 789, NONE) //
				.build();
		final War3ObjectDataChangeset changeset = load(file);
		assertEquals("Probe Footman", change(changeset.getOriginal(), "hfoo", "unam").getStrval());
		assertEquals(321, change(changeset.getOriginal(), "hfoo", "uhpm").getLongval());
		assertEquals("Probe A", change(changeset.getCustom(), "h000", "unam").getStrval());
		assertEquals(456, change(changeset.getCustom(), "h000", "uhpm").getLongval());
		assertEquals("Probe B", change(changeset.getCustom(), "h001", "unam").getStrval());
		assertEquals(789, change(changeset.getCustom(), "h001", "uhpm").getLongval());
	}

	@Test
	void stringsAreUtf8() throws Exception {
		final byte[] file = new Writer().i(2).i(0).i(1) //
				.id("hfoo").id("h000").i(1).stringChange("unam", "H\u00E9ros \u82F1\u96C4", NONE).build();
		assertEquals("H\u00E9ros \u82F1\u96C4", change(load(file).getCustom(), "h000", "unam").getStrval());
	}

	/** A file cut inside a string ends there instead of reading the end of the file forever. */
	@Test
	void aFileCutInsideAStringEnds() throws Exception {
		final byte[] whole = new Writer().i(2).i(0).i(1) //
				.id("hfoo").id("h000").i(2).intChange("uhpm", 5, NONE).stringChange("unam", "A long unit name", NONE)
				.build();
		final War3ObjectDataChangeset cut = load(Arrays.copyOf(whole, whole.length - 10));
		assertEquals(5, change(cut.getCustom(), "h000", "uhpm").getLongval());
		assertEquals(1, cut.getProblems().size());
		assertTrue(cut.getProblems().get(0).contains("h000") && cut.getProblems().get(0).contains("unam"),
				cut.getProblems().get(0));
		assertEquals(Collections.emptyList(), load(whole).getProblems());
	}

	/** What stands before the place a file is cut at counts, over the files read before it. */
	@Test
	void aCutFileAddsWhatItHas() throws Exception {
		final War3ObjectDataChangeset changeset = new War3ObjectDataChangeset('u');
		final byte[] first = new Writer().i(2).i(0).i(1) //
				.id("hfoo").id("h000").i(1).stringChange("unam", "First", NONE).build();
		changeset.load(new ByteArrayInputStream(first), null, false);
		final byte[] whole = new Writer().i(2).i(1).id("hpea").bytes(NONE).i(1).intChange("uhpm", 5, NONE) //
				.i(2) //
				.id("hfoo").id("h000").i(1).stringChange("unam", "Second", NONE) //
				.id("hfoo").id("h002").i(1).stringChange("unam", "Third unit", NONE).build();
		changeset.load(new ByteArrayInputStream(Arrays.copyOf(whole, whole.length - 8)), null, false);
		assertEquals("Second", change(changeset.getCustom(), "h000", "unam").getStrval());
		assertEquals(5, change(changeset.getOriginal(), "hpea", "uhpm").getLongval());
		assertEquals("hfoo", changeset.getCustom().get(War3ID.fromString("h002")).getOldId().toString());
	}

	private static final String KINDS = "utdbahq";

	/** An object of the kind with two changes, the second one a text. */
	private static Writer object(final Writer out, final char kind, final int version, final String base,
			final byte[] id, final String text) {
		out.id(base).bytes(id);
		if (version == 3) {
			out.i(1).i(0);
		}
		final boolean levels = (kind == 'a') || (kind == 'q') || ((kind == 'd') && (version > 1));
		out.i(2).id("xone").i(0);
		if (levels) {
			out.i(4).i(2);
		}
		out.i(7).i(0).id("xtwo").i(3);
		if (levels) {
			out.i(5).i(1);
		}
		return out.string(text).i(0);
	}

	private static byte[] file(final char kind, final int version) {
		final Writer out = new Writer().i(version).i(1);
		object(out, kind, version, "bas1", NONE, "one").i(2);
		object(out, kind, version, "bas1", "new1".getBytes(StandardCharsets.US_ASCII), "two");
		return object(out, kind, version, "bas1", "new2".getBytes(StandardCharsets.US_ASCII), "three").build();
	}

	private static War3ObjectDataChangeset load(final char kind, final byte[] file) throws Exception {
		final War3ObjectDataChangeset changeset = new War3ObjectDataChangeset(kind);
		changeset.load(new ByteArrayInputStream(file), null, false);
		return changeset;
	}

	private static String text(final ObjectMap map) {
		final StringBuilder out = new StringBuilder();
		for (final java.util.Map.Entry<War3ID, ObjectDataChangeEntry> entry : map) {
			out.append(entry.getKey()).append('<').append(entry.getValue().getOldId());
			for (final java.util.Map.Entry<War3ID, java.util.List<Change>> field : entry.getValue().getChanges()) {
				for (final Change change : field.getValue()) {
					out.append(' ').append(field.getKey()).append(change.getLevel()).append('.')
							.append(change.getDataptr()).append('=')
							.append(change.getStrval() == null ? change.getLongval() : change.getStrval());
				}
			}
			out.append("; ");
		}
		return out.toString();
	}

	@Test
	void everyKindIsReadInEveryVersion() throws Exception {
		for (final char kind : KINDS.toCharArray()) {
			for (int version = 1; version <= 3; version++) {
				final War3ObjectDataChangeset changeset = load(kind, file(kind, version));
				final boolean levels = (kind == 'a') || (kind == 'q') || ((kind == 'd') && (version > 1));
				final String one = levels ? "4.2" : "0.0";
				final String two = levels ? "5.1" : "0.0";
				assertEquals("bas1<bas1 xone" + one + "=7 xtwo" + two + "=one; ", text(changeset.getOriginal()),
						kind + " " + version);
				assertEquals("new1<bas1 xone" + one + "=7 xtwo" + two + "=two; new2<bas1 xone" + one + "=7 xtwo" + two
						+ "=three; ", text(changeset.getCustom()), kind + " " + version);
				assertEquals(Collections.emptyList(), changeset.getProblems());
			}
		}
	}

	/** Cut at any byte, a file gives a beginning of what it gives when whole, and says where it ends. */
	@Test
	void aFileCutAnywhereGivesWhatStandsBefore() throws Exception {
		for (final char kind : KINDS.toCharArray()) {
			for (int version = 1; version <= 3; version++) {
				final byte[] whole = file(kind, version);
				final War3ObjectDataChangeset all = load(kind, whole);
				int read = 0;
				for (int length = 4; length < whole.length; length++) {
					final War3ObjectDataChangeset cut = load(kind, Arrays.copyOf(whole, length));
					final String where = kind + " " + version + " cut at " + length;
					assertEquals(1, cut.getProblems().size(), where);
					assertTrue(cut.getProblems().get(0).startsWith("what follows byte " + length), where);
					final String original = text(cut.getOriginal()).replace("; ", "");
					final String custom = text(cut.getCustom());
					assertTrue(text(all.getOriginal()).startsWith(original), where);
					assertTrue(text(all.getCustom()).startsWith(custom.substring(0, Math.max(0, custom.length() - 2))),
							where);
					final int now = original.length() + custom.length();
					assertTrue(now >= read, where);
					read = now;
				}
			}
		}
	}

	private static void problem(final War3ObjectDataChangeset changeset, final String... parts) {
		assertEquals(1, changeset.getProblems().size(), changeset.getProblems().toString());
		for (final String part : parts) {
			assertTrue(changeset.getProblems().get(0).contains(part), changeset.getProblems().get(0));
		}
	}

	@Test
	void theReadingEndsWhereNothingTellsWhatFollows() throws Exception {
		final Writer before = new Writer().i(2).i(0).i(3).id("hfoo").id("h000").i(1).intChange("uhpm", 5, NONE)
				.id("hfoo").id("h001");
		final byte[] start = before.build();
		// a change without a field, one of an unknown type, a count below zero, an object without a base
		final byte[][] ends = { new Writer().i(1).i(0).i(3).i(0).i(0).build(),
				new Writer().i(1).id("uhpm").i(9).i(5).i(0).build(), new Writer().i(-3).build() };
		final String[] said = { "no id for the field", "unknown type 9", "-3 changes" };
		for (int i = 0; i < ends.length; i++) {
			final War3ObjectDataChangeset changeset = load(new Writer().bytes(start).bytes(ends[i]).build());
			assertEquals("h000<hfoo uhpm0.0=5; h001<hfoo; ", text(changeset.getCustom()));
			problem(changeset, "h001", said[i]);
		}
		final War3ObjectDataChangeset noBase = load(new Writer().bytes(start).i(0).i(0).id("h002").i(0).build());
		assertEquals("h000<hfoo uhpm0.0=5; h001<hfoo; ", text(noBase.getCustom()));
		problem(noBase, "no id for the object");
	}

	@Test
	void anUnknownVersionIsNotRead() throws Exception {
		final War3ObjectDataChangeset changeset = new War3ObjectDataChangeset('u');
		assertFalse(changeset.load(new ByteArrayInputStream(new Writer().i(4).i(1).build()), null, false));
		problem(changeset, "version 4");
	}

	@Test
	void twoObjectsWithOneNewIdAreOne() throws Exception {
		final War3ObjectDataChangeset changeset = load(new Writer().i(2).i(0).i(3) //
				.id("hfoo").id("h000").i(2).intChange("uhpm", 5, NONE).intChange("ugol", 1, NONE) //
				.id("hkni").id("h000").i(1).intChange("uhpm", 6, NONE) //
				.id("hpea").id("h000").i(1).intChange("ulum", 2, NONE).build());
		assertEquals("h000<hpea uhpm0.0=6 ugol0.0=1 ulum0.0=2; ", text(changeset.getCustom()));
		problem(changeset, "h000", "more than once");
	}

	/** The count of sets, their numbers, one table of changes: with no, one and two sets (SD and HD). */
	@Test
	void theNumbersOfTheSetsComeBeforeTheChanges() throws Exception {
		for (int sets = 0; sets <= 2; sets++) {
			final Writer out = new Writer().i(3).i(0).i(1).id("hfoo").id("h000").i(sets);
			for (int i = 0; i < sets; i++) {
				out.i(i);
			}
			final War3ObjectDataChangeset changeset = load(out.i(1).intChange("uhpm", 5, NONE).build());
			assertEquals("h000<hfoo uhpm0.0=5; ", text(changeset.getCustom()));
			if (sets > 1) {
				problem(changeset, "h000", "2 sets");
			}
			else {
				assertEquals(Collections.emptyList(), changeset.getProblems());
			}
		}
	}

	@Test
	void textsThatAreNoUtf8AndFieldsOfTheOldTypeAreRead() throws Exception {
		final byte[] latin = { 'H', (byte) 0xE9, 'r', 'o', 's', 0 };
		final War3ObjectDataChangeset changeset = load(new Writer().i(1).i(0).i(1).id("hfoo").id("h000").i(3) //
				.id("unam").i(3).bytes(latin).i(0).id("uhhb").i(4).i(1).i(0).intChange("uhpm", 5, NONE).build());
		assertEquals("h000<hfoo unam0.0=H\uFFFDros uhhb0.0=1 uhpm0.0=5; ", text(changeset.getCustom()));
		assertTrue(change(changeset.getCustom(), "h000", "uhhb").isBoolval());
	}

	/** An unknown field at the start of a file whose name begins like those of another kind. */
	@Test
	void theFirstFieldDoesNotDecideTheLayoutOfAFile() throws Exception {
		for (final String first : new String[] { "ixyz", "uxyz", "bxyz", "fxyz" }) {
			final War3ObjectDataChangeset changeset = load('a', new Writer().i(2).i(0).i(1).id("AHbz").id("A000").i(2) //
					.id(first).i(0).i(1).i(0).i(5).i(0).id("amcs").i(0).i(2).i(0).i(75).i(0).build());
			assertEquals("A000<AHbz " + first + "1.0=5 amcs2.0=75; ", text(changeset.getCustom()));
		}
	}

	/** Texts longer than the blocks the file is read in, and ends of blocks at every byte of a change. */
	@Test
	void theBlocksOfTheReadingShowNowhere() throws Exception {
		for (int length = (1 << 16) - 60; length < (1 << 16); length++) {
			final byte[] text = new byte[length];
			Arrays.fill(text, (byte) 'm');
			final War3ObjectDataChangeset changeset = load(new Writer().i(2).i(0).i(1).id("hfoo").id("h000").i(3) //
					.stringChange("unam", new String(text, StandardCharsets.US_ASCII), NONE) //
					.stringChange("utip", "H\u00E9ros", NONE).intChange("uhpm", 321, NONE).build());
			assertEquals(length, change(changeset.getCustom(), "h000", "unam").getStrval().length());
			assertEquals("H\u00E9ros", change(changeset.getCustom(), "h000", "utip").getStrval());
			assertEquals(321, change(changeset.getCustom(), "h000", "uhpm").getLongval());
		}
		final String three = new String(new char[200_000]).replace('\0', 'x');
		assertEquals(three, change(load(new Writer().i(2).i(0).i(1).id("hfoo").id("h000").i(1)
				.stringChange("unam", three, NONE).build()).getCustom(), "h000", "unam").getStrval());
	}

	/** A second file's changes take the place of the same field and level of the first; the rest stays in its order. */
	@Test
	void aSecondFileAddsToTheFirst() throws Exception {
		final War3ObjectDataChangeset changeset = new War3ObjectDataChangeset('a');
		final byte[] first = new Writer().i(2).i(1).id("AHbz").bytes(NONE).i(1) //
				.id("amcs").i(0).i(1).i(0).i(5).bytes(NONE) //
				.i(2) //
				.id("AHbz").id("A000").i(3) //
				.id("amcs").i(0).i(2).i(0).i(20).bytes(NONE) //
				.id("amcs").i(0).i(1).i(0).i(10).bytes(NONE) //
				.id("amcs").i(0).i(2).i(0).i(21).bytes(NONE) //
				.id("AHbz").id("A001").i(0).build();
		final byte[] second = new Writer().i(2).i(0).i(2) //
				.id("AHwe").id("A002").i(0) //
				.id("AHwe").id("A000").i(3) //
				.id("acdn").i(0).i(1).i(0).i(7).bytes(NONE) //
				.id("amcs").i(0).i(3).i(0).i(30).bytes(NONE) //
				.id("amcs").i(0).i(1).i(0).i(11).bytes(NONE).build();
		for (final byte[] file : new byte[][] { first, second }) {
			changeset.load(new LittleEndianDataInputStream(new ByteArrayInputStream(file)), null, false);
		}
		assertEquals("[A000, A001, A002]", changeset.getCustom().keySet().toString());
		assertEquals("AHbz AHwe", changeset.getOriginal().keySet().iterator().next() + " "
				+ changeset.getCustom().get(War3ID.fromString("A000")).getOldId());
		final StringBuilder changes = new StringBuilder();
		for (final java.util.Map.Entry<War3ID, java.util.List<Change>> field : changeset.getCustom()
				.get(War3ID.fromString("A000")).getChanges()) {
			for (final Change change : field.getValue()) {
				changes.append(field.getKey()).append(change.getLevel()).append('=').append(change.getLongval())
						.append(' ');
			}
		}
		assertEquals("amcs2=21 amcs1=11 amcs3=30 acdn1=7 ", changes.toString());
	}
}
