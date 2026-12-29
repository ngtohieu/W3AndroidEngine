package com.etheller.warsmash.datasources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;
import java.util.Locale;

import org.junit.jupiter.api.Test;

/**
 * Paths are named for the storage in one pass; every path must come out as the three string passes it replaced made it.
 */
class CascDataSourceTest {
	private static final String[] PATHS = { "", "a", "A", "units\\human\\footman\\footman.mdx",
			"Units/Human/Footman/Footman.MDX", "UI:Glues:MainMenu.fdf", "ui/FrameDef\\mixed:Separators.toc",
			"ReplaceableTextures\\CommandButtons\\BTNFootman.blp", "war3map.j", "Scripts\\Common.J", "\\leading",
			"trailing\\", "//", "::", "Zz@[`{", "İstanbul\\Dotted.mdx", "UI\\Ärger.blp",
			"K\\Kelvin.mdx", "café/Menu:Item", "dir\\😀.blp" };

	@Test
	void normalisedPathsAreTheOnesTheOldChainMade() {
		for (final String path : PATHS) {
			final String expected = path.toLowerCase(Locale.US).replace('/', '\\').replace(':', '\\');
			assertEquals(expected, CascDataSource.normalizePath(path), path);
		}
	}

	@Test
	void anAlreadyNormalPathIsNotCopied() {
		final String path = "units\\human\\footman\\footman.mdx";
		assertSame(path, CascDataSource.normalizePath(path));
	}

	private static String layers(final String prefixes, final String... listed) {
		final StringBuilder layers = new StringBuilder();
		for (final PathIndex.Prefix layer : CascDataSource.layers(prefixes.split(","),
				new PathIndex(Arrays.asList(listed)))) {
			layers.append(layers.length() == 0 ? "" : ",").append(layer.text);
		}
		return layers.toString();
	}

	private static final String ENGLISH = "war3.w3mod\\_locales\\enus.w3mod,war3.w3mod\\_deprecated.w3mod,war3.w3mod";
	private static final String GERMAN_FIRST = "war3.w3mod\\_locales\\deDE.w3mod," + ENGLISH;

	@Test
	void aStorageOfArchivesReadsTheChosenLanguageThenItsOwnThenTheRest() {
		assertEquals("dede-war3local.mpq,enus-war3local.mpq,war3.mpq,deprecated.mpq",
				layers(GERMAN_FIRST, "war3.mpq\\units\\unitdata.slk"));
		assertEquals("enus-war3local.mpq,war3.mpq,deprecated.mpq", layers(ENGLISH, "War3.mpq\\Units\\UnitData.slk"));
		assertEquals("enus-war3local.mpq,war3.mpq",
				layers("war3.w3mod,war3.w3mod\\_locales\\enus.w3mod", "war3.mpq\\units\\unitdata.slk"));
	}

	@Test
	void theLayersStayAsGivenForAnyOtherStorage() {
		assertEquals(GERMAN_FIRST, layers(GERMAN_FIRST, "war3.w3mod\\units\\unitdata.slk"));
		// A storage that has both is read by its newer layout.
		assertEquals(GERMAN_FIRST, layers(GERMAN_FIRST, "war3.mpq\\units\\unitdata.slk",
				"war3.w3mod\\units\\unitdata.slk"));
		assertEquals(GERMAN_FIRST, layers(GERMAN_FIRST, "other\\file.txt"));
		assertEquals("enus-war3local.mpq,war3.mpq",
				layers("enus-war3local.mpq,war3.mpq", "war3.mpq\\units\\unitdata.slk"));
	}
}
