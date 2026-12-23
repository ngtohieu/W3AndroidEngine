package com.hiveworkshop.rms.parsers.mdlx.mdl;

import java.nio.ByteBuffer;
import java.util.Iterator;

import com.hiveworkshop.rms.util.BinaryReader;

public class MdlTokenInputStream {
	private final ByteBuffer buffer;
	private int index;

	public MdlTokenInputStream(final ByteBuffer buffer) {
		this.buffer = buffer;
		this.index = 0;
	}

	public String read() {
		boolean inComment = false;
		boolean inString = false;
		final StringBuilder token = new StringBuilder();
		final int length = this.buffer.remaining();

		while (this.index < length) {
			final char c = (char) (this.buffer.get(this.buffer.position() + this.index++) & 0xFF);

			if (inComment) {
				if (c == '\n') {
					inComment = false;
				}
			}
			else if (inString) {
				if (c == '"') {
					return BinaryReader.decode(token);
				}
				else {
					token.append(c);
				}
			}
			else if ((c == ' ') || (c == ',') || (c == '\t') || (c == '\n') || (c == ':') || (c == '\r')) {
				if (token.length() > 0) {
					return BinaryReader.decode(token);
				}
			}
			else if ((c == '{') || (c == '}')) {
				if (token.length() > 0) {
					this.index--;
					return BinaryReader.decode(token);
				}
				else {
					return Character.toString(c);
				}
			}
			else if ((c == '/') && (this.index < length)
					&& (this.buffer.get(this.buffer.position() + this.index) == '/')) {
				if (token.length() > 0) {
					this.index--;
					return BinaryReader.decode(token);
				}
				else {
					inComment = true;
				}
			}
			else if (c == '"') {
				if (token.length() > 0) {
					this.index--;
					return BinaryReader.decode(token);
				}
				else {
					inString = true;
				}
			}
			else {
				token.append(c);
			}
		}
		return null;
	}

	public String peek() {
		final int index = this.index;
		final String value = read();

		this.index = index;
		return value;
	}

	public long readUInt32() {
		return Long.parseLong(read());
	}

	public int readInt() {
		return Integer.parseInt(read());
	}

	/**
	 * Reads the number of items that follow, each of valuesPerItem numbers.
	 *
	 * @throws IllegalStateException if the text left cannot hold them: a number takes a digit and a separator
	 */
	public int readCount(final int valuesPerItem) {
		final long count = Long.parseLong(read());
		final int left = this.buffer.remaining() - this.index;
		if ((count < 0) || (count > (left / (2L * valuesPerItem)))) {
			throw new IllegalStateException("The model gives a count of " + count + " with " + left
					+ " bytes of text left");
		}
		return (int) count;
	}

	public float readFloat() {
		return Float.parseFloat(read());
	}

	public void readIntArray(final long[] values) {
		read(); // {

		for (int i = 0, l = values.length; i < l; i++) {
			values[i] = readInt();
		}

		read(); // }
	}

	public float[] readFloatArray(final float[] values) {
		read(); // {

		for (int i = 0, l = values.length; i < l; i++) {
			values[i] = readFloat();
		}

		read(); // }
		return values;
	}

	/**
	 * Read an MDL keyframe value. If the value is a scalar, it is just the number.
	 * If the value is a vector, it is enclosed with curly braces.
	 *
	 * @param values {Float32Array|Uint32Array}
	 */
	public void readKeyframe(final float[] values) {
		if (values.length == 1) {
			values[0] = readFloat();
		}
		else {
			readFloatArray(values);
		}
	}

	public float[] readVectorArray(final float[] array, final int vectorLength) {
		read(); // {

		for (int i = 0, l = array.length / vectorLength; i < l; i++) {
			read(); // {

			for (int j = 0; j < vectorLength; j++) {
				array[(i * vectorLength) + j] = readFloat();
			}

			read(); // }
		}

		read(); // }
		return array;
	}

	public Iterable<String> readBlock() {
		read(); // {
		return () -> new Iterator<String>() {
			String current;
			private boolean hasLoaded = false;

			@Override
			public String next() {
				if (!this.hasLoaded) {
					hasNext();
				}
				this.hasLoaded = false;
				return this.current;
			}

			@Override
			public boolean hasNext() {
				this.current = read();
				this.hasLoaded = true;
				return (this.current != null) && !this.current.equals("}");
			}
		};
	}

	public int[] readUInt16Array(final int[] values) {
		read(); // {

		for (int i = 0, l = values.length; i < l; i++) {
			values[i] = readInt();
		}

		read(); // }

		return values;
	}

	public short[] readUInt16Array(final short[] values) {
		read(); // {

		for (int i = 0, l = values.length; i < l; i++) {
			values[i] = (short) readInt();
		}

		read(); // }

		return values;
	}

	public short[] readUInt8Array(final short[] values) {
		read(); // {

		for (int i = 0, l = values.length; i < l; i++) {
			values[i] = Short.parseShort(read());
		}

		read(); // }

		return values;
	}

	public void readColor(final float[] color) {
		read(); // {

		color[2] = readFloat();
		color[1] = readFloat();
		color[0] = readFloat();

		read(); // }
	}
}
