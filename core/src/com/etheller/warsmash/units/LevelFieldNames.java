package com.etheller.warsmash.units;

import java.util.Arrays;

/**
 * The names a field has at each level (Cost1, Cost2 ... or DataA01, DataA02 ...). Their hashes are known without
 * making the names, so a search of an object that has none of them makes none.
 */
public final class LevelFieldNames {
	/**
	 * Every level of an ability has fields, level data and icons of its own, so a map whose ability has billions of
	 * levels gets no more than this many of them.
	 */
	public static final int MOST_ABILITY_LEVELS = 10000;

	private final String name;
	private final boolean twoDigits;
	private final int nameHash;
	private String[] names = new String[4];

	/** How many levels the row of an ability says it has. */
	public static int abilityLevels(final GameObject ability) {
		return Math.min(ability.getFieldAsInteger("levels", 0), MOST_ABILITY_LEVELS);
	}

	/** @param twoDigits whether a level below 10 has a 0 before it */
	public LevelFieldNames(final String name, final boolean twoDigits) {
		this.name = name;
		this.twoDigits = twoDigits;
		this.nameHash = StringKey.lowerCaseHash(name);
	}

	/** The name of the level, the first one being 1. */
	public String get(final int level) {
		if (level > this.names.length) {
			this.names = Arrays.copyOf(this.names, Math.max(level, this.names.length * 2));
		}
		String text = this.names[level - 1];
		if (text == null) {
			text = this.name + (isPadded(level) ? "0" : "") + level;
			this.names[level - 1] = text;
		}
		return text;
	}

	private boolean isPadded(final int level) {
		return this.twoDigits && (level < 10);
	}

	/** The {@link StringKey#hashOf(String)} of the name of the level. */
	int hash(final int level) {
		int hash = this.nameHash;
		if (isPadded(level)) {
			hash = (31 * hash) + '0';
		}
		int digit = 1;
		while ((level / digit) >= 10) {
			digit *= 10;
		}
		for (; digit > 0; digit /= 10) {
			hash = (31 * hash) + '0' + ((level / digit) % 10);
		}
		return 31 + hash;
	}

	/** The number a field name ends with, 0 for none and the highest number for one too long. */
	static int levelOf(final String fieldName) {
		long level = 0;
		long place = 1;
		for (int i = fieldName.length() - 1; i >= 0; i--) {
			final char c = fieldName.charAt(i);
			if ((c < '0') || (c > '9')) {
				break;
			}
			level += (c - '0') * place;
			if ((place *= 10) > Integer.MAX_VALUE) {
				return Integer.MAX_VALUE;
			}
		}
		return (int) level;
	}
}
