package com.etheller.warsmash.viewer5.handlers.w3x.simulation.util;

/** For a target check whose reason nobody asks for, only its answer. It keeps nothing, so one is enough for all. */
public final class IgnoringAbilityTargetCheckReceiver<TARGET_TYPE> implements AbilityTargetCheckReceiver<TARGET_TYPE> {
	private static final IgnoringAbilityTargetCheckReceiver<?> INSTANCE = new IgnoringAbilityTargetCheckReceiver<>();

	private IgnoringAbilityTargetCheckReceiver() {
	}

	@SuppressWarnings("unchecked")
	public static <T> IgnoringAbilityTargetCheckReceiver<T> getInstance() {
		return (IgnoringAbilityTargetCheckReceiver<T>) INSTANCE;
	}

	@Override
	public void targetOk(final TARGET_TYPE target) {
	}

	@Override
	public void notAnActiveAbility() {
	}

	@Override
	public void orderIdNotAccepted() {
	}

	@Override
	public void targetCheckFailed(final String commandStringErrorKey) {
	}
}
