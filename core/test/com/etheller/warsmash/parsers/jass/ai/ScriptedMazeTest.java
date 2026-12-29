package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;

/**
 * A defence map: walkers go through a maze of buildings whose gaps are closed at one end and opened at the other, past
 * towers that are upgraded, sold and built again, and are counted by the region at its end.
 */
class ScriptedMazeTest {
	private static final int ROWS = 3;
	private static final int WALKERS = 30;

	private static final String MAP = "globals\nunit array walker\nunit array gate\nunit array tower\ninteger made = 0\n"
			+ "integer leaks = 0\ninteger killed = 0\ninteger sold = 0\ninteger upgraded = 0\ninteger beat = 0\n"
			+ "boolean collide = true\nregion goal\nendglobals\n"
			+ "function Order takes unit u returns nothing\nif IssuePointOrder(u, \"move\", 3712, 2048) then\nendif\n"
			+ "endfunction\n"
			+ "function Spawn takes nothing returns nothing\nlocal integer i = 0\nloop\nexitwhen i == 5 or made == "
			+ WALKERS + "\nset walker[made] = CreateUnit(Player(1), 'walk', 1100, 1500 + 200 * i, 0)\n"
			+ "call SetUnitPathing(walker[made], collide)\ncall Order(walker[made])\nset made = made + 1\nset i = i + 1\n"
			+ "endloop\nendfunction\n"
			+ "function Enter takes nothing returns nothing\nif GetUnitTypeId(GetEnteringUnit()) == 'walk' then\n"
			+ "set leaks = leaks + 1\ncall RemoveUnit(GetEnteringUnit())\nendif\nendfunction\n"
			+ "function Died takes nothing returns nothing\nset killed = killed + 1\nendfunction\n"
			+ "function Gate takes integer row, boolean top returns nothing\nif gate[row] != null then\n"
			+ "call RemoveUnit(gate[row])\nendif\nif top then\n"
			+ "set gate[row] = CreateUnit(Player(0), 'wall', 1536 + 512 * row, 2944, 270)\nelse\n"
			+ "set gate[row] = CreateUnit(Player(0), 'wall', 1536 + 512 * row, 1152, 270)\nendif\nendfunction\n"
			+ "function Tower takes integer row returns nothing\n"
			+ "set tower[row] = CreateUnit(Player(0), 'tow1', 1792 + 512 * row, 1984, 270)\nendfunction\n"
			+ "function Beat takes nothing returns nothing\nlocal integer i = beat - beat / " + ROWS + " * " + ROWS + "\n"
			+ "set beat = beat + 1\nif beat < 7 then\ncall Gate(i, beat / 2 * 2 == beat)\nendif\n"
			+ "if GetUnitTypeId(tower[i]) == 'tow1' then\nif IssueImmediateOrderById(tower[i], 'tow2') then\n"
			+ "set upgraded = upgraded + 1\nendif\nelse\ncall RemoveUnit(tower[i])\ncall Tower(i)\nset sold = sold + 1\n"
			+ "endif\nset i = 0\nloop\nexitwhen i == made\n"
			+ "if GetWidgetLife(walker[i]) > 0.4 and GetUnitCurrentOrder(walker[i]) == 0 then\ncall Order(walker[i])\n"
			+ "endif\nset i = i + 1\nendloop\nendfunction\n"
			+ "function main takes nothing returns nothing\nlocal integer i = 0\nlocal integer k\nlocal unit u\n"
			+ "local trigger enter = CreateTrigger()\nlocal trigger died = CreateTrigger()\nset goal = CreateRegion()\n"
			+ "call RegionAddRect(goal, Rect(3584, 1024, 4000, 3072))\ncall TriggerRegisterEnterRegion(enter, goal, null)\n"
			+ "call TriggerAddAction(enter, function Enter)\n"
			+ "call TriggerRegisterPlayerUnitEvent(died, Player(1), ConvertPlayerUnitEvent(20), null)\n"
			+ "call TriggerAddAction(died, function Died)\ncall SetPlayerState(Player(0), ConvertPlayerState(1), 9999)\n"
			+ "call SetPlayerState(Player(0), ConvertPlayerState(2), 9999)\nloop\nexitwhen i == 26\n"
			+ "set u = CreateUnit(Player(0), 'wall', 768 + 128 * i, 1024, 270)\n"
			+ "set u = CreateUnit(Player(0), 'wall', 768 + 128 * i, 3072, 270)\nset i = i + 1\nendloop\nset i = 0\n"
			+ "loop\nexitwhen i == 15\nset u = CreateUnit(Player(0), 'wall', 768, 1152 + 128 * i, 270)\n"
			+ "set u = CreateUnit(Player(0), 'wall', 3968, 1152 + 128 * i, 270)\nset i = i + 1\nendloop\nset i = 0\n"
			+ "loop\nexitwhen i == " + ROWS + "\nset k = 0\nloop\nexitwhen k == 13\n"
			+ "set u = CreateUnit(Player(0), 'wall', 1536 + 512 * i, 1280 + 128 * k, 270)\nset k = k + 1\nendloop\n"
			+ "call Gate(i, i / 2 * 2 == i)\ncall Tower(i)\nset i = i + 1\nendloop\n"
			+ "call TimerStart(CreateTimer(), 1, true, function Spawn)\n"
			+ "call TimerStart(CreateTimer(), 5, true, function Beat)\nendfunction\n";

	private static String building(final String id, final String attack) {
		return "[" + id + "]\nName=" + id + "\nrace=human\nisbldg=1\nHP=1000\nregenType=none\ncollision=72"
				+ "\ntargType=structure\ndefType=fort\nsight=900\nnsight=600\ntype=_\ndeathType=2\ndeath=1\ntargs1=_"
				+ "\ngoldcost=10\nlumbercost=10\nbldtm=3\ngoldRep=1\nlumberRep=1\nreptm=3\nfmade=0\npathTex=farm.tga"
				+ "\npreventPlace=unwalkable,unbuildable\nrequirePlace=_\n" + ComputerPlayersEnduranceTest.EMPTY_LISTS + attack;
	}

	private static String attack(final int damage) {
		return "acquire=600\nweapsOn=1\nweapTp1=missile\nMissilespeed=900\nMissileHoming=1\natkType1=normal\ntargs1=ground"
				+ "\nrangeN1=600\nRngBuff1=250\ncool1=1\ndmgpt1=0.4\nbackSw1=0.4\ndice1=1\nsides1=4\ntargCount1=1\ndmgplus1="
				+ damage + "\n";
	}

	private static CSimulation newGame() throws Exception {
		final CPathingTextures textures = new CPathingTextures(null);
		@SuppressWarnings("unchecked")
		final Map<String, ArgbImage> images = (Map<String, ArgbImage>) TestObjects.get(textures, "textures");
		final int[] pixels = new int[16];
		Arrays.fill(pixels, 0xFFFF00FF);
		images.put("farm.tga", new ArgbImage(4, 4, pixels));
		return ComputerPlayersEnduranceTest.newGame(0, 0,
				ComputerPlayersEnduranceTest.unit("walk", 90, 270, 31, 1, 90, 1f, false).replace("weapsOn=1", "weapsOn=0")
						+ building("wall", "") + building("tow1", "Upgrade=tow2\n" + attack(10))
						+ building("tow2", attack(30)),
				"", "", "", textures);
	}

	private static void playedOut(final boolean collide) throws Exception {
		final CSimulation game = newGame();
		final ScriptedMap map = new ScriptedMap(game,
				collide ? MAP : MAP.replace("collide = true", "collide = false"));
		for (int seconds = 0; (seconds < 120)
				&& ((map.integer("leaks") + map.integer("killed")) < WALKERS); seconds++) {
			ComputerPlayerNativesTest.run(game, 20);
		}
		final String what = map.integer("leaks") + " leaks, " + map.integer("killed") + " killed";
		assertEquals(WALKERS, map.integer("leaks") + map.integer("killed"), "each walker counted once: " + what);
		assertTrue(map.integer("leaks") > 0, what);
		assertTrue(map.integer("killed") > 0, what);
		// the last corpses go and the towers are sold and upgraded on
		ComputerPlayerNativesTest.run(game, 900);
		assertEquals(WALKERS, map.integer("leaks") + map.integer("killed"));
		assertTrue((map.integer("upgraded") >= 3) && (map.integer("sold") >= 3), "towers upgraded and sold");
		int towers = 0;
		int walls = 0;
		for (final CUnit unit : game.getUnits()) {
			final String type = unit.getTypeId().toString();
			assertTrue(!"walk".equals(type) || unit.isDead(), "a walker left");
			towers += type.startsWith("tow") ? 1 : 0;
			walls += "wall".equals(type) ? 1 : 0;
		}
		assertEquals(ROWS, towers);
		assertEquals((2 * 26) + (2 * 15) + (ROWS * 14), walls);
	}

	@Test
	void walkersFindTheWayWhileTheGapsChange() throws Exception {
		playedOut(true);
	}

	@Test
	void walkersWithoutCollisionAreCountedToo() throws Exception {
		playedOut(false);
	}

	/** A script reads the new type of an upgrading building at once, on a melee map only when it is done. */
	@Test
	void theTypeOfAnUpgradingBuilding() throws Exception {
		for (final boolean melee : new boolean[] { false, true }) {
			final CSimulation game = newGame();
			game.setMeleeMap(melee);
			final ScriptedMap map = new ScriptedMap(game,
					"globals\ninteger seen = 0\nendglobals\nfunction main takes nothing returns nothing\n"
							+ "local unit u\ncall SetPlayerState(Player(0), ConvertPlayerState(1), 9999)\n"
							+ "call SetPlayerState(Player(0), ConvertPlayerState(2), 9999)\n"
							+ "set u = CreateUnit(Player(0), 'tow1', 2000, 2000, 270)\n"
							+ "if IssueImmediateOrderById(u, 'tow2') then\nif GetUnitTypeId(u) == 'tow2' then\nset seen = 2\n"
							+ "else\nset seen = 1\nendif\nendif\nendfunction\n");
			ComputerPlayerNativesTest.run(game, 2);
			assertEquals(melee ? 1 : 2, map.integer("seen"));
		}
	}
}
