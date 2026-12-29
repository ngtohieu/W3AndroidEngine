package com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.root;

import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.PrimaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.SequenceUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CBuildingPlaceSearch;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.build.AbstractCAbilityBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityEntangleGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityRoot;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CAbstractRangedBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;

public class CBehaviorRoot extends CAbstractRangedBehavior {
	private final CAbilityRoot abilityRoot;
	private int rootStartTick;
	private int rootFinishTick;
	/** The gold mine it takes when it has taken root, null after an order that only roots it. */
	private CUnit mine;
	private CAbilityEntangleGoldMine entangle;

	public CBehaviorRoot(final CUnit unit, final CAbilityRoot abilityRoot) {
		super(unit);
		this.abilityRoot = abilityRoot;
	}

	public CBehavior reset(final CSimulation game, final AbilityPointTarget pointTarget) {
		return reset(game, pointTarget, null, null);
	}

	public CBehavior reset(final CSimulation game, final AbilityPointTarget pointTarget, final CUnit mine,
			final CAbilityEntangleGoldMine entangle) {
		this.mine = mine;
		this.entangle = entangle;
		// Ordered once more while it takes root: the ground it has closed must not stand in its own way.
		this.unit.killPathingInstance();
		this.rootStartTick = -1;
		this.rootFinishTick = -1;
		AbstractCAbilityBuild.roundTargetPoint(pointTarget, this.unit.getUnitType());
		return this.innerReset(game, pointTarget);
	}

	@Override
	public boolean isWithinRange(final CSimulation simulation) {
//		return ((AbilityPointTarget)target).dst2(unit.getX(), unit.getY()) <= 0.1;
		return this.unit.canReach(this.target.getX(), this.target.getY(), 0);
	}

	@Override
	public void endMove(final CSimulation game, final boolean interrupted) {
	}

	@Override
	public void begin(final CSimulation game) {
	}

	/** A stun in the last part, and an order that replaces the rest of it, end this here. */
	@Override
	public void end(final CSimulation game, final boolean interrupted) {
		this.unit.setAcceptingOrders(true);
		if (this.unit.isUprooted()) {
			this.unit.killPathingInstance();
		}
	}

	private boolean isPlaceTaken(final CSimulation simulation) {
		if (this.mine != null) {
			return !CBuildingPlaceSearch.isFreeForRoot(simulation, this.unit, this.mine, this.target.getX(),
					this.target.getY());
		}
		final CUnitType type = this.unit.getUnitType();
		return AbstractCAbilityBuild.isBuildLocationObstructed(simulation, type, type.getBuildingPathingPixelMap(), false,
				this.target.getX(), this.target.getY(), this.unit, null);
	}

	@Override
	public int getHighlightOrderId() {
		return this.mine != null ? OrderIds.entangle : OrderIds.root;
	}

	@Override
	protected CBehavior update(final CSimulation simulation, final boolean withinFacingWindow) {
		final float duration = this.abilityRoot.getDuration();
		if (this.rootStartTick == -1) {
			// The point of a game saved earlier may not be on the grid.
			AbstractCAbilityBuild.roundTargetPoint((AbilityPointTarget) this.target, this.unit.getUnitType());
			if ((this.mine != null) && !this.entangle.isFreeMine(this.mine)) {
				simulation.getCommandErrorListener().showInterfaceError(this.unit.getPlayerIndex(),
						CommandStringErrorKeys.MUST_TARGET_A_GOLD_MINE);
				return this.unit.pollNextOrderBehavior(simulation);
			}
			if (isPlaceTaken(simulation)) {
				simulation.getCommandErrorListener().showInterfaceError(this.unit.getPlayerIndex(),
						CommandStringErrorKeys.UNABLE_TO_BUILD_THERE);
				return this.unit.pollNextOrderBehavior(simulation);
			}
			// plus one half sec of animation cheese, short delay
			this.unit.setPoint(this.target.getX(), this.target.getY(), simulation.getWorldCollision(),
					simulation.getRegionManager());
			// The ground is its own from here on, so that nothing else is built or takes root there meanwhile.
			this.unit.regeneratePathingInstance(simulation, this.unit.getUnitType().getBuildingPathingPixelMap());
			AbstractCAbilityBuild.moveControlledUnitsAside(simulation, this.unit, this.unit, true);
			this.rootStartTick = simulation.getGameTurnTick()
					+ CTimer.wholeSteps(duration);
		}
		else if (simulation.getGameTurnTick() >= this.rootStartTick) {
			if (this.rootFinishTick == -1) {
				this.unit.setFacing(simulation.getGameplayConstants().getRootAngle());
				this.abilityRoot.setRooted(true, this.unit, simulation);
				this.rootFinishTick = simulation.getGameTurnTick()
						+ CTimer.wholeSteps(duration);
				this.unit.setAcceptingOrders(false);
				this.unit.getUnitAnimationListener().playAnimationWithDuration(true, PrimaryTag.MORPH,
						SequenceUtils.EMPTY, duration, true);
			}
			else if (simulation.getGameTurnTick() >= this.rootFinishTick) {
				this.unit.getUnitAnimationListener().addSecondaryTag(SecondaryTag.ALTERNATE);
				this.unit.getUnitAnimationListener().playAnimation(false, PrimaryTag.STAND, SequenceUtils.EMPTY, 1.0f,
						true);
				this.unit.setAcceptingOrders(true);
				if (this.mine != null) {
					return this.entangle.takeMineAfterRooting(simulation, this.unit, this.mine);
				}
				return this.unit.pollNextOrderBehavior(simulation);
			}
		}

		return this;
	}

	@Override
	protected CBehavior updateOnInvalidTarget(final CSimulation simulation) {
		return this.unit.pollNextOrderBehavior(simulation);
	}

	@Override
	protected boolean checkTargetStillValid(final CSimulation simulation) {
		return true;
	}

	@Override
	protected void resetBeforeMoving(final CSimulation simulation) {
		// Moved away while it took root: it looks at the place again when it is back.
		this.rootStartTick = -1;
	}

	@Override
	public boolean interruptable() {
		return true;
	}

	@Override
	public CBehaviorCategory getBehaviorCategory() {
		return CBehaviorCategory.MOVEMENT;
	}

}
