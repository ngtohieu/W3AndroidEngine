package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.AutocastType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** The searches for helpers and targets find what they always did and ask little about the units that cannot be it. */
class SearchCheapTestsFirstTest {
	private static final int PLAYERS = 6;
	private static final float SIZE = 2048;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final List<TestUnit> units = new ArrayList<>();
	private final CUnitType type = TestObjects.allocate(CUnitType.class);
	private final CPlayer[] players = new CPlayer[PLAYERS];

	private final class TestUnit extends CUnit {
		private int asked;

		TestUnit(final int owner, final float x, final float y) {
			super(SearchCheapTestsFirstTest.this.units.size() + 1, owner, x, y, 100, War3ID.fromString("hfoo"), 0, 0, 100,
					0, 0, 0, 0, 0, SearchCheapTestsFirstTest.this.type);
		}

		@Override
		public boolean isDead() {
			this.asked++;
			return super.isDead();
		}

		@Override
		public boolean isAutoTargetable() {
			this.asked++;
			return super.isAutoTargetable();
		}
	}

	SearchCheapTestsFirstTest() {
		TestObjects.set(this.type, "collisionSize", 16f);
		TestObjects.set(this.type, "movementType", MovementType.FOOT);
		TestObjects.set(this.type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(this.type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(this.type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(this.type, "attacks", Collections.emptyList());
		TestObjects.set(this.game, "gameData",
				new GameDataConstants(1, null, PLAYERS, null, false, false, false, 0, false, false));
		TestObjects.set(this.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, SIZE, SIZE), 64f));
		for (int i = 0; i < PLAYERS; i++) {
			this.players[i] = TestObjects.allocate(CPlayer.class);
		}
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(this.players)));
		ally((from, to) -> (from % 2) == (to % 2) ? EnumSet.allOf(CAllianceType.class)
				: EnumSet.noneOf(CAllianceType.class));
	}

	private interface Alliances {
		EnumSet<CAllianceType> of(int from, int to);
	}

	private void ally(final Alliances of) {
		for (int i = 0; i < PLAYERS; i++) {
			final EnumSet<?>[] alliances = new EnumSet<?>[PLAYERS];
			for (int j = 0; j < PLAYERS; j++) {
				alliances[j] = of.of(i, j);
			}
			TestObjects.set(this.players[i], "alliances", alliances);
		}
	}

	private TestUnit unit(final int owner, final float x, final float y) {
		final TestUnit unit = new TestUnit(owner, x, y);
		this.units.add(unit);
		this.game.getWorldCollision().addUnit(unit);
		unit.asked = 0;
		return unit;
	}

	/** The helpers in the order of the plain walk over every unit. */
	private List<CUnit> allHelpers(final CUnit self, final float radius) {
		final List<CUnit> helpers = new ArrayList<>();
		final CPlayer owner = this.players[self.getPlayerIndex()];
		this.game.getWorldCollision().enumUnitsInRect(
				new Rectangle(self.getX() - radius, self.getY() - radius, radius * 2, radius * 2), (unit) -> {
					final int other = unit.getPlayerIndex();
					if ((unit != self) && !unit.isDead()
							&& ((other == self.getPlayerIndex()) || (owner.hasAlliance(other, CAllianceType.HELP_REQUEST)
									&& this.players[other].hasAlliance(self.getPlayerIndex(), CAllianceType.HELP_RESPONSE)))
							&& ((unit.distance(self.getX(), self.getY()) - 16f) <= radius)) {
						helpers.add(unit);
					}
					return false;
				});
		return helpers;
	}

	@Test
	void theHelpersAreTheSameInTheSameOrderWhoeverAnswersWhom() {
		final Random random = new Random(4);
		for (int i = 0; i < 500; i++) {
			unit(random.nextInt(PLAYERS), random.nextInt(20) * 100, random.nextInt(20) * 100);
		}
		for (int i = 0; i < 20; i++) {
			TestObjects.set(this.units.get(random.nextInt(this.units.size())), "life", 0f);
		}
		int found = 0;
		for (int round = 0; round < 10; round++) {
			ally((from, to) -> {
				final EnumSet<CAllianceType> alliance = EnumSet.noneOf(CAllianceType.class);
				if (random.nextBoolean()) {
					alliance.add(CAllianceType.HELP_REQUEST);
				}
				if (random.nextBoolean()) {
					alliance.add(CAllianceType.HELP_RESPONSE);
				}
				return alliance;
			});
			for (int i = 0; i < 50; i++) {
				final CUnit self = this.units.get(random.nextInt(this.units.size()));
				final List<CUnit> helpers = CUnitAggro.helpersInRange(self, this.game, 400f);
				assertEquals(allHelpers(self, 400f), helpers);
				found += helpers.size();
			}
		}
		assertTrue(found > 1000);
	}

	@Test
	void theCrowdOfEnemiesIsNotAskedForHelp() {
		final TestUnit victim = unit(0, 1000, 1000);
		final TestUnit friend = unit(2, 1100, 1000);
		final Random random = new Random(9);
		for (int i = 0; i < 1000; i++) {
			unit(1, 700 + (random.nextFloat() * 600), 700 + (random.nextFloat() * 600));
		}
		assertEquals(List.of(friend), CUnitAggro.helpersInRange(victim, this.game, 500f));
		assertTrue(askedOf(1) < 100, askedOf(1) + " enemies asked");
	}

	private int askedOf(final int owner) {
		return this.units.stream().filter((unit) -> unit.getPlayerIndex() == owner).mapToInt((unit) -> unit.asked).sum();
	}

	@Test
	void theSearchForAnAttackTargetAsksNothingAboutAFriend() {
		final TestUnit self = unit(0, 1000, 1000);
		final TestUnit friend = unit(2, 1100, 1000);
		final CUnitAcquisition.AutoAttackTargetFinderEnum finder = new CUnitAcquisition.AutoAttackTargetFinderEnum();
		assertFalse(finder.reset(this.game, self, false, null, false).call(friend));
		assertEquals(0, friend.asked);
	}

	@Test
	void anAutocastOnAttackersAsksNothingAboutAnIdleUnit() {
		final TestUnit self = unit(0, 1000, 1000);
		final TestUnit idle = unit(1, 1100, 1000);
		final CUnitAcquisition.AutocastTargetFinderEnum finder = new CUnitAcquisition.AutocastTargetFinderEnum();
		for (final AutocastType autocast : new AutocastType[] { AutocastType.ATTACKINGALLY,
				AutocastType.ATTACKINGENEMY }) {
			final CAutocastAbility ability = (CAutocastAbility) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { CAutocastAbility.class }, (proxy, method, args) -> {
						if ("getBaseOrderId".equals(method.getName())) {
							return OrderIds.replenishon;
						}
						assertEquals("getAutocastType", method.getName());
						return autocast;
					});
			assertFalse(finder.reset(this.game, self, ability, false).call(idle));
			assertSame(null, finder.currentUnitTarget);
		}
		assertEquals(0, idle.asked);
	}
}
