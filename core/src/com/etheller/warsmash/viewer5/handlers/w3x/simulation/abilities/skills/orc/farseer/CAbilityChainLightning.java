package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.farseer;

import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedAddedFields;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedLightning;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentLightning;

public class CAbilityChainLightning extends CAbilityTargetSpellBase implements SavedAddedFields {
	/** Also the time from the spell effect to the first damage. */
	private static final float SECONDS_BETWEEN_JUMPS = 0.25f;
	private static final float BOLT_LIFETIME_SECONDS = 2.00f;
	private String lightningNamePrimary;
	private String lightningNameSecondary;
	/** Held only by saves made when lightning types were ids; the names are made from them on load. */
	private War3ID lightningIdPrimary;
	private War3ID lightningIdSecondary;

	@Override
	public void initAddedFields(final java.util.Set<String> fieldNames) {
		if (lightningIdPrimary != null) {
			lightningNamePrimary = SavedLightning.legacyName(lightningIdPrimary);
			lightningIdPrimary = null;
		}
		if (lightningIdSecondary != null) {
			lightningNameSecondary = SavedLightning.legacyName(lightningIdSecondary);
			lightningIdSecondary = null;
		}
	}
	private float damagePerTarget;
	private float damageReductionPerTarget;
	private int numberOfTargetsHit;
	private float areaOfEffect;

	public CAbilityChainLightning(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.manaburn;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.lightningNamePrimary = AbstractCAbilityTypeDefinition.getLightningName(worldEditorAbility, level, 0);
		this.lightningNameSecondary = AbstractCAbilityTypeDefinition.getLightningName(worldEditorAbility, level, 1);
		this.damagePerTarget = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.damageReductionPerTarget = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.numberOfTargetsHit = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_B + level, 0);
		this.areaOfEffect = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if (targetUnit != null) {
			final SimulationRenderComponentLightning lightning = simulation.createLightning(caster, lightningNamePrimary,
					targetUnit);
			simulation.createTemporarySpellEffectOnUnit(targetUnit, getAlias(), CEffectType.TARGET);
			final int firstHitTick = simulation.getGameTurnTick()
					+ CTimer.ceilSteps(SECONDS_BETWEEN_JUMPS);
			final int boltLifetimeEndTick = simulation.getGameTurnTick()
					+ CTimer.ceilSteps(BOLT_LIFETIME_SECONDS);
			simulation.registerEffect(new CEffectChainLightningFirstHit(firstHitTick, boltLifetimeEndTick,
					damagePerTarget, 1.0f - damageReductionPerTarget, caster, targetUnit, lightning, getAlias(),
					lightningNameSecondary, getTargetsAllowed(), this.areaOfEffect, this.numberOfTargetsHit - 1));
		}
		return false;
	}

	/** The bolt on its way to the first target: damages it once the time is over and hands on to the jumps. */
	private static final class CEffectChainLightningFirstHit implements CEffect {
		private final int hitTick;
		private final int boltLifetimeEndTick;
		private final float damage;
		private final float remainingDamageJumpMultiplier;
		private final CUnit caster;
		private final CUnit targetUnit;
		private final SimulationRenderComponentLightning boltFx;
		private final War3ID abilityId;
		private final String jumpLightningName;
		private final EnumSet<CTargetType> jumpTargetsAllowed;
		private final float jumpRadius;
		private final int remainingJumps;

		private CEffectChainLightningFirstHit(final int hitTick, final int boltLifetimeEndTick, final float damage,
				final float remainingDamageJumpMultiplier, final CUnit caster, final CUnit targetUnit,
				final SimulationRenderComponentLightning boltFx, final War3ID abilityId,
				final String jumpLightningName, final EnumSet<CTargetType> jumpTargetsAllowed, final float jumpRadius,
				final int remainingJumps) {
			this.hitTick = hitTick;
			this.boltLifetimeEndTick = boltLifetimeEndTick;
			this.damage = damage;
			this.remainingDamageJumpMultiplier = remainingDamageJumpMultiplier;
			this.caster = caster;
			this.targetUnit = targetUnit;
			this.boltFx = boltFx;
			this.abilityId = abilityId;
			this.jumpLightningName = jumpLightningName;
			this.jumpTargetsAllowed = jumpTargetsAllowed;
			this.jumpRadius = jumpRadius;
			this.remainingJumps = remainingJumps;
		}

		@Override
		public boolean update(final CSimulation game) {
			final int gameTurnTick = game.getGameTurnTick();
			if (gameTurnTick < this.hitTick) {
				return false;
			}
			// Measured on 1.29: a first target removed from the game before the hit ends the whole chain; only the
			// lightning stays for its time.
			final boolean targetGone = this.targetUnit.isRemovedFromGame() || game.isRemovalPending(this.targetUnit);
			if (!targetGone) {
				this.targetUnit.damage(game, this.caster, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.LIGHTNING,
						CWeaponSoundTypeJass.WHOKNOWS.name(), this.damage);
			}
			final Set<CUnit> previousTargets = new HashSet<>();
			previousTargets.add(this.targetUnit);
			game.registerEffect(new CEffectChainLightningBolt(this.boltLifetimeEndTick,
					gameTurnTick + CTimer.ceilSteps(SECONDS_BETWEEN_JUMPS),
					this.damage * this.remainingDamageJumpMultiplier, this.remainingDamageJumpMultiplier, this.caster,
					this.targetUnit, this.boltFx, this.abilityId, this.jumpLightningName, this.jumpTargetsAllowed,
					this.jumpRadius, targetGone ? 0 : this.remainingJumps, previousTargets));
			return true;
		}
	}

	private static final class CEffectChainLightningBolt implements CEffect, SavedAddedFields {

		private final int boltLifetimeEndTick;
		private final float remainingDamage;
		private final float remainingDamageJumpMultiplier;
		private final CUnit caster;
		private final CUnit targetUnit;
		private final SimulationRenderComponentLightning boltFx;
		private final War3ID abilityId;
		private String jumpLightningName;
		/** Held only by saves made when lightning types were ids. */
		private War3ID jumpLightningId;

		@Override
		public void initAddedFields(final java.util.Set<String> fieldNames) {
			if (jumpLightningId != null) {
				jumpLightningName = SavedLightning.legacyName(jumpLightningId);
				jumpLightningId = null;
			}
		}
		private final EnumSet<CTargetType> jumpTargetsAllowed;
		private final float jumpRadius;
		private final int remainingJumps;
		private int jumpDelayEndTick;

		private final Set<CUnit> previousTargets;

		public CEffectChainLightningBolt(final int boltLifetimeEndTick, final int jumpDelayEndTick,
				final float remainingDamage, final float remainingDamageJumpMultiplier, final CUnit caster,
				final CUnit targetUnit, final SimulationRenderComponentLightning boltFx, final War3ID abilityId,
				final String jumpLightningName, final EnumSet<CTargetType> jumpTargetsAllowed, final float jumpRadius,
				final int remainingJumps, final Set<CUnit> previousTargets) {
			this.boltLifetimeEndTick = boltLifetimeEndTick;
			this.jumpDelayEndTick = jumpDelayEndTick;
			this.remainingDamage = remainingDamage;
			this.remainingDamageJumpMultiplier = remainingDamageJumpMultiplier;
			this.caster = caster;
			this.targetUnit = targetUnit;
			this.boltFx = boltFx;
			this.abilityId = abilityId;
			this.jumpLightningName = jumpLightningName;
			this.jumpTargetsAllowed = jumpTargetsAllowed;
			this.jumpRadius = jumpRadius;
			this.remainingJumps = remainingJumps;
			this.previousTargets = previousTargets;
		}

		@Override
		public boolean update(final CSimulation game) {
			final int gameTurnTick = game.getGameTurnTick();
			if ((gameTurnTick >= jumpDelayEndTick) && (remainingJumps > 0)) {
				final List<CUnit> possibleJumpTargets = new ArrayList<>();
				game.getWorldCollision().enumUnitsInRange(targetUnit.getX(), targetUnit.getY(), jumpRadius,
						(enumUnit) -> {
							if (enumUnit.canBeTargetedBy(game, caster, jumpTargetsAllowed)
									&& !previousTargets.contains(enumUnit)) {
								possibleJumpTargets.add(enumUnit);
							}
							return false;
						});
				if (!possibleJumpTargets.isEmpty()) {
					final CUnit nextJumpTarget = possibleJumpTargets
							.get(game.getSeededRandom().nextInt(possibleJumpTargets.size()));

					final SimulationRenderComponentLightning lightning = game.createLightning(targetUnit,
							jumpLightningName, nextJumpTarget);
					game.createTemporarySpellEffectOnUnit(nextJumpTarget, abilityId, CEffectType.TARGET);
					final int jumpDelayEndTick = gameTurnTick
							+ CTimer.ceilSteps(SECONDS_BETWEEN_JUMPS);
					final int boltLifetimeEndTick = gameTurnTick
							+ CTimer.ceilSteps(BOLT_LIFETIME_SECONDS);
					nextJumpTarget.damage(game, caster, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.LIGHTNING,
							CWeaponSoundTypeJass.WHOKNOWS.name(), remainingDamage);
					previousTargets.add(nextJumpTarget);
					game.registerEffect(new CEffectChainLightningBolt(boltLifetimeEndTick, jumpDelayEndTick,
							remainingDamage * remainingDamageJumpMultiplier, remainingDamageJumpMultiplier, caster,
							nextJumpTarget, lightning, abilityId, jumpLightningName, jumpTargetsAllowed, jumpRadius,
							remainingJumps - 1, previousTargets));
				}
				this.jumpDelayEndTick = Integer.MAX_VALUE;
			}
			final boolean done = gameTurnTick >= boltLifetimeEndTick;
			if (done) {
				boltFx.remove();
			}
			return done;
		}
	}
}
