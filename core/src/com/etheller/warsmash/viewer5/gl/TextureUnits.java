package com.etheller.warsmash.viewer5.gl;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;

import com.badlogic.gdx.graphics.GL20;

/** Work on a texture between draws, away from the texture units the draw in progress has bound. */
public final class TextureUnits {
	private TextureUnits() {
	}

	/**
	 * Runs {@code work}, which binds and fills a texture, with {@code unit} active, then makes the unit that was
	 * active before active again. A texture bound by libGDX lands on whatever unit is active, which in the middle of
	 * a draw holds one of its inputs: the lights or the bones, which would then be read from the other texture.
	 */
	public static void onUnit(final GL20 gl, final int unit, final Runnable work) {
		DrawState.forgetTextures();
		final IntBuffer active = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asIntBuffer();
		gl.glGetIntegerv(GL20.GL_ACTIVE_TEXTURE, active);
		gl.glActiveTexture(GL20.GL_TEXTURE0 + unit);
		try {
			work.run();
		}
		finally {
			gl.glActiveTexture(active.get(0));
		}
	}
}
