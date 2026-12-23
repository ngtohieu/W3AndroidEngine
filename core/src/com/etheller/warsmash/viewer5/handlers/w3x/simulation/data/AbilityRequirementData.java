package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;

/**
 * The ability data of a map whose constants look the requirements of an ability up by the id of the ability it was
 * made from (DepCheckAlias 0). Every other field stays the ability's own, whether it checks requirements at all too.
 */
public final class AbilityRequirementData implements ObjectData {
	private final ObjectData data;
	/** By the row it stands for: an ability keeps the one object it is given out as, which a saved game names it by. */
	private final Map<GameObject, GameObject> redirected = new IdentityHashMap<>();

	private AbilityRequirementData(final ObjectData data) {
		this.data = data;
		for (final String id : data.keySet()) {
			final GameObject ability = data.get(id);
			final GameObject source = data.get(requirementId(ability, false));
			if ((source != null) && (source != ability)) {
				this.redirected.put(ability, new RedirectedAbility(ability, source));
			}
		}
	}

	/** The data itself when requirements go by the ability's own id, so such a map reads exactly as before. */
	public static ObjectData of(final ObjectData data, final CGameplayConstants constants) {
		return constants.isDepCheckAlias() ? data : new AbilityRequirementData(data);
	}

	/** The id whose row holds the requirements of an ability. */
	static String requirementId(final GameObject ability, final boolean depCheckAlias) {
		final String code = depCheckAlias ? null : ability.readSLKTag(AbilityFields.CODE);
		return (code == null) || (code.length() != 4) ? ability.getId() : code;
	}

	@Override
	public GameObject get(final String id) {
		final GameObject ability = this.data.get(id);
		final GameObject redirect = this.redirected.get(ability);
		return redirect == null ? ability : redirect;
	}

	@Override
	public void cloneUnit(final String parentId, final String cloneId) {
		this.data.cloneUnit(parentId, cloneId);
	}

	@Override
	public void inheritFrom(final String childKey, final String parentKey) {
		this.data.inheritFrom(childKey, parentKey);
	}

	@Override
	public void setValue(final String slk, final String id, final String field, final String value) {
		this.data.setValue(slk, id, field, value);
	}

	@Override
	public Set<String> keySet() {
		return this.data.keySet();
	}

	@Override
	public String getLocalizedString(final String key) {
		return this.data.getLocalizedString(key);
	}

	private static final class RedirectedAbility implements GameObject {
		private final GameObject own;
		private final GameObject requirementSource;

		private RedirectedAbility(final GameObject own, final GameObject requirementSource) {
			this.own = own;
			this.requirementSource = requirementSource;
		}

		private GameObject source(final String field) {
			return AbilityFields.REQUIREMENTS.equalsIgnoreCase(field)
					|| AbilityFields.REQUIREMENT_LEVELS.equalsIgnoreCase(field) ? this.requirementSource : this.own;
		}

		@Override
		public String getField(final String field) {
			return source(field).getField(field);
		}

		@Override
		public String getField(final String field, final int index) {
			return source(field).getField(field, index);
		}

		@Override
		public List<String> getFieldAsList(final String field) {
			return source(field).getFieldAsList(field);
		}

		@Override
		public List<? extends GameObject> getFieldAsList(final String field, final ObjectData objectData) {
			return source(field).getFieldAsList(field, objectData);
		}

		@Override
		public int getFieldValue(final String field) {
			return source(field).getFieldValue(field);
		}

		@Override
		public int getFieldValue(final String field, final int index) {
			return source(field).getFieldValue(field, index);
		}

		@Override
		public float getFieldFloatValue(final String field) {
			return source(field).getFieldFloatValue(field);
		}

		@Override
		public float getFieldFloatValue(final String field, final int index) {
			return source(field).getFieldFloatValue(field, index);
		}

		@Override
		public void setField(final String field, final String value) {
			this.own.setField(field, value);
		}

		@Override
		public void setField(final String slk, final String field, final String value) {
			this.own.setField(slk, field, value);
		}

		@Override
		public void setField(final String slk, final String field, final String value, final int index) {
			this.own.setField(slk, field, value, index);
		}

		@Override
		public void clearFieldList(final String slk, final String field) {
			this.own.clearFieldList(slk, field);
		}

		@Override
		public String getId() {
			return this.own.getId();
		}

		@Override
		public ObjectData getTable() {
			return this.own.getTable();
		}

		@Override
		public String getName() {
			return this.own.getName();
		}

		@Override
		public String getLegacyName() {
			return this.own.getLegacyName();
		}

		@Override
		public Set<String> keySet() {
			return this.own.keySet();
		}
	}
}
