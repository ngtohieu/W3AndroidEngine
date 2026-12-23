package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Vector3;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget.UnitAnimationListenerImpl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** The animation speed a script gives a unit stays with the unit, on top of the speed of each animation. */
class ScriptTimeScaleTest {
	private MdxComplexInstance instance;
	private UnitAnimationListenerImpl unit;

	@BeforeEach
	void makeUnit() {
		this.instance = makeInstance();
		this.unit = new UnitAnimationListenerImpl(this.instance, 1, 1);
	}

	private static MdxComplexInstance makeInstance() {
		final MdxComplexInstance instance = TestObjects.allocate(MdxComplexInstance.class);
		// allocate skips the field initializers that give these lists.
		instance.lights = new ArrayList<>();
		instance.attachments = new ArrayList<>();
		instance.particleEmitters = new ArrayList<>();
		instance.particleEmitters2 = new ArrayList<>();
		instance.ribbonEmitters = new ArrayList<>();
		instance.eventObjectEmitters = new ArrayList<>();
		final List<Sequence> sequences = new ArrayList<>();
		for (final String name : new String[] { "Stand", "Walk", "Attack", "Decay Flesh" }) {
			final MdlxSequence sequence = new MdlxSequence();
			sequence.name = name;
			sequence.interval = new long[] { 0, 1000 };
			sequences.add(new Sequence(sequence));
		}
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		model.sequences = sequences;
		TestObjects.set(model, "ok", true);
		TestObjects.set(instance, "model", model);
		instance.sequence = -1;
		return instance;
	}

	private void play(final PrimaryTag animation, final float ratio) {
		this.unit.playAnimation(true, animation, SequenceUtils.EMPTY, ratio, true);
	}

	private void assertShown(final float speed) {
		assertEquals(speed, this.instance.getAnimationSpeed(), 0.0001f);
	}

	private void walk(final float walkSpeed, final float speed, final float scale) {
		TestObjects.set(this.instance, "localScale", new Vector3(scale, scale, scale));
		this.unit = new UnitAnimationListenerImpl(this.instance, walkSpeed, walkSpeed);
		this.unit.playWalkAnimation(true, speed, true);
	}

	@Test
	void theWalkFollowsTheMoveSpeedAndTheScaleOfTheModel() {
		walk(200, 270, 1);
		assertShown(1.35f);
		walk(200, 270, 2);
		assertShown(0.675f);
	}

	@Test
	void aModelWithoutAWalkSpeedWalksAtItsOwnSpeed() {
		walk(0, 270, 1);
		assertShown(1);
		walk(200, 0.5f, 1);
		assertShown(1);
	}

	@Test
	void theSpeedGoesOnTopOfTheAnimationsOwnAtOnce() {
		play(PrimaryTag.WALK, 1.5f);
		this.unit.setScriptTimeScale(2);
		assertShown(3);
	}

	@Test
	void theNextAnimationKeepsTheSpeed() {
		play(PrimaryTag.WALK, 1.5f);
		this.unit.setScriptTimeScale(2);
		play(PrimaryTag.STAND, 1);
		assertShown(2);
		this.unit.playAnimation(true, 1, 0.5f, true);
		assertShown(1);
		this.unit.playAnimationWithDuration(true, PrimaryTag.ATTACK, SequenceUtils.EMPTY, 0.25f, true);
		assertShown(8);
	}

	@Test
	void anAnimationPlayedAgainDoesNotMultiplyTheSpeed() {
		play(PrimaryTag.WALK, 1.5f);
		this.unit.setScriptTimeScale(2);
		this.unit.forceResetCurrentAnimation();
		this.unit.forceResetCurrentAnimation();
		assertShown(3);
	}

	@Test
	void aFrozenUnitStaysFrozenUntilTheSpeedIsBackToNormal() {
		play(PrimaryTag.WALK, 1.5f);
		this.unit.setScriptTimeScale(0);
		assertShown(0);
		play(PrimaryTag.STAND, 1);
		assertShown(0);
		this.unit.setScriptTimeScale(1);
		assertShown(1);
		play(PrimaryTag.WALK, 1.5f);
		assertShown(1.5f);
	}

	@Test
	void aSpeedGivenBeforeTheFirstAnimationIsShown() {
		this.unit.setScriptTimeScale(2);
		assertShown(2);
	}

	@Test
	void onlyAnAnimationHeldByItsOwnDurationEndsItsBlend() {
		this.unit.setScriptTimeScale(0);
		TestObjects.set(this.instance, "blendTimeRemaining", 100f);
		this.unit.playAnimationWithDuration(true, PrimaryTag.ATTACK, SequenceUtils.EMPTY, 0.5f, true);
		final Object whileFrozen = TestObjects.get(this.instance, "blendTimeRemaining");
		this.unit.playAnimationWithDuration(true, PrimaryTag.DECAY, SequenceUtils.FLESH, Float.POSITIVE_INFINITY, true);
		assertEquals(100f, whileFrozen);
		assertEquals(0f, TestObjects.get(this.instance, "blendTimeRemaining"));
	}

	/** Calls the native of a script on a unit drawn by the peer. */
	private static void callSetUnitTimeScale(final RenderUnit peer, final float timeScale)
			throws ReflectiveOperationException {
		final CUnit simulationUnit = TestObjects.allocate(CUnit.class);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		final Map<CUnit, RenderUnit> peers = new HashMap<>();
		peers.put(simulationUnit, peer);
		TestObjects.set(viewer, "unitToRenderPeer", peers);
		final JassProgram program = new JassProgram();
		final GlobalScope globals = program.getGlobalScope();
		final Class<?> environmentType = Class.forName("com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment");
		final Object environment = TestObjects.allocate(environmentType);
		TestObjects.set(environment, "jassProgramVisitor", program);
		TestObjects.set(environment, "war3MapViewer", viewer);
		final Constructor<?> constructor = Class.forName("com.etheller.warsmash.parsers.jass.UnitNatives")
				.getDeclaredConstructor(environmentType);
		constructor.setAccessible(true);
		TestObjects.call(constructor.newInstance(environment), "registerAppearance", new Class<?>[0]);
		program.getJassNativeManager().getUndeclaredNative("SetUnitTimeScale").call(
				List.of(new HandleJassValue(globals.getHandleType("handle"), simulationUnit),
						RealJassValue.of(timeScale)),
				globals, TestObjects.allocate(TriggerExecutionScope.class));
	}

	private RenderUnit drawnUnit() {
		final RenderUnit peer = TestObjects.allocate(RenderUnit.class);
		peer.instance = this.instance;
		TestObjects.set(peer, "unitAnimationListenerImpl", this.unit);
		return peer;
	}

	@Test
	void theNativeGivesTheSpeedToEveryLaterAnimation() throws ReflectiveOperationException {
		play(PrimaryTag.WALK, 1.5f);
		callSetUnitTimeScale(drawnUnit(), 2);
		assertShown(3);
		play(PrimaryTag.STAND, 1);
		assertShown(2);
	}

	@Test
	void aUnitThatChangesItsTypeKeepsTheSpeed() {
		final RenderUnit peer = drawnUnit();
		peer.setScriptTimeScale(2);
		this.instance = makeInstance();
		peer.makeAnimationListener(this.instance, 1, 1);
		peer.playAnimation(1);
		assertShown(2);
	}

	/** The legs of a moving unit keep to the ground it covers. */
	@Test
	void aScriptsSpeedLeavesTheWalkOfAMovingUnit() {
		walk(200, 270, 1);
		this.unit.setScriptTimeScale(2);
		assertShown(1.35f);
		this.unit.forceResetCurrentAnimation();
		assertShown(1.35f);
		play(PrimaryTag.STAND, 1);
		assertShown(2);
		this.unit.playWalkAnimation(false, 270, true);
		assertShown(1.35f);
		// a walk only the script asked for has the script's speed
		play(PrimaryTag.STAND, 1);
		play(PrimaryTag.WALK, 1.5f);
		assertShown(3);
		this.unit.playWalkAnimation(false, 300, true);
		assertShown(1.5f);
	}

	private void walkOrRun(final float walkSpeed, final float runSpeed, final float speed) {
		TestObjects.set(this.instance, "localScale", new Vector3(1, 1, 1));
		this.unit = new UnitAnimationListenerImpl(this.instance, walkSpeed, runSpeed);
		this.unit.playWalkAnimation(true, speed, true);
	}

	@Test
	void theNearerOfWalkAndRunIsShown() {
		walkOrRun(200, 300, 270);
		assertShown(0.9f);
		walkOrRun(200, 300, 220);
		assertShown(1.1f);
		walkOrRun(300, 200, 220);
		assertShown(1.1f);
		walkOrRun(300, 200, 270);
		assertShown(0.9f);
		walkOrRun(300, 0, 90);
		assertShown(0.3f);
	}
}
