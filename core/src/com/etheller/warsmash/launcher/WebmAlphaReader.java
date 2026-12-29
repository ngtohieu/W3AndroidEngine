package com.etheller.warsmash.launcher;

import java.io.BufferedInputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;

/**
 * Reads the frames of a WebM video with transparency. Such a file keeps the transparency of each picture as a second
 * VP9 stream beside the colour one (the block's "additional" data), which Android's own readers leave out.
 */
public final class WebmAlphaReader implements Closeable {
	/** One picture: the colour frame and, where the file has one, the frame holding its transparency as brightness. */
	public static final class Frame {
		public final long millis;
		public final boolean key;
		public final byte[] color;
		public final byte[] alpha;

		Frame(final long millis, final boolean key, final byte[] color, final byte[] alpha) {
			this.millis = millis;
			this.key = key;
			this.color = color;
			this.alpha = alpha;
		}
	}

	private static final int SEGMENT = 0x18538067;
	private static final int INFO = 0x1549A966;
	private static final int TIMECODE_SCALE = 0x2AD7B1;
	private static final int TRACKS = 0x1654AE6B;
	private static final int TRACK_ENTRY = 0xAE;
	private static final int TRACK_NUMBER = 0xD7;
	private static final int TRACK_TYPE = 0x83;
	private static final int CLUSTER = 0x1F43B675;
	private static final int TIMECODE = 0xE7;
	private static final int SIMPLE_BLOCK = 0xA3;
	private static final int BLOCK_GROUP = 0xA0;
	private static final int BLOCK = 0xA1;
	private static final int BLOCK_ADDITIONS = 0x75A1;
	private static final int BLOCK_MORE = 0xA6;
	private static final int BLOCK_ADDITIONAL = 0xA5;
	private static final int REFERENCE_BLOCK = 0xFB;
	private static final int LARGEST_FRAME = 16 * 1024 * 1024;

	private final DataInputStream in;
	private long scale = 1_000_000;
	private long clusterTime;
	private int videoTrack = 1;
	private int entryNumber;

	public WebmAlphaReader(final InputStream stream) {
		this.in = new DataInputStream(new BufferedInputStream(stream, 1 << 16));
	}

	/** The next picture of the video, or null at the end of the file. */
	public Frame next() throws IOException {
		while (true) {
			final int first = this.in.read();
			if (first < 0) {
				return null;
			}
			try {
				final int id = (int) number(first, true);
				final long size = number(this.in.readUnsignedByte(), false);
				switch (id) {
				case SEGMENT:
				case INFO:
				case TRACKS:
				case TRACK_ENTRY:
				case CLUSTER:
					// Read on into the element's children.
					break;
				case TIMECODE_SCALE:
					this.scale = unsigned(size);
					break;
				case TRACK_NUMBER:
					this.entryNumber = (int) unsigned(size);
					break;
				case TRACK_TYPE:
					if (unsigned(size) == 1) {
						this.videoTrack = this.entryNumber;
					}
					break;
				case TIMECODE:
					this.clusterTime = unsigned(size);
					break;
				case SIMPLE_BLOCK: {
					final Frame frame = block(bytes(size), null, null);
					if (frame != null) {
						return frame;
					}
					break;
				}
				case BLOCK_GROUP: {
					final Frame frame = group(size);
					if (frame != null) {
						return frame;
					}
					break;
				}
				default:
					skip(size);
					break;
				}
			}
			catch (final EOFException e) {
				return null;
			}
		}
	}

	private Frame group(final long size) throws IOException {
		byte[] block = null;
		byte[] alpha = null;
		boolean key = true;
		long left = size;
		while (left > 0) {
			final Element element = element();
			left -= element.header + element.size;
			if (element.id == BLOCK) {
				block = bytes(element.size);
			}
			else if ((element.id == BLOCK_ADDITIONS) || (element.id == BLOCK_MORE)) {
				// Its children follow and are counted on their own.
				left += element.size;
			}
			else if (element.id == BLOCK_ADDITIONAL) {
				alpha = bytes(element.size);
			}
			else {
				key &= element.id != REFERENCE_BLOCK;
				skip(element.size);
			}
		}
		return block == null ? null : block(block, alpha, key);
	}

	private Frame block(final byte[] block, final byte[] alpha, final Boolean key) throws IOException {
		int length = 1;
		while ((length <= 8) && ((block[0] & (0x80 >> (length - 1))) == 0)) {
			length++;
		}
		long track = block[0] & (0xFF >> length);
		for (int i = 1; i < length; i++) {
			track = (track << 8) | (block[i] & 0xFF);
		}
		final int header = length + 3;
		if ((track != this.videoTrack) || (block.length <= header)) {
			return null;
		}
		final int relative = (short) (((block[length] & 0xFF) << 8) | (block[length + 1] & 0xFF));
		final int flags = block[length + 2] & 0xFF;
		if ((flags & 0x06) != 0) {
			throw new IOException("Laced video frames are not read");
		}
		final byte[] color = new byte[block.length - header];
		System.arraycopy(block, header, color, 0, color.length);
		final long millis = ((this.clusterTime + relative) * this.scale) / 1_000_000;
		return new Frame(millis, key != null ? key : (flags & 0x80) != 0, color, alpha);
	}

	private static final class Element {
		int id;
		long size;
		int header;
	}

	private Element element() throws IOException {
		final Element element = new Element();
		final int first = this.in.readUnsignedByte();
		element.id = (int) number(first, true);
		final int second = this.in.readUnsignedByte();
		element.size = number(second, false);
		element.header = width(first) + width(second);
		return element;
	}

	private static int width(final int first) {
		return Integer.numberOfLeadingZeros(first) - 23;
	}

	/** An EBML variable length number; identifiers keep their length marker. */
	private long number(final int first, final boolean marker) throws IOException {
		if (first == 0) {
			throw new IOException("Not a WebM file");
		}
		final int length = width(first);
		long value = marker ? first : first & (0xFF >> length);
		boolean unknown = !marker && (value == (0xFF >> length));
		for (int i = 1; i < length; i++) {
			final int next = this.in.readUnsignedByte();
			unknown &= next == 0xFF;
			value = (value << 8) | next;
		}
		// An element of unknown size is only ever one whose children are read.
		return unknown ? 0 : value;
	}

	private long unsigned(final long size) throws IOException {
		long value = 0;
		for (long i = 0; i < size; i++) {
			value = (value << 8) | this.in.readUnsignedByte();
		}
		return value;
	}

	private byte[] bytes(final long size) throws IOException {
		if ((size <= 0) || (size > LARGEST_FRAME)) {
			throw new IOException("Bad WebM element size " + size);
		}
		final byte[] bytes = new byte[(int) size];
		this.in.readFully(bytes);
		return bytes;
	}

	private void skip(final long size) throws IOException {
		long left = size;
		while (left > 0) {
			final long skipped = this.in.skip(left);
			if (skipped <= 0) {
				this.in.readUnsignedByte();
				left--;
			}
			else {
				left -= skipped;
			}
		}
	}

	@Override
	public void close() throws IOException {
		this.in.close();
	}
}
