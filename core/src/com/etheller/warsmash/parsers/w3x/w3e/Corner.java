package com.etheller.warsmash.parsers.w3x.w3e;

import java.io.IOException;

import com.etheller.warsmash.parsers.w3x.MapFileInput;
import com.etheller.warsmash.util.ParseUtils;
import com.google.common.io.LittleEndianDataOutputStream;

/**
 * A tile corner.
 */
public class Corner {
	private static final int MAP_EDGE = 1;
	private static final int RAMP = 2;
	private static final int BLIGHT = 4;
	private static final int WATER = 8;
	private static final int BOUNDARY = 16;

	// A map has a corner for every tile point, so the fields are as small as the file's own bits.
	private float groundHeight;
	private float waterHeight;
	private byte flags;
	private byte groundTexture;
	private byte cliffVariation;
	private byte groundVariation;
	private byte cliffTexture;
	private byte layerHeight;

	public Corner() {
		// TODO Auto-generated constructor stub
	}

	public Corner(final Corner other) {
		this.groundHeight = other.groundHeight;
		this.waterHeight = other.waterHeight;
		this.flags = other.flags;
		this.groundTexture = other.groundTexture;
		this.cliffVariation = other.cliffVariation;
		this.groundVariation = other.groundVariation;
		this.cliffTexture = other.cliffTexture;
		this.layerHeight = other.layerHeight;
	}

	public void load(final MapFileInput stream, final int version) throws IOException {
		this.groundHeight = ((short) stream.readUInt16() - 8192) / (float) 512;

		final short waterAndEdge = (short) stream.readUInt16();
		this.waterHeight = ((waterAndEdge & 0x3FFF) - 8192) / (float) 512;
		setFlag(MAP_EDGE, (waterAndEdge & 0x4000) != 0);

		if (version >= 12) {
			// Version 12 (the 3.0 data) widens the ground texture to six bits and moves the flags above it.
			final int textureAndFlags = stream.readUInt16();
			this.groundTexture = (byte) (textureAndFlags & 0b0000_0011_1111);
			setFlag(RAMP, (textureAndFlags & 0b0000_0100_0000) != 0);
			setFlag(BLIGHT, (textureAndFlags & 0b0000_1000_0000) != 0);
			setFlag(WATER, (textureAndFlags & 0b0001_0000_0000) != 0);
			setFlag(BOUNDARY, (textureAndFlags & 0b0010_0000_0000) != 0);
		}
		else {
			final short textureAndFlags = stream.readUInt8();

			setFlag(RAMP, (textureAndFlags & 0b00010000) != 0);
			setFlag(BLIGHT, (textureAndFlags & 0b00100000) != 0);
			setFlag(WATER, (textureAndFlags & 0b01000000) != 0);
			setFlag(BOUNDARY, (textureAndFlags & 0b10000000) != 0);

			this.groundTexture = (byte) (textureAndFlags & 0b00001111);
		}

		final short variation = stream.readUInt8();

		this.cliffVariation = (byte) ((variation & 0b11100000) >>> 5);
		this.groundVariation = (byte) (variation & 0b00011111);

		final short cliffTextureAndLayer = stream.readUInt8();

		this.cliffTexture = (byte) ((cliffTextureAndLayer & 0b11110000) >>> 4);
		this.layerHeight = (byte) (cliffTextureAndLayer & 0b00001111);

	}

	public void save(final LittleEndianDataOutputStream stream, final int version) throws IOException {
		stream.writeShort((short) ((this.groundHeight * 512f) + 8192f));
		final int mapEdgeWrite = hasFlag(MAP_EDGE) ? 0x4000 : 0;
		stream.writeShort((short) ((int) ((this.waterHeight * 512f) + 8192f) | (mapEdgeWrite)));
		if (version >= 12) {
			stream.writeShort((short) (this.groundTexture | (hasFlag(RAMP) ? 0b0000_0100_0000 : 0)
					| (hasFlag(BLIGHT) ? 0b0000_1000_0000 : 0) | (hasFlag(WATER) ? 0b0001_0000_0000 : 0)
					| (hasFlag(BOUNDARY) ? 0b0010_0000_0000 : 0)));
		}
		else {
			final int rampWrite = hasFlag(RAMP) ? 0b00010000 : 0;
			final int blightWrite = hasFlag(BLIGHT) ? 0b00100000 : 0;
			final int waterWrite = hasFlag(WATER) ? 0b01000000 : 0;
			final int boundaryWrite = hasFlag(BOUNDARY) ? 0b10000000 : 0;
			ParseUtils.writeUInt8(stream,
					(short) ((rampWrite) | (blightWrite) | (waterWrite) | (boundaryWrite) | this.groundTexture));
		}
		ParseUtils.writeUInt8(stream, (short) ((this.cliffVariation << 5) | this.groundVariation));
		ParseUtils.writeUInt8(stream, (short) ((this.cliffTexture << 4) + this.layerHeight));
	}
	
	private boolean hasFlag(final int flag) {
		return (this.flags & flag) != 0;
	}

	private void setFlag(final int flag, final boolean set) {
		this.flags = (byte) (set ? (this.flags | flag) : (this.flags & ~flag));
	}

	public void setGroundHeight(float groundHeight) {
		this.groundHeight = groundHeight;
	}

	public float getGroundHeight() {
		return this.groundHeight;
	}

	public float getWaterHeight() {
		return this.waterHeight;
	}

	/** Not zero when the corner is at the map's edge. */
	public int getMapEdge() {
		return this.flags & MAP_EDGE;
	}

	/** Not zero when a ramp is on the corner. */
	public int getRamp() {
		return this.flags & RAMP;
	}

	public boolean isRamp() {
		return hasFlag(RAMP);
	}

	public void setRamp(final int ramp) {
		setFlag(RAMP, ramp != 0);
	}

	/** Not zero when the corner is blighted. */
	public int getBlight() {
		return this.flags & BLIGHT;
	}

	public boolean setBlight(final boolean flag) {
		if (hasFlag(BLIGHT) != flag) {
			setFlag(BLIGHT, flag);
			return true;
		}
		return false;
	}

	/** Not zero when the corner has water. */
	public int getWater() {
		return this.flags & WATER;
	}

	/** Not zero when the corner is in the map's boundary. */
	public int getBoundary() {
		return this.flags & BOUNDARY;
	}

	public int getGroundTexture() {
		return this.groundTexture;
	}

	public void setGroundTexture(final int groundTexture) {
		this.groundTexture = (byte) groundTexture;
	}

	public void setGroundVariation(final int groundVariation) {
		this.groundVariation = (byte) groundVariation;
	}

	public int getCliffVariation() {
		return this.cliffVariation;
	}

	public int getGroundVariation() {
		return this.groundVariation;
	}

	public int getCliffTexture() {
		return this.cliffTexture;
	}

	public void setCliffTexture(final int cliffTexture) {
		this.cliffTexture = (byte) cliffTexture;
	}

	public int getLayerHeight() {
		return this.layerHeight;
	}

	public float computeFinalGroundHeight() {
		return (this.groundHeight + this.layerHeight) - 2.0f;
	}

	public float computeFinalWaterHeight(final float waterOffset) {
		return this.waterHeight + waterOffset;
	}

	public void setWaterHeight(final float waterHeight) {
		this.waterHeight = waterHeight;
	}
}
