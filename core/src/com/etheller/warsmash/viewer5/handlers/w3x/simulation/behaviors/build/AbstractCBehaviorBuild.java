package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedDefault;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitProduction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.CAbilityBuildInProgress;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMinable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityOverlayedMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CAbstractRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.BuildOnBuildingIntersector;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;

/**
 * A worker walking to a site and starting a building there. The races differ in what the worker does once the
 * building is started: a Peasant steps aside and builds it, a Peon goes inside, an Acolyte summons it and leaves.
 */
public abstract class AbstractCBehaviorBuild extends CAbstractRangedBehavior {
	private static final float START_DISTANCE = 100f;

	private int highlightOrderId;
	private War3ID orderId;
	private boolean charged = false;
	/** Who paid, who need not be the worker's owner any more; -1 in games saved before this was kept. */
	@SavedDefault("-1")
	private int foodPayer = -1;
	/** The worker cannot come nearer to the middle of the site and starts the building from its edge. */
	private boolean startsFromEdge;
	/** The worker is still on this behavior for its last building, so that one's end is yet to come. */
	private boolean lastBuildingEnds;
	/** The step the order was begun in, and its number among all build orders. */
	@SavedDefault("-1")
	private int orderedTick = -1;
	@SavedDefault("0")
	private int orderNumber;
	/** The step the building is started in, known once the worker is at its site; 0 before. */
	@SavedDefault("0")
	private int startTick;
	private final BuildOnBuildingIntersector buildOnBuildingIntersector;

	public AbstractCBehaviorBuild(final CUnit unit) {
		super(unit);
		this.buildOnBuildingIntersector = new BuildOnBuildingIntersector();
	}

	public CBehavior reset(final CSimulation game, final AbilityPointTarget target, final int orderId,
			final int highlightOrderId) {
		// Measured on 1.29: the cost is paid when the build order is given and paid back when another order (also
		// another build order) replaces it before the building is started.
		refundUnbuilt(game);
		this.highlightOrderId = highlightOrderId;
		this.orderId = new War3ID(orderId);
		this.charged = true;
		this.foodPayer = this.unit.getPlayerIndex();
		this.startsFromEdge = false;
		this.orderedTick = game.getGameTurnTick();
		this.orderNumber = game.countBuildOrder();
		this.startTick = 0;
		resetStructure();
		final CBehavior first = innerReset(game, target);
		if (first != this) {
			this.lastBuildingEnds = this.unit.getCurrentBehavior() == this;
			if (!(first instanceof CBehaviorMove) || (((CBehaviorMove) first).getRangedBehavior() != this)) {
				// The worker cannot walk there, so the order is over before it began.
				refundUnbuilt(game);
			}
		}
		return first;
	}

	/** Forgets the building of the previous order. */
	protected abstract void resetStructure();

	/**
	 * Measured on 1.29: the building is started once the worker is within 100 of the middle of the site, whatever the
	 * size of the building (five Peasants stood 94 to 99 from it). One built on a mine is started from the mine's side.
	 */
	@Override
	public boolean isWithinRange(final CSimulation simulation) {
		if (this.startsFromEdge) {
			return true;
		}
		final CUnitType unitType = simulation.getUnitData().getUnitType(this.orderId);
		final ArgbImage buildingPathingPixelMap = unitType.getBuildingPathingPixelMap();
		if (unitType.isCanBeBuiltOnThem() && (buildingPathingPixelMap != null)
				&& (buildingPathingPixelMap.getWidth() > 0)) {
			return isTouchingSite(simulation, buildingPathingPixelMap);
		}
		return this.unit.distanceSquaredNoCollision(this.target) <= (START_DISTANCE * START_DISTANCE);
	}

	private boolean isTouchingSite(final CSimulation simulation, final ArgbImage buildingPathingPixelMap) {
		return this.unit.canReachToPathingTouching(simulation.getGameplayConstants().getBuildingAngle(),
				buildingPathingPixelMap, this.target.getX(), this.target.getY());
	}

	/**
	 * The player's units on the site step aside only once the building starts, so a worker they keep from the middle
	 * starts it from the edge; so does one at a site whose middle lies in the water or on a cliff. A worker held up
	 * near a site that was taken has walked as far as it can: from there it drops the order and is paid back.
	 */
	@Override
	public boolean actsWhereHeldUp(final CSimulation simulation) {
		final ArgbImage buildingPathingPixelMap = simulation.getUnitData().getUnitType(this.orderId)
				.getBuildingPathingPixelMap();
		this.startsFromEdge = this.charged && (buildingPathingPixelMap != null)
				&& (isTouchingSite(simulation, buildingPathingPixelMap)
						|| (isNearSite(buildingPathingPixelMap) && isSiteTaken(simulation)));
		return this.startsFromEdge;
	}

	private boolean isNearSite(final ArgbImage buildingPathingPixelMap) {
		final float dx = Math.max(0,
				Math.abs(this.unit.getX() - this.target.getX()) - (buildingPathingPixelMap.getWidth() * 16f));
		final float dy = Math.max(0,
				Math.abs(this.unit.getY() - this.target.getY()) - (buildingPathingPixelMap.getHeight() * 16f));
		return ((dx * dx) + (dy * dy)) <= (START_DISTANCE * START_DISTANCE);
	}

	/**
	 * Measured: each worker of a group ordered to build one structure on the same site walks up to it, also when another
	 * structure stands there by then; only there it drops the order and gets its cost back.
	 */
	private boolean isSiteTaken(final CSimulation simulation) {
		final CUnitType unitType = simulation.getUnitData().getUnitType(this.orderId);
		final ArgbImage pathingPixelMap = unitType.getBuildingPathingPixelMap();
		if ((pathingPixelMap == null) || unitType.isCanBeBuiltOnThem()) {
			return false;
		}
		final float width = pathingPixelMap.getWidth() * 32f;
		final float height = pathingPixelMap.getHeight() * 32f;
		final Rectangle footprint = new Rectangle(this.target.getX() - (width / 2), this.target.getY() - (height / 2),
				width, height);
		final boolean[] structureThere = new boolean[1];
		simulation.getWorldCollision().enumUnitsInRectReadOnly(footprint, other -> {
			if (other.isBuilding() && !other.isHidden() && !other.isDead()) {
				structureThere[0] = true;
			}
			return structureThere[0];
		}, 0);
		return structureThere[0] && AbstractCAbilityBuild.isBuildLocationObstructed(simulation, unitType,
				pathingPixelMap, false, this.target.getX(), this.target.getY(), this.unit,
				this.buildOnBuildingIntersector);
	}

	/** A worker that finds no way to its site says so; one whose site was taken meanwhile drops the order quietly. */
	@Override
	public void onWalkGivenUp(final CSimulation simulation) {
		if (this.charged && !isSiteTaken(simulation)) {
			showUnableToBuild(simulation);
		}
	}

	private void showUnableToBuild(final CSimulation simulation) {
		simulation.getCommandErrorListener().showInterfaceError(this.unit.getPlayerIndex(),
				CommandStringErrorKeys.UNABLE_TO_BUILD_THERE);
	}

	@Override
	public int getHighlightOrderId() {
		return this.highlightOrderId;
	}

	/**
	 * Measured on 1.29: of workers ordered in the same step that reach their sites together, the one ordered last starts
	 * its building first. The others start theirs in the steps after it, from the last ordered to the first.
	 */
	protected final boolean waitsForLaterOrdered(final CSimulation simulation) {
		if (!this.charged) {
			return false;
		}
		if (this.startTick == 0) {
			this.startTick = simulation.getGameTurnTick();
			for (final CUnit worker : simulation.getUnits()) {
				if ((worker.getPlayerIndex() == this.unit.getPlayerIndex()) && startsBefore(buildOrderOf(worker))) {
					this.startTick++;
				}
			}
		}
		return simulation.getGameTurnTick() < this.startTick;
	}

	private boolean startsBefore(final AbstractCBehaviorBuild other) {
		if ((other == null) || !other.charged || (other.orderedTick != this.orderedTick)
				|| (other.orderNumber <= this.orderNumber)) {
			return false;
		}
		final double reach = START_DISTANCE + (other.unit.getSpeed() * WarsmashConstants.SIMULATION_STEP_TIME);
		return other.unit.distanceSquaredNoCollision(other.target) <= (reach * reach);
	}

	private static AbstractCBehaviorBuild buildOrderOf(final CUnit worker) {
		CBehavior behavior = worker.getCurrentBehavior();
		if (behavior instanceof CBehaviorMove) {
			behavior = ((CBehaviorMove) behavior).getRangedBehavior();
		}
		return behavior instanceof AbstractCBehaviorBuild ? (AbstractCBehaviorBuild) behavior : null;
	}

	/**
	 * Starts the building at the target. When the site is taken the cost is paid back, the player is told and null is
	 * returned.
	 */
	protected CUnit startStructure(final CSimulation simulation) {
		this.charged = false;
		final CUnitType unitTypeToCreate = simulation.getUnitData().getUnitType(this.orderId);
		final ArgbImage buildingPathingPixelMap = unitTypeToCreate.getBuildingPathingPixelMap();
		final boolean canBeBuiltOnThem = unitTypeToCreate.isCanBeBuiltOnThem();
		final boolean buildLocationObstructed = AbstractCAbilityBuild.isBuildLocationObstructed(simulation,
				unitTypeToCreate, buildingPathingPixelMap, canBeBuiltOnThem, this.target.getX(), this.target.getY(),
				this.unit, this.buildOnBuildingIntersector);
		final int playerIndex = this.unit.getPlayerIndex();
		if (buildLocationObstructed) {
			refund(simulation, unitTypeToCreate);
			if (!isSiteTaken(simulation)) {
				showUnableToBuild(simulation);
			}
			return null;
		}
		final CUnit constructedStructure = simulation.createUnit(this.orderId, playerIndex, this.target.getX(),
				this.target.getY(), simulation.getGameplayConstants().getBuildingAngle(), true);
		AbstractCAbilityBuild.moveControlledUnitsAside(simulation, constructedStructure, this.unit);
		if (canBeBuiltOnThem) {
			overlayMine(simulation, constructedStructure);
		}
		assignWorker(constructedStructure);
		final CAbilityBuildInProgress abilityBuildInProgress = new CAbilityBuildInProgress(
				simulation.getHandleIdAllocator().createId());
		constructedStructure.setFoodUsed(unitTypeToCreate.getFoodUsed());
		constructedStructure.add(simulation, abilityBuildInProgress);
		for (final CAbility ability : constructedStructure.getAbilities()) {
			ability.visit(AbilityDisableWhileUnderConstructionVisitor.INSTANCE);
		}
		this.unit.checkDisabledAbilities(simulation, true);
		onStructureStarted(simulation, constructedStructure, unitTypeToCreate, abilityBuildInProgress);
		simulation.getPlayer(playerIndex).addTechtreeInProgress(simulation, this.orderId);
		simulation.unitConstructedEvent(this.unit, constructedStructure);
		// Measured on 1.29: the start event sees the full life; the starting life is applied after it, over any
		// life the event's triggers set.
		CUnitProduction.setStartingLife(constructedStructure, simulation);
		return constructedStructure;
	}

	private void overlayMine(final CSimulation simulation, final CUnit constructedStructure) {
		final CUnit unitToBuildOn = this.buildOnBuildingIntersector.getUnitToBuildOn();
		CAbilityGoldMinable abilityGoldMine = null;
		if (unitToBuildOn != null) {
			for (final CAbility ability : unitToBuildOn.getAbilities()) {
				if ((ability instanceof CAbilityGoldMinable) && !ability.isDisabled()
						&& ((CAbilityGoldMinable) ability).isBaseMine()) {
					abilityGoldMine = (CAbilityGoldMinable) ability;
				}
			}
		}
		if (abilityGoldMine != null) {
			for (final CAbility ability : constructedStructure.getAbilities()) {
				if (ability instanceof final CAbilityOverlayedMine blightedGoldMine) {
					blightedGoldMine.setParentMine(unitToBuildOn, abilityGoldMine);
					abilityGoldMine.letMinersOut(simulation);
					unitToBuildOn.setHidden(true);
					unitToBuildOn.setPaused(true, simulation);
				}
			}
		}
	}

	/** Who builds the new building: the worker, or (paused) whoever repairs it. */
	protected abstract void assignWorker(CUnit constructedStructure);

	/** What the worker does once the building is started, before the start is announced. */
	protected abstract void onStructureStarted(CSimulation simulation, CUnit constructedStructure,
			CUnitType unitTypeToCreate, CAbilityBuildInProgress abilityBuildInProgress);

	/**
	 * Puts the worker down again where it stands. Measured on 1.29: it ends on the first free cell of the search from
	 * its own place, which need not be on the side it came from.
	 */
	protected void stepAside(final CSimulation simulation) {
		this.unit.setPointAndCheckUnstuck(this.unit.getX(), this.unit.getY(), simulation);
		simulation.unitRepositioned(this.unit);
	}

	@Override
	protected boolean checkTargetStillValid(final CSimulation simulation) {
		return true;
	}

	@Override
	protected CBehavior updateOnInvalidTarget(final CSimulation simulation) {
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	protected void resetBeforeMoving(final CSimulation simulation) {

	}

	@Override
	public void begin(final CSimulation game) {

	}

	@Override
	public void end(final CSimulation game, final boolean interrupted) {
		if (interrupted && !this.lastBuildingEnds) {
			refundUnbuilt(game);
		}
		this.lastBuildingEnds = false;
	}

	/** Pays the order back unless the building was begun or it was paid back before. */
	public void refundUnbuilt(final CSimulation game) {
		if (this.charged) {
			this.charged = false;
			refund(game, game.getUnitData().getUnitType(this.orderId));
		}
	}

	/** Measured on 1.29: a worker given away on its way pays back who paid, not its new owner. */
	private void refund(final CSimulation game, final CUnitType unitTypeToCreate) {
		final CPlayer payer = game.getPlayer(this.foodPayer < 0 ? this.unit.getPlayerIndex() : this.foodPayer);
		payer.setFoodUsed(payer.getFoodUsed() - unitTypeToCreate.getFoodUsed());
		payer.refundFor(unitTypeToCreate);
	}

	@Override
	public void endMove(final CSimulation game, final boolean interrupted) {
		if (interrupted) {
			refundUnbuilt(game);
		}
	}

	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.BUILD;
	}
}
