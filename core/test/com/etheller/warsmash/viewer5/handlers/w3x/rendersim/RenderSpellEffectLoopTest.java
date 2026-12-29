package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderCommands;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** An effect repeats its stand only when the model says so, and stays until its owner ends it either way. */
class RenderSpellEffectLoopTest {
	private static final int LOOPING = 0;
	private static final int NON_LOOPING = 1;
	private static final int LENGTH = 1000;
	private static final int LAST_FRAME = LENGTH;

	private final List<Sequence> sequences = new ArrayList<>();
	private MdxComplexInstance instance;
	private War3MapViewer viewer;

	@BeforeEach
	void makeInstance() {
		this.instance = TestObjects.allocate(MdxComplexInstance.class);
		// allocate skips the field initializers.
		this.instance.lights = new ArrayList<>();
		this.instance.attachments = new ArrayList<>();
		this.instance.particleEmitters = new ArrayList<>();
		this.instance.particleEmitters2 = new ArrayList<>();
		this.instance.ribbonEmitters = new ArrayList<>();
		this.instance.eventObjectEmitters = new ArrayList<>();
		this.instance.localLocation = new Vector3();
		this.instance.localRotation = new Quaternion();
		this.instance.rendered = true;
		this.instance.sequence = -1;
		this.instance.scene = TestObjects.allocate(SimpleScene.class);
		TestObjects.set(this.instance, "animationSpeed", 1f);
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		model.sequences = this.sequences;
		TestObjects.set(model, "ok", true);
		this.instance.model = model;
		this.viewer = TestObjects.allocate(War3MapViewer.class);
		this.viewer.worldScene = TestObjects.allocate(WorldScene.class);
	}

	private void sequence(final String name, final int flags) {
		final MdlxSequence sequence = new MdlxSequence();
		sequence.name = name;
		sequence.interval = new long[] { this.sequences.size() * LENGTH, (this.sequences.size() + 1) * LENGTH };
		sequence.flags = flags;
		this.sequences.add(new Sequence(sequence));
	}

	private RenderSpellEffect effect(final PrimaryTag... queue) {
		return new RenderSpellEffect(this.instance, this.viewer, 0, queue, SequenceUtils.EMPTY);
	}

	/** @return whether the effect was over within the time */
	private boolean run(final RenderSpellEffect effect, final int milliseconds) {
		for (int time = 0; time < milliseconds; time += 100) {
			this.instance.advanceClock(0.1f);
			if (effect.updateAnimations(this.viewer, 0.1f)) {
				return true;
			}
		}
		return false;
	}

	private void assertRestsOnLastFrameOf(final int sequence) {
		assertEquals(sequence, this.instance.sequence);
		assertTrue(this.instance.sequenceEnded);
		assertEquals((sequence * LENGTH) + LAST_FRAME, this.instance.frame);
	}

	@Test
	void theEndItselfIsHeldOnlyAfterNothingHasTakenOver() {
		sequence("Birth", NON_LOOPING);
		this.instance.sequence = 0;
		this.instance.advanceClock(2f);
		assertTrue(this.instance.sequenceEnded);
		assertEquals(LENGTH - 1, this.instance.frame);
		this.instance.advanceClock(0.1f);
		assertEquals(LENGTH, this.instance.frame);
		this.instance.advanceClock(0.1f);
		assertEquals(LENGTH, this.instance.frame);
	}

	@Test
	void theModelDecidesForEveryAnimation() {
		for (final PrimaryTag tag : new PrimaryTag[] { PrimaryTag.BIRTH, PrimaryTag.STAND, PrimaryTag.DEATH }) {
			assertEquals(SequenceLoopMode.MODEL_LOOP, RenderSpellEffect.loopModeFor(tag, SequenceLoopMode.MODEL_LOOP));
			assertEquals(SequenceLoopMode.NEVER_LOOP, RenderSpellEffect.loopModeFor(tag, SequenceLoopMode.NEVER_LOOP));
		}
	}

	@Test
	void nonLoopingStandPlaysOnceAndRestsUntilItsOwnerEndsTheEffect() {
		sequence("Birth", NON_LOOPING);
		sequence("Stand", NON_LOOPING);
		sequence("Death", NON_LOOPING);
		final RenderSpellEffect effect = effect(RenderSpellEffect.DEFAULT_ANIMATION_QUEUE);
		assertEquals(0, this.instance.sequence);
		assertFalse(run(effect, 1100));
		assertEquals(1, this.instance.sequence);
		assertFalse(run(effect, 5000));
		assertRestsOnLastFrameOf(1);

		effect.setAnimations(RenderSpellEffect.DEATH_ONLY, true);
		assertEquals(2, this.instance.sequence);
		assertFalse(run(effect, 500));
		assertTrue(run(effect, 1000));
	}

	@Test
	void restingEffectPlaysItsDeathWhenItIsToEndWithItsAnimations() {
		sequence("Stand", NON_LOOPING);
		sequence("Death", NON_LOOPING);
		final RenderSpellEffect effect = effect(RenderSpellEffect.DEFAULT_ANIMATION_QUEUE);
		assertFalse(run(effect, 3000));
		assertRestsOnLastFrameOf(0);
		effect.setKillWhenDone(true);
		assertFalse(run(effect, 500));
		assertEquals(1, this.instance.sequence);
		assertTrue(run(effect, 1000));
	}

	@Test
	void loopingStandRepeats() {
		sequence("Stand", LOOPING);
		sequence("Death", NON_LOOPING);
		final RenderSpellEffect effect = effect(RenderSpellEffect.DEFAULT_ANIMATION_QUEUE);
		assertFalse(run(effect, 5500));
		assertEquals(0, this.instance.sequence);
		assertFalse(this.instance.sequenceEnded);
		assertTrue(this.instance.frame < LAST_FRAME);
	}

	@Test
	void nonLoopingStandAloneIsNotStartedAgain() {
		sequence("Stand", NON_LOOPING);
		final RenderSpellEffect effect = effect(RenderSpellEffect.STAND_ONLY);
		effect.setAnimations(RenderSpellEffect.STAND_ONLY, false);
		run(effect, 1000);
		for (int i = 0; i < 20; i++) {
			assertFalse(run(effect, 100));
			assertRestsOnLastFrameOf(0);
		}
	}

	@Test
	void effectThatEndsWithItsAnimationsPlaysEvenALoopingStandOnce() {
		sequence("Stand", LOOPING);
		sequence("Death", NON_LOOPING);
		final RenderSpellEffect effect = effect(RenderSpellEffect.DEFAULT_ANIMATION_QUEUE);
		effect.setKillWhenDone(true);
		assertFalse(run(effect, 1100));
		assertEquals(1, this.instance.sequence);
		assertTrue(run(effect, 1100));
	}

	@Test
	void effectWithoutAStandStillEndsAfterItsBirthAndDeath() {
		sequence("Birth", NON_LOOPING);
		sequence("Death", NON_LOOPING);
		final RenderSpellEffect effect = effect(RenderSpellEffect.DEFAULT_ANIMATION_QUEUE);
		assertFalse(run(effect, 1100));
		assertEquals(1, this.instance.sequence);
		assertTrue(run(effect, 1100));
	}

	@Test
	void effectOfAScriptRestsOnItsStandToo() {
		sequence("Stand", NON_LOOPING);
		sequence("Death", NON_LOOPING);
		final RenderSpellEffect effect = effect(RenderSpellEffect.DEFAULT_ANIMATION_QUEUE).holdUntilDestroyed();
		assertFalse(run(effect, 3000));
		assertRestsOnLastFrameOf(0);
	}

	@Test
	void standAScriptAsksForFollowsTheModelAndDoesNotEndTheEffect() {
		sequence("Stand", LOOPING);
		sequence("Stand Work", NON_LOOPING);
		sequence("Death", NON_LOOPING);
		final RenderSpellEffect effect = effect(RenderSpellEffect.DEFAULT_ANIMATION_QUEUE).holdUntilDestroyed();
		effect.playScriptAnimation("stand work");
		assertFalse(run(effect, 3000));
		assertRestsOnLastFrameOf(1);
		effect.playScriptAnimation("stand");
		assertFalse(run(effect, 3500));
		assertEquals(0, this.instance.sequence);
		assertFalse(this.instance.sequenceEnded);
	}

	private RenderSpellEffect heldEffect(final String... names) {
		for (final String name : names) {
			sequence(name, NON_LOOPING);
		}
		return effect(RenderSpellEffect.DEFAULT_ANIMATION_QUEUE).holdUntilDestroyed();
	}

	@Test
	void animationAScriptAskedForRestsUntilTheEffectIsDestroyed() {
		final RenderSpellEffect effect = heldEffect("Stand", "Spell", "Death");
		effect.playScriptAnimation("spell");
		assertFalse(run(effect, 3000));
		assertRestsOnLastFrameOf(1);
		effect.setKillWhenDone(true);
		assertFalse(run(effect, 500));
		assertEquals(2, this.instance.sequence);
		assertTrue(run(effect, 1000));
	}

	@Test
	void restingEffectWithoutADeathAnimationIsOverOnceDestroyed() {
		final RenderSpellEffect effect = heldEffect("Stand", "Spell");
		effect.playScriptAnimation("spell");
		assertFalse(run(effect, 3000));
		assertRestsOnLastFrameOf(1);
		effect.setKillWhenDone(true);
		assertTrue(effect.updateAnimations(this.viewer, 0.1f));
	}

	@Test
	void animationQueuedDuringTheFirstStandPlaysAfterIt() {
		final RenderSpellEffect effect = heldEffect("Stand", "Spell", "Death");
		assertFalse(run(effect, 500));
		effect.queueScriptAnimation("spell");
		assertEquals(0, this.instance.sequence);
		assertFalse(run(effect, 1000));
		assertEquals(1, this.instance.sequence);
		assertFalse(this.instance.sequenceEnded);
		assertFalse(run(effect, 3000));
		assertRestsOnLastFrameOf(1);
	}

	@Test
	void queuedAnimationDoesNotCutALoopingStand() {
		sequence("Stand", LOOPING);
		final RenderSpellEffect effect = heldEffect("Spell", "Death");
		effect.queueScriptAnimation("spell");
		assertFalse(run(effect, 3500));
		assertEquals(0, this.instance.sequence);
	}

	@Test
	void effectNoScriptHoldsIsOverAfterTheAnimationAskedFor() {
		sequence("Stand", NON_LOOPING);
		sequence("Spell", NON_LOOPING);
		sequence("Death", NON_LOOPING);
		final RenderSpellEffect effect = effect(RenderSpellEffect.DEFAULT_ANIMATION_QUEUE);
		effect.playScriptAnimation("spell");
		assertFalse(run(effect, 900));
		assertEquals(1, this.instance.sequence);
		assertTrue(run(effect, 300));
	}

	/** Calls a native of a script on the effect, as a script's own call without a simulation thread runs it. */
	private void callNative(final RenderSpellEffect effect, final String name, final JassValue... arguments)
			throws ReflectiveOperationException {
		final JassProgram program = new JassProgram();
		final Object natives = TestObjects
				.allocate(Class.forName("com.etheller.warsmash.parsers.jass.ReforgedEffectNatives"));
		TestObjects.set(natives, "program", program);
		TestObjects.set(natives, "commands", new RenderCommands(LocalUiLink.of(this.viewer, null)));
		TestObjects.call(natives, "registerAnimations", new Class<?>[0]);
		final List<JassValue> all = new ArrayList<>(Arrays.asList(arguments));
		all.add(0, new HandleJassValue(program.getGlobalScope().getHandleType("handle"), effect));
		program.getJassNativeManager().getUndeclaredNative(name).call(all, program.getGlobalScope(),
				TestObjects.allocate(TriggerExecutionScope.class));
	}

	private static JassValue constant(final int value) {
		return new HandleJassValue(new JassProgram().getGlobalScope().getHandleType("handle"),
				new ConvertedConstant("ConvertAnimType", value));
	}

	private static final JassValue ANIM_TYPE_SPELL = constant(9);
	private static final JassValue SUBANIM_TYPE_TWO = constant(45);

	@Test
	void anAnimationPlayedByItsTypeRestsUntilTheEffectIsDestroyed() throws Exception {
		final RenderSpellEffect effect = heldEffect("Stand", "Spell", "Death");
		callNative(effect, "BlzPlaySpecialEffect", ANIM_TYPE_SPELL);
		assertEquals(1, this.instance.sequence);
		assertFalse(run(effect, 3000));
		assertRestsOnLastFrameOf(1);
		callNative(effect, "BlzPlaySpecialEffect", ANIM_TYPE_SPELL);
		assertFalse(this.instance.sequenceEnded);
		assertFalse(run(effect, 3000));
		assertRestsOnLastFrameOf(1);
	}

	@Test
	void theTimeScaleOfAPlayedAnimationIsTheEffects() throws Exception {
		final RenderSpellEffect effect = heldEffect("Stand", "Spell", "Attack", "Death");
		callNative(effect, "BlzPlaySpecialEffectWithTimeScale", ANIM_TYPE_SPELL, RealJassValue.of(0.5f));
		callNative(effect, "BlzQueueSpecialEffectAnimation", StringJassValue.of("attack"));
		assertFalse(run(effect, 1900));
		assertEquals(1, this.instance.sequence);
		assertFalse(this.instance.sequenceEnded);
		assertFalse(run(effect, 1900));
		assertEquals(2, this.instance.sequence);
		assertFalse(this.instance.sequenceEnded);
		assertFalse(run(effect, 1000));
		assertRestsOnLastFrameOf(2);
	}

	@Test
	void aSubAnimationChoosesAmongTheAnimationsOfAType() throws Exception {
		final RenderSpellEffect effect = heldEffect("Stand", "Spell", "Spell Two", "Death");
		callNative(effect, "BlzSpecialEffectAddSubAnimation", SUBANIM_TYPE_TWO);
		callNative(effect, "BlzPlaySpecialEffect", ANIM_TYPE_SPELL);
		assertEquals(2, this.instance.sequence);
		assertFalse(run(effect, 3000));
		assertRestsOnLastFrameOf(2);
		callNative(effect, "BlzSpecialEffectRemoveSubAnimation", SUBANIM_TYPE_TWO);
		callNative(effect, "BlzPlaySpecialEffect", ANIM_TYPE_SPELL);
		assertEquals(1, this.instance.sequence);
	}

	@Test
	void aRestingEffectSetToAnEarlierTimePlaysOnFromThere() {
		final RenderSpellEffect effect = heldEffect("Stand", "Spell", "Death");
		effect.playScriptAnimation("spell");
		assertFalse(run(effect, 3000));
		effect.setScriptTime(0.25f);
		assertEquals(LENGTH + 250, this.instance.frame);
		assertFalse(run(effect, 500));
		assertFalse(this.instance.sequenceEnded);
		assertFalse(run(effect, 500));
		assertRestsOnLastFrameOf(1);
	}

	@Test
	void animationQueuedDuringTheBirthWaitsForTheStandToo() {
		final RenderSpellEffect effect = heldEffect("Birth", "Stand", "Spell", "Death");
		assertFalse(run(effect, 500));
		effect.queueScriptAnimation("spell");
		assertFalse(run(effect, 1000));
		assertEquals(1, this.instance.sequence);
		assertFalse(run(effect, 1000));
		assertEquals(2, this.instance.sequence);
		assertFalse(run(effect, 3000));
		assertRestsOnLastFrameOf(2);
	}
}
