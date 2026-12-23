package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDoodad;

/**
 * The doodads of the map by type, each type's from west to east: scripts ask for them by type and place, some maps
 * thousands of times. The map's doodads never move; ones added later are found because the size tells.
 */
final class DoodadsByType {
	private static final class Placed {
		private final RenderDoodad doodad;
		private final int index;

		private Placed(final RenderDoodad doodad, final int index) {
			this.doodad = doodad;
			this.index = index;
		}
	}

	private final Map<String, Placed[]> typeToPlaced = new HashMap<>();
	private final int size;

	DoodadsByType(final List<RenderDoodad> doodads) {
		this.size = doodads.size();
		final Map<String, List<Placed>> types = new HashMap<>();
		for (int i = 0; i < this.size; i++) {
			final RenderDoodad doodad = doodads.get(i);
			types.computeIfAbsent(doodad.getTypeName(), type -> new ArrayList<>()).add(new Placed(doodad, i));
		}
		for (final Map.Entry<String, List<Placed>> type : types.entrySet()) {
			final Placed[] placed = type.getValue().toArray(new Placed[0]);
			Arrays.sort(placed, (a, b) -> Float.compare(a.doodad.getX(), b.doodad.getX()));
			this.typeToPlaced.put(type.getKey(), placed);
		}
	}

	boolean isOf(final List<RenderDoodad> doodads) {
		return this.size == doodads.size();
	}

	/** Those of the type from {@code minX} to {@code maxX}, in the order of the map file. */
	List<RenderDoodad> between(final String type, final float minX, final float maxX) {
		final Placed[] placed = this.typeToPlaced.get(type);
		if (placed == null) {
			return Collections.emptyList();
		}
		int low = 0;
		int high = placed.length;
		while (low < high) {
			final int middle = (low + high) >>> 1;
			if (placed[middle].doodad.getX() < minX) {
				low = middle + 1;
			}
			else {
				high = middle;
			}
		}
		final List<Placed> found = new ArrayList<>();
		for (int i = low; (i < placed.length) && !(placed[i].doodad.getX() > maxX); i++) {
			found.add(placed[i]);
		}
		found.sort((a, b) -> Integer.compare(a.index, b.index));
		final List<RenderDoodad> doodads = new ArrayList<>(found.size());
		for (final Placed one : found) {
			doodads.add(one.doodad);
		}
		return doodads;
	}
}
