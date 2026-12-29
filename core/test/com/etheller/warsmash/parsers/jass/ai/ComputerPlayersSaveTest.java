package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.jass.ai.ComputerPlayersEnduranceTest.Match;
import com.etheller.warsmash.parsers.jass.ai.ComputerPlayersEnduranceTest.Side;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;

/** A match saved in the middle of what its computer players are at goes on, after loading, step by step the same. */
class ComputerPlayersSaveTest {
	private static final int STEPS_AFTER = 30 * 20;
	/** Matches that have parted do not come together again, so not every step has to be looked at. */
	private static final int COMPARED_STEPS = 10;

	enum Plan {
		FORMING, MARCH, FIGHT, RETREAT, DEFENCE, FIGHT_WITHOUT_GOAL
	}

	private static final class Root {
		Object simulation;
		List<Object> scripts;
		List<Object> sides;
		/** Per script: its threads, new threads, trigger queue, running trigger queue and globals. */
		List<List<Object>> threads;
	}

	private static SavedObjectGraph.Rules rules(final CSimulation game, final JassAIEnvironment[] scripts) {
		try {
			final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
			viewer.simulation = game;
			viewer.worldScene = TestObjects.allocate(WorldScene.class);
			final List<GlobalScope> scopes = new ArrayList<>();
			scopes.add(game.getGlobalScope());
			for (final JassAIEnvironment script : scripts) {
				scopes.add(script.getGlobalScope());
			}
			final Constructor<?> constructor = Class
					.forName("com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGameRules")
					.getDeclaredConstructor(War3MapViewer.class, List.class, List.class);
			constructor.setAccessible(true);
			return (SavedObjectGraph.Rules) constructor.newInstance(viewer, scopes, Arrays.asList(scripts));
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
	}

	/** Read into a match just started, as a saved game is read into its map. */
	private static void load(final Match saved, final Match fresh) throws IOException {
		load(saved.game, saved.scripts, saved.sides, fresh.game, fresh.scripts, fresh.sides);
	}

	static void load(final CSimulation game, final JassAIEnvironment[] scripts, final Object[] sides,
			final CSimulation freshGame, final JassAIEnvironment[] freshScripts, final Object[] freshSides)
			throws IOException {
		final Root root = new Root();
		root.simulation = game;
		root.scripts = new ArrayList<>(Arrays.asList(scripts));
		root.sides = new ArrayList<>(Arrays.asList(sides));
		root.threads = new ArrayList<>();
		for (final JassAIEnvironment script : scripts) {
			final GlobalScope scope = script.getGlobalScope();
			root.threads.add(new ArrayList<>(Arrays.asList(scope.getThreads(), scope.getNewThreads(),
					scope.getTriggerQueue(), scope.getRunningTriggerQueue(), scope.getIndexedGlobals())));
		}
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		game.beginSave();
		game.getHandleIdAllocator().beginSave();
		for (final JassAIEnvironment script : scripts) {
			script.getController().beginSave();
		}
		try (DataOutputStream bodies = new DataOutputStream(bytes)) {
			writer = new SavedObjectGraph.Writer(rules(game, scripts), bodies);
			writer.writeRoot(root);
		}
		finally {
			game.endSave();
			game.getHandleIdAllocator().endSave();
			for (final JassAIEnvironment script : scripts) {
				script.getController().endSave();
			}
		}
		final byte[] table = writer.finishTable();
		SavedObjectGraph.checkClassesMatch(table);
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
			final Root loaded = (Root) new SavedObjectGraph.Reader(rules(freshGame, freshScripts), table, bodies).readRoot();
			loaded.sides.toArray(freshSides);
			for (int i = 0; i < freshScripts.length; i++) {
				freshScripts[i].getController().finishLoad();
				restoreThreads(freshScripts[i].getGlobalScope(), loaded.threads.get(i));
			}
			// The loaded game's units get their peers again from the viewer.
			for (final CUnit unit : freshGame.getUnitsIncludingNew()) {
				unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
			}
		}
	}

	@SuppressWarnings({ "unchecked", "rawtypes" })
	private static void restoreThreads(final GlobalScope scope, final List<Object> saved) {
		scope.restoreThreads((List) saved.get(0), (List) saved.get(1), (ArrayDeque) saved.get(2),
				(ArrayDeque) saved.get(3));
	}

	private static Plan planOf(final Side side) {
		final AIController ai = side.ai;
		if (ai.attackCaptain.getMembers().isEmpty()) {
			return null;
		}
		if ((ai.hitThreat != null) && !ai.attackCaptain.hasGoal()) {
			return Plan.DEFENCE;
		}
		if (ai.attackCaptain.isRetreating()) {
			return Plan.RETREAT;
		}
		// Only looked at, the group is not asked: that would take the dead out of it, in this match alone.
		boolean fight = false;
		for (final CUnit unit : ai.attackCaptain.getMembers()) {
			fight |= unit.getCurrentBehavior() instanceof CBehaviorAttack;
		}
		if (ai.attackCaptain.hasGoal()) {
			return fight ? Plan.FIGHT : Plan.MARCH;
		}
		return fight ? Plan.FIGHT_WITHOUT_GOAL : Plan.FORMING;
	}

	static List<String> unitsOf(final CSimulation game) {
		final List<String> state = new ArrayList<>();
		for (final CUnit unit : game.getUnits()) {
			state.add(unit.getHandleId() + " " + unit.getTypeId() + " " + unit.getX() + "," + unit.getY() + " facing "
					+ unit.getFacing() + " life " + unit.getLife() + " mana " + unit.getMana() + " order "
					+ (unit.getCurrentOrder() == null ? "none" : unit.getCurrentOrder().getOrderId()) + " behavior "
					+ (unit.getCurrentBehavior() == null ? "none" : unit.getCurrentBehavior().getClass().getSimpleName()));
		}
		return state;
	}

	private static List<String> stateOf(final Match match) {
		final List<String> state = unitsOf(match.game);
		for (final Side side : match.sides) {
			final AICaptain attack = side.ai.attackCaptain;
			state.add("player " + side.player + " attack group " + attack.size() + " goal " + attack.hasGoal() + " "
					+ attack.getGoalX() + "," + attack.getGoalY() + " retreating " + attack.isRetreating() + " defenders "
					+ side.ai.defenseCaptain.size() + " waves " + side.waves);
		}
		return state;
	}

	@Test
	void aMatchSavedInTheMiddleOfAPlanGoesOnTheSame() throws IOException {
		final Set<Plan> open = EnumSet.allOf(Plan.class);
		// These two armies go through all the plans in the first two minutes.
		final Match match = new Match(1, 1, 2);
		final List<Match> loaded = new ArrayList<>();
		final List<String> names = new ArrayList<>();
		final List<Integer> since = new ArrayList<>();
		for (int step = 0; (step < (1200 * 20)) && !(open.isEmpty() && loaded.isEmpty()); step++) {
			if (step % 37 == 0) {
				for (final Side side : match.sides) {
					final Plan plan = planOf(side);
					if ((plan != null) && open.remove(plan)) {
						final Match fresh = new Match(1, 1, 2);
						load(match, fresh);
						assertEquals(stateOf(match), stateOf(fresh), "loaded " + plan);
						loaded.add(fresh);
						names.add(plan.toString());
						since.add(step);
					}
				}
			}
			match.step();
			final boolean compared = (step % COMPARED_STEPS) == 0;
			final List<String> expected = loaded.isEmpty() || !compared ? null : stateOf(match);
			for (int i = loaded.size() - 1; i >= 0; i--) {
				loaded.get(i).step();
				if (!compared) {
					continue;
				}
				final List<String> state = stateOf(loaded.get(i));
				if (!expected.equals(state)) {
					expected.removeAll(stateOf(loaded.get(i)));
					state.removeAll(stateOf(match));
					assertEquals(String.join("\n", expected), String.join("\n", state),
							names.get(i) + ", " + (step + 1 - since.get(i)) + " steps after loading");
				}
				if ((step - since.get(i)) >= STEPS_AFTER) {
					loaded.remove(i);
					names.remove(i);
					since.remove(i);
				}
			}
		}
		assertEquals(EnumSet.noneOf(Plan.class), open, "plans never seen");
	}

	static List<String> stateOf(final ComputerPlayersEconomyTest.Match match) {
		final List<String> state = unitsOf(match.game);
		for (final ComputerPlayersEconomyTest.Side side : match.sides) {
			state.add("player " + side.player + " gold " + match.game.getPlayer(side.player).getGold() + " lumber "
					+ match.game.getPlayer(side.player).getLumber() + " jobs " + side.ai.buildJobs.size() + " harvesting "
					+ side.ai.harvestJobs.size() + " mines " + side.ai.getMinesOwned() + " zeppelin waves "
					+ side.ai.zepWaves.size() + " expansions " + side.expansions + " waves " + side.waves);
		}
		return state;
	}

	private static String economyPlanOf(final ComputerPlayersEconomyTest.Match match,
			final ComputerPlayersEconomyTest.Side side) {
		for (final AIBuildJob job : side.ai.buildJobs) {
			if ((side.expansions > 0) && job.getTypeId().toString().equals("hall")) {
				return "worker on its way to a new hall";
			}
		}
		for (final CUnit unit : match.game.getUnits()) {
			if ((unit.getPlayerIndex() == side.player) && unit.isConstructing()
					&& unit.getTypeId().toString().equals("hall")) {
				return "new hall being built";
			}
		}
		return !side.ai.zepWaves.isEmpty() ? side.ai.zepWaves.get(0).flying ? "wave in the air" : "wave going aboard"
				: null;
	}

	@Test
	void aMatchSavedInTheMiddleOfAnExpansionGoesOnTheSame() throws Exception {
		final Set<String> open = new TreeSet<>(Arrays.asList("worker on its way to a new hall", "new hall being built",
				"wave going aboard", "wave in the air"));
		final ComputerPlayersEconomyTest.Match match = new ComputerPlayersEconomyTest.Match(1, true);
		final Map<String, ComputerPlayersEconomyTest.Match> loaded = new TreeMap<>();
		final Map<String, Integer> since = new HashMap<>();
		for (int step = 0; (step < (1800 * 20)) && !(open.isEmpty() && loaded.isEmpty()); step++) {
			if (step % 37 == 0) {
				for (final ComputerPlayersEconomyTest.Side side : match.sides) {
					final String plan = economyPlanOf(match, side);
					if ((plan != null) && open.remove(plan)) {
						final ComputerPlayersEconomyTest.Match fresh = new ComputerPlayersEconomyTest.Match(1, true);
						load(match.game, match.scripts, match.sides, fresh.game, fresh.scripts, fresh.sides);
						fresh.items = match.items;
						assertEquals(stateOf(match), stateOf(fresh), "loaded " + plan);
						loaded.put(plan, fresh);
						since.put(plan, step);
					}
				}
			}
			match.step();
			final boolean compared = (step % COMPARED_STEPS) == 0;
			final List<String> expected = loaded.isEmpty() || !compared ? null : stateOf(match);
			for (final String plan : new ArrayList<>(loaded.keySet())) {
				final ComputerPlayersEconomyTest.Match other = loaded.get(plan);
				other.step();
				if (!compared) {
					continue;
				}
				assertEquals(expected, stateOf(other), plan + ", " + (step + 1 - since.get(plan)) + " steps after loading");
				if ((step - since.get(plan)) >= STEPS_AFTER) {
					loaded.remove(plan);
				}
			}
		}
		assertEquals(Collections.emptySet(), open, "plans never seen");
	}
}
