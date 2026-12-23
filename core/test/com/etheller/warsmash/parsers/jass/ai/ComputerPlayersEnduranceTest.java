package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.util.JassProgram;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.TextTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.google.common.io.LittleEndianDataInputStream;
import com.google.common.io.LittleEndianDataOutputStream;

/**
 * Two computer players against each other for an hour of game time on small made-up maps, with made-up units of four
 * kinds of army. New units come by the clock and a hall that falls stands again after a while. Watched for: groups that
 * stand still, attacks that never end or never start, units left behind, exceptions.
 */
class ComputerPlayersEnduranceTest {
	static final int SECOND = 20;
	private static final int PLAYERS = 16;
	static final int CELLS = 256;
	static final float SIZE = CELLS * 32f;
	private static final int ARMY = 30;
	private static final int WAVE = 16;
	private static final String[][] ARMIES = { { "ha01", "hb01" }, { "oa01", "ob01" }, { "ua01", "ub01" },
			{ "ea01", "eb01" } };
	private static final float[][] HALLS = { { 1200, 1200 }, { SIZE - 1200, SIZE - 1200 } };

	/** Lists a unit has nothing in; one that is missing altogether cannot be read. */
	static final String EMPTY_LISTS = "abilList=_\nheroAbilList=_\nBuilds=_\nTrains=_\nSellunits=_\nUpgrade=_\n"
			+ "Researches=_\nDependencyOr=_\nupgrades=_\nSellitems=_\nMakeitems=_\nRequires=_\nRequiresamount=_\n"
			+ "splashTargs1=_\nsplashTargs2=_\ntargs2=_\nPropernames=_\ntilesets=*\n";

	static String unit(final String id, final int life, final int speed, final int collision, final int damage,
			final int range, final float cooldown, final boolean flies) {
		return "[" + id + "]\nName=" + id + "\nrace=human\nlevel=2\nHP=" + life + "\nregenType=always\nregenHP=0.5\nspd="
				+ speed + "\nmaxSpd=522\nminSpd=100\nturnRate=0.6\npropWin=60\nmovetp=" + (flies ? "fly" : "foot")
				+ "\nmoveHeight=" + (flies ? 240 : 0) + "\ncollision=" + collision + "\ntargType="
				+ (flies ? "air" : "ground") + "\ndefType=large\nacquire=" + Math.max(500, range)
				+ "\nsight=1400\nnsight=800\nweapsOn=1\nweapTp1=" + (range > 150 ? "missile\nMissilespeed=900\nMissileHoming=1"
						: "normal")
				+ "\natkType1=normal\ntargs1=ground,structure" + (range > 150 ? ",air" : "") + "\nrangeN1=" + range
				+ "\nRngBuff1=250\ncool1=" + cooldown + "\ndmgpt1=0.4\nbackSw1=0.4\ndmgplus1=" + damage
				+ "\ndice1=1\nsides1=4\ntargCount1=1\ndeathType=3\ndeath=2\nfused=2\ngoldcost=100\nbldtm=20\ntype=_\n" + EMPTY_LISTS;
	}

	static String units() {
		return unit("ha01", 420, 270, 31, 11, 90, 1.35f, false) + unit("hb01", 535, 270, 16, 17, 400, 1.5f, false)
				+ unit("oa01", 700, 270, 31, 18, 100, 1.6f, false) + unit("ob01", 350, 270, 31, 22, 450, 2.3f, false)
				+ unit("ua01", 340, 350, 16, 12, 90, 1.3f, false) + unit("ub01", 410, 375, 16, 17, 300, 2f, true)
				+ unit("ea01", 245, 270, 16, 15, 500, 1.5f, false) + unit("eb01", 600, 350, 31, 16, 225, 1.8f, false)
				+ "[hall]\nName=hall\nrace=human\nisbldg=1\nHP=1500\nregenType=none\ncollision=72\ntargType=structure"
				+ "\ndefType=fort\nsight=900\nnsight=600\ntype=townhall\ndeathType=2\ndeath=1\nfmade=100\ntargs1=_\n" + EMPTY_LISTS;
	}

	private static DataTable table(final String text) throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		table.readTXT(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true);
		return table;
	}

	/** Open ground, a wall with two gaps, or a winding way. */
	private static short[] pathing(final int map) {
		final short[] cells = new short[CELLS * CELLS];
		for (int y = 0; y < CELLS; y++) {
			for (int x = 0; x < CELLS; x++) {
				final int along = x + y;
				final int across = x - y;
				final boolean wall;
				if (map == 0) {
					wall = false;
				}
				else if (map == 1) {
					wall = (Math.abs(along - CELLS) < 12) && !((Math.abs(across - 90) < 14) || (Math.abs(across + 90) < 14));
				}
				else {
					wall = ((Math.abs(along - 190) < 8) && (across < 90)) || ((Math.abs(along - 320) < 8) && (across > -90));
				}
				if (wall || (x < 4) || (y < 4) || (x >= (CELLS - 4)) || (y >= (CELLS - 4))) {
					cells[(y * CELLS) + x] = 0x2;
				}
			}
		}
		return cells;
	}

	private static CTerrainData terrain() throws IOException {
		final int corners = (CELLS / 4) + 1;
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(bytes)) {
			out.write("W3E!".getBytes(StandardCharsets.US_ASCII));
			out.writeInt(11);
			out.write('L');
			out.writeInt(0);
			out.writeInt(0);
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

	/** A model, sound or lightning nobody sees. */
	static Object quiet(final Class<?> type) {
		return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> method.getReturnType() == boolean.class ? Boolean.FALSE : null);
	}

	/** A game of two computer players on one of the maps, with nothing on it yet. */
	static CSimulation newGame(final int map, final String units, final String items, final String trees,
			final String abilities, final CPathingTextures textures) throws IOException {
		return newGame(map, 2, units, items, trees, abilities, textures);
	}

	static CSimulation newGame(final int map, final int computers, final String units, final String items,
			final String trees, final String abilities, final CPathingTextures textures) throws IOException {
		final CRaceManager races = new CRaceManager();
		races.addRace("Human", 1, 1);
		races.build();
		final War3MapConfig config = new War3MapConfig(PLAYERS);
		for (int i = 0; i < computers; i++) {
			config.getPlayer(i).setController(CMapControl.COMPUTER);
		}
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = CELLS;
		wpm.setPathing(pathing(map));
		final SimulationRenderController peers = (SimulationRenderController) Proxy.newProxyInstance(
				ComputerPlayersEnduranceTest.class.getClassLoader(), new Class<?>[] { SimulationRenderController.class },
				(proxy, method, args) -> {
					if ("createItem".equals(method.getName())) {
						return ((CSimulation) args[0]).internalCreateItem((War3ID) args[1], (Float) args[2], (Float) args[3]);
					}
					if ("createTextTag".equals(method.getName())) {
						final TextTag tag = new TextTag(new Vector3(), new Vector2(), "", Color.WHITE, 100, 0, 1, -1);
						tag.setPermanent(true);
						return tag;
					}
					if (!"createUnit".equals(method.getName())) {
						return method.getReturnType().isInterface() ? quiet(method.getReturnType()) : null;
					}
					final CSimulation game = (CSimulation) args[0];
					final War3ID type = (War3ID) args[1];
					final CUnit unit = game.internalCreateUnit(type, (Integer) args[2], (Float) args[3], (Float) args[4],
							(Float) args[5], game.getUnitData().getUnitType(type).getBuildingPathingPixelMap(), -1, -1);
					unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
					return unit;
				});
		return new CSimulation(config, 28, 1,
				new GameDataConstants(1, races, PLAYERS, null, false, false, false, 0, false, false),
				table("[Misc]\nAttackHalfAngle=0.5\nMaxCollisionRadius=200\nDecayTime=2\nBoneDecayTime=2\n"
						+ "StructureDecayTime=2\nBulletDeathTime=1\nCloseEnoughRange=90\nCallForHelp=600\n"
						+ "CreepCallForHelp=600\nAICallForHelp=900\nDawn=6\nDusk=18\nDayHours=24\nDayLength=480\n"
						+ "MaxUnitSpeed=522\nMinUnitSpeed=100\nDefenseArmor=0.06\nFollowRange=300\n"
						+ "ChanceToMiss=0.25\nFoodCeiling=100\nMaxHeroLevel=10\nMaxUnitLevel=10\nHeroFactorXP=80\n"
						+ "NeedHeroXP=200\nGrantHeroXP=100\nGrantNormalXP=25\nUpkeepUsage=100\nUpkeepGoldTax=0\n"
						+ "UpkeepLumberTax=0\nStrHitPointBonus=25\nStrRegenBonus=0.05\nStrAttackBonus=1\nIntManaBonus=15\n"
						+ "IntRegenBonus=0.05\nAgiDefenseBonus=0.3\nAgiAttackSpeedBonus=0.02\nHeroExpRange=1200\n"
						+ "HeroReviveLifeFactor=1\nHeroReviveManaStart=1\nReviveBaseFactor=0.4\nReviveLevelFactor=0.1\n"
						+ "ReviveMaxFactor=4\nReviveTimeFactor=0.65\nReviveMaxTimeFactor=2\nHeroMaxReviveTime=150\n"
						+ "MaxHeroLevel=10\nNeedHeroXP=200\nNeedHeroXPFormulaA=1\nNeedHeroXPFormulaB=100\nGrantHeroXP=100\n"
						+ "GrantNormalXP=25\nGrantNormalXPFormulaA=1\nGrantNormalXPFormulaB=5\nGrantNormalXPFormulaC=5\n"
						+ "HeroFactorXP=100\nSummonedKillFactor=0.5\n"),
				table(units), table(items), table(trees), table(abilities), table(""), table(""), peers, textures,
				new PathingGrid(wpm, new float[] { 0, 0 }), terrain(), new Rectangle(0, 0, SIZE, SIZE), new Random(7),
				null);
	}

	static final class Side {
		final int player;
		final int[] types = new int[2];
		AIController ai;
		CUnit hall;
		int hallLost = -1;
		int made;
		boolean attacking;
		int since;
		int waves;
		int longestAttack;
		int longestWait;
		/** Seconds it has had enough units for a wave and neither fought nor marched. */
		int held;

		Side(final int player, final int race) {
			this.player = player;
			for (int i = 0; i < 2; i++) {
				this.types[i] = War3ID.fromString(ARMIES[race][i]).getValue();
			}
		}
	}

	static final class Match {
		final CSimulation game;
		final Side[] sides;
		final JassAIEnvironment[] scripts = new JassAIEnvironment[2];
		final Map<CUnit, float[]> places = new HashMap<>();
		final List<String> findings = new ArrayList<>();
		final String name;
		int hallsLost;
		int longestStanding;
		int longestAlone;
		int longestSearch;

		Match(final int map, final int one, final int two) throws IOException {
			this.name = "map " + map + ", " + ARMIES[one][0] + " against " + ARMIES[two][0];
			this.game = newGame(map, units(), "", "", "", new CPathingTextures(null));
			this.game.setGlobalScope(new JassProgram().getGlobalScope());
			this.sides = new Side[] { new Side(0, one), new Side(1, two) };
			for (final Side side : this.sides) {
				makeHall(side);
			}
			for (final Side side : this.sides) {
				side.ai = new AIController(this.game, null, side.player);
				final JassAIEnvironment script = TestObjects.allocate(JassAIEnvironment.class);
				TestObjects.set(script, "controller", side.ai);
				TestObjects.set(script, "simulation", this.game);
				TestObjects.set(script, "jassProgram", new JassProgram());
				TestObjects.set(this.game.getPlayer(side.player), "aiScript", script);
				this.scripts[side.player] = script;
				side.ai.stopGathering();
				side.ai.setGroupsFlee(true);
			}
		}

		private void makeHall(final Side side) {
			side.hall = this.game.createUnitSimple(War3ID.fromString("hall"), side.player, HALLS[side.player][0],
					HALLS[side.player][1], 270);
			side.hallLost = -1;
		}

		private List<CUnit> army(final Side side) {
			final List<CUnit> army = new ArrayList<>();
			for (final CUnit unit : this.game.getUnits()) {
				if ((unit.getPlayerIndex() == side.player) && !unit.isBuilding() && !unit.isDead()) {
					army.add(unit);
				}
			}
			return army;
		}

		private static boolean isAnyFighting(final Side side) {
			for (final CUnit unit : side.ai.attackCaptain.getMembers()) {
				if (unit.getCurrentBehavior() instanceof CBehaviorAttack) {
					return true;
				}
			}
			return false;
		}

		private int now() {
			return this.game.getGameTurnTick() / SECOND;
		}

		/** What the script of a computer player does: it asks for the group each second and sends it when it is full. */
		private void script(final Side side) {
			final int now = now();
			if (side.hall.isDead()) {
				if (side.hallLost < 0) {
					side.hallLost = now;
					this.hallsLost++;
				}
				else if ((now - side.hallLost) > 60) {
					makeHall(side);
				}
			}
			else if (((now % 5) == 0) && (army(side).size() < ARMY)) {
				this.game.createUnitSimple(new War3ID(side.types[side.made++ % 2]), side.player,
						HALLS[side.player][0] + (side.player == 0 ? 250 : -250), HALLS[side.player][1], 270);
			}
			if (now == 2) {
				side.ai.createCaptains();
				side.since = now;
			}
			if (now <= 2) {
				return;
			}
			if (!side.attacking) {
				side.ai.initAssault();
				side.ai.addAssault(ARMY, side.types[0]);
				side.ai.addAssault(ARMY, side.types[1]);
				final CUnit goal = this.sides[1 - side.player].hall;
				if ((side.ai.getCaptainGroupSize() >= WAVE) && side.ai.isCaptainHome() && !side.ai.isCaptainInCombat(true)
						&& !goal.isDead()) {
					side.longestWait = Math.max(side.longestWait, now - side.since);
					side.ai.attackMoveKill(goal);
					side.attacking = true;
					side.since = now;
					side.waves++;
				}
			}
			else if (side.ai.isCaptainEmpty() || side.ai.isCaptainRetreating()
					|| (!side.ai.attackCaptain.hasGoal() && !side.ai.isCaptainInCombat(true))) {
				side.longestAttack = Math.max(side.longestAttack, now - side.since);
				side.attacking = false;
				side.since = now;
			}
			final boolean ready = (army(side).size() >= WAVE) && !this.sides[1 - side.player].hall.isDead();
			side.held = ready && !isAnyFighting(side) && (!side.attacking || side.ai.isCaptainAtGoal()) ? side.held + 1 : 0;
			if (side.held == 180) {
				this.findings.add(now + " s: player " + side.player + (side.attacking ? " stands at its goal" : " does not attack")
						+ " for three minutes without a fight, group of " + side.ai.getCaptainGroupSize());
			}
		}

		/** Seconds each unit has stood still without a fight, away from the hall it belongs to. */
		private void watch(final Side side) {
			for (final CUnit unit : army(side)) {
				final float[] last = this.places.computeIfAbsent(unit, (key) -> new float[] { 0, 0, 0 });
				final boolean still = (Math.hypot(last[0] - unit.getX(), last[1] - unit.getY()) < 16)
						&& !(unit.getCurrentBehavior() instanceof CBehaviorAttack);
				final double home = Math.hypot(HALLS[side.player][0] - unit.getX(), HALLS[side.player][1] - unit.getY());
				last[2] = still && (home > 1500) ? last[2] + 1 : 0;
				last[0] = unit.getX();
				last[1] = unit.getY();
				final boolean member = side.ai.attackCaptain.isMember(unit);
				if ((unit.getCurrentBehavior() instanceof CBehaviorMove)
						&& ((CBehaviorMove) unit.getCurrentBehavior()).isPathfindingActive()) {
					// It waits for its turn in the search for ways, which is not the computer player's doing.
					this.longestSearch = Math.max(this.longestSearch, (int) last[2]);
					continue;
				}
				if (member) {
					this.longestStanding = Math.max(this.longestStanding, (int) last[2]);
				}
				else {
					this.longestAlone = Math.max(this.longestAlone, (int) last[2]);
				}
				if ((last[2] >= 60) && ((last[2] % 60) == 0)) {
					this.findings.add(now() + " s: player " + side.player + (member ? ", of the group, " : ", in no group, ")
							+ unit.getTypeId() + " stands for a minute at " + (int) unit.getX() + "," + (int) unit.getY()
							+ " order " + unit.getCurrentOrder() + " goal " + side.ai.attackCaptain.hasGoal()
							+ " defender " + side.ai.defenseCaptain.isMember(unit));
				}
			}
			this.places.keySet().removeIf(CUnit::isDead);
		}

		void step() {
			if ((this.game.getGameTurnTick() % SECOND) == 0) {
				for (final Side side : this.sides) {
					script(side);
				}
			}
			this.game.update();
			if ((this.game.getGameTurnTick() % SECOND) == 0) {
				for (final Side side : this.sides) {
					watch(side);
				}
			}
		}

		void play(final int seconds) {
			for (int i = 0; i < (seconds * SECOND); i++) {
				step();
			}
			for (final Side side : this.sides) {
				assertEquals(0, TestObjects.get(this.scripts[side.player], "errors"), this.name);
			}
		}

		String summary() {
			return this.name + ": waves " + this.sides[0].waves + "/" + this.sides[1].waves + ", halls lost " + this.hallsLost
					+ ", longest attack " + this.sides[0].longestAttack + "/" + this.sides[1].longestAttack
					+ " s, longest wait " + this.sides[0].longestWait + "/" + this.sides[1].longestWait
					+ " s, stood in the group " + this.longestStanding + " s, outside it " + this.longestAlone + " s, for a way " + this.longestSearch + " s, made "
					+ this.sides[0].made + "/" + this.sides[1].made;
		}
	}

	private static void assertCleanMatches(final List<Match> matches, final int seconds) {
		final List<String> findings = new ArrayList<>();
		for (final Match match : matches) {
			match.play(seconds);
			System.out.println(match.summary());
			for (final String finding : match.findings) {
				findings.add(match.name + ": " + finding);
			}
		}
		assertEquals(Collections.emptyList(), findings);
	}

	/**
	 * Four minutes on each map. The system property endurance.maps (JAVA_TOOL_OPTIONS=-Dendurance.maps=012) plays an hour
	 * of every pair of armies on those maps instead.
	 */
	@Test
	void groupsKeepAttackingAndLeaveNobodyBehind() throws IOException {
		final String maps = System.getProperty("endurance.maps");
		if (maps == null) {
			// Pairs of armies that both attack early on their map.
			final int[] against = { 2, 2, 1 };
			for (int map = 0; map < 3; map++) {
				final Match match = new Match(map, 0, against[map]);
				assertCleanMatches(Collections.singletonList(match), 240);
				// One side can be busy with the other's waves at home for most of the four minutes.
				assertTrue(Math.min(match.sides[0].waves, match.sides[1].waves) > 0, match.summary());
				assertTrue((match.sides[0].waves + match.sides[1].waves) > 3, match.summary());
			}
			return;
		}
		final List<Match> matches = new ArrayList<>();
		for (final char map : maps.toCharArray()) {
			for (int one = 0; one < ARMIES.length; one++) {
				for (int two = one; two < ARMIES.length; two++) {
					matches.add(new Match(map - '0', one, two));
				}
			}
		}
		assertCleanMatches(matches, 3600);
	}

	@Test
	void theSameMatchEndsTheSame() throws IOException {
		final List<List<String>> ends = new ArrayList<>();
		for (int i = 0; i < 2; i++) {
			final Match match = new Match(1, 1, 2);
			match.play(120);
			final List<String> end = new ArrayList<>();
			for (final CUnit unit : match.game.getUnits()) {
				end.add(unit.getHandleId() + " " + unit.getX() + " " + unit.getY() + " " + unit.getLife());
			}
			ends.add(end);
		}
		assertEquals(ends.get(0), ends.get(1));
	}
}
