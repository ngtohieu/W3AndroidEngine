package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import java.util.HashSet;
import java.util.Set;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CDash;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CDispel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbstractCAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;

/**
 * A dash at Data A speed to a point up to the cast range away. Enemies in the area along the way take Data B damage
 * once and are stunned for the duration. The caster loses its magic at the start (Data F) and gets a critical strike
 * chance of Data C percent for Data D seconds, a hero for Data E. With Data H the chance, and Data G attack damage,
 * come from each enemy hit and last Data H seconds. Data I casts are in store when Data J gives the time of a recharge.
 */
public class CAbilityDashStrike extends CAbilityChargedPointSpell {
	private static final War3ID STUN_BUFF = War3ID.fromString("BPSE");

	private final int defaultOrderId;
	private int orderId;
	private float speed;
	private float damage;
	private float criticalChance;
	private float criticalDuration;
	private float heroCriticalDuration;
	private boolean dispelsCaster;
	private float damagePerHit;
	private float damagePerHitDuration;
	private float area;
	private float dashRange;
	private War3ID buffId;
	private float targetX;
	private float targetY;
	private final Set<CUnit> hit = new HashSet<>();

	public CAbilityDashStrike(final int handleId, final War3ID alias, final int defaultOrderId) {
		super(handleId, alias);
		this.defaultOrderId = defaultOrderId;
		this.orderId = defaultOrderId;
	}

	@Override
	public int getBaseOrderId() {
		return this.orderId;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.orderId = OrderIdUtils.getFieldOrderId(worldEditorAbility.getField("Order"), this.defaultOrderId);
		this.speed = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.damage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.criticalChance = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.criticalDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0);
		this.heroCriticalDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.dispelsCaster = worldEditorAbility.getFieldAsBoolean(AbilityFields.DATA_F + level, 0);
		this.damagePerHit = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_G + level, 0);
		this.damagePerHitDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_H + level, 0);
		setCharges(worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_I + level, 0),
				worldEditorAbility.getFieldAsFloat("DataJ" + level, 0));
		this.area = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		this.dashRange = worldEditorAbility.getFieldAsFloat(AbilityFields.CAST_RANGE + level, 0);
		this.buffId = AbstractCAbilityTypeDefinition.getBuffId(worldEditorAbility, level);
	}

	@Override
	public float getCastRange() {
		// A farther point shortens the dash instead of making the hero walk first.
		return Float.MAX_VALUE / 2;
	}

	public float getDashRange() {
		return this.dashRange;
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final AbilityPointTarget end = CDash.begin(caster, target, this.dashRange);
		this.targetX = end.getX();
		this.targetY = end.getY();
		this.hit.clear();
		spendCharge(simulation, caster);
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		if (this.dispelsCaster) {
			CDispel.removeBuffs(simulation, caster, false);
			CDispel.removeBuffs(simulation, caster, true);
		}
		if ((this.criticalChance > 0) && (this.damagePerHitDuration <= 0)) {
			CBuffStatChanges.renew(simulation, caster, this.buffId,
					caster.isHero() ? this.heroCriticalDuration : this.criticalDuration, true,
					new CStatChanges().bonus(CUnitBonus.ATTACK_CRITICAL_CHANCE, this.criticalChance));
		}
		return true;
	}

	@Override
	public boolean doChannelTick(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CDash.Step step = CDash.step(simulation, caster, this.targetX, this.targetY, this.speed);
		if (step == CDash.Step.BLOCKED) {
			return false;
		}
		final int hitBefore = this.hit.size();
		for (final CUnit enemy : CSpellArea.enemiesIn(simulation, caster, caster.getX(), caster.getY(), this.area,
				getTargetsAllowed())) {
			if (this.hit.add(enemy)) {
				strike(simulation, caster, enemy);
			}
		}
		if ((this.hit.size() > hitBefore) && (this.damagePerHitDuration > 0) && !caster.isDead()) {
			CBuffStatChanges.renew(simulation, caster, this.buffId, this.damagePerHitDuration, true,
					new CStatChanges().attackDamage(this.damagePerHit * this.hit.size())
							.bonus(CUnitBonus.ATTACK_CRITICAL_CHANCE, this.criticalChance * this.hit.size()));
		}
		return step == CDash.Step.MOVED;
	}

	private void strike(final CSimulation simulation, final CUnit caster, final CUnit enemy) {
		enemy.damage(simulation, caster, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
				CWeaponSoundTypeJass.WHOKNOWS.name(), this.damage);
		final float stunDuration = getDurationForTarget(enemy);
		if ((stunDuration > 0) && !enemy.isDead()) {
			enemy.add(simulation,
					new CBuffStun(simulation.getHandleIdAllocator().createId(), STUN_BUFF, stunDuration));
		}
	}
}
