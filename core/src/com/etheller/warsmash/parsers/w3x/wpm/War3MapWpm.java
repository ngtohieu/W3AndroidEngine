package com.etheller.warsmash.parsers.w3x.wpm;

import java.io.IOException;
import java.io.InputStream;

import com.etheller.warsmash.parsers.w3x.MapFileInput;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.util.ParseUtils;
import com.etheller.warsmash.util.War3ID;
import com.google.common.io.LittleEndianDataOutputStream;

public class War3MapWpm {
	private static final War3ID MAGIC_NUMBER = War3ID.fromString("MP3W");
	private int version;
	private final int[] size = new int[2];
	private short[] pathing;

	public War3MapWpm(final int columns, final int rows, final short[] pathing) {
		this.size[0] = columns;
		this.size[1] = rows;
		this.pathing = pathing;
	}

	public War3MapWpm(final InputStream stream) throws IOException {
		if (stream != null) {
			load(new MapFileInput("war3map.wpm", stream));
		}
	}

	private void load(final MapFileInput stream) throws IOException {
		final War3ID firstId = stream.readId();
		if (!MAGIC_NUMBER.equals(firstId)) {
			throw new IOException("war3map.wpm is not a pathing file (it starts with " + firstId + ")");
		}

		this.version = stream.readVersion();
		stream.readInts(this.size);
		final int columns = this.size[0];
		final int rows = this.size[1];
		if ((columns <= 0) || (rows <= 0) || (((long) columns * rows) > Integer.MAX_VALUE)) {
			throw stream.damaged("a pathing map of " + columns + "x" + rows + " cells");
		}
		stream.at("the pathing map of " + columns + "x" + rows + " cells", -1);
		stream.need((long) columns * rows);
		this.pathing = new short[columns * rows];
		stream.readUInt8s(this.pathing);
	}

	public void save(final LittleEndianDataOutputStream stream, final War3MapW3i mapInformation) throws IOException {
		ParseUtils.writeWar3ID(stream, MAGIC_NUMBER);
		stream.writeInt(this.version);
		ParseUtils.writeInt32Array(stream, this.size);
		ParseUtils.writeUInt8Array(stream, this.pathing);
	}

	public int getVersion() {
		return this.version;
	}

	public int[] getSize() {
		return this.size;
	}

	public short[] getPathing() {
		return this.pathing;
	}

	public void setVersion(final int version) {
		this.version = version;
	}

	public void setPathing(final short[] pathing) {
		this.pathing = pathing;
	}

}
