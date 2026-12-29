package com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import com.etheller.warsmash.util.Log;

/**
 * The non-stacking stat buffs on a unit, by stat and stacking key. Buffs under one key do not stack: the one with the
 * largest magnitude counts, except under {@link NonStackingStatBuff#ALLOW_STACKING_KEY}, where all of them add up.
 */
public final class NonStackingStatBuffs {
	private static final Pattern RANDOM_KEY = Pattern
			.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

	private final Map<NonStackingStatBuffType, Map<String, List<NonStackingStatBuff>>> nonStackingBuffs = new HashMap<>();

	/**
	 * The live map of one stat, made on first use: attacks keep it, so it is never replaced once there. Units without
	 * buffs of a stat hold no map for it.
	 */
	public Map<String, List<NonStackingStatBuff>> get(final NonStackingStatBuffType type) {
		Map<String, List<NonStackingStatBuff>> buffKeyMap = this.nonStackingBuffs.get(type);
		if (buffKeyMap == null) {
			// In the order they came: sums of floats depend on it, and a loaded hash map would have another.
			buffKeyMap = new LinkedHashMap<>(2);
			this.nonStackingBuffs.put(type, buffKeyMap);
		}
		return buffKeyMap;
	}

	public void add(final NonStackingStatBuff buff) {
		if (buff.getBuffType() == NonStackingStatBuffType.ALLATK) {
			add(NonStackingStatBuffType.MELEEATK, buff);
			add(NonStackingStatBuffType.RNGDATK, buff);
		} else if (buff.getBuffType() == NonStackingStatBuffType.ALLATKPCT) {
			add(NonStackingStatBuffType.MELEEATKPCT, buff);
			add(NonStackingStatBuffType.RNGDATKPCT, buff);
		} else {
			add(buff.getBuffType(), buff);
		}
	}

	private void add(final NonStackingStatBuffType type, final NonStackingStatBuff buff) {
		final Map<String, List<NonStackingStatBuff>> buffKeyMap = get(type);
		List<NonStackingStatBuff> theList = buffKeyMap.get(buff.getStackingKey());
		if (theList == null) {
			theList = new ArrayList<>();
			buffKeyMap.put(buff.getStackingKey(), theList);
		}
		theList.add(buff);
	}

	/**
	 * @param owner names the unit in the report of a buff that was not there
	 */
	public void remove(final NonStackingStatBuff buff, final Object owner) {
		if (buff.getBuffType() == NonStackingStatBuffType.ALLATK) {
			remove(NonStackingStatBuffType.MELEEATK, buff, owner);
			remove(NonStackingStatBuffType.RNGDATK, buff, owner);
		} else if (buff.getBuffType() == NonStackingStatBuffType.ALLATKPCT) {
			remove(NonStackingStatBuffType.MELEEATKPCT, buff, owner);
			remove(NonStackingStatBuffType.RNGDATKPCT, buff, owner);
		} else {
			remove(buff.getBuffType(), buff, owner);
		}
	}

	private void remove(final NonStackingStatBuffType type, final NonStackingStatBuff buff, final Object owner) {
		final Map<String, List<NonStackingStatBuff>> buffKeyMap = this.nonStackingBuffs.get(type);
		final List<NonStackingStatBuff> buffs = (buffKeyMap == null) ? null : buffKeyMap.get(buff.getStackingKey());
		if ((buffs == null) || !buffs.remove(buff)) {
			Log.error("Removing a " + type + " buff with key " + buff.getStackingKey() + " that " + owner
					+ " did not have");
			return;
		}
		if (buffs.isEmpty()) {
			buffKeyMap.remove(buff.getStackingKey());
		}
	}

	/**
	 * The unit's own buff like the given one, or the given one itself: an upgrade is made anew when a saved game is
	 * loaded, while its units hold the buffs that were saved.
	 */
	public NonStackingStatBuff heldLike(final NonStackingStatBuff buff) {
		final Map<String, List<NonStackingStatBuff>> buffKeyMap = this.nonStackingBuffs.get(buff.getBuffType());
		final List<NonStackingStatBuff> buffs = (buffKeyMap == null) ? null : buffKeyMap.get(buff.getStackingKey());
		if ((buffs != null) && !buffs.contains(buff)) {
			for (final NonStackingStatBuff held : buffs) {
				if (held.getValue() == buff.getValue()) {
					return held;
				}
			}
		}
		return buff;
	}

	/** Takes the buffs of one stat whose key is a random one, as upgrades gave them in older versions. */
	public boolean dropRandomKeys(final NonStackingStatBuffType type) {
		final Map<String, List<NonStackingStatBuff>> buffKeyMap = this.nonStackingBuffs.get(type);
		return (buffKeyMap != null) && buffKeyMap.keySet().removeIf(key -> RANDOM_KEY.matcher(key).matches());
	}

	/** The running total plus the buffs of one stat, each stacking key's value once. */
	public float sum(final NonStackingStatBuffType type, float total) {
		final Map<String, List<NonStackingStatBuff>> buffKeyMap = this.nonStackingBuffs.get(type);
		if (buffKeyMap == null) {
			return total;
		}
		for (final Map.Entry<String, List<NonStackingStatBuff>> entry : buffKeyMap.entrySet()) {
			if (entry.getValue().isEmpty()) {
				continue;
			}
			final float buffForKey = valueForKey(entry.getKey(), entry.getValue());
			total += buffForKey;
		}
		return total;
	}

	/** Whether a buff under the stacking key changes the stat. */
	public boolean has(final NonStackingStatBuffType type, final String key) {
		final Map<String, List<NonStackingStatBuff>> buffKeyMap = this.nonStackingBuffs.get(type);
		final List<NonStackingStatBuff> buffs = buffKeyMap == null ? null : buffKeyMap.get(key);
		return (buffs != null) && !buffs.isEmpty();
	}

	/** What the buffs under the stacking key change the stat by. */
	public float value(final NonStackingStatBuffType type, final String key) {
		return has(type, key) ? valueForKey(key, this.nonStackingBuffs.get(type).get(key)) : 0;
	}

	/** The largest bonus of one stat under any stacking key; what other keys take away still counts in full. */
	public float largestBonus(final NonStackingStatBuffType type) {
		final Map<String, List<NonStackingStatBuff>> buffKeyMap = this.nonStackingBuffs.get(type);
		if (buffKeyMap == null) {
			return 0;
		}
		float largest = 0;
		float taken = 0;
		for (final Map.Entry<String, List<NonStackingStatBuff>> entry : buffKeyMap.entrySet()) {
			if (entry.getValue().isEmpty()) {
				continue;
			}
			final float buffForKey = valueForKey(entry.getKey(), entry.getValue());
			if (buffForKey < 0) {
				taken += buffForKey;
			}
			else {
				largest = Math.max(largest, buffForKey);
			}
		}
		return largest + taken;
	}

	/** As {@link #sum(NonStackingStatBuffType, float)} for a percentage stat, each key's value times the base. */
	public float sum(final NonStackingStatBuffType type, float total, final float base) {
		final Map<String, List<NonStackingStatBuff>> buffKeyMap = this.nonStackingBuffs.get(type);
		if (buffKeyMap == null) {
			return total;
		}
		for (final Map.Entry<String, List<NonStackingStatBuff>> entry : buffKeyMap.entrySet()) {
			if (entry.getValue().isEmpty()) {
				continue;
			}
			final float buffForKey = valueForKey(entry.getKey(), entry.getValue());
			total += buffForKey * base;
		}
		return total;
	}

	/** What the buffs under one stacking key, one or more, give together. */
	public static float valueForKey(final String key, final List<NonStackingStatBuff> buffs) {
		final boolean stacking = key.equals(NonStackingStatBuff.ALLOW_STACKING_KEY);
		float valueForKey = buffs.get(0).getValue();
		for (int i = 1, n = buffs.size(); i < n; i++) {
			final float value = buffs.get(i).getValue();
			if (stacking) {
				valueForKey += value;
			}
			else if (!(Math.abs(valueForKey) > Math.abs(value))) {
				valueForKey = value;
			}
		}
		return valueForKey;
	}
}
