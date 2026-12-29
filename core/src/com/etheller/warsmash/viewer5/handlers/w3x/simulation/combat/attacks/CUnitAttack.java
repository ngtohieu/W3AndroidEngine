package com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.item.CAbilityCastOnEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CListenerWalk;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonuses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackEffectListenerStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerDamageModResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPreDamageListenerPriority;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitAttackSettings;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffs;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.TextTagConfigType;

/**
 * The base class for unit-data-based combat attacks.
 *
 * I really wanted to split this out into sub classes based on weapon type, but
 * I came to realize the Ballista in RoC probably had the spill distance effect
 * & area of effect both after it upgrades Impaling Bolt, and this would point
 * out that the behaviors were not mutually exclusive.
 *
 * Then I reviewed it and decided that in RoC, the Impaling Bolts upgrade did
 * not interact with the damage spill combat settings from the UnitWeapons.slk,
 * because many of those settings did not exist. So I will attempt to emulate
 * these attacks as best as possible.
 */
public abstract class CUnitAttack {
	private static final float MIN_ATTACK_SPEED = 0.2f;
	private static final float MAX_ATTACK_SPEED = 5.0f;

	/** The shortest times of a swing, before the attack speed; a backswing too long for the cooldown is cut to fit. */
	private static final float MIN_SWING_POINT = 0.01f;
	private static final float MIN_COOLDOWN = 0.1f;
	private static final float MIN_COOLDOWN_AFTER_DAMAGE_POINT = 0.02f;
	private static final float MIN_COOLDOWN_AFTER_BACKSWING = 0.01f;

	private float animationBackswingPointBase;
	private float animationBackswingPoint;
	private float animationDamagePoint;
	private float animationDamagePointBase;
	private CAttackType attackType;
	private float cooldownTimeBase;
	private float cooldownTime;
	private int damageBase;
	private int damageDice;
	private int damageSidesPerDie;
	private int damageUpgradeAmount;
	private int range;
	private float rangeMotionBuffer;
	private boolean showUI;
	private EnumSet<CTargetType> targetsAllowed;
	private String weaponSound;
	private CWeaponType weaponType;
	private EnumSet<SecondaryTag> animationTag;

	private float agiAttackSpeedBonus;
	private float attackSpeedBonus;
	private int primaryAttributePermanentDamageBonus;
	private int primaryAttributeTemporaryDamageBonus;
	private int permanentDamageBonus;
	private int temporaryDamageBonus;

	private float attackSpeedModifier;

	private Map<String, List<NonStackingStatBuff>> nonStackingFlatBuffs = new HashMap<>();
	private Map<String, List<NonStackingStatBuff>> nonStackingPctBuffs = new HashMap<>();

	protected CUnitAttackSettings attackModifier = null;

	// calculate
	private int totalBaseDamage;
	private int totalDamageDice;
	private int minDamageDisplay;
	private int maxDamageDisplay;
	private int totalTemporaryDamageBonus;
	private float totalAttackSpeedPercent;

	public CUnitAttack(final float animationBackswingPoint, final float animationDamagePoint,
			final CAttackType attackType, final float cooldownTime, final int damageBase, final int damageDice,
			final int damageSidesPerDie, final int damageUpgradeAmount, final int range, final float rangeMotionBuffer,
			final boolean showUI, final EnumSet<CTargetType> targetsAllowed, final String weaponSound,
			final CWeaponType weaponType, final EnumSet<SecondaryTag> animationTag) {
		this.animationBackswingPointBase = animationBackswingPoint;
		this.animationDamagePointBase = animationDamagePoint;
		this.attackType = attackType;
		this.cooldownTimeBase = cooldownTime;
		this.damageBase = damageBase;
		this.damageDice = damageDice;
		this.damageSidesPerDie = damageSidesPerDie;
		this.damageUpgradeAmount = damageUpgradeAmount;
		this.range = range;
		this.rangeMotionBuffer = rangeMotionBuffer;
		this.showUI = showUI;
		this.targetsAllowed = targetsAllowed;
		this.weaponSound = weaponSound;
		this.weaponType = weaponType;
		this.animationTag = animationTag;
		computeDerivedFields();
	}

	public CUnitAttack(final CUnitAttack other) {
		this.animationBackswingPointBase = other.animationBackswingPointBase;
		this.animationDamagePointBase = other.animationDamagePointBase;
		this.attackType = other.attackType;
		this.cooldownTimeBase = other.cooldownTimeBase;
		this.damageBase = other.damageBase;
		this.damageDice = other.damageDice;
		this.damageSidesPerDie = other.damageSidesPerDie;
		this.damageUpgradeAmount = other.damageUpgradeAmount;
		this.range = other.range;
		this.rangeMotionBuffer = other.rangeMotionBuffer;
		this.showUI = other.showUI;
		this.targetsAllowed = other.targetsAllowed;
		this.weaponSound = other.weaponSound;
		this.weaponType = other.weaponType;

		this.agiAttackSpeedBonus = other.agiAttackSpeedBonus;
		this.attackSpeedBonus = other.attackSpeedBonus;
		this.primaryAttributePermanentDamageBonus = other.primaryAttributePermanentDamageBonus;
		this.primaryAttributeTemporaryDamageBonus = other.primaryAttributeTemporaryDamageBonus;
		this.permanentDamageBonus = other.permanentDamageBonus;
		this.temporaryDamageBonus = other.temporaryDamageBonus;
		computeDerivedFields();
	}

	public abstract CUnitAttack copy();

	public void computeDerivedFields() {
		this.totalBaseDamage = this.damageBase + this.primaryAttributePermanentDamageBonus + this.permanentDamageBonus;
		this.totalDamageDice = this.damageDice;
		this.minDamageDisplay = this.totalBaseDamage + this.totalDamageDice;
		this.maxDamageDisplay = this.totalBaseDamage + (this.totalDamageDice * this.damageSidesPerDie);

		int totalNSAtkBuff = 0;
		for (final Map.Entry<String, List<NonStackingStatBuff>> entry : this.nonStackingFlatBuffs.entrySet()) {
			if (!entry.getValue().isEmpty()) {
				totalNSAtkBuff += NonStackingStatBuffs.valueForKey(entry.getKey(), entry.getValue());
			}
		}
		int totalNSAtkPctBuff = 0;
		for (final Map.Entry<String, List<NonStackingStatBuff>> entry : this.nonStackingPctBuffs.entrySet()) {
			if (entry.getValue().isEmpty()) {
				continue;
			}
			final float buffForKey = NonStackingStatBuffs.valueForKey(entry.getKey(), entry.getValue());
			int otherAtkBonus = (int) (this.totalBaseDamage * buffForKey)
					+ (int) Math.ceil(((this.totalDamageDice * (1 + this.damageSidesPerDie)) / 2) * buffForKey);
			if (otherAtkBonus == 0) {
				otherAtkBonus = (int) (buffForKey / Math.abs(buffForKey));
			}
			if (otherAtkBonus <= 0) {
				otherAtkBonus = Math.max(otherAtkBonus, -1 * this.minDamageDisplay);
			}
			totalNSAtkPctBuff += otherAtkBonus;
		}

		if (this.minDamageDisplay < 0) {
			this.minDamageDisplay = 0;
		}
		if (this.maxDamageDisplay < 0) {
			this.maxDamageDisplay = 0;
		}

		this.totalTemporaryDamageBonus = this.primaryAttributeTemporaryDamageBonus + this.temporaryDamageBonus
				+ totalNSAtkBuff + totalNSAtkPctBuff;
		final float totalAttackSpeedBonus = this.agiAttackSpeedBonus + this.attackSpeedBonus + this.attackSpeedModifier;
		final float totalAttackSpeedPercent = Math.max(Math.min(1.0f + totalAttackSpeedBonus, MAX_ATTACK_SPEED),
				MIN_ATTACK_SPEED);
		final float damagePoint = Math.max(this.animationDamagePointBase, MIN_SWING_POINT);
		final float cooldown = Math.max(Math.max(this.cooldownTimeBase, MIN_COOLDOWN),
				damagePoint + MIN_COOLDOWN_AFTER_DAMAGE_POINT);
		float backswing = Math.max(this.animationBackswingPointBase, MIN_SWING_POINT);
		if ((damagePoint + backswing + MIN_COOLDOWN_AFTER_BACKSWING) > cooldown) {
			backswing = Math.max(cooldown - damagePoint - MIN_COOLDOWN_AFTER_BACKSWING, MIN_SWING_POINT);
		}
		this.cooldownTime = cooldown / totalAttackSpeedPercent;
		this.totalAttackSpeedPercent = totalAttackSpeedPercent;
		this.animationBackswingPoint = backswing / totalAttackSpeedPercent;
		this.animationDamagePoint = damagePoint / totalAttackSpeedPercent;
	}

	public float getAnimationBackswingPoint() {
		return this.animationBackswingPoint;
	}

	public float getAnimationDamagePoint() {
		return this.animationDamagePoint;
	}

	/** The point as the data and the setters name it, before the attack speed bonuses shorten it. */
	public float getAnimationBackswingPointBase() {
		return this.animationBackswingPointBase;
	}

	public float getAnimationDamagePointBase() {
		return this.animationDamagePointBase;
	}

	public CAttackType getAttackType() {
		return this.attackType;
	}

	public float getCooldownTime() {
		return this.cooldownTime;
	}

	public int getDamageBase() {
		return this.damageBase;
	}

	public int getDamageDice() {
		return this.damageDice;
	}

	public int getDamageSidesPerDie() {
		return this.damageSidesPerDie;
	}

	public int getDamageUpgradeAmount() {
		return this.damageUpgradeAmount;
	}

	public int getRange() {
		return this.range;
	}

	public float getRangeMotionBuffer() {
		return this.rangeMotionBuffer;
	}

	public boolean isShowUI() {
		return this.showUI;
	}

	public EnumSet<CTargetType> getTargetsAllowed() {
		return this.targetsAllowed;
	}

	public String getWeaponSound() {
		return this.weaponSound;
	}

	public CWeaponType getWeaponType() {
		return this.weaponType;
	}

	public EnumSet<SecondaryTag> getAnimationTag() {
		return this.animationTag;
	}

	public void setAnimationBackswingPoint(final float animationBackswingPoint) {
		this.animationBackswingPointBase = animationBackswingPoint;
		computeDerivedFields();
	}

	public void setAnimationDamagePoint(final float animationDamagePoint) {
		this.animationDamagePointBase = animationDamagePoint;
		computeDerivedFields();
	}

	public void setAttackType(final CAttackType attackType) {
		this.attackType = attackType;
	}

	public float getCooldownTimeBase() {
		return this.cooldownTimeBase;
	}

	public void setCooldownTime(final float cooldownTime) {
		this.cooldownTimeBase = cooldownTime;
		computeDerivedFields();
	}

	public void setDamageBase(final int damageBase) {
		this.damageBase = damageBase;
		computeDerivedFields();
	}

	public void setDamageDice(final int damageDice) {
		this.damageDice = damageDice;
		computeDerivedFields();
	}

	public void setDamageSidesPerDie(final int damageSidesPerDie) {
		this.damageSidesPerDie = damageSidesPerDie;
		computeDerivedFields();
	}

	public void setRange(final int range) {
		this.range = range;
	}

	public void setShowUI(final boolean showUI) {
		this.showUI = showUI;
	}

	public void setTargetsAllowed(final EnumSet<CTargetType> targetsAllowed) {
		this.targetsAllowed = targetsAllowed;
	}

	public void setWeaponSound(final String weaponSound) {
		this.weaponSound = weaponSound;
	}

	public int getMinDamageDisplay() {
		return this.minDamageDisplay;
	}

	public int getMaxDamageDisplay() {
		return this.maxDamageDisplay;
	}

	public void setPrimaryAttributePermanentDamageBonus(final int primaryAttributeDamageBonus) {
		this.primaryAttributePermanentDamageBonus = primaryAttributeDamageBonus;
		computeDerivedFields();
	}

	public void setPrimaryAttributeTemporaryDamageBonus(final int primaryAttributeDamageBonus) {
		this.primaryAttributeTemporaryDamageBonus = primaryAttributeDamageBonus;
		computeDerivedFields();
	}

	public void setTemporaryDamageBonus(final int temporaryDamageBonus) {
		this.temporaryDamageBonus = temporaryDamageBonus;
		computeDerivedFields();
	}

	public void setAttackSpeedModifier(final float attackSpeedModifier) {
		this.attackSpeedModifier = attackSpeedModifier;
		computeDerivedFields();
	}

	public void setNonStackingFlatBuffs(final Map<String, List<NonStackingStatBuff>> nonStackingFlatBuffs) {
		this.nonStackingFlatBuffs = nonStackingFlatBuffs;
	}

	public void setNonStackingPctBuffs(final Map<String, List<NonStackingStatBuff>> nonStackingPctBuffs) {
		this.nonStackingPctBuffs = nonStackingPctBuffs;
	}

	public void setAgilityAttackSpeedBonus(final float agiAttackSpeedBonus) {
		this.agiAttackSpeedBonus = agiAttackSpeedBonus;
		computeDerivedFields();
	}

	public void setAttackSpeedBonus(final float attackSpeedBonus) {
		this.attackSpeedBonus = attackSpeedBonus;
		computeDerivedFields();
	}

	public float getAttackSpeedBonus() {
		return this.attackSpeedBonus;
	}

	public int getPrimaryAttributePermanentDamageBonus() {
		return this.primaryAttributePermanentDamageBonus;
	}

	public int getTemporaryDamageBonus() {
		return this.temporaryDamageBonus;
	}

	public int getTotalDamageDice() {
		return this.totalDamageDice;
	}

	public int getTotalBaseDamage() {
		return this.totalBaseDamage;
	}

	public int getTotalTemporaryDamageBonus() {
		return this.totalTemporaryDamageBonus;
	}

	public float getTotalAttackSpeedPercent() {
		return this.totalAttackSpeedPercent;
	}

	public abstract void launch(CSimulation simulation, CUnit unit, AbilityTarget target, float damage,
			CUnitAttackListener attackListener);

	public int roll(final Random seededRandom) {
		int damage = getTotalBaseDamage();
		final int dice = getTotalDamageDice();
		final int sidesPerDie = getDamageSidesPerDie();
		if ( dice > 1000 ) {
			final int singleRoll = sidesPerDie <= 0 ? 0 : seededRandom.nextInt(sidesPerDie);
			damage += (singleRoll + 1) * dice;
		} else {
			for (int i = 0; i < dice; i++) {
				final int singleRoll = sidesPerDie <= 0 ? 0 : seededRandom.nextInt(sidesPerDie);
				damage += singleRoll + 1;
			}
		}
		return damage + getTotalTemporaryDamageBonus();
	}

	public CUnitAttackPreDamageListenerDamageModResult runPreDamageListeners(final CSimulation simulation,
			final CUnit attacker, final AbilityTarget target, final AbilityPointTarget attackImpactLocation,
			final float damage, final CUnitAttackSettings settings) {
		final CUnitAttackPreDamageListenerDamageModResult result = new CUnitAttackPreDamageListenerDamageModResult(
				damage);
		CUnitAttackEffectListenerStacking allowContinue = new CUnitAttackEffectListenerStacking();

		for (final CUnitAttackPreDamageListenerPriority priority : CUnitAttackPreDamageListenerPriority.VALUES) {
			if (allowContinue.isAllowStacking()) {
				if (priority == CUnitAttackPreDamageListenerPriority.ATTACKREPLACEMENT && settings != null
						&& settings.getPreDamageListeners() != null) {
					allowContinue = runPreDamageLevel(settings.getPreDamageListeners(), allowContinue, simulation,
							attacker, target, attackImpactLocation, settings, result);
				}
				else if (!attacker.getPreDamageListenersForPriority(priority).isEmpty()) {
					allowContinue = runPreDamageLevel(attacker.getPreDamageListenersForPriority(priority), allowContinue,
							simulation, attacker, target, attackImpactLocation, settings, result);
				}
			}
			allowContinue.setAllowSamePriorityStacking(true);
		}
		if (result.isMiss()) {
			if (this.weaponType == CWeaponType.ARTILLERY || this.weaponType == CWeaponType.ALINE) {
				result.setDamageMultiplier(simulation.getGameplayConstants().getMissDamageReduction());
				result.setBonusDamage(result.getBonusDamage() * simulation.getGameplayConstants().getMissDamageReduction());
			} else if (this.weaponType == CWeaponType.MSPLASH) {
				result.setDamageMultiplier(simulation.getGameplayConstants().getMissDamageReduction());
				result.setBonusDamage(result.getBonusDamage() * simulation.getGameplayConstants().getMissDamageReduction());
				simulation.spawnTextTag(attacker, attacker.getPlayerIndex(), TextTagConfigType.MISS_TEXT, "miss");
			} else {
				result.setBaseDamage(0);
				result.setBonusDamage(0);
				result.setDamageMultiplier(0);
				simulation.spawnTextTag(attacker, attacker.getPlayerIndex(), TextTagConfigType.MISS_TEXT, "miss"); // TODO
																															// Technically
																															// cheating
																															// here
			}
		}

		CUnitBonuses.rollCriticalAttack(simulation, attacker, result);
		result.setCritical(!result.isMiss() && (result.getDamageMultiplier() > 1));

		// Measured on 1.29: the dealt factor scales an illusion's attacks only, not damage scripts make it deal.
		if (attacker.isIllusion()) {
			result.setDamageMultiplier(result.getDamageMultiplier() * attacker.getIllusionDamageDealtFactor());
			result.setBonusDamage(result.getBonusDamage() * attacker.getIllusionDamageDealtFactor());
		}

		if (!result.isMiss() && (result.getDamageMultiplier() != 1) && (result.getDamageMultiplier() != 0)) {
			simulation.spawnTextTag(attacker, attacker.getPlayerIndex(), TextTagConfigType.CRITICAL_STRIKE,
					Math.round(result.computeFinalDamage()));
		}
		return result;
	}

	private CUnitAttackEffectListenerStacking runPreDamageLevel(final List<CUnitAttackPreDamageListener> listeners,
			final CUnitAttackEffectListenerStacking stackingBefore, final CSimulation simulation, final CUnit attacker,
			final AbilityTarget target, final AbilityPointTarget attackImpactLocation,
			final CUnitAttackSettings settings, final CUnitAttackPreDamageListenerDamageModResult result) {
		CUnitAttackEffectListenerStacking stacking = stackingBefore;
		final CListenerWalk walk = simulation.getListenerWalk();
		final int first = walk.start(listeners);
		try {
			for (int i = first, end = walk.end(); i < end; i++) {
				if (stacking.isAllowSamePriorityStacking()) {
					stacking = walk.<CUnitAttackPreDamageListener>get(i).onAttack(simulation, attacker, target,
							attackImpactLocation, this, settings, result);
				}
			}
		}
		finally {
			walk.finish(first);
		}
		return stacking;
	}

	/** After the damage of a hit, which the result tells about. */
	protected final void runAfterHit(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
			final float actualDamage, final CUnitAttackSettings settings,
			final CUnitAttackPreDamageListenerDamageModResult result) {
		if (result.isBuffingTarget()) {
			// Measured: such a blow raises the damaged event a second time, with no damage.
			final CUnit hit = target.visit(AbilityTargetVisitor.UNIT);
			if (hit != null) {
				hit.raiseSpellEffectHitEvents(simulation, attacker, 1);
			}
		}
		runPostDamageListeners(simulation, attacker, target, actualDamage, settings);
		if (attacker.hasEventCasts() && !result.isMiss()) {
			CAbilityCastOnEvent.onAttackHit(simulation, attacker, target, result.isCritical());
		}
	}

	public void runPostDamageListeners(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
			final float actualDamage, final CUnitAttackSettings settings) {
		int maxPriority = 0;
		int i = 0;
		// A listener may start another hit, so each run keeps its own loop state.
		final CUnitPriorityLoopData postListenerLoop = new CUnitPriorityLoopData();
		while (i <= maxPriority) {
			postListenerLoop.startLoop(i);

			if ((settings != null) && (settings.getPostDamageListeners() != null)) {
				maxPriority = Math.max(maxPriority, runPostDamageLevel(settings.getPostDamageListeners(), i, simulation,
						attacker, target, actualDamage, postListenerLoop));
			}
			maxPriority = Math.max(maxPriority, runPostDamageLevel(attacker.getPostDamageListeners(), i, simulation,
					attacker, target, actualDamage, postListenerLoop));
			if (postListenerLoop.end()) {
				break;
			}
			i++;
		}
	}

	/** Calls the listeners of one priority, the oldest first, and returns the highest priority in the list. */
	private int runPostDamageLevel(final List<CUnitAttackPostDamageListener> listeners, final int level,
			final CSimulation simulation, final CUnit attacker, final AbilityTarget target, final float actualDamage,
			final CUnitPriorityLoopData postListenerLoop) {
		int maxPriority = 0;
		final CListenerWalk walk = simulation.getListenerWalk();
		final int first = walk.start(listeners);
		try {
			for (int i = walk.end() - 1; i >= first; i--) {
				if (!walk.isStillIn(listeners, first, i)) {
					continue;
				}
				final CUnitAttackPostDamageListener listener = walk.get(i);
				final int prio = listener.getPriority(simulation, attacker, target, this);
				maxPriority = Math.max(maxPriority, prio);
				if ((prio == level) && !postListenerLoop.skipCurrentLevel()) {
					listener.onHit(simulation, attacker, target, this, actualDamage, postListenerLoop);
				}
			}
		}
		finally {
			walk.finish(first);
		}
		return maxPriority;
	}

	public CUnitAttackSettings initialSettings() {
		this.attackModifier = new CUnitAttackSettings();
		this.attackModifier.addAnimationNames(this.animationTag);
		return this.attackModifier;
	}
}
