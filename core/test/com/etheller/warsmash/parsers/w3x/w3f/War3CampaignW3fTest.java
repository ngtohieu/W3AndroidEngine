package com.etheller.warsmash.parsers.w3x.w3f;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

class War3CampaignW3fTest {
	/** A campaign information file as the editors write it, with the given fields between the race and the lists. */
	private static byte[] campaign(final int version, final int[] laterFields) {
		final Writer w = new Writer();
		w.i(version).i(3).i(6059);
		w.s("TRIGSTR_001").s("Normal").s("Someone").s("A test campaign.");
		w.i(War3CampaignW3f.FLAG_VARIABLE_DIFFICULTY | War3CampaignW3f.FLAG_EXPANSION);
		w.i(-1).s("Imported\\Back.mdx").s("war3campImported\\Intro.tga");
		w.i(-1).s("Sound\\Music\\mp3Music\\Comradeship.mp3");
		w.i(1).f(1000).f(8000).f(0.5f).b(10).b(20).b(30).b(255);
		w.i(2);
		for (final int field : laterFields) {
			w.i(field);
		}
		w.i(3);
		w.i(War3CampaignW3f.BUTTON_VISIBLE).s("Prologue").s("The Start").s("Chapter0.w3x");
		w.i(0).s("Chapter One").s("The Middle").s("Chapter1.w3x");
		w.i(0).s("Interlude").s("Secret").s("Secret.w3x");
		w.i(3);
		for (final String map : new String[] { "Chapter0.w3x", "Chapter1.w3x", "Secret.w3x" }) {
			w.s("").s(map);
		}
		return w.bytes();
	}

	@Test
	public void theFirstFormatReadsWhole() throws IOException {
		final War3CampaignW3f info = new War3CampaignW3f(campaign(1, new int[0]));
		assertEquals(1, info.getVersion());
		assertEquals("TRIGSTR_001", info.getName());
		assertEquals("Normal", info.getDifficulty());
		assertEquals("Someone", info.getAuthor());
		assertTrue(info.isVariableDifficulty());
		assertTrue(info.isExpansion());
		assertEquals("war3campImported\\Intro.tga", info.getPreviewImage());
		assertEquals(2, info.getInterfaceRace());
		assertEquals(3, info.getButtons().size());
		final War3CampaignW3f.Button first = info.getButtons().get(0);
		assertTrue(first.isVisibleFromStart());
		assertEquals("Prologue", first.getChapter());
		assertEquals("The Start", first.getTitle());
		assertEquals("Chapter0.w3x", first.getMapPath());
		assertFalse(info.getButtons().get(1).isVisibleFromStart());
		assertEquals(Arrays.asList("Chapter0.w3x", "Chapter1.w3x", "Secret.w3x"), info.getMaps());
	}

	@Test
	public void theFogColorIsStoredBlueFirst() throws IOException {
		final War3CampaignW3f info = new War3CampaignW3f(campaign(1, new int[0]));
		assertEquals(Arrays.asList(30, 20, 10, 255),
				Arrays.asList(info.getFogColor()[0], info.getFogColor()[1], info.getFogColor()[2], info.getFogColor()[3]));
	}

	@Test
	public void laterFormatsWithFieldsBeforeTheListsRead() throws IOException {
		final War3CampaignW3f info = new War3CampaignW3f(campaign(3, new int[] { 0, 0, 0, 0, 0, 0, 1 }));
		assertEquals(3, info.getVersion());
		assertEquals(2, info.getInterfaceRace());
		assertEquals(3, info.getButtons().size());
		assertEquals("Secret.w3x", info.getButtons().get(2).getMapPath());
		assertEquals(3, info.getMaps().size());
	}

	@Test
	public void aCutFileKeepsTheMissionsBeforeTheCut() throws IOException {
		final String[] paths = { "Chapter0.w3x", "Chapter1.w3x", "Secret.w3x" };
		for (final byte[] file : new byte[][] { campaign(1, new int[0]), campaign(2, new int[] { 1 }),
				campaign(3, new int[] { 0, 0, 0, 0, 0, 0, 1 }) }) {
			assertNull(new War3CampaignW3f(file).getProblem());
			final String text = new String(file, StandardCharsets.ISO_8859_1);
			final int firstMission = text.indexOf(paths[0]) + paths[0].length() + 1;
			for (int length = 0; length < file.length; length++) {
				final byte[] cut = Arrays.copyOf(file, length);
				if ((length < firstMission) && (length >= (firstMission - 60)) && (file[0] == 3)
						&& (new String(cut, StandardCharsets.ISO_8859_1).indexOf("Prol") < 0)) {
					// the fields before the lists read like the lists of a campaign without missions
					continue;
				}
				if (length < firstMission) {
					final IOException refused = assertThrows(IOException.class, () -> new War3CampaignW3f(cut));
					assertTrue(refused.getMessage().matches("war3campaign\\.w3f.*: what follows byte \\d+.*"),
							refused.getMessage());
					continue;
				}
				int expected = 0;
				while ((expected < 3) && (length >= (text.indexOf(paths[expected]) + paths[expected].length() + 1))) {
					expected++;
				}
				final War3CampaignW3f info = new War3CampaignW3f(cut);
				assertEquals(expected, info.getButtons().size(), "cut to " + length);
				for (int i = 0; i < expected; i++) {
					assertEquals(paths[i], info.getButtons().get(i).getMapPath());
				}
				assertEquals(Arrays.asList(paths).subList(0, info.getMaps().size()), info.getMaps());
				assertTrue(info.getProblem().contains("what follows byte "), info.getProblem());
			}
		}
	}

	@Test
	public void countsNoCampaignHasKeepTheMissionsThereAre() throws IOException {
		final byte[] file = campaign(1, new int[0]);
		final String text = new String(file, StandardCharsets.ISO_8859_1);
		final int missionCount = text.indexOf("Prologue") - 8;
		final int mapCount = text.indexOf("Secret.w3x") + 11;
		for (final int count : new int[] { 4, 1 << 20, Integer.MAX_VALUE }) {
			for (final int at : new int[] { missionCount, mapCount }) {
				final byte[] damaged = file.clone();
				ByteBuffer.wrap(damaged).order(ByteOrder.LITTLE_ENDIAN).putInt(at, count);
				final War3CampaignW3f info = new War3CampaignW3f(damaged);
				assertEquals("Secret.w3x", info.getButtons().get(2).getMapPath());
				assertTrue(info.getProblem().contains("what follows byte "), info.getProblem());
			}
		}
	}

	private static final class Writer {
		private final ByteArrayOutputStream out = new ByteArrayOutputStream();

		Writer i(final int value) {
			this.out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array(), 0, 4);
			return this;
		}

		Writer f(final float value) {
			return i(Float.floatToIntBits(value));
		}

		Writer b(final int value) {
			this.out.write(value);
			return this;
		}

		Writer s(final String value) {
			final byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
			this.out.write(bytes, 0, bytes.length);
			this.out.write(0);
			return this;
		}

		byte[] bytes() {
			return this.out.toByteArray();
		}
	}
}
