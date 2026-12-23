package com.etheller.warsmash.units.custom;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.util.War3ID;

public final class ChangeMap implements Iterable<Map.Entry<War3ID, List<Change>>> {
	private final Map<War3ID, List<Change>> idToChanges = new LinkedHashMap<>();

	public void add(final War3ID war3Id, final Change change) {
		getOrMake(war3Id).add(change);
	}

	/** The changes of the field, an empty list put there for a field without any. */
	List<Change> getOrMake(final War3ID war3Id) {
		List<Change> list = this.idToChanges.get(war3Id);
		if (list == null) {
			// most fields have one change
			list = new ArrayList<>(1);
			this.idToChanges.put(war3Id, list);
		}
		return list;
	}

	public void add(final War3ID war3Id, final List<Change> changes) {
		for (final Change change : changes) {
			add(war3Id, change);
		}
	}

	public List<Change> get(final War3ID war3ID) {
		return this.idToChanges.get(war3ID);
	}

	public void delete(final War3ID war3ID, final Change change) {
		if (this.idToChanges.containsKey(war3ID)) {
			final List<Change> changeList = this.idToChanges.get(war3ID);
			changeList.remove(change);
			if (changeList.isEmpty()) {
				this.idToChanges.remove(war3ID);
			}
		}
	}

	@Override
	public Iterator<Map.Entry<War3ID, List<Change>>> iterator() {
		return this.idToChanges.entrySet().iterator();
	}

	public int size() {
		return this.idToChanges.size();
	}

	public void clear() {
		this.idToChanges.clear();
	}
}
