package com.etheller.warsmash.parsers.fdf.frames;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.mdx.Sequence;
import com.etheller.warsmash.viewer5.handlers.mdx.SequenceLoopMode;
import com.hiveworkshop.rms.parsers.mdlx.MdlxSequence;

/** What the bars of the interface show at the ends of their range and close to them. */
class StatusBarValuesTest {
	private static final float WIDTH = 100;
	private static final float INSET = 3;
	private static final float ROOM = WIDTH - (2 * INSET);
	private static final int LENGTH = 1000;

	private static final class Region extends TextureRegion {
		@Override
		public void setRegion(final float u, final float v, final float u2, final float v2) {
		}
	}

	/** Keeps the widths the fill is drawn with. */
	private static final class FillBatch extends SpriteBatch {
		private List<Float> widths;

		@Override
		public void draw(final TextureRegion region, final float x, final float y, final float width,
				final float height) {
			this.widths.add(width);
		}
	}

	private SimpleStatusBarFrame bar;
	private FillBatch batch;

	@BeforeEach
	void makeBar() {
		final SimpleFrame root = new SimpleFrame("root", null);
		root.getRenderBounds().set(0, 0, WIDTH, 20);
		this.bar = new SimpleStatusBarFrame("bar", root, false, true, INSET);
		this.bar.getBarFrame().setTexture(TestObjects.allocate(Region.class));
		this.bar.setWidth(WIDTH);
		this.bar.setHeight(20);
		this.batch = TestObjects.allocate(FillBatch.class);
		this.batch.widths = new ArrayList<>();
	}

	private List<Float> drawn() {
		this.batch.widths.clear();
		this.bar.render(this.batch, null, null);
		return this.batch.widths;
	}

	/** The fill as it is drawn right after the value was set, and after the bar was placed again. */
	private void assertFill(final float value, final Float width) {
		final List<Float> expected = width == null ? List.of() : List.of(width);
		this.bar.setValue(value);
		assertEquals(expected, drawn(), "at " + value);
		this.bar.positionBounds(null, null);
		assertEquals(expected, drawn(), "placed again at " + value);
	}

	@Test
	void anEmptyBarDrawsNoFill() {
		this.bar.positionBounds(null, null);
		assertFill(1, ROOM);
		assertFill(0, null);
		assertFill(0.5f, ROOM * 0.5f);
		assertFill(-1, null);
		assertFill(Float.NaN, null);
		assertFill(2, ROOM);
	}

	@Test
	void theLeastValueDrawsTheLeastFill() {
		this.bar.positionBounds(null, null);
		assertFill(0.0001f, ROOM * 0.0001f);
		assertFill(Float.MIN_NORMAL, ROOM * Float.MIN_NORMAL);
		assertFill(0.9999f, ROOM * 0.9999f);
	}

	private MdxComplexInstance instance;

	private StatusBarSpriteFrame modelBar(final int flags) {
		final MdlxSequence stand = new MdlxSequence();
		stand.name = "Stand";
		stand.interval = new long[] { 500, 500 + LENGTH };
		stand.flags = flags;
		final List<Sequence> sequences = new ArrayList<>();
		sequences.add(new Sequence(stand));
		this.instance = TestObjects.allocate(MdxComplexInstance.class);
		this.instance.lights = new ArrayList<>();
		this.instance.attachments = new ArrayList<>();
		this.instance.particleEmitters = new ArrayList<>();
		this.instance.particleEmitters2 = new ArrayList<>();
		this.instance.ribbonEmitters = new ArrayList<>();
		this.instance.eventObjectEmitters = new ArrayList<>();
		this.instance.rendered = true;
		this.instance.sequence = -1;
		this.instance.sequenceLoopMode = SequenceLoopMode.MODEL_LOOP;
		final MdxModel model = TestObjects.allocate(MdxModel.class);
		model.sequences = sequences;
		TestObjects.set(model, "ok", true);
		this.instance.model = model;
		final StatusBarSpriteFrame frame = new StatusBarSpriteFrame("model bar", null, null, null);
		TestObjects.set(frame, "instance", this.instance);
		return frame;
	}

	private float shown(final StatusBarSpriteFrame frame, final float value) {
		frame.setValue(value);
		for (int i = 0; i < 3; i++) {
			this.instance.advanceClock(0.05f);
		}
		return (this.instance.frame - 500) / (float) LENGTH;
	}

	@Test
	void aModelBarStandsAtItsValue() {
		for (final int flags : new int[] { 0, 1 }) {
			final StatusBarSpriteFrame frame = modelBar(flags);
			assertEquals(0, shown(frame, 0), 0.002f);
			assertEquals(0.001f, shown(frame, 0.001f), 0.002f);
			assertEquals(0.5f, shown(frame, 0.5f), 0.002f);
			assertEquals(1, shown(frame, 1), 0.002f, "full, flags " + flags);
			assertEquals(0.25f, shown(frame, 0.25f), 0.002f);
		}
	}

	@Test
	void aModelBarWithoutARangeIsEmptyAndGoesOnWorking() {
		final StatusBarSpriteFrame frame = modelBar(0);
		shown(frame, 0.5f);
		assertEquals(0, shown(frame, 0f / 0f), 0.002f);
		assertEquals(0, frame.getValue());
		assertEquals(0.5f, shown(frame, 0.5f), 0.002f);
		assertFalse(Float.isNaN((Float) TestObjects.get(this.instance, "blendTimeRemaining")));
		assertTrue(this.instance.sequence == 0);
	}
}
