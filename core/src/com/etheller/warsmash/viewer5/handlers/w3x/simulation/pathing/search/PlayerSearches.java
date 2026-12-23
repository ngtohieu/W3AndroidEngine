package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.search;

/** The four search queues of a player, a human one's and a computer's alike. */
public final class PlayerSearches<T> {
	public enum Kind {
		LOCAL, CHEAP_LONG, LONG, LONG_TO_UNIT;
	}

	private final SearchPot<T> local = new SearchPot<>(PathSearchConstants.LOCAL_BUDGET);
	private final SearchPot<T> cheapLong = new SearchPot<>(PathSearchConstants.CHEAP_LONG_BUDGET);
	private final SearchPot<T> longToPoint = new SearchPot<>(PathSearchConstants.LONG_BUDGET);
	private final SearchPot<T> longToUnit = new SearchPot<>(PathSearchConstants.LONG_TARGET_BUDGET);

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

	public void withdrawLong(final Object owner) {
		this.cheapLong.withdraw(owner);
		this.longToPoint.withdraw(owner);
		this.longToUnit.withdraw(owner);
	}

	/** Called once for each walk tick, before its searches. */
	public void beginTick(final int tick) {
		if ((tick % PathSearchConstants.BUDGET_RESET_TICKS) == 0) {
			this.local.reset();
			this.cheapLong.reset();
			this.longToPoint.reset();
			this.longToUnit.reset();
		}
	}
}
