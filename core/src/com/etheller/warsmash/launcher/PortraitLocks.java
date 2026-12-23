package com.etheller.warsmash.launcher;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;

import com.etheller.warsmash.launcher.lan.LanPortraitId;

/**
 * Which profile portraits of a skin are closed to a profile: the ones an achievement gives as its reward, until the
 * profile reached it. The list names Reforged's portraits; the classic skin closes the portraits paired with them.
 */
public final class PortraitLocks {
	/** The own portrait of a profile that is being made. */
	public static final int NO_PORTRAIT = -1;

	/** The closed portraits by their index in the skin, with an achievement that opens each. */
	private final Map<Integer, AchievementDefs.Def> locked = new HashMap<>();
	private final int first;

	private PortraitLocks(final int first) {
		this.first = first;
	}

	/**
	 * @param defs the achievements of the game data; null closes nothing
	 * @param progress what the profile reached; null for a profile that is being made
	 * @param own the portrait the profile has, which stays open to it, or {@link #NO_PORTRAIT}
	 * @param has whether the game data has a portrait of the skin
	 */
	public static PortraitLocks of(final AchievementDefs defs, final ProfileProgress progress, final boolean reforged,
			final int own, final IntPredicate has) {
		final Map<Integer, AchievementDefs.Def> rewards = new HashMap<>();
		final Set<Integer> reached = new HashSet<>();
		if (defs != null) {
			for (final AchievementDefs.Def def : defs.all()) {
				final int number = defs.rewardPortrait(def.id);
				final int portrait = number == AchievementDefs.NO_PORTRAIT ? LanPortraitId.NONE
						: LanPortraitId.decode("r:" + number, reforged);
				if (portrait == LanPortraitId.NONE) {
					continue;
				}
				// The profile shows no earlier definition of a repeated rule, so the later one is named.
				final AchievementDefs.Def named = rewards.get(portrait);
				if ((named == null) || (defs.isHidden(named.id) && !defs.isHidden(def.id))) {
					rewards.put(portrait, def);
				}
				if ((progress != null) && progress.isUnlocked(def.id)) {
					reached.add(portrait);
				}
			}
		}
		final int count = SkinArt.portraitCount(reforged);
		int first = NO_PORTRAIT;
		for (int i = 0; (i < count) && (first == NO_PORTRAIT); i++) {
			if (!rewards.containsKey(i) && has.test(i)) {
				first = i;
			}
		}
		if (first == NO_PORTRAIT) {
			// Data with nothing but rewards would leave a new profile without a portrait.
			for (int i = 0; (i < count) && (first == NO_PORTRAIT); i++) {
				if (has.test(i)) {
					first = i;
				}
			}
			return new PortraitLocks(Math.max(0, first));
		}
		final PortraitLocks locks = new PortraitLocks(first);
		for (final Map.Entry<Integer, AchievementDefs.Def> reward : rewards.entrySet()) {
			if ((reward.getKey() != own) && !reached.contains(reward.getKey())) {
				locks.locked.put(reward.getKey(), reward.getValue());
			}
		}
		return locks;
	}

	public boolean isLocked(final int portrait) {
		return this.locked.containsKey(portrait);
	}

	/** An achievement that opens a closed portrait, or null for an open one. */
	public AchievementDefs.Def lockedBy(final int portrait) {
		return this.locked.get(portrait);
	}

	/** The first portrait of the skin that is no reward, which a new profile starts with. */
	public int first() {
		return this.first;
	}
}
