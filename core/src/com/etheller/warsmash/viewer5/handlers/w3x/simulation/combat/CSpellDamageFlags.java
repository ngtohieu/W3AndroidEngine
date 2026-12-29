package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat;

public class CSpellDamageFlags extends CBaseDamageFlags {

	public CSpellDamageFlags() {
		super();
		this.setRanged(true);
		this.setSpell(true);
	}

	/** Damage that is only given back or passed on by an ability. */
	public static CSpellDamageFlags notOfASpell() {
		final CSpellDamageFlags flags = new CSpellDamageFlags();
		flags.setSpell(false);
		return flags;
	}

	@Override
	public boolean isAttack() {
		return false;
	}

}
