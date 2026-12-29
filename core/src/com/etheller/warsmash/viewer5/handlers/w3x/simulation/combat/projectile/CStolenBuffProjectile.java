package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

/**
 * What brings a stolen buff to its receiver. Measured on 1.29: the unit it was stolen from has it until this arrives, and
 * keeps it when the receiver has died or left the game by then. It is no spell cast on the receiver, who answers nobody
 * for it.
 */
public final class CStolenBuffProjectile extends CSpellArtProjectile {
	private final CUnit recipient;
	private final CBuff buff;
	private final War3ID spellAlias;

	public CStolenBuffProjectile(final float x, final float y, final float speed, final CUnit recipient,
			final boolean homingEnabled, final CUnit source, final CBuff buff, final War3ID spellAlias) {
		super(x, y, speed, recipient, homingEnabled, source);
		this.recipient = recipient;
		this.buff = buff;
		this.spellAlias = spellAlias;
	}

	@Override
	protected void onHitTarget(final CSimulation game) {
		if (isTargetGone(game) || this.recipient.isDead() || !isStillOnOwner()) {
			return;
		}
		getSource().remove(game, this.buff);
		this.recipient.add(game, this.buff);
		game.createTemporarySpellEffectOnUnit(this.recipient, this.spellAlias, CEffectType.SPECIAL);
	}

	/** Whether it is on its way with this very buff. */
	public boolean brings(final CBuff buff) {
		return !isDone() && (this.buff == buff);
	}

	/** It may have run out, been dispelled or been stolen by another meanwhile. */
	private boolean isStillOnOwner() {
		for (final CAbility ability : getSource().getAbilities()) {
			// by identity: buffs compare equal across sources
			if (ability == this.buff) {
				return true;
			}
		}
		return false;
	}
}
