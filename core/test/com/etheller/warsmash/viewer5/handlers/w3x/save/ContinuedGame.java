package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.zip.CRC32;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.AllocatedHandle;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.CodeJassValue;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.parsers.jass.Jass2;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.lua.JassToLuaTranspiler;
import com.etheller.warsmash.parsers.lua.LuaContinuation;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;
import com.etheller.warsmash.parsers.lua.LuaMapScript;
import com.etheller.warsmash.testing.ScreenlessGameUI;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListenerDelaying;
import com.etheller.warsmash.viewer5.handlers.w3x.PlayedFrames;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.TextTag;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.lightning.LightningEffectModel;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderSpellEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUbersplat;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CTrackable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandHost;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.sound.SimSound;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentUbersplat;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * A small game of made-up data that can be saved at any step and goes on in another copy of itself, as a loaded game
 * does. What it is about is its {@link Story}; {@link ContinuedGameTest} compares the two.
 */
final class ContinuedGame {
	/** The data, the scripts and the orders of a game. Orders name units by their handles or by type: a loaded game has other objects. */
	static class Story {
		String units() {
			return "";
		}

		String items() {
			return "";
		}

		String destructables() {
			return "";
		}

		String abilities() {
			return "";
		}

		String upgrades() {
			return "";
		}

		/** What the simulation asks the picture for. */
		void shown(final String method, final Object[] args) {
		}

		String misc() {
			return "";
		}

		OldSaveWorld.Ground ground() {
			return OldSaveWorld.FLAT;
		}

		/** The map's script; its main runs in the first step. */
		String script() {
			return "";
		}

		/** The interface files of the map, by path; null for a map that makes no frames. */
		Map<String, String> interfaceFiles() {
			return null;
		}

		/** Whether its spells are those the engine describes in its assets; reading them takes longer than all else. */
		boolean needsDescribedSpells() {
			return false;
		}

		/** The folder the assets of the engine are read from. */
		String assets() {
			return needsDescribedSpells() ? "assets" : "none";
		}

		/** The script of the computer player, or null for none. */
		String computerScript() {
			return null;
		}

		/** Whether there is an interface dialogs and boards stand on; with one, what a script draws is made later. */
		boolean hasScreen() {
			return false;
		}

		/** Whether what a script sends to the interface happens there at once; else it is only told. */
		boolean showsAtOnce() {
			return false;
		}

		/** Whether the script is written out as Lua and played as a map's Lua script. */
		boolean inLua() {
			return false;
		}

		/** Whether the game is saved as before the saved games had a list of the frame registrations. */
		boolean savesNoFrameRegistrations() {
			return false;
		}

		/** The map's script when it was written in Lua, or null; {@link #script()} then only declares what it calls. */
		String lua() {
			return null;
		}

		/** Whether its scripts send data, which goes through the interface's listener as in a game that is shown. */
		boolean sendsData() {
			return false;
		}

		/** What is shown for an effect its scripts make, or null: this program has no models. */
		RenderSpellEffect effect(final float x, final float y, final float yaw) {
			return null;
		}

		/** What the map itself places, there before a save is read as well. */
		void placed(final ContinuedGame game) {
		}

		/** What happens before the step with that number, of the game that ran on and of the loaded one. */
		void before(final int step, final ContinuedGame game) {
		}

		/** A player's click on the button of a dialog, which stands on the render side. */
		void clicked(final ContinuedGame game, final int player) {
		}

		/** What happens while a script says something: inside the event it tells of. */
		void whileSaid(final String what, final ContinuedGame game) {
		}
	}

	/** Every event of the units of the first two players and of the creeps, and what a story's own script says. */
	static final String SCRIPT = String.join("\n", "type agent extends handle",
			"type trigger extends agent", "type widget extends agent", "type unit extends widget",
			"type item extends widget", "type player extends agent", "type timer extends agent",
			"type eventid extends handle", "type playerunitevent extends eventid", "type boolexpr extends agent",
			"type event extends agent", "type triggeraction extends handle",
			"native Say takes string what returns nothing", "native CreateTrigger takes nothing returns trigger",
			"native Player takes integer number returns player",
			"native ConvertPlayerUnitEvent takes integer i returns playerunitevent",
			"native TriggerRegisterPlayerUnitEvent takes trigger t, player p, playerunitevent e, boolexpr f returns event",
			"native TriggerAddAction takes trigger t, code c returns triggeraction",
			"native GetHandleId takes handle h returns integer", "native GetTriggerEventId takes nothing returns eventid",
			"native GetTriggerUnit takes nothing returns unit", "native I2S takes integer i returns string",
			"native R2S takes real r returns string", "native GetIssuedOrderId takes nothing returns integer",
			"function SaidUnitEvent takes nothing returns nothing",
			"call Say(\"event \" + I2S(GetHandleId(GetTriggerEventId())) + \" unit \" + I2S(GetHandleId(GetTriggerUnit())) + \" order \" + I2S(GetIssuedOrderId()))",
			"endfunction", "function HearUnits takes integer first, integer last returns nothing",
			"local trigger t = CreateTrigger()", "loop", "exitwhen first > last",
			"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(first), null)",
			"call TriggerRegisterPlayerUnitEvent(t, Player(1), ConvertPlayerUnitEvent(first), null)",
			"call TriggerRegisterPlayerUnitEvent(t, Player(12), ConvertPlayerUnitEvent(first), null)",
			"set first = first + 1", "endloop", "call TriggerAddAction(t, function SaidUnitEvent)", "set t = null",
			"endfunction", "function HearAllUnits takes nothing returns nothing", "call HearUnits(18, 51)",
			"call HearUnits(269, 277)", "call HearUnits(308, 308)", "call HearUnits(315, 315)", "endfunction", "");

	private static final String MAIN = "\nfunction main takes nothing returns nothing\ncall HearAllUnits()\nendfunction\n";

	private static final int FORMAT = new SavedGame.Header().formatVersion;

	static final class Saved {
		private byte[] table;
		private byte[] frames;
		private byte[] bodies;
		private SavedScriptPositions.Table positions;
		private final List<Integer> scopeSizes = new ArrayList<>();
		private List<War3MapViewer.CreatedDestructable> destructables;
	}

	/** Has no models to show. */
	private static final class ScreenlessViewer extends SavingViewer {
		private Story story;

		@Override
		public RenderSpellEffect addSpecialEffect(final String modelName, final float x, final float y, final float yaw) {
			return this.story.effect(x, y, yaw);
		}

		@Override
		public void showTrackable(final CTrackable trackable) {
		}

		@Override
		public synchronized boolean hasSimulationUberSplat(final String name) {
			return true;
		}

		@Override
		public boolean hasLightningType(final String lightningId) {
			return "CLPB".equals(lightningId);
		}

		@Override
		public boolean hasWeatherType(final War3ID weatherId) {
			return War3ID.fromString("RAhr").equals(weatherId);
		}

		/** Without a name it has no row in the table, and so no picture. */
		@Override
		public RenderUbersplat createUbersplat(final SimulationRenderComponentUbersplat.State state) {
			state.name = null;
			return new RenderUbersplat(this, state);
		}
	}

	/** Lightnings stand in it without being placed or drawn. */
	private static final class ScreenlessScene extends WorldScene {
		private ScreenlessScene() {
			super(null, null);
		}

		@Override
		public boolean addInstance(final ModelInstance instance) {
			instance.scene = this;
			return true;
		}

		@Override
		public boolean removeInstance(final ModelInstance instance) {
			instance.scene = null;
			return true;
		}

		@Override
		public void instanceMoved(final ModelInstance instance, final float x, final float y) {
		}
	}

	private static final class FlatTerrain extends Terrain {
		private FlatTerrain() throws IOException {
			super(null, null, null, null, null, null, null, null, null);
		}

		@Override
		public float getGroundHeight(final float x, final float y) {
			return 0;
		}
	}

	/** The lightnings of a viewer without a screen: one type, "CLPB", which has no picture. */
	private void showLightnings() {
		final LightningEffectModel model = TestObjects.allocate(LightningEffectModel.class);
		TestObjects.set(model, "viewer", this.viewer);
		TestObjects.set(model, "color", new float[] { 0.5f, 1, 1, 1 });
		TestObjects.set(model, "textureLoaded", true);
		TestObjects.set(model, "ok", true);
		TestObjects.set(this.viewer, "textureMappers", new HashMap<>());
		TestObjects.set(this.viewer, "terrain", TestObjects.allocate(FlatTerrain.class));
		TestObjects.set(this.viewer, "destructableToRenderPeer", new java.util.HashMap<>());
		TestObjects.set(this.viewer, "lightnings", new ArrayList<>());
		TestObjects.set(this.viewer, "lightningTypeToModel", Collections.singletonMap("CLPB", model));
	}

	final CSimulation game;
	/** What the scripts said, each with its step. */
	final List<String> said = new ArrayList<>();
	/** What was sent to the interface, as far as it can be told in words. */
	final List<String> shown = new ArrayList<>();
	/** The program of the map's script. */
	JassProgram program;
	private final Story story;
	final War3MapViewer viewer = TestObjects.allocate(ScreenlessViewer.class);
	private final List<JassAIEnvironment> ai = new ArrayList<>();
	private final List<CTimerDialog> timerDialogs = new ArrayList<>();
	private final List<CScriptDialog> scriptDialogs = new ArrayList<>();
	private final Map<CDestructable, War3MapViewer.CreatedDestructable> createdDestructables = new LinkedHashMap<>();
	/** By the handle ids the save has for them: those the map placed, and those made again for a load. */
	private final Map<Integer, CDestructable> placedDestructables = new LinkedHashMap<>();
	private boolean started;
	private final ScreenlessGameUI screen;
	/** What only this program has, as a camera's place; another in every game. */
	float localValue;
	/** The orders of the step to come, given when its story is told: a player's commands come between two steps. */
	private final List<Runnable> orders = new ArrayList<>();
	private final CPlayerUnitOrderListener[] players = new CPlayerUnitOrderListener[OldSaveWorld.PLAYERS];
	PlayedFrames frames;
	/** Hears what the scripts say, at once. */
	Consumer<String> listener;
	/** Of a story that sends data: what the listener of the interface holds until the end of the step. */
	private CPlayerUnitOrderListenerDelaying delayed;
	/** Where the commands of this machine's player go. */
	CPlayerUnitOrderListener sink;
	/** Right after a step, before what the player gave in it is applied: where a recording looks at the game. */
	Runnable stepped = () -> {
	};

	ContinuedGame(final Story story) throws IOException {
		this(story, null);
	}

	/** @param shown where the steps of a game with frames are made; null for one that only makes its steps */
	ContinuedGame(final Story story, final SimThreadMode shown) throws IOException {
		this.story = story;
		final War3MapConfig config = OldSaveWorld.config();
		final CSimulation[] made = new CSimulation[1];
		SimulationRenderController renderer = renderer(made, story, this.createdDestructables);
		if (shown != null) {
			this.frames = new PlayedFrames(this.viewer, shown, renderer);
			renderer = this.frames.controller();
		}
		final Files before = Gdx.files;
		final String assets = story.assets();
		Gdx.files = (Files) Proxy.newProxyInstance(ContinuedGame.class.getClassLoader(), new Class<?>[] { Files.class },
				(proxy, method, args) -> new FileHandle(new File(assets, (String) args[0])));
		try {
			this.game = OldSaveWorld.createSimulation(config, OldSaveWorld.MISC + "\n" + story.misc(), story.units(),
					story.items(), story.destructables(), story.abilities(), story.upgrades(), renderer, story.ground());
		}
		finally {
			Gdx.files = before;
		}
		made[0] = this.game;
		TestObjects.set(this.viewer, "simulation", this.game);
		SavingViewer.holdNothing(this.viewer);
		TestObjects.set(this.viewer, "createdDestructables", this.createdDestructables);
		TestObjects.set(this.viewer, "story", story);
		TestObjects.set(this.viewer, "mapConfig", config);
		TestObjects.set(this.viewer, "scriptUiState", new ScriptUiState());
		this.screen = story.interfaceFiles() == null ? null : new ScreenlessGameUI(story.interfaceFiles());
		TestObjects.set(this.viewer, "gameUI",
				this.screen == null ? TestObjects.allocate(GameUI.class) : this.screen.gameUI);
		TestObjects.set(this.viewer, "gameData", this.game.getGameData());
		try {
			final Object scene = TestObjects.allocate(ScreenlessScene.class);
			TestObjects.set(this.viewer, "worldScene", scene);
			showLightnings();
			startScripts(scene);
		}
		catch (final ReflectiveOperationException e) {
			throw new IOException(e);
		}
		this.game.setPlayableMapArea(this.game.getEntireMapBounds());
		this.game.setPlayerCommandHost(new CPlayerCommandHost() {
			@Override
			public void clickDialogButton(final int playerIndex, final int dialogHandleId, final int buttonHandleId) {
				ContinuedGame.this.viewer.onRenderThread(() -> story.clicked(ContinuedGame.this, playerIndex));
			}

			@Override
			public void setGamePaused(final int playerIndex, final boolean paused) {
			}

			@Override
			public void minimapSignal(final int playerIndex, final float x, final float y) {
			}
		});
		story.placed(this);
		this.createdDestructables.clear();
		for (final CDestructable destructable : this.game.getDestructables()) {
			this.placedDestructables.put(destructable.getHandleId(), destructable);
		}
	}

	private static SimulationRenderController renderer(final CSimulation[] game, final Story story,
			final Map<CDestructable, War3MapViewer.CreatedDestructable> created) {
		final SimulationRenderController silent = OldSaveWorld.renderer();
		final InvocationHandler handler = (proxy, method, args) -> {
			story.shown(method.getName(), args);
			if (method.getName().equals("createDestructable")) {
				final CDestructable made = createDestructable(game[0], (War3ID) args[0], (Float) args[1],
						(Float) args[2]);
				created.put(made, created(made.getHandleId(), (War3ID) args[0], (Float) args[1], (Float) args[2]));
				return made;
			}
			if (method.getName().equals("removeDestructable")) {
				created.remove(args[0]);
			}
			if (method.getName().equals("createTextTag")) {
				return new TextTag(new Vector3(), new Vector2(), "", Color.WHITE, 100, 0, 0.024f, 0);
			}
			if (args == null) {
				return method.invoke(silent);
			}
			try {
				return method.invoke(silent, args);
			}
			catch (final InvocationTargetException e) {
				throw e.getCause();
			}
		};
		return (SimulationRenderController) Proxy.newProxyInstance(ContinuedGame.class.getClassLoader(),
				new Class<?>[] { SimulationRenderController.class }, handler);
	}

	private static CDestructable createDestructable(final CSimulation game, final War3ID type, final float x,
			final float y) {
		final CDestructable made = game.internalCreateDestructable(type, x, y,
				game.getPathingGrid().blitRemovablePathingOverlayTexture(x, y, 0, OldSaveWorld.footprint(4)), null);
		made.setUnitAnimationListener(OldSaveWorld.ANIMATIONS);
		return made;
	}

	private static War3MapViewer.CreatedDestructable created(final int handleId, final War3ID type, final float x,
			final float y) throws IOException {
		final ByteBuffer record = ByteBuffer.allocate(32);
		record.putInt(handleId).putInt(type.getValue()).putFloat(x).putFloat(y);
		return War3MapViewer.CreatedDestructable.read(new DataInputStream(new ByteArrayInputStream(record.array())));
	}

	/** Keeps the dialogs that stand on it and draws nothing. */
	private WarsmashUI screen() {
		return (WarsmashUI) Proxy.newProxyInstance(ContinuedGame.class.getClassLoader(),
				new Class<?>[] { WarsmashUI.class }, (proxy, method, args) -> {
					show(method.getName(), args);
					switch (method.getName()) {
					case "createTimerDialog":
						final CTimerDialog made = new CTimerDialog(null, (CTimer) args[0], timerDialogFrame(), null, null);
						this.timerDialogs.add(made);
						return made;
					case "removeTimerDialog":
						this.timerDialogs.remove(args[0]);
						return null;
					case "createScriptDialog":
						this.scriptDialogs.add(new CScriptDialog((GlobalScope) args[0], null, null));
						return this.scriptDialogs.get(this.scriptDialogs.size() - 1);
					case "createScriptDialogButton":
						final CScriptDialogButton button = new CScriptDialogButton(null, null, (String) args[1],
								(Character) args[2]);
						((CScriptDialog) args[0]).getButtons().add(button);
						return button;
					case "clearDialog":
						((CScriptDialog) args[0]).reset(null, null);
						return null;
					case "destroyDialog":
						((CScriptDialog) args[0]).setVisible(false);
						this.scriptDialogs.remove(args[0]);
						return null;
					default:
						return null;
					}
				});
	}

	private void show(final String what, final Object... values) {
		final StringBuilder text = new StringBuilder().append(this.game.getGameTurnTick()).append(": ").append(what);
		for (final Object value : values == null ? new Object[0] : values) {
			if ((value instanceof Number) || (value instanceof String) || (value instanceof Boolean)
					|| (value instanceof Enum)) {
				text.append(' ').append(value);
			}
		}
		this.shown.add(text.toString());
	}

	private static UIFrame timerDialogFrame() {
		return new SimpleFrame("TimerDialog", null);
	}

	private void startScripts(final Object scene) throws ReflectiveOperationException, IOException {
		TestObjects.set(this.viewer, "scriptUiState", new ScriptUiState());
		final Constructor<?> trackables = Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.MapTrackables")
				.getDeclaredConstructor();
		trackables.setAccessible(true);
		TestObjects.set(this.viewer, "trackables", trackables.newInstance());
		final JassProgram program = new JassProgram();
		this.program = program;
		final Constructor<?> environment = Class
				.forName("com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment").getDeclaredConstructors()[0];
		environment.setAccessible(true);
		final WarsmashUI ui = this.story.hasScreen() ? screen() : userInterface();
		if (this.story.hasScreen() && (this.frames == null)) {
			drawLater();
		}
		final Object natives = environment.newInstance(program, null,
				this.screen == null ? null : this.screen.viewport, scene, this.viewer, ui, null);
		final Method register = natives.getClass().getDeclaredMethod("registerNatives", int.class);
		register.setAccessible(true);
		final LocalUiLink link = ((LocalUiLink.Holder) this.viewer).localUiLink();
		for (int part = 0; part < 12; part++) {
			if (ui == null) {
				// What is removed or hidden is told to the interface; the game itself runs without one.
				TestObjects.set(natives, "meleeUI", (part != 3) && (part != 5) ? null
						: Proxy.newProxyInstance(ContinuedGame.class.getClassLoader(),
								new Class<?>[] { WarsmashUI.class }, (proxy, method, arguments) -> null));
			}
			register.invoke(natives, part);
			if ((ui == null) && (link != null)) {
				TestObjects.set(link, "ui", null);
			}
		}
		program.getJassNativeManager().createNative("Say", (arguments, globalScope, triggerScope) -> {
			final String what = arguments.get(0).visit(StringJassValueVisitor.getInstance());
			say(what);
			this.story.whileSaid(what, this);
			return null;
		});
		program.getJassNativeManager().createNative("Transform", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
			if (unit != null) {
				unit.setTypeId(this.game, new War3ID(arguments.get(1).visit(IntegerJassValueVisitor.getInstance())), false);
			}
			return null;
		});
		program.getJassNativeManager().createNative("Board", (arguments, globalScope, triggerScope) -> {
			final CUnit transport = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
			CAbilityLoad.loadUnit(this.game, transport, arguments.get(1).visit(ObjectJassValueVisitor.getInstance()),
					false);
			return null;
		});
		program.getJassNativeManager().createNative("MakeIllusion", (arguments, globalScope, triggerScope) -> {
			final CUnit unit = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
			unit.makeIllusion(this.game, 0, 2, War3ID.fromString("BIil"));
			return null;
		});
		program.getJassNativeManager().createNative("LocalValue", (arguments, globalScope, triggerScope) -> RealJassValue
				.of(this.viewer.replayedLocalValue(this.localValue += 0.5f)));
		// Dialogs without a screen to stand on and sounds without a voice.
		program.getJassNativeManager().createNative("NewDialog", (arguments, globalScope, triggerScope) -> handle(
				globalScope, "dialog", new CScriptDialog(globalScope, null, null)));
		program.getJassNativeManager().createNative("NewButton", (arguments, globalScope, triggerScope) -> handle(
				globalScope, "button", new CScriptDialogButton(null, null, "", 0)));
		program.getJassNativeManager().createNative("ClickButton", (arguments, globalScope, triggerScope) -> {
			final CScriptDialogButton button = arguments.get(1).visit(ObjectJassValueVisitor.getInstance());
			button.click(arguments.get(0).visit(ObjectJassValueVisitor.getInstance()),
					arguments.get(2).visit(ObjectJassValueVisitor.getInstance()), false);
			return null;
		});
		program.getJassNativeManager().createNative("NewSound", (arguments, globalScope, triggerScope) -> handle(
				globalScope, "sound",
				new SimSound(SimSound.Kind.FILE, "", false, false, false, 0, 0, "", null, null, 1.5f)));
		program.getJassNativeManager().createNative("PlaySound", (arguments, globalScope, triggerScope) -> {
			final SimSound sound = arguments.get(0).visit(ObjectJassValueVisitor.getInstance());
			sound.start(this.game.getGameTurnTick());
			return null;
		});
		final String own = this.story.script();
		final String script = SCRIPT + own + (own.contains("function main ") ? "" : MAIN);
		if (this.story.inLua()) {
			startLua(natives, program, script);
		}
		else {
			new SmashJassParser(new StringReader(script)).scanAndParse("war3map.j", program);
			program.initialize();
		}
		this.game.setGlobalScope(program.getGlobalScope());
		if (this.story.computerScript() != null) {
			startComputerPlayer(program);
		}
	}

	/** Calls a native the story's script declares, as that script would: with units, items, players, numbers, flags. */
	JassValue call(final String name, final Object... arguments) {
		final GlobalScope scope = this.game.getGlobalScope();
		final List<JassValue> values = new ArrayList<>();
		for (final Object argument : arguments) {
			if (argument instanceof Integer) {
				values.add(IntegerJassValue.of((Integer) argument));
			}
			else if (argument instanceof Float) {
				values.add(RealJassValue.of((Float) argument));
			}
			else if (argument instanceof Boolean) {
				values.add(BooleanJassValue.of((Boolean) argument));
			}
			else {
				values.add(new HandleJassValue((HandleJassType) scope.parseType(
						argument instanceof CUnit ? "unit" : argument instanceof CItem ? "item"
								: argument instanceof CDestructable ? "destructable" : "player"), argument));
			}
		}
		return scope.getNativeById(scope.getNativeId(name)).call(values, scope, TriggerExecutionScope.EMPTY);
	}

	private void startLua(final Object natives, final JassProgram program, final String script)
			throws ReflectiveOperationException, IOException {
		final StringBuilder declarations = new StringBuilder();
		final StringBuilder code = new StringBuilder();
		for (final String line : script.split("\n")) {
			(line.startsWith("type ") || line.startsWith("native ") ? declarations : code).append(line).append('\n');
		}
		new SmashJassParser(new StringReader(declarations.toString())).scanAndParse("common.j", program);
		program.initialize();
		final Map<String, String> files = new HashMap<>();
		files.put("common.j", declarations.toString());
		files.put("Blizzard.j", "");
		files.put("war3map.lua", this.story.lua() != null ? this.story.lua()
				: JassToLuaTranspiler.transpile(declarations.toString(), "", code.toString()));
		final DataSource map = (DataSource) Proxy.newProxyInstance(ContinuedGame.class.getClassLoader(),
				new Class<?>[] { DataSource.class },
				(proxy, method, args) -> method.getName().equals("has") ? (Object) files.containsKey(args[0])
						: new ByteArrayInputStream(files.get(args[0]).getBytes(StandardCharsets.UTF_8)));
		final Method host = Jass2.class.getDeclaredMethod("luaHost", War3MapViewer.class, CSimulation.class,
				WarsmashUI.class);
		host.setAccessible(true);
		TestObjects.set(natives, "luaScript", LuaMapScript.load(map, program.getGlobals(),
				(LuaEnvironment.Host) host.invoke(null, this.viewer, this.game, null)));
		TestObjects.set(natives, "simulation", this.game);
		TestObjects.set(this.viewer, "scriptEnvironment", natives);
	}

	/** As with a simulation thread of its own: the script gets its handles at once, and here nothing comes to be drawn. */
	private void drawLater() throws ReflectiveOperationException {
		final Field thread = War3MapViewer.class.getDeclaredField("simThread");
		final Object simThread = TestObjects.allocate(thread.getType());
		TestObjects.set(simThread, "localUi", LocalUiLink.queued(new RenderEventSink() {
			@Override
			public RenderEvent begin(final int code) {
				return new RenderEvent();
			}

			@Override
			public void emit(final RenderEvent event) {
				show("event", event.code, event.a, event.b, event.c, event.d, event.f0, event.f1, event.f2, event.f3,
						event.o0);
				if (ContinuedGame.this.story.showsAtOnce() && (event.o0 instanceof Runnable)) {
					((Runnable) event.o0).run();
				}
			}
		}, new LocalUiLink.RenderCaller() {
			@Override
			public <T> T call(final String why, final Supplier<T> call) {
				return call.get();
			}
		}, this.game::getGameTurnTick));
		thread.setAccessible(true);
		thread.set(this.viewer, simThread);
		TestObjects.set(this.viewer, "dataSource", Proxy.newProxyInstance(ContinuedGame.class.getClassLoader(),
				new Class<?>[] { DataSource.class },
				(proxy, method, args) -> method.getReturnType() == boolean.class ? (Object) true
						: method.getReturnType() == DataSource.class ? proxy : null));
		TestObjects.set(this.viewer, "weatherTypes", Collections.singletonMap(War3ID.fromString("RAhr"), null));
	}

	/** None at all for most stories, so that their scripts find nothing to ask. */
	private WarsmashUI userInterface() {
		if (!this.story.sendsData()) {
			return null;
		}
		this.delayed = new CPlayerUnitOrderListenerDelaying(
				new CPlayerCommandRecorder(this.game, 0, new CPlayerUnitOrderExecutor(this.game, 0)));
		this.sink = this.delayed;
		return (WarsmashUI) Proxy.newProxyInstance(ContinuedGame.class.getClassLoader(),
				new Class<?>[] { WarsmashUI.class },
				(proxy, method, args) -> method.getName().equals("getUnitOrderListener") ? this.sink : null);
	}

	private JassValue handle(final GlobalScope scope, final String type, final AllocatedHandle made) {
		this.game.getHandleIdAllocator().assign(made);
		return new HandleJassValue((HandleJassType) scope.parseType(type), made);
	}

	/** The object a variable of the map's script holds. */
	Object global(final String name) {
		return this.game.getGlobalScope().getGlobal(name).visit(ObjectJassValueVisitor.getInstance());
	}

	/** The number the frame in a variable of the map's script is known by. */
	int frameId(final String name) {
		return this.viewer.scriptUiState.getFrameSaver().idOf((UIFrame) global(name));
	}

	private void startComputerPlayer(final JassProgram mapProgram)
			throws ReflectiveOperationException, IOException {
		final JassProgram program = new JassProgram();
		program.inheritFrom(mapProgram);
		final JassAIEnvironment environment = new JassAIEnvironment(program, null, null, null, this.game, 1, null);
		final Method shared = Class.forName("com.etheller.warsmash.parsers.jass.AINatives")
				.getDeclaredMethod("registerSharedCommonAIFunctions", JassProgram.class, War3MapViewer.class,
						WarsmashUI.class, CSimulation.class);
		shared.setAccessible(true);
		shared.invoke(null, program, this.viewer, null, this.game);
		new SmashJassParser(new StringReader(this.story.computerScript())).scanAndParse("own.ai", program);
		program.initialize();
		this.game.getPlayer(1).setAiScript(environment);
		this.ai.add(environment);
	}

	private void say(final String what) {
		this.said.add(this.game.getGameTurnTick() + ": " + what);
		if (this.listener != null) {
			this.listener.accept(what);
		}
	}

	/** Queues the scripts' first threads, as the start of a game does. */
	void start() {
		if (!this.started) {
			this.started = true;
			if (this.story.inLua()) {
				((Jass2.CommonEnvironment) this.viewer.getScriptEnvironment()).main();
				return;
			}
			for (final GlobalScope scope : scopes()) {
				final JassThread main = scope.createThread("main", Collections.emptyList(), TriggerExecutionScope.EMPTY);
				if (scope == this.game.getGlobalScope()) {
					main.setSleepEndsThread(true);
				}
				scope.queueThread(main);
			}
			this.game.startScriptOnFirstStep();
		}
	}

	/** A game a save was read into, which has begun already. */
	void goesOn() {
		this.started = true;
	}

	/** Runs to the end of the step with that number. */
	void playTo(final int step) {
		start();
		while (this.game.getGameTurnTick() < step) {
			tellStory();
			for (final Runnable order : this.orders) {
				order.run();
			}
			this.game.update();
			this.stepped.run();
			if (this.delayed != null) {
				this.delayed.publishDelayedActions();
			}
		}
	}

	/** What the map does before the next step; the orders of the players wait. */
	void tellStory() {
		this.orders.clear();
		this.story.before(this.game.getGameTurnTick(), this);
	}

	/** Frees what neither the script nor the game holds any more, as may happen at any time. */
	void collectGarbage() {
		SavedGame.luaEnvironmentOf(this.viewer).getLuaState().collectGarbage();
		System.gc();
	}

	War3MapViewer viewer() {
		return this.viewer;
	}

	private List<GlobalScope> scopes() {
		final List<GlobalScope> scopes = new ArrayList<>();
		scopes.add(this.game.getGlobalScope());
		for (final JassAIEnvironment environment : this.ai) {
			scopes.add(environment.getGlobalScope());
		}
		return scopes;
	}

	private SavedGameRules rules() {
		return new SavedGameRules(this.viewer, scopes(), this.ai);
	}

	/** Takes the game apart as {@link SavedGame#save} does. */
	Saved save() throws IOException {
		final Object root = OldSaveWorld.allocate("Root");
		TestObjects.set(root, "simulation", this.game);
		TestObjects.set(root, "aiEnvironments", this.ai);
		final List<Object> scopes = new ArrayList<>();
		final Saved saved = new Saved();
		for (final GlobalScope scope : scopes()) {
			scopes.add(SavedGame.ScopeThreads.of(scope));
			saved.scopeSizes.add(scope.getInstructions().size());
		}
		TestObjects.set(root, "scopes", scopes);
		if (this.story.inLua()) {
			TestObjects.set(root, "luaState", SavedGame.luaEnvironmentOf(this.viewer).capture());
		}
		saved.destructables = this.viewer.getCreatedDestructables();
		if (this.story.hasScreen()) {
			final SavedInterfaceState shown = new SavedInterfaceState();
			shown.timerDialogs = new ArrayList<>(this.timerDialogs);
			shown.scriptDialogs = new ArrayList<>(this.scriptDialogs);
			TestObjects.set(root, "interfaceState", shown);
		}
		if (!this.story.savesNoFrameRegistrations()) {
			TestObjects.set(root, "frameRegistrations", this.viewer.scriptUiState.captureFrameRegistrations());
		}
		final SavedGameRules rules = rules();
		rules.nameDestructables(this.game.getDestructables());
		final ByteArrayOutputStream bodies = new ByteArrayOutputStream(1 << 17);
		saved.frames = this.screen == null ? null : this.viewer.scriptUiState.getFrameSaver().capture();
		this.game.beginSave();
		this.game.getHandleIdAllocator().beginSave();
		for (final JassAIEnvironment environment : this.ai) {
			environment.getController().beginSave();
		}
		try (DataOutputStream out = new DataOutputStream(bodies)) {
			final SavedObjectGraph.Writer writer = new SavedObjectGraph.Writer(rules, out);
			writer.writeRoot(root);
			saved.table = writer.finishTable();
		}
		finally {
			this.game.endSave();
			this.game.getHandleIdAllocator().endSave();
			for (final JassAIEnvironment environment : this.ai) {
				environment.getController().endSave();
			}
		}
		saved.bodies = bodies.toByteArray();
		saved.positions = rules.getPositions();
		saved.positions.recordGlobals(scopes());
		return saved;
	}

	ContinuedGame savedAndLoaded() throws IOException {
		return load(this.story, save());
	}

	/** A field of the computer player. */
	Object computerKeeps(final String field) {
		return TestObjects.get(this.ai.get(0).getController(), field);
	}

	int savedBytes() throws IOException {
		return save().bodies.length;
	}

	/** A game just started that takes over what was saved, in the order of {@link SavedGame.Loading}. */
	static ContinuedGame load(final Story story, final Saved saved) throws IOException {
		final ContinuedGame loaded = new ContinuedGame(story);
		loaded.started = true;
		loaded.read(saved);
		return loaded;
	}

	private void read(final Saved saved) throws IOException {
		final List<SavedScriptPositions.Program> programs = new ArrayList<>();
		for (final GlobalScope scope : scopes()) {
			programs.add(new SavedScriptPositions.Program(scope));
		}
		final SavedScriptPositions.Mapping mapping = new SavedScriptPositions.Mapping(saved.positions, programs);
		if (saved.frames != null) {
			this.viewer.scriptUiState.getFrameSaver().restore(saved.frames);
		}
		for (final War3MapViewer.CreatedDestructable destructable : saved.destructables) {
			final CDestructable made = createAgain(destructable);
			this.placedDestructables.put(destructable.savedHandleId, made);
			this.createdDestructables.put(made, destructable);
		}
		final SavedGameRules rules = rules();
		for (final Map.Entry<Integer, CDestructable> destructable : this.placedDestructables.entrySet()) {
			rules.nameDestructable(destructable.getValue(), destructable.getKey());
		}
		final SavedObjectGraph.Reader reader = new SavedObjectGraph.Reader(rules, saved.table,
				new DataInputStream(new ByteArrayInputStream(saved.bodies)), FORMAT);
		final Object root = reader.readRoot();
		for (final JassAIEnvironment environment : this.ai) {
			environment.getController().finishLoad();
		}
		SavedGame.restoreConstants(reader, this.viewer);
		SavedGame.restoreHandleIds(reader, this.game, FORMAT);
		this.game.keepLoadedSettingsIn(this.viewer.getMapConfig());
		mapping.apply(reader.objectsOf(JassThread.class), reader.objectsOf(CodeJassValue.class), programs,
				saved.scopeSizes);
		final List<?> threads = (List<?>) TestObjects.get(root, "scopes");
		final List<GlobalScope> scopes = scopes();
		for (int i = 0; i < scopes.size(); i++) {
			((SavedGame.ScopeThreads) threads.get(i)).restore(scopes.get(i));
		}
		this.viewer.scriptUiState
				.restoreFrameRegistrations(
				SavedGame.frameRegistrationsOf(TestObjects.get(root, "frameRegistrations"), reader));
		if (this.story.inLua()) {
			SavedGame.luaEnvironmentOf(this.viewer).restore(
					(LuaEnvironment.Snapshot) TestObjects.get(root, "luaState"), reader.objectsOf(LuaContinuation.class));
		}
		for (final JassAIEnvironment environment : this.ai) {
			this.game.getPlayer(1).setAiScript(environment);
		}
		for (final CUnit unit : this.game.getUnitsIncludingNew()) {
			unit.setUnitAnimationListener(OldSaveWorld.ANIMATIONS);
		}
		for (final SavedLightning lightning : reader.objectsOf(SavedLightning.class)) {
			lightning.show(this.viewer);
		}
		this.game.destructablesRestored();
		for (final CDestructable destructable : this.game.getDestructables()) {
			destructable.setUnitAnimationListener(OldSaveWorld.ANIMATIONS);
		}
		final SavedInterfaceState shown = (SavedInterfaceState) TestObjects.get(root, "interfaceState");
		if (shown != null) {
			for (final CTimerDialog dialog : shown.timerDialogs) {
				dialog.attachFrames(null, timerDialogFrame(), null, null);
			}
			this.timerDialogs.addAll(shown.timerDialogs);
			this.scriptDialogs.addAll(shown.scriptDialogs);
		}
		this.game.getTerrainDeformations().restore(this.game);
		this.game.getTerrainTypeChanges().restore(this.game);
		if (this.sink != null) {
			this.game.getPlatformData().sendAgain(this.sink);
		}
	}

	private CDestructable createAgain(final War3MapViewer.CreatedDestructable created) throws IOException {
		final ByteArrayOutputStream record = new ByteArrayOutputStream();
		created.write(new DataOutputStream(record));
		final ByteBuffer values = ByteBuffer.wrap(record.toByteArray(), 4, 12);
		return createDestructable(this.game, new War3ID(values.getInt()), values.getFloat(), values.getFloat());
	}

	/** The game's checksum and what every player sees, which that one leaves out. */
	int checksum() {
		int checksum = SimulationChecksum.compute(this.game);
		for (final String row : fogRows()) {
			checksum = (checksum * 31) + row.hashCode();
		}
		return checksum;
	}

	/** What each player sees and detects. */
	private List<String> fogRows() {
		final List<String> rows = new ArrayList<>();
		for (int i = 0; i < OldSaveWorld.PLAYERS; i++) {
			final CPlayerFogOfWar fog = this.game.getPlayer(i).getFogOfWar();
			final CRC32 cells = new CRC32();
			fog.beforeSave();
			// Read, not made: most players have no cells of their own until they see or explore something, or are drawn.
			final byte[] seen = (byte[]) TestObjects.get(fog, "fogOfWar");
			if ((seen == null) || isOneState(seen)) {
				cells.update(seen == null ? (Byte) TestObjects.get(fog, "allCells") : seen[0]);
			}
			else {
				cells.update(seen);
			}
			final byte[] detection = (byte[]) TestObjects.get(fog, "detection");
			if (detection != null) {
				for (int at = 0; at < detection.length; at++) {
					if (detection[at] != 0) {
						cells.update(at);
						cells.update(at >> 8);
						cells.update(detection[at]);
					}
				}
			}
			rows.add("fog of player " + i + " " + cells.getValue());
		}
		return rows;
	}

	private static boolean isOneState(final byte[] cells) {
		for (final byte cell : cells) {
			if (cell != cells[0]) {
				return false;
			}
		}
		return true;
	}

	/** Everything the checksum is made of, a line for each object. */
	List<String> rows() {
		try {
			final Constructor<SimulationChecksum> constructor = SimulationChecksum.class.getDeclaredConstructor();
			constructor.setAccessible(true);
			final SimulationChecksum checksum = constructor.newInstance();
			final StringWriter text = new StringWriter();
			final BufferedWriter detail = new BufferedWriter(text);
			TestObjects.set(checksum, "detail", detail);
			TestObjects.call(checksum, "hash", new Class<?>[] { CSimulation.class }, this.game);
			detail.flush();
			final List<String> rows = new ArrayList<>(Arrays.asList(text.toString().split("\n")));
			rows.addAll(fogRows());
			return rows;
		}
		catch (final ReflectiveOperationException | IOException e) {
			throw new IllegalStateException(e);
		}
	}

	/** The checksums keep lines of a game until it is over. */
	void close() {
		SimulationChecksum.gameClosed(this.game);
		if (this.story.inLua()) {
			SavedGame.luaEnvironmentOf(this.viewer).close();
		}
		if (this.frames != null) {
			this.frames.close();
		}
	}

	CUnit unit(final String type, final int player, final int index) {
		int found = 0;
		for (final CUnit unit : this.game.getUnitsIncludingNew()) {
			if (unit.getTypeId().toString().equals(type) && (unit.getPlayerIndex() == player) && (found++ == index)) {
				return unit;
			}
		}
		throw new IllegalStateException("no unit " + type + " " + index + " of player " + player);
	}

	CItem item(final int index) {
		return this.game.getItems().get(index);
	}

	CUnit place(final String type, final int player, final float x, final float y) {
		return this.game.createUnit(War3ID.fromString(type), player, x, y, 270);
	}

	static int ability(final CUnit unit, final String name) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability.getClass().getSimpleName().equals(name)) {
				return ability.getHandleId();
			}
		}
		final CAbility ability = unit.getAbilityByRawcode(War3ID.fromString(name));
		if (ability == null) {
			throw new IllegalStateException(unit.getTypeId() + " has no " + name);
		}
		return ability.getHandleId();
	}

	/** A command of the player before the next step, written to the game's command log. */
	void command(final int player, final Consumer<CPlayerUnitOrderListener> command) {
		if (this.players[player] == null) {
			this.players[player] = new CPlayerCommandRecorder(this.game, player,
					new CPlayerUnitOrderExecutor(this.game, player));
		}
		this.orders.add(() -> command.accept(this.players[player]));
	}

	/** An order of the unit's player, its ability named by its id or by its class. */
	void order(final CUnit unit, final String ability, final int order, final boolean queued) {
		final int with = ability(unit, ability);
		command(unit.getPlayerIndex(), player -> player.issueImmediateOrder(unit.getHandleId(), with, order, queued));
	}

	void order(final CUnit unit, final String ability, final int order, final float x, final float y,
			final boolean queued) {
		final int with = ability(unit, ability);
		command(unit.getPlayerIndex(),
				player -> player.issuePointOrder(unit.getHandleId(), with, order, x, y, queued));
	}

	void order(final CUnit unit, final String ability, final int order, final int target, final boolean queued) {
		final int with = ability(unit, ability);
		command(unit.getPlayerIndex(),
				player -> player.issueTargetOrder(unit.getHandleId(), with, order, target, queued));
	}

	/**
	 * Plays the story to {@code end} once without stopping and once more from each save made from step {@code first} to
	 * {@code last}, {@code apart} steps apart, and says where the first few of them went another way.
	 */
	static String differences(final Story story, final int first, final int last, final int apart, final int end)
			throws IOException {
		final ContinuedGame whole = new ContinuedGame(story);
		whole.playTo(first);
		final int[] checksums = new int[end + 1];
		final int[] saidBefore = new int[end + 1];
		final Saved[] saves = new Saved[end + 1];
		for (int step = first; step <= end; step++) {
			whole.playTo(step);
			checksums[step] = whole.checksum();
			saidBefore[step] = whole.said.size();
			if ((step <= last) && (((step - first) % apart) == 0)) {
				saves[step] = whole.save();
			}
		}
		whole.close();
		// Saving is no part of the game either.
		final ContinuedGame unsaved = new ContinuedGame(story);
		unsaved.playTo(end);
		final StringBuilder report = new StringBuilder();
		if ((unsaved.checksum() != checksums[end]) || !unsaved.said.equals(whole.said)) {
			report.append("saving changed the game\n");
		}
		unsaved.close();
		int different = 0;
		for (int step = first; step <= last; step += apart) {
			final ContinuedGame loaded = load(story, saves[step]);
			saves[step] = null;
			String difference = null;
			for (int now = step; (now <= end) && (difference == null); now++) {
				loaded.playTo(now);
				if (loaded.checksum() != checksums[now]) {
					final ContinuedGame again = new ContinuedGame(story);
					again.playTo(now);
					difference = "step " + now + rowDifference(again.rows(), loaded.rows());
					again.close();
				}
			}
			final List<String> saidAfter = whole.said.subList(saidBefore[step], whole.said.size());
			if ((difference == null) && !loaded.said.equals(saidAfter)) {
				difference = "what the script saw" + rowDifference(saidAfter, loaded.said);
			}
			loaded.close();
			if ((difference != null) && (different++ < 3)) {
				report.append("saved after step ").append(step).append(", other from ").append(difference).append('\n');
			}
		}
		if (different > 0) {
			report.append(different).append(" of ").append(((last - first) / apart) + 1).append(" saves went another way\n");
		}
		return report.toString();
	}

	/**
	 * Saves twice in a row after each of the steps, loads the second save, saves again before a step is made, loads
	 * that, saves after the first step and loads once more; says where the games that went on from there were others.
	 */
	static String differencesSavedAgain(final Story story, final int end, final int... steps) throws IOException {
		final int[] checksums = new int[end + 1];
		final int[] saidBefore = new int[end + 1];
		final ContinuedGame whole = new ContinuedGame(story);
		for (int step = steps[0]; step <= end; step++) {
			whole.playTo(step);
			checksums[step] = whole.checksum();
			saidBefore[step] = whole.said.size();
		}
		whole.close();
		final StringBuilder report = new StringBuilder();
		final ContinuedGame saving = new ContinuedGame(story);
		for (final int step : steps) {
			saving.playTo(step);
			if (story.inLua()) {
				// The save has the size of each waiting thread's stack, which a collection between the two would shrink.
				saving.collectGarbage();
			}
			final Saved first = saving.save();
			final Saved second = saving.save();
			if (!Arrays.equals(first.bodies, second.bodies)) {
				report.append("step ").append(step).append(": the second save holds something else\n");
			}
			final ContinuedGame atOnce = load(story, second);
			final ContinuedGame oneStep = atOnce.savedAndLoaded();
			atOnce.close();
			oneStep.playTo(step + 1);
			final List<String> said = new ArrayList<>(oneStep.said);
			final ContinuedGame last = oneStep.savedAndLoaded();
			oneStep.close();
			for (int now = step + 1; now <= end; now++) {
				last.playTo(now);
				if (last.checksum() != checksums[now]) {
					final ContinuedGame again = new ContinuedGame(story);
					again.playTo(now);
					report.append("saved after step ").append(step).append(", other from step ").append(now)
							.append(rowDifference(again.rows(), last.rows())).append('\n');
					again.close();
					break;
				}
			}
			said.addAll(last.said);
			last.close();
			final List<String> saidAfter = whole.said.subList(saidBefore[step], whole.said.size());
			if ((report.length() == 0) && !said.equals(saidAfter)) {
				report.append("saved after step ").append(step).append(", what the script saw")
						.append(rowDifference(saidAfter, said)).append('\n');
			}
		}
		saving.playTo(end);
		if ((saving.checksum() != checksums[end]) || !saving.said.equals(whole.said)) {
			report.append("saving changed the game\n");
		}
		saving.close();
		return report.toString();
	}

	static String rowDifference(final List<String> whole, final List<String> loaded) {
		final StringBuilder text = new StringBuilder();
		int shown = 0;
		for (int i = 0; (i < Math.max(whole.size(), loaded.size())) && (shown < 6); i++) {
			final String a = i < whole.size() ? whole.get(i) : "-";
			final String b = i < loaded.size() ? loaded.get(i) : "-";
			if (!a.equals(b)) {
				shown++;
				text.append("\n  ").append(a).append("\n  loaded: ").append(b);
			}
		}
		return text.toString();
	}
}
