package net.warsmash.lan.maps;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.Test;

class MapPictureTest {
	private static int[] noise(final int count) {
		return new Random(3).ints(count).map(c -> c | 0xFF000000).toArray();
	}

	@Test
	void aPictureComesBackWithNearlyItsColours() {
		final int[] sent = noise(64 * 48);
		final MapPicture back = MapPicture.decode(MapPicture.encode(64, 48, sent));
		assertEquals(64, back.width);
		assertEquals(48, back.height);
		for (int i = 0; i < sent.length; i++) {
			for (int shift = 0; shift < 24; shift += 8) {
				assertTrue(Math.abs((sent[i] >> shift & 0xFF) - (back.pixels[i] >> shift & 0xFF)) <= 8);
			}
			assertEquals(0xFF, back.pixels[i] >>> 24);
		}
	}

	@Test
	void onlyWhatFitsIsSentAndHalfTheSideAlwaysFits() {
		assertNull(MapPicture.encode(128, 128, noise(128 * 128)));
		assertTrue(MapPicture.encode(64, 64, noise(64 * 64)).length <= MapPicture.MAX_BYTES);
	}

	@Test
	void damagedPicturesAreRefused() {
		final byte[] good = MapPicture.encode(32, 32, noise(32 * 32));
		assertNotNull(MapPicture.decode(good));
		assertNull(MapPicture.decode(new byte[0]));
		assertNull(MapPicture.decode(new byte[MapPicture.MAX_BYTES + 1]));
		assertNull(MapPicture.decode(Arrays.copyOf(good, good.length / 2)), "cut short");
		for (final int side : new int[] { 0, 31, 33, 129, 255 }) {
			final byte[] other = good.clone();
			other[0] = (byte) side;
			assertNull(MapPicture.decode(other), "side " + side);
		}
		// far more behind the two numbers than they say
		final java.util.zip.Deflater deflater = new java.util.zip.Deflater();
		deflater.setInput(new byte[4 << 20]);
		deflater.finish();
		final byte[] bomb = new byte[MapPicture.MAX_BYTES];
		bomb[0] = 8;
		bomb[1] = 8;
		assertTrue(deflater.deflate(bomb, 2, bomb.length - 2) > 0);
		deflater.end();
		assertNull(MapPicture.decode(bomb));
		final Random random = new Random(5);
		for (int i = 0; i < 5000; i++) {
			final byte[] other = good.clone();
			other[random.nextInt(other.length)] ^= 1 << random.nextInt(8);
			MapPicture.decode(other);
		}
	}
}
