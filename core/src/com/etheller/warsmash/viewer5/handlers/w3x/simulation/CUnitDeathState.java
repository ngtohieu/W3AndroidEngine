package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedTransformationBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;

final class CUnitDeathState {
	int deathTurnTick;
	/** The game turn the unit was killed on; unlike deathTurnTick it does not move when the body lies down. */
	int killedTurnTick;
	/** The game turn the unit last died or became a corpse on, which decides the life a script reads of it. */
	@SavedDefault("2147483647")
	int diedTurnTick = Integer.MAX_VALUE;
	boolean raisable;
	boolean decays;
	boolean corpse;
	boolean boneCorpse;
	boolean freshCorpse;
	/** A corpse that lies until it is used and never decays (the Graveyard's). */
	boolean lastingCorpse;
	boolean decaySuspended;
	boolean falseDeath;
	/** What brings a reincarnating unit back and the picture where it fell; null for one saved without them. */
	CTimer reincarnationTimer;
	SimulationRenderComponent reincarnationEffect;
	boolean animatedCorpse = false;
	boolean explodesOnDeath;
	War3ID explodesOnDeathBuffId;
	/** Buffs that make the unit explode while they last, whatever it does without them. */
	int explodingBuffs;
	War3ID explodingBuffId;
	/** From when its death takes its buffs off; what counts is only the last death of a dead unit. */
	boolean takesNoBuffs;
	/** The timed form a hero died in, which it has until it is revived. */
	ABTimedTransformationBuff formUntilRevived;
	/** It died while it rose or came down to a form; brought back to life it has the height of its type. */
	boolean betweenHeights;

	boolean isExploding() {
		return this.explodesOnDeath || (this.explodingBuffs > 0);
	}

	War3ID getExplosionId() {
		return this.explodingBuffs > 0 ? this.explodingBuffId : this.explodesOnDeathBuffId;
	}

	boolean isDecayHeld() {
		return this.lastingCorpse || this.decaySuspended;
	}
}
