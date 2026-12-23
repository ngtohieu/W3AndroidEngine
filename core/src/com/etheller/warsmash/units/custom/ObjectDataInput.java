package com.etheller.warsmash.units.custom;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import com.etheller.warsmash.util.War3ID;

/**
 * An object data file read in blocks: the stream of a map's archive goes through a channel for every call, and the texts
 * are most of a big file.
 */
final class ObjectDataInput {
	/** The file is cut, or holds something from which on the rest of it cannot be made out. */
	static final class DamagedException extends IOException {
		private static final long serialVersionUID = 1L;

		private DamagedException(final String message) {
			super(message);
		}
	}

	private final InputStream stream;
	private final byte[] block = new byte[1 << 16];
	private int next;
	private int end;
	private long before;
	private War3ID object;

	ObjectDataInput(final InputStream stream) {
		this.stream = stream;
	}

	/** The object that the bytes read from here on belong to, for the messages. */
	void at(final War3ID object) {
		this.object = object;
	}

	DamagedException damaged(final String what) {
		return new DamagedException("what follows byte " + (this.before + this.next)
				+ (this.object == null ? "" : ", in object " + this.object) + " is not read: " + what);
	}

	private boolean fill() throws IOException {
		this.before += this.end;
		this.next = 0;
		this.end = Math.max(0, this.stream.read(this.block));
		return this.end > 0;
	}

	private int read() throws IOException {
		if ((this.next == this.end) && !fill()) {
			throw damaged("the file ends here");
		}
		return this.block[this.next++] & 0xFF;
	}

	int readInt() throws IOException {
		final int at = this.next;
		if ((this.end - at) >= 4) {
			this.next = at + 4;
			return (this.block[at] & 0xFF) | ((this.block[at + 1] & 0xFF) << 8) | ((this.block[at + 2] & 0xFF) << 16)
					| (this.block[at + 3] << 24);
		}
		return read() | (read() << 8) | (read() << 16) | (read() << 24);
	}

	int readCount(final String what) throws IOException {
		final int count = readInt();
		if (count < 0) {
			throw damaged(count + " " + what);
		}
		return count;
	}

	int readIdValue() throws IOException {
		return Integer.reverseBytes(readInt());
	}

	War3ID readId(final String what) throws IOException {
		final int value = readIdValue();
		if (value == 0) {
			throw damaged("no id for the " + what);
		}
		return new War3ID(value);
	}

	/** A text: UTF-8 up to its terminating zero byte. */
	String readString(final War3ID field) throws IOException {
		byte[] start = null;
		while (true) {
			int zero = this.next;
			while ((zero < this.end) && (this.block[zero] != 0)) {
				zero++;
			}
			final int from = this.next;
			final int length = zero - from;
			if ((zero < this.end) && (start == null)) {
				this.next = zero + 1;
				return new String(this.block, from, length, StandardCharsets.UTF_8);
			}
			final int kept = start == null ? 0 : start.length;
			start = start == null ? new byte[length] : Arrays.copyOf(start, kept + length);
			System.arraycopy(this.block, from, start, kept, length);
			this.next = zero;
			if (zero < this.end) {
				this.next++;
				return new String(start, StandardCharsets.UTF_8);
			}
			if (!fill()) {
				throw damaged("the file ends inside the text of field " + field + ", " + start.length + " bytes long");
			}
		}
	}
}
