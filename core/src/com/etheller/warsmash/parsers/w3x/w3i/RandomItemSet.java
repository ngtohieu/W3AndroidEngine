package com.etheller.warsmash.parsers.w3x.w3i;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.parsers.w3x.MapFileInput;
import com.etheller.warsmash.util.ParseUtils;
import com.google.common.io.LittleEndianDataOutputStream;

public class RandomItemSet {
	private final List<RandomItem> items = new ArrayList<>();

	public void load(final MapFileInput stream) throws IOException {
		for (long i = 0, l = stream.readUInt32(); i < l; i++) {
			final RandomItem item = new RandomItem();

			item.load(stream);

			this.items.add(item);
		}
	}

	public void save(final LittleEndianDataOutputStream stream) throws IOException {
		ParseUtils.writeUInt32(stream, this.items.size());

		for (final RandomItem item : this.items) {
			item.save(stream);
		}
	}

	public int getByteLength() {
		return 4 + (this.items.size() * 8);
	}

	public List<RandomItem> getItems() {
		return this.items;
	}
}
