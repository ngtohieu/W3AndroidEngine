package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import com.etheller.interpreter.ast.util.JassStrings;
import com.etheller.warsmash.util.Log;

/**
 * SyncStored*: the value one machine holds in a game cache, carried to every machine as a sync command of the player
 * that called it, so all caches end up with the same value at the same step. A value is cut into chunks that fit a sync
 * command; the chunks of one player arrive in order, and the value is applied when the last one is in. The data of
 * DzSyncData, which may be longer than a sync command takes, goes the same way to the handlers of its prefix.
 */
public final class CGameCacheSync {
	/** The first character is one no script's prefix may start with (BlzSendSyncData refuses it). */
	public static final String PREFIX = "\u0001gamecache";
	/** What a sync command of this kind may carry: the chunk and its position. */
	public static final int MAX_DATA_BYTES = 512;
	private static final int CHUNK_CHARS = 400;
	private static final int MAX_VALUE_CHARS = 16 * 1024;
	/** The most chunks a receiver takes of one value; no text a script can put together needs as many. */
	private static final int MAX_CHUNKS = 16 * 1024;

	/** Data of this kind that is no part of a value starts with one of these, never with a digit. */
	public static final String READY = "ready ";
	/** The player's machine is away from the game, or back in it: said by the turns, so that a replay says it too. */
	public static final String AWAY = "away";
	public static final String BACK = "back";
	/** Said once before the first step: the game is played on several machines. */
	public static final String SHARED = "shared";

	private static final byte INTEGER = 0;
	private static final byte REAL = 1;
	private static final byte BOOLEAN = 2;
	private static final byte STRING = 3;
	private static final byte UNIT = 4;
	private static final byte SCRIPT_DATA = 5;

	private CGameCacheSync() {
	}

	public static boolean isCacheSync(final String prefix) {
		return PREFIX.equals(prefix);
	}

	/** The chunks to send for the local value of an integer, or none when this machine holds no such value. */
	public static List<String> integer(final CGameCache cache, final String mission, final String key) {
		final Integer value = cache == null ? null : cache.getInteger(mission, key);
		return value == null ? new ArrayList<>() : encode(INTEGER, cache, mission, key, out -> out.writeInt(value));
	}

	public static List<String> real(final CGameCache cache, final String mission, final String key) {
		final Float value = cache == null ? null : cache.getReal(mission, key);
		return value == null ? new ArrayList<>() : encode(REAL, cache, mission, key, out -> out.writeFloat(value));
	}

	public static List<String> bool(final CGameCache cache, final String mission, final String key) {
		final Boolean value = cache == null ? null : cache.getBoolean(mission, key);
		return value == null ? new ArrayList<>() : encode(BOOLEAN, cache, mission, key, out -> out.writeBoolean(value));
	}

	public static List<String> string(final CGameCache cache, final String mission, final String key) {
		final String value = cache == null ? null : cache.getString(mission, key);
		return value == null ? new ArrayList<>() : encode(STRING, cache, mission, key, out -> out.writeUTF(value));
	}

	public static List<String> unit(final CGameCache cache, final String mission, final String key) {
		final CStoredUnit value = cache == null ? null : cache.getUnit(mission, key);
		return value == null ? new ArrayList<>() : encode(UNIT, cache, mission, key, value::write);
	}

	/** The chunks to send for data of a script under a prefix of its own, however long the data are. */
	public static List<String> scriptData(final String prefix, final String data) {
		return encode(MAX_CHUNKS * CHUNK_CHARS, out -> {
			out.writeByte(SCRIPT_DATA);
			out.writeUTF(prefix);
			out.write(JassStrings.toBytes(data));
		});
	}

	private interface ValueWriter {
		void write(DataOutputStream out) throws IOException;
	}

	private static List<String> encode(final byte type, final CGameCache cache, final String mission, final String key,
			final ValueWriter writer) {
		return encode(MAX_VALUE_CHARS, out -> {
			out.writeByte(type);
			out.writeUTF(cache.getFileName());
			out.writeUTF(mission == null ? "" : mission);
			out.writeUTF(key == null ? "" : key);
			writer.write(out);
		});
	}

	private static List<String> encode(final int maxChars, final ValueWriter writer) {
		final List<String> chunks = new ArrayList<>();
		try {
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			writer.write(new DataOutputStream(bytes));
			final String text = Base64.getEncoder().withoutPadding().encodeToString(bytes.toByteArray());
			if (text.length() > maxChars) {
				Log.warn("Synced data of " + text.length() + " characters are too long to send");
				return chunks;
			}
			final int count = (text.length() + CHUNK_CHARS - 1) / CHUNK_CHARS;
			for (int i = 0; i < count; i++) {
				chunks.add(i + "/" + count + "|"
						+ text.substring(i * CHUNK_CHARS, Math.min(text.length(), (i + 1) * CHUNK_CHARS)));
			}
		}
		catch (final IOException | RuntimeException e) {
			Log.error(e);
			chunks.clear();
		}
		return chunks;
	}

	/** What the executor of one player keeps of the chunks that came so far. */
	public static final class Receiver {
		private final StringBuilder text = new StringBuilder();
		private int next;

		/** The prefix and the data of a script that are complete with this chunk, or null; a cache's value is stored. */
		public String[] accept(final String data) {
			try {
				final int bar = data.indexOf('|');
				final int slash = data.indexOf('/');
				if ((slash < 0) || (bar < slash)) {
					reset();
					return null;
				}
				final int index = Integer.parseInt(data.substring(0, slash));
				final int count = Integer.parseInt(data.substring(slash + 1, bar));
				if (index == 0) {
					reset();
				}
				if ((index != this.next) || (count <= index) || (count > MAX_CHUNKS)) {
					reset();
					return null;
				}
				this.text.append(data, bar + 1, data.length());
				this.next++;
				if (this.next == count) {
					final String complete = this.text.toString();
					reset();
					return apply(complete);
				}
			}
			catch (final IOException | RuntimeException e) {
				reset();
				Log.error(e);
			}
			return null;
		}

		private void reset() {
			this.text.setLength(0);
			this.next = 0;
		}
	}

	private static String[] apply(final String text) throws IOException {
		final DataInputStream in = new DataInputStream(
				new ByteArrayInputStream(Base64.getDecoder().decode(text.getBytes(StandardCharsets.US_ASCII))));
		final byte type = in.readByte();
		if (type == SCRIPT_DATA) {
			final String prefix = in.readUTF();
			final byte[] data = new byte[in.available()];
			in.readFully(data);
			return new String[] { prefix, JassStrings.fromBytes(data, 0, data.length) };
		}
		final CGameCache cache = new CGameCache(in.readUTF());
		final String mission = in.readUTF();
		final String key = in.readUTF();
		switch (type) {
		case INTEGER:
			cache.storeInteger(mission, key, in.readInt());
			break;
		case REAL:
			cache.storeReal(mission, key, in.readFloat());
			break;
		case BOOLEAN:
			cache.storeBoolean(mission, key, in.readBoolean());
			break;
		case STRING:
			cache.storeString(mission, key, in.readUTF());
			break;
		case UNIT:
			cache.storeUnit(mission, key, CStoredUnit.read(in));
			break;
		default:
			break;
		}
		return null;
	}
}
