package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Which units turn the cells under the ghost of a building red for player 0. */
class CPlacementGhostUnitsTest {
	private static final int CELLS = 64;
	private static final int OWN = 0;
	private static final int SHARING = 1;
	private static final int ALLY = 2;
	private static final int ENEMY = 3;
	private static final int BLOCKED = PathingFlags.UNBUILDABLE | PathingFlags.UNWALKABLE | PathingFlags.UNSWIMABLE;

	private CSimulation game;
	private CWorldCollision collision;
	private CPlayerFogOfWar sight;

	@BeforeEach
	void aMapInSightOfPlayer0() throws IOException {
		final War3MapWpm ground = new War3MapWpm(null);
		ground.getSize()[0] = CELLS;
		ground.getSize()[1] = CELLS;
		ground.setPathing(new short[CELLS * CELLS]);
		final PathingGrid grid = new PathingGrid(ground, new float[] { 0, 0 });
		this.game = TestObjects.allocate(CSimulation.class);
		this.collision = new CWorldCollision(new Rectangle(0, 0, CELLS * 32, CELLS * 32), 64f);
		TestObjects.set(this.game, "pathingGrid", grid);
		TestObjects.set(this.game, "worldCollision", this.collision);
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "fogEnabled", true);
		TestObjects.set(this.game, "fogMaskEnabled", true);
		this.sight = new CPlayerFogOfWar(grid);
		final ArrayList<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 8; i++) {
			final EnumSet<?>[] alliances = new EnumSet[8];
			for (int other = 0; other < alliances.length; other++) {
				alliances[other] = (i == SHARING) && (other == OWN) ? EnumSet.of(CAllianceType.SHARED_CONTROL)
						: EnumSet.noneOf(CAllianceType.class);
			}
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "id", i);
			TestObjects.set(player, "alliances", alliances);
			TestObjects.set(player, "fogOfWar", this.sight);
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);
		see(CFogState.VISIBLE);
	}

	private void see(final CFogState state) {
		this.sight.setFogStateRect(this.game.getPathingGrid(), new Rectangle(0, 0, CELLS * 32, CELLS * 32), state);
	}

	private CUnit unit(final int player, final MovementType movement) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", movement);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "playerIndex", player);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "placement", new CUnitPlacementState());
		TestObjects.set(unit, "death", new CUnitDeathState());
		TestObjects.set(unit, "movement", new CUnitMovementState());
		TestObjects.set(unit, "visibility", new CUnitVisibilityState());
		TestObjects.set(unit, "stateModBuffs", new ArrayList<>());
		if (movement != MovementType.DISABLED) {
			TestObjects.set(unit, "moveBehavior", TestObjects.allocate(CBehaviorMove.class));
		}
		unit.setX(700);
		unit.setY(700);
		this.collision.addUnit(unit);
		return unit;
	}

	private static CUnit with(final CUnit unit, final StateModBuffType... held) {
		for (final StateModBuffType type : held) {
			unit.stateModBuffs.add(new StateModBuff(type, 1));
		}
		return unit;
	}

	private int cell(final CUnit builder) {
		return new CPlacementGhostUnits().reset(this.game, builder, OWN).getPathing(new Rectangle(672, 672, 32, 32),
				this.collision);
	}

	private void assertCell(final int expected, final CUnit unit) {
		assertEquals(expected, cell(null));
		this.collision.removeUnit(unit);
		assertEquals(0, cell(null));
	}

	@Test
	void ownUnitsThatCanStepAsideLeaveTheCellFree() {
		assertCell(0, unit(OWN, MovementType.FOOT));
		assertCell(0, with(unit(OWN, MovementType.FOOT), StateModBuffType.SLEEPING));
		assertCell(0, with(unit(OWN, MovementType.FOOT), StateModBuffType.PAUSED));
		assertCell(0, unit(SHARING, MovementType.FOOT));
	}

	@Test
	void ownUnitsThatCannotMoveBlockTheCell() {
		for (final int player : new int[] { OWN, SHARING }) {
			final CUnit ensnared = unit(player, MovementType.FOOT);
			ensnared.movement.moveDisabled = true;
			assertCell(BLOCKED, ensnared);
			assertCell(BLOCKED, with(unit(player, MovementType.FOOT), StateModBuffType.STUN));
			assertCell(BLOCKED, with(unit(player, MovementType.FOOT), StateModBuffType.STUN, StateModBuffType.SLEEPING));
			assertCell(BLOCKED, with(unit(player, MovementType.FOOT), StateModBuffType.PAUSED, StateModBuffType.PAUSED));
			assertCell(BLOCKED, with(unit(player, MovementType.FOOT), StateModBuffType.PAUSED, StateModBuffType.SLEEPING));
			assertCell(BLOCKED, unit(player, MovementType.DISABLED));
		}
	}

	@Test
	void theBuilderNeverBlocksItsOwnSite() {
		final CUnit builder = with(unit(OWN, MovementType.FOOT), StateModBuffType.STUN);
		assertEquals(0, cell(builder));
		assertEquals(BLOCKED, cell(null));
	}

	@Test
	void unitsOfOthersBlockTheCellOnlyWhereTheyAreSeen() {
		for (final int player : new int[] { ALLY, ENEMY }) {
			for (final MovementType movement : Arrays.asList(MovementType.FOOT, MovementType.DISABLED)) {
				see(CFogState.VISIBLE);
				assertCell(BLOCKED, unit(player, movement));
				final CUnit invisible = unit(player, movement);
				invisible.visibility.invisLevels = 1;
				assertCell(0, invisible);
				final CUnit detected = unit(player, movement);
				detected.visibility.invisLevels = 1;
				detected.visibility.detections = 1;
				assertCell(BLOCKED, detected);
				see(CFogState.FOGGED);
				assertCell(0, unit(player, movement));
				see(CFogState.MASKED);
				assertCell(0, unit(player, movement));
			}
		}
	}

	@Test
	void aFlyerBlocksOnlyWhatNeedsTheAirFree() {
		assertCell(PathingFlags.UNFLYABLE, unit(ENEMY, MovementType.FLY));
		assertCell(0, unit(OWN, MovementType.FLY));
	}

	@Test
	void whereEveryUnitIsSeenTheGhostAgreesWithTheBuildOrder() {
		for (final MovementType movement : Arrays.asList(MovementType.FOOT, MovementType.HORSE, MovementType.HOVER,
				MovementType.AMPHIBIOUS, MovementType.FLOAT, MovementType.FLY)) {
			for (int player = OWN; player <= ENEMY; player++) {
				final CUnit unit = unit(player, movement);
				assertCell(PathingGrid.unitPlacementPathing(new Rectangle(672, 672, 32, 32), this.collision, null,
						this.game, OWN), unit);
			}
		}
	}
}
