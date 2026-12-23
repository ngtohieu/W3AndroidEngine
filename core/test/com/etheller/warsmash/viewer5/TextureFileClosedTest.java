package com.etheller.warsmash.viewer5;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.GL30;
import com.etheller.warsmash.testing.ClosingStream;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.blp.BlpTexture;
import com.etheller.warsmash.viewer5.handlers.blp.DdsTexture;
import com.etheller.warsmash.viewer5.handlers.tga.TgaTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** A texture read on the game thread closes its file, whether or not it can be read. */
class TextureFileClosedTest {
	private GL20 before;
	private ModelViewer viewer;

	@BeforeEach
	void setUp() {
		this.before = Gdx.gl;
		Gdx.gl = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, args) -> method.getReturnType() == int.class ? (Object) 1
						: method.getReturnType() == boolean.class ? (Object) false : null);
		this.viewer = TestObjects.allocate(War3MapViewer.class);
		this.viewer.gl = Gdx.gl;
	}

	@AfterEach
	void tearDown() {
		Gdx.gl = this.before;
	}

	private static void closes(final Resource texture) {
		final ClosingStream whole = ClosingStream.of(ClosingStream.tga());
		texture.loadData(whole, null);
		assertTrue(whole.closed);
		final ClosingStream broken = ClosingStream.breakingAfter(new byte[30]);
		texture.loadData(broken, null);
		assertTrue(broken.closed, "after a failed reading");
	}

	@Test
	void ofABlp() {
		closes(new BlpTexture(this.viewer, null, ".blp", null, "a.blp"));
	}

	@Test
	void ofADds() {
		closes(new DdsTexture(this.viewer, null, ".dds", null, "a.dds"));
	}

	@Test
	void ofATga() {
		closes(new TgaTexture(this.viewer, null, ".tga", null, "a.tga"));
	}
}
