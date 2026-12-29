package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

/** The four search queues of a player, a human one's and a computer's alike. */
public final class PlayerSearches<T> {
	/**
	 * The nodes the searches of a kind may use up before the next ones wait, and after how many walk ticks of 0.03
	 * seconds they are counted from zero again. Assumed: which numbers belong to which kind.
	 */
	public enum Kind {
		LOCAL(1100, 1),
		CHEAP_LONG(900, 2),
		LONG_TO_UNIT(300, 2),
		LONG(800, 3);

		private final int budget;
		private final int resetTicks;

		Kind(final int budget, final int resetTicks) {
			this.budget = budget;
			this.resetTicks = resetTicks;
		}
	}

	private final SearchPot<T> local = new SearchPot<>(Kind.LOCAL.budget);
	private final SearchPot<T> cheapLong = new SearchPot<>(Kind.CHEAP_LONG.budget);
	private final SearchPot<T> longToPoint = new SearchPot<>(Kind.LONG.budget);
	private final SearchPot<T> longToUnit = new SearchPot<>(Kind.LONG_TO_UNIT.budget);

	public static Kind longKind(final int nodeLimit, final boolean toUnit) {
		if (nodeLimit <= PathSearchConstants.CHEAP_LONG_LIMIT) {
			return Kind.CHEAP_LONG;
		}
		return toUnit ? Kind.LONG_TO_UNIT : Kind.LONG;
	}

	public SearchPot<T> get(final Kind kind) {
		switch (kind) {
		case LOCAL:
			return this.local;
		case CHEAP_LONG:
			return this.cheapLong;
		case LONG:
			return this.longToPoint;
		default:
			return this.longToUnit;
		}
	}

	/** A long search; its owner waits in one of the queues for them only. */
	public void putLong(final Kind kind, final Object owner, final T search) {
		final SearchPot<T> pot = get(kind);
		if (pot != this.cheapLong) {
			this.cheapLong.leave(owner);
		}
		if (pot != this.longToPoint) {
			this.longToPoint.leave(owner);
		}
		if (pot != this.longToUnit) {
			this.longToUnit.leave(owner);
		}
		pot.put(owner, search);
	}

	public void withdraw(final Object owner) {
		this.local.withdraw(owner);
		this.cheapLong.withdraw(owner);
		this.longToPoint.withdraw(owner);
		this.longToUnit.withdraw(owner);
	}

	/** The searches waiting in all four. */
	public int size() {
		return this.local.size() + this.cheapLong.size() + this.longToPoint.size() + this.longToUnit.size();
	}

	/** Called once for each walk tick, before its searches. */
	public void beginTick(final int tick) {
		reset(this.local, Kind.LOCAL, tick);
		reset(this.cheapLong, Kind.CHEAP_LONG, tick);
		reset(this.longToPoint, Kind.LONG, tick);
		reset(this.longToUnit, Kind.LONG_TO_UNIT, tick);
	}

	private void reset(final SearchPot<T> pot, final Kind kind, final int tick) {
		if ((tick % kind.resetTicks) == 0) {
			pot.reset();
		}
	}
}
