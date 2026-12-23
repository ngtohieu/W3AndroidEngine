package com.etheller.warsmash.parsers.w3x.objectdata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.parsers.w3x.MadeUpMapFiles;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.doo.War3MapDoo;
import com.etheller.warsmash.parsers.w3x.unitsdoo.War3MapUnitsDoo;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.w3r.War3MapW3r;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.units.custom.Change;
import com.etheller.warsmash.units.custom.ObjectDataChangeEntry;
import com.etheller.warsmash.units.custom.ObjectMap;
import com.etheller.warsmash.units.custom.War3ObjectDataChangeset;
import com.etheller.warsmash.util.War3ID;

/**
 * What is kept of a damaged file of a map is the same wherever the file has the same bytes, and the map is told of the
 * damage, so that a game of several machines can refuse to start with it.
 */
class DamagedMapFilesTest {
	private interface Reader {
		String read(InputStream file) throws Exception;
	}

	private interface MapReader {
		void read(War3Map map) throws IOException;
	}

	@TempDir
	Path temp;
	private Path folder;

	@BeforeEach
	void mapFolder() throws IOException {
		this.folder = Files.createDirectories(this.temp.resolve("Test.w3x"));
	}

	/** Two changed objects of a kind with an integer, a text and a real, as the object editor writes them. */
	private static byte[] objects(final boolean levels) {
		final ByteBuffer out = ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN);
		out.putInt(2).putInt(0).putInt(2);
		for (final String id : new String[] { "x000", "x001" }) {
			out.put("hfoo".getBytes(StandardCharsets.US_ASCII)).put(id.getBytes(StandardCharsets.US_ASCII)).putInt(3);
			for (final String field : new String[] { "uhpm", "unam", "umvs" }) {
				out.put(field.getBytes(StandardCharsets.US_ASCII));
				out.putInt(field.equals("uhpm") ? 0 : field.equals("unam") ? 3 : 1);
				if (levels) {
					out.putInt(1).putInt(0);
				}
				if (field.equals("unam")) {
					out.put("Bär I\0".getBytes(StandardCharsets.UTF_8));
				}
				else {
					out.putInt(field.equals("uhpm") ? 420 : Float.floatToIntBits(270));
				}
				out.putInt(0);
			}
		}
		return Arrays.copyOf(out.array(), out.position());
	}

	private static String changes(final InputStream file, final char kind) throws IOException {
		final War3ObjectDataChangeset changeset = new War3ObjectDataChangeset(kind);
		changeset.load(file, null, false);
		final StringBuilder out = new StringBuilder(changeset.getProblems().toString());
		for (final ObjectMap map : new ObjectMap[] { changeset.getOriginal(), changeset.getCustom() }) {
			for (final Map.Entry<War3ID, ObjectDataChangeEntry> object : map) {
				out.append(object.getKey()).append(object.getValue().getOldId());
				for (final Map.Entry<War3ID, List<Change>> field : object.getValue().getChanges()) {
					for (final Change change : field.getValue()) {
						out.append(field.getKey()).append(change.getLevel()).append('/').append(change.getLongval())
								.append('/').append(change.getStrval()).append('/').append(change.getRealval());
					}
				}
			}
		}
		return out.toString();
	}

	private static Map<String, byte[]> files() {
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3map.w3i", MadeUpMapFiles.information(31, 2));
		files.put("war3map.doo", MadeUpMapFiles.doodads(8, true, 3, 1));
		files.put("war3mapUnits.doo", MadeUpMapFiles.units(false, 3));
		files.put("war3map.w3r", MadeUpMapFiles.regions(5, 2));
		for (final String table : new String[] { "w3u", "w3t", "w3a", "w3q", "w3b" }) {
			files.put("war3map." + table, objects(table.equals("w3a") || table.equals("w3q")));
		}
		return files;
	}

	private static Reader reader(final String name) {
		switch (name) {
		case "war3map.w3i":
			return file -> {
				final War3MapW3i read = new War3MapW3i(file);
				return MadeUpMapFiles.valuesOf(read) + read.getProblem();
			};
		case "war3map.doo":
			return file -> {
				final War3MapDoo read = new War3MapDoo(file, new War3MapW3i(null));
				return MadeUpMapFiles.valuesOf(read) + read.getProblem();
			};
		case "war3mapUnits.doo":
			return file -> {
				final War3MapUnitsDoo read = new War3MapUnitsDoo(file, new War3MapW3i(null));
				return MadeUpMapFiles.valuesOf(read) + read.getProblem();
			};
		case "war3map.w3r":
			return file -> {
				final War3MapW3r read = new War3MapW3r(file);
				return MadeUpMapFiles.valuesOf(read) + read.getProblem();
			};
		default:
			return file -> changes(file, name.charAt(name.length() - 1));
		}
	}

	private static String readOrError(final Reader reader, final InputStream file) throws Exception {
		try {
			return reader.read(file);
		}
		catch (final IOException e) {
			return e.toString();
		}
	}

	/** A stream that gives a few bytes at a time, as one of an archive or a network folder may. */
	private static InputStream slow(final byte[] file) {
		return new ByteArrayInputStream(file) {
			@Override
			public synchronized int read(final byte[] bytes, final int offset, final int length) {
				return super.read(bytes, offset, Math.min(length, 3));
			}
		};
	}

	@Test
	void theSameBytesKeepTheSameEntriesOnEveryMachine() throws Exception {
		final Locale before = Locale.getDefault();
		try {
			for (final Map.Entry<String, byte[]> file : files().entrySet()) {
				final Reader reader = reader(file.getKey());
				final byte[] whole = file.getValue();
				for (int length = 0; length <= whole.length; length++) {
					// cut there, and with a number there that no file has
					for (final byte[] damaged : new byte[][] { Arrays.copyOf(whole, length), overwritten(whole, length) }) {
						Locale.setDefault(Locale.ENGLISH);
						final String one = readOrError(reader, new ByteArrayInputStream(damaged));
						Locale.setDefault(new Locale("ar", "EG"));
						assertEquals(one, readOrError(reader, slow(damaged)), file.getKey() + " at byte " + length);
					}
				}
			}
		}
		finally {
			Locale.setDefault(before);
		}
	}

	private static byte[] overwritten(final byte[] file, final int at) {
		final byte[] damaged = file.clone();
		for (int i = at; i < Math.min(file.length, at + 4); i++) {
			damaged[i] = (byte) 0xFD;
		}
		return damaged;
	}

	private War3Map map(final Map<String, String> told, final boolean refuses) {
		return new War3Map(new FolderDataSource(this.temp), this.folder.toFile()) {
			@Override
			public void leaveOut(final String file, final String without, final IOException failure) throws IOException {
				if (refuses) {
					throw failure;
				}
				assertEquals(null, told.put(file, without), file);
			}
		};
	}

	private static MapReader mapReader(final String name) {
		switch (name) {
		case "war3map.w3i":
			return War3Map::readMapInformation;
		case "war3map.doo":
			return map -> map.readDoodads(new War3MapW3i(null));
		case "war3mapUnits.doo":
			return map -> map.readUnits(new War3MapW3i(null));
		case "war3map.w3r":
			return War3Map::readRegions;
		default:
			return map -> MapObjectChangesets.read(map, false, null, null, new WarcraftData(null), new WarcraftData(null));
		}
	}

	@Test
	void theMapIsToldOfEveryDamagedFileOnceAndMayRefuseIt() throws Exception {
		for (final Map.Entry<String, byte[]> file : files().entrySet()) {
			final Path path = this.folder.resolve(file.getKey());
			final MapReader reader = mapReader(file.getKey());
			Files.write(path, file.getValue());
			final Map<String, String> told = new TreeMap<>();
			reader.read(map(told, false));
			reader.read(map(told, true));
			assertEquals(Collections.emptyMap(), told);

			Files.write(path, Arrays.copyOf(file.getValue(), file.getValue().length - 3));
			reader.read(map(told, false));
			assertEquals(Collections.singleton(file.getKey()), told.keySet());
			final IOException refused = assertThrows(IOException.class, () -> reader.read(map(told, true)), file.getKey());
			assertTrue(refused.getMessage().contains("what follows byte"), refused.getMessage());
			Files.delete(path);
		}
	}

	/** Map protectors leave files of another kind, and some tools write an object twice: every machine has the same. */
	@Test
	void anOddFileThatIsNotDamagedIsNoReasonToRefuseTheMap() throws Exception {
		final byte[] other = "XXXXXXXXXXXX".getBytes(StandardCharsets.US_ASCII);
		for (final String name : new String[] { "war3map.doo", "war3mapUnits.doo", "war3map.w3u" }) {
			Files.write(this.folder.resolve(name), other);
		}
		Files.write(this.folder.resolve("war3map.w3a"), sameIds(objects(true)));
		final War3Map map = map(null, true);
		final List<Object> read = new ArrayList<>();
		read.add(map.readDoodads(new War3MapW3i(null)).getDoodads());
		read.add(map.readUnits(new War3MapW3i(null)).getUnits());
		assertEquals(Arrays.asList(new ArrayList<>(), new ArrayList<>()), read);
		final MapObjectChangesets changesets = MapObjectChangesets.read(map, false, null, null, new WarcraftData(null),
				new WarcraftData(null));
		assertEquals("[x000]", changesets.abilities.getCustom().keySet().toString());
	}

	private static byte[] sameIds(final byte[] table) {
		final byte[] same = table.clone();
		for (int i = 0; i < (same.length - 4); i++) {
			if ((same[i] == 'x') && (same[i + 3] == '1')) {
				same[i + 3] = '0';
			}
		}
		return same;
	}
}
