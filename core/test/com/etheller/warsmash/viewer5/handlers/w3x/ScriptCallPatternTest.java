package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;

import org.junit.jupiter.api.Test;

/** Looking for the names first finds exactly what the pattern finds on the whole script. */
class ScriptCallPatternTest {
	private static final ScriptCallPattern[] PATTERNS = { MapViewerPrewarm.SCRIPT_LABEL_SOUND,
			MapViewerPrewarm.SCRIPT_FILE_SOUND, MapViewerPrewarm.SCRIPT_PRELOADER, MapViewerPrewarm.SCRIPT_SKY_MODEL,
			MapViewerPrewarm.SCRIPT_EFFECT_MODEL, MapViewerPrewarm.SCRIPT_LABEL_PARAMETERS,
			MapViewerPrewarm.SCRIPT_LABEL_CREATE, MapViewerPrewarm.SCRIPT_UNIT_CREATION,
			MapViewerPrewarm.SCRIPT_ITEM_CREATION, MapViewerPrewarm.SCRIPT_DESTRUCTABLE_CREATION };
	private static final String[] PIECES = { "SetAmbientDaySound", "SetAmbientNightSound", "CreateMIDISound",
			"CreateSound", "CreateSoundFilenameWithLabel", "Preloader", "Preload", "SetSkyModel", "AddSpecialEffect",
			"AddSpecialEffectTarget", "SetSoundParamsFromLabel", "CreateSoundFromLabel", "CreateUnit", "CreateNUnits",
			"BlzCreateUnitWithSkin", "UnitPoolAddUnitType", "ReplaceUnitBJ", "CreateCorpse", "CreateItem",
			"BlzCreateItemWithSkin", "CreateDestructable", "CreateDeadDestructableZ", "BlzCreateDestructable", "(", "(",
			"(", "(", "\"", "\"", "\"", "\"a\\\\b.mdl\"", "\"a.mdx\"", ".mdl", "\\", ",", ")", " ", " ", "\n", "\r", "_",
			"x", "\u00e4", "x, " };

	@Test
	void findsWhatThePatternFindsOnTheWholeScript() {
		final Random random = new Random(11);
		int matches = 0;
		for (int i = 0; i < 4000; i++) {
			final StringBuilder script = new StringBuilder();
			for (int k = random.nextInt(60); k > 0; k--) {
				final String piece = PIECES[random.nextInt(PIECES.length)];
				// some pieces reach past the first window of the search
				final int times = random.nextInt(40) == 0 ? 300 : 1;
				for (int t = 0; t < times; t++) {
					script.append(piece);
				}
			}
			for (final ScriptCallPattern pattern : PATTERNS) {
				final List<String> expected = whole(pattern, script.toString());
				assertEquals(expected, byName(pattern, script.toString()));
				matches += expected.size();
			}
		}
		assertTrue(matches > 2000, "the scripts hold calls: " + matches);
	}

	private static List<String> whole(final ScriptCallPattern pattern, final String script) {
		final List<String> found = new ArrayList<>();
		final Matcher matcher = pattern.getPattern().matcher(script);
		while (matcher.find()) {
			found.add(matcher.end() + (matcher.groupCount() > 0 ? matcher.group(1) : ""));
		}
		return found;
	}

	private static List<String> byName(final ScriptCallPattern pattern, final String script) {
		final List<String> found = new ArrayList<>();
		final ScriptCallPattern.Matches matcher = pattern.matcher(script);
		while (matcher.find()) {
			found.add(matcher.end() + (pattern.getPattern().matcher("").groupCount() > 0 ? matcher.group(1) : ""));
		}
		return found;
	}
}
