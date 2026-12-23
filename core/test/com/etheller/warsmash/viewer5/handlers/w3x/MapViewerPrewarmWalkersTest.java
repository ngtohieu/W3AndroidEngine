package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;

/** The unit types whose path search data the loading makes: one of each kind of ground the first orders ask about. */
class MapViewerPrewarmWalkersTest {
	private final Map<War3ID, CUnitType> types = new LinkedHashMap<>();
	private final List<String> parsedAhead = new ArrayList<>();

	private void type(final String id, final MovementType movementType, final float collision, final int speed,
			final String... makes) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "typeId", War3ID.fromString(id));
		TestObjects.set(type, "movementType", movementType);
		TestObjects.set(type, "collisionSize", collision);
		TestObjects.set(type, "speed", speed);
		TestObjects.set(type, "building", speed == 0);
		TestObjects.set(type, "unitsTrained", (speed == 0) ? ids(makes) : Collections.emptyList());
		TestObjects.set(type, "structuresBuilt", (speed == 0) ? Collections.emptyList() : ids(makes));
		TestObjects.set(type, "upgradesTo", Collections.emptyList());
		this.types.put(War3ID.fromString(id), type);
	}

	private static List<War3ID> ids(final String... ids) {
		final List<War3ID> list = new ArrayList<>();
		for (final String id : ids) {
			list.add(War3ID.fromString(id));
		}
		return list;
	}

	private List<String> walkers(final List<War3ID> onMap, final List<War3ID> named) {
		final List<String> walkers = new ArrayList<>();
		for (final CUnitType type : MapViewerPrewarm.walkers(onMap, named, this.types::get, id -> {
			this.parsedAhead.add(id.asStringValue());
			return this.types.get(id);
		})) {
			walkers.add(type.getTypeId().asStringValue());
		}
		return walkers;
	}

	@Test
	void unitsThatShareTheirSearchDataTakeOnePlace() {
		type("fly1", MovementType.FLY, 16f, 300);
		type("fly2", MovementType.FLY, 48f, 300);
		type("foo1", MovementType.FOOT, 16f, 300);
		type("foo2", MovementType.FOOT, 31f, 300);
		type("hor1", MovementType.HORSE, 20f, 300);
		type("foo3", MovementType.FOOT, 32f, 300);
		type("foo4", MovementType.FOOT, 8f, 300);
		type("foo5", MovementType.FOOT, 72f, 300);
		assertEquals(Arrays.asList("foo1", "foo3", "foo4", "foo5"),
				walkers(ids("fly1", "fly2", "foo1", "foo2", "hor1", "foo3", "foo4", "foo5"), ids()));
	}

	@Test
	void whatTheUnitsOnTheMapLeadToComesBeforeWhatTheScriptNames() {
		type("work", MovementType.FOOT, 16f, 300, "barr");
		type("barr", MovementType.DISABLED, 100f, 0, "knig", "work", "none");
		type("knig", MovementType.HORSE, 32f, 300);
		type("name", MovementType.AMPHIBIOUS, 16f, 300);
		assertEquals(Arrays.asList("work", "knig", "name"), walkers(ids("work"), ids("barr", "name", "knig")));
		assertEquals(Arrays.asList("barr", "knig", "none", "name"), this.parsedAhead);
	}

	@Test
	void nothingMoreIsReadOnceThePlacesAreTaken() {
		type("foo1", MovementType.FOOT, 8f, 300, "barr");
		type("foo2", MovementType.FOOT, 16f, 300);
		type("foo3", MovementType.FOOT, 32f, 300);
		type("foo4", MovementType.FOOT, 48f, 300);
		type("barr", MovementType.DISABLED, 100f, 0, "ship");
		type("ship", MovementType.FLOAT, 48f, 300);
		assertEquals(Arrays.asList("foo1", "foo2", "foo3", "foo4"),
				walkers(ids("foo1", "foo2", "foo3", "foo4"), ids("ship")));
		assertEquals(Collections.emptyList(), this.parsedAhead);
	}
}
