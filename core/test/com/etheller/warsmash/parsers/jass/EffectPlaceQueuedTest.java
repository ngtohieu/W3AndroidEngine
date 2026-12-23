package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ScriptEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PendingEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainDeformations;

/** What a script reads back of its effect with the simulation on its own thread: at once, whatever the drawn one does. */
class EffectPlaceQueuedTest implements RenderEventSink {
	private static final float GROUND = 64;

	private final JassProgram program = new JassProgram();
	private final GlobalScope globals = this.program.getGlobalScope();
	private int waits;

	EffectPlaceQueuedTest() {
		this.globals.registerHandleType("effect");
		final CTerrainData terrain = TestObjects.allocate(CTerrainData.class);
		TestObjects.set(terrain, "columns", 9);
		TestObjects.set(terrain, "rows", 9);
		final float[] heights = new float[9 * 9];
		Arrays.fill(heights, GROUND / 128);
		TestObjects.set(terrain, "groundCornerHeights", heights);
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "terrainData", terrain);
		TestObjects.set(simulation, "terrainDeformations", new CTerrainDeformations());
		final LocalUiLink link = LocalUiLink.queued(this, new LocalUiLink.RenderCaller() {
			@Override
			public <T> T call(final String why, final Supplier<T> call) {
				EffectPlaceQueuedTest.this.waits++;
				return call.get();
			}
		}, () -> 0);
		final CampaignNatives campaign = TestObjects.allocate(CampaignNatives.class);
		TestObjects.set(campaign, "program", this.program);
		TestObjects.set(campaign, "simulation", simulation);
		TestObjects.set(campaign, "link", link);
		TestObjects.call(campaign, "registerEffects", new Class<?>[0]);
		final ReforgedEffectNatives reforged = TestObjects.allocate(ReforgedEffectNatives.class);
		TestObjects.set(reforged, "program", this.program);
		TestObjects.set(reforged, "commands", link.commands());
		TestObjects.call(reforged, "registerMatrix", new Class<?>[0]);
	}

	@Override
	public RenderEvent begin(final int code) {
		final RenderEvent event = new RenderEvent();
		event.code = code;
		return event;
	}

	@Override
	public void emit(final RenderEvent event) {
		// the frame is played at once
		((Runnable) event.o0).run();
	}

	private JassValue call(final String name, final ScriptEffect effect, final double... values) {
		final List<JassValue> arguments = new ArrayList<>();
		arguments.add(new HandleJassValue(this.globals.getHandleType("effect"), effect));
		for (final double value : values) {
			arguments.add(RealJassValue.of(value));
		}
		return this.program.getJassNativeManager().getUndeclaredNative(name).call(arguments, this.globals, null);
	}

	private void assertPlace(final ScriptEffect effect, final float x, final float y, final float z) {
		assertEquals(x, read("BlzGetLocalSpecialEffectX", effect));
		assertEquals(y, read("BlzGetLocalSpecialEffectY", effect));
		assertEquals(z, read("BlzGetLocalSpecialEffectZ", effect));
		assertEquals(0, this.waits, "the simulation does not wait for the render thread");
	}

	private float read(final String name, final ScriptEffect effect) {
		return call(name, effect).visit(RealJassValueVisitor.getInstance()).floatValue();
	}

	@Test
	void aMissileIsReadBackWhereTheScriptPutIt() {
		final PendingEffect effect = new PendingEffect(
				new PendingEffect.Creation("Missile.mdx", null, null, 200, 300, 0));
		assertPlace(effect, 200, 300, GROUND);
		call("BlzSetSpecialEffectPosition", effect, 250, 350, 400);
		assertPlace(effect, 250, 350, 400);
		call("BlzSetSpecialEffectZ", effect, 90);
		assertPlace(effect, 250, 350, 90);
		call("BlzSetSpecialEffectHeight", effect, 30);
		assertPlace(effect, 250, 350, 30);
		call("BlzSetSpecialEffectX", effect, 500);
		assertPlace(effect, 500, 300, GROUND);
		call("BlzSetSpecialEffectY", effect, 600);
		assertPlace(effect, 200, 600, GROUND);
	}

	@Test
	void theDrawnEffectComingOrGoingChangesNothing() {
		final PendingEffect effect = new PendingEffect(
				new PendingEffect.Creation("Missile.mdx", null, null, 200, 300, 0));
		call("BlzSetSpecialEffectPosition", effect, 250, 350, 400);
		call("BlzSetSpecialEffectScale", effect, 2);
		// this computer has no such model
		effect.attach(null);
		assertPlace(effect, 250, 350, 400);
		assertEquals(2, read("BlzGetSpecialEffectScale", effect));
	}

	@Test
	void theScaleIsTheLastOneGiven() {
		final PendingEffect effect = new PendingEffect(new PendingEffect.Creation("Aura.mdx",
				TestObjects.allocate(CUnit.class), Collections.singletonList("origin"), 0, 0, 0));
		assertEquals(1, read("BlzGetSpecialEffectScale", effect));
		call("BlzSetSpecialEffectScale", effect, 1.5);
		assertEquals(1.5f, read("BlzGetSpecialEffectScale", effect));
		call("BlzSetSpecialEffectMatrixScale", effect, 3, 4, 5);
		assertEquals(3, read("BlzGetSpecialEffectScale", effect));
		call("BlzResetSpecialEffectMatrix", effect);
		assertEquals(1, read("BlzGetSpecialEffectScale", effect));
		call("BlzSetSpecialEffectX", effect, 500);
		assertPlace(effect, 0, 0, 0);
	}

	/** A model instance without a model, which keeps what it is told. */
	private static final class DrawnInstance extends MdxComplexInstance {
		private float speed;

		private DrawnInstance() {
			super(null);
		}

		@Override
		public MdxComplexInstance setSequence(final int id) {
			return this;
		}

		@Override
		public MdxComplexInstance setTeamColor(final int id) {
			return this;
		}

		@Override
		public void setAnimationSpeed(final float speedRatio) {
			this.speed = speedRatio;
		}

		@Override
		public float getAnimationSpeed() {
			return this.speed;
		}
	}

	private static final class DrawingViewer extends War3MapViewer {
		private DrawingViewer() throws Exception {
			super(null, null, null, null);
		}

		@Override
		public RenderSpellEffect addSpecialEffect(final String modelName, final float x, final float y,
				final float yaw) {
			return drawn(modelName, x, y, yaw);
		}
	}

	private static RenderSpellEffect drawn(final String modelName, final float x, final float y, final float yaw) {
		final DrawnInstance instance = TestObjects.allocate(DrawnInstance.class);
		instance.localLocation = new Vector3(x, y, GROUND);
		instance.localRotation = new Quaternion();
		instance.localScale = new Vector3(1, 1, 1);
		instance.vertexColor = new float[] { 1, 1, 1, 1 };
		instance.speed = 1;
		instance.sequence = -1;
		final RenderSpellEffect effect = TestObjects.allocate(RenderSpellEffect.class);
		TestObjects.set(effect, "requiredAnimationNames", EnumSet.noneOf(SecondaryTag.class));
		TestObjects.set(effect, "scriptSubAnimations", EnumSet.noneOf(SecondaryTag.class));
		TestObjects.set(effect, "scriptScale", new float[] { 1, 1, 1 });
		TestObjects.set(effect, "scriptQueuedSequences", new ArrayList<Integer>());
		TestObjects.set(effect, "sequences", new ArrayList<Sequence>());
		TestObjects.set(effect, "sequenceLoopMode", SequenceLoopMode.MODEL_LOOP);
		TestObjects.set(effect, "animationQueue", RenderSpellEffect.STAND_THEN_DEATH);
		TestObjects.set(effect, "modelInstance", instance);
		return effect.setOrigin(modelName, null, null, x, y, yaw);
	}

	/** Saves and loads the effect as {@code SavedGameRules} does, and shows it on the loaded map. */
	private static SavedEffect loaded(final PendingEffect effect) throws Exception {
		final Class<?> rulesType = Class
				.forName("com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph$Rules");
		final Class<?> gameRules = Class
				.forName("com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGameRules");
		final Object replacing = TestObjects.allocate(gameRules);
		TestObjects.set(replacing, "pendingForms", new java.util.IdentityHashMap<>());
		final java.lang.reflect.Method replace = gameRules.getMethod("replace", Object.class);
		replace.setAccessible(true);
		final java.lang.reflect.Method dropped = gameRules.getDeclaredMethod("isDroppedClass", Class.class);
		dropped.setAccessible(true);
		final Object rules = java.lang.reflect.Proxy.newProxyInstance(EffectPlaceQueuedTest.class.getClassLoader(),
				new Class<?>[] { rulesType }, (proxy, method, arguments) -> {
					switch (method.getName()) {
					case "replace":
						return arguments[0] instanceof ScriptEffect ? replace.invoke(replacing, arguments[0])
								: arguments[0];
					case "isDropped":
						return arguments[0].getClass().getSimpleName().equals("LiveRenderObject")
								|| Boolean.TRUE.equals(dropped.invoke(null, arguments[0].getClass()));
					case "mayReplace":
					case "mayDrop":
						return Boolean.TRUE;
					default:
						return method.getReturnType() == boolean.class ? Boolean.FALSE : null;
					}
				});
		final java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
		final Object writer = Class
				.forName("com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph$Writer")
				.getConstructor(rulesType, java.io.DataOutput.class)
				.newInstance(rules, new java.io.DataOutputStream(bytes));
		TestObjects.call(writer, "writeRoot", new Class<?>[] { Object.class }, effect);
		final byte[] table = (byte[]) TestObjects.call(writer, "finishTable", new Class<?>[0]);
		final Object reader = Class
				.forName("com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph$Reader")
				.getConstructor(rulesType, byte[].class, java.io.DataInputStream.class).newInstance(rules, table,
						new java.io.DataInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray())));
		final SavedEffect saved = (SavedEffect) TestObjects.call(reader, "readRoot", new Class<?>[0]);
		TestObjects.call(saved, "show", new Class<?>[] { War3MapViewer.class },
				TestObjects.allocate(DrawingViewer.class));
		return saved;
	}

	private PendingEffect missile() {
		final PendingEffect effect = new PendingEffect(
				new PendingEffect.Creation("Missile.mdx", null, null, 200, 300, 0));
		effect.attach(drawn("Missile.mdx", 200, 300, 0));
		return effect;
	}

	private static DrawnInstance instance(final ScriptEffect effect) {
		return (DrawnInstance) effect.getLiveEffect().getModelInstance();
	}

	@Test
	void theScaleAScriptGaveComesBackWithTheSavedGame() throws Exception {
		final PendingEffect effect = missile();
		call("BlzSetSpecialEffectScale", effect, 2.5);
		final SavedEffect saved = loaded(effect);
		assertEquals(new Vector3(2.5f, 2.5f, 2.5f), instance(saved).localScale);
		assertEquals(2.5f, read("BlzGetSpecialEffectScale", saved));
		call("BlzSetSpecialEffectScale", saved, 4);
		assertEquals(4, read("BlzGetSpecialEffectScale", saved));
		assertEquals(0, this.waits);
	}

	@Test
	void anEffectOfALoadedGameIsReadAndMovedAsBeforeTheSave() throws Exception {
		final PendingEffect effect = missile();
		call("BlzSetSpecialEffectPosition", effect, 250, 350, 400);
		final SavedEffect saved = loaded(effect);
		assertPlace(saved, 250, 350, 400);
		assertEquals(new Vector3(250, 350, 400), instance(saved).localLocation);
		call("BlzSetSpecialEffectX", saved, 500);
		assertPlace(saved, 500, 300, GROUND);
		assertEquals(new Vector3(500, 300, GROUND), instance(saved).localLocation);
	}

	@Test
	void anEffectNoModelWasFoundForKeepsItsPlaceInTheSave() throws Exception {
		final PendingEffect effect = new PendingEffect(
				new PendingEffect.Creation("Missing.mdx", null, null, 200, 300, 0));
		effect.attach(null);
		call("BlzSetSpecialEffectScale", effect, 3);
		final SavedEffect saved = loaded(effect);
		assertPlace(saved, 200, 300, GROUND);
		assertEquals(3, read("BlzGetSpecialEffectScale", saved));
		assertNull(saved.getLiveEffect());
	}
}
