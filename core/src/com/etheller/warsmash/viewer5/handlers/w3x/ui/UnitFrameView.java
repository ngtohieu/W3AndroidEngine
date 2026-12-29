package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.DestructableFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.MineWorkers;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.WorldObjectFrameState;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/**
 * What the interface needs to know of a unit or a tree that is shown on the screen (status bars, the cursor, what may
 * be selected, who controls it): taken from the frame being presented, the one the world is drawn from. Without a
 * presentation clock (the simulation runs in the frame) the unit itself is asked, as before.
 * <p>
 * Call {@link #unit} or {@link #destructable} first; it says whether there is anything to read and the other methods
 * then answer for that widget.
 */
final class UnitFrameView {
	private final War3MapViewer viewer;
	private UnitFrameState units;
	private DestructableFrameState trees;
	private int row;
	private RenderUnit liveUnit;
	private RenderWidget liveWidget;

	UnitFrameView(final War3MapViewer viewer) {
		this.viewer = viewer;
	}

	/** The frame the world and the interface are drawn from; null when there is none (off mode, before the first). */
	SimFrame presentedFrame() {
		final PresentationClock clock = this.viewer.getPresentation();
		return clock == null ? null : clock.frameBefore();
	}

	/** True when the interface reads frames of the game. */
	boolean isFrameMode() {
		return this.viewer.getPresentation() != null;
	}

	/** False when the frame has no such unit (it was made after it, or is gone). */
	boolean unit(final RenderUnit unit) {
		this.liveUnit = null;
		this.liveWidget = unit;
		this.trees = null;
		if (!isFrameMode()) {
			this.units = null;
			this.liveUnit = unit;
			return true;
		}
		final SimFrame frame = presentedFrame();
		if (frame == null) {
			return false;
		}
		this.units = frame.units;
		// the handle may still name the unit that had it before, while the peer of the new one waits for its frame
		final CUnit simulationUnit = unit.getSimulationUnit();
		this.row = this.units.indexOf(simulationUnit.getHandleId(), simulationUnit.getCreationSerial());
		return this.row >= 0;
	}

	/** Any widget the interface shows a bar over; an item has no life to show. */
	boolean widget(final RenderWidget widget) {
		if (widget instanceof RenderUnit) {
			return unit((RenderUnit) widget);
		}
		if (widget instanceof RenderDestructable) {
			return destructable((RenderDestructable) widget);
		}
		this.units = null;
		this.trees = null;
		this.liveUnit = null;
		this.liveWidget = widget;
		return true;
	}

	/** As {@link #unit} for a tree or other destructable. */
	boolean destructable(final RenderDestructable destructable) {
		this.liveUnit = null;
		this.liveWidget = destructable;
		this.units = null;
		if (!isFrameMode()) {
			this.trees = null;
			return true;
		}
		final SimFrame frame = presentedFrame();
		if (frame == null) {
			return false;
		}
		this.trees = frame.trees;
		final CDestructable simulationDestructable = destructable.getSimulationDestructable();
		this.row = this.trees.indexOf(simulationDestructable.getHandleId(), simulationDestructable.getCreationSerial());
		return this.row >= 0;
	}

	boolean isDead() {
		if (this.units != null) {
			return (this.units.flags[this.row] & UnitFrameState.DEAD) != 0;
		}
		if (this.trees != null) {
			return (this.trees.flags(this.row) & WorldObjectFrameState.DEAD) != 0;
		}
		return this.liveUnit != null ? isShownDead(this.liveUnit.getSimulationUnit())
				: this.liveWidget.getSimulationWidget().isDead();
	}

	/** As the frames say it, see {@link UnitFrameState#DEAD}. */
	private static boolean isShownDead(final CUnit unit) {
		return unit.isDead() && !unit.isMadeWithoutLife();
	}

	boolean isHidden() {
		if (this.units != null) {
			return (this.units.flags[this.row] & UnitFrameState.HIDDEN) != 0;
		}
		return this.liveUnit.getSimulationUnit().isHidden();
	}

	/** Hidden, or out of the local player's sight. */
	boolean isHiddenFromLocal() {
		if (this.units != null) {
			final int flags = this.units.flags[this.row];
			return ((flags & UnitFrameState.HIDDEN) != 0) || ((flags & UnitFrameState.VISIBLE_TO_LOCAL) == 0);
		}
		final CUnit unit = this.liveUnit.getSimulationUnit();
		return unit.isHidden() || !unit.isVisible(this.viewer.simulation, this.viewer.getLocalPlayerIndex());
	}

	/**
	 * Whether a unit that was just hidden leaves the selection, by the rule the scripts' selection has: a worker inside
	 * a mine or the building it makes stays selected; a unit in a hold (it is paused there), one the player does not
	 * control and one a spell took out of the game (the frame of its step has it no more) do not.
	 */
	boolean leavesSelection(final RenderUnit hidden) {
		if (!unit(hidden)) {
			return presentedFrame() != null;
		}
		if (!isHiddenFromLocal()) {
			return false;
		}
		if (this.units != null) {
			final int flags = this.units.flags[this.row];
			return ((flags & UnitFrameState.PAUSED) != 0) || ((flags & UnitFrameState.CONTROL_SHARED) == 0);
		}
		final CUnit unit = this.liveUnit.getSimulationUnit();
		return unit.isPaused() || unit.isRemovalPending() || unit.isRemovedFromGame() || !this.viewer.simulation.getPlayer(unit.getPlayerIndex())
				.hasAlliance(this.viewer.getLocalPlayerIndex(), CAllianceType.SHARED_CONTROL);
	}

	boolean isInvulnerable() {
		if (this.units != null) {
			return (this.units.targetClass[this.row] & UnitFrameState.TARGET_INVULNERABLE) != 0;
		}
		return this.liveWidget.getSimulationWidget().isInvulnerable();
	}

	/** Life as a fraction of the maximum. */
	float lifeRatio() {
		if (this.units != null) {
			return this.units.hpFraction[this.row];
		}
		if (this.trees != null) {
			return this.trees.life(this.row);
		}
		if (isFrameMode()) {
			return 1f;
		}
		return this.liveWidget.getSimulationWidget().getLife() / this.liveWidget.getSimulationWidget().getMaxLife();
	}

	/** The unit's owner. */
	int ownerIndex() {
		if (this.units != null) {
			return this.units.owner[this.row];
		}
		return this.liveUnit.getSimulationUnit().getPlayerIndex();
	}

	/** A structure being built or upgrading. */
	boolean isConstructingOrUpgrading() {
		if (this.units != null) {
			return (this.units.flags[this.row] & UnitFrameState.CONSTRUCTING) != 0;
		}
		return this.liveUnit.getSimulationUnit().isConstructingOrUpgrading();
	}

	boolean isBuilding() {
		if (this.units != null) {
			return (this.units.flags[this.row] & UnitFrameState.BUILDING) != 0;
		}
		return this.liveUnit.getSimulationUnit().isBuilding();
	}

	/** The local player's ally (or the local player) as the targeting rules see it. */
	boolean isAllyOfLocal() {
		if (this.units != null) {
			return (this.units.targetClass[this.row] & UnitFrameState.TARGET_ALLY) != 0;
		}
		return this.liveUnit.getSimulationUnit().isUnitAlly(localPlayer());
	}

	/** A mine that gives gold itself. */
	boolean isGoldMine() {
		if (this.units != null) {
			return this.units.landmark[this.row] == RenderUnit.LANDMARK_GOLD_MINE;
		}
		return this.liveUnit.getSimulationUnit().getGoldMineData() != null;
	}

	/** The local player's workers at the gold mine; 0 for anything else. */
	int mineWorkers() {
		if (this.units != null) {
			return this.units.mineWorkers[this.row];
		}
		return MineWorkers.count(this.viewer.simulation, this.liveUnit.getSimulationUnit(),
				this.viewer.getLocalPlayerIndex());
	}

	/** The unit's type (static data, found by the frame's type id). */
	CUnitType unitType() {
		if (this.units != null) {
			return this.viewer.simulation.getUnitData().getUnitType(new War3ID(this.units.typeId[this.row]));
		}
		return this.liveUnit.getSimulationUnit().getUnitType();
	}

	/** A hero the local player sees as one: the new hero bars are drawn for it. */
	boolean isHeroForBar() {
		if (this.units != null) {
			return (this.units.flags[this.row] & UnitFrameState.HERO_BAR) != 0;
		}
		final CUnit unit = this.liveUnit.getSimulationUnit();
		return UnitFrameState.showsHeroBar(unit.isHero() && (unit.getHeroData() != null), unit.isIllusion(),
				this.viewer.simulation.getPlayer(this.viewer.getLocalPlayerIndex())
						.hasAlliance(unit.getPlayerIndex(), CAllianceType.PASSIVE));
	}

	int heroLevel() {
		if (this.units != null) {
			return this.units.heroLevel[this.row];
		}
		return this.liveUnit.getSimulationUnit().getHeroData().getHeroLevel();
	}

	boolean hasMana() {
		if (this.units != null) {
			return (this.units.flags[this.row] & UnitFrameState.HAS_MANA) != 0;
		}
		return (this.liveUnit != null) && (this.liveUnit.getSimulationUnit().getMaximumMana() > 0);
	}

	float manaRatio() {
		if (this.units != null) {
			return this.units.manaFraction[this.row];
		}
		return this.liveUnit.getSimulationUnit().getMana() / this.liveUnit.getSimulationUnit().getMaximumMana();
	}

	/** Seen by the local player and not marked unselectable for them. */
	boolean isSelectableByLocal() {
		if (this.units != null) {
			final int flags = this.units.flags[this.row];
			return ((flags & UnitFrameState.VISIBLE_TO_LOCAL) != 0) && ((flags & UnitFrameState.SELECTABLE) != 0);
		}
		return this.liveWidget.isSelectable(this.viewer.simulation, this.viewer.getLocalPlayerIndex());
	}

	/** The local player cannot target the unit at all (Locust). */
	boolean isUntargetableByLocal() {
		if (this.units != null) {
			return (this.units.flags[this.row] & UnitFrameState.UNTARGETABLE_BY_LOCAL) != 0;
		}
		return this.liveUnit.getSimulationUnit().isUntargetableBy(this.viewer.getLocalPlayerIndex());
	}

	/** The local player gives orders to the unit: it is theirs, or its owner shares control with them. */
	boolean isControlledByLocal() {
		if (this.units != null) {
			return (this.units.owner[this.row] == this.viewer.getLocalPlayerIndex())
					|| ((this.units.flags[this.row] & UnitFrameState.CONTROL_SHARED) != 0);
		}
		final CUnit unit = this.liveUnit.getSimulationUnit();
		return (unit.getPlayerIndex() == this.viewer.getLocalPlayerIndex())
				|| sharesControlWithLocal(unit.getPlayerIndex());
	}

	/** The unit, or the player it is drawn as, shares control with the local player (the green selection cursor). */
	boolean isTeamControlShared() {
		if (this.units != null) {
			return (this.units.flags[this.row] & UnitFrameState.TEAM_CONTROL_SHARED) != 0;
		}
		final CUnit unit = this.liveUnit.getSimulationUnit();
		return sharesControlWithLocal(unit.getFakePlayerIndex()) || sharesControlWithLocal(unit.getPlayerIndex());
	}

	/** The local player is allied (passive) with the player the unit is drawn as. */
	boolean isTeamAllied() {
		if (this.units != null) {
			return (this.units.flags[this.row] & UnitFrameState.TEAM_ALLIED) != 0;
		}
		return localPlayer().hasAlliance(this.liveUnit.getSimulationUnit().getFakePlayerIndex(),
				CAllianceType.PASSIVE);
	}

	private boolean sharesControlWithLocal(final int ownerIndex) {
		return this.viewer.simulation.getPlayer(ownerIndex).hasAlliance(this.viewer.getLocalPlayerIndex(),
				CAllianceType.SHARED_CONTROL);
	}

	private CPlayer localPlayer() {
		return this.viewer.simulation.getPlayer(this.viewer.getLocalPlayerIndex());
	}
}
