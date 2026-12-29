package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.GetAbilityByRawcodeVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbilityGenericSingleIconPassiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.tinker.CAbilityEngineeringUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.impl.CAbilityTypeTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

/**
 * Talents of a hero: tiers with a few abilities each, of which a talent point buys one per tier, the tiers in their
 * order. What is chosen is an ability of its own on the hero; one that stands in for a skill is an Engineering Upgrade
 * by its data and replaces the skill itself.
 */
public class CAbilityTalents extends AbilityGenericSingleIconPassiveAbility {
	private final CAbilityTypeTalents type;
	private int points;
	/** The entry chosen in each tier, as many as have been. */
	private final List<Integer> choices = new ArrayList<>();
	/** What each choice gave the hero, null for one it had already. */
	private final List<CAbility> given = new ArrayList<>();

	public CAbilityTalents(final int handleId, final War3ID code, final War3ID alias, final CAbilityTypeTalents type) {
		super(code, alias, handleId);
		this.type = type;
		// A form of the hero keeps what was chosen, as it keeps the hero's level.
		setPermanent(true);
	}

	public static CAbilityTalents of(final CUnit unit) {
		return unit.getFirstAbilityOfType(CAbilityTalents.class);
	}

	public int getTierCount() {
		return this.type.getTiers().size();
	}

	/** The abilities a tier offers. */
	public List<War3ID> getEntries(final int tier) {
		return this.type.getTiers().get(tier);
	}

	public int getPoints() {
		return this.points;
	}

	/** The entry chosen in the tier, or -1. */
	public int getChoice(final int tier) {
		return tier < this.choices.size() ? this.choices.get(tier) : -1;
	}

	/** Whether nothing was chosen in the tier yet while all before it are done. */
	public boolean isTierOpen(final int tier) {
		return (tier == this.choices.size()) && (tier < getTierCount());
	}

	public boolean mayChoose(final int tier, final int entry) {
		return (this.points > 0) && isTierOpen(tier) && (entry >= 0) && (entry < getEntries(tier).size());
	}

	public void addPoints(final CUnit unit, final int points) {
		this.points = Math.max(0, this.points + points);
		unit.internalPublishHeroStatsChanged();
	}

	public boolean choose(final CSimulation game, final CUnit unit, final int tier, final int entry) {
		if (!mayChoose(tier, entry)) {
			return false;
		}
		this.points--;
		give(game, unit, entry);
		unit.internalPublishHeroStatsChanged();
		return true;
	}

	private void give(final CSimulation game, final CUnit unit, final int entry) {
		final War3ID id = getEntries(this.choices.size()).get(entry);
		CAbility ability = null;
		if (find(unit, CAbilityEngineeringUpgrade.resolve(unit, id)) == null) {
			ability = game.getAbilityData().createAbility(id, game.getHandleIdAllocator().createId());
			ability.setPermanent(true);
		}
		this.choices.add(entry);
		this.given.add(ability);
		if (ability != null) {
			unit.add(game, ability);
		}
	}

	/** Takes back what was chosen and gives its points again. */
	public void reset(final CSimulation game, final CUnit unit) {
		this.points += this.choices.size();
		takeAll(game, unit);
		unit.internalPublishHeroStatsChanged();
	}

	private void takeAll(final CSimulation game, final CUnit unit) {
		for (int tier = this.choices.size() - 1; tier >= 0; tier--) {
			CAbility ability = this.given.get(tier);
			if ((ability != null) && !unit.getAbilities().contains(ability)) {
				// An Engineering Upgrade that came later has put another in its place.
				ability = find(unit, CAbilityEngineeringUpgrade.resolve(unit, ability.getAlias()));
			}
			if (ability != null) {
				unit.remove(game, ability);
			}
		}
		this.choices.clear();
		this.given.clear();
	}

	private static CAbility find(final CUnit unit, final War3ID id) {
		return unit.getAbility(GetAbilityByRawcodeVisitor.getInstance().reset(id));
	}

	/** The state another hero of the type had, as a game cache keeps it. */
	public void restore(final CSimulation game, final CUnit unit, final int points, final List<Integer> choices) {
		takeAll(game, unit);
		this.points = points;
		for (final int entry : choices) {
			if (!isTierOpen(this.choices.size()) || (entry >= getEntries(this.choices.size()).size())) {
				break;
			}
			give(game, unit, entry);
		}
		unit.internalPublishHeroStatsChanged();
	}

	/** Not when it is only switched off, for that is no end of what was chosen. */
	@Override
	public void onRemoveDisabled(final CSimulation game, final CUnit unit) {
		takeAll(game, unit);
	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		if (OrderIds.isTalentChoice(orderId) && !isDisabled()) {
			choose(game, caster, OrderIds.talentTier(orderId), OrderIds.talentEntry(orderId));
		}
		return false;
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (!OrderIds.isTalentChoice(orderId)) {
			super.innerCheckCanUse(game, unit, playerIndex, orderId, receiver);
		}
		else if (mayChoose(OrderIds.talentTier(orderId), OrderIds.talentEntry(orderId))) {
			receiver.useOk();
		}
		else {
			receiver.disabled();
		}
	}

	@Override
	public void checkCanTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTargetCheckReceiver<Void> receiver) {
		if (OrderIds.isTalentChoice(orderId)) {
			receiver.targetOk(null);
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}
}
