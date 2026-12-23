package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.Buffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.gl.DataTexture;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** Every shadow is drawn from the buffers of its own model, whatever ground the ones before it fell on. */
class ShadowMeshBindingTest {
	/** Draws are noted with the buffer of the indices and the one the attributes were set from. */
	private static final class Buffers extends NoDrawing {
		private static final String[] ATTRIBUTES = { "a_position", "a_uv", "a_bones" };
		private int arrayBuffer;
		private int elementBuffer;
		private int attributesFrom;
		private int binds;
		private final List<String> draws = new ArrayList<>();

		@Override
		public void glBindBuffer(final int target, final int buffer) {
			this.binds++;
			if (target == GL20.GL_ARRAY_BUFFER) {
				this.arrayBuffer = buffer;
			}
			else {
				this.elementBuffer = buffer;
			}
		}

		@Override
		public void glGetProgramiv(final int program, final int name, final IntBuffer params) {
			if (name == GL20.GL_ACTIVE_ATTRIBUTES) {
				params.put(0, ATTRIBUTES.length);
			}
			else {
				super.glGetProgramiv(program, name, params);
			}
		}

		@Override
		public String glGetActiveAttrib(final int program, final int index, final IntBuffer size, final IntBuffer type) {
			return ATTRIBUTES[index];
		}

		@Override
		public void glVertexAttribPointer(final int index, final int size, final int type, final boolean normalized,
				final int stride, final int offset) {
			this.attributesFrom = this.arrayBuffer;
		}

		@Override
		public void glVertexAttribPointer(final int index, final int size, final int type, final boolean normalized,
				final int stride, final Buffer offset) {
			this.attributesFrom = this.arrayBuffer;
		}

		@Override
		public void glDrawElements(final int mode, final int count, final int type, final int offset) {
			this.draws.add(this.attributesFrom + "/" + this.elementBuffer);
		}
	}

	private static final class Caster extends MdxComplexInstance {
		private Caster() {
			super(null);
		}

		@Override
		DataTexture packedBoneTexture() {
			return null;
		}

		@Override
		public boolean bindBones(final ShaderProgram shader) {
			return true;
		}
	}

	private final Buffers driver = new Buffers();
	private Runnable restoreDriver;
	private War3MapViewer viewer;
	private WebGL webGL;
	private final MdxShadowCaster caster = new MdxShadowCaster();

	@BeforeEach
	void setUp() {
		this.restoreDriver = this.driver.install();
		this.webGL = TestObjects.allocate(WebGL.class);
		this.webGL.gl = Gdx.gl;
		TestObjects.set(this.webGL, "shaderPrograms", new HashMap<>());
		this.viewer = TestObjects.allocate(War3MapViewer.class);
		this.viewer.gl = Gdx.gl;
	}

	@AfterEach
	void restore() {
		this.restoreDriver.run();
	}

	/** An HD unit whose shadow's mesh is in these buffers. */
	private MdxComplexInstance unit(final int vertexBuffer, final int indexBuffer) {
		final ShadowMesh mesh = TestObjects.allocate(ShadowMesh.class);
		TestObjects.set(mesh, "vertexBuffer", vertexBuffer);
		TestObjects.set(mesh, "indexBuffer", indexBuffer);
		TestObjects.set(mesh, "first", new int[] { 0 });
		TestObjects.set(mesh, "count", new int[] { 3 });
		TestObjects.set(mesh, "cutout", new boolean[1]);
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		TestObjects.set(model, "viewer", this.viewer);
		TestObjects.set(model, "shadowMeshBuilt", new boolean[] { true, true });
		TestObjects.set(model, "shadowMeshes", new ShadowMesh[] { mesh, mesh });
		final Batch batch = TestObjects.allocate(Batch.class);
		TestObjects.set(batch, "geoset", TestObjects.allocate(Geoset.class));
		TestObjects.set(batch, "layer", TestObjects.allocate(Layer.class));
		model.batches = new ArrayList<>(Arrays.asList(batch));
		final BatchGroup group = new BatchGroup(model, SkinningType.Skin, true);
		group.objects.add(0);
		model.opaqueGroups = new ArrayList<>(Arrays.asList(group));
		model.translucentGroups = new ArrayList<>();
		final Caster unit = TestObjects.allocate(Caster.class);
		unit.model = model;
		unit.geosetColors = new float[][] { { 1, 1, 1, 1 } };
		unit.layerAlphas = new float[] { 1 };
		return unit;
	}

	private void shadow(final MdxComplexInstance unit, final boolean level) {
		this.caster.draw(this.webGL, unit, new Matrix4(), new Vector3(0, 0, 1), 0, level, false);
	}

	@Test
	void aUnitOnLevelGroundBetweenTwoOnASlopeLeavesThemTheirBuffers() {
		final MdxComplexInstance first = unit(1, 2);
		final MdxComplexInstance second = unit(3, 4);
		this.caster.beginFrame();
		shadow(first, false);
		shadow(second, true);
		shadow(first, false);
		shadow(second, true);
		this.caster.drawDepth(this.webGL, first, new Matrix4(), false);
		shadow(second, true);
		this.caster.drawDepth(this.webGL, first, new Matrix4(), false);
		assertEquals(Arrays.asList("1/2", "3/4", "1/2", "3/4", "1/2", "3/4", "1/2"), this.driver.draws);
	}

	@Test
	void theUnitsOfOneModelOnOneGroundAreBoundOnce() {
		final MdxComplexInstance first = unit(1, 2);
		this.caster.beginFrame();
		for (int i = 0; i < 5; i++) {
			shadow(first, false);
		}
		assertEquals(2, this.driver.binds);
		this.caster.beginFrame();
		shadow(first, false);
		assertEquals(4, this.driver.binds, "whatever a frame's other drawing bound is not taken for the mesh");
	}
}
