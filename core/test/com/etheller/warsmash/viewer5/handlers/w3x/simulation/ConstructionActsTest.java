package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** Whatever a script does to a building under construction or to its builder, for the four ways of building. */
class ConstructionActsTest extends BuildingTestWorld {
	private enum Act {
		NOTHING, CANCELLED, KILLED, REMOVED, GIVEN, GIVEN_THEN_CANCELLED, TYPE_CHANGED, TYPE_CHANGED_THEN_CANCELLED, PAUSED, HIDDEN,
		DAMAGED, DAMAGED_THEN_CANCELLED, MOVED, PROGRESS_100, PROGRESS_50, PROGRESS_0, PROGRESS_0_THEN_CANCELLED, INVULNERABLE, BUILDER_KILLED,
		BUILDER_REMOVED, BUILDER_STOPPED, BUILDER_SENT_AWAY, BUILDER_GIVEN, BUILDER_PAUSED, BUILDER_STUNNED,
		BUILDER_SHOWN, BUILDER_MOVED, BUILDER_TYPE_CHANGED, BUILDER_MADE_VULNERABLE, BOTH_GIVEN
	}

	/** At what event the script acts, what it does, and to whom. */
	private String at;
	private Act then;
	private int site;
	private final List<Integer> builders = new ArrayList<>();

	private int anyBuilding() {
		for (final CUnit unit : this.game.getUnits()) {
			if (unit.isBuilding()) {
				return unit.getHandleId();
			}
		}
		return 0;
	}

	private void start(final Race race) throws IOException {
		newGame();
		this.builders.clear();
		final CUnit builder = unit(race.worker, OWNER, SITE_X - 400, SITE_Y);
		this.builders.add(builder.getHandleId());
		this.site = startSite(race, builder).getHandleId();
	}

	@Override
	void onEvent(final String name, final CUnit unit) {
		if (name.equals(this.at)) {
			this.at = null;
			this.site = unit.getHandleId();
			act(this.then);
		}
	}

	private void act(final Act act) {
		final CUnit building = at(this.site);
		final CUnit builder = at(this.builders.get(0));
		switch (act) {
		case CANCELLED:
			building.order(this.game, OrderIds.cancel, null);
			break;
		case KILLED:
			building.kill(this.game);
			break;
		case REMOVED:
			script("RemoveUnit", handle(building));
			break;
		case BOTH_GIVEN:
			builder.changeOwner(this.game, OWNER + 1, true);
			// no break
		case GIVEN:
		case GIVEN_THEN_CANCELLED:
			building.changeOwner(this.game, OWNER + 1, true);
			break;
		case TYPE_CHANGED:
		case TYPE_CHANGED_THEN_CANCELLED:
			building.setTypeId(this.game, building.getTypeId().equals(TREE) ? LODGE : TREE, true);
			if (!building.isDead() && !building.isConstructing()) {
				// as what changes the type of a finished building does
				player(building.getPlayerIndex()).setUnitFoodMade(building, building.getUnitType().getFoodMade());
			}
			break;
		case PAUSED:
			script("PauseUnit", handle(building), BooleanJassValue.TRUE);
			break;
		case HIDDEN:
			script("ShowUnit", handle(building), BooleanJassValue.FALSE);
			break;
		case DAMAGED:
		case DAMAGED_THEN_CANCELLED:
			building.damage(this.game, building, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL, null,
					60);
			break;
		case MOVED:
			script("SetUnitPosition", handle(building), RealJassValue.of(SITE_X + 640), RealJassValue.of(SITE_Y));
			break;
		case PROGRESS_100:
			building.setConstructionPercent(this.game, 100);
			break;
		case PROGRESS_50:
			building.setConstructionPercent(this.game, 50);
			break;
		case PROGRESS_0:
		case PROGRESS_0_THEN_CANCELLED:
			building.setConstructionPercent(this.game, 0);
			break;
		case INVULNERABLE:
			script("SetUnitInvulnerable", handle(building), BooleanJassValue.TRUE);
			break;
		case BUILDER_KILLED:
			builder.kill(this.game);
			break;
		case BUILDER_REMOVED:
			script("RemoveUnit", handle(builder));
			break;
		case BUILDER_STOPPED:
			builder.order(this.game, OrderIds.stop, null);
			break;
		case BUILDER_SENT_AWAY:
			builder.order(this.game, OrderIds.move, new AbilityPointTarget(1000, 1000));
			break;
		case BUILDER_GIVEN:
			builder.changeOwner(this.game, OWNER + 1, true);
			break;
		case BUILDER_PAUSED:
			script("PauseUnit", handle(builder), BooleanJassValue.TRUE);
			break;
		case BUILDER_STUNNED:
			stun(builder);
			break;
		case BUILDER_SHOWN:
			script("ShowUnit", handle(builder), BooleanJassValue.TRUE);
			break;
		case BUILDER_MOVED:
			script("SetUnitPosition", handle(builder), RealJassValue.of(1000), RealJassValue.of(1000));
			break;
		case BUILDER_TYPE_CHANGED:
			builder.setTypeId(this.game, FOOTMAN, true);
			break;
		case BUILDER_MADE_VULNERABLE:
			script("SetUnitInvulnerable", handle(builder), BooleanJassValue.FALSE);
			break;
		default:
			break;
		}
	}

	private String state() {
		final StringBuilder state = new StringBuilder(money()).append(" | ").append(tell(at(this.site)));
		for (final int builder : this.builders) {
			state.append(" | ").append(tell(at(builder)));
		}
		return state.append(" | ").append(String.join(", ", this.told)).toString();
	}

	private String play(final Race race, final Act act, final int moment, final int loaded) throws IOException {
		final String when = race + " " + act + " at " + moment + " loaded " + loaded;
		start(race);
		run(moment);
		assertEquals("", accounts(), when + " before");
		if (loaded == 1) {
			saveAndLoad();
		}
		act(act);
		if (loaded == 2) {
			saveAndLoad();
		}
		run(1);
		assertEquals("", accounts(), when + " after a step");
		run(3);
		if (act.name().endsWith("_THEN_CANCELLED") && !isGone(at(this.site))) {
			at(this.site).order(this.game, OrderIds.cancel, null);
		}
		for (int step = 0; step < (2 * BUILD_TIME * SECOND); step++) {
			run(1);
			if ((step < 5) || ((step % 10) == 0)) {
				assertEquals("", accounts(), when + " step " + step);
			}
		}
		return state();
	}

	@ParameterizedTest
	@EnumSource(Act.class)
	void theAccountsAgree(final Act act) {
		final List<Executable> cases = new ArrayList<>();
		for (final Race race : Race.values()) {
			for (final int moment : new int[] { 0, 90, 190 }) {
				cases.add(() -> {
					final String state = play(race, act, moment, 0);
					assertEquals(state, play(race, act, moment, 1), race + " " + moment);
					assertEquals(state, play(race, act, moment, 2), race + " " + moment);
				});
			}
		}
		assertAll(cases);
	}

	/** The builder and the building after a script that did it in the middle of an event, and the ground when it is gone. */
	@ParameterizedTest
	@EnumSource(Act.class)
	void aScriptActsAtAnEvent(final Act act) {
		final List<Executable> cases = new ArrayList<>();
		for (final Race race : Race.values()) {
			for (final String event : new String[] { "construct_start", "construct_finish", "construct_cancel", "death" }) {
				cases.add(() -> {
					final String when = race + " " + act + " at " + event;
					newGame();
					this.builders.clear();
					final CUnit builder = unit(race.worker, OWNER, SITE_X - 400, SITE_Y);
					this.builders.add(builder.getHandleId());
					this.at = event;
					this.then = act;
					assertTrue(builder.order(this.game, race.building.getValue(), new AbilityPointTarget(SITE_X, SITE_Y)));
					this.site = 0;
					while (this.told.isEmpty()) {
						run(1);
						assertEquals("", accounts(), when + " begins");
					}
					this.site = anyBuilding();
					run(30);
					if ((event.equals("construct_cancel") || event.equals("death")) && (at(this.site) != null)) {
						at(this.site).order(this.game, OrderIds.cancel, null);
					}
					for (int step = 0; step < (2 * BUILD_TIME * SECOND); step++) {
						run(1);
						if ((step < 5) || ((step % 10) == 0)) {
							assertEquals("", accounts(), when + " step " + step);
						}
					}
					final boolean ended = (act == Act.KILLED) || (act == Act.REMOVED) || event.equals("death")
							|| event.equals("construct_cancel")
							|| ((act == Act.CANCELLED) && event.equals("construct_start"));
					if (ended || (act != Act.MOVED)) {
						assertEquals(!ended && (act != Act.HIDDEN), isClosed(SITE_X, SITE_Y), when + " ground");
					}
					assertEquals(ended, isGone(at(this.site)), when);
					if (!isGone(at(this.site)) && at(this.site).isConstructing()) {
						at(this.site).kill(this.game);
						run(1);
					}
					if ((act != Act.BUILDER_PAUSED) && (act != Act.BUILDER_STUNNED)) {
						assertEquals("", free(at(this.builders.get(0))), when);
					}
				});
			}
		}
		assertAll(cases);
	}
}
