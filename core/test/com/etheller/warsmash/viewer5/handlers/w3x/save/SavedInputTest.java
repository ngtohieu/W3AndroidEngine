package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.Test;

class SavedInputTest {
	/** Gives a few bytes at a time, as an unpacking stream may. */
	private static final class Trickle extends ByteArrayInputStream {
		private final Random random = new Random(3);

		Trickle(final byte[] bytes) {
			super(bytes);
		}

		@Override
		public synchronized int read(final byte[] b, final int off, final int len) {
			return super.read(b, off, Math.min(len, 1 + this.random.nextInt(5000)));
		}
	}

	private static Object next(final DataInput in, final int kind) throws IOException {
		switch (kind) {
		case 0:
			return in.readInt();
		case 1:
			return in.readLong();
		case 2:
			return Float.floatToRawIntBits(in.readFloat());
		case 3:
			return Double.doubleToRawLongBits(in.readDouble());
		case 4:
			return in.readShort();
		case 5:
			return in.readChar();
		case 6:
			return in.readByte();
		case 7:
			return in.readBoolean();
		case 8:
			return in.readUnsignedByte();
		case 9:
			return in.readUnsignedShort();
		case 10:
			return in.readUTF();
		default:
			final byte[] bytes = new byte[kind == 11 ? 7 : 100000];
			in.readFully(bytes);
			return Arrays.hashCode(bytes);
		}
	}

	@Test
	void readsWhatTheStreamsOfTheLibraryRead() throws IOException {
		final Random random = new Random(11);
		final int[] kinds = random.ints(60000, 0, 12).toArray();
		final ByteArrayOutputStream written = new ByteArrayOutputStream();
		final DataOutputStream out = new DataOutputStream(written);
		for (int i = 0; i < kinds.length; i++) {
			if ((i % 9000) == 8999) {
				kinds[i] = 12;
			}
			if (kinds[i] == 10) {
				out.writeUTF("name \u00e4\u4e2d " + random.nextInt());
			}
			else {
				final byte[] bytes = new byte[kinds[i] == 12 ? 100000 : 8];
				random.nextBytes(bytes);
				out.write(bytes, 0, kinds[i] == 12 ? 100000 : new int[] { 4, 8, 4, 8, 2, 2, 1, 1, 1, 2, 0, 7 }[kinds[i]]);
			}
		}
		final DataInput expected = new DataInputStream(new ByteArrayInputStream(written.toByteArray()));
		final SavedInput streamed = new SavedInput(new Trickle(written.toByteArray()));
		final SavedInput whole = new SavedInput(written.toByteArray());
		for (int i = 0; i < kinds.length; i++) {
			final Object value = next(expected, kinds[i]);
			assertEquals(value, next(streamed, kinds[i]));
			assertEquals(value, next(whole, kinds[i]));
		}
		assertThrows(EOFException.class, streamed::readByte);
		assertThrows(EOFException.class, whole::readByte);
	}

	@Test
	void theEndIsNotReadOver() {
		for (int kind = 0; kind < 13; kind++) {
			final int each = kind;
			// a text says that it is longer than what there is
			final byte[] cut = each == 10 ? new byte[] { 0, 9, 65 } : new byte[] { 6, 7, 8 };
			final int fits = (each >= 4) && (each <= 9) ? 3 : 0;
			for (final SavedInput in : new SavedInput[] { new SavedInput(cut), new SavedInput(new ByteArrayInputStream(cut)) }) {
				assertThrows(EOFException.class, () -> {
					for (int i = 0; i <= fits; i++) {
						next(in, each);
					}
				}, "kind " + kind);
			}
		}
	}

	private static final class Numbers {
		private int[] many = new Random(1).ints(5000).toArray();
		private long one = 7;
	}

	/** Every call of a stream of the library takes its lock. */
	@Test
	void objectsAreNotReadByteByByte() throws IOException {
		final ByteArrayOutputStream bodies = new ByteArrayOutputStream();
		final SavedObjectGraph.Rules rules = new PlainRules();
		final SavedObjectGraph.Writer writer = new SavedObjectGraph.Writer(rules, new DataOutputStream(bodies));
		final Numbers saved = new Numbers();
		writer.writeRoot(saved);
		final int[] calls = new int[1];
		final InputStream counted = new ByteArrayInputStream(bodies.toByteArray()) {
			@Override
			public synchronized int read() {
				calls[0]++;
				return super.read();
			}

			@Override
			public synchronized int read(final byte[] b, final int off, final int len) {
				calls[0]++;
				return super.read(b, off, len);
			}
		};
		final Numbers loaded = (Numbers) new SavedObjectGraph.Reader(rules, writer.finishTable(),
				new DataInputStream(counted)).readRoot();
		assertArrayEquals(saved.many, loaded.many);
		assertEquals(7, loaded.one);
		assertEquals(true, calls[0] < 10, calls[0] + " calls");
	}

	private static final class PlainRules implements SavedObjectGraph.Rules {
		@Override
		public String externalName(final Object object) {
			return null;
		}

		@Override
		public boolean isInPlace(final Object object) {
			return false;
		}

		@Override
		public boolean isDropped(final Object object) {
			return false;
		}

		@Override
		public Object replace(final Object object) {
			return object;
		}

		@Override
		public Object resolveExternal(final String name) {
			return null;
		}

		@Override
		public void reportDropped(final Class<?> holder, final String field, final Object object) {
		}
	}
}
