package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.forsakenpaladin;

import java.util.EnumSet;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedFormerly;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderComponentModel;

/**
 * Consecration: the ground around the caster heals friendly living units (Data A) and burns enemy Undead (Data B) every
 * second, and those Undead receive less healing (Data C, percent).
 */
public class CAbilityConsecration extends CAbilityNoTargetSpellBase {
	private static final War3ID ALLY_BUFF = War3ID.fromString("BHcf");
	private static final War3ID ENEMY_BUFF = War3ID.fromString("BHce");
	private static final float INTERVAL = 1f;

	private float heal;
	private float damage;
	private float healingReduction;
	private float area;

	public CAbilityConsecration(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.consecration;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.heal = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.damage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.healingReduction = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0) / 100f;
		this.area = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final float x = caster.getX();
		final float y = caster.getY();
		final SimulationRenderComponentModel ground = simulation.spawnSpellEffectOnPoint(x, y, 0, getAlias(),
				CEffectType.AREA_EFFECT, 0);
		final int pulses = Math.max(1, Math.round(getDuration() / INTERVAL));
		final CTimer timer = new Pulses(this, caster, x, y, ground, pulses);
		timer.setRepeats(true);
		timer.setTimeoutTime(INTERVAL);
		timer.start(simulation);
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		return false;
	}

	/** A class of its own, as saves keep it: that of an earlier version knew nothing of its ability. */
	private static final class Pulses extends CTimer {
		@SavedFormerly("this$0")
		private final CAbilityConsecration ability;
		@SavedFormerly("val$caster")
		private final CUnit caster;
		@SavedFormerly("val$x")
		private final float x;
		@SavedFormerly("val$y")
		private final float y;
		@SavedFormerly("val$heal")
		private final float heal;
		@SavedFormerly("val$damage")
		private final float damage;
		@SavedFormerly("val$healingReduction")
		private final float healingReduction;
		@SavedFormerly("val$area")
		private final float area;
		@SavedFormerly("val$ground")
		private final SimulationRenderComponentModel ground;
		@SavedFormerly("val$pulses")
		private final int pulses;
		private int pulse;

		private Pulses(final CAbilityConsecration ability, final CUnit caster, final float x, final float y,
				final SimulationRenderComponentModel ground, final int pulses) {
			this.ability = ability;
			this.caster = caster;
			this.x = x;
			this.y = y;
			this.heal = ability.heal;
			this.damage = ability.damage;
			this.healingReduction = ability.healingReduction;
			this.area = ability.area;
			this.ground = ground;
			this.pulses = pulses;
		}

		private boolean reaches(final CSimulation game, final CUnit unit) {
			if (this.ability == null) {
				return !unit.isUnitType(CUnitTypeJass.MECHANICAL) && !unit.isBuilding();
			}
			final EnumSet<CTargetType> targetsAllowed = this.ability.getTargetsAllowed();
			return (!unit.isUnitType(CUnitTypeJass.MECHANICAL) || targetsAllowed.contains(CTargetType.MECHANICAL))
					&& (!unit.isBuilding() || targetsAllowed.contains(CTargetType.STRUCTURE))
					&& unit.canBeAreaTargetedBy(game, this.caster, CAreaTargetVisibility.ANY, targetsAllowed);
		}

		@Override
		public void onFire(final CSimulation game) {
			game.getWorldCollision().enumUnitsInRange(this.x, this.y, this.area, (enumUnit) -> {
				if (enumUnit.isDead() || !reaches(game, enumUnit)) {
					return false;
				}
				final boolean undead = enumUnit.isUnitType(CUnitTypeJass.UNDEAD);
				final boolean ally = enumUnit.isUnitAlly(game.getPlayer(this.caster.getPlayerIndex()));
				if (ally && !undead) {
					enumUnit.heal(game, this.heal);
					refresh(game, enumUnit, ALLY_BUFF, 1f, true);
				}
				else if (!ally && undead) {
					enumUnit.damage(game, this.caster, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
							CWeaponSoundTypeJass.WHOKNOWS.name(), this.damage);
					refresh(game, enumUnit, ENEMY_BUFF, 1f - this.healingReduction, false);
				}
				return false;
			});
			this.pulse++;
			if (this.pulse >= this.pulses) {
				pause(game);
				if (this.ground != null) {
					this.ground.remove();
				}
			}
		}
	}

	private static void refresh(final CSimulation simulation, final CUnit unit, final War3ID buffId, final float factor,
			final boolean positive) {
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof CBuffHealingModifier) && buffId.equals(ability.getAlias())) {
				unit.remove(simulation, (CBuffHealingModifier) ability);
				break;
			}
		}
		unit.add(simulation, new CBuffHealingModifier(simulation.getHandleIdAllocator().createId(), buffId,
				INTERVAL * 1.5f, factor, positive));
	}
}
