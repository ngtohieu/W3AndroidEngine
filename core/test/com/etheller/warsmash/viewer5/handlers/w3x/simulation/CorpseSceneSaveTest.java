package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldCorpses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.deathknight.CAbilityAnimateDead;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityCreateCorpse;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units.CAbilityGetCorpse;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimedLife;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTargetingBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Everything that dies, lies and comes back at once: a save at any moment changes nothing of what follows. */
class CorpseSceneSaveTest extends CorpseTestWorld {
	private static final War3ID TIMED_LIFE = War3ID.fromString("BTLF");
	private static final int LENGTH = 44 * SECOND;
	private static final int CORPSES_LYING = 12;

	private int raiser;
	private int eater;
	private int wagon;
	private int animator;
	private int graveyard;
	private int phoenix;
	private int[] corpses;
	private final Set<String> seen = new TreeSet<>();

	private void makeScene() throws IOException {
		newGame();
		final CUnit raising = unit(CASTER, OWNER, X, Y);
		give(raising, shipped("RaiseDead", "Arai", nextId(), CORPSES, 900, 600, 4, 6, "1", "1", "uske", "uske"));
		final CUnit eating = unit(CASTER, OWNER, X + 200, Y);
		eating.setLife(this.game, 100);
		give(eating, shipped("undeadUnitActives", "Acan", nextId(), CORPSES, 0, 64, 0, 5, "1", "800"));
		final CUnit loading = unit(CASTER, OWNER, X + 400, Y);
		give(loading, (CAbility) new CAbilityCargoHoldCorpses(nextId(), CASTER, CASTER, 5, 0.5f, 100f, CORPSES));
		final CAbilityGetCorpse get = give(loading, new CAbilityGetCorpse(nextId(), CASTER));
		TestObjects.set(get, "searchArea", 900f);
		TestObjects.set(get, "castRange", 100f);
		TestObjects.set(get, "targetsAllowed", CORPSES);
		final CUnit animating = unit(CASTER, OWNER, X + 100, Y + 400);
		final CAbilityAnimateDead animate = give(animating, new CAbilityAnimateDead(nextId(), CASTER));
		TestObjects.set(animate, "areaOfEffect", 700f);
		TestObjects.set(animate, "numberOfCorpsesRaised", 3);
		TestObjects.set(animate, "duration", 5f);
		TestObjects.set(animate, "targetsAllowed", CORPSES);
		final CUnit yard = unit(CASTER, OWNER, X - 900, Y - 900);
		final CAbilityCreateCorpse ring = new CAbilityCreateCorpse(nextId(), CASTER);
		TestObjects.set(ring, "maximumCorpses", 3);
		TestObjects.set(ring, "corpseRadius", 200f);
		TestObjects.set(ring, "gravestoneRadius", 200f);
		TestObjects.set(ring, "interval", 1f);
		TestObjects.set(ring, "corpseUnitType", FOOTMAN);
		give(yard, (CAbility) ring);
		final CUnit rising = unit(KNIGHT, OWNER, X - 300, Y);
		give(rising, shipped("generalPassives", "AOre", nextId(), EnumSet.noneOf(CTargetType.class), 0, 0, 240, 0, "3"));
		this.corpses = new int[CORPSES_LYING];
		for (int i = 0; i < CORPSES_LYING; i++) {
			this.corpses[i] = unit(FOOTMAN, i % PLAYERS, X + (50 * i), Y + 120).getHandleId();
		}
		this.raiser = raising.getHandleId();
		this.eater = eating.getHandleId();
		this.wagon = loading.getHandleId();
		this.animator = animating.getHandleId();
		this.graveyard = yard.getHandleId();
		this.phoenix = rising.getHandleId();
	}

	private CUnit at(final int id) {
		return this.game.getUnit(id);
	}

	private void kill(final int id) {
		if (at(id) != null) {
			at(id).kill(this.game);
		}
	}

	private void act(final int step) {
		if ((step % 9 == 0) && ((step / 9) < CORPSES_LYING)) {
			kill(this.corpses[step / 9]);
		}
		switch (step) {
		case 12:
			at(this.raiser).order(this.game, OrderIds.raisedead, at(this.corpses[0]), false);
			break;
		case 25:
			at(this.eater).order(this.game, OrderIds.cannibalize, at(this.corpses[1]), false);
			break;
		case 40:
			at(this.wagon).order(this.game, OrderIds.loadcorpse, at(this.corpses[3]), false);
			kill(this.phoenix);
			break;
		case 70:
			at(this.wagon).order(this.game, OrderIds.loadcorpse, at(this.corpses[4]), false);
			break;
		case 100:
			this.game.removeUnit(at(this.corpses[3]));
			CIllusions.create(this.game, at(this.eater), OWNER, X, Y + 700, 0, 0, 2, 4, TIMED_LIFE);
			break;
		case 125:
			at(this.animator).order(this.game, OrderIds.animatedead, null, false);
			break;
		case 170:
			at(this.wagon).kill(this.game);
			at(this.eater).order(this.game, OrderIds.cannibalize, null, false);
			break;
		case 200:
			at(this.raiser).order(this.game, OrderIds.raisedead, at(this.corpses[9]), false);
			break;
		case 300:
			for (final int id : new int[] { this.raiser, this.eater, this.animator, this.graveyard, this.phoenix }) {
				if (at(id) != null) {
					at(id).add(this.game, new CBuffTimedLife(this.game.getHandleIdAllocator().createId(), TIMED_LIFE, 1f + (id % 3),
							id % 2 == 0));
				}
			}
			break;
		case 420:
			for (final CUnit unit : allUnits()) {
				unit.kill(this.game);
			}
			break;
		default:
			break;
		}
	}

	private void see() {
		for (final CUnit unit : allUnits()) {
			final CAbilityCargoHoldCorpses hold = unit.getFirstAbilityOfType(CAbilityCargoHoldCorpses.class);
			if ((hold != null) && (hold.getCargoCount() > 0)) {
				this.seen.add("held " + hold.getCargoCount());
			}
			if (unit.getTypeId().equals(SKELETON)) {
				this.seen.add("raised");
			}
			if (unit.isFalseDeath()) {
				this.seen.add("reincarnating");
			}
			if (unit.isAnimatedCorpse() && !unit.isDead()) {
				this.seen.add("animated");
			}
			if (unit.isIllusion()) {
				this.seen.add("illusion");
			}
			if (unit.isBoneCorpse()) {
				this.seen.add("bones");
			}
			if (unit.getFirstAbilityOfType(ABTargetingBuff.class) != null) {
				this.seen.add("eaten");
			}
		}
	}

	/** The checksums of every step. */
	private long[] play(final int savedEvery, final int savedFrom) throws IOException {
		makeScene();
		final long[] sums = new long[LENGTH];
		for (int step = 0; step < LENGTH; step++) {
			if ((savedEvery > 0) && (step >= savedFrom) && (((step - savedFrom) % savedEvery) == 0)) {
				saveAndLoad();
			}
			act(step);
			run(1);
			sums[step] = checksum();
			see();
			assertEquals("", books(), "step " + step);
		}
		return sums;
	}

	@Test
	void aSaveChangesNothing() throws IOException {
		final long[] expected = play(0, 0);
		assertEquals("[animated, bones, eaten, held 1, held 2, illusion, raised, reincarnating]", this.seen.toString());
		assertArrayEquals(expected, play(0, 0), "the scene itself");
		for (int from = 1; from < 330; from += 13) {
			final long[] saved = play(10000, from);
			for (int step = 0; step < LENGTH; step++) {
				assertEquals(expected[step], saved[step], "saved at " + from + ", step " + step);
			}
		}
		final long[] often = play(7, 3);
		for (int step = 0; step < LENGTH; step++) {
			assertEquals(expected[step], often[step], "saved every 7 steps, step " + step);
		}
	}

	@Test
	void nothingIsKeptOfThem() throws IOException {
		for (final int savedEvery : new int[] { 0, 40 }) {
			play(savedEvery, 5);
			for (int i = 0; i < 4; i++) {
				run(GONE);
			}
			assertEquals(List.of(), this.game.getUnits());
			final int[] found = new int[1];
			this.game.getWorldCollision().enumUnitsOrCorpsesInRect(new Rectangle(0, 0, SIZE, SIZE), (unit) -> {
				found[0]++;
				return false;
			});
			assertEquals(0, found[0]);
			for (final String list : new String[] { "newUnits", "removedUnits", "projectiles", "newProjectiles", "addedTimers",
					"unitInRangeEvents", "postUpdateCallbacks" }) {
				assertEquals(0, ((Collection<?>) TestObjects.get(this.game, list)).size(), list);
			}
			assertEquals(0, ((Map<?, ?>) TestObjects.get(this.game, "handleIdToUnit")).size());
			assertEquals(0, ((Map<?, ?>) TestObjects.get(this.game, "handleIdToAbility")).size());
			assertEquals("", books());
			for (int i = 0; i < PLAYERS; i++) {
				assertEquals(0, player(i).getFoodUsed());
			}
		}
	}
}
