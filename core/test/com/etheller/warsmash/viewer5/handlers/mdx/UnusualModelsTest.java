package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Matrix4;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.ModelInstance;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.hiveworkshop.rms.parsers.mdlx.InterpolationType;
import com.hiveworkshop.rms.parsers.mdlx.MdlxAttachment;
import com.hiveworkshop.rms.parsers.mdlx.MdlxBone;
import com.hiveworkshop.rms.parsers.mdlx.MdlxCamera;
import com.hiveworkshop.rms.parsers.mdlx.MdlxCollisionShape;
import com.hiveworkshop.rms.parsers.mdlx.MdlxEventObject;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGenericObject;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeoset;
import com.hiveworkshop.rms.parsers.mdlx.MdlxGeosetAnimation;
import com.hiveworkshop.rms.parsers.mdlx.MdlxHelper;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLayer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxLight;
import com.hiveworkshop.rms.parsers.mdlx.MdlxMaterial;
import com.hiveworkshop.rms.parsers.mdlx.MdlxModel;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2;
import com.hiveworkshop.rms.parsers.mdlx.MdlxRibbonEmitter;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;
import com.hiveworkshop.rms.parsers.mdlx.MdlxTexture;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatArrayTimeline;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxFloatTimeline;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxTimeline;
import com.hiveworkshop.rms.parsers.mdlx.timeline.MdlxUInt32Timeline;

/** Whole model files made in ways the game's own are not, as custom maps have them: each is read, played and drawn. */
class UnusualModelsTest {
	/** What was drawn of a model. */
	private static final class Shown {
		MdxModel model;
		int particles;
	}

	private static Shown show(final String what, final String path, final byte[] file) {
		return assertTimeoutPreemptively(Duration.ofSeconds(30), () -> {
			try (ModelBench bench = new ModelBench()) {
				bench.put("Splats\\SplatData.slk", SPLATS.getBytes(StandardCharsets.US_ASCII));
				final Shown shown = new Shown();
				shown.model = bench.load(path, file);
				assertTrue(shown.model.ok, what + " is not shown");
				final MdxComplexInstance instance = bench.play(shown.model);
				for (final SkeletalNode node : instance.nodes) {
					for (final float value : node.getWorldMatrix(new Matrix4()).val) {
						assertTrue(Float.isFinite(value), what + " has a pose that is no place");
					}
				}
				for (final float alpha : instance.layerAlphas) {
					assertTrue(Float.isFinite(alpha), what);
				}
				shown.particles = bench.scene.updatedParticles;
				return shown;
			}
		}, what);
	}

	private static Shown binary(final String what, final MdlxModel model) {
		return show(what, "Unusual.mdx", bytes(model.saveMdx()));
	}

	private static Shown text(final String what, final MdlxModel model) {
		return show(what + " as text", "Unusual.mdl", bytes(model.saveMdl()));
	}

	@Test
	void theChunksComeInAnyOrder() {
		for (final int version : new int[] { 800, 900, 1000 }) {
			final MdlxModel model = model(version);
			if (version > 800) {
				hd(model, 6, true);
			}
			final byte[] file = bytes(model.saveMdx());
			reverse(file);
			final MdlxModel read = new MdlxModel(ByteBuffer.wrap(file));
			assertEquals(version, read.version);
			assertEquals(model.materials.get(0).shader, read.materials.get(0).shader);
			assertEquals(model.materials.get(0).layers.size(), read.materials.get(0).layers.size());
			show("version " + version + " backwards", "Unusual.mdx", file);
		}
	}

	@Test
	void aChunkNobodyKnowsIsPassedOver() {
		final byte[] rest = bytes(model(800).saveMdx());
		final ByteBuffer file = ByteBuffer.allocate(rest.length + 38).order(ByteOrder.LITTLE_ENDIAN);
		file.put(rest, 0, 4).put("WHAT".getBytes(StandardCharsets.US_ASCII)).putInt(7).put(new byte[7]);
		file.put(rest, 4, rest.length - 4).put("LAST".getBytes(StandardCharsets.US_ASCII)).putInt(15).put(new byte[15]);
		show("unknown chunks", "Unusual.mdx", file.array());
	}

	@Test
	void anEmittedModelEmitsNoModels() {
		// The model names itself; and through one attached to it.
		for (final String attached : new String[] { "", "Between.mdx" }) {
			final MdlxModel model = model(800);
			model.particleEmitters.get(0).path = "Unusual.mdl";
			model.attachments.get(0).path = attached;
			final MdlxModel between = model(800);
			between.particleEmitters.get(0).path = "Unusual.mdl";
			try (ModelBench bench = new ModelBench()) {
				bench.put("Between.mdx", bytes(between.saveMdx()));
				bench.play(bench.load("Unusual.mdx", bytes(model.saveMdx())));
				int emitting = 0;
				int emitted = 0;
				for (final ModelInstance instance : bench.scene.instances) {
					final MdxComplexInstance shown = (MdxComplexInstance) instance;
					for (final ParticleEmitter emitter : shown.particleEmitters) {
						emitting += emitter.objects.isEmpty() ? 0 : 1;
						emitted += emitter.objects.size();
					}
				}
				assertEquals(attached.isEmpty() ? 1 : 2, emitting, "attached: " + attached);
				assertTrue(emitted <= (attached.isEmpty() ? 12 : 24), "emitted " + emitted);
			}
		}
	}

	@Test
	void aLayerOfVersion1100HoldsItsTextures() {
		for (final boolean hd : new boolean[] { false, true }) {
			final MdlxModel model = model(1000);
			if (hd) {
				hd(model, 6, true);
			}
			model.materials.clear();
			final byte[] rest = bytes(model.saveMdx());
			final ByteBuffer file = ByteBuffer.allocate(rest.length + 200).order(ByteOrder.LITTLE_ENDIAN);
			file.put(rest).putInt(12, 1100);
			final int textures = hd ? 6 : 1;
			final int layer = 28 + 24 + 8 + (textures * 8);
			file.put("MTLS".getBytes(StandardCharsets.US_ASCII)).putInt(20 + layer);
			file.putInt(20 + layer).putInt(0).putInt(0);
			file.put("LAYS".getBytes(StandardCharsets.US_ASCII)).putInt(1);
			file.putInt(layer).putInt(0).putInt(0).putInt(0).putInt(-1).putInt(0).putFloat(1);
			file.putFloat(1).putFloat(1).putFloat(1).putFloat(1).putFloat(0).putFloat(0);
			file.putInt(hd ? 1 : 0).putInt(textures);
			for (int slot = 0; slot < textures; slot++) {
				file.putInt(slot % 2).putInt(slot);
			}
			final Shown shown = show("version 1100", "Unusual.mdx", Arrays.copyOf(file.array(), file.position()));
			assertEquals(textures, shown.model.layers.size());
			assertEquals(hd, shown.model.batches.get(0).hd);
			assertEquals(1, shown.model.batches.size());
		}
	}

	@Test
	void anEventOfAGlobalSequenceOfLengthZero() {
		final MdlxModel model = model(800);
		model.globalSequences.set(0, 0L);
		model.eventObjects.get(0).globalSequenceId = 0;
		binary("an event of a global sequence of length 0", model);
	}

	@Test
	void aModelWithoutTextures() {
		final MdlxModel model = model(800);
		model.textures.clear();
		assertEquals(2, binary("no textures", model).model.batches.size());
		assertEquals(2, text("no textures", model).model.batches.size());
	}

	@Test
	void whatNamesNoMaterialIsLeftOutAlone() {
		final MdlxModel noMaterials = model(800);
		noMaterials.materials.clear();
		assertEquals(0, binary("no materials", noMaterials).model.batches.size());

		final MdlxModel noLayers = model(800);
		noLayers.materials.get(0).layers.clear();
		assertEquals(0, binary("no layers", noLayers).model.batches.size());

		final MdlxModel geoset = model(800);
		geoset.geosets.add(quad());
		geoset.geosets.get(0).materialId = 0xFFFFFFFFL;
		assertEquals(2, binary("a geoset without a material", geoset).model.batches.size(), "those of the other one");

		final MdlxModel ribbon = model(800);
		ribbon.ribbonEmitters.get(0).materialId = 9;
		final Shown shown = binary("a ribbon without a material", ribbon);
		assertEquals(2, shown.model.batches.size());
		assertTrue(shown.particles > 0, "the other emitters");
	}

	@Test
	void parentsThatGoRoundInARing() {
		final MdlxModel model = model(800);
		model.bones.get(0).parentId = 2;
		model.particleEmitters.get(0).parentId = 5;
		model.particleEmitters2.get(0).parentId = 4;
		final MdxModel shown = binary("rings of parents", model).model;
		final List<Integer> nodes = new ArrayList<>(shown.hierarchy);
		Collections.sort(nodes);
		assertEquals(shown.genericObjects.size(), nodes.size());
		for (int i = 0; i < nodes.size(); i++) {
			assertEquals(i, nodes.get(i));
			final int parent = shown.nodeIndexOf(shown.genericObjects.get(i).parentId);
			assertTrue((parent == -1) || (shown.hierarchy.indexOf(parent) < shown.hierarchy.indexOf(i)),
					"a parent comes first");
		}
		assertEquals(-1, shown.genericObjects.get(0).parentId);
		assertEquals(0, shown.genericObjects.get(2).parentId, "only the first of a ring is cut off");
	}

	@Test
	void anHdMaterialWithoutAllItsMapsOrASkinIsDrawnWithItsColourMap() {
		final MdlxModel whole = model(1000);
		hd(whole, 6, true);
		assertTrue(binary("an HD material", whole).model.batches.get(0).hd);

		final MdlxModel fewLayers = model(1000);
		hd(fewLayers, 2, true);
		final MdlxModel noSkin = model(1000);
		hd(noSkin, 6, false);
		for (final MdlxModel model : new MdlxModel[] { fewLayers, noSkin }) {
			final MdxModel shown = binary("an HD material with something missing", model).model;
			assertEquals(1, shown.batches.size());
			assertFalse(shown.batches.get(0).hd);
			assertEquals(0, shown.batches.get(0).layer.index);
		}
	}

	@Test
	void textHoldsWhatTheBinaryFormDoes() {
		final MdlxModel model = model(1000);
		model.materials.get(0).layers.get(0).flags = 0x100;
		model.materials.get(0).layers.get(1).flags = 0x80;
		model.eventObjects.get(0).globalSequenceId = 0;
		final MdlxModel read = new MdlxModel(ByteBuffer.wrap(bytes(model.saveMdl())));
		assertEquals(0x100, read.materials.get(0).layers.get(0).flags);
		assertEquals(0, read.materials.get(0).layers.get(0).textureId);
		assertEquals(0x80, read.materials.get(0).layers.get(1).flags);
		assertEquals(0, read.eventObjects.get(0).globalSequenceId);
		assertArrayEquals(new long[] { 200, 2100 }, read.eventObjects.get(0).keyFrames);
		text("an unlit layer and an event of a global sequence", model);
	}

	@Test
	void theFacesOfATextModelMayBeInSeveralGroups() {
		final String faces = "Faces 2 6 {\n\tTriangles {\n\t\t{ 0, 1, 2 },\n\t\t{ 0, 2, 3 },\n\t}\n}\nMaterialID 5,\n";
		final MdlxModel read = new MdlxModel(
				ByteBuffer.wrap(("Geoset {\n" + faces + "}\n").getBytes(StandardCharsets.US_ASCII)));
		assertArrayEquals(new short[] { 0, 1, 2, 0, 2, 3 }, read.geosets.get(0).faces);
		assertEquals(5, read.geosets.get(0).materialId);
	}

	@Test
	void everythingElseUnusualIsShown() {
		final Map<String, Consumer<MdlxModel>> cases = new LinkedHashMap<>();
		cases.put("event length 0", m -> {
			m.sequences.get(0).interval[1] = 100;
			m.eventObjects.get(0).keyFrames = new long[] { 100 };
		});
		cases.put("no sequences", m -> m.sequences.clear());
		cases.put("no bones", m -> m.bones.clear());
		cases.put("length 0", m -> m.sequences.get(0).interval[1] = 100);
		cases.put("sequence backwards", m -> m.sequences.get(0).interval[1] = 0);
		cases.put("length 0 nonlooping", m -> {
			m.sequences.get(0).interval[1] = 100;
			m.sequences.get(0).flags = 1;
		});
		cases.put("global 0", m -> m.globalSequences.set(0, 0L));
		cases.put("event global", m -> m.eventObjects.get(0).globalSequenceId = 0);
		cases.put("event global missing", m -> m.eventObjects.get(0).globalSequenceId = 7);
		cases.put("event no keys", m -> m.eventObjects.get(0).keyFrames = new long[0]);
		cases.put("global id missing", m -> m.globalSequences.clear());
		cases.put("keys out of order", m -> {
			m.bones.get(0).timelines.get(0).frames = new long[] { 1100, 100, 2000 };
		});
		cases.put("keys same time", m -> {
			m.bones.get(0).timelines.get(0).frames = new long[] { 100, 100, 100 };
		});
		cases.put("one key outside", m -> {
			m.bones.get(0).timelines.clear();
			m.bones.get(0).timelines.add(vector("KGTR", -1, new long[] { 5 }, new float[] { 1, 2, 3 }));
		});
		cases.put("no keys", m -> {
			m.bones.get(0).timelines.clear();
			final MdlxFloatArrayTimeline t = vector("KGTR", -1, new long[0], new float[3]);
			t.values = new float[0][];
			m.bones.get(0).timelines.add(t);
		});
		cases.put("tangents", m -> {
			final MdlxFloatArrayTimeline t = vector("KGTR", -1, new long[] { 5 }, new float[] { 1, 2, 3 });
			t.interpolationType = InterpolationType.HERMITE;
			t.inTans = new float[][] { { 0, 0, 0 } };
			t.outTans = new float[][] { { 0, 0, 0 } };
			m.bones.get(0).timelines.add(t);
		});
		cases.put("0 matrices", m -> {
			m.geosets.get(0).matrixGroups = new long[0];
			m.geosets.get(0).matrixIndices = new long[0];
		});
		cases.put("group of 0 matrices", m -> {
			m.geosets.get(0).matrixGroups = new long[] { 0 };
			m.geosets.get(0).matrixIndices = new long[0];
		});
		cases.put("no vertex groups", m -> m.geosets.get(0).vertexGroups = new short[0]);
		cases.put("no normals", m -> m.geosets.get(0).normals = new float[0]);
		cases.put("no uv", m -> m.geosets.get(0).uvSets = new float[0][]);
		cases.put("no vertices", m -> {
			final MdlxGeoset g = m.geosets.get(0);
			g.vertices = new float[0];
			g.normals = new float[0];
			g.faces = new short[0];
			g.faceGroups = new long[] { 0 };
			g.vertexGroups = new short[0];
			g.uvSets = new float[][] { {} };
		});
		cases.put("no faces", m -> {
			final MdlxGeoset g = m.geosets.get(0);
			g.faces = new short[0];
			g.faceGroups = new long[] { 0 };
		});
		cases.put("bone index out", m -> {
			m.geosets.get(0).matrixIndices = new long[] { 77 };
		});
		cases.put("vertex group out", m -> {
			m.geosets.get(0).vertexGroups = new short[] { 9, 9, 9, 9 };
		});
		cases.put("300 bones", m -> {
			for (int i = 0; i < 300; i++) {
				final MdlxBone b = new MdlxBone();
				id(m, b, "B" + i, 0);
				m.bones.add(b);
			}
			final MdlxGeoset g = m.geosets.get(0);
			g.matrixGroups = new long[300];
			g.matrixIndices = new long[300];
			for (int i = 0; i < 300; i++) {
				g.matrixGroups[i] = 1;
				g.matrixIndices[i] = i;
			}
			g.vertexGroups = new short[] { 0, 100, 200, 255 };
		});
		cases.put("group of 300", m -> {
			for (int i = 0; i < 300; i++) {
				final MdlxBone b = new MdlxBone();
				id(m, b, "B" + i, 0);
				m.bones.add(b);
			}
			final MdlxGeoset g = m.geosets.get(0);
			g.matrixGroups = new long[] { 300 };
			g.matrixIndices = new long[300];
			for (int i = 0; i < 300; i++) {
				g.matrixIndices[i] = i;
			}
		});
		cases.put("5 layers missing", m -> {
			for (int i = 0; i < 5; i++) {
				m.materials.get(0).layers.add(layer(i + 5));
			}
		});
		cases.put("layer -1", m -> m.materials.get(0).layers.get(0).textureId = -1);
		cases.put("flipbook out", m -> {
			final MdlxUInt32Timeline t = new MdlxUInt32Timeline();
			fill(t, "KMTF", -1, new long[] { 100, 600 });
			t.interpolationType = InterpolationType.DONT_INTERP;
			t.values = new long[][] { { 1 }, { 9 } };
			m.materials.get(0).layers.get(0).timelines.add(t);
		});
		cases.put("ribbon 0", m -> {
			m.ribbonEmitters.get(0).rows = 0;
			m.ribbonEmitters.get(0).columns = 0;
			m.ribbonEmitters.get(0).lifeSpan = 0;
		});
		cases.put("ribbon rate 0", m -> m.ribbonEmitters.get(0).emissionRate = 0);
		cases.put("replaceables", m -> {
			for (int i = 0; i < 100; i++) {
				m.textures.add(texture(i, ""));
				m.materials.get(0).layers.add(layer(i + 2));
			}
		});
		cases.put("replaceable -1", m -> {
			m.textures.add(texture(-1, ""));
			m.materials.get(0).layers.add(layer(2));
			m.particleEmitters2.get(0).replaceableId = 4294967295L;
		});
		cases.put("attachment id", m -> {
			m.attachments.get(0).attachmentId = -1;
			m.attachments.get(0).path = "Missing.mdl";
		});
		cases.put("attachment path odd", m -> m.attachments.get(0).path = "abc");
		cases.put("spawner path odd", m -> m.particleEmitters.get(0).path = "abc");
		cases.put("no pivots", m -> m.pivotPoints.clear());
		cases.put("rate 0", m -> {
			m.particleEmitters.get(0).emissionRate = 0;
			m.particleEmitters2.get(0).emissionRate = 0;
			m.ribbonEmitters.get(0).emissionRate = 0;
		});
		cases.put("life 0", m -> {
			m.particleEmitters.get(0).lifeSpan = 0;
			m.particleEmitters2.get(0).lifeSpan = 0;
			m.ribbonEmitters.get(0).lifeSpan = 0;
		});
		cases.put("squirt no keys", m -> m.particleEmitters2.get(0).squirt = 1);
		cases.put("squirt", m -> {
			m.particleEmitters2.get(0).squirt = 1;
			m.particleEmitters2.get(0).timelines.add(scalar("KP2E", -1, new long[] { 100, 500 }, 5, 0));
		});
		cases.put("rate negative", m -> m.particleEmitters2.get(0).emissionRate = -5);
		cases.put("rows 0", m -> {
			m.particleEmitters2.get(0).rows = 0;
			m.particleEmitters2.get(0).columns = 0;
		});
		cases.put("parent itself", m -> m.bones.get(0).parentId = 0);
		cases.put("parent out", m -> m.bones.get(0).parentId = 99);
		cases.put("same ids", m -> m.helpers.get(0).objectId = 0);
		cases.put("texture anim out", m -> m.materials.get(0).layers.get(0).textureAnimationId = 4);
		cases.put("coord 3", m -> m.materials.get(0).layers.get(0).coordId = 3);
		cases.put("geoset anim out", m -> m.geosetAnimations.get(0).geosetId = 9);
		cases.put("light alphas", m -> {
			m.lights.get(0).timelines.add(scalar("KLAV", 0, new long[] { 0 }, 1));
		});
		for (final Map.Entry<String, Consumer<MdlxModel>> unusual : cases.entrySet()) {
			final MdlxModel model = model(800);
			unusual.getValue().accept(model);
			final int layers = model.materials.isEmpty() ? 0 : model.materials.get(0).layers.size();
			assertEquals(layers, binary(unusual.getKey(), model).model.batches.size(), unusual.getKey());
			assertEquals(layers, text(unusual.getKey(), model).model.batches.size(), unusual.getKey());
		}
		for (final int version : new int[] { 700, 900, 1000 }) {
			binary("version " + version, model(version));
			text("version " + version, model(version));
		}
	}

	private static final String SPLATS;
	static {
		final String[] names = { "ID", "Dir", "file", "Rows", "Columns", "BlendMode", "Scale", "Lifespan", "Decay", "UVLifespanStart", "UVLifespanEnd", "LifespanRepeat", "UVDecayStart", "UVDecayEnd", "DecayRepeat", "StartR", "StartG", "StartB", "StartA", "MiddleR", "MiddleG", "MiddleB", "MiddleA", "EndR", "EndG", "EndB", "EndA" };
		final StringBuilder b = new StringBuilder("ID;PWXL;N;E\nB;X" + names.length + ";Y2;D0\n");
		for (int i = 0; i < names.length; i++) {
			b.append("C;X" + (i + 1) + ";Y1;K\"" + names[i] + "\"\n");
		}
		for (int i = 0; i < names.length; i++) {
			b.append("C;X" + (i + 1) + ";Y2;K" + (i == 0 ? "\"UBLD\"" : i < 3 ? "\"Blood\"" : "1") + "\n");
		}
		SPLATS = b + "E\n";
	}

	private static MdlxSequence sequence(final String name, final long start, final long end) {
		final MdlxSequence s = new MdlxSequence();
		s.name = name;
		s.interval[0] = start;
		s.interval[1] = end;
		return s;
	}

	private static MdlxFloatTimeline scalar(final String tag, final int globalSequence, final long[] frames, final float... values) {
		final MdlxFloatTimeline t = new MdlxFloatTimeline();
		fill(t, tag, globalSequence, frames);
		t.values = new float[values.length][];
		for (int i = 0; i < values.length; i++) {
			t.values[i] = new float[] { values[i] };
		}
		return t;
	}

	private static MdlxFloatArrayTimeline vector(final String tag, final int globalSequence, final long[] frames, final float[]... values) {
		final MdlxFloatArrayTimeline t = new MdlxFloatArrayTimeline(values[0].length);
		fill(t, tag, globalSequence, frames);
		t.values = values;
		return t;
	}

	private static void fill(final MdlxTimeline<?> t, final String tag, final int globalSequence, final long[] frames) {
		t.name = War3ID.fromString(tag);
		t.interpolationType = InterpolationType.LINEAR;
		t.globalSequenceId = globalSequence;
		t.frames = frames;
	}

	private static MdlxGeoset quad() {
		final MdlxGeoset g = new MdlxGeoset();
		g.vertices = new float[] { 0, 0, 0, 0, 50, 0, 0, 50, 50, 0, 0, 50 };
		g.normals = new float[] { 1, 0, 0, 1, 0, 0, 1, 0, 0, 1, 0, 0 };
		g.faceTypeGroups = new long[] { 4 };
		g.faceGroups = new long[] { 6 };
		g.faces = new short[] { 0, 1, 2, 0, 2, 3 };
		g.vertexGroups = new short[] { 0, 0, 0, 0 };
		g.matrixGroups = new long[] { 1 };
		g.matrixIndices = new long[] { 0 };
		g.uvSets = new float[][] { { 0, 0, 0, 1, 1, 1, 1, 0 } };
		return g;
	}

	private static MdlxLayer layer(final int texture) {
		final MdlxLayer l = new MdlxLayer();
		l.textureId = texture;
		return l;
	}

	private static MdlxTexture texture(final int replaceable, final String path) {
		final MdlxTexture t = new MdlxTexture();
		t.replaceableId = replaceable;
		t.path = path;
		return t;
	}

	private static void id(final MdlxModel m, final MdlxGenericObject o, final String name, final int parent) {
		o.name = name;
		o.objectId = m.pivotPoints.size();
		o.parentId = parent;
		m.pivotPoints.add(new float[] { 0, 0, 0 });
	}

	/** A model with one of everything, playing two sequences. */
	private static MdlxModel model(final int version) {
		final MdlxModel m = new MdlxModel();
		m.version = version;
		m.name = "Test";
		m.blendTime = 150;
		m.sequences.add(sequence("Stand", 100, 1100));
		m.sequences.add(sequence("Death", 2000, 3000));
		m.globalSequences.add(500L);
		m.textures.add(texture(0, "Textures\\Missing.blp"));
		m.textures.add(texture(1, ""));
		final MdlxMaterial mat = new MdlxMaterial();
		mat.layers.add(layer(0));
		mat.layers.add(layer(1));
		mat.layers.get(1).filterMode = MdlxLayer.FilterMode.BLEND;
		mat.layers.get(1).timelines.add(scalar("KMTA", 0, new long[] { 0, 250 }, 0, 1));
		m.materials.add(mat);
		m.geosets.add(quad());
		final MdlxGeosetAnimation ga = new MdlxGeosetAnimation();
		ga.geosetId = 0;
		ga.timelines.add(scalar("KGAO", -1, new long[] { 100, 1100 }, 1, 0.5f));
		m.geosetAnimations.add(ga);
		final MdlxBone bone = new MdlxBone();
		id(m, bone, "Bone", -1);
		bone.timelines.add(vector("KGTR", -1, new long[] { 100, 1100, 2000 }, new float[] { 0, 0, 0 }, new float[] { 0, 0, 10 }, new float[] { 0, 0, 0 }));
		bone.timelines.add(vector("KGRT", 0, new long[] { 0, 500 }, new float[] { 0, 0, 0, 1 }, new float[] { 0, 0, 1, 0 }));
		m.bones.add(bone);
		final MdlxLight light = new MdlxLight();
		id(m, light, "Light", 0);
		m.lights.add(light);
		final MdlxHelper helper = new MdlxHelper();
		id(m, helper, "Helper", 0);
		m.helpers.add(helper);
		final MdlxAttachment attachment = new MdlxAttachment();
		id(m, attachment, "Origin Ref ", 0);
		m.attachments.add(attachment);
		final MdlxParticleEmitter pe = new MdlxParticleEmitter();
		id(m, pe, "Spawner", 0);
		pe.emissionRate = 10;
		pe.lifeSpan = 1;
		pe.path = "Missing.mdl";
		m.particleEmitters.add(pe);
		final MdlxParticleEmitter2 pe2 = new MdlxParticleEmitter2();
		id(m, pe2, "Smoke", 0);
		pe2.emissionRate = 20;
		pe2.lifeSpan = 1;
		pe2.speed = 10;
		pe2.rows = 1;
		pe2.columns = 1;
		pe2.textureId = 0;
		pe2.timeMiddle = 0.5f;
		m.particleEmitters2.add(pe2);
		final MdlxRibbonEmitter ribbon = new MdlxRibbonEmitter();
		id(m, ribbon, "Ribbon", 0);
		ribbon.emissionRate = 10;
		ribbon.lifeSpan = 1;
		ribbon.rows = 1;
		ribbon.columns = 1;
		ribbon.heightAbove = 5;
		ribbon.alpha = 1;
		m.ribbonEmitters.add(ribbon);
		final MdlxCamera camera = new MdlxCamera();
		camera.name = "Camera01";
		m.cameras.add(camera);
		final MdlxEventObject event = new MdlxEventObject();
		id(m, event, "SPLxUBLD", 0);
		event.keyFrames = new long[] { 200, 2100 };
		m.eventObjects.add(event);
		final MdlxCollisionShape shape = new MdlxCollisionShape();
		id(m, shape, "Collision", 0);
		shape.boundsRadius = 40;
		m.collisionShapes.add(shape);
		return m;
	}

	private static byte[] bytes(final ByteBuffer b) {
		b.rewind();
		final byte[] a = new byte[b.remaining()];
		b.get(a);
		return a;
	}

	private static void reverse(final byte[] file) {
		final ByteBuffer b = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
		final List<byte[]> chunks = new ArrayList<>();
		int at = 4;
		while (at < file.length) {
			final int size = 8 + b.getInt(at + 4);
			chunks.add(Arrays.copyOfRange(file, at, at + size));
			at += size;
		}
		Collections.reverse(chunks);
		at = 4;
		for (final byte[] c : chunks) {
			System.arraycopy(c, 0, file, at, c.length);
			at += c.length;
		}
	}

	private static void hd(final MdlxModel m, final int layers, final boolean skin) {
		final MdlxMaterial mat = m.materials.get(0);
		mat.shader = "Shader_HD_DefaultUnit";
		mat.layers.clear();
		for (int i = 0; i < layers; i++) {
			mat.layers.add(layer(0));
		}
		if (skin) {
			m.geosets.get(0).tangents = new float[16];
			m.geosets.get(0).skin = new short[32];
			for (int i = 0; i < 4; i++) {
				m.geosets.get(0).skin[i * 8 + 4] = 255;
			}
		}
	}
}
