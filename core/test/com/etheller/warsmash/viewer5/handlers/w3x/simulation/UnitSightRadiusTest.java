package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.LongMap;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericDoNothing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** How far units see: those of a computer player, alone and while their vision is shared, and with a sight item. */
class UnitSightRadiusTest {
	private static final int TILES = 32;
	private static final int AT = 16;
	private static final int HUMAN = 0;
	private static final int COMPUTER = 1;
	private static final int OTHER_COMPUTER = 2;
	private static final int PLAYERS = 7;

	private final List<CPlayer> players = new ArrayList<>();
	private final List<CUnit> units = new ArrayList<>();
	private CSimulation game;

	@BeforeEach
	void setUp() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = TILES * 4;
		wpm.getSize()[1] = TILES * 4;
		wpm.setPathing(new short[TILES * TILES * 16]);
		final PathingGrid grid = new PathingGrid(wpm, new float[] { 0, 0 });
		for (int i = 0; i < PLAYERS; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			final EnumSet<?>[] alliances = new EnumSet<?>[PLAYERS];
			for (int j = 0; j < PLAYERS; j++) {
				alliances[j] = EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "id", i);
			TestObjects.set(player, "alliances", alliances);
			TestObjects.set(player, "fogOfWar", new CPlayerFogOfWar(grid));
			TestObjects.set(player, "fogModifiers", new ArrayList<>());
			TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
			TestObjects.set(player, "fogModifiersAfterUnits", new ArrayList<>());
			TestObjects.set(player, "stateNotifier", new CPlayerStateListener.CPlayerStateNotifier());
			TestObjects.set(player, "mapControl", i == HUMAN ? CMapControl.USER : CMapControl.COMPUTER);
			this.players.add(player);
		}
		final CSightTest map = new CSightTest();
		map.flat();
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "players", this.players);
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "newUnits", new ArrayList<>());
		TestObjects.set(this.game, "pathingGrid", grid);
		TestObjects.set(this.game, "terrainData", map.terrain());
		TestObjects.set(this.game, "sharedVisions", new LongMap<>());
		TestObjects.set(this.game, "fogEnabled", true);
		TestObjects.set(this.game, "fogMaskEnabled", true);
		TestObjects.set(this.game, "daytime", true);
	}

	private CUnit unit(final int owner, final int sight, final float acquisitionRange, final boolean building) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "sightRadiusDay", sight);
		TestObjects.set(type, "defaultAcquisitionRange", acquisitionRange);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		TestObjects.set(type, "building", building);
		TestObjects.set(type, "attacks", Collections.emptyList());
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "handleId", 100 + this.units.size());
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "visibility", new CUnitVisibilityState());
		TestObjects.set(unit, "placement", new CUnitPlacementState());
		TestObjects.set(unit, "movement", new CUnitMovementState());
		TestObjects.set(unit, "playerIndex", owner);
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "x", (AT * 128f) + 64);
		TestObjects.set(unit, "y", (AT * 128f) + 64);
		unit.initSightCap(this.game);
		this.units.add(unit);
		return unit;
	}

	/** The cells the player sees to the right of the unit's own after the next fog update, -1 when not even that. */
	private int cellsSeenBy(final int player) {
		this.game.updateFogOfWar();
		final byte[] states = this.players.get(player).getFogOfWar().getFogOfWarBuffer().array();
		int cells = -1;
		while (states[(AT * (TILES + 1)) + AT + cells + 1] == 0) {
			cells++;
		}
		return cells;
	}

	@Test
	void aComputersUnitSeesAsFarAsItAcquires() {
		unit(COMPUTER, 1400, 500, false);
		assertEquals(4, cellsSeenBy(COMPUTER));
		assertEquals(-1, cellsSeenBy(HUMAN));
	}

	@Test
	void aHumansUnitAndOneThatAcquiresNothingSeeInFull() {
		unit(HUMAN, 1400, 500, false);
		assertEquals(11, cellsSeenBy(HUMAN));
		unit(COMPUTER, 900, 0, true);
		assertEquals(7, cellsSeenBy(COMPUTER));
	}

	@Test
	void visionSharedWithAHumanLiftsTheLimitForTheOwnerToo() {
		unit(COMPUTER, 1400, 500, false);
		final CPlayer computer = this.players.get(COMPUTER);
		assertEquals(4, cellsSeenBy(COMPUTER));

		computer.setAlliance(HUMAN, CAllianceType.SHARED_VISION, true);
		assertEquals(11, cellsSeenBy(COMPUTER));
		assertEquals(11, cellsSeenBy(HUMAN));
		// A unit made while it is shared.
		assertFalse(unit(COMPUTER, 1400, 500, false).visibility.sightCapped);

		computer.setAlliance(HUMAN, CAllianceType.SHARED_VISION, false);
		assertEquals(4, cellsSeenBy(COMPUTER));
		computer.setAlliance(HUMAN, CAllianceType.SHARED_VISION_FORCED, true);
		assertEquals(11, cellsSeenBy(COMPUTER));
	}

	@Test
	void visionSharedAmongComputersKeepsTheLimitForBoth() {
		unit(COMPUTER, 1400, 500, false);
		this.players.get(COMPUTER).setAlliance(OTHER_COMPUTER, CAllianceType.SHARED_VISION, true);
		assertEquals(4, cellsSeenBy(COMPUTER));
		assertEquals(4, cellsSeenBy(OTHER_COMPUTER));
		// What a human gives the computer has no part in it.
		this.players.get(HUMAN).setAlliance(COMPUTER, CAllianceType.SHARED_VISION, true);
		assertEquals(4, cellsSeenBy(COMPUTER));
	}

	@Test
	void aUnitSharedWithAHumanAloneIsNotLimited() {
		final CUnit shared = unit(COMPUTER, 1400, 500, false);
		final CUnit other = unit(COMPUTER, 1400, 500, false);
		this.game.setUnitSharedVision(shared, this.players.get(HUMAN), true);
		assertEquals(11, cellsSeenBy(COMPUTER));
		assertEquals(11, cellsSeenBy(HUMAN));
		assertTrue(other.visibility.sightCapped);
		this.game.setUnitSharedVision(shared, this.players.get(HUMAN), false);
		assertEquals(4, cellsSeenBy(COMPUTER));

		this.game.setUnitSharedVision(shared, this.players.get(OTHER_COMPUTER), true);
		assertEquals(4, cellsSeenBy(COMPUTER));
		assertEquals(4, cellsSeenBy(OTHER_COMPUTER));
	}

	@Test
	void aNewControllerAloneChangesNothing() {
		unit(COMPUTER, 1400, 500, false);
		assertEquals(4, cellsSeenBy(COMPUTER));
		TestObjects.set(this.players.get(COMPUTER), "mapControl", CMapControl.USER);
		assertEquals(4, cellsSeenBy(COMPUTER));
	}

	@Test
	void anOlderSavesLimitsAreWorkedOutAgain() {
		final CUnit unit = unit(COMPUTER, 900, 500, true);
		unit.visibility.sightCapped = false;
		this.players.get(COMPUTER).initAddedFields(Collections.singleton("visionSharingChanged"));
		assertEquals(4, cellsSeenBy(COMPUTER));
	}

	private static DataTable sightItemData() throws IOException {
		final DataTable abilities = new DataTable(StringBundle.EMPTY);
		abilities.readTXT(new ByteArrayInputStream(("[AIsi]\ncode=AIsi\nlevels=2\ntargs1=_\ntargs2=_\n"
				+ "DataA1=500\nDataA2=800\n").getBytes(StandardCharsets.UTF_8)), true);
		return abilities;
	}

	private static CAbility sightItem() throws IOException {
		return new CAbilityData(sightItemData(), 1, Collections.emptyList()).createAbility(War3ID.fromString("AIsi"), 50);
	}

	// The original's radius glides to its new value, here as at dusk, dawn and with upgrades. How long that takes is
	// not measured, so the engine changes the radius at once.
	@Test
	void aSightItemAddsToTheRadiusByDayAndByNight() throws IOException {
		final CUnit unit = unit(HUMAN, 1400, 500, false);
		TestObjects.set(unit.getUnitType(), "sightRadiusNight", 800);
		final CAbility item = sightItem();
		assertEquals(11, cellsSeenBy(HUMAN));
		item.onAdd(this.game, unit);
		assertEquals(1900, unit.getCurrentSightRadius(this.game), 0f);
		assertEquals(15, cellsSeenBy(HUMAN));
		TestObjects.set(this.game, "daytime", false);
		assertEquals(1300, unit.getCurrentSightRadius(this.game), 0f);
		assertEquals(10, cellsSeenBy(HUMAN));

		// Two of them add up.
		final CAbility second = sightItem();
		second.onAdd(this.game, unit);
		assertEquals(1800, unit.getCurrentSightRadius(this.game), 0f);
		second.onRemove(this.game, unit);
		item.onRemove(this.game, unit);
		assertEquals(800, unit.getCurrentSightRadius(this.game), 0f);
		TestObjects.set(this.game, "daytime", true);
		assertEquals(1400, unit.getCurrentSightRadius(this.game), 0f);
	}

	@SuppressWarnings("unchecked")
	private static List<CAbility> heldAbilities(final CAbilityInventory inventory) {
		return ((List<CAbility>[]) TestObjects.get(inventory, "itemsHeldAbilities"))[2];
	}

	private static CAbilityInventory inventoryWith(final CAbility item) {
		final War3ID code = War3ID.fromString("AInv");
		final CAbilityInventory inventory = new CAbilityInventory(60, code, code, true, true, true, false, 6,
				Collections.emptyList());
		heldAbilities(inventory).add(item);
		return inventory;
	}

	@Test
	void anOlderSavesSightItemWorksAfterLoading() throws IOException {
		final War3ID alias = War3ID.fromString("AIsi");
		TestObjects.set(this.game, "abilityData", new CAbilityData(sightItemData(), 1, Collections.emptyList()));
		final CUnit unit = unit(HUMAN, 1400, 500, false);
		final CAbilityGenericDoNothing saved = new CAbilityGenericDoNothing(alias, alias, 50);
		saved.setPermanent(true);
		final CAbilityGenericDoNothing other = new CAbilityGenericDoNothing(War3ID.fromString("Axxx"),
				War3ID.fromString("Axxx"), 51);
		final CAbilityInventory inventory = inventoryWith(saved);
		TestObjects.set(unit, "abilities", new ArrayList<>(Arrays.asList(inventory, saved, other)));
		TestObjects.set(unit, "disabledAbilities", new ArrayList<>());
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<>(Collections.singletonMap(50, saved)));

		this.game.giveSightBonusesEffect(this.units);
		assertEquals(1900, unit.getCurrentSightRadius(this.game), 0f);
		final CAbility now = unit.getAbilities().get(1);
		assertTrue(now.isPermanent());
		assertEquals(50, now.getHandleId());
		assertSame(now, heldAbilities(inventory).get(0));
		assertSame(now, this.game.getAbility(50));
		assertSame(other, unit.getAbilities().get(2));

		// Loaded once more, and taken away again.
		this.game.giveSightBonusesEffect(this.units);
		assertEquals(1900, unit.getCurrentSightRadius(this.game), 0f);
		now.onRemove(this.game, unit);
		assertEquals(1400, unit.getCurrentSightRadius(this.game), 0f);
	}

	@Test
	void anOlderSavesDisabledSightItemWaitsUntilItIsEnabled() throws IOException {
		final War3ID alias = War3ID.fromString("AIsi");
		TestObjects.set(this.game, "abilityData", new CAbilityData(sightItemData(), 1, Collections.emptyList()));
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<>());
		final CUnit unit = unit(HUMAN, 1400, 500, false);
		final CAbilityGenericDoNothing saved = new CAbilityGenericDoNothing(alias, alias, 50);
		saved.setDisabled(true, CAbilityDisableType.PLAYER);
		TestObjects.set(unit, "abilities", new ArrayList<>(Collections.singletonList(saved)));
		final List<CAbility> disabled = new ArrayList<>(Collections.singletonList(saved));
		TestObjects.set(unit, "disabledAbilities", disabled);

		this.game.giveSightBonusesEffect(this.units);
		assertEquals(1400, unit.getCurrentSightRadius(this.game), 0f);
		assertTrue(unit.getAbilities().get(0).isDisabled());
		assertSame(unit.getAbilities().get(0), disabled.get(0));
	}

	@Test
	void aSightItemsNewLevelCountsAtOnce() throws IOException {
		final CUnit unit = unit(HUMAN, 1400, 500, false);
		final CAbility item = sightItem();
		item.onAdd(this.game, unit);
		((CAbilitySpell) item).populate(sightItemData().get("AIsi"), 2);
		assertEquals(2200, unit.getCurrentSightRadius(this.game), 0f);
		item.onRemove(this.game, unit);
		assertEquals(1400, unit.getCurrentSightRadius(this.game), 0f);
	}

	@Test
	void aSightItemDoesNotLiftTheLimit() throws IOException {
		final CUnit unit = unit(COMPUTER, 1400, 500, false);
		sightItem().onAdd(this.game, unit);
		assertEquals(4, cellsSeenBy(COMPUTER));
	}
}
