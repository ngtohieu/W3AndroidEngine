package com.etheller.warsmash.viewer5.handlers.w3x.simulation.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.ClosingStream;
import com.etheller.warsmash.util.ArgbImage;

class CPathingTexturesTest {
	@Test
	void aTgaIsReadAndItsFileClosed() {
		final ClosingStream stream = ClosingStream.of(ClosingStream.tga());
		final ArgbImage texture = new CPathingTextures(stream.everyFile()).get("PathTextures\\4x4Default.tga");
		assertEquals(0xFF030201, texture.getRGB(0, 0));
		assertTrue(stream.closed);
	}

	@Test
	void aDamagedTgaIsNoTextureAndItsFileClosed() {
		final ClosingStream stream = ClosingStream.of(new byte[5]);
		assertNull(new CPathingTextures(stream.everyFile()).get("PathTextures\\4x4Default.tga"));
		assertTrue(stream.closed);
	}

	@Test
	void aBuildingWhoseTextureCannotBeReadHasAFootprintOfNoCells() {
		final CPathingTextures textures = new CPathingTextures(ClosingStream.of(new byte[5]).everyFile());
		final ArgbImage footprint = textures.getFootprint("PathTextures\\nofile.tga");
		assertEquals(0, footprint.getWidth());
		assertEquals(0, footprint.getHeight());
		assertSame(footprint, textures.getFootprint("PathTextures\\nofile.tga"));
	}

	@Test
	void aBuildingThatNamesNoTextureHasNoFootprint() {
		final CPathingTextures textures = new CPathingTextures(ClosingStream.of(ClosingStream.tga()).everyFile());
		assertNull(textures.getFootprint(""));
		assertNull(textures.getFootprint("_"));
		assertNull(textures.getFootprint(null));
	}
}
