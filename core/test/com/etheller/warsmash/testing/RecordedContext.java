package com.etheller.warsmash.testing;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;

/**
 * A driver that draws nothing and knows the objects of its context. The names of a second context are others than those
 * of the first, unlike a real one's, so that what is still done with an object of a context that is gone shows: it is
 * noted as a fault. The GL of a lost context leaves deletes alone, like that of the Android application; so does the
 * new one with the names of textures it did not make.
 */
public class RecordedContext extends NoDrawing {
	private static final Pattern NAMED = Pattern.compile("gl(Gen|Create|Delete|Bind|Use)"
			+ "(Texture|Buffer|Framebuffer|Renderbuffer|VertexArray|Program|Shader|Query|Queries|Sampler)(s|Base|Range)?");

	private final Object drawing;
	private final Map<String, TreeSet<Integer>> live = new TreeMap<>();
	private final Map<String, Integer> names = new TreeMap<>();
	/** How many objects of each kind were made here. */
	public final Map<String, Integer> made = new TreeMap<>();
	/** How often each call was made. */
	public final Map<String, Integer> calls = new TreeMap<>();
	public final List<String> faults = new ArrayList<>();
	/** Is told of every call by its name, or null. */
	public BiConsumer<String, Object[]> listener;
	private int firstName;
	private boolean lost;

	/** The driver that answers what is not about objects. */
	public RecordedContext(final NoDrawing drawing) {
		this.drawing = drawing;
	}

	@Override
	public Runnable install() {
		final Runnable restore = super.install();
		use();
		return restore;
	}

	private void use() {
		final GL30 gl = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> method.getDeclaringClass() == Object.class ? ofObject(proxy, method, args)
						: call(method, args));
		Gdx.gl = gl;
		Gdx.gl20 = gl;
		Gdx.gl30 = gl;
	}

	/** The context goes and another one comes, into which libGDX makes its own objects again. */
	public RecordedContext lose() {
		final RecordedContext next = new RecordedContext((NoDrawing) this.drawing);
		this.lost = true;
		next.firstName = this.firstName + 1000000;
		next.use();
		if (Gdx.app != null) {
			Mesh.invalidateAllMeshes(Gdx.app);
			Texture.invalidateAllTextures(Gdx.app);
			ShaderProgram.invalidateAllShaderPrograms(Gdx.app);
		}
		return next;
	}

	/** The objects of the context that were made and not deleted, by kind. */
	public Map<String, Integer> alive() {
		final Map<String, Integer> counts = new TreeMap<>();
		for (final Map.Entry<String, TreeSet<Integer>> kind : this.live.entrySet()) {
			if (!kind.getValue().isEmpty()) {
				counts.put(kind.getKey(), kind.getValue().size());
			}
		}
		return counts;
	}

	private static Object ofObject(final Object proxy, final Method method, final Object[] args) {
		switch (method.getName()) {
		case "equals":
			return proxy == args[0];
		case "hashCode":
			return System.identityHashCode(proxy);
		default:
			return "GL of a recorded context";
		}
	}

	private Object call(final Method method, final Object[] args) throws Throwable {
		final Matcher named = NAMED.matcher(method.getName());
		final String verb = named.matches() ? named.group(1) : "";
		this.calls.merge(method.getName(), 1, Integer::sum);
		if (this.listener != null) {
			this.listener.accept(method.getName(), args);
		}
		if (this.lost && !verb.equals("Delete")) {
			fault(method, args, "a context that is gone");
		}
		if (verb.isEmpty()) {
			try {
				return method.invoke(this.drawing, args);
			}
			catch (final InvocationTargetException e) {
				throw e.getCause();
			}
		}
		final String kind = named.group(2).equals("Queries") ? "Query" : named.group(2);
		final TreeSet<Integer> objects = this.live.computeIfAbsent(kind, key -> new TreeSet<>());
		switch (verb) {
		case "Gen":
		case "Create":
			if (method.getReturnType() == int.class) {
				return make(kind, objects);
			}
			for (int i = 0; i < (Integer) args[0]; i++) {
				if (args[1] instanceof IntBuffer) {
					final IntBuffer into = (IntBuffer) args[1];
					into.put(into.position() + i, make(kind, objects));
				}
				else {
					((int[]) args[1])[(Integer) args[2] + i] = make(kind, objects);
				}
			}
			return null;
		case "Delete":
			if (args.length == 1) {
				delete(method, args, kind, objects, (Integer) args[0]);
				return null;
			}
			for (int i = 0; i < (Integer) args[0]; i++) {
				delete(method, args, kind, objects, args[1] instanceof IntBuffer
						? ((IntBuffer) args[1]).get(((IntBuffer) args[1]).position() + i)
						: ((int[]) args[1])[(Integer) args[2] + i]);
			}
			return null;
		default:
			final int name = (Integer) args[method.getName().endsWith("Base") || method.getName().endsWith("Range") ? 2
					: args.length - 1];
			if ((name != 0) && !objects.contains(name)) {
				fault(method, args, "a name this context does not have");
			}
			return null;
		}
	}

	private int make(final String kind, final TreeSet<Integer> objects) {
		final int name = this.firstName + this.names.merge(kind, 1, Integer::sum);
		this.made.merge(kind, 1, Integer::sum);
		objects.add(name);
		return name;
	}

	private void delete(final Method method, final Object[] args, final String kind, final TreeSet<Integer> objects,
			final int name) {
		if (this.lost || (name == 0)) {
			return;
		}
		if (!objects.remove(name) && !kind.equals("Texture")) {
			fault(method, args, "a name this context does not have");
		}
	}

	private void fault(final Method method, final Object[] args, final String what) {
		final StringBuilder from = new StringBuilder();
		int lines = 0;
		for (final StackTraceElement line : new Throwable().getStackTrace()) {
			if (line.getClassName().startsWith("com.etheller") && !line.getClassName().equals(RecordedContext.class.getName())
					&& (lines++ < 3)) {
				from.append(" < ").append(line.getClassName().replaceAll(".*\\.", "")).append('.')
						.append(line.getMethodName()).append(':').append(line.getLineNumber());
			}
		}
		this.faults.add(method.getName() + (args == null ? "" : java.util.Arrays.toString(args)) + " on " + what + from);
	}
}
