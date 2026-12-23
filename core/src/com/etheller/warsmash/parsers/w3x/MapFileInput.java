package com.etheller.warsmash.parsers.w3x;

import java.io.IOException;
import java.io.InputStream;

import com.etheller.warsmash.util.ParseUtils;
import com.etheller.warsmash.util.StreamBytes;
import com.etheller.warsmash.util.War3ID;

/**
 * The bytes of one of a map's files, read whole: what is read past the end is an error that names the file, the byte
 * and the entry it stands in, and no count the file gives can ask for more than the file holds.
 */
public final class MapFileInput {
	/** A place from which on a file does not read. */
	public static final class DamagedException extends IOException {
		private static final long serialVersionUID = 1L;

		DamagedException(final String message) {
			super(message);
		}
	}

	private final String file;
	private final byte[] bytes;
	private int next;
	private Integer version;
	private String entry;
	private int entryIndex;

	/** Reads the rest of the stream, which the caller closes. */
	public MapFileInput(final String file, final InputStream stream) throws IOException {
		this(file, StreamBytes.readAll(stream));
	}

	public MapFileInput(final String file, final byte[] bytes) {
		this.file = file;
		this.bytes = bytes;
	}

	/** Reads the version of the file, which errors name from then on. */
	public int readVersion() throws DamagedException {
		this.version = readInt();
		return this.version;
	}

	/** What is read next, for the errors: the entry of that number, or a part of the file when the number is below 0. */
	public void at(final String entry, final int index) {
		this.entry = entry;
		this.entryIndex = index;
	}

	/** The error of a file that does not read from here on. */
	public DamagedException damaged(final String reason) {
		return damagedAt(this.next, reason);
	}

	private DamagedException damagedAt(final int position, final String reason) {
		return new DamagedException(this.file + (this.version == null ? "" : " (version " + this.version + ")")
				+ ": what follows byte " + position
				+ (this.entry == null ? ""
						: ", in " + this.entry + (this.entryIndex < 0 ? "" : " " + this.entryIndex) + ",")
				+ " is not read: " + reason);
	}

	/** Checks that so many bytes follow, before anything is made for them. */
	public void need(final long count) throws DamagedException {
		if (count > remaining()) {
			throw damagedAt(this.bytes.length, "the file ends here, " + (count - remaining()) + " bytes too early");
		}
	}

	public int remaining() {
		return this.bytes.length - this.next;
	}

	public int position() {
		return this.next;
	}

	/** Goes back to a place that was read before. */
	public void backTo(final int position) {
		this.next = position;
		this.entry = null;
	}

	public int readInt() throws DamagedException {
		need(4);
		final byte[] bytes = this.bytes;
		final int at = this.next;
		this.next = at + 4;
		return (bytes[at] & 0xFF) | ((bytes[at + 1] & 0xFF) << 8) | ((bytes[at + 2] & 0xFF) << 16)
				| (bytes[at + 3] << 24);
	}

	public long readUInt32() throws DamagedException {
		return readInt() & 0xFFFFFFFFL;
	}

	public float readFloat() throws DamagedException {
		return Float.intBitsToFloat(readInt());
	}

	public int readUInt16() throws DamagedException {
		need(2);
		return (this.bytes[this.next++] & 0xFF) | ((this.bytes[this.next++] & 0xFF) << 8);
	}

	public short readUInt8() throws DamagedException {
		need(1);
		return (short) (this.bytes[this.next++] & 0xFF);
	}

	public War3ID readId() throws DamagedException {
		return new War3ID(Integer.reverseBytes(readInt()));
	}

	/** A text up to its zero byte, or up to the end of a file that ends without one. */
	public String readString() {
		final int start = this.next;
		int end = start;
		while ((end < this.bytes.length) && (this.bytes[end] != 0)) {
			end++;
		}
		this.next = Math.min(end + 1, this.bytes.length);
		return new String(this.bytes, start, end - start, ParseUtils.UTF8);
	}

	/** A text that has its zero byte. */
	public String readEndedString() throws DamagedException {
		final int start = this.next;
		final String text = readString();
		if ((this.next == start) || (this.bytes[this.next - 1] != 0)) {
			throw damaged("the file ends here, inside a text");
		}
		return text;
	}

	public void readFloats(final float[] values) throws DamagedException {
		for (int i = 0; i < values.length; i++) {
			values[i] = readFloat();
		}
	}

	public void readInts(final int[] values) throws DamagedException {
		for (int i = 0; i < values.length; i++) {
			values[i] = readInt();
		}
	}

	public int[] readInts(final int count) throws DamagedException {
		if (count < 0) {
			throw damaged("a negative count of values: " + count);
		}
		need(count * 4L);
		final int[] values = new int[count];
		readInts(values);
		return values;
	}

	public void readUInt32s(final long[] values) throws DamagedException {
		for (int i = 0; i < values.length; i++) {
			values[i] = readUInt32();
		}
	}

	public void readUInt8s(final short[] values) throws DamagedException {
		need(values.length);
		for (int i = 0; i < values.length; i++) {
			values[i] = (short) (this.bytes[this.next++] & 0xFF);
		}
	}
}
