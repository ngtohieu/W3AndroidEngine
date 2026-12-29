package com.etheller.warsmash.viewer5.handlers.w3x.ui;

/**
 * Where the followers of the Hero Arena hero stand: a little off the hero instead of pressed against it, they walk
 * after it only once it has gone farther than a leash, they keep out of the lane it walks along, and several followers
 * take different places around it.
 */
final class ArenaFollowSlots {
	/** Space kept between the edges of the hero and a follower, in map units. */
	static final float EDGE_GAP = 48f;
	/** How much farther than its place a follower may be left before it walks after the hero again. */
	static final float LEASH = 250f;
	/** How far in front of a walking hero a follower still counts as in its way, past the follower's own place. */
	static final float LANE_LENGTH = 300f;
	/** Free room beside the hero's walking line that a follower must leave, past the two sizes. */
	static final float LANE_MARGIN = 30f;
	/** The cone in front of a walking hero that places keep out of, as half its angle in radians. */
	static final float FRONT_CONE = (float) Math.toRadians(70);
	/** The angle between neighbouring followers, in radians. */
	static final float SPREAD = (float) Math.toRadians(50);
	/** How far each further ring of followers stands beyond the one before, in map units. */
	static final float RING_STEP = 70f;
	/** Followers that fit on one ring. */
	static final int RING_SIZE = 5;
	/** A walk to a place is given again only when the place moved this far, in map units. */
	static final float RESLOT = 150f;
	/** A parked unit joins the hero again when the hero stands this close to it past the gap, in map units. */
	static final float PICKUP = 60f;
	/** A walk to the same place is given again to a follower that stopped short only after this long, in simulation steps. */
	static final int REORDER_STEPS = 20;

	/** A follower standing in the hero's lane this far from its new place walks there at once, in map units. */
	static final float CLEAR_DISTANCE = 40f;

	/** How far past the edge of the lane a unit steps, so that it does not stop short in it, in map units. */
	static final float STEP_PAST = 16f;

	private ArenaFollowSlots() {
	}

	/**
	 * Whether a follower keeps the walk it was last given instead of getting a new one: the new place is near the old
	 * one and the follower walks or was sent a moment ago. A follower standing still in the lane of a walking hero is
	 * the exception: pushing a place out of the cone in front of the hero moves it less than {@link #RESLOT} for a
	 * follower close by, and it would be left in the hero's way.
	 */
	static boolean keepsOrder(final boolean hasSlot, final float slotShift, final boolean inLane, final boolean walking,
			final int stepsSinceOrder, final float distanceToSlot) {
		if (inLane && !walking && (distanceToSlot > CLEAR_DISTANCE)) {
			return false;
		}
		return hasSlot && (slotShift < RESLOT) && (walking || (stepsSinceOrder < REORDER_STEPS));
	}

	/** The distance between the centres of the hero and a follower standing by it. */
	static float gap(final float heroCollision, final float followerCollision) {
		return gap(heroCollision, followerCollision, 1f);
	}

	/** @param scale the player's follow distance as a factor of the usual one */
	static float gap(final float heroCollision, final float followerCollision, final float scale) {
		return heroCollision + followerCollision + (EDGE_GAP * scale);
	}

	/** Whether a follower this far away has to walk after the hero. */
	static boolean beyondLeash(final float distance, final float gap) {
		return beyondLeash(distance, gap, 1f);
	}

	static boolean beyondLeash(final float distance, final float gap, final float scale) {
		return distance > (gap + (LEASH * scale));
	}

	/**
	 * Whether a follower stands in the lane of a walking hero: ahead of it, within the room the two need side by side.
	 *
	 * @param facing the hero's heading in radians
	 */
	static boolean inLane(final float heroX, final float heroY, final float facing, final float followerX,
			final float followerY, final float heroCollision, final float followerCollision) {
		final float dx = followerX - heroX;
		final float dy = followerY - heroY;
		final float ahead = (dx * (float) Math.cos(facing)) + (dy * (float) Math.sin(facing));
		final float beside = Math.abs((dy * (float) Math.cos(facing)) - (dx * (float) Math.sin(facing)));
		final float room = heroCollision + followerCollision + LANE_MARGIN;
		return (ahead > 0) && (ahead < (room + LANE_LENGTH)) && (beside < room);
	}

	/**
	 * The place beside the lane of a walking hero where a unit placed in it lets the hero past: straight to the side it
	 * already is on.
	 */
	static void besideLane(final float heroX, final float heroY, final float facing, final float unitX, final float unitY,
			final float heroCollision, final float unitCollision, final float[] out) {
		final float cos = (float) Math.cos(facing);
		final float sin = (float) Math.sin(facing);
		final float beside = ((unitY - heroY) * cos) - ((unitX - heroX) * sin);
		final float room = heroCollision + unitCollision + LANE_MARGIN + STEP_PAST;
		final float shift = (beside >= 0 ? room : -room) - beside;
		out[0] = unitX - (sin * shift);
		out[1] = unitY + (cos * shift);
	}

	/**
	 * The place a follower walks to: on the side of the hero it comes from, never in front of a walking hero, a
	 * different one for each of the followers by ordinal.
	 *
	 * @param facing the hero's heading in radians
	 * @param heroWalks whether the hero walks, which gives it a lane that is kept free
	 * @param out receives x and y
	 */
	static void slot(final float heroX, final float heroY, final float facing, final boolean heroWalks,
			final float followerX, final float followerY, final float gap, final int ordinal, final float[] out) {
		slot(heroX, heroY, facing, heroWalks, followerX, followerY, gap, ordinal, 1f, out);
	}

	/** @param scale the player's follow distance as a factor of the usual one, which also spaces the rings */
	static void slot(final float heroX, final float heroY, final float facing, final boolean heroWalks,
			final float followerX, final float followerY, final float gap, final int ordinal, final float scale,
			final float[] out) {
		float angle = (float) Math.atan2(followerY - heroY, followerX - heroX);
		if (heroWalks) {
			angle = awayFromFront(angle, facing);
		}
		final int ring = ordinal / RING_SIZE;
		final int place = ordinal % RING_SIZE;
		final int step = (place + 1) / 2;
		final float offset = (place % 2 == 1 ? 1 : -1) * step * SPREAD;
		float placed = angle + offset;
		if (heroWalks) {
			placed = awayFromFront(placed, facing);
		}
		final float radius = gap + (ring * (RING_STEP * scale));
		out[0] = heroX + ((float) Math.cos(placed) * radius);
		out[1] = heroY + ((float) Math.sin(placed) * radius);
	}

	/** The angle pushed out of the cone in front of the hero, to the side it already is on. */
	static float awayFromFront(final float angle, final float facing) {
		final float diff = wrap(angle - facing);
		if (Math.abs(diff) >= FRONT_CONE) {
			return angle;
		}
		return facing + (diff >= 0 ? FRONT_CONE : -FRONT_CONE);
	}

	private static float wrap(final float angle) {
		float wrapped = angle;
		while (wrapped > Math.PI) {
			wrapped -= 2 * Math.PI;
		}
		while (wrapped < -Math.PI) {
			wrapped += 2 * Math.PI;
		}
		return wrapped;
	}
}
