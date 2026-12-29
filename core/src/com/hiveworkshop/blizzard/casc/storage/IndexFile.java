package com.hiveworkshop.blizzard.casc.storage;

import java.io.IOException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;

import com.hiveworkshop.blizzard.casc.Key;
import com.hiveworkshop.blizzard.casc.nio.HashMismatchException;
import com.hiveworkshop.blizzard.casc.nio.LittleHashBlockProcessor;
import com.hiveworkshop.blizzard.casc.nio.MalformedCASCStructureException;

public class IndexFile {
	/**
	 * Alignment of the index entry block in bytes.
	 */
	private static final int ENTRY_BLOCK_ALIGNMENT = 16;

	private int bucketIndex;

	private int fileSizeLength;

	private int dataOffsetLength;

	private int encodingKeyLength;

	private int dataFileSizeBits;

	private long dataSizeMaximum;

	/**
	 * The entries as flat arrays, sorted by key as in the file: an object for each of the hundred thousand entries
	 * of a game's indexes cost several times what they hold.
	 */
	private byte[] keyBytes = new byte[0];

	private long[] dataOffsets = new long[0];

	private long[] fileSizes = new long[0];

	private int entryTotal;

	public IndexFile(final ByteBuffer fileBuffer) throws IOException {
		decode(fileBuffer);
	}

	private void decode(final ByteBuffer fileBuffer) throws IOException {
		final ByteBuffer sourceBuffer = fileBuffer.slice();

		// decode header

		final LittleHashBlockProcessor hashBlockProcessor = new LittleHashBlockProcessor();

		final ByteBuffer headerBuffer;
		try {
			headerBuffer = hashBlockProcessor.getBlock(sourceBuffer);
		} catch (final HashMismatchException e) {
			throw new MalformedCASCStructureException("header block corrupt", e);
		}

		headerBuffer.order(ByteOrder.LITTLE_ENDIAN);

		try {
			if (headerBuffer.getShort() != 7) {
				// possibly malformed
			}
			bucketIndex = Byte.toUnsignedInt(headerBuffer.get());
			if (headerBuffer.get() != 0) {
				// possibly malformed
			}
			fileSizeLength = Byte.toUnsignedInt(headerBuffer.get());
			dataOffsetLength = Byte.toUnsignedInt(headerBuffer.get());
			encodingKeyLength = Byte.toUnsignedInt(headerBuffer.get());
			dataFileSizeBits = Byte.toUnsignedInt(headerBuffer.get());
			dataSizeMaximum = headerBuffer.getLong();
		} catch (final BufferUnderflowException e) {
			throw new MalformedCASCStructureException("header block too small");
		}

		// decode entries

		final int entriesAlignmentMask = ENTRY_BLOCK_ALIGNMENT - 1;
		sourceBuffer.position((sourceBuffer.position() + entriesAlignmentMask) & ~entriesAlignmentMask);

		final ByteBuffer entryBuffer;
		try {
			entryBuffer = hashBlockProcessor.getBlock(sourceBuffer);
		} catch (final HashMismatchException e) {
			throw new MalformedCASCStructureException("entries block corrupt", e);
		}

		final int entryLength = fileSizeLength + dataOffsetLength + encodingKeyLength;
		final int entryCount = entryBuffer.remaining() / entryLength;

		this.keyBytes = new byte[entryCount * encodingKeyLength];
		this.dataOffsets = new long[entryCount];
		this.fileSizes = new long[entryCount];
		this.entryTotal = entryCount;

		final ByteBuffer decodeDataOffsetBuffer = ByteBuffer.allocate(Long.BYTES);
		final int decodeDataOffsetOffset = Long.BYTES - dataOffsetLength;
		final ByteBuffer decodeFileSizeBuffer = ByteBuffer.allocate(Long.BYTES);
		decodeFileSizeBuffer.order(ByteOrder.LITTLE_ENDIAN);
		for (int i = 0; i < entryCount; i += 1) {
			entryBuffer.get(this.keyBytes, i * encodingKeyLength, encodingKeyLength);

			entryBuffer.get(decodeDataOffsetBuffer.array(), decodeDataOffsetOffset, dataOffsetLength);
			final long dataOffset = decodeDataOffsetBuffer.getLong(0);

			entryBuffer.get(decodeFileSizeBuffer.array(), 0, fileSizeLength);
			final long fileSize = decodeFileSizeBuffer.getLong(0);

			// this can be used to detect special cross linking entries
			// if (getIndexNumber(entry.key, entry.key.length) != bucketIndex);
			// System.out.println("Bad key index: index=" + i + ", entry=" + entry + ",
			// bucket=" + getIndexNumber(entry.key, entry.key.length));

			this.dataOffsets[i] = dataOffset;
			this.fileSizes[i] = fileSize;
		}

		if (entryBuffer.hasRemaining()) {
			throw new MalformedCASCStructureException("unable to fully process entries block");
		}

		fileBuffer.position(fileBuffer.position() + sourceBuffer.position());
	}

	/** Marks the number of every data file that an entry of this index points at. */
	public void markStores(final BitSet stores) {
		for (int i = 0; i < this.entryTotal; i += 1) {
			if (this.fileSizes[i] != 0) {
				stores.set(getStoreIndex(this.dataOffsets[i]));
			}
		}
	}

	public int getBucketIndex() {
		return bucketIndex;
	}

	public int getStoreIndex(final long dataOffset) {
		return (int) (dataOffset >>> dataFileSizeBits);
	}

	public long getStoreOffset(final long dataOffset) {
		return dataOffset & ((1L << dataFileSizeBits) - 1L);
	}

	public long getDataSizeMaximum() {
		return dataSizeMaximum;
	}

	public IndexEntry getEntry(final Key encodingKey) {
		final byte[] probe = encodingKey.getKey();
		int low = 0;
		int high = this.entryTotal - 1;
		while (low <= high) {
			final int mid = (low + high) >>> 1;
			final int cmp = compareEntryKey(mid, probe);
			if (cmp < 0) {
				low = mid + 1;
			}
			else if (cmp > 0) {
				high = mid - 1;
			}
			else {
				return getEntry(mid);
			}
		}
		return null;
	}

	/** Every entry of this key; an index can list a key more than once. */
	public List<IndexEntry> getEntries(final Key encodingKey) {
		final byte[] probe = encodingKey.getKey();
		final List<IndexEntry> matches = new ArrayList<>();
		for (int i = 0; i < this.entryTotal; i++) {
			if (compareEntryKey(i, probe) == 0) {
				matches.add(getEntry(i));
			}
		}
		return matches;
	}

	/** The entry key against a key by their common length, as {@link Key#compareTo} does. */
	private int compareEntryKey(final int index, final byte[] probe) {
		final int length = Math.min(this.encodingKeyLength, probe.length);
		final int base = index * this.encodingKeyLength;
		for (int i = 0; i < length; i++) {
			final int cmp = Integer.compare(this.keyBytes[base + i] & 0xff, probe[i] & 0xff);
			if (cmp != 0) {
				return cmp;
			}
		}
		return 0;
	}

	public IndexEntry getEntry(final int index) {
		return new IndexEntry(Arrays.copyOfRange(this.keyBytes, index * this.encodingKeyLength,
				(index + 1) * this.encodingKeyLength), this.dataOffsets[index], this.fileSizes[index]);
	}

	public int getEntryCount() {
		return this.entryTotal;
	}

	public int getEncodingKeyLength() {
		return encodingKeyLength;
	}

}
