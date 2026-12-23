package com.etheller.warsmash.parsers.fdf;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;

/** What a script's or the menu's name of music stands for in the skin. */
class MusicFieldTest {
	private final Element skin = new Element("Human", new DataTable(null));

	@Test
	void theEntryOfTheGameVersionGoesBeforeThePlainOne() {
		this.skin.setField("Music", "Plain.mp3");
		this.skin.setField("Music_V0", "Classic.mp3");
		this.skin.setField("Music_V1", "Expansion.mp3");
		assertEquals("Expansion.mp3", GameUI.musicField(this.skin, "Music", 1));
		assertEquals("Classic.mp3", GameUI.musicField(this.skin, "Music", 0));
	}

	@Test
	void thePlainEntryStandsForAVersionWithoutOne() {
		this.skin.setField("Music", "Plain.mp3");
		this.skin.setField("Music_V0", "Classic.mp3");
		assertEquals("Plain.mp3", GameUI.musicField(this.skin, "Music", 1));
	}

	@Test
	void aNameThatIsNoEntryIsAFileAsItIs() {
		assertEquals("Human1.mp3", GameUI.musicField(this.skin, "Human1.mp3", 1));
		assertEquals("Sound\\Music\\mp3Music\\Human1.mp3",
				GameUI.musicField(this.skin, "Sound\\Music\\mp3Music\\Human1.mp3", 1));
		assertEquals("", GameUI.musicField(this.skin, "", 1));
	}
}
