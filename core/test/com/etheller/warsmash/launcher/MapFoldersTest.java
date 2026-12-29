package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.InputStream;
import java.io.IOException;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

/** The map lists by folder: the tree of the sources' folders, the open folder's view, counts and the fallback. */
class MapFoldersTest {
	private static GameCatalog.MapEntry entry(final String path, final int players) {
		return new GameCatalog.MapEntry(path, players, path.substring(path.lastIndexOf('\\') + 1), false);
	}

	private static List<GameCatalog.MapEntry> sample() {
		return Arrays.asList(entry("Maps\\Top.w3x", 2), entry("Maps\\FrozenThrone\\Ladder\\Echo.w3x", 2),
				entry("Maps\\frozenthrone\\Ladder\\Twisted.w3x", 4), entry("Maps\\Download\\x.w3x", 6),
				entry("Maps\\Custom\\Dota\\Dota.w3x", 10), entry("Maps\\Custom\\a.w3x", 2),
				entry("Maps\\Melee\\m.w3x", 2));
	}

	private static List<String> describe(final List<MapFolders.Row> rows) {
		final List<String> shown = new ArrayList<>();
		for (final MapFolders.Row row : rows) {
			switch (row.kind) {
			case PATH:
				shown.add("path " + row.indent + " " + row.title);
				break;
			case UP:
				shown.add("up " + row.target);
				break;
			case FOLDER:
				shown.add("folder " + row.title + " " + row.count + " " + row.target);
				break;
			case MAP:
				shown.add("map " + row.map.path);
				break;
			default:
				shown.add("skipped " + row.title);
			}
		}
		return shown;
	}

	@Test
	void theTopHoldsTheGameDataThenTheOwnMapsAndFoldersDifferingInCaseAreOne() {
		final MapFolders.Folder top = MapFolders.build(sample(), null);
		assertEquals(Arrays.asList("d", "o"), Arrays.asList(top.subs.get(0).id, top.subs.get(1).id));
		assertEquals(Arrays.asList("folder Maps 4 d", "folder Custom Maps 3 o"),
				describe(MapFolders.view(top, MapFolders::all)));
		final MapFolders.Folder data = top.find("d");
		assertEquals(Arrays.asList("Download", "FrozenThrone"), Arrays.asList(data.subs.get(0).title(), data.subs.get(1).title()));
		assertEquals(2, top.find("d/frozenthrone/ladder").maps.size());
		assertEquals("o/custom/dota", top.find("o/custom/dota").id);
	}

	@Test
	void theChosenMapStaysWhenAnotherIsDeletedAndIsItsNeighbourWhenItIsDeletedItself() {
		final List<GameCatalog.MapEntry> maps = Arrays.asList(entry("Maps\\Top.w3x", 2), entry("Maps\\Custom\\a.w3x", 2),
				entry("Maps\\Custom\\Dota\\Dota.w3x", 10), entry("Maps\\Custom\\b.w3x", 2),
				new GameCatalog.MapEntry("Maps\\Custom\\broken.w3x", 2, "broken", false, MapIssue.MISSING),
				entry("Maps\\Custom\\c.w3x", 2));
		assertEquals("Maps\\Top.w3x", MapFolders.chosenAfter(maps, "Maps\\Custom\\b.w3x", "Maps\\Top.w3x"));
		assertNull(MapFolders.chosenAfter(maps, "Maps\\Custom\\b.w3x", null));
		assertEquals("Maps\\Custom\\b.w3x",
				MapFolders.chosenAfter(maps, "Maps\\Custom\\a.w3x", "Maps\\Custom\\a.w3x"));
		assertEquals("Maps\\Custom\\c.w3x",
				MapFolders.chosenAfter(maps, "Maps\\Custom\\b.w3x", "Maps\\Custom\\b.w3x"));
		assertEquals("Maps\\Custom\\b.w3x",
				MapFolders.chosenAfter(maps, "Maps\\Custom\\c.w3x", "Maps\\Custom\\c.w3x"));
		assertNull(MapFolders.chosenAfter(maps, "Maps\\Custom\\Dota\\Dota.w3x", "Maps\\Custom\\Dota\\Dota.w3x"));
	}

	@Test
	void theOpenFolderShowsItsWayUpFoldersThenMaps() {
		final MapFolders.Folder top = MapFolders.build(sample(), null);
		assertEquals(Arrays.asList("path 0 Maps", "up ", "folder Download 1 d/download",
				"folder FrozenThrone 2 d/frozenthrone", "map Maps\\Top.w3x"),
				describe(MapFolders.view(top.find("d"), MapFolders::all)));
		assertEquals(Arrays.asList("path 0 Maps", "path 1 FrozenThrone", "path 2 Ladder", "up d/frozenthrone",
				"map Maps\\FrozenThrone\\Ladder\\Echo.w3x", "map Maps\\frozenthrone\\Ladder\\Twisted.w3x"),
				describe(MapFolders.view(top.find("d/frozenthrone/ladder"), MapFolders::all)));
	}

	@Test
	void countsFollowTheFilterAndFoldersWithNothingToShowAreLeftOut() {
		final MapFolders.Folder top = MapFolders.build(sample(), null);
		final List<String> rows = describe(MapFolders.view(top.find("d"), map -> map.players >= 4));
		assertEquals(Arrays.asList("path 0 Maps", "up ", "folder Download 1 d/download",
				"folder FrozenThrone 1 d/frozenthrone"), rows);
		assertEquals(Arrays.asList("folder Maps 2 d", "folder Custom Maps 1 o"),
				describe(MapFolders.view(top, map -> map.players >= 4)));
		assertEquals(Arrays.asList("folder Custom Maps 1 o"), describe(MapFolders.view(top, map -> map.players >= 10)));
	}

	@Test
	void filesThatAreNotMapsLieInTheirFolderAndKeepItInTheTree() {
		final List<MapListCache.Skipped> skipped = Arrays.asList(
				new MapListCache.Skipped("Maps\\Custom\\Bad\\bad.w3x", MapListCache.Problem.UNREADABLE));
		final MapFolders.Folder top = MapFolders.build(sample(), skipped);
		assertEquals(Arrays.asList("path 0 Custom Maps", "path 1 Custom", "path 2 Bad", "up o/custom", "skipped bad.w3x"),
				describe(MapFolders.view(top.find("o/custom/bad"), map -> false)));
		assertEquals(Arrays.asList("path 0 Custom Maps", "path 1 Custom", "up o", "folder Bad 0 o/custom/bad"),
				describe(MapFolders.view(top.find("o/custom"), map -> map.players > 100)));
	}

	@Test
	void aFolderThatIsGoneOpensTheTopAndNothingKeptOpensTheChosenMapsFolder() {
		final MapFolders.Folder top = MapFolders.build(sample(), null);
		assertSame(top, MapFolders.open(top, "d/removed", "Maps\\Custom\\a.w3x"));
		assertSame(top, MapFolders.open(top, "", "Maps\\Custom\\a.w3x"));
		assertEquals("o/custom", MapFolders.open(top, null, "Maps\\Custom\\a.w3x").id);
		assertEquals("d/frozenthrone/ladder", MapFolders.open(top, null, "Maps/FrozenThrone/Ladder/Echo.w3x").id);
		assertSame(top, MapFolders.open(top, null, null));
		assertSame(top, MapFolders.open(top, null, "Maps\\Gone\\x.w3x"));
		assertNotNull(MapFolders.open(top, "o/custom/dota", null));
		assertNull(top.find("o/nothing"));
	}

	@Test
	void idsAreStableAcrossRebuildsAndDeepFoldersAreFoldedAtTheDepthCap() {
		assertEquals(MapFolders.build(sample(), null).find("o/custom/dota").id,
				MapFolders.build(sample(), null).find("o/custom/dota").id);
		final StringBuilder deep = new StringBuilder("Maps\\Custom");
		for (int i = 0; i < 12; i++) {
			deep.append("\\f").append(i);
		}
		final MapFolders.Folder top = MapFolders.build(Arrays.asList(entry(deep + "\\deep.w3x", 2)), null);
		MapFolders.Folder folder = top;
		int levels = 0;
		while (!folder.subs.isEmpty()) {
			folder = folder.subs.get(0);
			levels++;
		}
		// The own top counts as a level, the folders below it as many as the cap allows.
		assertEquals(1 + MapFolders.MAX_DEPTH, levels);
		assertEquals(1, folder.maps.size());
		assertEquals(folder.id, MapFolders.idOf(deep + "\\deep.w3x"));
	}

	@Test
	void aFolderThatIsGoneOpensTheOneItLayIn() {
		final MapFolders.Folder top = MapFolders.build(sample(), null);
		assertEquals("o/custom", MapFolders.open(top, "o/custom/downloaded", null).id);
		assertEquals("o/custom", MapFolders.open(top, "o/custom/downloaded/pack", null).id);
	}

	@Test
	void anEmptyListHasNoFolders() {
		final MapFolders.Folder top = MapFolders.build(new ArrayList<GameCatalog.MapEntry>(), null);
		assertEquals(0, MapFolders.view(top, MapFolders::all).size());
		assertSame(top, MapFolders.open(top, "o/custom", null));
	}

	/** A tree read before the language was changed names its top folders in the new one. */
	@Test
	void theTopFoldersAreNamedInTheLaunchersLanguage() throws IOException {
		final MapFolders.Folder top = MapFolders.build(sample(), null);
		try (InputStream in = new FileInputStream("../android/res/values-de/strings.xml")) {
			LauncherText.use(new LauncherStrings(in));
		}
		try {
			final List<String> titles = new ArrayList<>();
			for (final MapFolders.Row row : MapFolders.view(top, MapFolders::all)) {
				titles.add(row.title);
			}
			assertEquals(Arrays.asList("Karten", "Eigene Karten"), titles);
			assertEquals("Eigene Karten\\Melee", MapSections.title("Maps\\Melee\\a.w3x"));
		}
		finally {
			LauncherText.use((LauncherText.Source) null);
		}
	}
}
