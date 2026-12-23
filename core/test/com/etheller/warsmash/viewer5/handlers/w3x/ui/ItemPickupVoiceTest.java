package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class ItemPickupVoiceTest {
	private final List<String> heard = new ArrayList<>();

	private void answer(final String taker, final String shown, final boolean plays) {
		ItemPickupHud.answer(taker, shown, unit -> {
			this.heard.add(unit + " speaks");
			return plays;
		}, unit -> this.heard.add(unit + " in the portrait"));
	}

	@Test
	void theShownUnitSpeaksWithItsPortrait() {
		answer("hero", "hero", true);
		assertEquals(Arrays.asList("hero speaks", "hero in the portrait"), this.heard);
	}

	@Test
	void anotherUnitSpeaksWithoutThePortrait() {
		answer("hero", "footman", true);
		answer("hero", null, true);
		assertEquals(Arrays.asList("hero speaks", "hero speaks"), this.heard);
	}

	@Test
	void thePortraitStaysStillWhileTheUnitIsStillSpeaking() {
		answer("hero", "hero", false);
		assertEquals(Arrays.asList("hero speaks"), this.heard);
	}
}
