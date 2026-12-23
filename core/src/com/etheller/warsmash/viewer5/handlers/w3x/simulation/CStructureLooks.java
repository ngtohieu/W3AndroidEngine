package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;

/**
 * Spreads the walks that creeps ask about over the steps: once a step has done its share of the searching, the creeps
 * that still need an answer wait in the order they asked. A save keeps the ones that wait.
 */
final class CStructureLooks {
	/** The cells and points a step asks the pathing grid about before the creeps have to wait. */
	static final int WORK_PER_STEP = 2000;

	/** The same for the ways to units; one search of them all takes several times as much, which the next steps make up for. */
	static final int UNIT_WORK_PER_STEP = 250;

	private final List<CUnit> waiting = new ArrayList<>();
	/** The creeps whose ways to units are still to be searched, or searched again since the ground changed. */
	private final List<CUnit> waitingForUnitWays = new ArrayList<>();
	private int unitWorkLeft = UNIT_WORK_PER_STEP;
	/** What the running step has left; the next one starts with its full share. */
	private int workLeft = WORK_PER_STEP;
	private boolean answering;
	@SavedTransient
	private transient CStructureWalk walk;
	@SavedTransient
	private transient CCreepStructures.Search search;

	/** Not saved, so a loaded game has none at first. */
	private CStructureWalk walk() {
		if (this.walk == null) {
			this.walk = new CStructureWalk();
		}
		return this.walk;
	}

	CCreepStructures.Search search() {
		if (this.search == null) {
			this.search = new CCreepStructures.Search();
		}
		return this.search;
	}

	/** Null if it is not known yet and this step may not search for it. */
	Boolean isWalkShort(final CSimulation game, final CUnit creep, final CUnit target) {
		if (!target.isBuilding()) {
			return isWalkToUnitShort(game, creep, target);
		}
		final boolean maySearch = (this.workLeft > 0) && (this.answering || this.waiting.isEmpty());
		final Boolean isShort = walk().isShort(game.getPathingGrid(), creep, target, maySearch);
		this.workLeft -= walk().takeWork();
		return isShort;
	}

	/** From the ways the creep knows; those the ground has changed since are good until it is its turn again. */
	private boolean isWalkToUnitShort(final CSimulation game, final CUnit creep, final CUnit unit) {
		final PathingGrid grid = game.getPathingGrid();
		if (!creep.acquisition.unitWaysAwaited && walk().needsUnitWays(grid, creep, unit)) {
			if (this.waitingForUnitWays.isEmpty() && (this.unitWorkLeft > 0)) {
				this.unitWorkLeft -= walk().searchUnitWays(grid, creep);
			}
			else {
				creep.acquisition.unitWaysAwaited = true;
				this.waitingForUnitWays.add(creep);
			}
		}
		return walk().isShortToUnit(grid, creep, unit);
	}

	/** What the creep knows of the walks round it, null if nothing yet. */
	CStructureWalk.Answers answersFor(final CSimulation game, final CUnit creep) {
		return creep.acquisition.structureWalks == null ? null : walk().answersFor(game.getPathingGrid(), creep);
	}

	/** As the look at a unit would find, if it can be told without changing who waits. */
	boolean isWalkToUnitTooLong(final CSimulation game, final CStructureWalk.Answers known, final CUnit unit,
			final boolean waits) {
		return walk().isTooLong(game.getPathingGrid(), known, unit, waits);
	}

	private void searchUnitWays(final CSimulation game) {
		this.unitWorkLeft = Math.min(this.unitWorkLeft + UNIT_WORK_PER_STEP, UNIT_WORK_PER_STEP);
		int searched = 0;
		while ((searched < this.waitingForUnitWays.size()) && (this.unitWorkLeft > 0)) {
			final CUnit creep = this.waitingForUnitWays.get(searched++);
			creep.acquisition.unitWaysAwaited = false;
			if (!creep.isDead() && !creep.isRemovedFromGame() && !creep.isNaturallyAsleep()
					&& CUnitAcquisition.seesStructuresFarAway(game, creep)) {
				this.unitWorkLeft -= walk().searchUnitWays(game.getPathingGrid(), creep);
			}
		}
		this.waitingForUnitWays.subList(0, searched).clear();
	}

	void await(final CUnit creep) {
		creep.acquisition.structureWalksAwaited = true;
		this.waiting.add(creep);
	}

	/** At the start of a step: works out what the creeps that waited longest asked for. */
	void update(final CSimulation game) {
		this.workLeft = WORK_PER_STEP;
		searchUnitWays(game);
		if (this.waiting.isEmpty()) {
			return;
		}
		this.answering = true;
		int answered = 0;
		while ((answered < this.waiting.size()) && answer(game, this.waiting.get(answered))) {
			answered++;
		}
		if (answered == 0) {
			// More structures than a whole step searches for: the rest comes when it is its turn again, so that it does not
			// keep the others waiting.
			this.waiting.add(this.waiting.get(answered++));
		}
		this.waiting.subList(0, answered).clear();
		this.answering = false;
	}

	private boolean answer(final CSimulation game, final CUnit creep) {
		final boolean looks = !creep.isDead() && !creep.isRemovedFromGame()
				&& CUnitAcquisition.seesStructuresFarAway(game, creep);
		if (looks) {
			final boolean known = search().run(game, creep);
			search().forget();
			if (!known) {
				return false;
			}
		}
		creep.acquisition.structureWalksAwaited = false;
		creep.acquisition.structureWalksCame = looks;
		if (looks && creep.isIdleForAttack()) {
			creep.acquisition.nextIdleAcquireScanTick = Math.min(creep.acquisition.nextIdleAcquireScanTick,
					game.getGameTurnTick());
		}
		return true;
	}
}
