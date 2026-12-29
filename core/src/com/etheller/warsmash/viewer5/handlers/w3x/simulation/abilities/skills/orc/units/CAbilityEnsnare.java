package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetUnitVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public class CAbilityEnsnare extends CAbilityTargetSpellBase {
	// Measured on 1.29: the net lands on a beat of 0.1 s counted from the cast (the last beat before it would arrive;
	// a target under 150 away is netted at once), not at the moment it arrives.
	private static final double MISSILE_BEAT = 0.1;
	/** The data writes a net without a stun as one this short. */
	private static final float SHORTEST_STUN = 0.2f;
	private static final War3ID STUN_BUFF = War3ID.fromString("BPSE");
	// Measured on 1.29: the net raises the damaged event of the unit it lands on twice, both with no damage.
	public static final int SPELL_HIT_EVENTS = 2;

	private float airUnitLowerDuration;
	private float airUnitHeight;
	private float projectileSpeed;
	private boolean projectileHomingEnabled;
	private War3ID airBuffId;
	private War3ID groundBuffId;
	@SavedDefault("0")
	private float stunDuration;
	@SavedDefault("0")
	private float attackSpeedReduction;
	@SavedDefault("0")
	private float damageTakenBonus;
	@SavedDefault("false")
	private boolean silences;
	@SavedDefault("0")
	private int orderId;

	public CAbilityEnsnare(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return this.orderId == 0 ? OrderIds.ensnare : this.orderId;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.airUnitLowerDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.airUnitHeight = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.projectileSpeed = worldEditorAbility.getFieldAsFloat(AbilityFields.PROJECTILE_SPEED, 0);
		this.projectileHomingEnabled = worldEditorAbility.getFieldAsBoolean(AbilityFields.PROJECTILE_HOMING_ENABLED,
				0);
		this.stunDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.attackSpeedReduction = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.damageTakenBonus = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_F + level, 0);
		this.silences = worldEditorAbility.getFieldAsBoolean(AbilityFields.DATA_G + level, 0);
		this.orderId = OrderIdUtils.getFieldOrderId(worldEditorAbility.getField("Order"), OrderIds.ensnare);
		this.airBuffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level, 0);
		final War3ID groundBuffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level, 1);
		this.groundBuffId = War3ID.NONE.equals(groundBuffId) ? this.airBuffId : groundBuffId;
	}

	// Measured on 1.29: it nets a magic-immune unit unless the map's EnsnareIsMagic is set.
	@Override
	protected boolean isResistedByMagicImmunity() {
		return false;
	}

	@Override
	protected void innerCheckCanTargetSpell(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if ((targetUnit != null) && targetUnit.isMagicImmune() && game.getGameplayConstants().isEnsnareIsMagic()) {
			receiver.targetCheckFailed(CommandStringErrorKeys.THAT_UNIT_IS_IMMUNE_TO_MAGIC);
		}
		else {
			receiver.targetOk(target);
		}
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if (targetUnit != null) {
			simulation.createProjectile(caster, getAlias(), caster.getX(), caster.getY(),
					(float) caster.angleTo(targetUnit), this.projectileSpeed, this.projectileHomingEnabled,
					targetUnit, new CAbilityProjectileListener() {
						@Override
						public void onLaunch(final CSimulation game, final CProjectile projectile,
								final AbilityTarget target) {
						}

						@Override
						public void onHit(final CSimulation game, final CProjectile projectile,
								final AbilityTarget target) {
							final CUnit unitTarget = target.visit(AbilityTargetUnitVisitor.INSTANCE);
							if ((unitTarget != null) && !unitTarget.isDead() && !unitTarget.isRemovedFromGame()) {
								final boolean flying = unitTarget.isUnitType(CUnitTypeJass.FLYING);
								unitTarget.add(game,
										new CBuffEnsnare(game.getHandleIdAllocator().createId(),
												flying ? CAbilityEnsnare.this.airBuffId
														: CAbilityEnsnare.this.groundBuffId,
												getDurationForTarget(unitTarget), flying,
												CAbilityEnsnare.this.airUnitHeight,
												CAbilityEnsnare.this.airUnitLowerDuration,
												additions()));
								stun(game, unitTarget);
							}
						}
					}, MISSILE_BEAT, SPELL_HIT_EVENTS);
		}
		return false;
	}

	/** What the net does besides holding the unit; null when that is nothing. */
	private CStatChanges additions() {
		if ((this.attackSpeedReduction == 0) && (this.damageTakenBonus == 0) && !this.silences) {
			return null;
		}
		final CStatChanges changes = new CStatChanges()
				.stat(NonStackingStatBuffType.ATKSPD, -Math.min(1f, this.attackSpeedReduction))
				.damageReduction(-this.damageTakenBonus);
		return this.silences ? changes.state(StateModBuffType.DISABLE_SPELLS) : changes;
	}

	private void stun(final CSimulation game, final CUnit unit) {
		if ((this.stunDuration >= SHORTEST_STUN) && !unit.isDead()) {
			unit.add(game, new CBuffStun(game.getHandleIdAllocator().createId(), STUN_BUFF,
					Math.min(this.stunDuration, getDurationForTarget(unit))));
		}
	}
}
