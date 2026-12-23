package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.IOException;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** The small game of {@link OldSaveWorld}, for tests of other packages. */
public final class PlayedGame {
	private final OldSaveWorld world;

	public PlayedGame() throws IOException {
		this.world = new OldSaveWorld();
	}

	/** The game with more types of units and abilities, written as in the game's tables. */
	public PlayedGame(final String moreUnits, final String moreAbilities) throws IOException {
		this.world = new OldSaveWorld(moreUnits, moreAbilities);
	}

	public CSimulation game() {
		return this.world.game;
	}

	public War3MapViewer viewer() {
		return this.world.viewer;
	}

	/** What makes the units and items the game asks for, and shows nothing. */
	public SimulationRenderController maker() {
		return (SimulationRenderController) TestObjects.get(this.world.game, "simulationRenderController");
	}

	/** Places both sides, gives their orders and plays the first 300 steps. */
	public void play() {
		this.world.play();
	}
}
