package com.etheller.warsmash.viewer5.handlers.w3x.ui.toggle;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.input.touch.HeldTouchTarget;
import com.etheller.warsmash.input.touch.TouchTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.WarsmashUI;

/** What stands between the game and its interface passes on every question, also one that has an answer by default. */
class ToggleUiPassesOnTest {
	private static Set<String> answeredByDefault(final Class<?> asked, final Class<?> between)
			throws NoSuchMethodException {
		final Set<String> names = new TreeSet<>();
		for (final Method method : asked.getMethods()) {
			if (method.isDefault()
					&& between.getMethod(method.getName(), method.getParameterTypes()).getDeclaringClass().isInterface()) {
				names.add(method.getName());
			}
		}
		return names;
	}

	@Test
	void theToggledInterfaceAnswersItself() throws NoSuchMethodException {
		assertEquals(Collections.emptySet(), answeredByDefault(WarsmashUI.class, MeleeToggleUI.class));
	}

	@Test
	void theHeldTouchTargetAsksTheGame() throws NoSuchMethodException {
		assertEquals(Collections.emptySet(), answeredByDefault(TouchTarget.class, HeldTouchTarget.class));
	}
}
