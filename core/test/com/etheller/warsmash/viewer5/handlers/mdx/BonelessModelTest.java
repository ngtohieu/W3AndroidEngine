package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Matrix4;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.gl.BoneAtlas;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;

/** A mesh in a model that has no bones is drawn where its instance stands, as turned and as large as it. */
class BonelessModelTest {
	private static MdlxGeoset triangle() {
		final MdlxGeoset geoset = new MdlxGeoset();
		geoset.vertices = new float[] { 0, 0, 0, 10, 0, 0, 0, 10, 0 };
		geoset.normals = new float[] { 0, 0, 1, 0, 0, 1, 0, 0, 1 };
		geoset.faceTypeGroups = new long[] { 4 };
		geoset.faceGroups = new long[] { 3 };
		geoset.faces = new short[] { 0, 1, 2 };
		geoset.vertexGroups = new short[3];
		geoset.matrixGroups = new long[] { 1 };
		geoset.matrixIndices = new long[] { 0 };
		geoset.uvSets = new float[][] { new float[6] };
		return geoset;
	}

	private static byte[] file() {
		final MdlxModel model = new MdlxModel();
		model.version = 800;
		model.name = "Boneless";
		final MdlxTexture texture = new MdlxTexture();
		texture.path = "Textures\\Missing.blp";
		model.textures.add(texture);
		final MdlxMaterial material = new MdlxMaterial();
		final MdlxLayer layer = new MdlxLayer();
		layer.textureId = 0;
		material.layers.add(layer);
		model.materials.add(material);
		model.geosets.add(triangle());
		final ByteBuffer file = model.saveMdx();
		file.rewind();
		final byte[] bytes = new byte[file.remaining()];
		file.get(bytes);
		return bytes;
	}

	private static Object field(final Class<?> type, final Object of, final String name)
			throws ReflectiveOperationException {
		final Field field = type.getDeclaredField(name);
		field.setAccessible(true);
		return field.get(of);
	}

	private static float[] drawnWith(final ModelBench bench, final MdxComplexInstance instance)
			throws ReflectiveOperationException {
		assertNotNull(instance.packedBoneTexture(), "drawn without its place: in the middle of the map");
		final BoneAtlas atlas = (BoneAtlas) field(Scene.class, bench.scene, "boneAtlas");
		final int kept = (Integer) field(BoneAtlas.class, atlas, "keptRows") * BoneAtlas.WIDTH;
		final int base = instance.packedBoneBase();
		final float[] data = (float[]) field(BoneAtlas.class, atlas, base < kept ? "keptData" : "data");
		final int from = (base < kept ? base : base - kept) * 4;
		return Arrays.copyOfRange(data, from, from + 16);
	}

	@Test
	void itsMeshIsDrawnWhereItStands() throws Exception {
		try (ModelBench bench = new ModelBench()) {
			final MdxModel model = bench.load("Boneless.mdx", file());
			final MdxComplexInstance instance = (MdxComplexInstance) model.addInstance();
			instance.setLocation(new float[] { 30, 20, 5 });
			instance.setUniformScale(2);
			bench.scene.addInstance(instance);
			bench.frame(0.1f);
			float[] matrix = drawnWith(bench, instance);
			assertEquals(30, matrix[Matrix4.M03]);
			assertEquals(20, matrix[Matrix4.M13]);
			assertEquals(5, matrix[Matrix4.M23]);
			assertEquals(2, matrix[Matrix4.M00]);

			for (int i = 0; i < 80; i++) {
				bench.frame(0.1f);
			}
			assertEquals(30, drawnWith(bench, instance)[Matrix4.M03]);
			instance.setLocation(new float[] { 40, 20, 5 });
			bench.frame(0.1f);
			matrix = drawnWith(bench, instance);
			assertEquals(40, matrix[Matrix4.M03]);
		}
	}

	@Test
	void everyVertexHangsOnThatPlace() throws Exception {
		assertArrayEquals(new byte[] { 1, 0, 0, 0, 1 }, firstVertex(triangle(), "", 1, 5));
		final MdlxGeoset skinned = triangle();
		skinned.skin = new short[24];
		skinned.skin[0] = 7;
		skinned.tangents = new float[12];
		assertArrayEquals(new byte[] { 0, 0, 0, 0, (byte) 255, 0, 0, 0 },
				firstVertex(skinned, "Shader_HD_DefaultUnit", 6, 8));
	}

	private static byte[] firstVertex(final MdlxGeoset geoset, final String shader, final int layers, final int stride)
			throws ReflectiveOperationException {
		final MdlxMaterial material = new MdlxMaterial();
		material.shader = shader;
		for (int i = 0; i < layers; i++) {
			material.layers.add(new MdlxLayer());
		}
		final SetupGeosets.Prepared prepared = SetupGeosets.prepare(Arrays.asList(geoset), Arrays.asList(material), false,
				true);
		final Object out = ((Object[]) field(SetupGeosets.Prepared.class, prepared, "geosets"))[0];
		final byte[] skin = (byte[]) field(out.getClass(), out, "skin");
		assertEquals(3 * stride, skin.length);
		return Arrays.copyOf(skin, stride);
	}
}
