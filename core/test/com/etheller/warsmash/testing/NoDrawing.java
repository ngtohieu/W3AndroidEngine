package com.etheller.warsmash.testing;

import java.lang.reflect.Proxy;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.Cubemap;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureArray;
import com.badlogic.gdx.graphics.glutils.GLFrameBuffer;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;

/**
 * A graphics driver that draws nothing and says that all went well. Unlike a proxy it makes no objects when it is
 * called, so what a frame of drawing allocates can be measured over it.
 */
public class NoDrawing implements GL30 {
	private int names;

	/** The width and height of the screen, made once so that asking for it makes nothing. */
	private static final Object SIZE = 600;

	/** Answers everything with nothing, but what is of the kind of the given answer with that. */
	private static <T> T standIn(final Class<T> type, final Object answer) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
				(proxy, method, args) -> {
					if (method.getName().equals("equals")) {
						return args[0] == proxy;
					}
					final Class<?> returned = method.getReturnType();
					if (returned.isInstance(answer)) {
						return answer;
					}
					return returned == int.class ? SIZE
							: returned == boolean.class ? (Object) false : returned == float.class ? (Object) 0f : null;
				}));
	}

	/**
	 * libGDX keeps every program, mesh and texture of an application, in lists of the whole process, until it is told
	 * that the application is gone; what they hold on to, as a viewer, would stay with them.
	 */
	public static void forget(final Application app) {
		ShaderProgram.clearAllShaderPrograms(app);
		Mesh.clearAllMeshes(app);
		Texture.clearAllTextures(app);
		TextureArray.clearAllTextureArrays(app);
		Cubemap.clearAllCubemaps(app);
		GLFrameBuffer.clearAllFrameBuffers(app);
	}

	/** Makes this the driver of libGDX; what is returned puts the one before back. */
	public Runnable install() {
		final Application app = Gdx.app;
		final Graphics graphics = Gdx.graphics;
		final GL20 gl = Gdx.gl;
		final GL20 gl20 = Gdx.gl20;
		final GL30 gl30 = Gdx.gl30;
		final GLVersion version = new GLVersion(Application.ApplicationType.Desktop, "4.1", "", "");
		final Application own = standIn(Application.class, Application.ApplicationType.Desktop);
		Gdx.app = own;
		Gdx.graphics = standIn(Graphics.class, version);
		Gdx.gl = this;
		Gdx.gl20 = this;
		Gdx.gl30 = this;
		return () -> {
			forget(own);
			Gdx.app = app;
			Gdx.graphics = graphics;
			Gdx.gl = gl;
			Gdx.gl20 = gl20;
			Gdx.gl30 = gl30;
		};
	}

	@Override public void glActiveTexture(final int a0) { }
	@Override public void glBindTexture(final int a0, final int a1) { }
	@Override public void glBlendFunc(final int a0, final int a1) { }
	@Override public void glClear(final int a0) { }
	@Override public void glClearColor(final float a0, final float a1, final float a2, final float a3) { }
	@Override public void glClearDepthf(final float a0) { }
	@Override public void glClearStencil(final int a0) { }
	@Override public void glColorMask(final boolean a0, final boolean a1, final boolean a2, final boolean a3) { }
	@Override public void glCompressedTexImage2D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final Buffer a7) { }
	@Override public void glCompressedTexSubImage2D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7, final Buffer a8) { }
	@Override public void glCopyTexImage2D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7) { }
	@Override public void glCopyTexSubImage2D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7) { }
	@Override public void glCullFace(final int a0) { }
	@Override public void glDeleteTextures(final int a0, final IntBuffer a1) { }
	@Override public void glDeleteTexture(final int a0) { }
	@Override public void glDepthFunc(final int a0) { }
	@Override public void glDepthMask(final boolean a0) { }
	@Override public void glDepthRangef(final float a0, final float a1) { }
	@Override public void glDisable(final int a0) { }
	@Override public void glDrawArrays(final int a0, final int a1, final int a2) { }
	@Override public void glDrawElements(final int a0, final int a1, final int a2, final Buffer a3) { }
	@Override public void glEnable(final int a0) { }
	@Override public void glFinish() { }
	@Override public void glFlush() { }
	@Override public void glFrontFace(final int a0) { }
	@Override public void glGenTextures(final int a0, final IntBuffer a1) { }
	@Override public int glGenTexture() { return ++this.names; }
	@Override public int glGetError() { return 0; }
	@Override public void glGetIntegerv(final int a0, final IntBuffer a1) { }
	@Override public String glGetString(final int a0) { return ""; }
	@Override public void glHint(final int a0, final int a1) { }
	@Override public void glLineWidth(final float a0) { }
	@Override public void glPixelStorei(final int a0, final int a1) { }
	@Override public void glPolygonOffset(final float a0, final float a1) { }
	@Override public void glReadPixels(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final Buffer a6) { }
	@Override public void glScissor(final int a0, final int a1, final int a2, final int a3) { }
	@Override public void glStencilFunc(final int a0, final int a1, final int a2) { }
	@Override public void glStencilMask(final int a0) { }
	@Override public void glStencilOp(final int a0, final int a1, final int a2) { }
	@Override public void glTexImage2D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7, final Buffer a8) { }
	@Override public void glTexParameterf(final int a0, final int a1, final float a2) { }
	@Override public void glTexSubImage2D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7, final Buffer a8) { }
	@Override public void glViewport(final int a0, final int a1, final int a2, final int a3) { }
	@Override public void glAttachShader(final int a0, final int a1) { }
	@Override public void glBindAttribLocation(final int a0, final int a1, final String a2) { }
	@Override public void glBindBuffer(final int a0, final int a1) { }
	@Override public void glBindFramebuffer(final int a0, final int a1) { }
	@Override public void glBindRenderbuffer(final int a0, final int a1) { }
	@Override public void glBlendColor(final float a0, final float a1, final float a2, final float a3) { }
	@Override public void glBlendEquation(final int a0) { }
	@Override public void glBlendEquationSeparate(final int a0, final int a1) { }
	@Override public void glBlendFuncSeparate(final int a0, final int a1, final int a2, final int a3) { }
	@Override public void glBufferData(final int a0, final int a1, final Buffer a2, final int a3) { }
	@Override public void glBufferSubData(final int a0, final int a1, final int a2, final Buffer a3) { }
	@Override public int glCheckFramebufferStatus(final int a0) { return GL20.GL_FRAMEBUFFER_COMPLETE; }
	@Override public void glCompileShader(final int a0) { }
	@Override public int glCreateProgram() { return ++this.names; }
	@Override public int glCreateShader(final int a0) { return ++this.names; }
	@Override public void glDeleteBuffer(final int a0) { }
	@Override public void glDeleteBuffers(final int a0, final IntBuffer a1) { }
	@Override public void glDeleteFramebuffer(final int a0) { }
	@Override public void glDeleteFramebuffers(final int a0, final IntBuffer a1) { }
	@Override public void glDeleteProgram(final int a0) { }
	@Override public void glDeleteRenderbuffer(final int a0) { }
	@Override public void glDeleteRenderbuffers(final int a0, final IntBuffer a1) { }
	@Override public void glDeleteShader(final int a0) { }
	@Override public void glDetachShader(final int a0, final int a1) { }
	@Override public void glDisableVertexAttribArray(final int a0) { }
	@Override public void glDrawElements(final int a0, final int a1, final int a2, final int a3) { }
	@Override public void glEnableVertexAttribArray(final int a0) { }
	@Override public void glFramebufferRenderbuffer(final int a0, final int a1, final int a2, final int a3) { }
	@Override public void glFramebufferTexture2D(final int a0, final int a1, final int a2, final int a3, final int a4) { }
	@Override public int glGenBuffer() { return ++this.names; }
	@Override public void glGenBuffers(final int a0, final IntBuffer a1) { }
	@Override public void glGenerateMipmap(final int a0) { }
	@Override public int glGenFramebuffer() { return ++this.names; }
	@Override public void glGenFramebuffers(final int a0, final IntBuffer a1) { }
	@Override public int glGenRenderbuffer() { return 0; }
	@Override public void glGenRenderbuffers(final int a0, final IntBuffer a1) { }
	@Override public String glGetActiveAttrib(final int a0, final int a1, final IntBuffer a2, final IntBuffer a3) { return ""; }
	@Override public String glGetActiveUniform(final int a0, final int a1, final IntBuffer a2, final IntBuffer a3) { return ""; }
	@Override public void glGetAttachedShaders(final int a0, final int a1, final Buffer a2, final IntBuffer a3) { }
	@Override public int glGetAttribLocation(final int a0, final String a1) { return a1.hashCode() & 0xfff; }
	@Override public void glGetBooleanv(final int a0, final Buffer a1) { }
	@Override public void glGetBufferParameteriv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glGetFloatv(final int a0, final FloatBuffer a1) { }
	@Override public void glGetFramebufferAttachmentParameteriv(final int a0, final int a1, final int a2, final IntBuffer a3) { }
	@Override public void glGetProgramiv(final int a0, final int a1, final IntBuffer a2) { a2.put(0, a1 == GL20.GL_ACTIVE_UNIFORMS || a1 == GL20.GL_ACTIVE_ATTRIBUTES ? 0 : 1); }
	@Override public String glGetProgramInfoLog(final int a0) { return ""; }
	@Override public void glGetRenderbufferParameteriv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glGetShaderiv(final int a0, final int a1, final IntBuffer a2) { a2.put(0, a1 == GL20.GL_ACTIVE_UNIFORMS || a1 == GL20.GL_ACTIVE_ATTRIBUTES ? 0 : 1); }
	@Override public String glGetShaderInfoLog(final int a0) { return ""; }
	@Override public void glGetShaderPrecisionFormat(final int a0, final int a1, final IntBuffer a2, final IntBuffer a3) { }
	@Override public void glGetTexParameterfv(final int a0, final int a1, final FloatBuffer a2) { }
	@Override public void glGetTexParameteriv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glGetUniformfv(final int a0, final int a1, final FloatBuffer a2) { }
	@Override public void glGetUniformiv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public int glGetUniformLocation(final int a0, final String a1) { return a1.hashCode() & 0xfff; }
	@Override public void glGetVertexAttribfv(final int a0, final int a1, final FloatBuffer a2) { }
	@Override public void glGetVertexAttribiv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glGetVertexAttribPointerv(final int a0, final int a1, final Buffer a2) { }
	@Override public boolean glIsBuffer(final int a0) { return false; }
	@Override public boolean glIsEnabled(final int a0) { return false; }
	@Override public boolean glIsFramebuffer(final int a0) { return false; }
	@Override public boolean glIsProgram(final int a0) { return false; }
	@Override public boolean glIsRenderbuffer(final int a0) { return false; }
	@Override public boolean glIsShader(final int a0) { return false; }
	@Override public boolean glIsTexture(final int a0) { return false; }
	@Override public void glLinkProgram(final int a0) { }
	@Override public void glReleaseShaderCompiler() { }
	@Override public void glRenderbufferStorage(final int a0, final int a1, final int a2, final int a3) { }
	@Override public void glSampleCoverage(final float a0, final boolean a1) { }
	@Override public void glShaderBinary(final int a0, final IntBuffer a1, final int a2, final Buffer a3, final int a4) { }
	@Override public void glShaderSource(final int a0, final String a1) { }
	@Override public void glStencilFuncSeparate(final int a0, final int a1, final int a2, final int a3) { }
	@Override public void glStencilMaskSeparate(final int a0, final int a1) { }
	@Override public void glStencilOpSeparate(final int a0, final int a1, final int a2, final int a3) { }
	@Override public void glTexParameterfv(final int a0, final int a1, final FloatBuffer a2) { }
	@Override public void glTexParameteri(final int a0, final int a1, final int a2) { }
	@Override public void glTexParameteriv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glUniform1f(final int a0, final float a1) { }
	@Override public void glUniform1fv(final int a0, final int a1, final FloatBuffer a2) { }
	@Override public void glUniform1fv(final int a0, final int a1, final float[] a2, final int a3) { }
	@Override public void glUniform1i(final int a0, final int a1) { }
	@Override public void glUniform1iv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glUniform1iv(final int a0, final int a1, final int[] a2, final int a3) { }
	@Override public void glUniform2f(final int a0, final float a1, final float a2) { }
	@Override public void glUniform2fv(final int a0, final int a1, final FloatBuffer a2) { }
	@Override public void glUniform2fv(final int a0, final int a1, final float[] a2, final int a3) { }
	@Override public void glUniform2i(final int a0, final int a1, final int a2) { }
	@Override public void glUniform2iv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glUniform2iv(final int a0, final int a1, final int[] a2, final int a3) { }
	@Override public void glUniform3f(final int a0, final float a1, final float a2, final float a3) { }
	@Override public void glUniform3fv(final int a0, final int a1, final FloatBuffer a2) { }
	@Override public void glUniform3fv(final int a0, final int a1, final float[] a2, final int a3) { }
	@Override public void glUniform3i(final int a0, final int a1, final int a2, final int a3) { }
	@Override public void glUniform3iv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glUniform3iv(final int a0, final int a1, final int[] a2, final int a3) { }
	@Override public void glUniform4f(final int a0, final float a1, final float a2, final float a3, final float a4) { }
	@Override public void glUniform4fv(final int a0, final int a1, final FloatBuffer a2) { }
	@Override public void glUniform4fv(final int a0, final int a1, final float[] a2, final int a3) { }
	@Override public void glUniform4i(final int a0, final int a1, final int a2, final int a3, final int a4) { }
	@Override public void glUniform4iv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glUniform4iv(final int a0, final int a1, final int[] a2, final int a3) { }
	@Override public void glUniformMatrix2fv(final int a0, final int a1, final boolean a2, final FloatBuffer a3) { }
	@Override public void glUniformMatrix2fv(final int a0, final int a1, final boolean a2, final float[] a3, final int a4) { }
	@Override public void glUniformMatrix3fv(final int a0, final int a1, final boolean a2, final FloatBuffer a3) { }
	@Override public void glUniformMatrix3fv(final int a0, final int a1, final boolean a2, final float[] a3, final int a4) { }
	@Override public void glUniformMatrix4fv(final int a0, final int a1, final boolean a2, final FloatBuffer a3) { }
	@Override public void glUniformMatrix4fv(final int a0, final int a1, final boolean a2, final float[] a3, final int a4) { }
	@Override public void glUseProgram(final int a0) { }
	@Override public void glValidateProgram(final int a0) { }
	@Override public void glVertexAttrib1f(final int a0, final float a1) { }
	@Override public void glVertexAttrib1fv(final int a0, final FloatBuffer a1) { }
	@Override public void glVertexAttrib2f(final int a0, final float a1, final float a2) { }
	@Override public void glVertexAttrib2fv(final int a0, final FloatBuffer a1) { }
	@Override public void glVertexAttrib3f(final int a0, final float a1, final float a2, final float a3) { }
	@Override public void glVertexAttrib3fv(final int a0, final FloatBuffer a1) { }
	@Override public void glVertexAttrib4f(final int a0, final float a1, final float a2, final float a3, final float a4) { }
	@Override public void glVertexAttrib4fv(final int a0, final FloatBuffer a1) { }
	@Override public void glVertexAttribPointer(final int a0, final int a1, final int a2, final boolean a3, final int a4, final Buffer a5) { }
	@Override public void glVertexAttribPointer(final int a0, final int a1, final int a2, final boolean a3, final int a4, final int a5) { }
	@Override public void glReadBuffer(final int a0) { }
	@Override public void glDrawRangeElements(final int a0, final int a1, final int a2, final int a3, final int a4, final Buffer a5) { }
	@Override public void glDrawRangeElements(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5) { }
	@Override public void glTexImage2D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7, final int a8) { }
	@Override public void glTexImage3D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7, final int a8, final Buffer a9) { }
	@Override public void glTexImage3D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7, final int a8, final int a9) { }
	@Override public void glTexSubImage2D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7, final int a8) { }
	@Override public void glTexSubImage3D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7, final int a8, final int a9, final Buffer a10) { }
	@Override public void glTexSubImage3D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7, final int a8, final int a9, final int a10) { }
	@Override public void glCopyTexSubImage3D(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7, final int a8) { }
	@Override public void glGenQueries(final int a0, final int[] a1, final int a2) { }
	@Override public void glGenQueries(final int a0, final IntBuffer a1) { }
	@Override public void glDeleteQueries(final int a0, final int[] a1, final int a2) { }
	@Override public void glDeleteQueries(final int a0, final IntBuffer a1) { }
	@Override public boolean glIsQuery(final int a0) { return false; }
	@Override public void glBeginQuery(final int a0, final int a1) { }
	@Override public void glEndQuery(final int a0) { }
	@Override public void glGetQueryiv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glGetQueryObjectuiv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public boolean glUnmapBuffer(final int a0) { return false; }
	@Override public Buffer glGetBufferPointerv(final int a0, final int a1) { return null; }
	@Override public void glDrawBuffers(final int a0, final IntBuffer a1) { }
	@Override public void glUniformMatrix2x3fv(final int a0, final int a1, final boolean a2, final FloatBuffer a3) { }
	@Override public void glUniformMatrix3x2fv(final int a0, final int a1, final boolean a2, final FloatBuffer a3) { }
	@Override public void glUniformMatrix2x4fv(final int a0, final int a1, final boolean a2, final FloatBuffer a3) { }
	@Override public void glUniformMatrix4x2fv(final int a0, final int a1, final boolean a2, final FloatBuffer a3) { }
	@Override public void glUniformMatrix3x4fv(final int a0, final int a1, final boolean a2, final FloatBuffer a3) { }
	@Override public void glUniformMatrix4x3fv(final int a0, final int a1, final boolean a2, final FloatBuffer a3) { }
	@Override public void glBlitFramebuffer(final int a0, final int a1, final int a2, final int a3, final int a4, final int a5, final int a6, final int a7, final int a8, final int a9) { }
	@Override public void glRenderbufferStorageMultisample(final int a0, final int a1, final int a2, final int a3, final int a4) { }
	@Override public void glFramebufferTextureLayer(final int a0, final int a1, final int a2, final int a3, final int a4) { }
	@Override public Buffer glMapBufferRange(final int a0, final int a1, final int a2, final int a3) { return null; }
	@Override public void glFlushMappedBufferRange(final int a0, final int a1, final int a2) { }
	@Override public void glBindVertexArray(final int a0) { }
	@Override public void glDeleteVertexArrays(final int a0, final int[] a1, final int a2) { }
	@Override public void glDeleteVertexArrays(final int a0, final IntBuffer a1) { }
	@Override public void glGenVertexArrays(final int a0, final int[] a1, final int a2) { }
	@Override public void glGenVertexArrays(final int a0, final IntBuffer a1) { }
	@Override public boolean glIsVertexArray(final int a0) { return false; }
	@Override public void glBeginTransformFeedback(final int a0) { }
	@Override public void glEndTransformFeedback() { }
	@Override public void glBindBufferRange(final int a0, final int a1, final int a2, final int a3, final int a4) { }
	@Override public void glBindBufferBase(final int a0, final int a1, final int a2) { }
	@Override public void glTransformFeedbackVaryings(final int a0, final String[] a1, final int a2) { }
	@Override public void glVertexAttribIPointer(final int a0, final int a1, final int a2, final int a3, final int a4) { }
	@Override public void glGetVertexAttribIiv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glGetVertexAttribIuiv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glVertexAttribI4i(final int a0, final int a1, final int a2, final int a3, final int a4) { }
	@Override public void glVertexAttribI4ui(final int a0, final int a1, final int a2, final int a3, final int a4) { }
	@Override public void glGetUniformuiv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public int glGetFragDataLocation(final int a0, final String a1) { return 0; }
	@Override public void glUniform1uiv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glUniform3uiv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glUniform4uiv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glClearBufferiv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glClearBufferuiv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glClearBufferfv(final int a0, final int a1, final FloatBuffer a2) { }
	@Override public void glClearBufferfi(final int a0, final int a1, final float a2, final int a3) { }
	@Override public String glGetStringi(final int a0, final int a1) { return ""; }
	@Override public void glCopyBufferSubData(final int a0, final int a1, final int a2, final int a3, final int a4) { }
	@Override public void glGetUniformIndices(final int a0, final String[] a1, final IntBuffer a2) { }
	@Override public void glGetActiveUniformsiv(final int a0, final int a1, final IntBuffer a2, final int a3, final IntBuffer a4) { }
	@Override public int glGetUniformBlockIndex(final int a0, final String a1) { return 0; }
	@Override public void glGetActiveUniformBlockiv(final int a0, final int a1, final int a2, final IntBuffer a3) { }
	@Override public void glGetActiveUniformBlockName(final int a0, final int a1, final Buffer a2, final Buffer a3) { }
	@Override public String glGetActiveUniformBlockName(final int a0, final int a1) { return ""; }
	@Override public void glUniformBlockBinding(final int a0, final int a1, final int a2) { }
	@Override public void glDrawArraysInstanced(final int a0, final int a1, final int a2, final int a3) { }
	@Override public void glDrawElementsInstanced(final int a0, final int a1, final int a2, final int a3, final int a4) { }
	@Override public void glGetInteger64v(final int a0, final LongBuffer a1) { }
	@Override public void glGetBufferParameteri64v(final int a0, final int a1, final LongBuffer a2) { }
	@Override public void glGenSamplers(final int a0, final int[] a1, final int a2) { }
	@Override public void glGenSamplers(final int a0, final IntBuffer a1) { }
	@Override public void glDeleteSamplers(final int a0, final int[] a1, final int a2) { }
	@Override public void glDeleteSamplers(final int a0, final IntBuffer a1) { }
	@Override public boolean glIsSampler(final int a0) { return false; }
	@Override public void glBindSampler(final int a0, final int a1) { }
	@Override public void glSamplerParameteri(final int a0, final int a1, final int a2) { }
	@Override public void glSamplerParameteriv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glSamplerParameterf(final int a0, final int a1, final float a2) { }
	@Override public void glSamplerParameterfv(final int a0, final int a1, final FloatBuffer a2) { }
	@Override public void glGetSamplerParameteriv(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glGetSamplerParameterfv(final int a0, final int a1, final FloatBuffer a2) { }
	@Override public void glVertexAttribDivisor(final int a0, final int a1) { }
	@Override public void glBindTransformFeedback(final int a0, final int a1) { }
	@Override public void glDeleteTransformFeedbacks(final int a0, final int[] a1, final int a2) { }
	@Override public void glDeleteTransformFeedbacks(final int a0, final IntBuffer a1) { }
	@Override public void glGenTransformFeedbacks(final int a0, final int[] a1, final int a2) { }
	@Override public void glGenTransformFeedbacks(final int a0, final IntBuffer a1) { }
	@Override public boolean glIsTransformFeedback(final int a0) { return false; }
	@Override public void glPauseTransformFeedback() { }
	@Override public void glResumeTransformFeedback() { }
	@Override public void glProgramParameteri(final int a0, final int a1, final int a2) { }
	@Override public void glInvalidateFramebuffer(final int a0, final int a1, final IntBuffer a2) { }
	@Override public void glInvalidateSubFramebuffer(final int a0, final int a1, final IntBuffer a2, final int a3, final int a4, final int a5, final int a6) { }
}
