package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** Which creep camp the computer player goes for, and the creep it is named by. */
class CreepCampChoiceTest {
	private static final int QUALIFIED = AIMapKnowledge.QUALIFIED;
	private static final int TOO_WEAK = AIMapKnowledge.TOO_WEAK;
	private static final int REFUSED = AIMapKnowledge.REFUSED;

	/** A creep on open ground; an invisible one is seen only when the test says so. */
	private static final class Creep extends CUnit {
		private byte invisible;
		private boolean seen;
		private boolean revealed;
		private boolean hidden;
		private boolean invulnerable;

		Creep() {
			super(0, 0, 0, 0, 0, null, 0, 0, 0, 0, 0, 0, 0, 0, null);
		}

		@Override
		public byte getInvisLevels() {
			return this.invisible;
		}

		@Override
		public boolean isRevealedTo(final int toPlayerIndex) {
			return this.revealed;
		}

		@Override
		public boolean isVisible(final CSimulation simulation, final int toPlayerIndex) {
			return this.seen;
		}

		@Override
		public boolean isHidden() {
			return this.hidden;
		}

		@Override
		public boolean isInvulnerable() {
			return this.invulnerable;
		}

		@Override
		public boolean isGuarding() {
			return false;
		}
	}

	private static final int NEUTRAL_AGGRESSIVE = 24;
	/** Where the town is, on a row of the map along which the camps lie. */
	private static final float HOME = 528f;

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final AIController ai = TestObjects.allocate(AIController.class);
	private final List<CUnit> units = new ArrayList<>();

	@BeforeEach
	void makeMap() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = 300;
		wpm.getSize()[1] = 60;
		wpm.setPathing(new short[300 * 60]);
		TestObjects.set(this.game, "pathingGrid", new PathingGrid(wpm, new float[] { 0, 0 }));
		TestObjects.set(this.game, "units", this.units);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 28; i++) {
			players.add(TestObjects.allocate(CPlayer.class));
		}
		TestObjects.set(this.game, "players", players);
		TestObjects.set(this.ai, "simulation", this.game);
		TestObjects.set(this.ai, "attackCaptain", new AICaptain());
		TestObjects.set(this.ai, "unreachable", new LinkedHashSet<CUnit>());
		this.ai.attackCaptain.setHome(HOME, HOME);
	}

	private Creep creep(final float walk, final int level, final MovementType movement) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "typeId", War3ID.fromString("nogr"));
		TestObjects.set(type, "level", level);
		TestObjects.set(type, "movementType", movement);
		final Creep creep = TestObjects.allocate(Creep.class);
		TestObjects.set(creep, "unitType", type);
		TestObjects.set(creep, "life", 100f);
		TestObjects.set(creep, "playerIndex", NEUTRAL_AGGRESSIVE);
		TestObjects.set(creep, "abilities", new ArrayList<CAbility>());
		TestObjects.set(creep, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(creep, "x", HOME + walk);
		TestObjects.set(creep, "y", HOME);
		this.units.add(creep);
		return creep;
	}

	private Creep creep(final float walk, final int level) {
		return creep(walk, level, MovementType.FOOT);
	}

	private CUnit asked(final int minLevel, final int maxLevel, final boolean flyersOk) {
		this.ai.campCache = null;
		return AIMapKnowledge.getCreepCamp(this.ai, minLevel, maxLevel, flyersOk);
	}

	@Test
	void theNearestCampInTheLevelsIsNamedByItsFirstCreep() {
		creep(3200, 5);
		final CUnit first = creep(1600, 1);
		creep(1632, 6);
		assertSame(first, asked(1, 9, true), "not the strongest one");
		TestObjects.set(first, "life", 0f);
		assertSame(this.units.get(2), asked(1, 9, true), "the first one still alive");
	}

	@Test
	void aCampIsNamedByItsFirstCreepThatCanBeAttacked() {
		final Creep first = creep(1600, 1);
		final Creep second = creep(1632, 6);
		assertSame(first, asked(1, 9, true));
		TestObjects.set(first, "stateModBuffs", new ArrayList<>(
				Collections.singletonList(new StateModBuff(StateModBuffType.SLEEPING, 1))));
		assertSame(first, asked(1, 9, true), "asleep");
		first.hidden = true;
		assertSame(second, asked(1, 9, true), "hidden");
		assertNull(asked(0, 5, true), "level 6 without it");
		assertSame(second, asked(6, 6, true));
		first.hidden = false;
		first.invulnerable = true;
		assertSame(second, asked(1, 9, true), "invulnerable");
		first.invulnerable = false;
		TestObjects.set(first, "life", 0f);
		assertSame(second, asked(1, 9, true), "dead");
		second.hidden = true;
		assertNull(asked(1, 9, true));
	}

	@Test
	void aCampTooWeakIsOnlyAFallback() {
		final CUnit weak = creep(1600, 2);
		final CUnit good = creep(3200, 5);
		assertSame(good, asked(4, 9, true));
		assertSame(weak, asked(6, 9, true));
		assertNull(asked(0, 1, true));
	}

	@Test
	void aCampTooStrongKeepsTheOnesFartherOffFromBeingChosen() {
		creep(1600, 20);
		final CUnit beside = creep(1600 + 900, 5);
		assertNull(asked(1, 9, true), "farther by more than 200");
		assertSame(this.units.get(0), asked(1, 20, true), "not too strong now");
		final CUnit weak = creep(700, 2);
		assertSame(weak, asked(4, 9, true), "the qualifying one is out, the weak one before it is not");
		assertSame(weak, asked(1, 9, true));
		TestObjects.set(beside, "x", HOME + 700);
		assertSame(beside, asked(1, 9, true));
	}

	@Test
	void aCampJustBehindATooStrongOneIsStillChosen() {
		creep(2400, 20);
		// The same way but for its last cells, and too far aside to be of the strong one's camp.
		final CUnit good = creep(2400, 5);
		TestObjects.set(good, "y", HOME + 840);
		final double farther = (840 / 2) * (Math.sqrt(5) - 2);
		assertTrue(farther < 200);
		assertSame(good, asked(1, 9, true));
	}

	@Test
	void aCampWithAFlyerNotWantedBlocksToo() {
		creep(1600, 2, MovementType.FLY);
		creep(3200, 5);
		assertNull(asked(1, 9, false));
		assertSame(this.units.get(0), asked(1, 9, true));
	}

	@Test
	void aFlyerCountsTwiceAndAHeroOneMore() {
		final CUnit flyer = creep(1600, 3, MovementType.FLY);
		creep(1632, 2);
		assertNull(asked(0, 7, true));
		assertSame(flyer, asked(8, 8, true));

		this.units.clear();
		final CUnit hero = creep(1600, 5);
		final CAbilityHero heroData = TestObjects.allocate(CAbilityHero.class);
		TestObjects.set(heroData, "heroLevel", 3);
		TestObjects.set(hero, "abilities", new ArrayList<CAbility>(List.of(heroData)));
		assertNull(asked(0, 3, true));
		assertSame(hero, asked(4, 4, true));

		this.units.clear();
		final CUnit without = creep(1600, -2);
		creep(1632, 3);
		assertSame(without, asked(3, 3, true), "a level below nothing takes none away");
	}

	@Test
	void aCampHasTwelveMembersAtMost() {
		for (int i = 0; i < 12; i++) {
			creep(1600, 1);
		}
		final CUnit oneMore = creep(1600, 9);
		assertSame(this.units.get(0), asked(12, 12, true));
		assertSame(this.units.get(12), asked(1, 11, true), "the thirteenth is a camp of its own");
	}

	@Test
	void aCampOfInvisibleCreepsIsNotThere() {
		final Creep strong = creep(1600, 20);
		final Creep guard = creep(1632, 1);
		strong.invisible = 1;
		guard.invisible = 1;
		final CUnit good = creep(3200, 5);
		assertSame(good, asked(1, 9, true), "it blocks nothing");
		assertSame(good, asked(1, 99, true), "nor is it named");
		guard.seen = true;
		assertNull(asked(1, 9, true), "one of its creeps is seen");
		assertSame(strong, asked(1, 99, true));
		guard.seen = false;
		strong.revealed = true;
		assertSame(strong, asked(1, 99, true));
		strong.revealed = false;
		guard.invisible = 0;
		assertSame(strong, asked(1, 99, true));
	}

	@Test
	void aCampWithoutAWayBlocksNothing() {
		assertEquals(1, AIMapKnowledge.choose(new int[] { REFUSED, QUALIFIED }, new float[] { 0, 0 },
				(index) -> index == 0 ? -1 : 2000));
	}

	@Test
	void theLimitIsTwoHundredBehindTheTooStrongCamp() {
		assertEquals(1, choose(new int[] { REFUSED, QUALIFIED }, 1000, 1200));
		assertEquals(-1, choose(new int[] { REFUSED, QUALIFIED }, 1000, 1200.5f));
		assertEquals(0, choose(new int[] { QUALIFIED, REFUSED }, 1200, 1000));
		assertEquals(2, choose(new int[] { QUALIFIED, REFUSED, TOO_WEAK }, 1300, 1000, 1100));
		assertEquals(0, choose(new int[] { QUALIFIED, REFUSED, TOO_WEAK }, 1150, 1000, 100));
		// Only the nearest of the strong ones counts, whichever comes first.
		assertEquals(-1, choose(new int[] { REFUSED, REFUSED, QUALIFIED }, 1100, 1000, 1250));
		assertEquals(-1, choose(new int[] { REFUSED, REFUSED, QUALIFIED }, 1000, 1100, 1250));
	}

	private static int choose(final int[] kinds, final float... walks) {
		return AIMapKnowledge.choose(kinds, new float[walks.length], (index) -> walks[index]);
	}

	/** Every camp in list order: a refused one pulls the limit in, which also empties a place already taken. */
	private static int inListOrder(final int[] kinds, final float[] walks) {
		float limit = 999999;
		final int[] places = { -1, -1 };
		for (int i = 0; i < kinds.length; i++) {
			if (walks[i] < 0) {
				continue;
			}
			if (kinds[i] == REFUSED) {
				if (walks[i] < (limit - 200)) {
					limit = walks[i] + 200;
					for (int place = 0; place < places.length; place++) {
						if ((places[place] >= 0) && (walks[places[place]] > limit)) {
							places[place] = -1;
						}
					}
				}
			}
			else if ((walks[i] <= limit) && ((places[kinds[i]] < 0) || (walks[i] < walks[places[kinds[i]]]))) {
				places[kinds[i]] = i;
			}
		}
		return places[0] >= 0 ? places[0] : places[1];
	}

	@Test
	void theCheaperSearchChoosesAsAScanOfAllCampsDoes() {
		final Random random = new Random(1878);
		final int[] outcomes = new int[3];
		int walked = 0;
		int all = 0;
		for (int round = 0; round < 20000; round++) {
			final int count = random.nextInt(30);
			final int[] kinds = new int[count];
			final float[] bounds = new float[count];
			final float[] walks = new float[count];
			final boolean coarse = (round % 2) == 0;
			final int refusedOften = 1 + random.nextInt(8);
			for (int i = 0; i < count; i++) {
				kinds[i] = random.nextInt(refusedOften) == 1 ? REFUSED : random.nextInt(3) == 0 ? TOO_WEAK : QUALIFIED;
				final float straight = coarse ? 100 * random.nextInt(80) : random.nextFloat() * 16000;
				bounds[i] = AIMapKnowledge.leastWalk(straight);
				walks[i] = random.nextInt(8) == 0 ? -1
						: Math.max(0, straight + (coarse ? 100 * (random.nextInt(40) - 9)
								: (random.nextFloat() * 4900) - 900));
			}
			final boolean[] asked = new boolean[count];
			final int chosen = AIMapKnowledge.choose(kinds, bounds, (index) -> {
				asked[index] = true;
				return walks[index];
			});
			final int expected = inListOrder(kinds, walks);
			assertEquals(expected, chosen, () -> Arrays.toString(kinds) + Arrays.toString(walks));
			outcomes[expected < 0 ? 2 : kinds[expected]]++;
			all += count;
			for (final boolean one : asked) {
				walked += one ? 1 : 0;
			}
		}
		assertTrue(Math.min(outcomes[0], Math.min(outcomes[1], outcomes[2])) > 500, Arrays.toString(outcomes));
		assertTrue((walked * 2) < all, walked + " of " + all + " walked to");
	}
}
