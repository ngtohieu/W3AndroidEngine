package com.etheller.warsmash.viewer5.gl;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

import com.badlogic.gdx.graphics.GL30;

/**
 * A vertex array object for one kind of drawing: which attributes are read from an array, and which of them go on with
 * the instance, stays in it while other things are drawn with the one of the screen (see
 * {@link ScreenVertexArray}).
 */
public final class VertexArrays {
	private final GL30 gl;
	private final IntBuffer name = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).asIntBuffer();
	private Object user;

	public VertexArrays(final GL30 gl) {
		this.gl = gl;
	}

	/**
	 * Binds it for a user of it, mostly the locations of a program.
	 *
	 * @return whether it is new to the user, who then has to set it up
	 */
	public boolean bind(final Object user) {
		final boolean isNew = this.user != user;
		if (isNew) {
			dispose();
			this.gl.glGenVertexArrays(1, this.name);
			this.user = user;
		}
		this.gl.glBindVertexArray(this.name.get(0));
		return isNew;
	}

	public void dispose() {
		if (this.user != null) {
			this.gl.glDeleteVertexArrays(1, this.name);
			this.user = null;
		}
	}
}
