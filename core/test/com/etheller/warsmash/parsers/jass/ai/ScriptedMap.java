package com.etheller.warsmash.parsers.jass.ai;

import java.io.StringReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.ScriptUiState;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

import net.warsmash.parsers.jass.SmashJassParser;

/** A test game with a map script of its own, which runs on the natives of the game. */
final class ScriptedMap {
	private static final String JASS = "com.etheller.warsmash.parsers.jass.";
	private static final String ENUMS = "race,alliancetype,racepreference,igamestate,fgamestate,playerstate,playerscore,"
			+ "playergameresult,unitstate,aidifficulty,gameevent,playerevent,playerunitevent,unitevent,limitop,"
			+ "widgetevent,dialogevent,unittype,gamespeed,gamedifficulty,gametype,mapflag,mapvisibility,mapsetting,"
			+ "mapdensity,mapcontrol,playerslotstate,volumegroup,camerafield,playercolor,placement,startlocprio,"
			+ "raritycontrol,blendmode,texmapflags,effecttype,fogstate,version,itemtype,attacktype,damagetype,weapontype,"
			+ "soundtype,pathingtype";
	private static final String[] NATIVES = { "ScriptNatives", "TimerNatives", "GroupNatives", "OrderNatives",
			"PlayerNatives", "RegionNatives", "TriggerNatives", "QuestNatives", "InterfaceNatives",
			"DestructableNatives", "ItemNatives", "PoolNatives", "WorldNatives", "EffectNatives", "HashtableNatives",
			"UnitNatives", "HeroNatives", "AbilityNatives" };
	private static final String[] VIEWER_NATIVES = { "CampaignNatives", "BlzNatives", "CustomMapNatives",
			"ScriptObjectNatives" };

	/** The declarations a map script starts from: only what the scripts of the tests use. */
	private static final String COMMON = String.join("\n", "type agent extends handle", "type widget extends agent",
			"type unit extends widget", "type destructable extends widget", "type item extends widget",
			"type eventid extends handle", "type playerunitevent extends eventid", "type unitevent extends eventid",
			"type boolexpr extends agent", "type conditionfunc extends boolexpr", "type filterfunc extends boolexpr",
			"native Log takes string text returns nothing", "native Player takes integer number returns player",
			"native Condition takes code func returns conditionfunc", "native Filter takes code func returns filterfunc",
			"native ConvertAttackType takes integer i returns attacktype",
			"native ConvertDamageType takes integer i returns damagetype",
			"native ConvertWeaponType takes integer i returns weapontype",
			"native ConvertUnitEvent takes integer i returns unitevent",
			"native ConvertPlayerUnitEvent takes integer i returns playerunitevent",
			"native ConvertUnitState takes integer i returns unitstate",
			"native ConvertPlayerState takes integer i returns playerstate",
			"native ConvertUnitType takes integer i returns unittype",
			"native I2S takes integer i returns string", "native R2S takes real r returns string",
			"native I2R takes integer i returns real", "native R2I takes real r returns integer",
			"native Cos takes real r returns real", "native Sin takes real r returns real",
			"native SquareRoot takes real x returns real", "native Atan2 takes real y, real x returns real",
			"native GetRandomInt takes integer low, integer high returns integer",
			"native CreateTimer takes nothing returns timer", "native DestroyTimer takes timer t returns nothing",
			"native TimerStart takes timer t, real timeout, boolean periodic, code func returns nothing",
			"native PauseTimer takes timer t returns nothing", "native GetExpiredTimer takes nothing returns timer",
			"native TimerGetRemaining takes timer t returns real",
			"native TriggerSleepAction takes real timeout returns nothing",
			"native CreateTrigger takes nothing returns trigger", "native DestroyTrigger takes trigger t returns nothing",
			"native DisableTrigger takes trigger t returns nothing", "native EnableTrigger takes trigger t returns nothing",
			"native TriggerAddAction takes trigger t, code func returns triggeraction",
			"native TriggerAddCondition takes trigger t, boolexpr b returns triggercondition",
			"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event",
			"native TriggerRegisterPlayerUnitEvent takes trigger t, player p, playerunitevent e, boolexpr b returns event",
			"native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr b returns event",
			"native TriggerRegisterLeaveRegion takes trigger t, region r, boolexpr b returns event",
			"native GetTriggerUnit takes nothing returns unit", "native GetEnteringUnit takes nothing returns unit",
			"native GetLeavingUnit takes nothing returns unit", "native GetKillingUnit takes nothing returns unit",
			"native GetEventDamage takes nothing returns real", "native GetEventDamageSource takes nothing returns unit",
			"native BlzSetEventDamage takes real damage returns nothing",
			"native CreateRegion takes nothing returns region",
			"native Rect takes real x0, real y0, real x1, real y1 returns rect",
			"native RegionAddRect takes region r, rect a returns nothing",
			"native CreateGroup takes nothing returns group", "native DestroyGroup takes group g returns nothing",
			"native GroupAddUnit takes group g, unit u returns boolean",
			"native GroupRemoveUnit takes group g, unit u returns boolean",
			"native GroupClear takes group g returns nothing", "native FirstOfGroup takes group g returns unit",
			"native ForGroup takes group g, code func returns nothing", "native GetEnumUnit takes nothing returns unit",
			"native GetFilterUnit takes nothing returns unit",
			"native GroupEnumUnitsInRange takes group g, real x, real y, real radius, boolexpr b returns nothing",
			"native CreateUnit takes player p, integer id, real x, real y, real face returns unit",
			"native RemoveUnit takes unit u returns nothing", "native KillUnit takes unit u returns nothing",
			"native ShowUnit takes unit u, boolean show returns nothing",
			"native UnitApplyTimedLife takes unit u, integer buff, real duration returns nothing",
			"native UnitAddAbility takes unit u, integer id returns boolean",
			"native UnitRemoveAbility takes unit u, integer id returns boolean",
			"native SetUnitAbilityLevel takes unit u, integer id, integer level returns integer",
			"native SetUnitInvulnerable takes unit u, boolean flag returns nothing",
			"native SetUnitOwner takes unit u, player p, boolean color returns nothing",
			"native SetUnitX takes unit u, real x returns nothing", "native SetUnitY takes unit u, real y returns nothing",
			"native SetUnitPosition takes unit u, real x, real y returns nothing",
			"native SetUnitFacing takes unit u, real angle returns nothing",
			"native SetUnitFlyHeight takes unit u, real height, real rate returns nothing",
			"native SetUnitPathing takes unit u, boolean flag returns nothing",
			"native GetUnitX takes unit u returns real", "native GetUnitY takes unit u returns real",
			"native GetUnitFacing takes unit u returns real", "native GetUnitTypeId takes unit u returns integer",
			"native GetOwningPlayer takes unit u returns player", "native GetPlayerId takes player p returns integer",
			"native GetWidgetLife takes widget w returns real",
			"native SetWidgetLife takes widget w, real life returns nothing",
			"native GetUnitState takes unit u, unitstate s returns real",
			"native SetUnitState takes unit u, unitstate s, real value returns nothing",
			"native GetUnitCurrentOrder takes unit u returns integer",
			"native UnitDamageTarget takes unit u, widget target, real amount, boolean attack, boolean ranged, "
					+ "attacktype a, damagetype d, weapontype w returns boolean",
			"native IssueTargetOrder takes unit u, string order, widget target returns boolean",
			"native IssuePointOrder takes unit u, string order, real x, real y returns boolean",
			"native IssueImmediateOrder takes unit u, string order returns boolean",
			"native IssueImmediateOrderById takes unit u, integer order returns boolean",
			"native SetPlayerState takes player p, playerstate s, integer value returns nothing",
			"native GetPlayerState takes player p, playerstate s returns integer",
			"native ReviveHero takes unit hero, real x, real y, boolean eyecandy returns boolean",
			"native CreateMultiboard takes nothing returns multiboard",
			"native MultiboardDisplay takes multiboard b, boolean show returns nothing",
			"native MultiboardSetTitleText takes multiboard b, string title returns nothing",
			"native MultiboardSetRowCount takes multiboard b, integer count returns nothing",
			"native MultiboardSetColumnCount takes multiboard b, integer count returns nothing",
			"native MultiboardSetItemsWidth takes multiboard b, real width returns nothing",
			"native MultiboardGetItem takes multiboard b, integer row, integer column returns multiboarditem",
			"native MultiboardReleaseItem takes multiboarditem i returns nothing",
			"native MultiboardSetItemStyle takes multiboarditem i, boolean value, boolean icon returns nothing",
			"native MultiboardSetItemValue takes multiboarditem i, string value returns nothing",
			"native MultiboardSetItemValueColor takes multiboarditem i, integer r, integer g, integer b, integer a "
					+ "returns nothing",
			"native CreateLeaderboard takes nothing returns leaderboard",
			"native LeaderboardDisplay takes leaderboard b, boolean show returns nothing",
			"native LeaderboardSetLabel takes leaderboard b, string label returns nothing",
			"native LeaderboardAddItem takes leaderboard b, string label, integer value, player p returns nothing",
			"native LeaderboardSetItemValue takes leaderboard b, integer item, integer value returns nothing",
			"native LeaderboardSetItemLabel takes leaderboard b, integer item, string label returns nothing",
			"native LeaderboardSortItemsByValue takes leaderboard b, boolean ascending returns nothing",
			"native CreateTextTag takes nothing returns texttag",
			"native SetTextTagText takes texttag t, string text, real height returns nothing",
			"native SetTextTagPos takes texttag t, real x, real y, real height returns nothing",
			"native SetTextTagVelocity takes texttag t, real x, real y returns nothing",
			"native SetTextTagPermanent takes texttag t, boolean flag returns nothing",
			"native SetTextTagLifespan takes texttag t, real life returns nothing",
			"native DestroyTextTag takes texttag t returns nothing") + "\n";

	final CSimulation game;
	final JassProgram program = new JassProgram();
	final List<String> log = new ArrayList<>();

	ScriptedMap(final CSimulation game, final String script) throws Exception {
		this.game = game;
		final GlobalScope globals = this.program.getGlobalScope();
		globals.registerHandleType("handle");
		final WarsmashUI ui = (WarsmashUI) ComputerPlayersEnduranceTest.quiet(WarsmashUI.class);
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.simulation = game;
		viewer.doodads = new ArrayList<>();
		TestObjects.set(viewer, "gameUI", TestObjects.allocate(GameUI.class));
		TestObjects.set(viewer, "scriptUiState", new ScriptUiState());
		TestObjects.set(viewer, "scriptUbersplats", new ArrayList<>());
		final Class<?> environmentType = Class.forName(JASS + "Jass2$CommonEnvironment");
		final Object environment = TestObjects.allocate(environmentType);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "simulation", game);
		TestObjects.set(environment, "tempRect", new Rectangle());
		TestObjects.set(environment, "war3MapViewer", viewer);
		TestObjects.set(environment, "meleeUI", ui);
		registerConversions();
		registerPlayers();
		for (final String name : NATIVES) {
			final Constructor<?> constructor = Class.forName(JASS + name).getDeclaredConstructor(environmentType);
			constructor.setAccessible(true);
			final Object[] natives = new Object[1];
			withTypes(() -> natives[0] = constructor.newInstance(environment));
			final Method register = natives[0].getClass().getDeclaredMethod("register");
			register.setAccessible(true);
			withTypes(() -> register.invoke(natives[0]));
		}
		for (final String name : VIEWER_NATIVES) {
			for (final Method method : Class.forName(JASS + name).getDeclaredMethods()) {
				if (method.getName().equals("register") && Modifier.isStatic(method.getModifiers())) {
					final Object[] values = new Object[method.getParameterTypes().length];
					values[0] = this.program;
					values[1] = viewer;
					if (values.length > 2) {
						values[2] = ui;
					}
					method.setAccessible(true);
					withTypes(() -> method.invoke(null, values));
				}
			}
		}
		this.program.getJassNativeManager().createNative("Log", (arguments, scope, triggerScope) -> {
			this.log.add(arguments.get(0).visit(StringJassValueVisitor.getInstance()));
			return null;
		});
		new SmashJassParser(new StringReader(COMMON + script)).scanAndParse("war3map.j", this.program);
		this.program.initialize();
		game.setGlobalScope(globals);
		globals.queueThread(globals.createThread("main", Collections.emptyList(), TriggerExecutionScope.EMPTY));
	}

	/** The value an integer variable of the script has now. */
	int integer(final String name) {
		return this.program.getGlobalScope().getGlobal(name).visit(IntegerJassValueVisitor.getInstance());
	}

	/** The object a handle variable of the script points at now. */
	<T> T object(final String name) {
		return this.program.getGlobalScope().getGlobal(name).visit(ObjectJassValueVisitor.<T>getInstance());
	}

	private interface Registration {
		void run() throws Exception;
	}

	/** Registers natives, and before them the handle types they ask for. */
	private void withTypes(final Registration registration) throws Exception {
		while (true) {
			try {
				registration.run();
				return;
			}
			catch (final Exception exc) {
				final Throwable cause = exc instanceof InvocationTargetException ? exc.getCause() : exc;
				final String message = String.valueOf(cause.getMessage());
				if (!message.startsWith("Unknown type: ")) {
					throw exc;
				}
				this.program.getGlobalScope().registerHandleType(message.substring("Unknown type: ".length()));
			}
		}
	}

	private HandleJassType type(final String name) {
		final GlobalScope globals = this.program.getGlobalScope();
		return globals.getTypes().containsKey(name) ? globals.getHandleType(name) : globals.registerHandleType(name);
	}

	private void registerConversions() throws Exception {
		for (final Method method : Class.forName(JASS + "ConversionNatives").getDeclaredMethods()) {
			method.setAccessible(true);
			if (method.getName().equals("registerTypingNatives")) {
				final List<Object> values = new ArrayList<>();
				values.add(this.program);
				for (final String name : ENUMS.split(",")) {
					values.add(type(name));
				}
				values.add(this.game.getGameData().getRaceManager());
				method.invoke(null, values.toArray());
			}
			else if (method.getName().equals("registerConversionAndStringNatives")) {
				method.invoke(null, this.program, null);
			}
		}
	}

	private void registerPlayers() throws Exception {
		for (final Method method : Class.forName(JASS + "ConfigNatives").getDeclaredMethods()) {
			if (method.getName().equals("register")) {
				method.setAccessible(true);
				method.invoke(null, this.program, new War3MapConfig(this.game.getGameData().getMaxPlayers()),
						type("startlocprio"), type("gametype"), type("placement"), type("gamespeed"),
						type("gamedifficulty"), type("mapdensity"), type("location"), type("player"),
						type("playercolor"), type("mapcontrol"), type("playerslotstate"), this.game,
						(Supplier<HandleIdAllocator>) this.game::getHandleIdAllocator, null);
			}
		}
	}
}
