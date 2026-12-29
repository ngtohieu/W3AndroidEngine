package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDoodad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CDestructableData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;

/** What a map places with the skin of another type is of its own type and only looks like the other. */
class PlacedSkinTest extends WorldFrameRig {
	private static final War3ID UNKNOWN = War3ID.fromString("none");

	private final Warcraft3MapRuntimeObjectData data = TestObjects.allocate(Warcraft3MapRuntimeObjectData.class);

	private static ObjectData types(final String... rows) {
		final Map<String, GameObject> types = new HashMap<>();
		for (final String row : rows) {
			final String[] fields = row.split(" ");
			final Element type = new Element(fields[0], new DataTable(null));
			for (int i = 1; i < fields.length; i++) {
				type.setField(fields[i].split("=")[0], fields[i].split("=")[1]);
			}
			types.put(fields[0], type);
		}
		return (ObjectData) Proxy.newProxyInstance(ObjectData.class.getClassLoader(), new Class<?>[] { ObjectData.class },
				(proxy, method, args) -> types.get(args[0].toString()));
	}

	@BeforeEach
	void theTypes() {
		final ObjectData destructables = types("LTlt HP=50 targType=tree", "LTg1 HP=500 targType=debris");
		TestObjects.set(this.data, "doodads", types("ATgr defScale=1", "ASx0 defScale=2"));
		TestObjects.set(this.data, "destructibles", destructables);
		TestObjects.set(this.map, "replayVisionPlayer", TestObjects.get(this.map, "REPLAY_VISION_NONE"));
		this.map.pathingTextures = new CPathingTextures(null);
		TestObjects.set(this.map.simulation, "destructableData",
				new CDestructableData(destructables, this.map.pathingTextures));
		TestObjects.set(this.map.simulation, "destructableChanges", new CDestructableChanges());
		TestObjects.set(this.map.simulation, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.map.simulation, "handleIdToDestructable", new HashMap<>());
		TestObjects.set(this.map.simulation, "destructables", new ArrayList<>());
		TestObjects.set(this.map.simulation, "worldCollision",
				new CWorldCollision(new Rectangle(-4096, -4096, 8192, 8192), 128));
	}

	private void place(final String type, final War3ID skin) {
		assertTrue(MapViewerDoodads.createDestructableOrDoodad(this.map, War3ID.fromString(type), skin, this.data, 0,
				new float[] { 64, 64, 0 }, 0, (short) 100, new float[] { 1, 1, 1 }));
	}

	private static String look(final Object peer) {
		return ((GameObject) TestObjects.get(peer, "row")).getId();
	}

	private void assertDoodad(final int index, final String type, final String look) {
		final RenderDoodad doodad = this.map.doodads.get(index);
		assertEquals(type, doodad.getTypeName());
		assertEquals(War3ID.fromString(type).getValue(), doodad.getTypeId());
		assertEquals(type, doodad.captureLook().type);
		assertEquals(look, look(doodad));
	}

	@Test
	void aDoodadIsFoundByItsOwnTypeAndLooksLikeItsSkin() {
		place("ATgr", War3ID.fromString("ASx0"));
		place("ATgr", War3ID.fromString("ATgr"));
		place("ATgr", UNKNOWN);
		MapViewerDoodads.setDoodadAnimation(this.map, "ATgr", null, 64, 64, 500, false, "hide", false);
		assertDoodad(0, "ATgr", "ASx0");
		assertDoodad(1, "ATgr", "ATgr");
		assertDoodad(2, "ATgr", "ATgr");
	}

	@Test
	void aDestructableHasTheLifeOfItsOwnTypeAndTheLookOfItsSkin() {
		place("LTlt", War3ID.fromString("LTg1"));
		place("LTlt", UNKNOWN);
		final CDestructable gate = this.map.simulation.getDestructables().get(0);
		assertEquals("LTlt", gate.getDestType().getTypeId().asStringValue());
		assertEquals(50, gate.getLife());
		assertEquals("LTg1", look(this.map.getRenderPeer(gate)));
		assertEquals("LTlt", look(this.map.getRenderPeer(this.map.simulation.getDestructables().get(1))));
	}
}
