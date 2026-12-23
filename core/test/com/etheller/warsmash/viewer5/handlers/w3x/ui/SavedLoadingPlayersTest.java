package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ai.AIDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapControl;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CRaceManager;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CPlayerSlotState;

/** The loading screen of a saved game lists the players of the save, not those of the map. */
class SavedLoadingPlayersTest {
	private static final int MAX_PLAYERS = 28;
	private static final int HUMAN = 1;
	private static final int ORC = 2;
	private static final int NIGHT_ELF = 4;
	private static final int UNDEAD = 8;
	private static final int RANDOM = 16;

	@TempDir
	Path folder;

	private CRaceManager racesBefore;
	private CRaceManager races;

	@BeforeEach
	void setUpRaces() {
		this.races = new CRaceManager();
		this.races.addRace("Human", 1, 1);
		this.races.addRace("Orc", 2, 2);
		this.races.addRace("Undead", 3, 4);
		this.races.addRace("NightElf", 4, 3);
		this.races.build();
		this.racesBefore = WarsmashConstants.RACE_MANAGER;
		WarsmashConstants.RACE_MANAGER = this.races;
	}

	@AfterEach
	void restoreRaces() {
		WarsmashConstants.RACE_MANAGER = this.racesBefore;
	}

	@Test
	void threePlayersInTwoTeamsWithTheSavedLocalPlayer() {
		final List<SavedLoadingPlayers.Row> rows = rows(2,
				computer(0, AIDifficulty.INSANE, 7, 1, ORC),
				user(1, "Ally", 3, 0, RANDOM),
				user(2, "Me", 5, 0, UNDEAD));

		assertEquals(3, rows.size());
		assertRow(rows.get(0), 0, 7, 1, "Orc");
		assertTrue(rows.get(0).computer);
		assertEquals(AIDifficulty.INSANE, rows.get(0).aiDifficulty);
		assertFalse(rows.get(0).local);
		assertRow(rows.get(1), 1, 3, 0, null);
		assertEquals("Ally", rows.get(1).name);
		assertFalse(rows.get(1).computer);
		assertFalse(rows.get(1).local);
		assertRow(rows.get(2), 2, 5, 0, "Undead");
		assertEquals("Me", rows.get(2).name);
		assertTrue(rows.get(2).local);
		assertSame(rows.get(2), SavedLoadingPlayers.local(rows));
	}

	@Test
	void slotsThatDoNotPlayAreLeftOut() {
		final CBasePlayer closed = user(1, "Closed", 1, 0, HUMAN);
		closed.setSlotState(CPlayerSlotState.EMPTY);
		final CBasePlayer left = user(2, "Left", 2, 0, HUMAN);
		left.setSlotState(CPlayerSlotState.LEFT);
		final CBasePlayer neutral = user(3, "Neutral", 3, 0, HUMAN);
		neutral.setController(CMapControl.NEUTRAL);
		final List<SavedLoadingPlayers.Row> rows = rows(0, user(0, "Me", 0, 0, NIGHT_ELF), closed, left, neutral);

		assertEquals(1, rows.size());
		assertRow(rows.get(0), 0, 0, 0, "NightElf");
	}

	@Test
	void anOlderSaveHasNoRows() {
		assertTrue(rows(0).isEmpty());
	}

	@Test
	void indicesOutsideThePlayerSlotsAreIgnored() {
		final List<SavedLoadingPlayers.Row> rows = rows(MAX_PLAYERS,
				user(-1, "Below", 1, 0, HUMAN),
				user(4, "Me", 4, 0, HUMAN),
				user(MAX_PLAYERS, "Above", 2, 0, HUMAN));

		assertEquals(1, rows.size());
		assertRow(rows.get(0), 4, 4, 0, "Human");
		assertNull(SavedLoadingPlayers.local(rows));
	}

	@Test
	void aComputerIsNeverTheLocalPlayer() {
		assertNull(SavedLoadingPlayers.local(rows(1,
				user(0, "Other", 0, 0, HUMAN),
				computer(1, null, 1, 1, ORC))));
	}

	@Test
	void theLoadingScreenReadsTheSaveOnce() throws IOException {
		final MemorySave save = new MemorySave(save(1, computer(0, AIDifficulty.NEWBIE, 9, 1, ORC),
				user(1, "Me", 6, 0, UNDEAD)));
		final MenuLoadingScreen screen = new MenuLoadingScreen(null);
		screen.setStartupSave(save);

		final List<SavedLoadingPlayers.Row> rows = screen.takeSavedPlayers();
		assertEquals(2, rows.size());
		assertRow(rows.get(0), 0, 9, 1, "Orc");
		assertRow(rows.get(1), 1, 6, 0, "Undead");
		assertTrue(rows.get(1).local);
		assertTrue(screen.takeSavedPlayers().isEmpty());
		assertEquals(1, save.reads);
	}

	@Test
	void anUnreadableSaveAndAGameWithoutOneKeepTheMapsList() throws IOException {
		final MenuLoadingScreen screen = new MenuLoadingScreen(null);
		assertTrue(screen.takeSavedPlayers().isEmpty());

		final byte[] whole = save(0, user(0, "Me", 0, 0, HUMAN));
		screen.setStartupSave(new MemorySave(Arrays.copyOf(whole, whole.length / 2)));
		assertTrue(screen.takeSavedPlayers().isEmpty());

		screen.setStartupSave(new MemorySave(new byte[] { 1, 2, 3, 4, 5, 6, 7, 8 }));
		assertTrue(screen.takeSavedPlayers().isEmpty());

		screen.setStartupSave(new FileHandle(this.folder.resolve("Missing.w3z").toFile()));
		assertTrue(screen.takeSavedPlayers().isEmpty());
	}

	@Test
	void aFailedPreviewLeavesNoSaveForTheNextStart() throws IOException {
		final MemorySave save = new MemorySave(save(0, user(0, "Me", 0, 0, HUMAN)));
		final MenuLoadingScreen screen = new MenuLoadingScreen(null);
		screen.setStartupSave(save);

		assertFalse(screen.preview("Maps/Test.w3x", null));
		assertTrue(screen.takeSavedPlayers().isEmpty());
		assertEquals(0, save.reads);
	}

	@Test
	void theLocalPlayerHasTheNameOfTheProfileTheGameStartsWith() {
		final List<SavedLoadingPlayers.Row> rows = rows(0, user(0, "Old", 0, 0, HUMAN), user(1, "Ally", 1, 0, ORC));
		final MenuLoadingScreen screen = new MenuLoadingScreen(null);
		assertEquals("Old", screen.savedPlayerName(rows.get(0)));

		screen.setStartupProfile("Renamed");
		assertEquals("Renamed", screen.savedPlayerName(rows.get(0)));
		assertEquals("Ally", screen.savedPlayerName(rows.get(1)));
	}

	private List<SavedLoadingPlayers.Row> rows(final int localPlayerIndex, final CBasePlayer... players) {
		final List<SavedGame.PlayerSlot> slots = new ArrayList<>();
		for (final CBasePlayer player : players) {
			slots.add(SavedGame.PlayerSlot.of(player));
		}
		return SavedLoadingPlayers.rows(slots, localPlayerIndex, MAX_PLAYERS, this.races);
	}

	private static void assertRow(final SavedLoadingPlayers.Row row, final int slot, final int color, final int team,
			final String raceKey) {
		assertEquals(slot, row.slot);
		assertEquals(color, row.color);
		assertEquals(team, row.team);
		assertEquals(raceKey, row.raceKey);
	}

	private static CBasePlayer user(final int index, final String name, final int color, final int team,
			final int racePreferences) {
		final CBasePlayer player = new War3MapConfigPlayer(index, MAX_PLAYERS);
		player.setName(name);
		player.setSlotState(CPlayerSlotState.PLAYING);
		player.setController(CMapControl.USER);
		player.setColor(color);
		player.setTeam(team);
		player.getRacePreferences().setBitFlags(racePreferences);
		return player;
	}

	private static CBasePlayer computer(final int index, final AIDifficulty difficulty, final int color,
			final int team, final int racePreferences) {
		final CBasePlayer player = user(index, "Computer", color, team, racePreferences);
		player.setController(CMapControl.COMPUTER);
		player.setAIDifficulty(difficulty);
		return player;
	}

	/** A header of the first format with player slots, as the save writes it. */
	private static byte[] save(final int localPlayerIndex, final CBasePlayer... players) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final DataOutputStream out = new DataOutputStream(bytes);
		out.writeInt(0x57534D53);
		out.writeInt(SavedGame.PLAYER_SLOTS_FORMAT_VERSION);
		out.writeUTF("Maps/Test.w3x");
		out.writeInt(localPlayerIndex);
		out.writeFloat(12.5f);
		out.writeInt(1337);
		out.writeInt(-1);
		out.writeBoolean(false);
		out.writeInt(-1);
		// Scope sizes, loaded scripts, AI scripts, destructables, then the script functions and types of the globals.
		for (int i = 0; i < 6; i++) {
			out.writeInt(0);
		}
		out.writeBoolean(false);
		out.writeUTF("");
		out.writeInt(players.length);
		for (final CBasePlayer player : players) {
			out.writeInt(player.getId());
			out.writeUTF(player.getName());
			out.writeUTF(player.getSlotState().name());
			out.writeUTF(player.getController().name());
			out.writeUTF(player.getAIDifficulty() == null ? "" : player.getAIDifficulty().name());
			out.writeInt(player.getColor());
			out.writeInt(player.getTeam());
			out.writeInt(player.getRacePreferences().getBitFlags());
			out.writeFloat(player.getHandicap());
		}
		out.writeUTF("");
		return bytes.toByteArray();
	}

	private static final class MemorySave extends FileHandle {
		private final byte[] bytes;
		private int reads;

		private MemorySave(final byte[] bytes) {
			super("Test.w3z");
			this.bytes = bytes;
		}

		@Override
		public InputStream read() {
			this.reads++;
			return new ByteArrayInputStream(this.bytes);
		}
	}
}
