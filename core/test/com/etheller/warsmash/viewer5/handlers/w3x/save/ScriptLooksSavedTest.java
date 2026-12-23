package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;

/**
 * The animation speed, blend time and animation properties a script gave a unit, and the animation speed it gave a
 * destructable, are on the peer after a load as they were before the save.
 */
class ScriptLooksSavedTest {

	private static CUnit scriptedUnit() {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		callUnitNative("SetUnitTimeScale", unit, RealJassValue.of(0));
		callUnitNative("SetUnitBlendTime", unit, RealJassValue.of(0.25f));
		addProperties(unit, "alternate", true);
		addProperties(unit, "gold", false);
		return unit;
	}

	private static void addProperties(final CUnit unit, final String properties, final boolean add) {
		callUnitNative("AddUnitAnimationProperties", unit, StringJassValue.of(properties), BooleanJassValue.of(add));
	}

	/** Calls the native of a script, on a widget no peer draws. */
	private static void callUnitNative(final String name, final CUnit unit, final JassValue... arguments) {
		try {
			final JassProgram program = new JassProgram();
			final Class<?> environmentType = Class
					.forName("com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment");
			final Object environment = TestObjects.allocate(environmentType);
			TestObjects.set(environment, "jassProgramVisitor", program);
			TestObjects.set(environment, "war3MapViewer", viewer());
			final Constructor<?> constructor = Class.forName("com.etheller.warsmash.parsers.jass.UnitNatives")
					.getDeclaredConstructor(environmentType);
			constructor.setAccessible(true);
			TestObjects.call(constructor.newInstance(environment), "registerAppearance", new Class<?>[0]);
			call(program, name, unit, arguments);
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void callSetDestructableAnimationSpeed(final CDestructable destructable, final float speed)
			throws ReflectiveOperationException {
		final JassProgram program = new JassProgram();
		program.getGlobalScope().registerHandleType("destructable");
		final Class<?> type = Class.forName("com.etheller.warsmash.parsers.jass.CampaignNatives");
		final Constructor<?> constructor = type.getDeclaredConstructors()[0];
		constructor.setAccessible(true);
		TestObjects.call(constructor.newInstance(program, viewer(), null), "registerDestructables", new Class<?>[0]);
		call(program, "SetDestructableAnimationSpeed", destructable, RealJassValue.of(speed));
	}

	private static War3MapViewer viewer() {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "unitToRenderPeer", new HashMap<>());
		TestObjects.set(viewer, "destructableToRenderPeer", new HashMap<>());
		return viewer;
	}

	private static void call(final JassProgram program, final String name, final CWidget widget,
			final JassValue... others) {
		final GlobalScope globals = program.getGlobalScope();
		final HandleJassType handle = globals.getHandleType("handle");
		final List<JassValue> arguments = new ArrayList<>();
		arguments.add(widget == null ? handle.getNullValue() : new HandleJassValue(handle, widget));
		arguments.addAll(Arrays.asList(others));
		program.getJassNativeManager().getUndeclaredNative(name).call(arguments, globals,
				TestObjects.allocate(TriggerExecutionScope.class));
	}

	/** What a new peer is told, in order. */
	private static List<String> appliedTo(final CUnit unit) throws ReflectiveOperationException {
		final List<String> calls = new ArrayList<>();
		final BiConsumer<String, Boolean> properties = (text, add) -> calls.add((add ? "add " : "remove ") + text);
		final Consumer<Float> blendTime = value -> calls.add("blend " + value);
		final Consumer<Float> timeScale = value -> calls.add("speed " + value);
		applyMethod(CUnit.class, BiConsumer.class, Consumer.class, Consumer.class).invoke(null, unit, properties,
				blendTime, timeScale);
		return calls;
	}

	private static List<Float> appliedTo(final CDestructable destructable) throws ReflectiveOperationException {
		final List<Float> speeds = new ArrayList<>();
		final Consumer<Float> speed = speeds::add;
		final Consumer<Object> other = value -> {
		};
		applyMethod(CDestructable.class, Consumer.class, Consumer.class, Consumer.class, Consumer.class).invoke(null,
				destructable, speed, other, other, other);
		return speeds;
	}

	private static Method applyMethod(final Class<?>... parameters) throws ReflectiveOperationException {
		final Method method = Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.MapViewerUnits")
				.getDeclaredMethod("applyScriptLooks", parameters);
		method.setAccessible(true);
		return method;
	}

	@Test
	void aLoadedUnitsPeerIsToldWhatTheScriptGaveTheUnit() throws Exception {
		final CUnit loaded = TestObjects.allocate(CUnit.class);
		InPlaceOldSave.of(scriptedUnit(), "unit").loadInto(loaded, "unit");
		assertEquals(0f, loaded.getScriptTimeScale());
		assertEquals(0.25f, loaded.getScriptBlendTime());
		assertEquals(Arrays.asList("add alternate", "remove gold", "blend 0.25", "speed 0.0"), appliedTo(loaded));
	}

	@Test
	void aLoadedDestructablesPeerIsToldItsAnimationSpeed() throws Exception {
		final CDestructable saved = TestObjects.allocate(CDestructable.class);
		callSetDestructableAnimationSpeed(saved, 0.5f);
		final CDestructable loaded = TestObjects.allocate(CDestructable.class);
		InPlaceOldSave.of(saved, "destructable").loadInto(loaded, "destructable");
		assertEquals(0.5f, loaded.getScriptAnimationSpeed());
		assertEquals(Collections.singletonList(0.5f), appliedTo(loaded));
	}

	@Test
	void aLoadedDestructablesPeerIsToldItsColourItsTintAndThatItIsHidden() throws Exception {
		final CDestructable destructable = TestObjects.allocate(CDestructable.class);
		destructable.setScriptPlayerColor(5);
		destructable.setScriptVertexColor(new float[] { 1, 0.2f, 0, 0.4f });
		destructable.setScriptHidden(true);
		final List<String> calls = new ArrayList<>();
		final Consumer<Float> speed = value -> calls.add("speed " + value);
		final Consumer<Integer> color = value -> calls.add("colour " + value);
		final Consumer<float[]> tint = value -> calls.add("tint " + Arrays.toString(value));
		final Consumer<Boolean> hidden = value -> calls.add("hidden " + value);
		applyMethod(CDestructable.class, Consumer.class, Consumer.class, Consumer.class, Consumer.class).invoke(null,
				destructable, speed, color, tint, hidden);
		assertEquals(Arrays.asList("colour 5", "tint [1.0, 0.2, 0.0, 0.4]", "hidden true"), calls);
	}

	@Test
	void aLaterCallForTheSamePropertiesTakesThePlaceOfTheEarlierOne() throws Exception {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		addProperties(unit, "alternate", true);
		addProperties(unit, "alternate", false);
		addProperties(unit, "alternate", true);
		assertEquals(1, unit.getScriptAnimationProperties().size());
		assertEquals(Collections.singletonList("add alternate"), appliedTo(unit));

		// The tag of the first text is taken off by the second, so the call made again has to come after it.
		addProperties(unit, "alternate gold", false);
		addProperties(unit, "alternate", true);
		assertEquals(Arrays.asList("remove alternate gold", "add alternate"), appliedTo(unit));
	}

	@Test
	void whatNoScriptChangedIsLeftToTheType() throws Exception {
		callUnitNative("SetUnitTimeScale", null, RealJassValue.of(2));
		assertEquals(Collections.emptyList(), appliedTo(TestObjects.allocate(CUnit.class)));
		assertEquals(Collections.emptyList(), appliedTo(TestObjects.allocate(CDestructable.class)));
	}

	@Test
	void aSaveFromBeforeTheFieldsLoadsWithNone() throws Exception {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		InPlaceOldSave.of(scriptedUnit(), "unit")
				.without(CUnit.class, "scriptTimeScale", "scriptBlendTime", "scriptAnimationProperties")
				.loadInto(unit, "unit");
		assertNull(unit.getScriptTimeScale());
		assertNull(unit.getScriptBlendTime());
		assertNull(unit.getScriptAnimationProperties());

		final CDestructable saved = TestObjects.allocate(CDestructable.class);
		callSetDestructableAnimationSpeed(saved, 0.5f);
		final CDestructable destructable = TestObjects.allocate(CDestructable.class);
		InPlaceOldSave.of(saved, "destructable").without(CDestructable.class, "scriptAnimationSpeed")
				.loadInto(destructable, "destructable");
		assertNull(destructable.getScriptAnimationSpeed());
	}
}
