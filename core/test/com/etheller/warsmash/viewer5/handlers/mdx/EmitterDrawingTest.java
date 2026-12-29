package com.etheller.warsmash.viewer5.handlers.mdx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.NoTexture;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.EmittedObjectUpdater;
import com.etheller.warsmash.viewer5.FogSettings;
import com.etheller.warsmash.viewer5.SkeletalNode;
import com.etheller.warsmash.viewer5.TextureMapper;
import com.etheller.warsmash.viewer5.WorldScene;
import com.etheller.warsmash.viewer5.gl.ANGLEInstancedArrays;
import com.etheller.warsmash.viewer5.gl.CachedShaderProgram;
import com.etheller.warsmash.viewer5.gl.ClientBuffer;
import com.etheller.warsmash.viewer5.gl.DataTexture;
import com.etheller.warsmash.viewer5.gl.DrawState;
import com.etheller.warsmash.viewer5.gl.StreamBuffer;
import com.etheller.warsmash.viewer5.gl.WebGL;
import com.etheller.warsmash.viewer5.handlers.w3x.TestLights;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.hiveworkshop.rms.parsers.mdlx.MdlxParticleEmitter2.HeadOrTail;

/** The particles, ribbons, splats and ubersplats of a model are born, moved and drawn without making anything new. */
class EmitterDrawingTest {
	private static final float FRAME = 1 / 60f;
	private Runnable restoreDriver;
	private byte[] uploaded = new byte[0];
	private boolean keepUpload = true;
	private MdxComplexInstance instance;
	private MdxModel model;
	private ShaderProgram shader;
	private EmitterLocations locations;

	@BeforeEach
	void aModelInAScene() {
		final NoDrawing gl = new NoDrawing() {
			@Override
			public void glBufferSubData(final int target, final int offset, final int size, final Buffer data) {
				if (EmitterDrawingTest.this.keepUpload) {
					EmitterDrawingTest.this.uploaded = new byte[size];
					((ByteBuffer) data).duplicate().get(EmitterDrawingTest.this.uploaded);
				}
			}
		};
		this.restoreDriver = gl.install();
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.gl = gl;
		viewer.webGL = TestObjects.allocate(WebGL.class);
		viewer.webGL.gl = gl;
		viewer.webGL.instancedArrays = new ANGLEInstancedArrays() {
			@Override
			public void glVertexAttribDivisorANGLE(final int index, final int divisor) {
			}

			@Override
			public void glDrawElementsInstancedANGLE(final int mode, final int count, final int type,
					final int indicesOffset, final int instanceCount) {
			}

			@Override
			public void glDrawArraysInstancedANGLE(final int mode, final int first, final int count,
					final int instanceCount) {
			}
		};
		TestObjects.set(viewer.webGL, "emptyTexture", NoTexture.make());
		viewer.buffer = new ClientBuffer(gl);
		viewer.emitterStream = new StreamBuffer(gl);
		this.model = TestObjects.allocate(MdxModel.class);
		TestObjects.set(this.model, "viewer", viewer);
		TestObjects.set(this.model, "textures", new ArrayList<>(Arrays.asList((Object) null)));
		final WorldScene scene = TestObjects.allocate(WorldScene.class);
		TestObjects.set(scene, "camera", new Camera());
		TestObjects.set(scene, "emitterObjectUpdater", new EmittedObjectUpdater());
		scene.fogSettings = new FogSettings();
		TestObjects.set(scene, "lightManager", new TestLights(new DataTexture(gl, 4, 4, 1)));
		this.instance = TestObjects.allocate(MdxComplexInstance.class);
		TestObjects.set(this.instance, "model", this.model);
		this.instance.scene = scene;
		this.instance.sequence = -1;
		this.instance.allowParticleSpawn = true;
		this.instance.textureMapper = new TextureMapper(this.model);
		TestObjects.set(this.instance, "replaceableTextures",
				new com.etheller.warsmash.viewer5.Texture[com.etheller.warsmash.util.WarsmashConstants.REPLACEABLE_TEXTURE_LIMIT]);
		this.instance.nodes = new MdxNode[4];
		final MdxNode root = new MdxNode(new float[16], 0, new float[7], 0);
		for (int i = 0; i < 4; i++) {
			final MdxNode node = new MdxNode(new float[16], 0, new float[7], 0);
			node.parent = root;
			node.pivot = new Vector3();
			this.instance.nodes[i] = node;
		}
		this.shader = new CachedShaderProgram("", "");
		this.locations = EmitterLocations.of(this.shader);
	}

	@AfterEach
	void restore() {
		this.restoreDriver.run();
	}

	private <T extends GenericObject> T emitterObject(final Class<T> type, final int index) {
		final T object = TestObjects.allocate(type);
		TestObjects.set(object, "model", this.model);
		TestObjects.set(object, "index", index);
		TestObjects.set(object, "timelineIds", new int[0]);
		return object;
	}

	private ParticleEmitter2 particles() {
		final ParticleEmitter2Object object = emitterObject(ParticleEmitter2Object.class, 0);
		object.emissionRate = 200;
		object.lifeSpan = 0.5f;
		object.speed = 100;
		object.latitude = 30;
		object.headOrTail = HeadOrTail.BOTH;
		object.colors = new float[3][4];
		object.intervals = new float[4][3];
		object.scaling = new float[3];
		return new ParticleEmitter2(this.instance, object);
	}

	private RibbonEmitter ribbon() {
		final RibbonEmitterObject object = emitterObject(RibbonEmitterObject.class, 1);
		object.ok = true;
		object.emissionRate = 60;
		object.lifeSpan = 0.5f;
		object.columns = 1;
		object.rows = 1;
		object.color = new float[] { 1, 1, 1 };
		object.layer = TestObjects.allocate(Layer.class);
		TestObjects.set(object.layer, "model", this.model);
		return new RibbonEmitter(this.instance, object);
	}

	private EventObjectEmitterObject eventObject(final int index, final int type) {
		final EventObjectEmitterObject object = emitterObject(EventObjectEmitterObject.class, index);
		TestObjects.set(object, "geometryEmitterType", type);
		TestObjects.set(object, "lifeSpan", 0.5f);
		TestObjects.set(object, "scale", 10f);
		TestObjects.set(object, "intervalTimes", new float[3]);
		TestObjects.set(object, "intervals", new float[2][3]);
		TestObjects.set(object, "colors", new float[3][4]);
		return object;
	}

	private final EmitterStaging staging = new EmitterStaging();
	private final int[] nodes = { 0, 1, 2, 3 };

	private int drawAll() {
		this.staging.add(this.instance.nodes, this.nodes);
		this.staging.upload(this.model.viewer);
		GeometryEmitterFuncs.renderEmitters(this.instance.nodes, this.nodes, this.model.viewer, this.shader,
				this.locations);
		int drawn = 0;
		for (final int node : this.nodes) {
			drawn += ((MdxEmitter<?, ?, ?>) this.instance.nodes[node].object).drawn;
		}
		return drawn;
	}

	private void hang(final MdxEmitter<?, ?, ?>... emitters) {
		for (int i = 0; i < emitters.length; i++) {
			this.instance.nodes[i].object = emitters[i];
		}
	}

	@Test
	void aFrameAllocatesNothing() {
		final ParticleEmitter2 particles = particles();
		final RibbonEmitter ribbon = ribbon();
		final EventObjectSplEmitter blood = new EventObjectSplEmitter(this.instance,
				eventObject(2, GeometryEmitterFuncs.EMITTER_SPLAT));
		final EventObjectUbrEmitter crater = new EventObjectUbrEmitter(this.instance,
				eventObject(3, GeometryEmitterFuncs.EMITTER_UBERSPLAT));
		hang(particles, ribbon, blood, crater);
		final int[] drawn = new int[1];
		final int[] frame = new int[1];
		final Runnable draw = () -> {
			particles.update(FRAME, true);
			ribbon.update(FRAME, true);
			if ((frame[0]++ % 5) == 0) {
				blood.emitObject(0);
				crater.emitObject(0);
			}
			this.instance.scene.emitterObjectUpdater.update(FRAME);
			this.model.viewer.frame++;
			drawn[0] = drawAll();
		};
		for (int i = 0; i < 200; i++) {
			draw.run();
		}
		this.keepUpload = false;
		final long bytes = AllocatedBytes.perRun(draw);
		assertTrue(drawn[0] > 100, "drawn " + drawn[0]);
		assertEquals(0, bytes);
	}

	/** What the program has for each draw, and how often it was told something. */
	private static final class ToldShader extends CachedShaderProgram {
		private final Map<Integer, String> values = new TreeMap<>();
		private int told;

		private ToldShader() {
			super("", "");
		}

		private void tell(final int location, final Object value) {
			this.told++;
			this.values.put(location, value.toString());
		}

		@Override
		public void setUniformi(final int location, final int value) {
			tell(location, value);
		}

		@Override
		public void setUniformf(final int location, final float value) {
			tell(location, value);
		}

		@Override
		public void setUniformf(final int location, final float x, final float y, final float z, final float w) {
			tell(location, Arrays.asList(x, y, z, w));
		}

		@Override
		public void setUniform3fv(final int location, final float[] values, final int offset, final int length) {
			tell(location, Arrays.toString(Arrays.copyOfRange(values, offset, offset + length)));
		}

		@Override
		public void setUniform4fv(final int location, final float[] values, final int offset, final int length) {
			tell(location, Arrays.toString(Arrays.copyOfRange(values, offset, offset + length)));
		}
	}

	private ParticleEmitter2 particlesOf(final ParticleEmitter2Object kind) {
		final ParticleEmitter2 particles = new ParticleEmitter2(this.instance, kind);
		for (int i = 0; i < 10; i++) {
			particles.update(FRAME, true);
		}
		return particles;
	}

	/** Two passes over the scene, between which the fog and the camera change. */
	private List<String> drawnWith(final ToldShader told, final boolean known, final int... order) {
		final List<String> draws = new ArrayList<>();
		this.model.viewer.webGL.instancedArrays = new ANGLEInstancedArrays() {
			@Override
			public void glVertexAttribDivisorANGLE(final int index, final int divisor) {
			}

			@Override
			public void glDrawElementsInstancedANGLE(final int mode, final int count, final int type,
					final int indicesOffset, final int instanceCount) {
			}

			@Override
			public void glDrawArraysInstancedANGLE(final int mode, final int first, final int count,
					final int instanceCount) {
				draws.add(told.values.toString());
			}
		};
		final EmitterLocations locations = EmitterLocations.of(told);
		for (int pass = 1; pass <= 2; pass++) {
			this.instance.scene.fogSettings.end = 1000 * pass;
			this.instance.scene.camera.vectors[1].x = pass;
			this.instance.scene.camera.billboardedVectors[6].x = pass;
			if (known) {
				DrawState.begin();
			}
			try {
				for (final int node : order) {
					GeometryEmitterFuncs.renderEmitters(this.instance.nodes, new int[] { node }, this.model.viewer, told,
							locations);
				}
			}
			finally {
				DrawState.end();
			}
		}
		return draws;
	}

	@Test
	void particlesOfOneKindAreDescribedToTheDriverOnceAPass() {
		final ParticleEmitter2 one = particles();
		TestObjects.set(one.emitterObject, "xYQuad", 1);
		final ParticleEmitter2 other = particles();
		other.emitterObject.lifeSpan = 0.7f;
		final RibbonEmitter ribbon = ribbon();
		hang(particlesOf(one.emitterObject), particlesOf(one.emitterObject), particlesOf(other.emitterObject), ribbon);
		for (int i = 0; i < 10; i++) {
			ribbon.update(FRAME, true);
		}
		this.staging.add(this.instance.nodes, this.nodes);
		this.staging.upload(this.model.viewer);
		final int[] order = { 0, 1, 2, 0, 3, 1, 0 };
		final List<String> draws = drawnWith(new ToldShader(), true, order);
		assertEquals(2 * order.length, draws.size());
		assertEquals(drawnWith(new ToldShader(), false, order), draws);

		final ToldShader few = new ToldShader();
		drawnWith(few, true, 0);
		final ToldShader many = new ToldShader();
		drawnWith(many, true, 0, 1, 0, 1, 0, 1);
		// the kind of the emitter is still said for each
		assertEquals(few.told + (2 * 5), many.told);
	}

	/** The places of the dead are kept for the next ones; they are not drawn, and nothing is copied for them. */
	@Test
	void onlyTheLivingSplatsAreHandedToTheDriver() {
		final EventObjectSplEmitter blood = new EventObjectSplEmitter(this.instance,
				eventObject(2, GeometryEmitterFuncs.EMITTER_SPLAT));
		final EventObjectUbrEmitter crater = new EventObjectUbrEmitter(this.instance,
				eventObject(3, GeometryEmitterFuncs.EMITTER_UBERSPLAT));
		hang(particles(), ribbon(), blood, crater);
		for (int i = 0; i < 100; i++) {
			blood.emitObject(0);
			crater.emitObject(0);
		}
		this.instance.scene.emitterObjectUpdater.update(1);
		assertEquals(0, blood.alive);
		crater.emitObject(0);
		blood.emitObject(0).vertices[0] = 77;
		crater.objects.get(0).vertices[0] = 88;
		assertEquals(2, drawAll());
		final ByteBuffer drawn = ByteBuffer.wrap(this.uploaded).order(ByteOrder.nativeOrder());
		assertEquals(2 * GeometryEmitterFuncs.BYTES_PER_OBJECT, this.uploaded.length);
		assertEquals(77, drawn.getFloat(0));
		assertEquals(88, drawn.getFloat(GeometryEmitterFuncs.BYTES_PER_OBJECT));
		assertEquals(0.5f, drawn.getFloat(GeometryEmitterFuncs.BYTE_OFFSET_HEALTH));
	}
}
