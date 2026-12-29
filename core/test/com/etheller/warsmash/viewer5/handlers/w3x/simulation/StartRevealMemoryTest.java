package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifierJassSingle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CRectFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

/** The structures a reveal made while the map sets up leaves remembered. */
class StartRevealMemoryTest extends SimulationTestWorld {
	private static final War3ID HALL = War3ID.fromString("htow");
	private static final int OTHER_PLAYER = 1;

	@BeforeEach
	void aHall() {
		final CUnitType hall = type(HALL, true, 0, 0, 0);
		TestObjects.set(hall, "preventedPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		TestObjects.set(hall, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
	}

	private void reveal() {
		new CFogModifierJassSingle(OWNER,
				new CRectFogModifier(CFogState.VISIBLE, new Rectangle(1024, 1024, 2048, 2048))).show(this.game);
	}

	@Test
	void anotherPlayersStructureIsRemembered() {
		final CUnit hall = create(HALL, OTHER_PLAYER, 2048, 2048);
		reveal();
		assertTrue(hall.wasSeenAtStart(OWNER));
		assertFalse(hall.wasSeenAtStart(OTHER_PLAYER));
	}

	/** What a script makes then is there at once for the script. */
	@Test
	void itShowsAtOnce() {
		TestObjects.set(this.game, "fogEnabled", true);
		TestObjects.set(this.game, "fogMaskEnabled", true);
		assertFalse(this.game.getPlayer(OWNER).getFogOfWar().isVisible(this.game, this.game.getPathingGrid(), 2048, 2048));
		reveal();
		assertTrue(this.game.getPlayer(OWNER).getFogOfWar().isVisible(this.game, this.game.getPathingGrid(), 2048, 2048));
	}

	@Test
	void notOnceTheGameRuns() {
		final CUnit hall = create(HALL, OTHER_PLAYER, 2048, 2048);
		this.game.update();
		reveal();
		assertFalse(hall.wasSeenAtStart(OWNER));
	}
}
