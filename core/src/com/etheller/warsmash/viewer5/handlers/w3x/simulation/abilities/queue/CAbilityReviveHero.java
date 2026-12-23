package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue;

import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public final class CAbilityReviveHero extends AbstractCAbility {
	private static final int HERO_PLACES = 12;

	public CAbilityReviveHero(final int handleId) {
		super(handleId, War3ID.fromString("Arev"));
	}

	/** The order that revives the hero of this place in the player's list of heroes; 0 for a place without one. */
	public static int getReviveOrderId(final int place) {
		return (place >= 0) && (place < HERO_PLACES) ? OrderIds._startreviveunit1altar + place : 0;
	}

	private static boolean isPlaceOrder(final int orderId) {
		return (orderId >= OrderIds._startreviveunit1altar)
				&& (orderId < (OrderIds._startreviveunit1altar + HERO_PLACES));
	}

	/** The hero an order of the command card names by its place; null when the place is empty. */
	private static CUnit getHeroOfPlace(final CSimulation game, final CUnit altar, final int orderId) {
		final List<CUnit> heroes = game.getPlayerHeroes(altar.getPlayerIndex());
		final int place = orderId - OrderIds._startreviveunit1altar;
		return place < heroes.size() ? heroes.get(place) : null;
	}

	private static boolean isRevivable(final CUnit hero) {
		final CAbilityHero heroData = hero == null ? null : hero.getHeroData();
		return (heroData != null) && heroData.isAwaitingRevive() && !heroData.isReviving();
	}

	/** Why the altar's owner cannot pay for the hero now, or null when nothing is missing. */
	private static String getMissing(final CSimulation game, final CUnit altar, final CUnit hero) {
		final CPlayer player = game.getPlayer(altar.getPlayerIndex());
		final CUnitType type = hero.getUnitType();
		final int level = hero.getHeroData().getHeroLevel();
		if (player.getGold() < game.getGameplayConstants().getHeroReviveGoldCost(type.getGoldCost(), level)) {
			return CommandStringErrorKeys.NOT_ENOUGH_GOLD;
		}
		if (player.getLumber() < game.getGameplayConstants().getHeroReviveLumberCost(type.getLumberCost(), level)) {
			return CommandStringErrorKeys.NOT_ENOUGH_LUMBER;
		}
		final int food = type.getFoodUsed();
		if ((food == 0) || ((player.getFoodUsed() + food) <= player.getFoodCapLimit())) {
			return null;
		}
		final String foodError = player.getFoodErrorKey(food);
		// Farms are asked for only when the hero would start at once; one that has to wait may find them built.
		final boolean waits = altar.getBuildQueueTypes()[0] != null;
		return waits && CommandStringErrorKeys.NOT_ENOUGH_FOOD.equals(foodError) ? null : foodError;
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (!isPlaceOrder(orderId)) {
			receiver.useOk();
			return;
		}
		final CUnit hero = getHeroOfPlace(game, unit, orderId);
		if (!isRevivable(hero)) {
			// A hero already in a revive queue (or not dead) is not offered again; saying nothing here would
			// leave the caller with the previous ability's answer.
			receiver.notAnActiveAbility();
			return;
		}
		final String missing = getMissing(game, unit, hero);
		if (missing == null) {
			receiver.useOk();
		}
		else {
			receiver.activationCheckFailed(missing);
		}
	}

	@Override
	public CWidget getCommandCardTarget(final CSimulation game, final CUnit unit, final int orderId) {
		return isPlaceOrder(orderId) ? getHeroOfPlace(game, unit, orderId) : null;
	}

	@Override
	public final void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		final CUnit hero = target.visit(AbilityTargetVisitor.UNIT);
		final boolean named = isPlaceOrder(orderId) ? hero == getHeroOfPlace(game, unit, orderId)
				: (orderId == OrderIds.revive) && game.getPlayerHeroes(unit.getPlayerIndex()).contains(hero);
		if (!named || !isRevivable(hero)) {
			receiver.orderIdNotAccepted();
			return;
		}
		final String missing = getMissing(game, unit, hero);
		if (missing == null) {
			receiver.targetOk(target);
		}
		else {
			receiver.targetCheckFailed(missing);
		}
	}

	@Override
	public final void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget target,
			final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public final void checkCanTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTargetCheckReceiver<Void> receiver) {
		if (orderId == OrderIds.cancel) {
			receiver.targetOk(null);
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		return true;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {

	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {

	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		final CUnit hero = target.visit(AbilityTargetVisitor.UNIT);
		// a script of the order's events may have taken away what it needs
		if (!caster.isDead() && !caster.isRemovalPending() && !hero.isRemovalPending() && isRevivable(hero)
				&& (getMissing(game, caster, hero) == null)) {
			caster.queueRevivingHero(game, hero);
		}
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
		if (orderId == OrderIds.cancel) {
			caster.cancelLastBuildQueueItem(game);
		}
		return null;
	}

	@Override
	public <T> T visit(final CAbilityVisitor<T> visitor) {
		return visitor.accept(this);
	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit cUnit) {
		cUnit.clearBuildQueueOnDeath(game);
	}

	@Override
	public boolean isPhysical() {
		return false;
	}

	@Override
	public boolean isMagic() {
		return false;
	}

	@Override
	public boolean isUniversal() {
		return false;
	}

	@Override
	public CAbilityCategory getAbilityCategory() {
		return CAbilityCategory.CORE;
	}
}
