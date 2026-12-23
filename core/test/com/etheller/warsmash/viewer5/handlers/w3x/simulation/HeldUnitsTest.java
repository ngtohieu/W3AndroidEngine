package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.*;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityBuildInProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilityDevourCargo;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.*;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.AbstractCBehaviorBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.CBehaviorUndeadBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;

class HeldUnitsTest {
	private static final War3ID ID = War3ID.fromString("Atst");
	private static final War3ID HELD_TYPE = War3ID.fromString("aaaa");
	private static final War3ID HOLDER_TYPE = War3ID.fromString("bbbb");
	private static final War3ID OTHER_HOLDER = War3ID.fromString("cccc");
	private static final int HOLDING = 700;
	private static final int FOOD = 2;

	private static final String MINE = "mine";
	private static final String OVERLAY = "mine on a mine";
	private static final String ENTANGLED = "entangled mine";
	private static final String BURROW = "burrow";
	private static final String TRANSPORT = "transport";
	private static final String DEVOUR = "devour";
	private static final String SITE = "building site";
	private static final String WAGON = "meat wagon";

	final CUnitTargetChoiceTest world = new CUnitTargetChoiceTest();
	CSimulation game;
	CUnit holder, held;
	List<CUnit> units;

	void setUp() throws IOException {
		this.world.setUp();
		this.game = this.world.game;
		StoredValuesOfACastTest.addWhatSpellsNeed(this.game);
		this.units = new ArrayList<>();
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "newUnits", new ArrayList<>());
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<>());
		TestObjects.set(this.game, "unitSlots", new CUnitSlots());
		TestObjects.set(this.game, "flyHeightChanges", new HashMap<>());
		TestObjects.set(this.game, "facingTurns", new HashMap<>());
		TestObjects.set(this.game, "sharedVisions", new com.badlogic.gdx.utils.LongMap<>());
		TestObjects.set(this.game, "unitInRangeEvents", new java.util.ArrayList<>());
		for (int i = 0; i < 16; i++) {
			TestObjects.set(this.game.getPlayer(i), "foodWaiters", new LinkedHashMap<>());
			TestObjects.set(this.game.getPlayer(i), "rawcodeToResearchStartLevel", new HashMap<>());
		}
		TestObjects.set(this.game, "cheatBuildSpeed", 1f);
		this.holder = unit(HOLDER_TYPE, 2000, 2500);
		this.held = unit(HELD_TYPE, 2100, 2500);
	}

	@SuppressWarnings("unchecked")
	CUnit unit(final War3ID id, final float x, final float y) {
		final CUnit u = this.world.unitAt(0, x, y, CTargetType.GROUND, null, true);
		final Map<War3ID, CUnitType> types = (Map<War3ID, CUnitType>) TestObjects.get(this.game.getUnitData(), "types");
		for (final War3ID i : new War3ID[] { HELD_TYPE, HOLDER_TYPE, OTHER_HOLDER }) {
			final CUnitType t = TimedFormTest.type(i, 1000);
			TestObjects.set(t, "cargoSize", 1);
			TestObjects.set(t, "upgradesUsed", new ArrayList<>());
			TestObjects.set(t, "raise", true);
			TestObjects.set(t, "decay", true);
			TestObjects.set(t, "foodUsed", FOOD);
			TestObjects.set(t, "buildTime", 20);
			TestObjects.set(t, "deathTime", 2f);
			types.put(i, t);
		}
		TestObjects.set(u, "typeId", id);
		TestObjects.set(u, "unitType", types.get(id));
		u.setMaximumLife(1000);
		u.setLife(this.game, 1000);
		u.setUnitSpecificAttacks(new ArrayList<>());
		u.setUnitSpecificCurrentAttacks(new ArrayList<>());
		this.game.getPlayer(0).setUnitFoodUsed(u, FOOD);
		this.game.getPlayer(0).addTechtreeUnlocked(this.game, id);
		u.acquisition.nextIdleAcquireScanTick = Integer.MAX_VALUE;
		((Map<Integer, CUnit>) TestObjects.get(this.game, "handleIdToUnit")).put(u.getHandleId(), u);
		u.death.raisable = true;
		u.death.decays = true;
		this.units.add(u);
		return u;
	}

	void steps(final int n) throws Exception {
		final Method finish = CSimulation.class.getDeclaredMethod("finishAddingNewUnits");
		finish.setAccessible(true);
		for (int i = 0; i < n; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + 1);
			this.game.fireDueTimers();
			for (final CUnit u : new ArrayList<>(this.units)) {
				if (this.units.contains(u) && CUnitUpdate.update(u, this.game)) {
					this.game.removeUnit(u);
				}
			}
			finish.invoke(this.game);
		}
	}

	private void startMining() throws Exception {
		final CAbilityHarvest harvest = new CAbilityHarvest(701, ID, ID, 1, 10, 0, 100f, 1f);
		this.held.add(this.game, (CAbility) harvest);
		this.held.orders.currentBehavior = harvest.getBehaviorHarvest().reset(this.game, this.holder);
		while (!this.held.isHidden()) {
			steps(1);
		}
	}

	/** A new game with a unit inside a holder of this kind. */
	private void goIn(final String kind) throws Exception {
		setUp();
		final EnumSet<CTargetType> g = EnumSet.of(CTargetType.GROUND);
		switch (kind) {
		case MINE:
			this.holder.add(this.game, (CAbility) new CAbilityGoldMine(HOLDING, ID, ID, 1000, 1f, 1));
			startMining();
			break;
		case OVERLAY:
			final CAbilityOverlayedMinableMine overlay = new CAbilityOverlayedMinableMine(HOLDING, ID, ID, 0, 1f, 1);
			overlay.setParentMine(null, new CAbilityGoldMine(703, ID, ID, 1000, 1f, 1));
			this.holder.add(this.game, (CAbility) overlay);
			startMining();
			break;
		case ENTANGLED:
			final CAbilityEntangledMine e = new CAbilityEntangledMine(702, ID, ID);
			this.holder.add(this.game, (CAbility) e);
			this.holder.add(this.game, (CAbility) new CAbilityCargoHoldEntangledMine(HOLDING, ID, ID, 5, .5f, 100f, g));
			CAbilityLoad.loadUnit(this.game, this.holder, this.held, false);
			break;
		case BURROW:
			this.holder.add(this.game, (CAbility) new CAbilityCargoHoldBurrow(HOLDING, ID, ID, 5, .5f, 100f, g));
			CAbilityLoad.loadUnit(this.game, this.holder, this.held, false);
			break;
		case TRANSPORT:
			this.holder.add(this.game, (CAbility) new CAbilityCargoHold(HOLDING, ID, ID, 5, .5f, 100f, g));
			CAbilityLoad.loadUnit(this.game, this.holder, this.held, false);
			break;
		case WAGON:
			this.holder.add(this.game, (CAbility) new CAbilityCargoHoldCorpses(HOLDING, ID, ID, 5, .5f, 100f, g));
			TestObjects.set(this.game.getGameplayConstants(), "decayTime", 5f);
			TestObjects.set(this.game.getGameplayConstants(), "boneDecayTime", 5f);
			this.held.kill(this.game);
			steps(60);
			this.holder.getFirstAbilityOfType(CAbilityCargoHoldCorpses.class).addCorpse(this.game, this.holder, this.held);
			break;
		case DEVOUR:
			final CAbilityDevourCargo d = new CAbilityDevourCargo(HOLDING, ID);
			TestObjects.set(d, "damagePerSecond", 5f);
			this.holder.add(this.game, (CAbility) d);
			d.devour(this.game, this.holder, this.held, null);
			break;
		case SITE:
			this.holder.setConstructing(true);
			this.holder.add(this.game, (CAbility) new CAbilityBuildInProgress(700));
			this.game.getPlayer(0).addTechtreeInProgress(this.game, HOLDER_TYPE);
			this.holder.setWorker(this.held, true);
			this.held.setHidden(true);
			this.held.setAcceptingOrders(false);
			this.held.setInvulnerableSource(this.game, CUnit.INSIDE_INVULNERABLE, true);
			break;
		}
		steps(3);
	}

	private CAbility holding() {
		return this.holder.getAbilities().stream().filter(ability -> ability.getHandleId() == HOLDING).findFirst().get();
	}

	private boolean isInside() {
		final CAbilityCargoHold hold = this.holder.getCargoData();
		final CAbilityGoldMinable mine = this.holder.getGoldMineData();
		final CAbilityDevourCargo stomach = this.holder.getFirstAbilityOfType(CAbilityDevourCargo.class);
		return ((hold != null) && (hold.getCargoCount() > 0)) || ((mine != null) && (mine.getActiveMinerCount() > 0))
				|| ((stomach != null) && !stomach.isEmpty());
	}

	private void assertOut(final String kind) {
		assertFalse(isInside(), kind);
		assertFalse(this.held.isHidden(), kind);
		assertFalse(this.held.isPaused(), kind);
		assertFalse(this.held.isInvulnerable(), kind);
		assertFalse(this.held.isLoaded(), kind);
		assertTrue(this.held.orders.acceptingOrders, kind);
	}

	private static final String[] HOLDERS = { MINE, OVERLAY, ENTANGLED, BURROW, TRANSPORT, DEVOUR, SITE };

	@Test
	void aUnitIsOutWhenItsHolderDiesOrIsRemoved() throws Exception {
		for (final String kind : HOLDERS) {
			goIn(kind);
			this.holder.kill(this.game);
			steps(1);
			assertOut(kind + " killed");
			goIn(kind);
			this.game.removeUnit(this.holder);
			steps(1);
			assertOut(kind + " removed");
			assertEquals(FOOD, this.game.getPlayer(0).getFoodUsed(), kind);
			steps(100);
			assertOut(kind + " removed");
		}
	}

	@Test
	void aUnitIsOutWhenItsHolderIsNoHolderAnyMore() throws Exception {
		for (final String kind : new String[] { MINE, ENTANGLED, BURROW, TRANSPORT, DEVOUR }) {
			goIn(kind);
			this.holder.setTypeId(this.game, OTHER_HOLDER, true);
			assertOut(kind + " other type");
			goIn(kind);
			this.holder.remove(this.game, holding());
			assertOut(kind + " without its ability");
		}
	}

	@Test
	void aUnitRemovedWithItsHolderIsGone() throws Exception {
		for (final String kind : HOLDERS) {
			for (final boolean holderFirst : new boolean[] { true, false }) {
				goIn(kind);
				this.game.removeUnit(holderFirst ? this.holder : this.held);
				this.game.removeUnit(holderFirst ? this.held : this.holder);
				steps(1);
				assertTrue(this.held.isRemovedFromGame(), kind);
				assertTrue(this.held.isHidden(), kind);
				assertFalse(isInside(), kind);
				assertEquals(0, this.game.getPlayer(0).getFoodUsed(), kind);
				assertFalse(isInTheWorld(this.held), kind);
			}
		}
	}

	private boolean isInTheWorld(final CUnit unit) {
		final boolean[] found = new boolean[1];
		this.game.getWorldCollision().enumUnitsInRect(new Rectangle(0, 0, 4096, 4096), other -> {
			found[0] |= other == unit;
			return false;
		});
		return found[0];
	}

	@Test
	void aRemovedUnitLeavesItsHolder() throws Exception {
		for (final String kind : HOLDERS) {
			goIn(kind);
			this.game.removeUnit(this.held);
			steps(40);
			assertFalse(isInside(), kind);
			steps(600);
			assertTrue(this.held.isHidden(), kind);
			assertFalse(isInTheWorld(this.held), kind);
			assertEquals(FOOD, this.game.getPlayer(0).getFoodUsed(), kind);
		}
	}

	@Test
	void theWorkersOfAMineThatAnotherBuildingTakesComeOut() throws Exception {
		goIn(MINE);
		final CAbilityGoldMine mine = this.holder.getFirstAbilityOfType(CAbilityGoldMine.class);
		final int gold = mine.getGold();
		final CUnit mineOnTop = unit(OTHER_HOLDER, 2000, 2500);
		mineOnTop.add(this.game, (CAbility) new CAbilityOverlayedMinableMine(704, ID, ID, 0, 1f, 1));
		final CBehaviorUndeadBuild build = new CBehaviorUndeadBuild(unit(HELD_TYPE, 2300, 2500));
		TestObjects.set(TestObjects.get(build, "buildOnBuildingIntersector"), "unitToBuildOn", this.holder);
		final Method overlay = AbstractCBehaviorBuild.class.getDeclaredMethod("overlayMine", CSimulation.class,
				CUnit.class);
		overlay.setAccessible(true);
		overlay.invoke(build, this.game, mineOnTop);
		assertTrue(this.holder.isHidden());
		steps(1);
		assertOut(MINE);
		assertEquals(gold, mine.getGold());
	}

	@Test
	void theLastGoldOfAMineLeavesNobodyInside() throws Exception {
		goIn(MINE);
		final CUnit second = this.held;
		this.holder.getFirstAbilityOfType(CAbilityGoldMine.class).setGold(0);
		steps(1);
		assertTrue(this.holder.isDead());
		assertSame(second, this.held);
		assertOut(MINE);
	}

	@Test
	void aWorkerThatBecomesABuildingUsesItsFoodAgainOnlyWhileItLives() throws Exception {
		goIn(SITE);
		this.holder.setConstructionConsumesWorker(true);
		this.game.getPlayer(0).setUnitFoodUsed(this.held, 0);
		this.game.removeUnit(this.holder);
		steps(1);
		assertOut(SITE);
		assertEquals(FOOD, this.game.getPlayer(0).getFoodUsed());

		goIn(SITE);
		this.holder.setConstructionConsumesWorker(true);
		this.held.kill(this.game);
		this.holder.kill(this.game);
		assertEquals(0, this.game.getPlayer(0).getFoodUsed());
	}

	@Test
	void corpsesLieOnTheGroundWhenTheirMeatWagonIsRemoved() throws Exception {
		goIn(WAGON);
		this.game.removeUnit(this.holder);
		steps(1);
		assertFalse(isInside());
		assertFalse(this.held.isLoaded());
		assertFalse(this.held.isHidden());
		steps(1200);
		assertTrue(this.held.isRemovedFromGame());
	}

	private void sacrifice(final CUnit acolyte) {
		if (this.holder.getFirstAbilityOfType(CAbilityQueue.class) == null) {
			this.holder.add(this.game, (CAbility) new CAbilityQueue(HOLDING, List.of(HELD_TYPE), List.of()));
		}
		this.holder.queueSacrificingUnit(this.game, HELD_TYPE, acolyte);
	}

	@Test
	void anAcolyteIsOutWhenItsPitDies() throws Exception {
		setUp();
		sacrifice(this.held);
		steps(3);
		this.holder.kill(this.game);
		steps(1);
		assertOut("pit");
	}

	@Test
	void anAcolyteIsOutWhenItsPitIsRemoved() throws Exception {
		setUp();
		sacrifice(this.held);
		steps(3);
		assertTrue(this.held.isHidden());
		this.game.removeUnit(this.holder);
		steps(1);
		assertOut("pit");
	}

	@Test
	void anAcolyteOfACancelledSacrificeStaysWhereItWent() throws Exception {
		for (final boolean removed : new boolean[] { true, false }) {
			setUp();
			sacrifice(this.held);
			steps(3);
			CUnitProduction.cancelBuildQueueItem(this.holder, this.game, 0, true);
			assertOut("pit");
			this.held.setPoint(3000, 1000, this.game.getWorldCollision(), this.game.getRegionManager());
			if (removed) {
				this.game.removeUnit(this.holder);
			}
			else {
				this.holder.kill(this.game);
			}
			steps(1);
			assertEquals(3000, this.held.getX());
			assertEquals(1000, this.held.getY());
		}
	}

	private CUnit twoSacrifices() throws Exception {
		setUp();
		final CUnit second = unit(HELD_TYPE, 2200, 2500);
		sacrifice(this.held);
		sacrifice(second);
		steps(3);
		assertTrue(this.held.isHidden());
		assertTrue(second.isHidden());
		return second;
	}

	@Test
	void bothAcolytesOfTwoSacrificesComeOutWithTheEndOfThePit() throws Exception {
		for (final boolean removed : new boolean[] { true, false }) {
			final CUnit second = twoSacrifices();
			if (removed) {
				this.game.removeUnit(this.holder);
			}
			else {
				this.holder.kill(this.game);
			}
			steps(1);
			assertFalse(this.held.isHidden());
			assertFalse(second.isHidden());
		}
	}

	@Test
	void aCancelledSacrificeFreesItsOwnAcolyte() throws Exception {
		for (final int cancelled : new int[] { 0, 1 }) {
			final CUnit second = twoSacrifices();
			CUnitProduction.cancelBuildQueueItem(this.holder, this.game, cancelled, true);
			assertEquals(cancelled != 0, this.held.isHidden());
			assertEquals(cancelled != 1, second.isHidden());
			CUnitProduction.cancelBuildQueueItem(this.holder, this.game, 0, true);
			assertFalse(this.held.isHidden());
			assertFalse(second.isHidden());
		}
	}

	@Test
	void aSacrificeTakesTheAcolytesInTheirOrder() throws Exception {
		final CUnit second = twoSacrifices();
		assertSame(this.held, CUnitProduction.takeSacrifice(this.holder, 0));
		assertSame(second, CUnitProduction.takeSacrifice(this.holder, 0));
	}

	private int sights(final int player) {
		return ((List<?>) TestObjects.get(this.game.getPlayer(player), "fogModifiersAfterUnits")).size();
	}

	@Test
	void theSightOfADevouredUnitGoesWithItToItsNewOwner() throws Exception {
		goIn(DEVOUR);
		final int[] before = { sights(0), sights(1), sights(2) };
		this.held.setPlayerIndex(this.game, 1, false);
		steps(1);
		assertEquals(before[1] + 1, sights(1));
		this.held.setPlayerIndex(this.game, 2, false);
		steps(1);
		assertEquals(before[1], sights(1));
		assertEquals(before[2] + 1, sights(2));
		this.held.setPlayerIndex(this.game, 0, false);
		steps(1);
		assertEquals(before[2], sights(2));
		this.held.setPlayerIndex(this.game, 1, false);
		steps(1);
		this.held.setPlayerIndex(this.game, 2, false);
		this.holder.kill(this.game);
		assertEquals(before[0], sights(0));
		assertEquals(before[1], sights(1));
		assertEquals(before[2], sights(2));
	}

	private interface ScriptAct {
		void on(CUnit unit, boolean begins);
	}

	private Map<String, ScriptAct> scriptActs() {
		final Map<String, ScriptAct> acts = new LinkedHashMap<>();
		acts.put("given away", (unit, begins) -> unit.changeOwner(this.game, begins ? 1 : 0, true));
		acts.put("paused", (unit, begins) -> unit.pauseByScript(begins, this.game));
		acts.put("hidden", (unit, begins) -> unit.setHidden(begins));
		acts.put("invulnerable", (unit, begins) -> unit.setInvulnerable(this.game, begins));
		acts.put("placed", (unit, begins) -> {
			CUnitScriptPlacement.endOrder(unit, this.game);
			unit.setPointAndCheckUnstuck(begins ? 3000 : 2000, 2500, this.game);
		});
		acts.put("without speed", (unit, begins) -> unit.setSpeed(begins ? 0 : 270));
		return acts;
	}

	/** Whatever a script did to the holder or to the unit inside, the unit comes out as itself when the holder is gone. */
	@Test
	void aUnitIsOutAfterAScriptActedOnItOrItsHolder() throws Exception {
		for (final String kind : HOLDERS) {
			for (final Map.Entry<String, ScriptAct> act : scriptActs().entrySet()) {
				for (final boolean onHolder : new boolean[] { true, false }) {
					goIn(kind);
					final String what = kind + ", " + (onHolder ? "holder " : "unit inside ") + act.getKey();
					final CUnit unit = onHolder ? this.holder : this.held;
					act.getValue().on(unit, true);
					steps(4);
					act.getValue().on(unit, false);
					steps(4);
					this.holder.kill(this.game);
					steps(100);
					assertOut(what);
					assertEquals(FOOD, this.game.getPlayer(0).getFoodUsed(), what);
					assertEquals(0, this.game.getPlayer(1).getFoodUsed(), what);
					assertEquals(1, this.game.getPlayer(0).getTechtreeUnlocked(HELD_TYPE), what);
					assertEquals(0, this.game.getPlayer(1).getTechtreeUnlocked(HELD_TYPE), what);
				}
			}
		}
	}
}
