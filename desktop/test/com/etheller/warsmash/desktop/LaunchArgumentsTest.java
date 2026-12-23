package com.etheller.warsmash.desktop;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.Test;

class LaunchArgumentsTest {
	private static void assertSplit(final String line, final String... arguments) {
		assertArrayEquals(arguments, LaunchArguments.of(new String[] { LaunchArguments.LINE, line }), line);
	}

	@Test
	void aPathKeepsItsBlanks() {
		for (final String option : new String[] { "-loadfile", "-replay", "-ini" }) {
			assertSplit("-window " + option + " Maps\\(4) Lost  Temple.w3x -nolog", "-window", option,
					"Maps\\(4) Lost  Temple.w3x", "-nolog");
			assertSplit(option + " /my games/a - b.w3x ", option, "/my games/a - b.w3x");
		}
		assertSplit("-loadfile Dracula's Map.w3x -ini my own.ini", "-loadfile", "Dracula's Map.w3x", "-ini",
				"my own.ini");
	}

	@Test
	void quotesHoldAValueTogether() {
		assertSplit("-loadfile \"Maps\\a -b c.w3x\" -window", "-loadfile", "Maps\\a -b c.w3x", "-window");
		assertSplit("-ini 'my own.ini'  -loadfile 'Dracula's Map.w3x'", "-ini", "my own.ini", "-loadfile",
				"Dracula's Map.w3x");
		assertSplit("-loadfile 'n Map.w3x", "-loadfile", "'n Map.w3x");
	}

	@Test
	void theOtherArgumentsAreAsBefore() {
		assertSplit("");
		assertSplit("-window -ini warsmash.local.ini", "-window", "-ini", "warsmash.local.ini");
		assertSplit("  -glue -mission 3 -speed -2.5 ", "-glue", "-mission", "3", "-speed", "-2.5");
		assertSplit("warsmash.ini", "warsmash.ini");
		final String[] own = { "-loadfile", "My map.w3x", "-window" };
		assertSame(own, LaunchArguments.of(own));
	}

	/** The tasks have to hand the line over whole; what they split themselves cannot be put together again. */
	@Test
	void theTasksPassTheLineWhole() throws Exception {
		Path script = Paths.get("build.gradle");
		if (!Files.isDirectory(Paths.get("src/com/etheller/warsmash/desktop"))) {
			script = Paths.get("desktop/build.gradle");
		}
		final String text = new String(Files.readAllBytes(script), StandardCharsets.UTF_8);
		assertEquals(3, text.split("args \"-args\", cmdargs", -1).length);
		assertEquals(-1, text.indexOf("cmdargs.split"));
	}
}
