package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CItemData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/** The rally point of a building on something that is gone, held or another's when the unit comes out. */
class RallyActsTest extends BuildingTestWorld {
	private static final War3ID WORKER = Race.HUMAN.worker;
	private static final War3ID MINE = War3ID.fromString("ngol");
	private static final War3ID FOREST = War3ID.fromString("LTlt");
	private static final War3ID POTION = War3ID.fromString("phea");
	private static final War3ID SHIP = War3ID.fromString("hbot");
	private static final float RALLY_X = SITE_X + 900;

	private enum Goal {
		UNIT, ITEM, TREE, MINE
	}

	private enum Act {
		NOTHING, KILLED, REMOVED, REMOVED_AND_ANOTHER_IS_MADE, GIVEN, HIDDEN, LOADED, TYPE_CHANGED, BUILDING_GIVEN,
		BUILDING_TYPE_CHANGED, BUILDING_UPGRADED
	}

	private CItemType potion;

	private static final class Items extends CItemData {
		private CItemType potion;

		private Items() {
			super(null, 0);
		}

		@Override
		public CItemType getItemType(final War3ID typeId) {
			return this.potion;
		}

		@Override
		public CItem create(final CSimulation simulation, final War3ID typeId, final float x, final float y,
				final int handleId) {
			return new CItem(handleId, x, y, 75, typeId, this.potion);
		}
	}

	private int building;
	private int goal;

	@BeforeEach
	void goals() {
		destructableType(FOREST, CTargetType.TREE, 30, 230, closed(4, 4), null);
		TestObjects.set(type(MINE, true, 0, 0, 0), "deathTime", (float) DEATH);
		TestObjects.set(this.types.get(MINE), "preventedPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		TestObjects.set(this.types.get(MINE), "requiredPathingTypes", EnumSet.noneOf(CBuildingPathingType.class));
		TestObjects.set(type(SHIP, false, 1, 0, 0), "deathTime", (float) DEATH);
		TestObjects.set(this.types.get(WORKER), "buildTime", UNIT_TIME);
		for (final War3ID id : new War3ID[] { HALL, KEEP, CASTLE }) {
			TestObjects.set(this.types.get(id), "unitsTrained", new ArrayList<>(List.of(FOOTMAN, KNIGHT, WORKER)));
		}
		this.potion = TestObjects.allocate(CItemType.class);
		TestObjects.set(this.potion, "abilityList", new ArrayList<>());
		TestObjects.set(this.potion, "canBeDropped", true);
		TestObjects.set(this.potion, "maxLife", 75);
		prepare();
	}

	@Override
	void prepare() {
		super.prepare();
		final Items items = TestObjects.allocate(Items.class);
		items.potion = this.potion;
		TestObjects.set(this.game, "itemData", items);
		if (TestObjects.get(this.game, "items") == null) {
			TestObjects.set(this.game, "items", new ArrayList<>());
		}
	}

	@Override
	void notSavedToo(final Map<String, Object> notSaved) {
		super.notSavedToo(notSaved);
		notSaved.put("itemData", TestObjects.get(this.game, "itemData"));
		notSaved.put("potion", this.potion);
	}

	@Override
	void addAbilities(final CSimulation simulation, final CUnit unit, final War3ID typeId) {
		super.addAbilities(simulation, unit, typeId);
		final int id = simulation.getHandleIdAllocator().createHandleId();
		if (typeId.equals(MINE)) {
			unit.add(simulation, new CAbilityGoldMine(id, REPAIR, REPAIR, 10000, 1f, 1));
		}
		else if (typeId.equals(WORKER)) {
			unit.add(simulation, (CAbility) new CAbilityHarvest(id, REPAIR, REPAIR, 1, 10, 10, 100f, 1f));
		}
		else if (typeId.equals(SHIP)) {
			unit.add(simulation, new CAbilityCargoHold(id, REPAIR, REPAIR, 8, 0, 100, EnumSet.of(CTargetType.GROUND)));
		}
	}

	private CWidget make(final Goal kind, final float x) {
		switch (kind) {
		case UNIT:
			return unit(FOOTMAN, OWNER, x, SITE_Y);
		case ITEM:
			return this.game.createItem(POTION, x, SITE_Y);
		case TREE:
			return destructable(FOREST, x, SITE_Y);
		default:
			return unit(MINE, PLAYERS - 1, x, SITE_Y);
		}
	}

	private static boolean applies(final Goal kind, final Act act) {
		switch (act) {
		case GIVEN:
		case TYPE_CHANGED:
			return (kind == Goal.UNIT) || (kind == Goal.MINE);
		case HIDDEN:
			return kind != Goal.TREE;
		case LOADED:
			return kind == Goal.UNIT;
		default:
			return true;
		}
	}

	private void act(final Goal kind, final Act act) {
		final CWidget widget = this.game.getWidget(this.goal);
		final CUnit unit = widget instanceof CUnit ? (CUnit) widget : null;
		final CUnit trainer = at(this.building);
		switch (act) {
		case KILLED:
			if (unit != null) {
				unit.kill(this.game);
			}
			else {
				widget.setLife(this.game, 0);
			}
			break;
		case REMOVED:
		case REMOVED_AND_ANOTHER_IS_MADE:
			if (unit != null) {
				this.game.removeUnit(unit);
			}
			else if (widget instanceof CItem) {
				this.game.removeItem((CItem) widget);
			}
			else {
				this.game.removeDestructable((CDestructable) widget);
			}
			break;
		case GIVEN:
			unit.changeOwner(this.game, OWNER + 1, true);
			break;
		case HIDDEN:
			if (unit != null) {
				unit.setHidden(true);
			}
			else {
				((CItem) widget).setHidden(true);
			}
			break;
		case LOADED: {
			final CUnit ship = unit(SHIP, OWNER, RALLY_X, SITE_Y + 200);
			CAbilityLoad.loadUnit(this.game, ship, unit, false);
			break;
		}
		case TYPE_CHANGED:
			unit.setTypeId(this.game, KNIGHT, true);
			break;
		case BUILDING_GIVEN:
			trainer.changeOwner(this.game, OWNER + 1, true);
			break;
		case BUILDING_TYPE_CHANGED:
			trainer.setTypeId(this.game, CASTLE, true);
			player(OWNER).setUnitFoodMade(trainer, trainer.getUnitType().getFoodMade());
			break;
		default:
			break;
		}
	}

	private String play(final Goal kind, final War3ID trained, final Act act, final int moment, final int loaded)
			throws IOException {
		newGame();
		this.building = unit(HALL, OWNER, SITE_X, SITE_Y).getHandleId();
		final CWidget made = make(kind, RALLY_X);
		this.goal = made.getHandleId();
		run(1);
		final String when = kind + " " + act + " at " + moment + " loaded " + loaded + ' ' + trained;
		assertTrue(at(this.building).order(this.game, OrderIds.setrally, made), when);
		if (act == Act.BUILDING_UPGRADED) {
			assertTrue(at(this.building).order(this.game, KEEP.getValue(), null), when);
			run((BUILD_TIME * SECOND) + 1);
		}
		assertTrue(at(this.building).order(this.game, trained.getValue(), null), when);
		run(moment);
		if (loaded == 1) {
			saveAndLoad();
		}
		act(kind, act);
		if (act == Act.BUILDING_GIVEN) {
			// what it trained is paid back; the point stays for what its new owner trains
			assertTrue(at(this.building).order(this.game, trained.getValue(), null), when);
		}
		if (loaded == 2) {
			saveAndLoad();
		}
		if (act == Act.REMOVED_AND_ANOTHER_IS_MADE) {
			run(1);
			for (int i = 0; i < 3; i++) {
				make(kind == Goal.MINE ? Goal.UNIT : kind, SITE_X - 900 - (i * 200));
			}
		}
		for (int i = 0; (i < (6 * SECOND)) && !String.join(" ", this.told).contains("train_finish"); i++) {
			run(1);
		}
		final int id = this.finished;
		run(SECOND);
		final CUnit unit = at(id);
		assertEquals("", accounts(), when);
		final StringBuilder state = new StringBuilder(this.order).append(" then ").append(tell(unit));
		run(5 * SECOND);
		state.append(" then ").append(tell(unit));
		final AbilityTargetText rally = new AbilityTargetText(at(this.building));
		return state.append(" | rally ").append(rally).toString();
	}

	private int finished;
	private String order;

	@Override
	void onEvent(final String name, final CUnit unit) {
		if (name.equals("train_finish")) {
			this.finished = unit.getHandleId();
			this.order = unit.getCurrentOrder() == null ? "no order" : unit.getCurrentOrder().getOrderId() == OrderIds.smart ? "smart" : "other";
		}
	}

	private final class AbilityTargetText {
		private final CUnit trainer;

		private AbilityTargetText(final CUnit trainer) {
			this.trainer = trainer;
		}

		@Override
		public String toString() {
			final Object rally = this.trainer.getRallyPoint();
			return rally == this.trainer ? "itself" : rally instanceof CWidget ? rally.getClass().getSimpleName() : "" + rally;
		}
	}

	@ParameterizedTest
	@EnumSource(Act.class)
	void theUnitThatComesOut(final Act act) {
		final List<Executable> cases = new ArrayList<>();
		for (final Goal kind : Goal.values()) {
			if (!applies(kind, act)) {
				continue;
			}
			for (final War3ID trained : new War3ID[] { FOOTMAN, WORKER }) {
				for (final int moment : new int[] { 40, (UNIT_TIME * SECOND) - 1 }) {
					cases.add(() -> {
						final String state = play(kind, trained, act, moment, 0);
						if (act == Act.REMOVED_AND_ANOTHER_IS_MADE) {
							// it does not go to the new one, which may have the id of the one that is gone
							assertEquals(play(kind, trained, Act.REMOVED, moment, 0), state, kind + " " + moment);
						}
						assertEquals(state, play(kind, trained, act, moment, 1), kind + " " + moment);
						assertEquals(state, play(kind, trained, act, moment, 2), kind + " " + moment);
					});
				}
			}
		}
		assertAll(cases);
	}

	private String blocked(final boolean exitToo, final boolean freed, final int saved) throws IOException {
		newGame();
		this.building = unit(HALL, OWNER, SITE_X, SITE_Y).getHandleId();
		player(OWNER).setAlliance(OWNER + 1, CAllianceType.PASSIVE, true);
		player(OWNER + 1).setAlliance(OWNER, CAllianceType.PASSIVE, true);
		final List<Integer> blockers = new ArrayList<>();
		blockers.add(unit(FOOTMAN, OWNER, RALLY_X, SITE_Y).getHandleId());
		for (int i = 0; exitToo && (i < 16); i++) {
			blockers.add(unit(FOOTMAN, OWNER + 1, (float) (SITE_X + (230 * StrictMath.cos((i * Math.PI) / 8))),
					(float) (SITE_Y + (230 * StrictMath.sin((i * Math.PI) / 8)))).getHandleId());
		}
		run(1);
		blockers.forEach(id -> script("PauseUnit", handle(at(id)), BooleanJassValue.TRUE));
		assertTrue(at(this.building).order(this.game, OrderIds.setrally, new AbilityPointTarget(RALLY_X, SITE_Y)));
		assertTrue(at(this.building).order(this.game, KNIGHT.getValue(), null));
		run((UNIT_TIME * SECOND) - 1);
		if (saved == 1) {
			saveAndLoad();
		}
		for (int i = 0; (i < (4 * SECOND)) && !String.join(" ", this.told).contains("train_finish"); i++) {
			run(1);
		}
		final int id = this.finished;
		assertEquals("smart", this.order);
		run(2 * SECOND);
		if (saved == 2) {
			saveAndLoad();
		}
		if (freed) {
			blockers.forEach(each -> script("RemoveUnit", handle(at(each))));
		}
		run(15 * SECOND);
		assertEquals("", accounts());
		assertEquals(0, at(id).getCurrentOrderId(), "still on its way");
		final double off = Math.hypot(at(id).getX() - RALLY_X, at(id).getY() - SITE_Y);
		if (exitToo) {
			// shut in it gives up, and the order does not come back when the others are gone
			assertTrue(at(id).distance(SITE_X, SITE_Y) < 330, "got out to " + tell(at(id)));
		}
		else {
			// the place beside the point is chosen when the way is searched
			assertTrue((off > 20) && (off < 200), "stands " + off + " off");
		}
		return tell(at(id));
	}

	/** The rally point is taken by a unit that stands on it, and the hall is ringed by others too. */
	@Test
	void aRallyPointThatIsTaken() {
		final List<Executable> cases = new ArrayList<>();
		for (final boolean exitToo : new boolean[] { false, true }) {
			for (final boolean freed : new boolean[] { false, true }) {
				cases.add(() -> {
					final String end = blocked(exitToo, freed, 0);
					assertEquals(end, blocked(exitToo, freed, 1));
					assertEquals(end, blocked(exitToo, freed, 2));
				});
			}
		}
		assertAll(cases);
	}
}
