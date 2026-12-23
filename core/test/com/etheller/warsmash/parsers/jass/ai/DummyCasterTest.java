package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParserUtil;

/** The unseen casters custom maps make for one spell, by the hundred, and take away in the same step. */
class DummyCasterTest {
	private static final String BOLT = "AHtb', \"thunderbolt\"";
	private static final int CASTS = 400;

	private static List<AbilityBuilderParser> behaviors;

	/** The game takes the prepared behaviors away when it starts. */
	@BeforeEach
	@SuppressWarnings("unchecked")
	void prepareAbilityBehaviors() throws Exception {
		if (behaviors == null) {
			behaviors = new ArrayList<>();
			AbilityBuilderParserUtil.loadAbilityBuilderFiles(behaviors::add, "assets/abilityBehaviors");
		}
		final Field prepared = AbilityBuilderParserUtil.class.getDeclaredField("PREPARED");
		prepared.setAccessible(true);
		((Map<String, Future<List<AbilityBuilderParser>>>) prepared.get(null)).put("abilityBehaviors",
				CompletableFuture.completedFuture(behaviors));
	}

	private static String ability(final String id) {
		return "[" + id + "]\ncode=" + id + "\nlevels=1\nRequires=_\nRequiresamount=_\nOrder=_\nreqLevel=1\nlevelSkip=2\n"
				+ "targs1=ground,air,organic,neutral,enemies\nBuffID1=B000\nEfctID1=\nUnitID1=_\nCost1=0\nCool1=0\n"
				+ "Rng1=9999\nArea1=300\nDur1=2\nHeroDur1=2\nCast1=0\nDataA1=30\nDataB1=1\nDataC1=1\nDataD1=1\nDataE1=1\n";
	}

	private static String dummy() {
		return ComputerPlayersEnduranceTest.unit("dumm", 100, 0, 0, 1, 90, 1f, false)
				.replaceAll("(?m)^(abilList|weapsOn|movetp|spd|minSpd|maxSpd)=.*\n", "")
				+ "weapsOn=0\nmovetp=_\nspd=0\nminSpd=0\nmaxSpd=0\nabilList=Aloc,Avul\nmanaN=1000\nmana0=1000\n";
	}

	/**
	 * A script that makes ten casters each 0.03 s, each for one cast at the victim v.
	 *
	 * @param spell   the ability's id and its order
	 * @param victim  the statements that make v and change it
	 * @param dismiss what is done with the caster d at once
	 */
	private static ScriptedMap map(final String spell, final String victim, final String dismiss) throws Exception {
		final CSimulation game = CreepCampStatesTest.newGame(12,
				dummy() + ComputerPlayersEnduranceTest.unit("tank", 90000, 270, 31, 1, 90, 1.35f, false)
						+ ComputerPlayersEnduranceTest.unit("weak", 20, 270, 31, 1, 90, 1.35f, false) + "bountyplus=7\n"
						+ ComputerPlayersEnduranceTest.unit("immu", 420, 270, 31, 1, 90, 1.35f, false)
								.replace("abilList=", "abilList=Amim,"),
				ability("AHtb") + ability("AUfn") + ability("Amim") + ability("Aloc") + ability("Avul"));
		final int comma = spell.indexOf(',');
		return new ScriptedMap(game, "globals\nunit v\ntimer t\ninteger left = " + (CASTS / 10)
				+ "\ninteger ordered = 0\ninteger own = 0\ninteger other = 0\ninteger kills = 0\nendglobals\n"
				+ "function Hit takes nothing returns nothing\nif GetEventDamage() > 1 then\n"
				+ "if GetEventDamageSource() != null and GetOwningPlayer(GetEventDamageSource()) == Player(0) then\n"
				+ "set own = own + 1\nelse\nset other = other + 1\nendif\nendif\nendfunction\n"
				+ "function Died takes nothing returns nothing\n"
				+ "if GetKillingUnit() != null and GetOwningPlayer(GetKillingUnit()) == Player(0) then\n"
				+ "set kills = kills + 1\nendif\nendfunction\n"
				+ "function Tick takes nothing returns nothing\nlocal unit d\nlocal integer i = 0\n"
				+ "if left == 0 then\nreturn\nendif\nset left = left - 1\nloop\nexitwhen i == 10\n"
				+ "set d = CreateUnit(Player(0), 'dumm', 2700, 3000 + i, 0)\ncall UnitAddAbility(d, '"
				+ spell.substring(0, comma) + ")\nif IssueTargetOrder(d," + spell.substring(comma + 1)
				+ ", v) then\nset ordered = ordered + 1\nendif\n" + dismiss
				+ "\nset d = null\nset i = i + 1\nendloop\nendfunction\n"
				+ "function main takes nothing returns nothing\nlocal trigger h = CreateTrigger()\n"
				+ "local trigger k = CreateTrigger()\n" + victim
				+ "call TriggerRegisterUnitEvent(h, v, ConvertUnitEvent(52))\ncall TriggerAddAction(h, function Hit)\n"
				+ "call TriggerRegisterUnitEvent(k, v, ConvertUnitEvent(53))\ncall TriggerAddAction(k, function Died)\n"
				+ "set t = CreateTimer()\ncall TimerStart(t, 0.03, true, function Tick)\nendfunction\n");
	}

	private static String victim(final String type, final int x) {
		return "set v = CreateUnit(Player(12), '" + type + "', " + x + ", 3000, 0)\n";
	}

	@Test
	void everyCastHitsForItsOwnerAndTheCastersAreGone() throws Exception {
		final String[] dismissals = { "call UnitApplyTimedLife(d, 'BTLF', 1)", "call KillUnit(d)" };
		for (final String dismiss : dismissals) {
			prepareAbilityBehaviors();
			final ScriptedMap map = map(BOLT, victim("tank", 3000), dismiss);
			ComputerPlayerNativesTest.run(map.game, 300);
			assertEquals(CASTS, map.integer("ordered"), dismiss);
			assertEquals(CASTS, map.integer("own"), dismiss);
			assertEquals(0, map.integer("other"), dismiss);
			assertEquals(1, map.game.getUnits().size(), "only the victim is left after " + dismiss);
		}
	}

	@Test
	void aCasterRemovedAtOnceStillCasts() throws Exception {
		final ScriptedMap map = map("AUfn', \"frostnova\"", victim("tank", 3000), "call RemoveUnit(d)");
		ComputerPlayerNativesTest.run(map.game, 200);
		assertEquals(CASTS, map.integer("own"));
		assertEquals(1, map.game.getUnits().size());
	}

	@Test
	void aKillGoesToTheOwnerOfTheCaster() throws Exception {
		final ScriptedMap map = map(BOLT, victim("weak", 3000), "call UnitApplyTimedLife(d, 'BTLF', 1)");
		final int gold = map.game.getPlayer(0).getGold();
		ComputerPlayerNativesTest.run(map.game, 200);
		assertEquals(1, map.integer("kills"));
		assertEquals(7, map.game.getPlayer(0).getGold() - gold);
		assertTrue(map.integer("ordered") < CASTS, "no cast at the dead one");
		assertEquals(0, map.game.getUnits().size());
	}

	@Test
	void noCastAtAVictimThatCannotBeTargeted() throws Exception {
		final String[] victims = { victim("tank", 7000), victim("immu", 3000), victim("dumm", 3000),
				victim("tank", 3000) + "call SetUnitInvulnerable(v, true)\n", victim("tank", 3000) + "call KillUnit(v)\n",
				victim("tank", 3000) + "call RemoveUnit(v)\n" };
		for (final String victim : victims) {
			prepareAbilityBehaviors();
			final ScriptedMap map = map(BOLT, victim, "call UnitApplyTimedLife(d, 'BTLF', 1)");
			ComputerPlayerNativesTest.run(map.game, 200);
			assertEquals(0, map.integer("ordered"), victim);
			assertEquals(0, map.integer("own") + map.integer("other"), victim);
			assertTrue(map.game.getUnits().size() <= 1, victim);
		}
	}
}
