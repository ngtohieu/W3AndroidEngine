package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

/** Copies that go on with the arrays of the fields they were made from until one of them changes. */
class FieldMapCopyTest {
	private static String text(final FieldMap map) {
		final Map<String, String> fields = new TreeMap<>();
		for (final StringKey key : map.keyList()) {
			fields.put(key.getString(), map.get(key).get(0));
		}
		assertEquals(map.size(), fields.size());
		return fields.toString();
	}

	@Test
	void aChangeOfOneIsSeenInNoOther() {
		final Random random = new Random(5);
		for (int round = 0; round < 300; round++) {
			final List<FieldMap> maps = new ArrayList<>();
			final List<Map<String, String>> expected = new ArrayList<>();
			maps.add(new FieldMap());
			expected.add(new TreeMap<>());
			final Map<FieldMap.SameElements, FieldMap.SameElements> known = new HashMap<>();
			for (int step = 0; step < 120; step++) {
				final int at = random.nextInt(maps.size());
				final FieldMap map = maps.get(at);
				final String name = "Cost" + random.nextInt(12);
				final String value = Integer.toString(random.nextInt(3));
				switch (random.nextInt(6)) {
				case 0:
					maps.add(map.copy());
					expected.add(new TreeMap<>(expected.get(at)));
					break;
				case 1:
					map.compact();
					map.share(known);
					break;
				case 2:
					map.remove(new StringKey(name));
					expected.get(at).remove(name);
					break;
				case 3:
					if (map.containsKey(name)) {
						map.replace(name, HashedGameObject.sharedList(value));
						expected.get(at).put(name, value);
					}
					break;
				default:
					map.put(HashedGameObject.sharedKey(name), HashedGameObject.sharedList(value));
					expected.get(at).put(name, value);
				}
				for (int i = 0; i < maps.size(); i++) {
					assertEquals(expected.get(i).toString(), text(maps.get(i)));
				}
			}
		}
	}
}
