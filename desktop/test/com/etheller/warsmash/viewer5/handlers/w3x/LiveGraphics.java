package com.etheller.warsmash.viewer5.handlers.w3x;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.IntBuffer;
import java.util.Map;
import java.util.TreeMap;

import com.badlogic.gdx.graphics.GL30;

/** Counts the names a driver gave out and did not get back, by where they were asked for. */
final class LiveGraphics implements InvocationHandler {
	private final GL30 driver;
	private final Map<String, String> live = new TreeMap<>();

	LiveGraphics(final GL30 driver) {
		this.driver = driver;
	}

	@Override
	public Object invoke(final Object proxy, final Method method, final Object[] args) throws Throwable {
		final Object answer;
		try {
			answer = method.invoke(this.driver, args);
		}
		catch (final InvocationTargetException e) {
			throw e.getCause();
		}
		final String name = method.getName();
		final boolean made = name.startsWith("glGen") && !name.startsWith("glGenerate") || name.startsWith("glCreate");
		if (made || name.startsWith("glDelete")) {
			String kind = name.replaceFirst("^gl(Gen|Create|Delete)", "");
			if ((args == null) || (args.length == 1)) {
				note(made, kind, made ? (Integer) answer : (Integer) args[0]);
			}
			else {
				kind = kind.substring(0, kind.length() - 1).replace("Querie", "Query");
				for (int i = 0; i < (Integer) args[0]; i++) {
					note(made, kind, args[1] instanceof IntBuffer ? ((IntBuffer) args[1]).get(((IntBuffer) args[1]).position() + i)
							: ((int[]) args[1])[(Integer) args[2] + i]);
				}
			}
		}
		return answer;
	}

	private synchronized void note(final boolean made, final String kind, final int id) {
		if (kind.equals("Shader")) {
			return;
		}
		if (made) {
			this.live.put(kind + id, kind + " " + maker());
		}
		else {
			this.live.remove(kind + id);
		}
	}

	private static String maker() {
		for (final StackTraceElement line : new Throwable().getStackTrace()) {
			final String type = line.getClassName();
			if (type.startsWith("com.etheller") && !type.contains("LiveGraphics") && !type.endsWith("WebGL")
					&& !type.contains("$Proxy")) {
				return type.substring(type.lastIndexOf('.') + 1) + "." + line.getMethodName();
			}
		}
		return "?";
	}

	synchronized Map<String, Integer> counts() {
		final Map<String, Integer> counts = new TreeMap<>();
		for (final String name : this.live.values()) {
			counts.merge(name, 1, Integer::sum);
		}
		return counts;
	}
}
