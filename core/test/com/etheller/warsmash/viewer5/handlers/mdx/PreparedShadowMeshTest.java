package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.RawOpenGLTextureResource;
import com.etheller.warsmash.viewer5.Resource;
import com.etheller.warsmash.viewer5.SceneLightManager;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;

/** The coarse mesh of a model's shadow made from the file is the one that would be read back from the GPU. */
class PreparedShadowMeshTest {
	/** A driver that keeps what is put into its buffers. */
	private static final class Buffers extends NoDrawing {
		private final Map<Integer, byte[]> contents = new HashMap<>();
		private final Map<Integer, Integer> bound = new HashMap<>();
		private int readBacks;

		private static byte[] bytes(final Buffer data, final int length) {
			final byte[] bytes = new byte[length];
			((ByteBuffer) data).duplicate().get(bytes);
			return bytes;
		}

		@Override
		public void glBindBuffer(final int target, final int buffer) {
			this.bound.put(target, buffer);
		}

		@Override
		public void glBufferData(final int target, final int size, final Buffer data, final int usage) {
			this.contents.put(this.bound.get(target), data == null ? new byte[size] : bytes(data, size));
		}

		@Override
		public void glBufferSubData(final int target, final int offset, final int size, final Buffer data) {
			System.arraycopy(bytes(data, size), 0, this.contents.get(this.bound.get(target)), offset, size);
		}

		@Override
		public Buffer glMapBufferRange(final int target, final int offset, final int length, final int access) {
			this.readBacks++;
			return ByteBuffer.wrap(this.contents.get(this.bound.get(target)), offset, length).slice()
					.order(ByteOrder.nativeOrder());
		}
	}

	private static final class TestTexture extends RawOpenGLTextureResource {
		private TestTexture(final ModelViewer viewer) {
			super(viewer, ".dds", null, "a.dds", null);
		}

		@Override
		protected void load(final java.io.InputStream src, final Object options) {
		}

		@Override
		protected void lateLoad() {
		}
	}

	private static final class TestViewer extends ModelViewer {
		private boolean shadowMeshes;

		private TestViewer() {
			super(null, null);
		}

		@Override
		public SceneLightManager createLightManager(final boolean simple) {
			return null;
		}

		@Override
		public Resource load(final String src, final PathSolver pathSolver, final Object solverParams) {
			return new TestTexture(this);
		}

		@Override
		public boolean isPreparingShadowMeshes() {
			return this.shadowMeshes;
		}
	}

	/** Runs what it is given when told to. */
	private static final class Later extends AbstractExecutorService {
		private final Deque<Runnable> tasks = new ArrayDeque<>();

		@Override
		public void execute(final Runnable command) {
			this.tasks.add(command);
		}

		private void runAll() {
			while (!this.tasks.isEmpty()) {
				this.tasks.poll().run();
			}
		}

		@Override
		public void shutdown() {
		}

		@Override
		public List<Runnable> shutdownNow() {
			return null;
		}

		@Override
		public boolean isShutdown() {
			return false;
		}

		@Override
		public boolean isTerminated() {
			return false;
		}

		@Override
		public boolean awaitTermination(final long timeout, final TimeUnit unit) {
			return true;
		}
	}

	private Runnable restoreDriver;
	private Buffers driver;
	private TestViewer viewer;
	private final Later helper = new Later();

	@BeforeEach
	void setUp() {
		this.driver = new Buffers();
		this.restoreDriver = this.driver.install();
		// without an application the parts kept outside the heap are plain buffers, for which nothing native is asked
		Gdx.app = null;
		this.viewer = TestObjects.allocate(TestViewer.class);
		this.viewer.gl = Gdx.gl;
		TestObjects.set(this.viewer, "foundSources", new HashMap<>());
		this.viewer.dataSource = (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(),
				new Class<?>[] { DataSource.class },
				(proxy, method, args) -> method.getReturnType() == boolean.class ? (Object) false : null);
	}

	@AfterEach
	void tearDown() {
		this.restoreDriver.run();
	}

	private static MdlxGeoset geoset(final Random random, final int vertices, final int materialId, final int uvSets,
			final int bones) {
		final float[] positions = new float[vertices * 3];
		for (int i = 0; i < positions.length; i++) {
			positions[i] = (random.nextFloat() * 160) - 60;
		}
		final short[] skin = new short[vertices * 8];
		for (int v = 0; v < vertices; v++) {
			for (int j = 0; j < 4; j++) {
				skin[(v * 8) + j] = (short) random.nextInt(bones);
				skin[(v * 8) + 4 + j] = (short) random.nextInt(256);
			}
		}
		final float[][] uvs = new float[uvSets][vertices * 2];
		for (final float[] set : uvs) {
			for (int i = 0; i < set.length; i++) {
				set[i] = random.nextInt(64) / 64f;
			}
		}
		final short[] faces = new short[vertices * 3];
		for (int i = 0; i < faces.length; i++) {
			faces[i] = (short) random.nextInt(vertices);
		}
		final MdlxGeoset geoset = new MdlxGeoset();
		geoset.setVertices(positions);
		geoset.setNormals(new float[vertices * 3]);
		geoset.tangents = new float[vertices * 4];
		geoset.skin = skin;
		geoset.setUvSets(uvs);
		geoset.setFaces(faces);
		geoset.setFaceTypeGroups(new long[] { 4 });
		geoset.setFaceGroups(new long[] { faces.length });
		geoset.setVertexGroups(new short[0]);
		geoset.setMatrixGroups(new long[] { 0 });
		geoset.setMatrixIndices(new long[0]);
		geoset.setMaterialId(materialId);
		return geoset;
	}

	/** An HD model of a few geosets of all sorts. */
	private static byte[] file(final Random random) {
		final MdlxModel file = new MdlxModel();
		file.version = 1000;
		for (int i = 0; i < 4; i++) {
			final MdlxTexture texture = new MdlxTexture();
			texture.setPath("t" + i + ".dds");
			texture.setReplaceableId(i == 3 ? 2 : 0);
			file.getTextures().add(texture);
		}
		for (int i = 0; i < 4; i++) {
			final MdlxBone bone = new MdlxBone();
			bone.setName("Bone" + i);
			bone.setObjectId(i);
			file.getBones().add(bone);
			file.getPivotPoints().add(new float[3]);
		}
		final int geosets = 1 + random.nextInt(5);
		for (int g = 0; g < geosets; g++) {
			final int uvSets = 1 + random.nextInt(2);
			final MdlxMaterial material = new MdlxMaterial();
			material.shader = random.nextInt(6) == 0 ? "Shader_SD_FixedFunction" : "Shader_HD_DefaultUnit";
			// An HD material without its six maps is drawn as a Classic one.
			final int layers = (random.nextInt(8) == 0 ? 1 : 6) + random.nextInt(3);
			for (int l = 0; l < layers; l++) {
				final MdlxLayer layer = new MdlxLayer();
				layer.setFilterMode(MdlxLayer.FilterMode.values()[random.nextInt(4)]);
				layer.setTextureId(random.nextInt(4));
				layer.setCoordId(random.nextInt(uvSets));
				material.getLayers().add(layer);
			}
			file.getMaterials().add(material);
			final int[] sizes = { 3, 16, 17, 700, 1200, 1500 };
			file.getGeosets().add(geoset(random, sizes[random.nextInt(sizes.length)], g, uvSets,
					random.nextInt(12) == 0 ? 300 : 4));
		}
		if (random.nextInt(4) == 0) {
			file.getExtent().setMin(new float[] { 1, 1, 1 });
			file.getExtent().setMax(new float[] { -1, -1, -1 });
		}
		else {
			file.getExtent().setMin(new float[] { -60, -60, -60 });
			file.getExtent().setMax(new float[] { 100, 100, 100 });
		}
		final ByteBuffer written = file.saveMdx();
		final byte[] bytes = new byte[written.remaining()];
		written.get(bytes);
		return bytes;
	}

	private MdxModel model(final byte[] file, final boolean prepared, final boolean helperIsQuick) {
		this.viewer.shadowMeshes = prepared;
		final MdxModel model = new MdxModel(null, this.viewer, ".mdx", PathSolver.DEFAULT, "a.mdx");
		assertTrue(model.prepareLater(new ByteArrayInputStream(file), this.helper));
		this.helper.tasks.poll().run();
		if (helperIsQuick) {
			this.helper.runAll();
		}
		assertTrue(model.buildPrepared(Long.MAX_VALUE));
		assertTrue(model.ok);
		return model;
	}

	private void assertSame(final ShadowMesh expected, final ShadowMesh is) {
		if (expected == null) {
			assertNull(is);
			return;
		}
		assertNotNull(is);
		assertArrayEquals(this.driver.contents.get(expected.vertexBuffer), this.driver.contents.get(is.vertexBuffer));
		assertArrayEquals(this.driver.contents.get(expected.indexBuffer), this.driver.contents.get(is.indexBuffer));
		assertArrayEquals(expected.first, is.first);
		assertArrayEquals(expected.count, is.count);
		assertArrayEquals(expected.cutout, is.cutout);
	}

	@Test
	void itIsTheMeshReadBackFromTheBuffers() {
		int meshes = 0;
		int without = 0;
		for (int seed = 0; seed < 300; seed++) {
			final byte[] file = file(new Random(seed));
			for (final boolean exactCutouts : new boolean[] { false, true }) {
				final ShadowMesh readBack = model(file, false, true).shadowMesh(exactCutouts);
				this.driver.readBacks = 0;
				final ShadowMesh prepared = model(file, true, true).shadowMesh(exactCutouts);
				assertSame(readBack, prepared);
				if (readBack != null) {
					assertEquals(0, this.driver.readBacks, "the frame waits for the GPU");
					meshes++;
				}
				else {
					without++;
				}
			}
		}
		assertTrue(meshes > 300);
		assertTrue(without > 20);
	}

	@Test
	void aModelSeenBeforeItsHelperIsDoneHasItAsWell() {
		final byte[] file = file(new Random(1));
		final ShadowMesh readBack = model(file, false, true).shadowMesh(false);
		assertNotNull(readBack);
		final MdxModel model = model(file, true, false);
		assertSame(readBack, model.shadowMesh(false));
		this.helper.runAll();
		assertSame(readBack, model.shadowMesh(false));
	}

	@Test
	void aModelDrawnBothWaysHasBoth() {
		final byte[] file = file(new Random(1));
		final MdxModel model = model(file, true, true);
		assertSame(model(file, false, true).shadowMesh(true), model.shadowMesh(true));
		assertSame(model(file, false, true).shadowMesh(false), model.shadowMesh(false));
	}
}
