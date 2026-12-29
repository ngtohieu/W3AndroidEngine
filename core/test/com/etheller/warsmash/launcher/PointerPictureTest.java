package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

public class PointerPictureTest {
	@Test
	void theHandIsTheFirstPictureOfTheSheet() {
		assertEquals(32, PointerPicture.cellWidth(256, 128));
		assertEquals(32, PointerPicture.cellHeight(128));
		assertEquals(128, PointerPicture.cellWidth(1024, 512));
		assertEquals(0, PointerPicture.cellWidth(4, 4));
		assertEquals(0, PointerPicture.cellWidth(256, 3));
	}

	@Test
	void theHandIsAsLargeAsInTheGameAndPointsWithItsFinger() {
		assertEquals(45, PointerPicture.size(1080));
		assertEquals(77, PointerPicture.size(1848));
		assertEquals(10.8f, PointerPicture.tip(45), 0.01f);
	}

	@Test
	void everyMenuPictureHasItsPointerOnce() {
		final Map<String, String> paths = new HashMap<>();
		final List<SkinArt.Item> pointers = SkinArt.pointers();
		for (final SkinArt.Item item : pointers) {
			paths.put(item.name, item.path);
		}
		assertEquals(pointers.size(), paths.size());
		assertEquals("UI\\Cursor\\OrcCursor", paths.get(PointerPicture.file("Orc")));
		assertEquals("UI\\Cursor\\ForsakenCursor", paths.get(PointerPicture.file("Forsaken")));
		for (final MenuScene scene : MenuScene.values()) {
			for (final String section : scene.cursorSkins()) {
				assertTrue(paths.containsKey(PointerPicture.file(section)), section);
			}
		}
	}
}
