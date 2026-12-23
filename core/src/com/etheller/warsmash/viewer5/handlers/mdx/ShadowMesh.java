package com.etheller.warsmash.viewer5.handlers.mdx;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.math.collision.BoundingBox;
import com.etheller.warsmash.util.OffHeapBlock;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;

/**
 * A coarse copy of the geometry of an HD model for the ground shadow mask. The mask is a few pixels to a unit, so
 * vertices that are moved by the same bone and lie in one small cell of the model share a vertex, and every vertex
 * follows its main bone alone. The geosets share one vertex buffer and are laid out in the order of the model's
 * batches, so that a run of consecutive visible ones is a single draw: draws and bone fetches, not triangles, are
 * what a phone's GPU spends the mask pass on. A model read by a helper thread has it made there as well; for another
 * it is read back from the model's own buffers the first time the model casts a shadow, which holds that frame up.
 */
final class ShadowMesh {
	private static final int STRIDE = 24;
	private static final int UV_OFFSET = 12;
	private static final int BONE_OFFSET = 20;
	private static final int MAX_VERTICES = 65535;
	/** The smallest cell, in the model's units, vertices are joined in. */
	private static final float MIN_CELL = 4f;
	/** A model is cut into at most this many cells along its longest side, which keeps one a pixel of the mask. */
	private static final float CELLS_ACROSS = 20f;
	/**
	 * Cut-out geosets with no more vertices than this keep their every vertex and their alpha test, as the leaves of a
	 * tree must: the shape is in the alpha. The larger ones are the bodies of units and buildings, where it only
	 * trims an edge, and are drawn solid with the rest.
	 */
	private static final int EXACT_CUTOUT_VERTICES = 1200;
	/** A blended geoset this small is a sprite or decal; as a solid it would cast the whole of its quad. */
	private static final int SPRITE_VERTICES = 16;
	/**
	 * The larger cut-out geosets of scenery (the foliage of a tall tree) are joined in cells this much finer, and by
	 * their texture coordinates, so that the narrow points of their shadow stay and are not a solid block.
	 */
	private static final float FINE_CELLS_ACROSS = 80f;
	private static final float CUTOUT_UV_STEPS = 256f;

	final int vertexBuffer;
	final int indexBuffer;
	/** For every batch of the model, where its triangles start in the index buffer, or -1 when it has none. */
	final int[] first;
	final int[] count;
	/** Whether the batch is drawn with the alpha test of its texture. */
	final boolean[] cutout;

	private ShadowMesh(final int vertexBuffer, final int indexBuffer, final int[] first, final int[] count,
			final boolean[] cutout) {
		this.vertexBuffer = vertexBuffer;
		this.indexBuffer = indexBuffer;
		this.first = first;
		this.count = count;
		this.cutout = cutout;
	}

	void bind(final ShaderProgram shader) {
		shader.setVertexAttribute("a_position", 3, GL20.GL_FLOAT, false, STRIDE, 0);
		shader.setVertexAttribute("a_uv", 2, GL20.GL_FLOAT, false, STRIDE, UV_OFFSET);
		shader.setVertexAttribute("a_bones", 4, GL20.GL_UNSIGNED_BYTE, false, STRIDE, BONE_OFFSET);
	}

	void dispose(final GL20 gl) {
		gl.glDeleteBuffer(this.vertexBuffer);
		gl.glDeleteBuffer(this.indexBuffer);
	}

	private static final class Key {
		private final int a, b, c, d, e, f;

		private Key(final int a, final int b, final int c, final int d, final int e, final int f) {
			this.a = a;
			this.b = b;
			this.c = c;
			this.d = d;
			this.e = e;
			this.f = f;
		}

		@Override
		public boolean equals(final Object o) {
			final Key k = (Key) o;
			return (this.a == k.a) && (this.b == k.b) && (this.c == k.c) && (this.d == k.d) && (this.e == k.e)
					&& (this.f == k.f);
		}

		@Override
		public int hashCode() {
			int h = this.a;
			h = (h * 31) + this.b;
			h = (h * 31) + this.c;
			h = (h * 31) + this.d;
			h = (h * 31) + this.e;
			return (h * 31) + this.f;
		}
	}

	/** The geoset of a batch, as the mesh is made from it. */
	private abstract static class Part {
		boolean hd;
		int vertices;
		int elements;
		int filterMode;
		boolean teamGlow;
		float[] positions;
		float[] uvs;
		/** For every vertex the bytes of four bones, then of their four weights. */
		byte[] skin;
		ShortBuffer faces;

		/** Fills in the arrays, or returns false when they cannot be had. */
		abstract boolean load(boolean withUvs);

		void unload() {
			this.positions = null;
			this.uvs = null;
			this.skin = null;
			this.faces = null;
		}
	}

	/** What the geometry comes to, not yet on the GPU: outside the heap, since a model may never cast a shadow. */
	private static final class Data {
		final OffHeapBlock vertices;
		final OffHeapBlock indices;
		final int[] first;
		final int[] count;
		final boolean[] cutout;

		private Data(final OffHeapBlock vertices, final OffHeapBlock indices, final int[] first, final int[] count,
				final boolean[] cutout) {
			this.vertices = vertices;
			this.indices = indices;
			this.first = first;
			this.count = count;
			this.cutout = cutout;
		}

		void free() {
			this.vertices.free();
			this.indices.free();
		}
	}

	/** The meshes of a model made from its file by a helper thread, with and without the exact cut-outs. */
	static final class Prepared {
		private final List<Part> parts;
		private final BoundingBox box;
		private Data solid;
		private Data exact;

		private Prepared(final List<Part> parts, final BoundingBox box) {
			this.parts = parts;
			this.box = box;
		}

		/** Does the work; only the data made is kept. */
		void make() {
			this.solid = compute(this.parts, this.box, false);
			this.exact = sameForBoth(this.parts) ? this.solid : compute(this.parts, this.box, true);
			this.parts.clear();
		}

		/** @return the mesh, or null when it has to be read back */
		ShadowMesh upload(final boolean exactCutouts) {
			final Data data = exactCutouts ? this.exact : this.solid;
			return data == null ? null : ShadowMesh.upload(Gdx.gl30, data);
		}

		void free() {
			if (this.solid != null) {
				this.solid.free();
			}
			if ((this.exact != null) && (this.exact != this.solid)) {
				this.exact.free();
			}
		}
	}

	private static final class ParsedPart extends Part {
		private final float[] fromPositions;
		private final float[] fromUvs;
		private final byte[] fromSkin;
		private final short[] fromFaces;

		private ParsedPart(final float[] positions, final float[] uvs, final byte[] skin, final short[] faces) {
			this.fromPositions = positions;
			this.fromUvs = uvs;
			this.fromSkin = skin;
			this.fromFaces = faces;
		}

		@Override
		boolean load(final boolean withUvs) {
			this.positions = this.fromPositions;
			this.uvs = this.fromUvs;
			this.skin = this.fromSkin;
			this.faces = ShortBuffer.wrap(this.fromFaces);
			return true;
		}
	}

	/**
	 * Takes from a parsed file what {@link Prepared#make()} needs, for the batches {@link SetupGeosets} will make of it.
	 *
	 * @return null for a model without such a mesh, and for one whose geometry is not of a piece: what is drawn then
	 *         is what lies next to it in the buffers
	 */
	static Prepared prepare(final MdlxModel parser, final SetupGeosets.Prepared geometry) {
		final List<Part> parts = new ArrayList<>();
		final List<MdlxTexture> textures = parser.getTextures();
		final List<MdlxGeoset> geosets = parser.getGeosets();
		boolean any = false;
		for (int i = 0; i < geosets.size(); i++) {
			if (!geometry.isKept(i)) {
				continue;
			}
			final MdlxGeoset geoset = geosets.get(i);
			final long materialId = geoset.getMaterialId();
			if ((materialId < 0) || (materialId >= parser.getMaterials().size())) {
				// no batch is made for it either
				continue;
			}
			final MdlxMaterial material = parser.getMaterials().get((int) materialId);
			final List<MdlxLayer> layers = material.getLayers();
			if (!SetupGeosets.drawnAsHd(geoset, material.shader, layers.size())) {
				for (int j = SetupGeosets.classicLayers(material.shader, layers.size()); j > 0; j--) {
					parts.add(new ParsedPart(null, null, null, null));
				}
				continue;
			}
			final float[] positions = geoset.getVertices();
			final float[][] uvSets = geoset.getUvSets();
			final short[] faces = geoset.getFaces();
			final byte[] skin = geometry.byteSkin(i);
			final int vertices = positions.length / 3;
			if (layers.isEmpty() || (skin == null) || (skin.length != (vertices * 8))) {
				return null;
			}
			final MdlxLayer layer = layers.get(0);
			final int coordId = (int) layer.getCoordId();
			if ((coordId < 0) || (coordId >= uvSets.length) || (uvSets[coordId].length != (vertices * 2))
					|| (layer.getTextureId() >= textures.size())) {
				return null;
			}
			for (final short face : faces) {
				if ((face & 0xFFFF) >= vertices) {
					return null;
				}
			}
			final ParsedPart part = new ParsedPart(positions, uvSets[coordId], skin, faces);
			part.hd = true;
			part.vertices = vertices;
			part.elements = faces.length;
			part.filterMode = layer.getFilterMode().ordinal();
			part.teamGlow = !textures.isEmpty() && (textures
					.get(TextureIds.valid(layer.getTextureId(), textures.size())).getReplaceableId() == 2);
			parts.add(part);
			any = true;
		}
		if (!any) {
			return null;
		}
		final float[] min = parser.getExtent().getMin().clone();
		final float[] max = parser.getExtent().getMax().clone();
		for (int i = 0; i < 3; i++) {
			if (min[i] > max[i]) {
				min[i] = max[i] = 0;
			}
		}
		return new Prepared(parts, new BoundingBox(new Vector3(min), new Vector3(max)));
	}

	private static final class BufferPart extends Part {
		private final MdxModel model;
		private final Geoset geoset;
		private final int uvOffset;

		private BufferPart(final MdxModel model, final Batch batch) {
			final Layer layer = batch.layer;
			this.model = model;
			this.geoset = batch.geoset;
			this.hd = batch.hd;
			this.vertices = this.geoset.vertices;
			this.elements = this.geoset.elements;
			this.filterMode = layer.filterMode;
			this.teamGlow = (layer.textureId < model.replaceables.size())
					&& (model.replaceables.get(layer.textureId) == 2);
			this.uvOffset = this.geoset.uvOffset + (layer.coordId * this.vertices * 8);
		}

		@Override
		boolean load(final boolean withUvs) {
			final GL30 gl = Gdx.gl30;
			this.positions = new float[this.vertices * 3];
			this.uvs = withUvs ? new float[this.vertices * 2] : null;
			this.skin = new byte[this.vertices * 8];
			final byte[] faceBytes = new byte[this.elements * 2];
			gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, this.model.arrayBuffer);
			if (!read(gl, GL20.GL_ARRAY_BUFFER, this.geoset.positionOffset, this.positions, null)
					|| (withUvs && !read(gl, GL20.GL_ARRAY_BUFFER, this.uvOffset, this.uvs, null))
					|| !read(gl, GL20.GL_ARRAY_BUFFER, this.geoset.skinOffset, null, this.skin)) {
				return false;
			}
			gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, this.model.elementBuffer);
			if (!read(gl, GL20.GL_ELEMENT_ARRAY_BUFFER, this.geoset.faceOffset, null, faceBytes)) {
				return false;
			}
			this.faces = ByteBuffer.wrap(faceBytes).order(ByteOrder.nativeOrder()).asShortBuffer();
			for (int i = 0; i < this.elements; i++) {
				this.faces.put(i, (short) (this.faces.get(i) - this.geoset.firstVertex));
			}
			return true;
		}
	}

	/**
	 * @param exactCutouts whether the small cut-out geosets keep their alpha test
	 * @return the mesh, or null when the model has to be drawn from its own buffers
	 */
	static ShadowMesh build(final MdxModel model, final boolean exactCutouts) {
		try {
			return make(model, exactCutouts);
		}
		catch (final RuntimeException e) {
			return null;
		}
	}

	private static ShadowMesh make(final MdxModel model, final boolean exactCutouts) {
		final GL30 gl = Gdx.gl30;
		if ((gl == null) || (model.arrayBuffer == 0)) {
			return null;
		}
		final List<Part> parts = new ArrayList<>();
		for (final Batch batch : model.batches) {
			if (batch.hd && ((batch.skinningType != SkinningType.Skin) || batch.geoset.wideSkin)) {
				return null;
			}
			parts.add(new BufferPart(model, batch));
		}
		final Data data = compute(parts, model.bounds.getBoundingBox(), exactCutouts);
		if (data == null) {
			return null;
		}
		final ShadowMesh mesh = upload(gl, data);
		data.free();
		return mesh;
	}

	private static boolean isCutout(final Part part, final boolean exactCutouts) {
		return (exactCutouts || ((part.filterMode == 2) && (part.vertices <= SPRITE_VERTICES)))
				&& (part.filterMode != 0);
	}

	/** Additive glows, modulated layers, the team glow and the like are light, not matter. */
	private static boolean isDrawn(final Part part) {
		return part.hd && (part.filterMode <= 2) && (part.vertices != 0) && (part.elements != 0) && !part.teamGlow;
	}

	private static boolean sameForBoth(final List<Part> parts) {
		for (final Part part : parts) {
			if (isDrawn(part) && (isCutout(part, true) != isCutout(part, false))) {
				return false;
			}
		}
		return true;
	}

	private static Data compute(final List<Part> parts, final BoundingBox box, final boolean exactCutouts) {
		final int batchCount = parts.size();
		int upperBound = 0;
		for (final Part part : parts) {
			if (part.hd) {
				upperBound += part.vertices;
			}
		}
		if ((upperBound == 0) || (upperBound > MAX_VERTICES)) {
			return null;
		}
		float cell = MIN_CELL;
		if (box != null) {
			final float size = Math.max(box.max.x - box.min.x, Math.max(box.max.y - box.min.y, box.max.z - box.min.z));
			cell = Math.max(cell, size / CELLS_ACROSS);
		}
		final float fineCell = Math.max(MIN_CELL / 2f, cell * CELLS_ACROSS / FINE_CELLS_ACROSS);
		final int[] first = new int[batchCount];
		final int[] count = new int[batchCount];
		final boolean[] cutout = new boolean[batchCount];
		Arrays.fill(first, -1);
		final ByteBuffer vertexBytes = ByteBuffer.allocate(upperBound * STRIDE).order(ByteOrder.nativeOrder());
		int[] indices = new int[1 << 12];
		int indexTotal = 0;
		int vertexTotal = 0;
		for (int bi = 0; bi < batchCount; bi++) {
			final Part part = parts.get(bi);
			final int n = part.vertices;
			if (!isDrawn(part)) {
				continue;
			}
			final boolean isCutout = isCutout(part, exactCutouts);
			final boolean exactVertices = isCutout && (n <= EXACT_CUTOUT_VERTICES);
			if (!part.load(isCutout)) {
				return null;
			}
			final float[] positions = part.positions;
			final float[] uvs = part.uvs;
			final byte[] skin = part.skin;
			final ShortBuffer faces = part.faces;

			final Map<Key, Integer> lookup = new HashMap<>();
			final int[] remap = new int[n];
			final float[] sum = new float[n * 3];
			final int[] members = new int[n];
			final int[] bones = new int[n];
			final int base = vertexTotal;
			int local = 0;
			for (int v = 0; v < n; v++) {
				// The bone with the most weight; the bytes of a skin are four bones, then their four weights.
				int bone = skin[v * 8] & 0xFF;
				int best = skin[(v * 8) + 4] & 0xFF;
				for (int j = 1; j < 4; j++) {
					final int weight = skin[(v * 8) + 4 + j] & 0xFF;
					if (weight > best) {
						best = weight;
						bone = skin[(v * 8) + j] & 0xFF;
					}
				}
				final float x = positions[v * 3];
				final float y = positions[(v * 3) + 1];
				final float z = positions[(v * 3) + 2];
				final Key key;
				if (exactVertices) {
					key = new Key(Float.floatToIntBits(x), Float.floatToIntBits(y), Float.floatToIntBits(z), bone,
							Float.floatToIntBits(uvs[v * 2]), Float.floatToIntBits(uvs[(v * 2) + 1]));
				}
				else if (isCutout) {
					key = new Key((int) Math.floor(x / fineCell), (int) Math.floor(y / fineCell),
							(int) Math.floor(z / fineCell), bone, Math.round(uvs[v * 2] * CUTOUT_UV_STEPS),
							Math.round(uvs[(v * 2) + 1] * CUTOUT_UV_STEPS));
				}
				else {
					key = new Key((int) Math.floor(x / cell), (int) Math.floor(y / cell), (int) Math.floor(z / cell),
							bone, 0, 0);
				}
				Integer slot = lookup.get(key);
				if (slot == null) {
					slot = local++;
					lookup.put(key, slot);
					bones[slot] = bone;
					if (isCutout) {
						vertexBytes.putFloat(((base + slot) * STRIDE) + UV_OFFSET, uvs[v * 2]);
						vertexBytes.putFloat(((base + slot) * STRIDE) + UV_OFFSET + 4, uvs[(v * 2) + 1]);
					}
				}
				sum[slot * 3] += x;
				sum[(slot * 3) + 1] += y;
				sum[(slot * 3) + 2] += z;
				members[slot]++;
				remap[v] = slot;
			}
			for (int s = 0; s < local; s++) {
				final int at = (base + s) * STRIDE;
				final float inv = 1f / members[s];
				vertexBytes.putFloat(at, sum[s * 3] * inv);
				vertexBytes.putFloat(at + 4, sum[(s * 3) + 1] * inv);
				vertexBytes.putFloat(at + 8, sum[(s * 3) + 2] * inv);
				if (!isCutout) {
					vertexBytes.putFloat(at + UV_OFFSET, 0f);
					vertexBytes.putFloat(at + UV_OFFSET + 4, 0f);
				}
				vertexBytes.putInt(at + BONE_OFFSET, bones[s]);
			}
			vertexTotal += local;
			first[bi] = indexTotal;
			for (int t = 0; (t + 2) < part.elements; t += 3) {
				final int p = base + remap[faces.get(t) & 0xFFFF];
				final int q = base + remap[faces.get(t + 1) & 0xFFFF];
				final int r = base + remap[faces.get(t + 2) & 0xFFFF];
				if ((p == q) || (q == r) || (p == r)) {
					continue;
				}
				if ((indexTotal + 3) > indices.length) {
					indices = Arrays.copyOf(indices, indices.length * 2);
				}
				indices[indexTotal++] = p;
				indices[indexTotal++] = q;
				indices[indexTotal++] = r;
			}
			count[bi] = indexTotal - first[bi];
			cutout[bi] = isCutout;
			part.unload();
		}
		if (indexTotal == 0) {
			return null;
		}
		final ByteBuffer indexBytes = ByteBuffer.allocate(indexTotal * 2).order(ByteOrder.nativeOrder());
		for (int i = 0; i < indexTotal; i++) {
			indexBytes.putShort(i * 2, (short) indices[i]);
		}
		return new Data(OffHeapBlock.copyOf(Arrays.copyOf(vertexBytes.array(), vertexTotal * STRIDE)),
				OffHeapBlock.copyOf(indexBytes.array()), first, count, cutout);
	}

	private static ShadowMesh upload(final GL30 gl, final Data data) {
		final int vertexBuffer = gl.glGenBuffer();
		gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, vertexBuffer);
		final ByteBuffer vertices = data.vertices.buffer();
		gl.glBufferData(GL20.GL_ARRAY_BUFFER, vertices.remaining(), vertices, GL20.GL_STATIC_DRAW);
		final int indexBuffer = gl.glGenBuffer();
		gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, indexBuffer);
		final ByteBuffer indices = data.indices.buffer();
		gl.glBufferData(GL20.GL_ELEMENT_ARRAY_BUFFER, indices.remaining(), indices, GL20.GL_STATIC_DRAW);
		return new ShadowMesh(vertexBuffer, indexBuffer, data.first, data.count, data.cutout);
	}

	/** Reads floats or bytes from the bound buffer of a target; false when the driver does not let it be mapped. */
	private static boolean read(final GL30 gl, final int target, final int offset, final float[] floats,
			final byte[] bytes) {
		final int length = floats != null ? floats.length * 4 : bytes.length;
		final java.nio.Buffer mapped = gl.glMapBufferRange(target, offset, length, GL30.GL_MAP_READ_BIT);
		if (!(mapped instanceof ByteBuffer)) {
			return false;
		}
		final ByteBuffer data = ((ByteBuffer) mapped).order(ByteOrder.nativeOrder());
		if (floats != null) {
			data.asFloatBuffer().get(floats);
		}
		else {
			data.get(bytes);
		}
		gl.glUnmapBuffer(target);
		return true;
	}
}
