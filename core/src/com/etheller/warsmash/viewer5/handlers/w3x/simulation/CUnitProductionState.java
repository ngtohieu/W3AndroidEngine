package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedTransient;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;

final class CUnitProductionState {
	boolean constructing = false;
	boolean constructingPaused = false;
	War3ID upgradeIdType = null;
	final List<War3ID> upgradedFromTypeIds = new ArrayList<>();
	float constructionProgress;
	/** The life lost to damage since the running construction or upgrade began. */
	float constructionDamage;
	/** The seconds a structure made by an item takes to build instead of its unit type's build time; 0 for none. */
	float buildTimeOverride;
	/**
	 * The progress the construction can still make at the speed it was given last: 0 until the next step gives it anew,
	 * also in games saved before this was counted, and below 0 once it has run out.
	 */
	float progressLeft;
	/** A script set the construction to its end while nobody built it; it is finished once the work goes on. */
	boolean endWaitsForWork;
	CUnit worker;
	boolean workerInside;
	/** The units inside for the sacrifices of the queue, in its order; empty in games saved before there could be two. */
	final List<CUnit> sacrifices = new ArrayList<>();
	final War3ID[] buildQueue = new War3ID[WarsmashConstants.BUILD_QUEUE_SIZE];
	final CUnit.QueueItemType[] buildQueueTypes = new CUnit.QueueItemType[WarsmashConstants.BUILD_QUEUE_SIZE];
	final boolean[] buildQueueHeroToken = new boolean[WarsmashConstants.BUILD_QUEUE_SIZE];
	/**
	 * For each research of the queue one more than the level its price was that of, else 0; null before the first
	 * research. In games saved before this was kept a cancelled one pays back the price of the present level.
	 */
	int[] buildQueueLevelPaid;
	boolean queuedUnitFoodPaid = false;
	/** While the finish events of the front item run: its count is settled and its food is that of the finished unit. */
	boolean queueFrontFinished;
	/** The queue item or upgrade that is there already but not paid for: its food just runs the events of the player. */
	@SavedTransient
	transient War3ID unpaidItem;
	AbilityTarget rallyPoint;
	boolean constructionConsumesWorker;
}
