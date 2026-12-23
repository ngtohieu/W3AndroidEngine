package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class MapScriptExceptionTest {
	@AfterEach
	void leaveTheWords() {
		LauncherText.use((LauncherText.Source) null);
	}

	@Test
	void thePlayerReadsTheSentenceInTheLaunchersLanguageAndTheScriptsErrorAsItIs() throws IOException {
		try (FileInputStream in = new FileInputStream(new File("../android/res/values-de/strings.xml"))) {
			LauncherText.use(new LauncherStrings(in));
		}
		final MapScriptException failure = new MapScriptException(new IllegalStateException("line 12: 100% wrong %s"));
		assertEquals("Das Skript der Karte lässt sich nicht kompilieren: line 12: 100% wrong %s",
				GameResult.describeFailure(new IOException("while loading", failure)));
		assertEquals("The map's script does not compile: line 12: 100% wrong %s", failure.getMessage());
	}
}
