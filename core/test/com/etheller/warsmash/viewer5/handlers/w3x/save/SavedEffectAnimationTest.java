package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PendingEffect;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** An effect a script plays an animation on is shown by a loaded game as it was when the game was saved. */
class SavedEffectAnimationTest {
	private static final int LENGTH = 1000;
	private static final int STAND = 0;
	private static final int SPELL = 1;
	private static final int ATTACK = 2;
	private static final int DEATH = 3;
	private static final String[] NAMES = { "Stand", "Spell", "Attack", "Death" };

	private static final class LoadingViewer extends War3MapViewer {
		private RenderSpellEffect shown;
		private String[] names;

		private LoadingViewer() {
			super(null, null, null, null);
		}

		@Override
		public RenderSpellEffect addSpecialEffect(final String modelName, final float x, final float y,
				final float yaw) {
			this.shown = effect(x, y, 0, yaw, this.names);
			return this.shown;
		}
	}

	/** Without the textures of the color. */
	private static final class Instance extends MdxComplexInstance {
		private int team;

		private Instance() {
			super(null);
		}

		@Override
		public MdxComplexInstance setTeamColor(final int id) {
			this.team = id;
			return this;
		}

		@Override
		public int getTeamColor() {
			return this.team;
		}
	}

	private static RenderSpellEffect effect() {
		return effect(1, 2, 0, 0);
	}

	/** An effect a script made, with a model of a few animations. */
	static RenderSpellEffect effect(final float x, final float y, final float z, final float yaw) {
		return effect(x, y, z, yaw, NAMES);
	}

	private static RenderSpellEffect effect(final float x, final float y, final float z, final float yaw,
			final String[] names) {
		final Instance instance = TestObjects.allocate(Instance.class);
		instance.lights = new ArrayList<>();
		instance.attachments = new ArrayList<>();
		instance.particleEmitters = new ArrayList<>();
		instance.particleEmitters2 = new ArrayList<>();
		instance.ribbonEmitters = new ArrayList<>();
		instance.eventObjectEmitters = new ArrayList<>();
		instance.localLocation = new Vector3(x, y, z);
		instance.localScale = new Vector3(1, 1, 1);
		instance.localRotation = new Quaternion();
		instance.rendered = true;
		instance.sequence = -1;
		instance.scene = TestObjects.allocate(SimpleScene.class);
		TestObjects.set(instance, "animationSpeed", 1f);
		instance.team = -1;
		instance.vertexColor = new float[] { 1, 1, 1, 1 };
		final List<Sequence> sequences = new ArrayList<>();
		for (final String name : names) {
			final MdlxSequence sequence = new MdlxSequence();
			sequence.name = name;
			sequence.interval = new long[] { sequences.size() * LENGTH, (sequences.size() + 1) * LENGTH };
			sequence.flags = 1;
			sequences.add(new Sequence(sequence));
		}
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		model.sequences = sequences;
		TestObjects.set(model, "ok", true);
		instance.model = model;
		return new RenderSpellEffect(instance, null, yaw, RenderSpellEffect.DEFAULT_ANIMATION_QUEUE,
				SequenceUtils.EMPTY).setOrigin("Test.mdx", null, null, x, y, yaw).holdUntilDestroyed();
	}

	private static void run(final RenderSpellEffect effect, final int milliseconds) {
		for (int time = 0; time < milliseconds; time += 100) {
			effect.getModelInstance().advanceClock(0.1f);
			assertFalse(effect.updateAnimations(null, 0.1f));
		}
	}

	/** @return the effect the loaded game shows, or null for none */
	private static RenderSpellEffect loaded(final RenderSpellEffect effect) {
		return loaded(effect, NAMES);
	}

	private static RenderSpellEffect loaded(final RenderSpellEffect effect, final String[] names) {
		final SavedEffect saved = SavedEffect.of(effect);
		TestObjects.set(saved, "liveObject", null);
		final LoadingViewer viewer = TestObjects.allocate(LoadingViewer.class);
		viewer.names = names;
		saved.show(viewer);
		return viewer.shown;
	}

	private static void assertShows(final RenderSpellEffect effect, final int sequence, final int time) {
		assertEquals(sequence, effect.getModelInstance().sequence);
		assertEquals((sequence * LENGTH) + time, effect.getModelInstance().frame, 1);
	}

	@Test
	void aDestroyedEffectAVariableStillHoldsStaysDestroyed() {
		final PendingEffect held = new PendingEffect();
		held.setHandleId(77);
		final RenderSpellEffect made = effect();
		held.attach(made);
		held.changeReferenceCount(2);
		assertFalse(SavedEffect.of(made).isHandleReleased());
		assertEquals(2, SavedEffect.of(made).getReferenceCount());

		assertTrue(held.releaseHandle());
		held.changeReferenceCount(-1);
		final SavedEffect saved = SavedEffect.of(made);
		assertEquals(77, saved.getHandleId());
		assertTrue(saved.isHandleReleased());
		assertFalse(saved.releaseHandle());
		assertEquals(1, saved.getReferenceCount());
	}

	@Test
	void anEffectShownAgainAfterALoadKeepsTheHandleOfTheScript() {
		final SavedEffect loaded = new SavedEffect();
		loaded.setHandleId(77);
		loaded.changeReferenceCount(3);
		final RenderSpellEffect shown = effect();
		shown.setSavedForm(loaded);
		assertSame(loaded, SavedEffect.of(shown));
		assertEquals(77, loaded.getHandleId());
		assertEquals(3, loaded.getReferenceCount());
	}

	@Test
	void anEffectThatRestsAfterItsAnimationRestsAgain() {
		final RenderSpellEffect effect = effect();
		effect.playScriptAnimation("spell");
		run(effect, 3000);
		assertTrue(effect.isLasting());
		final RenderSpellEffect loaded = loaded(effect);
		assertNotNull(loaded);
		assertShows(loaded, SPELL, LENGTH - 1);
		run(loaded, 3000);
		assertShows(loaded, SPELL, LENGTH - 1);
		loaded.setKillWhenDone(true);
		assertEquals(DEATH, loaded.getModelInstance().sequence);
		assertNull(loaded(loaded));
	}

	@Test
	void anAnimationGoesOnWhereItWasAndTheQueuedOnesFollow() {
		final RenderSpellEffect effect = effect();
		effect.playScriptAnimation("spell");
		effect.queueScriptAnimation("attack");
		run(effect, 400);
		final RenderSpellEffect loaded = loaded(effect);
		assertShows(loaded, SPELL, 400);
		run(loaded, 700);
		assertEquals(ATTACK, loaded.getModelInstance().sequence);
		run(loaded, 3000);
		assertShows(loaded, ATTACK, LENGTH - 1);
	}

	@Test
	void anAnimationQueuedDuringTheFirstStandIsKept() {
		final RenderSpellEffect effect = effect();
		effect.queueScriptAnimation("spell");
		run(effect, 400);
		final RenderSpellEffect loaded = loaded(effect);
		assertShows(loaded, STAND, 400);
		run(loaded, 700);
		assertEquals(SPELL, loaded.getModelInstance().sequence);
	}

	@Test
	void anEffectThatIsJustAppearingGoesOnAppearing() {
		final String[] names = { "Birth", "Stand", "Death" };
		final RenderSpellEffect effect = effect(1, 2, 0, 0, names);
		run(effect, 400);
		assertShows(effect, 0, 400);
		RenderSpellEffect loaded = loaded(loaded(effect, names), names);
		assertShows(loaded, 0, 400);
		run(loaded, 1000);
		assertShows(loaded, 1, 400);
		// a model of other graphics without that animation just stands
		loaded = loaded(loaded, new String[] { "Stand" });
		assertShows(loaded, 0, 0);
	}

	@Test
	void anEffectAScriptRemovedWithoutItsDeathIsNotShown() {
		final RenderSpellEffect effect = effect();
		effect.playScriptAnimation("spell");
		effect.removeWithoutDeath();
		assertFalse(effect.isLasting());
		assertNull(loaded(effect));
	}

	@Test
	void whatAScriptChangedOnTheEffectIsKept() {
		final RenderSpellEffect effect = effect();
		effect.addScriptSubAnimation(SecondaryTag.ALTERNATE);
		effect.getModelInstance().setAnimationSpeed(0.5f);
		effect.getModelInstance().setBlendTime(150f);
		effect.getModelInstance().setTeamColor(3);
		effect.getModelInstance().setVertexColor(0.25f, 0.5f, 0.75f, 0.1f);
		RenderSpellEffect loaded = loaded(effect);
		for (int i = 0; i < 2; i++) {
			assertEquals(0.5f, loaded.getModelInstance().getAnimationSpeed());
			assertEquals(150f, loaded.getModelInstance().getBlendTime());
			assertEquals(3, loaded.getModelInstance().getTeamColor());
			assertArrayEquals(new float[] { 0.25f, 0.5f, 0.75f, 0.1f }, loaded.getModelInstance().vertexColor);
			assertEquals(EnumSet.of(SecondaryTag.ALTERNATE), TestObjects.get(loaded, "scriptSubAnimations"));
			loaded = loaded(loaded);
		}
	}

	@Test
	void anEffectOfAnOlderSaveIsShownAsItsModelIs() {
		final SavedEffect saved = SavedEffect.of(effect());
		TestObjects.set(saved, "liveObject", null);
		TestObjects.set(saved, "color", null);
		TestObjects.set(saved, "subAnimations", null);
		final LoadingViewer viewer = TestObjects.allocate(LoadingViewer.class);
		viewer.names = NAMES;
		saved.show(viewer);
		assertArrayEquals(new float[] { 1, 1, 1, 1 }, viewer.shown.getModelInstance().vertexColor);
		assertEquals(1f, viewer.shown.getModelInstance().getAnimationSpeed());
	}

	@Test
	void theScaleOfTheScriptIsKept() {
		final RenderSpellEffect effect = effect();
		assertEquals(1f, effect.getSavedScaleX());
		effect.setScriptScale(2.5f);
		assertEquals(2.5f, effect.getScriptScale());
		final RenderSpellEffect loaded = loaded(effect);
		assertEquals(2.5f, loaded.getModelInstance().localScale.x);
		assertEquals(2.5f, loaded.getModelInstance().localScale.y);
		assertEquals(2.5f, loaded.getModelInstance().localScale.z);
		loaded.resetScriptMatrix();
		assertEquals(1f, loaded(loaded).getScriptScale());
	}
}
