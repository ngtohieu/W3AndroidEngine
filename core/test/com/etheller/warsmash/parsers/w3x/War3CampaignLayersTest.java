package com.etheller.warsmash.parsers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.testing.TestArchive;
import com.etheller.warsmash.util.DataErrors;

class War3CampaignLayersTest {
	@Test
	public void aMissionSeesItsCampaignsFilesOverTheGameAndItsOwnOverBoth() throws IOException {
		final Files game = new Files().put("units\\unitdata.slk", "game").put("war3campaign.w3u", "game")
				.put("Textures\\Shared.blp", "game");
		final Files campaign = new Files().put("war3campaign.w3u", "campaign").put("war3campImported\\Hero.mdx",
				"campaign").put("Textures\\Shared.blp", "campaign");
		final Files map = new Files().put("war3map.w3u", "map").put("Textures\\Shared.blp", "map");
		final DataSource layered = War3Map.layered(game, campaign, map);
		assertEquals("game", text(layered, "units\\unitdata.slk"));
		assertEquals("campaign", text(layered, "war3campaign.w3u"));
		assertEquals("campaign", text(layered, "war3campImported\\Hero.mdx"));
		assertEquals("map", text(layered, "war3map.w3u"));
		assertEquals("map", text(layered, "Textures\\Shared.blp"));
	}

	@Test
	public void aMapOfNoCampaignSeesNoCampaignFiles() throws IOException {
		final Files game = new Files().put("units\\unitdata.slk", "game");
		final Files map = new Files().put("war3map.w3u", "map");
		final DataSource layered = War3Map.layered(game, null, map);
		assertEquals("map", text(layered, "war3map.w3u"));
		assertFalse(layered.has("war3campaign.w3u"));
		assertNull(layered.getResourceAsStream("war3campaign.w3u"));
	}

	@Test
	public void campaignFilesAreKnownByTheirExtension() {
		assertTrue(War3Campaign.isCampaignFile("Rise of the Blood Elves v3.0.w3n"));
		assertTrue(War3Campaign.isCampaignFile("X.W3N"));
		assertFalse(War3Campaign.isCampaignFile("Chapter1.w3x"));
		assertFalse(War3Campaign.isCampaignFile(null));
		assertEquals("a campaign.w3n", War3Campaign.keyOf(new File("Folder", "A Campaign.w3n")));
	}

	/** A campaign whose information ends inside the second mission opens with the first, in the words of its own strings. */
	@Test
	public void aCampaignCutShortOpensWithTheMissionsThereAre(@TempDir final Path folder) throws IOException {
		final MadeUpMapFiles.Out info = new MadeUpMapFiles.Out().i(1, 3, 6059).s("TRIGSTR_001").s("").s("").s("").i(0, -1)
				.s("").s("").i(-1).s("").i(0).f(0, 0, 0).b(0, 0, 0, 0).i(0, 2);
		info.i(1).s("TRIGSTR_002").s("The Start").s("One.w3x").i(1).s("Chapter Two").s("The E");
		final Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("war3campaign.w3f", info.build());
		files.put("war3campaign.wts",
				"STRING 1\n{\nMy Campaign\n}\nSTRING 2\n{\nPrologue\n}\nSTRING 3\n{\nLost".getBytes(StandardCharsets.UTF_8));
		final Path file = folder.resolve("a.w3n");
		java.nio.file.Files.write(file, TestArchive.archive(files));
		DataErrors.clear();
		try (War3Campaign campaign = War3Campaign.open(file.toFile())) {
			assertEquals("My Campaign", campaign.getName());
			assertEquals(1, campaign.getInfo().getButtons().size());
			assertEquals("Prologue", campaign.text(campaign.getInfo().getButtons().get(0).getChapter()));
			assertEquals(0, campaign.buttonOf("One.w3x"));
			assertEquals("", campaign.text("TRIGSTR_003"));
		}
		assertEquals("[bad data entry: a.w3n: war3campaign.w3f, bad data entry: war3campaign.wts]",
				DataErrors.entries().toString());
		DataErrors.clear();
	}

	private static String text(final DataSource source, final String path) throws IOException {
		try (InputStream in = source.getResourceAsStream(path)) {
			final byte[] bytes = new byte[64];
			final int read = in.read(bytes);
			return new String(bytes, 0, read, StandardCharsets.UTF_8);
		}
	}

	private static final class Files implements DataSource {
		private final Map<String, String> files = new HashMap<>();

		Files put(final String path, final String text) {
			this.files.put(path, text);
			return this;
		}

		@Override
		public boolean has(final String filepath) {
			return this.files.containsKey(filepath);
		}

		@Override
		public InputStream getResourceAsStream(final String filepath) {
			final String text = this.files.get(filepath);
			return text == null ? null : new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
		}

		@Override
		public File getFile(final String filepath) {
			return null;
		}

		@Override
		public File getDirectory(final String filepath) {
			return null;
		}

		@Override
		public ByteBuffer read(final String path) {
			final String text = this.files.get(path);
			return text == null ? null : ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8));
		}

		@Override
		public Collection<String> getListfile() {
			return this.files.keySet();
		}

		@Override
		public void close() {
		}
	}
}
