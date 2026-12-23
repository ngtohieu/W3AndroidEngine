package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.undead.lich;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPointTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;

/**
 * Death and Decay: while channeled, each unit in the area, of any owner, loses a share of its maximum life every
 * second to a clock of its own (buildings scaled by the building reduction), and the trees in the area are destroyed.
 */
public class CAbilityDeathAndDecay extends CAbilityPointTargetSpellBase {
	private float maxLifeFractionPerSecond;
	private static final float INTERVAL = 1f;
	private static final float FIRST_TREE_PULSE_DELAY = 0.3125f;

	private float buildingFactor;
	private float areaOfEffect;
	private int channelEndTick;
	private int nextPulseTick;
	private SimulationRenderComponentModel areaEffect;
	private final Map<CUnit, Integer> nextHitTicks = new LinkedHashMap<>();

	public CAbilityDeathAndDecay(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.deathanddecay;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.maxLifeFractionPerSecond = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.buildingFactor = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.areaOfEffect = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final int tick = simulation.getGameTurnTick();
		this.channelEndTick = tick + ticks(getDuration());
		this.nextPulseTick = tick + ticks(FIRST_TREE_PULSE_DELAY);
		this.nextHitTicks.clear();
		// A unit steps out when its own first hit has hurt it.
		simulation.getHarmfulAreas().add(simulation, caster, target.getX(), target.getY(), this.areaOfEffect, 0,
				getDuration(), true);
		this.areaEffect = simulation.spawnSpellEffectOnPoint(target.getX(), target.getY(), 0, getAlias(),
				CEffectType.EFFECT, 0);
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		return true;
	}

	@Override
	public boolean doChannelTick(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final int tick = simulation.getGameTurnTick();
		if (tick >= this.channelEndTick) {
			return false;
		}
		hitUnits(simulation, caster, target, tick);
		if (tick >= this.nextPulseTick) {
			this.nextPulseTick = tick + ticks(INTERVAL);
			simulation.getWorldCollision().enumDestructablesInRange(target.getX(), target.getY(), this.areaOfEffect,
					(enumDest) -> {
						if (enumDest.canBeTargetedBy(simulation, caster, CAbilityWispHarvest.TREE_ALIVE_TYPE_ONLY)) {
							enumDest.setLife(simulation, 0);
						}
						return false;
					});
		}
		return true;
	}

	/** Measured: a unit's first hit comes at random within a second of its entering the area, then one every second. */
	private void hitUnits(final CSimulation simulation, final CUnit caster, final AbilityTarget target,
			final int tick) {
		final Set<CUnit> inArea = new LinkedHashSet<>();
		simulation.getWorldCollision().enumUnitsInRange(target.getX(), target.getY(), this.areaOfEffect,
				(enumUnit) -> {
					if (enumUnit.canBeAreaTargetedBy(simulation, caster, CAreaTargetVisibility.ANY,
							getTargetsAllowed())) {
						inArea.add(enumUnit);
					}
					return false;
				});
		this.nextHitTicks.keySet().retainAll(inArea);
		for (final CUnit unit : inArea) {
			if (!this.nextHitTicks.containsKey(unit)) {
				this.nextHitTicks.put(unit, tick + ticks(simulation.getSeededRandom().nextFloat() * INTERVAL));
			}
		}
		for (final CUnit unit : inArea) {
			final Integer nextHitTick = this.nextHitTicks.get(unit);
			if (nextHitTick == null) {
				// A hit just now ended the channel.
				break;
			}
			if (tick >= nextHitTick) {
				this.nextHitTicks.put(unit, tick + ticks(INTERVAL));
				unit.damage(simulation, caster, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
						CWeaponSoundTypeJass.WHOKNOWS.name(), unit.getMaximumLife() * this.maxLifeFractionPerSecond
								* INTERVAL * (unit.isBuilding() ? this.buildingFactor : 1f));
			}
		}
	}

	@Override
	public void doChannelEnd(final CSimulation game, final CUnit unit, final AbilityTarget target,
			final boolean interrupted) {
		this.nextHitTicks.clear();
		if (this.areaEffect != null) {
			this.areaEffect.remove();
			this.areaEffect = null;
		}
	}

	private static int ticks(final float seconds) {
		return CTimer.ceilSteps(seconds);
	}
}
