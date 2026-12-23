package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorHarvest;

public interface CAbilityGoldMinable {

	int getActiveMinerCount();

	int getMiningCapacity();

	void addMiner(CBehaviorHarvest cBehaviorHarvest);

	/** Puts a worker at the end of the line for the next free place, unless it already waits. */
	void waitForPlace(CBehaviorHarvest cBehaviorHarvest);

	/** Lets the workers inside out when the mine can no longer do it in its own time. */
	void letMinersOut(CSimulation game);

	float getMiningDuration();

	int getGold();

	void setGold(int amount);

	boolean isBaseMine();
}
