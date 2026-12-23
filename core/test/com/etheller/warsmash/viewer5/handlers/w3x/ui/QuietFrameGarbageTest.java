package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Array;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.IconTexture;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.PlayerPanelWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** What the interface does again in every frame asks for no memory as long as nothing it shows changes. */
class QuietFrameGarbageTest {
	private static final int GROUPS = 10;

	/** The bytes a run asks for once everything made on first use is there; run cold, as a phone runs most of it. */
	private static long garbage(final Runnable frame) {
		final com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) ManagementFactory
				.getThreadMXBean();
		final long thread = Thread.currentThread().getId();
		for (int i = 0; i < 5; i++) {
			frame.run();
		}
		final long before = threads.getThreadAllocatedBytes(thread);
		frame.run();
		return threads.getThreadAllocatedBytes(thread) - before;
	}

	private static List<RenderUnit> units(final int count) {
		final List<RenderUnit> units = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			final CUnit unit = TestObjects.allocate(CUnit.class);
			TestObjects.set(unit, "handleId", i + 1);
			final RenderUnit render = TestObjects.allocate(RenderUnit.class);
			TestObjects.set(render, "simulationUnit", unit);
			units.add(render);
		}
		return units;
	}

	@Test
	void drawingFramesWithinFrames() {
		final SimpleFrame root = new SimpleFrame("root", null);
		for (int i = 0; i < 100; i++) {
			final SimpleFrame panel = new SimpleFrame("panel" + i, root);
			panel.add(new SimpleFrame("inner" + i, panel));
			root.add(panel);
		}
		assertEquals(0, garbage(() -> root.render(null, null, null)));
	}

	@Test
	void askingForTheStateOfAnUnchangedSelection() {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(ui, "war3MapViewer", viewer);
		TestObjects.set(ui, "selectedUnits", units(12));
		TestObjects.set(ui, "subMenuOrderIdStack", new ArrayList<>());
		TestObjects.set(ui, "timerDialogs", new ArrayList<>());
		final List<List<RenderUnit>> groups = new ArrayList<>();
		for (int i = 0; i < GROUPS; i++) {
			groups.add(units(i + 1));
		}
		TestObjects.set(ui, "controlGroups", groups);
		TestObjects.set(ui, "groups", new MeleeUIControlGroups(ui));
		final UiFrameWriter writer = TestObjects.allocate(UiFrameWriter.class);
		TestObjects.set(writer, "panelWriter", TestObjects.allocate(PlayerPanelWriter.class));
		final UiFrameSource source = new UiFrameSource(writer);
		final UiFrameState state = new UiFrameState();
		TestObjects.set(source, "presentedCopy", state);
		TestObjects.set(source, "presentedAny", true);
		final MeleeUICommands commands = new MeleeUICommands(ui);
		TestObjects.set(commands, "frames", source);
		assertSame(state, commands.frameState(false));
		assertEquals(0, garbage(() -> commands.frameState(false)));

		final int version = (Integer) TestObjects.get(source, "inputVersion");
		ui.selectedUnits.remove(3);
		commands.frameState(false);
		assertEquals(version + 1, TestObjects.get(source, "inputVersion"));
		final long[] pushed = (long[]) TestObjects.get(commands, "pushedSelection");
		assertEquals(11, pushed.length);
		assertEquals(UiFrameWriter.unitKey(5, 0), pushed[3]);
	}

	@Test
	void theDarkIconOfAFallenHero() {
		final PanelIcons icons = new PanelIcons();
		TestObjects.set(icons, "disabledPrefix", "Disabled\\");
		final Texture texture = TestObjects.allocate(Texture.class);
		final IconTexture icon = TestObjects.allocate(IconTexture.class);
		TestObjects.set(icon, "texture", texture);
		TestObjects.set(icon, "loaded", true);
		@SuppressWarnings("unchecked")
		final java.util.Map<String, IconTexture> textures = (java.util.Map<String, IconTexture>) TestObjects.get(icons,
				"textures");
		textures.put("Disabled\\DISBTNHero.blp", icon);
		final GameUI root = TestObjects.allocate(GameUI.class);
		assertSame(texture, icons.getDisabled(root, "Icons\\BTNHero.blp"));
		assertEquals(0, garbage(() -> icons.getDisabled(root, "Icons\\BTNHero.blp")));
	}

	/** Every letter ten wide and lines twenty high; counts the letters the layouts ask for. */
	private static final class CountingFont extends BitmapFont.BitmapFontData {
		private int asked;

		CountingFont() {
			this.lineHeight = 20;
			this.capHeight = 20;
			this.down = -20;
		}

		@Override
		public BitmapFont.Glyph getGlyph(final char ch) {
			this.asked++;
			final BitmapFont.Glyph glyph = new BitmapFont.Glyph();
			glyph.id = ch;
			glyph.xadvance = 10;
			glyph.width = 10;
			glyph.height = 20;
			return glyph;
		}
	}

	private static final class NoBatch extends SpriteBatch {
		@Override
		public void setColor(final float r, final float g, final float b, final float a) {
		}

		@Override
		public void draw(final Texture texture, final float[] vertices, final int offset, final int count) {
		}
	}

	@Test
	void theNumbersOfTheControlGroupButtonsAreLaidOutOnce() {
		final ControlGroupBar bar = new ControlGroupBar(null, null, null, null, null, null, null, null);
		TestObjects.set(bar, "column", new float[] { 0, 0, 40, 400 });
		final CountingFont letters = new CountingFont();
		final BitmapFont font = new BitmapFont(letters, Array.with(new TextureRegion()), true);
		final NoBatch batch = TestObjects.allocate(NoBatch.class);
		final int[] sizes = { 0, 12, 3, 0, 0, 0, 0, 0, 0, 0 };
		final Texture[] icons = new Texture[GROUPS];
		final Runnable render = () -> TestObjects.call(bar, "renderColumn",
				new Class<?>[] { SpriteBatch.class, BitmapFont.class, int[].class, Texture[].class }, batch, font, sizes,
				icons);
		render.run();
		letters.asked = 0;
		render.run();
		assertEquals(0, letters.asked);
		sizes[1] = 11;
		render.run();
		// the number and its shadow
		assertEquals(4, letters.asked);
		assertEquals(Color.WHITE, font.getColor());
	}
}
