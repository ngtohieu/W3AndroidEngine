package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.champion;

import java.util.Comparator;
import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityPointTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.brewmaster.CBuffBreathOfFire;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CDispel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CSpellArea;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CStatChanges;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;

/**
 * A blow at the enemies in an angle (Data B) before the caster, Data C seconds after the effect: Data A damage and
 * Data D percent of the caster's strength. The common one heals the caster for each enemy hit (E), hits at most F of
 * them, lowers their armor (G) and attack rate (H, for K seconds or L on heroes), has them bleed a percentage of their
 * life (I, for M or N) and is ready J seconds sooner for each attack of the caster. The holy one burns Undead (E),
 * takes the magic off (F) and hurts summoned units more (G).
 */
public class CAbilityConeStrike extends CAbilityPointTargetSpellBase implements CUnitAttackPostDamageListener {
	private static final War3ID ARMOR_BUFF = War3ID.fromString("Bder");
	private static final War3ID SLOW_BUFF = War3ID.fromString("Bslo");
	private static final War3ID BLEEDING_BUFF = War3ID.fromString("BHsw");
	private static final War3ID BURN_BUFF = War3ID.fromString("BHpb");

	private final int defaultOrderId;
	private final boolean holy;
	private int orderId;
	private float damage;
	private float angle;
	private float delay;
	private float strengthShare;
	private float healPerHit;
	private int maximumTargets;
	private float armorReduction;
	private float attackSlow;
	private float attackSlowDuration;
	private float heroAttackSlowDuration;
	private float bleedingShare;
	private float bleedingDuration;
	private float heroBleedingDuration;
	private float cooldownPerAttack;
	private float undeadBurn;
	private boolean dispels;
	private float summonedDamage;
	private float area;

	public CAbilityConeStrike(final int handleId, final War3ID alias, final int defaultOrderId, final boolean holy) {
		super(handleId, alias);
		this.defaultOrderId = defaultOrderId;
		this.orderId = defaultOrderId;
		this.holy = holy;
	}

	@Override
	public int getBaseOrderId() {
		return this.orderId;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.orderId = OrderIdUtils.getFieldOrderId(worldEditorAbility.getField("Order"), this.defaultOrderId);
		this.damage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_A + level, 0);
		this.angle = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_B + level, 0);
		this.delay = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_C + level, 0);
		this.strengthShare = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_D + level, 0) / 100f;
		this.area = worldEditorAbility.getFieldAsFloat(AbilityFields.AREA_OF_EFFECT + level, 0);
		if (this.holy) {
			this.undeadBurn = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
			this.dispels = worldEditorAbility.getFieldAsBoolean(AbilityFields.DATA_F + level, 0);
			this.summonedDamage = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_G + level, 0);
			return;
		}
		this.healPerHit = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_E + level, 0);
		this.maximumTargets = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_F + level, 0);
		this.armorReduction = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_G + level, 0);
		this.attackSlow = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_H + level, 0) / 100f;
		this.bleedingShare = worldEditorAbility.getFieldAsFloat(AbilityFields.DATA_I + level, 0) / 100f;
		this.cooldownPerAttack = worldEditorAbility.getFieldAsFloat("DataJ" + level, 0);
		this.attackSlowDuration = worldEditorAbility.getFieldAsFloat("DataK" + level, 0);
		this.heroAttackSlowDuration = worldEditorAbility.getFieldAsFloat("DataL" + level, 0);
		this.bleedingDuration = worldEditorAbility.getFieldAsFloat("DataM" + level, 0);
		this.heroBleedingDuration = worldEditorAbility.getFieldAsFloat("DataN" + level, 0);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		super.onAdd(game, unit);
		unit.addPostDamageListener(this);
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		super.onRemove(game, unit);
		unit.removePostDamageListener(this);
	}

	@Override
	public void onHit(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
			final CUnitAttack attack, final float damage, final CUnitPriorityLoopData postListenerLoop) {
		attacker.shortenCooldown(simulation, getCooldownKey(), this.cooldownPerAttack);
	}

	@Override
	public int getPriority(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
			final CUnitAttack attack) {
		return 0;
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		simulation.createTemporarySpellEffectOnUnit(caster, getAlias(), CEffectType.CASTER);
		final Blow blow = new Blow(this, caster, (float) caster.angleTo(target));
		if (this.delay > 0) {
			blow.setTimeoutTime(this.delay);
			blow.start(simulation);
		}
		else {
			blow.onFire(simulation);
		}
		return false;
	}

	private static final class Blow extends CTimer {
		private final CAbilityConeStrike ability;
		private final CUnit caster;
		private final float direction;

		private Blow(final CAbilityConeStrike ability, final CUnit caster, final float direction) {
			this.ability = ability;
			this.caster = caster;
			this.direction = direction;
		}

		@Override
		public void onFire(final CSimulation simulation) {
			if (!this.caster.isDead() && !this.caster.isRemovedFromGame()) {
				this.ability.strike(simulation, this.caster, this.direction);
			}
		}
	}

	private void strike(final CSimulation simulation, final CUnit caster, final float direction) {
		final List<CUnit> enemies = CSpellArea.enemiesIn(simulation, caster, caster.getX(), caster.getY(), this.area,
				getTargetsAllowed());
		enemies.removeIf(enemy -> !isBefore(caster, direction, enemy));
		enemies.sort(Comparator.comparingDouble((final CUnit enemy) -> caster.distance(enemy)));
		final int count = this.maximumTargets > 0 ? Math.min(this.maximumTargets, enemies.size()) : enemies.size();
		final float strength = (this.strengthShare != 0) && (caster.getHeroData() != null)
				? caster.getHeroData().getStrength().getCurrent() * this.strengthShare
				: 0;
		for (int i = 0; i < count; i++) {
			final CUnit enemy = enemies.get(i);
			simulation.createTemporarySpellEffectOnUnit(enemy, getAlias(), CEffectType.TARGET);
			if (this.holy) {
				purify(simulation, caster, enemy, this.damage + strength);
			}
			else {
				cleave(simulation, caster, enemy, this.damage + strength);
			}
		}
		if (count > 0) {
			caster.heal(simulation, this.healPerHit * count);
		}
	}

	private boolean isBefore(final CUnit caster, final float direction, final CUnit enemy) {
		if (caster.distance(enemy) <= 0) {
			return true;
		}
		final double off = StrictMath.IEEEremainder(caster.angleTo(enemy) - direction, 2 * StrictMath.PI);
		return Math.abs(off) <= (StrictMath.toRadians(this.angle) / 2);
	}

	private void cleave(final CSimulation simulation, final CUnit caster, final CUnit enemy, final float amount) {
		hurt(simulation, caster, enemy, amount);
		if (enemy.isDead()) {
			return;
		}
		if (this.armorReduction != 0) {
			CBuffStatChanges.renew(simulation, enemy, ARMOR_BUFF, getDurationForTarget(enemy), false,
					new CStatChanges().stat(NonStackingStatBuffType.DEF, -this.armorReduction));
		}
		if (this.attackSlow != 0) {
			CBuffStatChanges.renew(simulation, enemy, SLOW_BUFF,
					getDurationFor(enemy, this.attackSlowDuration, this.heroAttackSlowDuration), false,
					new CStatChanges().stat(NonStackingStatBuffType.ATKSPD, -this.attackSlow));
		}
		if (this.bleedingShare != 0) {
			CBuffStatChanges.renew(simulation, enemy,
					new CBuffBreathOfFire(simulation.getHandleIdAllocator().createId(), BLEEDING_BUFF,
							getDurationFor(enemy, this.bleedingDuration, this.heroBleedingDuration), caster,
							enemy.getMaximumLife() * this.bleedingShare, CDamageType.UNIVERSAL));
		}
	}

	private void purify(final CSimulation simulation, final CUnit caster, final CUnit enemy, final float amount) {
		if (this.dispels) {
			CDispel.removeBuffs(simulation, enemy, true);
		}
		hurt(simulation, caster, enemy,
				enemy.isUnitType(CUnitTypeJass.SUMMONED) ? amount + this.summonedDamage : amount);
		if (!enemy.isDead() && (this.undeadBurn > 0) && enemy.isUnitType(CUnitTypeJass.UNDEAD)) {
			CBuffStatChanges.renew(simulation, enemy,
					new CBuffBreathOfFire(simulation.getHandleIdAllocator().createId(), BURN_BUFF,
							getDurationForTarget(enemy), caster, this.undeadBurn, CDamageType.UNIVERSAL));
		}
	}

	private static void hurt(final CSimulation simulation, final CUnit caster, final CUnit enemy, final float amount) {
		enemy.damage(simulation, caster, DAMAGE_FLAGS, CAttackType.SPELLS, CDamageType.UNIVERSAL,
				CWeaponSoundTypeJass.WHOKNOWS.name(), amount);
	}
}
