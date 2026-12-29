package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.parsers.lua.LuaEnvironment;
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
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.NoRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;
import com.google.common.io.LittleEndianDataInputStream;
import com.google.common.io.LittleEndianDataOutputStream;

/**
 * A battle of two players for timing the simulation step. All types and numbers are made up. A fifth of the units
 * stand at home, a quarter walks in groups of twelve, two fifths fight along a front with auras, slows and missiles,
 * and the rest gather gold and lumber.
 */
public class StepBenchWorld {
	private static final int CELLS = 384;
	private static final int PLAYERS = 16;
	public static final float SIZE = CELLS * 32;
	private static final int GROUP = 12;
	/** Steps between two orders to a walking group. */
	private static final int WALK_STEPS = 160;
	/** Steps between two bolts of a mage. */
	private static final int BOLT_STEPS = 200;

	public static final War3ID SOLDIER = War3ID.fromString("x001");
	public static final War3ID ARCHER = War3ID.fromString("x002");
	private static final War3ID SHAMAN = War3ID.fromString("x003");
	private static final War3ID MAGE = War3ID.fromString("x004");
	static final War3ID WORKER = War3ID.fromString("x005");
	static final War3ID HERO = War3ID.fromString("Xh01");
	/** For maps with a script: a runner without a weapon, a tower and a flying unit a script moves as its missile. */
	public static final War3ID RUNNER = War3ID.fromString("x006");
	public static final War3ID TOWER = War3ID.fromString("x0t1");
	public static final War3ID CARRIER = War3ID.fromString("x007");
	/** Whose missiles are long on their way. */
	static final War3ID GUNNER = War3ID.fromString("x008");
	/** Who does not fall. */
	static final War3ID GUARD = War3ID.fromString("x009");
	static final War3ID HALL = War3ID.fromString("x0b1");
	static final War3ID MINE = War3ID.fromString("x0m1");
	private static final War3ID TREE = War3ID.fromString("XTlt");

	private static final String MISC = String.join("\n", "[Misc]", "AttackHalfAngle=0.5", "MaxCollisionRadius=200",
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

	private static final String FIGHTER = String.join("\n", "movetp=foot", "spd=270", "turnRate=0.6", "propWin=60",
			"collision=16", "weapsOn=1", "atkType1=normal", "weapTp1=normal", "cool1=1.4", "dmgpt1=0.4", "backSw1=0.4",
			"dmgplus1=11", "dice1=1", "sides1=3", "rangeN1=90", "targs1=ground,structure,item", "acquire=600",
			"targType=ground", "defType=large", "race=human", "sight=1400", "nsight=800", "deathType=3", "death=2",
			"HP=900", "regenHP=0.25", "regenType=always", "def=2", "level=2", "goldcost=100", "bldtm=20", "fused=2",
			"castpt=0.3", "castbsw=0.5", "prio=5");

	private static final String UNITS = String.join("\n", //
			"[x001]", "Name=Bench Soldier", FIGHTER, //
			"[x002]", "Name=Bench Archer", FIGHTER, "rangeN1=500", "weapTp1=missile", "atkType1=pierce",
			"Missilespeed=600", "Missilearc=0.1", "launchZ=60", "MissileHoming=1", //
			"[x003]", "Name=Bench Shaman", FIGHTER, "rangeN1=400", "weapTp1=missile", "Missilespeed=600",
			"MissileHoming=1", "manaN=9000", "mana0=9000", "regenMana=5", "abilList=Ablo,Aslo", //
			"[x004]", "Name=Bench Mage", FIGHTER, "rangeN1=400", "weapTp1=missile", "Missilespeed=600",
			"MissileHoming=1", "manaN=9000", "mana0=9000", "regenMana=5", "abilList=AHtb", //
			"[x005]", "Name=Bench Worker", FIGHTER, "acquire=0", "abilList=Ahar", //
			"[x006]", "Name=Bench Runner", FIGHTER, "weapsOn=0", "acquire=0", "HP=90000", "sight=600", //
			"[x008]", "Name=Bench Gunner", FIGHTER, "HP=9000000", "rangeN1=900", "acquire=900", "weapTp1=missile",
			"Missilespeed=200", "MissileHoming=1", //
			"[x009]", "Name=Bench Guard", FIGHTER, "HP=9000000", //
			"[x007]", "Name=Bench Carrier", FIGHTER, "HP=9000000", "weapsOn=0", "acquire=0", "movetp=fly", "moveHeight=60",
			"targType=air", "spd=522", "sight=0", "nsight=0", //
			"[x0t1]", "Name=Bench Tower", FIGHTER, "isbldg=1", "movetp=", "spd=0", "collision=72", "rangeN1=700",
			"acquire=700", "weapTp1=missile", "Missilespeed=900", "MissileHoming=1", "targType=structure",
			"pathTex=own4", "preventPlace=unbuildable", "type=mechanical", //
			"[Xh01]", "Name=Bench Hero", FIGHTER, "STR=22", "AGI=13", "INT=17", "STRplus=2.7", "AGIplus=1.5",
			"INTplus=1.8", "Primary=STR", "manaN=0", "HP=4000", "Propernames=First,Second", "nameCount=2",
			"heroAbilList=AHad", //
			"[x0b1]", "Name=Bench Hall", "isbldg=1", "HP=1500", "def=5", "defType=fort", "race=human",
			"collision=72", "sight=900", "nsight=600", "targType=structure", "pathTex=own4",
			"preventPlace=unbuildable", "death=2", "type=mechanical", "abilList=Artn", //
			"[x0m1]", "Name=Bench Mine", "isbldg=1", "HP=1500", "race=other", "collision=72", "sight=0", "nsight=0",
			"targType=structure", "pathTex=own4", "preventPlace=unbuildable", "death=2", "type=mechanical",
			"abilList=Agld,Avul");

	private static final String ABILITIES = String.join("\n", //
			"[Ablo]", "code=Ablo", "levels=1", "Rng1=600", "Dur1=20", "HeroDur1=20", "Cost1=1", "Cool1=1",
			"targs1=ground,friend,self", "DataA1=0.4", "DataB1=0.25", "DataC1=0.3", "BuffID1=Bblo", //
			"[Aslo]", "code=Aslo", "levels=1", "Rng1=600", "Dur1=10", "HeroDur1=10", "Cost1=1", "Cool1=1",
			"targs1=ground,enemy", "DataA1=0.6", "DataB1=0.25", "BuffID1=Bslo", //
			"[AHad]", "code=AHad", "levels=3", "Area1=900", "targs1=ground,friend,self", "DataA1=1.5",
			"BuffID1=BHad", "reqLevel=1", //
			"[AHtb]", "code=AHtb", "levels=1", "Rng1=1000", "Dur1=1", "HeroDur1=1", "Cost1=1", "Cool1=9",
			"DataA1=20", "Missilespeed=600", "MissileHoming=1", "targs1=ground,enemy", "BuffID1=BPSE", //
			"[Ahar]", "code=Ahar", "levels=1", "Rng1=116", "Dur1=1", "DataA1=1", "DataB1=10", "DataC1=10",
			"targs1=tree", //
			"[Agld]", "code=Agld", "levels=1", "DataA1=1000000", "DataB1=1", "DataC1=1", //
			"[Avul]", "code=Avul", "levels=1", //
			"[Artn]", "code=Artn", "levels=1", "DataA1=1", "DataB1=1");

	private static final String TREES = String.join("\n", "[XTlt]", "Name=Bench Tree", "HP=50", "targType=tree",
			"armor=wood", "pathTex=own4");

	/** A walking group and the two places it goes between. */
	private static final class Walkers {
		private final List<CUnit> units = new ArrayList<>();
		private float fromX;
		private float fromY;
		private float toX;
		private float toY;
	}

	/** One who fights along the front and where it began. */
	private static final class Fighter {
		private final int number;
		private final int player;
		private final float x;
		private final float y;
		private CUnit unit;

		private Fighter(final int number, final int player, final float x, final float y) {
			this.number = number;
			this.player = player;
			this.x = x;
			this.y = y;
		}
	}

	private final List<Fighter> fighters = new ArrayList<>();
	private int replaced;
	public final CSimulation game;
	/** Of a map with a Lua script. */
	public LuaEnvironment lua;
	private CRaceManager races;
	private final ArgbImage footprint = square(4);
	private PathingGrid pathing;
	private final List<Walkers> groups = new ArrayList<>();
	private final List<CUnit> mages = new ArrayList<>();
	private final List<CUnit> gatherers = new ArrayList<>();
	private final List<CWidget> gathered = new ArrayList<>();
	private final Random placing = new Random(11);

	public StepBenchWorld(final int units) throws IOException {
		this();
		for (int player = 0; player < 2; player++) {
			place(player, units / 2);
		}
		// New units join the game in the first step.
		this.game.update();
		for (int i = 0; i < this.gatherers.size(); i++) {
			final CUnit worker = this.gatherers.get(i);
			order(worker, CAbilityHarvest.class, OrderIds.harvest, this.gathered.get(i));
		}
	}

	/** The same map with nobody on it. */
	public StepBenchWorld() throws IOException {
		this("", "");
	}

	/** The same with one more type that fights, or none, and more kinds of abilities, as rows of their data. */
	StepBenchWorld(final String moreFighter, final String moreAbilities) throws IOException {
		final Files before = Gdx.files;
		// The spells read their descriptions from the engine's own assets.
		Gdx.files = (Files) Proxy.newProxyInstance(StepBenchWorld.class.getClassLoader(),
				new Class<?>[] { Files.class }, (proxy, method, args) -> new FileHandle(
						new File("assets", (String) args[0])));
		try {
			this.game = createSimulation(moreFighter.isEmpty() ? "" : "[" + moreFighter + "]\nName=Bench Other\n" + FIGHTER,
					moreAbilities);
		}
		finally {
			Gdx.files = before;
		}
		this.game.setGlobalScope(new JassProgram().getGlobalScope());
		this.game.setPlayableMapArea(this.game.getEntireMapBounds());
	}

	static boolean hasAbility(final String code) {
		return ABILITIES.contains("[" + code + "]");
	}

	public CRaceManager getRaces() {
		return this.races;
	}

	private static ArgbImage square(final int size) {
		final int[] footprint = new int[size * size];
		Arrays.fill(footprint, 0xFFFF00FF);
		return new ArgbImage(size, size, footprint);
	}

	private static DataTable table(final String text) throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
		return table;
	}

	private static WarcraftData objects(final String text) throws IOException {
		final WarcraftData data = new WarcraftData((WorldEditStrings) null);
		data.add(table(text), "Profile", true);
		return data;
	}

	private CSimulation createSimulation(final String moreUnits, final String moreAbilities) throws IOException {
		final CRaceManager races = new CRaceManager();
		this.races = races;
		races.addRace("Human", 1, 1);
		races.addRace("Orc", 2, 2);
		races.build();
		final War3MapConfig config = new War3MapConfig(PLAYERS);
		for (int i = 0; i < 2; i++) {
			final CBasePlayer player = config.getPlayer(i);
			player.setController(CMapControl.USER);
			player.setSlotState(CPlayerSlotState.PLAYING);
			player.setTeam(i);
		}
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(new short[CELLS * CELLS]);
		this.pathing = new PathingGrid(wpm, new float[] { 0, 0 });
		final CPathingTextures textures = new CPathingTextures(null);
		@SuppressWarnings("unchecked")
		final Map<String, ArgbImage> known = (Map<String, ArgbImage>) TestObjects.get(textures, "textures");
		known.put("own4", this.footprint);
		BehaviorsAhead.handToNextWorld();
		return new CSimulation(config, 25, 1,
				new GameDataConstants(1, races, PLAYERS, null, false, false, false, 0, false, false), table(MISC),
				objects(UNITS + "\n" + moreUnits), objects(""), objects(TREES), objects(ABILITIES + "\n" + moreAbilities), objects(""),
				new DataTable(StringBundle.EMPTY), new NoRenderController(world()), textures, this.pathing, terrain(),
				new Rectangle(0, 0, SIZE, SIZE), new Random(7), proxy(CommandErrorListener.class));
	}

	private static CTerrainData terrain() throws IOException {
		final int corners = (CELLS / 4) + 1;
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
				out.write(0);
				out.write(0);
				out.write(2);
			}
		}
		return new CTerrainData(
				new War3MapW3e(new LittleEndianDataInputStream(new ByteArrayInputStream(bytes.toByteArray()))), 'L');
	}

	private static Object nothing(final Method method, final Object proxy, final Object[] args) {
		final Class<?> type = method.getReturnType();
		if (method.getName().equals("hashCode")) {
			return System.identityHashCode(proxy);
		}
		if (method.getName().equals("equals")) {
			return proxy == args[0];
		}
		if (type == boolean.class) {
			return false;
		}
		if (type == float.class) {
			return 0f;
		}
		return type.isPrimitive() && (type != void.class) ? (Object) 0 : null;
	}

	private static <T> T proxy(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(StepBenchWorld.class.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> nothing(method, proxy, args)));
	}

	/** Makes the units and trees, and is asked for nothing else. */
	private SimulationRenderController world() {
		return (SimulationRenderController) Proxy.newProxyInstance(StepBenchWorld.class.getClassLoader(),
				new Class<?>[] { SimulationRenderController.class }, (proxy, method, args) -> {
					if (method.getName().equals("createUnit")) {
						final CSimulation simulation = (CSimulation) args[0];
						final War3ID id = (War3ID) args[1];
						final CUnit unit = simulation.internalCreateUnit(id, (Integer) args[2], (Float) args[3],
								(Float) args[4], (Float) args[5],
								simulation.getUnitData().getUnitType(id).getBuildingPathingPixelMap(), -1, -1);
						unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
						return unit;
					}
					return nothing(method, proxy, args);
				});
	}

	private void place(final int player, final int count) {
		final float side = player == 0 ? 1 : -1;
		final float middle = SIZE / 2;
		final float home = middle - (side * 4600);
		final int standing = count / 5;
		final int walking = count / 4;
		final int fighting = (count * 2) / 5;
		final int gathering = count - standing - walking - fighting;

		for (int i = 0; i < standing; i++) {
			unit(i % 3 == 0 ? ARCHER : SOLDIER, player, (home - (side * 600)) + (side * (i / 25) * 90),
					600 + ((i % 25) * 90));
		}
		for (int i = 0; i < walking; i++) {
			if ((i % GROUP) == 0) {
				final Walkers group = new Walkers();
				final int number = i / GROUP;
				group.fromX = home + (side * 600);
				group.fromY = 700 + (number * 330);
				group.toX = home + (side * 2300);
				group.toY = group.fromY + ((number & 1) == 0 ? 900 : 200);
				this.groups.add(group);
			}
			final Walkers group = this.groups.get(this.groups.size() - 1);
			group.units.add(unit(SOLDIER, player, group.fromX + ((i % 4) * 70), group.fromY + (((i % GROUP) / 4) * 70)));
		}
		for (int i = 0; i < fighting; i++) {
			final int row = i / 40;
			final float x = middle - (side * (120 + (row * 80)));
			final float y = 1200 + ((i % 40) * 240);
			final Fighter fighter = new Fighter(i, player, x, y);
			fight(fighter);
			this.fighters.add(fighter);
		}
		for (int base = 0; (base * 30) < gathering; base++) {
			gatherers(player, side, home, 8200 - (base * 1500), Math.min(30, gathering - (base * 30)));
		}
	}

	private void fight(final Fighter fighter) {
		final int i = fighter.number;
		final int player = fighter.player;
		final float x = fighter.x;
		final float y = fighter.y;
		switch (i % 10) {
		case 3:
			fighter.unit = unit(SHAMAN, player, x, y);
			final CAbility spell = fighter.unit
					.getAbilityByRawcode(War3ID.fromString((i % 20) == 3 ? "Ablo" : "Aslo"));
			((CAutocastAbility) spell).setAutoCastOn(this.game, fighter.unit, true, false);
			break;
		case 5:
			if ((i % 20) == 5) {
				fighter.unit = unit(HERO, player, x, y);
				fighter.unit.getHeroData().selectHeroSkill(this.game, fighter.unit, War3ID.fromString("AHad"));
			}
			else {
				fighter.unit = unit(MAGE, player, x, y);
				this.mages.add(fighter.unit);
			}
			break;
		default:
			fighter.unit = unit((i % 3) == 0 ? ARCHER : SOLDIER, player, x, y);
			break;
		}
	}

	/** Puts a new unit in the place of every fighter that died and makes felled trees whole, for a battle without end. */
	void replaceLosses() {
		for (final Fighter fighter : this.fighters) {
			if (fighter.unit.isDead()) {
				this.mages.remove(fighter.unit);
				fight(fighter);
				this.replaced++;
			}
		}
		for (final CWidget widget : this.gathered) {
			if (widget instanceof CDestructable) {
				widget.setLife(this.game, 50);
			}
		}
	}

	int getReplaced() {
		return this.replaced;
	}

	/** A hall with a gold mine on one side and a wood on the other, and its workers. */
	private void gatherers(final int player, final float side, final float x, final float y, final int count) {
		unit(HALL, player, x, y);
		final CUnit mine = unit(MINE, PLAYERS - 1, x - (side * 500), y);
		final List<CDestructable> trees = new ArrayList<>();
		for (int i = 0; i < 36; i++) {
			trees.add(tree(x + (side * (500 + ((i / 6) * 128))), (y - 320) + ((i % 6) * 128)));
		}
		for (int i = 0; i < count; i++) {
			this.gatherers.add(unit(WORKER, player, x + ((i % 6) * 60), y + 200 + ((i / 6) * 60)));
			this.gathered.add((i % 3) == 0 ? mine : trees.get(i % 6));
		}
	}

	CDestructable tree(final float x, final float y) {
		final RemovablePathingMapInstance standing = this.pathing.blitRemovablePathingOverlayTexture(x, y, 0,
				this.footprint);
		return this.game.internalCreateDestructable(TREE, x, y, standing, null);
	}

	public CUnit unit(final War3ID type, final int player, final float x, final float y) {
		return this.game.createUnit(type, player, x, y, this.placing.nextInt(360));
	}

	/** Gives this step's orders, then runs it. */
	public void step() {
		order();
		this.game.update();
	}

	/** The orders that fall on the coming step; a client's own, not part of the simulation. */
	public void order() {
		final int tick = this.game.getGameTurnTick();
		for (int i = 0; i < this.groups.size(); i++) {
			final int since = tick + (i * 7);
			if ((since % WALK_STEPS) == 0) {
				final Walkers group = this.groups.get(i);
				final boolean out = ((since / WALK_STEPS) & 1) == 0;
				for (final CUnit unit : group.units) {
					if (!unit.isDead()) {
						order(unit, CAbilityMove.class, OrderIds.move, out ? group.toX : group.fromX,
								out ? group.toY : group.fromY);
					}
				}
			}
		}
		for (int i = 0; i < this.mages.size(); i++) {
			final CUnit mage = this.mages.get(i);
			if ((((tick + (i * 13)) % BOLT_STEPS) == 0) && !mage.isDead()) {
				final CUnit target = nearestEnemy(mage);
				if (target != null) {
					mage.order(this.game,
							new COrderTargetWidget(mage.getPlayerIndex(),
									mage.getAbilityByRawcode(War3ID.fromString("AHtb")).getHandleId(),
									OrderIds.thunderbolt, target.getHandleId(), false),
							false);
				}
			}
		}
	}

	private CUnit nearestEnemy(final CUnit of) {
		CUnit nearest = null;
		for (final CUnit unit : this.game.getUnits()) {
			if ((unit.getPlayerIndex() == (1 - of.getPlayerIndex())) && !unit.isDead()
					&& ((nearest == null) || (of.distance(unit) < of.distance(nearest)))) {
				nearest = unit;
			}
		}
		return nearest;
	}

	private static CAbility ability(final CUnit unit, final Class<? extends CAbility> type) {
		for (final CAbility ability : unit.getAbilities()) {
			if (type.isInstance(ability)) {
				return ability;
			}
		}
		throw new IllegalStateException(unit.getTypeId() + " has no " + type);
	}

	private void order(final CUnit unit, final Class<? extends CAbility> ability, final int order, final float x,
			final float y) {
		unit.order(this.game, new COrderTargetPoint(unit.getPlayerIndex(), ability(unit, ability).getHandleId(), order,
				new AbilityPointTarget(x, y), false), false);
	}

	private void order(final CUnit unit, final Class<? extends CAbility> ability, final int order,
			final CWidget target) {
		unit.order(this.game, new COrderTargetWidget(unit.getPlayerIndex(), ability(unit, ability).getHandleId(),
				order, target.getHandleId(), false), false);
	}

	/** What goes on now, for a look at whether the battle is still one. */
	public String describe() {
		int alive = 0;
		int moving = 0;
		int attacking = 0;
		int buffed = 0;
		for (final CUnit unit : this.game.getUnits()) {
			if (unit.isDead()) {
				continue;
			}
			alive++;
			if (unit.isMoving()) {
				moving++;
			}
			if ((unit.getCurrentBehavior() != null)
					&& (unit.getCurrentBehavior().getHighlightOrderId() == OrderIds.attack)) {
				attacking++;
			}
			for (final CAbility ability : unit.getAbilities()) {
				if (ability.getAbilityCategory() == CAbilityCategory.BUFF) {
					buffed++;
					break;
				}
			}
		}
		return "alive " + alive + " moving " + moving + " attacking " + attacking + " buffed " + buffed + " missiles "
				+ ((List<?>) TestObjects.get(this.game, "projectiles")).size() + " gold "
				+ this.game.getPlayer(0).getGold() + " lumber " + this.game.getPlayer(0).getLumber();
	}
}
