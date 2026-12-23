package com.etheller.warsmash.parsers.w3x;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import com.etheller.warsmash.util.War3ID;

/** Files of a made-up map of any size, for tests and measurements of their readers. */
public final class MadeUpMapFiles {
	private MadeUpMapFiles() {
	}

	/** The numbers and texts of a map file, low byte first. */
	public static final class Out {
		private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		private final ByteBuffer four = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN);

		public Out i(final int... values) {
			for (final int value : values) {
				this.four.putInt(0, value);
				this.bytes.write(this.four.array(), 0, 4);
			}
			return this;
		}

		public Out f(final float... values) {
			for (final float value : values) {
				i(Float.floatToIntBits(value));
			}
			return this;
		}

		public Out h(final int value) {
			return b(value, value >> 8);
		}

		public Out b(final int... values) {
			for (final int value : values) {
				this.bytes.write(value);
			}
			return this;
		}

		public Out id(final String id) {
			final byte[] text = id.getBytes(StandardCharsets.ISO_8859_1);
			this.bytes.write(text, 0, text.length);
			return this;
		}

		public Out s(final String value) {
			final byte[] text = value.getBytes(StandardCharsets.UTF_8);
			this.bytes.write(text, 0, text.length);
			return b(0);
		}

		public int size() {
			return this.bytes.size();
		}

		public byte[] build() {
			return this.bytes.toByteArray();
		}
	}

	/** Hills, plateaus, ramps and water that differ from corner to corner. */
	public static byte[] terrain(final int version, final int cells) {
		final int corners = cells + 1;
		final Out out = new Out().id("W3E!").i(version).b('L').i(0).i(3).id("LdrtLgrsLrok").i(1).id("CLdi")
				.i(corners, corners).f(-64f * cells, -64f * cells);
		for (int y = 0; y < corners; y++) {
			for (int x = 0; x < corners; x++) {
				final boolean edge = (x < 3) || (y < 3) || (x > (cells - 3)) || (y > (cells - 3));
				final boolean plateau = ((((x / 20) + (y / 20)) % 3) == 0);
				final boolean water = ((((x / 30) + (y / 40)) % 5) == 1);
				final boolean ramp = plateau && ((x % 20) == 0) && ((y % 20) > 5) && ((y % 20) < 8);
				out.h(8192 + (((x * 37) + (y * 91)) % 300)).h((8192 - 100 + (x % 50)) | (edge ? 0x4000 : 0));
				final int texture = ((x * 7) + (y * 3)) % 3;
				if (version >= 12) {
					out.h(texture | (ramp ? 0x40 : 0) | (water ? 0x100 : 0));
				}
				else {
					out.b(texture | (ramp ? 0x10 : 0) | (water ? 0x40 : 0));
				}
				out.b((((x + y) % 2) << 5) | ((x * y) % 18)).b(plateau ? 3 : 2);
			}
		}
		return out.build();
	}

	public static byte[] pathing(final int cells) {
		final Out out = new Out().id("MP3W").i(0, cells * 4, cells * 4);
		for (int y = 0; y < (cells * 4); y++) {
			for (int x = 0; x < (cells * 4); x++) {
				out.b((((x / 9) + (y / 7)) % 4) == 0 ? 0xCA : 0x40);
			}
		}
		return out.build();
	}

	public static byte[] shadows(final int cells) {
		final Out out = new Out();
		for (int i = 0; i < (cells * 4 * cells * 4); i++) {
			out.b((i % 11) < 3 ? 255 : 0);
		}
		return out.build();
	}

	/** Every fifth doodad has two item sets. */
	public static byte[] doodads(final int version, final boolean skin, final int count, final int terrainDoodads) {
		final Out out = new Out().id("W3do").i(version, version == 7 ? 9 : 11, count);
		for (int i = 0; i < count; i++) {
			final String id = (i % 4) == 0 ? "LTlt" : "D" + (100 + (i % 200));
			out.id(id).i(i % 10).f(((i * 97) % 9000) - 4500, ((i * 57) % 9000) - 4500, i % 100).f(i * 0.1f).f(1, 1.2f, 1);
			if (skin) {
				out.id(id);
			}
			if (version >= 12) {
				out.i(-1);
			}
			out.b(2, 100);
			if (version > 7) {
				out.i(-1);
				if ((i % 5) == 0) {
					out.i(2, 1).id("rat6").i(100).i(2).id("rat9").i(40).id("rde1").i(60);
				}
				else {
					out.i(0);
				}
			}
			if (version >= 13) {
				out.i(-1);
			}
			out.i(i);
			if (version >= 12) {
				out.i(0, 0, 0);
			}
		}
		out.i(0, terrainDoodads);
		for (int i = 0; i < terrainDoodads; i++) {
			out.id("DTsh").i(0, 10 + i, 20 + i);
		}
		return out.build();
	}

	/** Units of format 8 with the item table and hero attributes; every third one has items, abilities and drops. */
	public static byte[] units(final boolean skin, final int count) {
		final Out out = new Out().id("W3do").i(8, 11, count);
		for (int i = 0; i < count; i++) {
			out.id("hfoo").i(0).f(100 + i, 200, 0).f(0).f(1, 1, 1);
			if (skin) {
				out.id("hfoo");
			}
			out.b(2).i(i % 24).h(0).i(-1, -1, -1);
			if ((i % 3) == 0) {
				out.i(1, 1).id("rat6").i(100);
				out.i(0).f(200).i(5, 1, 2, 3).i(1, 0).id("rde1").i(1).id("AHbz").i(1, 2);
			}
			else {
				out.i(0, 0).f(200).i(1, 0, 0, 0, 0, 0);
			}
			switch (i % 3) {
			case 0:
				out.i(0).b(1, 0, 0, 0);
				break;
			case 1:
				out.i(1, 3, 4);
				break;
			default:
				out.i(2, 1).id("hpea").i(100);
			}
			out.i(-1, -1, i);
		}
		return out.build();
	}

	public static byte[] regions(final int version, final int count) {
		final Out out = new Out().i(version, count);
		for (int i = 0; i < count; i++) {
			out.f(-64 + i, -64, 64 + i, 64).s("Region " + i).i(i).id("RAhr").s((i % 3) == 0 ? "WindSound" : "")
					.b(1, 2, 3, 255);
			if (version >= 7) {
				out.i(1, 2);
			}
		}
		return out.build();
	}

	/** The map information with all its tables, as the editor of the version writes it. */
	public static byte[] information(final int version, final int players) {
		return information(version, players, null);
	}

	/** @param marks takes the size of the file before the players, the forces and the tables after them, or null */
	static byte[] information(final int version, final int players, final int[] marks) {
		final int editor = version >= 39 ? 7003 : 6059;
		final Out out = new Out().i(version, 3, editor);
		if (version >= 27) {
			out.i(1, version >= 31 ? 32 : 31, 0, 11527);
		}
		out.s("TRIGSTR_001").s("Someone").s("TRIGSTR_002").s("Any");
		out.f(-100, -200, 300, 400, -100, 400, 300, -200).i(6, 6, 4, 8, 84, 84, 0x14).b('L').i(-1);
		if (version >= 39) {
			out.i(1);
		}
		if (version > 24) {
			out.s("");
		}
		out.s("Loading").s("Title").s("Subtitle").i(0);
		if (version > 24) {
			out.s("");
		}
		out.s("").s("").s("");
		if (version > 24) {
			out.i(0).f(3000, 5000, 0.5f).b(1, 2, 3, 255);
			if (version >= 39) {
				out.f(0, 0, 10000, 10000, 1).i(0);
			}
			out.i(0).s("Default").b(0).b(255, 255, 255, 255);
		}
		if (version > 27) {
			out.b(0, 0, 0, 0);
		}
		if (version > 30) {
			out.i(3, 1);
		}
		if (version >= 32) {
			out.i(2500, 3000);
		}
		if (version >= 33) {
			out.i(1200);
		}
		if (version >= 39) {
			out.i(1, 2, 3, 4, 5, 6, 7).b(1, 2, 3, 4).i(9).b(5, 6, 7, 8);
		}
		mark(marks, 0, out);
		out.i(players);
		for (int i = 0; i < players; i++) {
			out.i(i, 1, (i % 4) + 1);
			if (version >= 39) {
				out.i(4);
			}
			out.i(0).s("Player " + i).f(100 + i, 200 + i).i(0, 2);
			if (version > 30) {
				out.i(0, 0);
			}
		}
		mark(marks, 1, out);
		out.i(2);
		out.i(0, 0x55).s("Force 1").i(0, 0xAA).s("Force 2");
		mark(marks, 2, out);
		out.i(2);
		out.i(-1).id("Rhme").i(0, 1).i(-1).id("Rhar").i(1, 2);
		out.i(1).i(3).id("hkni");
		out.i(1).i(0).s("Group").i(2, 0, 1).i(2).i(50).id("hfoorat6").i(50).id("hpearat9");
		if (version > 24) {
			out.i(1).i(0).s("Items").i(2).i(1, 100).id("rat6").i(2, 40).id("rat9").i(60).id("rde1");
		}
		return out.build();
	}

	private static void mark(final int[] marks, final int index, final Out out) {
		if (marks != null) {
			marks[index] = out.size();
		}
	}

	/** Texts of a line or of some, every hundredth one long. */
	public static byte[] strings(final int count, final String lineEnd) {
		final StringBuilder out = new StringBuilder("\uFEFF");
		for (int i = 0; i < count; i++) {
			out.append("STRING ").append(i).append(lineEnd);
			if ((i % 2) == 0) {
				out.append("// Units: h").append(i).append(" (Name), Tip").append(lineEnd);
			}
			out.append('{').append(lineEnd).append("Text \u00e9 ").append(i);
			if ((i % 3) == 0) {
				out.append(lineEnd).append(lineEnd).append("|cffffcc00Second|r line of a tooltip that says a little");
			}
			if ((i % 100) == 0) {
				for (int j = 0; j < 100; j++) {
					out.append(" and a lot more of it");
				}
			}
			out.append(lineEnd).append('}').append(lineEnd).append(lineEnd);
		}
		return out.toString().getBytes(StandardCharsets.UTF_8);
	}

	/** Every value a reader took from its file, by the names of the fields that hold them. */
	public static String valuesOf(final Object read) throws IllegalAccessException {
		final StringBuilder out = new StringBuilder();
		append(read, out);
		return out.toString();
	}

	private static void append(final Object value, final StringBuilder out) throws IllegalAccessException {
		if ((value == null) || (value instanceof String) || (value instanceof Number) || (value instanceof Character)
				|| (value instanceof Boolean) || (value instanceof War3ID)) {
			out.append(value).append(',');
			return;
		}
		if (value.getClass().isArray()) {
			out.append('[');
			for (int i = 0; i < Array.getLength(value); i++) {
				append(Array.get(value, i), out);
			}
			out.append(']');
			return;
		}
		if (value instanceof List) {
			append(((List<?>) value).toArray(), out);
			return;
		}
		final Field[] fields = value.getClass().getDeclaredFields();
		Arrays.sort(fields, Comparator.comparing(Field::getName));
		out.append('{');
		for (final Field field : fields) {
			if (!Modifier.isStatic(field.getModifiers()) && !field.getName().equals("problem")) {
				field.setAccessible(true);
				out.append(field.getName()).append('=');
				append(field.get(value), out);
			}
		}
		out.append('}');
	}
}
