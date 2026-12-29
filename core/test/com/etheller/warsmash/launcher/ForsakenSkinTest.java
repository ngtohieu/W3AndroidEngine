package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

import org.junit.jupiter.api.Test;

public class ForsakenSkinTest {
	private static Map<String, SkinArt.Item> byName(final boolean reforged, final boolean forsaken) {
		final Map<String, SkinArt.Item> found = new HashMap<>();
		for (final SkinArt.Item item : SkinArt.items(reforged, forsaken)) {
			assertNull(found.put(item.name, item), item.name);
		}
		return found;
	}

	@Test
	void theForsakenSkinKeepsItsArtBesideTheReforgedPieces() {
		final Map<String, SkinArt.Item> reforged = byName(true, false);
		final Map<String, SkinArt.Item> forsaken = byName(true, true);
		// The Reforged pieces stay as they are: over Reign of Chaos and The Frozen Throne they are the ones drawn.
		for (final SkinArt.Item piece : reforged.values()) {
			assertEquals(piece.path, forsaken.get(piece.name).path, piece.name);
			assertEquals(piece.kind, forsaken.get(piece.name).kind, piece.name);
		}
		for (final String name : new String[] { SkinArt.BACKGROUND, SkinArt.SETUP_BACKGROUND, SkinArt.PANEL_BORDER,
				SkinArt.DIALOG_BORDER, SkinArt.DIALOG_BACKGROUND, SkinArt.RAIL_BACKGROUND, SkinArt.BUTTON_BORDER,
				SkinArt.BUTTON_BORDER_DOWN, SkinArt.BUTTON_BORDER_DISABLED, SkinArt.KNOB }) {
			final SkinArt.Item own = forsaken.get(SkinArt.forsakenVariant(name));
			assertNotEquals(reforged.get(name).path, own.path, name);
		}
		assertNull(reforged.get(SkinArt.HOLDER));
		assertNull(forsaken.get(SkinArt.HOLDER));
		assertNull(forsaken.get(SkinArt.DROPDOWN));
		assertTrue(forsaken.containsKey(SkinArt.forsakenVariant(SkinArt.DROPDOWN)));
		assertTrue(forsaken.containsKey(SkinArt.LOGO_FK));
		assertTrue(forsaken.containsKey(SkinArt.transitionFile(MenuScene.FORSAKEN)));
		assertNull(reforged.get(SkinArt.transitionFile(MenuScene.FORSAKEN)));
		assertNull(byName(false, false).get(SkinArt.transitionFile(MenuScene.FROZEN_THRONE)));
		assertNotEquals(SkinArt.revision(true), SkinArt.revision(true, true));
	}

	@Test
	void theLookGoesWithTheMenuPicture() {
		assertEquals(SkinArt.FORSAKEN_SKIN, SkinChoice.look(SkinArt.FORSAKEN_SKIN, true));
		assertEquals(SkinArt.REFORGED_SKIN, SkinChoice.look(SkinArt.FORSAKEN_SKIN, false));
		assertEquals(SkinArt.REFORGED_SKIN, SkinChoice.look(SkinArt.REFORGED_SKIN, true));
		assertEquals(SkinArt.CLASSIC_SKIN, SkinChoice.look(SkinArt.CLASSIC_SKIN, true));
	}

	@Test
	void theForsakenKingdomLookNeedsItsArtAndNoOlderGame() {
		final Set<String> data = new HashSet<>();
		for (final SkinArt.Item item : SkinArt.items(true, true)) {
			data.add(item.path);
		}
		data.add(SkinArt.recordingPath(SkinArt.FORSAKEN_SCENE));
		for (final String version : new String[] { "", "Reforged", "3.0.0.21000", "1.26+", "4.1" }) {
			assertTrue(SkinArt.hasForsakenArt(data::contains, version), version);
		}
		for (final String version : new String[] { "1.32.10.19202", "1.36.2", "2.0.3.22988" }) {
			assertFalse(SkinArt.hasForsakenArt(data::contains, version), version);
		}
		// A lesser piece missing is drawn with the Reforged one; without the scene, logo, button or frame there is none.
		final Map<String, SkinArt.Item> items = byName(true, true);
		data.remove(items.get(SkinArt.forsakenVariant(SkinArt.KNOB)).path);
		assertTrue(SkinArt.hasForsakenArt(data::contains, "3.0.0"));
		for (final String needed : new String[] { SkinArt.recordingPath(SkinArt.FORSAKEN_SCENE),
				items.get(SkinArt.LOGO_FK).path, items.get(SkinArt.forsakenVariant(SkinArt.BUTTON_BORDER)).path,
				items.get(SkinArt.forsakenVariant(SkinArt.PANEL_BORDER)).path }) {
			data.remove(needed);
			assertFalse(SkinArt.hasForsakenArt(data::contains, "3.0.0"), needed);
			data.add(needed);
		}
		assertFalse(SkinArt.hasForsakenArt(path -> false, ""));
	}

	@Test
	void everySkinLearnsWhetherTheDataHasTheForsakenKingdomArt() {
		assertTrue(byName(false, false).containsKey(SkinArt.FORSAKEN));
		assertTrue(byName(true, false).containsKey(SkinArt.FORSAKEN));
	}

	@Test
	void theLogoGoesThroughTheScenesAsTheGameDoes() {
		assertEquals(MenuScene.FROZEN_THRONE, MenuScene.REIGN_OF_CHAOS.next(true));
		assertEquals(MenuScene.FORSAKEN, MenuScene.FROZEN_THRONE.next(true));
		assertEquals(MenuScene.REIGN_OF_CHAOS, MenuScene.FORSAKEN.next(true));
		assertEquals(MenuScene.REIGN_OF_CHAOS, MenuScene.FROZEN_THRONE.next(false));
		assertEquals(MenuScene.FORSAKEN, MenuScene.shown(true, true));
		assertEquals(MenuScene.REIGN_OF_CHAOS, MenuScene.shown(true, false));
	}

	@Test
	void eachChangeSwapsInTheMiddleOfItsThreeSeconds() {
		for (final MenuScene scene : MenuScene.values()) {
			assertTrue((scene.startMillis < scene.swapMillis) && (scene.swapMillis < scene.endMillis), scene.key);
			assertTrue(scene.endMillis <= 3000, scene.key);
		}
	}

	private static byte[] element(final int id, final byte[]... contents) throws IOException {
		final ByteArrayOutputStream body = new ByteArrayOutputStream();
		for (final byte[] content : contents) {
			body.write(content);
		}
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		for (int shift = 24; shift >= 0; shift -= 8) {
			if ((id >>> shift) != 0) {
				out.write(id >>> shift);
			}
		}
		// A two byte length.
		out.write(0x40 | (body.size() >> 8));
		out.write(body.size());
		body.writeTo(out);
		return out.toByteArray();
	}

	private static byte[] raw(final int... values) {
		final byte[] bytes = new byte[values.length];
		for (int i = 0; i < values.length; i++) {
			bytes[i] = (byte) values[i];
		}
		return bytes;
	}

	@Test
	void theReaderGivesTheColourAndTransparencyOfEachPicture() throws IOException {
		final byte[] first = element(0xA0, element(0xA1, raw(0x81, 0, 0, 0, 1, 2)),
				element(0x75A1, element(0xA6, element(0xEE, raw(1)), element(0xA5, raw(7, 8, 9)))));
		final byte[] second = element(0xA0, element(0xA1, raw(0x81, 0, 33, 0, 3)), element(0xFB, raw(1)));
		final byte[] otherTrack = element(0xA3, raw(0x82, 0, 0, 0x80, 5));
		final byte[] file = element(0x18538067, element(0x1654AE6B, element(0xAE, element(0xD7, raw(1)),
				element(0x83, raw(1)))), element(0x1F43B675, element(0xE7, raw(100)), otherTrack, first, second));
		try (WebmAlphaReader reader = new WebmAlphaReader(new ByteArrayInputStream(file))) {
			WebmAlphaReader.Frame frame = reader.next();
			assertEquals(100, frame.millis);
			assertTrue(frame.key);
			assertArrayEquals(raw(1, 2), frame.color);
			assertArrayEquals(raw(7, 8, 9), frame.alpha);
			frame = reader.next();
			assertEquals(133, frame.millis);
			assertEquals(false, frame.key);
			assertArrayEquals(raw(3), frame.color);
			assertNull(frame.alpha);
			assertNull(reader.next());
		}
	}

	@Test
	void theCursorIsOfTheRaceOfTheMenuPicture() {
		assertEquals("Orc", MenuScene.REIGN_OF_CHAOS.cursorSkins()[0]);
		assertEquals("Undead", MenuScene.FROZEN_THRONE.cursorSkins()[0]);
		assertEquals("Forsaken", MenuScene.FORSAKEN.cursorSkins()[0]);
		assertEquals("Undead", MenuScene.FORSAKEN.cursorSkins()[1]);
	}
}
