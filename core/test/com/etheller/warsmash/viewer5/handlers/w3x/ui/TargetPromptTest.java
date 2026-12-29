package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityView;

class TargetPromptTest {
	private final CAbilityView spell = (CAbilityView) java.lang.reflect.Proxy.newProxyInstance(
			CAbilityView.class.getClassLoader(), new Class<?>[] { CAbilityView.class }, (p, m, a) -> null);

	@Test
	void aCommandWaitingForItsTargetAsksForOne() {
		assertTrue(MeleeUIMessages.asksForTarget(this.spell, false, false));
	}

	@Test
	void nothingIsAskedWithoutACommandWhileAnItemMovesOrWhileAButtonAims() {
		assertFalse(MeleeUIMessages.asksForTarget(null, false, false));
		assertFalse(MeleeUIMessages.asksForTarget(this.spell, true, false));
		assertFalse(MeleeUIMessages.asksForTarget(this.spell, false, true));
	}
}
