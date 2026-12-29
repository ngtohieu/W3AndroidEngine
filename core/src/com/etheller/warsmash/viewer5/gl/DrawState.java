package com.etheller.warsmash.viewer5.gl;

import java.util.Arrays;

import com.badlogic.gdx.graphics.GL20;

/**
 * The blend, face culling and depth state that the drawing of a world's models sets before every layer and effect, and
 * the textures, buffers and vertex attributes it binds.
 * While a scene draws its models ({@link #begin}) a state already in place is not set again: each call into the driver
 * costs a native call from the render thread, and consecutive layers mostly ask for what is there. Everything that
 * sets these states while it runs must go through here or call {@link #forget} when it is done; outside a
 * {@link #begin} and {@link #end} pair the calls go straight to GL.
 */
public final class DrawState {
	private static final int UNKNOWN = -1;
	/** With the property set, every state that is not set again is checked against what GL holds. */
	private static final boolean VERIFY = System.getProperty("warsmash.drawstate.verify") != null;
	private static final java.nio.IntBuffer verifyInts = VERIFY
			? java.nio.ByteBuffer.allocateDirect(64).order(java.nio.ByteOrder.nativeOrder()).asIntBuffer()
			: null;
	private static int mismatches;
	private static long verified;

	private static boolean tracking;
	private static int passes;
	private static int blend = UNKNOWN;
	private static int cullFace = UNKNOWN;
	private static int depthTest = UNKNOWN;
	private static int depthMask = UNKNOWN;
	private static int blendSrc = UNKNOWN;
	private static int blendDst = UNKNOWN;

	private static final int TEXTURE_UNITS = 32;
	/** What was bound last to each unit, by whom it belongs to; null where that is not known. */
	private static final Object[] textures = new Object[TEXTURE_UNITS];
	private static final int[] verifyTextures = VERIFY ? new int[TEXTURE_UNITS] : null;
	/** The GL of the units below; null while neither is known. */
	private static GL20 unitGl;
	private static int activeUnit = UNKNOWN;
	/** The unit that would be active had nothing been left out. */
	private static int wantedUnit = UNKNOWN;
	private static int arrayBuffer = UNKNOWN;
	private static int elementBuffer = UNKNOWN;
	private static Object attributeSource;
	private static Object attributeProgram;
	private static int attributeVariant;

	private DrawState() {
	}

	/** Nothing is known of the state any more, as something else set it. */
	public static void forget() {
		blend = UNKNOWN;
		cullFace = UNKNOWN;
		depthTest = UNKNOWN;
		depthMask = UNKNOWN;
		blendSrc = UNKNOWN;
		blendDst = UNKNOWN;
		forgetGeometry();
		forgetTextures();
	}

	/** Buffers were bound and vertex attributes set past this class. */
	public static void forgetGeometry() {
		arrayBuffer = UNKNOWN;
		elementBuffer = UNKNOWN;
		forgetAttributes();
	}

	/** Something else is about to point the vertex attributes elsewhere. */
	public static void forgetAttributes() {
		attributeSource = null;
		attributeProgram = null;
	}

	/**
	 * To be called before a texture is bound past this class. The unit that the drawing asked for last is made the active
	 * one, as a texture that is loaded is bound to whatever unit is active.
	 */
	public static void forgetTextures() {
		if (unitGl == null) {
			return;
		}
		if (activeUnit != wantedUnit) {
			unitGl.glActiveTexture(GL20.GL_TEXTURE0 + wantedUnit);
		}
		unitGl = null;
		activeUnit = UNKNOWN;
		wantedUnit = UNKNOWN;
		Arrays.fill(textures, null);
	}

	public static boolean isTracking() {
		return tracking;
	}

	/**
	 * The number of the pass over the scene under way, whose camera, fog and lights stay as they are until its end; 0
	 * outside of one.
	 */
	public static int getPass() {
		return tracking ? passes : 0;
	}

	public static void begin() {
		tracking = false;
		forget();
		tracking = true;
		passes = (passes == Integer.MAX_VALUE) ? 1 : passes + 1;
	}

	public static void end() {
		tracking = false;
		forget();
	}

	/** Makes the unit the active one. */
	public static void activateUnit(final GL20 gl, final int unit) {
		if (tracking) {
			unitGl = gl;
			wantedUnit = unit;
			if (activeUnit == unit) {
				return;
			}
			activeUnit = unit;
		}
		gl.glActiveTexture(GL20.GL_TEXTURE0 + unit);
	}

	/** Whether the texture is on the unit from an earlier draw, so that it need not be bound. */
	public static boolean holdsTexture(final int unit, final Object texture) {
		if (!tracking || (textures[unit] != texture)) {
			return false;
		}
		wantedUnit = unit;
		if (VERIFY) {
			unitGl.glActiveTexture(GL20.GL_TEXTURE0 + unit);
			verify("texture of unit " + unit, true, glInt(unitGl, 0x8069) == verifyTextures[unit]);
			unitGl.glActiveTexture(GL20.GL_TEXTURE0 + activeUnit);
		}
		return true;
	}

	/** The texture was just bound to the unit, which is the active one. */
	public static void textureBound(final int unit, final Object texture) {
		if (tracking && (activeUnit == unit)) {
			textures[unit] = texture;
			if (VERIFY) {
				verifyTextures[unit] = glInt(unitGl, 0x8069);
			}
		}
	}

	public static void bindArrayBuffer(final GL20 gl, final int buffer) {
		if (tracking) {
			if (arrayBuffer == buffer) {
				if (VERIFY) {
					verify("array buffer", true, glInt(gl, 0x8894) == buffer);
				}
				return;
			}
			arrayBuffer = buffer;
		}
		gl.glBindBuffer(GL20.GL_ARRAY_BUFFER, buffer);
	}

	public static void bindElementBuffer(final GL20 gl, final int buffer) {
		if (tracking) {
			if (elementBuffer == buffer) {
				if (VERIFY) {
					verify("element buffer", true, glInt(gl, 0x8895) == buffer);
				}
				return;
			}
			elementBuffer = buffer;
		}
		gl.glBindBuffer(GL20.GL_ELEMENT_ARRAY_BUFFER, buffer);
	}

	/**
	 * Whether the vertex attributes of the program still point at the source from the draw before. If not they are taken
	 * to point there from now on: the caller sets them.
	 */
	public static boolean holdsAttributes(final Object source, final int variant, final Object program) {
		if (!tracking) {
			return false;
		}
		if ((attributeSource == source) && (attributeVariant == variant) && (attributeProgram == program)) {
			return true;
		}
		attributeSource = source;
		attributeVariant = variant;
		attributeProgram = program;
		return false;
	}

	private static void verify(final String what, final boolean expected, final boolean actual) {
		if ((++verified % 200000) == 0) {
			System.err.println("DrawState verified " + verified + " times, " + mismatches + " mismatches");
		}
		if ((expected != actual) && (mismatches++ < 50)) {
			System.err.println("DrawState mismatch: " + what + " expected " + expected + " but GL has " + actual);
		}
	}

	private static int glInt(final GL20 gl, final int name) {
		verifyInts.clear();
		gl.glGetIntegerv(name, verifyInts);
		return verifyInts.get(0);
	}

	public static void blend(final GL20 gl, final boolean on) {
		final int value = on ? 1 : 0;
		if (tracking) {
			if (blend == value) {
				if (VERIFY) {
					verify("blend", on, glInt(gl, 0x0BE2) != 0);
				}
				return;
			}
			blend = value;
		}
		if (on) {
			gl.glEnable(GL20.GL_BLEND);
		}
		else {
			gl.glDisable(GL20.GL_BLEND);
		}
	}

	public static void blendFunc(final GL20 gl, final int src, final int dst) {
		if (tracking) {
			if ((blendSrc == src) && (blendDst == dst)) {
				if (VERIFY) {
					verify("blend source " + src, true, glInt(gl, 0x80C9) == src);
					verify("blend destination " + dst, true, glInt(gl, 0x80C8) == dst);
				}
				return;
			}
			blendSrc = src;
			blendDst = dst;
		}
		gl.glBlendFunc(src, dst);
	}

	public static void cullFace(final GL20 gl, final boolean on) {
		final int value = on ? 1 : 0;
		if (tracking) {
			if (cullFace == value) {
				if (VERIFY) {
					verify("cull face", on, gl.glIsEnabled(GL20.GL_CULL_FACE));
				}
				return;
			}
			cullFace = value;
		}
		if (on) {
			gl.glEnable(GL20.GL_CULL_FACE);
		}
		else {
			gl.glDisable(GL20.GL_CULL_FACE);
		}
	}

	public static void depthTest(final GL20 gl, final boolean on) {
		final int value = on ? 1 : 0;
		if (tracking) {
			if (depthTest == value) {
				if (VERIFY) {
					verify("depth test", on, gl.glIsEnabled(GL20.GL_DEPTH_TEST));
				}
				return;
			}
			depthTest = value;
		}
		if (on) {
			gl.glEnable(GL20.GL_DEPTH_TEST);
		}
		else {
			gl.glDisable(GL20.GL_DEPTH_TEST);
		}
	}

	public static void depthMask(final GL20 gl, final boolean on) {
		final int value = on ? 1 : 0;
		if (tracking) {
			if (depthMask == value) {
				if (VERIFY) {
					verify("depth mask", on, glInt(gl, 0x0B72) != 0);
				}
				return;
			}
			depthMask = value;
		}
		gl.glDepthMask(on);
	}
}
