package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.iterstructs;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.integercallbacks.ABIntegerCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;

public class ABUnitComparator implements Comparator<CUnit> {
	
	private CSimulation game;
	private CUnit caster;
	private Map<String, Object> localStore;
	private int castId;
	private ABIntegerCallback comparison;

	public ABUnitComparator(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
			final int castId, ABIntegerCallback comparison) {
		this.game = game;
		this.caster = caster;
		this.localStore = localStore;
		this.castId = castId;
		this.comparison = comparison;
	}

	@Override
	public int compare(CUnit o1, CUnit o2) {
		final int v = compareKept(o1, o2);
		forgetUnits();
		return v;
	}

	/** Sorts the units; the two under comparison leave the store once, at the end. */
	public void sort(final List<CUnit> units) {
		units.sort(this::compareKept);
		forgetUnits();
	}

	private int compareKept(final CUnit o1, final CUnit o2) {
		this.localStore.put(ABLocalStoreKeys.COMPUNIT1, o1);
		this.localStore.put(ABLocalStoreKeys.COMPUNIT2, o2);
		return this.comparison.callback(this.game, this.caster, this.localStore, this.castId);
	}

	private void forgetUnits() {
		this.localStore.remove(ABLocalStoreKeys.COMPUNIT1);
		this.localStore.remove(ABLocalStoreKeys.COMPUNIT2);
	}

}
