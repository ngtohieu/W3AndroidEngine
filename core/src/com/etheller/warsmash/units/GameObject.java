package com.etheller.warsmash.units;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import com.etheller.warsmash.util.War3ID;

public interface GameObject {

	public void setField(String field, String value);

	public void setField(String slk, String field, String value);

	public void setField(String slk, String field, String value, int index);

	public void clearFieldList(String slk, String field);

	/**
	 * Gives the levels after the last one that has a value the value of that level.
	 *
	 * @param levels  how many levels the object has
	 * @param highest a level above which the object has no field, {@link #getHighestNamedLevel()}
	 */
	public default void carryLastLevel(final String slk, final LevelFieldNames fields, final int levels,
			final int highest) {
		int last = Math.min(levels, highest);
		while ((last > 0) && getField(fields.get(last)).isEmpty()) {
			last--;
		}
		if (last > 0) {
			final List<String> values = new ArrayList<>(getFieldAsList(fields.get(last)));
			for (int level = last + 1; level <= levels; level++) {
				final String field = fields.get(level);
				clearFieldList(slk, field);
				for (int k = 0; k < values.size(); k++) {
					setField(slk, field, values.get(k), k);
				}
			}
		}
	}

	/** The highest number at the end of the name of a field the object has: no level above it has any value. */
	public default int getHighestNamedLevel() {
		return Integer.MAX_VALUE;
	}

	/** Sets the values of a field's list from one index up to before another. */
	public default void setFieldRange(final String slk, final String field, final String value, final int from,
			final int to) {
		for (int i = from; i < to; i++) {
			setField(slk, field, value, i);
		}
	}

	public String getField(String field);

	public List<String> getFieldAsList(String field);

	public String getField(String field, int index);

	public int getFieldValue(String field);

	public int getFieldValue(String field, int index);

	public float getFieldFloatValue(String field);

	public float getFieldFloatValue(String field, int index);

	public default String getFieldAsString(final String field, final int index) {
		return getField(field, index);
	}

	public default int getFieldAsInteger(final String field, final int index) {
		return getFieldValue(field, index);
	}

	public default float getFieldAsFloat(final String field, final int index) {
		return getFieldFloatValue(field, index);
	}

	public default boolean getFieldAsBoolean(final String field, final int index) {
		return getFieldValue(field, index) != 0;
	}

	public default War3ID getFieldAsWar3ID(final String field, final int index) {
		return War3ID.fromFieldValue(getField(field, index));
	}

	public default int readSLKTagInt(final String field) {
		return getFieldValue(field);
	}

	public default String readSLKTag(final String field) {
		return getField(field);
	}

	public default float readSLKTagFloat(final String field) {
		return getFieldFloatValue(field);
	}

	public default boolean readSLKTagBoolean(final String field) {
		return getFieldValue(field) != 0;
	}

	public List<? extends GameObject> getFieldAsList(String field, ObjectData objectData);

	public String getId();

	public ObjectData getTable();

	public String getName();

	public String getLegacyName();

	/** The name in the game's text files (or the map's changes to it), null for an object they give none. */
	default String getTextFileName() {
		final String name = getField("Name", 0);
		return name.isEmpty() ? null : name;
	}

	/**
	 * The object as every player of a game has it: without the values a graphics package gives the fields of its
	 * looks. What a script reads must come from here, or players with other graphics would go on with other numbers.
	 */
	default GameObject getClassic() {
		return this;
	}

	public Set<String> keySet();

	GameObject EMPTY = new GameObject() {
		@Override
		public void setField(final String field, final String value) {
		}

		@Override
		public void setField(final String slk, final String field, final String value, final int index) {
		}

		@Override
		public void setField(final String slk, final String field, final String value) {
		}

		@Override
		public void clearFieldList(final String slk, final String field) {
		}

		@Override
		public Set<String> keySet() {
			return Collections.emptySet();
		}

		@Override
		public ObjectData getTable() {
			return null;
		}

		@Override
		public String getName() {
			return "<No data>";
		}

		@Override
		public String getId() {
			return "0000";
		}

		@Override
		public int getFieldValue(final String field, final int index) {
			return 0;
		}

		@Override
		public int getFieldValue(final String field) {
			return 0;
		}

		@Override
		public float getFieldFloatValue(final String field) {
			return 0;
		}

		@Override
		public float getFieldFloatValue(final String field, final int index) {
			return 0;
		}

		@Override
		public List<? extends GameObject> getFieldAsList(final String field, final ObjectData objectData) {
			return Collections.emptyList();
		}

		@Override
		public String getField(final String field, final int index) {
			return "";
		}

		@Override
		public String getField(final String field) {
			return "";
		}

		@Override
		public List<String> getFieldAsList(final String field) {
			return Collections.emptyList();
		}

		@Override
		public String getLegacyName() {
			return "custom_0000";
		}
	};

}