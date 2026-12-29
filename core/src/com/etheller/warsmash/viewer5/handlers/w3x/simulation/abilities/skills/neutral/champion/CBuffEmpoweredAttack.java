package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEffectListenerStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerPriority;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;

/** Waits for the attack it makes stronger. */
public class CBuffEmpoweredAttack extends CBuffStatChanges
		implements CUnitAttackPreDamageListener, CUnitAttackPostDamageListener, CUnitAttackModifier {
	private final CAbilityEmpoweredAttack ability;
	private boolean struck;

	public CBuffEmpoweredAttack(final int handleId, final War3ID code, final float duration,
			final CAbilityEmpoweredAttack ability) {
		super(handleId, code, War3ID.NONE, duration, true, new CStatChanges());
		this.ability = ability;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		super.onBuffAdd(game, unit);
		unit.addPreDamageListener(CUnitAttackPreDamageListenerPriority.STACKING, this);
		unit.addPostDamageListener(this);
		unit.addAttackModifier(this);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		super.onBuffRemove(game, unit);
		unit.removePreDamageListener(CUnitAttackPreDamageListenerPriority.STACKING, this);
		unit.removePostDamageListener(this);
		unit.removeAttackModifier(this);
	}

	@Override
	public CUnitAttackEffectListenerStacking onAttack(final CSimulation simulation, final CUnit attacker,
			final AbilityTarget target, final AbilityPointTarget attackImpactLocation, final CUnitAttack attack,
			final CUnitAttackSettings settings, final CUnitAttackPreDamageListenerDamageModResult damageResult) {
		if (!this.struck && !damageResult.isMiss() && this.ability.canStrike(simulation, attacker, target)) {
			this.struck = true;
			damageResult.addBonusDamage(this.ability.getDamage());
		}
		return new CUnitAttackEffectListenerStacking();
	}

	@Override
	public void onHit(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
			final CUnitAttack attack, final float damage, final CUnitPriorityLoopData postListenerLoop) {
		final CUnit enemy = target.visit(AbilityTargetVisitor.UNIT);
		if (this.struck && (enemy != null)) {
			attacker.remove(simulation, this);
			this.ability.strike(simulation, attacker, enemy);
		}
	}

	@Override
	public int getPriority(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
			final CUnitAttack attack) {
		return 0;
	}

	@Override
	public int getPriority(final CSimulation simulation, final CUnit source, final AbilityTarget target,
			final CUnitAttack attack, final CUnitAttackSettings settings) {
		return 0;
	}

	@Override
	public boolean checkPreLaunchApplication(final CSimulation simulation, final CUnit source,
			final AbilityTarget target, final CUnitAttack attack, final CUnitAttackSettings settings) {
		return this.ability.canStrike(simulation, source, target);
	}

	@Override
	public void applyPreLaunchModification(final CSimulation simulation, final CUnit unit, final AbilityTarget target,
			final CUnitAttack unitAttack, final CUnitAttackSettings settings, final CUnitPriorityLoopData loop) {
		settings.addAnimationNames(this.ability.getCastingSecondaryTags());
	}

	@Override
	public boolean checkApplication(final CSimulation simulation, final CUnit source, final AbilityTarget target,
			final CUnitAttack attack, final CUnitAttackSettings settings) {
		return false;
	}

	@Override
	public void applyModification(final CSimulation simulation, final CUnit source, final AbilityTarget target,
			final CUnitAttack attack, final CUnitAttackSettings settings, final CUnitPriorityLoopData loop) {
	}
}
