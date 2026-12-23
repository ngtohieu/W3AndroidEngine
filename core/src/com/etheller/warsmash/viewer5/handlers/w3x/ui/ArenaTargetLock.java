package com.etheller.warsmash.viewer5.handlers.w3x.ui;

/**
 * The enemy the Hero Arena scheme keeps its hero on: the last one the player sent the hero to attack. Walking with the
 * stick leaves it locked, and when the stick lets go the hero attacks it again, as long as the target can still be
 * attacked. Only the player's own orders are read and only an ordinary attack order comes of it, so a network game and
 * a replay see nothing that the player could not have given by hand.
 */
final class ArenaTargetLock {
	/**
	 * How far the hero may get from the target, in its acquisition ranges, before the lock lets go: twice the range,
	 * or, for a target locked from further away, one range more than the hero has come to it since.
	 */
	static final float BREAK_RANGE_ACQUISITIONS = 2f;

	/**
	 * What the lock asks of the game about its target, named by its handle and its serial: a handle is given again to
	 * a later unit, which the lock must not take for its target.
	 */
	interface Targets {
		/** Whether the rest can be told of the target; nothing changes until it can. */
		default boolean known(final int targetHandleId, final int targetSerial) {
			return true;
		}

		/** Whether the hero can still attack the unit: alive, seen by the player and attackable. */
		boolean attackable(int targetHandleId, int targetSerial);

		/** How far the unit is from the hero. */
		float distance(int targetHandleId, int targetSerial);

		/** The hero's acquisition range. */
		float acquisitionRange();
	}

	private int target;
	private int targetSerial;
	private boolean steered;
	private float closest;

	/** The handle of the locked unit, 0 for none. */
	int target() {
		return this.target;
	}

	/** The serial of the locked unit, which tells it from a later unit with its handle. */
	int targetSerial() {
		return this.targetSerial;
	}

	/** The player sent the hero to attack this enemy: it becomes the locked target, the one before it or not. */
	void attacked(final int targetHandleId, final int targetSerial) {
		if ((this.target != targetHandleId) || (this.targetSerial != targetSerial)) {
			this.closest = Float.MAX_VALUE;
		}
		this.target = targetHandleId;
		this.targetSerial = targetSerial;
		this.steered = false;
	}

	/** The player gave the hero an order of its own that is no attack (stop, a walk, a pick-up): the lock lets go. */
	void otherOrder() {
		clear();
	}

	/** The stick walked the hero: the lock stays and the attack is given again when the stick lets go. */
	void steered() {
		if (this.target != 0) {
			this.steered = true;
		}
	}

	/** Whether the stick letting go now would give the attack again, if the target still allows it. */
	boolean isSteered() {
		return this.steered;
	}

	/**
	 * The stick let go.
	 *
	 * @return the target to attack again, or 0 when the stick never walked the hero or no target is left
	 */
	int released(final Targets targets) {
		final boolean steered = this.steered;
		this.steered = false;
		if (!steered || !check(targets)) {
			return 0;
		}
		return this.target;
	}

	/** Lets go of a target that cannot be attacked any more; returns whether one is still locked. */
	boolean check(final Targets targets) {
		if ((this.target != 0) && targets.known(this.target, this.targetSerial)
				&& (!targets.attackable(this.target, this.targetSerial) || !near(targets))) {
			clear();
		}
		return this.target != 0;
	}

	/** The hero died or the scheme was left. */
	void clear() {
		this.target = 0;
		this.targetSerial = 0;
		this.steered = false;
	}

	private boolean near(final Targets targets) {
		final float distance = targets.distance(this.target, this.targetSerial);
		final float range = targets.acquisitionRange();
		this.closest = Math.min(this.closest, distance);
		return distance <= Math.max(BREAK_RANGE_ACQUISITIONS * range, this.closest + range);
	}
}
