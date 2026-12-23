package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.Buffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.BiPredicate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.RecordedContext;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.RenderScaler;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.GameOptions;

/** The pictures the world is drawn into on its way to the screen, as settings change and as the memory runs out. */
class WorldTargetsTest extends WorldFrameRig {
	/** A driver that has no memory for some of the pictures without data. */
	private static final class Memory extends NoDrawing {
		private final List<String> made = new ArrayList<>();
		private BiPredicate<Integer, Integer> refuses = (format, pixels) -> false;
		private int error;
		private int status = GL20.GL_FRAMEBUFFER_COMPLETE;

		private void make(final int format, final int width, final int height) {
			final boolean refused = this.refuses.test(format, width * height);
			this.made.add(width + "x" + height + (refused ? " refused" : ""));
			if (refused) {
				this.error = GL20.GL_OUT_OF_MEMORY;
			}
		}

		@Override
		public void glTexImage2D(final int target, final int level, final int internalformat, final int width,
				final int height, final int border, final int format, final int type, final Buffer pixels) {
			if (pixels == null) {
				make(internalformat, width, height);
			}
		}

		@Override
		public void glRenderbufferStorage(final int target, final int internalformat, final int width, final int height) {
			make(internalformat, width, height);
		}

		@Override
		public int glCheckFramebufferStatus(final int target) {
			return this.status;
		}

		@Override
		public int glGetError() {
			final int error = this.error;
			this.error = 0;
			return error;
		}
	}

	private static RecordedContext context;
	/** What the picture of the world is drawn into. */
	private int others;
	private static Memory memory;

	@Override
	NoDrawing driver() {
		if (context == null) {
			memory = new Memory();
			context = new RecordedContext(memory);
		}
		return context;
	}

	@AfterEach
	void forgetTheContext() {
		GameOptions.get().setUnitShadowMode(GameOptions.UNIT_SHADOWS_FULL);
		context = null;
	}

	private DynamicShadowManager castShadows() {
		frame();
		final DynamicShadowManager shadows = this.map.getDynamicShadowManager();
		shadows.setModelShadows(true);
		shadows.setReceiveShadows(true);
		GameOptions.get().setUnitShadowMode(GameOptions.UNIT_SHADOWS_FULL);
		for (final ModelInstance instance : this.map.worldScene.instances) {
			((MdxComplexInstance) instance).groundShadow = true;
		}
		memory.made.clear();
		this.others = targets();
		return shadows;
	}

	private int targets() {
		return context.alive().getOrDefault("Framebuffer", 0) - this.others;
	}

	@Test
	void shadowsSwitchedOffHoldNoTargets() {
		final DynamicShadowManager shadows = castShadows();
		frame();
		assertEquals(2, targets());
		assertTrue(shadows.groundShadowMask() != 0);
		GameOptions.get().setUnitShadowMode(GameOptions.UNIT_SHADOWS_OFF);
		frame();
		assertEquals(0, targets());
		assertEquals(0, shadows.groundShadowMask());
		GameOptions.get().setUnitShadowMode(GameOptions.UNIT_SHADOWS_FULL);
		frame();
		assertEquals(2, targets());
		assertEquals(Collections.emptyList(), context.faults);
	}

	@Test
	void theShadowsAreMadeSmallerUntilTheMemoryDoes() {
		final DynamicShadowManager shadows = castShadows();
		final Rectangle world = this.map.worldScene.camera.rect;
		final int width = (int) world.width;
		final int height = (int) world.height;
		memory.refuses = (format, pixels) -> pixels > (format == GL20.GL_DEPTH_COMPONENT16 ? 1 << 20
				: (width * height) / 5);
		for (int i = 0; i < 5; i++) {
			frame();
		}
		assertEquals(Arrays.asList(width + "x" + height + " refused",
				((width + 1) / 2) + "x" + ((height + 1) / 2) + " refused", ((width + 3) / 4) + "x" + ((height + 3) / 4),
				"2048x2048 refused", "1024x1024"), memory.made);
		assertEquals(2, targets());
		assertTrue(shadows.isReceiving());
		assertTrue(shadows.groundShadowMask() != 0);
		assertEquals(Collections.emptyList(), context.faults);
	}

	@Test
	void withoutAnyMemoryTheWorldIsDrawnWithoutThem() {
		final DynamicShadowManager shadows = castShadows();
		memory.refuses = (format, pixels) -> true;
		for (int i = 0; i < 5; i++) {
			frame();
		}
		assertEquals(3, memory.made.size(), memory.made.toString());
		assertFalse(shadows.isModelShadows());
		assertEquals(0, targets());
		assertEquals(Collections.emptyList(), context.faults);
	}

	/** Not for want of memory: a smaller one would be refused as well. */
	@Test
	void aDeviceThatCannotDrawIntoTheMaskIsNotAskedForSmallerOnes() {
		final DynamicShadowManager shadows = castShadows();
		memory.status = GL20.GL_FRAMEBUFFER_UNSUPPORTED;
		frame();
		assertEquals(2, memory.made.size(), "with one channel and with four: " + memory.made);
		assertFalse(shadows.isModelShadows());
	}

	@Test
	void aPictureTheMemoryDidNotDoForIsTriedAgainWhenItIsSmaller() {
		final RenderScaler scaler = new RenderScaler();
		memory.made.clear();
		memory.refuses = (format, pixels) -> pixels > 200_000;
		for (int i = 0; i < 3; i++) {
			assertFalse(scaler.begin(1000, 500, 0.8f));
		}
		assertEquals(Collections.singletonList("800x400 refused"), memory.made.subList(0, 1));
		final int tries = memory.made.size();
		assertTrue(tries <= 2, memory.made.toString());
		assertEquals(0, targets());
		assertTrue(scaler.begin(1000, 500, 0.5f));
		assertEquals(1, targets());
		// back to the size that failed: the one in use is let go
		assertFalse(scaler.begin(1000, 500, 0.8f));
		assertEquals(0, targets());
		assertEquals(tries + 2, memory.made.size());
		assertEquals(Collections.emptyList(), context.faults);
	}

	@Test
	void halfFloatsThatTookTooMuchGiveWayToEightBits() {
		final RenderScaler scaler = new RenderScaler();
		memory.refuses = (format, pixels) -> (format == GL30.GL_RGBA16F) && (pixels > 200_000);
		assertTrue(scaler.begin(1000, 500, 0.8f, true));
		assertFalse(scaler.isHdr());
		memory.made.clear();
		assertTrue(scaler.begin(1000, 500, 0.8f, true));
		assertEquals(Collections.emptyList(), memory.made);
		assertTrue(scaler.begin(1000, 500, 0.5f, true));
		assertTrue(scaler.isHdr());
		assertEquals(1, targets());
	}

	/** It is on the first unit from being laid over the ground, and nothing new was sent to a texture there since. */
	@Test
	void theMaskIsNotReadWhileItIsDrawn() {
		final DynamicShadowManager shadows = castShadows();
		frame();
		final int mask = shadows.groundShadowMask();
		final int maskTarget = (Integer) TestObjects.get(shadows, "maskFramebuffer");
		final int[] unit = { 0 };
		final int[] target = { 0 };
		final int[] bound = new int[32];
		final int[] draws = { 0, 0 };
		context.listener = (name, args) -> {
			if (name.equals("glActiveTexture")) {
				unit[0] = (Integer) args[0] - GL20.GL_TEXTURE0;
			}
			else if (name.equals("glBindTexture")) {
				bound[unit[0]] = (Integer) args[1];
			}
			else if (name.equals("glBindFramebuffer")) {
				target[0] = (Integer) args[1];
			}
			else if (name.startsWith("glDraw") && (target[0] == maskTarget)) {
				draws[bound[0] == mask ? 1 : 0]++;
			}
		};
		Gdx.gl30.glActiveTexture(GL20.GL_TEXTURE0);
		Gdx.gl30.glBindTexture(GL20.GL_TEXTURE_2D, mask);
		assertTrue(shadows.renderUnitShadowMask(this.map.webGL, this.map.worldScene, this.map.terrain));
		assertTrue(draws[0] > 0);
		assertEquals(0, draws[1]);
	}
}
