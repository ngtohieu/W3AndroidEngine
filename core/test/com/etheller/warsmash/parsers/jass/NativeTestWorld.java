package com.etheller.warsmash.parsers.jass;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.LocalUiLink;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.RenderEventSink;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDoodadTable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/**
 * A whole small game with every native of the map scripts registered, as a game with a simulation thread has them.
 * There is no render side: what a native sends it is dropped, and a native that waits for its answer ends with
 * {@link RenderSideAsked}.
 */
final class NativeTestWorld {
	private static final String[] NATIVE_CLASSES = { "AbilityBehaviorNatives", "AbilityDataNatives", "AbilityNatives",
			"AINatives", "CameraNatives", "DestructableNatives", "EffectNatives", "GroupNatives", "HashtableNatives",
			"HeroNatives", "InterfaceNatives", "ItemNatives", "OrderNatives", "PlayerNatives", "PoolNatives",
			"ProjectileBuffNatives", "QuestNatives", "RegionNatives", "ScriptNatives", "SoundNatives", "TimerNatives",
			"TriggerNatives", "UnitNatives", "WorldNatives" };
	private static final String[] VIEWER_NATIVE_CLASSES = { "BlzNatives", "CustomMapNatives", "ObjectFieldNatives",
			"ReforgedEffectNatives", "AbilityFieldNatives", "WeaponFieldNatives", "ReforgedMiscNatives",
			"ReforgedDoodadNatives", "ScriptObjectNatives", "CampaignNatives", "PlatformNatives",
			"ReforgedInputNatives", "FrameNatives" };

	private static final String UNKNOWN_TYPE = "Unknown type: ";
	/** Where the commands of this machine's player go; null for no interface to send them. */
	com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener commands;

	/** What a call that has to wait for the render side ends with. */
	static final class RenderSideAsked extends RuntimeException {
		RenderSideAsked() {
			super(null, null, false, false);
		}
	}

	/** What the render side is asked that this world answers all the same. */
	final Set<String> renderAnswers = new HashSet<>();
	final JassProgram program;
	final War3MapViewer viewer;
	final CSimulation game;
	/** How often a native told the render side to do something. */
	int renderEvents;

	NativeTestWorld() throws Exception {
		this(false);
	}

	/** @param rendersAtOnce whether what a native asks of the render side is done in the call */
	NativeTestWorld(final boolean rendersAtOnce) throws Exception {
		final Constructor<?> made = Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld")
				.getDeclaredConstructor();
		made.setAccessible(true);
		final Object world = made.newInstance();
		this.viewer = (War3MapViewer) TestObjects.get(world, "viewer");
		this.game = (CSimulation) TestObjects.get(world, "game");
		final LocalUiLink link = LocalUiLink.queued(new RenderEventSink() {
			@Override
			public RenderEvent begin(final int code) {
				return new RenderEvent();
			}

			@Override
			public void emit(final RenderEvent event) {
				NativeTestWorld.this.renderEvents++;
			}
		}, new LocalUiLink.RenderCaller() {
			@Override
			public <T> T call(final String why, final Supplier<T> call) {
				if (rendersAtOnce || NativeTestWorld.this.renderAnswers.contains(why)) {
					return call.get();
				}
				throw new RenderSideAsked();
			}
		}, this.game::getGameTurnTick);
		final Field thread = War3MapViewer.class.getDeclaredField("simThread");
		final Object simThread = TestObjects.allocate(thread.getType());
		TestObjects.set(simThread, "localUi", link);
		thread.setAccessible(true);
		thread.set(this.viewer, simThread);
		TestObjects.set(this.viewer, "scriptSoundFiles", new HashMap<>());
		TestObjects.set(this.viewer, "doodadTable", CDoodadTable.empty());
		this.game.setDefaultCameraBounds(new float[] { 0, 0, 4096, 4096, 0, 4096, 4096, 0 });
		final GameUI gameUI = (GameUI) NativeNullHandlesTest.instanceOf(GameUI.class);
		final DataSource noFiles = (DataSource) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { DataSource.class },
				(proxy, method, args) -> method.getReturnType() == boolean.class ? (Object) false
						: method.getReturnType() == DataSource.class ? proxy : null);
		TestObjects.set(this.viewer, "dataSource", noFiles);
		final HashMap<String, Object> tables = new HashMap<>();
		for (final String file : new String[] { "Splats\\LightningData.slk", "Splats\\UberSplatData.slk",
				"TerrainArt\\Weather.slk" }) {
			tables.put(file, new com.etheller.warsmash.units.DataTable(com.etheller.warsmash.util.StringBundle.EMPTY));
		}
		TestObjects.set(this.viewer, "simulationTables", tables);
		TestObjects.set(this.viewer, "allObjectData",
				NativeNullHandlesTest.instanceOf(Warcraft3MapRuntimeObjectData.class));
		TestObjects.set(this.viewer, "gameUI", gameUI);
		TestObjects.set(this.viewer, "gameData", TestObjects.get(this.game, "gameData"));
		TestObjects.set(this.viewer, "abilityDataUI", NativeNullHandlesTest.instanceOf(AbilityDataUI.class));
		TestObjects.set(this.viewer, "soundLabelInfos", new HashMap<>());
		TestObjects.set(this.viewer, "scriptUiState", new ScriptUiState());
		this.program = new JassProgram();
		this.game.setGlobalScope(this.program.getGlobalScope());
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "dataSource", noFiles);
		TestObjects.set(environment, "gameUI", gameUI);
		TestObjects.set(environment, "simulation", this.game);
		TestObjects.set(environment, "war3MapViewer", this.viewer);
		TestObjects.set(environment, "tempRect", new Rectangle());
		TestObjects.set(environment, "meleeUI", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { WarsmashUI.class }, (proxy, method, args) -> {
					if (method.getReturnType() == void.class) {
						return null;
					}
					if ((this.commands != null) && method.getName().equals("getUnitOrderListener")) {
						return this.commands;
					}
					throw new RenderSideAsked();
				}));
		for (final String name : NATIVE_CLASSES) {
			final Constructor<?> constructor = Class.forName("com.etheller.warsmash.parsers.jass." + name)
					.getDeclaredConstructor(CommonEnvironment.class);
			constructor.setAccessible(true);
			final CommonNatives natives = (CommonNatives) constructor.newInstance(environment);
			withTypes(() -> {
				natives.register();
				return null;
			});
		}
		for (final String name : VIEWER_NATIVE_CLASSES) {
			for (final Method method : Class.forName("com.etheller.warsmash.parsers.jass." + name).getDeclaredMethods()) {
				if (method.getName().equals("register") && Modifier.isStatic(method.getModifiers())) {
					final Object[] values = new Object[method.getParameterCount()];
					values[0] = this.program;
					values[1] = this.viewer;
					for (int i = 2; rendersAtOnce && (i < values.length); i++) {
						if (method.getParameterTypes()[i] == WarsmashUI.class) {
							values[i] = TestObjects.get(environment, "meleeUI");
						}
					}
					method.setAccessible(true);
					withTypes(() -> method.invoke(null, values));
				}
			}
		}
	}

	/** Runs the registration again for every type it misses, as no script declared any. */
	private void withTypes(final Callable<?> registration) throws Exception {
		while (true) {
			try {
				registration.call();
				return;
			}
			catch (final Exception exc) {
				if (!declareMissingType(exc instanceof InvocationTargetException ? exc.getCause() : exc)) {
					throw exc;
				}
			}
		}
	}

	/** When a type no script declared was asked for: declares it. */
	boolean declareMissingType(final Throwable exc) {
		final String message = String.valueOf(exc.getMessage());
		if (!message.startsWith(UNKNOWN_TYPE)) {
			return false;
		}
		this.program.getGlobalScope().loadTypeDefinition(message.substring(UNKNOWN_TYPE.length()), "handle");
		return true;
	}

	/** A destructable that no script made: the small game has no types of them. */
	CDestructable tree() {
		final CDestructableType type = (CDestructableType) NativeNullHandlesTest.instanceOf(CDestructableType.class);
		TestObjects.set(type, "typeId", War3ID.fromString("xt01"));
		TestObjects.set(type, "name", "Tree");
		TestObjects.set(type, "maxLife", 50f);
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		return new CDestructable(this.game.getHandleIdAllocator().createHandleId(), 700, 700, 50, type, null, null);
	}
}
