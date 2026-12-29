package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.RecordedContext;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.OffHeapBlock;
import com.etheller.warsmash.viewer5.handlers.blp.DdsDecoder;

/** A large texture of a unit first seen in the middle of a game goes to the GPU over frames and ends up the same. */
class TextureUploadStepsTest {
	private static final int STEP_BYTES = 1 << 20;
	private static final int SIZE = 1024;

	/** What the driver holds: the bytes of every level and the parameters of every texture. */
	private static final class Driver {
		private final Map<Integer, Map<String, Object>> textures = new HashMap<>();
		private int bound;
		private int made;
		private long uploaded;

		private static byte[] bytes(final Object buffer, final int length) {
			final byte[] bytes = new byte[length];
			((ByteBuffer) buffer).duplicate().get(bytes);
			return bytes;
		}

		private Object call(final String name, final Object[] args, final Class<?> returned) {
			final Map<String, Object> texture = this.textures.get(this.bound);
			switch (name) {
			case "glGenTexture":
				this.textures.put(++this.made, new TreeMap<>());
				return this.made;
			case "glDeleteTexture":
				this.textures.remove(args[0]);
				return null;
			case "glBindTexture":
				this.bound = (Integer) args[1];
				return null;
			case "glTexParameteri":
				texture.put("parameter " + args[1], args[2]);
				return null;
			case "glTexImage2D":
				final int size = (Integer) args[3] * (Integer) args[4] * 4;
				texture.put("level " + args[1], args[8] == null ? new byte[size] : bytes(args[8], size));
				texture.put("form of " + args[1], args[2] + " " + args[3] + "x" + args[4]);
				this.uploaded += args[8] == null ? 0 : size;
				return null;
			case "glTexSubImage2D":
				assertEquals(0, args[2]);
				final int rowBytes = (Integer) args[4] * 4;
				final byte[] rows = bytes(args[8], rowBytes * (Integer) args[5]);
				assertEquals(rows.length, ((Buffer) args[8]).remaining());
				System.arraycopy(rows, 0, (byte[]) texture.get("level " + args[1]), (Integer) args[3] * rowBytes, rows.length);
				this.uploaded += rows.length;
				return null;
			case "glCompressedTexImage2D":
				texture.put("level " + args[1], bytes(args[7], (Integer) args[6]));
				texture.put("form of " + args[1], args[2] + " " + args[3] + "x" + args[4]);
				this.uploaded += (Integer) args[6];
				return null;
			default:
				return returned == int.class ? (Object) 1 : null;
			}
		}
	}

	private static final class TestViewer extends ModelViewer {
		private TestViewer() {
			super(null, null);
		}

		@Override
		public SceneLightManager createLightManager(final boolean simple) {
			return null;
		}

		@Override
		void reloadTexture(final RawOpenGLTextureResource texture) {
		}
	}

	private static final class TestTexture extends RawOpenGLTextureResource {
		private TestTexture(final ModelViewer viewer) {
			super(viewer, ".dds", null, "a.dds", null);
			this.ok = true;
		}

		private void pend() {
			setPending(true);
		}

		@Override
		protected void load(final InputStream src, final Object options) {
		}

		@Override
		protected void lateLoad() {
		}
	}

	private GL20 before;
	private Driver driver;
	private ModelViewer viewer;

	@BeforeEach
	void setUp() {
		this.before = Gdx.gl;
		this.driver = new Driver();
		Gdx.gl = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> this.driver.call(method.getName(), args, method.getReturnType()));
		this.viewer = TestObjects.allocate(TestViewer.class);
		this.viewer.gl = Gdx.gl;
		this.viewer.setTextureStandIns(true);
	}

	@AfterEach
	void tearDown() {
		Gdx.gl = this.before;
	}

	private static byte[] file(final int seed) {
		int bytes = 128;
		final int levels = 11;
		for (int level = 0; level < levels; level++) {
			final int blocks = Math.max(1, (SIZE >> level) / 4);
			bytes += blocks * blocks * 16;
		}
		final ByteBuffer file = ByteBuffer.allocate(bytes).order(ByteOrder.LITTLE_ENDIAN);
		new Random(seed).nextBytes(file.array());
		file.putInt(0, 0x20534444).putInt(4, 124).putInt(8, 0x21007).putInt(12, SIZE).putInt(16, SIZE);
		file.putInt(28, levels).putInt(76, 32).putInt(80, 4).putInt(84, 0x35545844);
		return file.array();
	}

	private boolean start(final TestTexture texture, final String kind, final int seed) throws Exception {
		final byte[] file = file(seed);
		return "blocks".equals(kind) ? texture.startUpload(null, DdsDecoder.blocks(OffHeapBlock.copyOf(file), 0))
				: texture.startUpload(
						DdsDecoder.decode(ByteBuffer.wrap(file), 0, true, "off heap".equals(kind)).getLevels(), null);
	}

	private void whole(final TestTexture texture, final String kind, final int seed) throws Exception {
		if ("blocks".equals(kind)) {
			texture.update(DdsDecoder.blocks(OffHeapBlock.copyOf(file(seed)), 0));
		}
		else {
			texture.update(DdsDecoder.decode(ByteBuffer.wrap(file(seed)), 0, true).getLevels(), false);
		}
	}

	private void assertSame(final TestTexture whole, final TestTexture stepped) {
		final Map<String, Object> expected = this.driver.textures.get(whole.handle);
		final Map<String, Object> is = this.driver.textures.get(stepped.handle);
		assertEquals(expected.keySet(), is.keySet());
		for (final String key : expected.keySet()) {
			if (expected.get(key) instanceof byte[]) {
				assertArrayEquals((byte[]) expected.get(key), (byte[]) is.get(key), key);
			}
			else {
				assertEquals(expected.get(key), is.get(key), key);
			}
		}
		assertEquals(whole.getWidth(), stepped.getWidth());
		assertEquals(whole.getHeight(), stepped.getHeight());
		assertArrayEquals((byte[]) TestObjects.get(whole, "stub"), (byte[]) TestObjects.get(stepped, "stub"));
	}

	@Test
	void theTextureEndsUpTheSame() throws Exception {
		for (final String kind : new String[] { "on heap", "off heap", "blocks" }) {
			final TestTexture whole = new TestTexture(this.viewer);
			whole(whole, kind, 1);
			final long bytes = this.viewer.getTextureBytes();
			final TestTexture stepped = new TestTexture(this.viewer);
			stepped.pend();
			assertTrue(start(stepped, kind, 1));
			int steps = 0;
			while (true) {
				assertTrue(stepped.isPending(), "nothing is drawn before the end");
				this.driver.uploaded = 0;
				steps++;
				final boolean over = stepped.uploadNext();
				if (!"blocks".equals(kind)) {
					assertTrue(this.driver.uploaded <= STEP_BYTES, this.driver.uploaded + " bytes in a step");
				}
				if (over) {
					break;
				}
			}
			assertFalse(stepped.isPending());
			assertFalse(stepped.isUploading());
			assertEquals("blocks".equals(kind) ? 2 : 6, steps, kind);
			assertEquals(bytes * 2, this.viewer.getTextureBytes());
			assertSame(whole, stepped);
			this.viewer.addTextureBytes(-this.viewer.getTextureBytes());
		}
	}

	@Test
	void theStandInIsDrawnUntilTheEnd() throws Exception {
		final TestTexture whole = new TestTexture(this.viewer);
		whole(whole, "off heap", 1);
		final TestTexture texture = new TestTexture(this.viewer);
		whole(texture, "off heap", 1);
		texture.evict();
		final int standIn = texture.handle;
		texture.markDrawn();
		assertFalse(texture.isPending());
		final Map<String, Object> shown = new TreeMap<>(this.driver.textures.get(standIn));
		assertTrue(start(texture, "off heap", 1));
		while (!texture.uploadNext()) {
			assertEquals(standIn, texture.handle);
			assertEquals(shown, this.driver.textures.get(standIn));
			assertFalse(texture.isPending());
		}
		assertNotEquals(standIn, texture.handle);
		assertNull(this.driver.textures.get(standIn));
		assertSame(whole, texture);
		assertTrue(texture.isBack());
		assertTrue(texture.isEvictable());
	}

	@Test
	void whoTakesTheHandleGetsTheWholeTexture() throws Exception {
		final TestTexture whole = new TestTexture(this.viewer);
		whole(whole, "on heap", 1);
		final TestTexture texture = new TestTexture(this.viewer);
		texture.pend();
		assertTrue(start(texture, "on heap", 1));
		assertFalse(texture.uploadNext());
		assertEquals(texture.getGlHandle(), texture.handle);
		assertSame(whole, texture);
		assertFalse(texture.isPending());
		assertTrue(texture.uploadNext(), "the queue still asks once more");
		assertFalse(start(texture, "on heap", 1), "a handle that is held elsewhere keeps its texture");
	}

	/** The ground marks bind the handle themselves, one read ahead of its first building only long after. */
	@Test
	void whoTakesTheHandleOfATextureLetGoHasItReadAgain() throws Exception {
		final TestTexture whole = new TestTexture(this.viewer);
		whole(whole, "off heap", 1);
		final TestTexture texture = new TestTexture(this.viewer);
		whole(texture, "off heap", 1);
		texture.evict();
		final int handle = texture.getGlHandle();
		assertFalse(texture.isEvicted());
		assertFalse(texture.isPending(), "the stand-in is drawn until then");
		whole(texture, "off heap", 1);
		assertEquals(handle, texture.handle);
		assertSame(whole, texture);
	}

	@Test
	void aTextureDisposedOnTheWayLeavesNothing() throws Exception {
		final TestTexture texture = new TestTexture(this.viewer);
		whole(texture, "off heap", 1);
		texture.evict();
		texture.markDrawn();
		assertTrue(start(texture, "off heap", 1));
		assertFalse(texture.uploadNext());
		texture.dispose();
		assertTrue(this.driver.textures.isEmpty());
		assertEquals(0, this.viewer.getTextureBytes());
		assertTrue(texture.uploadNext());
	}

	@Test
	void aContextLostOnTheWayLeavesNothingInTheNextOne() throws Exception {
		for (final String kind : new String[] { "on heap", "blocks" }) {
			final RecordedContext context = new RecordedContext(new NoDrawing());
			final Runnable restore = context.install();
			// without an application what is kept outside the heap is a plain buffer
			Gdx.app = null;
			this.viewer.gl = Gdx.gl;
			final TestTexture drawn = new TestTexture(this.viewer);
			whole(drawn, kind, 1);
			drawn.evict();
			drawn.markDrawn();
			final TestTexture pending = new TestTexture(this.viewer);
			pending.pend();
			for (final TestTexture texture : new TestTexture[] { drawn, pending }) {
				assertTrue(start(texture, kind, 1));
				assertFalse(texture.uploadNext());
			}
			final RecordedContext next = context.lose();
			drawn.dispose();
			pending.dispose();
			assertTrue(drawn.uploadNext());
			assertTrue(pending.uploadNext());
			restore.run();
			assertEquals(Collections.emptyList(), context.faults);
			assertEquals(Collections.emptyList(), next.faults);
			assertEquals(Collections.emptyMap(), next.made);
			assertEquals(0, this.viewer.getTextureBytes());
		}
	}
}
