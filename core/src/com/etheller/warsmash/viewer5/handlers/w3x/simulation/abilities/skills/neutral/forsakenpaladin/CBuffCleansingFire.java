package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin;

import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;

public class CBuffCleansingFire extends CBuffTimed {
	private final float damageBonus;
	/** The bonus of every attack in a game saved before each attack's own was kept. */
	private int applied;
	/** The bonus of each attack, in the order of the unit's attacks. */
	private int[] appliedToAttacks;

	public CBuffCleansingFire(final int handleId, final War3ID alias, final float duration, final float damageBonus) {
		super(handleId, alias, alias, duration);
		this.damageBonus = damageBonus;
	}

	@Override
	protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		final List<CUnitAttack> attacks = unit.getUnitSpecificAttacks();
		this.appliedToAttacks = new int[attacks.size()];
		for (int i = 0; i < attacks.size(); i++) {
			final CUnitAttack attack = attacks.get(i);
			this.appliedToAttacks[i] = Math.round(attack.getDamageBase() * this.damageBonus);
			attack.setTemporaryDamageBonus(attack.getTemporaryDamageBonus() + this.appliedToAttacks[i]);
		}
	}

	/** The attacks of the new type are fresh copies without the bonus. */
	@Override
	public void onSetUnitType(final CSimulation game, final CUnit unit) {
		onBuffAdd(game, unit);
	}

	@Override
	protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		final List<CUnitAttack> attacks = unit.getUnitSpecificAttacks();
		for (int i = 0; i < attacks.size(); i++) {
			final CUnitAttack attack = attacks.get(i);
			attack.setTemporaryDamageBonus(attack.getTemporaryDamageBonus()
					- (this.appliedToAttacks == null ? this.applied : this.appliedToAttacks[i]));
		}
	}

	@Override
	public boolean isTimedLifeBar() {
		return false;
	}

	@Override
	public boolean isPositive() {
		return true;
	}

	@Override
	public boolean isDispellable() {
		return true;
	}

	@Override
	public boolean isMagic() {
		return true;
	}
}
