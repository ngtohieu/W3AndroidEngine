package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;

/** A script's off order ends a channelled toggle, which shows that order as its own while it runs. */
class ChannelledToggleOrderTest {
	private static void call(final ScriptedMap map, final String function) {
		final GlobalScope globals = map.program.getGlobalScope();
		globals.queueThread(globals.createThread(function, Collections.emptyList(), TriggerExecutionScope.EMPTY));
		ComputerPlayerNativesTest.run(map.game, 20);
	}

	@Test
	void manaFlare() throws Exception {
		final CSimulation game = ComputerPlayersEnduranceTest.newGame(0,
				ComputerPlayersEnduranceTest.unit("arch", 4200, 270, 31, 1, 600, 1.35f, false).replace("abilList=_\n", "")
						+ "abilList=Amfl\nmanaN=200\nmana0=200\n",
				"", "", "[Amfl]\ncode=Amfl\nlevels=1\nDur1=60\nHeroDur1=60\nArea1=500\nCost1=0\nCool1=0\nBuffID1=Bmfl\ntargs1=ground,enemy\n",
				new CPathingTextures(null));
		final ScriptedMap map = new ScriptedMap(game,
				"globals\nunit u\ninteger taken = 0\nendglobals\n"
						+ "function On takes nothing returns nothing\n"
						+ "if IssueImmediateOrder(u, \"manaflareon\") then\nset taken = taken + 1\nendif\nendfunction\n"
						+ "function Off takes nothing returns nothing\n"
						+ "if IssueImmediateOrder(u, \"manaflareoff\") then\nset taken = taken + 1\nendif\nendfunction\n"
						+ "function main takes nothing returns nothing\n"
						+ "set u = CreateUnit(Player(0), 'arch', 3000, 3100, 0)\nendfunction\n");
		ComputerPlayerNativesTest.run(map.game, 2);
		final CUnit unit = map.object("u");
		final War3ID buff = War3ID.fromString("Bmfl");
		call(map, "On");
		assertEquals(1, unit.getAbilities().stream().filter(ability -> buff.equals(ability.getAlias())).count());
		call(map, "Off");
		assertEquals(2, map.integer("taken"));
		assertEquals(0, unit.getAbilities().stream().filter(ability -> buff.equals(ability.getAlias())).count());
	}

	@Test
	void channelWithoutCooldownBeginsAnewWhenOrderedAgain() throws Exception {
		final CSimulation game = ComputerPlayersEnduranceTest.newGame(0,
				ComputerPlayersEnduranceTest.unit("arch", 4200, 270, 31, 1, 600, 1.35f, false).replace("abilList=_\n", "")
						+ "abilList=AEtq\nmanaN=200\nmana0=200\n",
				"", "", "[AEtq]\ncode=AEtq\nlevels=1\nDur1=60\nHeroDur1=60\nArea1=500\nDataA1=10\nDataB1=1\nCost1=0\n"
						+ "Cool1=0\ntargs1=ground,friend\n",
				new CPathingTextures(null));
		final ScriptedMap map = new ScriptedMap(game,
				"globals\nunit u\ninteger taken = 0\nendglobals\n"
						+ "function On takes nothing returns nothing\n"
						+ "if IssueImmediateOrder(u, \"tranquility\") then\nset taken = taken + 1\nendif\nendfunction\n"
						+ "function main takes nothing returns nothing\n"
						+ "set u = CreateUnit(Player(0), 'arch', 3000, 3100, 0)\nendfunction\n");
		ComputerPlayerNativesTest.run(map.game, 2);
		call(map, "On");
		assertTrue(map.<CUnit>object("u").getCurrentBehavior().isChanneling());
		call(map, "On");
		assertEquals(2, map.integer("taken"));
	}

	@Test
	void secondTargetOrderedInTheSameStepWins() throws Exception {
		final CSimulation game = ComputerPlayersEnduranceTest.newGame(0,
				ComputerPlayersEnduranceTest.unit("arch", 4200, 270, 31, 1, 600, 1.35f, false).replace("abilList=_\n", "")
						+ "abilList=AHtb\nmanaN=200\nmana0=200\n",
				"", "", "[AHtb]\ncode=AHtb\nlevels=1\nDur1=60\nHeroDur1=60\nRng1=600\nCost1=0\nCool1=0\n"
						+ "DataA1=200\ntargs1=ground,enemy\n",
				new CPathingTextures(null));
		final ScriptedMap map = new ScriptedMap(game,
				"globals\nunit u\nunit a\nunit b\nendglobals\n"
						+ "function On takes nothing returns nothing\n"
						+ "call IssueTargetOrder(u, \"thunderbolt\", a)\ncall IssueTargetOrder(u, \"thunderbolt\", b)\nendfunction\n"
						+ "function main takes nothing returns nothing\n"
						+ "set u = CreateUnit(Player(0), 'arch', 3000, 3100, 0)\n"
						+ "set a = CreateUnit(Player(1), 'arch', 3000, 3400, 0)\n"
						+ "set b = CreateUnit(Player(1), 'arch', 3000, 2800, 0)\nendfunction\n");
		ComputerPlayerNativesTest.run(map.game, 2);
		call(map, "On");
		ComputerPlayerNativesTest.run(map.game, 60);
		assertTrue(map.<CUnit>object("a").getLife() > 4100);
		assertTrue(map.<CUnit>object("b").getLife() < 4100);
	}

	@Test
	void secondTargetOrderedWhileItTurnsChangesNothing() throws Exception {
		final CSimulation game = ComputerPlayersEnduranceTest.newGame(0,
				ComputerPlayersEnduranceTest.unit("arch", 4200, 270, 31, 1, 600, 1.35f, false).replace("abilList=_\n", "")
						+ "abilList=AHtb\nmanaN=200\nmana0=200\n",
				"", "", "[AHtb]\ncode=AHtb\nlevels=1\nDur1=60\nHeroDur1=60\nRng1=600\nCost1=0\nCool1=0\n"
						+ "DataA1=200\ntargs1=ground,enemy\n",
				new CPathingTextures(null));
		final ScriptedMap map = new ScriptedMap(game,
				"globals\nunit u\nunit a\nunit b\nendglobals\n"
						+ "function On takes nothing returns nothing\ncall IssueTargetOrder(u, \"thunderbolt\", a)\nendfunction\n"
						+ "function Again takes nothing returns nothing\ncall IssueTargetOrder(u, \"thunderbolt\", b)\nendfunction\n"
						+ "function main takes nothing returns nothing\n"
						+ "set u = CreateUnit(Player(0), 'arch', 3000, 3100, 0)\n"
						+ "set a = CreateUnit(Player(1), 'arch', 3000, 3400, 0)\n"
						+ "set b = CreateUnit(Player(1), 'arch', 3000, 2800, 0)\nendfunction\n");
		ComputerPlayerNativesTest.run(map.game, 2);
		final GlobalScope globals = map.program.getGlobalScope();
		globals.queueThread(globals.createThread("On", Collections.emptyList(), TriggerExecutionScope.EMPTY));
		ComputerPlayerNativesTest.run(map.game, 2);
		call(map, "Again");
		ComputerPlayerNativesTest.run(map.game, 60);
		assertTrue(map.<CUnit>object("a").getLife() < 4100);
		assertTrue(map.<CUnit>object("b").getLife() > 4100);
	}
}
