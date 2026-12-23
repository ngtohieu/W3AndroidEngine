package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.DrawnHeight;
import com.etheller.warsmash.viewer5.handlers.w3x.TextTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.BufferingRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** A text put over a unit needs the height of the unit's model, which the simulation thread does not wait for. */
class TextTagOverUnitTest {
	private static final class ListSink implements RenderEventSink {
		final List<RenderEvent> events = new ArrayList<>();

		@Override
		public RenderEvent begin(final int code) {
			final RenderEvent event = new RenderEvent();
			event.code = code;
			return event;
		}

		@Override
		public void emit(final RenderEvent event) {
			this.events.add(event);
		}
	}

	private final ListSink sink = new ListSink();
	private final BufferingRenderController controller = new BufferingRenderController(this.sink, null);
	private final TextTag drawn = new TextTag(new Vector3(), new Vector2(), "", Color.WHITE, 1, 0, 1, -1);
	private int waits;

	private void playAll() {
		final SimulationRenderController real = (SimulationRenderController) Proxy.newProxyInstance(
				getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
				(proxy, method, arguments) -> method.getName().equals("createTextTag") ? this.drawn : null);
		final RenderEventPlayer player = new RenderEventPlayer(real, null, null, null);
		for (final RenderEvent event : this.sink.events) {
			player.play(event);
		}
		this.sink.events.clear();
	}

	@Test
	void theNativeDoesNotWaitForTheRenderThread() throws ClassNotFoundException {
		final JassProgram program = new JassProgram();
		final GlobalScope globals = program.getGlobalScope();
		globals.registerHandleType("texttag");
		globals.registerHandleType("texttagconfigtype");
		globals.registerHandleType("unit");
		final InterfaceNatives natives = TestObjects.allocate(InterfaceNatives.class);
		TestObjects.set(natives, "jassProgramVisitor", program);
		TestObjects.set(natives, "globals", globals);
		TestObjects.set(natives, "link", LocalUiLink.queued(this.sink, new LocalUiLink.RenderCaller() {
			@Override
			public <T> T call(final String why, final Supplier<T> call) {
				TextTagOverUnitTest.this.waits++;
				@SuppressWarnings("unchecked")
				final T zeros = (T) new float[2];
				return zeros;
			}
		}, () -> 0));
		TestObjects.call(natives, "registerTextTags", new Class<?>[0]);
		final TextTag tag = this.controller.createTextTag();
		this.sink.events.clear();
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "placement", TestObjects.allocate(Class.forName(CUnit.class.getPackageName() + ".CUnitPlacementState")));
		program.getJassNativeManager().getUndeclaredNative("SetTextTagPosUnit").call(
				Arrays.asList(new HandleJassValue(globals.getHandleType("texttag"), tag),
						new HandleJassValue(globals.getHandleType("unit"), unit), RealJassValue.of(5)),
				globals, null);
		assertEquals(0, this.waits);
		assertEquals(1, this.sink.events.size());
	}

	@Test
	void theDrawnTagGetsTheHeightWhenTheFrameIsPlayedAndASaveKeepsIt() {
		final TextTag tag = this.controller.createTextTag();
		final int[] asked = new int[1];
		tag.setPosition(100, 200, new DrawnHeight(() -> {
			asked[0]++;
			return 64f;
		}));
		assertEquals(0, asked[0], "the simulation does not ask");
		playAll();
		assertEquals(new Vector3(100, 200, 74), this.drawn.getPosition());
		tag.settleHeight();
		assertEquals(new Vector3(100, 200, 74), tag.getPosition());
		assertEquals(1, asked[0], "a height is looked up once, where the unit stood then");
	}

	@Test
	void aPlaceGivenLaterIsNotTakenBackByAnEarlierHeight() {
		final TextTag tag = this.controller.createTextTag();
		tag.setPosition(100, 200, new DrawnHeight(() -> 64f));
		tag.setPosition(1, 2, 3);
		playAll();
		tag.settleHeight();
		assertEquals(new Vector3(1, 2, 13), this.drawn.getPosition());
		assertEquals(new Vector3(1, 2, 13), tag.getPosition());
		assertTrue(this.sink.events.isEmpty());
	}
}
