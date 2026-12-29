package com.etheller.warsmash.viewer5.handlers.mdx;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Quaternion;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.testing.NoDrawing;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.CanvasProvider;
import com.etheller.warsmash.viewer5.ModelViewer;
import com.etheller.warsmash.viewer5.PathSolver;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.TextureLoadQueue;
import com.etheller.warsmash.viewer5.gl.ANGLEInstancedArrays;
import com.etheller.warsmash.viewer5.gl.ClientBuffer;
import com.etheller.warsmash.viewer5.gl.ScreenVertexArray;
import com.etheller.warsmash.viewer5.gl.StreamBuffer;
import com.etheller.warsmash.viewer5.gl.VertexArrays;
import com.etheller.warsmash.viewer5.gl.WebGL;

/** A viewer without a screen for tests: it reads model files, plays them and draws them to a driver that does nothing. */
final class ModelBench implements AutoCloseable {
	private static final int GL_COMPILE_STATUS = 0x8B81;
	private static final int GL_LINK_STATUS = 0x8B82;

	private final GL20 gl = Gdx.gl;
	private final GL20 gl20 = Gdx.gl20;
	private final GL30 gl30 = Gdx.gl30;
	private final Graphics graphics = Gdx.graphics;
	final Map<String, byte[]> files = new TreeMap<>();
	private int textures;
	private int unit;
	private final int[] bound = new int[32];
	/** For each mesh drawn the textures on the units. */
	final List<int[]> draws = new ArrayList<>();
	final MdxViewer viewer;
	final Scene scene;

	ModelBench() {
		final GL30 driver = (GL30) Proxy.newProxyInstance(ModelBench.class.getClassLoader(),
				new Class<?>[] { GL30.class }, (proxy, method, args) -> {
					if (method.getName().equals("glGetShaderiv") || method.getName().equals("glGetProgramiv")) {
						final int what = (Integer) args[1];
						((IntBuffer) args[2]).put(0, (what == GL_COMPILE_STATUS) || (what == GL_LINK_STATUS) ? 1 : 0);
					}
					else if (method.getName().equals("glGenTexture")) {
						return ++this.textures;
					}
					else if (method.getName().equals("glActiveTexture")) {
						this.unit = (Integer) args[0] - GL20.GL_TEXTURE0;
					}
					else if (method.getName().equals("glBindTexture")) {
						this.bound[this.unit] = (Integer) args[1];
					}
					else if (method.getName().equals("glDrawElements")) {
						this.draws.add(this.bound.clone());
					}
					else if (method.getName().equals("glGetIntegerv")) {
						((IntBuffer) args[1]).put(0, 4096);
					}
					return method.getReturnType() == int.class ? (Object) 1
							: method.getReturnType() == boolean.class ? (Object) false
									: method.getReturnType() == String.class ? "" : null;
				});
		Gdx.gl = driver;
		Gdx.gl20 = driver;
		Gdx.gl30 = driver;
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(ModelBench.class.getClassLoader(),
				new Class<?>[] { Graphics.class }, (proxy, method, args) -> method.getReturnType() == int.class
						? (Object) 100
						: method.getReturnType() == float.class ? (Object) 0.1f
								: method.getReturnType() == boolean.class ? (Object) false
										: method.getName().equals("getGLVersion")
												? new com.badlogic.gdx.graphics.glutils.GLVersion(
														Application.ApplicationType.HeadlessDesktop,
														"3.3", "", "")
												: null);

		final WebGL webGL = TestObjects.allocate(WebGL.class);
		webGL.gl = driver;
		webGL.shaderPrograms = new HashMap<>();
		TestObjects.set(webGL, "emptyTexture", TestObjects.allocate(Texture.class));
		TestObjects.set(webGL, "transparentTexture", TestObjects.allocate(Texture.class));
		final Texture[] standIns = new Texture[WebGL.StandIn.values().length];
		for (final WebGL.StandIn standIn : WebGL.StandIn.values()) {
			standIns[standIn.ordinal()] = standIn(standIn);
		}
		TestObjects.set(webGL, "standIns", standIns);
		webGL.instancedArrays = (ANGLEInstancedArrays) Proxy.newProxyInstance(ModelBench.class.getClassLoader(),
				new Class<?>[] { ANGLEInstancedArrays.class }, (proxy, method, args) -> null);

		// The constructor makes textures with the native library of libGDX, which the tests do not have.
		this.viewer = TestObjects.allocate(MdxViewer.class);
		this.viewer.dataSource = new Files();
		this.viewer.gl = driver;
		this.viewer.webGL = webGL;
		this.viewer.resources = new ArrayList<>();
		this.viewer.fetchCache = new HashMap<>();
		this.viewer.scenes = new ArrayList<>();
		this.viewer.buffer = new ClientBuffer(driver);
		this.viewer.emitterStream = new StreamBuffer(driver);
		this.viewer.emitterArrays = new VertexArrays(driver);
		TestObjects.set(this.viewer, "screenVertexArray", new ScreenVertexArray());
		this.viewer.shaderEnvironmentType = MdxHandler.ShaderEnvironmentType.GAME;
		this.viewer.wc3PathSolver = PathSolver.DEFAULT;
		this.viewer.mapPathSolver = PathSolver.DEFAULT;
		TestObjects.set(this.viewer, "canvas", new CanvasProvider() {
			@Override
			public float getWidth() {
				return 800;
			}

			@Override
			public float getHeight() {
				return 600;
			}
		});
		TestObjects.set(this.viewer, "foundSources", new HashMap<>());
		TestObjects.set(this.viewer, "missingSources", missingSources());
		TestObjects.set(this.viewer, "textureMappers", new HashMap<>());
		TestObjects.set(this.viewer, "handlers", new HashSet<>());
		TestObjects.set(this.viewer, "dataTextures", new ArrayList<>());
		TestObjects.set(this.viewer, "budgetCheckFrames", new ArrayDeque<>());
		TestObjects.set(this.viewer, "restoring", new ArrayList<>());
		TestObjects.set(this.viewer, "pendingModels", new ArrayDeque<>());
		TestObjects.set(this.viewer, "evictedModelKeys", new HashSet<>());
		TestObjects.set(this.viewer, "deferredTextureLoads", new TextureLoadQueue(
				com.google.common.util.concurrent.MoreExecutors.newDirectExecutorService(), 1, 1 << 20));
		// The shader programs are kept by application; without one the buffers need no native library either.
		final Application app = Gdx.app;
		Gdx.app = (Application) Proxy.newProxyInstance(ModelBench.class.getClassLoader(),
				new Class<?>[] { Application.class },
				(proxy, method, args) -> method.getName().equals("hashCode") ? (Object) System.identityHashCode(proxy)
						: method.getName().equals("equals") ? (Object) (proxy == args[0]) : null);
		try {
			this.viewer.addHandler(new MdxHandler());
		}
		finally {
			NoDrawing.forget(Gdx.app);
			Gdx.app = app;
		}
		this.scene = this.viewer.addSimpleScene(this.viewer.createLightManager(true));
		this.scene.camera.moveToAndFace(new Vector3(500, 0, 200), new Vector3(0, 0, 0), new Vector3(0, 0, 1));
	}

	private static Texture standIn(final WebGL.StandIn standIn) {
		final Texture texture = TestObjects.allocate(Texture.class);
		TestObjects.set(texture, "glTarget", GL20.GL_TEXTURE_2D);
		TestObjects.set(texture, "glHandle", handle(standIn));
		return texture;
	}

	/** The texture name a stand-in is bound by. */
	static int handle(final WebGL.StandIn standIn) {
		return -1 - standIn.ordinal();
	}

	private static Object missingSources() {
		try {
			final Class<?> type = Class.forName(ModelViewer.class.getPackage().getName() + ".MissingSources");
			final java.lang.reflect.Constructor<?> constructor = type.getDeclaredConstructor();
			constructor.setAccessible(true);
			return constructor.newInstance();
		}
		catch (final ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static String key(final String path) {
		return path.replace('/', '\\').toLowerCase(Locale.ROOT);
	}

	void put(final String path, final byte[] file) {
		this.files.put(key(path), file);
	}

	/** The model of a file, read as the game reads one. */
	MdxModel load(final String path, final byte[] file) {
		put(path, file);
		return (MdxModel) this.viewer.load(path, PathSolver.DEFAULT, null);
	}

	/** Plays every sequence of the model, and none, for some seconds each and draws every frame. */
	MdxComplexInstance play(final MdxModel model) {
		final MdxComplexInstance instance = (MdxComplexInstance) model.addInstance();
		instance.setLocation(new float[] { 0, 0, 0 });
		this.scene.addInstance(instance);
		for (int sequence = -1; sequence < model.getSequences().size(); sequence++) {
			for (int loopMode = 0; loopMode < 3; loopMode++) {
				instance.setSequence(sequence);
				instance.setSequenceLoopMode(SequenceLoopMode.values()[loopMode]);
				for (int frame = 0; frame < 40; frame++) {
					frame(0.1f);
				}
			}
		}
		return instance;
	}

	void frame(final float dt) {
		this.viewer.update(dt);
		this.viewer.startFrame();
		this.viewer.render();
	}

	@Override
	public void close() {
		Gdx.gl = this.gl;
		Gdx.gl20 = this.gl20;
		Gdx.gl30 = this.gl30;
		Gdx.graphics = this.graphics;
	}

	private final class Files implements DataSource {
		@Override
		public InputStream getResourceAsStream(final String filepath) {
			final byte[] file = ModelBench.this.files.get(key(filepath));
			return file == null ? null : new ByteArrayInputStream(file);
		}

		@Override
		public File getFile(final String filepath) {
			return null;
		}

		@Override
		public File getDirectory(final String filepath) {
			return null;
		}

		@Override
		public ByteBuffer read(final String path) {
			final byte[] file = ModelBench.this.files.get(key(path));
			return file == null ? null : ByteBuffer.wrap(file);
		}

		@Override
		public boolean has(final String filepath) {
			return ModelBench.this.files.containsKey(key(filepath));
		}

		@Override
		public Collection<String> getListfile() {
			return ModelBench.this.files.keySet();
		}

		@Override
		public void close() {
		}
	}
}
