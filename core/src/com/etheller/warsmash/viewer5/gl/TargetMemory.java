package com.etheller.warsmash.viewer5.gl;

import com.badlogic.gdx.graphics.GL20;

/**
 * Whether a render target could not be made for want of memory, for which a smaller one may still do, or because the
 * device cannot draw into its kind. Asking GL for its errors waits for the GPU on phones, so this is only for targets,
 * which are made once for a size.
 */
public final class TargetMemory {
	private static final int MAX_ERRORS = 16;

	private TargetMemory() {
	}

	/** Before the target is made: errors from before say nothing of it. */
	public static void begin(final GL20 gl) {
		ranOut(gl);
	}

	/** After the target was made: whether the memory ran out since {@link #begin}. */
	public static boolean ranOut(final GL20 gl) {
		boolean ranOut = false;
		// a lost context gives errors without end
		for (int i = 0; i < MAX_ERRORS; i++) {
			final int error = gl.glGetError();
			if (error == GL20.GL_NO_ERROR) {
				break;
			}
			ranOut |= error == GL20.GL_OUT_OF_MEMORY;
		}
		return ranOut;
	}
}
