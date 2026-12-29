package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;

public interface CBuff extends CAliasedLevelingAbility {
	float getDurationRemaining(CSimulation game, CUnit unit);

	float getDurationMax();

	boolean isTimedLifeBar();
	
	boolean isLeveled();
	
	boolean isPositive();
	
	boolean isDispellable();

	boolean isHero();

	boolean isPhysical();

	boolean isMagic();

	boolean isAura();

	/** What scripts are told, where it differs from what dispels go by. */
	default boolean isCountedAsMagic() {
		return isMagic();
	}

	default boolean isAutoDispelled() {
		return isDispellable();
	}

	String getVisibilityGroup();

	CAbility getSourceAbility();
	
	CUnit getSourceUnit();
	
}
