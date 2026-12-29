package com.etheller.warsmash.parsers.fdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;

/** The pieces beside the console go only where the map left that end of the console without a picture. */
class EmptyConsoleEndsTest {
	private static final String[] SIDES = { "ConsoleTexture05", "ConsoleTexture05Overlay", "ConsoleTexture06",
			"ConsoleTexture06Overlay" };

	private static Element skin(final String... fields) {
		final Element skin = new Element("Skin", new DataTable(null));
		for (final String field : fields) {
			skin.setField(field, "UI\\" + field);
		}
		for (final String side : SIDES) {
			skin.setField(side, "UI\\" + side);
		}
		return skin;
	}

	@Test
	void emptyEndsTakeTheSidePiecesBesideThem() {
		final Element skin = skin("ConsoleTexture01", "ConsoleTexture04");
		GameUI.dropConsoleSidesOfEmptyEnds(skin, 1, path -> true);
		assertEquals("UI\\ConsoleTexture01", skin.getField("ConsoleTexture05"));
		assertEquals("UI\\ConsoleTexture01", skin.getField("ConsoleTexture05Overlay"));
		assertEquals("UI\\ConsoleTexture04", skin.getField("ConsoleTexture06"));
		assertEquals("UI\\ConsoleTexture04", skin.getField("ConsoleTexture06Overlay"));
	}

	@Test
	void aDrawnEndKeepsItsSidePieces() {
		final Element skin = skin("ConsoleTexture01", "ConsoleTexture04");
		GameUI.dropConsoleSidesOfEmptyEnds(skin, 1, path -> path.endsWith("04"));
		assertEquals("UI\\ConsoleTexture05", skin.getField("ConsoleTexture05"));
		assertEquals("UI\\ConsoleTexture05Overlay", skin.getField("ConsoleTexture05Overlay"));
		assertEquals("UI\\ConsoleTexture04", skin.getField("ConsoleTexture06"));
	}

	@Test
	void dataWithoutSidePiecesGetNone() {
		final Element skin = new Element("Skin", new DataTable(null));
		skin.setField("ConsoleTexture01", "UI\\empty");
		GameUI.dropConsoleSidesOfEmptyEnds(skin, 1, path -> true);
		assertFalse(skin.hasField("ConsoleTexture05"));
	}
}
