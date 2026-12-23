package com.etheller.warsmash.launcher;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.etheller.warsmash.util.KeptFile;
import com.etheller.warsmash.util.ProgramLock;

/**
 * A profile's Options.dat, which the game's Options menu and the launcher's Options page both change. Each holds the
 * settings while it is open, so a save only writes the settings its holder changed over what the file has by then.
 */
public final class OptionsFile {
	private final File file;
	private Map<String, Integer> known = new LinkedHashMap<>();

	public OptionsFile(final File file) {
		this.file = file;
	}

	/** The settings of the file; of a damaged one without a copy, those before the damage. */
	public Map<String, Integer> read() {
		this.known = load();
		return new LinkedHashMap<>(this.known);
	}

	/** Writes what changed in these values since they were read, and puts in them what others have changed. */
	public void save(final Map<String, Integer> values) throws IOException {
		try (ProgramLock lock = KeptFile.lock(this.file)) {
			final Map<String, Integer> merged = load();
			final Set<String> keys = new HashSet<>(this.known.keySet());
			keys.addAll(values.keySet());
			for (final String key : keys) {
				final Integer value = values.get(key);
				if (Objects.equals(value, this.known.get(key))) {
					continue;
				}
				if (value == null) {
					merged.remove(key);
				}
				else {
					merged.put(key, value);
				}
			}
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			final DataOutputStream out = new DataOutputStream(bytes);
			out.writeInt(merged.size());
			for (final Map.Entry<String, Integer> entry : merged.entrySet()) {
				out.writeUTF(entry.getKey());
				out.writeInt(entry.getValue());
			}
			KeptFile.write(this.file, bytes.toByteArray(), in -> parse(in, new LinkedHashMap<>()));
			this.known = merged;
			values.keySet().retainAll(merged.keySet());
			values.putAll(merged);
		}
	}

	private Map<String, Integer> load() {
		final Map<String, Integer> found = new LinkedHashMap<>();
		final Map<String, Integer> whole = KeptFile.read(this.file, in -> {
			found.clear();
			return parse(in, found);
		});
		return whole != null ? whole : found;
	}

	private static Map<String, Integer> parse(final DataInputStream in, final Map<String, Integer> into)
			throws IOException {
		final int count = in.readInt();
		for (int i = 0; i < count; i++) {
			final String key = in.readUTF();
			into.put(key, in.readInt());
		}
		return into;
	}
}
