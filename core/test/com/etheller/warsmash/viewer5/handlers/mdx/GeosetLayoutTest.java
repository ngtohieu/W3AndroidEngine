package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;

/** The geosets of a model are drawn with the vertex attributes of its first one, and each still has its own vertices. */
class GeosetLayoutTest {
	private static final int VERTICES = 7;

	/** A driver that keeps what is put into its two buffers. */
	private static final class Buffers extends NoDrawing {
		private final Map<Integer, ByteBuffer> contents = new HashMap<>();

		@Override
		public void glBufferData(final int target, final int size, final Buffer data, final int usage) {
			this.contents.put(target, ByteBuffer.allocate(size).order(ByteOrder.nativeOrder()));
		}

		@Override
		public void glBufferSubData(final int target, final int offset, final int size, final Buffer data) {
			for (int i = 0; i < size; i++) {
				this.contents.get(target).put(offset + i, ((ByteBuffer) data).get(i));
			}
		}
	}

	private static final class Pointers extends ShaderProgram {
		private Map<String, int[]> at;

		private Pointers() {
			super("", "");
		}

		@Override
		public void setVertexAttribute(final String name, final int size, final int type, final boolean normalize,
				final int stride, final int offset) {
			this.at.put(name, new int[] { offset, stride });
		}
	}

	private final Buffers gl = new Buffers();
	private final Pointers shader = TestObjects.allocate(Pointers.class);

	private static float value(final int geoset, final int array, final int i) {
		return (geoset * 1000) + (array * 100) + i;
	}

	private static float[] values(final int geoset, final int array, final int perVertex) {
		final float[] values = new float[VERTICES * perVertex];
		for (int i = 0; i < values.length; i++) {
			values[i] = value(geoset, array, i);
		}
		return values;
	}

	private static MdlxGeoset geoset(final int number, final int uvSets) {
		final MdlxGeoset geoset = new MdlxGeoset();
		geoset.vertices = values(number, 0, 3);
		geoset.normals = values(number, 1, 3);
		geoset.uvSets = new float[uvSets][];
		for (int i = 0; i < uvSets; i++) {
			geoset.uvSets[i] = values(number, 2 + i, 2);
		}
		geoset.faces = new short[] { 0, 1, 2, 4, 3, 6 };
		geoset.selectionFlags = 4;
		geoset.matrixGroups = new long[] { 1 };
		geoset.matrixIndices = new long[] { number };
		geoset.vertexGroups = new short[VERTICES];
		return geoset;
	}

	private List<Geoset> upload(final MdlxGeoset... geosets) {
		final Runnable restore = this.gl.install();
		// without an application the parts kept outside the heap are plain buffers, for which nothing native is asked
		Gdx.app = null;
		try {
			final MdxModel model = TestObjects.allocate(MdxModel.class);
			final ModelViewer viewer = TestObjects.allocate(War3MapViewer.class);
			viewer.gl = this.gl;
			TestObjects.set(model, "viewer", viewer);
			TestObjects.set(model, "geosets", new ArrayList<>());
			TestObjects.set(model, "sequences", new ArrayList<>());
			TestObjects.set(model, "geosetAnimations", new ArrayList<>());
			TestObjects.set(model, "batches", new ArrayList<>());
			final Material material = TestObjects.allocate(Material.class);
			TestObjects.set(material, "layers", new ArrayList<>());
			TestObjects.set(model, "materials", new ArrayList<>(Arrays.asList(material)));
			SetupGeosets.setupGeosets(model, Arrays.asList(geosets), Arrays.asList(new MdlxMaterial()),
					false);
			return model.getGeosets();
		}
		finally {
			restore.run();
		}
	}

	private void drawsItsOwnVertices(final Geoset geoset, final int number, final int coordId) {
		this.shader.at = new HashMap<>();
		geoset.bind(this.shader, coordId);
		final short[] faces = { 0, 1, 2, 4, 3, 6 };
		final ByteBuffer elements = this.gl.contents.get(GL20.GL_ELEMENT_ARRAY_BUFFER);
		final ByteBuffer arrays = this.gl.contents.get(GL20.GL_ARRAY_BUFFER);
		final int[] position = this.shader.at.get("a_position");
		final int[] normal = this.shader.at.get("a_normal");
		final int[] uv = this.shader.at.get("a_uv");
		final int[] bones = this.shader.at.get("a_bones");
		final int[] boneNumber = this.shader.at.get("a_boneNumber");
		for (int i = 0; i < faces.length; i++) {
			final int vertex = elements.getShort(geoset.faceOffset + (i * 2)) & 0xFFFF;
			assertEquals(value(number, 0, faces[i] * 3), arrays.getFloat(position[0] + (vertex * 12)));
			assertEquals(value(number, 1, faces[i] * 3), arrays.getFloat(normal[0] + (vertex * 12)));
			assertEquals(value(number, 2 + coordId, faces[i] * 2), arrays.getFloat(uv[0] + (vertex * 8)));
			assertEquals(number + 1, arrays.get(bones[0] + (vertex * bones[1])));
			assertEquals(1, arrays.get(boneNumber[0] + (vertex * boneNumber[1])));
		}
	}

	@Test
	void geosetsThatFollowOnShareTheAttributes() {
		final List<Geoset> geosets = upload(geoset(0, 1), geoset(1, 1), geoset(2, 1));
		for (int i = 0; i < 3; i++) {
			assertSame(geosets.get(0), geosets.get(i).layout(0));
			drawsItsOwnVertices(geosets.get(i), i, 0);
		}
	}

	/** Behind a geoset with two sets of texture coordinates those of the next lie further on than its vertices. */
	@Test
	void whoseArraysLieOtherwiseHasItsOwn() {
		final List<Geoset> geosets = upload(geoset(0, 2), geoset(1, 2), geoset(2, 1), geoset(3, 1));
		assertNotSame(geosets.get(0), geosets.get(1).layout(0));
		assertSame(geosets.get(2), geosets.get(3).layout(0));
		for (int i = 0; i < 4; i++) {
			drawsItsOwnVertices(geosets.get(i), i, 0);
		}
		drawsItsOwnVertices(geosets.get(0), 0, 1);
		drawsItsOwnVertices(geosets.get(1), 1, 1);
	}

	@Test
	void theFacesOfAModelWithMoreVerticesThanTheyCanCountStayRight() {
		final MdlxGeoset big = geoset(0, 1);
		big.vertices = new float[65530 * 3];
		big.normals = new float[65530 * 3];
		big.uvSets = new float[][] { new float[65530 * 2] };
		big.vertexGroups = new short[65530];
		final List<Geoset> geosets = upload(big, geoset(1, 1));
		assertNotSame(geosets.get(0), geosets.get(1).layout(0));
		drawsItsOwnVertices(geosets.get(1), 1, 0);
	}
}
