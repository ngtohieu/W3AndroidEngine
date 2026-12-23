package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ScriptEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PendingEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderCommands;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainDeformations;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;

/** The effects a script makes and destroys while the game skips ahead: AddSpecialEffect and DestroyEffect. */
class SkippedEffectsTest {
	private final List<RenderEvent> events = new ArrayList<>();
	private final JassProgram program = new JassProgram();
	private final HandleJassType effectType;

	SkippedEffectsTest() {
		this.effectType = this.program.getGlobalScope().registerHandleType("effect");
		this.program.getGlobalScope().registerHandleType("lightning");
	}

	private void natives(final boolean skipping) {
		final NoRenderController controller = new NoRenderController(null);
		if (skipping) {
			controller.beginSkip();
		}
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "renderController", controller);
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		TestObjects.set(simulation, "handleIdAllocator", new HandleIdAllocator());
		final CTerrainData terrain = TestObjects.allocate(CTerrainData.class);
		TestObjects.set(terrain, "columns", 9);
		TestObjects.set(terrain, "rows", 9);
		TestObjects.set(terrain, "groundCornerHeights", new float[9 * 9]);
		TestObjects.set(simulation, "terrainData", terrain);
		TestObjects.set(simulation, "terrainDeformations", new CTerrainDeformations());
		final RenderEventSink sink = new RenderEventSink() {
			@Override
			public RenderEvent begin(final int code) {
				final RenderEvent event = new RenderEvent();
				event.code = code;
				return event;
			}

			@Override
			public void emit(final RenderEvent event) {
				SkippedEffectsTest.this.events.add(event);
			}
		};
		final EffectNatives natives = TestObjects.allocate(EffectNatives.class);
		TestObjects.set(natives, "jassProgramVisitor", this.program);
		TestObjects.set(natives, "globals", this.program.getGlobalScope());
		TestObjects.set(natives, "war3MapViewer", viewer);
		TestObjects.set(natives, "simulation", simulation);
		TestObjects.set(natives, "commands", new RenderCommands(LocalUiLink.queued(sink, null, () -> 0)));
		natives.register();
	}

	private JassValue call(final String name, final JassValue... arguments) {
		return this.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(arguments),
				this.program.getGlobalScope(), null);
	}

	private void play() {
		for (final RenderEvent event : this.events) {
			((Runnable) event.o0).run();
		}
		this.events.clear();
	}

	@Test
	void anEffectThatIsGoneByTheTimeItsStepIsPlayedIsNotMade() {
		natives(true);
		final JassValue effect = call("AddSpecialEffect", StringJassValue.of("a.mdl"), RealJassValue.of(1),
				RealJassValue.of(2));
		call("DestroyEffect", effect);
		play();
		final PendingEffect pending = effect.visit(ObjectJassValueVisitor.<PendingEffect>getInstance());
		assertTrue(pending.isAttached());
		assertNull(pending.made());
	}

	@Test
	@NoSurvivedErrors.Expected("There is no map to make the effect on")
	void aStepThatIsSeenMakesTheEffect() {
		natives(false);
		final JassValue effect = call("AddSpecialEffect", StringJassValue.of("a.mdl"), RealJassValue.of(1),
				RealJassValue.of(2));
		call("DestroyEffect", effect);
		play();
		final PendingEffect pending = effect.visit(ObjectJassValueVisitor.<PendingEffect>getInstance());
		assertFalse(pending.isAttached(), "it was tried, and there is no map to make it on in this test");
	}

	@Test
	void theDeathsOfTheSkippedPartAreNotShownLater() {
		assertEquals(Collections.singletonList("removeWithoutDeath"), destroyed(true));
		assertEquals(Collections.singletonList("setKillWhenDone"), destroyed(false));
	}

	private List<String> destroyed(final boolean skipping) {
		natives(skipping);
		final List<String> calls = new ArrayList<>();
		final ScriptEffect effect = (ScriptEffect) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { ScriptEffect.class }, (proxy, method, args) -> {
					if (method.getReturnType() == int.class) {
						return 1;
					}
					calls.add(method.getName());
					return null;
				});
		call("DestroyEffect", new HandleJassValue(this.effectType, effect));
		assertFalse(calls.contains("setKillWhenDone") || calls.contains("removeWithoutDeath"));
		play();
		calls.retainAll(Arrays.asList("setKillWhenDone", "removeWithoutDeath"));
		return calls;
	}
}
