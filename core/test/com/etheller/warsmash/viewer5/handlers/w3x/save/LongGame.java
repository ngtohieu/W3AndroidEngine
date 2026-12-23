package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.io.StringReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.BufferingRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * A made-up game with a map script that does over and over what the scripts of long games do, and cleans up after itself
 * as they should: what it leaves behind is held by the engine alone.
 */
final class LongGame {
	static final int STEPS_PER_MINUTE = 20 * 60;

	final OldSaveWorld world;
	final CSimulation game;
	final GlobalScope scope;

	/** With the script beside this class. */
	LongGame() throws Exception {
		this(script());
	}

	static String script() throws IOException {
		return new String(Files.readAllBytes(
				Paths.get("test/com/etheller/warsmash/viewer5/handlers/w3x/save/long-game.j")), StandardCharsets.UTF_8);
	}

	LongGame(final String script) throws Exception {
		this.world = new OldSaveWorld();
		this.game = this.world.game;
		drawNothing();
		TestObjects.set(this.world.viewer, "gameData", this.game.getGameData());
		final GameUI texts = TestObjects.allocate(GameUI.class);
		TestObjects.set(texts, "mapStrings", WTS.DO_NOTHING);
		TestObjects.set(this.world.viewer, "gameUI", texts);
		TestObjects.set(this.world.viewer, "dataSource",
				Proxy.newProxyInstance(LongGame.class.getClassLoader(), new Class<?>[] { DataSource.class },
						(proxy, method, args) -> method.getReturnType() == boolean.class ? (Object) true
								: method.getReturnType() == DataSource.class ? proxy : null));
		TestObjects.set(this.world.viewer, "scriptUiState", new ScriptUiState());
		TestObjects.set(this.world.viewer, "mapConfig", new War3MapConfig(16));
		final Map<String, Object> sounds = new ConcurrentHashMap<>();
		sounds.put("own.wav", TestObjects.allocate(UnitSound.ScriptFile.class));
		TestObjects.set(this.world.viewer, "scriptSoundFiles", sounds);
		TestObjects.set(this.world.viewer, "killedSounds", new ArrayList<>());
		final JassProgram program = new JassProgram();
		final CommonEnvironment environment = environment(program);
		final Method natives = CommonEnvironment.class.getDeclaredMethod("registerNatives", int.class);
		natives.setAccessible(true);
		for (int part = 0; part < 12; part++) {
			natives.invoke(environment, part);
		}
		new SmashJassParser(new StringReader(script)).scanAndParse("long.j", program);
		program.initialize();
		this.scope = program.getGlobalScope();
		this.game.setGlobalScope(this.scope);
		this.scope.queueThread(
				this.scope.createThread("main", Collections.emptyList(), TriggerExecutionScope.EMPTY));
		this.game.startScriptOnFirstStep();
	}

	void playMinutes(final int minutes) {
		for (int i = 0; i < minutes; i++) {
			this.world.step(STEPS_PER_MINUTE);
			drawn();
		}
	}

	/** The render thread got through all the simulation asked of it. */
	private void drawn() {
		final LocalUiLink link = this.world.viewer.localUiLink();
		((Collection<?>) TestObjects.get(link, "waiting")).clear();
		((Collection<?>) TestObjects.get(link.commands(), "waiting")).clear();
	}

	ReachableObjects reachable() {
		return new ReachableObjects(this.game, this.scope, this.world.viewer);
	}

	int global(final String name) {
		return this.scope.getAssignableGlobal(name).getValue()
				.visit(com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor.getInstance());
	}

	private CommonEnvironment environment(final JassProgram program) throws ReflectiveOperationException {
		final Constructor<CommonEnvironment> constructor = CommonEnvironment.class.getDeclaredConstructor(
				JassProgram.class, DataSource.class, Viewport.class, Scene.class, War3MapViewer.class,
				WarsmashUI.class, String[].class);
		constructor.setAccessible(true);
		return constructor.newInstance(program, null, null,
				TestObjects.allocate(Class.forName("com.etheller.warsmash.viewer5.WorldScene")), this.world.viewer,
				OldSaveWorld.proxy(WarsmashUI.class), new String[0]);
	}

	/** What the simulation asks of the render side goes the way it goes in the game; nothing is drawn at its end. */
	private void sendToRenderSide(final RenderEventSink sink) {
		final SimulationRenderController before = (SimulationRenderController) TestObjects.get(this.game,
				"simulationRenderController");
		final BufferingRenderController.WorldFactory factory = (BufferingRenderController.WorldFactory) Proxy
				.newProxyInstance(LongGame.class.getClassLoader(),
						new Class<?>[] { BufferingRenderController.WorldFactory.class }, (proxy, method, args) -> {
							switch (method.getName()) {
							case "createUnit":
								return before.createUnit((CSimulation) args[0], (War3ID) args[1], (Integer) args[2],
										(Float) args[3], (Float) args[4], (Float) args[5]);
							case "createItem":
								return before.createItem((CSimulation) args[0], (War3ID) args[1], (Float) args[2],
										(Float) args[3]);
							case "createDestructable":
								return this.world.plant((Float) args[1], (Float) args[2]);
							default:
								return method.getReturnType() == int.class ? (Object) 0
										: method.getReturnType() == boolean.class ? (Object) false : null;
							}
						});
		TestObjects.set(this.game, "simulationRenderController", new BufferingRenderController(sink, factory));
	}

	/** The script's work for the render side goes away unseen, as when the render thread has done it. */
	private void drawNothing() throws ReflectiveOperationException {
		final RenderEventSink sink = new RenderEventSink() {
			private final RenderEvent event = new RenderEvent();

			@Override
			public RenderEvent begin(final int code) {
				return this.event;
			}

			@Override
			public void emit(final RenderEvent sent) {
			}
		};
		final LocalUiLink link = LocalUiLink.queued(sink, new LocalUiLink.RenderCaller() {
			@Override
			public <T> T call(final String why, final java.util.function.Supplier<T> call) {
				return null;
			}
		}, this.game::getGameTurnTick);
		final Object thread = TestObjects
				.allocate(Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.MapViewerSimThread"));
		sendToRenderSide(sink);
		TestObjects.set(thread, "localUi", link);
		TestObjects.set(this.world.viewer, "simThread", thread);
	}
}
