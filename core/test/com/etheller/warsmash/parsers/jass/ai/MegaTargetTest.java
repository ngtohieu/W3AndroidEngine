package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/** When an opponent is weak enough for an all-out attack on its main building, and which building that is. */
class MegaTargetTest {
	private static final int US = 1;
	private static final int FOE = 2;
	private static final int SECOND = 3;
	private static final int ALLY = 4;
	private static final int PLAYERS = GameDataConstants.current().getMaxPlayers();
	private static final int CREEPS = PLAYERS - 4;
	/** Where every opponent started. */
	private static final float FAR = 10000f;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final AIController ai = TestObjects.allocate(AIController.class);
	private final List<CUnit> units = new ArrayList<>();
	private final List<CPlayer> players = new ArrayList<>();
	private CUnit foeHall;

	@BeforeEach
	void makePlayers() {
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "gameData", GameDataConstants.current());
		for (int i = 0; i < PLAYERS; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			final EnumSet<?>[] alliances = new EnumSet<?>[PLAYERS];
			for (int j = 0; j < alliances.length; j++) {
				alliances[j] = EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "alliances", alliances);
			TestObjects.set(player, "slotState", CPlayerSlotState.PLAYING);
			TestObjects.set(player, "mapControl", CMapControl.COMPUTER);
			TestObjects.set(player, "startLocation", new float[] { i == US ? 0 : FAR, 0 });
			this.players.add(player);
		}
		((EnumSet<?>[]) TestObjects.get(this.players.get(US), "alliances"))[ALLY] = EnumSet.of(CAllianceType.PASSIVE);
		TestObjects.set(this.game, "players", this.players);
		TestObjects.set(this.ai, "simulation", this.game);
		TestObjects.set(this.ai, "player", this.players.get(US));
		TestObjects.set(this.ai, "playerIndex", US);
		TestObjects.set(this.ai, "towns", new ArrayList<AITown>());
		this.foeHall = hall(FOE, FAR);
	}

	private CUnit unit(final int player, final String typeId, final int level, final float x) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "level", level);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "unitType", type);
		TestObjects.set(unit, "typeId", War3ID.fromString(typeId));
		TestObjects.set(unit, "life", 100f);
		TestObjects.set(unit, "playerIndex", player);
		TestObjects.set(unit, "abilities", new ArrayList<CAbility>());
		TestObjects.set(unit, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(unit, "x", x);
		this.units.add(unit);
		return unit;
	}

	private void footmen(final int player, final int count) {
		for (int i = 0; i < count; i++) {
			unit(player, "hfoo", 2, 0);
		}
	}

	private void hero(final int player, final int level) {
		final CAbilityHero hero = TestObjects.allocate(CAbilityHero.class);
		TestObjects.set(hero, "heroLevel", level);
		unit(player, "Hpal", 5, 0).getAbilities().add(hero);
	}

	private CUnit building(final int player, final String typeId, final float x) {
		final CUnit building = unit(player, typeId, 0, x);
		TestObjects.set(building, "structure", true);
		return building;
	}

	private void buildings(final int player, final String... typeIds) {
		for (final String typeId : typeIds) {
			building(player, typeId, FAR);
		}
	}

	private CUnit hall(final int player, final float x) {
		final CUnit hall = building(player, "htow", x);
		hall.getClassifications().add(CUnitClassification.TOWNHALL);
		return hall;
	}

	private CUnit target() {
		return AIMapKnowledge.getMegaTarget(this.ai);
	}

	/** One Footman fewer than the number gives no target, the number does. */
	private void assertFootmenNeeded(final int number) {
		footmen(US, number - 1);
		assertNull(target());
		footmen(US, 1);
		assertSame(this.foeHall, target());
	}

	@Test
	void anArmyOfTwentyLevelsIsNeeded() {
		assertFootmenNeeded(10);
	}

	/** A map may give the creeps a script as well. */
	@Test
	void theScriptOfANeutralPlayerCountsItsOwnArmy() {
		TestObjects.set(this.ai, "player", this.players.get(CREEPS));
		TestObjects.set(this.ai, "playerIndex", CREEPS);
		assertNull(target());
		footmen(CREEPS, 30);
		assertSame(this.foeHall, target());
	}

	@Test
	void threeTowersAreStillWeakEnoughForTen() {
		buildings(FOE, "hgtw", "hctw", "owtw");
		assertFootmenNeeded(10);
	}

	@Test
	void fourTowersTakeThirteen() {
		buildings(FOE, "hgtw", "hgtw", "etrp", "uzg1");
		assertFootmenNeeded(13);
	}

	@Test
	void anUndeadHallStrikesBackAndABurrowALittle() {
		buildings(FOE, "unp1", "unp2", "otrb", "otrb");
		assertFootmenNeeded(11);
	}

	@Test
	void otherBuildingsDoNotCount() {
		buildings(FOE, "hatw", "hatw", "hatw", "uzg2", "uzg2", "uzg2", "unpl", "hbar");
		assertFootmenNeeded(10);
	}

	@Test
	void ourOwnTowersAndThoseOfAnAllyDoNotCount() {
		buildings(US, "hgtw", "hgtw", "hgtw", "hgtw");
		buildings(ALLY, "hgtw", "hgtw", "hgtw", "hgtw");
		footmen(SECOND, 10);
		hall(SECOND, FAR);
		assertFootmenNeeded(11);
	}

	@Test
	void anAncientThatWalksCountsByItsLevel() {
		unit(FOE, "etrp", 6, FAR);
		assertFootmenNeeded(10);
		unit(FOE, "etrp", 6, FAR);
		assertNull(target());
		footmen(US, 3);
		assertSame(this.foeHall, target());
	}

	@Test
	void heroesCountHalfTheirLevelAndFour() {
		hero(FOE, 12);
		footmen(FOE, 10);
		assertFootmenNeeded(31);
	}

	@Test
	void aSecondHeroCountsLikeTheFirst() {
		hero(FOE, 1);
		hero(FOE, 1);
		footmen(FOE, 10);
		assertFootmenNeeded(29);
	}

	@Test
	void workersAndCreepsDoNotCount() {
		for (int i = 0; i < 20; i++) {
			unit(FOE, "hpea", 1, FAR).getClassifications().add(CUnitClassification.PEON);
		}
		footmen(CREEPS, 50);
		assertFootmenNeeded(10);
	}

	@Test
	void allEnemiesTogetherHaveToBeWeakerThanWe() {
		footmen(SECOND, 10);
		assertFootmenNeeded(11);
	}

	@Test
	void towersOfAnotherEnemyCountAmongAll() {
		footmen(SECOND, 9);
		buildings(SECOND, "hgtw");
		assertFootmenNeeded(11);
	}

	@Test
	void anAllyMakesUpForTheOtherEnemies() {
		footmen(SECOND, 15);
		footmen(US, 10);
		footmen(ALLY, 5);
		assertNull(target());
		footmen(ALLY, 1);
		assertSame(this.foeHall, target());
	}

	@Test
	void anAllyDoesNotStandInForOurOwnArmy() {
		footmen(ALLY, 50);
		footmen(US, 9);
		assertNull(target(), "too few of our own");
		footmen(US, 1);
		footmen(FOE, 5);
		assertNull(target(), "the enemy is not below half of ours");
		footmen(US, 1);
		assertSame(this.foeHall, target());
	}

	@Test
	void theFirstWeakEnemyWithAMainBuildingIsTaken() {
		final CUnit secondHall = hall(SECOND, 500);
		footmen(US, 20);
		assertSame(this.foeHall, target(), "the lower number, though farther off");
		footmen(FOE, 10);
		assertSame(secondHall, target(), "the first is too strong");
		this.units.removeIf((unit) -> (unit.getPlayerIndex() == FOE) && !unit.isBuilding());
		TestObjects.set(this.foeHall, "life", 0f);
		buildings(FOE, "hbar");
		assertSame(secondHall, target(), "the first has no main building");
		TestObjects.set(secondHall, "life", 0f);
		assertNull(target());
	}

	@Test
	void theHallWhereTheEnemyStartedIsTheMainOne() {
		this.units.remove(this.foeHall);
		building(FOE, "hbar", 100);
		hall(FOE, 3000);
		this.units.add(this.foeHall);
		footmen(US, 10);
		assertSame(this.foeHall, target());
	}

	@Test
	void aHauntedMineStandsInForAnUndeadHall() {
		footmen(US, 10);
		final CUnit mine = building(FOE, "ugol", FAR);
		mine.getAbilities().add(TestObjects.allocate(CAbilityBlightedGoldMine.class));
		assertSame(this.foeHall, target());
		TestObjects.set(this.foeHall, "life", 0f);
		assertSame(mine, target());
	}

	@Test
	void anEnemyThatHasLeftIsNone() {
		hall(SECOND, FAR);
		TestObjects.set(this.players.get(FOE), "slotState", CPlayerSlotState.EMPTY);
		TestObjects.set(this.players.get(SECOND), "slotState", CPlayerSlotState.EMPTY);
		footmen(US, 10);
		assertNull(target());
	}
}
