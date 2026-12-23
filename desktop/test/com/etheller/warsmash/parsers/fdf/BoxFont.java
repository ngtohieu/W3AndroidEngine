package com.etheller.warsmash.parsers.fdf;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.LinkedHashMap;
import java.util.Map;

import com.badlogic.gdx.files.FileHandle;

/**
 * A TrueType font made in the test, 1000 units to the em, whose letters are upright boxes 700 units high: what matters
 * of a letter here is where its box starts and how far the pen goes on.
 */
public final class BoxFont {
	private static final int CHECKSUM_MAGIC = 0xB1B0AFBA;
	/** The font's letters in the order of their codes, after the missing glyph: left bearing, box width, advance. */
	private final int[][] glyphs;
	private final char[] letters;

	public BoxFont(final char[] letters, final int[][] metrics) {
		this.letters = letters;
		this.glyphs = new int[metrics.length + 1][];
		this.glyphs[0] = new int[] { 50, 400, 500 };
		System.arraycopy(metrics, 0, this.glyphs, 1, metrics.length);
	}

	/** The font's file, mapped as a copy: Windows deletes no file that is mapped, and so no folder of a test. */
	public static FileHandle handle(final File file) {
		return new FileHandle(file) {
			@Override
			public ByteBuffer map(final FileChannel.MapMode mode) {
				final byte[] bytes = readBytes();
				final ByteBuffer mapped = ByteBuffer.allocateDirect(bytes.length);
				mapped.put(bytes).flip();
				return mapped;
			}
		};
	}

	private interface Table {
		void write(DataOutputStream out) throws IOException;
	}

	private static byte[] table(final Table table) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		table.write(new DataOutputStream(bytes));
		return bytes.toByteArray();
	}

	private static void shorts(final DataOutputStream out, final int... values) throws IOException {
		for (final int value : values) {
			out.writeShort(value);
		}
	}

	private static byte[] outline(final int left, final int width) throws IOException {
		if (width == 0) {
			return new byte[0];
		}
		return table(out -> {
			shorts(out, 1, left, 0, left + width, 700, 3, 0);
			out.write(new byte[] { 1, 1, 1, 1 });
			shorts(out, left, 0, width, 0, 0, 700, 0, -700);
			out.writeShort(0);
		});
	}

	public byte[] bytes() throws IOException {
		final int count = this.glyphs.length;
		final int segments = this.letters.length + 1;
		final ByteArrayOutputStream outlines = new ByteArrayOutputStream();
		final int[] offsets = new int[count + 1];
		for (int i = 0; i < count; i++) {
			outlines.write(outline(this.glyphs[i][0], this.glyphs[i][1]));
			offsets[i + 1] = outlines.size();
		}
		final Map<String, byte[]> tables = new LinkedHashMap<>();
		tables.put("cmap", table(out -> {
			shorts(out, 0, 1, 3, 1, 0, 12, 4, 16 + (segments * 8), 0, segments * 2, 0, 0, 0);
			for (final char letter : this.letters) {
				out.writeShort(letter);
			}
			shorts(out, 0xFFFF, 0);
			for (final char letter : this.letters) {
				out.writeShort(letter);
			}
			out.writeShort(0xFFFF);
			for (int i = 0; i < this.letters.length; i++) {
				out.writeShort((i + 1) - this.letters[i]);
			}
			out.writeShort(1);
			for (int i = 0; i < segments; i++) {
				out.writeShort(0);
			}
		}));
		tables.put("glyf", outlines.toByteArray());
		tables.put("head", table(out -> {
			shorts(out, 1, 0, 1, 0, 0, 0, 0x5F0F, 0x3CF5, 0, 1000);
			out.write(new byte[16]);
			shorts(out, 0, 0, 1000, 700, 0, 8, 2, 1, 0);
		}));
		tables.put("hhea", table(out -> {
			shorts(out, 1, 0, 800, -200, 0, 1000, 0, 0, 1000, 1, 0, 0, 0, 0, 0, 0, 0, count);
		}));
		tables.put("hmtx", table(out -> {
			for (final int[] glyph : this.glyphs) {
				shorts(out, glyph[2], glyph[0]);
			}
		}));
		tables.put("loca", table(out -> {
			for (final int offset : offsets) {
				out.writeInt(offset);
			}
		}));
		tables.put("maxp", table(out -> {
			shorts(out, 1, 0, count, 4, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0);
		}));
		return table(out -> {
			shorts(out, 1, 0, tables.size(), 64, 2, (tables.size() * 16) - 64);
			int offset = 12 + (tables.size() * 16);
			for (final Map.Entry<String, byte[]> entry : tables.entrySet()) {
				out.writeBytes(entry.getKey());
				out.writeInt(CHECKSUM_MAGIC);
				out.writeInt(offset);
				out.writeInt(entry.getValue().length);
				offset += (entry.getValue().length + 3) & ~3;
			}
			for (final byte[] content : tables.values()) {
				out.write(content);
				out.write(new byte[((content.length + 3) & ~3) - content.length]);
			}
		});
	}
}
