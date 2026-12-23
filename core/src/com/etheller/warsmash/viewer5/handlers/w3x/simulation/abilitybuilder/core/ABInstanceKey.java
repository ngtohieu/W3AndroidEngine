package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core;

/**
 * The local store key of one name and one cast, kept by a callback that is asked for the same one many times in a row
 * (for every unit found, or for every comparison of a sort). Immutable, so that a thread that only checks a target never
 * sees half of another one's.
 */
public final class ABInstanceKey {
	private final String name;
	private final int castId;
	private final String key;

	private ABInstanceKey(final String name, final int castId, final String key) {
		this.name = name;
		this.castId = castId;
		this.key = key;
	}

	/** The kept one if it is the one asked for, else a new one of {@link ABLocalStoreKeys#combineKey}. */
	public static ABInstanceKey of(final ABInstanceKey kept, final String name, final int castId) {
		return isFor(kept, name, castId) ? kept
				: new ABInstanceKey(name, castId, ABLocalStoreKeys.combineKey(name, castId));
	}

	/** The same for {@link ABLocalStoreKeys#combineUserInstanceKey}. */
	public static ABInstanceKey ofUser(final ABInstanceKey kept, final String name, final int castId) {
		return isFor(kept, name, castId) ? kept
				: new ABInstanceKey(name, castId, ABLocalStoreKeys.combineUserInstanceKey(name, castId));
	}

	private static boolean isFor(final ABInstanceKey kept, final String name, final int castId) {
		return (kept != null) && (kept.castId == castId) && kept.name.equals(name);
	}

	@Override
	public String toString() {
		return this.key;
	}
}
