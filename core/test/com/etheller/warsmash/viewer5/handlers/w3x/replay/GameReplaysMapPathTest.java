package com.etheller.warsmash.viewer5.handlers.w3x.replay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.zip.CRC32;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CMapDifficulty;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplay;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.replay.CReplayHeader;
import com.etheller.warsmash.BuildInfo;

class GameReplaysMapPathTest {
	private static final DataSource EMPTY = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
			new Class<?>[] { DataSource.class }, (proxy, method, args) -> method.getReturnType() == boolean.class ? false : null);

	@Test
	void checksumOfAFileUriMatchesThePlainPath(@TempDir final Path dir) throws IOException {
		final byte[] bytes = { 1, 2, 3, 4, 5 };
		final File map = Files.write(dir.resolve("m.w3x"), bytes).toFile();
		final CRC32 crc = new CRC32();
		crc.update(bytes);
		final long[] plain = GameReplays.mapChecksum(EMPTY, map.getAbsolutePath());
		final long[] uri = GameReplays.mapChecksum(EMPTY, "file://" + map.toURI().getPath());
		assertEquals(crc.getValue(), plain[0]);
		assertEquals(5, plain[1]);
		assertEquals(plain[0], uri[0]);
		assertEquals(plain[1], uri[1]);
	}

	private static CReplayHeader playedOn(final String map, final byte[] content) {
		final CRC32 crc = new CRC32();
		crc.update(content);
		return new CReplayHeader(GameReplays.engineVersion(), "", false, map, (int) crc.getValue(), content.length, 0, 1L,
				7, 0, 1.0f, CMapDifficulty.NORMAL, GameReplays.CHECKSUM_INTERVAL, Collections.emptyList(), null, 0, false,
				CReplay.SIMULATION_VERSION);
	}

	@Test
	void aMapGoneFromItsPlaceIsFoundInTheDataByItsNameAndContent(@TempDir final Path dir) throws IOException {
		final byte[] played = { 1, 2, 3, 4, 5 };
		Files.createDirectories(dir.resolve("Maps/Download"));
		Files.write(dir.resolve("Maps/Arena.w3x"), new byte[] { 9, 9, 9, 9, 9 });
		Files.write(dir.resolve("Maps/Download/arena.w3x"), played);
		Files.write(dir.resolve("Maps/Download/My Arena.w3x"), played);
		final DataSource data = new FolderDataSource(dir);
		final String found = "Maps/Download/arena.w3x";
		for (final String gone : new String[] { "/sdcard/none/Arena.w3x", "file:///sdcard/none/Arena.w3x",
				"C:\\Games\\Maps\\Arena.w3x" }) {
			assertEquals(found, GameReplays.mapOf(playedOn(gone, played), data).replace('\\', '/'));
		}
		// another map of that name is not taken for it, nor is one looked for that the game data name
		final byte[] other = { 5, 4 };
		assertEquals("/sdcard/none/Arena.w3x", GameReplays.mapOf(playedOn("/sdcard/none/Arena.w3x", other), data));
		assertEquals("Maps\\Gone\\Arena.w3x", GameReplays.mapOf(playedOn("Maps\\Gone\\Arena.w3x", played), data));
		// where it still lies it is read from there
		final String there = Files.write(dir.resolve("Arena.w3x"), played).toString();
		assertEquals(there, GameReplays.mapOf(playedOn(there, played), data));
	}

	@Test
	void aReplayWhoseMapMovedIntoTheDataHasItsMap(@TempDir final Path dir) throws IOException {
		final byte[] played = { 1, 2, 3 };
		Files.createDirectories(dir.resolve("Maps"));
		Files.write(dir.resolve("Maps/Arena.w3x"), played);
		final DataSource data = new FolderDataSource(dir);
		final CReplayHeader header = new CReplayHeader(GameReplays.engineVersion(), BuildInfo.current().getBuildId(),
				BuildInfo.current().isOfficial(), "/none/Arena.w3x", playedOn("", played).getMapChecksum(), 3,
				GameReplays.dataChecksum(data), 1L, 7, 0, 1.0f, CMapDifficulty.NORMAL, GameReplays.CHECKSUM_INTERVAL,
				Collections.emptyList(), null, 0, false, CReplay.SIMULATION_VERSION);
		assertNull(GameReplays.unplayableReason(header, data, null));
	}

	@Test
	void missingMapIsAnError(@TempDir final Path dir) {
		assertThrows(IOException.class, () -> GameReplays.mapChecksum(EMPTY, dir.resolve("none.w3x").toString()));
	}
}
