package com.etheller.warsmash.testing;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import mpq.HashLookup;
import mpq.util.Cryption;

/** Archives made by tests. */
public final class TestArchive {
	private TestArchive() {
	}

	/** An MPQ of version 0 in which every file is stored whole. */
	public static byte[] archive(final Map<String, byte[]> files) {
		int hashCount = 16;
		while (hashCount < (files.size() + 1) * 2) {
			hashCount *= 2;
		}
		final long[] hashes = new long[hashCount];
		final int[] blocks = new int[hashCount];
		java.util.Arrays.fill(hashes, -1L);
		java.util.Arrays.fill(blocks, -1);
		final ByteArrayOutputStream data = new ByteArrayOutputStream();
		final List<int[]> blockTable = new ArrayList<>();
		final Map<String, byte[]> all = new LinkedHashMap<>(files);
		final StringBuilder list = new StringBuilder();
		for (final String name : files.keySet()) {
			list.append(name).append("\r\n");
		}
		all.put("(listfile)", list.toString().getBytes(StandardCharsets.UTF_8));
		for (final Map.Entry<String, byte[]> entry : all.entrySet()) {
			final byte[] content = entry.getValue();
			blockTable.add(new int[] { 32 + data.size(), content.length, content.length,
					0x80000000 | 0x01000000 });
			data.write(content, 0, content.length);
			final HashLookup lookup = new HashLookup(entry.getKey());
			int slot = lookup.index & (hashCount - 1);
			while (blocks[slot] != -1) {
				slot = (slot + 1) & (hashCount - 1);
			}
			hashes[slot] = lookup.hash;
			blocks[slot] = blockTable.size() - 1;
		}
		final ByteBuffer hashTable = ByteBuffer.allocate(hashCount * 16).order(ByteOrder.LITTLE_ENDIAN);
		for (int i = 0; i < hashCount; i++) {
			hashTable.putLong(hashes[i]).putShort((short) 0).putShort((short) 0).putInt(blocks[i]);
		}
		final ByteBuffer blockBytes = ByteBuffer.allocate(blockTable.size() * 16).order(ByteOrder.LITTLE_ENDIAN);
		for (final int[] block : blockTable) {
			blockBytes.putInt(block[0]).putInt(block[1]).putInt(block[2]).putInt(block[3]);
		}
		final ByteBuffer hashPlain = ByteBuffer.wrap(hashTable.array());
		final ByteBuffer blockPlain = ByteBuffer.wrap(blockBytes.array());
		Cryption.encryptData(hashPlain, hashPlain, Cryption.KEY_HASH_TABLE);
		Cryption.encryptData(blockPlain, blockPlain, Cryption.KEY_BLOCK_TABLE);
		final int hashPosition = 32 + data.size();
		final int blockPosition = hashPosition + hashTable.capacity();
		final ByteBuffer header = ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN);
		header.put(new byte[] { 'M', 'P', 'Q', 0x1a }).putInt(32).putInt(blockPosition + blockBytes.capacity())
				.putShort((short) 0).putShort((short) 3).putInt(hashPosition).putInt(blockPosition).putInt(hashCount)
				.putInt(blockTable.size());
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		out.write(header.array(), 0, 32);
		out.write(data.toByteArray(), 0, data.size());
		out.write(hashTable.array(), 0, hashTable.capacity());
		out.write(blockBytes.array(), 0, blockBytes.capacity());
		return out.toByteArray();
	}
}
