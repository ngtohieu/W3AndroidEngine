package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.TapOrders;
import com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.SelectionRoles;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;

/** What the interface asks on every frame or touch is handed to it by the simulation side, so that it never waits. */
class InterfaceReadingsTest {
	private CSimulation game;
	private CUnit hero;

	@BeforeEach
	void aHeroOnTheMap() throws IOException {
		final OldSaveWorld world = new OldSaveWorld();
		this.game = world.game;
		this.hero = this.game.createUnit(OldSaveWorld.HERO, 0, 1500, 1024, 90);
		world.step(5);
	}

	private ArenaHudModel frame(final CUnit target, final CUnit chosen) {
		final ArenaHudWriter writer = new ArenaHudWriter();
		writer.setHero(() -> this.hero, target == null ? 0 : target.getHandleId(),
				target == null ? 0 : target.getCreationSerial());
		writer.setChosenHero(() -> chosen);
		writer.setLocalPlayer(0);
		writer.setSchemeOn(true);
		final UiFrameState state = new UiFrameState();
		writer.fill(this.game, state);
		final ArenaHudModel presented = new ArenaHudModel();
		presented.copyFrom(state.arena);
		return presented;
	}

	@Test
	void theFrameTellsWhereTheHeroStandsAndWhatBecameOfTheLockedTarget() {
		final CUnit enemy = this.game.createUnit(OldSaveWorld.WEAKLING, 1, 1700, 1024, 0);
		for (int i = 0; i < 3; i++) {
			this.game.update();
		}
		ArenaHudModel model = frame(enemy, null);
		assertEquals(this.hero.getHandleId(), model.schemeHero);
		assertEquals(this.hero.getTypeId(), model.schemeHeroType);
		assertEquals(this.hero.getX(), model.schemeHeroX);
		assertEquals(this.hero.getY(), model.schemeHeroY);
		assertTrue(model.schemeHeroAttacks);
		assertFalse(model.schemeHeroDead);
		assertEquals(enemy.getHandleId(), model.lockTarget);
		assertEquals(enemy.getCreationSerial(), model.lockSerial);
		assertNull(model.lockLost);
		assertEquals(MeleeUI.arenaLockDistance(this.hero, enemy), model.lockDistance);
		assertEquals(this.hero.getAcquisitionRange(), model.lockRange);
		enemy.kill(this.game);
		model = frame(enemy, null);
		assertNotNull(model.lockLost);
		assertEquals(0, frame(null, null).lockTarget);
	}

	@Test
	void theFrameTellsOfTheDeathOfTheHeroChosenLast() {
		final CUnit other = this.game.createUnit(OldSaveWorld.HERO, 0, 900, 900, 0);
		assertFalse(frame(null, other).chosenHeroDead);
		other.kill(this.game);
		assertTrue(frame(null, other).chosenHeroDead);
		assertFalse(frame(null, null).chosenHeroDead);
		this.hero.kill(this.game);
		assertTrue(frame(null, null).chosenHeroDead);
		assertTrue(frame(null, null).schemeHeroDead);
	}

	@Test
	void theCameraFollowsTheHeroElseTheFirstUnitTheStickWalks() {
		final ArenaHudModel model = new ArenaHudModel();
		assertEquals(-1, model.stickFocus());
		model.schemeHero = 3;
		model.stickSelected = 2;
		model.stickCount = 3;
		model.stickUnit[0] = 1;
		model.stickUnit[1] = 2;
		model.stickUnit[2] = 3;
		model.stickDrivable[2] = true;
		assertEquals(2, model.stickFocus());
		model.stickDrivable[1] = true;
		assertEquals(1, model.stickFocus());
		model.stickSelected = 3;
		assertEquals(2, model.stickFocus());
	}

	private int roles(final CUnit unit) {
		return SelectionRoles.of(this.game, unit, 0);
	}

	@Test
	void theRolesOfTheSelectionComeFromWhatItsUnitsCanDo() {
		assertEquals(TapOrders.MOVABLE | TapOrders.ARMY, roles(this.hero));
		assertEquals(0, roles(this.game.createUnit(OldSaveWorld.SOLDIER, 1, 700, 700, 0)));
		assertEquals(0, roles(this.game.createUnit(OldSaveWorld.TOWER, 0, 512, 512, 270)) & TapOrders.MOVABLE);
	}

	@Test
	void theFootprintIsReadOnceAStepAndNeverInTheFrameThatAsks() {
		final List<Runnable> jobs = new ArrayList<>();
		final PlacementFootprint footprint = new PlacementFootprint(this.game, 0, jobs::add);
		final CUnitType tower = this.game.getUnitData().getUnitType(OldSaveWorld.TOWER);
		assertNull(footprint.at(tower, this.hero, 2048, 2048, 1, 0));
		assertNull(footprint.at(tower, this.hero, 2080, 2048, 1, 1));
		assertEquals(1, jobs.size());
		jobs.remove(0).run();
		PlacementFootprint.Reading reading = footprint.at(tower, this.hero, 2080, 2048, 1, 2);
		assertEquals(2048, reading.x);
		assertEquals(16, reading.blocked.length);
		for (final boolean blocked : reading.blocked) {
			assertFalse(blocked);
		}
		assertNull(footprint.at(tower, this.hero, 2080, 2048, 1, 3));
		assertEquals(1, jobs.size());
		jobs.remove(0).run();
		reading = footprint.at(tower, this.hero, 2080, 2048, 1, 4);
		assertEquals(2080, reading.x);
		// Nothing changed since: the next reading is of the next step.
		assertNull(footprint.at(tower, this.hero, 2080, 2048, 1, 5));
		assertEquals(0, jobs.size());
		assertNull(footprint.at(tower, this.hero, 2080, 2048, 2, 6));
		assertEquals(1, jobs.size());
	}

	@Test
	void whatStandsInTheFootprintBlocksItsCells() {
		final PlacementFootprint footprint = new PlacementFootprint(this.game, 0, Runnable::run);
		final CUnitType tower = this.game.getUnitData().getUnitType(OldSaveWorld.TOWER);
		this.game.createUnit(OldSaveWorld.TOWER, 0, 2048, 2048, 270);
		// The right half stands on the left half of the tower.
		final boolean[] blocked = footprint.at(tower, this.hero, 1984, 2048, 1, 0).blocked;
		for (int column = 0; column < 4; column++) {
			for (int row = 0; row < 4; row++) {
				assertEquals(column >= 2, blocked[(column * 4) + row], column + " " + row);
			}
		}
		for (final boolean outside : footprint.at(tower, this.hero, 16, 16, 1, 1).blocked) {
			assertTrue(outside);
		}
	}

	@Test
	void aLookIsDueOncePerStep() {
		final StepGate gate = new StepGate();
		assertTrue(gate.isDue(4, 0));
		gate.passed(4, 0);
		assertFalse(gate.isDue(4, 10));
		assertTrue(gate.isDue(5, 10));
		assertTrue(gate.isDue(4, StepGate.STEP_MILLIS));
		gate.reset();
		assertTrue(gate.isDue(4, 10));
	}
}
