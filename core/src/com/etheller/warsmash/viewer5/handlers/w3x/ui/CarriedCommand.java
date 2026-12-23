package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.util.List;
import java.util.function.Predicate;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityView;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;

/**
 * A command that waits for its target belongs to the interface: when the selection changes it waits on for a unit of
 * the new active subgroup that can give the same order.
 */
final class CarriedCommand {
	/** The place of the unit among the ones asked. */
	final int unitIndex;
	final CAbility ability;

	private CarriedCommand(final int unitIndex, final CAbility ability) {
		this.unitIndex = unitIndex;
		this.ability = ability;
	}

	/**
	 * With the simulation held.
	 *
	 * @param subgroup the units of the new active subgroup in their order
	 * @param giver    the unit the command was waiting for; as long as it is among them, it is asked first
	 * @param mayOrder whether the player gives orders to a unit; the abilities do not ask that themselves
	 * @return null when none of them can give the order, which closes the command
	 */
	static CarriedCommand find(final CSimulation game, final List<CUnit> subgroup, final CUnit giver,
			final CAbilityView command, final int orderId, final int playerIndex, final Predicate<CUnit> mayOrder) {
		final int giverIndex = subgroup.indexOf(giver);
		if ((giverIndex >= 0) && mayOrder.test(giver)) {
			final CAbility ability = ability(game, giver, true, command, orderId, playerIndex);
			if (ability != null) {
				return new CarriedCommand(giverIndex, ability);
			}
		}
		for (int i = 0; i < subgroup.size(); i++) {
			if ((i != giverIndex) && mayOrder.test(subgroup.get(i))) {
				final CAbility ability = ability(game, subgroup.get(i), false, command, orderId, playerIndex);
				if (ability != null) {
					return new CarriedCommand(i, ability);
				}
			}
		}
		return null;
	}

	private static CAbility ability(final CSimulation game, final CUnit unit, final boolean giver,
			final CAbilityView command, final int orderId, final int playerIndex) {
		if (!giver && (command instanceof CAbilityInventory)) {
			// The order names a slot of the giver's own bag.
			return null;
		}
		for (final CAbility ability : unit.getAbilities()) {
			if (giver ? ability != command : !isSame(ability, command)) {
				continue;
			}
			final BooleanAbilityActivationReceiver receiver = new BooleanAbilityActivationReceiver();
			ability.checkCanUse(game, unit, playerIndex, orderId, false, receiver);
			if (receiver.isOk()) {
				return ability;
			}
		}
		return null;
	}

	private static boolean isSame(final CAbilityView ability, final CAbilityView command) {
		return (ability.getClass() == command.getClass()) && (ability.getAlias() == null ? command.getAlias() == null
				: ability.getAlias().equals(command.getAlias()));
	}
}
