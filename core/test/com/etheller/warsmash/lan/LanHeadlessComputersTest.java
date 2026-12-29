package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.testing.TestObjects;

import net.warsmash.lan.host.LanHost;
import net.warsmash.lan.protocol.LanData.SlotInfo;
import net.warsmash.lan.protocol.LanProtocol;

class LanHeadlessComputersTest {
	private static List<SlotInfo> lobby(final int... kinds) {
		final List<SlotInfo> slots = new ArrayList<>();
		for (final int kind : kinds) {
			final SlotInfo slot = new SlotInfo();
			slot.index = slots.size();
			slot.kind = kind;
			slots.add(slot);
		}
		return slots;
	}

	@Test
	void theHostStartsOnceEverySeatItAskedForIsAnsweredWhateverElseTheMapPutsIn() {
		final List<SlotInfo> slots = lobby(LanProtocol.SLOT_HUMAN, LanProtocol.SLOT_HUMAN, LanProtocol.SLOT_OPEN,
				LanProtocol.SLOT_COMPUTER, LanProtocol.SLOT_COMPUTER);
		assertFalse(LanHeadless.computersSettled(slots, new int[] { 2, 3 }));
		slots.get(2).kind = LanProtocol.SLOT_COMPUTER;
		// The map's own computer in seat 4 is not one the host asked for, and does not hold the start back.
		assertTrue(LanHeadless.computersSettled(slots, new int[] { 2, 3 }));
	}

	@Test
	void aSeatTheLobbyKeepsAsItIsDoesNotHoldTheStartBackForever() {
		final List<SlotInfo> slots = lobby(LanProtocol.SLOT_HUMAN, LanProtocol.SLOT_HUMAN, LanProtocol.SLOT_OPEN);
		slots.get(2).fixed = SlotInfo.FIXED_CONTROLLER;
		assertTrue(LanHeadless.computersSettled(slots, new int[] { 1, 2, 9 }));
	}

	@Test
	void aSeatTheMapHasNoPlayerInDoesNotHoldTheStartBack() {
		final List<SlotInfo> slots = lobby(LanProtocol.SLOT_HUMAN, LanProtocol.SLOT_HUMAN, LanProtocol.SLOT_UNUSED);
		assertTrue(LanHeadless.computersSettled(slots, new int[] { 2 }));
	}

	@Test
	void noLobbyIsWaitedForWhenTheMapFixesEverySeatAskedFor() {
		final List<SlotInfo> slots = lobby(LanProtocol.SLOT_HUMAN, LanProtocol.SLOT_HUMAN, LanProtocol.SLOT_COMPUTER,
				LanProtocol.SLOT_OPEN);
		slots.get(2).fixed = SlotInfo.FIXED_CONTROLLER;
		assertFalse(LanHeadless.lobbyWillAnswer(slots, new int[] { 2, 9 }));
		assertTrue(LanHeadless.lobbyWillAnswer(slots, new int[] { 2, 3 }));
	}

	@Test
	void itsGamesHaveTheTurnsOfEveryOther(@TempDir final Path folder) throws Exception {
		final LanHeadless headless = TestObjects.allocate(LanHeadless.class);
		TestObjects.set(headless, "data", new FolderDataSource(folder));
		final LanHost.Config usual = new LanHost.Config();
		final LanHost.Config made = (LanHost.Config) TestObjects.call(headless, "baseHostConfig", new Class<?>[0]);
		assertEquals(usual.turnIntervalMs, made.turnIntervalMs);
		assertEquals(usual.syncLimit, made.syncLimit);
	}
}
