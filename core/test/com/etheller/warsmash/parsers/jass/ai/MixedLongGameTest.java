package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.ReachableObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SpellTexts;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerCommandRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayRecorder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CGameCache;

/**
 * Half an hour of a war of four computer players, one of each race, into which another player sends casters of every
 * spell of the engine. The same game saved and loaded every five minutes and its replay go the same way. Another game or a
 * longer one: -Dmixed.seed=2 -Dmixed.minutes=60.
 */
class MixedLongGameTest {
	private static final int SECOND = 20;
	private static final int MINUTE = 60 * SECOND;
	private static final int MINUTES = Integer.getInteger("mixed.minutes", 30);
	private static final int SEED = Integer.getInteger("mixed.seed", 1);
	private static final int CASTERS = 5;
	private static final int MOST_CASTERS = 16;
	private static final int COMPARED_STEPS = 10;

	private static final List<String> SPELLS = SpellTexts.ordered();
	private static final SpellTexts TEXTS = new SpellTexts(SPELLS);

	/** The sections the world does not have itself. */
	static String without(final String own, final String more) {
		final StringBuilder text = new StringBuilder("\n");
		for (final String section : more.split("(?m)^(?=\\[)")) {
			if (!section.startsWith("[") || !own.contains(section.substring(0, 6))) {
				text.append(section);
			}
		}
		return text.toString();
	}

	private static AIPlayersWorld world() throws Exception {
		final String[] own = AIPlayersWorld.objectTexts();
		return AIPlayersWorld.withMore(SEED, without(own[0], TEXTS.units()).replace("HP=9000", "HP=700"),
				without(own[2], TEXTS.abilities()));
	}

	private static List<CUnit> living(final CSimulation game, final boolean casters) {
		final List<CUnit> living = new ArrayList<>();
		for (final CUnit unit : game.getUnits()) {
			if (!unit.isDead() && !unit.isHidden()
					&& (casters ? unit.getPlayerIndex() == CASTERS : unit.getPlayerIndex() < 4)) {
				living.add(unit);
			}
		}
		return living;
	}

	/** What the map does before a step: casters come beside someone's unit and the oldest go. */
	private static void tell(final CSimulation game) {
		final int step = game.getGameTurnTick();
		if ((step % (2 * SECOND)) != 0) {
			return;
		}
		final Random random = new Random((SEED * 1000003L) + step);
		final List<CUnit> casters = living(game, true);
		for (int i = 0; i < (casters.size() - MOST_CASTERS); i++) {
			casters.get(i).kill(game);
		}
		final List<CUnit> others = living(game, false);
		if (!others.isEmpty()) {
			final CUnit beside = others.get(random.nextInt(others.size()));
			// Every spell has its turn.
			final String spell = SPELLS.get((step / (2 * SECOND)) % SPELLS.size());
			game.createUnitSimple(War3ID.fromString(SpellTexts.caster(spell)), CASTERS, beside.getX() + 200,
					beside.getY() + 100, 0);
		}
	}

	/** What the player with the casters does before a step. */
	private static void command(final CSimulation game, final CPlayerUnitOrderListener player, final Set<String> cast) {
		final int step = game.getGameTurnTick();
		if ((step % SECOND) != 7) {
			return;
		}
		final Random random = new Random((SEED * 7000003L) + step);
		for (final CUnit caster : living(game, true)) {
			if (random.nextInt(3) != 0) {
				continue;
			}
			for (final CAbility ability : new ArrayList<>(caster.getAbilities())) {
				final String id = String.valueOf(ability.getAlias());
				if (!(ability instanceof AbilityBuilderActiveAbility) || !SPELLS.contains(id)) {
					continue;
				}
				final List<CUnit> near = living(game, random.nextInt(3) == 0);
				near.removeIf(unit -> (unit == caster) || (unit.distance(caster) > 900));
				final CUnit target = near.isEmpty() ? caster : near.get(random.nextInt(near.size()));
				final int order = ((AbilityBuilderActiveAbility) ability).getUICastOrderId();
				final boolean queued = random.nextInt(4) == 0;
				switch (SpellTexts.kind(id)) {
				case "NORMAL_UNITTARGET":
					player.issueTargetOrder(caster.getHandleId(), ability.getHandleId(), order, target.getHandleId(), queued);
					break;
				case "NORMAL_POINTTARGET":
					player.issuePointOrder(caster.getHandleId(), ability.getHandleId(), order, target.getX(), target.getY(),
							queued);
					break;
				default:
					player.issueImmediateOrder(caster.getHandleId(), ability.getHandleId(), order, queued);
					break;
				}
				cast.add(id);
			}
		}
	}

	private static CPlayerUnitOrderListener player(final CSimulation game) {
		return new CPlayerCommandRecorder(game, CASTERS, new CPlayerUnitOrderExecutor(game, CASTERS));
	}

	private static JassAIEnvironment[] scripts(final AIPlayersWorld world) {
		return world.ai.toArray(new JassAIEnvironment[0]);
	}

	private static AIPlayersWorld savedAndLoaded(final AIPlayersWorld world) throws Exception {
		final AIPlayersWorld fresh = world();
		ComputerPlayersSaveTest.load(world.game, scripts(world), new Object[0], fresh.game, scripts(fresh), new Object[0]);
		SimulationChecksum.gameClosed(world.game);
		return fresh;
	}

	/** What a removed unit holds stays with it, so a few may be held by those that knew them last, but no more and more. */
	private static int removedUnitsHeld(final AIPlayersWorld world) {
		int held = 0;
		for (final Map.Entry<String, Integer> way : new ReachableObjects(world.game, world.ai)
				.ways(CUnit.class, CUnit::isRemovedFromGame).entrySet()) {
			// The two games of this test share the object that looks for regions, and one gets to the other by it.
			if (!way.getKey().contains(".pointChecker")) {
				held += way.getValue();
			}
		}
		return held;
	}

	private static long memory() {
		for (int i = 0; i < 4; i++) {
			System.gc();
		}
		return (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1024;
	}

	private static void assertSame(final AIPlayersWorld whole, final AIPlayersWorld other, final String what) {
		if (SimulationChecksum.compute(whole.game) != SimulationChecksum.compute(other.game)) {
			final List<String> expected = ComputerPlayersSaveTest.unitsOf(whole.game);
			final List<String> found = ComputerPlayersSaveTest.unitsOf(other.game);
			final List<String> both = new ArrayList<>(expected);
			both.retainAll(found);
			expected.removeAll(both);
			found.removeAll(both);
			assertEquals(String.join("\n", expected), String.join("\n", found), what);
			assertEquals("", what, "the units are the same, something else is not");
		}
	}

	@Test
	void savesAndReplayOfHalfAnHourGoTheSameWay() throws Exception {
		final AIPlayersWorld whole = world();
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final CReplayRecorder recorder = new CReplayRecorder(whole.game,
				new CReplayWriter(bytes,
						new CReplayHeader("test", "abc1234", false, "Maps/Test.w3x", 1, 1, 1, 1L, 7, 0, 1f,
								CMapDifficulty.NORMAL, 100, Collections.emptyList(), CGameCache.snapshot())),
				SimulationChecksum.sliced(100));
		final CPlayerUnitOrderListener wholePlayer = player(whole.game);
		AIPlayersWorld loaded = world();
		CPlayerUnitOrderListener loadedPlayer = player(loaded.game);
		final Set<String> cast = new TreeSet<>();
		int savedAt = 0;
		long wholeTime = 0;
		final List<String> heap = new ArrayList<>();
		final List<Integer> removedHeld = new ArrayList<>();
		for (int step = 1; step <= (MINUTES * MINUTE); step++) {
			final long before = System.nanoTime();
			tell(whole.game);
			command(whole.game, wholePlayer, cast);
			whole.game.update();
			recorder.afterStep();
			wholeTime += System.nanoTime() - before;
			tell(loaded.game);
			command(loaded.game, loadedPlayer, cast);
			loaded.game.update();
			if ((step % COMPARED_STEPS) == 0) {
				assertSame(whole, loaded, "step " + step + ", last saved after " + savedAt);
			}
			if ((step % (5 * MINUTE)) == 0) {
				removedHeld.add(removedUnitsHeld(whole));
				heap.add((step / MINUTE) + " min: " + memory() + " KB, " + whole.game.getUnits().size() + " units");
				loaded = savedAndLoaded(loaded);
				loadedPlayer = player(loaded.game);
				savedAt = step;
				assertSame(whole, loaded, "right after loading, step " + step);
			}
		}
		recorder.finish();
		System.out.println("one game " + (wholeTime / 1000000) + " ms, both games " + heap + ", spells " + cast.size() + " of "
				+ SPELLS.size() + ", replay " + bytes.size() + " bytes, removed units held " + removedHeld);
		for (final AIPlayersWorld.PlayerEnvironment environment : whole.ai) {
			assertEquals(0, environment.errors());
		}
		for (final int held : removedHeld) {
			assertTrue(held < 80, "units gone from the game are held: " + removedHeld);
		}
		assertTrue(cast.size() > (SPELLS.size() * 0.8f), "not cast: " + cast);

		final CReplay replay = CReplay.read(new ByteArrayInputStream(bytes.toByteArray()));
		final AIPlayersWorld again = world();
		final CReplayPlayer playback = new CReplayPlayer(replay, again.game, SimulationChecksum.sliced(100));
		while (playback.canStep()) {
			tell(again.game);
			playback.beforeStep();
			again.game.update();
			playback.afterStep();
		}
		assertEquals(-1, playback.getDesyncTick(), playback.report());
		assertEquals(replay.getCommands().size(), playback.getCommandsApplied());
		assertTrue(playback.getChecksumsCompared() > (MINUTES * 10), "" + playback.getChecksumsCompared());
		assertSame(whole, again, "the end of the replay");
		for (final AIPlayersWorld world : Arrays.asList(whole, loaded, again)) {
			SimulationChecksum.gameClosed(world.game);
		}
	}
}
