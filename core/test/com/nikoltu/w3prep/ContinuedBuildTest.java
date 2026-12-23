package com.nikoltu.w3prep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.launcher.DamagedBuild;

/** A build that goes on after its device lost power, with the packer's own writer and a game made here. */
class ContinuedBuildTest {
	private static final int FILES = 60;

	@TempDir
	Path temp;

	private static class Game implements GameStorage {
		private int reads;

		@Override
		public String getVersion() {
			return "1.27";
		}

		@Override
		public List<StorageEntry> listEntries() {
			return Collections.emptyList();
		}

		@Override
		public byte[] read(final String path) {
			this.reads++;
			return ("content of " + path).getBytes(StandardCharsets.UTF_8);
		}

		@Override
		public void close() {
		}
	}

	private static Progress progress() {
		return new Progress(1000, FILES, false);
	}

	@Test
	void aFileThatWasLostIsWrittenAgainAndTheBuildIsDone() throws Exception {
		final List<PlanEntry> entries = new ArrayList<>();
		for (int i = 0; i < FILES; i++) {
			entries.add(new PlanEntry("units/a" + i + ".mdx", "game/a" + i, "sd", 10));
		}
		final PackPlan plan = new PackPlan("p", "p", entries, Collections.emptyList());
		final Path target = this.temp.resolve("data");
		final Game game = new Game();
		final Progress stopping = progress();
		// Everything is written, and the build stops before its last check.
		assertThrows(PackCancelledException.class, () -> FolderWriter.write(plan, () -> new Game() {
			@Override
			public byte[] read(final String path) {
				if (path.endsWith("a" + (FILES - 1))) {
					stopping.cancel();
				}
				return super.read(path);
			}
		}, 1, target, stopping, false));
		final Path lost = FolderWriter.stagingFor(target).resolve("units/a3.mdx");
		Files.write(lost, new byte[(int) Files.size(lost)]);
		assertEquals(PackException.Kind.WRITE_FAILED, assertThrows(PackException.class,
				() -> FolderWriter.write(plan, () -> game, 1, target, progress(), false)).getKind());
		// As it is, every retry ends like this one.
		assertThrows(PackException.class, () -> FolderWriter.write(plan, () -> game, 1, target, progress(), false));
		assertEquals(0, game.reads);
		DamagedBuild.drop(target);
		assertTrue(FolderWriter.write(plan, () -> game, 1, target, progress(), false).getFailures().isEmpty());
		assertEquals(1, game.reads);
		assertEquals("content of game/a3", new String(Files.readAllBytes(lost), StandardCharsets.UTF_8));
	}
}
