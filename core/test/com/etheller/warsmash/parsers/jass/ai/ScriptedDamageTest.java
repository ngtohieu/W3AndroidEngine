package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;

/** The damage systems of custom maps: damage dealt, changed and stopped inside the damage and death events. */
class ScriptedDamageTest {
	private static final int DAMAGING = 314;

	private int gold;

	/**
	 * The victim v (100 life, a bounty of 7) of player 12 and the source s of player 0; the script counts the
	 * damage events and the deaths of v.
	 */
	private ScriptedMap play(final String hit, final String died, final String main) throws Exception {
		return play(52, hit, died, main);
	}

	private ScriptedMap play(final int event, final String hit, final String died, final String main) throws Exception {
		final CSimulation game = CreepCampStatesTest.newGame(12,
				ComputerPlayersEnduranceTest.unit("vict", 100, 270, 31, 1, 90, 1.35f, false) + "bountyplus=7\nfused=2\n"
						+ ComputerPlayersEnduranceTest.unit("srce", 5000, 270, 31, 1, 90, 1.35f, false),
				"");
		final ScriptedMap map = new ScriptedMap(game, "globals\nunit v\nunit s\ninteger hits = 0\ninteger deaths = 0\n"
				+ "integer life = 0\ntrigger h\nendglobals\n"
				+ "function Damage takes unit a, unit b, real r returns nothing\n"
				+ "if UnitDamageTarget(a, b, r, true, false, ConvertAttackType(0), ConvertDamageType(26), null) then\n"
				+ "endif\nendfunction\n"
				+ "function Hit takes nothing returns nothing\nset hits = hits + 1\n" + hit + "endfunction\n"
				+ "function Died takes nothing returns nothing\nset deaths = deaths + 1\n" + died + "endfunction\n"
				+ "function main takes nothing returns nothing\nlocal integer i = 0\nlocal integer j = 0\n"
				+ "local trigger k = CreateTrigger()\nset v = CreateUnit(Player(12), 'vict', 3000, 3000, 0)\n"
				+ "set s = CreateUnit(Player(0), 'srce', 4500, 3000, 0)\nset h = CreateTrigger()\n"
				+ "call TriggerRegisterUnitEvent(h, v, ConvertUnitEvent(" + event + "))\n"
				+ "call TriggerAddAction(h, function Hit)\ncall TriggerRegisterUnitEvent(k, v, ConvertUnitEvent(53))\n"
				+ "call TriggerAddAction(k, function Died)\n" + main
				+ "set life = R2I(GetWidgetLife(v) + 0.5)\nendfunction\n");
		final int before = game.getPlayer(0).getGold();
		ComputerPlayerNativesTest.run(game, 5);
		this.gold = game.getPlayer(0).getGold() - before;
		return map;
	}

	private void assertState(final ScriptedMap map, final int hits, final int deaths, final int life, final int gold) {
		assertEquals(hits, map.integer("hits"), "damage events");
		assertEquals(deaths, map.integer("deaths"), "deaths");
		assertEquals(life, map.integer("life"), "life");
		assertEquals(gold, this.gold, "bounty");
		assertEquals(deaths > 0 ? 0 : 2, map.game.getPlayer(12).getFoodUsed(), "food");
	}

	@Test
	void aDeadlyHitInsideADamageEventKillsOnce() throws Exception {
		final String nested = "if hits == 1 then\ncall Damage(s, v, 400)\nendif\n";
		assertState(play(nested, "", "call Damage(s, v, 40)\n"), 2, 1, 0, 7);
		assertState(play(nested, "", "call Damage(s, v, 400)\n"), 2, 1, 0, 7);
		assertState(play("if hits == 2 then\ncall Damage(s, v, 400)\nendif\n", "",
				"call Damage(s, v, 40)\ncall Damage(s, v, 40)\n"), 3, 1, 0, 7);
	}

	@Test
	void aDeadlyHitInsideADamagingEventKillsOnce() throws Exception {
		assertState(play(DAMAGING, "if hits == 1 then\ncall Damage(s, v, 400)\nendif\n", "", "call Damage(s, v, 400)\n"), 2,
				1, 0, 7);
	}

	@Test
	void aUnitKilledByItsDamageEventDiesOnceAndByNobody() throws Exception {
		assertState(play("call KillUnit(v)\n", "", "call Damage(s, v, 400)\n"), 1, 1, 0, 0);
	}

	@Test
	void aUnitRemovedByItsDamageEventDoesNotDie() throws Exception {
		final ScriptedMap map = play("call RemoveUnit(v)\n", "", "call Damage(s, v, 400)\n");
		assertEquals(0, map.integer("deaths"));
		assertEquals(0, this.gold);
		assertEquals(1, map.game.getUnits().size());
	}

	@Test
	void aChainOfFiftyHitsKillsOnce() throws Exception {
		final String chain = "if hits <= 50 then\ncall Damage(s, v, AMOUNT)\nendif\n";
		assertState(play(chain.replace("AMOUNT", "10"), "", "call Damage(s, v, 10)\n"), 51, 1, 0, 7);
		assertState(play(chain.replace("AMOUNT", "1"), "", "call Damage(s, v, 1)\n"), 51, 0, 49, 0);
	}

	@Test
	void damageIsStoppedChangedAndHealedInTheEvent() throws Exception {
		assertState(play("call BlzSetEventDamage(0)\n", "", "call Damage(s, v, 400)\n"), 1, 0, 100, 0);
		assertState(play("call BlzSetEventDamage(25)\n", "", "call Damage(s, v, 400)\n"), 1, 0, 75, 0);
		assertState(play("call SetWidgetLife(v, 100)\n", "", "call Damage(s, v, 40)\ncall Damage(s, v, 40)\n"), 2, 0, 60,
				0);
	}

	@Test
	void damageInTheDeathEventDoesNotKillAgain() throws Exception {
		assertState(play("", "call Damage(s, v, 30)\ncall Damage(v, s, 30)\n", "call Damage(s, v, 400)\n"), 1, 1, 0, 7);
	}

	@Test
	void everyAttackAndDamageTypeIsDealt() throws Exception {
		final ScriptedMap map = play("", "",
				"loop\nexitwhen i == 7\nset j = 0\nloop\nexitwhen j == 27\ncall SetWidgetLife(v, 100)\n"
						+ "if UnitDamageTarget(s, v, 10, true, false, ConvertAttackType(i), ConvertDamageType(j), null) then\n"
						+ "endif\nset j = j + 1\nendloop\nset i = i + 1\nendloop\n");
		assertState(map, 7 * 27, 0, 90, 0);
	}
}
