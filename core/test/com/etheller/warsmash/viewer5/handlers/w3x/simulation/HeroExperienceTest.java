package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** The level, the experience, the attributes and the skills of a hero agree, whoever changes them and whatever it is in. */
class HeroExperienceTest extends HeroTestWorld {
	private enum State {
		ALIVE, SLAIN, DISSIPATED, IN_QUEUE, RISING, OTHER_TYPE, NO_HERO
	}

	private int hero;
	private int altar;
	private final List<Integer> levels = new ArrayList<>();

	private CAbilityHero data() {
		return at(this.hero).getHeroData();
	}

	private void gain(final int xp) {
		data().addXpUnscaled(this.game, at(this.hero), xp, false);
	}

	private void learn(final War3ID skill) {
		data().selectHeroSkill(this.game, at(this.hero), skill);
	}

	private void slay() {
		final CUnit unit = at(this.hero);
		unit.damage(this.game, unit(FOOTMAN, OWNER + 1, X + 60, Y), new CGenericDamageFlags(true, false), CAttackType.NORMAL,
				CDamageType.NORMAL, null, 100000);
	}

	private void onLevel(final Consumer<CUnit> script) {
		player(OWNER).addEvent(new CPlayerEvent(null, player(OWNER), null, JassGameEventsWar3.EVENT_PLAYER_HERO_LEVEL, null) {
			@Override
			public void fire(final CUnit unit, final TriggerExecutionScope scope) {
				HeroExperienceTest.this.levels.add(unit.getHeroData().getHeroLevel());
				script.accept(unit);
			}
		});
	}

	/** What does not fit together. */
	private String disagreement() {
		final CUnit unit = at(this.hero);
		final StringBuilder wrong = new StringBuilder();
		final int level = data().getHeroLevel();
		final int xp = data().getXp();
		if ((level < 1) || (level > MAX_LEVEL) || (xp < ((level - 1) * LEVEL_XP))
				|| (level == MAX_LEVEL ? xp != ((level - 1) * LEVEL_XP) : xp >= (level * LEVEL_XP))) {
			wrong.append(" level ").append(level).append(" with ").append(xp);
		}
		int learned = 0;
		for (final Object skill : data().getLearnedHeroAbilities()) {
			learned += ((com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility) skill).getLevel();
		}
		// Measured: a hero holds no more points than it has skill levels left, so it can have fewer than its levels gave.
		if (unit.getUnitType().isHero() && ((data().getSkillPoints() < 0)
				|| ((data().getSkillPoints() + learned) > Math.min(level, SKILL_LEVELS + 1)))) {
			wrong.append(" level ").append(level).append(" points ").append(data().getSkillPoints()).append(" learned ").append(learned);
		}
		if (unit.getUnitType().isHero()
				&& ((unit.getAbilityLevel(SKILL) + unit.getAbilityLevel(ULTIMATE)) != learned)) {
			wrong.append(" has not what it learned");
		}
		if ((unit.getAbilityLevel(SKILL) > ((level + 1) / 2)) || ((unit.getAbilityLevel(ULTIMATE) > 0) && (level < 6))) {
			wrong.append(" a skill above level ").append(level);
		}
		final int strength = 10 + (int) ((level - 1) * 2.5f);
		if (data().getStrength().getCurrent() != strength) {
			wrong.append(" strength ").append(data().getStrength().getCurrent()).append(" of ").append(strength);
		}
		if (unit.getMaximumLife() != (1000 + (25 * strength))) {
			wrong.append(" life ").append(unit.getMaximumLife()).append(" of ").append(1000 + (25 * strength));
		}
		if (unit.getLife() > unit.getMaximumLife()) {
			wrong.append(" too much life");
		}
		return wrong + heroBooks();
	}

	private void start(final State state) throws IOException {
		newGame();
		this.levels.clear();
		this.hero = unit(PALADIN, OWNER, X, Y).getHandleId();
		this.altar = unit(ALTAR, OWNER, X + 1024, Y).getHandleId();
		gain(320);
		learn(SKILL);
		learn(SKILL);
		run(1);
		assertEquals("", disagreement());
		switch (state) {
		case SLAIN:
			slay();
			break;
		case RISING:
			give(at(this.hero), shipped("generalPassives", "AOre", nextId(), EnumSet.noneOf(CTargetType.class), 0, 0, 240, 0, "2"));
			slay();
			break;
		case DISSIPATED:
		case IN_QUEUE:
			slay();
			run(GONE + 5);
			assertTrue(data().isAwaitingRevive());
			if (state == State.IN_QUEUE) {
				assertTrue(at(this.altar).order(this.game, OrderIds.revive, at(this.hero), false));
			}
			break;
		case OTHER_TYPE:
			at(this.hero).setTypeId(this.game, SEER, true);
			break;
		case NO_HERO:
			at(this.hero).setTypeId(this.game, FOOTMAN, true);
			break;
		default:
			break;
		}
		run(2);
	}

	/** Up and down in any order, in whatever the hero is, through loads, and then once more in the flesh. */
	@ParameterizedTest
	@EnumSource(State.class)
	void upAndDown(final State state) {
		final List<Runnable> steps = List.of(() -> gain(150), () -> learn(ULTIMATE),
				() -> data().stripLevels(this.game, at(this.hero), 2), () -> data().setHeroLevel(this.game, at(this.hero), 7, false),
				() -> learn(ULTIMATE), () -> learn(SKILL), () -> data().stripLevels(this.game, at(this.hero), 1),
				() -> data().setXp(this.game, at(this.hero), 650, false), () -> data().stripLevels(this.game, at(this.hero), 4),
				() -> data().setHeroLevel(this.game, at(this.hero), 99, false), () -> learn(ULTIMATE), () -> gain(5000),
				() -> data().stripLevels(this.game, at(this.hero), 99), () -> gain(99), () -> gain(1));
		final List<Executable> cases = new ArrayList<>();
		for (int loadedAt = -1; loadedAt < steps.size(); loadedAt += 2) {
			final int save = loadedAt;
			cases.add(() -> {
				start(state);
				for (int i = 0; i < steps.size(); i++) {
					final String when = state + " saved at " + save + " step " + i;
					if (i == save) {
						saveAndLoad();
					}
					final boolean dead = at(this.hero).isDead();
					steps.get(i).run();
					assertEquals("", disagreement(), when);
					assertEquals(dead, at(this.hero).isDead(), when);
				}
				if (state == State.NO_HERO) {
					at(this.hero).setTypeId(this.game, PALADIN, true);
				}
				run(4 * SECOND);
				if (at(this.hero).isDead()) {
					at(this.hero).reviveHeroAtPoint(this.game, X, Y, false);
				}
				assertEquals("", disagreement(), state + " saved at " + save + " back");
				assertEquals(2, data().getHeroLevel());
			});
		}
		assertAll(cases);
	}

	/** A script on the level event that changes the level itself. */
	@Test
	void levelEventsInsideLevelEvents() throws IOException {
		start(State.ALIVE);
		onLevel((unit) -> {
			assertEquals("", unit.getHeroData().getXp() >= (unit.getHeroData().getHeroLevel() * LEVEL_XP) ? "" : disagreement());
			if (unit.getHeroData().getHeroLevel() == 5) {
				unit.getHeroData().setHeroLevel(this.game, unit, 8, false);
			}
		});
		gain(LEVEL_XP * 2);
		assertEquals(List.of(5, 6, 7, 8), this.levels);
		assertEquals("", disagreement());

		start(State.ALIVE);
		onLevel((unit) -> {
			if ((unit.getHeroData().getHeroLevel() == 6) && (this.levels.size() < 4)) {
				unit.getHeroData().stripLevels(this.game, unit, 3);
				unit.getHeroData().addXpUnscaled(this.game, unit, 2 * LEVEL_XP, false);
			}
		});
		gain(LEVEL_XP * 4);
		assertEquals(List.of(5, 6, 4, 5), this.levels);
		assertEquals("", disagreement());
	}

	/** What a script does to the heroes on the event of the first of them. */
	@Test
	void aHeroGoneOnTheLevelEventOfAnother() throws IOException {
		for (int act = 0; act < 4; act++) {
			start(State.ALIVE);
			final CUnit[] near = { at(this.hero), unit(PALADIN, OWNER, X + 100, Y), unit(PALADIN, OWNER, X, Y + 100) };
			run(1);
			for (final CUnit unit : near) {
				unit.getHeroData().addXpUnscaled(this.game, unit, 95, false);
			}
			final int script = act;
			onLevel((unit) -> {
				for (final CUnit each : near) {
					if (each != unit) {
						switch (script) {
						case 0:
							each.kill(this.game);
							break;
						case 1:
							script("RemoveUnit", handle(each));
							break;
						case 2:
							each.getHeroData().setXpSuspended(true);
							break;
						default:
							each.changeOwner(this.game, OWNER + 1, true);
							break;
						}
					}
				}
			});
			final CUnit victim = unit(FOOTMAN, OWNER + 2, X, Y - 100);
			run(1);
			victim.damage(this.game, near[0], new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL, null,
					100000);
			run(3);
			assertEquals("", heroBooks(), "act " + act);
		}
	}

	private int[] xpAfterKill(final CUnit victim, final CUnit killer, final CUnit... heroes) {
		final int[] gained = new int[heroes.length];
		for (int i = 0; i < heroes.length; i++) {
			gained[i] = -heroes[i].getHeroData().getXp();
		}
		victim.damage(this.game, killer, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL, null, 100000);
		for (int i = 0; i < heroes.length; i++) {
			gained[i] += heroes[i].getHeroData().getXp();
		}
		return gained;
	}

	private void assertShares(final String when, final int[] gained, final int... expected) {
		assertEquals(java.util.Arrays.toString(expected), java.util.Arrays.toString(gained), when);
	}

	/** Those in range that are there to learn from it share the 40 points of the victim. */
	@Test
	void theLivingInRangeShare() throws IOException {
		newGame();
		final CUnit killer = unit(FOOTMAN, OWNER, X, Y);
		final CUnit[] heroes = { unit(PALADIN, OWNER, X + 60, Y), unit(SEER, OWNER, X, Y + 1000 + 300), unit(PALADIN, OWNER + 1, X, Y - 60) };
		run(1);
		assertShares("one in range", xpAfterKill(unit(FOOTMAN, OWNER + 3, X, Y + 200), killer, heroes), 40, 0, 0);
		assertShares("two in range", xpAfterKill(unit(FOOTMAN, OWNER + 3, X, Y + 600), killer, heroes), 20, 20, 0);
		player(OWNER).setAlliance(OWNER + 1, CAllianceType.SHARED_XP, true);
		assertShares("an ally's too", xpAfterKill(unit(FOOTMAN, OWNER + 3, X, Y + 600), killer, heroes), 13, 13, 13);
		heroes[2].getHeroData().setXpSuspended(true);
		assertShares("one suspended", xpAfterKill(unit(FOOTMAN, OWNER + 3, X, Y + 600), killer, heroes), 20, 20, 0);
		final CUnit image = CIllusions.create(this.game, heroes[0], OWNER, X + 60, Y + 60, 0, 1, 1, 60, SKILL);
		run(1);
		assertShares("an illusion takes none", xpAfterKill(unit(FOOTMAN, OWNER + 3, X, Y + 600), killer, heroes[0], heroes[1], image), 20,
				20, 0);
		assertShares("nor does its hand change it", xpAfterKill(unit(FOOTMAN, OWNER + 3, X, Y + 600), image, heroes), 20, 20, 0);
		assertShares("an illusion gives none", xpAfterKill(CIllusions.create(this.game, heroes[2], OWNER + 3, X, Y + 600, 0, 1, 1, 60,
				SKILL), killer, heroes), 0, 0, 0);
		assertShares("one's own gives none", xpAfterKill(unit(FOOTMAN, OWNER, X, Y + 600), killer, heroes), 0, 0, 0);
		TestObjects.set(this.game.getGameplayConstants(), "summonedKillFactor", 0.5f);
		final CUnit summoned = unit(FOOTMAN, OWNER + 3, X, Y + 600);
		summoned.addClassification(CUnitClassification.SUMMONED);
		assertShares("half for a summoned one", xpAfterKill(summoned, killer, heroes), 10, 10, 0);
		heroes[1].kill(this.game);
		assertShares("the dead take none", xpAfterKill(unit(FOOTMAN, OWNER + 3, X, Y + 600), killer, heroes), 40, 0, 0);
		assertEquals("", heroBooks());
	}

	/** One at the top takes no share of the others, however far above the top a script wants it. */
	@Test
	void aHeroAtTheTopTakesNoShare() throws IOException {
		newGame();
		final CUnit killer = unit(FOOTMAN, OWNER, X, Y);
		final CUnit[] heroes = { unit(PALADIN, OWNER, X + 60, Y), unit(SEER, OWNER, X, Y + 60) };
		run(1);
		heroes[0].getHeroData().setHeroLevel(this.game, heroes[0], 50, false);
		assertEquals(MAX_LEVEL, heroes[0].getHeroData().getHeroLevel());
		assertShares("the other takes all", xpAfterKill(unit(FOOTMAN, OWNER + 3, X, Y + 200), killer, heroes), 0, 40);
		TestObjects.set(this.game.getGameplayConstants(), "maxLevelHeroesDrainExp", true);
		assertShares("unless the map says so", xpAfterKill(unit(FOOTMAN, OWNER + 3, X, Y + 200), killer, heroes), 0, 20);
	}
}
