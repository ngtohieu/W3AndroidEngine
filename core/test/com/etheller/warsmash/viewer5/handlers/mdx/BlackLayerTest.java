package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.RawOpenGLTextureResource;
import com.etheller.warsmash.viewer5.gl.WebGL.StandIn;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;

/** Models whose textures are missing, or that lack what the HD material is lit with, are not drawn black. */
class BlackLayerTest {
	private static final String HD = "Shader_HD_DefaultUnit";

	private static MdlxModel model(final String shader, final int[] textureIds, final int... replaceables) {
		final MdlxModel model = new MdlxModel();
		model.version = shader.isEmpty() ? 800 : 1000;
		model.name = "Black";
		for (int i = 0; i < replaceables.length; i++) {
			final MdlxTexture texture = new MdlxTexture();
			texture.path = replaceables[i] == 0 ? "Textures\\Map" + i + ".blp" : "";
			texture.replaceableId = replaceables[i];
			model.textures.add(texture);
		}
		final MdlxMaterial material = new MdlxMaterial();
		material.shader = shader;
		for (final int textureId : textureIds) {
			final MdlxLayer layer = new MdlxLayer();
			layer.textureId = textureId;
			material.layers.add(layer);
		}
		model.materials.add(material);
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
		if (!shader.isEmpty()) {
			geoset.skin = new short[24];
			for (int i = 0; i < 3; i++) {
				geoset.skin[(i * 8) + 4] = 255;
			}
		}
		model.geosets.add(geoset);
		final MdlxBone bone = new MdlxBone();
		bone.name = "Bone";
		bone.objectId = 0;
		bone.parentId = -1;
		model.bones.add(bone);
		model.pivotPoints.add(new float[3]);
		return model;
	}

	/** A 1 x 1 pixel picture. */
	private static byte[] picture() {
		final ByteBuffer file = ByteBuffer.allocate(18 + 4).order(ByteOrder.LITTLE_ENDIAN);
		file.put(2, (byte) 2);
		file.putShort(12, (short) 1);
		file.putShort(14, (short) 1);
		file.put(16, (byte) 32);
		return file.array();
	}

	private static MdxComplexInstance show(final ModelBench bench, final MdlxModel parsed) {
		final ByteBuffer file = parsed.saveMdx();
		file.rewind();
		final byte[] bytes = new byte[file.remaining()];
		file.get(bytes);
		final MdxModel model = bench.load("Black.mdx", bytes);
		assertTrue(model.ok);
		final MdxComplexInstance instance = (MdxComplexInstance) model.addInstance();
		bench.scene.addInstance(instance);
		bench.draws.clear();
		return instance;
	}

	private static int[] drawn(final ModelBench bench) {
		bench.frame(0.1f);
		assertEquals(1, bench.draws.size());
		return bench.draws.get(0);
	}

	private static void assertStandIn(final StandIn expected, final int bound, final String layer) {
		assertEquals(ModelBench.handle(expected), bound, layer);
	}

	@Test
	void eachMissingMapOfAnHdModelHasItsNeutralValue() {
		try (ModelBench bench = new ModelBench()) {
			show(bench, model(HD, new int[] { 0, 1, 2, 3, 4, 5 }, 0, 0, 0, 0, 1, 0));
			final int[] units = drawn(bench);
			assertStandIn(StandIn.GREY, units[0], "diffuse");
			assertStandIn(StandIn.NORMAL, units[1], "normals");
			assertStandIn(StandIn.ORM, units[2], "orm");
			assertStandIn(StandIn.BLACK, units[3], "emissive");
			assertStandIn(StandIn.WHITE, units[4], "team colour");
			assertStandIn(StandIn.BLACK, units[5], "environment");
		}
	}

	@Test
	void aLayerThatNamesNoTextureDoesNotTakeTheColourMap() {
		try (ModelBench bench = new ModelBench()) {
			show(bench, model(HD, new int[] { 0, -1, -1, -1, -1, 9 }, 0));
			final int[] units = drawn(bench);
			assertStandIn(StandIn.NORMAL, units[1], "normals");
			assertStandIn(StandIn.ORM, units[2], "orm");
			assertStandIn(StandIn.BLACK, units[3], "emissive");
			assertStandIn(StandIn.WHITE, units[4], "team colour");
			assertStandIn(StandIn.BLACK, units[5], "environment");
		}
	}

	@Test
	void anHdColourMapThatIsTheTeamColourShowsThatOfThePlayer() {
		try (ModelBench bench = new ModelBench()) {
			for (final String color : new String[] { "00", "03" }) {
				bench.put("ReplaceableTextures\\TeamColor\\TeamColor" + color + ".blp", new byte[0]);
			}
			final MdxComplexInstance instance = show(bench, model(HD, new int[] { 0, 1, 2, 3, 0, 4 }, 1, 0, 0, 0, 0));
			instance.setTeamColor(3);
			final RawOpenGLTextureResource red = (RawOpenGLTextureResource) ((MdxModel) instance.model).getTextures()
					.get(0);
			final RawOpenGLTextureResource own = (RawOpenGLTextureResource) instance.replaceableTextures[1];
			assertNotEquals(red.getGlHandle(), own.getGlHandle());
			// as if the picture could be read
			TestObjects.set(own, "fallback", false);
			assertEquals(own.getGlHandle(), drawn(bench)[0]);
		}
	}

	@Test
	void aClassicLayerWithoutItsFileIsNotBlack() {
		final StandIn[] byMode = { StandIn.GREY, StandIn.GREY, StandIn.GREY, StandIn.BLACK, StandIn.BLACK, StandIn.WHITE,
				StandIn.GREY };
		for (final MdlxLayer.FilterMode mode : MdlxLayer.FilterMode.values()) {
			try (ModelBench bench = new ModelBench()) {
				final MdlxModel model = model("", new int[] { 0 }, 0);
				model.materials.get(0).layers.get(0).filterMode = mode;
				show(bench, model);
				assertStandIn(byMode[mode.ordinal()], drawn(bench)[0], mode.toString());
			}
		}
	}

	@Test
	void aTextureThatIsThereIsDrawn() {
		try (ModelBench bench = new ModelBench()) {
			bench.viewer.addHandler(new com.etheller.warsmash.viewer5.handlers.tga.TgaHandler());
			bench.put("Textures\\Map0.tga", picture());
			final MdlxModel model = model("", new int[] { 0 }, 0);
			model.textures.get(0).path = "Textures\\Map0.tga";
			final MdxComplexInstance instance = show(bench, model);
			assertEquals(((RawOpenGLTextureResource) ((MdxModel) instance.model).getTextures().get(0)).getGlHandle(),
					drawn(bench)[0]);
		}
	}

	@Test
	void theLightIsANumberWithoutTangentsAndWithAnyNormalMap() {
		final MdlxModel model = model(HD, new int[] { 0, 0, 0, 0, 0, 0 }, 0);
		SetupGeosets.prepare(model.geosets, model.materials, false).dispose();
		assertEquals(12, model.geosets.get(0).tangents.length, "the program reads the skin as tangents");
		assertTrue(MdxShaders.fsHd(false, false).contains("sqrt(max(1.0 - dot(xy, xy), 0.0))"));
		final String vertex = MdxShaders.vsHd;
		assertTrue(vertex.indexOf("if (dot(tangent, tangent) <") < vertex.indexOf("tangent = normalize(tangent);"));
		assertTrue(vertex.contains("if (dot(tangent, tangent) <"));
	}
}
