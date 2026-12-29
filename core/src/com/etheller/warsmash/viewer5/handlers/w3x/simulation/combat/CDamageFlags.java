package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat;

public interface CDamageFlags {

	boolean isAttack();

	void setAttack(boolean attack);

	boolean isRanged();

	void setRanged(boolean ranged);

	boolean isIgnoreInvulnerable();

	void setIgnoreInvulnerable(boolean ignoreInvulnerable);

	boolean isExplode();

	void setExplode(boolean explode);

	boolean isOnlyDamageSummons();

	void setOnlyDamageSummons(boolean callback);

	boolean isNonlethal();

	void setNonlethal(boolean callback);

	boolean isPassLimitedMagicImmune();

	void setPassLimitedMagicImmune(boolean limitedMagicImmune);

	/** Damage that goes on after what was answered: the unit hit neither runs from it nor strikes back. */
	boolean isUnanswered();

	void setUnanswered(boolean unanswered);

	/** Friends are called although the hit draws no answer from the unit hit. */
	boolean isHelpCalledUnanswered();

	void setHelpCalledUnanswered(boolean helpCalled);

	/** The damage of an ability, which the bonuses of its caster raise; not what an effect gives back or passes on. */
	boolean isSpell();

	void setSpell(boolean spell);

}
