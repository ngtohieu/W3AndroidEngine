package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.InstructionCodeJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.RemovablePathingMapInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * Two computer players that live by their workers: they mine, fell trees, build, train, expand, bring heroes that learn
 * and cast and pick up items, and fight creeps and each other through day and night, with made-up units on made-up maps.
 * Watched for: what stands idle for ever, what is ordered over and over, and what grows without end.
 */
class ComputerPlayersEconomyTest {
	private static final int SECOND = ComputerPlayersEnduranceTest.SECOND;
	private static final float SIZE = ComputerPlayersEnduranceTest.SIZE;
	private static final int CREEPS = 12;
	private static final int NEUTRAL = 15;
	private static final String BUILDING_LISTS = ComputerPlayersEnduranceTest.EMPTY_LISTS;
	private static final String SKILLS = "function Skill takes nothing returns integer\n"
			+ "local integer level = GetHeroLevelAI()\nif level == 6 then\nreturn 'AHtc'\nendif\n"
			+ "if level == 1 or level == 3 or level == 5 then\nreturn 'AHwe'\nendif\nreturn 'AOcl'\nendfunction\n";

	private static int id(final String id) {
		return War3ID.fromString(id).getValue();
	}

	private static String with(final String unit, final String... fields) {
		String changed = unit;
		for (final String field : fields) {
			final String key = field.substring(0, field.indexOf('=') + 1);
			changed = changed.replaceAll("(?m)^" + key + ".*\n", "") + field + "\n";
		}
		return changed;
	}

	private static String building(final String id, final int life, final int gold, final int lumber, final int time,
			final int food, final String texture, final String... fields) {
		return with("[" + id + "]\nName=" + id + "\nrace=human\nisbldg=1\nHP=" + life + "\nregenType=none\ncollision=72"
				+ "\ntargType=structure\ndefType=fort\nsight=900\nnsight=600\ntype=_\ndeathType=2\ndeath=1\ntargs1=_\ngoldcost="
				+ gold + "\nlumbercost=" + lumber + "\nbldtm=" + time + "\ngoldRep=" + gold + "\nlumberRep=" + lumber
				+ "\nreptm=" + time + "\nfmade=" + food + "\npathTex=" + texture
				+ "\npreventPlace=unwalkable,unbuildable\nrequirePlace=_\n" + BUILDING_LISTS, fields);
	}

	private static String units() {
		return ComputerPlayersEnduranceTest.units().replaceAll("(?s)\\[hall\\].*", "").replace("goldcost=100\n",
				"goldcost=150\nlumbercost=20\nfused=2\ncargoSize=1\n")
				+ with(ComputerPlayersEnduranceTest.unit("work", 220, 190, 16, 5, 90, 2f, false), "type=peon",
						"goldcost=75", "bldtm=15", "fused=1", "Builds=hall,barr,altr,farm", "abilList=Ahar,Arep", "level=1")
				+ with(ComputerPlayersEnduranceTest.unit("hc01", 290, 270, 16, 8, 600, 2f, false), "goldcost=135",
						"abilList=Ahea", "auto=Ahea", "manaN=200", "mana0=75", "regenMana=0.7")
				+ with(ComputerPlayersEnduranceTest.unit("Hero", 100, 300, 31, 2, 100, 2.1f, false), "goldcost=425",
						"lumbercost=100", "bldtm=55", "fused=5", "heroAbilList=AHwe,AOcl,AHtc", "abilList=AInv", "level=5",
						"STR=22", "AGI=13", "INT=17", "STRplus=2.7", "AGIplus=1.5", "INTplus=1.8", "Primary=STR", "mana0=100",
						"def=2", "Propernames=Hero", "nameCount=1", "isHero=1")
				+ with(ComputerPlayersEnduranceTest.unit("ship", 500, 350, 48, 0, 0, 2f, true), "weapsOn=0", "goldcost=240",
						"abilList=Acar,Aloa,Adro", "fused=0")
				+ with(ComputerPlayersEnduranceTest.unit("welm", 525, 220, 31, 20, 300, 1.5f, false), "fused=0")
				+ ComputerPlayersEnduranceTest.unit("crp1", 400, 270, 31, 14, 90, 1.35f, false)
				+ with(ComputerPlayersEnduranceTest.unit("crp2", 700, 270, 31, 24, 500, 1.8f, false), "level=5", "canSleep=1")
				+ building("hall", 1500, 385, 205, 60, 12, "hall.tga", "type=townhall", "Trains=work", "abilList=Artn")
				+ building("farm", 500, 80, 20, 35, 6, "farm.tga")
				+ building("barr", 1500, 160, 60, 50, 0, "hall.tga", "Trains=ha01,hb01,hc01,ship")
				+ building("altr", 900, 180, 50, 50, 0, "farm.tga", "Trains=Hero", "Revive=1")
				// Sold by neutral shops, and the unit nobody in these matches can train.
				+ with(ComputerPlayersEnduranceTest.unit("NHro", 100, 300, 16, 2, 100, 2.1f, false), "goldcost=425",
						"lumbercost=100", "bldtm=55", "fused=5", "heroAbilList=AHtc,AOcl", "abilList=AInv", "level=5",
						"STR=22", "AGI=13", "INT=17", "STRplus=2.7", "AGIplus=1.5", "INTplus=1.8", "Primary=STR", "mana0=100",
						"def=2", "Propernames=Hero", "nameCount=1", "isHero=1", "stockMax=1", "stockRegen=30", "stockStart=0", "stockInitial=1")
				+ with(ComputerPlayersEnduranceTest.unit("merc", 500, 270, 31, 20, 400, 1.5f, false), "goldcost=200",
						"fused=2", "stockMax=5", "stockRegen=30", "stockStart=0", "stockInitial=1")
				+ building("tavn", 500, 0, 0, 1, 0, "farm.tga", "Sellunits=NHro,merc", "abilList=Avul,Aawa")
				+ building("mine", 5000, 0, 0, 1, 0, "hall.tga", "race=other", "abilList=Agld,Avul");
	}

	private static String ability(final String id, final int levels, final String... fields) {
		final StringBuilder ability = new StringBuilder("[" + id + "]\ncode=" + id + "\nlevels=" + levels
				+ "\nRequires=_\nRequiresamount=_\nOrder=_\nBuffID=_\nreqLevel=1\nlevelSkip=2\n");
		for (final String field : fields) {
			final int at = field.indexOf('=');
			for (int level = 1; level <= levels; level++) {
				ability.append(field, 0, at).append(level).append(field, at, field.length()).append('\n');
			}
		}
		for (int level = 1; level <= levels; level++) {
			for (final String empty : new String[] { "targs", "BuffID", "EfctID", "UnitID" }) {
				if (ability.indexOf("\n" + empty + level + "=") < 0) {
					ability.append(empty).append(level).append("targs".equals(empty) || "UnitID".equals(empty) ? "=_\n" : "=\n");
				}
			}
		}
		return ability.toString();
	}

	private static String abilities() {
		return ability("Ahar", 1, "targs=ground,tree,structure,neutral", "DataA=1", "DataB=10", "DataC=10", "Rng=116",
				"Dur=1")
				+ ability("Arep", 1, "targs=ground,structure,friend,self", "DataA=0.35", "DataB=1.5", "DataC=0.15",
						"DataD=0.6", "Rng=90")
				+ ability("Artn", 1, "DataA=1", "DataB=1") + ability("Agld", 1, "DataA=6000", "DataB=1", "DataC=1")
				+ ability("Avul", 1) + ability("AInv", 1, "DataA=6", "DataB=1", "DataC=1", "DataD=1", "DataE=1")
				+ ability("Ahea", 1, "targs=ground,air,friend,organic,neutral", "DataA=25", "Cost=5", "Cool=1", "Rng=250",
						"BuffID=Bhea")
				+ ability("AHwe", 3, "UnitID=welm", "DataA=1", "Cost=125", "Cool=20", "Dur=60", "HeroDur=60", "Area=200",
						"BuffID=BHwe")
				+ ability("AOcl", 3, "targs=ground,air,enemies,organic,neutral", "DataA=85", "DataB=4", "DataC=0.25",
						"Cost=120", "Cool=9", "Rng=700", "Area=500")
				+ ability("AHtc", 1, "targs=ground,enemies,neutral", "DataA=150", "DataC=0.5", "DataD=0.5", "Cost=100",
						"Cool=6", "Dur=5", "HeroDur=3", "Area=300", "BuffID=BHtc")
				+ ability("Acar", 1, "DataA=8", "Area=300", "Rng=300", "Dur=0.4")
				+ ability("Aloa", 1, "targs=ground,friend,organic", "Rng=300") + ability("Adro", 1, "Rng=300")
				+ ability("AIat", 1, "DataA=6") + ability("Aawa", 1);
	}

	private static ArgbImage image(final int cells) {
		final int[] pixels = new int[cells * cells];
		Arrays.fill(pixels, 0xFFFF00FF);
		return new ArgbImage(cells, cells, pixels);
	}

	static final class Side {
		final int player;
		AIController ai;
		boolean attacking;
		int since;
		int waves;
		int camps;
		int expansions;
		int loads;
		int lost;
		int longestAttack;
		int longestWait;

		Side(final int player) {
			this.player = player;
		}
	}

	static final class Match {
		final CSimulation game;
		final Side[] sides;
		final JassAIEnvironment[] scripts;
		final Map<CUnit, float[]> still = new HashMap<>();
		final List<String> findings = new ArrayList<>();
		final String name;
		final boolean ships;
		int items;
		/** Whether a side that has lost its hall gets a new start. */
		boolean newStarts = true;

		Match(final int map, final boolean ships) throws Exception {
			this(map, ships, 2);
		}

		/** Two players sit in opposite corners, more of them in rows of four. */
		Match(final int map, final boolean ships, final int players) throws Exception {
			this.sides = new Side[players];
			for (int i = 0; i < players; i++) {
				this.sides[i] = new Side(i);
			}
			this.scripts = new JassAIEnvironment[players];
			this.name = "map " + map + (ships ? " with ships" : "");
			this.ships = ships;
			final CPathingTextures textures = new CPathingTextures(null);
			@SuppressWarnings("unchecked")
			final Map<String, ArgbImage> images = (Map<String, ArgbImage>) TestObjects.get(textures, "textures");
			images.put("hall.tga", image(8));
			images.put("farm.tga", image(4));
			images.put("tree.tga", image(2));
			this.game = ComputerPlayersEnduranceTest.newGame(map, players, units(),
					"[ring]\nName=ring\nabilList=AIat\ncooldownID=_\nclass=Permanent\nHP=75\nLevel=1\ndrop=0\ndroppable=1\n"
							+ "sellable=1\npawnable=1\npickRandom=1\nRequires=_\nRequiresamount=_\nDependencyOr=_\narmor=_\n",
					"[LTlt]\nName=tree\nHP=500\ntargType=tree\narmor=Wood\npathTex=tree.tga\npathTexDeath=_\noccH=0\n",
					abilities(), textures);
			TestObjects.set(this.game, "commandErrorListener",
					ComputerPlayersEnduranceTest.quiet(CommandErrorListener.class));
			final JassProgram program = new JassProgram();
			this.game.setGlobalScope(program.getGlobalScope());
			for (final Side side : this.sides) {
				final CPlayer player = this.game.getPlayer(side.player);
				player.setGold(700);
				player.setLumber(400);
				settle(side);
				unit("mine", NEUTRAL, atX(side, 600), atY(side, 1200));
				for (int i = 0; i < 60; i++) {
					tree(atX(side, 1500 + ((i % 12) * 64)), atY(side, 480 + ((i / 12) * 64)));
				}
				if (players == 2) {
					camp(atX(side, 2600), atY(side, 1300), "crp1", "crp1");
				}
				else {
					camp(atX(side, 1500), atY(side, 2200), "crp1", "crp1");
				}
			}
			if (players == 2) {
				expansions();
			}
			for (final Side side : this.sides) {
				final JassProgram skills = new JassProgram();
				side.ai = new AIController(this.game, skills.getGlobalScope(), side.player);
				skills.getJassNativeManager().createNative("GetHeroLevelAI", (arguments, scope, triggerScope) ->
						IntegerJassValue.of(side.ai.getLevelingHeroLevel()));
				new SmashJassParser(new StringReader("native GetHeroLevelAI takes nothing returns integer\n" + SKILLS))
						.scanAndParse("skills.ai", skills);
				skills.initialize();
				final JassAIEnvironment script = TestObjects.allocate(JassAIEnvironment.class);
				TestObjects.set(script, "controller", side.ai);
				TestObjects.set(script, "simulation", this.game);
				TestObjects.set(script, "jassProgram", skills);
				this.scripts[side.player] = script;
				TestObjects.set(this.game.getPlayer(side.player), "aiScript", script);
				side.ai.setHeroLevelsFunction(new InstructionCodeJassValue(
						skills.getGlobalScope().getUserFunctionInstructionPtr("Skill")));
				side.ai.stopGathering();
				side.ai.setGroupsFlee(true);
				side.ai.setHeroesFlee(true);
				side.ai.setPeonsRepair(true);
				side.ai.setHeroesTakeItems(true);
				side.ai.setGroupTimedLife(side.player == 0);
			}
		}

		private void expansions() {
			unit("mine", NEUTRAL, 2000, 5200);
			camp(2300, 5000, "crp1", "crp2");
			unit("mine", NEUTRAL, 5200, 2000);
			camp(5000, 2300, "crp1", "crp2");
			unit("mine", NEUTRAL, 6200, 3000);
			camp(6000, 3300, "crp1", "crp1", "crp2");
			unit("mine", NEUTRAL, 3000, 6200);
			camp(3300, 6000, "crp1", "crp1", "crp2");
		}

		private void settle(final Side side) {
			unit("hall", side.player, atX(side, 1200), atY(side, 1200));
			for (int i = 0; i < 5; i++) {
				unit("work", side.player, atX(side, 1000), atY(side, 1000 + (i * 60)));
			}
		}

		private float atX(final Side side, final float place) {
			return this.sides.length > 2 ? place + ((side.player % 4) * 1900) : side.player == 0 ? place : SIZE - place;
		}

		private float atY(final Side side, final float place) {
			return this.sides.length > 2 ? place + ((side.player / 4) * 2600) : side.player == 0 ? place : SIZE - place;
		}

		private CUnit unit(final String type, final int player, final float x, final float y) {
			return this.game.createUnitSimple(War3ID.fromString(type), player, x, y, 270);
		}

		private void tree(final float x, final float y) {
			final War3ID type = War3ID.fromString("LTlt");
			final RemovablePathingMapInstance pathing = this.game.getPathingGrid()
					.createRemovablePathingOverlayTexture(x, y, 270, image(2));
			pathing.add();
			this.game.internalCreateDestructable(type, x, y, pathing, null);
		}

		private void camp(final float x, final float y, final String... types) {
			for (int i = 0; i < types.length; i++) {
				unit(types[i], CREEPS, x + (i * 80), y);
			}
		}

		private int now() {
			return this.game.getGameTurnTick() / SECOND;
		}

		/** One pass over the build priorities: the first thing that cannot be paid for holds back those after it. */
		private void build(final Side side) {
			final CPlayer player = this.game.getPlayer(side.player);
			final int[][] wants = { { id("work"), 7 }, { id("hall"), 1 }, { id("altr"), 1 }, { id("barr"), 1 },
					{ id("Hero"), 1 }, { id("ha01"), 3 }, { id("work"), 11 }, { id("hb01"), 3 }, { id("barr"), 2 },
					{ id("hc01"), 2 }, { id("ship"), this.ships ? 1 : 0 }, { id("ha01"), 6 }, { id("hb01"), 8 },
					{ id("work"), 16 }, { id("ha01"), 9 }, { id("hb01"), 14 } };
			if (((player.getFoodCap() - player.getFoodUsed()) < 5) && (player.getFoodCap() < 90)) {
				if (side.ai.getUnitCount(id("farm"), false) == side.ai.getUnitCount(id("farm"), true)) {
					side.ai.setProduce(1, id("farm"), -1);
				}
			}
			// With the first units made it saves up for a second mine.
			final int count = wantsMine(side) && (now() > 240) ? 8 : wants.length;
			for (final int[] want : Arrays.copyOf(wants, count)) {
				if (side.ai.getUnitCount(want[0], false) < want[1]) {
					side.ai.setProduce(1, want[0], -1);
					if (!AIProduction.canAfford(side.ai,
							this.game.getUnitData().getUnitType(new War3ID(want[0])))) {
						break;
					}
				}
			}
		}

		private static boolean wantsMine(final Side side) {
			return (side.ai.getMinesOwned() < 2) && (side.ai.getNextExpansion() >= 0);
		}

		private void expand(final Side side) {
			if (!wantsMine(side)
					|| (side.ai.getUnitCount(id("hall"), false) > side.ai.getUnitCount(id("hall"), true))) {
				return;
			}
			final CUnit foe = side.ai.getExpansionFoe();
			if (foe != null) {
				if (!side.attacking && canSend(side)) {
					send(side, foe);
				}
			}
			else if ((this.game.getPlayer(side.player).getGold() >= 385)
					&& (this.game.getPlayer(side.player).getLumber() >= 205)
					&& side.ai.setExpansion(side.ai.getExpansionPeon(), id("hall"))) {
				side.expansions++;
			}
		}

		private boolean canSend(final Side side) {
			return (side.ai.getCaptainGroupSize() >= 6) && side.ai.isCaptainHome() && !side.ai.isCaptainInCombat(true);
		}

		private void send(final Side side, final CUnit goal) {
			side.longestWait = Math.max(side.longestWait, now() - side.since);
			side.ai.attackMoveKill(goal);
			side.attacking = true;
			side.since = now();
			side.waves++;
			if (this.ships && ((side.waves % 2) == 0)) {
				side.ai.loadZepWave((int) goal.getX(), (int) goal.getY());
				side.loads += side.ai.zepWaves.isEmpty() ? 0 : 1;
			}
		}

		private CUnit enemyBuilding(final Side side) {
			final int enemy = (side.player + 1 + (side.waves % (this.sides.length - 1))) % this.sides.length;
			CUnit best = null;
			for (final CUnit unit : this.game.getUnits()) {
				if ((unit.getPlayerIndex() == enemy) && unit.isBuilding() && !unit.isDead()
						&& ((best == null) || !best.getTypeId().equals(War3ID.fromString("hall")))) {
					best = unit;
				}
			}
			return best;
		}

		/** What the scripts of a computer player do, their threads one after the other. */
		private void script(final Side side) {
			final int now = now();
			if (now == 2) {
				side.ai.createCaptains();
				side.since = now;
			}
			if (now <= 2) {
				return;
			}
			if ((now % 2) == 0) {
				side.ai.clearHarvestAI();
				side.ai.harvestGold(0, 4);
				side.ai.harvestWood(0, 1);
				for (final AITown town : side.ai.towns) {
					if ((town.getId() > 0) && side.ai.townHasHall(town.getId())) {
						side.ai.harvestGold(town.getId(), 5);
					}
				}
				side.ai.harvestWood(0, 20);
			}
			build(side);
			if (((now % 5) == 0) && (now > 120)) {
				expand(side);
			}
			if (!side.attacking) {
				side.ai.initAssault();
				for (final String type : new String[] { "Hero", "ha01", "hb01", "hc01" }) {
					side.ai.addAssault(20, id(type));
				}
				if (canSend(side)) {
					CUnit goal = (side.waves % 3) != 2 ? side.ai.getCreepCamp(0, 50, true) : null;
					side.camps += goal != null ? 1 : 0;
					goal = goal != null ? goal : (side.ai.getCaptainGroupSize() >= 12)
							|| ((now - side.since) > 180) ? enemyBuilding(side) : null;
					if (goal != null) {
						send(side, goal);
					}
				}
			}
			else if (side.ai.isCaptainEmpty() || side.ai.isCaptainRetreating()
					|| (!side.ai.attackCaptain.hasGoal() && !side.ai.isCaptainInCombat(true))) {
				side.longestAttack = Math.max(side.longestAttack, now - side.since);
				side.attacking = false;
				side.since = now;
			}
		}

		/** Things lie about, and creeps come back, so that there is always something to do. */
		private void world() {
			final int now = now();
			if ((now % 100) == 50) {
				final int at = this.items++ % 4;
				this.game.createItem(War3ID.fromString("ring"), at < 2 ? 1500 + (at * 1200) : SIZE - (900 + (at * 300)),
						at < 2 ? 1500 + (at * 300) : SIZE - 1800);
			}
			for (final Side side : this.sides) {
				if ((now % 10) == 0) {
					// A side without a mine is poor, not finished.
					this.game.getPlayer(side.player).addGold(15);
				}
				if (this.newStarts && (side.ai.getUnitCount(id("hall"), false) == 0) && ((now % 60) == 30)) {
					settle(side);
					this.game.getPlayer(side.player).setGold(700);
					side.lost++;
				}
			}
			if ((now % 300) == 299) {
				camp(4096, 1500, "crp1", "crp1");
				camp(4096, SIZE - 1500, "crp1", "crp1");
			}
		}

		private void watch(final Side side) {
			final int now = now();
			for (final CUnit unit : this.game.getUnits()) {
				if ((unit.getPlayerIndex() != side.player) || unit.isDead()) {
					continue;
				}
				if (unit.isBuilding()) {
					continue;
				}
				final float[] last = this.still.computeIfAbsent(unit, (key) -> new float[3]);
				final boolean moved = Math.hypot(last[0] - unit.getX(), last[1] - unit.getY()) >= 16;
				final boolean atHome = !AIUnits.isWorkerType(unit)
						&& (Math.hypot(atX(side, 1200) - unit.getX(), atY(side, 1200) - unit.getY()) < 1500);
				last[2] = moved || unit.isHidden() || atHome || !AIUnits.isIdle(unit) ? 0 : last[2] + 1;
				last[0] = unit.getX();
				last[1] = unit.getY();
				if (last[2] == 90) {
					this.findings.add(now + " s: player " + side.player + ", " + unit.getTypeId() + " " + unit.getHandleId()
							+ " stands idle for 90 s at " + (int) unit.getX() + "," + (int) unit.getY() + " member "
							+ side.ai.attackCaptain.isMember(unit) + " defender " + side.ai.defenseCaptain.isMember(unit)
							+ " job " + Arrays.toString(side.ai.harvestJobs.get(unit)) + " injured "
							+ side.ai.injured.contains(unit));
				}
			}
			this.still.keySet().removeIf(CUnit::isDead);
			if ((now % 60) == 0) {
				watchOrders(side);
			}
		}

		private Map<String, Integer> ordersOfTheLastMinute(final Side side) {
			final AITrace trace = side.ai.trace();
			final int[] ticks = (int[]) TestObjects.get(trace, "ticks");
			final byte[] kinds = (byte[]) TestObjects.get(trace, "kinds");
			final int[] units = (int[]) TestObjects.get(trace, "a");
			final int[] types = (int[]) TestObjects.get(trace, "b");
			final int[] orders = (int[]) TestObjects.get(trace, "c");
			final int[] targets = (int[]) TestObjects.get(trace, "targets");
			final float[] x = (float[]) TestObjects.get(trace, "x");
			final float[] y = (float[]) TestObjects.get(trace, "y");
			final Map<String, Integer> counts = new LinkedHashMap<>();
			for (int i = 0; i < ticks.length; i++) {
				if ((kinds[i] == AITrace.ORDER) && (ticks[i] > (this.game.getGameTurnTick() - (60 * SECOND)))) {
					counts.merge(new War3ID(types[i]) + " " + units[i] + " order " + orders[i] + " at " + targets[i] + " "
							+ (int) x[i] + "," + (int) y[i], 1, Integer::sum);
				}
			}
			return counts;
		}

		/** The same order to the same unit more than once every two seconds over a minute. */
		void watchOrders(final Side side) {
			final Map<String, Integer> counts = ordersOfTheLastMinute(side);
			for (final Map.Entry<String, Integer> count : counts.entrySet()) {
				if (count.getValue() > 30) {
					this.findings.add(now() + " s: player " + side.player + ", " + count.getKey() + " given "
							+ count.getValue() + " times in a minute");
				}
			}
		}

		/** A list, set or map of a computer player that fills with units long gone. */
		void watchLists(final Side side) {
			watchLists(side, 20);
		}

		void watchLists(final Side side, final int allowed) {
			for (final Field field : AIController.class.getDeclaredFields()) {
				if (Modifier.isStatic(field.getModifiers())) {
					continue;
				}
				final Object value = TestObjects.get(side.ai, field.getName());
				final Collection<?> kept = value instanceof Map ? ((Map<?, ?>) value).keySet()
						: value instanceof Collection ? (Collection<?>) value : Collections.emptyList();
				int gone = 0;
				for (final Object one : kept) {
					if ((one instanceof CUnit) && !this.game.getUnits().contains(one)) {
						gone++;
					}
				}
				// A list that is looked through only at times may hold some of the last group for a while.
				if ((gone > allowed) || (kept.size() > 150)) {
					this.findings.add(now() + " s: player " + side.player + ", " + field.getName() + " holds " + kept.size()
							+ ", of them gone " + gone);
				}
			}
		}

		void scriptStep() {
			if ((this.game.getGameTurnTick() % SECOND) == 0) {
				world();
				for (final Side side : this.sides) {
					script(side);
				}
			}
		}

		void step() {
			scriptStep();
			this.game.update();
		}

		void play(final int seconds) {
			for (int i = 0; i < (seconds * SECOND); i++) {
				step();
				if ((this.game.getGameTurnTick() % SECOND) == 0) {
					for (final Side side : this.sides) {
						watch(side);
					}
				}
			}
			for (final Side side : this.sides) {
				watchLists(side);
			}
		}

		String summary() {
			final StringBuilder text = new StringBuilder(this.name);
			for (final Side side : this.sides) {
				final Map<String, Integer> have = new TreeMap<>();
				int level = 0;
				for (final CUnit unit : this.game.getUnits()) {
					if ((unit.getPlayerIndex() == side.player) && !unit.isDead()) {
						have.merge(unit.getTypeId().toString(), 1, Integer::sum);
						level = unit.getHeroData() != null ? unit.getHeroData().getHeroLevel() : level;
					}
				}
				final CPlayer player = this.game.getPlayer(side.player);
				text.append(" | waves ").append(side.waves).append(" camps ").append(side.camps).append(" expansions ")
						.append(side.expansions).append(" loads ").append(side.loads).append(" lost ").append(side.lost).append(" attack ")
						.append(side.longestAttack).append(" s wait ").append(side.longestWait).append(" s gold ")
						.append(player.getGold()).append(" lumber ").append(player.getLumber()).append(" hero level ")
						.append(level).append(' ').append(have);
			}
			return text.toString();
		}
	}

	@Test
	void nothingStandsIdleOrRepeatsForEver() throws Exception {
		final String minutes = System.getProperty("endurance.economy");
		final List<String> findings = new ArrayList<>();
		for (int map = 0; map < (minutes == null ? 1 : 3); map++) {
			for (final boolean ships : minutes == null ? new boolean[] { true } : new boolean[] { false, true }) {
				final Match match = new Match(map, ships);
				match.play(minutes == null ? 600 : Integer.parseInt(minutes) * 60);
				System.out.println(match.summary());
				for (final String finding : match.findings) {
					findings.add(match.name + ": " + finding);
				}
				assertTrue((match.sides[0].waves > 1) && (match.sides[1].waves > 1), match.summary());
			}
		}
		assertEquals(Collections.emptyList(), findings);
	}

	@Test
	void aHeroTriesOnlyNowAndThenForAnItemItCannotReach() throws Exception {
		final Match match = new Match(0, false);
		final Side side = match.sides[0];
		final CItem item = match.game.createItem(War3ID.fromString("ring"), 1504, 1504);
		final CUnit farm = match.unit("farm", 0, 1504, 1504);
		run(match, 2);
		side.ai.createCaptains();
		final CUnit hero = match.unit("Hero", 0, 1500, 1250);
		run(match, 60);
		final int tries = itemOrders(match, side);
		assertTrue((tries == 2) || (tries == 3), tries + " tries in a minute");
		assertFalse(item.isHidden());

		farm.setLife(match.game, 0);
		run(match, 40);
		assertEquals(item, hero.getInventoryData().getItemInSlot(0), "taken once the way is free");
	}

	@Test
	void aHeroWalkingToAnItemIsOrderedOnlyOnce() throws Exception {
		final Match match = new Match(0, false);
		final Side side = match.sides[0];
		run(match, 2);
		side.ai.createCaptains();
		final CUnit hero = match.unit("Hero", 0, 900, 1700);
		run(match, 5);
		final CItem item = match.game.createItem(War3ID.fromString("ring"), hero.getX(), hero.getY() + 800);
		run(match, 6);
		final int tries = itemOrders(match, side);
		assertEquals(item, hero.getInventoryData().getItemInSlot(0));
		assertEquals(1, tries);
	}

	@Test
	void aHeroOnItsWayToAnEnemyIsNotCalledOffForAnItem() throws Exception {
		final Match match = new Match(0, false);
		final Side side = match.sides[0];
		run(match, 2);
		side.ai.createCaptains();
		final CUnit hero = match.unit("Hero", 0, 900, 1700);
		run(match, 5);
		final CUnit enemy = match.unit("hb01", 1, hero.getX(), hero.getY() + 500);
		match.game.createItem(War3ID.fromString("ring"), hero.getX(), hero.getY() - 800);
		hero.order(match.game, OrderIds.attack, enemy);
		boolean walked = false;
		for (int i = 0; i < (2 * SECOND); i++) {
			match.game.update();
			walked |= hero.getCurrentBehavior() instanceof CBehaviorMove;
		}
		assertTrue(walked);
		assertEquals(0, itemOrders(match, side));
	}

	/** The creep the group was sent against falls first; the rest of the camp dies when the goal is long gone. */
	private static CItem droppedByTheLastOfACamp(final Match match, final String type, final int carried) {
		final Side side = match.sides[0];
		run(match, 2);
		side.ai.createCaptains();
		final CUnit hero = match.unit("Hero", 0, 1500, 1300);
		for (int i = 0; i < 8; i++) {
			match.unit("ha01", 0, 1400 + (i * 50), 1400);
		}
		run(match, 5);
		for (int i = 0; i < carried; i++) {
			hero.getInventoryData().giveItem(match.game, hero,
					match.game.createItem(War3ID.fromString("ring"), hero.getX(), hero.getY()), false);
		}
		CUnit weak = null;
		CUnit strong = null;
		for (final CUnit unit : match.game.getUnits()) {
			if ((unit.getPlayerIndex() == CREEPS) && (Math.hypot(unit.getX() - 2300, unit.getY() - 5000) < 300)) {
				weak = unit.getTypeId().equals(War3ID.fromString("crp1")) ? unit : weak;
				strong = unit.getTypeId().equals(War3ID.fromString("crp2")) ? unit : strong;
			}
		}
		side.ai.initAssault();
		side.ai.addAssault(1, id("Hero"));
		side.ai.addAssault(8, id("ha01"));
		side.ai.attackMoveKill(weak);
		for (int i = 0; (i < (60 * SECOND)) && !strong.isDead(); i++) {
			match.game.update();
		}
		assertTrue(weak.isDead() && strong.isDead());
		assertFalse(side.ai.attackCaptain.hasGoal());
		final CItem item = match.game.createItem(War3ID.fromString(type), strong.getX(), strong.getY());
		assertTrue(Math.hypot(hero.getX() - item.getX(), hero.getY() - item.getY()) < 200);
		run(match, 2);
		side.ai.captainGoHome();
		run(match, 60);
		assertTrue(side.ai.isCaptainHome(), "it is home again all the same");
		assertTrue(Math.hypot(hero.getX() - side.ai.attackCaptain.getHomeX(),
				hero.getY() - side.ai.attackCaptain.getHomeY()) < 600);
		return item;
	}

	@Test
	void aHeroTakesWhatTheLastCreepsOfACampDrop() throws Exception {
		final Match match = new Match(0, false);
		final CItem item = droppedByTheLastOfACamp(match, "ring", 0);
		assertTrue(item.isHidden(), "taken along on the way home");
	}

	@Test
	void aZeppelinThatTakesAWaveAboardIsNoDefender() throws Exception {
		final Match match = new Match(0, false);
		final Side side = match.sides[0];
		run(match, 2);
		side.ai.createCaptains();
		final CUnit ship = match.unit("ship", 0, 1700, 1300);
		for (int i = 0; i < 4; i++) {
			match.unit("ha01", 0, 1700 + (i * 60), 1000);
		}
		run(match, 5);
		assertTrue(side.ai.defenseCaptain.isMember(ship));
		side.ai.initAssault();
		side.ai.addAssault(4, id("ha01"));
		side.ai.loadZepWave(4000, 4000);
		match.unit("ha01", 1, 1200, 1600);
		boolean threatened = false;
		for (int i = 0; i < 4; i++) {
			run(match, 1);
			threatened |= side.ai.isTownThreatened();
		}
		assertTrue(threatened);
		assertEquals(0, orders(match, side, "ship " + ship.getHandleId() + " order " + OrderIds.attack + " "));
		run(match, 6);
		assertTrue(side.ai.zepWaves.isEmpty() || side.ai.zepWaves.get(0).flying);
	}

	@Test
	void aZeppelinJoinsTheDefendersAgainAfterItsWave() throws Exception {
		final Match match = new Match(0, false);
		final Side side = match.sides[0];
		run(match, 2);
		side.ai.createCaptains();
		final CUnit ship = match.unit("ship", 0, 1700, 1300);
		final CUnit passenger = match.unit("ha01", 0, 1700, 1000);
		run(match, 5);
		side.ai.initAssault();
		side.ai.addAssault(1, id("ha01"));
		side.ai.loadZepWave(3000, 1300);
		run(match, 4);
		assertFalse(side.ai.defenseCaptain.isMember(ship));
		side.ai.towns.get(0).getHall().setLife(match.game, 0);
		run(match, 15);
		assertFalse(passenger.isHidden());
		assertTrue(side.ai.zepWaves.isEmpty());
		assertTrue(side.ai.defenseCaptain.isMember(ship));
		assertTrue(ship.getX() < 2000, "at home");
	}

	@Test
	void aWaveSentOntoABuildingIsPutDownBesideIt() throws Exception {
		final Match match = new Match(0, false);
		final Side side = match.sides[0];
		run(match, 2);
		side.ai.createCaptains();
		match.unit("ship", 0, 1700, 1300);
		final CUnit passenger = match.unit("ha01", 0, 1700, 1000);
		final CUnit hall = match.unit("hall", 0, 3008, 1312);
		run(match, 5);
		side.ai.initAssault();
		side.ai.addAssault(1, id("ha01"));
		side.ai.loadZepWave((int) hall.getX(), (int) hall.getY());
		run(match, 15);
		assertFalse(passenger.isHidden());
		assertTrue(side.ai.zepWaves.isEmpty());
		assertTrue(passenger.distance(hall.getX(), hall.getY()) < 400);
	}

	private static int itemOrders(final Match match, final Side side) {
		return orders(match, side, " order " + OrderIds.getitem + " ");
	}

	static int orders(final Match match, final Side side, final String which) {
		int orders = 0;
		for (final Map.Entry<String, Integer> order : match.ordersOfTheLastMinute(side).entrySet()) {
			orders += order.getKey().contains(which) ? order.getValue() : 0;
		}
		return orders;
	}

	private static void run(final Match match, final int seconds) {
		for (int i = 0; i < (seconds * SECOND); i++) {
			match.game.update();
		}
	}
}
