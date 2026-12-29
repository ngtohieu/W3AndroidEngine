package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractGenericSingleIconNoSmartActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.eattree.CAbilityEatTree;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorAttackMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.root.CBehaviorRoot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.root.CBehaviorUproot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;

public class CAbilityRoot extends AbstractGenericSingleIconNoSmartActiveAbility {
	private boolean rooted;

	private int rootedWeaponsAttackBits;
	private int uprootedWeaponsAttackBits;
	private boolean rootedTurning;
	private CDefenseType uprootedDefenseType;
	private float duration;
	private float offDuration;

	private final List<CAbility> rootedAbilities = new ArrayList<>();
	private final List<CAbility> uprootedAbilities = new ArrayList<>();

	private CBehaviorRoot behaviorRoot;
	private CBehaviorUproot behaviorUproot;
	private CBehaviorMove moveBehavior;
	private CBehaviorAttackMove attackMoveBehavior;

	private List<CUnitAttack> rootedAttacks;

	private List<CUnitAttack> uprootedAttacks;

	public CAbilityRoot(final int handleId, final War3ID code, final War3ID alias, final int rootedWeaponsAttackBits,
			final int uprootedWeaponsAttackBits, final boolean rootedTurning, final CDefenseType uprootedDefenseType,
			final float duration, final float offDuration) {
		super(handleId, code, alias);
		this.rootedWeaponsAttackBits = rootedWeaponsAttackBits;
		this.uprootedWeaponsAttackBits = uprootedWeaponsAttackBits;
		this.rootedTurning = rootedTurning;
		this.uprootedDefenseType = uprootedDefenseType;
		this.duration = duration;
		this.offDuration = offDuration;
	}

	@Override
	public int getBaseOrderId() {
		return this.rooted ? OrderIds.unroot : OrderIds.root;
	}

	@Override
	public boolean isToggleOn() {
		return this.rooted;
	}

	/** What the unit has in each form. A buff belongs to neither: it runs out while the unit changes and after. */
	private void sortAbilitiesAndAttacks(final CUnit unit) {
		this.uprootedAbilities.clear();
		this.rootedAbilities.clear();
		for (final CAbility ability : unit.getAbilities()) {
			if ((ability instanceof CAbilityMove) || (ability instanceof CAbilityEatTree)) {
				this.uprootedAbilities.add(ability);
			}
			else if (!(ability instanceof CAbilityAttack) && !(ability instanceof CAbilityRoot)
					&& !(ability instanceof CAbilityHero)
					&& (ability.getAbilityCategory() != CAbilityCategory.BUFF)) {
				this.rootedAbilities.add(ability);
			}
		}
		this.rootedAttacks = CUnitData.getEnabledAttacks(unit.getUnitSpecificAttacks(), this.rootedWeaponsAttackBits);
		this.uprootedAttacks = CUnitData.getEnabledAttacks(unit.getUnitSpecificAttacks(),
				this.uprootedWeaponsAttackBits);
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		if (this.behaviorRoot != null) {
			// Switched on again, after an upgrade was cancelled or a script forbade it for a while: the unit has the form
			// it had, and the abilities of the other one are not on it.
			return;
		}
		sortAbilitiesAndAttacks(unit);

		this.behaviorRoot = new CBehaviorRoot(unit, this);
		this.behaviorUproot = new CBehaviorUproot(unit, this);
		this.moveBehavior = unit.getMoveBehavior();
		unit.setMoveBehavior(null);
		this.attackMoveBehavior = unit.getAttackMoveBehavior();
		unit.setAttackMoveBehavior(null);
		this.rooted = true;
		for (final CAbility ability : this.uprootedAbilities) {
			unit.remove(game, ability);
		}
		unit.setFacing(game.getGameplayConstants().getRootAngle());
		unit.setUnitSpecificCurrentAttacks(this.rootedAttacks);
		if (unit.getUnitAnimationListener().addSecondaryTag(SecondaryTag.ALTERNATE)) {
			unit.getUnitAnimationListener().forceResetCurrentAnimation();
		}
	}

	@Override
	public void onSetUnitType(final CSimulation game, final CUnit unit) {
		sortAbilitiesAndAttacks(unit);
		this.moveBehavior = unit.getMoveBehavior();
		this.attackMoveBehavior = unit.getAttackMoveBehavior();

		if (this.rooted) {
			for (final CAbility ability : this.uprootedAbilities) {
				unit.remove(game, ability);
			}
			unit.setMoveBehavior(null);
			unit.setAttackMoveBehavior(null);
			unit.setFacing(game.getGameplayConstants().getRootAngle());
			unit.setUnitSpecificCurrentAttacks(this.rootedAttacks);
			if (unit.getUnitAnimationListener().addSecondaryTag(SecondaryTag.ALTERNATE)) {
				unit.getUnitAnimationListener().forceResetCurrentAnimation();
			}
		}
		else {
			for (final CAbility ability : this.rootedAbilities) {
				unit.remove(game, ability);
			}
			unit.setMoveBehavior(this.moveBehavior);
			unit.setAttackMoveBehavior(this.attackMoveBehavior);
			unit.setUnitSpecificCurrentAttacks(this.uprootedAttacks);
			unit.setDefenseType(this.uprootedDefenseType);
			// the new type is a building
			game.getWorldCollision().removeUnit(unit);
			unit.setStructure(false);
			game.getWorldCollision().addUnit(unit);
		}

	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		// TODO reset unit settings here
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		return entangleWhileUprooted(orderId).beginRootByMine(game, caster, this, orderId, target);
	}

	/**
	 * Measured on 1.29: a tree that walks takes the order for a gold mine as a rooted one does, though it has the ability
	 * for it only when it is rooted. Null for any other order.
	 */
	private CAbilityEntangleGoldMine entangleWhileUprooted(final int orderId) {
		if (this.rooted || ((orderId != OrderIds.entangle) && (orderId != OrderIds.entangleinstant))) {
			return null;
		}
		for (final CAbility ability : this.rootedAbilities) {
			if ((ability instanceof CAbilityEntangleGoldMine) && !ability.isSwitchedOff()) {
				return (CAbilityEntangleGoldMine) ability;
			}
		}
		return null;
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		final CAbilityEntangleGoldMine entangle = entangleWhileUprooted(orderId);
		if (entangle != null) {
			entangle.checkCanTarget(game, unit, playerIndex, orderId, autoOrder, target, receiver);
		}
		else {
			super.checkCanTarget(game, unit, playerIndex, orderId, autoOrder, target, receiver);
		}
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget point) {
		if (!this.rooted && (orderId == OrderIds.root)) {
			return this.behaviorRoot.reset(game, point);
		}
		return caster.pollNextOrderBehavior(game);
	}

	/** Whether the unit can leave its place now. */
	boolean canUproot(final CUnit unit) {
		return this.rooted && !isDisabled() && !unit.isBuildQueueActive();
	}

	/** The unit tears itself out if it is rooted, takes root at the place and takes the mine from there, all in one order. */
	CBehavior beginRootByMine(final CSimulation game, final AbilityPointTarget place, final CUnit mine,
			final CAbilityEntangleGoldMine entangle) {
		return this.rooted ? this.behaviorUproot.reset(this.behaviorRoot, place, mine, entangle)
				: this.behaviorRoot.reset(game, place, mine, entangle);
	}

	@Override
	public CBehavior beginNoTarget(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder) {
		if (this.rooted && (orderId == OrderIds.unroot)) {
			return this.behaviorUproot.reset();
		}
		return caster.pollNextOrderBehavior(game);
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		if (!this.rooted && (orderId == OrderIds.root)) {
			receiver.targetOk(target);
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	@Override
	protected void innerCheckCanTargetNoTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityTargetCheckReceiver<Void> receiver) {
		if (this.rooted && (orderId == OrderIds.unroot)) {
			receiver.targetOk(null);
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		final CAbilityEntangleGoldMine entangle = entangleWhileUprooted(orderId);
		if (entangle != null) {
			entangle.checkCanUse(game, unit, playerIndex, orderId, false, receiver);
		}
		else if (unit.isBuildQueueActive()) {
			receiver.disabled();
		}
		else {
			receiver.useOk();
		}
	}

	public void setRooted(final boolean rooted, final CUnit unit, final CSimulation game) {
		final boolean rooting = !this.rooted && rooted;
		final boolean uprooting = this.rooted && !rooted;
		this.rooted = rooted;
		if (rooting) {
			game.getWorldCollision().removeUnit(unit);
			swapAbilities(game, unit, this.uprootedAbilities, this.rootedAbilities);
			unit.setMoveBehavior(null);
			unit.setAttackMoveBehavior(null);
			unit.setUnitSpecificCurrentAttacks(this.rootedAttacks);
			unit.setDefenseType(unit.getUnitType().getDefenseType());
			unit.setStructure(true);
			unit.setUprooted(false);
			unit.killPathingInstance();
			unit.regeneratePathingInstance(game, unit.getUnitType().getBuildingPathingPixelMap());
			game.getWorldCollision().addUnit(unit);
		}
		else if (uprooting) {
			game.getWorldCollision().removeUnit(unit);
			swapAbilities(game, unit, this.rootedAbilities, this.uprootedAbilities);
			unit.setMoveBehavior(this.moveBehavior);
			unit.setAttackMoveBehavior(this.attackMoveBehavior);
			unit.setUnitSpecificCurrentAttacks(this.uprootedAttacks);
			unit.setDefenseType(this.uprootedDefenseType);
			unit.setStructure(false);
			unit.setUprooted(true);
			unit.killPathingInstance();
			game.getWorldCollision().addUnit(unit);
		}
	}

	private static void swapAbilities(final CSimulation game, final CUnit unit, final List<CAbility> left,
			final List<CAbility> taken) {
		// What was taken from the unit for good in this form does not come back with it.
		left.retainAll(unit.getAbilities());
		for (final CAbility ability : left) {
			unit.remove(game, ability);
		}
		for (final CAbility ability : taken) {
			unit.add(game, ability);
		}
	}

	/** The weapons the unit has in the form it is in, instead of the ones its type names. */
	public int getWeaponsAttackBits(final int ofType) {
		if (this.behaviorRoot == null) {
			// switched off from the start
			return ofType;
		}
		return this.rooted ? this.rootedWeaponsAttackBits : this.uprootedWeaponsAttackBits;
	}

	public int getRootedWeaponsAttackBits() {
		return this.rootedWeaponsAttackBits;
	}

	public void setRootedWeaponsAttackBits(final int rootedWeaponsAttackBits) {
		this.rootedWeaponsAttackBits = rootedWeaponsAttackBits;
	}

	public int getUprootedWeaponsAttackBits() {
		return this.uprootedWeaponsAttackBits;
	}

	public void setUprootedWeaponsAttackBits(final int uprootedWeaponsAttackBits) {
		this.uprootedWeaponsAttackBits = uprootedWeaponsAttackBits;
	}

	public boolean isRootedTurning() {
		return this.rootedTurning;
	}

	public void setRootedTurning(final boolean rootedTurning) {
		this.rootedTurning = rootedTurning;
	}

	public CDefenseType getUprootedDefenseType() {
		return this.uprootedDefenseType;
	}

	public void setUprootedDefenseType(final CDefenseType uprootedDefenseType) {
		this.uprootedDefenseType = uprootedDefenseType;
	}

	public float getDuration() {
		return this.duration;
	}

	public void setDuration(final float duration) {
		this.duration = duration;
	}

	public float getOffDuration() {
		return this.offDuration;
	}

	public void setOffDuration(final float offDuration) {
		this.offDuration = offDuration;
	}

	@Override
	public <T> T visit(final CAbilityVisitor<T> visitor) {
		return visitor.accept(this);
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
