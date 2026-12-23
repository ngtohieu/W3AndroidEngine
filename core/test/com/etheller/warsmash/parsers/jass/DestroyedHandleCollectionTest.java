package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.function.JassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.HandleReferences;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HeroRevivalWatch;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.region.CRegionManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerQueue;

/** What a script destroys is let go of by the game, so that a long game does not fill the memory. */
class DestroyedHandleCollectionTest {
	private static final int SIZE = 64;
	private static final int ROUNDS = 300;

	private final CSimulation simulation = TestObjects.allocate(CSimulation.class);
	private final HandleIdAllocator handleIds = new HandleIdAllocator();
	private final JassProgram program = new JassProgram();

	@BeforeEach
	void setUp() throws Exception {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = SIZE;
		wpm.getSize()[1] = SIZE;
		wpm.setPathing(new short[SIZE * SIZE]);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { 0, 0 });
		TestObjects.set(this.simulation, "pathingGrid", grid);
		TestObjects.set(this.simulation, "regionManager",
				new CRegionManager(new Rectangle(0, 0, SIZE * 32f, SIZE * 32f), grid));
		TestObjects.set(this.simulation, "handleIdAllocator", this.handleIds);
		TestObjects.set(this.simulation, "timerQueue", new CTimerQueue());
		TestObjects.set(this.simulation, "timerFiringExactTime", Double.NaN);
		for (final String list : new String[] { "units", "newUnits", "addedTimers", "gameStateVariableEvents",
				"timeOfDayVariableEvents" }) {
			TestObjects.set(this.simulation, list, new ArrayList<>());
		}
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.simulation = this.simulation;
		final GlobalScope globals = this.program.getGlobalScope();
		TestObjects.set(this.simulation, "globalScope", globals);
		TestObjects.set(this.simulation, "revivalWatch", new HeroRevivalWatch());
		final Jass2.CommonEnvironment environment = TestObjects.allocate(Jass2.CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "war3MapViewer", viewer);
		TestObjects.set(environment, "simulation", this.simulation);
		for (final String type : new String[] { "ability", "boolexpr", "conditionfunc", "destructable", "event", "eventid", "filterfunc", "gamestate", "group", "item", "location", "orderbuttontype", "player", "playerstate", "rect", "region", "timer", "trackable", "trigger", "triggeraction", "triggercondition", "unit", "unitstate", "widget" }) {
			globals.loadTypeDefinition(type, "handle");
		}
		new GroupNatives(environment).register();
		new TimerNatives(environment).register();
		new RegionNatives(environment).register();
		new TriggerNatives(environment).register();
	}

	private JassValue call(final String nativeName, final JassValue... arguments) {
		final JassFunction function = this.program.getJassNativeManager().getUndeclaredNative(nativeName);
		assertNotNull(function, nativeName);
		return function.call(Arrays.asList(arguments), this.program.getGlobalScope(), null);
	}

	private static JassValue real(final double value) {
		return RealJassValue.of((float) value);
	}

	private static Object object(final JassValue value) {
		return ((HandleJassValue) value).getJavaValue();
	}

	private static int alive(final List<WeakReference<Object>> references) throws InterruptedException {
		int alive = 0;
		for (int attempt = 0; attempt < 20; attempt++) {
			System.gc();
			alive = 0;
			for (final WeakReference<Object> reference : references) {
				if (reference.get() != null) {
					alive++;
				}
			}
			if (alive == 0) {
				break;
			}
			Thread.sleep(20);
		}
		return alive;
	}

	private void round(final Map<String, List<WeakReference<Object>>> made) {
		final JassValue trigger = call("CreateTrigger");
		final JassValue timer = call("CreateTimer");
		final JassValue group = call("CreateGroup");
		final JassValue region = call("CreateRegion");
		final JassValue location = call("Location", real(100), real(100));
		final JassValue rect = call("Rect", real(64), real(64), real(640), real(640));
		final JassValue second = call("Rect", real(320), real(320), real(960), real(960));
		call("RegionAddRect", region, rect);
		call("RegionAddRect", region, second);
		call("TriggerRegisterEnterRegion", trigger, region, null);
		call("TriggerRegisterLeaveRegion", trigger, region, null);
		call("TriggerRegisterTimerExpireEvent", trigger, timer);
		// shorter than a revival, which the watch on the heroes would remember a while
		call("TriggerRegisterTimerEvent", trigger, real(2), BooleanJassValue.TRUE);
		call("TimerStart", timer, real(2), BooleanJassValue.TRUE, null);
		note(made, "trigger", trigger);
		note(made, "timer", timer);
		note(made, "group", group);
		note(made, "region", region);
		note(made, "location", location);
		note(made, "rect", rect);
		call("DestroyTrigger", trigger);
		call("DestroyTimer", timer);
		call("DestroyGroup", group);
		call("RemoveRegion", region);
		call("RemoveLocation", location);
		call("RemoveRect", rect);
		call("RemoveRect", second);
	}

	private static void note(final Map<String, List<WeakReference<Object>>> made, final String kind,
			final JassValue value) {
		made.computeIfAbsent(kind, key -> new ArrayList<>()).add(new WeakReference<>(object(value)));
	}

	@Test
	void destroyedObjectsAreFreeForCollection() throws Exception {
		final Map<String, List<WeakReference<Object>>> made = new LinkedHashMap<>();
		for (int i = 0; i < ROUNDS; i++) {
			round(made);
			this.handleIds.endStep();
		}
		final Map<String, Integer> alive = new LinkedHashMap<>();
		for (final Map.Entry<String, List<WeakReference<Object>>> kind : made.entrySet()) {
			assertEquals(ROUNDS, kind.getValue().size());
			alive.put(kind.getKey(), alive(kind.getValue()));
		}
		// The region manager remembers the last region it changed.
		alive.computeIfPresent("region", (kind, count) -> count <= 1 ? 0 : count);
		alive.values().removeIf(count -> count == 0);
		assertEquals(Map.of(), alive);
	}

	/** A location never removed only costs the script its id once no variable points at it. */
	@Test
	void locationsAScriptForgetsAreFreeForCollection() throws Exception {
		final List<WeakReference<Object>> forgotten = new ArrayList<>();
		for (int i = 0; i < ROUNDS; i++) {
			forgotten.add(new WeakReference<>(object(call("Location", real(i), real(i)))));
			this.handleIds.endStep();
		}
		assertEquals(0, alive(forgotten));
		assertEquals(0, this.handleIds.getFreeHandleIdCount());
	}

	/** Removed while a variable still pointed at them, as a script does that never sets the variable to null. */
	@Test
	void removedLocationsAreFreeForCollectionOnceNoVariablePointsAtThem() throws Exception {
		final List<WeakReference<Object>> removed = new ArrayList<>();
		final JassValue[] variables = new JassValue[ROUNDS];
		for (int i = 0; i < ROUNDS; i++) {
			variables[i] = call("Location", real(i), real(i));
			HandleReferences.change(variables[i], 1);
			removed.add(new WeakReference<>(object(variables[i])));
			call("RemoveLocation", variables[i]);
			this.handleIds.endStep();
		}
		assertEquals(0, this.handleIds.getFreeHandleIdCount());
		for (int i = 0; i < ROUNDS; i++) {
			HandleReferences.change(variables[i], -1);
			variables[i] = null;
		}
		this.handleIds.endStep();
		assertEquals(ROUNDS, this.handleIds.getFreeHandleIdCount());
		assertEquals(0, alive(removed));
	}
}
