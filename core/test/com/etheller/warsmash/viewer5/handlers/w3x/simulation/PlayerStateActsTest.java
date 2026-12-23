package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerStateEvent;

/** What a script sets of a player, while the player's buildings and units are at work. */
class PlayerStateActsTest extends BuildingTestWorld {
	private static final int OTHER = OWNER + 1;

	private enum Work {
		TRAINING, WAITING_FOR_FOOD, RESEARCHING, UPGRADING, BUILDING, TO_A_SITE, FIGHTING
	}

	private enum Act {
		MAXIMUM_NONE, MAXIMUM_NONE_AND_BACK, MAXIMUM_AS_IS, LEVEL_UP, LEVEL_UP_AND_DOWN, LEVEL_DOWN, LEVEL_TOO_HIGH,
		CAP_DOWN, CAP_DOWN_AND_UP, CAP_UP, CEILING_DOWN, CEILING_DOWN_AND_UP, CEILING_UP, HANDICAP, HANDICAP_AND_BACK,
		COLOR_AND_NAME
	}

	private int unit;
	private CPlayerStateEvent foodEvent;
	private Runnable foodScript;

	@Override
	void prepare() {
		super.prepare();
		this.foodScript = null;
		this.foodEvent = new CPlayerStateEvent(null, player(OWNER), null, CPlayerState.RESOURCE_FOOD_USED,
				CLimitOp.GREATER_THAN_OR_EQUAL, 0) {
			@Override
			public void fire(final CPlayer player, final TriggerExecutionScope scope) {
				if (PlayerStateActsTest.this.foodScript != null) {
					final Runnable script = PlayerStateActsTest.this.foodScript;
					PlayerStateActsTest.this.foodScript = null;
					script.run();
				}
			}
		};
		player(OWNER).addEvent(this.foodEvent);
	}

	@Override
	void notSavedToo(final Map<String, Object> notSaved) {
		super.notSavedToo(notSaved);
		notSaved.put("food listener", this.foodEvent);
	}

	private void fillFood() {
		for (int i = 0; player(OWNER).getFoodUsed() < player(OWNER).getFoodCap(); i++) {
			unit(Race.HUMAN.worker, OWNER, 600 + ((i % 8) * 100), 600 + ((i / 8) * 100));
		}
	}

	private void start(final Work work) throws IOException {
		newGame();
		CUnit main;
		switch (work) {
		case BUILDING:
			main = startSite(Race.NIGHT_ELF, unit(Race.NIGHT_ELF.worker, OWNER, SITE_X - 300, SITE_Y));
			break;
		case TO_A_SITE:
			main = unit(Race.HUMAN.worker, OWNER, SITE_X - 1500, SITE_Y);
			assertTrue(main.order(this.game, LODGE.getValue(), new AbilityPointTarget(SITE_X, SITE_Y)));
			break;
		case FIGHTING:
			main = unit(FOOTMAN, OWNER, SITE_X, SITE_Y);
			main.setLife(this.game, 370);
			break;
		default:
			main = unit(HALL, OWNER, SITE_X, SITE_Y);
			run(1);
			if (work == Work.RESEARCHING) {
				assertTrue(main.order(this.game, WISH.getValue(), null));
			}
			else if (work == Work.UPGRADING) {
				assertTrue(main.order(this.game, KEEP.getValue(), null));
			}
			else {
				assertTrue(main.order(this.game, FOOTMAN.getValue(), null));
				assertTrue(main.order(this.game, KNIGHT.getValue(), null));
				if (work == Work.WAITING_FOR_FOOD) {
					fillFood();
					run((UNIT_TIME + 1) * SECOND);
				}
			}
			break;
		}
		this.unit = main.getHandleId();
	}

	private void maximum(final int maximum) {
		for (final War3ID id : new War3ID[] { FOOTMAN, KNIGHT, KEEP, LODGE, TREE, WISH }) {
			player(OWNER).setTechtreeMaxAllowedByScript(this.game, id, maximum);
		}
		this.game.flushRequirementUpdates();
	}

	private void level(final int level) {
		player(OWNER).setTechResearchedByScript(this.game, WISH, level);
		this.game.flushRequirementUpdates();
	}

	private void set(final CPlayerState state, final int value) {
		player(OWNER).setPlayerState(this.game, state, value);
	}

	private void handicap(final float handicap) {
		player(OWNER).setHandicap(handicap);
		for (final CUnit owned : this.game.getUnitsIncludingNew()) {
			if (owned.getPlayerIndex() == OWNER) {
				owned.setHandicap(handicap);
			}
		}
	}

	private void act(final Act act) {
		final int cap = player(OWNER).getFoodCap();
		switch (act) {
		case MAXIMUM_NONE:
			maximum(0);
			break;
		case MAXIMUM_NONE_AND_BACK:
			maximum(0);
			maximum(-1);
			break;
		case MAXIMUM_AS_IS:
			maximum(1);
			break;
		case LEVEL_UP:
			level(1);
			break;
		case LEVEL_UP_AND_DOWN:
			level(2);
			level(0);
			break;
		case LEVEL_DOWN:
			level(-3);
			break;
		case LEVEL_TOO_HIGH:
			level(9);
			break;
		case CAP_DOWN:
			set(CPlayerState.RESOURCE_FOOD_CAP, 0);
			break;
		case CAP_DOWN_AND_UP:
			set(CPlayerState.RESOURCE_FOOD_CAP, 0);
			set(CPlayerState.RESOURCE_FOOD_CAP, cap);
			break;
		case CAP_UP:
			set(CPlayerState.RESOURCE_FOOD_CAP, cap + 1);
			set(CPlayerState.RESOURCE_FOOD_CAP, cap + 30);
			break;
		case CEILING_DOWN:
			set(CPlayerState.FOOD_CAP_CEILING, 0);
			break;
		case CEILING_DOWN_AND_UP:
			set(CPlayerState.FOOD_CAP_CEILING, 0);
			set(CPlayerState.FOOD_CAP_CEILING, 100);
			break;
		case CEILING_UP:
			set(CPlayerState.FOOD_CAP_CEILING, 300);
			break;
		case HANDICAP:
			handicap(0.5f);
			break;
		case HANDICAP_AND_BACK:
			handicap(0.5f);
			handicap(1f);
			break;
		default:
			player(OWNER).setName("somebody else");
			this.game.setColor(player(OWNER), com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerColor.VALUES[7]);
			break;
		}
	}

	/** The books without what the script itself wrote into the cap. */
	private void assertBooks(final int capByScript, final String when) {
		final int cap = player(OWNER).getFoodCap();
		TestObjects.set(player(OWNER), "foodCap", cap - capByScript);
		assertEquals("", accounts(), when);
		TestObjects.set(player(OWNER), "foodCap", cap);
	}

	private String state() {
		final StringBuilder state = new StringBuilder();
		for (final CUnit owned : allUnits()) {
			if (!owned.getTypeId().equals(Race.HUMAN.worker) || (owned.getHandleId() == this.unit)) {
				state.append(tell(owned)).append(" | ");
			}
		}
		return state.append(money()).append(" food ").append(player(OWNER).getFoodUsed()).append('/')
				.append(player(OWNER).getFoodCap()).append(" level ").append(player(OWNER).getTechtreeUnlocked(WISH))
				.append(" in progress ").append(player(OWNER).getTechtreeInProgress(WISH)).append(" told ").append(this.told)
				.toString();
	}

	private String play(final Work work, final Act act, final int wait, final int saved) throws IOException {
		final String when = work + " " + act + " at " + wait + " saved " + saved;
		start(work);
		run(wait);
		if (saved == 1) {
			saveAndLoad();
		}
		final int cap = player(OWNER).getFoodCap();
		act(act);
		final int capByScript = player(OWNER).getFoodCap() - cap;
		assertBooks(capByScript, when);
		if (saved == 2) {
			saveAndLoad();
		}
		for (int second = 0; second < 25; second++) {
			run(SECOND);
			assertBooks(capByScript, when + " second " + second);
		}
		return state();
	}

	@ParameterizedTest
	@EnumSource(Act.class)
	void theWorkGoesOnWithRightBooks(final Act act) {
		final List<Executable> cases = new ArrayList<>();
		for (final Work work : Work.values()) {
			for (final int wait : new int[] { 0, 1, 30, (UNIT_TIME * SECOND) - 1, UNIT_TIME * SECOND }) {
				cases.add(() -> {
					final String end = play(work, act, wait, 0);
					assertEquals(end, play(work, act, wait, 1), act + " " + work + " " + wait);
					assertEquals(end, play(work, act, wait, 2), act + " " + work + " " + wait);
				});
			}
		}
		assertAll(cases);
	}

	private enum SecondHall {
		KILLED, REMOVED, GIVEN, CANCELLED, ORDERED_MORE, CAP_LOWERED
	}

	/** Two halls wait for food; when the first gets it a script acts on the second, whose turn is next. */
	@ParameterizedTest
	@EnumSource(SecondHall.class)
	void aScriptActsBetweenTwoThatWaitForFood(final SecondHall act) throws IOException {
		for (int saved = 0; saved < 2; saved++) {
			newGame();
			final CUnit first = unit(HALL, OWNER, SITE_X, SITE_Y);
			final int second = unit(HALL, OWNER, SITE_X + 800, SITE_Y).getHandleId();
			run(1);
			for (final CUnit hall : List.of(first, at(second))) {
				assertTrue(hall.order(this.game, FOOTMAN.getValue(), null));
				assertTrue(hall.order(this.game, KNIGHT.getValue(), null));
			}
			fillFood();
			run((UNIT_TIME + 1) * SECOND);
			if (saved == 1) {
				saveAndLoad();
			}
			this.foodScript = () -> {
				final CUnit hall = at(second);
				switch (act) {
				case KILLED:
					hall.kill(this.game);
					break;
				case REMOVED:
					script("RemoveUnit", handle(hall));
					break;
				case GIVEN:
					hall.changeOwner(this.game, OTHER, true);
					break;
				case CANCELLED:
					hall.order(this.game, OrderIds.cancel, null);
					break;
				case ORDERED_MORE:
					hall.order(this.game, FOOTMAN.getValue(), null);
					break;
				default:
					set(CPlayerState.RESOURCE_FOOD_CAP, 1);
					break;
				}
			};
			final int cap = player(OWNER).getFoodCap();
			set(CPlayerState.RESOURCE_FOOD_CAP, cap + 40);
			run(1);
			for (int i = 0; i < 25; i++) {
				final int now = player(OWNER).getFoodCap();
				final int made = allUnits().stream()
						.filter(owned -> (owned.getPlayerIndex() == OWNER) && !isGone(owned)).mapToInt(CUnit::getFoodMade).sum();
				TestObjects.set(player(OWNER), "foodCap", FOOD_CAP + made);
				assertEquals("", accounts(), act + " saved " + saved + " second " + i);
				TestObjects.set(player(OWNER), "foodCap", now);
				run(SECOND);
			}
		}
	}
}
