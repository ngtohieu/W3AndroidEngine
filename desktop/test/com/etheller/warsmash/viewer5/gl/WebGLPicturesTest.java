package com.etheller.warsmash.viewer5.gl;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Graphics;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.glutils.PixmapTextureData;
import com.badlogic.gdx.utils.GdxNativesLoader;

/** Every game makes these pictures, whose native memory nothing but a dispose gives back. */
class WebGLPicturesTest {
	@Test
	void thePicturesThatWereSentHoldNoNativeMemory() throws ReflectiveOperationException {
		GdxNativesLoader.load();
		final GL20 before = Gdx.gl;
		final GL20 before20 = Gdx.gl20;
		final GL30 before30 = Gdx.gl30;
		final Graphics graphics = Gdx.graphics;
		Gdx.graphics = (Graphics) Proxy.newProxyInstance(Graphics.class.getClassLoader(), new Class<?>[] { Graphics.class },
				(proxy, method, args) -> method.getReturnType() == boolean.class ? (Object) false : null);
		final GL30 gl = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> method.getReturnType() == int.class ? (Object) 1 : null);
		Gdx.gl = gl;
		Gdx.gl20 = gl;
		Gdx.gl30 = gl;
		try {
			final WebGL webGL = new WebGL(gl);
			for (final String name : new String[] { "emptyTexture", "transparentTexture" }) {
				final Field field = WebGL.class.getDeclaredField(name);
				field.setAccessible(true);
				final PixmapTextureData data = (PixmapTextureData) ((Texture) field.get(webGL)).getTextureData();
				assertTrue(data.consumePixmap().isDisposed(), name);
			}
		}
		finally {
			Gdx.gl = before;
			Gdx.gl20 = before20;
			Gdx.gl30 = before30;
			Gdx.graphics = graphics;
		}
	}
}
