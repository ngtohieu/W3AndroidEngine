package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackGroundWalk;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ExternStringMsgTargetCheckReceiver;

public class CAbilityAttack extends AbstractCAbility {

	public CAbilityAttack(final int handleId) {
		super(handleId, War3ID.fromString("Aatk"));
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (unit.getCurrentAttacks().isEmpty()) {
			receiver.disabled();
		}
		else {
			receiver.useOk();
		}
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		if (target == unit) {
			receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_SELF);
			return; // no attacking self ever
		}
		if (orderId == OrderIds.smart) {
			if (target instanceof CUnit) {
				if (game.getPlayer(unit.getPlayerIndex()).hasAlliance(((CUnit) target).getPlayerIndex(),
						CAllianceType.PASSIVE)) {
					receiver.orderIdNotAccepted();
					return;
				}
			}
			else if (target instanceof CDestructable) {
				// fall thru to below
			}
			else {
				receiver.orderIdNotAccepted();
				return;
			}
		}
		// Only the locusts' own ability gives the order to attack once.
		if ((orderId == OrderIds.smart) || (orderId == OrderIds.attack)
				|| (autoOrder && (orderId == OrderIds.attackonce))) {
			if (game.isScriptOrder() && (unit.getMoveBehavior() == null) && (target instanceof CDestructable)
					&& ((CDestructable) target).isInvulnerable() && !((CDestructable) target).isDead()) {
				receiver.targetCheckFailed(CommandStringErrorKeys.THAT_TARGET_IS_INVULNERABLE);
				return;
			}
			boolean canTarget = false;
			CUnitAttack lastUnavailableAttack = null;
			for (final CUnitAttack attack : unit.getCurrentAttacks()) {
				if (target.canBeTargetedBy(game, unit, attack.getTargetsAllowed())) {
					if (game.isScriptOrder() && (orderId == OrderIds.attack) && (unit.getMoveBehavior() == null)
							&& !unit.canReach(target, attack.getRange())) {
						// Measured (1.29): a unit that cannot walk refuses a script attack order on a target out of
						// its range.
						receiver.targetCheckFailed(CommandStringErrorKeys.TARGET_IS_OUTSIDE_RANGE);
						return;
					}
					final CUnit tarU = target.visit(AbilityTargetVisitor.UNIT);
					if (tarU != null) {
						if (tarU.isUnitType(CUnitTypeJass.ETHEREAL) && (attack.getAttackType() != CAttackType.MAGIC)
								&& (attack.getAttackType() != CAttackType.SPELLS)) {
							receiver.targetCheckFailed(
									CommandStringErrorKeys.ETHEREAL_UNITS_CAN_ONLY_BE_HIT_BY_SPELLS_AND_MAGIC_DAMAGE);
						}
						else if (tarU.isUnitType(CUnitTypeJass.MAGIC_IMMUNE)
								&& (attack.getAttackType() == CAttackType.MAGIC)
								&& game.getGameplayConstants().isMagicImmuneResistsDamage()) {
							receiver.targetCheckFailed(CommandStringErrorKeys.THAT_UNIT_IS_IMMUNE_TO_MAGIC);
						}
						else {
							canTarget = true;
						}
					}
					else {
						canTarget = true;
					}
					break;
				}
				else {
					lastUnavailableAttack = attack;
				}
			}
			if (canTarget) {
				receiver.targetOk(target);
			}
			else {
				if ((lastUnavailableAttack != null) && (orderId == OrderIds.attack) && game.isScriptOrder()
						&& (unit.getMoveBehavior() != null) && scriptFollowableMismatch(game, unit, target, lastUnavailableAttack)) {
					// Measured (1.29): a script attack order on a unit or tree no weapon can hit (a Footman on a
					// flyer, a Warden on a tree, a Flying Machine without its bombs on a ground unit or a building) is
					// accepted; the unit follows it.
					receiver.targetOk(target);
				}
				else if ((orderId == OrderIds.attack) && game.isScriptOrder() && (unit.getMoveBehavior() != null)
						&& isUnseenOnly(game, unit, target)) {
					receiver.targetOk(target);
				}
				else if (lastUnavailableAttack != null) {
					// a check known to fail, so it will populate our receiver
					target.canBeTargetedBy(game, unit, lastUnavailableAttack.getTargetsAllowed(), receiver);
				}
				else {
					receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
				}
			}
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	/**
	 * True, with the reason given to the receiver, when the unit has attacks but none of them can hit this enemy.
	 */
	public static boolean isUnhittableEnemy(final CSimulation game, final CUnit unit, final CUnit target,
			final AbilityTargetCheckReceiver<CWidget> receiver) {
		if ((target == unit) || unit.getCurrentAttacks().isEmpty() || game.getPlayer(unit.getPlayerIndex())
				.hasAlliance(target.getPlayerIndex(), CAllianceType.PASSIVE)) {
			return false;
		}
		CUnitAttack lastAttack = null;
		for (final CUnitAttack attack : unit.getCurrentAttacks()) {
			if (target.canBeTargetedBy(game, unit, attack.getTargetsAllowed())) {
				return false;
			}
			lastAttack = attack;
		}
		target.canBeTargetedBy(game, unit, lastAttack.getTargetsAllowed(), receiver);
		return true;
	}

	/**
	 * True when a weapon could hit the unit but for its invisibility. Measured on 1.29: a script attack order on such a
	 * unit is accepted; the unit walks to where the target stood at the order and then drops the order.
	 */
	private static boolean isUnseenOnly(final CSimulation game, final CUnit unit, final CWidget target) {
		if (!(target instanceof CUnit) || (((CUnit) target).getInvisLevels() == 0)) {
			return false;
		}
		for (final CUnitAttack attack : unit.getCurrentAttacks()) {
			if (((CUnit) target).canBeTargetedUnseenBy(game, unit, attack.getTargetsAllowed(),
					new ExternStringMsgTargetCheckReceiver<CWidget>())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * True when a script attack order on this unit or destructable is followed as an attack-move to where the target
	 * stands: no weapon of the unit can hit it (air, ground, building, tree, invulnerable). Measured on 1.29: the order
	 * is accepted, raises a point order (not a target order) and the unit walks there, acquiring enemies on the way;
	 * it does not close in on the target to attack it.
	 */
	public static boolean isFollowedAsPoint(final CSimulation game, final CUnit unit, final CWidget target) {
		if ((target == unit) || !((target instanceof CUnit) || (target instanceof CDestructable))
				|| (unit.getAttackMoveBehavior() == null)) {
			return false;
		}
		if ((target instanceof CDestructable) && ((CDestructable) target).isInvulnerable()
				&& !((CDestructable) target).isDead()) {
			return !unit.getCurrentAttacks().isEmpty();
		}
		CUnitAttack lastAttack = null;
		for (final CUnitAttack attack : unit.getCurrentAttacks()) {
			if (target.canBeTargetedBy(game, unit, attack.getTargetsAllowed())) {
				return false;
			}
			lastAttack = attack;
		}
		return (lastAttack != null) && scriptFollowableMismatch(game, unit, target, lastAttack);
	}

	private static boolean scriptFollowableMismatch(final CSimulation game, final CUnit unit, final CWidget target,
			final CUnitAttack attack) {
		final ExternStringMsgTargetCheckReceiver<CWidget> check = new ExternStringMsgTargetCheckReceiver<>();
		target.canBeTargetedBy(game, unit, attack.getTargetsAllowed(), check);
		final String key = check.getExternStringKey();
		return CommandStringErrorKeys.UNABLE_TO_TARGET_AIR_UNITS.equals(key)
				|| CommandStringErrorKeys.UNABLE_TO_TARGET_GROUND_UNITS.equals(key)
				|| CommandStringErrorKeys.UNABLE_TO_TARGET_BUILDINGS.equals(key)
				|| CommandStringErrorKeys.UNABLE_TO_TARGET_TREES.equals(key)
				|| CommandStringErrorKeys.THAT_TARGET_IS_INVULNERABLE.equals(key);
	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		return true;
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget target,
			final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		switch (orderId) {
		case OrderIds.attack:
			receiver.targetOk(target);
			break;
		case OrderIds.attackground:
			// Scripts can attack-ground with any attacker; one that cannot hit the ground just walks there.
			receiver.targetOk(target);
			break;
		default:
			receiver.orderIdNotAccepted();
			break;
		}
	}

	@Override
	public void checkCanTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTargetCheckReceiver<Void> receiver) {
		receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		// A change of form puts the attack ability back while the unit may be on an attack order: that order still
		// holds the behaviors it was started with, so a unit that has them keeps them.
		if (unit.getAttackBehavior() == null) {
			unit.setAttackBehavior(new CBehaviorAttack(unit));
		}
		if (!unit.isMovementDisabled() && (unit.getAttackMoveBehavior() == null)) {
			unit.setAttackMoveBehavior(new CBehaviorAttackMove(unit));
		}
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
	}

	@Override
	public void onRemoveDisabled(final CSimulation game, final CUnit unit) {
		// Removed for good (a script removing 'Aatk'): the unit no longer attacks, acquires or attack-moves.
		unit.releaseBehaviors(game, unit.getAttackBehavior(), unit.getAttackMoveBehavior());
		unit.setAttackBehavior(null);
		unit.setAttackMoveBehavior(null);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		CBehavior behavior = null;
		for (final CUnitAttack attack : caster.getCurrentAttacks()) {
			if (target.canBeTargetedBy(game, caster, attack.getTargetsAllowed())) {
				if (caster.getAttackBehavior().continuesSwing(attack, target)) {
					caster.getAttackBehavior().continueSwing();
					behavior = caster.getAttackBehavior();
					break;
				}
				behavior = caster.getAttackBehavior().reset(game,
						orderId == OrderIds.attackonce ? orderId : OrderIds.attack, attack, target, false,
						CBehaviorAttackListener.DO_NOTHING);
				behavior = caster.getAttackBehavior().delayFirstSwing(game, behavior);
				break;
			}
		}
		if (behavior == null) {
			if (caster.getMoveBehavior() == null) {
				// a building cannot walk to what it cannot attack
				return caster.pollNextOrderBehavior(game);
			}
			if (isUnseenOnly(game, caster, target)) {
				behavior = caster.getMoveBehavior().reset(OrderIds.attack,
						new AbilityPointTarget(target.getX(), target.getY()));
			}
			else {
				behavior = caster.getMoveBehavior().reset(OrderIds.attack, target);
			}
		}
		return behavior;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		switch (orderId) {
		case OrderIds.attack:
			if (caster.getAttackMoveBehavior() == null) {
				return caster.pollNextOrderBehavior(game);
			}
			caster.setDefaultBehavior(caster.getAttackMoveBehavior());
			return caster.getAttackMoveBehavior().reset(game, CAbilityMove.insideMap(game, point));
		case OrderIds.attackground:
			CBehavior behavior = null;
			for (final CUnitAttack attack : caster.getCurrentAttacks()) {
				if (attack.getWeaponType().isAttackGroundSupported()) {
					behavior = caster.getAttackBehavior().reset(game, OrderIds.attackground, attack, point, false,
							CBehaviorAttackListener.DO_NOTHING);
					behavior = caster.getAttackBehavior().delayFirstSwing(game, behavior);
					break;
				}
			}
			if ((behavior == null) && (caster.getMoveBehavior() == null)) {
				return caster.pollNextOrderBehavior(game);
			}
			if (behavior == null) {
				final CUnitAttack walkAttack = caster.getCurrentAttacks().isEmpty() ? null
						: caster.getCurrentAttacks().get(0);
				if (walkAttack != null) {
					behavior = caster.getMoveBehavior().reset(point,
							new CBehaviorAttackGroundWalk(caster, point, walkAttack.getRange()), false);
				}
				else {
					behavior = caster.getMoveBehavior().reset(OrderIds.attackground, point);
				}
			}
			return behavior;
		default:
			return caster.pollNextOrderBehavior(game);
		}
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		return caster.pollNextOrderBehavior(game);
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
	}

	@Override
	public boolean isPhysical() {
		return true;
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
		return CAbilityCategory.ATTACK;
	}

}
