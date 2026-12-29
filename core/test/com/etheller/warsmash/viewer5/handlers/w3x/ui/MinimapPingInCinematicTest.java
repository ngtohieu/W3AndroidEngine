package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.Camera;
import com.etheller.warsmash.viewer5.Scene;
import com.etheller.warsmash.viewer5.SimpleScene;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;

/** A ping of the minimap is off the screen with it while the interface is hidden, and goes on when it returns. */
class MinimapPingInCinematicTest {
	private static final long END = 10000;

	private final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
	private final MeleeUIMinimapPanel panel = new MeleeUIMinimapPanel(this.ui);
	private final Scene pings = scene();

	MinimapPingInCinematicTest() throws ReflectiveOperationException {
		TestObjects.set(this.ui, "uiScene", scene());
		TestObjects.set(this.ui, "uiViewport", new HudViewport(1600, 1200, new OrthographicCamera()));
		TestObjects.set(this.ui, "meleeUIMinimap", new MeleeUIMinimap(new Rectangle(10, 10, 280, 280),
				new Rectangle(0, 0, 1000, 1000), null, new Texture[0], null));
		TestObjects.set(this.panel, "pingScene", this.pings);
		final Class<?> type = Class.forName(MeleeUIMinimapPanel.class.getName() + "$MinimapPing");
		final Object ping = TestObjects.allocate(type);
		final SpriteFrame frame = new SpriteFrame("Ping", null, null, new HudViewport(1600, 1200,
				new OrthographicCamera()));
		final MdxComplexInstance model = TestObjects.allocate(MdxComplexInstance.class);
		TestObjects.set(model, "localLocation", new Vector3());
		TestObjects.set(model, "localScale", new Vector3());
		TestObjects.set(frame, "instance", model);
		TestObjects.set(ping, "frame", frame);
		TestObjects.set(ping, "expireMillis", END);
		@SuppressWarnings("unchecked")
		final List<Object> running = (List<Object>) TestObjects.get(this.panel, "minimapPings");
		running.add(ping);
	}

	private static Scene scene() {
		final Scene scene = TestObjects.allocate(SimpleScene.class);
		TestObjects.set(scene, "camera", new Camera());
		scene.clip = new Rectangle();
		scene.show = true;
		return scene;
	}

	@Test
	void aPingIsHiddenWithTheMinimapAndShowsAgainWhileItRuns() {
		this.panel.updateMinimapPings(1);
		assertTrue(this.pings.show);
		this.ui.meleeUIMinimap.setVisible(false);
		this.panel.updateMinimapPings(2);
		assertFalse(this.pings.show, "over the letterbox");
		assertEquals(1, ((List<?>) TestObjects.get(this.panel, "minimapPings")).size());
		this.ui.meleeUIMinimap.setVisible(true);
		this.panel.updateMinimapPings(3);
		assertTrue(this.pings.show);
	}
}
