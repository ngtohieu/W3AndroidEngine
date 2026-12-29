package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks;

import java.util.EnumSet;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAreaTargetVisibility;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableEnumFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitEnumFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetWidgetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;

public class CUnitAttackMissileSplash extends CUnitAttackMissile {
	private int areaOfEffectFullDamage;
	private int areaOfEffectMediumDamage;
	private int areaOfEffectSmallDamage;
	private EnumSet<CTargetType> areaOfEffectTargets;
	private float damageFactorMedium;
	private float damageFactorSmall;
	private boolean artillery;

	public CUnitAttackMissileSplash(final float animationBackswingPoint, final float animationDamagePoint,
			final CAttackType attackType, final float cooldownTime, final int damageBase, final int damageDice,
			final int damageSidesPerDie, final int damageUpgradeAmount, final int range, final float rangeMotionBuffer,
			final boolean showUI, final EnumSet<CTargetType> targetsAllowed, final String weaponSound,
			final CWeaponType weaponType, final EnumSet<SecondaryTag> animationTag, final float projectileArc,
			final String projectileArt, final boolean projectileHomingEnabled, final int projectileSpeed,
			final int areaOfEffectFullDamage, final int areaOfEffectMediumDamage, final int areaOfEffectSmallDamage,
			final EnumSet<CTargetType> areaOfEffectTargets, final float damageFactorMedium,
			final float damageFactorSmall, final boolean isArtillery) {
		super(animationBackswingPoint, animationDamagePoint, attackType, cooldownTime, damageBase, damageDice,
				damageSidesPerDie, damageUpgradeAmount, range, rangeMotionBuffer, showUI, targetsAllowed, weaponSound,
				weaponType, animationTag, projectileArc, projectileArt, isArtillery ? false : projectileHomingEnabled,
				projectileSpeed);
		this.areaOfEffectFullDamage = areaOfEffectFullDamage;
		this.areaOfEffectMediumDamage = areaOfEffectMediumDamage;
		this.areaOfEffectSmallDamage = areaOfEffectSmallDamage;
		this.areaOfEffectTargets = areaOfEffectTargets;
		this.damageFactorMedium = damageFactorMedium;
		this.damageFactorSmall = damageFactorSmall;
		this.artillery = isArtillery;
		if (isArtillery) {
			this.damageFlags = new CAttackDamageFlags(true);
			this.damageFlags.setExplode(true);
		}
		initialSettings();
	}

	@Override
	public CUnitAttack copy() {
		return new CUnitAttackMissileSplash(getAnimationBackswingPointBase(), getAnimationDamagePointBase(), getAttackType(),
				getCooldownTimeBase(), getDamageBase(), getDamageDice(), getDamageSidesPerDie(), getDamageUpgradeAmount(),
				getRange(), getRangeMotionBuffer(), isShowUI(), getTargetsAllowed(), getWeaponSound(), getWeaponType(),
				getAnimationTag(), getProjectileArc(), getProjectileArt(), isProjectileHomingEnabled(), getProjectileSpeed(),
				this.areaOfEffectFullDamage, this.areaOfEffectMediumDamage, this.areaOfEffectSmallDamage,
				this.areaOfEffectTargets, this.damageFactorMedium, this.damageFactorSmall, this.artillery);
	}

	@Override
	public int getRange() {
		return super.getRange();
	}

	public int getAreaOfEffectFullDamage() {
		return this.areaOfEffectFullDamage;
	}

	public int getAreaOfEffectMediumDamage() {
		return this.areaOfEffectMediumDamage;
	}

	public int getAreaOfEffectSmallDamage() {
		return this.areaOfEffectSmallDamage;
	}

	public EnumSet<CTargetType> getAreaOfEffectTargets() {
		return this.areaOfEffectTargets;
	}

	public float getDamageFactorMedium() {
		return this.damageFactorMedium;
	}

	public float getDamageFactorSmall() {
		return this.damageFactorSmall;
	}
	
	public boolean isArtillery() {
		return this.artillery;
	}

	public void setAreaOfEffectFullDamage(final int areaOfEffectFullDamage) {
		this.areaOfEffectFullDamage = areaOfEffectFullDamage;
	}

	public void setAreaOfEffectMediumDamage(final int areaOfEffectMediumDamage) {
		this.areaOfEffectMediumDamage = areaOfEffectMediumDamage;
	}

	public void setAreaOfEffectSmallDamage(final int areaOfEffectSmallDamage) {
		this.areaOfEffectSmallDamage = areaOfEffectSmallDamage;
	}

	public void setDamageFactorMedium(final float damageFactorMedium) {
		this.damageFactorMedium = damageFactorMedium;
	}

	public void setDamageFactorSmall(final float damageFactorSmall) {
		this.damageFactorSmall = damageFactorSmall;
	}

	@Override
	public void doDamage(final CSimulation cSimulation, final CUnit source, final AbilityTarget target,
			final float damage, final float x, final float y, final int bounceIndex,
			final CUnitAttackListener attackListener, final CUnitAttackSettings settings) {
		SplashDamageConsumer.INSTANCE.doDamage(cSimulation, source, target, this, x, y, damage, attackListener,
				settings);
		if (!SplashDamageConsumer.INSTANCE.hitTarget && this.isProjectileHomingEnabled()) {
			final CWidget widget = target.visit(AbilityTargetWidgetVisitor.INSTANCE);
			// A target removed (or hidden) while the missile flew is out of the game; it takes nothing.
			if ((widget != null) && !((widget instanceof CUnit) && ((CUnit) widget).isHidden())) {
				SplashDamageConsumer.INSTANCE.hitOwnTarget(widget);
			}
		}
	}

	public static void releaseStaticReferences() {
		SplashDamageConsumer.INSTANCE.release();
	}

	private static final class SplashDamageConsumer implements CUnitEnumFunction, CDestructableEnumFunction {
		private static final SplashDamageConsumer INSTANCE = new SplashDamageConsumer();
		private final Rectangle rect = new Rectangle();
		private CUnitAttackMissileSplash attack;
		private CUnitAttackSettings settings;
		private CSimulation simulation;
		private CUnit source;
		private AbilityTarget target;
		private float x;
		private float y;
		private float damage;
		private float bonusDamage;
		private CUnitAttackListener attackListener;
		@SavedTransient
		private CUnitAttackPreDamageListenerDamageModResult result;
		private boolean hitTarget;

		private void release() {
			this.simulation = null;
			this.source = null;
			this.target = null;
			this.attack = null;
			this.attackListener = null;
			this.settings = null;
			this.result = null;
		}

		public void doDamage(final CSimulation simulation, final CUnit source, final AbilityTarget target,
				final CUnitAttackMissileSplash attack, final float x, final float y, final float damage,
				final CUnitAttackListener attackListener, final CUnitAttackSettings settings) {
			this.simulation = simulation;
			this.source = source;
			this.target = target;
			this.attack = attack;
			this.settings = settings;
			this.x = x;
			this.y = y;
			this.damage = damage;
			this.attackListener = attackListener;
			this.hitTarget = false;
			final float doubleMaxArea = Math.max(
					Math.max(settings.getAreaOfEffectFullDamage(), settings.getAreaOfEffectMediumDamage()),
					settings.getAreaOfEffectSmallDamage()) * 2;
			final float maxArea = doubleMaxArea / 2;
			this.rect.set(x - maxArea, y - maxArea, doubleMaxArea, doubleMaxArea);
			this.result = this.attack.runPreDamageListeners(simulation,
					this.source, this.target,
					this.target.visit(AbilityTargetVisitor.POINT) != null
							? this.target.visit(AbilityTargetVisitor.POINT)
							: new AbilityPointTarget(x, y),
					this.damage, settings);
			this.damage = this.result.computeFinalDamage();
			this.bonusDamage = this.result.getBonusDamage();
			simulation.getWorldCollision().enumUnitsInRect(this.rect, this);
			simulation.getWorldCollision().enumDestructablesInRect(this.rect, this);
		}

		@Override
		public boolean call(final CUnit enumUnit) {
			if (!isSpared(enumUnit)
					&& enumUnit.canBeAreaTargetedBy(this.simulation, this.source, CAreaTargetVisibility.ANY,
							this.attack.areaOfEffectTargets)) {
				if ((enumUnit == this.target) && this.attack.isProjectileHomingEnabled()) {
					hitOwnTarget(enumUnit);
					return false;
				}
				final boolean reachedTarget = (enumUnit == this.target) && isReached(enumUnit);
				final float damageDealt = damageTarget(enumUnit);
				if (enumUnit == this.target) {
					this.hitTarget = true;
					if (reachedTarget) {
						this.attack.runAfterHit(simulation, this.source, target, damageDealt, settings, this.result);
					}
				}
			}
			return false;
		}

		/**
		 * Measured on 1.29: the splash of a missile whose area target field is empty hits the attacker in reach as well,
		 * but none of its owner's other units beside the target.
		 */
		private boolean isSpared(final CUnit enumUnit) {
			final boolean emptyField = (this.attack.getWeaponType() == CWeaponType.MSPLASH)
					&& this.attack.areaOfEffectTargets.isEmpty();
			if (enumUnit == this.source) {
				return !emptyField;
			}
			return emptyField && (enumUnit != this.target)
					&& (enumUnit.getPlayerIndex() == this.source.getPlayerIndex());
		}

		@Override
		public boolean call(final CDestructable enumDestructable) {
			if (enumDestructable.canBeTargetedBy(this.simulation, this.source, this.attack.areaOfEffectTargets)) {
				if ((enumDestructable == this.target) && this.attack.isProjectileHomingEnabled()) {
					hitOwnTarget(enumDestructable);
					return false;
				}
				final boolean reachedTarget = (enumDestructable == this.target) && isReached(enumDestructable);
				final float damageDealt = damageTarget(enumDestructable);
				if (enumDestructable == this.target) {
					this.hitTarget = true;
					if (reachedTarget) {
						this.attack.runAfterHit(simulation, this.source, target, damageDealt, settings, this.result);
					}
				}
			}
			return false;
		}

		/**
		 * Measured on 1.29: the rings are for the others. A missile that follows its target does all its damage to that,
		 * also when it lands beside a target that is moving or stands wide.
		 */
		private void hitOwnTarget(final CWidget widget) {
			this.hitTarget = true;
			final float damageDealt = damageFully(widget);
			this.attack.runPostDamageListeners(this.simulation, this.source, this.target, damageDealt, this.settings);
		}

		private float damageFully(final CWidget widget) {
			final float damageDealt = widget.damage(this.simulation, this.source, this.attack.damageFlags,
					this.attack.getAttackType(), this.attack.getWeaponType().getDamageType(),
					this.attack.getWeaponSound(), this.damage, this.bonusDamage);
			this.attackListener.onHit(widget, this.damage + this.bonusDamage);
			return damageDealt;
		}

		/** The units come from a square, whose corners are out of the blast. */
		private boolean isReached(final CWidget widget) {
			final double distance = widget.distance(this.x, this.y);
			return (distance <= this.settings.getAreaOfEffectFullDamage())
					|| (distance <= this.settings.getAreaOfEffectMediumDamage())
					|| (distance <= this.settings.getAreaOfEffectSmallDamage());
		}

		public float damageTarget(final CWidget enumUnit) {
			float damageDealt = this.damage;
			final double distance = enumUnit.distance(this.x, this.y);
			if (distance <= (this.settings.getAreaOfEffectFullDamage())) {
				damageDealt = damageFully(enumUnit);
			} else if (distance <= (this.settings.getAreaOfEffectMediumDamage())) {
				damageDealt = enumUnit.damage(this.simulation, this.source, this.attack.damageFlags,
						this.attack.getAttackType(), this.attack.getWeaponType().getDamageType(),
						this.attack.getWeaponSound(), this.damage * this.settings.getDamageFactorMedium(),
						this.bonusDamage * this.settings.getDamageFactorMedium());
				this.attackListener.onHit(enumUnit, this.damage + this.bonusDamage);
			} else if (distance <= (this.settings.getAreaOfEffectSmallDamage())) {
				damageDealt = enumUnit.damage(this.simulation, this.source, this.attack.damageFlags,
						this.attack.getAttackType(), this.attack.getWeaponType().getDamageType(),
						this.attack.getWeaponSound(), this.damage * this.settings.getDamageFactorSmall(),
						this.bonusDamage * this.settings.getDamageFactorSmall());
				this.attackListener.onHit(enumUnit, this.damage + this.bonusDamage);
			}
			return damageDealt;
		}
	}

	@Override
	public CUnitAttackSettings initialSettings() {
		this.attackModifier = new CUnitAttackSettings(this.getProjectileArc(), this.getProjectileArt(),
				this.isProjectileHomingEnabled(), this.getProjectileSpeed(), this.areaOfEffectFullDamage,
				this.areaOfEffectMediumDamage, this.areaOfEffectSmallDamage, this.damageFactorMedium,
				this.damageFactorSmall);
		this.attackModifier.addAnimationNames(getAnimationTag());
		this.attackModifier.setApplyEffectsOnMiss(true);
		if (this.artillery) {
			this.attackModifier.setImpactZ(0f);
		}
		return this.attackModifier;
	}
}
