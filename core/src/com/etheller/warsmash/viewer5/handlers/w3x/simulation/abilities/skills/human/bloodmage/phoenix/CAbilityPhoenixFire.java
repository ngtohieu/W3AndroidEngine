package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage.phoenix;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitEnumFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CWeaponSoundTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractGenericNoIconAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectileListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CProjectile;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

public class CAbilityPhoenixFire extends AbstractGenericNoIconAbility {

	private static final CSpellDamageFlags SPELL_FLAGS = new CSpellDamageFlags();

	static {
		// Measured on 1.29: the unit hit gets no order of its own, so it neither runs nor strikes back.
		SPELL_FLAGS.setUnanswered(true);
	}

	private float initialDamage;
	private float damagePerSecond;
	private float areaOfEffect;
	private float cooldown;
	private float duration;
	private EnumSet<CTargetType> targetsAllowed;

	private War3ID buffId;

	private int nextFireTick;
	private CUnitAttack plainSource;
	private CUnitAttackMissile plainMissile;
	private final Rectangle searchRect = new Rectangle();
	// Reused every tick; the search state lives only for the duration of one enumeration.
	private CUnit searchUnit;
	private CSimulation searchGame;
	private List<CUnit> searchFound;
	// A saved game drops lambdas, so the callback is made on first use and not in a field initializer.
	private CUnitEnumFunction searchCallback;

	public CAbilityPhoenixFire(final int handleId, final War3ID code, final War3ID alias, final float initialDamage,
			final float damagePerSecond, final float areaOfEffect, final float cooldown, final float duration,
			final War3ID buffId, final EnumSet<CTargetType> targetsAllowed) {
		super(handleId, code, alias);
		this.initialDamage = initialDamage;
		this.damagePerSecond = damagePerSecond;
		this.areaOfEffect = areaOfEffect;
		this.cooldown = cooldown;
		this.duration = duration;
		this.buffId = buffId;
		this.targetsAllowed = targetsAllowed;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
	}

	@Override
	public void onTickHeldByPause(final CSimulation game, final CUnit unit) {
		startIntervalAnew(game);
	}

	/** The first fire comes a full interval after the pause, or after whatever switched the ability off. */
	private void startIntervalAnew(final CSimulation game) {
		this.nextFireTick = game.getGameTurnTick() + 1 + CTimer.wholeSteps(this.cooldown);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (isDisabled()) {
			startIntervalAnew(game);
			return;
		}
		final int gameTurnTick = game.getGameTurnTick();
		if (gameTurnTick < this.nextFireTick) {
			return;
		}
		// One missile per interval, at any one of the units in range that are not already burning; the interval does
		// not follow the per-unit cooldown override.
		this.searchRect.set(unit.getX() - this.areaOfEffect, unit.getY() - this.areaOfEffect, this.areaOfEffect * 2,
				this.areaOfEffect * 2);
		this.searchUnit = unit;
		this.searchGame = game;
		if (this.searchCallback == null) {
			this.searchCallback = enumUnit -> {
				if (this.searchUnit.canReach(enumUnit, this.areaOfEffect)
						&& enumUnit.canBeTargetedBy(this.searchGame, this.searchUnit, this.targetsAllowed)
						&& !isBurning(enumUnit)) {
					this.searchFound.add(enumUnit);
				}
				return false;
			};
		}
		if (this.searchFound == null) {
			this.searchFound = new ArrayList<>();
		}
		game.getWorldCollision().enumUnitsInRect(this.searchRect, this.searchCallback);
		final int found = this.searchFound.size();
		final CUnit target = found == 0 ? null
				: this.searchFound.get(found == 1 ? 0 : game.getSeededRandom().nextInt(found));
		this.searchFound.clear();
		this.searchUnit = null;
		this.searchGame = null;
		if (target == null) {
			return;
		}
		this.nextFireTick = gameTurnTick + CTimer.wholeSteps(this.cooldown);
		// The fire looks like the unit's own attack, also when that is taken away; a unit without one sends the
		// ability's missile.
		final List<CUnitAttack> attacks = unit.getCurrentAttacks().isEmpty() ? unit.getUnitSpecificAttacks()
				: unit.getCurrentAttacks();
		if (attacks.isEmpty()) {
			launchOwnMissile(game, unit, target);
			return;
		}
		missileFor(attacks.get(0)).launch(game, unit, target, 0f, new CUnitAttackListener() {
			@Override
			public void onLaunch() {
			}

			@Override
			public void onHit(final AbilityTarget hit, final float damage) {
				if ((hit == target) && !target.isDead()) {
					ignite(game, unit, target);
				}
			}
		});
	}

	private void launchOwnMissile(final CSimulation game, final CUnit unit, final CUnit target) {
		game.createProjectile(unit, getAlias(), unit.getX(), unit.getY(), (float) unit.angleTo(target), null, null,
				target, new CAbilityProjectileListener() {
					@Override
					public void onLaunch(final CSimulation game, final CProjectile projectile,
							final AbilityTarget target) {
					}

					@Override
					public void onHit(final CSimulation game, final CProjectile projectile,
							final AbilityTarget hit) {
						if (!target.isDead()) {
							ignite(game, unit, target);
						}
					}
				});
	}

	// The fire is a single-target missile; the unit's splash would add damage events on its neighbours.
	private CUnitAttack missileFor(final CUnitAttack attack) {
		if (!(attack instanceof CUnitAttackMissile)) {
			return attack;
		}
		if (this.plainSource != attack) {
			final CUnitAttackMissile m = (CUnitAttackMissile) attack;
			this.plainSource = attack;
			this.plainMissile = new CUnitAttackMissile(m.getAnimationBackswingPointBase(),
					m.getAnimationDamagePointBase(), m.getAttackType(), m.getCooldownTimeBase(), m.getDamageBase(),
					m.getDamageDice(), m.getDamageSidesPerDie(), m.getDamageUpgradeAmount(), m.getRange(),
					m.getRangeMotionBuffer(), m.isShowUI(), m.getTargetsAllowed(), m.getWeaponSound(),
					m.getWeaponType(), m.getAnimationTag(), m.getProjectileArc(), m.getProjectileArt(),
					m.isProjectileHomingEnabled(), m.getProjectileSpeed());
			this.plainMissile.initialSettings();
		}
		return this.plainMissile;
	}

	private boolean isBurning(final CUnit target) {
		for (final CAbility ability : target.getAbilities()) {
			if ((ability instanceof CBuffPhoenixFire) && this.buffId.equals(ability.getAlias())) {
				return true;
			}
		}
		return false;
	}

	private void ignite(final CSimulation game, final CUnit source, final CUnit target) {
		target.damage(game, source, SPELL_FLAGS, CAttackType.SPELLS, CDamageType.FIRE,
				CWeaponSoundTypeJass.WHOKNOWS.name(), this.initialDamage);
		if (!target.isDead() && !isBurning(target)) {
			target.add(game, new CBuffPhoenixFire(game.getHandleIdAllocator().createId(), this.buffId, this.duration,
					source, this.damagePerSecond));
		}
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit cUnit) {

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
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		receiver.notAnActiveAbility();
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget target,
			final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.notAnActiveAbility();
	}

	@Override
	public void checkCanTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTargetCheckReceiver<Void> receiver) {
		receiver.notAnActiveAbility();
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		receiver.notAnActiveAbility();
	}

	public float getInitialDamage() {
		return this.initialDamage;
	}

	public float getDamagePerSecond() {
		return this.damagePerSecond;
	}

	public float getAreaOfEffect() {
		return this.areaOfEffect;
	}

	public float getCooldown() {
		final Float override = getCooldownOverride(getLevel());
		return override != null ? Math.max(0f, override) : this.cooldown;
	}

	public void setBuffId(final War3ID buffId) {
		this.buffId = buffId;
	}

	public float getDuration() {
		return this.duration;
	}

	public EnumSet<CTargetType> getTargetsAllowed() {
		return this.targetsAllowed;
	}

	public void setInitialDamage(final float initialDamage) {
		this.initialDamage = initialDamage;
	}

	public void setDamagePerSecond(final float damagePerSecond) {
		this.damagePerSecond = damagePerSecond;
	}

	public void setAreaOfEffect(final float areaOfEffect) {
		this.areaOfEffect = areaOfEffect;
	}

	public void setCooldown(final float cooldown) {
		this.cooldown = cooldown;
	}

	public void setDuration(final float duration) {
		this.duration = duration;
	}

	public void setTargetsAllowed(final EnumSet<CTargetType> targetsAllowed) {
		this.targetsAllowed = targetsAllowed;
	}

}
