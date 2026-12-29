package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.EditBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.LetterFont;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleCheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.parsers.jass.FrameReadCache.Capture;
import com.etheller.warsmash.parsers.jass.FrameReadCache.State;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

class FrameReadCacheTest {
	private final FrameReadCache cache = new FrameReadCache();
	private final SimpleFrame root = new SimpleFrame("Root", null);
	private final SimpleFrame a = new SimpleFrame("A", this.root);
	private final SimpleFrame b = new SimpleFrame("B", this.root);
	private final SimpleFrame c = new SimpleFrame("C", this.a);

	FrameReadCacheTest() {
		this.root.add(this.a);
		this.root.add(this.b);
		this.a.add(this.c);
	}

	private void read(final SimpleFrame frame) {
		this.cache.install(this.cache.capture(frame));
	}

	@Test
	void aFrameIsKeptWithTheFramesUnderIt() {
		assertNull(this.cache.lookup(this.root));
		read(this.root);
		final State state = this.cache.lookup(this.root);
		assertNotNull(state);
		assertEquals(List.of(this.a, this.b), state.children);
		assertNull(state.parent);
		assertTrue(state.visible);
		assertEquals("Root", state.name);
		assertSame(this.a, this.cache.lookup(this.c).parent);
		assertEquals(List.of(this.c), this.cache.lookup(this.a).children);
	}

	@Test
	void theKeptChildrenCannotBeChanged() {
		read(this.root);
		assertThrows(UnsupportedOperationException.class, () -> this.cache.lookup(this.root).children.clear());
	}

	@Test
	void hidingAFrameDropsItsCopyOnly() {
		read(this.root);
		this.a.setVisible(false);
		assertNull(this.cache.lookup(this.a));
		assertNotNull(this.cache.lookup(this.b));
		read(this.a);
		assertFalse(this.cache.lookup(this.a).visible);
		this.a.setScriptHidden(true);
		this.a.setVisible(true);
		assertNull(this.cache.lookup(this.a));
		read(this.a);
		assertFalse(this.cache.lookup(this.a).visible);
	}

	@Test
	void changingTheChildrenDropsTheOwnersCopy() {
		read(this.root);
		final SimpleFrame d = new SimpleFrame("D", this.root);
		this.root.add(d);
		assertNull(this.cache.lookup(this.root));
		read(this.root);
		assertEquals(List.of(this.a, this.b, d), this.cache.lookup(this.root).children);
		this.root.remove(this.b);
		assertNull(this.cache.lookup(this.root));
		read(this.root);
		assertEquals(List.of(this.a, d), this.cache.lookup(this.root).children);
		this.root.add(0, this.b);
		assertNull(this.cache.lookup(this.root));
		assertNotNull(this.cache.lookup(this.a));
	}

	@Test
	void aNewParentDropsTheFramesCopy() {
		read(this.root);
		this.c.setParent(this.b);
		assertNull(this.cache.lookup(this.c));
		read(this.c);
		assertSame(this.b, this.cache.lookup(this.c).parent);
	}

	@Test
	void aCopyReadBeforeAChangeIsNotKept() {
		final List<Capture> captures = this.cache.capture(this.root);
		this.a.setVisible(false);
		this.cache.install(captures);
		assertNull(this.cache.lookup(this.a));
		assertNotNull(this.cache.lookup(this.root));
	}

	@Test
	void namesAreKeptForTheEpochTheyWereFoundAt() {
		assertNull(this.cache.named("A", 7, 3));
		this.cache.putNamed("A", 7, 3, this.a);
		assertSame(this.a, this.cache.named("A", 7, 3).frame);
		assertNull(this.cache.named("A", 7, 4));
		assertNull(this.cache.named("A", 0, 3));
		this.cache.putNamed("None", 0, 5, null);
		assertNotNull(this.cache.named("None", 0, 5));
		assertNull(this.cache.named("None", 0, 5).frame);
	}

	@Test
	void aCreationKeepsTheFramesAndTheNamesItMade() {
		final FrameReadCache.Fresh fresh = new FrameReadCache.Fresh();
		fresh.captures.addAll(this.cache.capture(this.a));
		fresh.captures.add(this.cache.captureOne(this.root));
		fresh.named("C", 7, 2, this.c);
		this.cache.install(fresh);
		assertSame(this.c, this.cache.named("C", 7, 2).frame);
		assertNotNull(this.cache.lookup(this.c));
		assertEquals(List.of(this.a, this.b), this.cache.lookup(this.root).children);
	}

	@Test
	void aForgottenFrameLeavesNoCopyAndNoNameLookup() {
		read(this.root);
		this.cache.putNamed("A", 0, 1, this.a);
		this.cache.putNamed("B", 0, 1, this.b);
		this.cache.forget(this.a);
		assertNull(this.cache.lookup(this.a));
		assertNull(this.cache.named("A", 0, 1));
		assertNotNull(this.cache.named("B", 0, 1));
		assertNotNull(this.cache.lookup(this.b));
	}

	@Test
	void aForgottenFrameIsNoOwnerOfATextAnyMore() {
		final FrameReadCache.Values values = new FrameReadCache.Values("one", 0, 255, 0, true);
		this.cache.captureValues(this.a, this.c, values);
		this.cache.install(this.cache.captureValues(this.b, this.c, values));
		this.cache.forget(this.a);
		assertEquals(List.of(this.b), TestObjects.get(entry(this.c), "textOwners"));
		assertNull(entry(this.a));
		// the other owner still hears of its text's changes
		this.cache.valuesChanged(this.c);
		assertNull(this.cache.lookupValues(this.b));
		this.cache.forget(this.c);
		assertEquals(List.of(), TestObjects.get(entry(this.b), "textFrames"));
	}

	private Object entry(final UIFrame frame) {
		return ((Map<?, ?>) TestObjects.get(this.cache, "entries")).get(frame);
	}

	@Test
	void aPartOfTheInterfaceIsKeptUntilItIsForgottenAndNoneIsNotKept() {
		assertNull(this.cache.origin(1, 3));
		this.cache.putOrigin(1, 3, new FrameReadCache.Named(0, null));
		assertNull(this.cache.origin(1, 3));
		this.cache.putOrigin(1, 3, new FrameReadCache.Named(2, this.a));
		this.cache.putOrigin(1, 4, new FrameReadCache.Named(0, this.b));
		assertSame(this.a, this.cache.origin(1, 3).frame);
		assertEquals(2, this.cache.origin(1, 3).stamp);
		assertNull(this.cache.origin(3, 1));
		assertNull(this.cache.origin(1, -1));
		this.cache.forget(this.a);
		assertNull(this.cache.origin(1, 3));
		assertSame(this.b, this.cache.origin(1, 4).frame);
		this.cache.forgetOrigins();
		assertNull(this.cache.origin(1, 4));
	}

	/** The frame natives of a game with a queued link: calls to the render thread are counted and run in place. */
	private static final class QueuedGame implements RenderEventSink {
		private static final int COMMAND_BUTTON = 1;
		private static final int MINIMAP_BUTTON = 9;
		private static final int WORLD_FRAME = 17;
		final List<RenderEvent> events = new ArrayList<>();
		final JassProgram program = new JassProgram();
		final GlobalScope globals = this.program.getGlobalScope();
		final GameUI gameUI = TestObjects.allocate(GameUI.class);
		final Map<Integer, UIFrame> commandButtons = new HashMap<>();
		final LocalUiLink link;
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		int crossings;

		QueuedGame() throws ReflectiveOperationException {
			this.globals.registerHandleType("framehandle");
			this.globals.registerHandleType("originframetype");
			TestObjects.set(this.gameUI, "nameToFrame", new HashMap<>());
			TestObjects.set(this.gameUI, "namedByContext", new HashMap<>());
			TestObjects.set(this.gameUI, "nameStamps", new ConcurrentHashMap<>());
			TestObjects.set(this.gameUI, "glyphLayout", new GlyphLayout());
			TestObjects.set(this.gameUI, "childFrames", new ArrayList<>());
			TestObjects.set(this.gameUI, "templates", new FrameTemplateEnvironment());
			this.link = LocalUiLink.queued(this, new LocalUiLink.RenderCaller() {
				@Override
				public <T> T call(final String why, final Supplier<T> call) {
					QueuedGame.this.crossings++;
					return call.get();
				}
			}, () -> 0);
			final Class<?> simThreadType = Class
					.forName("com.etheller.warsmash.viewer5.handlers.w3x.MapViewerSimThread");
			final Object simThread = TestObjects.allocate(simThreadType);
			TestObjects.set(simThread, "localUi", this.link);
			TestObjects.set(viewer, "simThread", simThread);
			TestObjects.set(viewer, "simulation", TestObjects.allocate(CSimulation.class));
			TestObjects.set(viewer, "scriptUiState", new ScriptUiState());
			TestObjects.set(viewer, "gameUI", this.gameUI);
			final WarsmashUI ui = (WarsmashUI) Proxy.newProxyInstance(WarsmashUI.class.getClassLoader(),
					new Class<?>[] { WarsmashUI.class }, (proxy, method, arguments) -> {
						if (!method.getName().equals("getOriginFrame")) {
							return null;
						}
						return (Integer) arguments[0] == COMMAND_BUTTON ? this.commandButtons.get(arguments[1])
								: this.gameUI.getFrameByName("MiniMapAllyButton", 0);
					});
			FrameNatives.register(this.program, viewer, null, ui);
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

		void playAll() {
			for (final RenderEvent event : new ArrayList<>(this.events)) {
				((Runnable) event.o0).run();
			}
			this.events.clear();
		}

		JassValue call(final String name, final JassValue... arguments) {
			return this.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(arguments),
					this.globals, TriggerExecutionScope.EMPTY);
		}

		HandleJassValue handle(final Object value) {
			return new HandleJassValue(this.globals.getHandleType("framehandle"), value);
		}

		Object origin(final int type, final int index) {
			return ((HandleJassValue) call("BlzGetOriginFrame",
					new HandleJassValue(this.globals.getHandleType("originframetype"),
							new ConvertedConstant("originframetype", type)),
					IntegerJassValue.of(index))).getJavaValue();
		}
	}

	@Test
	void tenLookupsOfOnePartCrossOnce() throws Exception {
		final QueuedGame game = new QueuedGame();
		final SimpleFrame button = new SimpleFrame("Button", game.gameUI);
		game.commandButtons.put(3, button);
		for (int i = 0; i < 10; i++) {
			assertSame(button, game.origin(QueuedGame.COMMAND_BUTTON, 3));
		}
		assertEquals(1, game.crossings);
		// showing, placing and hiding what was found keeps it
		game.call("BlzFrameSetVisible", game.handle(button), BooleanJassValue.FALSE);
		assertSame(button, game.origin(QueuedGame.COMMAND_BUTTON, 3));
		assertEquals(1, game.crossings);
	}

	@Test
	void aPartThatIsNotThereYetIsAskedForAgain() throws Exception {
		final QueuedGame game = new QueuedGame();
		assertNull(game.origin(QueuedGame.COMMAND_BUTTON, 0));
		final SimpleFrame button = new SimpleFrame("Button", game.gameUI);
		game.commandButtons.put(0, button);
		assertSame(button, game.origin(QueuedGame.COMMAND_BUTTON, 0));
		assertEquals(2, game.crossings);
	}

	@Test
	void aDestroyedPartIsAskedForAgain() throws Exception {
		final QueuedGame game = new QueuedGame();
		final Object world = game.origin(QueuedGame.WORLD_FRAME, 0);
		assertSame(world, game.origin(QueuedGame.WORLD_FRAME, 5));
		assertEquals(1, game.crossings);
		game.call("BlzDestroyFrame", game.handle(world));
		// while the command waits, and after it has run
		assertSame(world, game.origin(QueuedGame.WORLD_FRAME, 0));
		assertEquals(2, game.crossings);
		game.call("BlzDestroyFrame", game.handle(world));
		game.playAll();
		game.origin(QueuedGame.WORLD_FRAME, 0);
		assertEquals(3, game.crossings);
	}

	@Test
	void aPartFoundByNameFollowsAFrameThatTakesItsNameOrLosesIt() throws Exception {
		final QueuedGame game = new QueuedGame();
		final SimpleFrame first = named(game, "MiniMapAllyButton");
		assertSame(first, game.origin(QueuedGame.MINIMAP_BUTTON, 2));
		assertSame(first, game.origin(QueuedGame.MINIMAP_BUTTON, 2));
		assertEquals(1, game.crossings);
		final SimpleFrame second = named(game, "MiniMapAllyButton");
		assertSame(second, game.origin(QueuedGame.MINIMAP_BUTTON, 2));
		assertEquals(2, game.crossings);
		game.call("BlzFrameSetParent", game.handle(second), game.handle(first));
		game.playAll();
		assertNull(game.origin(QueuedGame.MINIMAP_BUTTON, 2));
	}

	@Test
	void theNamesOfFramesUnderADestroyedOneFindNothing() throws Exception {
		final QueuedGame game = new QueuedGame();
		final Map<?, ?> latest = (Map<?, ?>) TestObjects.get(game.gameUI, "nameToFrame");
		final Map<?, ?> byContext = (Map<?, ?>) TestObjects.get(game.gameUI, "namedByContext");
		final Map<?, ?> stamps = (Map<?, ?>) TestObjects.get(game.gameUI, "nameStamps");
		final SimpleFrame kept = named(game, "Kept");
		for (int i = 0; i < 50; i++) {
			final SimpleFrame window = named(game, "Window" + i);
			final SimpleFrame inside = named(game, "Inside" + i);
			game.call("BlzFrameSetParent", game.handle(inside), game.handle(window));
			game.playAll();
			TestObjects.call(game.gameUI, "registerName", new Class<?>[] { String.class, UIFrame.class },
					"Inside" + i, inside);
			assertSame(inside, game.gameUI.getFrameByNameInContext("Inside" + i, 0));
			game.call("BlzDestroyFrame", game.handle(window));
			game.playAll();
			assertNull(game.gameUI.getFrameByNameInContext("Inside" + i, 0));
		}
		assertSame(kept, game.gameUI.getFrameByNameInContext("Kept", 0));
		assertEquals(1, latest.size());
		assertEquals(1, byContext.size());
		assertEquals(1, stamps.size());
	}

	/** A machine of a LAN game: draws at once, or only when it is told to. */
	private static final class Machine {
		private static final int CLICK = 1;
		final QueuedGame game = new QueuedGame();
		final Trigger trigger = new Trigger();
		private final boolean fast;
		private final FrameNatives natives;

		Machine(final boolean fast) throws Exception {
			this.fast = fast;
			for (final String type : new String[] { "event", "trigger", "frameeventtype" }) {
				this.game.globals.registerHandleType(type);
			}
			this.natives = (FrameNatives) TestObjects.get(TestObjects.get(this.game.viewer.scriptUiState, "frameSaver"),
					"natives");
		}

		private void draw() {
			if (this.fast) {
				this.game.playAll();
			}
		}

		SimpleFrame frame(final String name, final SimpleFrame owner) {
			final SimpleFrame frame = new SimpleFrame(name, owner == null ? this.game.gameUI : owner);
			if (owner == null) {
				this.game.gameUI.add(frame);
			}
			else {
				owner.add(frame);
			}
			return frame;
		}

		int listen(final UIFrame frame) {
			this.game.call("BlzTriggerRegisterFrameEvent",
					new HandleJassValue(this.game.globals.getHandleType("trigger"), this.trigger), this.game.handle(frame),
					new HandleJassValue(this.game.globals.getHandleType("frameeventtype"),
							new ConvertedConstant("frameeventtype", CLICK)));
			draw();
			return ((FrameKeep) TestObjects.get(this.natives, "keep")).knownId(frame);
		}

		void destroy(final UIFrame frame) {
			this.game.call("BlzDestroyFrame", this.game.handle(frame));
			draw();
		}

		void clicked(final int frameId) {
			((CSimulation) TestObjects.get(this.game.viewer, "simulation")).getFrameEventHandler().frameEvent(null, frameId,
					CLICK, 0, "");
		}
	}

	@Test
	void aClickOnTheWayToADestroyedFrameIsLostOnEveryMachine() throws Exception {
		for (final boolean fast : new boolean[] { true, false }) {
			final Machine machine = new Machine(fast);
			final SimpleFrame window = machine.frame("Window", null);
			final int close = machine.listen(machine.frame("Close", window));
			machine.game.playAll();
			machine.clicked(close);
			assertEquals(1, machine.trigger.getEvalCount());
			machine.destroy(window);
			machine.clicked(close);
			assertEquals(1, machine.trigger.getEvalCount(), "draws at once: " + fast);
		}
	}

	@Test
	void theNumbersOfFramesAreTheSameOnEveryMachineAfterOneWasDestroyed() throws Exception {
		final List<Integer> numbers = new ArrayList<>();
		for (final boolean fast : new boolean[] { true, false }) {
			final Machine machine = new Machine(fast);
			final SimpleFrame window = machine.frame("Window", null);
			machine.listen(window);
			machine.game.playAll();
			machine.destroy(window);
			// A script may go on with a frame it destroyed.
			machine.listen(window);
			numbers.add(machine.listen(machine.frame("Next", null)));
		}
		assertEquals(numbers.get(0), numbers.get(1));
	}

	@Test
	void theFrameOfAnEventGetsNoOtherNumberWhenTheScriptDestroyedIt() throws Exception {
		final List<Integer> numbers = new ArrayList<>();
		for (final boolean fast : new boolean[] { true, false }) {
			final Machine machine = new Machine(fast);
			final SimpleFrame close = machine.frame("Close", null);
			final int number = machine.listen(close);
			machine.game.playAll();
			machine.trigger.addAction((arguments, globalScope, triggerScope) -> {
				machine.destroy(close);
				final JassValue frame = machine.game.program.getJassNativeManager().getUndeclaredNative("BlzGetTriggerFrame")
						.call(List.of(), globalScope, triggerScope);
				assertSame(close, ((HandleJassValue) frame).getJavaValue());
				return null;
			});
			machine.clicked(number);
			numbers.add(machine.listen(machine.frame("Next", null)));
		}
		assertEquals(numbers.get(0), numbers.get(1));
	}

	private static float value(final QueuedGame game, final UIFrame frame) {
		return game.call("BlzFrameGetValue", game.handle(frame)).visit(RealJassValueVisitor.getInstance()).floatValue();
	}

	private static String text(final QueuedGame game, final UIFrame frame) {
		return game.call("BlzFrameGetText", game.handle(frame)).visit(StringJassValueVisitor.getInstance());
	}

	private static StringFrame label(final QueuedGame game, final SimpleFrame owner, final String text) {
		final StringFrame label = TestObjects.allocate(StringFrame.class);
		TestObjects.set(label, "text", text);
		TestObjects.set(label, "parent", owner);
		owner.add(label);
		return label;
	}

	/** What the game does when it shows another text, without a font to lay it out with. */
	private static void show(final StringFrame label, final String text) {
		TestObjects.set(label, "text", text);
		TestObjects.call(label, "notifyValues", new Class<?>[0]);
	}

	@Test
	void whatAFrameShowsIsReadOnceUntilItChanges() throws Exception {
		final QueuedGame game = new QueuedGame();
		final SimpleFrame box = new SimpleFrame("Box", game.gameUI);
		final StringFrame label = label(game, box, "one");
		for (int i = 0; i < 5; i++) {
			assertEquals("one", text(game, box));
			assertEquals("one", text(game, label));
			assertEquals(IntegerJassValue.of(0), game.call("BlzFrameGetTextSizeLimit", game.handle(box)));
			assertEquals(BooleanJassValue.TRUE, game.call("BlzFrameGetEnable", game.handle(box)));
			assertEquals(IntegerJassValue.of(255), game.call("BlzFrameGetAlpha", game.handle(box)));
		}
		assertEquals(2, game.crossings, "one read for each of the two frames");
		show(label, "two");
		assertEquals("two", text(game, box), "the text of a box is its label's");
		assertEquals("two", text(game, label));
		assertEquals(4, game.crossings);
	}

	@Test
	void aScriptReadsWhatItSetBeforeTheFrameIsPlayed() throws Exception {
		final QueuedGame game = new QueuedGame();
		final SimpleFrame box = new SimpleFrame("Box", game.gameUI);
		assertEquals(IntegerJassValue.of(255), game.call("BlzFrameGetAlpha", game.handle(box)));
		game.call("BlzFrameSetTextSizeLimit", game.handle(box), IntegerJassValue.of(12));
		game.call("BlzFrameSetAlpha", game.handle(box), IntegerJassValue.of(51));
		assertEquals(1, game.crossings);
		assertEquals(IntegerJassValue.of(51), game.call("BlzFrameGetAlpha", game.handle(box)));
		assertEquals(IntegerJassValue.of(12), game.call("BlzFrameGetTextSizeLimit", game.handle(box)));
		assertEquals(2, game.crossings);
		game.call("BlzFrameSetVisible", game.handle(box), BooleanJassValue.FALSE);
		assertEquals(IntegerJassValue.of(51), game.call("BlzFrameGetAlpha", game.handle(box)));
		assertEquals(2, game.crossings, "a frame shown or hidden keeps its opacity");
	}

	@Test
	void theValueOfABarFollowsTheGameAndItsRange() throws Exception {
		final QueuedGame game = new QueuedGame();
		final ScrollBarFrame bar = TestObjects.allocate(ScrollBarFrame.class);
		TestObjects.set(bar, "maxValue", 100);
		bar.setRange(100, 40);
		assertEquals(40, value(game, bar));
		assertEquals(40, value(game, bar));
		assertEquals(1, game.crossings);
		bar.setRange(100, 60);
		assertEquals(60, value(game, bar));
		assertEquals(2, game.crossings);
	}

	@Test
	void anotherLabelIsAnotherText() throws Exception {
		final QueuedGame game = new QueuedGame();
		final SimpleFrame box = new SimpleFrame("Box", game.gameUI);
		final StringFrame first = label(game, box, "one");
		assertEquals("one", text(game, box));
		box.remove(first);
		assertEquals("", text(game, box));
		label(game, box, "two");
		assertEquals("two", text(game, box));
	}

	private static JassValue enabled(final QueuedGame game, final UIFrame frame) {
		return game.call("BlzFrameGetEnable", game.handle(frame));
	}

	@Test
	void theEnablingFollowsTheGameAndTheScript() throws Exception {
		final QueuedGame game = new QueuedGame();
		final SimpleCheckBoxFrame check = TestObjects.allocate(SimpleCheckBoxFrame.class);
		final SimpleFrame box = new SimpleFrame("Box", game.gameUI);
		check.setEnabled(true);
		assertEquals(BooleanJassValue.TRUE, enabled(game, check));
		assertEquals(BooleanJassValue.TRUE, enabled(game, box));
		check.setEnabled(false);
		assertEquals(BooleanJassValue.FALSE, enabled(game, check));
		game.call("BlzFrameSetEnable", game.handle(box), BooleanJassValue.FALSE);
		assertEquals(BooleanJassValue.FALSE, enabled(game, box));
		final int crossings = game.crossings;
		assertEquals(BooleanJassValue.FALSE, enabled(game, check));
		assertEquals(BooleanJassValue.FALSE, enabled(game, box));
		assertTrue(game.crossings <= (crossings + 1), "read again at most once after the script's change");
	}

	/** Reads, lets the game and then the script change it, reading after each. */
	private static void theEnablingIsFollowed(final QueuedGame game, final UIFrame frame, final Consumer<Boolean> byGame) {
		final String kind = frame.getClass().getSimpleName();
		assertEquals(BooleanJassValue.TRUE, enabled(game, frame), kind);
		if (byGame != null) {
			byGame.accept(false);
			assertEquals(BooleanJassValue.FALSE, enabled(game, frame), kind);
			byGame.accept(true);
			assertEquals(BooleanJassValue.TRUE, enabled(game, frame), kind);
		}
		game.call("BlzFrameSetEnable", game.handle(frame), BooleanJassValue.FALSE);
		assertEquals(BooleanJassValue.FALSE, enabled(game, frame), kind);
		game.call("BlzFrameSetEnable", game.handle(frame), BooleanJassValue.TRUE);
		game.playAll();
		assertEquals(BooleanJassValue.TRUE, enabled(game, frame), kind);
		final int crossings = game.crossings;
		assertEquals(BooleanJassValue.TRUE, enabled(game, frame), kind);
		assertEquals(crossings, game.crossings, "kept while nothing changes: " + kind);
	}

	@Test
	void theEnablingOfEachKindOfFrameIsFollowed() throws Exception {
		final QueuedGame game = new QueuedGame();
		final GlueButtonFrame button = new GlueButtonFrame("Button", null);
		theEnablingIsFollowed(game, button, button::setEnabled);
		final SimpleButtonFrame simpleButton = new SimpleButtonFrame("SimpleButton", null);
		theEnablingIsFollowed(game, simpleButton, simpleButton::setEnabled);
		final SimpleCheckBoxFrame checkBox = new SimpleCheckBoxFrame("SimpleCheckBox", null);
		theEnablingIsFollowed(game, checkBox, checkBox::setEnabled);
		final ScrollBarFrame slider = new ScrollBarFrame("Slider", null, false);
		theEnablingIsFollowed(game, slider, slider::setEnabled);
		final EditBoxFrame editBox = new EditBoxFrame("EditBox", null, 0, Color.WHITE);
		theEnablingIsFollowed(game, editBox, editBox::setEnabled);
		theEnablingIsFollowed(game, new SimpleFrame("Frame", null), null);
	}

	private static StringFrame text(final String name) {
		return new StringFrame(name, null, Color.WHITE, TextJustify.LEFT, TextJustify.TOP, new LetterFont().font(), "",
				Color.WHITE, Color.WHITE);
	}

	@Test
	void theTextOfAnEditBoxIsFollowed() throws Exception {
		final QueuedGame game = new QueuedGame();
		final EditBoxFrame box = new EditBoxFrame("EditBox", null, 0, Color.WHITE);
		assertEquals("", text(game, box));
		box.setEditTextFrame(text("EditText"));
		box.setText("one", game.gameUI, null);
		assertEquals("one", text(game, box));
		TestObjects.set(box, "gameUI", game.gameUI);
		box.keyTyped('s');
		assertEquals("ones", text(game, box), "typed by the player");
		game.call("BlzFrameSetText", game.handle(box), new StringJassValue("two"));
		assertEquals("two", text(game, box));
		final int crossings = game.crossings;
		assertEquals("two", text(game, box));
		assertEquals(crossings, game.crossings);
	}

	@Test
	void theTextOfATextAreaIsFollowed() throws Exception {
		final QueuedGame game = new QueuedGame();
		final TextAreaFrame area = new TextAreaFrame("TextArea", null, null);
		area.setLineHeight(1);
		area.setMaxLines(3);
		assertEquals("", text(game, area));
		area.setItems(List.of("a", "b"), game.gameUI, null);
		assertEquals("a|nb", text(game, area));
		area.addItem("c", game.gameUI, null);
		assertEquals("a|nb|nc", text(game, area));
		area.removeItem("b", game.gameUI, null);
		assertEquals("a|nc", text(game, area));
		area.removeItem(0, game.gameUI, null);
		assertEquals("c", text(game, area));
		area.removeAllItems();
		assertEquals("", text(game, area));
		final int crossings = game.crossings;
		assertEquals("", text(game, area));
		assertEquals(crossings, game.crossings);
	}

	/** Shows the timer window natives to the scripts of the game, on the same link as its frame natives. */
	private static CTimerDialog timerDialog(final QueuedGame game, final SimpleFrame frame, final StringFrame title) {
		game.globals.registerHandleType("timerdialog");
		final QuestNatives natives = TestObjects.allocate(QuestNatives.class);
		TestObjects.set(natives, "jassProgramVisitor", game.program);
		TestObjects.set(natives, "globals", game.globals);
		TestObjects.set(natives, "gameUI", game.gameUI);
		TestObjects.set(natives, "link", game.link);
		TestObjects.call(natives, "registerTimerDialogsAndLeaderboards", new Class<?>[0]);
		return new CTimerDialog(game.gameUI, null, frame, null, title);
	}

	@Test
	void aScriptReadsTheTimerWindowAsItSetIt() throws Exception {
		final QueuedGame game = new QueuedGame();
		final SimpleFrame window = named(game, "TimerDialog");
		final StringFrame title = text("TimerDialogTitle");
		final HandleJassValue dialog = game.handle(timerDialog(game, window, title));
		window.setVisible(false);
		assertEquals("", text(game, title));
		assertEquals(BooleanJassValue.FALSE, game.call("BlzFrameIsVisible", game.handle(window)));
		game.call("TimerDialogSetTitle", dialog, new StringJassValue("Wave 2"));
		assertEquals("Wave 2", text(game, title));
		game.call("TimerDialogDisplay", dialog, BooleanJassValue.TRUE);
		assertEquals(BooleanJassValue.TRUE, game.call("BlzFrameIsVisible", game.handle(window)));
		game.playAll();
		assertEquals("Wave 2", text(game, title));
		assertEquals(BooleanJassValue.TRUE, game.call("BlzFrameIsVisible", game.handle(window)));
	}

	private static SimpleFrame named(final QueuedGame game, final String name) {
		final SimpleFrame frame = new SimpleFrame(name, game.gameUI);
		game.gameUI.add(frame);
		TestObjects.call(game.gameUI, "registerName", new Class<?>[] { String.class, UIFrame.class }, name, frame);
		return frame;
	}
}
