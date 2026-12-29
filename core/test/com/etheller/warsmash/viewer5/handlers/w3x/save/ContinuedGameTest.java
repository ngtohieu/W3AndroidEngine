package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Stream;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffs;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.SingleOrderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameExit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;

/** A game saved after a step and loaded goes on exactly as the one that was not saved. */
class ContinuedGameTest {
	private static final int HOSTILE = 12;
	private static final int PASSIVE = 15;

	private static final String FIGHTERS = String.join("\n", "[x001]", OldSaveWorld.FIGHTER, "[x004]",
			OldSaveWorld.FIGHTER, "rangeN1=500", "weapTp1=missile", "Missilespeed=600", "Missilearc=0.1", "launchZ=60",
			"MissileHoming=1", "");

	/** Set to look at every step instead of some of them. */
	private static final boolean EVERY_STEP = System.getenv("CONTINUED_GAME_EVERY_STEP") != null;

	private static void goesOnTheSame(final ContinuedGame.Story story, final int first, final int last, final int apart,
			final int end) throws IOException {
		assertEquals("", ContinuedGame.differences(story, first, last, EVERY_STEP ? 1 : apart, end));
	}

	/** Units of both sides that walk and fight, with missiles in the air, splash and bounces. */
	static class Fight extends ContinuedGame.Story {
		@Override
		String units() {
			return FIGHTERS + String.join("\n", "[x007]", OldSaveWorld.FIGHTER, "rangeN1=600", "weapTp1=mbounce",
					"Missilespeed=500", "targCount1=4", "Farea1=400", "damageLoss1=0.3", "[x008]", OldSaveWorld.FIGHTER,
					"rangeN1=900", "weapTp1=artillery", "atkType1=siege", "Missilespeed=400", "Missilearc=0.4",
					"Farea1=50", "Harea1=100", "Qarea1=200", "Hfact1=0.5", "Qfact1=0.2", "splashTargs1=ground",
					"[x009]", OldSaveWorld.FIGHTER, "rangeN1=700", "weapTp1=mline", "Missilespeed=700",
					"spillDist1=300", "spillRadius1=60", "damageLoss1=0.2", "splashTargs1=ground", "[x00a]",
					OldSaveWorld.FIGHTER, "rangeN1=700", "weapTp1=msplash", "Missilespeed=700", "Farea1=50",
					"Harea1=100", "Qarea1=200", "Hfact1=0.5", "Qfact1=0.2", "splashTargs1=ground", "HP=90");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				final String[] types = { "x001", "x004", "x007", "x008", "x009", "x00a" };
				for (int i = 0; i < types.length; i++) {
					game.place(types[i], 0, 1000, 1000 + (i * 80));
					game.place(types[i], 1, 1600, 1000 + (i * 80));
				}
			}
			if (step == 5) {
				game.order(game.unit("x001", 0, 0), "CAbilityAttack", OrderIds.attack, 1600, 1080, false);
				game.order(game.unit("x004", 1, 0), "CAbilityAttack", OrderIds.attack, 1000, 1080, false);
			}
		}
	}

	@Test
	void missilesInFlightSplashAndBounce() throws IOException {
		goesOnTheSame(new Fight(), 20, 60, 1, 160);
	}

	/** Workers who mine gold in a queue, chop wood and carry both home. */
	static class Harvest extends ContinuedGame.Story {
		@Override
		String units() {
			return String.join("\n", "[x002]", OldSaveWorld.FIGHTER, "acquire=0", "abilList=Ahar", "[x0h1]", "isbldg=1",
					"HP=1500", "defType=fort", "collision=72", "sight=900", "nsight=600", "targType=structure",
					"pathTex=own4", "abilList=Artn", "race=human", "[x0m1]", "isbldg=1", "HP=1500", "defType=fort",
					"collision=72", "sight=0", "targType=structure", "pathTex=own4", "abilList=Agld", "race=commoner");
		}

		@Override
		String destructables() {
			return String.join("\n", "[xt01]", "HP=8", "targType=tree", "pathTex=own4");
		}

		@Override
		String abilities() {
			return String.join("\n", "[Ahar]", "code=Ahar", "levels=1", "DataA1=1", "DataB1=10", "DataC1=5", "Rng1=116",
					"Dur1=0.5", "targs1=ground,tree,structure", "[Artn]", "code=Artn", "levels=1", "DataA1=1", "DataB1=1",
					"[Agld]", "code=Agld", "levels=1", "DataA1=150", "DataB1=0.6", "DataC1=1");
		}

		@Override
		void placed(final ContinuedGame game) {
			for (int i = 0; i < 4; i++) {
				game.game.createDestructable(War3ID.fromString("xt01"), 1600, 1000 + (i * 128), 0, 1, 0);
			}
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0m1", PASSIVE, 600, 1000);
				game.place("x0h1", 0, 1100, 1000);
				for (int i = 0; i < 7; i++) {
					game.place("x002", 0, 1050 + (i * 40), 1250);
				}
			}
			if (step == 5) {
				for (int i = 0; i < 5; i++) {
					game.order(game.unit("x002", 0, i), "Ahar", OrderIds.harvest,
							game.unit("x0m1", PASSIVE, 0).getHandleId(), false);
				}
				for (int i = 5; i < 7; i++) {
					game.order(game.unit("x002", 0, i), "Ahar", OrderIds.harvest,
							game.game.getDestructables().get(1).getHandleId(), false);
				}
			}
		}
	}

	@Test
	void goldAndLumberAreHarvested() throws IOException {
		goesOnTheSame(new Harvest(), 40, 140, 3, 600);
	}

	/** A building going up, one repaired, one upgraded, units trained that wait for food, research and a hero's revival. */
	static class Town extends ContinuedGame.Story {
		private static final String BUILDING = String.join("\n", "isbldg=1", "defType=fort", "collision=72", "sight=900",
				"nsight=600", "targType=structure", "type=mechanical", "pathTex=own4", "race=human", "death=2",
				"preventPlace=unbuildable");

		@Override
		String units() {
			return FIGHTERS.replace("fused=2", "fused=2\nbldtm=2") + String.join("\n", "[x002]", OldSaveWorld.FIGHTER,
					"acquire=0", "Builds=x0b2", "abilList=Arep", "[Xh01]", OldSaveWorld.FIGHTER, "STR=22", "AGI=13",
					"INT=17", "Primary=STR", "manaN=100", "Propernames=First", "nameCount=1", "fused=5", "goldcost=100",
					"bldtm=4", "[x0b1]", BUILDING, "HP=1500", "Trains=x001,x004", "Researches=Rx01", "fmade=9",
					"goldcost=100", "bldtm=10", "reptm=10", "Upgrade=x0b3", "[x0b3]", BUILDING, "HP=2000", "fmade=20",
					"goldcost=200", "bldtm=5", "[x0b2]", BUILDING, "HP=500", "goldcost=100", "bldtm=6", "reptm=6",
					"goldRep=60", "[x0b4]", BUILDING, "HP=800", "Revive=1");
		}

		@Override
		String abilities() {
			return String.join("\n", "[Arep]", "code=Arep", "levels=1", "Rng1=100", "DataA1=0.35", "DataB1=1.5",
					"DataC1=0.15", "DataD1=0.6", "targs1=ground,structure,mechanical,friend,player");
		}

		@Override
		String upgrades() {
			return String.join("\n", "[Rx01]", "class=melee", "maxlevel=3", "goldbase=10", "timebase=5", "race=human",
					"effect1=ratx", "base1=2", "mod1=2");
		}

		@Override
		String misc() {
			return String.join("\n", "ReviveBaseFactor=1", "ReviveTimeFactor=1", "ReviveMaxTimeFactor=2",
					"HeroMaxReviveTime=120", "ReviveMaxFactor=4", "FoodCeiling=100");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.getPlayer(0).setGold(3000);
				game.game.getPlayer(0).setLumber(1000);
				final CUnit barracks = game.place("x0b1", 0, 1024, 1024);
				game.game.getPlayer(0).setUnitFoodMade(barracks, 9);
				for (int i = 0; i < 3; i++) {
					game.place("x0b1", 0, 1024 + (i * 300), 1600);
				}
				game.place("x0b4", 0, 600, 1024);
				for (int i = 0; i < 3; i++) {
					game.place("x002", 0, 1100 + (i * 50), 1250);
				}
				game.place("Xh01", 0, 600, 1300);
			}
			if (step == 3) {
				final CUnit barracks = game.unit("x0b1", 0, 0);
				for (int i = 0; i < 4; i++) {
					barracks.queueTrainingUnit(game.game, War3ID.fromString((i % 2) == 0 ? "x001" : "x004"));
				}
				game.unit("x0b1", 0, 1).queueResearch(game.game, War3ID.fromString("Rx01"));
				game.unit("x0b1", 0, 1).queueResearch(game.game, War3ID.fromString("Rx01"));
				game.unit("x0b1", 0, 3).setLife(game.game, 300);
				game.unit("Xh01", 0, 0).kill(game.game);
				game.order(game.unit("x002", 0, 0), "CAbilityHumanBuild", War3ID.fromString("x0b2").getValue(), 1408, 1024,
						false);
				game.order(game.unit("x002", 0, 1), "Arep", OrderIds.repair, game.unit("x0b1", 0, 3).getHandleId(), false);
			}
			if (step == 30) {
				game.unit("x0b1", 0, 2).beginUpgrade(game.game, War3ID.fromString("x0b3"));
				game.unit("x0b4", 0, 0).queueRevivingHero(game.game, game.unit("Xh01", 0, 0));
			}
			if (step == 60) {
				game.order(game.unit("x002", 0, 2), "Arep", OrderIds.repair, game.unit("x0b2", 0, 0).getHandleId(), false);
			}
		}
	}

	@Test
	void buildingTrainingResearchAndRevival() throws IOException {
		goesOnTheSame(new Town(), 28, 200, 5, 420);
	}

	/** Two groups that cross in a narrow place, a patrol, a follower and orders in a queue. */
	static class Walks extends ContinuedGame.Story {
		@Override
		String units() {
			return FIGHTERS + String.join("\n", "[x0b2]", "isbldg=1", "HP=500", "defType=fort", "collision=72",
					"targType=structure", "pathTex=own4");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < 14; i++) {
					if (i != 7) {
						game.place("x0b2", PASSIVE, 1536, 640 + (i * 128));
					}
				}
				for (int i = 0; i < 9; i++) {
					game.place("x001", 0, 900 + ((i % 3) * 70), 1200 + ((i / 3) * 70));
					game.place("x004", 0, 2000 + ((i % 3) * 70), 1200 + ((i / 3) * 70));
				}
				game.place("x001", 0, 900, 2000);
				game.place("x004", 0, 1000, 2100);
			}
			if (step == 5) {
				for (int i = 0; i < 9; i++) {
					game.order(game.unit("x001", 0, i), "CAbilityMove", OrderIds.move, 2200, 1500, false);
					game.order(game.unit("x001", 0, i), "CAbilityMove", OrderIds.move, 2200, 2200, true);
					game.order(game.unit("x004", 0, i), "CAbilityMove", OrderIds.move, 900, 1500, false);
				}
				game.order(game.unit("x001", 0, 9), "CAbilityMove", OrderIds.patrol, 1300, 2300, false);
				game.order(game.unit("x004", 0, 9), "CAbilityMove", OrderIds.move, game.unit("x001", 0, 9).getHandleId(),
						false);
			}
		}
	}

	@Test
	void groupsWalkPatrolAndFollow() throws IOException {
		goesOnTheSame(new Walks(), 5, 90, 7, 300);
	}

	/** Creeps that sleep, are woken by a neighbour's cry, chase and walk home. */
	static class Creeps extends ContinuedGame.Story {
		@Override
		String units() {
			return FIGHTERS.replace("acquire=600", "acquire=300\ncanSleep=1");
		}

		@Override
		String misc() {
			return String.join("\n", "GuardDistance=300", "MaxGuardDistance=500", "GuardReturnTime=2");
		}

		@Override
		String script() {
			return String.join("\n", "native SetFloatGameState takes fgamestate w, real v returns nothing",
					"native ConvertFGameState takes integer i returns fgamestate",
					"function main takes nothing returns nothing", "call HearAllUnits()",
					"call SetFloatGameState(ConvertFGameState(2), 0.5)", "endfunction", "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < 4; i++) {
					game.place((i % 2) == 0 ? "x001" : "x004", HOSTILE, 1500 + ((i % 2) * 100), 1500 + ((i / 2) * 100));
				}
				for (int i = 0; i < 2; i++) {
					game.place("x001", 0, 1000, 1500 + (i * 80));
				}
			}
			if (step == 20) {
				game.order(game.unit("x001", 0, 0), "CAbilityAttack", OrderIds.attack,
						game.unit("x001", HOSTILE, 0).getHandleId(), false);
			}
			if (step == 90) {
				game.order(game.unit("x001", 0, 0), "CAbilityMove", OrderIds.move, 400, 1500, false);
			}
		}
	}

	@Test
	void creepsSleepFightAndGoHome() throws IOException {
		goesOnTheSame(new Creeps(), 10, 200, 5, 400);
	}

	/** A transport on its way, a burrow, a haunted and an entangled mine with their workers. */
	static class Carriers extends ContinuedGame.Story {
		private static final String BUILDING = String.join("\n", "", "isbldg=1", "defType=fort", "collision=72",
				"sight=900", "nsight=600", "targType=structure", "pathTex=own4", "HP=1500", "");

		@Override
		String units() {
			final String worker = "\n" + OldSaveWorld.FIGHTER + "\nacquire=0\ncargoSize=1\ntype=peon\nabilList=";
			return FIGHTERS.replace("acquire=600", "acquire=600\ncargoSize=1") + String.join("\n", "[x0z1]", OldSaveWorld.FIGHTER.replace("movetp=foot", "movetp=fly"),
					"acquire=0", "moveHeight=200", "abilList=Acar,Aloa,Adro", "[x002]" + worker + "Ahar",
					"[x003]" + worker + "Aaha", "[x005]" + worker + "Awha", "[x0u1]" + BUILDING + "weapsOn=1\nabilList=Abun,Astd",
					"rangeN1=700", "cool1=2", "dmgplus1=20", "dice1=1", "sides1=3", "targs1=ground", "acquire=700",
					"[x0m1]" + BUILDING + "abilList=Agld", "[x0m2]" + BUILDING + "abilList=Abgm",
					"[x0m3]" + BUILDING + "abilList=Aegm,Aenc,Aloa\nbldtm=2", "[x0t1]" + BUILDING + "abilList=Aent");
		}

		@Override
		String abilities() {
			final String targets = "targs1=ground,air,structure,friend,player,neutral,organic,mechanical,tree,vuln,invu\n";
			return String.join("\n", "[Agld]", "code=Agld", "levels=1", "DataA1=300", "DataB1=0.6", "DataC1=1",
					"[Ahar]", "code=Ahar", "levels=1", "DataA1=1", "DataB1=10", "DataC1=5", "Rng1=116", "[Aaha]",
					"code=Aaha", "levels=1", "Rng1=250", "Dur1=0.5", targets + "[Abgm]", "code=Abgm", "levels=1",
					"DataA1=10", "DataB1=0.7", "DataC1=5", "DataD1=200", targets + "[Awha]", "code=Awha", "levels=1",
					"DataA1=5", "Dur1=0.9", "Rng1=60", targets + "[Aegm]", "code=Aegm", "levels=1", "DataA1=10",
					"DataB1=0.4", targets + "[Aenc]", "code=Aenc", "levels=1", "DataA1=5", "Rng1=300", "Dur1=0.5",
					targets + "[Aent]", "code=Aent", "levels=1", "Rng1=900", "UnitID1=x0m3", targets + "[Acar]",
					"code=Acar", "levels=1", "DataA1=8", "Dur1=0.4", "Rng1=150", targets + "[Aloa]", "code=Aloa",
					"levels=1", "Rng1=250", targets + "[Adro]", "code=Adro", "levels=1", "Rng1=250", targets + "[Abun]",
					"code=Abun", "levels=1", "DataA1=4", "Dur1=0.4", "Rng1=300", targets + "[Astd]", "code=Astd",
					"levels=1", targets);
		}

		@Override
		String destructables() {
			return String.join("\n", "[xt01]", "HP=50", "targType=tree", "pathTex=own4");
		}

		@Override
		void placed(final ContinuedGame game) {
			game.game.createDestructable(War3ID.fromString("xt01"), 1600, 1900, 0, 1, 0);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0z1", 0, 1000, 1000);
				for (int i = 0; i < 3; i++) {
					game.place("x001", 0, 1100 + (i * 60), 1000);
					game.place("x002", 0, 700 + (i * 60), 1500);
					game.place("x003", 0, 700 + (i * 60), 2100);
					game.place("x005", 0, 1500 + (i * 60), 2100);
				}
				game.place("x0u1", 0, 800, 1700);
				game.place("x001", 1, 1200, 1700);
				game.place("x0m1", PASSIVE, 500, 2200);
				game.place("x0m1", PASSIVE, 1500, 2300);
				final CUnit mine = game.unit("x0m1", PASSIVE, 0);
				game.place("x0m2", 0, 500, 2200).getOverlayedGoldMineData().setParentMine(mine, mine.getGoldMineData());
				mine.setHidden(true);
				mine.setPaused(true, game.game);
				game.place("x0t1", 0, 1900, 2300);
			}
			if (step == 3) {
				game.order(game.unit("x0t1", 0, 0), "Aent", OrderIds.entangleinstant,
						game.unit("x0m1", PASSIVE, 1).getHandleId(), false);
				for (int i = 0; i < 3; i++) {
					game.order(game.unit("x0z1", 0, 0), "Aloa", OrderIds.load, game.unit("x001", 0, i).getHandleId(),
							i > 0);
					game.order(game.unit("x003", 0, i), "Aaha", OrderIds.acolyteharvest,
							game.unit("x0m2", 0, 0).getHandleId(), false);
					game.order(game.unit("x002", 0, i), "CAbilityMove", OrderIds.move, 800, 1550, false);
				}
				game.order(game.unit("x005", 0, 0), "Awha", OrderIds.wispharvest,
						game.game.getDestructables().get(0).getHandleId(), false);
			}
			if (step == 6) {
				for (int i = 1; i < 3; i++) {
					game.order(game.unit("x005", 0, i), "Awha", OrderIds.harvest, game.unit("x0m3", 0, 0).getHandleId(),
							false);
				}
			}
			if ((step > 20) && (step < 24)) {
				game.order(game.unit("x0u1", 0, 0), "Abun", OrderIds.smart,
						game.unit("x002", 0, step - 21).getHandleId(), false);
			}
			if (step == 60) {
				game.order(game.unit("x0z1", 0, 0), "Adro", OrderIds.unloadall, 1900, 1200, false);
			}
			if (step == 110) {
				game.order(game.unit("x0u1", 0, 0), "Astd", OrderIds.standdown, false);
			}
			if (step == 130) {
				game.unit("x0m3", 0, 0).kill(game.game);
			}
		}
	}

	@Test
	void transportsBurrowsAndOverlaidMines() throws IOException {
		goesOnTheSame(new Carriers(), 5, 140, 3, 200);
	}

	/** Cast points, a channelled spell, a bolt that jumps, summoned and raised units that run out, forms, auras, buffs. */
	static class Spells extends ContinuedGame.Story {
		private static final String[] CASTS = { "AHtb", "AHbz", "AOcl", "AHwe", "Arai", "Aslo", "Abrf", "AEme", "AHfs",
				"AOeq" };

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String units() {
			return FIGHTERS + String.join("\n", "[x003]", OldSaveWorld.FIGHTER, "acquire=0", "manaN=2000", "mana0=2000",
					"abilList=AHad," + String.join(",", CASTS));
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder();
			for (final String id : CASTS) {
				text.append("[" + id + "]\ncode=" + id + "\nlevels=1\nRng1=900\nDur1=2\nHeroDur1=2\nArea1=300\nCost1=10\n"
						+ "Cool1=3\nCast1=0.4\nMissilespeed=500\nMissileHoming=1\nBuffID1=Bx01,Bx02\nEfctID1=Xx01\n"
						+ "targs1=ground,structure,enemy,friend,self,mechanical,dead,alive,organic\n");
				if (id.equals("Abrf") || id.equals("AEme")) {
					text.append("UnitID1=x004\nDataA1=x003\n");
				}
				else if (id.equals("AHwe") || id.equals("Arai")) {
					text.append("UnitID1=x001\nDataA1=1\nDataB1=1\nDataC1=x001\nDataD1=x001\n");
				}
				else {
					text.append("DataA1=3\nDataB1=0.5\nDataC1=3\nDataD1=0.5\nDataE1=0.5\nDataF1=100\nDataG1=3\n");
				}
			}
			return text + "[AHad]\ncode=AHad\nlevels=1\nArea1=900\ntargs1=ground,friend,self\nDataA1=1.5\nBuffID1=BHad\n";
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < CASTS.length; i++) {
					game.place("x003", 0, 1000 + ((i % 2) * 80), 1000 + ((i / 2) * 80));
				}
				for (int i = 0; i < 4; i++) {
					game.place("x001", 1, 1600, 1000 + (i * 80));
				}
				game.place("x001", 0, 1200, 1300).kill(game.game);
			}
			if (step == 5) {
				final CUnit[] casters = new CUnit[CASTS.length];
				for (int i = 0; i < casters.length; i++) {
					casters[i] = game.unit("x003", 0, i);
				}
				for (int i = 0; i < casters.length; i++) {
					final int order = ((SingleOrderAbility) casters[i].getAbilityByRawcode(War3ID.fromString(CASTS[i])))
							.getBaseOrderId();
					if ((i == 0) || (i == 2) || (i == 5)) {
						game.order(casters[i], CASTS[i], order, game.unit("x001", 1, 1).getHandleId(), false);
					}
					else if ((i == 1) || (i > 7)) {
						game.order(casters[i], CASTS[i], order, 1600, 1100, false);
					}
					else {
						game.order(casters[i], CASTS[i], order, false);
					}
				}
			}
		}
	}

	@Test
	void spellsSummonsFormsAndAuras() throws IOException {
		goesOnTheSame(new Spells(), 5, 80, 7, 140);
	}

	/** Two units whose spells give the same buff; the second is made while the first one's buffs hold. */
	static class RenewedBuffs extends Spells {
		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x003", 0, 1000, 1000);
				for (int i = 0; i < 3; i++) {
					game.place("x003", 1, 1600, 1000 + (i * 80));
				}
			}
			if (step == 60) {
				game.place("x003", 0, 1000, 1200);
			}
			if ((step == 5) || (step == 65)) {
				final CUnit caster = game.unit("x003", 0, step / 60);
				game.order(caster, "AOeq", ((SingleOrderAbility) caster.getAbilityByRawcode(War3ID.fromString("AOeq")))
						.getBaseOrderId(), 1600, 1100, false);
			}
		}

		@Override
		String abilities() {
			return super.abilities().replace("Dur1=2\n", "Dur1=12\n");
		}
	}

	@Test
	void aUnitMadeAfterALoadRenewsTheBuffsOfOlderOnes() throws IOException {
		goesOnTheSame(new RenewedBuffs(), 40, 110, 10, 260);
	}

	/** Several kinds of buffs on one stat give the same sum to the last bit. */
	@Test
	void buffsOfOneStatAddUpInTheSameOrder() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Walks());
		game.playTo(3);
		final Random random = new Random(5);
		final List<CUnit> units = new ArrayList<>();
		for (int i = 0; i < 40; i++) {
			final CUnit unit = game.place("x001", 1, 500 + (i * 70), 3500);
			units.add(unit);
			for (int kind = 0; kind < (3 + (i % 4)); kind++) {
				unit.addNonStackingStatBuff(game.game, new NonStackingStatBuff(NonStackingStatBuffType.DEF,
						"Bx" + random.nextInt(1000), random.nextFloat() - 0.4f));
			}
		}
		final ContinuedGame loaded = game.savedAndLoaded();
		for (int i = 0; i < units.size(); i++) {
			assertEquals(sumOfArmor(units.get(i)), sumOfArmor(loaded.unit("x001", 1, i)));
		}
		game.close();
		loaded.close();
	}

	private static float sumOfArmor(final CUnit unit) {
		return ((NonStackingStatBuffs) TestObjects.get(unit, "nonStackingStatBuffs")).sum(NonStackingStatBuffType.DEF, 2.3f);
	}

	/** A script may still hold a unit that is gone and make it do what a living one shows. */
	@Test
	void aUnitThatIsGoneTakesAnimationsAsBefore() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Scripted("globals", "unit gone", "endglobals",
				"function main takes nothing returns nothing", "set gone = CreateUnit(Player(0), 'x001', 900, 900, 0)",
				"call RemoveUnit(gone)", "endfunction"));
		game.playTo(10);
		final ContinuedGame loaded = game.savedAndLoaded();
		final CUnit gone = (CUnit) loaded.global("gone");
		assertTrue(gone.isRemovedFromGame());
		assertSame(((CUnit) game.global("gone")).getUnitAnimationListener(), gone.getUnitAnimationListener());
		game.close();
		loaded.close();
	}

	/** Items: one that wears off, one with charges and a cooldown, two of a kind, one carried off and dropped. */
	static class Items extends ContinuedGame.Story {
		@Override
		String units() {
			return FIGHTERS + String.join("\n", "[Xh01]", OldSaveWorld.FIGHTER, "acquire=0", "STR=22", "AGI=13", "INT=17",
					"Primary=STR", "manaN=100", "Propernames=First", "nameCount=1", "abilList=AInv");
		}

		@Override
		String items() {
			final String carried = "\nHP=75\ndroppable=1\nsellable=1\npawnable=1\nLevel=1\ngoldcost=100\n";
			return "[xi01]" + carried + "abilList=AIhe\nusable=1\nuses=3\nperishable=1\nclass=Charged\ncooldownID=AIhe\n[xi02]" + carried
					+ "abilList=AIab\nclass=Permanent\n[xi03]" + carried + "abilList=AIfs\nusable=1\nuses=2\nclass=Charged\n";
		}

		@Override
		String abilities() {
			return String.join("\n", "[AInv]", "code=AInv", "levels=1", "DataA1=6", "DataB1=1", "DataC1=1", "DataD1=1",
					"DataE1=1", "[AIhe]", "code=AIhe", "levels=1", "DataA1=150", "Cool1=1.2", "[AIab]", "code=AIab", "levels=1",
					"DataA1=3", "DataB1=2", "DataC1=1", "[AIfs]", "code=AIfs", "levels=1", "Cool1=2", "Dur1=3", "HeroDur1=3",
					"DataA1=1", "UnitID1=x004");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("Xh01", 0, 1000, 1000);
				game.place("Xh01", 0, 1100, 1300);
				for (int i = 0; i < 3; i++) {
					game.game.createItem(War3ID.fromString("xi0" + (i + 1)), 1150, 1000 + (i * 40));
				}
				game.game.createItem(War3ID.fromString("xi01"), 1200, 1300);
			}
			if (step < 3) {
				return;
			}
			final CUnit hero = game.unit("Xh01", 0, 0);
			if (step == 3) {
				hero.setLife(game.game, 100);
				for (int i = 0; i < 3; i++) {
					game.order(hero, "AInv", OrderIds.getitem, game.item(i).getHandleId(), i > 0);
				}
				game.order(game.unit("Xh01", 0, 1), "AInv", OrderIds.getitem, game.item(3).getHandleId(), false);
			}
			if ((step == 45) || (step == 60) || (step == 85)) {
				game.order(hero, "AInv", OrderIds.itemuse00, false);
			}
			if (step == 47) {
				game.order(hero, "AInv", OrderIds.itemuse00 + 2, false);
			}
			if (step == 95) {
				game.order(hero, "AInv", OrderIds.dropitem, game.item(1).getHandleId(), false);
			}
		}
	}

	@Test
	void itemsCoolDownAndRunOut() throws IOException {
		goesOnTheSame(new Items(), 5, 110, 3, 180);
	}

	/** A computer player that builds, trains, gathers, goes out in waves and asks for the nearest creep camp. */
	static class Computer extends ContinuedGame.Story {
		@Override
		String units() {
			final String structure = String.join("\n", "isbldg=1", "defType=fort", "collision=72", "targType=structure",
					"pathTex=own4", "HP=1500", "bldtm=5", "race=human", "sight=900", "nsight=600", "preventPlace=unbuildable", "");
			return FIGHTERS.replace("acquire=600", "acquire=600\nfused=1\ngoldcost=20\nbldtm=2\nlevel=2")
					+ String.join("\n", "[x002]", OldSaveWorld.FIGHTER, "acquire=0", "abilList=Ahar,Arep", "Builds=x0h1,x0b1",
							"fused=1", "goldcost=10", "bldtm=3", "type=peon", "[x0h1]", structure + "abilList=Artn",
							"Trains=x002", "fmade=20", "type=townhall", "[x0b1]", structure + "Trains=x001,x004", "goldcost=60",
							"[x0m1]", structure + "abilList=Agld");
		}

		@Override
		String destructables() {
			return String.join("\n", "[xt01]", "HP=50", "targType=tree", "pathTex=own4");
		}

		@Override
		String abilities() {
			return new Harvest().abilities() + String.join("\n", "", "[Arep]", "code=Arep", "levels=1", "Rng1=100",
					"DataA1=0.35", "DataB1=1.5", "DataC1=0.15", "DataD1=0.6", "targs1=ground,structure,friend,player");
		}

		@Override
		String misc() {
			return "FoodCeiling=100";
		}

		@Override
		String computerScript() {
			return String.join("\n", "type widget extends handle", "type unit extends widget",
					"native Sleep takes real seconds returns nothing",
					"native GetUnitCountDone takes integer id returns integer",
					"native GetUnitCount takes integer id returns integer",
					"native CreateCaptains takes nothing returns nothing",
					"native SetCaptainHome takes integer which, real x, real y returns nothing",
					"native SetProduce takes integer qty, integer id, integer town returns boolean",
					"native ClearHarvestAI takes nothing returns nothing",
					"native HarvestGold takes integer town, integer peons returns nothing",
					"native HarvestWood takes integer town, integer peons returns nothing",
					"native InitAssault takes nothing returns nothing",
					"native AddAssault takes integer qty, integer id returns boolean",
					"native AttackMoveKill takes unit target returns nothing",
					"native CaptainInCombat takes boolean attack returns boolean",
					"native CaptainGroupSize takes nothing returns integer",
					"native GetCreepCamp takes integer min, integer max, boolean flyers returns unit",
					"native StartThread takes code func returns nothing", "globals", "integer wave = 0", "endglobals",
					"function Waves takes nothing returns nothing", "local unit camp", "loop", "call Sleep(1.3)",
					"set camp = GetCreepCamp(0, 20, false)",
					"call Say(\"camp \" + I2S(GetHandleId(camp)) + \" group \" + I2S(CaptainGroupSize()))",
					"if CaptainGroupSize() >= 2 and wave < 3 then", "set wave = wave + 1", "call AttackMoveKill(camp)",
					"endif", "endloop", "endfunction", "function main takes nothing returns nothing",
					"call CreateCaptains()", "call SetCaptainHome(1, 800, 800)", "call SetCaptainHome(2, 800, 800)",
					"call StartThread(function Waves)", "loop", "call ClearHarvestAI()", "call HarvestGold(0, 3)",
					"call HarvestWood(0, 2)", "call SetProduce(1, 'x002', 0)",
					"if GetUnitCount('x0b1') < 1 then", "call SetProduce(1, 'x0b1', 0)", "endif",
					"if GetUnitCount('x001') < 4 then", "call SetProduce(1, 'x001', 0)", "endif",
					"if GetUnitCount('x004') < 2 then", "call SetProduce(1, 'x004', 0)", "endif",
					"call InitAssault()", "call AddAssault(GetUnitCountDone('x001'), 'x001')",
					"call AddAssault(GetUnitCountDone('x004'), 'x004')", "call Sleep(0.7)", "endloop", "endfunction", "");
		}

		@Override
		void placed(final ContinuedGame game) {
			for (int i = 0; i < 4; i++) {
				game.game.createDestructable(War3ID.fromString("xt01"), 1300, 600 + (i * 128), 0, 1, 0);
			}
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.getPlayer(1).setGold(400);
				game.game.getPlayer(1).setLumber(200);
				game.place("x0m1", PASSIVE, 300, 800);
				game.place("x0h1", 1, 800, 800);
				for (int i = 0; i < 5; i++) {
					game.place("x002", 1, 700 + (i * 50), 1000);
				}
				for (int i = 0; i < 2; i++) {
					game.place("x001", HOSTILE, 2200, 700 + (i * 100));
					game.place("x001", HOSTILE, 800 + (i * 100), 2500);
				}
			}
		}
	}

	@Test
	void computerPlayerGathersTrainsAndCreeps() throws IOException {
		goesOnTheSame(new Computer(), 20, 90, 5, 700);
	}

	/** A computer player that asks for a camp, with a wall before the nearest one that falls. */
	static class Wall extends Computer {
		@Override
		String computerScript() {
			final String script = super.computerScript();
			return script.substring(0, script.indexOf("native StartThread")) + String.join("\n",
					"function main takes nothing returns nothing", "call CreateCaptains()",
					"call SetCaptainHome(1, 800, 800)", "loop",
					"call Say(\"camp \" + I2S(GetHandleId(GetCreepCamp(0, 20, false))))", "call Sleep(0.5)", "endloop",
					"endfunction", "");
		}

		@Override
		void placed(final ContinuedGame game) {
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0h1", 1, 800, 800);
				game.place("x001", HOSTILE, 2200, 750);
				game.place("x001", HOSTILE, 850, 2500);
				for (int y = 64; y < 1700; y += 128) {
					game.place("x0b1", PASSIVE, 1600, y);
				}
			}
			if (step == 30) {
				for (int i = 4; i < 8; i++) {
					game.unit("x0b1", PASSIVE, i).kill(game.game);
				}
			}
		}
	}

	@Test
	void computerPlayerKnowsTheTerrainItReadBefore() throws IOException {
		goesOnTheSame(new Wall(), 20, 45, 1, 60);
	}

	/**
	 * A computer player with an amphibious group before a ford, and with an enemy beside its town. After it read the
	 * terrain the ford falls dry and the enemy is shut in; the computer player goes on by what it read.
	 */
	static class Shore extends Computer {
		@Override
		String units() {
			return super.units() + String.join("\n", "", "[x0a1]", OldSaveWorld.FIGHTER.replace("movetp=foot", "movetp=amph"),
					"acquire=600", "");
		}

		@Override
		String computerScript() {
			final String script = super.computerScript();
			return script.substring(0, script.indexOf("native StartThread")) + String.join("\n",
					"native AttackMoveXY takes integer x, integer y returns nothing",
					"native TownThreatened takes nothing returns boolean",
					"function main takes nothing returns nothing", "call CreateCaptains()",
					"call SetCaptainHome(1, 800, 2600)", "loop", "call InitAssault()", "call AddAssault(2, 'x0a1')",
					"call AttackMoveXY(2600, 2600)", "if TownThreatened() then", "call Say(\"threatened\")", "else",
					"call Say(\"quiet\")", "endif", "call Sleep(0.4)", "endloop", "endfunction", "");
		}

		private static void terrain(final ContinuedGame game, final int left, final int bottom, final int right, final int top,
				final short flag, final boolean on) {
			for (int y = bottom + 16; y < top; y += 32) {
				for (int x = left + 16; x < right; x += 32) {
					game.game.getPathingGrid().setTerrainFlag(x, y, flag, on);
				}
			}
		}

		@Override
		void placed(final ContinuedGame game) {
			terrain(game, 0, 0, 3200, 3200, PathingFlags.UNSWIMABLE, true);
			terrain(game, 1600, 0, 1792, 3200, PathingFlags.UNSWIMABLE, false);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0h1", 1, 800, 800);
				game.place("x0a1", 1, 800, 2600);
				game.place("x0a1", 1, 900, 2600);
				game.place("x002", 0, 1216, 832);
			}
			if (step == 50) {
				terrain(game, 1600, 0, 1792, 3200, PathingFlags.UNSWIMABLE, true);
				terrain(game, 1088, 704, 1344, 960, PathingFlags.UNWALKABLE, true);
				terrain(game, 1152, 768, 1280, 896, PathingFlags.UNWALKABLE, false);
			}
		}
	}

	@Test
	void computerPlayerKnowsTheShoreItReadBefore() throws IOException {
		goesOnTheSame(new Shore(), 35, 65, 2, 120);
	}

	/** The search from the town, away from the captain's home, stays the one that was asked. */
	@Test
	void computerPlayerKeepsItsSecondSearch() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Shore());
		game.playTo(30);
		final Object asked = game.computerKeeps("walkingElsewhere");
		final ContinuedGame loaded = game.savedAndLoaded();
		final Object kept = loaded.computerKeeps("walkingElsewhere");
		assertArrayEquals((float[]) TestObjects.get(asked, "distances"), (float[]) TestObjects.get(kept, "distances"));
		assertEquals(TestObjects.get(asked, "builtTick"), TestObjects.get(kept, "builtTick"));
		game.close();
		loaded.close();
	}

	private static final String NATIVES = String.join("\n", "type triggercondition extends agent",
			"type gamespeed extends handle", "type playercolor extends handle", "type terraindeformation extends handle",
			"type race extends handle", "type racepreference extends handle",
			"native ConvertRace takes integer i returns race",
			"native ConvertRacePref takes integer i returns racepreference",
			"native GetPlayerRace takes player p returns race",
			"native GetGameSpeed takes nothing returns gamespeed", "native SetGameSpeed takes gamespeed s returns nothing",
			"native ConvertGameSpeed takes integer i returns gamespeed",
			"native ConvertPlayerColor takes integer i returns playercolor",
			"native SetPlayerColor takes player p, playercolor c returns nothing",
			"native GetPlayerColor takes player p returns playercolor",
			"native GetStartLocationLoc takes integer i returns location",
			"native TerrainDeformCrater takes real x, real y, real r, real d, integer ms, boolean permanent returns terraindeformation",
			"native TerrainDeformWave takes real x, real y, real dx, real dy, real dist, real speed, real r, real d, integer trail, integer count returns terraindeformation",
			"native TerrainDeformStop takes terraindeformation t, integer ms returns nothing",
			"type conditionfunc extends boolexpr",
			"type filterfunc extends boolexpr", "type region extends agent", "type rect extends agent",
			"type group extends agent", "type force extends agent", "type location extends agent",
			"type fogmodifier extends agent", "type sound extends agent", "type quest extends agent",
			"type questitem extends handle", "type leaderboard extends agent", "type hashtable extends agent",
			"type fogstate extends handle", "type limitop extends eventid", "type unitevent extends eventid",
			"type playerstate extends handle",
			"native Condition takes code func returns conditionfunc",
			"native Filter takes code func returns filterfunc",
			"native TriggerAddCondition takes trigger t, boolexpr c returns triggercondition",
			"native TriggerRegisterTimerEvent takes trigger t, real timeout, boolean periodic returns event",
			"native TriggerRegisterVariableEvent takes trigger t, string name, limitop op, real v returns event",
			"native ConvertLimitOp takes integer i returns limitop",
			"native TriggerRegisterEnterRegion takes trigger t, region r, boolexpr f returns event",
			"native TriggerRegisterLeaveRegion takes trigger t, region r, boolexpr f returns event",
			"native TriggerRegisterUnitInRange takes trigger t, unit u, real range, boolexpr f returns event",
			"native TriggerEvaluate takes trigger t returns boolean",
			"native TriggerExecute takes trigger t returns nothing", "native DestroyTrigger takes trigger t returns nothing",
			"native TriggerSleepAction takes real timeout returns nothing",
			"native TriggerWaitForSound takes sound s, real offset returns nothing",
			"native CreateTimer takes nothing returns timer",
			"native TimerStart takes timer t, real timeout, boolean periodic, code f returns nothing",
			"native TimerGetRemaining takes timer t returns real", "native PauseTimer takes timer t returns nothing",
			"native ResumeTimer takes timer t returns nothing", "native DestroyTimer takes timer t returns nothing",
			"native Rect takes real a, real b, real c, real d returns rect",
			"native CreateRegion takes nothing returns region",
			"native RegionAddRect takes region r, rect q returns nothing",
			"native CreateGroup takes nothing returns group", "native GroupAddUnit takes group g, unit u returns boolean",
			"native GroupEnumUnitsInRect takes group g, rect r, boolexpr f returns nothing",
			"native ForGroup takes group g, code c returns nothing", "native DestroyGroup takes group g returns nothing",
			"native GetEnumUnit takes nothing returns unit", "native GetFilterUnit takes nothing returns unit",
			"native GetUnitX takes unit u returns real", "native GetOwningPlayer takes unit u returns player",
			"native CreateForce takes nothing returns force",
			"native ForceAddPlayer takes force f, player p returns nothing",
			"native ForceClear takes force f returns nothing",
			"native CripplePlayer takes player p, force f, boolean flag returns nothing",
			"native IsUnitVisible takes unit u, player p returns boolean",
			"native ConvertFogState takes integer i returns fogstate",
			"native CreateFogModifierRect takes player p, fogstate s, rect r, boolean shared, boolean after returns fogmodifier",
			"native FogModifierStart takes fogmodifier m returns nothing",
			"native FogModifierStop takes fogmodifier m returns nothing",
			"native DestroyFogModifier takes fogmodifier m returns nothing",
			"native CreateQuest takes nothing returns quest",
			"native QuestSetCompleted takes quest q, boolean b returns nothing",
			"native IsQuestCompleted takes quest q returns boolean",
			"native QuestCreateItem takes quest q returns questitem",
			"native QuestItemSetCompleted takes questitem q, boolean b returns nothing",
			"native IsQuestItemCompleted takes questitem q returns boolean",
			"native CreateLeaderboard takes nothing returns leaderboard",
			"native LeaderboardGetItemCount takes leaderboard b returns integer",
			"native PlayerSetLeaderboard takes player p, leaderboard b returns nothing",
			"native PlayerGetLeaderboard takes player p returns leaderboard",
			"native InitHashtable takes nothing returns hashtable",
			"native SaveInteger takes hashtable h, integer a, integer b, integer v returns nothing",
			"native LoadInteger takes hashtable h, integer a, integer b returns integer",
			"native SaveUnitHandle takes hashtable h, integer a, integer b, unit u returns boolean",
			"native LoadUnitHandle takes hashtable h, integer a, integer b returns unit",
			"native GetRandomInt takes integer a, integer b returns integer",
			"native GetRandomReal takes real a, real b returns real",
			"native CreateUnit takes player p, integer id, real x, real y, real f returns unit",
			"native KillUnit takes unit u returns nothing", "native RemoveUnit takes unit u returns nothing",
			"native IssuePointOrder takes unit u, string order, real x, real y returns boolean",
			"native ExecuteFunc takes string name returns nothing", "native B2S takes boolean b returns string",
				"native DzTriggerRegisterSyncData takes trigger t, string prefix, boolean server returns nothing",
				"native DzSyncData takes string prefix, string data returns nothing",
				"native DzGetTriggerSyncData takes nothing returns string",
			"native JNObjectScoreAdd takes string user, string field, integer value returns nothing",
			"native JNObjectScoreGet takes string user, string field returns integer", "");

	/** A map whose script is what the test is about. */
	static class Scripted extends ContinuedGame.Story {
		private final String script;

		Scripted(final String... lines) {
			this.script = NATIVES + String.join("\n", lines) + "\n";
		}

		@Override
		String units() {
			return FIGHTERS;
		}

		@Override
		String script() {
			return this.script;
		}
	}

	/** Threads asleep, timers, regions, fog, quests, groups and tables of a map's script. */
	static class Scripts extends Scripted {
		Scripts() {
			super("globals",
					"unit walker", "unit other", "region zone", "rect area", "fogmodifier fog", "quest task", "questitem part",
					"leaderboard board", "force viewers", "hashtable table", "timer periodic", "timer once", "real watched = 0",
					"integer count = 0", "integer array numbers", "group kept", "endglobals",
					"function SayB takes string what, boolean b returns nothing", "if b then", "call Say(what + \" yes\")", "else",
					"call Say(what + \" no\")", "endif", "endfunction",
					"function IsMine takes nothing returns boolean",
					"return GetOwningPlayer(GetFilterUnit()) == Player(0)", "endfunction",
					"function InArea takes nothing returns boolean", "return GetUnitX(GetFilterUnit()) > 0", "endfunction",
					"function Always takes nothing returns boolean", "return true", "endfunction",
					"function SayEnum takes nothing returns nothing",
					"call Say(\"enum \" + I2S(GetHandleId(GetEnumUnit())))", "endfunction",
					"function Entered takes nothing returns nothing", "call Say(\"entered \" + R2S(GetUnitX(GetTriggerUnit())))",
					"call TriggerSleepAction(0.4)", "call Say(\"entered, later \" + I2S(GetHandleId(GetTriggerUnit())))",
					"endfunction", "function Left takes nothing returns nothing",
					"call Say(\"left \" + R2S(GetUnitX(GetTriggerUnit())))", "endfunction",
					"function Near takes nothing returns nothing", "call Say(\"near \" + I2S(GetHandleId(GetTriggerUnit())))",
					"endfunction", "function Watched takes nothing returns nothing", "call Say(\"watched \" + R2S(watched))",
					"endfunction", "function Tick takes nothing returns nothing", "local group g = CreateGroup()",
					"local timer t", "set count = count + 1", "set watched = watched + 1",
					"set numbers[count] = GetRandomInt(0, 1000)",
					"call Say(\"tick \" + I2S(count) + \" \" + I2S(numbers[count]) + \" \" + R2S(TimerGetRemaining(once)))",
					"call GroupEnumUnitsInRect(g, area, Condition(function InArea))", "call ForGroup(g, function SayEnum)",
					"call DestroyGroup(g)", "set g = null", "call Say(\"handles \" + I2S(GetHandleId(Condition(function IsMine))) + \" \" + I2S(GetHandleId(Condition(function InArea))))",
					"call SayB(\"seen\", IsUnitVisible(other, Player(0)))",
					"call Say(\"board \" + I2S(GetHandleId(PlayerGetLeaderboard(Player(0)))))",
					"call SaveInteger(table, count, 1, numbers[count])", "call Say(I2S(LoadInteger(table, count - 1, 1)))",
					"call Say(I2S(GetHandleId(LoadUnitHandle(table, 0, 0))))", "if count == 3 then",
					"call CripplePlayer(Player(1), viewers, false)", "call FogModifierStart(fog)", "elseif count == 5 then",
					"call FogModifierStop(fog)", "call DestroyFogModifier(fog)", "call QuestSetCompleted(task, true)",
					"call QuestItemSetCompleted(part, true)", "elseif count == 6 then", "call PauseTimer(once)",
					"elseif count == 7 then", "call ResumeTimer(once)", "endif",
					"call SayB(\"quest\", IsQuestCompleted(task) and IsQuestItemCompleted(part))", "endfunction",
					"function Once takes nothing returns nothing", "call Say(\"once\")", "endfunction",
					"function Deep takes integer depth returns integer", "if depth == 0 then", "call TriggerSleepAction(0.35)",
					"return GetRandomInt(1, 100)", "endif", "return Deep(depth - 1) + depth", "endfunction",
					"function Sleeper takes nothing returns nothing", "local integer i = 0", "local unit made", "loop",
					"exitwhen i >= 6", "call Say(\"sleeper \" + I2S(i) + \" \" + I2S(Deep(3)))",
					"set made = CreateUnit(Player(1), 'x001', 2200, 700 + i * 90, 0)", "call TriggerSleepAction(0.2)",
					"if i == 2 then", "call RemoveUnit(made)", "elseif i == 3 then", "call KillUnit(made)", "endif",
					"set i = i + 1", "endloop", "set made = null", "endfunction", "function main takes nothing returns nothing",
					"local trigger t = CreateTrigger()", "call HearAllUnits()", "set area = Rect(900, 900, 1300, 1300)",
					"set zone = CreateRegion()", "call RegionAddRect(zone, area)",
					"set walker = CreateUnit(Player(0), 'x001', 700, 1100, 0)",
					"set other = CreateUnit(Player(1), 'x001', 3000, 3000, 0)",
					"call TriggerRegisterEnterRegion(t, zone, Filter(function IsMine))",
					"call TriggerAddAction(t, function Entered)", "set t = CreateTrigger()",
					"call TriggerRegisterLeaveRegion(t, zone, null)", "call TriggerAddAction(t, function Left)",
					"set t = CreateTrigger()", "call TriggerRegisterUnitInRange(t, walker, 300, null)",
					"call TriggerAddAction(t, function Near)", "set t = CreateTrigger()",
					"call TriggerRegisterVariableEvent(t, \"watched\", ConvertLimitOp(2), 4)",
					"call TriggerAddAction(t, function Watched)", "set t = CreateTrigger()",
					"call TriggerRegisterTimerEvent(t, 0.5, false)", "call TriggerAddCondition(t, Condition(function Always))",
					"call TriggerAddAction(t, function Sleeper)", "set table = InitHashtable()",
					"call SaveUnitHandle(table, 0, 0, walker)", "set viewers = CreateForce()",
					"call ForceAddPlayer(viewers, Player(0))", "call CripplePlayer(Player(1), viewers, true)",
					"set fog = CreateFogModifierRect(Player(0), ConvertFogState(4), Rect(2800, 2800, 3300, 3300), true, false)",
					"set task = CreateQuest()", "set part = QuestCreateItem(task)",
					"set board = CreateLeaderboard()",
					"call PlayerSetLeaderboard(Player(0), board)", "set periodic = CreateTimer()",
					"call TimerStart(periodic, 0.5, true, function Tick)", "set once = CreateTimer()",
					"call TimerStart(once, 3.3, false, function Once)",
					"call IssuePointOrder(walker, \"move\", 1700, 1100)", "call Always()", "set t = null", "endfunction");
		}
	}

	@Test
	void scriptsSleepAndCountOn() throws IOException {
		goesOnTheSame(new Scripts(), 5, 110, 3, 200);
	}

	/** Dialogs a player answers, one with a trigger of its button, and a thread that waits for a sound. */
	static class DialogsAndSounds extends Scripted {
		DialogsAndSounds() {
			super("type dialog extends agent", "type button extends agent", "globals", "dialog asked", "button yes",
					"sound voice", "endglobals", "native NewDialog takes nothing returns dialog",
					"native NewButton takes nothing returns button",
					"native TriggerRegisterDialogEvent takes trigger t, dialog d returns event",
					"native TriggerRegisterDialogButtonEvent takes trigger t, button b returns event",
					"native GetClickedButton takes nothing returns button",
					"native GetClickedDialog takes nothing returns dialog",
					"native NewSound takes nothing returns sound", "native PlaySound takes sound s returns nothing",
					"native GetSoundIsPlaying takes sound s returns boolean",
					"function Answered takes nothing returns nothing",
					"if GetClickedButton() == yes and GetClickedDialog() == asked then", "call Say(\"yes\")", "endif",
					"call TriggerSleepAction(0.3)", "call Say(I2S(GetHandleId(GetClickedButton())))", "endfunction",
					"function Speak takes nothing returns nothing", "call PlaySound(voice)",
					"call TriggerWaitForSound(voice, 0.5)", "call Say(\"spoken\")", "call TriggerWaitForSound(voice, 0)",
					"if GetSoundIsPlaying(voice) then", "call Say(\"still\")", "endif", "call Say(\"silent\")",
					"endfunction", "function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"set asked = NewDialog()", "set yes = NewButton()", "call TriggerRegisterDialogEvent(t, asked)",
					"call TriggerAddAction(t, function Answered)", "set t = CreateTrigger()",
					"call TriggerRegisterDialogButtonEvent(t, yes)", "call TriggerAddAction(t, function Answered)",
					"set voice = NewSound()", "set t = CreateTrigger()",
					"call TriggerRegisterTimerEvent(t, 0.5, false)", "call TriggerAddAction(t, function Speak)", "endfunction");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if ((step == 15) || (step == 25)) {
				final int asked = ((CScriptDialog) game.global("asked")).getHandleId();
				final int yes = ((CScriptDialogButton) game.global("yes")).getHandleId();
				game.command(0, player -> player.clickDialogButton(asked, yes));
			}
		}

		@Override
		void clicked(final ContinuedGame game, final int player) {
			((CScriptDialogButton) game.global("yes")).click((CScriptDialog) game.global("asked"),
					game.game.getPlayer(player), false);
		}
	}

	@Test
	void dialogsAreAnsweredAndSoundsWaitedFor() throws IOException {
		goesOnTheSame(new DialogsAndSounds(), 5, 45, 1, 60);
	}

	/** Threads that sleep below other calls, with the values those had already worked out, and in calls of the engine. */
	static class NestedWaits extends Scripted {
		NestedWaits() {
			super("native GetTriggeringTrigger takes nothing returns trigger", "globals", "trigger inner", "trigger gone",
					"integer passed = 0", "endglobals",
					"function Wait takes string name, real time, integer result returns integer",
					"local integer array kept", "local integer random = GetRandomInt(0, 1000)", "set kept[7] = random",
					"call TriggerSleepAction(time)", "call Say(name + \" \" + I2S(kept[7] - random + result))",
					"return result", "endfunction",
					"function Between takes string name, integer a, integer b returns string",
					"return name + \":\" + I2S(a) + \",\" + I2S(Wait(name, 0.15, b)) + \",\" + I2S(a * 10 + Wait(name + \"2\", 0.1, b))",
					"endfunction", "function Truth takes integer i returns boolean",
					"return Wait(\"truth\", 0.1, i) > 1 and Wait(\"second\", 0.1, i) > 2 or Wait(\"third\", 0.1, i) == 0", "endfunction",
					"function Loops takes nothing returns nothing", "local integer i = 0", "local integer array sums",
					"local unit u", "loop", "exitwhen Truth(i) and i > 3",
					"set sums[Wait(\"index\", 0.05, i)] = GetRandomInt(1, 9) * 100 + Wait(\"value\", 0.1, i)",
					"if Wait(\"if\", 0.1, i) == 2 then", "set u = CreateUnit(Player(1), 'x001', 700 + Wait(\"unit\", 0.1, i), 900, 0)",
					"call Say(Between(I2S(GetHandleId(u)), sums[i], GetRandomInt(1, 9)))", "endif", "set i = i + 1", "endloop",
					"call Say(\"loops \" + I2S(sums[0] + sums[1] * 2 + sums[2] * 3 + sums[3] * 5))", "set u = null", "endfunction",
					"function Named takes nothing returns nothing", "set passed = passed + 1",
					"call Say(Between(\"named\", passed, 3))", "endfunction",
					"function Inner takes nothing returns nothing", "call Say(\"inner \" + I2S(GetHandleId(GetTriggeringTrigger())))",
					"call ExecuteFunc(\"Named\")", "call Say(Between(\"inner\", passed, 4))",
					"call Say(\"still \" + I2S(GetHandleId(GetTriggeringTrigger())))", "endfunction",
					"function Gone takes nothing returns nothing", "call DestroyTrigger(GetTriggeringTrigger())",
					"call Say(Between(\"gone\", 1, 2))", "endfunction",
					"function Each takes nothing returns nothing", "call Say(\"each \" + I2S(GetHandleId(GetEnumUnit())))",
					"call Say(Between(\"each\", 5, 6))", "call Say(\"each \" + I2S(GetHandleId(GetEnumUnit())))", "endfunction",
					"function Holds takes nothing returns boolean", "call Say(\"holds\")",
					"return Wait(\"condition\", 0.2, 1) == 1", "endfunction",
					"function Outer takes nothing returns nothing", "local group g = CreateGroup()",
					"call GroupAddUnit(g, CreateUnit(Player(0), 'x001', 500, 500, 0))",
					"call GroupAddUnit(g, CreateUnit(Player(0), 'x001', 600, 500, 0))",
					"call Say(\"outer \" + I2S(GetHandleId(GetTriggeringTrigger())))", "call TriggerExecute(inner)",
					"call Say(Between(\"outer\", 7, 8))", "call TriggerExecute(gone)", "call ForGroup(g, function Each)",
					"call Say(Between(\"last\", 1, 1))", "call DestroyGroup(g)", "set g = null", "call Loops()", "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call TriggerRegisterTimerEvent(t, 0.25, false)", "call TriggerAddAction(t, function Outer)",
					"set t = CreateTrigger()", "call TriggerRegisterTimerEvent(t, 1.2, true)",
					"call TriggerAddCondition(t, Condition(function Holds))", "call TriggerAddAction(t, function Named)",
					"set inner = CreateTrigger()", "call TriggerAddAction(inner, function Inner)", "set gone = CreateTrigger()",
					"call TriggerAddAction(gone, function Gone)", "set t = null", "endfunction");
		}
	}

	@Test
	void threadsWaitInsideCalls() throws IOException {
		goesOnTheSame(new NestedWaits(), 5, 150, 2, 250);
	}

	/** Lightnings a script makes, moves, colours, asks and destroys, some of them twice, and the numbers of their handles. */
	static class Lightnings extends Scripted {
		Lightnings() {
			super("type lightning extends handle",
					"native AddLightning takes string s, boolean b, real x, real y, real x2, real y2 returns lightning",
					"native AddLightningEx takes string s, boolean b, real x, real y, real z, real x2, real y2, real z2 returns lightning",
					"native MoveLightning takes lightning l, boolean b, real x, real y, real x2, real y2 returns boolean",
					"native MoveLightningEx takes lightning l, boolean b, real x, real y, real z, real x2, real y2, real z2 returns boolean",
					"native DestroyLightning takes lightning l returns boolean",
					"native SetLightningColor takes lightning l, real r, real g, real b, real a returns boolean",
					"native GetLightningColorR takes lightning l returns real",
					"native GetLightningColorA takes lightning l returns real", "globals", "lightning array bolts",
					"integer count = 0", "endglobals", "function Told takes string what, boolean b returns nothing",
					"if b then", "call Say(what + \" yes\")", "else", "call Say(what + \" no\")", "endif", "endfunction",
					"function Colour takes string what, lightning l returns nothing",
					"call Say(what + R2S(GetLightningColorR(l)) + \" \" + R2S(GetLightningColorA(l)))", "endfunction",
					"function Turn takes nothing returns nothing", "local integer kind = count - count / 5 * 5",
					"if kind == 0 then", "set bolts[count] = AddLightningEx(\"CLPB\", true, 500, 500, 50, 900, 900, 90)",
					"elseif kind == 1 then", "set bolts[count] = AddLightning(\"none\", true, 500, 500, 900, 900)", "else",
					"set bolts[count] = AddLightning(\"CLPB\", false, 500, 500 + count, 900, 900)", "endif",
					"call Say(\"bolt \" + I2S(GetHandleId(bolts[count])))", "call Colour(\"new \", bolts[count])",
					"call Told(\"colour\", SetLightningColor(bolts[count], 0.25, 0.5, 1, 0.1 * kind))",
					"call Colour(\"set \", bolts[count])",
					"call Told(\"move\", MoveLightning(bolts[count], true, 600, 600, 700, 700 + count))",
					"if count > 3 then",
					"call Told(\"old move\", MoveLightningEx(bolts[count - 3], true, 1, 2, 3, 4, 5, 6))",
					"call Colour(\"old \", bolts[count - 3])",
					"call Told(\"destroy\", DestroyLightning(bolts[count - 3]))",
					"call Told(\"again\", DestroyLightning(bolts[count - 3]))",
					"call Told(\"gone move\", MoveLightning(bolts[count - 4], true, 1, 2, 3, 4))",
					"call Told(\"gone colour\", SetLightningColor(bolts[count - 4], 1, 1, 1, 1))",
					"call Colour(\"gone \", bolts[count - 4])", "if kind == 2 then", "set bolts[count - 4] = null", "endif",
					"endif", "set count = count + 1", "endfunction", "function main takes nothing returns nothing",
					"call TimerStart(CreateTimer(), 0.15, true, function Turn)", "endfunction");
		}
	}

	@Test
	void lightningsOfAScript() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Lightnings());
		game.playTo(30);
		final String said = game.said.toString();
		assertTrue(said.contains("old move yes") && said.contains("destroy yes") && said.contains("again no")
				&& said.contains("old 0.2"), said);
		game.close();
		goesOnTheSame(new Lightnings(), 5, 80, 4, 120);
	}

	@Test
	void aSaveGrowsWithTheHandlesInUse() throws IOException {
		final ContinuedGame.Story story = new Scripted("type ability extends agent", "globals", "integer sum = 0",
				"endglobals", "native BlzGetUnitAbilityByIndex takes unit u, integer i returns ability",
				"function Ask takes integer i returns nothing",
				"local unit u = CreateUnit(Player(0), 'x001', 500 + i * 60, 1000, 0)",
				"set sum = sum + GetHandleId(BlzGetUnitAbilityByIndex(u, 0)) + GetHandleId(BlzGetUnitAbilityByIndex(u, 1))",
				"endfunction", "function main takes nothing returns nothing", "local integer i = 0", "loop",
				"exitwhen i == 40", "call Ask(i)", "set i = i + 1", "endloop", "call Say(I2S(sum))", "endfunction");
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(5);
		// Abilities are numbered from two million above the other handles.
		assertTrue(game.said.get(0).length() > 8, game.said.get(0));
		final int bytes = game.savedBytes();
		assertTrue(bytes < 1000000, bytes + " bytes");
		game.close();
		goesOnTheSame(story, 5, 6, 1, 10);
	}

	private static ContinuedGame.Story withAbility(final String... lines) {
		return new Scripted("type ability extends agent", "globals", "unit u = null", "integer last = 0", "endglobals",
				"native BlzGetUnitAbility takes unit u, integer i returns ability",
				"native UnitAddAbility takes unit u, integer i returns boolean",
				"native UnitRemoveAbility takes unit u, integer i returns boolean",
				"function AddAskRemove takes nothing returns nothing", "call UnitAddAbility(u, 'AHad')",
				"set last = GetHandleId(BlzGetUnitAbility(u, 'AHad'))", "call UnitRemoveAbility(u, 'AHad')",
				"endfunction", String.join("\n", lines)) {
			@Override
			String abilities() {
				return new Spells().abilities();
			}
		};
	}

	@Test
	void abilitiesAskedForTheirNumberAreLetGoWhenTheyAreRemoved() throws IOException {
		final ContinuedGame game = new ContinuedGame(withAbility("function Turn takes nothing returns nothing",
				"local integer i = 0", "loop", "exitwhen i == 100", "call AddAskRemove()", "set i = i + 1", "endloop",
				"endfunction", "function main takes nothing returns nothing",
				"set u = CreateUnit(Player(0), 'x001', 500, 1000, 0)",
				"call TimerStart(CreateTimer(), 0.05, true, function Turn)", "endfunction"));
		game.playTo(10);
		final int first = game.game.getHandleIdAllocator().getNextId();
		final int bytes = game.savedBytes();
		game.playTo(40);
		assertTrue((game.game.getHandleIdAllocator().getNextId() - first) >= 3000);
		assertTrue((game.savedBytes() - bytes) < 2000, bytes + " bytes, later " + game.savedBytes());
		game.close();
	}

	@Test
	void aScriptThatReadsNumbersAsHandlesStillFindsARemovedAbility() throws IOException {
		final ContinuedGame game = new ContinuedGame(withAbility("function Back takes integer i returns ability",
				"return i", "return null", "endfunction", "function Tell takes nothing returns nothing",
				"if last != 0 and GetHandleId(Back(last)) == last then", "call Say(\"found\")", "endif", "endfunction",
				"function main takes nothing returns nothing", "set u = CreateUnit(Player(0), 'x001', 500, 1000, 0)",
				"call AddAskRemove()", "call TimerStart(CreateTimer(), 0.2, false, function Tell)", "endfunction"));
		game.playTo(10);
		assertTrue(game.said.toString().contains("found"), game.said.toString());
		game.close();
	}

	@TestFactory
	Stream<DynamicTest> savesInARowAndRightAfterALoad() {
		return Stream.of(savedAgain(new Fight(), 120, 25, 45), savedAgain(new Harvest(), 200, 45, 90),
				savedAgain(new Town(), 220, 40, 120), savedAgain(new Walks(), 100, 10, 40),
				savedAgain(new Creeps(), 200, 20, 60), savedAgain(new Carriers(), 150, 20, 80),
				savedAgain(new Spells(), 100, 12, 40), savedAgain(new Items(), 120, 20, 60),
				savedAgain(new Computer(), 150, 25, 60), savedAgain(new Shore(), 90, 36, 55),
				savedAgain(new Scripts(), 150, 1, 15, 50, 90), savedAgain(new DialogsAndSounds(), 60, 14, 27),
				savedAgain(new Lightnings(), 120, 10, 41, 77), savedAgain(new NestedWaits(), 200, 7, 20, 60, 130));
	}

	private static DynamicTest savedAgain(final ContinuedGame.Story story, final int end, final int... steps) {
		return DynamicTest.dynamicTest(story.getClass().getSimpleName(),
				() -> assertEquals("", ContinuedGame.differencesSavedAgain(story, end, steps)));
	}

	@Test
	void crippledPlayersUnitsAreHiddenAgain() throws IOException {
		goesOnTheSame(new Scripted("globals", "unit other", "force viewers", "endglobals",
				"function Look takes nothing returns nothing", "if IsUnitVisible(other, Player(0)) then",
				"call Say(\"seen\")", "endif", "endfunction", "function Hide takes nothing returns nothing",
				"call CripplePlayer(Player(1), viewers, false)", "endfunction",
				"function main takes nothing returns nothing",
				"set other = CreateUnit(Player(1), 'x001', 3000, 3000, 0)", "set viewers = CreateForce()",
				"call ForceAddPlayer(viewers, Player(0))", "call CripplePlayer(Player(1), viewers, true)",
				"call TimerStart(CreateTimer(), 0.2, true, function Look)",
				"call TimerStart(CreateTimer(), 1, false, function Hide)", "endfunction"), 5, 25, 1, 60);
	}

	@Test
	void filterOnlyGroupScansUseKeepsItsHandle() throws IOException {
		goesOnTheSame(new Scripted("function Any takes nothing returns boolean", "return true", "endfunction",
				"function Scan takes nothing returns nothing", "local group g = CreateGroup()",
				"call GroupEnumUnitsInRect(g, Rect(0, 0, 900, 900), Filter(function Any))",
				"call DestroyGroup(g)", "set g = null", "endfunction",
				"function Ask takes nothing returns nothing", "call Say(I2S(GetHandleId(Filter(function Any))))",
				"endfunction", "function main takes nothing returns nothing",
				"call TimerStart(CreateTimer(), 0.2, true, function Scan)",
				"call TimerStart(CreateTimer(), 1, false, function Ask)", "endfunction"), 5, 15, 1, 30);
	}

	@Test
	void aLoadedGameRestartsWithItsComputersAtTheirDifficulty() throws IOException {
		final ContinuedGame game = new ContinuedGame(new ContinuedGame.Story());
		game.playTo(3);
		game.game.getPlayer(1).setController(CMapControl.COMPUTER);
		game.game.getPlayer(1).setSlotState(CPlayerSlotState.PLAYING);
		game.game.getPlayer(1).setAIDifficulty(AIDifficulty.INSANE);
		final ContinuedGame loaded = game.savedAndLoaded();
		TestObjects.set(loaded.viewer(), "gameExit", new CGameExit());
		loaded.viewer().setRestartAsNextLevel();
		assertEquals("1::INSANE", loaded.viewer().getGameExit().getNextComputerSlots());
		game.close();
		loaded.close();
	}

	@Test
	void mapSettingsAndPlayerColorsAScriptSetStay() throws IOException {
		goesOnTheSame(new Scripted("function Show takes nothing returns nothing",
				"call Say(I2S(GetHandleId(GetGameSpeed())) + \" \" + I2S(GetHandleId(GetPlayerColor(Player(1)))) + \" \" + I2S(GetHandleId(GetStartLocationLoc(0))))",
				"endfunction", "function main takes nothing returns nothing", "call SetGameSpeed(ConvertGameSpeed(1))",
				"call SetPlayerColor(Player(1), ConvertPlayerColor(77))",
				"call TimerStart(CreateTimer(), 0.2, true, function Show)", "endfunction"), 5, 15, 1, 30);
	}

	@Test
	void terrainAScriptDeformsAfterALoadIsTheGamesOwn() throws IOException {
		goesOnTheSame(new Scripted("function Dent takes nothing returns nothing",
				"call TerrainDeformStop(TerrainDeformCrater(500.0, 500.0, 200.0, 60.0, 100, true), 50)",
				"call TerrainDeformWave(0.0, 0.0, 900.0, 900.0, 600.0, 300.0, 100.0, 50.0, 40, 1)", "endfunction",
				"function main takes nothing returns nothing", "call TimerStart(CreateTimer(), 0.7, true, function Dent)",
				"endfunction"), 5, 15, 1, 60);
	}

	@Test
	void racesAndUnknownConstantsAreStillTheSame() throws IOException {
		goesOnTheSame(new Scripted("globals", "race human", "race own", "playercolor odd", "racepreference pref", "endglobals",
				"function Show takes nothing returns nothing",
				"if human == ConvertRace(1) and own == GetPlayerRace(Player(0)) and own == ConvertRace(GetHandleId(own)) then",
				"call Say(\"race\")", "endif", "if odd == ConvertPlayerColor(77) and pref == ConvertRacePref(1) then",
				"call Say(\"odd\")", "endif",
				"endfunction", "function main takes nothing returns nothing", "set human = ConvertRace(1)", "set own = GetPlayerRace(Player(0))",
				"set odd = ConvertPlayerColor(77)", "set pref = ConvertRacePref(1)",
				"call TimerStart(CreateTimer(), 0.2, true, function Show)", "endfunction"), 5, 15, 1, 30);
	}

	@Test
	void handlesMadeAfterALoadGetNumbersOfTheirOwn() throws IOException {
		goesOnTheSame(new Scripted("function Make takes nothing returns nothing", "local trigger t = CreateTrigger()",
				"call Say(I2S(GetHandleId(t)) + \" \" + I2S(GetHandleId(TriggerAddAction(t, function Make))) + \" \" + I2S(GetHandleId(CreateTimer())))",
				"endfunction", "function main takes nothing returns nothing",
				"call TimerStart(CreateTimer(), 0.2, true, function Make)", "endfunction"), 5, 15, 1, 30);
	}

	@Test
	void eventOfAVariableOnlyKnownByNameStillFires() throws IOException {
		goesOnTheSame(new Scripted("function Changed takes nothing returns nothing", "call Say(\"changed\")", "endfunction",
				"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
				"call TriggerRegisterVariableEvent(t, \"kept\", ConvertLimitOp(2), 20)",
				"call TriggerAddAction(t, function Changed)", "endfunction") {
			@Override
			void before(final int step, final ContinuedGame game) {
				game.game.getGlobalScope().scriptVariableChanged("kept", step - 1, step);
			}
		}, 5, 15, 1, 30);
	}

	@Test
	void leaderboardOfAPlayerIsFoundAgain() throws IOException {
		goesOnTheSame(new Scripted("function Look takes nothing returns nothing",
				"call Say(I2S(GetHandleId(PlayerGetLeaderboard(Player(0)))))", "endfunction",
				"function main takes nothing returns nothing",
				"call PlayerSetLeaderboard(Player(0), CreateLeaderboard())",
				"call TimerStart(CreateTimer(), 0.2, true, function Look)", "endfunction"), 5, 15, 1, 30);
	}

	@Test
	void platformKeepsItsValuesAndTriggers() throws IOException {
		goesOnTheSame(new Scripted("function Got takes nothing returns nothing", "call Say(DzGetTriggerSyncData())",
				"call JNObjectScoreAdd(\"user\", \"field\", 5)", "call Say(I2S(JNObjectScoreGet(\"user\", \"field\")))",
				"endfunction", "function Send takes nothing returns nothing", "call DzSyncData(\"p\", \"data\")",
				"endfunction", "function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
				"call DzTriggerRegisterSyncData(t, \"p\", false)", "call TriggerAddAction(t, function Got)",
				"call TimerStart(CreateTimer(), 0.2, true, function Send)", "endfunction") {
			@Override
			boolean sendsData() {
				return true;
			}
		}, 5, 15, 1, 30);
	}

	/** A map with an interface of its own, whose frames stand in variables, a hashtable, a sleeping thread and triggers. */
	static class OwnInterface extends Scripted {
		OwnInterface() {
			super("type framehandle extends handle", "type originframetype extends handle",
					"type framepointtype extends handle", "type frameeventtype extends handle",
					"native ConvertOriginFrameType takes integer i returns originframetype",
					"native ConvertFramePointType takes integer i returns framepointtype",
					"native ConvertFrameEventType takes integer i returns frameeventtype",
					"native BlzLoadTOCFile takes string f returns boolean",
					"native BlzGetOriginFrame takes originframetype t, integer i returns framehandle",
					"native BlzCreateFrame takes string n, framehandle o, integer p, integer c returns framehandle",
					"native BlzCreateFrameByType takes string t, string n, framehandle o, string i, integer c returns framehandle",
					"native BlzGetFrameByName takes string n, integer c returns framehandle",
					"native BlzDestroyFrame takes framehandle f returns nothing",
					"native BlzFrameSetText takes framehandle f, string t returns nothing",
					"native BlzFrameGetText takes framehandle f returns string",
					"native BlzFrameGetName takes framehandle f returns string",
					"native BlzFrameSetVisible takes framehandle f, boolean b returns nothing",
					"native BlzFrameSetAbsPoint takes framehandle f, framepointtype p, real x, real y returns nothing",
					"native BlzTriggerRegisterFrameEvent takes trigger t, framehandle f, frameeventtype e returns event",
					"native BlzGetTriggerFrame takes nothing returns framehandle",
					"native BlzGetTriggerFrameEvent takes nothing returns frameeventtype",
					"native SaveFrameHandle takes hashtable h, integer a, integer b, framehandle f returns boolean",
					"native LoadFrameHandle takes hashtable h, integer a, integer b returns framehandle", "globals",
					"framehandle window", "framehandle title", "framehandle array lines", "hashtable table", "integer count = 0",
					"trigger clicks", "constant frameeventtype CLICK = ConvertFrameEventType(1)", "endglobals", "function SayFrame takes string what, framehandle f returns nothing",
					"call Say(what + \" \" + I2S(GetHandleId(f)) + \" \" + BlzFrameGetName(f) + \" \" + BlzFrameGetText(f))",
					"endfunction", "function Clicked takes nothing returns nothing",
					"local framehandle f = BlzGetTriggerFrame()", "call SayFrame(\"clicked\", f)",
					"if BlzGetTriggerFrameEvent() == CLICK then", "call Say(\"by a click\")", "endif",
					"call SayFrame(\"of the table\", LoadFrameHandle(table, 1, GetHandleId(f)))",
					"call TriggerSleepAction(0.3)", "call SayFrame(\"later\", f)", "endfunction",
					"function Tick takes nothing returns nothing", "set count = count + 1",
					"call BlzFrameSetText(title, \"time \" + I2S(count))", "call SayFrame(\"title\", title)",
					"call SayFrame(\"named\", BlzGetFrameByName(\"OwnTitle\", 3))", "if lines[count] != null then",
					"call BlzDestroyFrame(lines[count])", "endif",
					"set lines[count] = BlzCreateFrameByType(\"TEXT\", \"Line\" + I2S(count), window, \"\", count)",
					"call BlzFrameSetText(lines[count], I2S(count))",
					"if count > 3 then", "call BlzDestroyFrame(lines[count - 3])", "call SayFrame(\"gone\", lines[count - 3])",
					"if count > 4 then", "call Say(\"long gone \" + BlzFrameGetName(lines[count - 4]))", "endif",
					"endif", "call SaveFrameHandle(table, 1, GetHandleId(lines[count]), lines[count])",
					"call BlzTriggerRegisterFrameEvent(clicks, lines[count], ConvertFrameEventType(1))",
					"endfunction", "function main takes nothing returns nothing", "set table = InitHashtable()",
					"call BlzLoadTOCFile(\"Own.toc\")",
					"set window = BlzCreateFrame(\"OwnWindow\", BlzGetOriginFrame(ConvertOriginFrameType(0), 0), 0, 3)",
					"call BlzFrameSetAbsPoint(window, ConvertFramePointType(4), 0.4, 0.3)",
					"set title = BlzGetFrameByName(\"OwnTitle\", 3)", "call SaveFrameHandle(table, 1, GetHandleId(title), window)",
					"set clicks = CreateTrigger()", "call TriggerAddAction(clicks, function Clicked)",
					"call BlzTriggerRegisterFrameEvent(clicks, title, ConvertFrameEventType(1))",
					"call TimerStart(CreateTimer(), 0.25, true, function Tick)", "endfunction");
		}

		@Override
		Map<String, String> interfaceFiles() {
			final Map<String, String> files = new HashMap<>();
			files.put("Own.toc", "Own.fdf\n");
			files.put("Own.fdf", String.join("\n", "Frame \"FRAME\" \"OwnWindow\" {", "  Width 0.3,", "  Height 0.2,",
					"  Frame \"TEXT\" \"OwnTitle\" {", "    SetPoint TOP, \"OwnWindow\", TOP, 0.0, -0.01,",
					"    FrameFont \"MasterFont\", 0.013, \"\",", "  }", "}", ""));
			return files;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if ((step % 7) == 3) {
				game.command(0, player -> player.frameEvent(game.frameId("title"), 1, 0, ""));
			}
		}
	}

	/**
	 * Its triggers stay in locals: only the frames they listen to know of them. Nothing may ask for a trigger's handle
	 * id, which would keep the trigger by itself.
	 */
	static class LocalListeners extends OwnInterface {
		@Override
		String script() {
			return super.script().replace("function main takes nothing returns nothing",
					String.join("\n", "function Heard takes nothing returns nothing",
							"call SayFrame(\"heard\", BlzGetTriggerFrame())", "endfunction",
							"function HeardAgain takes nothing returns nothing",
							"call SayFrame(\"heard again\", BlzGetTriggerFrame())", "endfunction",
							"function Listen takes framehandle f, code action returns nothing",
							"local trigger t = CreateTrigger()", "local integer i = 1",
							"call TriggerAddAction(t, action)", "loop", "exitwhen i > 16",
							"call BlzTriggerRegisterFrameEvent(t, f, ConvertFrameEventType(i))", "set i = i + 1", "endloop",
							"endfunction", "function main takes nothing returns nothing"))
					.replace("call TimerStart(CreateTimer(), 0.25, true, function Tick)", String.join("\n",
							"call Listen(title, function Heard)", "call Listen(window, function Heard)",
							"call Listen(title, function HeardAgain)",
							"call Listen(BlzGetOriginFrame(ConvertOriginFrameType(0), 0), function Heard)",
							"call TimerStart(CreateTimer(), 0.25, true, function Tick)"));
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if ((step % 3) == 1) {
				for (final String frame : new String[] { "title", "window" }) {
					game.command(0, player -> player.frameEvent(game.frameId(frame), 1 + (step % 16), 0, ""));
				}
			}
		}
	}

	@Test
	void frameTriggersHeldByNothingElseStayAfterALoad() throws IOException {
		final ContinuedGame game = new ContinuedGame(new LocalListeners());
		game.playTo(8);
		final ContinuedGame loaded = game.savedAndLoaded();
		game.close();
		final ContinuedGame twice = loaded.savedAndLoaded();
		loaded.close();
		final int before = twice.said.size();
		twice.playTo(14);
		final String said = String.join("\n", twice.said.subList(before, twice.said.size()));
		assertTrue(said.contains("heard "), said);
		assertTrue(said.indexOf("heard ") < said.indexOf("heard again "), said);
		twice.close();
		goesOnTheSame(new LocalListeners(), 3, 27, 2, 50);
	}

	@Test
	void frameTriggersOfAMapWrittenInLuaStayAfterALoad() throws IOException {
		final ContinuedGame game = new ContinuedGame(new LocalListeners() {
			@Override
			boolean inLua() {
				return true;
			}

			@Override
			void before(final int step, final ContinuedGame game) {
				// a map in Lua has no globals of the other kind to ask for a frame's number
				clickAll(step, game);
			}
		});
		game.playTo(8);
		final ContinuedGame loaded = game.savedAndLoaded();
		game.close();
		final int before = loaded.said.size();
		loaded.playTo(14);
		final String said = String.join("\n", loaded.said.subList(before, loaded.said.size()));
		assertTrue(said.contains("heard again "), said);
		loaded.close();
	}

	@Test
	void aSaveWithoutTheListOfFrameRegistrationsGoesOnAsBefore() throws IOException {
		goesOnTheSame(new OwnInterface() {
			@Override
			boolean savesNoFrameRegistrations() {
				return true;
			}
		}, 3, 27, 2, 50);
	}

	/** Casters and carriers, each in the middle of what it does. */
	static class AtWork extends ContinuedGame.Story {
		private static final String[] ABILITIES = { "AEim", "Ambt", "Ashm", "Adev", "Aens", "AHmt", "ANst", "AOmi",
				"ANef", "Acyc", "Auns", "Apxf", "Aeat", "Agra", "Agyd", "Aatp" };
		private static final String[] NUMBERS = {
				"DataA1=10\nDataB1=3\nDataC1=5\nArea1=250\nDur1=1", //
				"DataA1=2\nDataB1=4\nDataC1=20\nDataD1=100\nArea1=600", //
				"DataA1=1.5\nDataB1=1.5\nDataC1=0", //
				"DataA1=9\nDur1=0\nHeroDur1=0", //
				"DataA1=1\nDataB1=100\nDur1=4\nHeroDur1=4", //
				"DataA1=6\nDataB1=3\nDataC1=1\nArea1=250\nRng1=99999", //
				"DataA1=4\nDataB1=60\nDataC1=30\nDataD1=120\nDataE1=0.5\nArea1=300\nDur1=5\nHeroDur1=5", //
				"DataA1=2\nDataB1=0\nDataC1=2\nDataD1=0.5\nDur1=6\nHeroDur1=6", //
				"DataA1=x001,x001,x001\nArea1=200\nDur1=5\nHeroDur1=5", //
				"DataA1=1\nDur1=4\nHeroDur1=4", //
				"DataA1=0.5\nDataB1=50", //
				"DataA1=5\nDataB1=8\nArea1=500\nDur1=3\nHeroDur1=3", //
				"DataA1=0.5\nDataB1=1.5\nDataC1=200\nDur1=4", //
				"DataA1=0.5\nDataB1=0.5\nDataC1=1\nDataD1=2\nDataE1=5\nDur1=30", //
				"DataA1=3\nDataB1=100\nDataC1=120\nUnitID1=x001", //
				"DataA1=1" };
		private static final String BUILDING = String.join("\n", "", "isbldg=1", "defType=fort", "collision=72",
				"sight=900", "nsight=600", "targType=structure", "HP=1500", "goldcost=160", "bldtm=20", "manaN=300",
				"mana0=100", "regenMana=2", "");

		/** The type of the unit that has the ability. */
		static String type(final int index) {
			return "x0k" + (char) ('a' + index);
		}

		@Override
		String units() {
			final String quiet = "\n" + OldSaveWorld.FIGHTER.replace("type=mechanical", "type=").replace("acquire=600",
					"acquire=0") + "\nmanaN=900\nmana0=900\nHP=3000\n";
			final StringBuilder text = new StringBuilder("[x001]" + quiet + "[x0z1]"
					+ quiet.replace("movetp=foot", "movetp=fly").replace("targType=ground", "targType=air")
					+ "moveHeight=240\n[x0b9]" + BUILDING);
			for (int i = 0; i < ABILITIES.length; i++) {
				final boolean building = ABILITIES[i].equals("Ambt") || ABILITIES[i].equals("Agyd");
				text.append("[" + type(i) + "]" + (building ? BUILDING : quiet) + "abilList=" + ABILITIES[i]
						+ (ABILITIES[i].equals("Adev") ? ",Advc\n" : "\n"));
			}
			return text.toString();
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder("[Advc]\ncode=Advc\nlevels=1\nDataA1=1\nDataB1=5\n");
			for (int i = 0; i < ABILITIES.length; i++) {
				text.append("[" + ABILITIES[i] + "]\ncode=" + ABILITIES[i] + "\nlevels=1\nRng1=700\nCost1=5\nCool1=1\n"
						+ "Cast1=0.2\nMissilespeed=400\nMissileHoming=1\nBuffID1=Bx01,Bx02\nEfctID1=Xx01\n"
						+ "targs1=ground,air,structure,enemy,friend,self,mechanical,organic,tree,nonhero,vuln\n"
						+ NUMBERS[i] + "\n");
			}
			return text.toString();
		}

		@Override
		String destructables() {
			return String.join("\n", "[xt01]", "HP=50", "targType=tree", "pathTex=own4");
		}

		@Override
		String script() {
			return String.join("\n", "native SetFloatGameState takes fgamestate w, real v returns nothing",
					"native ConvertFGameState takes integer i returns fgamestate",
					"function main takes nothing returns nothing", "call HearAllUnits()",
					"call SetFloatGameState(ConvertFGameState(2), 0.5)", "endfunction", "");
		}

		private static float x(final int index) {
			return 400 + ((index % 4) * 500);
		}

		private static float y(final int index) {
			return 400 + ((index / 4) * 500);
		}

		@Override
		void placed(final ContinuedGame game) {
			for (int i = 12; i < 14; i++) {
				game.game.createDestructable(War3ID.fromString("xt01"), x(i) + 150, y(i), 0, 1, 0);
			}
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				for (int i = 0; i < ABILITIES.length; i++) {
					game.place(type(i), 0, x(i), y(i));
				}
				for (final int i : new int[] { 0, 3, 6, 9, 11 }) {
					game.place("x001", 1, x(i) + 180, y(i));
				}
				game.place("x0z1", 1, x(4) + 200, y(4));
				game.place("x001", 0, x(5) + 100, y(5));
				game.place("x001", 0, 2300, 2300);
				game.place("x0b9", 0, x(10) + 200, y(10));
			}
			if ((step == 140) || (step == 150)) {
				for (final String id : ABILITIES) {
					game.game.getPlayer(0).setAbilityEnabled(game.game, War3ID.fromString(id), step == 150);
				}
			}
			if (step == 190) {
				for (int i = 0; i < ABILITIES.length; i++) {
					game.unit(type(i), 0, 0).kill(game.game);
				}
			}
			if (step != 5) {
				return;
			}
			for (int i = 0; i < ABILITIES.length; i++) {
				final CUnit unit = game.unit(type(i), 0, 0);
				final String id = ABILITIES[i];
				switch (id) {
				case "AEim":
				case "Ashm":
				case "AOmi":
				case "ANef":
					order(game, unit, id);
					break;
				case "Adev":
					order(game, unit, id, game.unit("x001", 1, 1).getHandleId());
					break;
				case "Acyc":
					order(game, unit, id, game.unit("x001", 1, 3).getHandleId());
					break;
				case "Aens":
					order(game, unit, id, game.unit("x0z1", 1, 0).getHandleId());
					break;
				case "AHmt":
					order(game, unit, id, game.unit("x001", 0, 1).getHandleId());
					break;
				case "Auns":
					order(game, unit, id, game.unit("x0b9", 0, 0).getHandleId());
					break;
				case "Aeat":
				case "Agra":
					order(game, unit, id, game.game.getDestructables().get(i - 12).getHandleId());
					break;
				case "ANst":
					game.order(unit, id, orderId(unit, id), unit.getX() + 200, unit.getY(), false);
					break;
				default:
					break;
				}
			}
		}

		static int orderId(final CUnit unit, final String id) {
			return ((SingleOrderAbility) unit.getAbilityByRawcode(War3ID.fromString(id))).getBaseOrderId();
		}

		private static void order(final ContinuedGame game, final CUnit unit, final String id) {
			game.order(unit, id, orderId(unit, id), false);
		}

		private static void order(final ContinuedGame game, final CUnit unit, final String id, final int target) {
			game.order(unit, id, orderId(unit, id), target, false);
		}
	}

	@Test
	void framesOfAMapStayWithItsScript() throws IOException {
		goesOnTheSame(new OwnInterface(), 3, 27, 2, 50);
	}

	@Test
	void framesOfALuaMapStayWithItsScript() throws IOException {
		goesOnTheSame(new OwnInterface() {
			@Override
			boolean inLua() {
				return true;
			}

			@Override
			void before(final int step, final ContinuedGame game) {
				clickAll(step, game);
			}
		}, 3, 27, 2, 50);
	}

	private static void clickAll(final int step, final ContinuedGame game) {
		for (int i = 1; ((step % 7) == 3) && (i < 4); i++) {
			final int frame = i;
			game.command(0, player -> player.frameEvent(frame, 1, 0, ""));
		}
	}

	/** Its frames stand in tables, as keys and in functions, and some of them are made before the game begins. */
	@Test
	void framesOfAMapWrittenInLuaStayWithItsScript() throws IOException {
		goesOnTheSame(new OwnInterface() {
			@Override
			boolean inLua() {
				return true;
			}

			@Override
			String lua() {
				return String.join("\n", "local names, made, n, click = {}, {}, 0, ConvertFrameEventType(1)", "root = BlzGetOriginFrame(ConvertOriginFrameType(0), 0)",
						"local early = BlzCreateFrameByType('TEXT', 'Early', root, '', 0)", "names[early] = 'early'",
						"clicks = CreateTrigger()", "TriggerAddAction(clicks, function() local f = BlzGetTriggerFrame()",
						" Say('clicked ' .. tostring(f) .. ' ' .. tostring(names[f]) .. ' ' .. BlzFrameGetName(f) .. tostring(BlzGetTriggerFrameEvent() == click)) TriggerSleepAction(0.3)",
						" Say('later ' .. tostring(f) .. ' ' .. tostring(names[f]) .. ' ' .. BlzFrameGetText(f)) end)",
						"BlzTriggerRegisterFrameEvent(clicks, early, ConvertFrameEventType(1))",
						"BlzTriggerRegisterFrameEvent(clicks, root, ConvertFrameEventType(1))", "names[root] = 'root'",
						"local function line(owner) n = n + 1 local f = BlzCreateFrameByType('TEXT', 'Line' .. n, owner, '', n)",
						" names[f] = n made[#made + 1] = function(text) BlzFrameSetText(f, text) return f end",
						" BlzTriggerRegisterFrameEvent(clicks, f, ConvertFrameEventType(1)) return f end", "function main()",
						" BlzLoadTOCFile('Own.toc') local window = BlzCreateFrame('OwnWindow', root, 0, 3)",
						" title = BlzGetFrameByName('OwnTitle', 3) names[title] = 'title'",
						" BlzTriggerRegisterFrameEvent(clicks, title, ConvertFrameEventType(1))",
						" TimerStart(CreateTimer(), 0.25, true, function() title = line(window) BlzFrameSetText(early, 'at ' .. n)",
						"  for i = 1, #made do local f = made[i]('text ' .. n) Say(tostring(f) .. ' ' .. tostring(names[f]) .. ' ' .. BlzFrameGetText(f)) end",
						"  if n > 3 then local f = made[1]('last') table.remove(made, 1) BlzDestroyFrame(f)",
						"   Say('gone ' .. tostring(f) .. ' ' .. tostring(names[f]) .. BlzFrameGetName(f)) end",
						"  Say(tostring(BlzGetFrameByName('Early', 0) == early) .. BlzFrameGetText(early)) end)", "end", "");
			}

			@Override
			void before(final int step, final ContinuedGame game) {
				clickAll(step, game);
			}
		}, 3, 27, 2, 50);
	}

	@Test
	void framesOfAMapAreAskedForInEverySave() throws IOException {
		assertEquals("", ContinuedGame.differencesSavedAgain(new OwnInterface(), 40, 4, 11, 24));
	}

	@Test
	void carriersInTheMiddleOfTheirWork() throws IOException {
		goesOnTheSame(new AtWork(), 6, 200, 6, 300);
	}

	private static String buffs(final CUnit unit) {
		final StringBuilder text = new StringBuilder();
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CBuff) {
				text.append(ability.getClass().getSimpleName()).append(' ');
			}
		}
		return text.toString();
	}

	/** The saves of the test above are worth something only while the carriers really are at it. */
	@Test
	void theCarriersAreAtWorkWhenTheGameIsSaved() throws IOException {
		final ContinuedGame game = new ContinuedGame(new AtWork());
		game.playTo(40);
		final CUnit[] units = new CUnit[AtWork.ABILITIES.length];
		for (int i = 0; i < units.length; i++) {
			units[i] = game.unit(AtWork.type(i), 0, 0);
		}
		assertEquals(OrderIds.unimmolation, AtWork.orderId(units[0], "AEim"));
		assertTrue(units[1].getMana() > 100);
		assertTrue(game.unit("x001", 1, 1).isHidden());
		assertEquals("CBuffEnsnare ", buffs(game.unit("x0z1", 1, 0)));
		assertEquals("CBuffCyclone ", buffs(game.unit("x001", 1, 3)));
		assertTrue(buffs(game.unit("x0b9", 0, 0)).contains("CBuffUnsummoning"));
		assertTrue(units[8].isHidden());
		assertEquals("CBuffEatTree ", buffs(units[12]));
		assertEquals("CBuffWarClub ", buffs(units[13]));
		for (final int channelling : new int[] { 2, 5, 6, 8, 12 }) {
			assertTrue(units[channelling].getCurrentBehavior().getClass().getSimpleName().endsWith("SpellBase"),
					AtWork.ABILITIES[channelling]);
		}
		game.close();
	}

	/** The score screen names the players as the game does; the copy the save is read into has the map's own names. */
	@Test
	void theOpponentKeepsHisName() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Fight());
		game.game.getPlayer(1).setName("Computer (Hard)");
		game.playTo(10);
		final ContinuedGame loaded = game.savedAndLoaded();
		assertEquals("Computer (Hard)", loaded.game.getPlayer(1).getName());
		game.close();
		loaded.close();
	}
}
