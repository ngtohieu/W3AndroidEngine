package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityHumanRepair;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityNightElfBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityOrcBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityUndeadBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityRally;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.upgrade.CAbilityUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Buildings of the four races that are built, upgraded, repaired, and train and research, with an account of it all. */
abstract class BuildingTestWorld extends CorpseTestWorld {
	static final War3ID LODGE = War3ID.fromString("owtw");
	static final War3ID TREE = War3ID.fromString("etrp");
	static final War3ID KEEP = War3ID.fromString("hkee");
	static final War3ID CASTLE = War3ID.fromString("hcas");
	static final War3ID WISH = War3ID.fromString("Rwsh");
	static final War3ID REPAIR = War3ID.fromString("Ahrp");
	static final int MONEY = 1000;
	static final int COST = 200;
	static final int UNIT_COST = 80;
	static final int WISH_COST = 60;
	static final int FOOD_CAP = 20;
	static final int BUILD_TIME = 10;
	static final int UNIT_TIME = 4;
	static final int WISH_TIME = 5;
	static final float SITE_X = 2560;
	static final float SITE_Y = 2560;

	enum Race {
		ORC(LODGE, "opeo"), NIGHT_ELF(TREE, "ewsq"), HUMAN(LODGE, "hpea"), UNDEAD(LODGE, "uaco");

		final War3ID building;
		final War3ID worker;

		Race(final War3ID building, final String worker) {
			this.building = building;
			this.worker = War3ID.fromString(worker);
		}
	}

	private static final JassGameEventsWar3[] EVENTS = { JassGameEventsWar3.EVENT_PLAYER_UNIT_CONSTRUCT_START,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_CONSTRUCT_CANCEL, JassGameEventsWar3.EVENT_PLAYER_UNIT_CONSTRUCT_FINISH,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_UPGRADE_START, JassGameEventsWar3.EVENT_PLAYER_UNIT_UPGRADE_CANCEL,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_UPGRADE_FINISH, JassGameEventsWar3.EVENT_PLAYER_UNIT_TRAIN_START,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_TRAIN_CANCEL, JassGameEventsWar3.EVENT_PLAYER_UNIT_TRAIN_FINISH,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_RESEARCH_START, JassGameEventsWar3.EVENT_PLAYER_UNIT_RESEARCH_CANCEL,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_RESEARCH_FINISH, JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH,
			JassGameEventsWar3.EVENT_PLAYER_UNIT_CHANGE_OWNER };

	/** What the events of players 0 and 1 have told, in their order. */
	final List<String> told = new ArrayList<>();
	private final List<CPlayerEvent> listeners = new ArrayList<>();
	private CUpgradeType wish;

	private final class Listener extends CPlayerEvent {
		private Listener(final CPlayer player, final JassGameEventsWar3 type) {
			super(null, player, null, type, null);
		}

		@Override
		public void fire(final CUnit unit, final TriggerExecutionScope scope) {
			final String name = getEventType().name().replace("EVENT_PLAYER_UNIT_", "").toLowerCase();
			BuildingTestWorld.this.told.add(name + ' ' + unit.getTypeId());
			onEvent(name, unit);
		}
	}

	/** One upgrade of two levels. */
	private static final class Wishes extends CUpgradeData {
		private CUpgradeType wish;

		private Wishes() {
			super(null, null, null, 1);
		}

		@Override
		public CUpgradeType getType(final War3ID typeId) {
			return typeId.equals(WISH) ? this.wish : null;
		}
	}

	/** What a script does at the event; called while it runs. */
	void onEvent(final String name, final CUnit unit) {
	}

	@BeforeEach
	void buildings() {
		for (final War3ID id : new War3ID[] { LODGE, TREE, HALL, KEEP, CASTLE }) {
			final CUnitType type = type(id, true, 0, 0, 0);
			TestObjects.set(type, "goldCost", COST);
			TestObjects.set(type, "lumberCost", COST / 2);
			TestObjects.set(type, "goldRepairCost", COST);
			TestObjects.set(type, "lumberRepairCost", COST / 2);
			TestObjects.set(type, "repairTime", 20);
			TestObjects.set(type, "buildTime", BUILD_TIME);
			TestObjects.set(type, "maxLife", 1000);
			TestObjects.set(type, "deathTime", (float) DEATH);
			TestObjects.set(type, "foodMade", id.equals(LODGE) ? 6 : id.equals(TREE) ? 7 : id.equals(HALL) ? 12 : 14);
			TestObjects.set(type, "preventedPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
			TestObjects.set(type, "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		}
		TestObjects.set(this.types.get(TREE), "classifications", EnumSet.of(CUnitClassification.ANCIENT));
		for (final War3ID id : new War3ID[] { HALL, KEEP, CASTLE }) {
			TestObjects.set(this.types.get(id), "unitsTrained", new ArrayList<>(List.of(FOOTMAN, KNIGHT)));
			TestObjects.set(this.types.get(id), "researchesAvailable", new ArrayList<>(List.of(WISH)));
		}
		TestObjects.set(this.types.get(HALL), "upgradesTo", new ArrayList<>(List.of(KEEP)));
		TestObjects.set(this.types.get(KEEP), "upgradesTo", new ArrayList<>(List.of(CASTLE)));
		for (final Race race : Race.values()) {
			TestObjects.set(leavesCorpse(type(race.worker, false, 1, 0, 0)), "foodUsed", 1);
		}
		for (final War3ID id : new War3ID[] { FOOTMAN, KNIGHT }) {
			TestObjects.set(this.types.get(id), "goldCost", UNIT_COST);
			TestObjects.set(this.types.get(id), "lumberCost", UNIT_COST / 2);
			TestObjects.set(this.types.get(id), "buildTime", UNIT_TIME);
		}
		this.wish = new CUpgradeType(WISH, new ArrayList<>(), false, null, WISH_COST, WISH_COST, 2, WISH_COST / 2,
				WISH_COST / 2, null, WISH_TIME, 0, false, new ArrayList<>(List.of(new CUpgradeType.UpgradeLevel("", new ArrayList<>()))));
		prepare();
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		final int id = simulation.getHandleIdAllocator().createHandleId();
		if (typeId.equals(Race.ORC.worker)) {
			unit.add(simulation, new CAbilityOrcBuild(id, List.of(LODGE)));
		}
		else if (typeId.equals(Race.NIGHT_ELF.worker)) {
			unit.add(simulation, new CAbilityNightElfBuild(id, List.of(TREE)));
		}
		else if (typeId.equals(Race.UNDEAD.worker)) {
			unit.add(simulation, new CAbilityUndeadBuild(id, List.of(LODGE)));
		}
		else if (typeId.equals(Race.HUMAN.worker)) {
			unit.add(simulation, new CAbilityHumanBuild(id, List.of(LODGE)));
			unit.add(simulation, new CAbilityHumanRepair(simulation.getHandleIdAllocator().createHandleId(), REPAIR, REPAIR,
					EnumSet.of(CTargetType.STRUCTURE, CTargetType.FRIEND), 0f, 0.15f, 0.6f, 0.35f, 1.5f, 50f));
		}
		else if (typeId.equals(HALL) || typeId.equals(KEEP) || typeId.equals(CASTLE)) {
			final CUnitType type = this.types.get(typeId);
			unit.add(simulation, new CAbilityQueue(id, type.getUnitsTrained(), type.getResearchesAvailable()));
			unit.add(simulation, new CAbilityRally(simulation.getHandleIdAllocator().createHandleId()));
			if (!type.getUpgradesTo().isEmpty()) {
				unit.add(simulation, new CAbilityUpgrade(simulation.getHandleIdAllocator().createHandleId(),
						type.getUpgradesTo()));
			}
		}
	}

	@Override
	void prepare() {
		super.prepare();
		this.told.clear();
		this.listeners.clear();
		final CGameplayConstants constants = this.game.getGameplayConstants();
		TestObjects.set(constants, "constructionRefundRate", 0.75f);
		TestObjects.set(constants, "upgradeRefundRate", 0.75f);
		TestObjects.set(constants, "trainRefundRate", 1f);
		TestObjects.set(constants, "researchRefundRate", 1f);
		final Wishes wishes = TestObjects.allocate(Wishes.class);
		wishes.wish = this.wish;
		TestObjects.set(this.game, "upgradeData", wishes);
		for (int i = 0; i < PLAYERS; i++) {
			player(i).initFoodCapCeiling(100);
			player(i).setFoodCap(FOOD_CAP);
			player(i).setGold(MONEY);
			player(i).setLumber(MONEY);
		}
		for (int i = OWNER; i <= (OWNER + 2); i++) {
			for (final JassGameEventsWar3 type : EVENTS) {
				final Listener listener = new Listener(player(i), type);
				this.listeners.add(listener);
				player(i).addEvent(listener);
			}
		}
	}

	@Override
	void notSavedToo(final Map<String, Object> notSaved) {
		notSaved.put("upgradeData", TestObjects.get(this.game, "upgradeData"));
		notSaved.put("wish", this.wish);
		for (int i = 0; i < this.listeners.size(); i++) {
			notSaved.put("listener " + i, this.listeners.get(i));
		}
	}

	CUnit at(final int handleId) {
		return this.game.getUnit(handleId);
	}

	static boolean isGone(final CUnit unit) {
		return (unit == null) || unit.isDead() || unit.isRemovedFromGame() || unit.isRemovalPending();
	}

	/** Orders the worker to build and waits until it has begun. */
	CUnit startSite(final Race race, final CUnit worker) {
		if (!worker.order(this.game, race.building.getValue(), new AbilityPointTarget(SITE_X, SITE_Y))) {
			throw new IllegalStateException(race + " does not build");
		}
		for (int i = 0; i < (10 * SECOND); i++) {
			run(1);
			for (final CUnit unit : this.game.getUnits()) {
				if (unit.getTypeId().equals(race.building)) {
					return unit;
				}
			}
		}
		throw new IllegalStateException(race + " has not begun");
	}

	void stun(final CUnit unit) {
		unit.addStateModBuff(new StateModBuff(StateModBuffType.STUN, 1));
		unit.computeUnitState(this.game, StateModBuffType.STUN);
	}

	boolean isClosed(final float x, final float y) {
		return PathingFlags.isPathingFlag(this.grid.getPathing(x, y), PathingFlags.UNWALKABLE);
	}

	static boolean isQueued(final CUnit unit, final int place) {
		return unit.getBuildQueueTypes()[place] != null;
	}

	/** Food, counts, ground and builders agree with the units there are. Call it between steps. */
	String accounts() {
		final StringBuilder wrong = new StringBuilder();
		for (int i = OWNER; i <= (OWNER + 2); i++) {
			int used = 0;
			int made = FOOD_CAP;
			for (final CUnit unit : allUnits()) {
				if ((unit.getPlayerIndex() != i) || isGone(unit)) {
					continue;
				}
				used += unit.getFoodUsed();
				made += unit.getFoodMade();
				if ((unit.getBuildQueueTypes()[0] == QueueItemType.UNIT)
						&& (boolean) TestObjects.get(TestObjects.get(unit, "production"), "queuedUnitFoodPaid")) {
					used += this.types.get(unit.getBuildQueue()[0]).getFoodUsed();
				}
				if (unit.isBuilding() && !unit.isConstructing()
						&& (unit.getFoodMade() != unit.getUnitType().getFoodMade())) {
					wrong.append(" ").append(unit.getTypeId()).append(" makes ").append(unit.getFoodMade());
				}
			}
			if ((player(i).getFoodUsed() != used) || (player(i).getFoodCap() != made)) {
				wrong.append(" player ").append(i).append(" food ").append(player(i).getFoodUsed()).append('/')
						.append(player(i).getFoodCap()).append(" of ").append(used).append('/').append(made);
			}
			final List<War3ID> all = new ArrayList<>(this.types.keySet());
			all.add(WISH);
			for (final War3ID id : all) {
				int finished = 0;
				int inProgress = 0;
				for (final CUnit unit : allUnits()) {
					if ((unit.getPlayerIndex() != i) || isGone(unit)) {
						continue;
					}
					if (unit.isConstructing()) {
						inProgress += unit.getTypeId().equals(id) ? 1 : 0;
						continue;
					}
					finished += unit.getTypeId().equals(id) ? 1 : 0;
					for (final Object earlier : (List<?>) TestObjects.get(TestObjects.get(unit, "production"),
							"upgradedFromTypeIds")) {
						finished += earlier.equals(id) ? 1 : 0;
					}
					inProgress += unit.isUpgrading() && unit.getUpgradeIdType().equals(id) ? 1 : 0;
					for (int place = 0; place < unit.getBuildQueue().length; place++) {
						inProgress += isQueued(unit, place) && unit.getBuildQueue()[place].equals(id) ? 1 : 0;
					}
				}
				if (!id.equals(WISH) && (player(i).getTechtreeUnlocked(id) != finished)) {
					wrong.append(" player ").append(i).append(" has ").append(player(i).getTechtreeUnlocked(id)).append(" of ")
							.append(finished).append(' ').append(id);
				}
				if (player(i).getTechtreeInProgress(id) != inProgress) {
					wrong.append(" player ").append(i).append(" is making ").append(player(i).getTechtreeInProgress(id))
							.append(" of ").append(inProgress).append(' ').append(id);
				}
			}
		}
		return wrong.toString();
	}

	String tell(final CUnit unit) {
		if (isGone(unit)) {
			return "gone";
		}
		return unit.getTypeId() + " of " + unit.getPlayerIndex() + " at " + Math.round(unit.getX()) + ','
				+ Math.round(unit.getY()) + " life " + Math.round(unit.getLife()) + '/' + unit.getMaximumLife()
				+ (unit.isConstructingOrUpgrading() ? " builds " + unit.getConstructionProgress() : "")
				+ (unit.isHidden() ? " hidden" : "") + (unit.isPaused() ? " paused" : "")
				+ (unit.isInvulnerable() ? " invulnerable" : "") + " does "
				+ (unit.getCurrentBehavior() == null ? "nothing" : unit.getCurrentBehavior().getClass().getSimpleName());
	}

	String money() {
		return player(OWNER).getGold() + "/" + player(OWNER).getLumber() + " " + player(OWNER + 1).getGold() + "/"
				+ player(OWNER + 1).getLumber();
	}

	/** It is out, can be hurt and obeys. */
	String free(final CUnit unit) {
		if (isGone(unit)) {
			return "";
		}
		if (unit.isHidden() || unit.isPaused() || unit.isInvulnerable()) {
			return " held " + tell(unit);
		}
		unit.order(this.game, OrderIds.move, new AbilityPointTarget(unit.getX() + 100, unit.getY() - 700));
		return unit.getCurrentBehavior() == unit.getMoveBehavior() ? "" : " deaf " + tell(unit);
	}
}
