package com.etheller.warsmash.datasources;

import java.nio.charset.StandardCharsets;
import java.util.AbstractList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.RandomAccess;

/**
 * A list of paths kept as the bytes of one block of text and the positions in it: the 175 thousand paths of the game
 * data take a fraction of what the same number of strings do, and they are only read one at a time. The paths are
 * listed folder by folder, so each one is kept as the part that differs from the path before it, in blocks of
 * {@link #BLOCK} that start with a whole path.
 */
final class PackedPaths extends AbstractList<String> implements RandomAccess {
	private static final int BLOCK_BITS = 4;
	private static final int BLOCK = 1 << BLOCK_BITS;

	private final byte[] bytes;
	/** Position of each block's first byte. */
	private final int[] blockStarts;
	private final int size;
	/** The length of the longest path in bytes. */
	private final int longest;

	private PackedPaths(final byte[] bytes, final int[] blockStarts, final int size, final int longest) {
		this.bytes = bytes;
		this.blockStarts = blockStarts;
		this.size = size;
		this.longest = longest;
	}

	static PackedPaths of(final List<String> paths) {
		final Builder builder = new Builder(paths.size());
		for (final String path : paths) {
			builder.add(path);
		}
		return builder.build();
	}

	@Override
	public String get(final int index) {
		if ((index < 0) || (index >= this.size)) {
			throw new IndexOutOfBoundsException(String.valueOf(index));
		}
		final Reader reader = new Reader(index & ~(BLOCK - 1));
		for (int i = index & (BLOCK - 1); i > 0; i--) {
			reader.skip();
		}
		return reader.next();
	}

	@Override
	public int size() {
		return this.size;
	}

	/** Reads the paths one after another, without going back to the start of the block for each. */
	@Override
	public Iterator<String> iterator() {
		return new Iterator<String>() {
			private final Reader reader = new Reader(0);
			private int index;

			@Override
			public boolean hasNext() {
				return this.index < PackedPaths.this.size;
			}

			@Override
			public String next() {
				if (!hasNext()) {
					throw new NoSuchElementException();
				}
				this.index++;
				return this.reader.next();
			}
		};
	}

	/** The paths from one, which must begin a block, onwards. */
	private final class Reader {
		private final byte[] path = new byte[PackedPaths.this.longest];
		private int index;
		private int position;
		private int length;

		Reader(final int first) {
			this.index = first;
			this.position = (first >> BLOCK_BITS) < PackedPaths.this.blockStarts.length
					? PackedPaths.this.blockStarts[first >> BLOCK_BITS]
					: PackedPaths.this.bytes.length;
		}

		String next() {
			skip();
			return new String(this.path, 0, this.length, StandardCharsets.UTF_8);
		}

		void skip() {
			final byte[] bytes = PackedPaths.this.bytes;
			final int shared = (this.index & (BLOCK - 1)) == 0 ? 0 : readCount();
			final int suffix = readCount();
			System.arraycopy(bytes, this.position, this.path, shared, suffix);
			this.position += suffix;
			this.length = shared + suffix;
			this.index++;
		}

		private int readCount() {
			final byte[] bytes = PackedPaths.this.bytes;
			int value = 0;
			int shift = 0;
			int b;
			do {
				b = bytes[this.position++];
				value |= (b & 0x7F) << shift;
				shift += 7;
			}
			while ((b & 0x80) != 0);
			return value;
		}
	}

	static final class Builder {
		private byte[] bytes = new byte[1 << 16];
		private int[] blockStarts;
		private int used;
		private int count;
		private byte[] last = new byte[0];
		private int longest;

		Builder(final int expected) {
			this.blockStarts = new int[(Math.max(16, expected) >> BLOCK_BITS) + 1];
		}

		void add(final String path) {
			final byte[] encoded = path.getBytes(StandardCharsets.UTF_8);
			int shared = 0;
			if ((this.count & (BLOCK - 1)) == 0) {
				if ((this.count >> BLOCK_BITS) >= this.blockStarts.length) {
					this.blockStarts = Arrays.copyOf(this.blockStarts, this.blockStarts.length * 2);
				}
				this.blockStarts[this.count >> BLOCK_BITS] = this.used;
			}
			else {
				final int most = Math.min(encoded.length, this.last.length);
				while ((shared < most) && (encoded[shared] == this.last[shared])) {
					shared++;
				}
			}
			final int suffix = encoded.length - shared;
			ensure(10 + suffix);
			if ((this.count & (BLOCK - 1)) != 0) {
				writeCount(shared);
			}
			writeCount(suffix);
			System.arraycopy(encoded, shared, this.bytes, this.used, suffix);
			this.used += suffix;
			this.last = encoded;
			this.longest = Math.max(this.longest, encoded.length);
			this.count++;
		}

		private void ensure(final int more) {
			if ((this.used + more) > this.bytes.length) {
				this.bytes = Arrays.copyOf(this.bytes, Math.max(this.bytes.length * 2, this.used + more));
			}
		}

		private void writeCount(int value) {
			while ((value & ~0x7F) != 0) {
				this.bytes[this.used++] = (byte) ((value & 0x7F) | 0x80);
				value >>>= 7;
			}
			this.bytes[this.used++] = (byte) value;
		}

		int size() {
			return this.count;
		}

		PackedPaths build() {
			final int blocks = (this.count + BLOCK - 1) >> BLOCK_BITS;
			return new PackedPaths(Arrays.copyOf(this.bytes, this.used), Arrays.copyOf(this.blockStarts, blocks),
					this.count, this.longest);
		}
	}
}
