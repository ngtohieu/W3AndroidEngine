package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.TreeMap;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CRegenType;

/** Values of its type a script gave to one unit; null where the unit has its type's. */
final class CUnitTypeOverrides {
	Integer goldBountyBase;
	Integer goldBountyDice;
	Integer goldBountySides;
	Integer lumberBountyBase;
	Integer lumberBountyDice;
	Integer lumberBountySides;
	Float deathTime;
	Float minimumAttackRange;
	Float castPoint;
	Float castBackswingPoint;
	String armorType;
	CRegenType lifeRegenType;
	/** What a script set of the fields that nothing but their getters reads, by field id; see {@link CUnit#setScriptField}. */
	TreeMap<Integer, Object> scriptFields;
}
