package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Predicate;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * A game of two towns, creeps and a script in which a number decides who does what: fights, spells, harvesting,
 * building, training, revival, transports and items all go on at once. The orders of a step follow from the number,
 * the step and the game alone, so a loaded game gets the same ones.
 */
final class SeededGame extends ContinuedGameTest.Scripted {
	private static final int PASSIVE = 15;
	private static final int HOSTILE = 12;
	private static final String[] CASTS = { "AHtb", "AHbz", "AOcl", "AHwe", "Arai", "Aslo", "Abrf", "AEme", "AHfs",
			"AOeq" };
	private static final String FIGHTER = OldSaveWorld.FIGHTER.replace("bldtm=20", "bldtm=4").replace("fused=2", "fused=1")
			.replace("goldcost=100", "goldcost=20") + "\ncargoSize=1\ncanSleep=1\ncanFlee=1";
	private static final String BUILDING = String.join("\n", "isbldg=1", "defType=fort", "collision=72", "sight=900",
			"nsight=600", "targType=structure", "type=mechanical", "pathTex=own4", "race=human", "death=2",
			"preventPlace=unbuildable", "goldcost=50", "bldtm=6", "reptm=6", "goldRep=20");

	private final int seed;

	SeededGame(final int seed) {
		super("globals", "integer rounds = 0", "integer killed = 0", "hashtable table", "trigger resting", "timer tock",
				"real sum = 0", "endglobals", "native EnableTrigger takes trigger t returns nothing",
				"native DisableTrigger takes trigger t returns nothing",
				"native TriggerRegisterUnitEvent takes trigger t, unit u, unitevent e returns event",
				"native ConvertUnitEvent takes integer i returns unitevent",
				"native UnitApplyTimedLife takes unit u, integer b, real t returns nothing",
				"native SetUnitScale takes unit u, real x, real y, real z returns nothing",
				"function Add takes nothing returns nothing", "set sum = sum + GetUnitX(GetEnumUnit())", "endfunction",
				"function Down takes integer deep returns integer", "if deep == 0 then",
				"call TriggerSleepAction(GetRandomReal(0.1, 2.5))", "return GetRandomInt(1, 9)", "endif",
				"return Down(deep - 1) + deep", "endfunction",
				"function Hurt takes nothing returns nothing",
				"call SaveInteger(table, GetHandleId(GetTriggerUnit()), 1, LoadInteger(table, GetHandleId(GetTriggerUnit()), 1) + 1)",
				"endfunction", "function Rest takes nothing returns nothing",
				"call Say(\"rest \" + I2S(Down(2)))", "call DisableTrigger(resting)", "call TriggerSleepAction(1.7)",
				"call EnableTrigger(resting)", "call Say(\"rested \" + I2S(GetHandleId(GetTriggerUnit())))", "endfunction",
				"function Life takes nothing returns nothing", "local integer side = GetRandomInt(0, 2)", "local unit u",
				"local trigger t = CreateTrigger()", "if side == 2 then", "set side = 12", "endif",
				"set u = CreateUnit(Player(side), 'x001', GetRandomReal(700, 3300), GetRandomReal(700, 3300), 0)",
				"call TriggerRegisterUnitEvent(t, u, ConvertUnitEvent(52))", "call TriggerAddAction(t, function Hurt)",
				"call IssuePointOrder(u, \"attack\", GetRandomReal(700, 3300), GetRandomReal(700, 3300))",
				"call TriggerSleepAction(GetRandomReal(1, 9))",
				"call Say(\"life \" + I2S(Down(3)) + \" \" + I2S(LoadInteger(table, GetHandleId(u), 1)))",
				"if GetRandomInt(1, 2) == 1 then", "call UnitApplyTimedLife(u, 'BTLF', GetRandomReal(5, 20))", "else",
				"call KillUnit(u)", "call TriggerSleepAction(1.5)", "call RemoveUnit(u)", "endif",
				"call DestroyTrigger(t)", "set t = null", "set u = null", "endfunction",
				"function Round takes nothing returns nothing", "local group g = CreateGroup()",
				"local rect r = Rect(GetRandomReal(300, 1500), GetRandomReal(300, 1500), 2600, 2600)",
				"call GroupEnumUnitsInRect(g, r, null)", "call ForGroup(g, function Add)", "call DestroyGroup(g)",
				"set rounds = rounds + 1", "call Say(\"round \" + I2S(rounds) + \" \" + R2S(sum))",
				"call ExecuteFunc(\"Life\")", "if rounds - (rounds / 5) * 5 == 3 then", "call PauseTimer(tock)",
				"elseif rounds - (rounds / 5) * 5 == 0 then", "call ResumeTimer(tock)", "endif", "set g = null", "set r = null",
				"endfunction", "function Tock takes nothing returns nothing",
				"call Say(\"tock \" + R2S(TimerGetRemaining(tock)))", "endfunction",
				"function main takes nothing returns nothing", "call HearAllUnits()", "set table = InitHashtable()",
				"set resting = CreateTrigger()",
				"call TriggerRegisterPlayerUnitEvent(resting, Player(0), ConvertPlayerUnitEvent(20), null)",
				"call TriggerRegisterPlayerUnitEvent(resting, Player(1), ConvertPlayerUnitEvent(20), null)",
				"call TriggerAddAction(resting, function Rest)",
				"call TimerStart(CreateTimer(), 2.3, true, function Round)", "set tock = CreateTimer()",
				"call TimerStart(tock, 0.7, true, function Tock)", "endfunction");
		this.seed = seed;
	}

	@Override
	boolean needsDescribedSpells() {
		return true;
	}

	@Override
	String units() {
		final String missile = String.join("\n", "", "rangeN1=600", "Missilespeed=500", "Missilearc=0.2", "launchZ=60",
				"MissileHoming=1", "");
		return String.join("\n", "[x001]", FIGHTER, "[x004]", FIGHTER, missile, "weapTp1=missile", "[x007]", FIGHTER,
				missile, "weapTp1=mbounce", "targCount1=4", "Farea1=400", "damageLoss1=0.3", "[x008]", FIGHTER, missile,
				"weapTp1=artillery", "Farea1=50", "Harea1=100", "Qarea1=200", "Hfact1=0.5", "Qfact1=0.2",
				"splashTargs1=ground", "[x002]", FIGHTER, "acquire=0", "type=peon", "Builds=x0b2", "abilList=Ahar,Arep",
				"[x003]", FIGHTER, "acquire=0", "manaN=2000", "mana0=2000", "regenMana=5",
				"abilList=AHad," + String.join(",", CASTS), //
				"[x0z1]", FIGHTER.replace("movetp=foot", "movetp=fly"), "acquire=0", "moveHeight=200",
				"abilList=Acar,Aloa,Adro", //
				"[Xh01]", FIGHTER, "STR=22", "AGI=13", "INT=17", "Primary=STR", "manaN=100", "Propernames=First",
				"nameCount=1", "abilList=AInv", "goldcost=50", "bldtm=3", //
				"[x0h1]", BUILDING, "HP=3000", "abilList=Artn", "Trains=x002", "fmade=40", "type=townhall", //
				"[x0b1]", BUILDING, "HP=1500", "Trains=x001,x004,x007,x008,x003", "Researches=Rx01", "fmade=20",
				"Upgrade=x0b3", "[x0b3]", BUILDING, "HP=2000", "fmade=20", "Trains=x001,x004", //
				"[x0b4]", BUILDING, "HP=800", "Revive=1", //
				"[x0b2]", BUILDING, "HP=300", "weapsOn=1", "atkType1=pierce", "cool1=1", "dmgpt1=0.3", "dmgplus1=20",
				"dice1=1", "sides1=5", "targs1=ground", "acquire=700", missile, "weapTp1=missile", //
				"[x0m1]", BUILDING, "HP=1500", "abilList=Agld", "race=commoner");
	}

	@Override
	String items() {
		return new ContinuedGameTest.Items().items();
	}

	@Override
	String destructables() {
		return String.join("\n", "[xt01]", "HP=50", "targType=tree", "pathTex=own4");
	}

	@Override
	String abilities() {
		final String targets = "targs1=ground,air,structure,friend,player,neutral,organic,mechanical,tree,vuln,invu";
		return new ContinuedGameTest.Spells().abilities() + new ContinuedGameTest.Items().abilities()
				+ new ContinuedGameTest.Town().abilities().replace("\n\n", "\n")
				+ String.join("\n", "", "[Ahar]", "code=Ahar", "levels=1", "DataA1=1", "DataB1=10", "DataC1=5", "Rng1=116",
						"Dur1=0.5", "targs1=ground,tree,structure", "[Artn]", "code=Artn", "levels=1", "DataA1=1", "DataB1=1",
						"[Agld]", "code=Agld", "levels=1", "DataA1=90000", "DataB1=0.6", "DataC1=1", "[Acar]", "code=Acar",
						"levels=1", "DataA1=8", "Dur1=0.4", "Rng1=150", targets, "[Aloa]", "code=Aloa", "levels=1",
						"Rng1=250", targets, "[Adro]", "code=Adro", "levels=1", "Dur1=0.3", "Rng1=250", targets, "");
	}

	@Override
	String upgrades() {
		return new ContinuedGameTest.Town().upgrades();
	}

	@Override
	String misc() {
		return new ContinuedGameTest.Town().misc() + "\nGuardDistance=300\nMaxGuardDistance=500\nGuardReturnTime=2";
	}

	@Override
	void placed(final ContinuedGame game) {
		for (int side = 0; side < 2; side++) {
			for (int i = 0; i < 6; i++) {
				game.game.createDestructable(War3ID.fromString("xt01"), 320 + (side * 3200), 1600 + (i * 128), 0, 1, 0);
			}
		}
	}

	private static float x(final int side, final float x) {
		return side == 0 ? x : 4096 - x;
	}

	private void town(final ContinuedGame game, final int side) {
		game.game.getPlayer(side).setGold(20000);
		game.game.getPlayer(side).setLumber(5000);
		game.place("x0m1", PASSIVE, x(side, 384), 896);
		game.place("x0h1", side, x(side, 896), 896);
		game.place("x0b1", side, x(side, 896), 1408);
		game.place("x0b1", side, x(side, 896), 2048);
		game.place("x0b4", side, x(side, 512), 2560);
		game.place("x0b2", side, x(side, 1216), 1216);
		game.game.getPlayer(side).setUnitFoodMade(game.unit("x0h1", side, 0), 60);
		game.place("Xh01", side, x(side, 1200), 1700);
		game.place("x0z1", side, x(side, 1200), 2300);
		for (int i = 0; i < 6; i++) {
			game.place("x002", side, x(side, 700 + (i * 50)), 1130);
		}
		for (int i = 0; i < 4; i++) {
			game.place("x003", side, x(side, 1300), 1900 + (i * 60));
			game.place((i % 2) == 0 ? "x001" : "x004", side, x(side, 1400), 1900 + (i * 60));
		}
	}

	/** Those that can be given orders, in the order of the game's list. */
	private static List<CUnit> units(final ContinuedGame game, final Predicate<CUnit> which) {
		final List<CUnit> units = new ArrayList<>();
		for (final CUnit unit : game.game.getUnits()) {
			if (!unit.isDead() && !unit.isHidden() && !unit.isConstructingOrUpgrading() && which.test(unit)) {
				units.add(unit);
			}
		}
		return units;
	}

	private static CUnit any(final Random random, final List<CUnit> units) {
		return units.isEmpty() ? null : units.get(random.nextInt(units.size()));
	}

	private static Predicate<CUnit> type(final int side, final String... types) {
		return unit -> {
			for (final String type : types) {
				if ((unit.getPlayerIndex() == side) && unit.getTypeId().toString().equals(type)) {
					return true;
				}
			}
			return false;
		};
	}

	@Override
	void before(final int step, final ContinuedGame game) {
		if (step == 1) {
			town(game, 0);
			town(game, 1);
			for (int i = 0; i < 4; i++) {
				game.place((i % 2) == 0 ? "x001" : "x004", HOSTILE, 2000 + ((i % 2) * 100), 3300 + ((i / 2) * 100));
			}
		}
		if (step < 5) {
			return;
		}
		final Random random = new Random((this.seed * 1000003L) + step);
		if (random.nextInt(3) == 0) {
			act(game, random, random.nextInt(2));
		}
	}

	private static void act(final ContinuedGame game, final Random random, final int side) {
		final float x = 400 + random.nextInt(3300);
		final float y = 400 + random.nextInt(3300);
		final boolean queued = random.nextInt(4) == 0;
		final CUnit fighter = any(random, units(game, type(side, "x001", "x004", "x007", "x008", "Xh01")));
		final CUnit enemy = any(random, units(game, unit -> (unit.getPlayerIndex() == (1 - side)) && !unit.isBuilding()));
		final CUnit worker = any(random, units(game, type(side, "x002")));
		switch (random.nextInt(14)) {
		case 0:
			for (final CUnit unit : units(game, type(side, "x001", "x004", "x007", "x008"))) {
				if (random.nextInt(3) > 0) {
					game.order(unit, "CAbilityMove", random.nextInt(5) == 0 ? OrderIds.patrol : OrderIds.move, x, y, queued);
				}
			}
			break;
		case 1:
			for (final CUnit unit : units(game, type(side, "x001", "x004", "x007", "x008", "Xh01"))) {
				if (random.nextInt(2) > 0) {
					game.order(unit, "CAbilityAttack", OrderIds.attack, x, y, queued);
				}
			}
			break;
		case 2:
			if ((fighter != null) && (enemy != null)) {
				game.order(fighter, "CAbilityAttack", OrderIds.attack, enemy.getHandleId(), queued);
			}
			break;
		case 3:
		case 4:
		case 5: {
			final CUnit caster = any(random, units(game, type(side, "x003")));
			final int spell = random.nextInt(CASTS.length);
			if ((caster == null) || (enemy == null)
					|| (caster.getAbilityByRawcode(War3ID.fromString(CASTS[spell])) == null)) {
				break;
			}
			final int order = ((SingleOrderAbility) caster.getAbilityByRawcode(War3ID.fromString(CASTS[spell])))
					.getBaseOrderId();
			if ((spell == 0) || (spell == 2) || (spell == 5)) {
				game.order(caster, CASTS[spell], order, enemy.getHandleId(), queued);
			}
			else if ((spell == 1) || (spell > 7)) {
				game.order(caster, CASTS[spell], order, enemy.getX(), enemy.getY(), queued);
			}
			else {
				game.order(caster, CASTS[spell], order, queued);
			}
			break;
		}
		case 6: {
			final CUnit house = any(random, units(game, type(side, "x0b1", "x0b3")));
			if ((house != null) && (house.getBuildQueueTypes()[3] == null) && (game.game.getUnits().size() < 110)) {
				final boolean upgraded = house.getTypeId().toString().equals("x0b3");
				final int what = random.nextInt(upgraded ? 2 : 8);
				if (what == 6) {
					house.queueResearch(game.game, War3ID.fromString("Rx01"));
				}
				else if (what == 7) {
					if (house.getBuildQueueTypes()[0] == null) {
						house.beginUpgrade(game.game, War3ID.fromString("x0b3"));
					}
				}
				else {
					house.queueTrainingUnit(game.game,
							War3ID.fromString(new String[] { "x001", "x004", "x007", "x008", "x003", "x003" }[what]));
				}
			}
			break;
		}
		case 7: {
			final CUnit hall = any(random, units(game, type(side, "x0h1")));
			if ((hall != null) && (units(game, type(side, "x002")).size() < 8) && (hall.getBuildQueueTypes()[1] == null)) {
				hall.queueTrainingUnit(game.game, War3ID.fromString("x002"));
			}
			break;
		}
		case 8:
			if (worker != null) {
				final CUnit mine = any(random, units(game, type(PASSIVE, "x0m1")));
				final int tree = random.nextInt(12);
				if (random.nextBoolean() && !game.game.getDestructables().get(tree).isDead()) {
					game.order(worker, "Ahar", OrderIds.harvest, game.game.getDestructables().get(tree).getHandleId(), queued);
				}
				else {
					game.order(worker, "Ahar", OrderIds.harvest, mine.getHandleId(), queued);
				}
			}
			break;
		case 9:
			if ((worker != null) && (units(game, unit -> unit.isBuilding()).size() < 34)) {
				game.order(worker, "CAbilityHumanBuild", War3ID.fromString("x0b2").getValue(),
						x(side, 320 + (random.nextInt(12) * 128)), 2688 + (random.nextInt(8) * 128), queued);
			}
			break;
		case 10: {
			CUnit damaged = null;
			for (final CUnit unit : game.game.getUnits()) {
				if (!unit.isDead() && unit.isBuilding() && (unit.getPlayerIndex() == side)
						&& ((unit.getLife() < unit.getMaximumLife()) || unit.isConstructing())) {
					damaged = unit;
				}
			}
			if ((worker != null) && (damaged != null)) {
				game.order(worker, "Arep", OrderIds.repair, damaged.getHandleId(), queued);
			}
			break;
		}
		case 11: {
			final CUnit ship = any(random, units(game, type(side, "x0z1")));
			if (ship != null) {
				if ((fighter != null) && (random.nextInt(3) > 0)) {
					game.order(ship, "Aloa", OrderIds.load, fighter.getHandleId(), queued);
				}
				else {
					game.order(ship, "Adro", OrderIds.unloadall, x, y, queued);
				}
			}
			break;
		}
		case 12: {
			final CUnit altar = any(random, units(game, type(side, "x0b4")));
			CUnit hero = null;
			for (final CUnit unit : game.game.getUnits()) {
				if (unit.isDead() && unit.isHero() && (unit.getPlayerIndex() == side)
						&& unit.getHeroData().isAwaitingRevive() && !unit.getHeroData().isReviving()) {
					hero = unit;
				}
			}
			if ((altar != null) && (hero != null)) {
				altar.queueRevivingHero(game.game, hero);
			}
			else {
				final CUnit living = any(random, units(game, type(side, "Xh01")));
				if ((living != null) && (random.nextInt(6) == 0)) {
					living.kill(game.game);
				}
			}
			break;
		}
		default: {
			final CUnit hero = any(random, units(game, type(side, "Xh01")));
			if (hero == null) {
				break;
			}
			final int what = random.nextInt(4);
			if (what == 0) {
				if (game.game.getItems().size() < 12) {
					game.game.createItem(War3ID.fromString("xi0" + (1 + random.nextInt(3))), hero.getX() + 60, hero.getY());
				}
			}
			else if (what == 1) {
				for (final CItem item : game.game.getItems()) {
					if (!item.isHidden() && !item.isDead()) {
						game.order(hero, "AInv", OrderIds.getitem, item.getHandleId(), queued);
						break;
					}
				}
			}
			else {
				final int slot = random.nextInt(3);
				final CItem item = hero.getInventoryData().getItemInSlot(slot);
				if (item != null) {
					if (what == 2) {
						game.order(hero, "AInv", OrderIds.itemuse00 + slot, queued);
					}
					else {
						game.order(hero, "AInv", OrderIds.dropitem, item.getHandleId(), queued);
					}
				}
			}
			break;
		}
		}
	}

	/** The moments a game is in that a save can catch it at, by name. */
	static List<String> moments(final ContinuedGame game) {
		final Map<String, Boolean> moments = new TreeMap<>();
		for (final Object processor : (Object[]) TestObjects.get(game.game, "pathfindingProcessors")) {
			if ((processor != null) && !((List<?>) TestObjects.get(processor, "moveQueue")).isEmpty()) {
				moments.put("path search", true);
			}
		}
		for (final CUnit unit : game.game.getUnits()) {
			if (unit.isDead() && !unit.isCorpse() && !unit.isHero()) {
				moments.put("dying", true);
			}
			if (unit.isDead()) {
				continue;
			}
			if (unit.isConstructing()) {
				moments.put("building", true);
			}
			if ((unit.getBuildQueueTypes()[0] == CUnit.QueueItemType.HERO_REVIVE)) {
				moments.put("revival", true);
			}
			final Object behavior = unit.getCurrentBehavior();
			if (behavior != null) {
				final String name = behavior.getClass().getName();
				if (name.contains(".skills.") || name.contains("abilitybuilder") || name.contains("jass")) {
					moments.put("spell", true);
				}
				else if (name.contains("cargohold") || name.contains("BoardTransport")) {
					moments.put("transport", true);
				}
				else if (name.contains("harvest")) {
					moments.put("harvest", true);
				}
				else if (name.contains("inventory")) {
					moments.put("item", true);
				}
			}
		}
		if (((List<?>) TestObjects.get(game.game.getGlobalScope(), "threads")).size() > 1) {
			moments.put("trigger", true);
		}
		return new ArrayList<>(moments.keySet());
	}

	/** Two games of the same number: one never saved, one saved and loaded at those moments; where they went apart. */
	static String differences(final int seed, final int end, final int apart, final Map<String, Integer> caught)
			throws IOException {
		final ContinuedGame whole = new ContinuedGame(new SeededGame(seed));
		ContinuedGame loaded = new ContinuedGame(new SeededGame(seed));
		final Random random = new Random(seed);
		final List<String> said = new ArrayList<>();
		final Map<String, Integer> last = new TreeMap<>();
		int savedAt = 0;
		int next = 10 + random.nextInt(apart);
		for (int step = 5; step <= end; step++) {
			whole.playTo(step);
			loaded.playTo(step);
			if (whole.checksum() != loaded.checksum()) {
				return "seed " + seed + ", saved after step " + savedAt + ", other from step " + step
						+ ContinuedGame.rowDifference(whole.rows(), loaded.rows());
			}
			if ((said.size() + loaded.said.size()) != whole.said.size()) {
				return "seed " + seed + ", saved after step " + savedAt + ", other from step " + step + ContinuedGame
						.rowDifference(whole.said.subList(said.size(), whole.said.size()), loaded.said);
			}
			if (step >= next) {
				boolean save = false;
				final List<String> moments = moments(whole);
				for (final String moment : moments) {
					save |= !last.containsKey(moment) || ((step - last.get(moment)) > (apart * 6));
				}
				if (save || (step > (next + apart))) {
					for (final String moment : moments) {
						last.put(moment, step);
						caught.merge(moment, 1, Integer::sum);
					}
					said.addAll(loaded.said);
					final ContinuedGame after = loaded.savedAndLoaded();
					loaded.close();
					loaded = after;
					savedAt = step;
					next = step + 1 + random.nextInt(apart);
				}
			}
		}
		said.addAll(loaded.said);
		final String saidOther = ContinuedGame.rowDifference(whole.said, said);
		whole.close();
		loaded.close();
		return saidOther.isEmpty() ? "" : "seed " + seed + saidOther;
	}
}
