package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget.UnitAnimationListenerImpl;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedUnitLook;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** A game saved in the middle of a scene goes on with its units as they were: their poses, what follows and their gaze. */
class UnitsOfASceneSavedTest {
	private static final String[] NAMES = { "Stand", "Stand Talk", "Spell", "Attack", "Cinematic Agree One", "Walk" };

	private final Map<CUnit, RenderUnit> peers = new HashMap<>();
	private final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);

	UnitsOfASceneSavedTest() {
		TestObjects.set(this.viewer, "unitToRenderPeer", this.peers);
	}

	private static MdxComplexInstance instance(final String... names) {
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		// allocate skips the field initializers that give these.
		instance.lights = new ArrayList<>();
		instance.attachments = new ArrayList<>();
		instance.particleEmitters = new ArrayList<>();
		instance.particleEmitters2 = new ArrayList<>();
		instance.ribbonEmitters = new ArrayList<>();
		instance.eventObjectEmitters = new ArrayList<>();
		TestObjects.set(instance, "worldLocation", new Vector3());
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		model.sequences = new ArrayList<>();
		for (int i = 0; i < names.length; i++) {
			final MdlxSequence sequence = new MdlxSequence();
			sequence.name = names[i];
			sequence.interval = new long[] { i * 1000, (i * 1000) + 900 };
			sequence.flags = names[i].startsWith("Stand") || names[i].equals("Walk") ? 0 : 1;
			model.sequences.add(new Sequence(sequence));
		}
		TestObjects.set(model, "ok", true);
		TestObjects.set(instance, "model", model);
		instance.sequence = -1;
		return instance;
	}

	/** The peer of a unit, which stands. */
	private RenderUnit peerOf(final CUnit unit, final String... names) {
		final RenderUnit peer = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(peer, "simulationUnit", unit);
		peer.instance = instance(names);
		TestObjects.set(peer, "unitAnimationListenerImpl", new UnitAnimationListenerImpl(peer.instance, 0, 0));
		peer.resetAnimation();
		this.peers.put(unit, peer);
		return peer;
	}

	private static CUnit unit() {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "life", 100f);
		return unit;
	}

	private static String shown(final RenderUnit unit) {
		return NAMES[unit.instance.sequence] + " " + (unit.instance.frame - (unit.instance.sequence * 1000)) + " x"
				+ unit.instance.getAnimationSpeed();
	}

	/** The next animation, as when the shown one has come to its end. */
	private static String next(final RenderUnit unit) {
		unit.instance.sequenceEnded = true;
		((UnitAnimationListenerImpl) TestObjects.get(unit, "unitAnimationListenerImpl")).update();
		return NAMES[unit.instance.sequence];
	}

	@Test
	void aUnitGoesOnInItsAnimationAndWithThoseQueued() {
		final CUnit unit = unit();
		final RenderUnit saved = peerOf(unit, NAMES);
		assertNull(saved.captureLook(), "every unit of a loaded game stands");
		saved.playAnimation("spell");
		saved.queueAnimation("Cinematic Agree One");
		saved.queueAnimation("stand talk");
		saved.instance.setFrame(2450);
		final SavedUnitLook look = saved.captureLook();

		final RenderUnit loaded = peerOf(unit, NAMES);
		loaded.restoreLook(this.viewer, look);
		assertEquals("Spell 450 x1.0", shown(loaded));
		assertEquals("Cinematic Agree One", next(loaded));
		assertEquals("Stand Talk", next(loaded));
		assertEquals("Stand Talk", next(loaded), "it goes on talking");
	}

	@Test
	void aSaveAtAnyMomentOfAChainOfAnimationsGoesOnFromThere() {
		final String[] chain = { "spell", "attack", "Cinematic Agree One", "stand talk" };
		final CUnit unit = unit();
		final RenderUnit played = peerOf(unit, NAMES);
		played.playAnimation(chain[0]);
		for (int i = 1; i < chain.length; i++) {
			played.queueAnimation(chain[i]);
		}
		for (int moment = 0; moment < 20; moment++) {
			if ((moment % 5) == 4) {
				next(played);
			}
			played.instance.setFrame((played.instance.sequence * 1000) + (moment * 40));
			final RenderUnit loaded = peerOf(unit, NAMES);
			loaded.restoreLook(this.viewer, played.captureLook());
			assertEquals(shown(played), shown(loaded));
			// one that was itself loaded is saved as the first
			final RenderUnit again = peerOf(unit, NAMES);
			again.restoreLook(this.viewer, loaded.captureLook());
			for (int i = moment / 5; i < chain.length; i++) {
				next(loaded);
				assertEquals(NAMES[loaded.instance.sequence], next(again));
			}
			assertEquals("Stand Talk", NAMES[again.instance.sequence]);
		}
	}

	@Test
	void anAnimationAskedForByItsNumberAndItsSpeedAreKept() {
		final CUnit unit = unit();
		final RenderUnit saved = peerOf(unit, NAMES);
		saved.playAnimation(1);
		assertEquals("Stand Talk", next(saved));
		final RenderUnit loaded = peerOf(unit, NAMES);
		loaded.restoreLook(this.viewer, saved.captureLook());
		assertEquals("Stand Talk", next(loaded));

		((UnitAnimationListenerImpl) TestObjects.get(saved, "unitAnimationListenerImpl")).playAnimation(true, 3, 0.5f,
				true);
		final RenderUnit slow = peerOf(unit, NAMES);
		slow.setScriptTimeScale(2);
		slow.restoreLook(this.viewer, saved.captureLook());
		assertEquals("Attack 0 x1.0", shown(slow));
	}

	@Test
	void otherGraphicsShowTheSequenceOfTheNameOrTheTags() {
		final CUnit unit = unit();
		final RenderUnit saved = peerOf(unit, NAMES);
		saved.playAnimation("walk");
		final RenderUnit moved = peerOf(unit, "Walk", "Stand");
		moved.restoreLook(this.viewer, saved.captureLook());
		assertEquals(0, moved.instance.sequence);
		final RenderUnit without = peerOf(unit, "Stand");
		without.restoreLook(this.viewer, saved.captureLook());
		assertEquals(0, without.instance.sequence);
	}

	@Test
	void theGazeIsKeptAndFollowsAUnitThatChangesItsModel() {
		final CUnit unit = unit();
		final CUnit target = unit();
		peerOf(target, NAMES);
		final RenderUnit saved = peerOf(unit, NAMES);
		saved.lockTargetFacing("head", this.peers.get(target), 1, 2, 90);
		saved.lockTargetFacing("turret", saved, 0, 0, 5);
		final SavedUnitLook look = saved.captureLook();

		final RenderUnit loadedTarget = peerOf(target, NAMES);
		final RenderUnit loaded = peerOf(unit, NAMES);
		loaded.restoreLook(this.viewer, look);
		assertEquals(90, gazeHeight(loaded, "headFacingLock"));
		assertEquals(5, gazeHeight(loaded, "turretFacingLock"));

		// It changes its type: the peer stays and gets another model.
		loadedTarget.instance = instance(NAMES);
		TestObjects.set(loadedTarget.instance, "worldLocation", new Vector3(0, 0, 100));
		assertEquals(190, gazeHeight(loaded, "headFacingLock"));

		// The target is gone from the loaded game.
		this.peers.remove(target);
		final RenderUnit alone = peerOf(unit, NAMES);
		alone.restoreLook(this.viewer, look);
		assertNull(TestObjects.get(TestObjects.get(alone, "unitAnimationListenerImpl"), "headFacingLock"));
	}

	private static float gazeHeight(final RenderUnit unit, final String lock) {
		return ((LockTarget) TestObjects.get(TestObjects.get(unit, "unitAnimationListenerImpl"), lock)).getZ();
	}
}
