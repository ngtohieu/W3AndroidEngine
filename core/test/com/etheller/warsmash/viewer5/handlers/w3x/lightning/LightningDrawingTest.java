package com.etheller.warsmash.viewer5.handlers.w3x.lightning;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.Buffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.List;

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

/** Lightnings are drawn without making anything new, and their triangles are given to the driver once. */
class LightningDrawingTest {
	private Runnable restoreDriver;
	private final List<short[]> triangles = new ArrayList<>();
	private int drawnElements;

	@BeforeEach
	void recordTheTriangles() {
		this.restoreDriver = new NoDrawing() {
			@Override
			public void glBufferData(final int target, final int size, final Buffer data, final int usage) {
				if ((target == GL20.GL_ELEMENT_ARRAY_BUFFER) && (LightningDrawingTest.this.triangles.size() < 100)) {
					final ShortBuffer indices = ((ShortBuffer) data).duplicate();
					final short[] copy = new short[size / 2];
					indices.get(copy);
					LightningDrawingTest.this.triangles.add(copy);
				}
			}

			@Override
			public void glDrawElements(final int mode, final int count, final int type, final int indices) {
				LightningDrawingTest.this.drawnElements = count;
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
		for (int i = 0; i < 100; i++) {
			this.triangles.add(null);
		}
		final long bytes = AllocatedBytes.perRun(() -> draw(batch, sources, 40));
		assertEquals(40 * 12, this.drawnElements);
		assertEquals(0, bytes);
	}

	@Test
	void theTrianglesGoToTheDriverOnlyWhenThereAreMoreLightningsThanBefore() {
		final LightningEffectBatch batch = batch();
		final LightningEffectNode[] sources = sources(batch, 50);
		draw(batch, sources, 3);
		draw(batch, sources, 3);
		draw(batch, sources, 1);
		assertEquals(12, this.drawnElements);
		assertEquals(1, this.triangles.size());
		draw(batch, sources, 50);
		assertEquals(50 * 12, this.drawnElements);
		assertEquals(2, this.triangles.size());
		final int[] shape = { 0, 2, 1, 2, 4, 1, 1, 4, 3, 4, 5, 3 };
		final short[] last = this.triangles.get(1);
		for (int i = 0; i < (50 * 12); i++) {
			assertEquals(((i / 12) * 6) + shape[i % 12], last[i]);
		}
	}
}
