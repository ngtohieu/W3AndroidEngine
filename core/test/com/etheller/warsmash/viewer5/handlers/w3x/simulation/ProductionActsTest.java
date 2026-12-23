package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityQueue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** Whatever a script does to a building that is becoming the next one, researches or trains. */
class ProductionActsTest extends BuildingTestWorld {
	private enum Work {
		UPGRADE(KEEP), RESEARCH(WISH), TRAIN(FOOTMAN, KNIGHT, FOOTMAN), RESEARCH_THEN_TRAIN(WISH, FOOTMAN),
		TRAIN_THEN_RESEARCH(FOOTMAN, WISH);

		private final War3ID[] orders;

		Work(final War3ID... orders) {
			this.orders = orders;
		}
	}

	private enum Act {
		NOTHING, CANCELLED, ALL_CANCELLED, FIRST_CANCELLED, KILLED, REMOVED, GIVEN, GIVEN_THEN_CANCELLED, GIVEN_THEN_KILLED, TYPE_CHANGED,
		TYPE_CHANGED_THEN_CANCELLED, MADE_A_UNIT, PAUSED, STUNNED, SILENCED, HIDDEN, DAMAGED, MOVED, INVULNERABLE, PROGRESS_100,
		PROGRESS_0, LEVEL_GIVEN, LEVELS_GIVEN, LEVEL_TAKEN, SILENCED_THEN_KILLED, SILENCED_THEN_CANCELLED, MADE_A_UNIT_THEN_KILLED, MONEY_GONE, ASKED_FOR_MORE
	}

	private String at;
	private Act then = Act.NOTHING;
	private int building;

	private void start(final Work work) throws IOException {
		newGame();
		this.told.clear();
		this.building = unit(HALL, OWNER, SITE_X, SITE_Y).getHandleId();
		run(1);
		assertEquals("", accounts());
		for (final War3ID order : work.orders) {
			final boolean ordered = at(this.building).order(this.game, order.getValue(), null);
			assertTrue(ordered || (this.then != Act.NOTHING), work + " " + order);
		}
	}

	@Override
	void onEvent(final String name, final CUnit unit) {
		if (name.equals(this.at)) {
			this.at = null;
			act(this.then);
		}
	}

	private void act(final Act act) {
		final CUnit unit = at(this.building);
		if (unit == null) {
			return;
		}
		switch (act) {
		case CANCELLED:
			unit.order(this.game, OrderIds.cancel, null);
			break;
		case ALL_CANCELLED:
			for (int i = 0; i < 4; i++) {
				unit.order(this.game, OrderIds.cancel, null);
			}
			break;
		case FIRST_CANCELLED:
			unit.cancelBuildQueueItem(this.game, 0);
			break;
		case KILLED:
			unit.kill(this.game);
			break;
		case REMOVED:
			script("RemoveUnit", handle(unit));
			break;
		case GIVEN:
		case GIVEN_THEN_CANCELLED:
		case GIVEN_THEN_KILLED:
			unit.changeOwner(this.game, OWNER + 1, true);
			break;
		case TYPE_CHANGED:
		case TYPE_CHANGED_THEN_CANCELLED:
		case MADE_A_UNIT:
		case MADE_A_UNIT_THEN_KILLED:
			unit.setTypeId(this.game, act.name().startsWith("MADE_A_UNIT") ? LODGE : CASTLE, true);
			if (!unit.isDead()) {
				player(unit.getPlayerIndex()).setUnitFoodMade(unit, unit.getUnitType().getFoodMade());
			}
			break;
		case PAUSED:
			script("PauseUnit", handle(unit), BooleanJassValue.TRUE);
			break;
		case STUNNED:
			stun(unit);
			break;
		case SILENCED:
		case SILENCED_THEN_KILLED:
		case SILENCED_THEN_CANCELLED:
			if (unit.getFirstAbilityOfType(CAbilityQueue.class) != null) {
				unit.getFirstAbilityOfType(CAbilityQueue.class).setDisabled(true, CAbilityDisableType.TRIGGER);
			}
			break;
		case HIDDEN:
			script("ShowUnit", handle(unit), BooleanJassValue.FALSE);
			break;
		case DAMAGED:
			unit.damage(this.game, unit, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL, null, 60);
			break;
		case MOVED:
			script("SetUnitPosition", handle(unit), RealJassValue.of(SITE_X + 640), RealJassValue.of(SITE_Y));
			break;
		case INVULNERABLE:
			script("SetUnitInvulnerable", handle(unit), BooleanJassValue.TRUE);
			break;
		case PROGRESS_100:
		case PROGRESS_0:
			if (unit.isUpgrading()) {
				unit.setConstructionPercent(this.game, act == Act.PROGRESS_100 ? 100 : 0);
			}
			break;
		case LEVEL_GIVEN:
			player(OWNER).addTechResearchedByScript(this.game, WISH, 1);
			break;
		case LEVELS_GIVEN:
			player(OWNER).addTechResearchedByScript(this.game, WISH, 2);
			break;
		case LEVEL_TAKEN:
			player(OWNER).setTechResearchedByScript(this.game, WISH, 0);
			break;
		case MONEY_GONE:
			player(OWNER).setGold(0);
			player(OWNER).setLumber(0);
			break;
		case ASKED_FOR_MORE:
			unit.order(this.game, CASTLE.getValue(), null);
			unit.order(this.game, KEEP.getValue(), null);
			unit.order(this.game, WISH.getValue(), null);
			unit.order(this.game, KNIGHT.getValue(), null);
			break;
		default:
			break;
		}
	}

	private String state() {
		int footmen = 0;
		int knights = 0;
		for (final CUnit unit : allUnits()) {
			footmen += unit.getTypeId().equals(FOOTMAN) ? 1 : 0;
			knights += unit.getTypeId().equals(KNIGHT) ? 1 : 0;
		}
		return money() + " | " + tell(at(this.building)) + " | " + footmen + " footmen " + knights + " knights wishes "
				+ player(OWNER).getTechtreeUnlocked(WISH) + "," + player(OWNER + 1).getTechtreeUnlocked(WISH) + " | "
				+ String.join(", ", this.told);
	}

	private String play(final Work work, final Act act, final int moment, final int loaded) throws IOException {
		final String when = work + " " + act + " at " + moment + " loaded " + loaded;
		start(work);
		this.then = act;
		run(moment);
		assertEquals("", accounts(), when + " before");
		if (loaded == 1) {
			saveAndLoad();
		}
		act(act);
		if (loaded == 2) {
			saveAndLoad();
		}
		if (act != Act.REMOVED) {
			assertEquals("", accounts(), when + " at once");
		}
		run(4);
		then(act);
		for (int step = 0; step < (20 * SECOND); step++) {
			run(1);
			if ((step < 5) || ((step % 5) == 0)) {
				assertEquals("", accounts(), when + " step " + step);
			}
		}
		return state();
	}

	private void then(final Act act) {
		final CUnit unit = at(this.building);
		if (isGone(unit)) {
			return;
		}
		if (act.name().endsWith("_THEN_CANCELLED")) {
			unit.order(this.game, OrderIds.cancel, null);
		}
		else if (act.name().endsWith("_THEN_KILLED")) {
			unit.kill(this.game);
		}
	}

	@ParameterizedTest
	@EnumSource(Act.class)
	void theAccountsAgree(final Act act) {
		final List<Executable> cases = new ArrayList<>();
		for (final Work work : Work.values()) {
			for (final int moment : new int[] { 0, 45, (UNIT_TIME * SECOND) - 1 }) {
				cases.add(() -> {
					final String state = play(work, act, moment, 0);
					assertEquals(state, play(work, act, moment, 1), work + " " + moment);
					assertEquals(state, play(work, act, moment, 2), work + " " + moment);
				});
			}
		}
		assertAll(cases);
	}

	@ParameterizedTest
	@EnumSource(Act.class)
	void aScriptActsAtAnEvent(final Act act) {
		final List<Executable> cases = new ArrayList<>();
		for (final Work work : Work.values()) {
			for (final String kind : new String[] { "upgrade", "research", "train" }) {
				for (final String event : new String[] { "_start", "_finish", "_cancel", "death" }) {
					if (!work.name().contains(kind.toUpperCase()) || (event.equals("death") && !work.name().startsWith(kind.toUpperCase()))) {
						continue;
					}
					cases.add(() -> {
						final String name = event.equals("death") ? event : kind + event;
						final String when = work + " " + act + " at " + name;
						this.at = name;
						this.then = act;
						start(work);
						if (act != Act.REMOVED) {
							assertEquals("", accounts(), when + " started");
						}
						run(30);
						if (event.equals("_cancel")) {
							for (int i = 0; i < 4; i++) {
								at(this.building).order(this.game, OrderIds.cancel, null);
							}
						}
						else if (event.equals("death")) {
							at(this.building).kill(this.game);
						}
						then(act);
						for (int step = 0; step < (20 * SECOND); step++) {
							run(1);
							if ((step < 5) || ((step % 5) == 0) || ((step > 45) && (step < 52))) {
								assertEquals("", accounts(), when + " step " + step);
							}
						}
					});
				}
			}
		}
		assertAll(cases);
	}

	private enum SacrificeAct {
		NOTHING, CANCELLED, PIT_KILLED, PIT_REMOVED, PIT_GIVEN, PIT_GIVEN_THEN_CANCELLED, ACOLYTE_KILLED, ACOLYTE_KILLED_THEN_CANCELLED,
		ACOLYTE_REMOVED, ACOLYTE_REMOVED_THEN_CANCELLED, ACOLYTE_REMOVED_THEN_PIT_KILLED, ACOLYTE_GIVEN, ACOLYTE_GIVEN_THEN_CANCELLED, ACOLYTE_SHOWN
	}

	@ParameterizedTest
	@EnumSource(SacrificeAct.class)
	void aScriptActsDuringASacrifice(final SacrificeAct act) throws IOException {
		String first = null;
		for (int loaded = 0; loaded < 3; loaded++) {
			newGame();
			this.told.clear();
			this.building = unit(HALL, OWNER, SITE_X, SITE_Y).getHandleId();
			final int acolyte = unit(Race.UNDEAD.worker, OWNER, SITE_X + 400, SITE_Y).getHandleId();
			run(1);
			at(this.building).queueSacrificingUnit(this.game, KNIGHT, at(acolyte));
			run(20);
			if (loaded == 1) {
				saveAndLoad();
			}
			final CUnit pit = at(this.building);
			final CUnit inside = at(acolyte);
			assertTrue(inside.isHidden());
			if (act == SacrificeAct.PIT_KILLED) {
				pit.kill(this.game);
			}
			else if (act == SacrificeAct.PIT_REMOVED) {
				this.game.removeUnit(pit);
			}
			else if (act.name().startsWith("PIT_GIVEN")) {
				pit.changeOwner(this.game, OWNER + 1, true);
			}
			else if (act.name().startsWith("ACOLYTE_KILLED")) {
				inside.kill(this.game);
			}
			else if (act.name().startsWith("ACOLYTE_REMOVED")) {
				this.game.removeUnit(inside);
			}
			else if (act.name().startsWith("ACOLYTE_GIVEN")) {
				inside.changeOwner(this.game, OWNER + 1, true);
			}
			else if (act == SacrificeAct.ACOLYTE_SHOWN) {
				inside.setHidden(false);
			}
			if (loaded == 2) {
				saveAndLoad();
			}
			run(2);
			final String when = act + " loaded " + loaded;
			assertEquals("", accounts(), when);
			if (act.name().endsWith("CANCELLED")) {
				at(this.building).order(this.game, OrderIds.cancel, null);
			}
			else if (act.name().endsWith("THEN_PIT_KILLED")) {
				at(this.building).kill(this.game);
			}
			for (int step = 0; step < (6 * SECOND); step++) {
				run(1);
				assertEquals("", accounts(), when);
			}
			if (act.name().startsWith("ACOLYTE_REMOVED")) {
				assertTrue(inside.isHidden(), when);
			}
			final String state = state() + " | " + tell(at(acolyte)) + free(at(acolyte));
			assertEquals("", free(at(acolyte)), when);
			if (first == null) {
				first = state;
			}
			assertEquals(first, state, when);
		}
	}

	/** What was begun while its requirement was there goes on without it; what is ordered later is refused. */
	@Test
	void theRequirementIsLostMeanwhile() throws IOException {
		final List<CUnitTypeRequirement> lodge = List.of(new CUnitTypeRequirement(LODGE, 1));
		for (final War3ID type : new War3ID[] { KEEP, FOOTMAN, KNIGHT }) {
			TestObjects.set(this.types.get(type), "requirements", new ArrayList<>(lodge));
		}
		for (final Work work : new Work[] { Work.UPGRADE, Work.TRAIN }) {
			for (int loaded = 0; loaded < 2; loaded++) {
				newGame();
				this.building = unit(HALL, OWNER, SITE_X, SITE_Y).getHandleId();
				run(1);
				assertFalse(at(this.building).order(this.game, work.orders[0].getValue(), null));
				final int required = unit(LODGE, OWNER, SITE_X + 700, SITE_Y).getHandleId();
				this.game.getPlayer(OWNER).fireRequirementUpdateForAbilities(this.game, false);
				run(1);
				for (final War3ID order : work.orders) {
					assertTrue(at(this.building).order(this.game, order.getValue(), null));
				}
				run(30);
				at(required).kill(this.game);
				if (loaded == 1) {
					saveAndLoad();
				}
				for (int step = 0; step < (15 * SECOND); step++) {
					run(1);
					assertEquals("", accounts(), work + " " + step);
				}
				final String state = state();
				assertTrue(work == Work.UPGRADE ? state.contains("upgrade_finish hkee") : state.contains("2 footmen 1 knights"), state);
				assertFalse(at(this.building).order(this.game, FOOTMAN.getValue(), null));
			}
		}
	}

	/** The stand after a finish event covers neither the end of the building nor the start of its next upgrade. */
	@Test
	void theFinishEventsAnimationStays() throws IOException {
		for (final Act act : new Act[] { Act.NOTHING, Act.ASKED_FOR_MORE, Act.KILLED }) {
			this.at = null;
			start(Work.UPGRADE);
			final List<Object> shown = new ArrayList<>();
			at(this.building).setUnitAnimationListener((CUnitAnimationListener) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { CUnitAnimationListener.class }, (proxy, method, args) -> {
						if (method.getName().equals("playAnimation") && (args[1] instanceof PrimaryTag)) {
							shown.add(args[1]);
						}
						return method.getReturnType() == boolean.class ? (Object) false : null;
					}));
			shown.clear();
			this.at = "upgrade_finish";
			this.then = act;
			while (this.at != null) {
				run(1);
			}
			assertEquals(act == Act.NOTHING ? List.of(PrimaryTag.STAND)
					: act == Act.KILLED ? List.of() : List.of(PrimaryTag.BIRTH), shown, act.name());
		}
	}
}
