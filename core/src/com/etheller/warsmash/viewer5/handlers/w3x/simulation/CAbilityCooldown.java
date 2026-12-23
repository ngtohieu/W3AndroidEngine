package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;

/** A cooldown one ability runs by itself while the other abilities under the same key keep the one they share. */
final class CAbilityCooldown {
	final CAbility ability;
	final War3ID key;
	final int startTime;
	final int expireTime;

	CAbilityCooldown(final CAbility ability, final War3ID key, final int startTime, final int expireTime) {
		this.ability = ability;
		this.key = key;
		this.startTime = startTime;
		this.expireTime = expireTime;
	}
}
