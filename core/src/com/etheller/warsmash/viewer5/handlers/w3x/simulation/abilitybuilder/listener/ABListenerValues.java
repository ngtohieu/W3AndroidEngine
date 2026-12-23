package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener;

import java.util.Map;

/**
 * A listener lays the values of its call into the store of the ability for its actions to read. What an action does may
 * call it again, or another listener of the same ability, before it is through (a script hits the unit once more), so
 * each call leaves the store as it found it.
 */
final class ABListenerValues {
	private ABListenerValues() {
	}

	/** Ends the value of a call; before is what stood there when the call laid it down, or null. */
	static void takeBack(final Map<String, Object> localStore, final String key, final Object before) {
		if (before == null) {
			localStore.remove(key);
		}
		else {
			localStore.put(key, before);
		}
	}
}
