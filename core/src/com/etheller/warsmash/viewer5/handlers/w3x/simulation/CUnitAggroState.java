package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;

final class CUnitAggroState {
	int nextCallForHelpTick;
	CUnit pendingAttackBackSource;
	CUnit pendingSpellAnswerSource;
	CUnit spellMissileSource;
	boolean pendingAttackBackWasHit;
	boolean pendingAttackBackHelp;
	// The current fight began as an answer to a call for help, not as the unit's own acquisition.
	boolean fightFromHelpCall;
	boolean pendingAttackBackFromArea;
	int fleeMoveResetCount = -1;
	/** An instant spell that keeps the unit from attacking by itself was cast in a fight it had begun by itself. */
	boolean castInOwnFight;
	/** No longer used; games saved before have it. */
	boolean fleeingOnAttackMove;
	CUnit.CreepCamp creepCamp;
	boolean guarding;
	boolean guardPositionRemoved;
	float guardX;
	float guardY;
	int lastCombatTick;
	int lastHurtTick = Integer.MIN_VALUE / 2;
	/** The step an attack last hit the unit, 0 for never. */
	int lastAttackHitTick;
	/** Handle of the other unit that hurt this one last, 0 for none; not the unit, which may leave the game. */
	int lastHitterId;
	CUnit hitCastSource;
	int hitCastTick = Integer.MIN_VALUE / 2;
	int guardReturn = CUnit.GUARD_RETURN_NONE;
	boolean guardEngaged;
	int guardAwayTick = -1;
	boolean wanderer;
	boolean postSet;
	/** A script moved the unit off its post with SetUnitX or SetUnitY, to the place below; the post stayed. */
	boolean postLeft;
	float postLeftX;
	float postLeftY;
	boolean postFight;
	boolean postFightFromArea;
	int nextSpellHelpTick;
	int idleChannelLooks;
	/** The units within the range of each spell that a computer player's unit casts on those who come near. */
	Map<CAbility, List<CUnit>> spellRangeUnits;
	int spellRangeAbilities;
	/** The attacker a computer player's unit steps back from at its next update. */
	CUnit pendingFlightSource;
	/** What a worker was doing when it ran from a hit; it goes back to it. */
	COrder workLeftInFlight;
	/** Where a creep that woke for a structure attack-moves to. */
	AbilityPointTarget structureWalkTarget;

	/** For a unit gone from the game: those it would still have answered. */
	void forgetSources() {
		this.pendingAttackBackSource = null;
		this.pendingSpellAnswerSource = null;
		this.spellMissileSource = null;
		this.hitCastSource = null;
		this.pendingFlightSource = null;
		this.lastHitterId = 0;
	}

	void addSpellRange(final CAbility ability) {
		if (this.spellRangeUnits == null) {
			this.spellRangeUnits = new LinkedHashMap<>();
		}
		this.spellRangeUnits.computeIfAbsent(ability, (key) -> new ArrayList<>());
	}
}
