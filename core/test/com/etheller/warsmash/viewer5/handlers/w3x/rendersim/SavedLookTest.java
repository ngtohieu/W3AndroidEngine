package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget.UnitAnimationListenerImpl;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedLook;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** The look a script gave a doodad or a destructable is the one of the loaded game. */
class SavedLookTest {
	private static final String[] NAMES = { "Stand", "Stand Alternate", "Death", "Death Alternate", "Birth" };

	private static MdxComplexInstance instance(final String... names) {
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		// allocate skips the field initializers that give these.
		instance.lights = new ArrayList<>();
		instance.attachments = new ArrayList<>();
		instance.particleEmitters = new ArrayList<>();
		instance.particleEmitters2 = new ArrayList<>();
		instance.ribbonEmitters = new ArrayList<>();
		instance.eventObjectEmitters = new ArrayList<>();
		TestObjects.set(instance, "rendered", true);
		instance.vertexColor = new float[] { 1, 1, 1, 1 };
		instance.setAnimationSpeed(1);
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		model.sequences = new ArrayList<>();
		for (int i = 0; i < names.length; i++) {
			final MdlxSequence sequence = new MdlxSequence();
			sequence.name = names[i];
			sequence.interval = new long[] { i * 1000, (i * 1000) + 900 };
			// The stand animations loop.
			sequence.flags = names[i].startsWith("Stand") ? 0 : 1;
			model.sequences.add(new Sequence(sequence));
		}
		TestObjects.set(model, "ok", true);
		TestObjects.set(instance, "model", model);
		instance.sequence = -1;
		return instance;
	}

	private static RenderDoodad doodad(final MdxComplexInstance instance) {
		final RenderDoodad doodad = TestObjects.allocate(RenderDoodad.class);
		return prepared(doodad, instance);
	}

	private static <T extends RenderDoodad> T prepared(final T doodad, final MdxComplexInstance instance) {
		TestObjects.set(doodad, "instance", instance);
		TestObjects.set(doodad, "row", new Element("LTlt", new DataTable(null)));
		TestObjects.set(doodad, "scriptPlayerColor", -1);
		return doodad;
	}

	private static RenderDestructable destructable(final MdxComplexInstance instance, final float life) {
		final CDestructable game = new CDestructable(1, 0, 0, life,
				TestObjects.allocate(CDestructableType.class), null, null);
		final RenderDestructable destructable = prepared(TestObjects.allocate(RenderDestructable.class), instance);
		TestObjects.set(destructable, "simulationDestructable", game);
		TestObjects.set(destructable, "map", TestObjects.allocate(War3MapViewer.class));
		TestObjects.set(destructable, "waitingSpeed", 1f);
		TestObjects.set(destructable, "life", life);
		// It is not to be put among the ones to update.
		TestObjects.set(destructable, "active", true);
		final UnitAnimationListenerImpl listener = new UnitAnimationListenerImpl(instance, 0, 0);
		TestObjects.set(destructable, "unitAnimationListenerImpl", listener);
		if (!instance.isWaiting()) {
			listener.playAnimation(true, PrimaryTag.STAND, SequenceUtils.EMPTY, 1, true);
		}
		return destructable;
	}

	private static String shown(final MdxComplexInstance instance) {
		return ((MdxModel) instance.model).sequences.get(instance.sequence).getName() + " "
				+ (instance.frame - (instance.sequence * 1000));
	}

	@Test
	void aDoodadGoesOnInTheAnimationOfTheScript() {
		final MdxComplexInstance instance = instance(NAMES);
		final RenderDoodad doodad = doodad(instance);
		assertNull(doodad.captureLook(), "untouched");
		doodad.playAnimation("death");
		instance.setFrame(2450);
		final SavedLook look = doodad.captureLook();
		assertEquals("LTlt", look.type);

		final MdxComplexInstance loadedInstance = instance(NAMES);
		final RenderDoodad loaded = doodad(loadedInstance);
		loaded.restoreLook(look);
		assertEquals("Death 450", shown(loadedInstance));
		assertTrue(loaded.holdsScriptedEnd());
		assertEquals(450, loaded.captureLook().sequenceTime);

		// Other graphics have the sequences elsewhere, or have none of the name.
		final MdxComplexInstance otherInstance = instance("Birth", "Death");
		doodad(otherInstance).restoreLook(look);
		assertEquals("Death 450", shown(otherInstance));
		final MdxComplexInstance withoutInstance = instance("Stand");
		final RenderDoodad without = doodad(withoutInstance);
		without.restoreLook(look);
		assertEquals(-1, withoutInstance.sequence);
		assertFalse(without.holdsScriptedEnd());
	}

	@Test
	void anOpenGateStaysOpen() {
		final MdxComplexInstance instance = instance(NAMES);
		final RenderDestructable gate = destructable(instance, 0);
		gate.setAnimation("death alternate", 0);
		gate.setScriptColor(1, 0.5f, 0.25f, 1);
		instance.setFrame(3899);
		final SavedLook look = gate.captureLook();
		assertEquals(gate.getSimulationDestructable(), look.destructable);

		final MdxComplexInstance loadedInstance = instance(NAMES);
		final RenderDestructable loaded = destructable(loadedInstance, 0);
		loaded.restoreLook(look);
		assertEquals("Death Alternate 899", shown(loadedInstance));
		assertArrayEquals(new float[] { 1, 0.5f, 0.25f, 1 }, loadedInstance.vertexColor);
		assertFalse(loaded.hasPendingChange(), "it does not fall again");
	}

	@Test
	void aQueuedAnimationStillFollowsAndAHiddenOneStaysHidden() {
		final MdxComplexInstance instance = instance(NAMES);
		final RenderDestructable elevator = destructable(instance, 50);
		elevator.setAnimation("birth", 50);
		elevator.queueAnimation("stand alternate", 50);
		elevator.setAnimationSpeed(0.5f);
		elevator.setHidden(true);
		instance.setFrame(4100);

		final MdxComplexInstance loadedInstance = instance(NAMES);
		final RenderDestructable loaded = destructable(loadedInstance, 50);
		loaded.restoreLook(elevator.captureLook());
		assertEquals("Birth 100", shown(loadedInstance));
		assertEquals(0.5f, loadedInstance.getAnimationSpeed());
		assertTrue(loadedInstance.hidden());
		loadedInstance.sequenceEnded = true;
		loaded.getUnitAnimationListenerImpl().update();
		assertEquals("Stand Alternate 0", shown(loadedInstance));
		loaded.setHidden(false);
		assertFalse(loaded.captureLook().hidden);
	}

	private static RenderDestructable unseen(final float life) {
		final MdxComplexInstance waiting = instance(NAMES);
		TestObjects.set(waiting, "waiting", true);
		return destructable(waiting, life);
	}

	private static String seen(final RenderDestructable destructable) {
		final MdxComplexInstance instance = destructable.getInstance();
		TestObjects.set(instance, "waiting", false);
		TestObjects.call(destructable, "replayWaitingScript", new Class<?>[0]);
		return instance.sequence == -1 ? "nothing" : shown(instance);
	}

	@Test
	void oneNotSeenSinceTheLoadShowsItWhenItIs() {
		final MdxComplexInstance instance = instance(NAMES);
		final RenderDestructable gate = destructable(instance, 0);
		gate.setAnimation("death alternate", 0);
		instance.setFrame(3300);
		final SavedLook look = gate.captureLook();

		final RenderDestructable loaded = unseen(0);
		loaded.restoreLook(look);
		final RenderDestructable again = unseen(0);
		again.restoreLook(loaded.captureLook());
		assertEquals("Death Alternate 300", seen(again), "saved a second time before it was seen");

		loaded.setAnimation("stand", 0);
		assertEquals("Stand 0", seen(loaded), "the script has asked for another since");

		final RenderDestructable restored = unseen(50);
		restored.restoreLook(look);
		assertEquals("nothing", seen(restored), "it came back to life since");
	}

	@Test
	void anAnimationAskedForBeforeItWasSeenIsKept() {
		final RenderDestructable gate = unseen(50);
		gate.setAnimation("stand alternate", 50);
		final RenderDestructable loaded = unseen(50);
		loaded.restoreLook(gate.captureLook());
		assertEquals("Stand Alternate 0", seen(loaded));
	}
}
