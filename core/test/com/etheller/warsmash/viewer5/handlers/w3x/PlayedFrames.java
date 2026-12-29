package com.etheller.warsmash.viewer5.handlers.w3x;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.BuffUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.ItemUI;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.UnitIconUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.BufferedAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.BufferingRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThread;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadGuard;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * The frames of a viewer without a screen: the viewer's own loops make the steps, on the render thread or on the
 * simulation's own, and its frame and interface writers read the game as they do for a player who selects units.
 */
public final class PlayedFrames {
	private final War3MapViewer viewer;
	private final MapViewerSimThread thread;
	private final UiFrameSource panels;
	private final Graphics graphicsBefore = Gdx.graphics;
	private float delta;
	private int frames;

	/**
	 * @param viewer a viewer made without its constructor
	 * @param mode   where the steps are made
	 * @param real   makes the units, items and destructables, and draws nothing
	 */
	public PlayedFrames(final War3MapViewer viewer, final SimThreadMode mode, final SimulationRenderController real) {
		this.viewer = viewer;
		TestObjects.set(viewer, "pendingSaves", new ConcurrentLinkedQueue<>());
		TestObjects.set(viewer, "scriptDialogPause", (BooleanSupplier) () -> false);
		TestObjects.set(viewer, "typePrewarm", new MapViewerTypePrewarm());
		TestObjects.set(viewer, "timeScale", 1f);
		TestObjects.set(viewer, "gameEndScreen", (Runnable) () -> {
		});
		TestObjects.set(viewer, "itemToRenderPeer", new HashMap<>());
		viewer.fastForwardTarget = -1;
		TestObjects.set(viewer, "skipTick", -1);
		TestObjects.set(viewer, "skippedMoments", new SkippedMoments());
		TestObjects.set(viewer, "textTags", new ArrayList<>());
		TestObjects.set(viewer, "projectiles", new ArrayList<>());
		this.panels = new UiFrameSource(new UiFrameWriter(pictures(), new FrameTemplateEnvironment(), null, null, 0));
		this.panels.writer().setItemPickup(true);
		TestObjects.set(viewer, "uiFrameSource", this.panels);
		if (mode.usesFrames()) {
			SimThreadMode.set(mode);
			try {
				this.thread = new MapViewerSimThread(viewer, null);
			}
			finally {
				SimThreadMode.set(null);
			}
			final RenderEventSink sink = (RenderEventSink) TestObjects.get(this.thread, "sink");
			TestObjects.set(this.thread, "buffering", new BufferingRenderController(sink, factory(sink, real)));
			TestObjects.set(TestObjects.get(this.thread, "player"), "target", real);
			TestObjects.set(viewer, "simThread", this.thread);
			viewer.renderController = new NoRenderController(this.thread.controller());
		}
		else {
			this.thread = null;
			viewer.renderController = new NoRenderController(real);
		}
		viewer.renderController.setPresenting(true);
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(PlayedFrames.class.getClassLoader(),
				new Class<?>[] { Graphics.class }, (proxy, method, args) -> {
					if (method.getName().equals("getRawDeltaTime")) {
						return this.delta;
					}
					if (method.getName().equals("getWidth") || method.getName().equals("getHeight")) {
						return 1280 + this.frames;
					}
					throw new UnsupportedOperationException(method.getName());
				});
	}

	private static BufferingRenderController.WorldFactory factory(final RenderEventSink sink,
			final SimulationRenderController real) {
		return new BufferingRenderController.WorldFactory() {
			@Override
			public CUnit createUnit(final CSimulation simulation, final War3ID typeId, final int playerIndex,
					final float x, final float y, final float facing) {
				final CUnit unit = real.createUnit(simulation, typeId, playerIndex, x, y, facing);
				unit.setUnitAnimationListener(new BufferedAnimationListener(sink, unit.getHandleId()));
				return unit;
			}

			@Override
			public CItem createItem(final CSimulation simulation, final War3ID typeId, final float x, final float y) {
				return real.createItem(simulation, typeId, x, y);
			}

			@Override
			public CDestructable createDestructable(final War3ID typeId, final float x, final float y,
					final float facing, final float scale, final int variation) {
				return real.createDestructable(typeId, x, y, facing, scale, variation);
			}

			@Override
			public CDestructable createDestructableZ(final War3ID typeId, final float x, final float y, final float z,
					final float facing, final float scale, final int variation) {
				return real.createDestructableZ(typeId, x, y, z, facing, scale, variation);
			}
		};
	}

	/** What the simulation tells the render side goes here. */
	public SimulationRenderController controller() {
		return this.viewer.renderController;
	}

	/** Once the simulation is made and the viewer's. */
	public void start(final GameTurnManager turns) {
		this.viewer.gameTurnManager = turns;
		if (this.thread != null) {
			this.thread.attach(this.viewer.simulation);
		}
	}

	/** A frame that took the time; the player selects other units every few of them. */
	public void frame(final float seconds) {
		this.delta = seconds;
		if ((this.frames++ % 3) == 0) {
			this.viewer.whileSimulationHeld(this::selectNext);
		}
		if (this.viewer.fastForwardTarget >= 0) {
			MapViewerUpdate.fastForwardSteps(this.viewer);
			return;
		}
		if (this.viewer.isSimulationThreaded()) {
			this.viewer.beginSimulationFrame();
			this.viewer.updateTime += seconds;
			final int due = (int) (this.viewer.updateTime / WarsmashConstants.SIMULATION_STEP_TIME);
			this.viewer.updateTime -= due * WarsmashConstants.SIMULATION_STEP_TIME;
			this.thread.grantSteps(due, 1);
			this.thread.advancePresentation(seconds, 1, false);
			this.thread.afterFrame();
			return;
		}
		MapViewerUpdate.stepSimulationWithoutRender(this.viewer);
		if (this.thread == null) {
			this.panels.refresh(this.viewer.simulation, false);
		}
	}

	/**
	 * Waits until the steps the frames so far called for are made, or cannot be made now. A thread that gets no time
	 * of a busy machine makes none of them while the frames go on, and their count would say nothing.
	 */
	public void finishSteps() {
		if (this.viewer.isSimulationThreaded()) {
			((SimThread) TestObjects.get(this.thread, "free")).awaitGranted();
		}
	}

	private void selectNext() {
		final List<CUnit> units = this.viewer.simulation.getUnits();
		if (units.isEmpty()) {
			return;
		}
		final long[] keys = new long[1 + (this.frames % 4)];
		for (int i = 0; i < keys.length; i++) {
			final CUnit unit = units.get((this.frames + i) % units.size());
			keys[i] = UiFrameWriter.unitKey(unit.getHandleId(), unit.getCreationSerial());
		}
		this.panels.writer().setSelection(keys, keys.length, 0);
		this.panels.writer().setHoveredUnit(keys[0]);
		this.panels.inputsChanged();
	}

	/** Plays to the step as a replay skips ahead. */
	public void skipTo(final int tick) {
		MapViewerUpdate.fastForwardTo(this.viewer, tick, null);
	}

	public long interfaceWrites() {
		return this.panels.writer().getSteps();
	}

	public void close() {
		Gdx.graphics = this.graphicsBefore;
		if (this.thread != null) {
			this.thread.shutdown();
			// the next test may play its game on another thread
			SimThreadGuard.reset();
			TestObjects.set(this.viewer, "simThread", null);
		}
	}

	/** Every ability, unit, item and upgrade has the same picture. */
	public static AbilityDataUI pictures() {
		final IconTexture none = TestObjects.allocate(IconTexture.class);
		final IconUI icon = new IconUI(none, none, 0, 0, "", "", 'A');
		final AbilityDataUI pictures = TestObjects.allocate(AbilityDataUI.class);
		final List<IconUI> icons = new ArrayList<>(Collections.nCopies(4, icon));
		final AbilityUI ability = TestObjects.allocate(AbilityUI.class);
		TestObjects.set(ability, "learnIconUI", icon);
		TestObjects.set(ability, "onIconUIs", icons);
		TestObjects.set(ability, "offIconUIs", icons);
		TestObjects.set(ability, "hasButtonPosition", true);
		final BuffUI buff = new BuffUI(icon, null, null, null, null, null, null, null);
		TestObjects.set(pictures, "rawcodeToUI", always(ability));
		TestObjects.set(pictures, "rawcodeToBuffUI", always(buff));
		TestObjects.set(pictures, "rawcodeToUnitUI", always(new UnitIconUI(none, none, 0, 0, "", "", 'A', "", "")));
		TestObjects.set(pictures, "rawcodeToItemUI", always(new ItemUI(icon, "", "", "")));
		TestObjects.set(pictures, "rawcodeToUpgradeUI", always(icons));
		TestObjects.set(pictures, "buttonToRenderPeer", new HashMap<>());
		for (final String name : new String[] { "move", "stop", "holdPos", "patrol", "attack", "attackGround",
				"buildHuman", "buildOrc", "buildNightElf", "buildUndead", "buildNeutral", "buildNaga", "cancel",
				"cancelBuild", "cancelTrain", "rally", "selectSkill", "neutralInteract" }) {
			TestObjects.set(pictures, name + "UI", icon);
		}
		return pictures;
	}

	private static <T> Map<War3ID, T> always(final T value) {
		return new HashMap<War3ID, T>() {
			@Override
			public T get(final Object key) {
				return value;
			}
		};
	}
}
