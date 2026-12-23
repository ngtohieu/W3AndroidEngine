package com.etheller.warsmash.parsers.w3x.unitsdoo;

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

public class War3MapUnitsDoo {
	private static final War3ID MAGIC_NUMBER = War3ID.fromString("W3do");
	private int version = 8;
	private long unknown = 11;
	private final List<Unit> units = new ArrayList<>();
	private Unit.Layout layout;
	private String problem;

	public War3MapUnitsDoo(final InputStream stream, final War3MapW3i mapInformation) throws IOException {
		if (stream != null) {
			try {
				load(new MapFileInput("war3mapUnits.doo", stream), mapInformation);
			}
			catch (final MapFileInput.DamagedException e) {
				this.problem = e.getMessage();
			}
		}
	}

	private void load(final MapFileInput stream, final War3MapW3i mapInformation) throws IOException {
		final War3ID firstId = stream.readId();
		if (!MAGIC_NUMBER.equals(firstId)) {
			Log.warn("war3mapUnits.doo does not start as such a file does, no unit is placed");
			return;
		}

		this.version = stream.readVersion();
		this.unknown = stream.readUInt32();
		final int count = stream.readInt();
		final int body = stream.position();

		// The header tells the layout for most files, but a Reforged save of an older map has other optional fields
		// than its version says; the layout that takes exactly the whole file is the right one.
		final Unit.Layout expected = Unit.Layout.of(this.version, this.unknown, mapInformation);
		List<Unit> firstFit = null;
		Unit.Layout firstFitLayout = null;
		int mostSound = -1;
		Unit.Layout mostSoundLayout = null;
		final List<Unit> units = new ArrayList<>();
		for (final Unit.Layout layout : candidates(expected)) {
			units.clear();
			try {
				readUnits(stream, body, count, layout, units);
				if (stream.remaining() == 0) {
					if (soundUnits(units) == units.size()) {
						this.layout = layout;
						this.units.addAll(units);
						return;
					}
					if (firstFit == null) {
						firstFit = new ArrayList<>(units);
						firstFitLayout = layout;
					}
				}
			}
			catch (final MapFileInput.DamagedException e) {
				// Not this layout.
			}
			final int sound = soundUnits(units);
			if (sound > mostSound) {
				mostSound = sound;
				mostSoundLayout = layout;
			}
		}
		if ((firstFit != null) && (soundUnits(firstFit) >= mostSound)) {
			// A layout takes exactly the whole file, though not all it reads looks like units; no other shows more.
			this.layout = firstFitLayout;
			this.units.addAll(firstFit);
			return;
		}
		// No layout fits: the one the header tells keeps what is there, unless the file is damaged; then it is the
		// one that reads furthest into it.
		this.layout = expected;
		try {
			readUnits(stream, body, count, expected, this.units);
		}
		catch (final MapFileInput.DamagedException e) {
			this.problem = e.getMessage();
			if (mostSoundLayout != expected) {
				this.layout = mostSoundLayout;
				this.units.clear();
				try {
					readUnits(stream, body, count, mostSoundLayout, this.units);
				}
				catch (final MapFileInput.DamagedException other) {
					this.problem = other.getMessage();
				}
			}
			if (mostSound < this.units.size()) {
				this.problem += "; the entries from unit " + mostSound + " on are left out, it is no unit";
				this.units.subList(mostSound, this.units.size()).clear();
			}
		}
	}

	private static void readUnits(final MapFileInput stream, final int start, final int count,
			final Unit.Layout layout, final List<Unit> units) throws IOException {
		stream.backTo(start);
		for (int i = 0; i < count; i++) {
			final Unit unit = new Unit();

			stream.at("unit", i);
			unit.load(stream, layout);

			units.add(unit);
		}
	}

	/** The units from the first on that look like some. */
	private static int soundUnits(final List<Unit> units) {
		int count = 0;
		while ((count < units.size()) && units.get(count).isPlausible()) {
			count++;
		}
		return count;
	}

	/** What is wrong with the file, or null: a part of it that does not read is left out from there on. */
	public String getProblem() {
		return this.problem;
	}

	/** The layout the header tells first, then every other combination of the optional fields. */
	private static List<Unit.Layout> candidates(final Unit.Layout expected) {
		final List<Unit.Layout> layouts = new ArrayList<>();
		layouts.add(expected);
		for (int bits = 0; bits < 16; bits++) {
			final Unit.Layout layout = new Unit.Layout((bits & 1) != 0, (bits & 2) != 0, (bits & 4) != 0,
					(bits & 8) != 0);
			if (!layout.sameAs(expected)) {
				layouts.add(layout);
			}
		}
		return layouts;
	}

	public void save(final LittleEndianDataOutputStream stream, final War3MapW3i mapInformation) throws IOException {
		final Unit.Layout saved = this.layout != null ? this.layout : Unit.Layout.of(this.version, this.unknown, mapInformation);
		ParseUtils.writeWar3ID(stream, MAGIC_NUMBER);
		stream.writeInt(this.version);
		ParseUtils.writeUInt32(stream, this.unknown);
		stream.writeInt(this.units.size());

		for (final Unit unit : this.units) {
			unit.save(stream, saved);
		}
	}

	public int getByteLength() {
		final Unit.Layout saved = this.layout != null ? this.layout : Unit.Layout.of(this.version, this.unknown, false);
		int size = 16;

		for (final Unit unit : this.units) {
			size += unit.getByteLength(saved);
		}

		return size;
	}

	public List<Unit> getUnits() {
		return this.units;
	}

	public int getVersion() {
		return this.version;
	}

	public void setVersion(final int version) {
		this.version = version;
	}
}
