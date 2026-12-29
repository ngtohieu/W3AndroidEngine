package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.GenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.CAbilitySpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetWidgetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActiveAutoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.CAbilityAbilityBuilderActivePointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;

/**
 * An ability of any kind that a unit casts without an order: at once, for no mana and with no cooldown of its own, and
 * whatever the unit does goes on. It asks for no range, as its target is what the unit has to do with already. The unit does not have the ability; its spell events, its damage and its kills are the
 * unit's. A spell that channels runs its channel beside the unit's order.
 */
public final class COrderlessCast {
	/** A spell on a point that is cast on the caster itself goes this far ahead, which gives a wave its direction. */
	private static final float POINT_AHEAD = 1;

	private final CAbility ability;
	/** Of the channel that runs. */
	private AbilityTarget target;
	private boolean channeling;

	public COrderlessCast(final CSimulation game, final CUnit caster, final War3ID abilityId) {
		this.ability = game.getAbilityData().createAbility(abilityId, game.getHandleIdAllocator().createId());
		if (!(this.ability instanceof COrderlessEffect)) {
			this.ability.onAddDisabled(game, caster);
			this.ability.onAdd(game, caster);
		}
	}

	/** The unit is not to cast it any more. */
	public void remove(final CSimulation game, final CUnit caster) {
		stop(game, caster);
		if (!(this.ability instanceof COrderlessEffect)) {
			this.ability.onRemove(game, caster);
			this.ability.onRemoveDisabled(game, caster);
		}
	}

	public boolean isOf(final War3ID abilityId) {
		return this.ability.getAlias().equals(abilityId);
	}

	/**
	 * Whether the unit may cast it on this target, and does: on the target itself, at its place, or without a target, as
	 * the ability asks. Its own list of targets decides. A spell that still channels is not cast anew.
	 */
	public boolean cast(final CSimulation game, final CUnit caster, final AbilityTarget wanted) {
		if (this.channeling || caster.isDead() || caster.isRemovedFromGame()) {
			return false;
		}
		if (this.ability instanceof COrderlessEffect) {
			perform(game, caster, null, wanted);
			return true;
		}
		if (!(this.ability instanceof AbilityBuilderActiveAbility) && !(this.ability instanceof CAbilitySpellBase)) {
			return false;
		}
		final int orderId = ((GenericSingleIconActiveAbility) this.ability).getBaseOrderId();
		final int player = caster.getPlayerIndex();
		final CWidget widget = (wanted == null) ? null : wanted.visit(AbilityTargetWidgetVisitor.INSTANCE);
		if (widget != null) {
			final BooleanAbilityTargetCheckReceiver<CWidget> receiver = new BooleanAbilityTargetCheckReceiver<>();
			this.ability.checkCanTarget(game, caster, player, orderId, false, widget, receiver);
			if (receiver.isTargetable()) {
				// A ground spell takes a unit too, and goes to where it stands.
				return castOn(game, caster, this.ability instanceof CAbilityAbilityBuilderActivePointTarget
						? new AbilityPointTarget(widget.getX(), widget.getY())
						: widget);
			}
		}
		final AbilityPointTarget point = pointOf(caster, wanted);
		final BooleanAbilityTargetCheckReceiver<AbilityPointTarget> pointReceiver = new BooleanAbilityTargetCheckReceiver<>();
		this.ability.checkCanTarget(game, caster, player, orderId, false, point, pointReceiver);
		if (pointReceiver.isTargetable()) {
			return castOn(game, caster, point);
		}
		final BooleanAbilityTargetCheckReceiver<Void> noTargetReceiver = new BooleanAbilityTargetCheckReceiver<>();
		this.ability.checkCanTargetNoTarget(game, caster, player, orderId, false, noTargetReceiver);
		return noTargetReceiver.isTargetable() && castOn(game, caster, null);
	}

	private static AbilityPointTarget pointOf(final CUnit caster, final AbilityTarget wanted) {
		if ((wanted != null) && (wanted != caster)) {
			return new AbilityPointTarget(wanted.getX(), wanted.getY());
		}
		final double facing = StrictMath.toRadians(caster.getFacing());
		return new AbilityPointTarget(caster.getX() + ((float) StrictMath.cos(facing) * POINT_AHEAD),
				caster.getY() + ((float) StrictMath.sin(facing) * POINT_AHEAD));
	}

	private boolean castOn(final CSimulation game, final CUnit caster, final AbilityTarget on) {
		if (this.ability instanceof CAbilitySpellBase) {
			if (!((CAbilitySpellBase) this.ability).canBeginCast(game, caster, on)) {
				return false;
			}
		}
		else if (this.ability instanceof CAbilityAbilityBuilderActiveAutoTarget) {
			final CAbilityAbilityBuilderActiveAutoTarget seeking = (CAbilityAbilityBuilderActiveAutoTarget) this.ability;
			final boolean found = seeking.autoTarget(game, caster) != null;
			seeking.cleanupInputs();
			if (!found) {
				return false;
			}
		}
		perform(game, caster, on, on);
		return true;
	}

	private void perform(final CSimulation game, final CUnit caster, final AbilityTarget on,
			final AbilityTarget wanted) {
		final boolean inside = game.setInOrderlessCast(true);
		// The unit may be in the middle of a cast of its own, whose events are still to come.
		final CAbility finishedSpell = caster.finishedSpell;
		final int castOrderId = caster.getCastOrderId();
		try {
			final AbilityBuilderActiveAbility built = (this.ability instanceof AbilityBuilderActiveAbility)
					? (AbilityBuilderActiveAbility) this.ability
					: null;
			if (built != null) {
				built.internalBegin(game, caster, caster.getPlayerIndex(), built.getBaseOrderId(), false, on);
				built.getLocalStore().put(ABLocalStoreKeys.CHANNELING, false);
			}
			fire(game, caster, JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL, on);
			if (built != null) {
				built.runBeginCastingActions(game, caster, built.getBaseOrderId());
			}
			fire(game, caster, JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, on);
			fire(game, caster, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, on);
			if (!caster.isDead() && !caster.isRemovedFromGame()) {
				if (built != null) {
					CBehaviorAbilityBuilderBase.showCastTimeTargetArt(game, built, on);
					built.runEndCastingActions(game, caster, built.getBaseOrderId());
				}
				else if (this.ability instanceof COrderlessEffect) {
					((COrderlessEffect) this.ability).doOrderlessEffect(game, caster, wanted);
				}
				else {
					this.channeling = ((CAbilitySpellBase) this.ability).doEffect(game, caster, on);
				}
			}
			if (built != null) {
				this.channeling = (boolean) built.getLocalStore().get(ABLocalStoreKeys.CHANNELING);
			}
			if (this.channeling) {
				this.target = on;
				game.unitLoopSoundEffectEvent(caster, this.ability.getAlias());
				tick(game, caster);
			}
			else {
				game.unitSoundEffectEvent(caster, this.ability.getAlias());
				if (built != null) {
					built.cleanupInputs();
				}
				fire(game, caster, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, on);
				fire(game, caster, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, on);
			}
		}
		finally {
			caster.finishedSpell = finishedSpell;
			caster.setCastOrderId(castOrderId);
			game.setInOrderlessCast(inside);
		}
	}

	private void fire(final CSimulation game, final CUnit caster, final JassGameEventsWar3 event,
			final AbilityTarget on) {
		if (!(this.ability instanceof CAbilitySpellBase) || ((CAbilitySpellBase) this.ability).firesSpellEvents()) {
			caster.fireSpellEvents(game, event, this.ability, on);
		}
	}

	/** A step of the channel, if one runs. */
	public void tick(final CSimulation game, final CUnit caster) {
		if (!this.channeling) {
			return;
		}
		final boolean inside = game.setInOrderlessCast(true);
		try {
			if (this.ability instanceof CAbilitySpellBase) {
				final CAbilitySpellBase spell = (CAbilitySpellBase) this.ability;
				if (spell.isChannelBroken(caster, this.target)) {
					endChannel(game, caster, true);
				}
				else if (!spell.doChannelTick(game, caster, this.target)) {
					endChannel(game, caster, false);
				}
			}
			else {
				final AbilityBuilderActiveAbility built = (AbilityBuilderActiveAbility) this.ability;
				final CUnit unit = (this.target == null) ? null : this.target.visit(AbilityTargetVisitor.UNIT);
				if ((unit != null) && unit.isRemovedFromGame()) {
					endChannel(game, caster, false);
					return;
				}
				built.runChannelTickActions(game, caster, built.getBaseOrderId());
				if (!(boolean) built.getLocalStore().get(ABLocalStoreKeys.CHANNELING)) {
					endChannel(game, caster, false);
				}
			}
		}
		finally {
			game.setInOrderlessCast(inside);
		}
	}

	/** Breaks the channel off, if one runs. */
	public void stop(final CSimulation game, final CUnit caster) {
		if (!this.channeling) {
			return;
		}
		final boolean inside = game.setInOrderlessCast(true);
		try {
			endChannel(game, caster, true);
		}
		finally {
			game.setInOrderlessCast(inside);
		}
	}

	private void endChannel(final CSimulation game, final CUnit caster, final boolean interrupted) {
		if (!this.channeling) {
			// Ended already by what its last tick did.
			return;
		}
		this.channeling = false;
		final AbilityTarget on = this.target;
		this.target = null;
		game.unitStopSoundEffectEvent(caster, this.ability.getAlias());
		if (this.ability instanceof CAbilitySpellBase) {
			((CAbilitySpellBase) this.ability).doChannelEnd(game, caster, on, interrupted);
		}
		else {
			final AbilityBuilderActiveAbility built = (AbilityBuilderActiveAbility) this.ability;
			built.getLocalStore().put(ABLocalStoreKeys.CHANNELING, false);
			built.getLocalStore().put(ABLocalStoreKeys.INTERRUPTED, interrupted);
			built.runEndChannelActions(game, caster, built.getBaseOrderId());
			built.cleanupInputs();
		}
		final CAbility finishedSpell = caster.finishedSpell;
		final int castOrderId = caster.getCastOrderId();
		if (!interrupted) {
			fire(game, caster, JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, on);
		}
		fire(game, caster, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, on);
		caster.finishedSpell = finishedSpell;
		caster.setCastOrderId(castOrderId);
	}
}
