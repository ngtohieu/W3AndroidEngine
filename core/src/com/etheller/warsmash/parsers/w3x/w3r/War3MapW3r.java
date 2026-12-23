package com.etheller.warsmash.parsers.w3x.w3r;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.parsers.w3x.MapFileInput;

import com.google.common.io.LittleEndianDataOutputStream;

public class War3MapW3r {
	private int version;
	private final List<Region> regions = new ArrayList<>();
	private String problem;

	public War3MapW3r(final InputStream stream) throws IOException {
		if (stream != null) {
			load(new MapFileInput("war3map.w3r", stream));
		}
	}

	/** Map protectors write junk into the count: the regions that are there are read. */
	private void load(final MapFileInput stream) throws IOException {
		try {
			this.version = stream.readVersion();
			final int count = stream.readInt();
			if (count < 0) {
				throw stream.damaged("a count of " + count + " regions");
			}
			for (int i = 0; i < count; i++) {
				final Region region = new Region();

				stream.at("region", i);
				region.load(stream, this.version);

				this.regions.add(region);
			}
		}
		catch (final MapFileInput.DamagedException e) {
			this.problem = e.getMessage();
		}
	}

	/** What is wrong with the file, or null: a part of it that does not read is left out from there on. */
	public String getProblem() {
		return this.problem;
	}

	public void save(final LittleEndianDataOutputStream stream) throws IOException {
		stream.writeInt(this.version);
		stream.writeInt(this.regions.size());
		for (final Region unit : this.regions) {
			unit.save(stream, this.version);
		}
	}

	public int getVersion() {
		return this.version;
	}

	public void setVersion(final int version) {
		this.version = version;
	}

	public List<Region> getRegions() {
		return this.regions;
	}

}
