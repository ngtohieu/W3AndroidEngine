package com.etheller.warsmash.parsers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.testing.TestArchive;

/** The campaign played stays open between its missions, but not when a newer version took the place of its file. */
class War3CampaignReplacedTest {
	@TempDir
	File temp;

	@AfterEach
	void stop() {
		War3Campaign.stopPlaying();
	}

	private void put(final String name, final long time) throws IOException {
		final ByteArrayOutputStream info = new ByteArrayOutputStream();
		info.write(new byte[] { 1, 0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 0 });
		info.write(name.getBytes(StandardCharsets.UTF_8));
		info.write(new byte[4 + 8 + 2 + 4 + 1 + 16 + 4 + 4]);
		info.write("\1\0\0\0\1\0\0\0One\0Start\0One.w3x\0".getBytes(StandardCharsets.UTF_8));
		info.write(new byte[4]);
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3campaign.w3f", info.toByteArray());
		final File made = new File(this.temp, "made");
		Files.write(made.toPath(), TestArchive.archive(files));
		made.setLastModified(time);
		Files.move(made.toPath(), new File(this.temp, "Tale.w3n").toPath(), StandardCopyOption.REPLACE_EXISTING);
	}

	@Test
	void theNewerVersionIsPlayed() throws IOException {
		final File file = new File(this.temp, "Tale.w3n");
		put("First", 1_000_000);
		final War3Campaign first = War3Campaign.play(file);
		assertEquals("First", first.getName());
		assertSame(first, War3Campaign.play(new File(this.temp, "Tale.w3n")));
		put("Other", 2_000_000);
		assertEquals("Other", War3Campaign.play(file).getName());
		assertEquals("Other", War3Campaign.playing().getName());
	}
}
