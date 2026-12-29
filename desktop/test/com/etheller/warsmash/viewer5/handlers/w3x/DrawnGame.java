package com.etheller.warsmash.viewer5.handlers.w3x;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.HashMap;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.backends.lwjgl.LwjglNativesLoader;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.desktop.HeadlessLauncher;
import com.etheller.warsmash.networking.GameTurnManager;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.jass.Jass2;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.SessionResources;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.viewer5.CanvasProvider;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraPreset;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.CameraRates;
import com.etheller.warsmash.viewer5.handlers.w3x.camera.GameCameraManager;
import com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimThreadMode;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.CineFilter;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/**
 * A made-up map played with its real drawing side, up to the calls of the graphics card, which do nothing: the map is
 * loaded as the menu loads one, the script runs, and each frame updates and draws the world.
 */
final class DrawnGame {
	private static final String LOOKS = String.join("\n", "file=own\\%s", "unitShadow=OwnShadow", "shadowX=50",
			"shadowY=50", "shadowW=120", "shadowH=120", "scale=1", "modelScale=1", "red=255", "green=255", "blue=255",
			"walk=200", "run=200", "blend=0.15", "Specialart=own\\special.mdl", "Missileart=own\\missile.mdl",
			"unitSound=Own", "");

	private static final String ART = String.join("\n", "TargetArt=own\\target.mdl", "Targetattach=overhead",
			"CasterArt=own\\caster.mdl", "EffectArt=own\\effect.mdl", "SpecialArt=own\\special.mdl",
			"Missileart=own\\missile.mdl", "AreaEffectArt=own\\area.mdl", "LightningEffect=XLIG", "Effectsound=OwnStep",
			"");

	private static HeadlessLauncher backend;
	static LiveGraphics driver;

	final War3MapViewer viewer;
	final GlobalScope scope;
	private final GameCameraManager camera;
	private final Scene interfaceScene;
	/** What the map screen keeps for its map, the icons among it. */
	private final SessionResources.Scope resources;

	DrawnGame(final String script) throws Exception {
		this(script, null);
	}

	/** @param saved the save the game goes on from, or null for a new game */
	DrawnGame(final String script, final FileHandle saved) throws Exception {
		installBackend();
		this.resources = SessionResources.begin();
		final War3MapConfig config = new War3MapConfig(16);
		for (int i = 0; i < 2; i++) {
			final CBasePlayer player = config.getPlayer(i);
			player.setController(i == 0 ? CMapControl.USER : CMapControl.COMPUTER);
			player.setAIDifficulty(i == 0 ? null : AIDifficulty.NORMAL);
			player.setSlotState(CPlayerSlotState.PLAYING);
			player.setTeam(i);
		}
		final MadeUpData data = new MadeUpData(OldSaveWorld.MISC, script);
		this.viewer = new War3MapViewer(data, new CanvasProvider() {
			@Override
			public float getWidth() {
				return Gdx.graphics.getWidth();
			}

			@Override
			public float getHeight() {
				return Gdx.graphics.getHeight();
			}
		}, config, GameTurnManager.LOCAL);
		// the same game each time, so that what is counted does not hang on a roll
		this.viewer.setGameSeed(1229);
		TestObjects.set(this.viewer, "gameData", OldSaveWorld.gameData());
		this.viewer.startLocations = new Vector2[16];
		this.viewer.worldScene.enableAudio();
		this.viewer.enableAudio();
		this.viewer.setMapFileName(MadeUpData.MAP);
		final War3Map map = War3MapViewer.beginLoadingMap(data, MadeUpData.MAP);
		final War3MapW3i information = map.readMapInformation();
		this.viewer.loadWorldEditData(map);
		this.viewer.preloadWTS(map);
		final War3MapViewer.MapLoader loader = this.viewer.createMapLoader(map, information, 0);
		Warcraft3MapRuntimeObjectData own = null;
		while (!loader.process()) {
			if ((this.viewer.allObjectData != null) && (this.viewer.allObjectData != own)) {
				own = objects(this.viewer.allObjectData);
				this.viewer.allObjectData = own;
			}
		}
		final GameUI texts = TestObjects.allocate(GameUI.class);
		TestObjects.set(texts, "mapStrings", WTS.DO_NOTHING);
		TestObjects.set(texts, "dataSource", data);
		for (final String textures : new String[] { "pathToTexture", "fileToTexture", "missingTextures" }) {
			TestObjects.set(texts, textures, new HashMap<>());
		}
		final DataTable skins = new DataTable(StringBundle.EMPTY);
		final Element skin = new Element("Own", skins);
		skin.setField("CommandButtonDisabledArtPath", "own\\disabled\\");
		for (final String sound : new String[] { "ConstructingBuilding", "JobDoneSound", "ResearchComplete",
				"UpgradeComplete" }) {
			skin.setField(sound, "OwnStep");
		}
		TestObjects.set(texts, "skin", skin);
		TestObjects.set(texts, "skinData", skins);
		this.viewer.setGameUI(texts);
		this.viewer.loadAfterUI();
		this.viewer.getCommandErrorListener().setDelegate((CommandErrorListener) nothing(CommandErrorListener.class));
		this.camera = new GameCameraManager(
				new CameraPreset[] { new CameraPreset(304, 70, 90, 0, 0, 1650, 5000, 16, 0, 1000, 304) },
				new CameraRates(1, 1, 1, 1, 1, 1));
		this.camera.setupCamera(this.viewer.worldScene);
		this.camera.target.x = 2000;
		this.camera.target.y = 2000;
		this.camera.resize(new Rectangle(0, 0, 1280, 720));
		this.interfaceScene = this.viewer.addSimpleScene();
		this.interfaceScene.enableAudio();
		final Jass2.CommonLoad load = new Jass2.CommonLoad(this.viewer.mapMpq, null, this.interfaceScene, this.viewer,
				userInterface(), "Scripts\\common.j", "war3map.j");
		while (!load.next()) {
		}
		if (load.getEnvironment().getScriptError() != null) {
			throw new IllegalStateException(load.getEnvironment().getScriptError());
		}
		if (saved == null) {
			load.getEnvironment().main();
		}
		else {
			final SavedGame.Loading loading = load.getEnvironment().beginSavedGameLoad(this.viewer, saved);
			while (!loading.next()) {
			}
		}
		this.scope = this.viewer.simulation.getGlobalScope();
	}

	private static Warcraft3MapRuntimeObjectData objects(final Warcraft3MapRuntimeObjectData made) throws IOException {
		final StringBuilder units = new StringBuilder(OldSaveWorld.UNITS).append('\n');
		for (final String id : new String[] { "x001", "x002", "x003", "x004", "x005", "x006", "Xh01", "x0b1", "x0b2" }) {
			units.append('[').append(id).append("]\n").append(String.format(LOOKS, id));
		}
		units.append("[x0b1]\nuberSplat=XSPL\nbuildingShadow=OwnBuilding\npathTex=own\\four.tga\n[x0b2]\npathTex=own\\four.tga\n");
		final String items = OldSaveWorld.ITEMS + "\n[xi01]\nfile=own\\ring.mdl\nscale=1\n[xi02]\nfile=own\\potion.mdl\n"
				+ "scale=1\n";
		final String trees = OldSaveWorld.TREES + "\n[xt01]\nfile=own\\tree\npathTex=own\\four.tga\nnumVar=1\ntexID=-1\nminScale=1\nmaxScale=1\n";
		final StringBuilder abilities = new StringBuilder(OldSaveWorld.ABILITIES).append('\n');
		for (final String id : new String[] { "Ablo", "Aslo", "ANms", "AHds", "AHwe", "AHad", "AHtb", "AHbz", "AInv", "AIde",
				"AIab", "Arep" }) {
			abilities.append('[').append(id).append("]\n").append(ART);
		}
		final StringBuilder buffs = new StringBuilder();
		for (final String id : new String[] { "Bblo", "Bslo", "BNms", "BHds", "BHwe", "BHad", "BPSE", "BHbd", "BHbz",
				"XHbz" }) {
			buffs.append('[').append(id).append("]\n").append(ART);
		}
		return new Warcraft3MapRuntimeObjectData(OldSaveWorld.objects(units.toString()), OldSaveWorld.objects(items),
				OldSaveWorld.objects(trees), made.getDoodads(), OldSaveWorld.objects(abilities.toString()),
				OldSaveWorld.objects(buffs.toString()), OldSaveWorld.objects(OldSaveWorld.UPGRADES), new DataTable(StringBundle.EMPTY),
				WTS.DO_NOTHING);
	}

	/** An interface that shows nothing and has the camera. */
	private WarsmashUI userInterface() {
		final WarsmashUI nothing = (WarsmashUI) nothing(WarsmashUI.class);
		final CineFilter filter = TestObjects.allocate(CineFilter.class);
		return (WarsmashUI) Proxy.newProxyInstance(DrawnGame.class.getClassLoader(), new Class<?>[] { WarsmashUI.class },
				(proxy, method, args) -> "getCameraManager".equals(method.getName()) ? this.camera
						: "getCineFilter".equals(method.getName()) ? filter
								: "getUiScene".equals(method.getName()) ? this.interfaceScene : method.invoke(nothing, args));
	}

	/** Plays and draws this many frames of this much game time. */
	void frames(final int count, final float seconds) {
		for (int i = 0; i < count; i++) {
			TestObjects.set(backend, "currentFrameTime", seconds);
			TestObjects.set(backend, "frameId", (Long) TestObjects.get(backend, "frameId") + 1);
			TestObjects.call(backend, "runPostedRunnables", new Class<?>[0]);
			this.camera.updateCamera();
			this.viewer.updateAndRender();
		}
	}

	/** Leaves the map as its screen does. */
	void dispose() {
		this.viewer.dispose();
		this.resources.dispose();
	}

	int global(final String name) {
		return this.scope.getAssignableGlobal(name).getValue().visit(IntegerJassValueVisitor.getInstance());
	}

	static Object nothing(final Class<?> type) {
		return Proxy.newProxyInstance(DrawnGame.class.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> {
					if (method.getDeclaringClass() == Object.class) {
						return "hashCode".equals(method.getName()) ? (Object) System.identityHashCode(proxy)
								: "equals".equals(method.getName()) ? (Object) (proxy == args[0]) : type.getSimpleName();
					}
					final Class<?> answer = method.getReturnType();
					return !answer.isPrimitive() || (answer == void.class) ? null
							: answer == boolean.class ? (Object) false
									: answer == float.class ? (Object) 0f
											: answer == long.class ? (Object) 0L : (Object) 0;
				});
	}

	static void installBackend() throws ReflectiveOperationException, IOException {
		if (backend != null) {
			return;
		}
		LwjglNativesLoader.load();
		SimThreadMode.set(SimThreadMode.SERIAL);
		final Constructor<HeadlessLauncher> constructor = HeadlessLauncher.class.getDeclaredConstructor(String.class);
		constructor.setAccessible(true);
		backend = constructor.newInstance(Files.createTempDirectory("made-up-game").toString());
		TestObjects.call(backend, "installBackend", new Class<?>[0]);
		TestObjects.call(backend, "installExtensions", new Class<?>[0]);
		final Graphics.DisplayMode screen = TestObjects.allocate(Graphics.DisplayMode.class);
		TestObjects.set(screen, "refreshRate", 60);
		final Graphics graphics = Gdx.graphics;
		driver = new LiveGraphics(Gdx.gl30);
		final GL30 gl = (GL30) Proxy.newProxyInstance(DrawnGame.class.getClassLoader(), new Class<?>[] { GL30.class },
				driver);
		Gdx.gl = gl;
		Gdx.gl20 = gl;
		Gdx.gl30 = gl;
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(DrawnGame.class.getClassLoader(),
				new Class<?>[] { Graphics.class },
				(proxy, method, args) -> "getDisplayMode".equals(method.getName()) ? screen
						: method.getName().startsWith("getGL") && (method.getReturnType() != GLVersion.class) ? gl
								: method.invoke(graphics, args));
		final com.badlogic.gdx.Files files = Gdx.files;
		Gdx.files = (com.badlogic.gdx.Files) Proxy.newProxyInstance(DrawnGame.class.getClassLoader(),
				new Class<?>[] { com.badlogic.gdx.Files.class },
				(proxy, method, args) -> "internal".equals(method.getName())
						? new FileHandle(new File("../core/assets", (String) args[0]))
						: "local".equals(method.getName())
								? new FileHandle(new File((String) TestObjects.get(backend, "preferencesDirectory"),
										(String) args[0]))
								: method.invoke(files, args));
	}
}
