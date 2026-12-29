package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/** The search field and the players menu of the map lists. */
class MapFilterTest {
	private static GameCatalog.MapEntry entry(final String path, final int players, final String name) {
		return new GameCatalog.MapEntry(path, players, name, false);
	}

	private final List<GameCatalog.MapEntry> maps = Arrays.asList(entry("Maps\\(2)Echo.w3x", 2, "Echo Isles"),
			entry("Maps\\Ladder\\(4)Ruins.w3x", 4, "Twisted Meadows"),
			entry("Maps\\Custom\\Dota\\dota6.w3x", 10, "|cffff0000Défense|r des Anciens"),
			entry("Maps\\Custom\\tower.w3x", 4, "Tower War"), entry("Maps\\Custom\\none.w3x", 0, "Nobody"));
	private final MapFolders.Folder top = MapFolders.build(this.maps,
			Collections.singletonList(new MapListCache.Skipped("Maps\\Custom\\bad.w3x", MapListCache.Problem.UNREADABLE)));
	private final MapFilter filter = new MapFilter();

	private List<String> rows(final String open) {
		final List<String> shown = new ArrayList<>();
		for (final MapFolders.Row row : this.filter.rows(this.top, this.top.find(open))) {
			shown.add(row.map != null ? row.map.name : row.kind + " " + row.title + " " + row.count);
		}
		return shown;
	}

	@Test
	void withoutAFilterTheFolderIsShownWhole() {
		assertFalse(this.filter.isActive());
		assertEquals(Arrays.asList("PATH Custom Maps -1", "PATH Custom -1", "UP null -1", "FOLDER Dota 1", "Tower War",
				"Nobody", "SKIPPED bad.w3x -1"), rows("o/custom"));
		this.filter.setText("  ");
		assertFalse(this.filter.isActive(), "spaces search for nothing");
	}

	@Test
	void aSearchFindsMapsOfAllFoldersByNameAndFileWithoutCapitalsAccentsAndColours() {
		this.filter.setText("defense  ANCIENS");
		assertEquals(Collections.singletonList("|cffff0000Défense|r des Anciens"), rows("d"));
		this.filter.setText("RUINS");
		assertEquals(Collections.singletonList("Twisted Meadows"), rows("o"), "by the file's name");
		this.filter.setText("w");
		assertEquals(5, rows("").size(), "every file ends in w3x");
		this.filter.setText("cffff");
		assertTrue(rows("").isEmpty(), "colour codes are no text");
		assertFalse(MapFilter.hasMaps(this.filter.rows(this.top, this.top)));
	}

	@Test
	void theNumberOfPlayersKeepsTheFoldersThatHoldSome() {
		this.filter.setPlayers(4);
		assertEquals(Arrays.asList("FOLDER Maps 1", "FOLDER Custom Maps 1"), rows(""));
		assertEquals(Arrays.asList("PATH Custom Maps -1", "PATH Custom -1", "UP null -1", "Tower War"),
				rows("o/custom"));
		assertFalse(MapFilter.hasMaps(this.filter.rows(this.top, this.top.find("o/custom/dota"))));
		this.filter.setText("t");
		assertEquals(Arrays.asList("Twisted Meadows", "Tower War"), rows("o"), "both together");
		this.filter.clear();
		assertFalse(this.filter.isActive());
	}

	@Test
	void theMenuOffersTheNumbersThereAre() {
		final int[] choices = this.filter.playerChoices(this.maps);
		assertArrayEquals(new int[] { 0, 2, 4, 10 }, choices);
		assertArrayEquals(new String[] { "Players", "2", "4", "10" }, MapFilter.playerLabels(choices, "Players"));
		this.filter.setPlayers(4);
		assertEquals(2, this.filter.chosenPlayers(choices));
		assertArrayEquals(new int[] { 0, 4 }, this.filter.playerChoices(Collections.emptyList()),
				"the chosen one stays although its maps are gone");
	}

	@Test
	void everyChangeIsToldOfOnce() {
		final int before = this.filter.changes();
		this.filter.setText("");
		this.filter.setPlayers(0);
		assertEquals(before, this.filter.changes());
		this.filter.setText("a");
		assertEquals(before + 1, this.filter.changes());
	}
}
