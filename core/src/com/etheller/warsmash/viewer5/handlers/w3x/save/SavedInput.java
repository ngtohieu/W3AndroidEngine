package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.DataInput;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;

/**
 * Reads what a {@link java.io.DataOutput} wrote, as {@link DataInputStream} does, from an array of its own: the streams
 * of the class library take a lock for every byte or number, which was half of the time a save took to load.
 */
final class SavedInput implements DataInput {
	private static final int ROOM = 1 << 16;
	/** Null when everything is in the buffer already. */
	private final InputStream in;
	private final byte[] buffer;
	private int position;
	private int limit;

	SavedInput(final InputStream in) {
		this.in = in;
		this.buffer = new byte[ROOM];
	}

	SavedInput(final byte[] bytes) {
		this.in = null;
		this.buffer = bytes;
		this.limit = bytes.length;
	}

	/** Where the next that many bytes begin in the buffer; they count as read. */
	private int take(final int count) throws IOException {
		if ((this.limit - this.position) < count) {
			fill(count);
		}
		final int at = this.position;
		this.position = at + count;
		return at;
	}

	private void fill(final int count) throws IOException {
		if (this.in == null) {
			throw new EOFException();
		}
		final int left = this.limit - this.position;
		System.arraycopy(this.buffer, this.position, this.buffer, 0, left);
		this.position = 0;
		this.limit = left;
		while (this.limit < count) {
			final int read = this.in.read(this.buffer, this.limit, this.buffer.length - this.limit);
			if (read < 0) {
				throw new EOFException();
			}
			this.limit += read;
		}
	}

	@Override
	public int readInt() throws IOException {
		final int at = take(4);
		final byte[] b = this.buffer;
		return (b[at] << 24) | ((b[at + 1] & 0xFF) << 16) | ((b[at + 2] & 0xFF) << 8) | (b[at + 3] & 0xFF);
	}

	@Override
	public long readLong() throws IOException {
		final long high = readInt();
		return (high << 32) | (readInt() & 0xFFFFFFFFL);
	}

	@Override
	public float readFloat() throws IOException {
		return Float.intBitsToFloat(readInt());
	}

	@Override
	public double readDouble() throws IOException {
		return Double.longBitsToDouble(readLong());
	}

	@Override
	public short readShort() throws IOException {
		final int at = take(2);
		return (short) ((this.buffer[at] << 8) | (this.buffer[at + 1] & 0xFF));
	}

	@Override
	public char readChar() throws IOException {
		return (char) readShort();
	}

	@Override
	public int readUnsignedShort() throws IOException {
		return readShort() & 0xFFFF;
	}

	@Override
	public byte readByte() throws IOException {
		return this.buffer[take(1)];
	}

	@Override
	public int readUnsignedByte() throws IOException {
		return readByte() & 0xFF;
	}

	@Override
	public boolean readBoolean() throws IOException {
		return readByte() != 0;
	}

	@Override
	public String readUTF() throws IOException {
		return DataInputStream.readUTF(this);
	}

	@Override
	public void readFully(final byte[] bytes) throws IOException {
		readFully(bytes, 0, bytes.length);
	}

	@Override
	public void readFully(final byte[] bytes, final int offset, final int length) throws IOException {
		final int buffered = Math.min(length, this.limit - this.position);
		System.arraycopy(this.buffer, this.position, bytes, offset, buffered);
		this.position += buffered;
		int done = buffered;
		if ((done < length) && (this.in == null)) {
			throw new EOFException();
		}
		while (done < length) {
			final int read = this.in.read(bytes, offset + done, length - done);
			if (read < 0) {
				throw new EOFException();
			}
			done += read;
		}
	}

	@Override
	public int skipBytes(final int count) throws IOException {
		final int skipped = Math.max(0, Math.min(count, this.limit - this.position));
		this.position += skipped;
		return skipped;
	}

	@Override
	public String readLine() {
		throw new UnsupportedOperationException("a save has no lines");
	}
}
