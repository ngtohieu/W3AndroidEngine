package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainCorner;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CTerrainData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CRectFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CTimedCircleFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

/** Of two script fog modifiers over the same ground the one made first decides, whoever they belong to. */
class FogModifierOrderTest {
	private static final int CELL = 5;
	private static final Rectangle AREA = new Rectangle(256, 256, 1024, 1024);

	private CSimulation game;
	private PathingGrid grid;
	private CPlayer owner;
	private CPlayer ally;

	@BeforeEach
	void twoPlayersOfWhomTheSecondSharesHisVision() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = 64;
		wpm.getSize()[1] = 64;
		wpm.setPathing(new short[64 * 64]);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		this.owner = player(0, EnumSet.noneOf(CAllianceType.class));
		this.ally = player(1, EnumSet.of(CAllianceType.SHARED_VISION));
		this.game = TestObjects.allocate(CSimulation.class);
		final GameDataConstants data = TestObjects.allocate(GameDataConstants.class);
		TestObjects.set(data, "maxPlayers", 2);
		TestObjects.set(this.game, "gameData", data);
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(this.owner, this.ally)));
		TestObjects.set(this.game, "units", new ArrayList<>());
		TestObjects.set(this.game, "newUnits", new ArrayList<>());
	}

	@SuppressWarnings("unchecked")
	private CPlayer player(final int index, final EnumSet<CAllianceType> toOther) {
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "id", index);
		final EnumSet<CAllianceType>[] alliances = new EnumSet[2];
		alliances[index] = EnumSet.noneOf(CAllianceType.class);
		alliances[1 - index] = toOther;
		TestObjects.set(player, "alliances", alliances);
		TestObjects.set(player, "fogModifiers", new ArrayList<>());
		TestObjects.set(player, "fogModifiersAfterUnits", new ArrayList<>());
		TestObjects.set(player, "fogOfWar", new CPlayerFogOfWar(this.grid));
		return player;
	}

	private CFogModifier add(final CPlayer player, final CFogState state, final boolean shared,
			final boolean afterUnits) {
		final CFogModifier modifier = new CRectFogModifier(state, AREA);
		modifier.setSharedVision(shared);
		modifier.setScripted();
		player.addFogModifer(this.game, modifier, afterUnits);
		return modifier;
	}

	private CFogState seenBy(final CPlayer player) {
		final byte cell = player.getFogOfWar().getFogOfWarBuffer()
				.get((CELL * player.getFogOfWar().getWidth()) + CELL);
		return CFogState.getByMask(cell);
	}

	@Test
	void theEarlierOfOnesOwnModifiersDecides() {
		for (final boolean afterUnits : new boolean[] { false, true }) {
			final CFogModifier visible = add(this.owner, CFogState.VISIBLE, false, afterUnits);
			final CFogModifier masked = add(this.owner, CFogState.MASKED, false, afterUnits);
			this.game.updateFogOfWar();
			assertEquals(CFogState.VISIBLE, seenBy(this.owner));
			this.owner.removeFogModifer(this.game, visible);
			this.owner.addFogModifer(this.game, visible, afterUnits);
			this.game.updateFogOfWar();
			assertEquals(CFogState.MASKED, seenBy(this.owner));
			this.owner.removeFogModifer(this.game, visible);
			this.owner.removeFogModifer(this.game, masked);
		}
	}

	@Test
	void anEarlierModifierWinsOverAnAllysLaterOne() {
		for (final boolean afterUnits : new boolean[] { false, true }) {
			final CFogModifier own = add(this.owner, CFogState.VISIBLE, false, afterUnits);
			final CFogModifier allied = add(this.ally, CFogState.MASKED, true, afterUnits);
			this.game.updateFogOfWar();
			assertEquals(CFogState.VISIBLE, seenBy(this.owner));
			this.owner.removeFogModifer(this.game, own);
			this.owner.addFogModifer(this.game, own, afterUnits);
			this.game.updateFogOfWar();
			assertEquals(CFogState.MASKED, seenBy(this.owner));
			assertEquals(CFogState.MASKED, seenBy(this.ally));
			this.owner.removeFogModifer(this.game, own);
			this.ally.removeFogModifer(this.game, allied);
		}
	}

	/** The sight of a unit that is taken out of the game stays until the next fog update. */
	@Test
	void aRemovedUnitsSightStaysUntilTheNextUpdate() {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "movementType", MovementType.FLY);
		TestObjects.set(type, "sightRadiusDay", 800);
		final CUnit viewer = new CUnit(7, 0, 700f, 700f, 100f, War3ID.fromString("hgry"), 0f, 0f, 100, 0f, 0, 0, 522,
				0, type);
		TestObjects.set(TestObjects.get(viewer, "visibility"), "ultravisionSources", 1);
		final CTerrainData flat = TestObjects.allocate(CTerrainData.class);
		TestObjects.set(flat, "columns", 1);
		TestObjects.set(flat, "rows", 1);
		TestObjects.set(flat, "corners", new CTerrainCorner[][] { { TestObjects.allocate(CTerrainCorner.class) } });
		TestObjects.set(this.game, "terrainData", flat);
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 2048, 2048), 64f));
		TestObjects.set(this.game, "removedUnits", new ArrayList<>());
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "units", new ArrayList<>(List.of(viewer)));
		this.game.getWorldCollision().addUnit(viewer);
		this.game.updateFogOfWar();
		assertEquals(CFogState.VISIBLE, seenBy(this.owner));
		this.game.removeUnit(viewer);
		assertTrue(viewer.isHidden());
		assertEquals(CFogState.VISIBLE, seenBy(this.owner));
		this.game.updateFogOfWar();
		assertEquals(CFogState.FOGGED, seenBy(this.owner));
	}

	@Test
	void oneWhoseTimeIsOverLeavesTheOthersTheirTurn() {
		this.owner.addFogModifer(this.game, new CTimedCircleFogModifier(CFogState.VISIBLE, 128, 64, 64, 0), false);
		this.owner.addFogModifer(this.game, new CTimedCircleFogModifier(CFogState.VISIBLE, 128, 64, 64, 0), false);
		add(this.owner, CFogState.VISIBLE, false, false);
		TestObjects.set(this.game, "gameTurnTick", 5);
		this.game.updateFogOfWar();
		assertEquals(1, ((List<?>) TestObjects.get(this.owner, "fogModifiers")).size());
		assertEquals(CFogState.VISIBLE, seenBy(this.owner));
	}
}
