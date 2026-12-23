package com.etheller.warsmash.viewer5.handlers.w3x.rendersim.commandbuttons;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import com.etheller.warsmash.parsers.fdf.datamodel.FrameTemplateEnvironment;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUpgradeType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public final class CommandCardActivationReceiverPreviewCallback implements AbilityActivationReceiver {
	private CUnitData unitData;
	private CUpgradeData upgradeData;
	private FrameTemplateEnvironment templates;

	private boolean disabled;
	private boolean omitIconEntirely;
	private boolean notEnoughMana;
	private boolean outOfStock;
	private final List<String> requirements = new ArrayList<>();
	/** What each line asks for, null for one that is no technology. */
	private final List<War3ID> requiredTypes = new ArrayList<>();
	private int[] requiredLevels = new int[4];
	private float cooldownRemaining;
	private float cooldownMax;

	public CommandCardActivationReceiverPreviewCallback setup(final CUnitData unitData, final CUpgradeData upgradeData,
			final FrameTemplateEnvironment templates) {
		this.unitData = unitData;
		this.upgradeData = upgradeData;
		this.templates = templates;
		return this;
	}

	public CommandCardActivationReceiverPreviewCallback reset() {
		this.disabled = false;
		this.omitIconEntirely = false;
		this.notEnoughMana = false;
		this.outOfStock = false;
		this.cooldownRemaining = 0;
		this.cooldownMax = 0;
		this.requirements.clear();
		this.requiredTypes.clear();
		return this;
	}

	@Override
	public void useOk() {

	}

	@Override
	public void unknownReasonUseNotOk() {

	}

	@Override
	public void notAnActiveAbility() {

	}

	@Override
	public void missingRequirement(final War3ID type, final int level) {
		// A hero's own requirements and those of the number of heroes can name the same building.
		final int named = this.requiredTypes.indexOf(type);
		if ((named != -1) && (this.requiredLevels[named] >= level)) {
			return;
		}
		final CUnitType unitType = this.unitData.getUnitType(type);
		String requirementString;
		if (unitType != null) {
			if (level > 1) {
				requirementString = level + " " + unitType.getName() + "s";
			}
			else {
				requirementString = unitType.getName();
			}
		}
		else {
			final CUpgradeType upgradeType = this.upgradeData.getType(type);
			if (upgradeType != null) {
				final CUpgradeType.UpgradeLevel upgradeLevel = upgradeType.getLevel(level - 1);
				if (upgradeLevel != null) {
					requirementString = upgradeLevel.getName();
				}
				else {
					requirementString = "NOTEXTERN Unknown Level of Upgrade ('" + type + "')";
				}
			}
			else {
				final String techName = this.unitData.getTechEquivalentName(type);
				requirementString = techName == null ? "NOTEXTERN Unknown ('" + type + "')"
						: level > 1 ? level + " " + techName : techName;
			}
		}
		if (named != -1) {
			this.requirements.set(named, requirementString);
			this.requiredLevels[named] = level;
			return;
		}
		missingRequirement(requirementString);
		final int line = this.requirements.size() - 1;
		this.requiredTypes.set(line, type);
		if (line >= this.requiredLevels.length) {
			this.requiredLevels = Arrays.copyOf(this.requiredLevels, 2 * line);
		}
		this.requiredLevels[line] = level;
	}

	@Override
	public void missingHeroLevelRequirement(final int level) {
		missingRequirement(
				String.format(Locale.ROOT, this.templates.getDecoratedString("INFOPANEL_LEVEL").replace("%u", "%d"), level));
	}

	public void missingRequirement(final String requirementString) {
		this.disabled = true;
		this.requirements.add(requirementString);
		this.requiredTypes.add(null);
	}

	@Override
	public void noHeroSkillPointsAvailable() {
		this.disabled = true;
	}

	@Override
	public void techtreeMaximumReached() {
		this.omitIconEntirely = true;
	}

	@Override
	public void techItemAlreadyInProgress() {
		this.omitIconEntirely = true;
	}

	@Override
	public void activationCheckFailed(final String commandStringErrorKey) {
		if (commandStringErrorKey.equals(CommandStringErrorKeys.NOT_ENOUGH_MANA)) {
			this.notEnoughMana = true;
		}
	}

	@Override
	public void disabled() {
		this.disabled = true;
	}

	@Override
	public void cooldownNotYetReady(final float cooldownRemaining, final float cooldownMax) {
		this.cooldownRemaining = cooldownRemaining;
		this.cooldownMax = cooldownMax;

	}

	@Override
	public void noChargesRemaining() {
		this.outOfStock = true;
	}

	public boolean isShowingRequirements() {
		return !this.requirements.isEmpty();
	}

	/** Changes with the lines of the requirements text. */
	public int getRequirementsVersion() {
		return this.requirements.hashCode();
	}

	public String getRequirementsText() {
		if (this.requirements.isEmpty()) {
			return "";
		}
		final StringBuilder text = new StringBuilder(this.templates.getDecoratedString("REQUIRESTOOLTIP")).append("|n");
		for (int i = 0; i < this.requirements.size(); i++) {
			text.append(" - ").append(this.requirements.get(i)).append("|n");
		}
		return text.toString();
	}

	public boolean isOmitIconEntirely() {
		return this.omitIconEntirely;
	}

	public boolean isDisabled() {
		return this.disabled;
	}

	public boolean isNotEnoughMana() {
		return this.notEnoughMana;
	}

	public boolean isOutOfStock() {
		return this.outOfStock;
	}

	public float getCooldownMax() {
		return this.cooldownMax;
	}

	public float getCooldownRemaining() {
		return this.cooldownRemaining;
	}
}