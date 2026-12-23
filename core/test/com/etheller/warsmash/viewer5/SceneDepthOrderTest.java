package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.gl.BoneAtlas;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** A scene draws its models from the farthest to the nearest, those equally far as they were found. */
class SceneDepthOrderTest {
	private static final float[] ODD = { 0f, -0f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY,
			Float.MIN_VALUE, -Float.MIN_VALUE, 7 };
	private Runnable restoreDriver;

	@BeforeEach
	void noDrawing() {
		this.restoreDriver = new NoDrawing().install();
	}

	@AfterEach
	void restore() {
		this.restoreDriver.run();
	}

	/** Bones are not packed: there is no GPU to have them. */
	private static final class NoBones extends MdxComplexInstance {
		private NoBones() {
			super(null);
		}

		@Override
		public void packBones(final BoneAtlas atlas) {
		}
	}

	private static final class CountingBatch extends RenderBatch {
		private int opaque;
		private int translucent;

		private CountingBatch(final Scene scene) {
			super(scene, null, null);
		}

		@Override
		public void renderOpaque() {
			this.opaque++;
		}

		@Override
		public void renderTranslucent() {
			this.translucent++;
		}
	}

	private static final class OneOfABatch extends MdxComplexInstance {
		private CountingBatch batch;

		private OneOfABatch() {
			super(null);
		}

		@Override
		public RenderBatch getBatch(final TextureMapper textureMapper) {
			return this.batch;
		}
	}

	private static final class FoundScene extends Scene {
		private final List<ModelInstance> found = new ArrayList<>();

		FoundScene(final ModelViewer viewer) {
			super(viewer, null);
		}

		@Override
		public void instanceMoved(final ModelInstance instance, final float x, final float y) {
		}

		@Override
		protected void innerRemove(final ModelInstance instance) {
		}

		@Override
		public void clear() {
		}

		@Override
		protected void innerUpdate(final float dt, final int frame) {
			for (int i = 0; i < this.found.size(); i++) {
				if (i < this.instances.size()) {
					this.instances.set(i, this.found.get(i));
				}
				else {
					this.instances.add(this.found.get(i));
				}
				this.currentInstance++;
			}
		}
	}

	private static FoundScene scene() {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.gl = Gdx.gl;
		TestObjects.set(viewer, "canvas", new CanvasProvider() {
			@Override
			public float getWidth() {
				return 800;
			}

			@Override
			public float getHeight() {
				return 600;
			}
		});
		return new FoundScene(viewer);
	}

	private static void fill(final FoundScene scene, final int count, final Random random, final boolean odd) {
		scene.found.clear();
		for (int i = 0; i < count; i++) {
			final ModelInstance instance = TestObjects.allocate(NoBones.class);
			instance.depth = odd && (random.nextInt(3) == 0) ? ODD[random.nextInt(ODD.length)]
					: random.nextInt(count) - (count / 3f);
			scene.found.add(instance);
		}
	}

	@Test
	void theOrderIsThatOfAStableSortByDepth() {
		final Random random = new Random(3);
		final FoundScene scene = scene();
		for (int round = 0; round < 200; round++) {
			fill(scene, random.nextInt(round < 100 ? 40 : 700), random, true);
			final List<ModelInstance> expected = new ArrayList<>(scene.found);
			expected.sort((a, b) -> Float.compare(b.depth, a.depth));
			scene.update(0);
			assertEquals(expected.size(), scene.instances.size());
			for (int i = 0; i < expected.size(); i++) {
				assertSame(expected.get(i), scene.instances.get(i));
			}
		}
	}

	@Test
	void aFrameAllocatesNothing() {
		final FoundScene scene = scene();
		fill(scene, 700, new Random(4), false);
		scene.show = true;
		assertEquals(0, AllocatedBytes.perRun(() -> scene.update(0)));
	}

	@Test
	void everyBatchIsDrawnOnceAFrameAndNothingIsMadeForIt() {
		final List<CountingBatch> batches = new ArrayList<>();
		final FoundScene scene = scene();
		for (int i = 0; i < 5; i++) {
			final OneOfABatch instance = TestObjects.allocate(OneOfABatch.class);
			instance.scene = scene;
			instance.textureMapper = new TextureMapper(null);
			instance.batch = new CountingBatch(scene);
			batches.add(instance.batch);
			scene.batchedInstances.add(instance);
		}
		scene.renderOpaque();
		scene.renderTranslucent();
		for (final CountingBatch batch : batches) {
			assertEquals(1, batch.count);
			assertEquals(1, batch.opaque);
			assertEquals(1, batch.translucent);
		}
		assertEquals(0, AllocatedBytes.perRun(() -> {
			scene.renderOpaque();
			scene.renderTranslucent();
		}));
	}
}
