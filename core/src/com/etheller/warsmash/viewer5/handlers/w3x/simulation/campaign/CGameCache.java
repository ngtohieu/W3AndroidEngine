package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.etheller.interpreter.ast.util.CHandle;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;

/**
 * A game cache handle. Measured on 1.29: every InitGameCache call makes a new handle, handles of one file name share
 * the data, keys ignore case and each value type has its own keys; FlushGameCache empties the file and leaves the
 * handle dead (stores through it are lost).
 *
 * Measured on 1.29, on disk: SaveGameCache writes every cache as it is at that moment, not only the one it names, and
 * returns false for a dead handle; nothing else writes (a store or a flush after the last save is lost at exit);
 * ReloadGameCachesFromDisk puts every cache back to the last save, and a new game starts from it. The file drops the
 * spaces of mission names and keys: a cache read back holds {@code "key two"} as {@code "keytwo"} and reads 0 for the
 * name with the space, while the cache in memory keeps the spaces until it is reloaded.
 */
public final class CGameCache implements CHandle {
	private static final String STORE_FILE = "GameCaches.w3v";
	private static final int STORE_VERSION = 1;
	private static final Map<String, Data> FILES = new HashMap<>();
	private static boolean loadedFromDisk;
	private static Disk disk = ProfileDisk.INSTANCE;

	private final String fileName;
	private Data data;
	private boolean flushed;
	/** Unnumbered in a save from before it was kept here: the allocator knows the number, if a script asked for it. */
	@SavedDefault("-2147483648")
	private int handleId = HandleIdAllocator.UNNUMBERED;

	public CGameCache(final String fileName) {
		loadFromDiskOnce();
		this.fileName = fileName.toLowerCase(Locale.ROOT);
		this.data = FILES.computeIfAbsent(this.fileName, key -> new Data());
	}

	@Override
	public int getHandleId() {
		return this.handleId;
	}

	public void setHandleId(final int handleId) {
		this.handleId = handleId;
	}

	String getFileName() {
		return this.fileName;
	}

	public void flush() {
		FILES.remove(this.fileName);
		this.data = null;
		this.flushed = true;
	}

	public boolean save() {
		return live() && saveAllToDisk();
	}

	public static boolean saveAllToDisk() {
		final byte[] bytes;
		try {
			bytes = toBytes(true);
		}
		catch (final IOException e) {
			Log.error(e);
			return false;
		}
		return disk.write(bytes);
	}

	public static void reloadAllFromDisk() {
		final Map<String, Data> saved = new HashMap<>();
		final byte[] bytes = disk.read();
		if (bytes != null) {
			try {
				readAll(new DataInputStream(new ByteArrayInputStream(bytes)), saved);
			}
			catch (final IOException e) {
				Log.error(e);
			}
		}
		FILES.clear();
		FILES.putAll(saved);
		loadedFromDisk = true;
	}

	/**
	 * Where the caches are saved to and read from. A replay records what the game read and plays it back from there,
	 * since the profile's file may have changed in between.
	 */
	public interface Disk {
		/** The saved file's bytes, or null without one. */
		byte[] read();

		/** Whether the bytes were taken; the profile's file is written beside the game, which does not wait for it. */
		boolean write(byte[] bytes);
	}

	public static Disk profileDisk() {
		return ProfileDisk.INSTANCE;
	}

	/** Null puts back the profile's own file. */
	public static void setDisk(final Disk disk) {
		CGameCache.disk = disk == null ? ProfileDisk.INSTANCE : disk;
	}

	/** The caches as the game has them now, or null when none were read from the disk yet; for a replay's start. */
	public static byte[] snapshot() {
		if (!loadedFromDisk) {
			return null;
		}
		try {
			return toBytes(false);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Puts back the caches of a {@link #snapshot()}. */
	public static void restoreSnapshot(final byte[] snapshot) throws IOException {
		if (snapshot == null) {
			forgetLoaded();
			return;
		}
		restoreAll(new DataInputStream(new ByteArrayInputStream(snapshot)));
	}

	private static byte[] toBytes(final boolean toDisk) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(bytes)) {
			writeAll(out, toDisk);
		}
		return bytes.toByteArray();
	}

	private static final class ProfileDisk implements Disk {
		private static final ProfileDisk INSTANCE = new ProfileDisk();

		private final BackgroundStore store = new BackgroundStore(STORE_FILE,
				in -> BackgroundStore.bytesOf(in, content -> readAll(content, new HashMap<>())), CGameCache::merge);
		/** What this game saved last, which a reload brings back whatever became of the file. */
		private byte[] saved;

		@Override
		public byte[] read() {
			return this.saved != null ? this.saved : this.store.read();
		}

		@Override
		public boolean write(final byte[] bytes) {
			this.saved = bytes;
			this.store.write(bytes);
			return true;
		}

		private void nextGame() {
			this.saved = null;
			this.store.writeLeftOver();
		}
	}

	/** Each value is its own: two games that store different ones in one cache keep both. */
	private static byte[] merge(final byte[] known, final byte[] own, final byte[] current) throws IOException {
		final Map<String, Data> before = parse(known);
		final Map<String, Data> after = parse(own);
		final Map<String, Data> result = parse(current);
		final Data none = new Data();
		final Set<String> names = new HashSet<>(before.keySet());
		names.addAll(after.keySet());
		for (final String name : names) {
			final Data to = after.getOrDefault(name, none);
			final Data into = result.computeIfAbsent(name, key -> new Data());
			into.merge(before.getOrDefault(name, none), to);
			if (!after.containsKey(name) && into.isEmpty()) {
				result.remove(name);
			}
		}
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		writeFiles(new DataOutputStream(bytes), result, false);
		return bytes.toByteArray();
	}

	private static Map<String, Data> parse(final byte[] bytes) throws IOException {
		final Map<String, Data> files = new HashMap<>();
		if (bytes != null) {
			readAll(new DataInputStream(new ByteArrayInputStream(bytes)), files);
		}
		return files;
	}

	private static void loadFromDiskOnce() {
		if (!loadedFromDisk) {
			reloadAllFromDisk();
		}
	}

	/**
	 * Measured on 1.29: after ChangeLevel the next map sees only what was saved; stores after the last save and caches
	 * never saved are gone.
	 */
	public static void dropUnsaved() {
		forgetLoaded();
	}

	/** What could not be written into the folder of a profile that is renamed or deleted goes nowhere. */
	static void leaveFolder(final String folder) {
		ProfileDisk.INSTANCE.store.forget(folder);
	}

	/** Another player profile has its own caches. */
	static void forgetLoaded() {
		ProfileDisk.INSTANCE.nextGame();
		FILES.clear();
		loadedFromDisk = false;
	}

	public static void writeAll(final DataOutputStream out) throws IOException {
		writeAll(out, false);
	}

	private static void writeAll(final DataOutputStream out, final boolean toDisk) throws IOException {
		writeFiles(out, FILES, toDisk);
	}

	private static void writeFiles(final DataOutputStream out, final Map<String, Data> files, final boolean toDisk)
			throws IOException {
		out.writeInt(STORE_VERSION);
		out.writeInt(files.size());
		for (final Map.Entry<String, Data> file : files.entrySet()) {
			out.writeUTF(file.getKey());
			file.getValue().write(out, toDisk);
		}
	}

	private static void readAll(final DataInputStream in, final Map<String, Data> into) throws IOException {
		if (in.readInt() != STORE_VERSION) {
			throw new IOException("Unknown game cache version");
		}
		final int files = in.readInt();
		for (int i = 0; i < files; i++) {
			final String name = in.readUTF();
			final Data data = new Data();
			data.read(in);
			into.put(name, data);
		}
	}

	/** A saved game carries the caches of the moment it was saved. */
	public static void restoreAll(final DataInputStream in) throws IOException {
		final Map<String, Data> saved = new HashMap<>();
		readAll(in, saved);
		FILES.clear();
		FILES.putAll(saved);
		loadedFromDisk = true;
	}

	public void flushMission(final String mission) {
		if (live()) {
			final String key = key(mission);
			this.data.integers.remove(key);
			this.data.reals.remove(key);
			this.data.booleans.remove(key);
			this.data.strings.remove(key);
			this.data.units.remove(key);
		}
	}

	public void storeInteger(final String mission, final String key, final int value) {
		if (live()) {
			put(this.data.integers, mission, key, value);
		}
	}

	public void storeReal(final String mission, final String key, final float value) {
		if (live()) {
			put(this.data.reals, mission, key, value);
		}
	}

	public void storeBoolean(final String mission, final String key, final boolean value) {
		if (live()) {
			put(this.data.booleans, mission, key, value);
		}
	}

	public boolean storeString(final String mission, final String key, final String value) {
		if (live()) {
			put(this.data.strings, mission, key, value);
			return true;
		}
		return false;
	}

	public boolean storeUnit(final String mission, final String key, final CStoredUnit value) {
		if (live()) {
			put(this.data.units, mission, key, value);
			return true;
		}
		return false;
	}

	public Integer getInteger(final String mission, final String key) {
		return live() ? get(this.data.integers, mission, key) : null;
	}

	public Float getReal(final String mission, final String key) {
		return live() ? get(this.data.reals, mission, key) : null;
	}

	public Boolean getBoolean(final String mission, final String key) {
		return live() ? get(this.data.booleans, mission, key) : null;
	}

	public String getString(final String mission, final String key) {
		return live() ? get(this.data.strings, mission, key) : null;
	}

	/** A string stored as null is stored: it is there, and reads back as null. */
	public boolean hasString(final String mission, final String key) {
		if (!live()) {
			return false;
		}
		final Map<String, String> missionValues = this.data.strings.get(key(mission));
		return (missionValues != null) && missionValues.containsKey(key(key));
	}

	public CStoredUnit getUnit(final String mission, final String key) {
		return live() ? get(this.data.units, mission, key) : null;
	}

	public void flushInteger(final String mission, final String key) {
		if (live()) {
			remove(this.data.integers, mission, key);
		}
	}

	public void flushReal(final String mission, final String key) {
		if (live()) {
			remove(this.data.reals, mission, key);
		}
	}

	public void flushBoolean(final String mission, final String key) {
		if (live()) {
			remove(this.data.booleans, mission, key);
		}
	}

	public void flushString(final String mission, final String key) {
		if (live()) {
			remove(this.data.strings, mission, key);
		}
	}

	public void flushUnit(final String mission, final String key) {
		if (live()) {
			remove(this.data.units, mission, key);
		}
	}

	/** A reload or a loaded game replaces the data behind every handle that was not flushed. */
	private boolean live() {
		if (this.flushed) {
			return false;
		}
		this.data = FILES.computeIfAbsent(this.fileName, key -> new Data());
		return true;
	}

	private static String key(final String text) {
		return text == null ? "" : text.toLowerCase(Locale.ROOT).replace('/', '\\');
	}

	private static <T> void put(final Map<String, Map<String, T>> values, final String mission, final String key,
			final T value) {
		values.computeIfAbsent(key(mission), ignored -> new HashMap<>()).put(key(key), value);
	}

	private static <T> T get(final Map<String, Map<String, T>> values, final String mission, final String key) {
		final Map<String, T> missionValues = values.get(key(mission));
		return missionValues == null ? null : missionValues.get(key(key));
	}

	private static <T> void remove(final Map<String, Map<String, T>> values, final String mission, final String key) {
		final Map<String, T> missionValues = values.get(key(mission));
		if (missionValues != null) {
			missionValues.remove(key(key));
		}
	}

	private static final class Data {
		private final Map<String, Map<String, Integer>> integers = new HashMap<>();
		private final Map<String, Map<String, Float>> reals = new HashMap<>();
		private final Map<String, Map<String, Boolean>> booleans = new HashMap<>();
		private final Map<String, Map<String, String>> strings = new HashMap<>();
		private final Map<String, Map<String, CStoredUnit>> units = new HashMap<>();

		private void write(final DataOutputStream out, final boolean toDisk) throws IOException {
			writeValues(out, this.integers, DataOutputStream::writeInt, toDisk);
			writeValues(out, this.reals, DataOutputStream::writeFloat, toDisk);
			writeValues(out, this.booleans, DataOutputStream::writeBoolean, toDisk);
			writeValues(out, this.strings, (stream, text) -> stream.writeUTF(text == null ? "" : text), toDisk);
			writeValues(out, this.units, (stream, unit) -> unit.write(stream), toDisk);
		}

		private void read(final DataInputStream in) throws IOException {
			readValues(in, this.integers, DataInputStream::readInt);
			readValues(in, this.reals, DataInputStream::readFloat);
			readValues(in, this.booleans, DataInputStream::readBoolean);
			readValues(in, this.strings, stream -> stream.readUTF());
			readValues(in, this.units, CStoredUnit::read);
		}

		private boolean isEmpty() {
			return this.integers.isEmpty() && this.reals.isEmpty() && this.booleans.isEmpty() && this.strings.isEmpty()
					&& this.units.isEmpty();
		}

		/** Takes over what differs between the two. */
		private void merge(final Data before, final Data after) throws IOException {
			mergeValues(before.integers, after.integers, this.integers, DataOutputStream::writeInt);
			mergeValues(before.reals, after.reals, this.reals, DataOutputStream::writeFloat);
			mergeValues(before.booleans, after.booleans, this.booleans, DataOutputStream::writeBoolean);
			mergeValues(before.strings, after.strings, this.strings, DataOutputStream::writeUTF);
			mergeValues(before.units, after.units, this.units, (stream, unit) -> unit.write(stream));
		}
	}

	private interface ValueWriter<T> {
		void write(DataOutputStream out, T value) throws IOException;
	}

	private interface ValueReader<T> {
		T read(DataInputStream in) throws IOException;
	}

	private static <T> void writeValues(final DataOutputStream out, final Map<String, Map<String, T>> memory,
			final ValueWriter<T> writer, final boolean toDisk) throws IOException {
		final Map<String, Map<String, T>> values = toDisk ? withoutSpaces(memory) : memory;
		out.writeInt(values.size());
		for (final Map.Entry<String, Map<String, T>> mission : values.entrySet()) {
			out.writeUTF(mission.getKey());
			out.writeInt(mission.getValue().size());
			for (final Map.Entry<String, T> entry : mission.getValue().entrySet()) {
				out.writeUTF(entry.getKey());
				writer.write(out, entry.getValue());
			}
		}
	}

	private static <T> void mergeValues(final Map<String, Map<String, T>> before,
			final Map<String, Map<String, T>> after, final Map<String, Map<String, T>> into, final ValueWriter<T> writer)
			throws IOException {
		for (final Map.Entry<String, Map<String, T>> mission : after.entrySet()) {
			for (final Map.Entry<String, T> entry : mission.getValue().entrySet()) {
				final T earlier = get(before, mission.getKey(), entry.getKey());
				if ((earlier == null) || !Arrays.equals(bytesOf(earlier, writer), bytesOf(entry.getValue(), writer))) {
					put(into, mission.getKey(), entry.getKey(), entry.getValue());
				}
			}
		}
		for (final Map.Entry<String, Map<String, T>> mission : before.entrySet()) {
			for (final String key : mission.getValue().keySet()) {
				if (get(after, mission.getKey(), key) == null) {
					remove(into, mission.getKey(), key);
				}
			}
			final Map<String, T> left = into.get(mission.getKey());
			if ((left != null) && left.isEmpty() && !after.containsKey(mission.getKey())) {
				into.remove(mission.getKey());
			}
		}
	}

	private static <T> byte[] bytesOf(final T value, final ValueWriter<T> writer) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		writer.write(new DataOutputStream(bytes), value);
		return bytes.toByteArray();
	}

	private static <T> Map<String, Map<String, T>> withoutSpaces(final Map<String, Map<String, T>> values) {
		final Map<String, Map<String, T>> kept = new HashMap<>();
		for (final Map.Entry<String, Map<String, T>> mission : values.entrySet()) {
			final Map<String, T> entries = kept.computeIfAbsent(mission.getKey().replace(" ", ""),
					ignored -> new HashMap<>());
			for (final Map.Entry<String, T> entry : mission.getValue().entrySet()) {
				entries.put(entry.getKey().replace(" ", ""), entry.getValue());
			}
		}
		return kept;
	}

	private static <T> void readValues(final DataInputStream in, final Map<String, Map<String, T>> values,
			final ValueReader<T> reader) throws IOException {
		final int missions = in.readInt();
		for (int i = 0; i < missions; i++) {
			final Map<String, T> mission = new HashMap<>();
			values.put(key(in.readUTF()), mission);
			final int entries = in.readInt();
			for (int j = 0; j < entries; j++) {
				final String key = in.readUTF();
				mission.put(key(key), reader.read(in));
			}
		}
	}
}
