package com.etheller.warsmash.parsers.w3x.w3i;

import java.io.IOException;

import com.etheller.warsmash.parsers.w3x.MapFileInput;
import com.etheller.warsmash.util.ParseUtils;
import com.google.common.io.LittleEndianDataOutputStream;

/**
 * A player.
 */
public class Player {
	private int id;
	private int type;
	private int race;
	private int raceHud;
	private int isFixedStartPosition;
	private String name;
	private final float[] startLocation = new float[2];
	private long allyLowPriorities;
	private long allyHighPriorities;
	private long enemyLowPrioritiesFlags;
	private long enemyHighPrioritiesFlags;

	public void load(final MapFileInput stream, final int version, final boolean hasRaceHud)
			throws IOException {
		this.id = (int) stream.readUInt32();
		this.type = stream.readInt();
		this.race = stream.readInt();
		if (hasRaceHud) {
			this.raceHud = stream.readInt();
		}
		this.isFixedStartPosition = stream.readInt();
		this.name = stream.readString();
		stream.readFloats(this.startLocation);
		this.allyLowPriorities = stream.readUInt32();
		this.allyHighPriorities = stream.readUInt32();
		if (version > 30) {
			this.enemyLowPrioritiesFlags = stream.readUInt32();
			this.enemyHighPrioritiesFlags = stream.readUInt32();
		}
	}

	public void save(final LittleEndianDataOutputStream stream, final int version, final boolean hasRaceHud)
			throws IOException {
		ParseUtils.writeUInt32(stream, this.id);
		stream.writeInt(this.type);
		stream.writeInt(this.race);
		if (hasRaceHud) {
			stream.writeInt(this.raceHud);
		}
		stream.writeInt(this.isFixedStartPosition);
		ParseUtils.writeWithNullTerminator(stream, this.name);
		ParseUtils.writeFloatArray(stream, this.startLocation);
		ParseUtils.writeUInt32(stream, this.allyLowPriorities);
		ParseUtils.writeUInt32(stream, this.allyHighPriorities);
		if (version > 30) {
			ParseUtils.writeUInt32(stream, this.enemyLowPrioritiesFlags);
			ParseUtils.writeUInt32(stream, this.enemyHighPrioritiesFlags);
		}
	}

	public int getByteLength() {
		return 33 + this.name.length();
	}

	public int getId() {
		return this.id;
	}

	public int getType() {
		return this.type;
	}

	public int getRace() {
		return this.race;
	}

	public int getIsFixedStartPosition() {
		return this.isFixedStartPosition;
	}

	public String getName() {
		return this.name;
	}

	public float[] getStartLocation() {
		return this.startLocation;
	}

	public long getAllyLowPriorities() {
		return this.allyLowPriorities;
	}

	public long getAllyHighPriorities() {
		return this.allyHighPriorities;
	}

	public long getEnemyLowPrioritiesFlags() {
		return this.enemyLowPrioritiesFlags;
	}

	public long getEnemyHighPrioritiesFlags() {
		return this.enemyHighPrioritiesFlags;
	}
}
