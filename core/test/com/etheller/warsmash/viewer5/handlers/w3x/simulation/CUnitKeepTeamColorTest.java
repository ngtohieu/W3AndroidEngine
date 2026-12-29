package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerColor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

class CUnitKeepTeamColorTest {
	private static CSimulation simulation(final int... colors) {
		final CSimulation simulation = TestObjects.allocate(CSimulation.class);
		final List<CPlayer> players = new ArrayList<>();
		for (final int color : colors) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "color", color);
			players.add(player);
		}
		TestObjects.set(simulation, "players", players);
		return simulation;
	}

	private static CUnit unit(final int playerIndex) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "playerIndex", playerIndex);
		TestObjects.set(unit, "teamColorOverride", -1);
		return unit;
	}

	@Test
	void givenUnitKeepsTheColorOfItsOldOwner() {
		final CUnit unit = unit(0);
		unit.keepShownTeamColor(simulation(5, 9), 1);
		assertEquals(5, unit.getTeamColorOverride());
	}

	@Test
	void colorChosenByScriptIsNotReplaced() {
		final CUnit unit = unit(0);
		unit.setTeamColorOverride(3);
		unit.keepShownTeamColor(simulation(5, 9), 1);
		assertEquals(3, unit.getTeamColorOverride());
	}

	@Test
	void givingTheUnitToItsOwnPlayerChangesNothing() {
		final CUnit unit = unit(1);
		unit.keepShownTeamColor(simulation(5, 9), 1);
		assertEquals(-1, unit.getTeamColorOverride());
	}

	@Test
	void aColorLentToThePlayerForASceneIsNotSeenOnItsUnits() {
		final CSimulation simulation = simulation(5, 9);
		final CUnit plain = unit(0);
		final CUnit hero = unit(0);
		final CUnit justMade = unit(0);
		final CUnit foreign = unit(1);
		hero.setTeamColorOverride(3);
		TestObjects.set(simulation, "units", new ArrayList<>(Arrays.asList(plain, hero, foreign)));
		TestObjects.set(simulation, "newUnits", new ArrayList<>(Arrays.asList(justMade)));
		TestObjects.set(simulation, "simulationRenderController",
				Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { SimulationRenderController.class },
						(proxy, method, args) -> {
							throw new AssertionError(method.getName());
						}));
		final CPlayer player = simulation.getPlayer(0);
		for (final int color : new int[] { 3, 5 }) {
			simulation.setColor(player, CPlayerColor.VALUES[color]);
			assertEquals(color, player.getColor());
			assertEquals(5, plain.getTeamColorOverride());
			assertEquals(5, justMade.getTeamColorOverride());
			assertEquals(3, hero.getTeamColorOverride());
			assertEquals(-1, foreign.getTeamColorOverride());
		}
	}

	@Test
	void aUnitInTheColorItsPlayerHadKeepsItToo() {
		final CSimulation simulation = simulation(5, 9);
		final CUnit unit = unit(0);
		unit.setTeamColorOverride(5);
		TestObjects.set(simulation, "units", new ArrayList<>(Arrays.asList(unit)));
		TestObjects.set(simulation, "newUnits", new ArrayList<>());
		simulation.setColor(simulation.getPlayer(0), CPlayerColor.VALUES[7]);
		assertEquals(5, unit.getTeamColorOverride());
	}
}
