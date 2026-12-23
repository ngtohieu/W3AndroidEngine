package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.gl.CachedShaderProgram;
import com.etheller.warsmash.viewer5.handlers.blp.BlpTexture;

/** The shadows and circles under walking units are moved and drawn without making anything new. */
class SplatDrawingTest {
	private Runnable restoreDriver;
	private int drawn;

	private int uploads;
	/** What is in the buffers, while they are kept. */
	private Map<Integer, ByteBuffer> kept;
	/** The corners of what was drawn that has an area: place, texture coordinates and height. */
	private final List<Float> corners = new ArrayList<>();

	@BeforeEach
	void noDrawing() {
		this.restoreDriver = new NoDrawing() {
			private final Map<Integer, Integer> bound = new HashMap<>();
			private final int[] pointers = new int[3];

			@Override
			public void glBindBuffer(final int target, final int buffer) {
				if (SplatDrawingTest.this.kept != null) {
					this.bound.put(target, buffer);
				}
			}

			@Override
			public void glBufferData(final int target, final int size, final Buffer data, final int usage) {
				if (SplatDrawingTest.this.kept != null) {
					SplatDrawingTest.this.kept.put(this.bound.get(target), ByteBuffer.allocate(size));
					if (data != null) {
						put(target, 0, size, data);
					}
				}
			}

			@Override
			public void glBufferSubData(final int target, final int offset, final int size, final Buffer data) {
				SplatDrawingTest.this.uploads++;
				if (SplatDrawingTest.this.kept != null) {
					put(target, offset, size, data);
				}
			}

			private void put(final int target, final int offset, final int size, final Buffer data) {
				final ByteBuffer content = SplatDrawingTest.this.kept.get(this.bound.get(target));
				if (data instanceof FloatBuffer) {
					for (int i = 0; i < (size / 4); i++) {
						content.putFloat(offset + (i * 4), ((FloatBuffer) data).get(i));
					}
				}
				else {
					for (int i = 0; i < (size / 2); i++) {
						content.putShort(offset + (i * 2), ((ShortBuffer) data).get(i));
					}
				}
			}

			@Override
			public void glVertexAttribPointer(final int location, final int size, final int type,
					final boolean normalized, final int stride, final int offset) {
				this.pointers[size == 3 ? 0 : size == 2 ? 1 : 2] = offset;
			}

			@Override
			public void glDrawElements(final int mode, final int count, final int type, final int indices) {
				SplatDrawingTest.this.drawn++;
				if (SplatDrawingTest.this.kept == null) {
					return;
				}
				final ByteBuffer faces = SplatDrawingTest.this.kept.get(this.bound.get(GL20.GL_ELEMENT_ARRAY_BUFFER));
				final ByteBuffer vertices = SplatDrawingTest.this.kept.get(this.bound.get(GL20.GL_ARRAY_BUFFER));
				for (int i = 0; i < count; i += 3) {
					if (faces.getShort(i * 2) == faces.getShort((i + 1) * 2)) {
						continue;
					}
					for (int j = i; j < (i + 3); j++) {
						final int vertex = faces.getShort(j * 2) & 0xFFFF;
						for (int k = 0; k < 6; k++) {
							SplatDrawingTest.this.corners.add(vertices.getFloat(k < 3
									? this.pointers[0] + (vertex * 12) + (k * 4)
									: k < 5 ? this.pointers[1] + (vertex * 8) + ((k - 3) * 4)
											: this.pointers[2] + (vertex * 4)));
						}
					}
				}
			}
		}.install();
	}

	@AfterEach
	void restore() {
		this.restoreDriver.run();
	}

	@Test
	void aFrameOfWalkingUnitsAllocatesNothing() {
		final float[] centerOffset = { -4096, -4096 };
		final SplatModel model = new SplatModel(Gdx.gl30, TestObjects.allocate(BlpTexture.class), new ArrayList<>(),
				centerOffset, new ArrayList<>(), true, false, false, false);
		final SplatModel.SplatMover[] movers = new SplatModel.SplatMover[100];
		for (int i = 0; i < movers.length; i++) {
			movers[i] = model.add(i * 40, i * 30, (i * 40) + 150, (i * 30) + 150, 3, centerOffset);
		}
		final CachedShaderProgram shader = new CachedShaderProgram("", "");
		final long bytes = AllocatedBytes.perRun(() -> {
			for (int i = 0; i < movers.length; i++) {
				movers[i].move(-7, 5, centerOffset);
			}
			for (int i = 0; i < 2; i++) {
				if (model.prepare(Gdx.gl30)) {
					model.render(Gdx.gl30, shader);
				}
			}
		});
		assertTrue(this.drawn > 0);
		assertEquals(0, bytes);
	}

	/** The size of an image is a script's own number; (65534 + 2) tiles squared is 0 in 32 bits. */
	@Test
	void anImageFarLargerThanAnyMapIsLeftOut() {
		final float[] centerOffset = { -4096, -4096 };
		assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
			for (final float size : new float[] { 65534 * 128f, 1e9f, 1e30f }) {
				final SplatModel model = new SplatModel(Gdx.gl30, TestObjects.allocate(BlpTexture.class), new ArrayList<>(),
						centerOffset, new ArrayList<>(), true, false, false, false);
				model.add(0, 0, size, size, 3, centerOffset);
				model.prepare(Gdx.gl30);
				this.drawn = 0;
				model.render(Gdx.gl30, new CachedShaderProgram("", ""));
				assertEquals(0, this.drawn);
				model.add(0, 0, 200, 200, 3, centerOffset);
				assertTrue(model.prepare(Gdx.gl30));
				model.render(Gdx.gl30, new CachedShaderProgram("", ""));
				assertEquals(1, this.drawn);
			}
		});
	}

	private List<Float> draw(final SplatModel model) {
		return draw(model, null);
	}

	private List<Float> draw(final SplatModel model, final MarkView view) {
		this.corners.clear();
		if (model.prepare(Gdx.gl30, view)) {
			model.render(Gdx.gl30, new CachedShaderProgram("", "") {
				@Override
				public void setVertexAttribute(final String name, final int size, final int type,
						final boolean normalize, final int stride, final int offset) {
					Gdx.gl30.glVertexAttribPointer(0, size, type, normalize, stride, offset);
				}
			});
		}
		return new ArrayList<>(this.corners);
	}

	private static SplatModel marks(final float[] centerOffset) {
		return new SplatModel(Gdx.gl30, TestObjects.allocate(BlpTexture.class), new ArrayList<>(), centerOffset,
				new ArrayList<>(), true, false, false, false);
	}

	@Test
	void theMarksOfAWalkingArmyAreUploadedTogether() {
		final float[] centerOffset = { -4096, -4096 };
		final SplatModel model = marks(centerOffset);
		final SplatModel.SplatMover[] movers = new SplatModel.SplatMover[300];
		for (int i = 0; i < movers.length; i++) {
			movers[i] = model.add(i * 10, i * 9, (i * 10) + 150, (i * 9) + 150, 3, centerOffset);
		}
		model.prepare(Gdx.gl30);
		this.uploads = 0;
		for (final SplatModel.SplatMover mover : movers) {
			mover.move(-7, 5, centerOffset);
		}
		model.prepare(Gdx.gl30);
		assertTrue(this.uploads <= 40, () -> this.uploads + " uploads");
		this.uploads = 0;
		model.prepare(Gdx.gl30);
		assertEquals(0, this.uploads);
	}

	/** The triangles of what was drawn that may be seen, on ground from the lowest to the highest height. */
	private static List<Float> seen(final List<Float> corners, final MarkView view, final float lowest,
			final float highest) {
		final List<Float> seen = new ArrayList<>();
		for (int i = 0; i < corners.size(); i += 18) {
			final float[] from = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
			final float[] to = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
			for (int j = i; j < (i + 18); j += 6) {
				final float height = corners.get(j + 5);
				final float[] low = { corners.get(j), corners.get(j + 1),
						corners.get(j + 2) + (height < -256 ? lowest : height) };
				final float[] high = { low[0], low[1], corners.get(j + 2) + (height < -256 ? highest : height) };
				for (int k = 0; k < 3; k++) {
					from[k] = Math.min(from[k], low[k]);
					to[k] = Math.max(to[k], high[k]);
				}
			}
			if (view.mayShow(from[0], from[1], to[0], to[1], from[2], to[2])) {
				seen.addAll(corners.subList(i, i + 18));
			}
		}
		return seen;
	}

	@Test
	void marksOutOfViewWaitUntilTheyCanBeSeen() {
		final float[] centerOffset = { -4096, -4096 };
		final Camera camera = new Camera();
		camera.viewport(new Rectangle(0, 0, 800, 600));
		camera.perspective(0.9f, 800f / 600f, 100, 12000);
		camera.moveToAndFace(new Vector3(0, -800, 800), new Vector3(0, 0, 0), new Vector3(0, 0, 1));
		camera.update();
		final MarkView view = new MarkView().set(camera.planes, 0, 200);
		final SplatModel model = marks(centerOffset);
		final SplatModel.SplatMover[] movers = new SplatModel.SplatMover[300];
		for (int i = 0; i < movers.length; i++) {
			movers[i] = model.add(3000 + (i * 2), 3000, 3150 + (i * 2), 3150, 3, centerOffset);
		}
		model.prepare(Gdx.gl30, view);
		this.uploads = 0;
		for (int frame = 0; frame < 10; frame++) {
			for (final SplatModel.SplatMover mover : movers) {
				mover.move(-7, 5, centerOffset);
				mover.setHeightAbsolute(true, frame);
			}
			model.prepare(Gdx.gl30, view);
		}
		assertEquals(0, this.uploads);
		movers[7].move(-3000, -3000, centerOffset);
		model.prepare(Gdx.gl30, view);
		assertEquals(4, this.uploads);
		movers[7].move(3000, 3000, centerOffset);
		model.prepare(Gdx.gl30, view);
		assertTrue(this.uploads > 4);
	}

	/** Whatever was done to the marks since the last draw, they are drawn as marks that were made like that. */
	@Test
	void movedMarksAreDrawnWhereTheyAre() {
		drawMovedMarks(false);
	}

	@Test
	void movedMarksInViewAreDrawnWhereTheyAre() {
		drawMovedMarks(true);
	}

	private void drawMovedMarks(final boolean looking) {
		final Camera camera = new Camera();
		camera.viewport(new Rectangle(0, 0, 800, 600));
		camera.perspective(0.9f, 800f / 600f, 100, 12000);
		final MarkView view = new MarkView();
		int unseen = 0;
		this.kept = new HashMap<>();
		final float[] centerOffset = { -4096, -4096 };
		final Random random = new Random(5);
		final SplatModel model = marks(centerOffset);
		final List<SplatModel.SplatMover> movers = new ArrayList<>();
		final Map<SplatModel.SplatMover, float[]> places = new HashMap<>();
		final Set<SplatModel.SplatMover> hidden = new HashSet<>();
		for (int frame = 0; frame < 300; frame++) {
			for (int i = random.nextInt(12); i > 0; i--) {
				final int what = movers.size() < 60 ? 0 : random.nextInt(40);
				if (what == 0) {
					final float x = random.nextInt(3000);
					final float y = random.nextInt(3000);
					final SplatModel.SplatMover mover = model.add(x, y, x + 150, y + 200, 3, centerOffset);
					movers.add(mover);
					places.put(mover, new float[] { x, y, -257 });
					continue;
				}
				final SplatModel.SplatMover mover = movers.get(random.nextInt(movers.size()));
				final float[] place = places.get(mover);
				if (what == 1) {
					movers.remove(mover);
					hidden.remove(mover);
					mover.destroy(Gdx.gl30, centerOffset);
				}
				else if (what < 6) {
					if (hidden.remove(mover)) {
						mover.show(centerOffset);
					}
					else {
						hidden.add(mover);
						mover.hide();
					}
				}
				else if (what < 10) {
					place[2] = random.nextInt(100);
					mover.setHeightAbsolute(true, place[2]);
				}
				else {
					final int step = random.nextInt(4) == 0 ? 200 : 8;
					final int x = random.nextInt(step) - (step / 2);
					final int y = random.nextInt(step) - (step / 2);
					place[0] += x;
					place[1] += y;
					mover.move(x, y, centerOffset);
				}
			}
			final SplatModel fresh = marks(centerOffset);
			for (final SplatModel.SplatMover mover : movers) {
				final float[] place = places.get(mover);
				if (!hidden.contains(mover)) {
					fresh.add(place[0], place[1], place[0] + 150, place[1] + 200, 3, centerOffset)
							.setHeightAbsolute(place[2] != -257, place[2]);
				}
			}
			List<Float> expected = draw(fresh);
			List<Float> drawn;
			if (looking) {
				final float atX = 1500 + ((float) Math.sin(frame * 0.02) * 1500);
				camera.moveToAndFace(new Vector3(atX, 700, 800), new Vector3(atX, 1500, 0), new Vector3(0, 0, 1));
				camera.update();
				view.set(camera.planes, -20, 60);
				final int all = expected.size();
				expected = seen(expected, view, -20, 60);
				drawn = seen(draw(model, view), view, -20, 60);
				unseen += all - expected.size();
			}
			else {
				drawn = draw(model);
			}
			assertEquals(expected.size(), drawn.size());
			for (int i = 0; i < expected.size(); i++) {
				assertEquals(expected.get(i), drawn.get(i), 0.001f);
			}
		}
		assertEquals(looking, unseen > 0);
	}

	/** More corners than an index can name go into a second buffer, whose first mark lies at its beginning. */
	@Test
	void theFirstMarkOfASecondBufferMovesInIt() {
		this.kept = new HashMap<>();
		final float[] centerOffset = { -4096, -4096 };
		final SplatModel moved = marks(centerOffset);
		final SplatModel fresh = marks(centerOffset);
		final List<SplatModel.SplatMover> movers = new ArrayList<>();
		for (int i = 0; i < 40; i++) {
			movers.add(moved.add(i * 8, 0, (i * 8) + 5000, 5000, 3, centerOffset));
			fresh.add((i * 8) + 5, 9, (i * 8) + 5005, 5009, 3, centerOffset);
		}
		this.drawn = 0;
		draw(moved);
		assertEquals(2, this.drawn);
		for (final SplatModel.SplatMover mover : movers) {
			mover.move(5, 9, centerOffset);
		}
		final List<Float> expected = draw(fresh);
		final List<Float> drawn = draw(moved);
		assertEquals(expected.size(), drawn.size());
		for (int i = 0; i < expected.size(); i++) {
			assertEquals(expected.get(i), drawn.get(i), 0.001f);
		}
	}
}
