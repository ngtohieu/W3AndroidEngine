package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** The buyer a shop picked is none for anybody while it is dead, hidden or removed. */
class NeutralBuildingBuyerTest {
	private static final int SHOP_OWNER = 1;
	private static final int BUYER = 0;
	private static final int TICKS_PER_POLL = 40;
	private static final int INTERACTION_TYPE_ANY = 4;

	private CSimulation game;
	private CUnit shop;
	private CUnit buyer;
	private CAbilityNeutralBuilding neutralBuilding;
	private int ringsRemoved;

	@BeforeEach
	void setUp() {
		this.ringsRemoved = 0;
		this.game = TestObjects.allocate(CSimulation.class);
		final CWorldCollision collision = new CWorldCollision(new Rectangle(0, 0, 4096, 4096), 64f);
		TestObjects.set(this.game, "worldCollision", collision);
		TestObjects.set(this.game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		TestObjects.set(this.game, "gameData", GameDataConstants.current());
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		final SimulationRenderComponentModel ring = proxy(SimulationRenderComponentModel.class, null);
		TestObjects.set(this.game, "simulationRenderController", proxy(SimulationRenderController.class, ring));
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			final EnumSet<?>[] alliances = new EnumSet<?>[16];
			for (int j = 0; j < alliances.length; j++) {
				alliances[j] = EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "alliances", alliances);
			TestObjects.set(player, "disabledAbilities", new HashSet<>());
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);

		this.shop = unit(1, SHOP_OWNER, 1000);
		this.neutralBuilding = new CAbilityNeutralBuilding(2, War3ID.fromString("Aneu"), War3ID.fromString("Aneu"), 450,
				INTERACTION_TYPE_ANY, true, true, false);
		this.shop.add(this.game, this.neutralBuilding);
		collision.addUnit(this.shop);
		this.buyer = unit(3, BUYER, 1200);
		collision.addUnit(this.buyer);
		tick(TICKS_PER_POLL);
		assertSame(this.buyer, this.neutralBuilding.getSelectedPlayerUnit(BUYER));
	}

	/** Answers with the given object where one is asked for and counts the calls of remove. */
	private <T> T proxy(final Class<T> type, final Object answer) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			if (method.getName().equals("remove")) {
				this.ringsRemoved++;
			}
			final Class<?> result = method.getReturnType();
			return result == boolean.class ? (Object) false : result.isInstance(answer) ? answer : null;
		}));
	}

	private static CUnit unit(final int handleId, final int owner, final float x) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "movementType", MovementType.FOOT);
		return new CUnit(handleId, owner, x, 1000, 100f, War3ID.fromString("Hpal"), 0f, 0f, 100, 0f, 0, 270, 522, 0, type);
	}

	private void tick(final int ticks) {
		for (int i = 0; i < ticks; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.neutralBuilding.onTick(this.game, this.shop);
		}
	}

	private boolean buyerControlsShop() {
		return (Boolean) TestObjects.call(new CPlayerUnitOrderExecutor(this.game, BUYER), "sharedControl",
				new Class<?>[] { CUnit.class }, this.shop);
	}

	/** The buyer is no buyer from the change on, is one again once it is undone, and is let go of at the next poll. */
	private void assertNoBuyerWhile(final String field, final Object gone, final Object back) {
		assertTrue(buyerControlsShop());
		TestObjects.set(this.buyer, field, gone);
		assertNull(this.neutralBuilding.getSelectedPlayerUnit(BUYER));
		assertNull(this.neutralBuilding.getPatron(BUYER));
		assertFalse(buyerControlsShop());

		tick(1);
		TestObjects.set(this.buyer, field, back);
		assertSame(this.buyer, this.neutralBuilding.getSelectedPlayerUnit(BUYER));
		assertTrue(buyerControlsShop());

		TestObjects.set(this.buyer, field, gone);
		tick(TICKS_PER_POLL - 2);
		assertNull(this.neutralBuilding.getSelectedPlayerUnit(BUYER));
		assertEquals(0, this.ringsRemoved, "the ring stays until the shop looks again");
		tick(1);
		assertEquals(1, this.ringsRemoved);
		TestObjects.set(this.buyer, field, back);
		assertNull(this.neutralBuilding.getSelectedPlayerUnit(BUYER), "the shop let go of it");
	}

	@Test
	void aDeadBuyerIsNone() {
		assertNoBuyerWhile("life", 0f, 100f);
	}

	@Test
	void aHiddenBuyerIsNone() {
		assertNoBuyerWhile("hidden", true, false);
	}

	@Test
	void aRemovedBuyerIsNone() {
		assertNoBuyerWhile("removedFromGame", true, false);
	}

	@Test
	void aBuyerThatWalkedAwayStaysUntilTheNextPoll() {
		TestObjects.set(this.buyer, "x", 3000f);
		tick(TICKS_PER_POLL - 1);
		assertSame(this.buyer, this.neutralBuilding.getSelectedPlayerUnit(BUYER));
		tick(1);
		assertNull(this.neutralBuilding.getSelectedPlayerUnit(BUYER));
	}

	private CUnit carrier(final int handleId, final float x) {
		final CUnit unit = unit(handleId, BUYER, x);
		final War3ID id = War3ID.fromString("AInv");
		unit.add(this.game, new CAbilityInventory(handleId + 1, id, id, true, true, true, true, 6, Collections.emptyList()));
		this.game.getWorldCollision().addUnit(unit);
		return unit;
	}

	private void pickByHand(final CUnit unit) {
		final CBehavior next = TestObjects.allocate(CBehaviorStop.class);
		TestObjects.set(this.shop, "stopBehavior", next);
		this.neutralBuilding.begin(this.game, this.shop, BUYER, OrderIds.neutralinteract, false, unit);
		assertSame(unit, this.neutralBuilding.getSelectedPlayerUnit(BUYER));
	}

	@Test
	void aUnitThatCarriesItemsReplacesOneTheShopPickedItself() {
		final CUnit carrier = carrier(5, 1100);
		tick(TICKS_PER_POLL);
		assertSame(carrier, this.neutralBuilding.getSelectedPlayerUnit(BUYER));
	}

	@Test
	void aBuyerPickedByHandStaysBesideAUnitThatCarriesItems() {
		final CUnit carrier = carrier(5, 1100);
		pickByHand(this.buyer);
		tick(5 * TICKS_PER_POLL);
		assertSame(this.buyer, this.neutralBuilding.getSelectedPlayerUnit(BUYER));

		TestObjects.set(this.buyer, "x", 3000f);
		tick(TICKS_PER_POLL);
		assertSame(carrier, this.neutralBuilding.getSelectedPlayerUnit(BUYER));

		// The next one the shop picks itself is no choice of the player any more.
		TestObjects.set(this.buyer, "x", 1200f);
		TestObjects.set(carrier, "x", 3000f);
		tick(TICKS_PER_POLL);
		assertSame(this.buyer, this.neutralBuilding.getSelectedPlayerUnit(BUYER));
		TestObjects.set(carrier, "x", 1100f);
		tick(TICKS_PER_POLL);
		assertSame(carrier, this.neutralBuilding.getSelectedPlayerUnit(BUYER));
	}

	@Test
	void aHeroWithoutAnInventoryStaysTheBuyer() {
		this.buyer.getAbilities().add(TestObjects.allocate(CAbilityHero.class));
		carrier(5, 1100);
		tick(2 * TICKS_PER_POLL);
		assertSame(this.buyer, this.neutralBuilding.getSelectedPlayerUnit(BUYER));
	}
}
