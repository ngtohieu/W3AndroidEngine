package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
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

/**
 * A model file that is cut or damaged is refused by itself or plays with what it holds; whatever numbers it gives, it
 * never ends a frame with an error or takes the memory of the game.
 */
class DamagedModelsTest {
	/** The third is a billion to a file that reads it as a float. */
	private static final int[] NUMBERS = { Integer.MAX_VALUE, -1, 0x4F000000, 0 };
	private static final String[] WORDS = { "-1", "0", "2147483647", "1e30", "{", "" };
	/** A viewer keeps the shader programs of its scene, so one plays several models. */
	private static final int MODELS_OF_A_BENCH = 50;

	private ModelBench bench;
	private int models;

	@AfterEach
	void close() {
		if (this.bench != null) {
			this.bench.close();
		}
	}

	private boolean plays(final String extension, final byte[] file, final String damage) {
		return plays(extension, file, damage, bench -> {
		});
	}

	private boolean plays(final String extension, final byte[] file, final String damage,
			final Consumer<ModelBench> otherFiles) {
		if ((this.models % MODELS_OF_A_BENCH) == 0) {
			close();
			this.bench = new ModelBench();
			otherFiles.accept(this.bench);
		}
		this.models++;
		MdxComplexInstance instance = null;
		try {
			final MdxModel model = this.bench.load("Model" + this.models + extension, file);
			if (!model.ok) {
				return false;
			}
			instance = (MdxComplexInstance) model.addInstance();
			instance.setLocation(new float[] { 0, 0, 0 });
			this.bench.scene.addInstance(instance);
			for (int sequence = 0; sequence < Math.min(2, model.getSequences().size()); sequence++) {
				instance.setSequence(sequence);
				for (int frame = 0; frame < 4; frame++) {
					this.bench.frame(0.3f);
				}
			}
			return true;
		}
		catch (final RuntimeException | OutOfMemoryError | StackOverflowError e) {
			return fail(extension + ", " + damage, e);
		}
		finally {
			if (instance != null) {
				instance.detach();
			}
		}
	}

	@Test
	void theWholeModelPlays() {
		assertTrue(plays(".mdx", bytes(model(800).saveMdx()), "whole"));
		assertTrue(plays(".mdl", bytes(model(800).saveMdl()), "whole"));
		for (final byte[] other : new byte[][] { {}, { (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0 } }) {
			assertFalse(plays(".mdx", other, "no model"));
			assertFalse(plays(".mdl", other, "no model"));
		}
	}

	@Test
	void aModelCutAnywhere() {
		final byte[] binary = bytes(model(800).saveMdx());
		for (int cut = 0; cut < binary.length; cut += 3) {
			plays(".mdx", Arrays.copyOf(binary, cut), "cut at " + cut);
		}
		final byte[] text = bytes(model(800).saveMdl());
		for (int cut = 0; cut < text.length; cut += 3) {
			plays(".mdl", Arrays.copyOf(text, cut), "cut at " + cut);
		}
	}

	@Test
	void aModelWithAnImpossibleNumberAnywhere() {
		final byte[] file = bytes(model(800).saveMdx());
		for (int at = 4; at <= (file.length - 4); at++) {
			for (final int number : NUMBERS) {
				if (((at % 4) == 0) || (number == 0)) {
					final byte[] damaged = file.clone();
					ByteBuffer.wrap(damaged).order(ByteOrder.LITTLE_ENDIAN).putInt(at, number);
					plays(".mdx", damaged, number + " at " + at);
				}
			}
		}
	}

	@Test
	void aTextModelWithAnotherWordAnywhere() {
		final String file = new String(bytes(model(800).saveMdl()), StandardCharsets.UTF_8);
		int at = 0;
		while (at < file.length()) {
			int end = at;
			while ((end < file.length()) && !Character.isWhitespace(file.charAt(end)) && (file.charAt(end) != ',')) {
				end++;
			}
			if (end > at) {
				for (final String word : WORDS) {
					plays(".mdl", (file.substring(0, at) + word + file.substring(end)).getBytes(StandardCharsets.UTF_8),
							"\"" + word + "\" at " + at);
				}
			}
			at = end + 1;
		}
	}

	/** The tables of what the events of a model show and play are files a map brings too. */
	@Test
	void aDamagedTableOfEventsCostsTheEventAlone() {
		final String[][] tables = { { "Splats\\SpawnData.slk", "Model", "\"Missing.mdl\"" },
				{ "Splats\\SplatData.slk", "file", "\"Missing\"" }, { "Splats\\UberSplatData.slk", "file", "\"Missing\"" },
				{ "UI\\SoundInfo\\AnimLookups.slk", "SoundLabel", "\"Sound\"" },
				{ "UI\\SoundInfo\\AnimSounds.slk", "FileNames", "\"Missing.wav\"" } };
		final MdlxModel model = model(800);
		for (final String event : new String[] { "SPNxAAAA", "FPTxAAAA", "UBRxAAAA", "SNDxAAAA" }) {
			final MdlxEventObject object = new MdlxEventObject();
			id(model, object, event, 0);
			object.keyFrames = new long[] { 200, 2100 };
			model.eventObjects.add(object);
		}
		final byte[] file = bytes(model.saveMdx());
		for (final String[] damaged : tables) {
			final String whole = table(damaged);
			for (int at = 3; at < whole.length(); at++) {
				for (final String text : new String[] { whole.substring(0, at), whole.substring(0, at) + "X" + whole.substring(at + 1),
						whole.substring(0, at) + "7" + whole.substring(at + 1) }) {
					this.models = 0;
					assertTrue(plays(".mdx", file, damaged[0] + " as " + text, bench -> {
						bench.viewer.audioEnabled = true;
						for (final String[] table : tables) {
							bench.put(table[0], (table == damaged ? text : table(table)).getBytes(StandardCharsets.UTF_8));
						}
					}), damaged[0] + " as " + text);
				}
			}
		}
	}

	private static String table(final String[] table) {
		return "ID;PWXL;N;E\nC;Y1;X1;K\"Name\"\nC;X2;K\"" + table[1] + "\"\nC;Y2;X1;K\""
				+ (table[1].equals("FileNames") ? "Sound" : "AAAA") + "\"\nC;X2;K" + table[2] + "\nE\n";
	}

	private static byte[] bytes(final ByteBuffer buffer) {
		buffer.rewind();
		final byte[] bytes = new byte[buffer.remaining()];
		buffer.get(bytes);
		return bytes;
	}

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

	private static void id(final MdlxModel m, final MdlxGenericObject o, final String name, final int parent) {
		o.name = name;
		o.objectId = m.pivotPoints.size();
		o.parentId = parent;
		m.pivotPoints.add(new float[] { 0, 0, 0 });
	}

	private static MdlxTexture texture(final int replaceable, final String path) {
		final MdlxTexture t = new MdlxTexture();
		t.replaceableId = replaceable;
		t.path = path;
		return t;
	}

	private static MdlxLayer layer(final int texture) {
		final MdlxLayer l = new MdlxLayer();
		l.textureId = texture;
		return l;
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

	private static void fill(final MdlxTimeline<?> t, final String tag, final int globalSequence, final long[] frames) {
		t.name = War3ID.fromString(tag);
		t.interpolationType = InterpolationType.LINEAR;
		t.globalSequenceId = globalSequence;
		t.frames = frames;
	}

	private static MdlxFloatArrayTimeline vector(final String tag, final int globalSequence, final long[] frames, final float[]... values) {
		final MdlxFloatArrayTimeline t = new MdlxFloatArrayTimeline(values[0].length);
		fill(t, tag, globalSequence, frames);
		t.values = values;
		return t;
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

	private static MdlxSequence sequence(final String name, final long start, final long end) {
		final MdlxSequence s = new MdlxSequence();
		s.name = name;
		s.interval[0] = start;
		s.interval[1] = end;
		return s;
	}
}
