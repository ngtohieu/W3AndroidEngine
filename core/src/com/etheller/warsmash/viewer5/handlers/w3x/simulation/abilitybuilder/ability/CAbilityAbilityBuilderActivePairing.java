package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitEnumFunction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CPairingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTargetVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.ABBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorSendOrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.iterstructs.UnitAndRange;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderConfiguration;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CWidgetAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeysEnum;

public class CAbilityAbilityBuilderActivePairing extends CAbilityAbilityBuilderGenericActive
		implements CPairingAbility {
	private ABBehavior behavior;

	private War3ID pairUnitId = null;
	private War3ID pairAbilityId = null;

	private boolean autoTargetPartner = false;
	private float pairSearchRadius = 0;

	private int internalOrderId = -1;
	private int maxPartners = 1;

	private boolean orderPairedUnit = false;
	private int orderPairedUnitOrderId = -1;

	private int internalOffOrderId = -1;
	private int orderPairedUnitOffOrderId = -1;

	@SavedDefault("false")
	private boolean takesSmartOrder = false;

	public CAbilityAbilityBuilderActivePairing(final int handleId, final War3ID code, final War3ID alias,
			final List<CAbilityTypeAbilityBuilderLevelData> levelData, final AbilityBuilderConfiguration config,
			final Map<String, Object> localStore) {
		super(handleId, code, alias, levelData, config, localStore);

		if (this.castingPrimaryTag == null) {
			this.castingPrimaryTag = PrimaryTag.STAND;
		}

		this.allowCastlessDeactivate = false;
	}

	private void setPairingValues(final CSimulation game, final CUnit unit) {

		if (this.config.getSpecialFields() != null) {
			if (this.config.getSpecialFields().getPairAbilityId() != null) {
				this.pairAbilityId = this.config.getSpecialFields().getPairAbilityId().callback(game, unit,
						this.localStore, this.castId);
			}
			if (this.config.getSpecialFields().getPairUnitId() != null) {
				this.pairUnitId = this.config.getSpecialFields().getPairUnitId().callback(game, unit, this.localStore,
						this.castId);
			}

			if (this.config.getSpecialFields().getAutoTargetPartner() != null) {
				this.autoTargetPartner = this.config.getSpecialFields().getAutoTargetPartner().callback(game, unit,
						this.localStore, this.castId);
			}
			if (this.config.getSpecialFields().getPairSearchRadius() != null) {
				this.pairSearchRadius = this.config.getSpecialFields().getPairSearchRadius().callback(game, unit,
						this.localStore, this.castId);
			}

			if (this.config.getSpecialFields().getPairingOrderId() != null) {
				this.internalOrderId = this.config.getSpecialFields().getPairingOrderId().callback(game, unit,
						this.localStore, this.castId);
			}

			if (this.config.getSpecialFields().getTakesSmartOrder() != null) {
				this.takesSmartOrder = this.config.getSpecialFields().getTakesSmartOrder().callback(game, unit,
						this.localStore, this.castId);
			}

			if (this.config.getSpecialFields().getPairingOffOrderId() != null) {
				this.internalOffOrderId = this.config.getSpecialFields().getPairingOffOrderId().callback(game, unit,
						this.localStore, this.castId);
			}
			if (this.config.getSpecialFields().getMaxPartners() != null) {
				this.maxPartners = this.config.getSpecialFields().getMaxPartners().callback(game, unit, this.localStore,
						this.castId);
			}
			if (this.config.getSpecialFields().getOrderPairedUnit() != null) {
				this.orderPairedUnit = this.config.getSpecialFields().getOrderPairedUnit().callback(game, unit,
						this.localStore, this.castId);
			}
			if (this.config.getSpecialFields().getOrderPairedUnitOrderId() != null) {
				this.orderPairedUnitOrderId = this.config.getSpecialFields().getOrderPairedUnitOrderId().callback(game,
						unit, this.localStore, this.castId);
			}
			if (this.config.getSpecialFields().getOrderPairedUnitOffOrderId() != null) {
				this.orderPairedUnitOffOrderId = this.config.getSpecialFields().getOrderPairedUnitOffOrderId()
						.callback(game, unit, this.localStore, this.castId);
			}
		}
	}

	@Override
	public void onAdd(CSimulation game, CUnit unit) {
		localStore.put(ABLocalStoreKeys.ISPAIRABILITY, this);
		this.behavior = this.createRangedBehavior(unit);
		this.behavior.setInstant(true);
		super.onAdd(game, unit);
		this.setPairingValues(game, unit);
	}

	@Override
	public void setLevel(final CSimulation game, final CUnit unit, final int level) {
		super.setLevel(game, unit, level);
		this.setPairingValues(game, unit);
	}

	@Override
	protected boolean innerCheckCanUseSpell(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (checkNoTargetOrderId(game, unit, orderId)) {
			final Set<CUnit> partners = this.findPairUnits(game, unit);
			if ((partners == null) || partners.isEmpty()) {
				final boolean isOffId = (orderId == this.getOffOrderId())
						|| (orderId == this.getPairOffOrderId(game, unit));
				if (!isOffId && (this.config.getSpecialFields().getCantPairError() != null)) {
					receiver.activationCheckFailed(this.config.getSpecialFields().getCantPairError().getKey());
					return false;
				}
				else if (isOffId && (this.config.getSpecialFields().getCantPairOffError() != null)) {
					receiver.activationCheckFailed(this.config.getSpecialFields().getCantPairOffError().getKey());
					return false;
				}
				else {
					receiver.activationCheckFailed(CommandStringErrorKeysEnum.UNABLE_TO_FIND_COUPLE_TARGET.getKey());
					return false;
				}
			}
		}
		return true;
	}

	@Override
	protected boolean innerCheckCastOrderId(final CSimulation game, final CUnit unit, final int orderId) {
		return (orderId == getBaseOrderId()) || (orderId == this.getPairOrderId(game, unit)) || offOrderId(orderId)
				|| (orderId == this.getPairOffOrderId(game, unit));
	}

	private boolean checkNoTargetOrderId(final CSimulation game, final CUnit unit, final int orderId) {
		return this.autoTargetParter(game, unit) && (onOrderId(orderId) || offOrderId(orderId));
	}

	private boolean checkTargetPrimeOrderId(final CSimulation game, final CUnit unit, final int orderId) {
		return !this.autoTargetParter(game, unit) && (onOrderId(orderId) || offOrderId(orderId));
	}

	private boolean checkTargetInternalOrderId(final CSimulation game, final CUnit unit, final int orderId) {
		return (((!this.active || this.separateOnAndOff) && (orderId == this.getPairOrderId(game, unit)))
				|| (((this.toggleable && this.active) || this.separateOnAndOff)
						&& (orderId == this.getPairOffOrderId(game, unit))));
	}

	private boolean onOrderId(final int orderId) {
		return (!this.active || this.separateOnAndOff) && (orderId == this.getBaseOrderId());
	}

	private boolean offOrderId(final int orderId) {
		return ((this.toggleable && this.active) || this.separateOnAndOff) && (orderId == this.getOffOrderId());
	}

	@Override
	public void internalBegin(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder, AbilityTarget noTarget) {
		this.castId++;
		this.localStore.put(ABLocalStoreKeys.combineKey(ABLocalStoreKeys.ISAUTOCAST, castId), autoOrder);
		//Just don't do this
	}

	// ----
	// Non-Targeted
	@Override
	public CBehavior beginNoTarget(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder) {
		if (checkNoTargetOrderId(game, caster, orderId)) {
			this.localStore.put(ABLocalStoreKeys.combineKey(ABLocalStoreKeys.ISAUTOCAST, castId), autoOrder);

			final boolean isOffId = orderId == this.getOffOrderId();
			if (isOffId) {
				stopPartnersOnTheirWay(game, caster);
			}
			final Set<CUnit> partners = this.findPairUnits(game, caster);
			CUnit finalPartner = null;
			if (partners != null) {
				final int sendOrderId = isOffId ? this.orderPairedUnitOffOrderId(game, caster)
						: this.orderPairedUnitOrderId(game, caster);
				boolean ordered = sendOrderId < 0;
				for (final CUnit partner : partners) {
					if (sendOrderId >= 0) {
						ordered |= partner.order(game, sendOrderId, caster);
					}
					if ((isOffId ? this.getPairOffOrderId(game, caster) : this.getPairOrderId(game, caster)) >= 0) {
						finalPartner = partner;
					}
				}
				if (!ordered) {
					// Failed to order any partners despite wanting to
					if (!isOffId && (this.config.getSpecialFields().getCantPairError() != null)) {
						game.getCommandErrorListener().showInterfaceError(caster.getPlayerIndex(),
								this.config.getSpecialFields().getCantPairError().getKey());
					}
					else if (isOffId && (this.config.getSpecialFields().getCantPairOffError() != null)) {
						game.getCommandErrorListener().showInterfaceError(caster.getPlayerIndex(),
								this.config.getSpecialFields().getCantPairOffError().getKey());
					}
					else {
						game.getCommandErrorListener().showInterfaceError(caster.getPlayerIndex(),
								CommandStringErrorKeysEnum.UNABLE_TO_FIND_COUPLE_TARGET.getKey());
					}
					return caster.getStopBehavior();
				}
			}
			if ((finalPartner != null)
					&& ((isOffId ? this.getPairOffOrderId(game, caster) : this.getPairOrderId(game, caster)) >= 0)) {
				if (isOffId) {
					return new CBehaviorSendOrder(caster, this, caster.getPlayerIndex(),
							this.getPairOffOrderId(game, caster), this.getBaseOrderId(), finalPartner);
				}
				return new CBehaviorSendOrder(caster, this, caster.getPlayerIndex(), this.getPairOrderId(game, caster),
						this.getBaseOrderId(), finalPartner);
			}
			else {
				return caster.getStopBehavior();
			}
		}
		return null;
	}

	@Override
	public void runEndCastingActions(final CSimulation game, final CUnit caster, final int orderId) {
		super.runEndCastingActions(game, caster, orderId);
		// A partner's order (a Town Hall's bell for a Peasant) toggles the ability like its own button does.
		if (this.toggleable) {
			if (orderId == this.getPairOrderId(game, caster)) {
				this.activate(game, caster);
			}
			else if (orderId == this.getPairOffOrderId(game, caster)) {
				this.deactivate(game, caster);
			}
		}
	}

	/**
	 * Turning the pairing off also stops the partners still on their way to pair, as the original game sends the
	 * Peasants walking to a Town Hall back when its bell stops.
	 */
	private void stopPartnersOnTheirWay(final CSimulation game, final CUnit caster) {
		final int onOrderId = this.orderPairedUnitOrderId(game, caster);
		if (onOrderId < 0) {
			return;
		}
		game.getWorldCollision().enumUnitsInRange(caster.getX(), caster.getY(), this.getPairSearchRadius(game, caster),
				(enumUnit) -> {
					final COrder order = enumUnit.getCurrentOrder();
					if ((enumUnit.getPlayerIndex() == caster.getPlayerIndex()) && (order != null)
							&& (order.getOrderId() == onOrderId)) {
						enumUnit.order(game, OrderIds.stop, null);
					}
					return false;
				});
	}

	@Override
	protected boolean innerCheckCanTargetSpell(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityTargetCheckReceiver<Void> receiver) {
		if (checkNoTargetOrderId(game, unit, orderId)) {
			return true;
		}
		else {
			receiver.orderIdNotAccepted();
			return false;
		}
	}

	/**
	 * A unit on its way to a partner that was sent to it is ordered to another one: the first is let go as when the unit
	 * is ordered away. The new order takes over the behavior of the old one, so nothing else ends that.
	 */
	private void leaveFormerPartner(final CSimulation game, final CUnit caster, final CUnit newPartner) {
		if (this.orderPairedUnit && (this.behavior instanceof CBehaviorAbilityBuilderBase)
				&& ((CBehaviorAbilityBuilderBase) this.behavior).isOnItsWayToCast()
				&& (this.localStore.get(ABLocalStoreKeys.ABILITYPAIREDUNIT + this.castId) != newPartner)) {
			caster.performDefaultBehavior(game);
		}
	}

	// ----
	// Targeted
	@Override
	public CBehavior begin(CSimulation game, CUnit caster, int playerIndex, int orderId, boolean autoOrder, CWidget target) {
		if (this.takesSmartOrder && (orderId == OrderIds.smart)) {
			orderId = getBaseOrderId();
		}
		leaveFormerPartner(game, caster, target.visit(AbilityTargetVisitor.UNIT));
		this.castId++;
		this.localStore.put(ABLocalStoreKeys.combineKey(ABLocalStoreKeys.ISAUTOCAST, castId), autoOrder);
		if (checkTargetPrimeOrderId(game, caster, orderId)) {
			final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
			rememberPartner(game, caster, targetUnit);
			if (this.orderPairedUnit(game, caster) && (this.orderPairedUnitOrderId(game, caster) != null)) {
				final boolean ordered = targetUnit.order(game, this.orderPairedUnitOrderId(game, caster), caster);
				if (!ordered) {
					if ((this.config.getSpecialFields() != null)
							&& (this.config.getSpecialFields().getCantPairError() != null)) {
						game.getCommandErrorListener().showInterfaceError(caster.getPlayerIndex(),
								this.config.getSpecialFields().getCantPairError().getKey());
					}
					else {
						game.getCommandErrorListener().showInterfaceError(caster.getPlayerIndex(),
								CommandStringErrorKeysEnum.UNABLE_TO_MERGE_WITH_THAT_UNIT.getKey());
					}
					return caster.pollNextOrderBehavior(game);
				}
			}
			this.localStore.put(ABLocalStoreKeys.ABILITYTARGETEDUNIT + castId, targetUnit);
			this.localStore.put(ABLocalStoreKeys.ABILITYPAIREDUNIT + castId, targetUnit);
			this.localStore.put(ABLocalStoreKeys.PREVIOUSBEHAVIOR, caster.getCurrentBehavior());

			this.runOnOrderIssuedActions(game, caster, orderId);
			this.behavior.setCastId(castId);
			return this.behavior.reset(game, target, autoOrder);
		} else if (checkTargetInternalOrderId(game, caster, orderId)) {
			final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);
			rememberPartner(game, caster, targetUnit);
			this.localStore.put(ABLocalStoreKeys.ABILITYTARGETEDUNIT + castId, targetUnit);
			this.localStore.put(ABLocalStoreKeys.ABILITYPAIREDUNIT + castId, targetUnit);
			this.localStore.put(ABLocalStoreKeys.PREVIOUSBEHAVIOR, caster.getCurrentBehavior());

			this.runOnOrderIssuedActions(game, caster, orderId);
			this.behavior.setCastId(castId);
			return this.behavior.reset(game, target, playerIndex, orderId, autoOrder);
		} else {
			return null;
		}
	}

	/**
	 * A target the button would refuse is refused silently, so that the unit's other abilities answer the order: it walks
	 * there.
	 */
	@Override
	protected void innerCheckCanSmartTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		if (this.takesSmartOrder && innerCheckCastOrderId(game, unit, getBaseOrderId())) {
			final CWidgetAbilityTargetCheckReceiver asButton = new CWidgetAbilityTargetCheckReceiver();
			innerCheckCanTarget(game, unit, getBaseOrderId(), target, asButton);
			if (asButton.getTarget() != null) {
				receiver.targetOk(asButton.getTarget());
				return;
			}
		}
		receiver.orderIdNotAccepted();
	}

	@Override
	protected boolean innerCheckCanTargetSpell(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		if (checkTargetPrimeOrderId(game, unit, orderId) || checkTargetInternalOrderId(game, unit, orderId)) {
			final CUnit targetUnit = target.visit(AbilityTargetVisitor.UNIT);

			// Items and destructables reach this check from the pick filter and from script orders.
			if (targetUnit == null) {
				if ((this.config.getSpecialFields() != null)
						&& (this.config.getSpecialFields().getPairUnitTypeError() != null)) {
					receiver.targetCheckFailed(this.config.getSpecialFields().getPairUnitTypeError().getKey());
				}
				else if ((this.config.getSpecialFields() != null)
						&& (this.config.getSpecialFields().getCantTargetError() != null)) {
					receiver.targetCheckFailed(this.config.getSpecialFields().getCantTargetError().getKey());
				}
				else {
					receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_MERGE_WITH_THAT_UNIT);
				}
				return false;
			}

			if (unit.getPlayerIndex() != targetUnit.getPlayerIndex()) {
				receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_ONE_OF_YOUR_OWN_UNITS);
				return false;
			}

			if ((this.config.getSpecialFields() != null)
					&& (this.config.getSpecialFields().getPairUnitTypeError() != null)) {
				if ((getPairUnitID(game, unit) != null) && !targetUnit.getTypeId().equals(getPairUnitID(game, unit))) {
					receiver.targetCheckFailed(this.config.getSpecialFields().getPairUnitTypeError().getKey());
					return false;
				}
			}
			if (!this.canPairWith(game, unit, targetUnit)) {
				if ((this.config.getSpecialFields() != null)
						&& (this.config.getSpecialFields().getCantTargetError() != null)) {
					receiver.targetCheckFailed(this.config.getSpecialFields().getCantTargetError().getKey());
				}
				else {
					receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_MERGE_WITH_THAT_UNIT);
				}
				return false;
			}
			return true;
		}
		else {
			receiver.orderIdNotAccepted();
			return false;
		}
	}

	// Method to search out partner unit
	private boolean canPairWith(final CSimulation game, final CUnit caster, final CUnit target) {
		if (caster.isPaused() || target.isPaused() || (caster.getPlayerIndex() != target.getPlayerIndex())) {
			return false;
		}
		if ((getPairUnitID(game, caster) != null) && !target.getTypeId().equals(getPairUnitID(game, caster))) {
			return false;
		}
		return partnerAbility(game, caster, target) != null;
	}

	private CAbility partnerAbility(final CSimulation game, final CUnit caster, final CUnit target) {
		if (getPairAbilityCode(game, caster) != null) {
			for (CAbility ability : target.getAbilities()) {
				if (!ability.isSwitchedOff() && this.getPairAbilityCode(game, caster).equals(ability.getCode())) {
					return ability;
				}
			}
		}
		return null;
	}

	private void rememberPartner(final CSimulation game, final CUnit caster, final CUnit partner) {
		final CAbility ability = partnerAbility(game, caster, partner);
		if (ability != null) {
			this.localStore.put(ABLocalStoreKeys.LASTPARTNERABILITY, ability);
		}
	}

	@Override
	public Set<CUnit> findPairUnits(final CSimulation game, final CUnit caster) {
		if ((this.getPairAbilityCode(game, caster) != null) || (this.getPairUnitID(game, caster) != null)) {
			final Set<CUnit> retSet = new LinkedHashSet<>();
			if (this.maxPartners(game, caster) != 1) {
				game.getWorldCollision().enumUnitsInRange(caster.getX(), caster.getY(),
						this.getPairSearchRadius(game, caster), (enumUnit) -> {
							if ((enumUnit != caster) && canPairWith(game, caster, enumUnit)) {
								retSet.add(enumUnit);
							}
							return (maxPartners(game, caster) != 0) && (retSet.size() >= maxPartners(game, caster));
						});
			}
			else {
				final UnitAndRange ur = new UnitAndRange();
				final Rectangle rect = new Rectangle();
				final float rangeVal = this.getPairSearchRadius(game, caster);

				rect.set(caster.getX() - rangeVal, caster.getY() - rangeVal, rangeVal * 2, rangeVal * 2);
				game.getWorldCollision().enumUnitsInRect(rect, new CUnitEnumFunction() {
					@Override
					public boolean call(final CUnit enumUnit) {
						if (caster.canReach(enumUnit, rangeVal)) {
							final double dist = caster.distance(enumUnit);
							if ((ur.getUnit() == null) || (ur.getRange() > dist)) {
								if ((enumUnit != caster) && canPairWith(game, caster, enumUnit)) {
									ur.setRange(dist);
									ur.setUnit(enumUnit);
								}
							}
						}
						return false;
					}
				});
				if (ur.getUnit() != null) {
					retSet.add(ur.getUnit());
				}
			}
			if (retSet.size() > 0) {
				return retSet;
			}
		}
		return null;
	}

	// Methods to identify partner unit(s)
	@Override
	public War3ID getPairAbilityCode(final CSimulation game, final CUnit caster) {
		return this.pairAbilityId;
	}

	@Override
	public War3ID getPairUnitID(final CSimulation game, final CUnit caster) {
		return this.pairUnitId;
	}

	@Override
	public float getPairSearchRadius(final CSimulation game, final CUnit caster) {
		if (this.pairSearchRadius == 0) {
			return Float.MAX_VALUE;
		}
		return this.pairSearchRadius;
	}

	// Methods to determine how targeting works
	@Override
	public boolean autoTargetParter(final CSimulation game, final CUnit caster) {
		return this.autoTargetPartner;
	}

	@Override
	public int maxPartners(final CSimulation game, final CUnit caster) {
		return this.maxPartners;
	} // should only be one if autoTargetParter is false

	// Internal order to give to casting unit (generally used if auto targeting a
	// partner. Not always needed)
	@Override
	public Integer getPairOrderId(final CSimulation game, final CUnit caster) {
		return this.internalOrderId;
	}

	@Override
	public Integer getPairOffOrderId(final CSimulation game, final CUnit caster) {
		return this.internalOffOrderId;
	}

	// Optional order to send to paired unit
	@Override
	public boolean orderPairedUnit(final CSimulation game, final CUnit caster) {
		return this.orderPairedUnit;
	}

	@Override
	public Integer orderPairedUnitOrderId(final CSimulation game, final CUnit caster) {
		return this.orderPairedUnitOrderId;
	}

	@Override
	public Integer orderPairedUnitOffOrderId(final CSimulation game, final CUnit caster) {
		return this.orderPairedUnitOffOrderId;
	}

	// Not Used
	@Override
	public CBehavior begin(CSimulation game, CUnit caster, final int playerIndex, int orderId, boolean autoOrder, AbilityPointTarget point) {
		return null;
	}

	@Override
	protected boolean innerCheckCanTargetSpell(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
		return false;
	}

}
