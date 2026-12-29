package com.etheller.warsmash.viewer5.handlers.w3x;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.BooleanSupplier;

import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.PlayedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.AssetReadiness;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.BufferedAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.BufferingRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.FrameEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameRing;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadRunner;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * A small game run by the viewer's own loops, with the simulation thread's queue, frames and clock, and with a stand-in
 * for the models and sounds that notes what it is asked for. It starts at step 300. Only one with a simulation thread
 * may be open at a time.
 */
final class SkippingGame {
	final CSimulation game;
	final War3MapViewer viewer;
	/** What the picture was asked to show, in order. */
	final List<String> calls = new ArrayList<>();
	/** What is shown until something ends it, in the order it was made. */
	final List<String> lasting = new ArrayList<>();
	/** The last animation call of each widget. */
	final Map<Integer, String> animations = new TreeMap<>();
	/** Nothing is noted: for a look at what the game itself costs. */
	boolean silent;
	private final MapViewerSimThread thread;
	private PresentationClock clock;

	SkippingGame(final SimThreadMode mode) throws Exception {
		final PlayedGame played = new PlayedGame();
		this.game = played.game();
		this.viewer = played.viewer();
		final SimulationRenderController maker = played.maker();
		played.play();
		final SimulationRenderController shown = picture();
		TestObjects.set(this.viewer, "scriptDialogPause", (BooleanSupplier) () -> false);
		TestObjects.set(this.viewer, "fastForwardTarget", -1);
		TestObjects.set(this.viewer, "pendingSaves", new ConcurrentLinkedQueue<>());
		TestObjects.set(this.viewer, "skipTick", -1);
		TestObjects.set(this.viewer, "skippedMoments", new SkippedMoments());
		TestObjects.set(this.viewer, "textTags", new ArrayList<>());
		TestObjects.set(this.viewer, "projectiles", new ArrayList<>());
		TestObjects.set(this.viewer, "gameTurnManager", GameTurnManager.LOCAL);
		if (!mode.usesFrames()) {
			this.thread = null;
			TestObjects.set(this.game, "simulationRenderController", both(maker, shown));
		}
		else {
			SimThreadMode.set(mode);
			try {
				this.thread = new MapViewerSimThread(this.viewer, TestObjects.allocate(War3MapRenderController.class));
			}
			finally {
				SimThreadMode.set(SimThreadMode.OFF);
			}
			TestObjects.set(this.viewer, "itemToRenderPeer", new HashMap<>());
			final MapViewerTypePrewarm prewarm = TestObjects.allocate(MapViewerTypePrewarm.class);
			TestObjects.set(prewarm, "feed", new AssetReadiness());
			TestObjects.set(this.viewer, "typePrewarm", prewarm);
			TestObjects.set(this.viewer, "simThread", this.thread);
			final FrameEventSink sink = (FrameEventSink) TestObjects.get(this.thread, "sink");
			final BufferingRenderController buffering = new BufferingRenderController(sink, factory(maker, sink));
			TestObjects.set(this.thread, "buffering", buffering);
			final RenderEventPlayer player = new RenderEventPlayer(shown, resolver(buffering), null, null);
			player.setAnimationPlayer(new BufferedAnimationListener.Player(new BufferedAnimationListener.Player.Lookup() {
				@Override
				public CUnitAnimationListener listener(final int handle) {
					return animated(handle);
				}

				@Override
				public CWidget widget(final int handle) {
					return SkippingGame.this.widgets.get(handle);
				}
			}));
			TestObjects.set(this.thread, "player", player);
			this.thread.attach(this.game);
			writer().setStepHook(null);
			this.clock = (PresentationClock) TestObjects.get(this.thread, "clock");
			TestObjects.set(this.game, "simulationRenderController", buffering);
			for (final CUnit unit : this.game.getUnits()) {
				unit.setUnitAnimationListener(new BufferedAnimationListener(sink, unit.getHandleId()));
				this.widgets.put(unit.getHandleId(), unit);
			}
			for (final CItem item : this.game.getItems()) {
				this.widgets.put(item.getHandleId(), item);
			}
		}
		final NoRenderController controller = new NoRenderController(
				(SimulationRenderController) TestObjects.get(this.game, "simulationRenderController"));
		controller.setPresenting(true);
		this.viewer.renderController = controller;
		TestObjects.set(this.game, "simulationRenderController", controller);
		if (this.thread != null) {
			this.thread.beforeFrame();
			this.thread.advancePresentation(0, 1f, false);
		}
	}

	private SimFrameWriter writer() {
		return (SimFrameWriter) TestObjects.get(this.thread, "writer");
	}

	SimFrameRing ring() {
		return (SimFrameRing) TestObjects.get(this.thread, "ring");
	}

	/** One step as a drawn frame makes it, with the frame's look at the clock. */
	void drawnStep() {
		if (this.thread == null) {
			this.viewer.playStep();
			return;
		}
		if (this.thread.isThreaded()) {
			this.thread.runGrantedSteps(1);
		}
		else {
			this.viewer.playStep();
		}
		this.thread.advancePresentation(0.05f, 1f, false);
	}

	/** Skips to the step in frames of the given length, which the interface would be updated between. */
	int skipTo(final int tick, final long frameNanos) {
		final boolean[] reached = new boolean[1];
		MapViewerUpdate.fastForwardTo(this.viewer, tick, (steps, nanos) -> reached[0] = true);
		int frames = 0;
		while (!reached[0]) {
			this.viewer.beginFastForwardFrame();
			try {
				final long now = System.nanoTime();
				MapViewerUpdate.fastForwardFrame(this.viewer, now, now + frameNanos);
			}
			finally {
				this.viewer.endFastForwardFrame();
			}
			frames++;
		}
		return frames;
	}

	/** The game may be read until {@link #release}: no thread makes a step meanwhile. */
	void hold() {
		if (this.viewer.isSimulationThreaded()) {
			this.thread.hold();
		}
	}

	void release() {
		if (this.viewer.isSimulationThreaded()) {
			this.thread.release();
		}
	}

	/** Does something to the game on the thread that makes its steps. */
	void onGame(final Runnable action) {
		if (this.thread == null) {
			action.run();
		}
		else {
			((SimThreadRunner) TestObjects.get(this.thread, "thread")).run(action);
		}
	}

	void close() {
		if (this.thread != null) {
			this.thread.shutdown();
			// the next test may play its game on another thread
			SimThreadGuard.reset();
		}
	}

	/** The frame the picture is made from, as the clock shows it. */
	SimFrame shownFrame() {
		return this.clock.frameBefore();
	}

	/** What is on the screen besides the units themselves; missiles in the air by their target and present place. */
	List<String> shown() {
		final List<String> all = new ArrayList<>(this.lasting);
		for (final Map.Entry<CProjectile, String> missile : this.missiles.entrySet()) {
			if (!missile.getKey().isDone()) {
				all.add(missile.getValue() + " at " + missile.getKey().getX() + " " + missile.getKey().getY());
			}
		}
		return all;
	}

	private final Map<CProjectile, String> missiles = new LinkedHashMap<>();
	private final Map<Integer, CWidget> widgets = new ConcurrentHashMap<>();

	private static String name(final Object argument) {
		if (argument instanceof CWidget) {
			return "#" + ((CWidget) argument).getHandleId();
		}
		if ((argument instanceof CSimulation) || (argument instanceof CProjectile)) {
			return argument.getClass().getSimpleName();
		}
		if ((argument == null) || (argument instanceof Number) || (argument instanceof String)
				|| (argument instanceof War3ID) || (argument instanceof Enum) || (argument instanceof Boolean)) {
			return String.valueOf(argument);
		}
		return argument.getClass().getSimpleName();
	}

	/** Notes every call; what stays until it is ended is listed as long. */
	private SimulationRenderController picture() {
		return (SimulationRenderController) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
					final StringBuilder call = new StringBuilder(method.getName());
					for (final Object argument : args) {
						call.append(' ').append(name(argument));
					}
					this.calls.add(call.toString());
					if ("spawnProjectileArt".equals(method.getName())) {
						this.missiles.put((CProjectile) args[0], call.toString());
					}
					final Class<?> type = method.getReturnType();
					if (!SimulationRenderComponent.class.isAssignableFrom(type)) {
						return null;
					}
					final String entry = call.toString();
					this.lasting.add(entry);
					return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { type },
							(component, called, values) -> {
								if ("remove".equals(called.getName())) {
									this.lasting.remove(entry);
								}
								else if ("hashCode".equals(called.getName())) {
									return System.identityHashCode(component);
								}
								else if ("equals".equals(called.getName())) {
									return component == values[0];
								}
								return called.getReturnType() == boolean.class ? (Object) false : null;
							});
				});
	}

	/** Without frames the one controller makes the objects and shows them. */
	private static SimulationRenderController both(final SimulationRenderController maker,
			final SimulationRenderController shown) {
		return (SimulationRenderController) Proxy.newProxyInstance(SkippingGame.class.getClassLoader(),
				new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
					final Object result = method.invoke(shown, args);
					return method.getName().equals("createUnit") || method.getName().equals("createItem")
							? method.invoke(maker, args) : result;
				});
	}

	private BufferingRenderController.WorldFactory factory(final SimulationRenderController maker,
			final FrameEventSink sink) {
		return new BufferingRenderController.WorldFactory() {
			@Override
			public CUnit createUnit(final CSimulation simulation, final War3ID typeId, final int playerIndex,
					final float x, final float y, final float facing) {
				final CUnit unit = maker.createUnit(simulation, typeId, playerIndex, x, y, facing);
				unit.setUnitAnimationListener(new BufferedAnimationListener(sink, unit.getHandleId()));
				SkippingGame.this.widgets.put(unit.getHandleId(), unit);
				return unit;
			}

			@Override
			public CItem createItem(final CSimulation simulation, final War3ID typeId, final float x, final float y) {
				final CItem item = maker.createItem(simulation, typeId, x, y);
				SkippingGame.this.widgets.put(item.getHandleId(), item);
				return item;
			}

			@Override
			public CDestructable createDestructable(final War3ID typeId, final float x, final float y,
					final float facing, final float scale, final int variation) {
				throw new UnsupportedOperationException();
			}

			@Override
			public CDestructable createDestructableZ(final War3ID typeId, final float x, final float y, final float z,
					final float facing, final float scale, final int variation) {
				throw new UnsupportedOperationException();
			}
		};
	}

	private RenderEventPlayer.Resolver resolver(final BufferingRenderController buffering) {
		return new RenderEventPlayer.Resolver() {
			@Override
			public CUnit unit(final int handle) {
				return (CUnit) widget(handle);
			}

			@Override
			public CItem item(final int handle) {
				return (CItem) widget(handle);
			}

			@Override
			public CDestructable destructable(final int handle) {
				return (CDestructable) widget(handle);
			}

			@Override
			public CWidget widget(final int handle) {
				return SkippingGame.this.widgets.get(handle);
			}

			@Override
			public CProjectile projectile(final int id) {
				return buffering.projectile(id);
			}
		};
	}

	private CUnitAnimationListener animated(final int handle) {
		return (CUnitAnimationListener) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CUnitAnimationListener.class }, (proxy, method, args) -> {
					if (this.silent) {
						return method.getReturnType() == boolean.class ? (Object) false : null;
					}
					this.animations.put(handle, method.getName() + Arrays.deepToString(args));
					return method.getReturnType() == boolean.class ? (Object) false : null;
				});
	}
}
