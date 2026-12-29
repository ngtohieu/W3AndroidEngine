package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackDamageTakenListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * Every attack on the unit gives it Data A armor, up to Data B. There it also has Data C percent spell resistance and
 * Data D percent attack damage. All is lost after the duration without an attack.
 */
public class CAbilityGrowingArmor extends CAbilityPassiveSpellBase implements CUnitAttackDamageTakenListener {
	private float armorPerAttack;
	private float maximumArmor;
	private float spellResistance;
	private float attackDamage;
	private float armor;
	private int endTick;
	private CStatChanges changes;

	public CAbilityGrowingArmor(final int handleId, final War3ID code, final War3ID alias) {
		super(handleId, code, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.armorPerAttack = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.maximumArmor = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.spellResistance = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0) / 100f;
		this.attackDamage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0) / 100f;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		unit.addDamageTakenListener(this);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		unit.removeDamageTakenListener(this);
		setArmor(game, unit, 0);
	}

	@Override
	public void onDamage(final CSimulation simulation, final CUnit attacker, final CUnit target,
			final CDamageFlags flags, final CDamageType damageType, final float damage, final float bonusDamage,
			final float trueDamage) {
		if ((flags == null) || !flags.isAttack() || target.isDead()) {
			return;
		}
		this.endTick = simulation.getGameTurnTick() + CTimer.wholeSteps(getDurationForTarget(target));
		if (this.armor < this.maximumArmor) {
			setArmor(simulation, target, Math.min(this.maximumArmor, this.armor + this.armorPerAttack));
		}
	}

	private void setArmor(final CSimulation game, final CUnit unit, final float armor) {
		if (this.changes != null) {
			this.changes.take(game, unit);
			this.changes = null;
		}
		this.armor = armor;
		if (armor > 0) {
			this.changes = new CStatChanges().stat(NonStackingStatBuffType.DEF, armor);
			if (armor >= this.maximumArmor) {
				this.changes.spellResistance(this.spellResistance).attackDamageShare(this.attackDamage);
			}
			this.changes.give(game, unit);
		}
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if ((this.armor > 0) && (game.getGameTurnTick() >= this.endTick)) {
			setArmor(game, unit, 0);
		}
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit unit) {
		setArmor(game, unit, 0);
	}
}
