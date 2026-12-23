package com.etheller.warsmash.viewer5.handlers.w3x.rendersim;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.gl.CachedShaderProgram;
import com.etheller.warsmash.viewer5.handlers.blp.BlpTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.SplatModel;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CImage;
import com.etheller.warsmash.viewer5.Resource;

/** Script images lie over each other in the order they were made, however often a script moves them. */
class ScriptImagesDrawnTest {
	private static final class Viewer extends War3MapViewer {
		private Viewer() {
			super(null, null, null, null);
		}

		@Override
		public Resource load(final String src, final PathSolver pathSolver, final Object solverParams) {
			return TestObjects.allocate(BlpTexture.class);
		}
	}

	private Runnable restoreDriver;
	private int buffers;
	private final Viewer viewer = TestObjects.allocate(Viewer.class);
	private final List<SplatModel> lying = new ArrayList<>();
	private final List<CImage> images = new ArrayList<>();
	private final List<RenderImage> drawn = new ArrayList<>();

	@BeforeEach
	void makeGround() {
		this.restoreDriver = new NoDrawing() {
			@Override
			public int glGenBuffer() {
				return ++ScriptImagesDrawnTest.this.buffers;
			}
		}.install();
		final Terrain terrain = TestObjects.allocate(Terrain.class);
		TestObjects.set(terrain, "viewer", this.viewer);
		TestObjects.set(terrain, "gl", Gdx.gl30);
		TestObjects.set(terrain, "centerOffset", new float[] { -4096, -4096 });
		TestObjects.set(terrain, "uberSplatModels", new LinkedHashMap<>());
		TestObjects.set(terrain, "uberSplatModelsList", this.lying);
		this.viewer.terrain = terrain;
	}

	@AfterEach
	void restore() {
		this.restoreDriver.run();
	}

	private CImage image(final float size, final float x, final float y, final int type) {
		final CImage image = new CImage("own.blp", size, size, x, y, 0, 0, 0, type);
		image.setRenderAlways(true);
		this.images.add(image);
		this.drawn.add(new RenderImage(this.viewer));
		this.drawn.get(this.drawn.size() - 1).update(image);
		return image;
	}

	private void draw() {
		for (final SplatModel model : this.lying) {
			model.render(Gdx.gl30, new CachedShaderProgram("", ""));
		}
	}

	/** Which image is drawn first, second and so on. */
	private List<Integer> order() {
		final List<Integer> order = new ArrayList<>();
		for (final SplatModel model : this.lying) {
			for (int i = 0; i < this.drawn.size(); i++) {
				if (TestObjects.get(this.drawn.get(i), "model") == model) {
					order.add(i);
				}
			}
		}
		return order;
	}

	private float[] place(final int index) {
		return ((SplatModel.SplatMover) TestObjects.get(this.drawn.get(index), "mover")).locs;
	}

	@Test
	void movedImagesStayBetweenTheOthers() {
		image(200, 0, 0, CImage.TYPE_SELECTION);
		image(200, 0, 0, CImage.TYPE_UBERSPLAT);
		image(200, 50, 0, CImage.TYPE_UBERSPLAT);
		image(200, 90, 0, CImage.TYPE_UBERSPLAT);
		final List<Integer> asMade = List.of(1, 2, 3, 0);
		assertEquals(asMade, order());
		draw();
		this.images.get(1).setPosition(300, 170, 0);
		this.drawn.get(1).update(this.images.get(1));
		assertEquals(asMade, order());
		assertArrayEquals(new float[] { 300, 170, 500, 370 }, java.util.Arrays.copyOf(place(1), 4));
		this.images.get(2).setAboveWater(true, false);
		this.images.get(2).setConstantHeight(true, 70);
		this.drawn.get(2).update(this.images.get(2));
		assertEquals(asMade, order());
		this.images.get(1).setImageType(CImage.TYPE_SELECTION);
		this.drawn.get(1).update(this.images.get(1));
		assertEquals(List.of(2, 3, 0, 1), order());
		this.images.get(3).destroy();
		assertFalse(this.drawn.get(3).update(this.images.get(3)));
		assertFalse(this.drawn.get(3).update(this.images.get(3)));
		assertEquals(3, this.lying.size());
	}

	@Test
	void movingImagesMakesNoBuffers() {
		for (int i = 0; i < 500; i++) {
			image(128 + i, i * 7, i * 3, 1 + (i % 4));
		}
		draw();
		final int before = this.buffers;
		for (int step = 1; step <= 10; step++) {
			for (int i = 0; i < 500; i++) {
				this.images.get(i).setPosition((i * 7) + (step * 33), (i * 3) - (step * 21), 0);
				this.drawn.get(i).update(this.images.get(i));
			}
			draw();
		}
		assertEquals(before, this.buffers);
	}

	/** One that lay where no ground is, or was too large to lay, has nothing to move until it is made again. */
	@Test
	void imagesOfAnySizeAndPlaceAreMoved() {
		image(65534 * 128f, 0, 0, 1);
		image(300, 1e9f, 1e9f, 1);
		image(300, Float.NaN, 0, 1);
		image(0, 0, 0, 1);
		draw();
		for (final float x : new float[] { 10, 1e30f, -77, Float.POSITIVE_INFINITY, Float.NaN, 1e8f, 5 }) {
			for (int i = 0; i < this.images.size(); i++) {
				this.images.get(i).setPosition(x, 3, 0);
				this.drawn.get(i).update(this.images.get(i));
			}
			draw();
		}
		assertEquals(305, place(1)[2]);
	}
}
