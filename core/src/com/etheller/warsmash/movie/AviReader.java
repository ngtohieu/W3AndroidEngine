package com.etheller.warsmash.movie;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.channels.WritableByteChannel;
import java.util.function.IntPredicate;

/**
 * Reads the first video stream of an AVI file frame by frame, as it is stored, for a platform decoder. The movies keep
 * one compressed frame in each chunk of the movi list, so the chunks are read in order and no index is needed. The
 * movies of the old games also carry their MP3 sound in that list, between the frames.
 */
public final class AviReader implements Closeable {
	private static final int RIFF = fourcc("RIFF");
	private static final int LIST = fourcc("LIST");
	private static final int AVI = fourcc("AVI ");
	private static final int HDRL = fourcc("hdrl");
	private static final int STRL = fourcc("strl");
	private static final int STRH = fourcc("strh");
	private static final int STRF = fourcc("strf");
	private static final int MOVI = fourcc("movi");
	private static final int VIDS = fourcc("vids");
	private static final int AUDS = fourcc("auds");
	private static final int WAVE_MP3 = 0x55;
	private static final int PICTURE_CHUNK = fourcc("00dc") >>> 16;
	private static final int BITMAP_CHUNK = fourcc("00db") >>> 16;
	private static final int SOUND_CHUNK = fourcc("00wb") >>> 16;
	private static final int VOP_START = 0x000001B6;

	private final FileChannel channel;
	private final ByteBuffer header = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
	private int codec;
	private int width;
	private int height;
	private int rate;
	private int scale;
	private int frameCount;
	private int videoStream = -1;
	private int soundStream = -1;
	private long moviStart;
	private long moviEnd;
	private long position;
	private long frame;
	/** Where the data of the frame chunk found last starts. */
	private long chunkData;
	/** The ends of the rec lists the reader is inside, innermost last. */
	private final long[] listEnds = new long[8];
	private int listDepth;

	public AviReader(final File file) throws IOException {
		this.channel = new RandomAccessFile(file, "r").getChannel();
		try {
			readHeaders();
		}
		catch (final IOException | RuntimeException e) {
			this.channel.close();
			throw e;
		}
	}

	private void readHeaders() throws IOException {
		if ((readInt(0) != RIFF) || (readInt(8) != AVI)) {
			throw new IOException("Not an AVI file");
		}
		final long end = Math.min(this.channel.size(), 8 + (readInt(4) & 0xFFFFFFFFL));
		long offset = 12;
		while ((offset + 8) <= end) {
			final int id = readInt(offset);
			final long size = readInt(offset + 4) & 0xFFFFFFFFL;
			if ((id == LIST) && (readInt(offset + 8) == HDRL)) {
				readStreamLists(offset + 12, offset + 8 + size);
			}
			else if ((id == LIST) && (readInt(offset + 8) == MOVI)) {
				this.moviStart = offset + 12;
				this.moviEnd = Math.min(end, offset + 8 + size);
				break;
			}
			offset += 8 + size + (size & 1);
		}
		if ((this.videoStream < 0) || (this.moviStart == 0)) {
			throw new IOException("No video stream");
		}
		if ((this.rate <= 0) || (this.scale <= 0)) {
			this.rate = 24;
			this.scale = 1;
		}
		this.position = this.moviStart;
	}

	private void readStreamLists(long offset, final long end) throws IOException {
		int stream = 0;
		while ((offset + 8) <= end) {
			final int id = readInt(offset);
			final long size = readInt(offset + 4) & 0xFFFFFFFFL;
			if ((id == LIST) && (readInt(offset + 8) == STRL)) {
				final int type = readStream(offset + 12, offset + 8 + size);
				if ((this.videoStream < 0) && (type == VIDS)) {
					this.videoStream = stream;
				}
				else if ((this.soundStream < 0) && (type == AUDS)) {
					this.soundStream = stream;
				}
				stream++;
			}
			offset += 8 + size + (size & 1);
		}
	}

	/** @return VIDS for the video, AUDS for MP3 sound, 0 for any other stream */
	private int readStream(long offset, final long end) throws IOException {
		boolean video = false;
		boolean sound = false;
		while ((offset + 8) <= end) {
			final int id = readInt(offset);
			final long size = readInt(offset + 4) & 0xFFFFFFFFL;
			if ((id == STRH) && (size >= 36)) {
				video = readInt(offset + 8) == VIDS;
				sound = readInt(offset + 8) == AUDS;
				if (video && (this.videoStream < 0)) {
					this.scale = readInt(offset + 8 + 20);
					this.rate = readInt(offset + 8 + 24);
					this.frameCount = readInt(offset + 8 + 32);
				}
			}
			else if ((id == STRF) && sound && (size >= 16)) {
				sound = (readInt(offset + 8) & 0xFFFF) == WAVE_MP3;
			}
			else if ((id == STRF) && video && (this.videoStream < 0) && (size >= 20)) {
				this.width = readInt(offset + 8 + 4);
				this.height = Math.abs(readInt(offset + 8 + 8));
				this.codec = readInt(offset + 8 + 16);
			}
			offset += 8 + size + (size & 1);
		}
		return video ? VIDS : sound ? AUDS : 0;
	}

	/** @return the compression four-character code of the video, VP90 for the game's movies */
	public String getCodec() {
		final char[] name = new char[4];
		for (int i = 0; i < 4; i++) {
			name[i] = (char) ((this.codec >>> (i * 8)) & 0xFF);
		}
		return new String(name);
	}

	/** Whether the video is MPEG-4 Part 2: DivX, the movies of the games before the CASC storage. */
	public boolean isMpeg4() {
		final String codec = getCodec();
		return "BLZ0".equalsIgnoreCase(codec) || "DIVX".equalsIgnoreCase(codec) || "DX50".equalsIgnoreCase(codec);
	}

	/**
	 * The headers an MPEG-4 decoder is set up with: what stands before the picture in the first frame. Empty when there
	 * are none. The frame read next stays the same.
	 */
	public byte[] videoHeader() throws IOException {
		final Mark mark = new Mark();
		rewind();
		final long size = nextFrameChunk();
		byte[] header = new byte[0];
		if (size > 0) {
			final ByteBuffer start = readStart(this.chunkData, Math.min(size, 4096));
			for (int i = 0; (i + 4) <= start.limit(); i++) {
				if (start.getInt(i) == VOP_START) {
					header = new byte[i];
					start.get(header);
					break;
				}
			}
		}
		mark.restore();
		return header;
	}

	/**
	 * Writes the MP3 sound that lies between the frames, in one piece. The frame read next stays the same.
	 *
	 * @return the bytes written, 0 when the movie has no MP3 stream
	 */
	public long writeSound(final WritableByteChannel into) throws IOException {
		if (this.soundStream < 0) {
			return 0;
		}
		final Mark mark = new Mark();
		rewind();
		long written = 0;
		for (long size; (size = nextChunk(this.soundStream, SOUND_CHUNK, SOUND_CHUNK)) >= 0;) {
			long done = 0;
			while (done < size) {
				final long moved = this.channel.transferTo(this.chunkData + done, size - done, into);
				if (moved <= 0) {
					throw new IOException("The movie ends inside its sound");
				}
				done += moved;
			}
			written += size;
		}
		mark.restore();
		return written;
	}

	private ByteBuffer readStart(final long offset, final long length) throws IOException {
		final ByteBuffer start = ByteBuffer.allocate((int) length);
		while (start.hasRemaining()) {
			if (this.channel.read(start, offset + start.position()) < 0) {
				throw new IOException("The movie ends inside a frame");
			}
		}
		start.flip();
		return start;
	}

	private void rewind() {
		this.position = this.moviStart;
		this.frame = 0;
		this.listDepth = 0;
	}

	/** Where the reader stands, to come back to. */
	private final class Mark {
		private final long position = AviReader.this.position;
		private final long frame = AviReader.this.frame;
		private final int listDepth = AviReader.this.listDepth;
		private final long[] listEnds = AviReader.this.listEnds.clone();

		void restore() {
			AviReader.this.position = this.position;
			AviReader.this.frame = this.frame;
			AviReader.this.listDepth = this.listDepth;
			System.arraycopy(this.listEnds, 0, AviReader.this.listEnds, 0, this.listEnds.length);
		}
	}

	public int getWidth() {
		return this.width;
	}

	public int getHeight() {
		return this.height;
	}

	/** @return the frames the header promises, 0 when it does not say */
	public int getFrameCount() {
		return this.frameCount;
	}

	public long getDurationMicros() {
		return frameTimeMicros(this.frameCount);
	}

	public long frameTimeMicros(final long frame) {
		return (frame * this.scale * 1000000L) / this.rate;
	}

	/**
	 * Reads the next frame of the video into the buffer, from its position up to its limit.
	 *
	 * @return the frame's number, from 0, or -1 at the end of the movie; an empty frame (the picture stays) leaves
	 *         the buffer empty
	 * @throws IOException when the frame does not fit in the buffer, or the file cannot be read
	 */
	public long readFrame(final ByteBuffer into) throws IOException {
		final long size = nextFrameChunk();
		if (size < 0) {
			return -1;
		}
		if (size > into.remaining()) {
			throw new IOException("A frame of " + size + " bytes does not fit in " + into.remaining());
		}
		final int limit = into.limit();
		into.limit(into.position() + (int) size);
		long at = this.chunkData;
		while (into.hasRemaining()) {
			final int read = this.channel.read(into, at);
			if (read < 0) {
				throw new IOException("The movie ends inside a frame");
			}
			at += read;
		}
		into.limit(limit);
		return this.frame++;
	}

	/**
	 * Moves back to the start, then on to the last key frame at or before the frame, where decoding can start; to the
	 * first frame when there is none.
	 *
	 * @param keyFrame tells a key frame by the first byte of its data
	 * @return the number of the frame read next
	 */
	public long seekKeyFrame(final long frame, final IntPredicate keyFrame) throws IOException {
		return seek(frame, (data, size) -> keyFrame.test(readByte(data)));
	}

	/** {@link #seekKeyFrame} for an MPEG-4 movie, whose frames say their kind behind their start code. */
	public long seekMpeg4KeyFrame(final long frame) throws IOException {
		return seek(frame, (data, size) -> {
			final ByteBuffer start = readStart(data, Math.min(size, 256));
			for (int i = 0; (i + 5) <= start.limit(); i++) {
				if (start.getInt(i) == VOP_START) {
					// The two top bits of the byte after it are the coding type, 0 for a picture of its own.
					return (start.get(i + 4) & 0xC0) == 0;
				}
			}
			return false;
		});
	}

	private interface KeyTest {
		boolean isKey(long data, long size) throws IOException;
	}

	private long seek(final long frame, final KeyTest keyFrame) throws IOException {
		rewind();
		Mark key = new Mark();
		while (this.frame <= frame) {
			final Mark here = new Mark();
			final long size = nextFrameChunk();
			if (size < 0) {
				break;
			}
			if ((size > 0) && keyFrame.isKey(this.chunkData, size)) {
				key = here;
			}
			this.frame++;
		}
		key.restore();
		return this.frame;
	}

	/** Moves past the next frame chunk of the video: its size, with its data at chunkData, or -1 at the end. */
	private long nextFrameChunk() throws IOException {
		return nextChunk(this.videoStream, PICTURE_CHUNK, BITMAP_CHUNK);
	}

	/** The same for the next chunk of a stream that is of one of the two kinds. */
	private long nextChunk(final int stream, final int kindA, final int kindB) throws IOException {
		final int wanted = chunkNumber(stream);
		while (true) {
			while ((this.listDepth > 0) && (this.position >= this.listEnds[this.listDepth - 1])) {
				this.listDepth--;
			}
			if ((this.position + 8) > this.moviEnd) {
				return -1;
			}
			final int id = readInt(this.position);
			final long size = readInt(this.position + 4) & 0xFFFFFFFFL;
			if (id == LIST) {
				if (this.listDepth < this.listEnds.length) {
					this.listEnds[this.listDepth++] = this.position + 8 + size;
				}
				this.position += 12;
				continue;
			}
			final long data = this.position + 8;
			this.position = data + size + (size & 1);
			if ((id & 0xFFFF) != wanted) {
				continue;
			}
			final int kind = id >>> 16;
			if ((kind != kindA) && (kind != kindB)) {
				continue;
			}
			this.chunkData = data;
			return size;
		}
	}

	/** The two digits a chunk of the stream starts with. */
	private static int chunkNumber(final int stream) {
		return ('0' + (stream / 10)) | (('0' + (stream % 10)) << 8);
	}

	private int readByte(final long offset) throws IOException {
		this.header.clear().limit(1);
		while (this.header.hasRemaining()) {
			if (this.channel.read(this.header, offset) < 0) {
				throw new IOException("The movie ends early");
			}
		}
		return this.header.get(0) & 0xFF;
	}

	private int readInt(final long offset) throws IOException {
		this.header.clear().limit(4);
		long at = offset;
		while (this.header.hasRemaining()) {
			if (this.channel.read(this.header, at) < 0) {
				throw new IOException("The movie ends early");
			}
			at = offset + this.header.position();
		}
		return this.header.getInt(0);
	}

	private static int fourcc(final String name) {
		return name.charAt(0) | (name.charAt(1) << 8) | (name.charAt(2) << 16) | (name.charAt(3) << 24);
	}

	@Override
	public void close() throws IOException {
		this.channel.close();
	}
}
