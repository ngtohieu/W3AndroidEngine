package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.parsers.jass.JassAIEnvironment;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.GameDataConstants;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWorldCollision;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.SellStockState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** A computer player's way to a zeppelin: the attack group walks to a laboratory, a hero buys there. */
class ZeppelinPurchaseTest {
	private static final int US = 1;
	private static final int NEUTRAL = GameDataConstants.current().getMaxPlayers() - 1;
	private static final War3ID ZEPPELIN = War3ID.fromString("nzep");
	private static final float HOME = 1616f;
	private static final int CELLS = 400;

	/** A shop that remembers what it was told to sell. */
	private static final class Shop extends CUnit {
		private final List<Integer> sold = new ArrayList<>();

		Shop(final int handleId, final String typeId, final float x, final CUnitType type) {
			super(handleId, NEUTRAL, x, HOME, 100f, War3ID.fromString(typeId), 0f, 0f, 100, 0f, 0, 270, 522, 0, type);
		}

		@Override
		public void order(final CSimulation game, final COrder order, final boolean queue) {
			this.sold.add(order.getOrderId());
		}
	}

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private AIController ai;
	private final List<CUnit> units = new ArrayList<>();
	private final Map<CUnit, CAbilityNeutralBuilding> reaches = new HashMap<>();
	private final CUnitType zeppelinType = type();
	private CWorldCollision collision;
	private PathingGrid grid;
	private CPlayer us;

	@BeforeEach
	void makeMap() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = CELLS;
		wpm.getSize()[1] = 100;
		wpm.setPathing(new short[CELLS * 100]);
		this.grid = new PathingGrid(wpm, new float[] { 0, 0 });
		this.collision = new CWorldCollision(new Rectangle(0, 0, CELLS * 32, 3200), 64f);
		TestObjects.set(this.game, "pathingGrid", this.grid);
		TestObjects.set(this.game, "worldCollision", this.collision);
		TestObjects.set(this.game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		TestObjects.set(this.game, "gameData", GameDataConstants.current());
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "newUnits", new ArrayList<CUnit>());
		final CUnitData unitData = TestObjects.allocate(CUnitData.class);
		final Map<War3ID, CUnitType> types = new HashMap<>();
		types.put(ZEPPELIN, this.zeppelinType);
		TestObjects.set(this.zeppelinType, "goldCost", 240);
		TestObjects.set(this.zeppelinType, "requirements", new ArrayList<>());
		TestObjects.set(unitData, "unitIdToUnitType", types);
		TestObjects.set(this.game, "unitData", unitData);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < GameDataConstants.current().getMaxPlayers(); i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			final EnumSet<?>[] alliances = new EnumSet<?>[GameDataConstants.current().getMaxPlayers()];
			for (int j = 0; j < alliances.length; j++) {
				alliances[j] = EnumSet.noneOf(CAllianceType.class);
			}
			TestObjects.set(player, "alliances", alliances);
			TestObjects.set(player, "disabledAbilities", new HashSet<>());
			TestObjects.set(player, "rawcodeToTechtreeMaxAllowed", new HashMap<>());
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);
		this.us = players.get(US);
		TestObjects.set(this.us, "gold", 1000);
		this.ai = new AIController(this.game, null, US);
		this.ai.attackCaptain.setHome(HOME, HOME);
		final JassAIEnvironment script = TestObjects.allocate(JassAIEnvironment.class);
		TestObjects.set(script, "controller", this.ai);
		TestObjects.set(this.us, "aiScript", script);
	}

	private static CUnitType type() {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "movementType", MovementType.FOOT);
		return type;
	}

	private Shop shop(final String typeId, final float away, final int stock) {
		final Shop shop = new Shop(100 + this.units.size(), typeId, HOME + away, type());
		final CAbilityNeutralBuilding reach = new CAbilityNeutralBuilding(200 + this.units.size(),
				War3ID.fromString("Aneu"), War3ID.fromString("Aneu"), 450, 4, true, false, false);
		shop.add(this.game, reach);
		final CAbilitySellUnits seller = new CAbilitySellUnits(300 + this.units.size(),
				stock < 0 ? new ArrayList<>() : List.of(ZEPPELIN));
		final SellStockState state = new SellStockState(1, 1000, 1);
		state.setStock(stock, 1);
		final Map<War3ID, SellStockState> states = new HashMap<>();
		states.put(ZEPPELIN, state);
		TestObjects.set(seller, "unitToSellState", states);
		shop.getAbilities().add(seller);
		this.reaches.put(shop, reach);
		this.collision.addUnit(shop);
		this.units.add(shop);
		return shop;
	}

	private CUnit ours(final String typeId, final float away) {
		final CUnit unit = new CUnit(100 + this.units.size(), US, HOME + away, HOME, 100f, War3ID.fromString(typeId), 0f,
				0f, 100, 0f, 0, 270, 522, 0, type());
		this.collision.addUnit(unit);
		this.units.add(unit);
		return unit;
	}

	private CUnit hero(final float away) {
		final CUnit hero = ours("Hpal", away);
		hero.getAbilities().add(TestObjects.allocate(CAbilityHero.class));
		return hero;
	}

	/** The shop looks who is near it. */
	private void look(final Shop shop) {
		TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 40);
		this.reaches.get(shop).onTick(this.game, shop);
	}

	@Test
	void theGroupIsSentToTheLaboratoryNearestToWalkTo() {
		shop("ngad", 6000, 1);
		final Shop near = shop("ngad", 3000, 1);
		shop("ngme", 1000, 1);
		this.ai.purchaseZeppelin();
		assertSame(near, this.ai.attackCaptain.getGoalUnit());
		assertEquals(List.of(), near.sold);
		shop("ngad", 2000, 1);
		this.ai.attackCaptain.clearGoal();
		this.ai.purchaseZeppelin();
		assertSame(near, this.ai.attackCaptain.getGoalUnit(), "the one found first is kept");
	}

	@Test
	void theScriptsNativeSendsTheGroup() {
		final Shop shop = shop("ngad", 3000, 1);
		final JassProgram program = new JassProgram();
		program.getGlobalScope().registerHandleType("unit");
		final AIController own = new JassAIEnvironment(program, null, null, null, this.game, US, null).getController();
		own.attackCaptain.setHome(HOME, HOME);
		program.getJassNativeManager().getUndeclaredNative("PurchaseZeppelin").call(List.of(),
				program.getGlobalScope(), null);
		assertSame(shop, own.attackCaptain.getGoalUnit());
	}

	@Test
	void withoutALaboratoryItCanWalkToTheGroupStays() {
		this.ai.purchaseZeppelin();
		assertFalse(this.ai.attackCaptain.hasGoal());
		shop("ngad", 3000, 1);
		final int wall = this.grid.getCellX(HOME + 1500);
		for (int y = 0; y < 100; y++) {
			for (int x = wall; x < (wall + 3); x++) {
				this.grid.setCellPathing(x, y, PathingFlags.UNWALKABLE);
			}
		}
		this.ai.walking = null;
		this.ai.purchaseZeppelin();
		assertFalse(this.ai.attackCaptain.hasGoal());
	}

	@Test
	void aLaboratoryThatSellsNoZeppelinsIsNotGoneTo() {
		shop("ngad", 3000, -1);
		this.ai.purchaseZeppelin();
		assertFalse(this.ai.attackCaptain.hasGoal());
	}

	@Test
	void aHeroThatComesUpBuysOne() {
		final Shop shop = shop("ngad", 3000, 1);
		this.ai.purchaseZeppelin();
		look(shop);
		assertEquals(List.of(), shop.sold);
		hero(3200);
		look(shop);
		assertEquals(List.of(ZEPPELIN.getValue()), shop.sold);
		look(shop);
		assertEquals(1, shop.sold.size(), "once for each time it comes");
	}

	@Test
	void aGroupWithoutAHeroBuysNothing() {
		final Shop shop = shop("ngad", 3000, 1);
		this.ai.purchaseZeppelin();
		ours("hfoo", 3200);
		look(shop);
		assertSame(this.units.get(1), this.reaches.get(shop).getPatron(US));
		assertEquals(List.of(), shop.sold);
	}

	@Test
	void theHeroOfAPlayerWithoutAScriptBuysNothing() {
		TestObjects.set(this.us, "aiScript", null);
		final Shop shop = shop("ngad", 3000, 1);
		hero(3200);
		look(shop);
		assertEquals(List.of(), shop.sold);
	}

	@Test
	void anIllusionOfAHeroBuysNothing() {
		final Shop shop = shop("ngad", 3000, 1);
		this.ai.purchaseZeppelin();
		TestObjects.set(TestObjects.get(hero(3200), "illusionState"), "illusion", true);
		look(shop);
		assertEquals(List.of(), shop.sold);
	}

	@Test
	void threeZeppelinsAreEnough() {
		final Shop shop = shop("ngad", 3000, 1);
		this.ai.purchaseZeppelin();
		ours("nzep", -500);
		ours("nzep", -500);
		final CUnit third = ours("nzep", -500);
		hero(3200);
		look(shop);
		assertEquals(List.of(), shop.sold);
		TestObjects.set(third, "life", 0f);
		this.ai.heroAtShop(shop);
		assertEquals(1, shop.sold.size());
	}

	@Test
	void nothingIsBoughtWithoutStockOrGold() {
		final Shop empty = shop("ngad", 3000, 0);
		this.ai.purchaseZeppelin();
		hero(3200);
		look(empty);
		assertEquals(List.of(), empty.sold);
		TestObjects.set(this.us, "gold", 239);
		final Shop full = shop("ngad", 3100, 1);
		look(full);
		assertEquals(List.of(), full.sold);
		TestObjects.set(this.us, "gold", 240);
		this.ai.heroAtShop(full);
		assertEquals(1, full.sold.size());
	}

	/** Whether the leave to buy ends with the zeppelin asked for is not known; here it lasts for the rest of the game. */
	@Test
	void aHeroThatPassesByBuysNothingBeforeTheScriptAsksForOne() {
		final Shop shop = shop("ngad", 3000, 1);
		hero(3200);
		look(shop);
		assertEquals(List.of(), shop.sold);
		this.ai.purchaseZeppelin();
		this.ai.heroAtShop(shop);
		assertEquals(List.of(ZEPPELIN.getValue()), shop.sold);
	}

	/** A soldier that counts the orders it gets and does nothing about them. */
	private static final class Soldier extends CUnit {
		private int orders;

		Soldier(final int handleId, final float x, final CUnitType type) {
			super(handleId, US, x, HOME, 100f, War3ID.fromString("hfoo"), 0f, 0f, 100, 0f, 0, 270, 522, 0, type);
		}

		@Override
		public boolean order(final CSimulation simulation, final int orderId, final AbilityTarget target) {
			this.orders++;
			return true;
		}
	}

	private int ordersOf(final float away) {
		final Shop shop = shop("ngad", 3000, 1);
		final Soldier soldier = new Soldier(900, HOME + 3000 - away, type());
		this.collision.addUnit(soldier);
		this.units.add(soldier);
		this.ai.attackCaptain.addMember(soldier);
		this.ai.purchaseZeppelin();
		assertSame(shop, this.ai.attackCaptain.getGoalUnit());
		for (int i = 0; i < 9; i++) {
			this.ai.attackMoveKill(shop);
		}
		return soldier.orders;
	}

	@Test
	void theGroupThatHasArrivedWaitsThere() {
		assertEquals(1, ordersOf(290));
	}

	@Test
	void aGroupThatStopsShortOfItIsSentOn() {
		assertEquals(10, ordersOf(300));
	}
}
