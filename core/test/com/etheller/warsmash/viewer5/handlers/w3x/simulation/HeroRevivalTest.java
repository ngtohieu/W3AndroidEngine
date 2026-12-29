package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.value.BooleanJassValue;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

/** Two dead heroes on their way back, and what a script or the player does to them and to their altar meanwhile. */
class HeroRevivalTest extends HeroTestWorld {
	private enum Moment {
		DYING, DISSIPATED, FIRST_IN_QUEUE, SECOND_IN_QUEUE, WAITING_FOR_FOOD
	}

	private enum Act {
		NOTHING, REVIVED, RESURRECTED, REMOVED, GIVEN, TYPE_CHANGED, MADE_A_UNIT, LEVEL_GAINED, LEVELS_STRIPPED, AWAKENED, REVIVED_AND_SLAIN,
		ALTAR_KILLED, ALTAR_REMOVED, ALTAR_GIVEN, ALTAR_UPGRADED, ALTAR_CHANGED, FIRST_CANCELLED, ALL_CANCELLED, ALTAR_PAUSED,
		PLAYER_GONE_HEROES_FIRST, PLAYER_GONE_ALTARS_FIRST
	}

	private int hero;
	private int other;
	private int altar;
	private int spare;
	private String before;

	private boolean revive(final int altarId, final int heroId) {
		return at(altarId).order(this.game, OrderIds.revive, at(heroId), false);
	}

	private String kept(final int id) {
		final CUnit unit = at(id);
		final StringBuilder kept = new StringBuilder(unit.getHeroData().getProperName());
		kept.append(' ').append(unit.getHeroData().getHeroLevel()).append(' ').append(unit.getHeroData().getXp());
		kept.append(' ').append(unit.getHeroData().getSkillPoints());
		kept.append(' ').append(unit.getAbilityLevel(SKILL)).append(' ').append(unit.getMaximumLife());
		for (int i = 0; i < 6; i++) {
			final CItem item = unit.getInventoryData().getItemInSlot(i);
			kept.append(' ').append(item == null ? "-" : item.getHandleId() + "x" + item.getCharges());
		}
		return kept.append(unit.getCooldownRemainingTicks(this.game, SKILL) > 0 ? " cooling" : "").toString();
	}

	private void start(final Moment moment) throws IOException {
		newGame();
		final CUnit first = unit(PALADIN, OWNER, X, Y);
		final CUnit second = unit(PALADIN, OWNER, X + 200, Y);
		this.hero = first.getHandleId();
		this.other = second.getHandleId();
		this.altar = unit(ALTAR, OWNER, X + 1024, Y).getHandleId();
		this.spare = unit(ALTAR, OWNER, X + 2048, Y).getHandleId();
		first.getHeroData().addXp(this.game, first, 3 * LEVEL_XP, false);
		first.getHeroData().selectHeroSkill(this.game, first, SKILL);
		first.getHeroData().selectHeroSkill(this.game, first, SKILL);
		first.beginCooldown(this.game, SKILL, 500);
		first.getInventoryData().giveItem(this.game, first, item(POTION, X, Y), 2, false);
		run(1);
		assertEquals("", heroBooks());
		first.kill(this.game);
		second.kill(this.game);
		this.before = kept(this.hero);
		run(3);
		if (moment == Moment.DYING) {
			return;
		}
		run((DEATH + FLESH + BONES) * SECOND + 3);
		assertTrue(first.getHeroData().isAwaitingRevive() && second.getHeroData().isAwaitingRevive());
		switch (moment) {
		case WAITING_FOR_FOOD:
			player(OWNER).setFoodCap(HERO_FOOD - 1);
			at(this.altar).queueRevivingHero(this.game, first);
			at(this.altar).queueRevivingHero(this.game, second);
			break;
		case FIRST_IN_QUEUE:
			assertTrue(revive(this.altar, this.hero));
			assertTrue(revive(this.altar, this.other));
			break;
		case SECOND_IN_QUEUE:
			assertTrue(revive(this.altar, this.other));
			assertTrue(revive(this.altar, this.hero));
			break;
		default:
			break;
		}
		run(5);
	}

	private void act(final Act act) {
		final CUnit unit = at(this.hero);
		final CUnit building = at(this.altar);
		switch (act) {
		case REVIVED:
			unit.reviveHeroAtPoint(this.game, X, Y + 500, false);
			break;
		case REVIVED_AND_SLAIN:
			unit.reviveHeroAtPoint(this.game, X, Y + 500, false);
			assertEquals("", heroBooks(), "revived");
			unit.kill(this.game);
			break;
		case RESURRECTED:
			script("ResurrectUnit", handle(unit));
			break;
		case REMOVED:
			script("RemoveUnit", handle(unit));
			break;
		case GIVEN:
			unit.changeOwner(this.game, OWNER + 1, true);
			break;
		case TYPE_CHANGED:
			unit.setTypeId(this.game, SEER, true);
			break;
		case MADE_A_UNIT:
			unit.setTypeId(this.game, FOOTMAN, true);
			break;
		case LEVEL_GAINED:
			unit.getHeroData().setHeroLevel(this.game, unit, 6, false);
			break;
		case LEVELS_STRIPPED:
			unit.getHeroData().stripLevels(this.game, unit, 9);
			break;
		case AWAKENED:
			at(this.spare).order(this.game, OrderIds.awaken, unit, false);
			break;
		case ALTAR_KILLED:
			building.kill(this.game);
			break;
		case ALTAR_REMOVED:
			script("RemoveUnit", handle(building));
			break;
		case ALTAR_GIVEN:
			building.changeOwner(this.game, OWNER + 1, true);
			break;
		case ALTAR_UPGRADED:
			CUnitProduction.beginUpgrade(building, this.game, GREAT_ALTAR);
			break;
		case ALTAR_CHANGED:
			building.setTypeId(this.game, GREAT_ALTAR, true);
			break;
		case FIRST_CANCELLED:
			building.cancelBuildQueueItem(this.game, 0);
			break;
		case ALL_CANCELLED:
			building.cancelBuildQueueItem(this.game, 1);
			building.cancelBuildQueueItem(this.game, 0);
			break;
		// What the rules of a map do with the units of a player that leaves or is defeated.
		case PLAYER_GONE_HEROES_FIRST:
			for (final int id : new int[] { this.hero, this.other, this.altar, this.spare }) {
				at(id).changeOwner(this.game, OWNER + 1, true);
			}
			break;
		case PLAYER_GONE_ALTARS_FIRST:
			for (final int id : new int[] { this.altar, this.spare, this.other, this.hero }) {
				at(id).changeOwner(this.game, OWNER + 1, true);
			}
			break;
		case ALTAR_PAUSED:
			building.setPaused(true, this.game);
			break;
		default:
			break;
		}
	}

	@ParameterizedTest
	@EnumSource(Act.class)
	void everyHeroIsInOnePlace(final Act act) {
		final List<Executable> cases = new ArrayList<>();
		for (final Moment moment : Moment.values()) {
			for (int loaded = 0; loaded < 3; loaded++) {
				final int save = loaded;
				cases.add(() -> check(act, moment, save));
			}
		}
		assertAll(cases);
	}

	private void check(final Act act, final Moment moment, final int loaded) throws IOException {
		final String when = act + " " + moment + " loaded " + loaded;
		start(moment);
		if (loaded == 1) {
			saveAndLoad();
		}
		assertEquals("", heroBooks(), when + " before");
		act(act);
		if ((act == Act.AWAKENED) && (moment == Moment.DISSIPATED)) {
			assertFalse(at(this.hero).isDead(), when);
		}
		assertEquals("", heroBooks(), when + " at once");
		if (loaded == 2) {
			run(1);
			saveAndLoad();
		}
		for (int step = 0; step < 30; step++) {
			run(1);
			assertEquals("", heroBooks(), when + " step " + step);
		}
		player(OWNER).setFoodCap(100);
		if ((act == Act.ALTAR_PAUSED) && (at(this.altar) != null)) {
			at(this.altar).setPaused(false, this.game);
		}
		for (int step = 0; step < 8 * REVIVAL * SECOND; step++) {
			run(1);
			assertEquals("", heroBooks(), when + " later " + step);
		}
		run((DEATH + FLESH + BONES) * SECOND + 3);
		// Whoever is still dead comes back at the other altar.
		at(this.spare).changeOwner(this.game, at(this.other).getPlayerIndex(), false);
		if (at(this.other).isDead()) {
			assertTrue(revive(this.spare, this.other), when);
			// an altar that is given away revives nobody any more
			run(2 * REVIVAL * SECOND + 10);
		}
		if ((at(this.hero) != null) && at(this.hero).isDead() && at(this.hero).getUnitType().isHero()) {
			at(this.spare).changeOwner(this.game, at(this.hero).getPlayerIndex(), false);
			assertTrue(revive(this.spare, this.hero), when);
		}
		run(4 * REVIVAL * SECOND + 10);
		assertEquals("", heroBooks(), when);
		assertFalse(at(this.other).isDead(), when);
		if ((act == Act.REMOVED) || (act == Act.MADE_A_UNIT)) {
			assertEquals(null, at(this.hero), when);
			return;
		}
		assertNotNull(at(this.hero), when);
		assertFalse(at(this.hero).isDead(), when);
		if ((act != Act.LEVEL_GAINED) && (act != Act.LEVELS_STRIPPED) && (act != Act.TYPE_CHANGED)) {
			assertEquals(this.before, kept(this.hero), when);
		}
	}

	/** Each saves it once, one at a time, and then it is dead and an altar takes it. */
	@Test
	void anAnkhAndReincarnationDoNotGoTogether() throws IOException {
		for (int loadedAt = 0; loadedAt < 5; loadedAt++) {
			newGame();
			final int id = unit(PALADIN, OWNER, X, Y).getHandleId();
			this.altar = unit(ALTAR, OWNER, X + 1024, Y).getHandleId();
			final CItem ankh = item(POTION, X, Y);
			ankh.setCharges(1);
			assertEquals(0, at(id).getInventoryData().giveItem(this.game, at(id), ankh, false));
			final CAbility ofAnkh = shipped("generalPassives", "AIrc", nextId(), EnumSet.noneOf(CTargetType.class), 0, 0, 0, 0, "1",
					"500", "-1");
			ofAnkh.setItemAbility(ankh, 0);
			give(at(id), ofAnkh);
			give(at(id), shipped("generalPassives", "AOre", nextId(), EnumSet.noneOf(CTargetType.class), 0, 0, 240, 0, "1"));
			run(2);
			for (int death = 0; death < 3; death++) {
				final String when = "death " + death + " loaded at " + loadedAt;
				at(id).kill(this.game);
				run(5);
				if (death == loadedAt) {
					saveAndLoad();
				}
				assertEquals(death < 2, at(id).isFalseDeath(), when);
				assertEquals("", heroBooks(), when);
				run(2 * SECOND);
				if (death == (loadedAt - 3)) {
					saveAndLoad();
				}
				assertEquals(death == 2, at(id).isDead(), when);
				assertEquals("", heroBooks(), when);
			}
			run(GONE);
			assertTrue(revive(this.altar, id));
			run(REVIVAL * SECOND + 2);
			assertFalse(at(id).isDead());
			assertEquals("", heroBooks());
		}
	}

	/** A script on the event of the altar beginning brings the hero back itself, or does away with it or the altar. */
	@Test
	void whatAScriptDoesAsTheAltarBegins() throws IOException {
		for (int act = 0; act < 4; act++) {
			for (int second = 0; second < 2; second++) {
				start(Moment.DISSIPATED);
				final int script = act;
				final boolean[] done = new boolean[1];
				player(OWNER).addEvent(
						new CPlayerEvent(null, player(OWNER), null, JassGameEventsWar3.EVENT_PLAYER_HERO_REVIVE_START, null) {
							@Override
							public void fire(final CUnit unit, final TriggerExecutionScope scope) {
								if (done[0] || (unit.getHandleId() != HeroRevivalTest.this.hero)) {
									return;
								}
								done[0] = true;
								switch (script) {
								case 0:
									unit.reviveHeroAtPoint(HeroRevivalTest.this.game, X, Y, false);
									break;
								case 1:
									script("RemoveUnit", handle(unit));
									break;
								case 2:
									at(HeroRevivalTest.this.altar).kill(HeroRevivalTest.this.game);
									break;
								default:
									at(HeroRevivalTest.this.altar).cancelBuildQueueItem(HeroRevivalTest.this.game, 0);
									break;
								}
							}
						});
				final String when = "act " + act + " second " + second;
				if (second == 1) {
					assertTrue(revive(this.altar, this.other));
				}
				assertTrue(revive(this.altar, this.hero), when);
				if (second == 0) {
					assertTrue(done[0], when);
				}
				assertEquals("", heroBooks(), when);
				for (int step = 0; step < 6 * REVIVAL * SECOND; step++) {
					run(1);
					assertEquals("", heroBooks(), when + " step " + step);
				}
				assertTrue(done[0], when);
				assertEquals(script != 0, (at(this.hero) == null) || at(this.hero).isDead(), when);
				if (second == 1) {
					assertFalse(at(this.other).isDead(), when);
				}
			}
		}
	}

	/** Both natives leave alone a hero that is no longer in the game. */
	@Test
	void aHeroThatIsGoneIsNotRevivedAtALocation() throws Exception {
		start(Moment.DISSIPATED);
		final CUnit gone = at(this.hero);
		script("RemoveUnit", handle(gone));
		run(2);
		assertEquals(null, at(this.hero));
		final Class<?> type = Class.forName("com.etheller.warsmash.parsers.jass.CampaignNatives");
		for (final CUnit unit : List.of(gone, at(this.other))) {
			final Object natives = TestObjects.allocate(type);
			final JassProgram program = new JassProgram();
			TestObjects.set(natives, "program", program);
			TestObjects.set(natives, "globals", program.getGlobalScope());
			TestObjects.set(natives, "simulation", this.game);
			final Object revived = script(program, natives, "registerUnits", "ReviveHeroLoc", handle(unit),
					handle(new AbilityPointTarget(X, Y)), BooleanJassValue.FALSE);
			assertEquals(unit == gone ? BooleanJassValue.FALSE : BooleanJassValue.TRUE, revived);
			run(1);
			assertEquals("", heroBooks());
		}
	}
}
