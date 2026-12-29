package com.etheller.warsmash.viewer5.handlers.w3x.ui;

/**
 * What the Attack button of the Hero Arena console attacks, as the basic attack button of the touch MOBAs picks it:
 * the target the player already chose (the locked one, else an enemy selected alone) while the hero can still attack
 * it; else, inside one search circle of the same size for every hero, the closest enemy hero, and only when no hero is
 * in it the closest other enemy, a structure after the other units and a destructable the attack can hit (a gate)
 * last. The pick gives an ordinary attack order, so a network game and a
 * replay see only what a click could have given.
 */
final class ArenaAttackPick {
	/**
	 * How far past the hero's attack range the search reaches, in map units: a few steps, so the hero still takes a
	 * target that is about to come into range, as the attack button of mobile arena games does.
	 */
	static final float ACQUIRE_MARGIN = 150f;

	/** The units the search reads, all of them enemies the hero can attack now (alive, seen, attackable). */
	interface Candidates {
		int count();

		int handleId(int index);

		float x(int index);

		float y(int index);

		boolean hero(int index);

		boolean structure(int index);

		/** A destructable (a gate, a rock, a tree) the hero's attack can hit; it is taken only when no unit is near. */
		default boolean destructable(final int index) {
			return false;
		}
	}

	private ArenaAttackPick() {
	}

	/** The search radius for a hero of this attack range: the range and a few steps more. */
	static float radius(final float attackRange) {
		return radius(attackRange, 1f);
	}

	/** @param reachScale the player's reach of the search past the attack range, as a factor of the usual margin */
	static float radius(final float attackRange, final float reachScale) {
		return Math.max(0, attackRange) + (ACQUIRE_MARGIN * reachScale);
	}

	/**
	 * @param chosen the unit the player chose before (the locked target, else an enemy selected alone), 0 for none
	 * @param chosenAttackable whether the hero can still attack that unit
	 * @return the handle of the unit to attack, or 0 when nothing is in the circle
	 */
	static int pick(final int chosen, final boolean chosenAttackable, final float heroX, final float heroY,
			final float radius, final Candidates candidates) {
		return pick(chosen, chosenAttackable, heroX, heroY, radius, candidates, false);
	}

	/**
	 * As {@link #pick(int, boolean, float, float, float, Candidates)}; with heroesOnly the search takes only enemy
	 * heroes (the caller lets a chosen unit through only when it is one).
	 */
	static int pick(final int chosen, final boolean chosenAttackable, final float heroX, final float heroY,
			final float radius, final Candidates candidates, final boolean heroesOnly) {
		if ((chosen != 0) && chosenAttackable) {
			return chosen;
		}
		final float limit = radius * radius;
		int best = -1;
		int bestRank = Integer.MAX_VALUE;
		float bestDistance = Float.MAX_VALUE;
		for (int i = 0; i < candidates.count(); i++) {
			if (heroesOnly && !candidates.hero(i)) {
				continue;
			}
			final float dx = candidates.x(i) - heroX;
			final float dy = candidates.y(i) - heroY;
			final float distance = (dx * dx) + (dy * dy);
			if (distance > limit) {
				continue;
			}
			final int rank = candidates.destructable(i) ? 3
					: candidates.hero(i) ? 0 : candidates.structure(i) ? 2 : 1;
			// Equal distances keep the lower handle, so the same scene always gives the same pick.
			if ((rank < bestRank) || ((rank == bestRank) && ((distance < bestDistance) || ((distance == bestDistance)
					&& (candidates.handleId(i) < candidates.handleId(best)))))) {
				best = i;
				bestRank = rank;
				bestDistance = distance;
			}
		}
		return best < 0 ? 0 : candidates.handleId(best);
	}

	/** An ally under this share of its life may be denied. */
	static final float DENY_LIFE_SHARE = 0.5f;

	/**
	 * Whether an allied unit may be denied: not a hero or an illusion, not invulnerable, under half its life; a
	 * structure only when it is a tower (a building that attacks, no base or town hall).
	 */
	static boolean deniable(final boolean hero, final boolean illusion, final boolean invulnerable,
			final boolean building, final boolean tower, final float life, final float maxLife) {
		if (hero || illusion || invulnerable || (building && !tower)) {
			return false;
		}
		return (maxLife > 0) && (life < (maxLife * DENY_LIFE_SHARE));
	}

	/**
	 * The ally the Deny button attacks: of the allied units that may be denied (the caller lets only those through),
	 * the closest one inside the circle, an equal distance keeping the lower handle.
	 *
	 * @return the handle of the unit to deny, or 0 when none is in the circle
	 */
	static int pickDeny(final float heroX, final float heroY, final float radius, final Candidates deniable) {
		return closest(heroX, heroY, radius, deniable);
	}

	/**
	 * The share of a hit's damage a unit takes through its armor, by the game's armor formula; a negative armor takes
	 * more.
	 */
	static float armorShare(final float defense, final float armorConstant) {
		if (defense >= 0) {
			return 1f - ((defense * armorConstant) / (1 + (armorConstant * defense)));
		}
		return 2f - (float) Math.pow(1f - armorConstant, -defense);
	}

	/**
	 * Whether one hit of at least this damage (before the armor class and the armor, which the share tells) takes the
	 * rest of the unit's life. The weakest hit counts, so the pick is a last hit for certain, not on a good roll.
	 */
	static boolean killable(final float life, final float weakestDamage, final float share) {
		return (life > 0) && (weakestDamage > 0) && (life <= (weakestDamage * share));
	}

	/**
	 * The enemy unit the Last Hit button attacks: of the units one hit takes the life of (the caller lets only those
	 * through), the closest one inside the circle, an equal distance keeping the lower handle.
	 *
	 * @return the handle of the unit to attack, or 0 when none is in the circle
	 */
	static int pickLastHit(final float heroX, final float heroY, final float radius, final Candidates killable) {
		return closest(heroX, heroY, radius, killable);
	}

	private static int closest(final float heroX, final float heroY, final float radius, final Candidates deniable) {
		final float limit = radius * radius;
		int best = -1;
		float bestDistance = Float.MAX_VALUE;
		for (int i = 0; i < deniable.count(); i++) {
			final float dx = deniable.x(i) - heroX;
			final float dy = deniable.y(i) - heroY;
			final float distance = (dx * dx) + (dy * dy);
			if (distance > limit) {
				continue;
			}
			if ((distance < bestDistance) || ((distance == bestDistance) && (deniable.handleId(i) < deniable.handleId(best)))) {
				best = i;
				bestDistance = distance;
			}
		}
		return best < 0 ? 0 : deniable.handleId(best);
	}
}
