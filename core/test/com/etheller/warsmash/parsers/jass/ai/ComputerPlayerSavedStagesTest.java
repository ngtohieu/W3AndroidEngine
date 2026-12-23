package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.playing;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.unit;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerSituationsTest.ally;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerSituationsTest.giveAway;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerSituationsTest.unitsOf;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.Script;
import com.etheller.warsmash.parsers.jass.ai.ComputerPlayersEconomyTest.Match;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/**
 * Saves made while the scripts of a computer player sleep, wait for commands or are paused, and after something has
 * happened to its units, town or friends, go on as the match they were made of.
 */
class ComputerPlayerSavedStagesTest {
	private static final int SECOND = ComputerPlayersEnduranceTest.SECOND;

	/** Counts, sends its workers, trains, and answers commands; a second thread sleeps shorter, a third ends early. */
	private static final String SOURCE = "globals\ninteger passes = 0\nendglobals\n"
			+ "function Commands takes nothing returns nothing\nlocal integer own = 1000\nloop\n"
			+ "loop\nexitwhen CommandsWaiting() < 2\ncall Log(GetLastCommand() * 100 + GetLastData())\n"
			+ "call PopLastCommand()\nendloop\nset own = own + 1\ncall Log(own)\ncall Sleep(0.7)\nendloop\nendfunction\n"
			+ "function Ends takes nothing returns nothing\ncall Sleep(12.0)\ncall Log(77)\nendfunction\n"
			+ "function main takes nothing returns nothing\ncall StartThread(function Commands)\n"
			+ "call StartThread(function Ends)\ncall CreateCaptains()\ncall SetCaptainHome(3, 1700, 1300)\n"
			+ "loop\nset passes = passes + 1\ncall Log(passes)\n"
			+ "call ClearHarvestAI()\ncall HarvestGold(0, 4)\ncall HarvestWood(0, 1)\n"
			+ "call SetProduce(1, 'work', -1)\ncall InitAssault()\ncall AddAssault(2, 'ha01')\n"
			+ "if ModuloInteger2(passes) == 0 then\ncall CaptainAttack(3500, 2500)\nelse\ncall CaptainGoHome()\nendif\n"
			+ "call Sleep(3.0)\nendloop\nendfunction\n";

	private static String source() {
		return "function ModuloInteger2 takes integer value returns integer\nreturn value - (value / 2) * 2\nendfunction\n"
				+ SOURCE;
	}

	private interface Change {
		void make(Script script);
	}

	private static Script script() throws Exception {
		final Script script = playing(source());
		for (int i = 0; i < 4; i++) {
			unit(script.game, "ha01", 0, 1700 + (i * 60), 1000);
		}
		return script;
	}

	private static Script loaded(final Script saved) throws Exception {
		final Script fresh = script();
		ComputerPlayersSaveTest.load(saved.game, new JassAIEnvironment[] { saved.environment }, new Object[0], fresh.game,
				new JassAIEnvironment[] { fresh.environment }, new Object[0]);
		return fresh;
	}

	@Test
	void aScriptSavedAtAnyOfItsStagesGoesOnTheSame() throws Exception {
		final Map<Integer, Change> changes = new LinkedHashMap<>();
		changes.put(4 * SECOND, (script) -> {
		});
		changes.put((6 * SECOND) + 3, (script) -> {
			script.environment.command(5, 1);
			script.environment.command(6, 2);
			script.environment.command(7, 3);
		});
		changes.put(9 * SECOND, (script) -> script.environment.setPaused(true));
		changes.put(11 * SECOND, (script) -> script.environment.command(8, 4));
		changes.put((13 * SECOND) + 7, (script) -> script.environment.setPaused(false));
		changes.put(20 * SECOND, (script) -> script.ai.attackCaptain.getMembers().get(0).changeOwner(script.game, 1, true));

		final Script script = script();
		final List<Script> copies = new ArrayList<>();
		final List<Integer> logged = new ArrayList<>();
		final List<Integer> since = new ArrayList<>();
		for (int step = 0; step < (45 * SECOND); step++) {
			final Change change = changes.get(step);
			if (change != null) {
				change.make(script);
				for (final Script copy : copies) {
					change.make(copy);
				}
				copies.add(loaded(script));
				logged.add(script.log.size());
				since.add(step);
			}
			script.game.update();
			for (int i = 0; i < copies.size(); i++) {
				final Script copy = copies.get(i);
				copy.game.update();
				final String name = "saved at " + since.get(i) + ", step " + step;
				assertEquals(ComputerPlayersSaveTest.unitsOf(script.game), ComputerPlayersSaveTest.unitsOf(copy.game), name);
				assertEquals(script.log.subList(logged.get(i), script.log.size()), copy.log, name);
				if ((step % SECOND) == 0) {
					assertEquals(SimulationChecksum.compute(script.game), SimulationChecksum.compute(copy.game), name);
				}
			}
		}
		SimulationChecksum.gameClosed(script.game);
		for (final Script copy : copies) {
			SimulationChecksum.gameClosed(copy.game);
		}
		assertEquals(changes.size(), copies.size());
		assertEquals(0, script.errors());
		assertTrue(script.log.stream().anyMatch((line) -> line.endsWith(" 703")), "the commands were answered");
		assertTrue(script.log.stream().anyMatch((line) -> line.endsWith(" 77")), "the third thread ended");
	}

	private static Match match() throws Exception {
		final Match match = new Match(0, true);
		for (int player = 0; player < 2; player++) {
			match.game.getPlayer(player).setSlotState(CPlayerSlotState.PLAYING);
		}
		return match;
	}

	/** Saved in the very step of the event and two seconds after it. */
	private static void assertGoesOn(final String name, final ComputerPlayerSituationsTest.Event event) throws Exception {
		final Match match = match();
		match.play(150);
		event.happen(match);
		final List<Match> copies = new ArrayList<>();
		for (int step = 0; step < (20 * SECOND); step++) {
			if ((step == 0) || (step == (2 * SECOND))) {
				final Match copy = match();
				ComputerPlayersSaveTest.load(match.game, match.scripts, match.sides, copy.game, copy.scripts, copy.sides);
				copy.items = match.items;
				copies.add(copy);
			}
			match.step();
			final List<String> expected = ComputerPlayersSaveTest.stateOf(match);
			final int checksum = (step % SECOND) == 0 ? SimulationChecksum.compute(match.game) : 0;
			for (final Match copy : copies) {
				copy.step();
				assertEquals(expected, ComputerPlayersSaveTest.stateOf(copy), name + ", step " + step);
				if ((step % SECOND) == 0) {
					assertEquals(checksum, SimulationChecksum.compute(copy.game), name + ", step " + step);
				}
			}
		}
		SimulationChecksum.gameClosed(match.game);
		for (final Match copy : copies) {
			SimulationChecksum.gameClosed(copy.game);
		}
	}

	@Test
	void aMatchSavedAfterAnAllianceGoesOnTheSame() throws Exception {
		assertGoesOn("allied", (it) -> ally(it, CAllianceType.PASSIVE, CAllianceType.HELP_REQUEST,
				CAllianceType.HELP_RESPONSE, CAllianceType.SHARED_VISION, CAllianceType.SHARED_CONTROL));
	}

	@Test
	void aMatchSavedAfterTheHallsFellGoesOnTheSame() throws Exception {
		assertGoesOn("without a hall", (it) -> {
			for (final CUnit unit : unitsOf(it, 0)) {
				if (unit.isBuilding()) {
					unit.setLife(it.game, 0);
				}
			}
		});
	}

	@Test
	void aMatchSavedAfterTheWorkersDiedGoesOnTheSame() throws Exception {
		assertGoesOn("without workers", (it) -> {
			for (final CUnit unit : unitsOf(it, 0)) {
				if (AIUnits.isWorkerType(unit)) {
					unit.setLife(it.game, 0);
				}
			}
		});
	}

	@Test
	void aMatchSavedAfterUnitsChangedHandsGoesOnTheSame() throws Exception {
		assertGoesOn("with units given and taken", (it) -> {
			for (final CUnit unit : unitsOf(it, 0)) {
				if ((unit.getHandleId() % 2) == 0) {
					giveAway(it, unit);
				}
				else if ((unit.getHandleId() % 5) == 0) {
					it.game.removeUnit(unit);
				}
			}
			for (int i = 0; i < 4; i++) {
				unit(it.game, "hb01", 1, 4000, 4000 + (i * 100)).changeOwner(it.game, 0, true);
			}
		});
	}

	@Test
	void aMatchSavedAfterADefeatGoesOnTheSame() throws Exception {
		assertGoesOn("defeated", (it) -> {
			for (final CUnit unit : unitsOf(it, 0)) {
				if (unit.isBuilding()) {
					unit.setLife(it.game, 0);
				}
				else {
					giveAway(it, unit);
				}
			}
			it.game.getPlayer(0).setSlotState(CPlayerSlotState.LEFT);
		});
	}
}
