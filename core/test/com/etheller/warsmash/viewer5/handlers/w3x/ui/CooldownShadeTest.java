package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.etheller.warsmash.datasources.DataSource;

/** The cooldown sweep of the game data that have it in navy is shaded to the translucent black of the others. */
class CooldownShadeTest {
	private static DataSource with(final String... files) {
		final List<String> present = Arrays.asList(files);
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[] { DataSource.class },
				(proxy, method, arguments) -> present.contains(arguments[0]));
	}

	@Test
	void onlyTheNavyTextureIsShaded() {
		final String texture = "UI\\Feedback\\Cooldown\\cooldown";
		final Color shade = CommandCardIcon.sweepShade(with(texture + ".dds"));
		assertEquals(0, shade.r + shade.g + shade.b, 0);
		assertEquals(153 / 255f, shade.a * (233 / 255f), 0.01f);
		assertNull(CommandCardIcon.sweepShade(with(texture + ".blp")));
		assertNull(CommandCardIcon.sweepShade(with(texture + ".blp", texture + ".dds")));
	}
}
