package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.units;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTargetingBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponent;
import java.util.Arrays;

/**
 * Create Corpse (Graveyard): once built, the graveyard raises its gravestones in a ring around itself and lays a
 * corpse beyond an empty one at once and then after every interval, up to one corpse per gravestone. The corpses do not
 * decay until they are taken or the graveyard is gone.
 */
public class CAbilityCreateCorpse extends CAbilityPassiveSpellBase {
	private int maximumCorpses;
	private float gravestoneRadius;
	private float corpseRadius;
	private float interval;
	private War3ID corpseUnitType;

	private SimulationRenderComponent[] gravestones;
	private CUnit[] corpses;
	private int ticksTowardsCorpse;
	private boolean built;

	public CAbilityCreateCorpse(final int handleId, final War3ID alias) {
		super(handleId, alias, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.maximumCorpses = Math.min(AbilityFields.MOST_AT_ONCE,
				worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0));
		this.gravestoneRadius = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.corpseRadius = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.interval = worldEditorAbility.getFieldAsFloat(AbilityFields.COOLDOWN + level, 0);
		final String unitType = worldEditorAbility.getFieldAsString(AbilityFields.UNIT_ID + level, 0);
		this.corpseUnitType = (unitType == null) || (unitType.length() != 4) ? null : War3ID.fromString(unitType);
	}

	/**
	 * Measured on 1.29: the ring starts at the top of the map and goes clockwise, whichever way the Graveyard faces, and
	 * all gravestones and corpses face the same way.
	 */
	static float ringX(final int slot, final int slots, final float radius) {
		return (float) (StrictMath.sin(((Math.PI * 2) * slot) / slots) * radius);
	}

	static float ringY(final int slot, final int slots, final float radius) {
		return (float) (StrictMath.cos(((Math.PI * 2) * slot) / slots) * radius);
	}

	@Override
	protected void onSetDisabled(final boolean disabled, final boolean wasDisabled, final CAbilityDisableType type) {
		if (!disabled && (type == CAbilityDisableType.CONSTRUCTION)) {
			this.built = true;
		}
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (isDisabled() || unit.isDead() || unit.isConstructing() || (this.corpseUnitType == null)
				|| (this.maximumCorpses <= 0)) {
			return;
		}
		if (this.gravestones == null) {
			this.corpses = new CUnit[this.maximumCorpses];
			addGravestones(game, unit);
			// Measured on 1.29: a Graveyard that is just there has its first corpse at once, one an Acolyte has built
			// only after the first interval.
			this.ticksTowardsCorpse = this.built ? 0
					: CTimer.ceilSteps(this.interval) - 1;
		}
		if (this.corpses.length != this.maximumCorpses) {
			// The level changed: the corpses that still have a place keep it.
			for (int i = this.maximumCorpses; i < this.corpses.length; i++) {
				if (this.corpses[i] != null) {
					this.corpses[i].endLastingCorpse(game);
				}
			}
			this.corpses = Arrays.copyOf(this.corpses, this.maximumCorpses);
			removeGravestones();
			addGravestones(game, unit);
		}
		int emptySlot = -1;
		for (int i = 0; i < this.maximumCorpses; i++) {
			final CUnit corpse = this.corpses[i];
			if ((corpse == null) || !corpse.isDead() || corpse.isHidden() || isBeingEaten(corpse)) {
				if (corpse != null) {
					corpse.endLastingCorpse(game);
				}
				this.corpses[i] = null;
				if (emptySlot == -1) {
					emptySlot = i;
				}
			}
		}
		if (emptySlot == -1) {
			this.ticksTowardsCorpse = 0;
			return;
		}
		if (unit.isPausedByScript()) {
			// The first step after the pause is the start of a full interval.
			this.ticksTowardsCorpse = -1;
			return;
		}
		this.ticksTowardsCorpse++;
		if ((this.ticksTowardsCorpse * WarsmashConstants.SIMULATION_STEP_TIME) >= this.interval) {
			this.ticksTowardsCorpse = 0;
			final CUnit corpse = game.createLastingCorpse(this.corpseUnitType,
					unit.getX() + ringX(emptySlot, this.maximumCorpses, this.corpseRadius),
					unit.getY() + ringY(emptySlot, this.maximumCorpses, this.corpseRadius));
			if (corpse != null) {
				this.corpses[emptySlot] = corpse;
			}
		}
	}

	/** Measured on 1.29: the place is free as soon as a Ghoul starts to cannibalize its corpse. */
	private static boolean isBeingEaten(final CUnit corpse) {
		return corpse.getFirstAbilityOfType(ABTargetingBuff.class) != null;
	}

	private void addGravestones(final CSimulation game, final CUnit unit) {
		this.gravestones = new SimulationRenderComponent[this.maximumCorpses];
		for (int i = 0; i < this.maximumCorpses; i++) {
			this.gravestones[i] = game.spawnSpellEffectOnPoint(
					unit.getX() + ringX(i, this.maximumCorpses, this.gravestoneRadius),
					unit.getY() + ringY(i, this.maximumCorpses, this.gravestoneRadius), 0, getAlias(),
					CEffectType.SPECIAL, 0);
		}
	}

	private void removeGravestones() {
		if (this.gravestones != null) {
			for (final SimulationRenderComponent gravestone : this.gravestones) {
				if (gravestone != null) {
					gravestone.remove();
				}
			}
			this.gravestones = null;
		}
	}

	/** The corpses left behind start to decay. */
	private void releaseCorpses(final CSimulation game) {
		if (this.corpses != null) {
			for (int i = 0; i < this.corpses.length; i++) {
				if (this.corpses[i] != null) {
					this.corpses[i].endLastingCorpse(game);
					this.corpses[i] = null;
				}
			}
		}
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		removeGravestones();
		releaseCorpses(game);
	}

	@Override
	public void onUnitRemovedFromGame(final CSimulation game, final CUnit unit) {
		removeGravestones();
		releaseCorpses(game);
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit unit) {
		removeGravestones();
		releaseCorpses(game);
	}
}
