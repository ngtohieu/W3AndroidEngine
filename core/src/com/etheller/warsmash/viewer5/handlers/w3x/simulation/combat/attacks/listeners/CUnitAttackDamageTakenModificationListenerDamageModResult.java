package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners;

public class CUnitAttackDamageTakenModificationListenerDamageModResult {
	private float baseDamage;
	private float bonusDamage;
	private float damageMultiplier;
	private boolean phaseEnded;
	
	public CUnitAttackDamageTakenModificationListenerDamageModResult(float baseDamage, float bonusDamage) {
		this.baseDamage = baseDamage;
		this.bonusDamage = bonusDamage;
		this.damageMultiplier = 1;
		
	}

	public float getBaseDamage() {
		return baseDamage;
	}

	public void setBaseDamage(float baseDamage) {
		this.baseDamage = baseDamage;
	}

	public float getBonusDamage() {
		return bonusDamage;
	}

	public void setBonusDamage(float bonusDamage) {
		this.bonusDamage = bonusDamage;
	}

	public void addBonusDamage(float bonusDamage) {
		this.bonusDamage += bonusDamage;
	}

	public float getDamageMultiplier() {
		return damageMultiplier;
	}

	public void setDamageMultiplier(float damageMultiplier) {
		this.damageMultiplier = damageMultiplier;
	}

	public void addDamageMultiplier(float damageMultiplier) {
		this.damageMultiplier *= damageMultiplier;
	}

	/** The whole damage, bonus included, becomes this. */
	public void setTotalDamage(final float totalDamage) {
		if (totalDamage != computeFinalDamage()) {
			this.baseDamage = totalDamage;
			this.bonusDamage = 0;
			this.damageMultiplier = 1;
		}
	}

	/** No later effect of the phase that is running changes this hit. */
	public void endPhase() {
		this.phaseEnded = true;
	}

	public void startPhase() {
		this.phaseEnded = false;
	}

	public boolean isPhaseEnded() {
		return this.phaseEnded;
	}

	public float computeFinalDamage() {
		return (baseDamage * damageMultiplier) + bonusDamage;
	}
}
