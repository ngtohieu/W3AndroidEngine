package com.etheller.warsmash.units;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.etheller.warsmash.util.SafeParse;
import com.etheller.warsmash.util.War3ID;

public abstract class HashedGameObject implements GameObject {
	FieldMap fields = new FieldMap();
	private Set<StringKey> blankFields;
	/**
	 * What the fields a graphics package gave another value have in the Classic data, null for one those lack; null
	 * without such fields. Every player of a game has these values, whichever graphics they play with.
	 */
	private Map<StringKey, FieldList> classicValues;
	String id;
	ObjectData parentTable;


	// The game's object data holds about a million field values, mostly the same few names and values ("0", "",
	// "_"); one copy of each keeps the data within an Android app's Java heap.
	private static final ConcurrentHashMap<String, StringKey> SHARED_KEYS = new ConcurrentHashMap<>();
	private static final ConcurrentHashMap<String, String> SHARED_VALUES = new ConcurrentHashMap<>();
	private static final ConcurrentHashMap<String, FieldList> SHARED_SINGLE_LISTS = new ConcurrentHashMap<>();
	private static final ConcurrentHashMap<FieldList, FieldList> SHARED_LISTS = new ConcurrentHashMap<>();
	private static final int MAX_SHARED_VALUE_LENGTH = 256;
	// The tables live for the process and games of different maps add their own names and values; past this many
	// entries they start over, which only costs the sharing, never correctness.
	private static final int MAX_SHARED_ENTRIES = 1 << 18;

	static StringKey sharedKey(final String field) {
		final StringKey key = SHARED_KEYS.get(field);
		if (key != null) {
			return key;
		}
		if (SHARED_KEYS.size() > MAX_SHARED_ENTRIES) {
			SHARED_KEYS.clear();
		}
		final StringKey newKey = new StringKey(field);
		// Its cached hash is published with the key through the map, so every thread sees it.
		newKey.hashCode();
		final StringKey existing = SHARED_KEYS.putIfAbsent(field, newKey);
		return existing == null ? newKey : existing;
	}

	static String sharedValue(final String value) {
		if ((value == null) || (value.length() > MAX_SHARED_VALUE_LENGTH)) {
			return value;
		}
		if (SHARED_VALUES.size() > MAX_SHARED_ENTRIES) {
			SHARED_VALUES.clear();
		}
		final String existing = SHARED_VALUES.putIfAbsent(value, value);
		return existing == null ? value : existing;
	}

	/**
	 * Drops the shared values when a map ends; objects keep the strings they already hold, so only the sharing of the
	 * next load starts over.
	 */
	public static void releaseSharedValues() {
		SHARED_VALUES.clear();
		SHARED_SINGLE_LISTS.clear();
		SHARED_LISTS.clear();
	}

	static FieldList sharedList(final String value) {
		if ((value != null) && (value.length() > MAX_SHARED_VALUE_LENGTH)) {
			return FieldList.of(value);
		}
		final FieldList known = value == null ? null : SHARED_SINGLE_LISTS.get(value);
		if (known != null) {
			return known;
		}
		final String shared = sharedValue(value);
		if (shared == null) {
			return FieldList.of(shared);
		}
		if (SHARED_SINGLE_LISTS.size() > MAX_SHARED_ENTRIES) {
			SHARED_SINGLE_LISTS.clear();
		}
		final FieldList list = FieldList.of(shared);
		final FieldList existing = SHARED_SINGLE_LISTS.putIfAbsent(shared, list);
		return existing == null ? list : existing;
	}

	static FieldList sharedList(final String[] values) {
		if (values.length == 1) {
			return sharedList(values[0]);
		}
		for (int i = 0; i < values.length; i++) {
			values[i] = sharedValue(values[i]);
		}
		return sharedListOf(values);
	}

	/** The list of values that are shared already. */
	private static FieldList sharedListOf(final String[] values) {
		final FieldList list = FieldList.of(values);
		if (SHARED_LISTS.size() > MAX_SHARED_ENTRIES) {
			SHARED_LISTS.clear();
		}
		final FieldList existing = SHARED_LISTS.putIfAbsent(list, list);
		return existing == null ? list : existing;
	}

	public HashedGameObject(final String id, final ObjectData table) {
		this.id = id;
		this.parentTable = table;
	}

	/**
	 * Skin files of 2.0 and later can give a field per graphics package ("file:sd",
	 * "file:de", "file:hd"). A value of the preferred package wins over the plain
	 * field; a fallback package is used only when the plain field is missing.
	 */
	public void applyQualitySuffixes(final String[] preferred, final String[] fallbacks) {
		final Set<String> baseNames = new HashSet<>();
		for (final StringKey key : this.fields.keyList()) {
			final String name = key.getString();
			final int colonIndex = name.indexOf(':');
			if (colonIndex > 0) {
				baseNames.add(name.substring(0, colonIndex));
			}
		}
		for (final String baseName : baseNames) {
			FieldList value = findQualityValue(baseName, preferred);
			if ((value == null) && !this.fields.containsKey(new StringKey(baseName))) {
				value = findQualityValue(baseName, fallbacks);
			}
			if (value != null) {
				this.fields.put(new StringKey(baseName), value);
			}
		}
	}

	/**
	 * Gives these fields the value of the first of the packages that has one, over the value the plain field has, so
	 * that a graphics package's models and look can be shown while the other fields keep their Classic values.
	 */
	public void applyQualityOverrides(final String[] qualities, final Set<String> baseNames) {
		for (final String baseName : baseNames) {
			final FieldList value = findQualityValue(baseName, qualities);
			if (value != null) {
				final StringKey key = sharedKey(baseName);
				final FieldList classic = this.fields.get(key);
				if (!value.equals(classic)) {
					if (this.classicValues == null) {
						this.classicValues = new HashMap<>(4);
					}
					this.classicValues.put(key, classic);
				}
				this.fields.put(key, value);
			}
		}
	}

	/** Whether a graphics package gave a field another value than the Classic data have. */
	boolean hasClassicValues() {
		return (this.classicValues != null) && !this.classicValues.isEmpty();
	}

	/** The values of the field without those of a graphics package; null when it has none. */
	FieldList classicList(final String field) {
		if (this.classicValues != null) {
			final StringKey key = new StringKey(field);
			if (this.classicValues.containsKey(key)) {
				return this.classicValues.get(key);
			}
		}
		return this.fields.get(field);
	}

	/** The field got a value that is the same with any graphics. */
	private void forgetClassic(final StringKey key) {
		if (this.classicValues != null) {
			this.classicValues.remove(key);
		}
	}

	private FieldList findQualityValue(final String baseName, final String[] qualities) {
		for (final String quality : qualities) {
			final FieldList value = this.fields.get(baseName + ":" + quality);
			if (value != null) {
				return value;
			}
		}
		return null;
	}

	public int size(){
		return this.fields.size();
	}

	@Override
	public void setField(final String slk, final String field, final String value) {
		setField(field, value);
	}

	public void setField(final String field, final String value) {
		setField(field, value, 0);
	}

	public void setField(final String field, final List<String> value) {
		final StringKey key = new StringKey(field);
		forgetClassic(key);
		if (value.isEmpty()) {
			this.fields.remove(key);
			if (this.blankFields == null) {
				this.blankFields = new HashSet<>(2);
			}
			this.blankFields.add(key);
		}
		else {
			this.fields.put(sharedKey(field), sharedList(value.toArray(new String[0])));
			if (this.blankFields != null) {
				this.blankFields.remove(key);
			}
		}
	}

	/** Gives this object the fields of the other, those left blank too; either can change its own afterwards. */
	void copyFieldsOf(final HashedGameObject other) {
		this.fields = other.fields.copy();
		this.blankFields = other.blankFields == null ? null : new HashSet<>(other.blankFields);
	}

	/**
	 * Whether a text file gave the field an empty value ("Targetart="), which keeps a base object's value from being
	 * inherited as a missing field would.
	 */
	public boolean isBlankField(final String field) {
		return (this.blankFields != null) && this.blankFields.contains(new StringKey(field));
	}

	@Override
	public String getField(final String field) {
		final FieldList list = this.fields.get(field);
		return list == null ? "" : text(list);
	}

	/** All values of a field as one text. */
	static String text(final FieldList list) {
		final String single = list.single();
		if (single != null) {
			return single;
		}
		final StringBuilder sb = new StringBuilder();
		for (int i = 0, n = list.size(); i < n; i++) {
			if (sb.length() != 0) {
				sb.append(',');
			}
			sb.append(list.get(i));
		}
		return sb.toString();
	}

	@Override
	public List<String> getFieldAsList(final String field) {
		return this.fields.get(field);
	}

	public boolean hasField(final String field) {
		return this.fields.containsKey(field);
	}

	/**
	 * Reforged tables mark a cell that takes the default with "_" where earlier data leave it empty or "-".
	 *
	 * @return whether the field holds a value rather than that placeholder
	 */
	public boolean hasFieldValue(final String field) {
		final String value = getField(field).trim();
		return !value.isEmpty() && !"_".equals(value) && !"-".equals(value);
	}

	@Override
	public int getFieldValue(final String field) {
		return SafeParse.parseInt(getField(field));
	}

	@Override
	public float getFieldFloatValue(final String field) {
		return SafeParse.parseFloat(getField(field));
	}

	@Override
	public float getFieldFloatValue(final String field, final int index) {
		return getFieldWithDefaultValue(field, index, 0f);
	}

	/** Blank, "-" and "_" are common in the data and no number parse takes them; testing first saves the exception. */
	private static boolean isPlaceholder(final String text) {
		return text.isEmpty() || "-".equals(text) || "_".equals(text);
	}

	public float getFieldWithDefaultValue(final String field, final int index, final float defaultValue) {
		final FieldList list = this.fields.get(field);
		return list == null ? defaultValue : floatAt(list, index, defaultValue);
	}

	static float floatAt(final FieldList list, final int index, final float defaultValue) {
		final int place = Math.max(index, 0);
		if (list.size() > place) {
			return SafeParse.parseFloat(list.get(place), defaultValue);
		}
		return defaultValue;
	}

	@Override
	public void setField(final String slk, final String field, final String value, final int index) {
		setField(field, value, index);
	}

	public void setField(final String field, final String value, final int index) {
		final FieldList list = this.fields.get(field);
		if (list == null) {
			// A first value at a later index is not kept, as before.
			if (index == 0) {
				this.fields.put(sharedKey(field), sharedList(value));
			}
		}
		else {
			this.fields.replace(field, withValues(list, value, index, index + 1));
		}
		setClassic(field, value, index, index + 1);
	}

	/** The list with the value at the indices from the one up to before the other. */
	private static FieldList withValues(final FieldList list, final String value, final int from, final int to) {
		final String[] values = list.toArray(Math.max(list.size(), to));
		if ((values.length == 1) && (from == 0)) {
			return sharedList(value);
		}
		for (int k = list.size(); k < from; k++) {
			values[k] = "";
		}
		Arrays.fill(values, from, to, sharedValue(value));
		return sharedListOf(values);
	}

	/** A value set in a list whose other values the graphics package changed goes into the Classic list too. */
	private void setClassic(final String field, final String value, final int from, final int to) {
		if (this.classicValues == null) {
			return;
		}
		final StringKey key = new StringKey(field);
		if (!this.classicValues.containsKey(key)) {
			return;
		}
		final FieldList list = this.classicValues.get(key);
		if (list != null) {
			this.classicValues.put(key, withValues(list, value, from, to));
		}
		else if (from == 0) {
			this.classicValues.put(key, to == 1 ? sharedList(value) : withValues(sharedList(value), value, from, to));
		}
	}

	@Override
	public void setFieldRange(final String slk, final String field, final String value, final int from, final int to) {
		setFieldRange(field, value, from, to);
	}

	/** As setting each of the indices one after the other, without a list for each of them. */
	void setFieldRange(final String field, final String value, final int from, final int to) {
		if (from >= to) {
			return;
		}
		// the first one decides whether a field that is not there comes to be
		setField(field, value, from);
		final FieldList list = this.fields.get(field);
		if ((list == null) || ((from + 1) == to)) {
			return;
		}
		this.fields.replace(field, withValues(list, value, from, to));
		setClassic(field, value, from, to);
	}

	void setField(final String field, final FieldList values) {
		final StringKey key = sharedKey(field);
		forgetClassic(key);
		this.fields.put(key, values);
	}

	/** Gives this object the field of the other, whose list, being immutable, both then share. */
	void takeField(final HashedGameObject other, final String field) {
		final StringKey key = sharedKey(field);
		this.fields.put(key, other.fields.get(field));
		forgetClassic(key);
		takeClassic(other, key);
	}

	/** Without a Classic value of its own a field takes the other's, as the field itself would. */
	void takeMissingClassic(final HashedGameObject other, final String field) {
		if (this.classicValues != null) {
			final StringKey key = sharedKey(field);
			if (this.classicValues.containsKey(key) && (this.classicValues.get(key) == null)) {
				this.classicValues.put(key, other.classicList(field));
			}
		}
	}

	/** For a row whose fields are a copy of the other's. */
	void takeAllClassic(final HashedGameObject other) {
		this.classicValues = other.classicValues == null ? null : new HashMap<>(other.classicValues);
	}

	private void takeClassic(final HashedGameObject other, final StringKey key) {
		if ((other.classicValues != null) && other.classicValues.containsKey(key)) {
			if (this.classicValues == null) {
				this.classicValues = new HashMap<>(4);
			}
			this.classicValues.put(key, other.classicValues.get(key));
		}
	}

	@Override
	public void clearFieldList(final String slk, final String field) {
		final StringKey key = new StringKey(field);
		forgetClassic(key);
		this.fields.remove(key);
	}

	@Override
	public String getField(final String field, final int index) {
		final FieldList list = this.fields.get(field);
		return list == null ? "" : textAt(list, index);
	}

	/** The value at the index, after the end of the list its last one. */
	static String textAt(final FieldList list, final int index) {
		final int size = list.size();
		return size == 0 ? "" : list.get(Math.min(Math.max(index, 0), size - 1));
	}

	@Override
	public int getFieldValue(final String field, final int index) {
		return getFieldWithDefaultValue(field, index, 0);
	}

	public int getFieldWithDefaultValue(final String field, final int index, final int defaultValue) {
		final FieldList list = this.fields.get(field);
		return list == null ? defaultValue : intAt(list, index, defaultValue);
	}

	static int intAt(final FieldList list, final int index, final int defaultValue) {
		final int place = Math.max(index, 0);
		if (list.size() > place) {
			final String text = list.get(place).trim();
			if (!isPlaceholder(text)) {
				try {
					return Integer.parseInt(text);
				}
				catch (final NumberFormatException e) {
					try {
						return (int) Float.parseFloat(text);
					}
					catch (final NumberFormatException e2) {
						// An unreadable entry leaves the default.
					}
				}
			}
		}
		return defaultValue;
	}

	@Override
	public List<GameObject> getFieldAsList(final String field, final ObjectData parentTable) {
		List<GameObject> fieldAsList;
		fieldAsList = new ArrayList<>();
		final String stringList = getField(field);
		final String[] listAsArray = stringList.split(",");
		if ((listAsArray != null) && (listAsArray.length > 0)) {
			for (final String buildingId : listAsArray) {
				final GameObject referencedUnit = parentTable.get(War3ID.listEntry(buildingId));
				if (referencedUnit != null) {
					fieldAsList.add(referencedUnit);
				}
			}
		}
		return fieldAsList;
	}

	@Override
	public String toString() {
		return getField("Name");
	}

	@Override
	public String getId() {
		return this.id;
	}

	@Override
	public String getName() {
		String name = getField("Name");
		boolean nameKnown = name.length() >= 1;
		if (!nameKnown && !getField("code").equals(this.id) && (getField("code").length() >= 4)) {
			final GameObject other = this.parentTable.get(getField("code").substring(0, 4));
			if (other != null) {
				name = other.getName();
				nameKnown = true;
			}
		}
		if (!nameKnown && (getField("EditorName").length() > 1)) {
			name = getField("EditorName");
			nameKnown = true;
		}
		if (!nameKnown && (getField("Editorname").length() > 1)) {
			name = getField("Editorname");
			nameKnown = true;
		}
		if (!nameKnown && (getField("BuffTip").length() > 1)) {
			name = getField("BuffTip");
			nameKnown = true;
		}
		if (!nameKnown && (getField("Bufftip").length() > 1)) {
			name = getField("Bufftip");
			nameKnown = true;
		}
		if (nameKnown && name.startsWith("WESTRING")) {
			if (!name.contains(" ")) {
				name = this.parentTable.getLocalizedString(name);
			}
			else {
				final String[] names = name.split(" ");
				name = "";
				for (final String subName : names) {
					if (name.length() > 0) {
						name += " ";
					}
					if (subName.startsWith("WESTRING")) {
						name += this.parentTable.getLocalizedString(subName);
					}
					else {
						name += subName;
					}
				}
			}
			if (name.startsWith("\"") && name.endsWith("\"")) {
				name = name.substring(1, name.length() - 1);
			}
			setField("Name", name);
		}
		if (!nameKnown) {
			name = this.parentTable.getLocalizedString("WESTRING_UNKNOWN") + " '" + getId() + "'";
		}
		if (getField("campaign").startsWith("1") && Character.isUpperCase(getId().charAt(0))) {
			name = getField("Propernames");
			if (name.contains(",")) {
				name = name.split(",")[0];
			}
		}
		String suf = getField("EditorSuffix");
		if ((suf.length() > 0) && !suf.equals("_")) {
			if (suf.startsWith("WESTRING")) {
				suf = this.parentTable.getLocalizedString(suf);
			}
			if (!suf.startsWith(" ")) {
				name += " ";
			}
			name += suf;
		}
		return name;
	}

	@Override
	public ObjectData getTable() {
		return this.parentTable;
	}

	@Override
	public Set<String> keySet() {
		final Set<String> keySet = new HashSet<>();
		for (final StringKey key : this.fields.keyList()) {
			keySet.add(key.getString());
		}
		return keySet;
	}
}
