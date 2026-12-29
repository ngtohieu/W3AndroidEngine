package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;

/** The attacks of the unit let their target take the share of Data A more spell damage for the duration. */
public class CAbilitySpellWeakness extends CAbilityPassiveSpellBase implements CUnitAttackPostDamageListener {
	private float share;
	private War3ID buffId;

	public CAbilitySpellWeakness(final int handleId, final War3ID code, final War3ID alias) {
		super(handleId, code, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.share = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		unit.addPostDamageListener(this);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		unit.removePostDamageListener(this);
	}

	@Override
	public void onHit(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
			final CUnitAttack attack, final float damage, final CUnitPriorityLoopData postListenerLoop) {
		final CUnit enemy = target.visit(AbilityTargetVisitor.UNIT);
		if ((enemy != null) && !enemy.isDead()) {
			CBuffStatChanges.renew(simulation, enemy,
					new CBuffStatChanges(simulation.getHandleIdAllocator().createId(), getAlias(), this.buffId,
							getDurationForTarget(enemy), false, new CStatChanges().spellResistance(-this.share)));
		}
	}

	@Override
	public int getPriority(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
			final CUnitAttack attack) {
		return 0;
	}
}
