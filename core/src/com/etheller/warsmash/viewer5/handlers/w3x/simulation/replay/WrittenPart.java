package com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay;

import java.io.IOException;
import java.io.InputStream;

/**
 * A file up to its last byte that is not zero. A power loss can leave a file with the length it had and zeros where its
 * last bytes never reached the disk; read this way such a file ends there, as one that is cut off.
 */
final class WrittenPart extends InputStream {
	private final InputStream in;
	private final byte[] block = new byte[8192];
	private int next;
	private int length;
	/** Zeros read already, of which nothing says yet whether they are the file's end; given before the block. */
	private long zeros;
	/** Where in the block the zeros after its last other byte begin. */
	private int written;
	private boolean ended;

	WrittenPart(final InputStream in) {
		this.in = in;
	}

	/** Reads on until there is a byte to give, or nothing but zeros up to the end. */
	private boolean fill() throws IOException {
		while (this.next >= this.written) {
			this.zeros += this.length - this.written;
			this.next = 0;
			this.length = 0;
			this.written = 0;
			if (this.ended) {
				return false;
			}
			final int n = this.in.read(this.block);
			if (n < 0) {
				this.ended = true;
				return false;
			}
			this.length = n;
			this.written = n;
			while ((this.written > 0) && (this.block[this.written - 1] == 0)) {
				this.written--;
			}
		}
		return true;
	}

	@Override
	public int read() throws IOException {
		final byte[] one = new byte[1];
		return read(one, 0, 1) < 0 ? -1 : one[0] & 0xFF;
	}

	@Override
	public int read(final byte[] bytes, final int offset, final int count) throws IOException {
		if (count == 0) {
			return 0;
		}
		if (!fill()) {
			return -1;
		}
		if (this.zeros > 0) {
			final int n = (int) Math.min(count, this.zeros);
			java.util.Arrays.fill(bytes, offset, offset + n, (byte) 0);
			this.zeros -= n;
			return n;
		}
		final int n = Math.min(count, this.written - this.next);
		System.arraycopy(this.block, this.next, bytes, offset, n);
		this.next += n;
		return n;
	}
}
