package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;

class ModelCinematicSoundsTest {
	private static DataTable miscData() throws IOException {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try (InputStream stream = new ByteArrayInputStream(
				"[ArthasIllidanFightSounds]\r\nScene1=\"FinalCinematic\"\r\n".getBytes(StandardCharsets.UTF_8))) {
			table.readTXT(stream, true);
		}
		return table;
	}

	@Test
	void aShotStartsTheLabelItsModelNamesForIt() throws IOException {
		final DataTable miscData = miscData();
		assertEquals("FinalCinematic", ModelCinematicSounds.label(miscData,
				"Doodads\\Cinematic\\ArthasIllidanFight\\ArthasIllidanFight.mdl", 0));
		assertEquals("FinalCinematic",
				ModelCinematicSounds.label(miscData, "Doodads/Cinematic/ArthasIllidanFight/ArthasIllidanFight.mdx", 0));
		assertNull(ModelCinematicSounds.label(miscData, "ArthasIllidanFight.mdl", 1));
		assertNull(ModelCinematicSounds.label(miscData, "Doodads\\Cinematic\\Other\\Other.mdl", 0));
	}
}
