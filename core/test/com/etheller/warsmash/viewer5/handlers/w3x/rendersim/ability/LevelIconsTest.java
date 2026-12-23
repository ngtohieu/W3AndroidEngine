package com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** An ability of thousands of levels makes the texts of the levels that are shown, not of all of them at once. */
class LevelIconsTest {
	private final List<Integer> made = new ArrayList<>();
	private final LevelIcons icons = new LevelIcons(5000, level -> {
		this.made.add(level);
		return new IconUI(null, null, 0, 0, "Level " + (level + 1), "", 'A');
	});

	@Test
	void aLevelIsMadeWhenItIsAskedFor() {
		assertEquals(5000, this.icons.size());
		assertEquals("Level 701", this.icons.get(700).getToolTip());
		assertEquals("[700]", this.made.toString());
	}

	@Test
	void whatAScriptWroteStays() {
		this.icons.get(2).setToolTip("Changed");
		assertSame(this.icons.get(2), this.icons.get(2));
		int changed = 0;
		for (final IconUI icon : this.icons) {
			changed += "Changed".equals(icon.getToolTip()) ? 1 : 0;
		}
		assertEquals(1, changed);
		assertEquals(5000, this.made.size());
	}

	@Test
	void thereIsNoLevelPastTheLast() {
		assertThrows(IndexOutOfBoundsException.class, () -> this.icons.get(5000));
	}
}
