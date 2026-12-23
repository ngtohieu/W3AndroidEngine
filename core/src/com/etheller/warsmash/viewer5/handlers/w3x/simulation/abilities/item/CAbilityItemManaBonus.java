package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.impl.AbilityFields;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

public class CAbilityItemManaBonus extends CAbilitySpellBase {
	private int manaBonus;
	/** The unit that has the bonus now, null while the ability is off. */
	private CUnit owner;

	public CAbilityItemManaBonus(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		final int newBonus = worldEditorAbility.getFieldAsInteger(AbilityFields.DATA_A + level, 0);
		if (this.owner != null) {
			addMaximumMana(this.owner, newBonus - this.manaBonus);
		}
		this.manaBonus = newBonus;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		addMaximumMana(unit, this.manaBonus);
		this.owner = unit;
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		addMaximumMana(unit, -this.manaBonus);
		this.owner = null;
	}

	/** The mana keeps its share of the maximum; a unit that had no maximum starts without mana. */
	private static void addMaximumMana(final CUnit unit, final int bonus) {
		final float mana = unit.getMana();
		final int maximumMana = unit.getMaximumMana();
		unit.setMaximumMana(unit.getBaseMaximumMana() + bonus);
		unit.setMana(maximumMana > 0 ? (mana / maximumMana) * unit.getMaximumMana() : 0);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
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
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected void innerCheckCanTargetNoTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityTargetCheckReceiver<Void> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		receiver.notAnActiveAbility();
	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit cUnit) {
	}

	/** Like the other bonuses of items it stays through a stun, a silence and a hex. */
	@Override
	public CAbilityCategory getAbilityCategory() {
		return CAbilityCategory.PASSIVE;
	}

	@Override
	public int getBaseOrderId() {
		return 0;
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit unit, final AbilityTarget target) {
		return false;
	}

	public int getManaBonus() {
		return this.manaBonus;
	}

	public void setManaBonus(final int manaBonus) {
		this.manaBonus = manaBonus;
	}

}
