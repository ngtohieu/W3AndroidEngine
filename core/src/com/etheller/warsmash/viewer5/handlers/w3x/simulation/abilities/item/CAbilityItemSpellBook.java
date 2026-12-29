package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CReleaseCheats;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.AbstractCAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.menu.CAbilityMenu;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/**
 * Spell Book: while the unit carries it (or has the ability), the spells of the list (Data A) are on a menu button
 * of the unit's command card. The book holds as many of them as Data C to D say, picked at random when it is
 * added.
 */
public class CAbilityItemSpellBook extends AbstractCAbilityItemInstantUse implements CAbilityMenu {
	private final List<War3ID> spellList = new ArrayList<>();
	private int minimumSpells;
	private int maximumSpells;
	private final List<CAbility> spells = new ArrayList<>();

	public CAbilityItemSpellBook(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		this.spellList.clear();
		this.spellList.addAll(CUnitData.parseIDList(worldEditorAbility.getFieldAsList(AbilityFields.DATA_A + level)));
		this.minimumSpells = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_C + level, 0);
		this.maximumSpells = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_D + level, 0);
	}

	/** Whether an item in an inventory slot carries the book (it has no button on the card), not the unit itself. */
	public boolean isOfItem() {
		return getItem() != null;
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.itemspellbook;
	}

	// Measured on 1.29: a script's order to the book a unit has of its own is accepted and does nothing (no current order).
	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		if ((orderId == getBaseOrderId()) && !isCarriedUse()) {
			return false;
		}
		return super.checkBeforeQueue(game, caster, playerIndex, orderId, autoOrder, target);
	}

	// Measured on 1.29: a script's order to use the book is refused while the unit has not the mana for the cheapest spell in it.
	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		int cheapest = Integer.MAX_VALUE;
		for (final CAbility spell : this.spells) {
			if (spell instanceof CAbilitySpellBase) {
				cheapest = Math.min(cheapest, ((CAbilitySpellBase) spell).getManaCost());
			}
		}
		if (isCarriedUse() && (cheapest != Integer.MAX_VALUE) && (unit.getMana() < CReleaseCheats.manaCost(game, unit, cheapest))) {
			receiver.activationCheckFailed(CommandStringErrorKeys.NOT_ENOUGH_MANA);
			return;
		}
		super.innerCheckCanUse(game, unit, playerIndex, orderId, receiver);
	}

	// Measured on 1.29: a book disabled for its player (SetPlayerAbilityAvailable) is hidden, but its spells stay on the
	// unit and work, so they belong to the book being on the unit, not to it being enabled.
	@Override
	public void onAddDisabled(final CSimulation game, final CUnit unit) {
		final List<War3ID> pool = new ArrayList<>(this.spellList);
		final long counts = (long) this.maximumSpells - this.minimumSpells + 1;
		final int spellCount = Math.min(pool.size(), this.minimumSpells
				+ (counts > 1 ? game.getSeededRandom().nextInt((int) Math.min(Integer.MAX_VALUE, counts)) : 0));
		while ((this.spells.size() < spellCount) && !pool.isEmpty()) {
			final War3ID spellId = pool.remove(game.getSeededRandom().nextInt(pool.size()));
			final CAbilityType<?> abilityType = game.getAbilityData().getAbilityType(spellId);
			if (abilityType == null) {
				continue;
			}
			final CAbility spell = abilityType.createAbility(game.getHandleIdAllocator().createId());
			if (spell instanceof AbstractCAbility) {
				((AbstractCAbility) spell).setContainerMenuOrderId(getBaseOrderId());
			}
			this.spells.add(spell);
			unit.add(game, spell);
		}
	}

	@Override
	public void onRemoveDisabled(final CSimulation game, final CUnit unit) {
		for (final CAbility spell : this.spells) {
			unit.remove(game, spell);
		}
		this.spells.clear();
	}
}
