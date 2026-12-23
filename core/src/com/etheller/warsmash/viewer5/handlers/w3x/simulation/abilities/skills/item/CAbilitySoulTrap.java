package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.item;

import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilityTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementEffectPriority;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementResult;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDeathReplacementStacking;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CUnitVisionFogModifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

/**
 * Soul Gem (Soul Trap): traps the soul of an enemy hero in the gem. Measured on 1.29: the hero is hidden at once,
 * still alive, unpaused and at full life, and the gem is used up; when the holder dies, the hero is shown again where
 * the holder fell. While the hero is trapped the holder is revealed to the hero's owner: that player sees around the
 * holder as far as the holder sees (also in the fog and where the hidden hero would not see).
 */
public class CAbilitySoulTrap extends CAbilityTargetSpellBase {

	public CAbilitySoulTrap(final int handleId, final War3ID alias) {
		super(handleId, alias);
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.itemsoultrap;
	}

	@Override
	public void populateData(final GameObject worldEditorAbility, final int level) {
	}

	@Override
	public boolean doEffect(final CSimulation simulation, final CUnit caster, final AbilityTarget target) {
		final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
		if (targetUnit == null) {
			return false;
		}
		simulation.createTemporarySpellEffectOnUnit(targetUnit, getAlias(), CEffectType.TARGET);
		targetUnit.setHidden(true);
		final CPlayer revealedTo = simulation.getPlayer(targetUnit.getPlayerIndex());
		final CUnitVisionFogModifier reveal = new HolderReveal(caster, targetUnit);
		revealedTo.addFogModifer(simulation, reveal, false);
		caster.addDeathReplacementEffect(CUnitDeathReplacementEffectPriority.GENERALONDEATHACTIONS,
				new SoulRelease(targetUnit, revealedTo, reveal));
		return false;
	}

	/** Ends as well when the holder or the hero is taken out of the game, which is no death of the holder. */
	private static final class HolderReveal extends CUnitVisionFogModifier {
		private final CUnit holder;
		private final CUnit trapped;

		private HolderReveal(final CUnit holder, final CUnit trapped) {
			super(holder, false);
			this.holder = holder;
			this.trapped = trapped;
		}

		@Override
		public void update(final CSimulation game, final CPlayer player, final PathingGrid pathingGrid,
				final CPlayerFogOfWar fogOfWar) {
			if (this.holder.isRemovedFromGame() || this.trapped.isRemovedFromGame()) {
				player.removeFogModifer(game, this);
				return;
			}
			super.update(game, player, pathingGrid, fogOfWar);
		}
	}

	/** The trapped unit changed hands: its new owner sees what its holder sees, the old one no longer does. */
	public static void moveSightToOwner(final CSimulation simulation, final CUnitDeathReplacementEffect effect,
			final CUnit trapped) {
		if ((effect instanceof SoulRelease) && (((SoulRelease) effect).trapped == trapped)) {
			final SoulRelease soul = (SoulRelease) effect;
			soul.revealedTo.removeFogModifer(simulation, soul.reveal);
			soul.revealedTo = simulation.getPlayer(trapped.getPlayerIndex());
			soul.revealedTo.addFogModifer(simulation, soul.reveal, false);
		}
	}

	private static final class SoulRelease implements CUnitDeathReplacementEffect {
		private final CUnit trapped;
		private CPlayer revealedTo;
		private final CUnitVisionFogModifier reveal;

		private SoulRelease(final CUnit trapped, final CPlayer revealedTo, final CUnitVisionFogModifier reveal) {
			this.trapped = trapped;
			this.revealedTo = revealedTo;
			this.reveal = reveal;
		}

		@Override
		public CUnitDeathReplacementStacking onDeath(final CSimulation simulation, final CUnit holder,
				final CUnit killer, final CUnitDeathReplacementResult result) {
			holder.removeDeathReplacementEffect(CUnitDeathReplacementEffectPriority.GENERALONDEATHACTIONS, this);
			this.revealedTo.removeFogModifer(simulation, this.reveal);
			if (!this.trapped.isDead() && this.trapped.isHidden()) {
				this.trapped.setPointAndCheckUnstuck(holder.getX(), holder.getY(), simulation);
				this.trapped.setHidden(false);
			}
			return new CUnitDeathReplacementStacking();
		}
	}
}
