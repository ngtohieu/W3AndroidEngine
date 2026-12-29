package com.etheller.warsmash.viewer5.handlers.w3x.lightning;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.util.PerfStats;
import com.etheller.warsmash.viewer5.*;
import com.etheller.warsmash.viewer5.gl.ANGLEInstancedArrays;
import com.etheller.warsmash.viewer5.gl.ClientBuffer;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.mdx.*;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

import java.nio.FloatBuffer;
import java.util.List;

public class LightningEffectBatch extends RenderBatch {
	private static final int LIGHTNING_EFFECT_STRIDE_BYTES = 40;
	private static final Matrix4 transposeHeap = new Matrix4();
	protected static final Vector3 lineHeap = new Vector3();
	private static final Vector3 crossHeap = new Vector3();
	private static final Vector3 pointHeap = new Vector3();
	private static final Vector3 previousHeap = new Vector3();
	/** How many vertices the last bind put into the buffer. */
	private int vertices;

	public LightningEffectBatch(Scene scene, Model<?> model, TextureMapper textureMapper) {
		super(scene, model, textureMapper);
	}

	private void bindAndUpdateBuffer(ClientBuffer buffer) {
		final int count = this.count;
		final List<ModelInstance> instances = this.instances;
		final LightningEffectModel model = (LightningEffectModel) this.model;

		// The bolt of a graphics package stays the straight ribbon with short pointed ends that it was.
		final boolean straight = (model.viewer instanceof War3MapViewer)
				&& ((War3MapViewer) model.viewer).isPackageInterface();

		// the ends are placed first, as the size of the data depends on the lengths
		int most = 0;
		for (int i = 0; i < count; i++) {
			final LightningEffectNode source = ((LightningEffectNode) instances.get(i)).getSource();
			source.refreshWorldLocation();
			source.friend.refreshWorldLocation();
			most += ((straight ? 4
					: LightningShape.points(source.worldLocation.dst(source.friend.worldLocation), model.getAvgSegLen()))
					* 2) + 2;
		}
		// Ensure there is enough memory for all of the instances data.
		buffer.reserve(most * LIGHTNING_EFFECT_STRIDE_BYTES);

		final FloatBuffer floatView = buffer.floatView;

		// "Copy" the instances into the buffer, one strip for them all
		int vertex = 0;
		for (int i = 0; i < count; i++) {
			final LightningEffectNode source = ((LightningEffectNode) instances.get(i)).getSource();
			final Vector3 from = source.worldLocation;
			final Vector3 to = source.friend.worldLocation;
			final float length = from.dst(to);
			final int points = straight ? 4 : LightningShape.points(length, model.getAvgSegLen());
			final float[] jitter = straight ? source.slideOnly() : source.animate(from, to, points);
			final float halfWidth = Math.min(length / 2, model.getWidth());
			final float tip = halfWidth / length;
			final float slide = -source.textureAnimationPosition;
			final float[] color = source.color;

			if (vertex != 0) {
				// two triangles without area lead from the last bolt to this one
				final int last = (vertex - 1) * (LIGHTNING_EFFECT_STRIDE_BYTES / 4);
				for (int k = 0; k < (LIGHTNING_EFFECT_STRIDE_BYTES / 4); k++) {
					floatView.put((vertex * (LIGHTNING_EFFECT_STRIDE_BYTES / 4)) + k, floatView.get(last + k));
				}
				vertex++;
				put(floatView, vertex++, from, slide, 0.5f, color);
			}
			previousHeap.set(from);
			for (int point = 0; point < points; point++) {
				final float along = !straight ? (float) point / (points - 1)
						: point == 0 ? 0 : point == 1 ? tip : point == 2 ? 1 - tip : 1;
				pointHeap.set(to).sub(from).scl(along).add(from);
				if (!straight) {
					pointHeap.add(jitter[point * 3], jitter[(point * 3) + 1], jitter[(point * 3) + 2]);
				}
				final boolean end = (point == 0) || (point == (points - 1));
				// both sides of an end meet at it, which gives the pointed tips
				if (end) {
					put(floatView, vertex++, pointHeap, (point == 0 ? 0 : 1) + slide, 0.5f, color);
					put(floatView, vertex++, pointHeap, (point == 0 ? 0 : 1) + slide, 0.5f, color);
				}
				else {
					lineHeap.set(pointHeap).sub(previousHeap);
					crossHeap.set(lineHeap).crs(this.scene.camera.billboardedVectors[6]).nor().scl(halfWidth);
					final float u = slide + (straight ? along : (point * 2f) / ((points * 2) - 2));
					final float nextU = straight ? u : slide + (((point * 2f) + 1) / ((points * 2) - 2));
					lineHeap.set(pointHeap).add(crossHeap);
					put(floatView, vertex++, lineHeap, u, 0, color);
					lineHeap.set(pointHeap).sub(crossHeap);
					put(floatView, vertex++, lineHeap, nextU, 1, color);
				}
				previousHeap.set(pointHeap);
			}
		}
		this.vertices = vertex;

		// Update the buffer.
		buffer.bindAndReplace(vertex * LIGHTNING_EFFECT_STRIDE_BYTES);
	}

	private static void put(final FloatBuffer floatView, final int vertex, final Vector3 at, final float u,
			final float v, final float[] color) {
		int offset = vertex * (LIGHTNING_EFFECT_STRIDE_BYTES / 4);
		floatView.put(offset++, at.x);
		floatView.put(offset++, at.y);
		floatView.put(offset++, at.z);
		floatView.put(offset++, u);
		floatView.put(offset++, v);
		floatView.put(offset++, 0);
		floatView.put(offset++, color[0]);
		floatView.put(offset++, color[1]);
		floatView.put(offset++, color[2]);
		floatView.put(offset, color[3]);
	}

	@Override
	public void add(ModelInstance instance) {
		final LightningEffectNode lightningEffectNode = (LightningEffectNode)instance;
		LightningEffectNode source = lightningEffectNode.getSource();
		if(!source.showing && !source.friend.showing) {
			super.add(source);
			lightningEffectNode.showing = true;
		}
	}

	@Override
	public void clear() {
		for (int i = 0; i < count; i++) {
			// TODO maybe this is an efficiency waste? Can we skip O(N) calculation here?
			final LightningEffectNode instance = (LightningEffectNode) instances.get(i);
			instance.showing = false;
			instance.friend.showing = false;
		}
		super.clear();
	}

	@Override
	public void renderOpaque() {
	}

	@Override
	public void renderTranslucent() {
		final int count = this.count;

		if (count != 0) {
			EmitterGroup.endSession();
			final LightningEffectModel model = (LightningEffectModel) this.model;
			Texture texture = model.texture;
			final ModelViewer viewer = model.viewer;
			final GL20 gl = viewer.gl;
			final WebGL webGL = viewer.webGL;
			final ANGLEInstancedArrays instancedArrays = webGL.instancedArrays;
			final ShaderProgram shader = model.handler.simple;
			final int position = shader.getAttributeLocation("a_position");
			final int uv = shader.getAttributeLocation("a_uv");
			final int outwardHeight = shader.getAttributeLocation("a_outwardHeight");
			final int color = shader.getAttributeLocation("a_color");
			final ClientBuffer buffer = viewer.buffer;
			final TextureMapper textureMapper = this.textureMapper;

			webGL.useShaderProgram(shader);

			this.bindAndUpdateBuffer(buffer);

			shader.setVertexAttribute(position, 3, GL20.GL_FLOAT, false, LIGHTNING_EFFECT_STRIDE_BYTES, 0);
			shader.setVertexAttribute(uv, 2, GL20.GL_FLOAT, false, LIGHTNING_EFFECT_STRIDE_BYTES, 12);
			// The shader does not read the outward height, so the driver drops the attribute (location -1), and
			// pointing at it would leave an invalid value error for the next GL error check.
			if (outwardHeight >= 0) {
				shader.setVertexAttribute(outwardHeight, 1, GL20.GL_FLOAT, false, LIGHTNING_EFFECT_STRIDE_BYTES, 20);
			}
			shader.setVertexAttribute(color, 4, GL20.GL_FLOAT, false, LIGHTNING_EFFECT_STRIDE_BYTES, 24);

			transposeHeap.set(this.scene.camera.viewProjectionMatrix);
			transposeHeap.tra();
			shader.setUniformMatrix4fv("u_VP", this.scene.camera.viewProjectionMatrix.val, 0,
					this.scene.camera.viewProjectionMatrix.val.length);

			shader.setUniformi("u_texture", 0);
			viewer.webGL.bindTexture(texture, 0);

			gl.glEnable(GL20.GL_BLEND);
			gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE);

//			gl.glEnable(GL20.GL_CULL_FACE);
			gl.glDisable(GL20.GL_CULL_FACE);

			gl.glDisable(GL20.GL_DEPTH_TEST);

			gl.glDepthMask(false);
			// the states above are not set through the model drawing's record of them
			DrawState.forget();

			PerfStats.draw();
			gl.glDrawArrays(GL20.GL_TRIANGLE_STRIP, 0, this.vertices);
		}
	}
}
