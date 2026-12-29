package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

class SavedHotfixClassesTest {
	private static final String ITERATOR = "com.badlogic.gdx.utils.Array$ArrayIterator";
	private static final String QUADTREE = "com.etheller.warsmash.util.Quadtree";

	private static byte[] table(final String[][] classes) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(bytes)) {
			out.writeInt(1);
			out.writeInt(classes.length);
			for (final String[] saved : classes) {
				out.writeUTF(saved[0]);
				out.writeInt(saved.length - 1);
				for (int i = 1; i < saved.length; i++) {
					out.writeUTF(saved[i]);
				}
			}
		}
		return bytes.toByteArray();
	}

	@Test
	void aReleaseBuildsIteratorWithItsFieldTypeErasedByR8IsAccepted() throws IOException {
		SavedObjectGraph.checkClassesMatch(table(new String[][] { { ITERATOR, ITERATOR + "#$r8$classId#byte",
				ITERATOR + "#array#java.lang.Object", ITERATOR + "#index#int", ITERATOR + "#valid#boolean" } }));
	}

	@Test
	void quadtreeVisitorsOfAnOlderSaveAreRetired() throws IOException {
		SavedObjectGraph.checkClassesMatch(table(new String[][] {
				{ QUADTREE + "$NodeAdder", QUADTREE + "$NodeAdder#splitDepth#int",
						QUADTREE + "$NodeAdder#this$0#" + QUADTREE },
				{ QUADTREE + "$UniqueNodeAdder", QUADTREE + "$UniqueNodeAdder#this$0#" + QUADTREE } }));
	}

	private static final String SIMULATION = "com.etheller.warsmash.viewer5.handlers.w3x.simulation.";
	private static final String CHAIN = SIMULATION + "abilitybuilder.behavior.action.structural.ABActionChainEffect";
	private static final String MISSILE = SIMULATION
			+ "abilitybuilder.behavior.action.projectile.ABActionCreateUnitTargetedBouncingProjectile";
	private static final String CONSECRATION = SIMULATION
			+ "abilities.skills.neutral.forsakenpaladin.CAbilityConsecration";
	private static final String UNIT = "#" + SIMULATION + "CUnit";
	private static final String STORE = "val$localStore#java.util.Map";

	/** A class as a release wrote it: its name, then the names and types of its fields. */
	private static String[] saved(final String name, final String... fields) {
		final String[] line = new String[fields.length + 1];
		line[0] = name;
		for (int i = 0; i < fields.length; i++) {
			line[i + 1] = name + "#" + fields[i];
		}
		return line;
	}

	@Test
	void aSpellOnItsWayInASaveOfTheReleaseIsAccepted() throws IOException {
		for (final String[] spell : new String[][] {
				saved(CHAIN + "$2", "this$0#" + CHAIN, "val$caster" + UNIT, "val$castId#int",
						"val$game#" + SIMULATION + "CSimulation", "val$hitUnits#java.util.Set", STORE,
						"val$multiBounce#boolean", "val$originUnitTarget" + UNIT, "val$remainingJumps#int"),
				saved(MISSILE + "$1", "this$0#" + MISSILE, "val$caster" + UNIT, "val$castId#int",
						"val$hitUnits#java.util.Set", STORE, "val$multiBounce#boolean", "val$theTarget" + UNIT),
				saved(MISSILE + "$2", "this$0#" + MISSILE, "val$caster" + UNIT, "val$castId#int",
						"val$game#" + SIMULATION + "CSimulation", "val$hitUnits#java.util.Set", STORE,
						"val$multiBounce#boolean", "val$originUnitTarget" + UNIT, "val$remainingJumps#int"),
				saved(MISSILE + "$4", "this$0#" + MISSILE, "val$caster" + UNIT, "val$castId#int",
						"val$hitUnits#java.util.Set", "val$jumpUnit" + UNIT, STORE, "val$multiBounce#boolean"),
				saved(CONSECRATION + "$1", "pulse#int", "val$area#float", "val$caster" + UNIT, "val$damage#float",
						"val$ground#" + SIMULATION + "util.SimulationRenderComponentModel", "val$heal#float",
						"val$healingReduction#float", "val$pulses#int", "val$x#float", "val$y#float") }) {
			assertDoesNotThrow(() -> SavedObjectGraph.checkClassesMatch(table(new String[][] { spell })), spell[0]);
		}
	}

	/** The release sent every jump from the caster and counted the jumps from the start at every hit. */
	@Test
	void aMissileOfTheReleaseGoesOnFromTheCaster() throws Exception {
		final Class<?> type = Class.forName(SavedObjectGraph.loadedClassName(MISSILE + "$4"));
		final Object missile = TestObjects.allocate(type);
		TestObjects.set(missile, "caster", TestObjects.allocate(CUnit.class));
		TestObjects.set(missile, "castId", 7);
		final Object loaded = TestObjects.allocate(type);
		InPlaceOldSave.of(missile, "missile").without(type, "theSource", "remainingJumps").loadInto(loaded, "missile");
		assertEquals(7, TestObjects.get(loaded, "castId"));
		assertNotNull(TestObjects.get(loaded, "caster"));
		assertSame(TestObjects.get(loaded, "caster"), TestObjects.get(loaded, "theSource"));
		assertEquals(-1, TestObjects.get(loaded, "remainingJumps"));
	}
}
