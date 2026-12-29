package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.testing.ClosingStream;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.blp.BlpDecoder;
import com.etheller.warsmash.viewer5.handlers.blp.BlpTexture;
import com.etheller.warsmash.viewer5.handlers.blp.DdsDecoder;
import com.etheller.warsmash.viewer5.handlers.blp.DdsTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** A viewer that never draws takes the size of a texture from its header and leaves the picture alone. */
class TextureSizesOnlyTest {
	private GL20 before;
	private ModelViewer viewer;
	private int uploads;

	@BeforeEach
	void setUp() {
		this.before = Gdx.gl;
		Gdx.gl = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> {
					if (method.getName().contains("TexImage2D")) {
						this.uploads++;
					}
					return method.getReturnType() == int.class ? (Object) 1
							: method.getReturnType() == boolean.class ? (Object) false : null;
				});
		this.viewer = TestObjects.allocate(War3MapViewer.class);
		this.viewer.gl = Gdx.gl;
		this.viewer.setTextureSizesOnly(true);
	}

	@AfterEach
	void tearDown() {
		Gdx.gl = this.before;
	}

	/** A BLP1 of JPEG levels. */
	private static byte[] blp(final int size, final int levels) throws IOException {
		final ByteArrayOutputStream pictures = new ByteArrayOutputStream();
		final ByteBuffer header = ByteBuffer.allocate(160).order(ByteOrder.LITTLE_ENDIAN);
		header.putInt(0, 0x31504C42).putInt(8, 8).putInt(12, size).putInt(16, size).putInt(24, levels > 1 ? 1 : 0);
		for (int level = 0; level < levels; level++) {
			final int side = size >> level;
			final BufferedImage image = new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB);
			for (int i = 0; i < (side * side); i++) {
				image.setRGB(i % side, i / side, i * 7919);
			}
			final int start = pictures.size();
			ImageIO.write(image, "jpg", pictures);
			header.putInt(28 + (level * 4), 160 + start).putInt(92 + (level * 4), pictures.size() - start);
		}
		final ByteArrayOutputStream file = new ByteArrayOutputStream();
		file.write(header.array());
		pictures.writeTo(file);
		return file.toByteArray();
	}

	private static byte[] dds(final int size, final int levels) {
		int length = 128;
		for (int level = 0; level < levels; level++) {
			final int blocks = Math.max(1, (size >> level) / 4);
			length += blocks * blocks * 8;
		}
		final ByteBuffer file = ByteBuffer.allocate(length).order(ByteOrder.LITTLE_ENDIAN);
		file.putInt(0, 0x20534444).putInt(4, 124).putInt(8, 0x21007).putInt(12, size).putInt(16, size)
				.putInt(28, levels).putInt(76, 32).putInt(80, 4).putInt(84, 0x31545844);
		return file.array();
	}

	private void checkSize(final RawOpenGLTextureResource texture, final byte[] file, final int width,
			final int height) {
		final ClosingStream stream = ClosingStream.of(file);
		texture.loadData(stream, null);
		assertEquals(width, texture.getWidth());
		assertEquals(height, texture.getHeight());
		assertEquals(0, this.uploads, "no picture is decoded or uploaded");
		assertTrue(texture.ok);
		assertTrue(stream.closed);
	}

	@Test
	void aBlpHasTheSizeItsPictureWouldHave() throws IOException {
		final byte[] file = blp(128, 3);
		for (final int limit : new int[] { 0, 64, 16 }) {
			this.viewer.setTextureSizeLimit(limit);
			final BlpDecoder decoded = BlpDecoder.decode(ByteBuffer.wrap(file), this.viewer.getTextureSizeRule(), true);
			checkSize(new BlpTexture(this.viewer, null, ".blp", null, "a.blp"), file, decoded.getWidth(),
					decoded.getHeight());
		}
	}

	@Test
	void aDdsHasTheSizeItsPictureWouldHave() throws IOException {
		final byte[] file = dds(128, 3);
		for (final int limit : new int[] { 0, 64, 16 }) {
			this.viewer.setTextureSizeLimit(limit);
			final DdsDecoder decoded = DdsDecoder.decode(ByteBuffer.wrap(file), this.viewer.getTextureSizeRule(), true);
			checkSize(new DdsTexture(this.viewer, null, ".dds", null, "a.dds"), file, decoded.getWidth(),
					decoded.getHeight());
			checkSize(new BlpTexture(this.viewer, null, ".blp", null, "a.blp"), file, decoded.getWidth(),
					decoded.getHeight());
		}
	}

	@Test
	void aShadowIsStillReadForItsPixels() throws IOException {
		final BlpTexture shadow = new BlpTexture(this.viewer, null, ".blp", null,
				"ReplaceableTextures\\Shadows\\Shadow.blp");
		shadow.loadData(new ByteArrayInputStream(blp(32, 1)), null);
		assertEquals(32 * 32 * 4, shadow.getData().remaining());
	}

	@Test
	void aPictureOfAnotherKindIsReadWhole() throws IOException {
		final ByteArrayOutputStream png = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(8, 4, BufferedImage.TYPE_INT_ARGB), "png", png);
		final BlpTexture texture = new BlpTexture(this.viewer, null, ".blp", null, "a.blp");
		texture.loadData(new ByteArrayInputStream(png.toByteArray()), null);
		assertEquals(8, texture.getWidth());
		assertEquals(4, texture.getHeight());
	}
}
