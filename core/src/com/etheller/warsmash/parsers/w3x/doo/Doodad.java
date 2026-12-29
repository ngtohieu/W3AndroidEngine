package com.etheller.warsmash.parsers.w3x.doo;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.etheller.warsmash.parsers.w3x.MapFileInput;
import com.etheller.warsmash.util.ParseUtils;
import com.etheller.warsmash.util.War3ID;
import com.google.common.io.LittleEndianDataOutputStream;

public class Doodad {
	private static final int[] NONE = new int[2];

	private War3ID id;
	private War3ID skinId;
	private int variation;
	private final float[] location = new float[3];
	private float angle;
	private final float[] scale = { 1f, 1f, 1f };
	private short flags; // short to store unsigned byte, java problem
	private short life; // short to store unsigned byte, java problem
	private long itemTable = -1; // long to store unsigned int32, java problem
	private List<RandomItemSet> itemSets = Collections.emptyList();
	private int editorId;
	// Version 12 (Reforged saves of the classic campaign maps) adds fields of unknown meaning, kept as they are.
	private int v12BeforeFlags = -1;
	private int v13AfterItemSets = -1;
	private int[] v12AfterEditorId = NONE;
	private List<short[]> v12Entries = Collections.emptyList();

	public void load(final MapFileInput stream, final int version, final boolean hasSkinId)
			throws IOException {
		this.id = stream.readId();
		this.variation = stream.readInt();
		stream.readFloats(this.location);
		this.angle = stream.readFloat();
		stream.readFloats(this.scale);

		if (hasSkinId) {
			this.skinId = stream.readId();
		}
		else {
			this.skinId = this.id;
		}
		if (version >= 12) {
			this.v12BeforeFlags = stream.readInt();
		}

		this.flags = stream.readUInt8();
		this.life = stream.readUInt8();

		if (version > 7) {
			this.itemTable = stream.readUInt32();

			for (long i = 0, l = stream.readUInt32(); i < l; i++) {
				final RandomItemSet itemSet = new RandomItemSet();

				itemSet.load(stream);

				if (i == 0) {
					this.itemSets = new ArrayList<>();
				}
				this.itemSets.add(itemSet);
			}
		}

		if (version >= 13) {
			this.v13AfterItemSets = stream.readInt();
		}
		this.editorId = stream.readInt();
		if (version >= 12) {
			this.v12AfterEditorId = stream.readInts(2);
			for (int i = 0, l = stream.readInt(); i < l; i++) {
				final short[] entry = new short[36];
				stream.readUInt8s(entry);
				if (i == 0) {
					this.v12Entries = new ArrayList<>();
				}
				this.v12Entries.add(entry);
			}
		}
	}

	public void save(final LittleEndianDataOutputStream stream, final int version, final boolean hasSkinId)
			throws IOException {
		ParseUtils.writeWar3ID(stream, this.id);
		;
		stream.writeInt(this.variation);
		ParseUtils.writeFloatArray(stream, this.location);
		stream.writeFloat(this.angle);
		ParseUtils.writeFloatArray(stream, this.scale);
		if (hasSkinId) {
			War3ID skinToWrite = this.skinId;
			if (skinToWrite == null) {
				skinToWrite = this.id;
			}
			ParseUtils.writeWar3ID(stream, skinToWrite);
		}
		if (version >= 12) {
			stream.writeInt(this.v12BeforeFlags);
		}
		ParseUtils.writeUInt8(stream, this.flags);
		ParseUtils.writeUInt8(stream, this.life);

		if (version > 7) {
			ParseUtils.writeUInt32(stream, this.itemTable);
			ParseUtils.writeUInt32(stream, this.itemSets.size());

			for (final RandomItemSet itemSet : this.itemSets) {
				itemSet.save(stream);
			}
		}

		if (version >= 13) {
			stream.writeInt(this.v13AfterItemSets);
		}
		stream.writeInt(this.editorId);
		if (version >= 12) {
			stream.writeInt(this.v12AfterEditorId[0]);
			stream.writeInt(this.v12AfterEditorId[1]);
			stream.writeInt(this.v12Entries.size());
			for (final short[] entry : this.v12Entries) {
				ParseUtils.writeUInt8Array(stream, entry);
			}
		}
	}

	public int getByteLength(final int version, final boolean hasSkinId) {
		int size = hasSkinId ? 46 : 42;
		if (version >= 12) {
			size += 16 + (36 * this.v12Entries.size()) + ((version >= 13) ? 4 : 0);
		}

		if (version > 7) {
			size += 8;

			for (final RandomItemSet itemSet : this.itemSets) {
				size += itemSet.getByteLength();
			}
		}

		return size;
	}

	/** Whether the fields read look like those of a placed doodad: printable raw codes and finite numbers. */
	boolean isPlausible() {
		if (!isPrintable(this.id) || !isPrintable(this.skinId)) {
			return false;
		}
		float sum = this.angle;
		for (int i = 0; i < 3; i++) {
			sum += Math.abs(this.location[i]) + Math.abs(this.scale[i]);
		}
		return !Float.isNaN(sum) && !Float.isInfinite(sum);
	}

	private static boolean isPrintable(final War3ID id) {
		final int code = id.getValue();
		for (int shift = 0; shift < 32; shift += 8) {
			final int letter = (code >>> shift) & 0xFF;
			if ((letter < 0x20) || (letter > 0x7E)) {
				return false;
			}
		}
		return true;
	}

	/** The type it looks like, which is its own where the map names none. */
	public War3ID getSkinId() {
		return this.skinId;
	}

	public War3ID getId() {
		return this.id;
	}

	public void setId(final War3ID id) {
		this.id = id;
	}

	public int getVariation() {
		return this.variation;
	}

	public void setVariation(final int variation) {
		this.variation = variation;
	}

	public float getAngle() {
		return this.angle;
	}

	public void setAngle(final float angle) {
		this.angle = angle;
	}

	public short getFlags() {
		return this.flags;
	}

	public void setFlags(final short flags) {
		this.flags = flags;
	}

	public short getLife() {
		return this.life;
	}

	public void setLife(final short life) {
		this.life = life;
	}

	public long getItemTable() {
		return this.itemTable;
	}

	public void setItemTable(final long itemTable) {
		this.itemTable = itemTable;
	}

	public int getEditorId() {
		return this.editorId;
	}

	public void setEditorId(final int editorId) {
		this.editorId = editorId;
	}

	public float[] getLocation() {
		return this.location;
	}

	public float[] getScale() {
		return this.scale;
	}

	public List<RandomItemSet> getItemSets() {
		return this.itemSets;
	}

}
