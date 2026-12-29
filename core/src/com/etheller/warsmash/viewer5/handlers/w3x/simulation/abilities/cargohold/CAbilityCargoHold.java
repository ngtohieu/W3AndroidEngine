package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbstractGenericNoIconAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitTypeJass;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

public class CAbilityCargoHold extends AbstractGenericNoIconAbility {
	private int cargoCapacity;
	private final List<CUnit> cargoUnits;
	/**
	 * Who comes off next, in this order: an unload of all puts everyone aboard into it from the first place to the
	 * last, one of a single passenger puts that one behind them. The front leaves once per Duration.
	 */
	private final List<CUnit> unloadLine;
	/** An unload of all takes the units from the line; else the timer of the single unloads does. */
	private boolean unloadingAll;
	private CTimer unloadTimer;
	private int cargoVersion;
	/**
	 * A bit for every place left empty between the passengers, who stand in the list in the order of their places.
	 * The places close up only when the unload line empties.
	 */
	private long emptyPlaces;
	private float duration;
	private float castRange;
	private float area;
	private EnumSet<CTargetType> targetsAllowed;

	public CAbilityCargoHold(final int handleId, final War3ID code, final War3ID alias, final int cargoCapacity,
			final float duration, final float castRange, final EnumSet<CTargetType> targetsAllowed) {
		this(handleId, code, alias, cargoCapacity, duration, castRange, 0, targetsAllowed);
	}

	public CAbilityCargoHold(final int handleId, final War3ID code, final War3ID alias, final int cargoCapacity,
			final float duration, final float castRange, final float area,
			final EnumSet<CTargetType> targetsAllowed) {
		super(handleId, code, alias);
		this.area = area;
		this.cargoCapacity = cargoCapacity;
		this.cargoUnits = new ArrayList<>();
		this.unloadLine = new ArrayList<>();
		this.duration = duration;
		this.castRange = castRange;
		this.targetsAllowed = targetsAllowed;
	}

	@Override
	public void onAdd(final CSimulation game, final CUnit unit) {

	}

	@Override
	public void onRemove(final CSimulation game, final CUnit unit) {
		if (!isKeptThroughPolymorph(this, unit)) {
			unloadAllInstant(game, unit);
		}
	}

	/** Polymorph and Hex only switch the ability off: whoever is inside stays there. Not so when a script does it. */
	public static boolean isKeptThroughPolymorph(final CAbility ability, final CUnit unit) {
		return ability.isDisabled() && unit.isUnitType(CUnitTypeJass.POLYMORPHED);
	}

	@Override
	public void onRemoveDisabled(final CSimulation game, final CUnit unit) {
		unloadAllInstant(game, unit);
	}

	/** While the hold of a transport is switched off, or gone, nothing goes in and nothing comes out. */
	public static boolean isSwitchedOff(final CUnit transport) {
		final CAbilityCargoHold cargoData = transport.getCargoData();
		return (cargoData == null) || cargoData.isDisabled();
	}

	/** Whether the unit is still a transport: its hold can be switched off or taken from it in the middle of an order. */
	public static boolean canCarry(final CUnit transport) {
		return (transport.getCargoData() != null) && !isSwitchedOff(transport);
	}

	@Override
	public void onTick(final CSimulation game, final CUnit unit) {
		if (!isEmpty() && isDisabled() && !isKeptThroughPolymorph(this, unit)) {
			// Something else switched it off while the unit was polymorphed, which is over now.
			unloadAllInstant(game, unit);
		}
	}

	@Override
	public boolean checkBeforeQueue(final CSimulation game, final CUnit caster, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTarget target) {
		if (orderId == OrderIds.unload) {
			final int targetIndex = this.cargoUnits.indexOf(target);
			if (targetIndex != -1) {
				final CUnit passenger = this.cargoUnits.get(targetIndex);
				if (!this.unloadLine.contains(passenger)) {
					this.unloadLine.add(passenger);
					if (!this.unloadingAll && (this.unloadTimer == null)) {
						// Measured on 1.29: the unit comes off on the next game step, and the transport's order goes on.
						startUnloadTimer(game, caster, passenger, WarsmashConstants.SIMULATION_STEP_TIME);
					}
				}
				return false;
			}
		}
		return true;
	}

	/** @param passenger who leaves by a timer of a save from before there was a line */
	private void startUnloadTimer(final CSimulation game, final CUnit caster, final CUnit passenger,
			final float delay) {
		final CTimer dropTimer = new CTimer() {
			@Override
			public void onFire(final CSimulation simulation) {
				unloadByTimer(simulation, caster, passenger, this);
			}
		};
		dropTimer.setTimeoutTime(delay);
		dropTimer.start(game);
		this.unloadTimer = dropTimer;
	}

	private void unloadByTimer(final CSimulation game, final CUnit caster, final CUnit passenger, final CTimer timer) {
		CUnit next = passenger;
		if (timer == this.unloadTimer) {
			this.unloadTimer = null;
			if (this.unloadingAll || this.unloadLine.isEmpty()) {
				return;
			}
			next = this.unloadLine.get(0);
		}
		if (isDisabled()) {
			clearUnloadLine();
			return;
		}
		final int index = this.cargoUnits.indexOf(next);
		if ((index == -1) || caster.isDead()) {
			return;
		}
		final float[] spot = findDropSpot(game, caster, next, caster.getX(), caster.getY());
		if (spot != null) {
			dropUnitByIndex(game, caster, index, spot[0], spot[1]);
		}
		else {
			leaveUnloadLine(next);
		}
		if (!this.unloadLine.isEmpty() && !this.unloadingAll && (this.unloadTimer == null)) {
			startUnloadTimer(game, caster, this.unloadLine.get(0),
					Math.max(this.duration, WarsmashConstants.SIMULATION_STEP_TIME));
		}
	}

	/** Everyone aboard joins the line, from the first place to the last; who waits in it already keeps the turn. */
	public void startUnloadingAll() {
		this.unloadingAll = true;
		for (final CUnit passenger : this.cargoUnits) {
			if (!this.unloadLine.contains(passenger)) {
				this.unloadLine.add(passenger);
			}
		}
	}

	public void stopUnloadingAll() {
		if (this.unloadingAll) {
			this.unloadingAll = false;
			clearUnloadLine();
		}
	}

	public boolean isUnloadingAll() {
		return this.unloadingAll;
	}

	public boolean hasUnloadLine() {
		return !this.unloadLine.isEmpty();
	}

	/** The front of the line cannot stand where it would come off: it stays aboard. */
	public void skipNextDrop() {
		leaveUnloadLine(this.unloadLine.get(0));
	}

	private void leaveUnloadLine(final CUnit passenger) {
		if (this.unloadLine.remove(passenger) && this.unloadLine.isEmpty()) {
			this.emptyPlaces = 0;
		}
	}

	private void clearUnloadLine() {
		if (!this.unloadLine.isEmpty()) {
			this.unloadLine.clear();
			this.emptyPlaces = 0;
		}
	}

	/** Leaves the place of the passenger at the index empty. */
	private CUnit takeOut(final int index) {
		int place = 0;
		// Past the last bit no empty places are kept.
		for (int before = index; place < Long.SIZE; place++) {
			if (((this.emptyPlaces >>> place) & 1) == 0) {
				if (before == 0) {
					break;
				}
				before--;
			}
		}
		if (place < Long.SIZE) {
			this.emptyPlaces |= 1L << place;
		}
		final CUnit removed = this.cargoUnits.remove(index);
		if (this.cargoUnits.isEmpty()) {
			this.emptyPlaces = 0;
		}
		return removed;
	}

	@Override
	public CBehavior begin(final CSimulation game, final CUnit caster, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target) {
		return caster.pollNextOrderBehavior(game);
	}

	public void dropUnitByIndex(final CSimulation game, final CUnit caster, final int targetIndex) {
		dropUnitByIndex(game, caster, targetIndex, caster.getX(), caster.getY());
	}

	public CUnit dropUnitByIndex(final CSimulation game, final CUnit caster, final int targetIndex, final float x,
			final float y) {
		game.unitSoundEffectEvent(caster, getAlias());
		final CUnit firstUnit = removeUnitAtIndex(caster, targetIndex);
		firstUnit.setPointAndCheckUnstuck(x, y, game);
		firstUnit.setHidden(false);
		firstUnit.setPaused(false, game);
		return firstUnit;
	}

	/**
	 * Where the unit comes off: ground it can stand on within the cargo hold area of the transport, nearest to
	 * (towardX, towardY). Measured on 1.29 with a transport ship: unloading one unit puts it on the shore nearest
	 * to the ship, and a ship with no shore that near refuses the order. A transport standing on such ground drops
	 * the unit where it stands.
	 */
	public float[] findDropSpot(final CSimulation game, final CUnit transport, final CUnit passenger,
			final float towardX, final float towardY) {
		final PathingGrid grid = game.getPathingGrid();
		MovementType movementType = passenger.getMovementType();
		if (movementType == null) {
			movementType = MovementType.FOOT;
		}
		final float collisionSize = passenger.getUnitType().getCollisionSize();
		final float transportX = transport.getX();
		final float transportY = transport.getY();
		if (grid.isPathable(transportX, transportY, movementType, collisionSize)) {
			return new float[] { transportX, transportY };
		}
		final float radius = getDropRadius();
		final int minX = Math.max(0, grid.getCellX(transportX - radius));
		final int maxX = Math.min(grid.getWidth() - 1, grid.getCellX(transportX + radius));
		final int minY = Math.max(0, grid.getCellY(transportY - radius));
		final int maxY = Math.min(grid.getHeight() - 1, grid.getCellY(transportY + radius));
		float[] best = null;
		double bestDistance = Double.MAX_VALUE;
		for (int cellY = minY; cellY <= maxY; cellY++) {
			for (int cellX = minX; cellX <= maxX; cellX++) {
				final float x = grid.getWorldX(cellX);
				final float y = grid.getWorldY(cellY);
				if (StrictMath.hypot(x - transportX, y - transportY) > radius) {
					continue;
				}
				final double distance = StrictMath.hypot(x - towardX, y - towardY);
				if ((distance < bestDistance) && grid.isPathable(x, y, movementType, collisionSize)) {
					bestDistance = distance;
					best = new float[] { x, y };
				}
			}
		}
		return best;
	}

	public float getDropRadius() {
		return this.area > 0 ? this.area : this.castRange;
	}

	public float getArea() {
		return this.area;
	}

	public void setArea(final float area) {
		this.area = area;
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
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final CWidget target, final AbilityTargetCheckReceiver<CWidget> receiver) {
		if (orderId == OrderIds.unload) {
			if (this.cargoUnits.contains(target)) {
				if (findDropSpot(game, unit, (CUnit) target, unit.getX(), unit.getY()) != null) {
					receiver.targetOk(target);
				}
				else {
					receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_TARGET_THERE);
				}
			}
			else {
				receiver.targetCheckFailed(CommandStringErrorKeys.UNABLE_TO_DROP_THIS_ITEM);
			}
		}
		else {
			receiver.orderIdNotAccepted();
		}
	}

	@Override
	public void checkCanTarget(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final boolean autoOrder, final AbilityPointTarget target,
			final AbilityTargetCheckReceiver<AbilityPointTarget> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	public void checkCanTargetNoTarget(final CSimulation game, final CUnit unit, final int playerIndex,
			final int orderId, final boolean autoOrder, final AbilityTargetCheckReceiver<Void> receiver) {
		receiver.orderIdNotAccepted();
	}

	@Override
	protected void innerCheckCanUse(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId,
			final AbilityActivationReceiver receiver) {
		receiver.useOk();
	}

	@Override
	public void onCancelFromQueue(final CSimulation game, final CUnit unit, final int playerIndex, final int orderId) {
	}

	@Override
	public void onDeath(final CSimulation game, final CUnit unit) {
		unloadAllInstant(game, unit);
	}

	@Override
	public void onUnitRemovedFromGame(final CSimulation game, final CUnit unit) {
		unloadAllInstant(game, unit);
	}

	public int getCargoCapacity() {
		return this.cargoCapacity;
	}

	public float getDuration() {
		return this.duration;
	}

	public float getCastRange() {
		return this.castRange;
	}

	public EnumSet<CTargetType> getTargetsAllowed() {
		return this.targetsAllowed;
	}

	public CUnit getUnit(final int index) {
		return this.cargoUnits.get(index);
	}

	public void addUnit(final CUnit cargoHoldUnit, final CUnit target) {
		if (this.emptyPlaces == 0) {
			this.cargoUnits.add(target);
		}
		else {
			// the lowest empty place: all below it are taken, so its number is also the index
			final int place = Long.numberOfTrailingZeros(this.emptyPlaces);
			this.cargoUnits.add(place, target);
			this.emptyPlaces &= ~(1L << place);
		}
		this.cargoVersion++;
		target.setLoadedIn(cargoHoldUnit);
	}

	public CUnit removeUnitAtIndex(final CUnit cargoHoldUnit, final int index) {
		final CUnit removed = takeOut(index);
		leaveUnloadLine(removed);
		this.cargoVersion++;
		removed.setLoadedIn(null);
		return removed;
	}

	/** Measured on 1.29: a unit removed while aboard frees its place, so the next one goes in (Entangled Gold Mine). */
	public void removeUnit(final CUnit passenger) {
		final int index = this.cargoUnits.indexOf(passenger);
		if (index != -1) {
			takeOut(index);
			leaveUnloadLine(passenger);
			this.cargoVersion++;
			passenger.setLoadedIn(null);
		}
	}

	public boolean contains(final CUnit unit) {
		return this.cargoUnits.contains(unit);
	}

	public boolean isEmpty() {
		return this.cargoUnits.isEmpty();
	}

	public int getCargoVersion() {
		return this.cargoVersion;
	}

	public int getCargoCount() {
		return this.cargoUnits.size();
	}

	/** The passenger a timed unload puts down next: the front of the line, or with none the first place's, who went in first. */
	public int getNextDropIndex() {
		return this.unloadLine.isEmpty() ? 0 : this.cargoUnits.indexOf(this.unloadLine.get(0));
	}

	public void setCastRange(final float castRange) {
		this.castRange = castRange;
	}

	public void setCargoCapacity(final int cargoCapacity) {
		this.cargoCapacity = cargoCapacity;
	}

	public void setDuration(final float duration) {
		this.duration = duration;
	}

	public void setTargetsAllowed(final EnumSet<CTargetType> targetsAllowed) {
		this.targetsAllowed = targetsAllowed;
	}

	public boolean hasCapacity(final int cargoSizeOfNewUnit) {
		if (cargoSizeOfNewUnit == 0) {
			return false;
		}
		return (getCargoSlotsUsed() + cargoSizeOfNewUnit) <= this.cargoCapacity;
	}

	/** Slots taken by the units aboard; a unit loaded by script that has no cargo size still takes one. */
	public int getCargoSlotsUsed() {
		int used = 0;
		for (final CUnit unit : this.cargoUnits) {
			used += Math.max(1, unit.getUnitType().getCargoSize());
		}
		return used;
	}

	public void unloadAllInstant(final CSimulation game, final CUnit caster) {
		if (!isEmpty()) {
			game.unitSoundEffectEvent(caster, getAlias());
			final int cargoCount = getCargoCount();
			for (int i = 0; i < cargoCount; i++) {
				final CUnit droppedUnit = removeUnitAtIndex(caster, cargoCount - i - 1);
				droppedUnit.setPointAndCheckUnstuck(caster.getX(), caster.getY(), game);
				droppedUnit.setHidden(false);
				droppedUnit.setPaused(false, game);
			}
		}
	}
}
