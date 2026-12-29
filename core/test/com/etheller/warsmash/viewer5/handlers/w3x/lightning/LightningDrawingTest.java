package com.etheller.warsmash.viewer5.handlers.w3x.lightning;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;


import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.NoTexture;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.gl.CachedShaderProgram;
import com.etheller.warsmash.viewer5.gl.ClientBuffer;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** Lightnings are bent lines by the table's measures, drawn as one strip without making anything new. */
class LightningDrawingTest {
	private Runnable restoreDriver;
	private int drawnVertices;
	private int draws;

	@BeforeEach
	void countTheVertices() {
		this.restoreDriver = new NoDrawing() {
			@Override
			public void glDrawArrays(final int mode, final int first, final int count) {
				LightningDrawingTest.this.drawnVertices = count;
				LightningDrawingTest.this.draws++;
			}
		}.install();
	}

	@AfterEach
	void restore() {
		this.restoreDriver.run();
	}

	private static LightningEffectNode end(final LightningEffectModel model, final float x, final boolean source) {
		final LightningEffectNode node = TestObjects.allocate(LightningEffectNode.class);
		TestObjects.set(node, "worldLocation", new Vector3(x, 10, 50));
		TestObjects.set(node, "worldMatrix", new Matrix4());
		TestObjects.set(node, "model", model);
		TestObjects.set(node, "jitterEnds", new float[6]);
		node.color = new float[4];
		node.source = source;
		return node;
	}

	private static LightningEffectBatch batch() {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.gl = Gdx.gl;
		viewer.webGL = TestObjects.allocate(WebGL.class);
		viewer.webGL.gl = Gdx.gl;
		TestObjects.set(viewer.webGL, "emptyTexture", NoTexture.make());
		viewer.buffer = new ClientBuffer(Gdx.gl);
		final LightningEffectModelHandler handler = new LightningEffectModelHandler();
		handler.simple = new CachedShaderProgram("", "");
		final LightningEffectModel model = TestObjects.allocate(LightningEffectModel.class);
		TestObjects.set(model, "viewer", viewer);
		TestObjects.set(model, "handler", handler);
		TestObjects.set(model, "width", 20f);
		TestObjects.set(model, "avgSegLen", 100f);
		TestObjects.set(model, "noiseScale", 0.05f);
		TestObjects.set(model, "texCoordScale", 0.5f);
		final WorldScene scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(scene, "camera", new Camera());
		return new LightningEffectBatch(scene, model, null);
	}

	private static void draw(final LightningEffectBatch batch, final LightningEffectNode[] sources, final int count) {
		batch.clear();
		for (int i = 0; i < count; i++) {
			batch.add(sources[i]);
			batch.add(sources[i].friend);
		}
		batch.renderTranslucent();
	}

	private static LightningEffectNode[] sources(final LightningEffectBatch batch, final int count) {
		final LightningEffectNode[] sources = new LightningEffectNode[count];
		for (int i = 0; i < count; i++) {
			sources[i] = end((LightningEffectModel) batch.model, i, true);
			sources[i].friend = end((LightningEffectModel) batch.model, i + 300, false);
			sources[i].friend.friend = sources[i];
		}
		return sources;
	}

	@Test
	void aFrameAllocatesNothing() {
		final LightningEffectBatch batch = batch();
		final LightningEffectNode[] sources = sources(batch, 40);
		assertEquals(0, AllocatedBytes.perRun(() -> draw(batch, sources, 40)));
	}

	@Test
	void theBoltsGoIntoOneStrip() {
		final LightningEffectBatch batch = batch();
		final LightningEffectNode[] sources = sources(batch, 3);
		draw(batch, sources, 3);
		// 300 long and a segment each 100: five segments, six points, and two vertices lead to each next bolt
		assertEquals((3 * 6 * 2) + (2 * 2), this.drawnVertices);
		assertEquals(1, this.draws);
	}

	@Test
	void theInnerPointsAreOffTheLineByTheNoiseOfTheWholeLength() {
		final LightningEffectBatch batch = batch();
		final LightningEffectNode source = sources(batch, 1)[0];
		final Vector3 from = new Vector3(0, 0, 0);
		final Vector3 to = new Vector3(1600, 0, 0);
		final int points = LightningShape.points(1600, 100);
		assertEquals(19, points);
		source.updateAnimations(1 / 60f);
		float farthest = 0;
		final float[] first = source.animate(from, to, points).clone();
		for (int i = 0; i < first.length; i++) {
			assertTrue(Math.abs(first[i]) <= 80);
			farthest = Math.max(farthest, Math.abs(first[i]));
			if ((i < 3) || (i >= (first.length - 3))) {
				assertEquals(0, first[i]);
			}
		}
		assertTrue(farthest > 40);
		// without time passing the shape stays, then it moves a quarter of the way to new places
		assertEquals(first[4], source.animate(from, to, points)[4]);
		source.updateAnimations(1 / 60f);
		assertTrue(Math.abs(source.animate(from, to, points)[4] - first[4]) <= 40);
		assertEquals(0.25f, LightningShape.weight(1 / 60f), 0.0001f);
	}
}
