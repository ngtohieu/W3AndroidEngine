package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.channel;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityUnitOrPointTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

import java.util.EnumSet;

/** Channel that targets a unit or a point. */
public class CAbilityChannelUnitOrPointTarget extends CAbilityUnitOrPointTargetSpellBase implements ChannelAbility {
	private final ChannelSpell spell = new ChannelSpell();

	@Override
	public ChannelSpell getChannelSpell() {
		return this.spell;
	}

	public CAbilityChannelUnitOrPointTarget(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	// Measured on 1.29: a Channel ability's cast ends at its effect (or when its follow through ends), without the
	// backswing of the caster.
	@Override
	public boolean hasCastBackswing() {
		return false;
	}

	// Measured on 1.29: a unit order to a unit-or-point Channel ability is taken whatever the ability's Targets Allowed
	// name (allies only, enemies only, structures only), and the cast goes on with that target.
	@Override
	public EnumSet<CTargetType> getTargetsAllowed() {
		return EnumSet.noneOf(CTargetType.class);
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		if (game.isChannelPointOrderRefused(this.spell.getBaseOrderId())) {
			receiver.orderIdNotAccepted();
			return;
		}
		super.innerCheckCanTarget(game, unit, orderId, target, receiver);
	}

	@Override
	public int getBaseOrderId() {
		return this.spell.getBaseOrderId();
	}

	@Override
	protected void populateSpellKind(final GameObject worldEditorAbility, final int level) {
		final boolean wasVisible = this.spell.isVisible();
		this.spell.populate(worldEditorAbility, level);
		if (this.spell.isVisible() != wasVisible) {
			setIconShowing(!wasVisible);
		}
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
		if (!this.spell.isVisible()) {
			setIconShowing(false);
		}
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		this.spell.showCastArt(simulation, caster, this, target);
		return this.spell.begin(simulation, caster, this);
	}

	@Override
	public boolean doChannelTick(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		return this.spell.tick(simulation, caster, getAlias());
	}

	@Override
	public void doChannelEnd(final CSimulation game, final CUnit unit, final AbilityTarget target,
			final boolean interrupted) {
		this.spell.end(game, unit, this);
	}

	@Override
	public boolean isUniqueCast() {
		return this.spell.isUniqueCast();
	}

	@Override
	public boolean isPhysical() {
		return this.spell.isPhysical();
	}

	@Override
	public boolean isUniversal() {
		return this.spell.isUniversal();
	}

	@Override
	public boolean isMagic() {
		return !this.spell.isPhysical();
	}
}
