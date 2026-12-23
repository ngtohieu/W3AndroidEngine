package com.etheller.warsmash.util;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;

/**
 * Android may drop the GL context while the app is in the background, and every texture, buffer, shader and
 * framebuffer goes with it. Objects made before that hold names that the new context may already have given to
 * objects made since, so what was made with GL calls keeps the GL it was made with, and the platform makes that GL
 * leave deletes alone once its context is lost.
 */
public final class GraphicsContext {
	private static volatile int generation;

	private GraphicsContext() {
	}

	/** Changes each time the context is lost; GL objects kept across screens are made again when it changed. */
	public static int generation() {
		return generation;
	}

	/**
	 * On the rendering thread of a new context. Android starts every game in a new activity with a context of its own,
	 * in the same process, so what was kept from the context of an earlier game would draw from names it never gave.
	 */
	public static void contextCreated() {
		generation++;
	}

	/** On the rendering thread, once a lost context was replaced: runs the disposal of what the old one held. */
	public static void disposeLost(final Runnable disposal) {
		generation++;
		try {
			disposal.run();
		}
		catch (final RuntimeException e) {
			Log.error(e);
		}
	}

	/**
	 * On the rendering thread, after a loss: runs what still belongs to the lost context with its GL in place of the
	 * new one's, which would take the names of the lost context for its own objects.
	 */
	public static void withLost(final GL20 lost, final Runnable action) {
		final GL20 gl = Gdx.gl;
		final GL20 gl20 = Gdx.gl20;
		final GL30 gl30 = Gdx.gl30;
		Gdx.gl = lost;
		Gdx.gl20 = lost;
		Gdx.gl30 = (GL30) lost;
		try {
			action.run();
		}
		finally {
			Gdx.gl = gl;
			Gdx.gl20 = gl20;
			Gdx.gl30 = gl30;
		}
	}
}
