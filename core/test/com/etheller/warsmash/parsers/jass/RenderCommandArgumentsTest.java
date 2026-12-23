package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.function.JassParameter;
import com.etheller.interpreter.ast.function.NativeJassFunction;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.JassTypeGettingValueVisitor;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderCommands;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventSink;

/**
 * A wrong argument of a native whose change is drawn later has the same end in the script whether the simulation has a
 * thread of its own or not, and never reaches the render thread.
 */
class RenderCommandArgumentsTest {
	/** The natives of one game; what is sent to the render side is played when the test says so. */
	private static final class Game implements RenderEventSink {
		private final JassProgram program = new JassProgram();
		private final GlobalScope globals = this.program.getGlobalScope();
		private final List<RenderEvent> events = new ArrayList<>();
		/** How many calls sent something to the render side. */
		private int crossed;
		private final SimpleFrame frame = new SimpleFrame("Frame", null);

		private Game(final boolean queued) {
			for (final String type : new String[] { "framehandle", "effect", "commandbuttoneffect", "textaligntype" }) {
				this.globals.registerHandleType(type);
			}
			final GameUI gameUI = TestObjects.allocate(GameUI.class);
			final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
			TestObjects.set(viewer, "gameUI", gameUI);
			TestObjects.set(viewer, "scriptUiState", new ScriptUiState());
			final RenderCommands commands = queued ? LocalUiLink.queued(this, null, () -> 0).commands()
					: new RenderCommands(TestObjects.allocate(LocalUiLink.class));
			final FrameNatives frames = TestObjects.allocate(FrameNatives.class);
			TestObjects.set(frames, "keep", new FrameKeep());
			TestObjects.set(frames, "reads", new FrameReadCache());
			registerParts(frames, viewer, commands, "registerLayout", "registerContent", "registerState",
					"registerEvents");
			registerParts(TestObjects.allocate(ReforgedEffectNatives.class), viewer, commands, "registerAnimations");
			registerParts(TestObjects.allocate(ReforgedMiscNatives.class), viewer, commands,
					"registerScriptInterface");
		}

		private void registerParts(final Object natives, final War3MapViewer viewer, final RenderCommands commands,
				final String... parts) {
			TestObjects.set(natives, "program", this.program);
			TestObjects.set(natives, "viewer", viewer);
			TestObjects.set(natives, "commands", commands);
			for (final String part : parts) {
				TestObjects.call(natives, part, new Class<?>[0]);
			}
		}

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

		private JassValue handle(final String type, final Object value) {
			return new HandleJassValue(this.globals.getHandleType(type), value);
		}

		/** What the script sees of the call: nothing, or the kind of its end. The frame is drawn after it. */
		private String call(final String name, final List<JassType> declared, final JassValue... arguments) {
			final List<JassParameter> parameters = new ArrayList<>();
			for (final JassType type : declared) {
				parameters.add(new JassParameter(type, "p" + parameters.size()));
			}
			final NativeJassFunction declaredNative = new NativeJassFunction(parameters, JassType.NOTHING, name,
					this.program.getJassNativeManager().getUndeclaredNative(name));
			String end = "goes on";
			try {
				declaredNative.call(new ArrayList<>(Arrays.asList(arguments)), this.globals, TriggerExecutionScope.EMPTY);
			}
			catch (final RuntimeException e) {
				end = e.getClass().getSimpleName();
			}
			if (!this.events.isEmpty()) {
				this.crossed++;
			}
			for (final RenderEvent event : this.events) {
				((Runnable) event.o0).run();
			}
			this.events.clear();
			return end;
		}
	}

	private static JassType typeOf(final JassValue value) {
		return value.visit(JassTypeGettingValueVisitor.getInstance());
	}

	private interface Call {
		String in(Game game);
	}

	private static Game assertSame(final String expected, final Call call) {
		assertEquals(expected, call.in(new Game(false)), "in one thread");
		final Game threaded = new Game(true);
		assertEquals(expected, call.in(threaded), "with a simulation thread");
		return threaded;
	}

	/** The call ends alike and nothing of it reaches the render thread. */
	private static void assertRefused(final String expected, final Call call) {
		assertEquals(0, assertSame(expected, call).crossed, "sent to the render thread");
	}

	/** The native, given a wrong frame. */
	private static void assertFrameArgument(final String name, final JassValue... rest) {
		for (final Object wrong : new Object[] { null, "a unit read back as a frame" }) {
			assertRefused("goes on", game -> {
				final List<JassType> declared = new ArrayList<>();
				declared.add(game.globals.getHandleType("framehandle"));
				final List<JassValue> arguments = new ArrayList<>();
				arguments.add(game.handle("framehandle", wrong));
				for (final JassValue value : rest) {
					declared.add(typeOf(value));
					arguments.add(value);
				}
				return game.call(name, declared, arguments.toArray(new JassValue[0]));
			});
		}
		// a value of another type is refused before the native runs
		assertRefused("JassException", game -> {
			final List<JassType> declared = new ArrayList<>();
			declared.add(game.globals.getHandleType("framehandle"));
			final List<JassValue> arguments = new ArrayList<>();
			arguments.add(new StringJassValue("frame"));
			for (final JassValue value : rest) {
				declared.add(typeOf(value));
				arguments.add(value);
			}
			return game.call(name, declared, arguments.toArray(new JassValue[0]));
		});
	}

	@Test
	@NoSurvivedErrors.Expected("The script gives a handle of the wrong kind")
	void aWrongFrameEndsAlikeForEveryKindOfCommand() {
		assertFrameArgument("BlzFrameSetEnable", BooleanJassValue.TRUE);
		assertFrameArgument("BlzFrameSetVisible", BooleanJassValue.TRUE);
		assertFrameArgument("BlzFrameSetAlpha", IntegerJassValue.of(9));
		assertFrameArgument("BlzFrameSetScale", RealJassValue.of(2));
	}

	@Test
	@NoSurvivedErrors.Expected("The script gives a handle of the wrong kind")
	void aWrongSecondFrameChangesNothing() {
		for (final String name : new String[] { "BlzFrameSetAllPoints", "BlzFrameSetParent", "BlzFrameSetTooltip" }) {
			assertRefused("goes on", game -> {
				final JassType type = game.globals.getHandleType("framehandle");
				final String end = game.call(name, Arrays.asList(type, type), game.handle("framehandle", game.frame),
						game.handle("framehandle", "a unit"));
				assertNull(game.frame.getParent(), name);
				return end;
			});
		}
	}

	@Test
	void anIndexOutOfRangeChangesNothing() {
		for (final int index : new int[] { -1, 99, Integer.MAX_VALUE, Integer.MIN_VALUE }) {
			assertSame("goes on", game -> {
				final JassType align = game.globals.getHandleType("textaligntype");
				return game.call("BlzFrameSetTextAlignment",
						Arrays.asList(game.globals.getHandleType("framehandle"), align, align),
						game.handle("framehandle", game.frame),
						game.handle("textaligntype", new ConvertedConstant("textaligntype", index)),
						game.handle("textaligntype", new ConvertedConstant("textaligntype", index)));
			});
			assertSame("goes on", game -> game.call("BlzFrameSetSpriteAnimate",
					Arrays.asList(game.globals.getHandleType("framehandle"), JassType.INTEGER, JassType.INTEGER),
					game.handle("framehandle", game.frame), IntegerJassValue.of(index), IntegerJassValue.of(index)));
		}
	}

	@Test
	@NoSurvivedErrors.Expected("The script gives a handle of the wrong kind")
	void aWrongEffectEndsAlike() {
		for (final Object wrong : new Object[] { null, "a unit read back as an effect" }) {
			assertRefused("goes on", game -> game.call("BlzSpecialEffectClearSubAnimations",
					Arrays.asList(game.globals.getHandleType("effect")), game.handle("effect", wrong)));
			assertRefused("goes on", game -> game.call("DestroyCommandButtonEffect",
					Arrays.asList(game.globals.getHandleType("commandbuttoneffect")),
					game.handle("commandbuttoneffect", wrong)));
		}
	}

	@Test
	void aRightFrameIsChanged() {
		for (final boolean queued : new boolean[] { false, true }) {
			final Game game = new Game(queued);
			game.frame.setVisible(true);
			assertTrue(game.frame.isVisible());
			assertEquals("goes on", game.call("BlzFrameSetTooltip",
					Arrays.asList(game.globals.getHandleType("framehandle"), game.globals.getHandleType("framehandle")),
					game.handle("framehandle", new SimpleFrame("Owner", null)), game.handle("framehandle", game.frame)));
			assertFalse(game.frame.isVisible());
			assertEquals(queued ? 1 : 0, game.crossed);
		}
	}
}
