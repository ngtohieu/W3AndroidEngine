package com.etheller.warsmash.util;

import java.lang.ref.SoftReference;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * What the loading of a game worked out from files or ground that the next game of the process most likely has again.
 * A thing is known by a digest of all it was made from, so a map with files or ground of its own never gets what
 * belongs to another. What is kept is never changed: who takes it makes a copy.
 *
 * One thing is kept under a name, the last one; all of them go when the memory runs short.
 */
public final class KeptBetweenGames {
	private static SoftReference<Map<String, Kept>> things = new SoftReference<>(null);

	private KeptBetweenGames() {
	}

	private static final class Kept {
		private final byte[] madeFrom;
		private final Object thing;

		private Kept(final byte[] madeFrom, final Object thing) {
			this.madeFrom = madeFrom;
			this.thing = thing;
		}
	}

	/** Lets go of all of them, for the system is short of memory. */
	public static synchronized void release() {
		things = new SoftReference<>(null);
	}

	/** @return the thing kept under the name when it was made from the same, else null */
	public static synchronized <T> T find(final String name, final byte[] madeFrom, final Class<T> type) {
		final Map<String, Kept> all = things.get();
		final Kept kept = all == null ? null : all.get(name);
		return (kept != null) && Arrays.equals(kept.madeFrom, madeFrom) ? type.cast(kept.thing) : null;
	}

	public static synchronized void keep(final String name, final byte[] madeFrom, final Object thing) {
		Map<String, Kept> all = things.get();
		if (all == null) {
			all = new HashMap<>();
			things = new SoftReference<>(all);
		}
		all.put(name, new Kept(madeFrom, thing));
	}

	/** What the parts are known by, in their order; null stands for a part that is not there. */
	public static byte[] digest(final byte[]... parts) {
		final MessageDigest digest;
		try {
			digest = MessageDigest.getInstance("SHA-256");
		}
		catch (final NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
		for (final byte[] part : parts) {
			// the length first: the same bytes cut into parts at another place are something else
			final int length = part == null ? -1 : part.length;
			for (int shift = 24; shift >= 0; shift -= 8) {
				digest.update((byte) (length >> shift));
			}
			if (part != null) {
				digest.update(part);
			}
		}
		return digest.digest();
	}
}
