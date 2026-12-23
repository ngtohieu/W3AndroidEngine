package com.etheller.warsmash.launcher;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;

import com.etheller.warsmash.util.AtomicFileWrite;

/**
 * What was found out by reading a file whole, kept between runs for as long as the file has the same stamp (its size,
 * its time and what else the answer depends on). A damaged cache file is made again; nothing of the player's is in it
 * alone. For one thread.
 */
final class FactsCache {
	private static final int MARK = 0x46414354;

	private static final class Facts {
		final String stamp;
		final byte[] bytes;

		Facts(final String stamp, final byte[] bytes) {
			this.stamp = stamp;
			this.bytes = bytes;
		}
	}

	private final File file;
	private final int format;
	private final Set<String> asked = new HashSet<>();
	private Map<String, Facts> facts;
	private boolean changed;

	/** @param file null keeps the facts for this run only */
	FactsCache(final File file, final int format) {
		this.file = file;
		this.format = format;
	}

	/** The facts kept for the key with this stamp, or null. */
	DataInputStream get(final String key, final String stamp) {
		if (this.facts == null) {
			this.facts = read();
		}
		this.asked.add(key);
		final Facts kept = this.facts.get(key);
		return (kept == null) || !kept.stamp.equals(stamp) ? null
				: new DataInputStream(new ByteArrayInputStream(kept.bytes));
	}

	void put(final String key, final String stamp, final byte[] bytes) {
		if (this.facts == null) {
			this.facts = read();
		}
		this.asked.add(key);
		this.facts.put(key, new Facts(stamp, bytes));
		this.changed = true;
	}

	/** Ends a listing: a key with this start that it did not ask for is of a file that is gone, and is dropped. */
	void keep(final String listed) {
		if (this.facts != null) {
			this.changed |= this.facts.keySet().removeIf(key -> key.startsWith(listed) && !this.asked.contains(key));
		}
		this.asked.clear();
		if (!this.changed || (this.file == null)) {
			return;
		}
		this.changed = false;
		try {
			this.file.getAbsoluteFile().getParentFile().mkdirs();
			AtomicFileWrite.sweep(this.file, ".tmp");
			AtomicFileWrite.write(this.file, toBytes());
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to keep " + this.file, e);
		}
	}

	private byte[] toBytes() throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final DataOutputStream out = new DataOutputStream(bytes);
		out.writeInt(MARK);
		out.writeInt(this.format);
		out.writeInt(this.facts.size());
		for (final Map.Entry<String, Facts> entry : this.facts.entrySet()) {
			out.writeUTF(entry.getKey());
			out.writeUTF(entry.getValue().stamp);
			out.writeInt(entry.getValue().bytes.length);
			out.write(entry.getValue().bytes);
		}
		final CRC32 crc = new CRC32();
		crc.update(bytes.toByteArray());
		out.writeInt((int) crc.getValue());
		return bytes.toByteArray();
	}

	private Map<String, Facts> read() {
		final Map<String, Facts> read = new HashMap<>();
		if ((this.file == null) || !this.file.isFile()) {
			return read;
		}
		try {
			final byte[] bytes = Files.readAllBytes(this.file.toPath());
			final int length = Math.max(0, bytes.length - 4);
			final CRC32 crc = new CRC32();
			crc.update(bytes, 0, length);
			final DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
			if ((in.readInt() != MARK) || (in.readInt() != this.format) || ((int) crc.getValue() != new DataInputStream(
					new ByteArrayInputStream(bytes, length, 4)).readInt())) {
				return read;
			}
			final int count = in.readInt();
			for (int i = 0; i < count; i++) {
				final String key = in.readUTF();
				final String stamp = in.readUTF();
				final byte[] kept = new byte[in.readInt()];
				in.readFully(kept);
				read.put(key, new Facts(stamp, kept));
			}
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to read " + this.file, e);
		}
		return read;
	}
}
