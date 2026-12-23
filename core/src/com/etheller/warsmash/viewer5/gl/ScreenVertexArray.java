package com.etheller.warsmash.viewer5.gl;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;

/**
 * The vertex array object of the screen that draws with a viewer, to go back to from one that something has for itself.
 * Every screen makes its own, and those of the game and of the launcher are of different contexts.
 */
public final class ScreenVertexArray {
	private final IntBuffer bound = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asIntBuffer();
	private int frame = -1;

	/** The driver is asked for it once a frame, the first time before anything else is bound. */
	public int get(final GL20 gl, final int frame) {
		if (this.frame != frame) {
			this.frame = frame;
			gl.glGetIntegerv(GL30.GL_VERTEX_ARRAY_BINDING, this.bound);
		}
		return this.bound.get(0);
	}
}
