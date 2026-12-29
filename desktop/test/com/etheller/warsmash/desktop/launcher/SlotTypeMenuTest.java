package com.etheller.warsmash.desktop.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.launcher.CustomGame;
import com.etheller.warsmash.launcher.GameCatalog;
import com.etheller.warsmash.launcher.TestMaps;

class SlotTypeMenuTest {
	private static final String[] TYPES = { "Open", "Closed", "Easy", "Normal", "Insane" };

	private final CustomGame lobby = new CustomGame();

	private GameCatalog.MapDetails map(final boolean fixed, final int... types) {
		final GameCatalog.MapDetails details = TestMaps.withSlots(fixed, types);
		this.lobby.chooseSlots(details);
		return details;
	}

	@Test
	void aSlotThatBecomesAComputerGetsAFreeColour() {
		final GameCatalog.MapDetails details = map(false, 1, 1, 1);
		this.lobby.slotColors[2] = this.lobby.colorOf(details, 0);
		SlotTypeMenu.choose(this.lobby, details, 2, CustomGame.SLOT_COMPUTER_NORMAL);
		assertEquals(CustomGame.SLOT_COMPUTER_NORMAL, this.lobby.slotTypes[2]);
		assertNotEquals(this.lobby.colorOf(details, 0), this.lobby.colorOf(details, 2));
		assertNotEquals(this.lobby.colorOf(details, 1), this.lobby.colorOf(details, 2));
	}

	@Test
	void theirNameInAnotherUserSlotMovesThePlayerThere() {
		final GameCatalog.MapDetails details = map(false, 1, 1, 1);
		assertArrayEquals(new String[] { "Open", "Closed", "Easy", "Normal", "Insane", "Jaina" },
				SlotTypeMenu.items(this.lobby, details, 2, TYPES, "Jaina"));
		this.lobby.slotRaces[0] = 3;
		this.lobby.slotTeams[0] = 1;
		final int team = this.lobby.slotTeams[2];
		final int colour = this.lobby.colorOf(details, 2);
		SlotTypeMenu.choose(this.lobby, details, 2, TYPES.length);
		assertEquals(CustomGame.SLOT_OPEN, this.lobby.slotTypes[0]);
		assertEquals(CustomGame.SLOT_YOU, this.lobby.slotTypes[2]);
		assertEquals(3, this.lobby.slotRaces[2]);
		// The team and the colour are those of the new slot.
		assertEquals(team, this.lobby.slotTeams[2]);
		assertEquals(colour, this.lobby.colorOf(details, 2));
	}

	@Test
	void aComputerOfTheMapCannotBeTaken() {
		final GameCatalog.MapDetails details = map(true, 1, 1, 2);
		assertArrayEquals(TYPES, SlotTypeMenu.items(this.lobby, details, 2, TYPES, "Jaina"));
		assertEquals(TYPES.length + 1, SlotTypeMenu.items(this.lobby, details, 1, TYPES, "Jaina").length);
	}
}
