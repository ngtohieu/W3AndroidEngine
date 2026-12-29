package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.nightelf.demonhunter;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityDisableType;
import java.util.EnumSet;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CReleaseCheats;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractGenericSingleIconNoSmartActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public class CAbilityImmolation extends AbstractGenericSingleIconNoSmartActiveAbility {
	private float bufferManaRequired;
	private float damagePerInterval;
	private float manaDrainedPerSecond;
	private float areaOfEffect;
	private int manaCost;
	private float duration;
	private EnumSet<CTargetType> targetsAllowed;
	private War3ID buffId;

	private boolean active;
	private CBuffImmolationCaster buffImmolationCaster;

	public CAbilityImmolation(final int handleId, final War3ID code, final War3ID alias, final float bufferManaRequired,
			final float damagePerInterval, final float manaDrainedPerSecond, final float areaOfEffect,
			final int manaCost, final float duration, final EnumSet<CTargetType> targetsAllowed, final War3ID buffId) {
		super(handleId, code, alias);
		this.bufferManaRequired = bufferManaRequired;
		this.damagePerInterval = damagePerInterval;
		this.manaDrainedPerSecond = manaDrainedPerSecond;
		this.areaOfEffect = areaOfEffect;
		this.manaCost = manaCost;
		this.duration = duration;
		this.targetsAllowed = targetsAllowed;
		this.buffId = buffId;
	}

	@Override
	public int getBaseOrderId() {
		return this.active ? OrderIds.unimmolation : OrderIds.immolation;
	}

	@Override
	public boolean isToggleOn() {
		return this.active;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		if (!this.active) {
			this.buffImmolationCaster = new CBuffImmolationCaster(game.getHandleIdAllocator().createId(), this.buffId,
					this);
		}
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit cUnit) {
		if (this.active) {
			deactivate(game, cUnit);
		}
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		if (this.active && isDisabled(CAbilityDisableType.PLAYER)) {
			deactivate(game, unit);
		}
	}

	@Override
	public void onRemoveDisabled(final CSimulation game, final CUnit unit) {
		if (this.active) {
			deactivate(game, unit);
		}
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (this.active) {
			// Measured: the drain is spread over every tick of the interval, not charged at its start.
			final float drain = CReleaseCheats.isManaFree(game, unit) ? 0f
					: (this.manaDrainedPerSecond * WarsmashConstants.SIMULATION_STEP_TIME) / this.duration;
			if (unit.getMana() >= drain) {
				unit.setMana(unit.getMana() - drain);
			}
			else {
				deactivate(game, unit);
			}
		}
	}

	/** Measured: the order event of a spell done at once comes before its spell events. */
	@Override
	public boolean firesOrderEventsBeforeQueueCheck(final int orderId) {
		return orderId == OrderIds.immolation;
	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		if (this.active && (orderId == OrderIds.unimmolation)) {
			deactivate(game, caster);
			return false;
		}
		else if (!this.active && (orderId == OrderIds.immolation)) {
			final int manaCost = CReleaseCheats.manaCost(game, caster, chargedManaCost());
			if (caster.getMana() >= manaCost) {
				activate(game, caster);
				// Measured: like the other spells cast at once it ends the walk the unit is on.
				if (!caster.isFightingByItself() && !caster.isIdleForAttack()) {
					caster.order(game, OrderIds.stop, null);
				}
				// Measured on 1.29: turning it on is a cast with the full event sequence, turning it off is none.
				caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL, this, null);
				caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, this, null);
				caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, this, null);
				// Measured on 1.29: the effect event sees the mana from before the cast.
				if (manaCost > 0) {
					caster.setMana(Math.max(0, caster.getMana() - manaCost));
				}
				caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, this, null);
				caster.fireSpellEvents(game, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this, null);
			}
			return false;
		}
		return super.checkBeforeQueue(game, caster, playerIndex, orderId, autoOrder, target);
	}

	public void activate(final CSimulation game, final CUnit caster) {
		if (!this.buffId.equals(this.buffImmolationCaster.getAlias())) {
			// of another level
			this.buffImmolationCaster = new CBuffImmolationCaster(game.getHandleIdAllocator().createId(), this.buffId,
					this);
		}
		this.active = true;
		caster.add(game, this.buffImmolationCaster);
	}

	public void deactivate(final CSimulation game, final CUnit caster) {
		this.active = false;
		caster.remove(game, this.buffImmolationCaster);
	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		return null;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		return null;
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		return null;
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected void innerCheckCanTargetNoTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityTargetCheckReceiver<Void> receiver) {
		if (this.active && (orderId == OrderIds.unimmolation)) {
			receiver.targetOk(null);
		}
		else if (!this.active && (orderId == OrderIds.immolation)) {
			receiver.targetOk(null);
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (!this.active && !CReleaseCheats.isManaFree(game, unit)
				&& (unit.getMana() < (CReleaseCheats.manaCost(game, unit, chargedManaCost())
						+ this.bufferManaRequired))) {
			receiver.activationCheckFailed(CommandStringErrorKeys.NOT_ENOUGH_MANA);
		}
		else {
			receiver.useOk();
		}
	}

	public float getBufferManaRequired() {
		return this.bufferManaRequired;
	}

	public void setBufferManaRequired(final float bufferManaRequired) {
		this.bufferManaRequired = bufferManaRequired;
	}

	public float getDamagePerInterval() {
		return this.damagePerInterval;
	}

	public void setDamagePerInterval(final float damagePerInterval) {
		this.damagePerInterval = damagePerInterval;
	}

	public float getManaDrainedPerSecond() {
		return this.manaDrainedPerSecond;
	}

	public void setManaDrainedPerSecond(final float manaDrainedPerSecond) {
		this.manaDrainedPerSecond = manaDrainedPerSecond;
	}

	public float getAreaOfEffect() {
		return this.areaOfEffect;
	}

	public void setAreaOfEffect(final float areaOfEffect) {
		this.areaOfEffect = areaOfEffect;
	}

	public int getManaCost() {
		if (this.active) {
			return 0;
		}
		return chargedManaCost();
	}

	private int chargedManaCost() {
		final Integer override = getManaCostOverride(getLevel());
		return override != null ? override : this.manaCost;
	}

	public void setManaCost(final int manaCost) {
		this.manaCost = manaCost;
	}

	public float getDuration() {
		return this.duration;
	}

	public void setDuration(final float duration) {
		this.duration = duration;
	}

	public EnumSet<CTargetType> getTargetsAllowed() {
		return this.targetsAllowed;
	}

	public void setTargetsAllowed(final EnumSet<CTargetType> targetsAllowed) {
		this.targetsAllowed = targetsAllowed;
	}

	public War3ID getBuffId() {
		return this.buffId;
	}

	public void setBuffId(final War3ID buffId) {
		this.buffId = buffId;
	}

	@Override
	public int getUIManaCost() {
		return (int) (getManaCost() + this.bufferManaRequired);
	}

	@Override
	public boolean isPhysical() {
		return false;
	}

	@Override
	public boolean isMagic() {
		return true;
	}

	@Override
	public boolean isUniversal() {
		return false;
	}

	@Override
	public CAbilityCategory getAbilityCategory() {
		return CAbilityCategory.SPELL;
	}
}
