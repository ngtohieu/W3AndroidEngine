package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** Attack orders a script gives to a unit in the moment it is made, on an enemy in range that nobody has seen yet. */
class UnseenTargetOrderTest {
	private static final String WAND = "[AIil]\ncode=AIil\nlevels=1\nRng1=700\nDur1=60\nHeroDur1=60\nCost1=0\nCool1=1\n"
			+ "DataA1=0\nDataB1=2\ntargs1=ground,friend,enemy,self\nBuffID1=BIil\n";
	private static final int READING = 5;

	private static String unit(final String id, final int range, final String abilities) {
		return ComputerPlayersEnduranceTest.unit(id, 4200, 270, 31, 1, range, 1.35f, false).replace("abilList=_\n", "")
				+ "abilList=" + abilities + "\nmanaN=200\nmana0=200\nsight=200\nnsight=200\n";
	}

	private static ScriptedMap map(final String main) throws Exception {
		final CSimulation game = ComputerPlayersEnduranceTest.newGame(0,
				unit("arch", 600, "_") + unit("wand", 90, "AIil") + unit("prey", 90, "_"), "", "", WAND,
				new CPathingTextures(null));
		return new ScriptedMap(game, "native GetSummonedUnit takes nothing returns unit\n"
				+ "globals\nunit prey\nunit made\nunit first\nunit caster\ntrigger g\ninteger taken = 0\nendglobals\n"
				+ "function Send takes unit u returns nothing\nset made = u\n"
				+ "if IssueImmediateOrder(u, \"flamingarrows\") then\nset taken = taken + 100\nendif\n"
				+ "if IssueTargetOrder(u, \"attack\", prey) then\nset taken = taken + 1\nendif\nendfunction\n"
				+ "function Summoned takes nothing returns nothing\ncall Send(GetSummonedUnit())\nendfunction\n"
				+ "function main takes nothing returns nothing\nset prey = CreateUnit(Player(1), 'prey', 3600, 3100, 0)\n"
				+ main + "endfunction\n");
	}

	private static void keepsItsOrderUntilItAttacks(final ScriptedMap map) {
		final CUnit made = map.object("made");
		final CUnit prey = map.object("prey");
		assertEquals(1, map.integer("taken"), "only the attack order is taken");
		assertTrue(!prey.isVisible(map.game, 0) && made.canReach(prey, 600), "in range and out of sight");
		final float x = made.getX();
		final float life = prey.getLife();
		for (int reading = 0; reading < 16; reading++) {
			ComputerPlayerNativesTest.run(map.game, READING);
			assertNotNull(made.getCurrentOrder(), "order lost by reading " + reading);
			assertEquals(OrderIds.attack, made.getCurrentOrder().getOrderId());
		}
		assertTrue(made.getX() > (x + 50), "it walks up to its target");
		assertTrue(prey.isVisible(map.game, 0) && (prey.getLife() < life), "and attacks once it sees it");
	}

	@Test
	void anIllusionOrderedByItsSummonEvent() throws Exception {
		final ScriptedMap map = map("set first = CreateUnit(Player(0), 'arch', 3000, 3100, 0)\n"
				+ "set caster = CreateUnit(Player(0), 'wand', 2900, 3200, 0)\nset g = CreateTrigger()\n"
				+ "call TriggerRegisterPlayerUnitEvent(g, Player(0), ConvertPlayerUnitEvent("
				+ JassGameEventsWar3.EVENT_PLAYER_UNIT_SUMMON.getEventId() + "), null)\n"
				+ "call TriggerAddAction(g, function Summoned)\n");
		ComputerPlayerNativesTest.run(map.game, 2);
		final CUnit caster = map.object("caster");
		assertTrue(caster.order(map.game, OrderIds.wandOfIllusion, map.<CUnit>object("first")));
		for (int i = 0; (i < 60) && (map.integer("taken") == 0); i++) {
			map.game.update();
		}
		assertTrue(map.<CUnit>object("made").isIllusion());
		keepsItsOrderUntilItAttacks(map);
	}

	@Test
	void aUnitOrderedByTheScriptThatMakesIt() throws Exception {
		final ScriptedMap map = map("call Send(CreateUnit(Player(0), 'arch', 3184, 3100, 0))\n");
		map.game.update();
		keepsItsOrderUntilItAttacks(map);
	}
}
