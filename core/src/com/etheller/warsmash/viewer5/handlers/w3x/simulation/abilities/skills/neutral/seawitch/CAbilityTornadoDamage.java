package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.seawitch;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.GetAbilityByRawcodeVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPassiveSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffTimed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * Tornado Damage (the Tornado): every second each structure it may hit takes the damage of the smallest ring it is in:
 * Data A within the area, Data C within Data B, Data E within Data D. A ring without a radius or damage does not count.
 */
public class CAbilityTornadoDamage extends CAbilityPassiveSpellBase {
	private static final CDamageFlags DAMAGE_FLAGS = new CSpellDamageFlags();
	private static final float INTERVAL = 1.0f;

	private float damage;
	private float closeRange;
	private float closeDamage;
	private float innerRange;
	private float innerDamage;
	private War3ID buffId;
	private int nextPulseTick;
	/** Whether nextPulseTick is yet to be counted from the step the ability first works in. */
	private boolean starting;
	/** Who cast the spell that made the tornado, null for one made any other way. */
	private CUnit caster;

	public CAbilityTornadoDamage(final int handleId, final War3ID alias) {
		super(handleId, alias, alias);
	}

	public void setCaster(final CUnit caster) {
		this.caster = caster;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.damage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.closeRange = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.closeDamage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.innerRange = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.innerDamage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.starting = true;
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
	}

	@Override
	public void onTick(final CSimulation game, final CUnit source) {
		if (isDisabled()) {
			this.starting = true;
			return;
		}
		if (this.starting) {
			// This step is the first of the second, so its last one lands the pulse exactly a second after the start.
			this.starting = false;
			this.nextPulseTick = (game.getGameTurnTick() + CTimer.wholeSteps(INTERVAL)) - 1;
		}
		if (source.isDead() || source.isHidden() || source.isPaused()) {
			// Measured on 1.29: a paused tornado does no harm, and its seconds start over when it goes on.
			this.nextPulseTick = Math.max(this.nextPulseTick, game.getGameTurnTick() + 1);
			return;
		}
		final int tick = game.getGameTurnTick();
		if (tick < this.nextPulseTick) {
			return;
		}
		this.nextPulseTick = tick + CTimer.wholeSteps(INTERVAL);
		final float reach = Math.max(ringRange(getAreaOfEffect(), this.damage),
				Math.max(ringRange(this.closeRange, this.closeDamage), ringRange(this.innerRange, this.innerDamage)));
		if (reach <= 0) {
			return;
		}
		final CUnit damageSource = this.caster != null ? this.caster : source;
		game.getWorldCollision().enumUnitsInRange(source.getX(), source.getY(), reach, (enumUnit) -> {
			if ((enumUnit == source) || !enumUnit.isBuilding()
					|| !enumUnit.canBeAreaTargetedBy(game, source, CAreaTargetVisibility.ANY, getTargetsAllowed(),
							new BooleanAbilityTargetCheckReceiver<CWidget>())) {
				return false;
			}
			final float amount = damageAt(source, enumUnit);
			if (amount > 0) {
				enumUnit.damage(game, damageSource, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
						CWeaponSoundTypeJass.WHOKNOWS.name(), amount);
				markTarget(game, enumUnit);
			}
			return false;
		});
	}

	private static float ringRange(final float range, final float ringDamage) {
		return ringDamage > 0 ? range : 0;
	}

	/** The damage of the smallest ring the target is in, 0 outside all of them. */
	private float damageAt(final CUnit source, final CUnit target) {
		float amount = 0;
		float smallest = Float.POSITIVE_INFINITY;
		for (int ring = 0; ring < 3; ring++) {
			final float ringDamage = ring == 0 ? this.damage : ring == 1 ? this.closeDamage : this.innerDamage;
			final float range = ringRange(
					ring == 0 ? getAreaOfEffect() : ring == 1 ? this.closeRange : this.innerRange, ringDamage);
			if ((range > 0) && (range < smallest) && source.canReach(target, range)) {
				amount = ringDamage;
				smallest = range;
			}
		}
		return amount;
	}

	/** Measured on 1.29: a structure in the area carries the buff until a pulse passes it by. */
	private void markTarget(final CSimulation game, final CUnit target) {
		if (War3ID.NONE.equals(this.buffId)) {
			return;
		}
		final CAbility previous = target.getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(this.buffId));
		if (previous instanceof CBuffDamageMark) {
			target.remove(game, (CBuffDamageMark) previous);
		}
		target.add(game, new CBuffDamageMark(game.getHandleIdAllocator().createId(), this.buffId, INTERVAL));
	}

	private static final class CBuffDamageMark extends CBuffTimed {
		private CBuffDamageMark(final int handleId, final War3ID alias, final float duration) {
			super(handleId, alias, alias, duration);
		}

		@Override
		protected void onBuffAdd(final CSimulation game, final CUnit unit) {
		}

		@Override
		protected void onBuffRemove(final CSimulation game, final CUnit unit) {
		}

		@Override
		public boolean isTimedLifeBar() {
			return false;
		}

		@Override
		public boolean isPositive() {
			return false;
		}
	}
}
