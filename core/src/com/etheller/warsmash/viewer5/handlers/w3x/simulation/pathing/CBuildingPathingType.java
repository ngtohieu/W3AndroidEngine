package com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing;

import java.util.Locale;

import java.util.EnumSet;
import java.util.List;

public enum CBuildingPathingType {
	BLIGHTED,
	UNBUILDABLE,
	UNFLYABLE,
	UNWALKABLE,
	UNAMPH,
	UNFLOAT,
	BLOCKVISION;

	/** The kind of ground a word of the data names; null for one that names none, which then asks for nothing. */
	public static CBuildingPathingType parsePathingType(final String typeString) {
		final String name = typeString.trim().toUpperCase(Locale.ROOT);
		for (final CBuildingPathingType type : values()) {
			if (type.name().equals(name)) {
				return type;
			}
		}
		return null;
	}

	public static EnumSet<CBuildingPathingType> parsePathingTypeListSet(final List<String> pathingTypes) {
		final EnumSet<CBuildingPathingType> types = EnumSet.noneOf(CBuildingPathingType.class);
		if (pathingTypes == null) {
			// a unit without the field asks for nothing
			return types;
		}
		for (final String type : pathingTypes) {
			final CBuildingPathingType parsedType = parsePathingType(type);
			if (parsedType != null) {
				types.add(parsedType);
			}
		}
		return types;
	}
}
