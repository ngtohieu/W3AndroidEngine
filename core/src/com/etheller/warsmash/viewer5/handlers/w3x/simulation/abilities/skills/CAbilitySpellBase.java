package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills;

import java.util.EnumSet;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CReleaseCheats;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitTypeRequirement;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.ScriptFieldOverlay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractGenericSingleIconNoSmartActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CSpellDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.MeleeUIAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;

public abstract class CAbilitySpellBase extends AbstractGenericSingleIconNoSmartActiveAbility implements CAbilitySpell {
	protected static final CSpellDamageFlags DAMAGE_FLAGS = new CSpellDamageFlags();
	private int manaCost;
	private float castRange;
	private float cooldown;
	private float castingTime;
	private EnumSet<CTargetType> targetsAllowed;
	private PrimaryTag castingPrimaryTag;
	private EnumSet<SecondaryTag> castingSecondaryTags;
	private float duration;
	private float heroDuration;
	private War3ID code;
	private List<CUnitTypeRequirement> requirements;
	private CItem item;

	public CAbilitySpellBase(final int handleId, final War3ID alias) {
		super(handleId, alias, alias);
	}

	@Override
	public final void populate(final GameObject abilityData, final int level) {
		final GameObject worldEditorAbility = ScriptFieldOverlay.of(this, abilityData);
		this.manaCost = worldEditorAbility.getFieldAsInteger(AbilityFields.MANA_COST + level, 0);
		this.castRange = worldEditorAbility.getFieldAsFloat(AbilityFields.CAST_RANGE + level, 0);
		this.cooldown = worldEditorAbility.getFieldAsFloat(AbilityFields.COOLDOWN + level, 0);
		this.castingTime = worldEditorAbility.getFieldAsFloat(AbilityFields.CASTING_TIME + level, 0);
		final int requiredLevel = worldEditorAbility.getFieldAsInteger(AbilityFields.REQUIRED_LEVEL, 0);

		populateSpellKind(worldEditorAbility, level);
		this.targetsAllowed = CTargetType
				.parseTargetTypeSet(worldEditorAbility.getFieldAsList(AbilityFields.TARGETS_ALLOWED + level));
		if ((requiredLevel < 6) && !isPhysical() && !isUniversal() && isResistedByMagicImmunity()) {
			this.targetsAllowed.add(CTargetType.NON_MAGIC_IMMUNE);
		}
		if (isPhysical() && !isUniversal()) {
			this.targetsAllowed.add(CTargetType.NON_ETHEREAL);
		}
		final String animNames = worldEditorAbility.getField(AbilityFields.ANIM_NAMES);

		final EnumSet<AnimationTokens.PrimaryTag> primaryTags = EnumSet.noneOf(AnimationTokens.PrimaryTag.class);
		this.castingSecondaryTags = EnumSet.noneOf(AnimationTokens.SecondaryTag.class);
		Sequence.populateTags(primaryTags, this.castingSecondaryTags, animNames);
		this.castingPrimaryTag = Sequence.any(primaryTags);
		if (this.castingSecondaryTags.isEmpty()) {
			this.castingSecondaryTags = SequenceUtils.SPELL;
		}
		this.duration = worldEditorAbility.getFieldAsFloat(AbilityFields.DURATION + level, 0);
		this.heroDuration = worldEditorAbility.getFieldAsFloat(AbilityFields.HERO_DURATION + level, 0);

		this.code = worldEditorAbility.getFieldAsWar3ID(AbilityFields.CODE, -1);

		if (worldEditorAbility.getFieldAsInteger(AbilityFields.CHECK_DEPENDENCIES, 0) > 0) {
			this.requirements = CUnitData.parseRequirements(
					worldEditorAbility.getFieldAsList(AbilityFields.REQUIREMENTS),
					worldEditorAbility.getFieldAsList(AbilityFields.REQUIREMENT_LEVELS));
		}
		else {
			this.requirements = null;
		}

		populateData(worldEditorAbility, level);
		refreshCostOverrides();
	}

	/** Reads what decides {@link #isPhysical} and {@link #isUniversal}, which the allowed targets depend on. */
	protected void populateSpellKind(final GameObject worldEditorAbility, final int level) {
	}

	@Override
	protected void refreshCostOverrides() {
		final Integer manaCostOverride = getManaCostOverride(getLevel());
		if (manaCostOverride != null) {
			this.manaCost = manaCostOverride;
		}
		final Float cooldownOverride = getCooldownOverride(getLevel());
		if (cooldownOverride != null) {
			this.cooldown = Math.max(0f, cooldownOverride);
		}
	}

	@Override
	public boolean isRequirementsMet(final CSimulation game, final CUnit unit) {
		if (this.requirements != null) {
			final CPlayer player = game.getPlayer(unit.getPlayerIndex());
			for (final CUnitTypeRequirement requirement : this.requirements) {
				if (!player.isRequirementMet(requirement.getRequirement(), requirement.getRequiredLevel())) {
					return false;
				}
			}
		}
		return true;
	}

	@Override
	public void checkRequirementsMet(final CSimulation game, final CUnit unit,
			final AbilityActivationReceiver receiver) {
		if (this.requirements != null) {
			final CPlayer player = game.getPlayer(unit.getPlayerIndex());
			for (final CUnitTypeRequirement requirement : this.requirements) {
				if (!player.isRequirementMet(requirement.getRequirement(), requirement.getRequiredLevel())) {
					receiver.missingRequirement(requirement.getRequirement(), requirement.getRequiredLevel());
				}
			}
		}
	}

	public float getDurationForTarget(final CWidget target) {
		final CUnit unit = target.visit(AbilityTargetVisitor.UNIT);
		return getDurationForTarget(unit);
	}

	public float getDurationForTarget(final CUnit targetUnit) {
		return getDurationFor(targetUnit, getDuration(), getHeroDuration());
	}

	/** Which of the two durations counts for the unit. */
	protected static float getDurationFor(final CUnit targetUnit, final float duration, final float heroDuration) {
		return (targetUnit != null) && (targetUnit.isHero() || targetUnit.isUnitType(CUnitTypeJass.RESISTANT))
				? heroDuration
				: duration;
	}

	public float getDuration() {
		return this.duration;
	}

	public float getHeroDuration() {
		return this.heroDuration;
	}

	public abstract void populateData(GameObject worldEditorAbility, int level);

	public abstract boolean doEffect(CSimulation simulation, CUnit caster, AbilityTarget target);

	public boolean doChannelTick(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		return false;
	}

	/** Whether the endcast event comes with the effect, although the caster is held longer. */
	public boolean isCastToldOverAtEffect() {
		return false;
	}

	/** Whether the finish and endcast events come when a cast without a channel would be over, although it goes on. */
	public boolean isCastToldOverAfterBackswing() {
		return false;
	}

	/** Fires the endcast event of a cast that is told over at its effect; it has no finish event. */
	public void tellCastOverAtEffect(final CSimulation simulation, final CUnit caster) {
		caster.fireSpellEvents(simulation, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this, null);
	}

	/** Whether the channel is broken off, so that it ends as a stopped one does, without the finish event. */
	public boolean isChannelBroken(final CUnit caster, final AbilityTarget target) {
		return false;
	}

	/** Whether the cast is over with the channel that just ended, without the rest of its backswing. */
	public boolean isCastOverWithChannel(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		return false;
	}

	public void doChannelEnd(final CSimulation game, final CUnit unit, final AbilityTarget target,
			final boolean interrupted) {
	}

	@Override
	public void setItemAbility(final CItem item, final int slot) {
		this.item = item;
	}

	@Override
	public CItem getItem() {
		return this.item;
	}

	@Override
	public boolean isToggleOn() {
		return false;
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, int playerIndex, final int orderId) {
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
	}

	@Override
	protected void innerCheckCooldownDisabled(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final AbilityActivationReceiver receiver) {
		// The button of a spell that cannot be used just now still shows its cooldown running.
		final float cooldownRemaining = getCooldownRemaining(game, unit);
		if ((cooldownRemaining > 0) && !(receiver instanceof MeleeUIAbilityActivationReceiver)) {
			receiver.cooldownNotYetReady(cooldownRemaining,
					unit.getCooldownLengthDisplayTicks(game, this, getCooldownKey())
							* WarsmashConstants.SIMULATION_STEP_TIME);
		}
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, int playerIndex,
			final int orderId, final AbilityActivationReceiver receiver) {
		if ((orderId != 0) && ((orderId == getAutoCastOffOrderId()) || (orderId == getAutoCastOnOrderId()))) {
			receiver.useOk();
			return;
		}
		final float cooldownRemaining = getCooldownRemaining(game, unit);
		if (cooldownRemaining > 0) {
			final float cooldownLengthDisplay = unit.getCooldownLengthDisplayTicks(game, this, getCooldownKey())
					* WarsmashConstants.SIMULATION_STEP_TIME;
			receiver.cooldownNotYetReady(cooldownRemaining, cooldownLengthDisplay);
		}
		else if (unit.getMana() < CReleaseCheats.manaCost(game, unit, this.manaCost)) {
			receiver.activationCheckFailed(CommandStringErrorKeys.NOT_ENOUGH_MANA);
		}
		else {
			innerCheckCanUseSpell(game, unit, orderId, receiver);
		}
	}

	protected void innerCheckCanUseSpell(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityActivationReceiver receiver) {
		receiver.useOk();
	}

	public int getManaCost() {
		return this.manaCost;
	}

	@Override
	public int getUIManaCost() {
		return this.manaCost;
	}

	public float getCastRange() {
		return this.castRange;
	}

	public float getCooldown() {
		return this.cooldown;
	}

	public float getCastingTime() {
		return this.castingTime;
	}

	public EnumSet<CTargetType> getTargetsAllowed() {
		return this.targetsAllowed;
	}

	public float getCooldownRemaining(final CSimulation game, final CUnit caster) {
		return caster.getCooldownRemainingTicks(game, this, getCooldownKey()) * WarsmashConstants.SIMULATION_STEP_TIME;
	}

	/**
	 * What the cooldown of the ability runs under: its own id, so abilities made from the same code each keep their own
	 * (measured on 1.29); an item's ability runs under its item's cooldown group, which items made to share one have in
	 * common, or else under the code it is made from, which the items of a kind share.
	 */
	public War3ID getCooldownKey() {
		if (this.item == null) {
			return getAlias();
		}
		final War3ID group = this.item.getItemType().isIgnoreCooldown() ? null
				: this.item.getItemType().getCooldownGroup();
		return (group != null) ? group : getCode();
	}

	public void setManaCost(final int manaCost) {
		this.manaCost = manaCost;
	}

	public void setCastRange(final float castRange) {
		this.castRange = castRange;
	}

	public void setCooldown(final float cooldown) {
		this.cooldown = cooldown;
	}

	public void setCastingTime(final float castingTime) {
		this.castingTime = castingTime;
	}

	public void setTargetsAllowed(final EnumSet<CTargetType> targetsAllowed) {
		this.targetsAllowed = targetsAllowed;
	}

	public PrimaryTag getCastingPrimaryTag() {
		return this.castingPrimaryTag;
	}

	public void setCastingPrimaryTag(final PrimaryTag castingPrimaryTag) {
		this.castingPrimaryTag = castingPrimaryTag;
	}

	public EnumSet<SecondaryTag> getCastingSecondaryTags() {
		return this.castingSecondaryTags;
	}

	public void setCastingSecondaryTags(final EnumSet<SecondaryTag> castingSecondaryTags) {
		this.castingSecondaryTags = castingSecondaryTags;
	}

	@Override
	public War3ID getCode() {
		return this.code;
	}

	public boolean isInstantCast() {
		return false;
	}

	/** Seconds from the start of the cast to the effect when the caster casts it itself and not from an item. */
	public float getCastPoint(final CUnit caster) {
		return caster.getCastPoint();
	}

	/** Whether a cast without a target shows the ability's Effectart on the caster. */
	public boolean showsEffectArt() {
		return true;
	}

	/** Whether the caster's cast backswing follows the effect; when not, the cast ends at the effect. */
	public boolean hasCastBackswing() {
		return true;
	}

	/** Whether a cast of this ability raises the spell events; Shadowmeld raises none (measured on 1.29). */
	public boolean firesSpellEvents() {
		return true;
	}

	/**
	 * Whether the casting time field holds the caster between the channel and cast events (measured on 1.29); some
	 * spells use the field for something else.
	 */
	public boolean isCastingTimeBeforeCast() {
		return true;
	}

	/** Asked at the cast point: without it the cast ends there with no effect, mana or cooldown. */
	public boolean canTakeEffect(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		return true;
	}

	/**
	 * Whether the cast may begin once the caster is in range and facing the target: a spell that finds nothing to work
	 * on (Force of Nature without a tree in its area) ends the order at that moment, before any mana or cooldown.
	 */
	public boolean canBeginCast(final CSimulation game, final CUnit caster, final AbilityTarget target) {
		return true;
	}

	@Override
	public boolean isUniversal() {
		return false;
	}

	/** Whether a magic-immune unit refuses this spell as a target (most spells below level 6). */
	protected boolean isResistedByMagicImmunity() {
		return true;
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
	public CAbilityCategory getAbilityCategory() {
		return CAbilityCategory.SPELL;
	}
}
