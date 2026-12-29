package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.BehaviorsAhead;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.ParseUtils;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WorldEditStrings;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightning;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;
import com.google.common.io.LittleEndianDataInputStream;
import com.google.common.io.LittleEndianDataOutputStream;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * A whole small game without any game data: all types, numbers and scripts are made up here. It is written and read
 * with the object graph, the rules and the root of a saved game, without the header, which needs a loaded map.
 * <p>
 * world-v0.6.29-hotfix1.bin beside this class was made by {@link #main}, run in the core folder of a checkout of commit
 * 84f424eb (the source of v0.6.29-hotfix1) with this file added to its tests. It is the game after {@link #STEPS}
 * steps. The data and orders below belong to that file: it names the types by their ids.
 */
public final class OldSaveWorld {
	public static final War3ID SOLDIER = War3ID.fromString("x001");
	public static final War3ID WORKER = War3ID.fromString("x002");
	public static final War3ID SHAMAN = War3ID.fromString("x003");
	public static final War3ID ARCHER = War3ID.fromString("x004");
	public static final War3ID WEAKLING = War3ID.fromString("x005");
	public static final War3ID MAGE = War3ID.fromString("x006");
	public static final War3ID HERO = War3ID.fromString("Xh01");
	public static final War3ID BARRACKS = War3ID.fromString("x0b1");
	public static final War3ID TOWER = War3ID.fromString("x0b2");
	public static final War3ID RING = War3ID.fromString("xi01");
	public static final War3ID POTION = War3ID.fromString("xi02");
	/** Not in the file; for tests that plant some. */
	public static final War3ID TREE = War3ID.fromString("xt01");
	public static final War3ID UPGRADE = War3ID.fromString("Rx01");
	static final int STEPS = 300;

	static final int CELLS = 128;
	static final int PLAYERS = 16;

	public static final String MISC = String.join("\n", "[Misc]", "AttackHalfAngle=0.5", "MaxCollisionRadius=200",
			"DecayTime=2", "BoneDecayTime=60", "DissipateTime=3", "StructureDecayTime=10", "BulletDeathTime=1",
			"CloseEnoughRange=500", "CallForHelp=600", "CreepCallForHelp=600", "AICallForHelp=600",
			"GuardDistance=600", "MaxGuardDistance=1000", "GuardReturnTime=5", "Dawn=6", "Dusk=18", "DayHours=24",
			"DayLength=480", "BuildingAngle=270", "RootAngle=225", "DamageBonusNormal=1,1.5,1,0.7,1,1,0.05,1",
			"DamageBonusPierce=2,0.75,1,0.35,1,0.5,0.05,1.5", "DamageBonusSiege=1,0.5,1,1.5,1,0.5,0.05,1.5",
			"DamageBonusMagic=1.25,0.75,2,0.35,1,0.5,0.05,1", "DamageBonusChaos=1,1,1,1,1,1,1,1",
			"DamageBonusSpells=1,1,1,1,1,0.7,0.05,1", "DamageBonusHero=1,1,1,0.5,1,1,0.05,1",
			"DamageBonusUnknown=1,1,1,1,1,1,1,1", "DefenseArmor=0.06", "EtherealDamageBonus=0,0,0,1.6,0,1.6,0",
			"NeedHeroXP=200", "NeedHeroXPFormulaA=1", "NeedHeroXPFormulaB=100", "GrantHeroXP=100,120",
			"GrantNormalXP=25", "HeroFactorXP=80,70,60", "UpkeepUsage=50,80", "UpkeepGoldTax=0,0.3",
			"UpkeepLumberTax=0,0", "MaxHeroLevel=10", "MaxUnitLevel=20", "HeroExpRange=1200", "StrAttackBonus=1",
			"StrHitPointBonus=25", "StrRegenBonus=0.05", "IntManaBonus=15", "IntRegenBonus=0.05",
			"AgiDefenseBonus=0.3", "AgiDefenseBase=-2", "AgiAttackSpeedBonus=0.02", "HeroAbilityLevelSkip=2",
			"DropItemRange=150", "GiveItemRange=150", "PickupItemRange=150", "FollowRange=300",
			"SpellCastRangeBuffer=300", "MinUnitSpeed=1", "MaxUnitSpeed=522", "MaxBldgSpeed=522");

	static final String FIGHTER = String.join("\n", "movetp=foot", "spd=270", "turnRate=0.6", "propWin=60",
			"collision=16", "weapsOn=1", "atkType1=normal", "weapTp1=normal", "cool1=1.4", "dmgpt1=0.4", "backSw1=0.4",
			"dmgplus1=11", "dice1=1", "sides1=3", "rangeN1=90", "targs1=ground,structure,item", "acquire=600",
			"targType=ground", "defType=large", "type=mechanical", "race=human", "sight=1400", "nsight=800",
			"deathType=3", "death=2", "HP=600", "regenHP=0.25", "regenType=always", "def=2", "level=2", "goldcost=100",
			"bldtm=20", "fused=2", "castpt=0.3", "castbsw=0.5", "prio=5");

	public static final String UNITS = String.join("\n", //
			"[x001]", "Name=Test Soldier", FIGHTER, "upgrades=Rx01", //
			"[x002]", "Name=Test Worker", FIGHTER, "acquire=0", "Builds=x0b1,x0b2", "abilList=Arep", //
			"[x003]", "Name=Test Shaman", FIGHTER, "acquire=0", "manaN=400", "mana0=300", "regenMana=0.7",
			"abilList=Ablo,Aslo,ANms", //
			"[x004]", "Name=Test Archer", FIGHTER, "rangeN1=500", "weapTp1=missile", "atkType1=pierce",
			"Missilespeed=600", "Missilearc=0.1", "launchZ=60", "MissileHoming=1", //
			"[x005]", "Name=Test Weakling", FIGHTER, "HP=30", "weapsOn=0", //
			"[x006]", "Name=Test Mage", FIGHTER, "weapsOn=0", "acquire=0", "manaN=400", "mana0=400",
			"abilList=AHtb,AHbz", //
			"[Xh01]", "Name=Test Hero", FIGHTER, "STR=22", "AGI=13", "INT=17", "STRplus=2.7", "AGIplus=1.5",
			"INTplus=1.8", "Primary=STR", "manaN=0", "Propernames=First,Second", "nameCount=2", "abilList=AInv",
			"heroAbilList=AHds,AHwe,AHad", //
			"[x0b1]", "Name=Test Barracks", "isbldg=1", "HP=1500", "def=5", "defType=fort", "race=human",
			"collision=72", "sight=900", "nsight=600", "goldcost=160", "lumbercost=60", "bldtm=60",
			"targType=structure", "Trains=x001,x004", "Researches=Rx01", "pathTex=own4", "fmade=10",
			"preventPlace=unbuildable", "death=2", "type=mechanical", //
			"[x0b2]", "Name=Test Tower", "isbldg=1", "HP=500", "def=5", "defType=fort", "race=human", "collision=36",
			"sight=900", "nsight=900", "goldcost=100", "lumbercost=40", "bldtm=50", "reptm=50", "goldRep=100", "lumberRep=40", "targType=structure",
			"pathTex=own4", "preventPlace=unbuildable", "death=2", "type=mechanical", "weapsOn=1",
			"atkType1=pierce", "weapTp1=missile", "cool1=1", "dmgpt1=0.3", "dmgplus1=20", "dice1=1", "sides1=5",
			"rangeN1=700", "targs1=ground", "acquire=700", "Missilespeed=900");

	public static final String ITEMS = String.join("\n", //
			"[xi01]", "Name=Test Ring", "abilList=AIde", "HP=75", "droppable=1", "sellable=1", "pawnable=1", "class=Permanent",
			"Level=1", "goldcost=100", //
			"[xi02]", "Name=Test Potion", "abilList=AIab", "HP=75", "droppable=1", "uses=2", "class=Permanent",
			"Level=1", "goldcost=50");

	public static final String TREES = String.join("\n", "[xt01]", "Name=Test Tree", "HP=50", "targType=tree",
			"pathTex=own4", "armor=Wood");

	public static final String ABILITIES = String.join("\n", //
			"[Ablo]", "code=Ablo", "levels=1", "Rng1=600", "Dur1=60", "HeroDur1=60", "Cost1=40", "Cool1=1",
			"targs1=ground,friend,self", "DataA1=0.4", "DataB1=0.25", "DataC1=0.3", "BuffID1=Bblo", //
			"[Aslo]", "code=Aslo", "levels=1", "Rng1=600", "Dur1=60", "HeroDur1=60", "Cost1=40", "Cool1=1",
			"targs1=ground,enemy", "DataA1=0.6", "DataB1=0.25", "BuffID1=Bslo", //
			"[ANms]", "code=ANms", "levels=1", "DataA1=2", "DataB1=1", "BuffID1=BNms", //
			"[AHds]", "code=AHds", "levels=3", "Dur1=30", "HeroDur1=30", "Cost1=25", "Cool1=35", "BuffID1=BHds",
			"reqLevel=1", //
			"[AHwe]", "code=AHwe", "levels=3", "Dur1=60", "HeroDur1=60", "Cost1=20", "Cool1=20", "DataA1=1",
			"UnitID1=x001", "BuffID1=BHwe", "reqLevel=1", //
			"[AHad]", "code=AHad", "levels=3", "Area1=900", "targs1=ground,friend,self", "DataA1=1.5",
			"BuffID1=BHad", "reqLevel=1", //
			"[AHtb]", "code=AHtb", "levels=1", "Rng1=1000", "Dur1=5", "HeroDur1=3", "Cost1=75", "Cool1=9",
			"DataA1=100", "Missilespeed=300", "MissileHoming=1", "targs1=ground,enemy", "BuffID1=BPSE", //
			"[AHbz]", "code=AHbz", "levels=1", "Rng1=1000", "Cost1=75", "Cool1=6", "Cast1=1", "Area1=200",
			"DataA1=6", "DataB1=30", "DataC1=6", "DataD1=0.5", "DataF1=150", "targs1=ground,enemy",
			"BuffID1=BHbd,BHbz", "EfctID1=XHbz", //
			"[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1", "DataE1=1", //
			"[AIde]", "code=AIde", "levels=1", "DataA1=3", //
			"[AIab]", "code=AIab", "levels=1", "DataA1=1", "DataB1=1", "DataC1=1", //
			"[Arep]", "code=Arep", "levels=1", "Rng1=100", "DataA1=0.35", "DataB1=1.5", "DataC1=0.15",
			"DataD1=0.6", "targs1=ground,structure,mechanical,friend,player");

	public static final String UPGRADES = String.join("\n", //
			"[Rx01]", "Name=Test Blades,Test Blades", "class=melee", "maxlevel=3", "goldbase=100", "timebase=60",
			"race=human", "effect1=ratx", "base1=2", "mod1=2");

	/** Sleeps for ever, as the loops of a computer player's script do. */
	private static final String AI_SCRIPT = String.join("\n", "native Sleep takes real seconds returns nothing",
			"globals", "integer rounds = 0", "endglobals", "function main takes nothing returns nothing", "loop",
			"set rounds = rounds + 1", "call Sleep(1.0)", "endloop", "endfunction", "");

	/** Stands for the models of all units, which a save leaves out and loading makes again. */
	static final CUnitAnimationListener ANIMATIONS = proxy(CUnitAnimationListener.class);

	final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
	public final CSimulation game;
	final List<JassAIEnvironment> ai = new ArrayList<>();

	/** The game as a map start leaves it, before anything is placed. */
	public OldSaveWorld() throws IOException {
		this("", "");
	}

	/** The same game with more types of units and abilities; the old file knows nothing of them. */
	OldSaveWorld(final String moreUnits, final String moreAbilities) throws IOException {
		final Files before = Gdx.files;
		// The spells read their descriptions from the engine's own assets.
		Gdx.files = (Files) Proxy.newProxyInstance(OldSaveWorld.class.getClassLoader(), new Class<?>[] { Files.class },
				(proxy, method, args) -> new FileHandle(new File("assets", (String) args[0])));
		try {
			this.game = createSimulation(config(), MISC, UNITS + "\n" + moreUnits, ITEMS, TREES,
					ABILITIES + "\n" + moreAbilities, UPGRADES, renderer(), FLAT);
		}
		finally {
			Gdx.files = before;
		}
		final JassProgram program = new JassProgram();
		this.game.setGlobalScope(program.getGlobalScope());
		this.game.setPlayableMapArea(this.game.getEntireMapBounds());
		TestObjects.set(this.viewer, "simulation", this.game);
		try {
			TestObjects.set(this.viewer, "worldScene",
					TestObjects.allocate(Class.forName("com.etheller.warsmash.viewer5.WorldScene")));
			startComputerPlayer(program);
		}
		catch (final Exception e) {
			throw new IOException(e);
		}
	}

	public static DataTable table(final String text) throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
		return table;
	}

	public static WarcraftData objects(final String text) throws IOException {
		final WarcraftData data = new WarcraftData((WorldEditStrings) null);
		data.add(table(text), "Profile", true);
		return data;
	}

	/** A person's and a computer's game. */
	static War3MapConfig config() {
		final War3MapConfig config = new War3MapConfig(PLAYERS);
		for (int i = 0; i < 2; i++) {
			final CBasePlayer player = config.getPlayer(i);
			player.setController(i == 0 ? CMapControl.USER : CMapControl.COMPUTER);
			player.setSlotState(CPlayerSlotState.PLAYING);
			player.setTeam(i);
		}
		return config;
	}

	public static GameDataConstants gameData() {
		final CRaceManager races = new CRaceManager();
		races.addRace("Human", 1, 1);
		races.addRace("Orc", 2, 2);
		races.build();
		return new GameDataConstants(1, races, PLAYERS, null, false, false, false, 0, false, false);
	}

	/** What the ground of a map is, by pathing cells and by the corners of its tiles. */
	interface Ground {
		short pathing(int cellX, int cellY);

		/** How many cells the map is wide and high. */
		default int cells() {
			return CELLS;
		}

		default int layer(final int column, final int row) {
			return 2;
		}

		default boolean ramp(final int column, final int row) {
			return false;
		}
	}

	static final Ground FLAT = (cellX, cellY) -> 0;
	private static byte[] flatTerrain;

	static CSimulation createSimulation(final War3MapConfig config, final String misc, final String units,
			final String items, final String destructables, final String abilities, final String upgrades,
			final SimulationRenderController renderer, final Ground ground) throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		final int cells = ground.cells();
		wpm.getSize()[0] = cells;
		wpm.getSize()[1] = cells;
		final short[] pathing = new short[cells * cells];
		for (int i = 0; i < pathing.length; i++) {
			pathing[i] = ground.pathing(i % cells, i / cells);
		}
		wpm.setPathing(pathing);
		final CPathingTextures textures = new CPathingTextures(null);
		@SuppressWarnings("unchecked")
		final Map<String, ArgbImage> known = (Map<String, ArgbImage>) TestObjects.get(textures, "textures");
		known.put("own4", footprint(4));
		known.put("yard12", yard(12, 2));
		BehaviorsAhead.handToNextWorld();
		return new CSimulation(config, 25, 1, gameData(), table(misc), objects(units), objects(items),
				objects(destructables), objects(abilities), objects(upgrades), new DataTable(StringBundle.EMPTY),
				renderer, textures, new PathingGrid(wpm, new float[] { 0, 0 }),
				terrain(ground), new Rectangle(0, 0, cells * 32, cells * 32), new Random(7), proxy(
						CommandErrorListener.class));
	}

	/** Ground that nothing walks or builds on, in cells. */
	static ArgbImage footprint(final int size) {
		final int[] cells = new int[size * size];
		Arrays.fill(cells, 0xFFFF00FF);
		return new ArgbImage(size, size, cells);
	}

	/** The same with a border that is walked on, but not built on. */
	static ArgbImage yard(final int size, final int border) {
		final int[] cells = new int[size * size];
		for (int i = 0; i < cells.length; i++) {
			final int inside = Math.min(Math.min(i % size, i / size),
					size - 1 - Math.max(i % size, i / size));
			cells[i] = inside < border ? 0xFF0000FF : 0xFFFF00FF;
		}
		return new ArgbImage(size, size, cells);
	}

	private static CTerrainData terrain(final Ground ground) throws IOException {
		if ((ground == FLAT) && (flatTerrain == null)) {
			flatTerrain = terrainFile(FLAT);
		}
		return new CTerrainData(new War3MapW3e(new LittleEndianDataInputStream(
				new ByteArrayInputStream(ground == FLAT ? flatTerrain : terrainFile(ground)))), 'L');
	}

	private static byte[] terrainFile(final Ground ground) throws IOException {
		final int corners = (ground.cells() / 4) + 1;
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes)) {
			ParseUtils.writeWar3ID(out, War3ID.fromString("W3E!"));
			out.writeInt(11);
			out.write('L');
			out.writeInt(0);
			out.writeInt(1);
			ParseUtils.writeWar3ID(out, War3ID.fromString("Xgrs"));
			out.writeInt(0);
			out.writeInt(corners);
			out.writeInt(corners);
			out.writeFloat(0);
			out.writeFloat(0);
			for (int i = 0; i < (corners * corners); i++) {
				out.writeShort(8192);
				out.writeShort(8192);
				out.write(ground.ramp(i % corners, i / corners) ? 0x10 : 0);
				out.write(0);
				out.write(ground.layer(i % corners, i / corners));
			}
		}
		return bytes.toByteArray();
	}

	/** Does nothing, whatever it is asked. */
	static <T> T proxy(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(OldSaveWorld.class.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> nothing(method, proxy, args)));
	}

	private static Object nothing(final Method method, final Object proxy, final Object[] args) {
		switch (method.getName()) {
		case "hashCode":
			return System.identityHashCode(proxy);
		case "equals":
			return proxy == args[0];
		case "toString":
			return "does nothing";
		default:
			break;
		}
		final Class<?> type = method.getReturnType();
		if (type == boolean.class) {
			return false;
		}
		if (type == float.class) {
			return 0f;
		}
		return type.isPrimitive() && (type != void.class) ? (Object) 0 : null;
	}

	/** The destructables made again for a load, by the ids they were saved with. */
	private final Map<CDestructable, Integer> savedDestructables = new IdentityHashMap<>();

	private SavedGameRules rules() {
		final SavedGameRules rules = new SavedGameRules(this.viewer, scopes(), this.ai);
		for (final CDestructable destructable : this.game.getDestructables()) {
			final Integer savedAs = this.savedDestructables.get(destructable);
			rules.nameDestructable(destructable, savedAs == null ? destructable.getHandleId() : savedAs);
		}
		return rules;
	}

	/** Makes what the simulation asks for, and draws nothing. */
	static SimulationRenderController renderer() {
		return (SimulationRenderController) Proxy.newProxyInstance(OldSaveWorld.class.getClassLoader(),
				new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
					switch (method.getName()) {
					case "createUnit": {
						final CSimulation game = (CSimulation) args[0];
						final War3ID id = (War3ID) args[1];
						final CUnit unit = game.internalCreateUnit(id, (Integer) args[2], (Float) args[3],
								(Float) args[4], (Float) args[5],
								game.getUnitData().getUnitType(id).getBuildingPathingPixelMap(), -1, -1);
						unit.setUnitAnimationListener(ANIMATIONS);
						return unit;
					}
					case "createItem":
						return ((CSimulation) args[0]).internalCreateItem((War3ID) args[1], (Float) args[2],
								(Float) args[3]);
					default:
						break;
					}
					final Class<?> type = method.getReturnType();
					if (type == SimulationRenderComponentModel.class) {
						return SimulationRenderComponentModel.DO_NOTHING;
					}
					if (type == SimulationRenderComponentLightning.class) {
						return SimulationRenderComponentLightning.DO_NOTHING;
					}
					if (type == SimulationRenderComponent.class) {
						return SimulationRenderComponent.DO_NOTHING;
					}
					return nothing(method, proxy, args);
				});
	}

	private void startComputerPlayer(final JassProgram mapProgram) throws Exception {
		final JassProgram program = new JassProgram();
		program.inheritFrom(mapProgram);
		program.getGlobalScope().registerHandleType("unit");
		final JassAIEnvironment environment = new JassAIEnvironment(program, null, null, null, this.game, 1, null);
		final Method shared = Class.forName("com.etheller.warsmash.parsers.jass.AINatives")
				.getDeclaredMethod("registerSharedCommonAIFunctions", JassProgram.class, War3MapViewer.class,
						WarsmashUI.class, CSimulation.class);
		shared.setAccessible(true);
		shared.invoke(null, program, this.viewer, null, this.game);
		new SmashJassParser(new StringReader(AI_SCRIPT)).scanAndParse("own.ai", program);
		program.initialize();
		final GlobalScope scope = program.getGlobalScope();
		scope.queueThread(scope.createThread("main", Collections.emptyList(), TriggerExecutionScope.EMPTY));
		this.game.getPlayer(1).setAiScript(environment);
		this.ai.add(environment);
	}

	/** Places both sides, gives their orders and plays up to the step the file is written after. */
	void play() {
		final CSimulation game = this.game;
		game.getPlayer(0).setGold(1000);
		game.getPlayer(0).setLumber(500);
		game.getPlayer(1).setGold(700);

		final CUnit barracks = game.createUnit(BARRACKS, 0, 1024, 1024, 270);
		game.getPlayer(0).setUnitFoodMade(barracks, 20);
		barracks.queueTrainingUnit(game, SOLDIER);
		barracks.queueTrainingUnit(game, ARCHER);
		final CUnit workshop = game.createUnit(BARRACKS, 0, 512, 1024, 270);
		workshop.queueResearch(game, UPGRADE);

		final CUnit worker = game.createUnit(WORKER, 0, 1024, 1500, 0);
		order(worker, CAbilityHumanBuild.class, TOWER.getValue(), 1280, 1536);

		final CUnit hero = game.createUnit(HERO, 0, 1500, 1024, 90);
		final CAbilityHero heroData = hero.getHeroData();
		heroData.addXp(game, hero, 600, false);
		for (final String skill : new String[] { "AHds", "AHwe", "AHad" }) {
			heroData.selectHeroSkill(game, hero, War3ID.fromString(skill));
		}
		final CAbilityInventory inventory = hero.getInventoryData();
		inventory.giveItem(game, hero, game.createItem(RING, 1500, 1024), false);
		inventory.giveItem(game, hero, game.createItem(POTION, 1500, 1024), false);
		game.createItem(RING, 2000, 600);

		final CUnit walker = game.createUnit(SOLDIER, 0, 300, 300, 0);
		order(walker, CAbilityMove.class, OrderIds.move, 3600, 3000);
		final CUnit shaman = game.createUnit(SHAMAN, 0, 2000, 2000, 0);
		order(shaman, "ANms", OrderIds.manashieldon);
		final CUnit soldier = game.createUnit(SOLDIER, 0, 2100, 2000, 0);
		final CUnit archer = game.createUnit(ARCHER, 0, 2000, 2200, 0);

		final CUnit enemy = game.createUnit(SOLDIER, 1, 2500, 2000, 180);
		final CUnit enemyArcher = game.createUnit(ARCHER, 1, 2600, 2200, 180);
		final CUnit enemyShaman = game.createUnit(SHAMAN, 1, 2700, 2000, 180);
		game.createUnit(WEAKLING, 1, 2000, 2500, 0);
		final CUnit mage = game.createUnit(MAGE, 0, 2600, 1000, 0);
		final CUnit stormMage = game.createUnit(MAGE, 0, 2700, 1200, 0);
		final CUnit victim = game.createUnit(MAGE, 1, 3400, 1000, 180);
		game.createUnit(SOLDIER, PLAYERS - 4, 3500, 3500, 0);

		// The first step lets the new units join the game; orders at a unit need its target in sight.
		step(20);
		order(shaman, "Ablo", OrderIds.bloodlust, soldier);
		order(enemyShaman, "Aslo", OrderIds.slow, soldier);
		order(archer, unit(WEAKLING, 1, 0));
		order(soldier, enemy);
		order(enemyArcher, soldier);
		order(hero, "AHds", OrderIds.divineshield);
		step(60);
		order(hero, "AHwe", OrderIds.waterelemental);
		// A bolt still in the air, and the wave of a Blizzard cut short that is still to hurt, when the file is written.
		stepTo(270);
		order(mage, "AHtb", OrderIds.thunderbolt, victim);
		stepTo(280);
		stormMage.order(game, new COrderTargetPoint(0, ability(stormMage, "AHbz").getHandleId(), OrderIds.blizzard,
				new AbilityPointTarget(3400, 1000), false), false);
		stepTo(292);
		order(stormMage, CAbilityMove.class, OrderIds.move, 2700, 1000);
		stepTo(STEPS);
	}

	CDestructable plant(final float x, final float y) {
		final CDestructable tree = this.game.internalCreateDestructable(TREE, x, y,
				this.game.getPathingGrid().createRemovablePathingOverlayTexture(x, y, 270,
						this.game.getDestructableData().getUnitType(TREE).getPathingPixelMap()),
				null);
		((PathingGrid.RemovablePathingMapInstance) TestObjects.get(tree, "pathingInstance")).add();
		return tree;
	}

	public void step(final int count) {
		for (int i = 0; i < count; i++) {
			this.game.update();
		}
	}

	private void stepTo(final int tick) {
		step(tick - this.game.getGameTurnTick());
	}

	private static CAbility ability(final CUnit unit, final Class<? extends CAbility> type) {
		for (final CAbility ability : unit.getAbilities()) {
			if (type.isInstance(ability)) {
				return ability;
			}
		}
		throw new IllegalStateException(unit.getTypeId() + " has no " + type);
	}

	private static CAbility ability(final CUnit unit, final String alias) {
		return unit.getAbilityByRawcode(War3ID.fromString(alias));
	}

	private void order(final CUnit unit, final Class<? extends CAbility> ability, final int order, final float x,
			final float y) {
		unit.order(this.game, new COrderTargetPoint(unit.getPlayerIndex(), ability(unit, ability).getHandleId(), order,
				new AbilityPointTarget(x, y), false), false);
	}

	private void order(final CUnit unit, final String ability, final int order) {
		unit.order(this.game, new COrderNoTarget(unit.getPlayerIndex(), ability(unit, ability).getHandleId(), order,
				false), false);
	}

	void order(final CUnit unit, final String ability, final int order, final CUnit target) {
		unit.order(this.game, new COrderTargetWidget(unit.getPlayerIndex(), ability(unit, ability).getHandleId(),
				order, target.getHandleId(), false), false);
	}

	private void order(final CUnit unit, final CUnit target) {
		unit.order(this.game, new COrderTargetWidget(unit.getPlayerIndex(),
				ability(unit, CAbilityAttack.class).getHandleId(), OrderIds.attack, target.getHandleId(), false),
				false);
	}

	private List<GlobalScope> scopes() {
		final List<GlobalScope> scopes = new ArrayList<>();
		scopes.add(this.game.getGlobalScope());
		for (final JassAIEnvironment environment : this.ai) {
			scopes.add(environment.getGlobalScope());
		}
		return scopes;
	}

	static Object allocate(final String nestedClass) throws IOException {
		try {
			final Constructor<?> constructor = Class.forName(SavedGame.class.getName() + "$" + nestedClass)
					.getDeclaredConstructor();
			constructor.setAccessible(true);
			return constructor.newInstance();
		}
		catch (final ReflectiveOperationException e) {
			throw new IOException(e);
		}
	}

	/** The table and the bodies of the objects, both packed, as they follow the header in a saved game. */
	byte[] save() throws IOException {
		final Object root = allocate("Root");
		TestObjects.set(root, "simulation", this.game);
		TestObjects.set(root, "aiEnvironments", this.ai);
		final List<Object> scopes = new ArrayList<>();
		for (final GlobalScope scope : scopes()) {
			final Object threads = allocate("ScopeThreads");
			TestObjects.set(threads, "globals", scope.getIndexedGlobals());
			TestObjects.set(threads, "threads", scope.getThreads());
			TestObjects.set(threads, "newThreads", scope.getNewThreads());
			TestObjects.set(threads, "triggerQueue", scope.getTriggerQueue());
			TestObjects.set(threads, "runningTriggerQueue", scope.getRunningTriggerQueue());
			scopes.add(threads);
		}
		TestObjects.set(root, "scopes", scopes);
		this.game.beginSave();
		final ByteArrayOutputStream bodies = new ByteArrayOutputStream();
		final byte[] table;
		try (DataOutputStream out = new DataOutputStream(bodies)) {
			final SavedObjectGraph.Writer writer = new SavedObjectGraph.Writer(
					rules(), out);
			this.game.getHandleIdAllocator().beginSave();
			writer.writeRoot(root);
			table = writer.finishTable();
		}
		this.game.endSave();
		final ByteArrayOutputStream file = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(file))) {
			out.writeInt(table.length);
			out.write(table);
			bodies.writeTo(out);
		}
		return file.toByteArray();
	}

	/** Reads such a file in place of this game's own state, in the order a game is loaded. */
	void load(final byte[] file, final int formatVersion, final CSimulation saved) throws IOException {
		// They exist before the state is read, as in the real load.
		for (final CDestructable destructable : saved.getDestructables()) {
			final CDestructable again = this.game.internalCreateDestructable(destructable.getDestType().getTypeId(), destructable.getX(),
					destructable.getY(), null, null);
			again.setUnitAnimationListener(ANIMATIONS);
			this.savedDestructables.put(again, destructable.getHandleId());
		}
		load(file, formatVersion);
		this.savedDestructables.clear();
	}

	void load(final byte[] file, final int formatVersion) throws IOException {
		final Object root;
		try (DataInputStream in = new DataInputStream(new GZIPInputStream(new ByteArrayInputStream(file)))) {
			final byte[] table = new byte[in.readInt()];
			in.readFully(table);
			SavedObjectGraph.checkClassesMatch(table, formatVersion);
			root = new SavedObjectGraph.Reader(rules(), table, in, formatVersion).readRoot();
		}
		final List<?> threads = (List<?>) TestObjects.get(root, "scopes");
		final List<GlobalScope> scopes = scopes();
		for (int i = 0; i < scopes.size(); i++) {
			scopes.get(i).restoreThreads(list(threads.get(i), "threads"), list(threads.get(i), "newThreads"),
					(ArrayDeque<?>) TestObjects.get(threads.get(i), "triggerQueue"),
					(ArrayDeque<?>) TestObjects.get(threads.get(i), "runningTriggerQueue"));
		}
		for (final JassAIEnvironment environment : this.ai) {
			this.game.getPlayer(1).setAiScript(environment);
		}
		this.game.destructablesRestored();
		for (final CUnit unit : this.game.getUnitsIncludingNew()) {
			unit.setUnitAnimationListener(ANIMATIONS);
		}
	}

	@SuppressWarnings("unchecked")
	static <T> List<T> list(final Object owner, final String field) {
		return (List<T>) TestObjects.get(owner, field);
	}

	CUnit unit(final War3ID type, final int player, final int index) {
		int found = 0;
		for (final CUnit unit : this.game.getUnits()) {
			if (unit.getTypeId().equals(type) && (unit.getPlayerIndex() == player) && (found++ == index)) {
				return unit;
			}
		}
		throw new IllegalStateException("no unit " + type + " " + index + " of player " + player);
	}

	/** How often the computer player's script went round its loop. */
	int scriptRounds() {
		return this.ai.get(0).getGlobalScope().getAssignableGlobal("rounds").getValue()
				.visit(IntegerJassValueVisitor.getInstance());
	}

	/** The main values of the game, a line for each player and unit. */
	String describe() {
		final StringBuilder text = new StringBuilder();
		text.append("tick ").append(this.game.getGameTurnTick()).append('\n');
		for (int i = 0; i < 2; i++) {
			text.append("player ").append(i).append(" gold ").append(this.game.getPlayer(i).getGold())
					.append(" lumber ").append(this.game.getPlayer(i).getLumber()).append(" food ")
					.append(this.game.getPlayer(i).getFoodUsed()).append('/')
					.append(this.game.getPlayer(i).getFoodCap()).append('\n');
		}
		for (final CUnit unit : this.game.getUnits()) {
			text.append(unit.getTypeId()).append(" of ").append(unit.getPlayerIndex()).append(" at ")
					.append(unit.getX()).append(' ').append(unit.getY()).append(" life ").append(unit.getLife())
					.append('/').append(unit.getMaximumLife()).append(" mana ").append(unit.getMana()).append('/')
					.append(unit.getMaximumMana()).append(" speed ").append(unit.getSpeed());
			for (final CAbility ability : unit.getAbilities()) {
				text.append(' ').append(ability.getAlias());
			}
			if (unit.isConstructing()) {
				text.append(" built ").append(unit.getConstructionProgress());
			}
			if (unit.isBuildQueueActive()) {
				text.append(" queue ").append(unit.getBuildQueue()[0]).append(' ').append(unit.getBuildQueue()[1])
						.append(" trained ").append(unit.getConstructionProgress());
			}
			if (unit.getHeroData() != null) {
				text.append(" level ").append(unit.getHeroData().getHeroLevel()).append(" xp ")
						.append(unit.getHeroData().getXp());
				for (int slot = 0; slot < 6; slot++) {
					final CItem item = unit.getInventoryData().getItemInSlot(slot);
					if (item != null) {
						text.append(" item ").append(item.getTypeId()).append('x').append(item.getCharges());
					}
				}
			}
			text.append('\n');
		}
		return text.append("items ").append(this.game.getItems().size()).append('\n').toString();
	}

	/** Writes the file that the code this runs with makes of the game to the path given, and prints what is in it. */
	public static void main(final String[] args) throws IOException {
		final OldSaveWorld world = new OldSaveWorld();
		world.play();
		java.nio.file.Files.write(new File(args[0]).toPath(), world.save());
		System.out.print(world.describe());
	}
}
