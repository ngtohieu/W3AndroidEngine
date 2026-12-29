package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold;

import java.util.Set;

import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityRanged;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractGenericSingleIconActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.cargohold.CBehaviorBoard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.cargohold.CBehaviorLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ExternStringMsgTargetCheckReceiver;

public class CAbilityLoad extends AbstractGenericSingleIconActiveAbility implements CAbilityRanged {
	private float castRange;
	private CUnit transport;
	private Set<War3ID> allowedUnitTypes;
	private CBehaviorLoad behaviorLoad;

	public CAbilityLoad(final int handleId, final War3ID code, final War3ID alias, final float castRange,
			final Set<War3ID> allowedUnitTypes) {
		super(handleId, code, alias);
		this.castRange = castRange;
		this.allowedUnitTypes = allowedUnitTypes;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {
		this.behaviorLoad = new CBehaviorLoad(unit, this);
		this.transport = unit;
	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {

	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
	}

	@Override
	public int getBaseOrderId() {
		return OrderIds.load;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		return this.behaviorLoad.reset(game, target);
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
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		if (CAbilityCargoHold.isSwitchedOff(unit)) {
			receiver.disabled();
			return;
		}
		receiver.useOk();
	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit cUnit) {
	}

	@Override
	public boolean isToggleOn() {
		return false;
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		if ((target instanceof CUnit) && (unit.getCargoData() != null)) {
			if (target.canBeTargetedBy(game, unit, unit.getCargoData().getTargetsAllowed(), receiver)) {
				if (target != unit) {
					if (((CUnit) target).getPlayerIndex() == unit.getPlayerIndex()) {
						if (this.allowedUnitTypes.isEmpty()
								|| this.allowedUnitTypes.contains(((CUnit) target).getTypeId())) {
							if (!unit.isMovementDisabled() || isAtStandingTransport(unit, (CUnit) target)) {
								receiver.targetOk(target);
							}
							else {
								receiver.targetCheckFailed(CommandStringErrorKeys.TARGET_IS_OUTSIDE_RANGE);
							}
						}
						else {
							receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_PEON);
						}
					}
					else {
						receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_ONE_OF_YOUR_OWN_UNITS);
					}
				}
				else {
					receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_SELF);
				}
			}
			// else receiver called by canBeTargetedBy(...)
		}
		else {
			receiver.targetCheckFailed(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION);
		}
	}

	@Override
	protected void innerCheckCanTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	/** Measured: ordered without a target, it is accepted and does nothing. */
	@Override
	public boolean isTargetOrder(final int orderId) {
		return orderId == getBaseOrderId();
	}

	@Override
	protected void innerCheckCanTargetNoTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityTargetCheckReceiver<Void> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public float getCastRange() {
		// A transport that cannot move (Entangled Gold Mine) is boarded at its cargo hold range, so units walking in
		// must close in that far even though the load range itself is unlimited.
		if ((this.transport != null) && this.transport.isMovementDisabled() && (this.transport.getCargoData() != null)) {
			return Math.min(this.castRange, this.transport.getCargoData().getCastRange());
		}
		return this.castRange;
	}

	/**
	 * Whether a unit can go into a transport that cannot move (Entangled Gold Mine) from where it stands. Measured on
	 * 1.29: a Wisp goes in once the cells it stands on touch the mine's blocked cells, also diagonally off a corner (56
	 * off a side of the footprint, as far off a corner each way), not within a circle round the mine's centre.
	 */
	public static boolean isAtStandingTransport(final CUnit transport, final CUnit passenger) {
		final ArgbImage footprint = transport.getUnitType().getBuildingPathingPixelMap();
		if ((footprint != null) && (footprint.getWidth() > 0)) {
			return passenger.isBesideBuilding(transport);
		}
		// From the passenger too, for a transport with a footprint: its walk ends at that.
		return transport.canReach(passenger, transport.getCargoData().getCastRange())
				|| passenger.canReach(transport, transport.getCargoData().getCastRange());
	}

	/** The unit the transport went for last, null before the first. */
	public CUnit getLastFetched() {
		return (CUnit) this.behaviorLoad.getTarget();
	}

	/** A transport that moves (ship, zeppelin) meets the unit boarding it; one that cannot is walked up to. */
	public boolean isMovingTransport() {
		return (this.transport != null) && !this.transport.isMovementDisabled();
	}

	/**
	 * Takes the unit aboard when there is room. Called by the unit's own boarding, which ends it, or by the
	 * transport, which then ends the unit's order too.
	 */
	public static boolean loadUnit(final CSimulation game, final CUnit transport, final CUnit passenger,
			final boolean byPassenger) {
		final CAbilityCargoHold cargoData = transport.getCargoData();
		if (cargoData.isDisabled() || !cargoData.hasCapacity(passenger.getUnitType().getCargoSize())) {
			game.getCommandErrorListener().showInterfaceError(transport.getPlayerIndex(),
					(cargoData instanceof CAbilityCargoHoldEntangledMine) && !cargoData.isDisabled()
							? CommandStringErrorKeys.THAT_GOLD_MINE_CANT_SUPPORT_ANY_MORE_WISPS
							: CommandStringErrorKeys.UNABLE_TO_LOAD_TARGET);
			return false;
		}
		// Taken up where it stands beside a transport that moves, a unit has no boarding to end but still its own order.
		final boolean ordered = !byPassenger
				&& (!transport.isMovementDisabled() || CBehaviorBoard.isBoarding(passenger, transport));
		game.unitSoundEffectEvent(transport, cargoData.getAlias());
		cargoData.addUnit(transport, passenger);
		passenger.setHidden(true);
		if (ordered) {
			passenger.order(game, OrderIds.stop, null);
		}
		// Measured on 1.29: a unit that goes aboard has the event of a stop order before that of the loading.
		passenger.fireOrderEvents(game, new COrderNoTarget(passenger.getPlayerIndex(), 0, OrderIds.stop, false));
		if (passenger.getLoadedIn() != transport) {
			// A script of that event took it out again.
			return true;
		}
		passenger.setPaused(true, game);
		passenger.fireLoadedEvents(game, transport);
		return true;
	}

	public void setCastRange(final float castRange) {
		this.castRange = castRange;
	}

	public Set<War3ID> getAllowedUnitTypes() {
		return this.allowedUnitTypes;
	}

	public void setAllowedUnitTypes(final Set<War3ID> allowedUnitTypes) {
		this.allowedUnitTypes = allowedUnitTypes;
	}

	@Override
	protected void innerCheckCanSmartTarget(final CSimulation game, final CUnit unit, final int orderId,
			final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		innerCheckCanTarget(game, unit, orderId, target, receiver);
	}

	@Override
	protected void innerCheckCanSmartTarget(final CSimulation game, final CUnit unit, final int orderId,
			final AbilityPointTarget target, final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	public static CAbilityLoad getTransportLoad(final CSimulation game, final CUnit caster, final CUnit transport,
			final boolean ignoreRange, final boolean ignoreDisabled) {
		for (final CAbility potentialLoadAbility : transport.getAbilities()) {
			if (potentialLoadAbility.isSwitchedOff()) {
				continue;
			}
			if (potentialLoadAbility instanceof CAbilityLoad) {
				final CAbilityLoad abilityLoad = (CAbilityLoad) potentialLoadAbility;
				final BooleanAbilityActivationReceiver transportUnitReceiver = new BooleanAbilityActivationReceiver();
				abilityLoad.checkCanUse(game, transport, caster.getPlayerIndex(), OrderIds.smart, false,
						transportUnitReceiver);
				// NOTE: disabled load ability should enable later in case of under construction
				// entangled gold mine
				if (transportUnitReceiver.isOk() || (ignoreDisabled && abilityLoad.isDisabled())) {
					final ExternStringMsgTargetCheckReceiver<CWidget> transportUnitTargetCheckReceiver = new ExternStringMsgTargetCheckReceiver<>();
					abilityLoad.checkCanTarget(game, transport, caster.getPlayerIndex(), OrderIds.smart, false, caster,
							transportUnitTargetCheckReceiver.reset());
					if ((transportUnitTargetCheckReceiver.getTarget() != null)
							|| (ignoreRange && (transportUnitTargetCheckReceiver
									.getExternStringKey() == CommandStringErrorKeys.TARGET_IS_OUTSIDE_RANGE))) {
						return abilityLoad;
					}
				}
			}
		}
		return null;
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
