package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL20;

class UbersplatBlendTest {
	private static final int[] BY_ALPHA = { GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA };
	private static final int[] ADDED = { GL20.GL_SRC_ALPHA, GL20.GL_ONE };

	@Test
	void anUbersplatLiesByItsAlphaWhateverItsRowSays() {
		assertArrayEquals(BY_ALPHA, EventObjectEmitterObject.splatBlendModes("UBR", 1));
		assertArrayEquals(BY_ALPHA, EventObjectEmitterObject.splatBlendModes("UBR", 0));
	}

	@Test
	void aSplatTakesTheModeOfItsRow() {
		assertArrayEquals(ADDED, EventObjectEmitterObject.splatBlendModes("SPL", 1));
		assertArrayEquals(BY_ALPHA, EventObjectEmitterObject.splatBlendModes("FPT", 0));
	}

	@Test
	void aColourChannelIsOneByte() {
		assertEquals(255, EventObjectEmitterObject.colorByte(255));
		assertEquals(0, EventObjectEmitterObject.colorByte(256));
	}
}
