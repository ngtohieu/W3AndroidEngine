package com.etheller.warsmash.parsers.w3x.doo;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.parsers.w3x.MapFileInput;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.ParseUtils;
import com.etheller.warsmash.util.War3ID;
import com.google.common.io.LittleEndianDataOutputStream;

/**
 * war3map.doo - the doodad and destructible file.
 */
public class War3MapDoo {
	private static final War3ID MAGIC_NUMBER = War3ID.fromString("W3do");
	private int version = 0;
	private Boolean hasSkinId;
	private final short[] u1 = new short[4];
	private final List<Doodad> doodads = new ArrayList<>();
	private final short[] u2 = new short[4];
	private final List<TerrainDoodad> terrainDoodads = new ArrayList<>();
	private String problem;

	public War3MapDoo(final InputStream stream, final War3MapW3i mapInformation) throws IOException {
		if (stream != null) {
			try {
				load(new MapFileInput("war3map.doo", stream), mapInformation);
			}
			catch (final MapFileInput.DamagedException e) {
				this.problem = e.getMessage();
			}
		}
	}

	private void load(final MapFileInput stream, final War3MapW3i mapInformation) throws IOException {
		final War3ID firstId = stream.readId();
		if (!MAGIC_NUMBER.equals(firstId)) {
			Log.warn("war3map.doo does not start as such a file does, no doodad is placed");
			return;
		}

		this.version = stream.readVersion();
		stream.readUInt8s(this.u1);
		final long doodadCount = stream.readUInt32();
		final int body = stream.position();

		// The editor version of the map tells whether the doodads have a skin id, but a file saved by another editor
		// may not agree; the one that takes exactly the whole file is the right one.
		final boolean expected = ((mapInformation.getGameVersionMajor() * 100)
				+ mapInformation.getGameVersionMinor()) >= 132;
		final int[] sound = new int[2];
		boolean fits = false;
		boolean fitting = false;
		for (final boolean skin : new boolean[] { expected, !expected }) {
			try {
				readBody(stream, body, doodadCount, skin);
				if (stream.remaining() == 0) {
					if (soundDoodads() == this.doodads.size()) {
						this.hasSkinId = skin;
						return;
					}
					if (!fits) {
						fits = true;
						fitting = skin;
					}
				}
			}
			catch (final MapFileInput.DamagedException e) {
				// Not this layout.
			}
			sound[skin == expected ? 0 : 1] = soundDoodads();
		}
		if (fits && (sound[fitting == expected ? 0 : 1] >= sound[fitting == expected ? 1 : 0])) {
			// A layout takes exactly the whole file, though not all it reads looks like doodads; the other shows no more.
			this.hasSkinId = fitting;
			readBody(stream, body, doodadCount, fitting);
			return;
		}
		// No layout fits: the one the editor version tells keeps what is there, unless the file is damaged and the
		// other one reads further into it.
		this.hasSkinId = expected;
		try {
			readBody(stream, body, doodadCount, expected);
		}
		catch (final MapFileInput.DamagedException e) {
			this.problem = e.getMessage();
			// the layouts part behind the id of the first doodad: only a second one tells
			if (sound[1] > Math.max(1, sound[0])) {
				this.hasSkinId = !expected;
				try {
					readBody(stream, body, doodadCount, !expected);
				}
				catch (final MapFileInput.DamagedException other) {
					this.problem = other.getMessage();
				}
			}
			final int kept = this.hasSkinId == expected ? sound[0] : sound[1];
			if (kept < this.doodads.size()) {
				this.problem += "; the entries from doodad " + kept + " on are left out, it is no doodad";
				this.doodads.subList(kept, this.doodads.size()).clear();
				this.terrainDoodads.clear();
			}
		}
	}

	/** The doodads from the first on that look like some; the numbers after a damaged place come out as anything. */
	private int soundDoodads() {
		int count = 0;
		while ((count < this.doodads.size()) && this.doodads.get(count).isPlausible()) {
			count++;
		}
		return count;
	}

	private void readBody(final MapFileInput stream, final int start, final long doodadCount, final boolean skin)
			throws IOException {
		this.doodads.clear();
		this.terrainDoodads.clear();
		stream.backTo(start);
		for (int i = 0; i < doodadCount; i++) {
			final Doodad doodad = new Doodad();

			stream.at("doodad", i);
			doodad.load(stream, this.version, skin);

			this.doodads.add(doodad);
		}

		stream.at("the terrain doodads", -1);
		stream.readUInt8s(this.u2);

		for (int i = 0, l = stream.readInt(); i < l; i++) {
			final TerrainDoodad terrainDoodad = new TerrainDoodad();

			stream.at("terrain doodad", i);
			terrainDoodad.load(stream, this.version);

			this.terrainDoodads.add(terrainDoodad);
		}
	}

	/** What is wrong with the file, or null: a part of it that does not read is left out from there on. */
	public String getProblem() {
		return this.problem;
	}

	public void save(final LittleEndianDataOutputStream stream, final War3MapW3i mapInformation) throws IOException {
		final boolean skin = this.hasSkinId != null ? this.hasSkinId
				: ((mapInformation.getGameVersionMajor() * 100) + mapInformation.getGameVersionMinor()) >= 132;

		ParseUtils.writeWar3ID(stream, MAGIC_NUMBER);
		stream.writeInt(this.version);
		ParseUtils.writeUInt8Array(stream, this.u1);
		ParseUtils.writeUInt32(stream, this.doodads.size());

		for (final Doodad doodad : this.doodads) {
			doodad.save(stream, this.version, skin);
		}

		ParseUtils.writeUInt8Array(stream, this.u2);
		ParseUtils.writeUInt32(stream, this.terrainDoodads.size());

		for (final TerrainDoodad terrainDoodad : this.terrainDoodads) {
			terrainDoodad.save(stream, this.version);
		}
	}

	public int getByteLength() {
		int size = 24 + (this.terrainDoodads.size() * 16);
		final boolean skin = Boolean.TRUE.equals(this.hasSkinId);

		for (final Doodad doodad : this.doodads) {
			size += doodad.getByteLength(this.version, skin);
		}

		return size;
	}

	public int getVersion() {
		return this.version;
	}

	public short[] getU1() {
		return this.u1;
	}

	public List<Doodad> getDoodads() {
		return this.doodads;
	}

	public short[] getU2() {
		return this.u2;
	}

	public List<TerrainDoodad> getTerrainDoodads() {
		return this.terrainDoodads;
	}

}
