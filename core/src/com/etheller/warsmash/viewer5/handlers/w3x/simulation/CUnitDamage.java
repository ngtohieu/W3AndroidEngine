package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.List;
import com.etheller.warsmash.parsers.jass.scope.CDamageEvent;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.item.CAbilityCastOnEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.listeners.CUnitAbilityEffectReactionListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CDamageTakenPhase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenModificationListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEvasionListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackFinalDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAttackProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.listeners.CUnitAbilityProjReactionListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.listeners.CUnitAttackProjReactionListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/**
 * Damage taken by a unit, and the listeners that change or react to it.
 */
final class CUnitDamage {
	private CUnitDamage() {
	}

	static boolean checkForMiss(final CUnit self, final CSimulation simulation, final CUnit source, final boolean isAttack,
			final boolean isRanged, final CAttackType attackType, final CDamageType damageType, final float damage,
			final float bonusDamage) {
		boolean miss = false;
		// Evasion stays on an illusion but never makes it dodge in the original game.
		if (isAttack && !self.illusionState.illusion) {
			final CListenerWalk walk = simulation.getListenerWalk();
			final int first = walk.start(self.evasionListeners);
			try {
				for (int i = first, end = walk.end(); (i < end) && !miss; i++) {
					miss = walk.<CUnitAttackEvasionListener>get(i).onAttack(simulation, source, self, isAttack, isRanged,
							attackType, damageType);
				}
			}
			finally {
				walk.finish(first);
			}
			if (!miss && (self.bonusSources != null)) {
				miss = CUnitBonuses.evades(simulation, self);
			}
		}
		return miss;
	}

	static boolean checkForAttackProjReaction(final CUnit self, final CSimulation simulation, final CUnit source,
			final CAttackProjectile projectile) {
		boolean allow = true;
		final CListenerWalk walk = simulation.getListenerWalk();
		final int first = walk.start(self.attackProjReactionListeners);
		try {
			for (int i = first, end = walk.end(); (i < end) && allow; i++) {
				allow = walk.<CUnitAttackProjReactionListener>get(i).onHit(simulation, source, self, projectile);
			}
		}
		finally {
			walk.finish(first);
		}
		return allow;
	}

	static boolean checkForAbilityProjReaction(final CUnit self, final CSimulation simulation, final CUnit source,
			final CProjectile projectile) {
		boolean allow = true;
		final CListenerWalk walk = simulation.getListenerWalk();
		final int first = walk.start(self.abilityProjReactionListeners);
		try {
			for (int i = first, end = walk.end(); (i < end) && allow; i++) {
				allow = walk.<CUnitAbilityProjReactionListener>get(i).onHit(simulation, source, self, projectile);
			}
		}
		finally {
			walk.finish(first);
		}
		return allow;
	}

	static boolean checkForAbilityEffectReaction(final CUnit self, final CSimulation simulation, final CUnit source,
			final CAbility ability) {
		boolean allow = true;
		final CListenerWalk walk = simulation.getListenerWalk();
		final int first = walk.start(self.abilityEffectReactionListeners);
		try {
			for (int i = first, end = walk.end(); (i < end) && allow; i++) {
				allow = walk.<CUnitAbilityEffectReactionListener>get(i).onHit(simulation, source, self, ability);
			}
		}
		finally {
			walk.finish(first);
		}
		return allow;
	}

	static CUnitAttackSettings checkForAttackPreLaunchModification(final CUnit self, final CSimulation simulation,
			final AbilityTarget target, final CUnitAttack attack, final CUnitAttackSettings settings) {
		if (!self.attackModifiers.isEmpty()) {
			int maxPriority = 0;
			int i = 0;
			final CUnitPriorityLoopData attackModLoop = new CUnitPriorityLoopData();
			final CListenerWalk walk = simulation.getListenerWalk();
			while (i <= maxPriority) {
				attackModLoop.startLoop(i);
				final int first = walk.start(self.attackModifiers);
				try {
					for (int j = first, end = walk.end(); j < end; j++) {
						final CUnitAttackModifier modification = walk.get(j);
						int prio = modification.getPriority(simulation, self, target, attack, settings);
						if (prio > maxPriority) {
							maxPriority = prio;
						}
						if (prio == i && !attackModLoop.skipCurrentLevel()) {
							if (modification.checkPreLaunchApplication(simulation, self, target, attack, settings)) {
								modification.applyPreLaunchModification(simulation, self, target, attack, settings,
										attackModLoop);
							}
						}
					}
				}
				finally {
					walk.finish(first);
				}
				if (attackModLoop.end()) {
					break;
				}
				i++;
			}
		}
		return settings;
	}

	static CUnitAttackSettings checkForAttackModification(final CUnit self, final CSimulation simulation, final AbilityTarget target,
			final CUnitAttack attack, final CUnitAttackSettings settings) {
		if (!self.attackModifiers.isEmpty()) {
			int maxPriority = 0;
			int i = 0;
			final CUnitPriorityLoopData attackModLoop = new CUnitPriorityLoopData();
			final CListenerWalk walk = simulation.getListenerWalk();
			while (i <= maxPriority) {
				attackModLoop.startLoop(i);
				final int first = walk.start(self.attackModifiers);
				try {
					for (int j = first, end = walk.end(); j < end; j++) {
						final CUnitAttackModifier modification = walk.get(j);
						int prio = modification.getPriority(simulation, self, target, attack, settings);
						if (prio > maxPriority) {
							maxPriority = prio;
						}
						if (prio == i && !attackModLoop.skipCurrentLevel()) {
							if (modification.checkApplication(simulation, self, target, attack, settings)) {
								modification.applyModification(simulation, self, target, attack, settings, attackModLoop);
							}
						}
					}
				}
				finally {
					walk.finish(first);
				}
				if (attackModLoop.end()) {
					break;
				}
				i++;
			}
		}
		return settings;
	}

	static boolean isImmuneToDamage(final CUnit self, final CSimulation simulation, final CDamageFlags flags,
			final CAttackType attackType, final CDamageType damageType) {
		return isSparedAsNotSummoned(self, flags) || isResistant(self, simulation, flags, attackType, damageType);
	}

	private static boolean isSparedAsNotSummoned(final CUnit self, final CDamageFlags flags) {
		return flags != null && flags.isOnlyDamageSummons() && !self.illusionState.illusion
				&& !self.isUnitType(CUnitTypeJass.SUMMONED);
	}

	private static boolean isResistant(final CUnit self, final CSimulation simulation, final CDamageFlags flags,
			final CAttackType attackType, final CDamageType damageType) {
		if (simulation.getGameplayConstants().isMagicImmuneResistsDamage()) {
			if (attackType.isMagic() || damageType.isMagic()) {
				if (self.isMagicImmune() || (self.isLimitedMagicImmune() && !flags.isPassLimitedMagicImmune())) {
					return true;
				}
			} else if (attackType.isPhysical() || damageType.isPhysical()) {
				if (self.isUnitType(CUnitTypeJass.ETHEREAL)) {
					return true;
				}
			}
		} else {
			if (damageType.isOldMagic()
					&& (self.isMagicImmune() || (self.isLimitedMagicImmune() && !flags.isPassLimitedMagicImmune()))) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Runs the triggers of the damaging events (the unit's and its owner's) and returns what they were told and
	 * left, or null when none listens.
	 */
	private static CDamageEvent fireDamagingEvents(final CUnit self, final CSimulation simulation, final CUnit source,
			final CDamageFlags flags, final CAttackType attackType, final CDamageType damageType,
			final String weaponSoundType, final float damage) {
		final List<CWidgetEvent> eventList = self.getEventList(JassGameEventsWar3.EVENT_UNIT_DAMAGING);
		final CPlayer owner = simulation.getPlayer(self.getPlayerIndex());
		final boolean playerListens = (owner != null)
				&& owner.hasPlayerEvents(JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING);
		if (((eventList == null) || eventList.isEmpty()) && !playerListens) {
			return null;
		}
		final CDamageEvent damagingEvent = new CDamageEvent(self, source, true, (flags != null) && flags.isAttack(),
				(flags != null) && flags.isRanged(), damage, attackType, damageType, weaponSoundType);
		if (eventList != null) {
			for (final CWidgetEvent event : CEventLists.firing(eventList)) {
				event.fire(self, CommonTriggerExecutionScope.unitDamageScope(JassGameEventsWar3.EVENT_UNIT_DAMAGING,
						event.getTrigger(), damagingEvent, null));
			}
		}
		if (playerListens) {
			owner.fireUnitDamageEvents(damagingEvent, JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING);
		}
		return damagingEvent;
	}

	/**
	 * Measured on 1.29: a unit-target spell of another player that takes effect on a unit (Slow, Curse, Storm Bolt,
	 * Mana Burn, a Death Coil that heals) first raises the unit's damaged event with no damage, before any damage or
	 * healing it brings, and not once its caster has left the game.
	 */
	static void fireSpellHitEvent(final CUnit self, final CSimulation simulation, final CUnit source) {
		if (isGone(self, simulation)) {
			return;
		}
		final List<CWidgetEvent> eventList = self.getEventList(JassGameEventsWar3.EVENT_UNIT_DAMAGED);
		final CPlayer owner = simulation.getPlayer(self.getPlayerIndex());
		final boolean playerListens = (owner != null)
				&& owner.hasPlayerEvents(JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED);
		if (((eventList == null) || eventList.isEmpty()) && !playerListens) {
			return;
		}
		final CDamageEvent damagedEvent = new CDamageEvent(self, source, false, false, false, 0f, CAttackType.SPELLS,
				CDamageType.MAGIC, "WHOKNOWS");
		if (eventList != null) {
			for (final CWidgetEvent event : CEventLists.firing(eventList)) {
				event.fire(self, CommonTriggerExecutionScope.unitDamageScope(JassGameEventsWar3.EVENT_UNIT_DAMAGED,
						event.getTrigger(), damagedEvent, null));
			}
		}
		if (playerListens) {
			owner.fireUnitDamageEvents(damagedEvent, JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED);
		}
	}

	/** Lets the effects on the unit that work before its armor change the hit, until nothing is left of it. */
	private static void runDamageTakenPhases(final CUnit self, final CSimulation simulation, final CUnit source,
			final CDamageFlags flags, final CAttackType attackType, final CDamageType damageType,
			final CUnitAttackDamageTakenModificationListenerDamageModResult result) {
		final boolean illusion = self.illusionState.illusion;
		if (!illusion && self.damageTakenModificationListeners.isEmpty()
				&& self.finalDamageTakenModificationListeners.isEmpty()) {
			return;
		}
		// An effect may end by the hit (a broken shield) or hit other units. The lists have the newest effect first and a
		// phase starts with the oldest.
		final CListenerWalk walk = simulation.getListenerWalk();
		final int first = walk.start(self.damageTakenModificationListeners);
		final int firstFinal = walk.end();
		walk.start(self.finalDamageTakenModificationListeners);
		try {
			runDamageTakenPhases(self, simulation, source, flags, attackType, damageType, result, walk, first,
					firstFinal, walk.end());
		}
		finally {
			walk.finish(first);
		}
	}

	private static void runDamageTakenPhases(final CUnit self, final CSimulation simulation, final CUnit source,
			final CDamageFlags flags, final CAttackType attackType, final CDamageType damageType,
			final CUnitAttackDamageTakenModificationListenerDamageModResult result, final CListenerWalk walk,
			final int first, final int firstFinal, final int end) {
		final boolean illusion = self.illusionState.illusion;
		int phase = CDamageTakenPhase.FIRST - 1;
		while ((phase = nextPhase(phase, illusion, walk, first, firstFinal, end)) <= CDamageTakenPhase.AMPLIFY) {
			if (illusion && (phase == CDamageTakenPhase.ILLUSION)) {
				result.setTotalDamage(
						result.computeFinalDamage() * self.illusionState.illusionDamageTakenFactor);
			}
			result.startPhase();
			for (int i = end - 1; (i >= firstFinal) && !result.isPhaseEnded(); i--) {
				final CUnitAttackFinalDamageTakenModificationListener listener = walk.get(i);
				if (listener.getPhase() == phase) {
					if (result.computeFinalDamage() == 0) {
						return;
					}
					listener.apply(simulation, source, self, flags, attackType, damageType, result);
				}
			}
			// The only one of these among the shields (Avatar's) does not work for an illusion.
			if (illusion && (phase == CDamageTakenPhase.SHIELD)) {
				continue;
			}
			for (int i = firstFinal - 1; (i >= first) && !result.isPhaseEnded(); i--) {
				final CUnitAttackDamageTakenModificationListener listener = walk.get(i);
				if (listener.getPhase() == phase) {
					if (result.computeFinalDamage() == 0) {
						return;
					}
					listener.onDamage(simulation, source, self, flags, attackType, damageType, result);
				}
			}
		}
	}

	/** The lowest phase over this one that has an effect. */
	private static int nextPhase(final int phase, final boolean illusion, final CListenerWalk walk, final int first,
			final int firstFinal, final int end) {
		int next = illusion && (phase < CDamageTakenPhase.ILLUSION) ? CDamageTakenPhase.ILLUSION
				: Integer.MAX_VALUE;
		for (int i = first; i < end; i++) {
			final int candidate = i < firstFinal ? walk.<CUnitAttackDamageTakenModificationListener>get(i).getPhase()
					: walk.<CUnitAttackFinalDamageTakenModificationListener>get(i).getPhase();
			if ((candidate > phase) && (candidate < next)) {
				next = candidate;
			}
		}
		return next;
	}

	/**
	 * 1.29: a spell's hit for 0 (Life Drain's first) draws no answer or run, while any other hit draws one whatever its
	 * damage.
	 */
	private static boolean isAnswered(final CDamageFlags flags, final CAttackType attackType, final float damage) {
		if ((flags != null) && flags.isUnanswered()) {
			return false;
		}
		return (damage > 0) || ((damage == 0) && (attackType != CAttackType.SPELLS)
				&& !(flags instanceof CSpellDamageFlags));
	}

	private static boolean isDeadOrGone(final CUnit self, final CSimulation simulation) {
		return self.isDead() || isGone(self, simulation);
	}

	private static boolean isGone(final CUnit self, final CSimulation simulation) {
		return self.isRemovedFromGame() || simulation.isRemovalPending(self);
	}

	static float damage(final CUnit self, final CSimulation simulation, final CUnit source, final CDamageFlags flags,
			final CAttackType attackType, final CDamageType damageType, final String weaponSoundType,
			final float damage) {
		return damage(self, simulation, source, flags, attackType, damageType, weaponSoundType, damage, 0);
	}

	static float damage(final CUnit self, final CSimulation simulation, final CUnit source, final CDamageFlags flags,
			CAttackType attackType, CDamageType damageType, String weaponSoundType, float damage,
			float bonusDamage) {
		// A unit that left the game takes nothing, also from a missile or timer that still holds it.
		if (isDeadOrGone(self, simulation)) {
			return 0;
		}
		if (isImmuneToDamage(self, simulation, flags, attackType, damageType)) {
			if (isSparedAsNotSummoned(self, flags) && !isResistant(self, simulation, flags, attackType, damageType)) {
				simulation.getComputerCasting().onHarmlessHit(self, simulation, source);
			}
			return 0;
		}
		if (Float.isInfinite(damage + bonusDamage) || Float.isNaN(damage + bonusDamage)) {
			damage = CWidget.finiteDamage(damage + bonusDamage);
			bonusDamage = 0;
		}
		float trueDamage = 0;
		boolean killed = false;
		if (!self.invulnerability.invulnerable || (flags != null && (flags.isIgnoreInvulnerable() || (flags.isOnlyDamageSummons()
				&& simulation.getGameplayConstants().isInvulnerableSummonsTakeDispelDamage()
				&& self.isUnitType(CUnitTypeJass.SUMMONED))))) {

			final boolean raisedSpell = (source != null) && (source != self) && (source.bonusSources != null)
					&& (damage > 0) && CUnitBonuses.isSpellDamage(flags, attackType);
			if (raisedSpell) {
				damage = CWidget.finiteDamage(CUnitBonuses.spellDamage(simulation, source, damage));
			}
			// The damaging event runs before armor and resistance: its triggers may change the amount and the types.
			final CDamageEvent damagingEvent = fireDamagingEvents(self, simulation, source, flags, attackType,
					damageType, weaponSoundType, damage + bonusDamage);
			if (damagingEvent != null) {
				if (damagingEvent.getDamage() != (damage + bonusDamage)) {
					damage = CWidget.finiteDamage(damagingEvent.getDamage());
					bonusDamage = 0;
				}
				attackType = damagingEvent.getAttackType();
				damageType = damagingEvent.getDamageType();
				weaponSoundType = damagingEvent.getWeaponSoundType();
				if (isGone(self, simulation)) {
					return 0;
				}
			}
			final CUnitAttackDamageTakenModificationListenerDamageModResult result = new CUnitAttackDamageTakenModificationListenerDamageModResult(
					damage, bonusDamage);
			runDamageTakenPhases(self, simulation, source, flags, attackType, damageType, result);

			final float damageRatioFromArmorClass = simulation.getGameplayConstants().getDamageRatioAgainst(attackType,
					(self.isBuilding() && self.isConstructing()) ? CDefenseType.NORMAL.ordinal()
							: self.getDefenseTypeIndex());
			final float damageRatioFromDefense;
			final float defense = self.defenseState.currentDefense;
			// Measured on 1.29: a Kaboom blast (demolition) is reduced by the armor like a normal hit.
			if ((damageType != CDamageType.NORMAL && damageType != CDamageType.DEMOLITION) || (self.isBuilding() && self.isConstructing())) {
				damageRatioFromDefense = 1.0f;
			} else {
				damageRatioFromDefense = simulation.getGameplayConstants().getDamageRatioFromDefense(defense);
			}
			float unreducedDamage = CWidget.finiteDamage(result.computeFinalDamage());
			// As the item ability that reduces spell damage, it goes by the attack type.
			if ((self.bonusSources != null) && (attackType == CAttackType.SPELLS) && (unreducedDamage > 0)) {
				unreducedDamage *= CUnitBonuses.spellDamageTakenFactor(self);
			}
			trueDamage = damageRatioFromArmorClass * damageRatioFromDefense * unreducedDamage;
			final CListenerWalk walk = simulation.getListenerWalk();
			final int firstModifier = walk.start(self.damageTakenModificationListeners);
			try {
				for (int i = firstModifier, end = walk.end(); i < end; i++) {
					final CUnitAttackDamageTakenModificationListener listener = walk.get(i);
					if (listener.getPhase() == CDamageTakenPhase.ETHEREAL) {
						trueDamage = listener.onDamage(simulation, source, self, flags, attackType, damageType,
								new CUnitAttackDamageTakenModificationListenerDamageModResult(
										CWidget.finiteDamage(trueDamage), 0))
								.computeFinalDamage();
					}
				}
			}
			finally {
				walk.finish(firstModifier);
			}
			// Armor, attack type and the ethereal bonus leave at least 1 of a hit, or all of a smaller one,
			// unless one of them lets nothing through.
			if ((unreducedDamage > 0) && (trueDamage != 0)) {
				trueDamage = Math.max(trueDamage, Math.min(1f, unreducedDamage));
			}
			if ((source != null) && (trueDamage > 0)) {
				trueDamage = CWidget.finiteDamage(trueDamage)
						* simulation.getPlayer(source.getPlayerIndex()).getHandicapDamage();
				// whosyourdaddy, measured on 1.29: a Footman's 13 hits for 1300 and a script's 10 for 1000, whatever
				// the armor.
				if (simulation.getPlayer(source.getPlayerIndex()).hasCheat(CReleaseCheats.GOD_MODE)) {
					trueDamage = result.computeFinalDamage() * CReleaseCheats.GOD_MODE_DAMAGE_FACTOR;
				}
			}
			// The hit on a whosyourdaddy player's unit still fires the damage event, with no damage.
			if ((trueDamage > 0) && simulation.getPlayer(self.getPlayerIndex()).hasCheat(CReleaseCheats.GOD_MODE)) {
				trueDamage = 0;
			}

			final int firstFinalModifier = walk.start(self.finalDamageTakenModificationListeners);
			try {
				for (int i = firstFinalModifier, end = walk.end(); i < end; i++) {
					final CUnitAttackFinalDamageTakenModificationListener listener = walk.get(i);
					if (listener.getPhase() == CDamageTakenPhase.LAST) {
						trueDamage = listener.onDamage(simulation, source, self, flags, attackType, damageType,
								trueDamage);
					}
				}
			}
			finally {
				walk.finish(firstFinalModifier);
			}
			trueDamage = CWidget.finiteDamage(trueDamage);

			CUnitAggro.acquireAttackerOnHit(self, simulation, source,
					isAnswered(flags, attackType, damage + bonusDamage));
			// The event of the target it acquires is one more in which a script may remove it.
			if (isGone(self, simulation)) {
				return 0;
			}
			final List<CWidgetEvent> eventList = self.getEventList(JassGameEventsWar3.EVENT_UNIT_DAMAGED);
			final CPlayer owner = simulation.getPlayer(self.getPlayerIndex());
			final boolean playerListens = (owner != null) && owner.hasPlayerEvents(JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED);
			if (((eventList != null) && !eventList.isEmpty()) || playerListens) {
				final CDamageEvent damagedEvent = new CDamageEvent(self, source, false,
						(flags != null) && flags.isAttack(), (flags != null) && flags.isRanged(), trueDamage,
						attackType, damageType, weaponSoundType);
				if (eventList != null) {
					for (final CWidgetEvent event : CEventLists.firing(eventList)) {
						event.fire(self, CommonTriggerExecutionScope.unitDamageScope(
								JassGameEventsWar3.EVENT_UNIT_DAMAGED, event.getTrigger(), damagedEvent, null));
					}
				}
				if (playerListens) {
					owner.fireUnitDamageEvents(damagedEvent, JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED);
				}
				// BlzSetEventDamage in a damage trigger changes the damage this hit deals.
				trueDamage = CWidget.finiteDamage(damagedEvent.getDamage());
			}

			// A trigger of the events may have killed or removed the unit: it does not die of this hit once more.
			if (!isDeadOrGone(self, simulation)) {
				final boolean wasAboveMax = self.life > self.stats.maximumLife;
				final float lifeBefore = self.life;
				self.life -= trueDamage;
				if ((trueDamage < 0) && !wasAboveMax && (self.life > self.stats.maximumLife)) {
					// NOTE wasAboveMax is for that weird life drain power to drain above max... to
					// be honest that's a crazy mechanic anyway so I didn't test whether it works
					// yet
					self.life = self.stats.maximumLife;
				}
				if (flags.isNonlethal() && self.life < 1) {
					self.life = 1;
				} else if (self.life < CUnit.LIFE_UNDER_WHICH_DEAD) {
					self.life = 0;
				}
				if (self.production.constructing && (self.life < lifeBefore)) {
					self.production.constructionDamage += lifeBefore - self.life;
				}
				killed = self.isDead();
				self.stateNotifier.lifeChanged();
				CUnitStats.checkStateEvents(self, false);
				if (raisedSpell && (trueDamage > 0)) {
					CUnitBonuses.stealLifeBySpell(simulation, source, trueDamage);
				}
			}
		}
		final CListenerWalk takenWalk = simulation.getListenerWalk();
		final int firstTaken = takenWalk.start(self.damageTakenListeners);
		try {
			for (int i = firstTaken, end = takenWalk.end(); i < end; i++) {
				takenWalk.<CUnitAttackDamageTakenListener>get(i).onDamage(simulation, source, self, flags, damageType,
						damage, bonusDamage, trueDamage);
			}
		}
		finally {
			takenWalk.finish(firstTaken);
		}
		simulation.unitDamageEvent(self, weaponSoundType, self.getArmorType());
		if ((source != null) && (trueDamage > 0)) {
			simulation.unitAttackedEvent(self, source);
		}
		if (self.isDead()) {
			// A hit that a listener dealt it in between has already killed it.
			if (killed) {
				if (flags.isExplode()) {
					self.setExplodesOnDeath(true);
				}
				CUnitDeath.kill(self, simulation, source);
				CUnitAggro.alertCampOfKilled(self, simulation, source, damage + bonusDamage);
			}
		} else {
			// Any hit, also one for 0, wakes a creep from its night sleep before it answers.
			CUnitUpdate.wakeByHit(self, simulation);
			if (isAnswered(flags, attackType, damage + bonusDamage) && (self.isIdleForAttack() || CUnitAggro.isReturningFromLostTarget(self)
					|| CUnitAggro.isAttackMoving(self)
					|| CUnitAggro.isStunnedAwake(self) || (self.isFleeing() && self.isCritter()))) {
				self.queueAttackBack(simulation, source, true, false);
				// Measured: the shards of a Blizzard and the flames of a Flame Strike are answered by an attack on
				// the caster, but a unit that cannot answer does not run from the hit.
				// Other units run from the hit as from any other.
				if ((source != null) && (self.aggro.pendingAttackBackSource == source)
						&& simulation.castsSpellsByItself(self.getPlayerIndex())
						&& !simulation.isNeutralAggressive(self.getPlayerIndex())
						&& simulation.getHarmfulAreas().hurtsUnit(simulation, self, source)) {
					self.aggro.pendingAttackBackFromArea = true;
				}
			}
			self.aggro.lastCombatTick = simulation.getGameTurnTick();
			self.aggro.lastHurtTick = self.aggro.lastCombatTick;
			if ((source != null) && (source != self) && (flags != null) && flags.isAttack()) {
				self.aggro.lastAttackHitTick = self.aggro.lastCombatTick;
				CUnitAcquisition.callHealers(self, simulation, source);
			}
			if ((source != null) && (source != self)) {
				self.aggro.lastHitterId = source.getHandleId();
				CUnitAggro.noteHit(self, simulation, source);
				if (trueDamage > 0) {
					CUnitFlight.onHit(self, simulation, source);
				}
			}
			if (source != null) {
				source.aggro.lastCombatTick = self.aggro.lastCombatTick;
			}
			// Measured on 1.29: a hit that draws no answer (the later ticks of Acid Bomb and Breath of Fire) calls no
			// friends either; those of Shadow Strike do.
			if ((flags == null) || !flags.isUnanswered() || flags.isHelpCalledUnanswered()) {
				CUnitAggro.callForHelp(self, simulation, source);
			}
			simulation.getComputerCasting().onHit(self, simulation, source, (flags != null) && flags.isAttack(),
					trueDamage);
			CCreepCasting.onHit(self, simulation, source, (flags != null) && flags.isAttack(), trueDamage);
			if (self.hasEventCasts() && (source != null) && (source != self) && (trueDamage > 0)) {
				CAbilityCastOnEvent.onDamageTaken(simulation, self, source,
						(flags != null) && flags.isAttack() ? CAbilityCastOnEvent.DamageKind.ATTACK
								: CUnitBonuses.isSpellDamage(flags, attackType) ? CAbilityCastOnEvent.DamageKind.SPELL
										: CAbilityCastOnEvent.DamageKind.ANY);
			}
		}
		return trueDamage;
	}

}
