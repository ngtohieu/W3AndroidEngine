package com.etheller.warsmash.testing;

import java.nio.Buffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A driver that draws nothing and counts, for each pass of a frame, the changes of state it is asked for and how many of
 * them ask for what is already there. A program knows the uniforms its source names.
 */
public class CountingDrawing extends NoDrawing {
	public enum Kind {
		PROGRAM, TEXTURE_UNIT, TEXTURE, SWITCH, UNIFORM, BUFFER, ATTRIBUTE, DIVISOR, UPLOAD, TEXTURE_UPLOAD, DRAW, VERTEX_ARRAYS
	}

	/** The calls of one pass; again[] are those that changed nothing. */
	public static final class Pass {
		public final int[] calls = new int[Kind.values().length];
		public final int[] again = new int[Kind.values().length];
		public long uploadedBytes;

		public int calls(final Kind kind) {
			return this.calls[kind.ordinal()];
		}

		public int again(final Kind kind) {
			return this.again[kind.ordinal()];
		}
	}

	public final Map<String, Pass> passes = new LinkedHashMap<>();
	private static final Pattern ATTRIBUTE = Pattern.compile("(?m)^\\s*(?:layout\\s*\\([^)]*\\)\\s*)?(?:attribute|in)\\s+(?:highp\\s+)?\\w+\\s+(\\w+)\\s*;");
	private Pass pass;
	private final Map<Integer, String> sources = new HashMap<>();
	private final Map<Integer, String> programs = new HashMap<>();
	/** The source attached first, which is the vertex shader. */
	private final Map<Integer, String> vertexSources = new HashMap<>();
	private final Map<Integer, List<String>> attributes = new HashMap<>();
	private final Map<String, Integer> locations = new HashMap<>();
	private final Map<Object, Object> state = new HashMap<>();
	private int program;
	private int unit;
	private int arrayBuffer;
	private int vertexArrays;
	private int madeVertexArrays;
	/** What belongs to the vertex array objects that are not bound. */
	private final Map<Integer, Map<Object, Object>> ofVertexArrays = new HashMap<>();

	public CountingDrawing() {
		pass("start");
	}

	/** What follows is counted for this pass. */
	public void pass(final String name) {
		this.pass = this.passes.computeIfAbsent(name, key -> new Pass());
	}

	public void forgetCounts() {
		this.passes.clear();
		pass("start");
	}

	/** What every draw was made with, when asked for. */
	public List<String> draws;

	/** The program, its uniforms and the arrays it reads with where they point, and every texture and switch. */
	protected void drawn(final String call) {
		count(Kind.DRAW, false);
		if (this.draws != null) {
			this.draws.add(call + " " + drawnWith());
		}
	}

	/** The unit a whole number uniform names, which is a texture's for a sampler. */
	private int samplerUnit(final int location) {
		final Object value = this.state.get("uniform " + this.program + " " + location);
		return value instanceof Integer ? (Integer) value : -1;
	}

	/** The unit a sampler of the program reads. */
	public int unitOf(final int program, final String sampler) {
		return (Integer) this.state.get("uniform " + program + " " + this.locations.get(program + " " + sampler));
	}

	public boolean isBound(final int unit, final int target) {
		return this.state.get("texture " + (GL_TEXTURE0 + unit) + " " + target) != null;
	}

	private Map<String, String> drawnWith() {
		final Set<String> read = new HashSet<>();
		for (final Map.Entry<String, Integer> sampler : this.locations.entrySet()) {
			if (sampler.getKey().startsWith(this.program + " ")) {
				read.add("texture " + (GL_TEXTURE0 + samplerUnit(sampler.getValue())) + " ");
			}
		}
		// the shadow of a solid part is drawn without looking at its texture
		final Integer cutout = this.locations.get(this.program + " u_cutout");
		if ((cutout != null) && (samplerUnit(cutout) == 0)) {
			read.remove("texture " + GL_TEXTURE0 + " ");
		}
		final Map<String, String> with = new TreeMap<>();
		for (final Map.Entry<Object, Object> entry : this.state.entrySet()) {
			final String key = entry.getKey().toString();
			final boolean ofOther = key.startsWith("uniform ") && !key.startsWith("uniform " + this.program + " ");
			final boolean unread = (key.startsWith("attribute ") || key.startsWith("divisor "))
					&& !Boolean.TRUE.equals(this.state.get("array " + key.substring(key.indexOf(' ') + 1)));
			if (key.startsWith("texture ") && !read.contains(key.substring(0, key.lastIndexOf(' ') + 1))) {
				continue;
			}
			// a pointer keeps the buffer it was made with, so the one bound at the draw is not read
			if (!ofOther && !unread && !key.equals("unit") && !key.equals("buffer " + GL_ARRAY_BUFFER)) {
				with.put(key, entry.getValue().toString());
			}
		}
		return with;
	}

	private boolean count(final Kind kind, final boolean again) {
		this.pass.calls[kind.ordinal()]++;
		if (again) {
			this.pass.again[kind.ordinal()]++;
		}
		return again;
	}

	private void set(final Kind kind, final Object key, final Object value) {
		count(kind, value.equals(this.state.put(key, value)));
	}

	private void uniform(final int location, final Object value) {
		if (location != -1) {
			set(Kind.UNIFORM, "uniform " + this.program + " " + location, value);
		}
	}

	private static String some(final float[] values, final int offset, final int count) {
		return Arrays.toString(Arrays.copyOfRange(values, offset, offset + count));
	}

	private List<String> attributes(final int program) {
		return this.attributes.computeIfAbsent(program, key -> {
			final List<String> names = new ArrayList<>();
			String vertex = this.vertexSources.getOrDefault(program, "");
			if (!vertex.contains("#define EXTENDED_BONES")) {
				vertex = vertex.replaceAll("(?s)#ifdef EXTENDED_BONES.*?#endif", "");
			}
			final Matcher matcher = ATTRIBUTE.matcher(vertex);
			while (matcher.find()) {
				if (!names.contains(matcher.group(1))) {
					names.add(matcher.group(1));
				}
			}
			return names;
		});
	}

	private int location(final int program, final String name, final String word) {
		if (!this.programs.getOrDefault(program, "").contains(word)) {
			return -1;
		}
		return this.locations.computeIfAbsent(program + " " + name, key -> this.locations.size());
	}

	@Override public void glShaderSource(final int shader, final String source) { this.sources.put(shader, source); }
	@Override public void glAttachShader(final int program, final int shader) {
		this.vertexSources.putIfAbsent(program, this.sources.get(shader));
		this.programs.merge(program, this.sources.get(shader), String::concat);
	}
	@Override public int glGetUniformLocation(final int program, final String name) { return location(program, name, name.replaceAll("\\[.*", "")); }
	@Override public int glGetAttribLocation(final int program, final String name) { return attributes(program).indexOf(name); }
	@Override public void glGetProgramiv(final int program, final int name, final IntBuffer out) {
		out.put(0, name == GL_ACTIVE_ATTRIBUTES ? attributes(program).size() : name == GL_ACTIVE_UNIFORMS ? 0 : 1);
	}
	@Override public String glGetActiveAttrib(final int program, final int index, final IntBuffer size, final IntBuffer type) {
		size.put(0, 1);
		type.put(0, GL_FLOAT);
		return attributes(program).get(index);
	}

	@Override public void glUseProgram(final int a0) { set(Kind.PROGRAM, "program", a0); this.program = a0; }
	@Override public void glActiveTexture(final int a0) { set(Kind.TEXTURE_UNIT, "unit", a0); this.unit = a0; }
	@Override public void glBindTexture(final int a0, final int a1) { set(Kind.TEXTURE, "texture " + this.unit + " " + a0, a1); }
	@Override public void glBindBuffer(final int a0, final int a1) {
		set(Kind.BUFFER, "buffer " + a0, a1);
		if (a0 == GL_ARRAY_BUFFER) {
			this.arrayBuffer = a1;
		}
	}
	@Override public void glGenVertexArrays(final int a0, final IntBuffer a1) { a1.put(0, ++this.madeVertexArrays); }
	@Override public void glGetIntegerv(final int a0, final IntBuffer a1) {
		if (a0 == GL_VERTEX_ARRAY_BINDING) {
			a1.put(0, this.vertexArrays);
		}
	}
	/** Which vertex array object is bound. */
	public int vertexArrays() { return this.vertexArrays; }
	@Override public void glBindVertexArray(final int a0) {
		count(Kind.VERTEX_ARRAYS, a0 == this.vertexArrays);
		final Map<Object, Object> own = new HashMap<>();
		this.state.entrySet().removeIf(entry -> {
			final String key = entry.getKey().toString();
			final boolean isOwn = key.startsWith("attribute ") || key.startsWith("divisor ") || key.startsWith("array ")
					|| key.equals("buffer " + GL_ELEMENT_ARRAY_BUFFER);
			if (isOwn) {
				own.put(entry.getKey(), entry.getValue());
			}
			return isOwn;
		});
		this.ofVertexArrays.put(this.vertexArrays, own);
		this.vertexArrays = a0;
		this.state.putAll(this.ofVertexArrays.getOrDefault(a0, new HashMap<>()));
	}
	@Override public void glEnable(final int a0) { set(Kind.SWITCH, "enabled " + a0, true); }
	@Override public void glDisable(final int a0) { set(Kind.SWITCH, "enabled " + a0, false); }
	@Override public void glBlendFunc(final int a0, final int a1) { set(Kind.SWITCH, "blend", a0 + " " + a1); }
	@Override public void glBlendEquation(final int a0) { set(Kind.SWITCH, "equation", a0); }
	@Override public void glDepthMask(final boolean a0) { set(Kind.SWITCH, "depth mask", a0); }
	@Override public void glDepthFunc(final int a0) { set(Kind.SWITCH, "depth", a0); }
	@Override public void glEnableVertexAttribArray(final int a0) { set(Kind.SWITCH, "array " + a0, true); }
	@Override public void glDisableVertexAttribArray(final int a0) { set(Kind.SWITCH, "array " + a0, false); }
	@Override public void glVertexAttribPointer(final int a0, final int a1, final int a2, final boolean a3, final int a4, final int a5) {
		set(Kind.ATTRIBUTE, "attribute " + a0, this.arrayBuffer + " " + a1 + " " + a2 + " " + a3 + " " + a4 + " " + a5);
	}
	@Override public void glVertexAttribDivisor(final int a0, final int a1) { set(Kind.DIVISOR, "divisor " + a0, a1); }
	@Override public void glBufferData(final int a0, final int a1, final Buffer a2, final int a3) { count(Kind.UPLOAD, false); this.pass.uploadedBytes += a2 == null ? 0 : a1; }
	@Override public void glBufferSubData(final int a0, final int a1, final int a2, final Buffer a3) { count(Kind.UPLOAD, false); this.pass.uploadedBytes += a2; }
	@Override public void glTexSubImage2D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7, final Buffer a8) {
		count(Kind.TEXTURE_UPLOAD, false);
		this.pass.uploadedBytes += a4 * a5 * (a7 == GL_FLOAT ? 16 : 4);
	}
	@Override public void glDrawArrays(final int a0, final int a1, final int a2) { drawn("glDrawArrays " + a0 + " " + a1 + " " + a2); }
	@Override public void glDrawElements(final int a0, final int a1, final int a2, final int a3) { drawn("glDrawElements " + a0 + " " + a1 + " " + a2 + " " + a3); }
	@Override public void glDrawArraysInstanced(final int a0, final int a1, final int a2, final int a3) { drawn("glDrawArraysInstanced " + a0 + " " + a1 + " " + a2 + " " + a3); }
	@Override public void glDrawElementsInstanced(final int a0, final int a1, final int a2, final int a3, final int a4) { drawn("glDrawElementsInstanced " + a0 + " " + a1 + " " + a2 + " " + a3 + " " + a4); }

	@Override public void glUniform1f(final int a0, final float a1) { uniform(a0, a1); }
	@Override public void glUniform1i(final int a0, final int a1) { uniform(a0, a1); }
	@Override public void glUniform2f(final int a0, final float a1, final float a2) { uniform(a0, a1 + " " + a2); }
	@Override public void glUniform3f(final int a0, final float a1, final float a2, final float a3) { uniform(a0, a1 + " " + a2 + " " + a3); }
	@Override public void glUniform4f(final int a0, final float a1, final float a2, final float a3, final float a4) { uniform(a0, a1 + " " + a2 + " " + a3 + " " + a4); }
	@Override public void glUniform1fv(final int a0, final int a1, final float[] a2, final int a3) { uniform(a0, some(a2, a3, a1)); }
	@Override public void glUniform2fv(final int a0, final int a1, final float[] a2, final int a3) { uniform(a0, some(a2, a3, a1 * 2)); }
	@Override public void glUniform3fv(final int a0, final int a1, final float[] a2, final int a3) { uniform(a0, some(a2, a3, a1 * 3)); }
	@Override public void glUniform4fv(final int a0, final int a1, final float[] a2, final int a3) { uniform(a0, some(a2, a3, a1 * 4)); }
	@Override public void glUniform1iv(final int a0, final int a1, final int[] a2, final int a3) { uniform(a0, Arrays.toString(a2)); }
	@Override public void glUniformMatrix4fv(final int a0, final int a1, final boolean a2, final float[] a3, final int a4) { uniform(a0, some(a3, a4, a1 * 16)); }
	@Override public void glUniform4fv(final int a0, final int a1, final FloatBuffer a2) { throw new UnsupportedOperationException(); }
	@Override public void glUniform1iv(final int a0, final int a1, final IntBuffer a2) { throw new UnsupportedOperationException(); }
}
