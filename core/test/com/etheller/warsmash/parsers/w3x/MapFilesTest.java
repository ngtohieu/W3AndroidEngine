package com.etheller.warsmash.parsers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.doo.War3MapDoo;
import com.etheller.warsmash.parsers.w3x.unitsdoo.War3MapUnitsDoo;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.w3r.War3MapW3r;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.google.common.io.LittleEndianDataInputStream;

/** The binary files of a map: the values of sound ones, and what is kept of cut and damaged ones. */
class MapFilesTest {
	private static final int[] INFORMATION_VERSIONS = { 18, 25, 28, 31, 33, 39 };

	private interface Reader {
		Object read(byte[] file) throws IOException;
	}

	private static LittleEndianDataInputStream stream(final byte[] file) {
		return new LittleEndianDataInputStream(new ByteArrayInputStream(file));
	}

	private static War3MapW3i information(final byte[] file) throws IOException {
		return new War3MapW3i(stream(file));
	}

	private static War3MapW3e terrain(final byte[] file) throws IOException {
		return new War3MapW3e(stream(file));
	}

	private static War3MapWpm pathing(final byte[] file) throws IOException {
		return new War3MapWpm(stream(file));
	}

	private static War3MapW3r regions(final byte[] file) throws IOException {
		return new War3MapW3r(stream(file));
	}

	private static War3MapDoo doodads(final byte[] file) throws IOException {
		return doodads(file, false);
	}

	private static War3MapDoo doodads(final byte[] file, final boolean skin) throws IOException {
		return new War3MapDoo(stream(file), editor(skin));
	}

	/** The map information of an editor that writes skins or none. */
	private static War3MapW3i editor(final boolean skin) throws IOException {
		return skin ? information(MadeUpMapFiles.information(31, 1)) : new War3MapW3i(null);
	}

	private static War3MapUnitsDoo units(final byte[] file) throws IOException {
		return units(file, false);
	}

	private static War3MapUnitsDoo units(final byte[] file, final boolean skin) throws IOException {
		return new War3MapUnitsDoo(stream(file), editor(skin));
	}

	private static byte[] with(final byte[] file, final int at, final int value) {
		final byte[] changed = file.clone();
		ByteBuffer.wrap(changed).order(ByteOrder.LITTLE_ENDIAN).putInt(at, value);
		return changed;
	}

	private static String digest(final Object read) throws Exception {
		return Integer.toHexString(MadeUpMapFiles.valuesOf(read).hashCode());
	}

	/** Taken with the readers that went through a stream byte by byte. */
	@Test
	void soundFilesKeepTheirValues() throws Exception {
		final StringBuilder all = new StringBuilder();
		for (final int version : INFORMATION_VERSIONS) {
			all.append(digest(information(MadeUpMapFiles.information(version, 12)))).append(' ');
		}
		for (final int version : new int[] { 11, 12 }) {
			all.append(digest(terrain(MadeUpMapFiles.terrain(version, 50)))).append(' ');
		}
		all.append(digest(pathing(MadeUpMapFiles.pathing(20)))).append(' ');
		for (final int version : new int[] { 5, 7 }) {
			all.append(digest(regions(MadeUpMapFiles.regions(version, 20)))).append(' ');
		}
		for (final boolean skin : new boolean[] { false, true }) {
			for (final int version : new int[] { 7, 8, 12, 13 }) {
				all.append(digest(doodads(MadeUpMapFiles.doodads(version, skin, 40, 3)))).append(' ');
			}
			all.append(digest(units(MadeUpMapFiles.units(skin, 40)))).append(' ');
		}
		assertEquals("121339c8 897252ca f2c34c7a cf2b41f7 933186fc 78fff585 d40e27dc d40e2b9d 9bc739db 2d877841 4e947ca9 "
				+ "bec795e6 a118a8b2 81f94c29 81f94fea 51a65e87 8946f849 b971586b 74b69390 74b69751 7a169f00",
				all.toString().trim());
	}

	private static int damagedByte(final String problem, final String file) {
		final Matcher matcher = Pattern.compile("(\\S+?)(?: \\(version -?\\d+\\))?: what follows byte (\\d+).* is not read: .+")
				.matcher(String.valueOf(problem));
		assertTrue(matcher.matches(), problem);
		assertEquals(file, matcher.group(1));
		return Integer.parseInt(matcher.group(2));
	}

	/** Checks that the entries are the first ones of the whole file. */
	private static void assertBeginning(final List<?> whole, final List<?> kept, final String what) throws Exception {
		assertTrue(kept.size() <= whole.size(), what);
		assertEquals(MadeUpMapFiles.valuesOf(whole.subList(0, kept.size())), MadeUpMapFiles.valuesOf(kept), what);
	}

	@Test
	void aCutTerrainOrPathingFileIsNamedWithItsByte() {
		final Reader terrain = MapFilesTest::terrain;
		final Reader pathing = MapFilesTest::pathing;
		assertRefusedAtEveryCut(terrain, MadeUpMapFiles.terrain(11, 4), "war3map.w3e");
		assertRefusedAtEveryCut(terrain, MadeUpMapFiles.terrain(12, 4), "war3map.w3e");
		assertRefusedAtEveryCut(pathing, MadeUpMapFiles.pathing(2), "war3map.wpm");
	}

	private static void assertRefusedAtEveryCut(final Reader reader, final byte[] whole, final String file) {
		for (int length = 0; length < whole.length; length++) {
			final byte[] cut = Arrays.copyOf(whole, length);
			final IOException refused = assertThrows(IOException.class, () -> reader.read(cut), file + " " + length);
			assertTrue(damagedByte(refused.getMessage(), file) <= length, refused.getMessage());
		}
	}

	@Test
	void aMapInformationWithAPlayerKeepsWhatStandsBeforeTheCut() throws Exception {
		for (final int version : INFORMATION_VERSIONS) {
			final int[] marks = new int[3];
			final byte[] file = MadeUpMapFiles.information(version, 3, marks);
			final War3MapW3i whole = information(file);
			assertNull(whole.getProblem());
			final int[] firstPlayer = new int[3];
			MadeUpMapFiles.information(version, 1, firstPlayer);
			int most = 0;
			for (int length = 0; length < file.length; length++) {
				final byte[] cut = Arrays.copyOf(file, length);
				final String what = "version " + version + " cut to " + length;
				if (length < firstPlayer[1]) {
					final IOException refused = assertThrows(IOException.class, () -> information(cut), what);
					assertTrue(damagedByte(refused.getMessage(), "war3map.w3i") <= length, refused.getMessage());
					continue;
				}
				final War3MapW3i kept = information(cut);
				assertEquals(whole.getName(), kept.getName());
				assertBeginning(whole.getPlayers(), kept.getPlayers(), what);
				for (int i = 0; i < kept.getForces().size(); i++) {
					// the name of a force may end with the file
					assertEquals(whole.getForces().get(i).getPlayerMasks(), kept.getForces().get(i).getPlayerMasks(), what);
					assertTrue(whole.getForces().get(i).getName().startsWith(kept.getForces().get(i).getName()), what);
				}
				assertTrue(kept.getPlayers().size() >= most, what);
				most = kept.getPlayers().size();
				if (length >= marks[1]) {
					assertEquals(3, most, what);
				}
				if (length >= marks[2]) {
					assertEquals(2, kept.getForces().size(), what);
				}
				if (length < (marks[2] - "Force 2".length() - 1)) {
					assertTrue(damagedByte(kept.getProblem(), "war3map.w3i") <= length, what);
				}
			}
		}
	}

	@Test
	void theRegionsBeforeTheCutAreKept() throws Exception {
		for (final int version : new int[] { 5, 7 }) {
			final byte[] file = MadeUpMapFiles.regions(version, 4);
			final War3MapW3r whole = regions(file);
			assertNull(whole.getProblem());
			for (int count = 0; count < 4; count++) {
				final int start = MadeUpMapFiles.regions(version, count).length;
				for (int length = start; length < MadeUpMapFiles.regions(version, count + 1).length; length++) {
					final War3MapW3r kept = regions(Arrays.copyOf(file, length));
					assertEquals(count, kept.getRegions().size(), "cut to " + length);
					assertBeginning(whole.getRegions(), kept.getRegions(), "cut to " + length);
					damagedByte(kept.getProblem(), "war3map.w3r");
				}
			}
			for (int length = 0; length < 8; length++) {
				final War3MapW3r kept = regions(Arrays.copyOf(file, length));
				assertTrue(kept.getRegions().isEmpty());
				assertEquals(length, damagedByte(kept.getProblem(), "war3map.w3r"));
			}
		}
	}

	@Test
	void theDoodadsBeforeTheCutAreKept() throws Exception {
		for (final int version : new int[] { 7, 8, 12, 13 }) {
			for (final boolean skin : new boolean[] { false, true }) {
				final byte[] file = MadeUpMapFiles.doodads(version, skin, 6, 2);
				final War3MapDoo whole = doodads(file, skin);
				assertNull(whole.getProblem());
				assertEquals(6, whole.getDoodads().size());
				for (int length = 0; length < file.length; length++) {
					final War3MapDoo kept = doodads(Arrays.copyOf(file, length), skin);
					final String what = "version " + version + (skin ? " with" : " without") + " skins cut to " + length;
					int count = 0;
					while ((count < 6) && (length >= (MadeUpMapFiles.doodads(version, skin, count + 1, 0).length - 8))) {
						count++;
					}
					assertEquals(count, kept.getDoodads().size(), what + ": " + kept.getProblem());
					assertBeginning(whole.getDoodads(), kept.getDoodads(), what);
					assertBeginning(whole.getTerrainDoodads(), kept.getTerrainDoodads(), what);
					damagedByte(kept.getProblem(), "war3map.doo");
				}
			}
		}
	}

	@Test
	void theUnitsBeforeTheCutAreKept() throws Exception {
		for (final boolean skin : new boolean[] { false, true }) {
			final byte[] file = MadeUpMapFiles.units(skin, 7);
			final War3MapUnitsDoo whole = units(file, skin);
			assertNull(whole.getProblem());
			assertEquals(7, whole.getUnits().size());
			for (int count = 0; count < 7; count++) {
				final int end = MadeUpMapFiles.units(skin, count + 1).length;
				for (int length = MadeUpMapFiles.units(skin, count).length; length < end; length++) {
					final War3MapUnitsDoo kept = units(Arrays.copyOf(file, length), skin);
					final String what = (skin ? "with" : "without") + " skins cut to " + length;
					assertEquals(count, kept.getUnits().size(), what + ": " + kept.getProblem());
					assertBeginning(whole.getUnits(), kept.getUnits(), what);
					damagedByte(kept.getProblem(), "war3mapUnits.doo");
				}
			}
		}
	}

	private static long allocated(final Reader reader, final byte[] file) {
		final com.sun.management.ThreadMXBean memory = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long id = Thread.currentThread().getId();
		final long before = memory.getThreadAllocatedBytes(id);
		try {
			reader.read(file);
		}
		catch (final IOException e) {
			// how it ends is the matter of the other tests
		}
		return memory.getThreadAllocatedBytes(id) - before;
	}

	/** Every place of a small file in turn holds a count no file has. */
	@Test
	void noCountTakesMoreMemoryThanTheFileCanFill() throws Exception {
		final Reader[] readers = { MapFilesTest::information, MapFilesTest::terrain, MapFilesTest::pathing,
				MapFilesTest::regions, MapFilesTest::doodads, MapFilesTest::units };
		final byte[][] files = { MadeUpMapFiles.information(31, 2), MadeUpMapFiles.terrain(11, 3),
				MadeUpMapFiles.pathing(2), MadeUpMapFiles.regions(5, 2), MadeUpMapFiles.doodads(8, false, 5, 2),
				MadeUpMapFiles.units(false, 4) };
		for (int i = 0; i < readers.length; i++) {
			for (int at = 0; at <= (files[i].length - 4); at++) {
				for (final int count : new int[] { Integer.MAX_VALUE, Integer.MIN_VALUE, -1, 1 << 16, 1 << 30 }) {
					final long used = allocated(readers[i], with(files[i], at, count));
					assertTrue(used < (4 << 20), "reader " + i + ", " + count + " at " + at + " took " + used);
				}
			}
		}
	}

	@Test
	void sizesNoPathingMapHasAreRefused() {
		final byte[] file = MadeUpMapFiles.pathing(2);
		for (final int[] size : new int[][] { { -8, -8 }, { 1 << 16, 1 << 16 }, { Integer.MAX_VALUE, 2 },
				{ -8, 8 } }) {
			final IOException refused = assertThrows(IOException.class,
					() -> pathing(with(with(file, 8, size[0]), 12, size[1])), Arrays.toString(size));
			damagedByte(refused.getMessage(), "war3map.wpm");
		}
		final IOException other = assertThrows(IOException.class, () -> pathing(with(file, 0, 0x58585858)));
		assertEquals("war3map.wpm is not a pathing file (it starts with XXXX)", other.getMessage());
	}

	/** A version the readers do not know is read like the nearest they know, and an error names it. */
	@Test
	void aVersionNobodyKnowsIsReadLikeTheNearest() throws Exception {
		final byte[] terrain = MadeUpMapFiles.terrain(12, 4);
		assertEquals(MadeUpMapFiles.valuesOf(terrain(terrain).getCorners()),
				MadeUpMapFiles.valuesOf(terrain(with(terrain, 4, 99)).getCorners()));
		final byte[] regions = MadeUpMapFiles.regions(7, 3);
		assertEquals(3, regions(with(regions, 0, 99)).getRegions().size());
		final byte[] doodads = MadeUpMapFiles.doodads(13, false, 5, 2);
		assertEquals(5, doodads(with(doodads, 4, 99)).getDoodads().size());
		final byte[] information = MadeUpMapFiles.information(39, 3);
		assertEquals(3, information(with(information, 0, 99)).getPlayers().size());
		final String problem = regions(Arrays.copyOf(with(regions, 0, 99), regions.length - 1)).getProblem();
		assertTrue(problem.startsWith("war3map.w3r (version 99): what follows byte "), problem);
		assertTrue(problem.contains(", in region 2, is not read"), problem);
	}

	/** Numbers that are no doodad end the list where the damage lies; the doodads before it stay. */
	@Test
	void doodadsAfterAnOverwrittenOneAreLeftOut() throws Exception {
		final byte[] file = MadeUpMapFiles.doodads(8, false, 6, 2);
		// the number of item sets of the fourth doodad
		final int at = MadeUpMapFiles.doodads(8, false, 4, 0).length - 8 - 8;
		final War3MapDoo kept = doodads(with(file, at, 1 << 20));
		assertBeginning(doodads(file).getDoodads(), kept.getDoodads(), "overwritten");
		assertEquals(3, kept.getDoodads().size(), kept.getProblem());
	}
}
