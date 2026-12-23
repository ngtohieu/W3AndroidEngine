package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.CAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;

/** What every ability written in Java takes from its data, at each level of an ability with many levels. */
class AbilityLevelDataTest {
	/** More levels than any ability of the game has. */
	private static final int LEVELS = 14;

	private final ProductionTestGame game = ProductionTestGame.create();
	private final CUnit unit = this.game.addUnit(ProductionTestGame.FOOTMAN);

	/** An ability whose fields all have another value at each level, or at every level the values of one level. */
	private static final class LevelTable implements GameObject {
		private final String code;
		private final int onlyLevel;

		private LevelTable(final String code, final int onlyLevel) {
			this.code = code;
			this.onlyLevel = onlyLevel;
		}

		private int number(final String field, final int index) {
			int split = field.length();
			while ((split > 0) && Character.isDigit(field.charAt(split - 1))) {
				split--;
			}
			final String name = field.substring(0, split);
			if ("levels".equals(name)) {
				return LEVELS;
			}
			if (split == field.length()) {
				return "checkDep".equals(name) ? 0 : 5;
			}
			final int level = this.onlyLevel == 0 ? Integer.parseInt(field.substring(split)) : this.onlyLevel;
			if ("Aroo".equals(this.code) && "DataD".equals(name)) {
				// a kind of armor
				return level % 8;
			}
			return (level * 40) + Math.floorMod(name.hashCode(), 31) + Math.max(0, index);
		}

		@Override
		public int getFieldValue(final String field, final int index) {
			return number(field, index);
		}

		@Override
		public int getFieldValue(final String field) {
			return number(field, 0);
		}

		@Override
		public float getFieldFloatValue(final String field, final int index) {
			return number(field, index);
		}

		@Override
		public float getFieldFloatValue(final String field) {
			return number(field, 0);
		}

		@Override
		public boolean getFieldAsBoolean(final String field, final int index) {
			return ((number(field, index) / 40) & 1) != 0;
		}

		@Override
		public String getField(final String field, final int index) {
			if ("code".equals(field)) {
				return this.code;
			}
			if (field.startsWith("Animnames")) {
				return "spell";
			}
			if (field.startsWith("targs")) {
				number(field, 0);
				return "ground";
			}
			return String.format("%04d", number(field, index));
		}

		@Override
		public String getField(final String field) {
			return getField(field, 0);
		}

		@Override
		public List<String> getFieldAsList(final String field) {
			if (field.startsWith("Requires")) {
				return Collections.emptyList();
			}
			return List.of(getField(field, 0));
		}

		@Override
		public List<? extends GameObject> getFieldAsList(final String field, final ObjectData objectData) {
			throw new UnsupportedOperationException(field);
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
			return this.code;
		}

		@Override
		public String getId() {
			return this.code;
		}

		@Override
		public String getLegacyName() {
			return this.code;
		}

		@Override
		public void setField(final String field, final String value) {
			throw new UnsupportedOperationException(field);
		}

		@Override
		public void setField(final String slk, final String field, final String value) {
			throw new UnsupportedOperationException(field);
		}

		@Override
		public void setField(final String slk, final String field, final String value, final int index) {
			throw new UnsupportedOperationException(field);
		}

		@Override
		public void clearFieldList(final String slk, final String field) {
			throw new UnsupportedOperationException(field);
		}
	}

	private static Map<String, CAbilityTypeDefinition> definitions() {
		final CAbilityData data = new CAbilityData(new DataTable(StringBundle.EMPTY), 1, Collections.emptyList());
		final Map<String, CAbilityTypeDefinition> definitions = new TreeMap<>();
		for (final Map.Entry<?, ?> entry : ((Map<?, ?>) TestObjects.get(data, "codeToAbilityTypeDefinition"))
				.entrySet()) {
			if (!entry.getValue().getClass().getName().contains("AbilityBuilder")) {
				definitions.put(((War3ID) entry.getKey()).asStringValue(), (CAbilityTypeDefinition) entry.getValue());
			}
		}
		return definitions;
	}

	private static String describe(final Object value, final int depth) {
		if (value == null) {
			return "null";
		}
		if ((value instanceof Number) || (value instanceof String) || (value instanceof Boolean)
				|| (value instanceof War3ID) || (value instanceof Enum)) {
			return value.toString();
		}
		final StringBuilder text = new StringBuilder();
		if (value.getClass().isArray()) {
			for (int i = 0; i < Array.getLength(value); i++) {
				text.append(describe(Array.get(value, i), depth)).append(',');
			}
			return text.toString();
		}
		if (value instanceof Collection) {
			for (final Object element : (Collection<?>) value) {
				text.append(describe(element, depth)).append(',');
			}
			return text.toString();
		}
		if ((depth > 2) || (value instanceof CAbilityType) || (value instanceof CUnit)
				|| !value.getClass().getName().startsWith("com.etheller")) {
			return "";
		}
		for (Class<?> type = value.getClass(); type != Object.class; type = type.getSuperclass()) {
			for (final Field field : type.getDeclaredFields()) {
				if (!Modifier.isStatic(field.getModifiers()) && !field.isSynthetic()) {
					text.append(field.getName()).append('=')
							.append(describe(TestObjects.get(value, field.getName()), depth + 1)).append(' ');
				}
			}
		}
		return text.toString();
	}

	/** The ability made and set to one level after the other. */
	private String ability(final CAbilityTypeDefinition definition, final LevelTable table, final int... levels) {
		final CAbilityType<?> type = definition.createAbilityType(War3ID.fromString("A000"), table);
		final CAbility ability = type.createAbility(1);
		for (final int level : levels) {
			type.setLevel(this.game, this.unit, (CLevelingAbility) ability, level);
		}
		return describe(ability, 0);
	}

	private static boolean isLeftOut(final CAbility ability) {
		final String name = ability.getClass().getName();
		return name.contains(".item.") || name.contains(".CAbilityItem") || name.contains(".inventory.")
				|| name.contains(".mine.") || name.contains("Mine") || !(ability instanceof CLevelingAbility);
	}

	@Test
	void everyValueIsThatOfTheLevel() {
		final StringBuilder faults = new StringBuilder();
		int checked = 0;
		for (final Map.Entry<String, CAbilityTypeDefinition> entry : definitions().entrySet()) {
			final String code = entry.getKey();
			final CAbilityTypeDefinition definition = entry.getValue();
			if (isLeftOut(definition.createAbilityType(War3ID.fromString("A000"), new LevelTable(code, 1))
					.createAbility(1))) {
				continue;
			}
			checked++;
			final String made = ability(definition, new LevelTable(code, 0));
			if (!made.equals(ability(definition, new LevelTable(code, 0), 1))) {
				faults.append('\n').append(code).append(" is not complete when made");
			}
			for (final int level : new int[] { 1, 2, 5, LEVELS }) {
				final String expected = ability(definition, new LevelTable(code, level), level);
				final String raised = ability(definition, new LevelTable(code, 0), level);
				final String lowered = ability(definition, new LevelTable(code, 0), LEVELS, level);
				if (!expected.equals(raised) || !expected.equals(lowered)) {
					faults.append('\n').append(code).append(" level ").append(level).append("\n  ").append(expected)
							.append("\n  ").append(raised).append("\n  ").append(lowered);
				}
			}
		}
		assertTrue(checked > 100, "abilities checked: " + checked);
		assertEquals("", faults.toString());
	}
}
