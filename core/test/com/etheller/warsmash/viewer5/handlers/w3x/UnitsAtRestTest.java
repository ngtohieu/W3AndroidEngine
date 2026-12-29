package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxComplexInstance;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderShadowType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget.UnitAnimationListenerImpl;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** What is left out of the updates of units nobody sees does not show when they come into view. */
class UnitsAtRestTest extends WorldFrameRig {
	private static final int COUNT = 120;
	private static final int FRAMES_A_STEP = 3;
	private static final int SHOWN = UnitFrameState.VISIBLE_TO_LOCAL | UnitFrameState.TEAM_GLOW;

	private final Random random = new Random(11);
	private final List<RenderUnit> shown = new ArrayList<>();
	/** The same units, updated in every frame whatever they do. */
	private final List<RenderUnit> alwaysUpdated = new ArrayList<>();
	private final UnitFrameState game = new UnitFrameState();
	private final boolean[] walks = new boolean[COUNT];
	private SimFrame before = new SimFrame();
	private SimFrame after = new SimFrame();
	private boolean late;
	private int frames;

	private final class Clock implements PresentationClock {
		@Override
		public void advance(final long realNanos) {
		}

		@Override
		public long presentationMillis() {
			return (long) presentationMillisExact();
		}

		@Override
		public SimFrame frameBefore() {
			return UnitsAtRestTest.this.before;
		}

		@Override
		public SimFrame frameAfter() {
			return UnitsAtRestTest.this.late ? null : UnitsAtRestTest.this.after;
		}

		@Override
		public float interpolation() {
			return (UnitsAtRestTest.this.frames % FRAMES_A_STEP) / (float) FRAMES_A_STEP;
		}

		@Override
		public State state() {
			return State.NORMAL;
		}

		@Override
		public SimFrame framePrevious() {
			return null;
		}

		@Override
		public long extrapolatedMillis() {
			return UnitsAtRestTest.this.late ? (long) (interpolation() * 50) : 0;
		}

		@Override
		public float presentationMillisExact() {
			return UnitsAtRestTest.this.before.gameTimeMillis + (interpolation() * 50);
		}

		@Override
		public long retainFromSequence() {
			return 0;
		}

		@Override
		public long leadMillis() {
			return 50;
		}

		@Override
		public void setTimeScale(final float scale) {
		}

		@Override
		public void setPaused(final boolean paused) {
		}

		@Override
		public void reset(final long gameTimeMillis) {
		}
	}

	@BeforeEach
	void unitsOfFrames() {
		final RenderUnitType type = this.map.units.get(0).getTypeData();
		for (final RenderUnit unit : this.map.units) {
			unit.instance.detach();
		}
		this.map.projectiles.clear();
		this.map.units.clear();
		this.map.widgets.clear();
		this.map.setPresentation(new Clock());
		for (int i = 0; i < COUNT; i++) {
			final int row = this.game.addRow();
			this.game.handle[row] = 100 + i;
			this.game.flags[row] = SHOWN;
			this.game.x[row] = this.random.nextInt(8000) - 4000;
			this.game.y[row] = this.random.nextInt(8000) - 4000;
			this.game.speed[row] = 270;
			this.shown.add(unit(type, row));
			this.alwaysUpdated.add(unit(type, row));
		}
		step();
		step();
	}

	private RenderUnit unit(final RenderUnitType type, final int row) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "handleId", this.game.handle[row]);
		final float x = this.game.x[row];
		final float y = this.game.y[row];
		final RenderUnit peer = new RenderUnit(this.map, x, y, 0, 0, 0, false, 0, unit, type, null, 100, 200, 270, 1);
		peer.shadow = this.map.terrain.addUnitShadowSplat("shadow.blp", x - 50, y - 50, x + 50, y + 50, 3,
				new float[] { 1, 1, 1, 0.5f }, false);
		this.map.widgets.add(peer);
		this.map.units.add(peer);
		return peer;
	}

	private void step() {
		final SimFrame free = this.before;
		this.before = this.after;
		this.after = free;
		free.units.copyFrom(this.game);
		free.sequence = this.before.sequence + 1;
		free.gameTimeMillis = this.before.gameTimeMillis + 50;
	}

	private void look(final float x, final float y) {
		this.map.worldScene.camera.ortho(x - 400, x + 400, y - 300, y + 300, -3000, 3000);
	}

	private void draw() {
		if ((++this.frames % FRAMES_A_STEP) == 0) {
			step();
		}
		this.map.update();
		this.map.render();
	}

	private static UnitAnimationListenerImpl animations(final RenderUnit unit) {
		return (UnitAnimationListenerImpl) TestObjects.get(unit, "unitAnimationListenerImpl");
	}

	private boolean isInView(final RenderUnit unit) {
		return unit.instance.cullFrame == this.map.frame;
	}

	private void changeSomething() {
		final int row = this.random.nextInt(COUNT);
		switch (this.random.nextInt(12)) {
		case 0:
			this.game.x[row] = this.random.nextInt(8000) - 4000;
			this.game.y[row] = this.random.nextInt(8000) - 4000;
			break;
		case 1:
			this.game.facing[row] = this.random.nextInt(360);
			break;
		case 2:
			this.game.flags[row] ^= UnitFrameState.VISIBLE_TO_LOCAL;
			break;
		case 3:
			this.game.flags[row] ^= UnitFrameState.HIDDEN;
			break;
		case 4:
			this.game.flags[row] ^= UnitFrameState.TEAM_GLOW;
			break;
		case 5:
			this.game.invisLevels[row] ^= 1;
			break;
		case 6:
			this.game.flags[row] ^= UnitFrameState.DEAD;
			break;
		case 7:
			final int sequence = this.random.nextInt(4);
			animations(this.shown.get(row)).playAnimation(true, sequence, 1, true);
			animations(this.alwaysUpdated.get(row)).playAnimation(true, sequence, 1, true);
			break;
		case 8:
			final int color = this.random.nextInt(12);
			this.shown.get(row).setPlayerColor(color);
			this.alwaysUpdated.get(row).setPlayerColor(color);
			break;
		case 9:
			final int facing = this.random.nextInt(360);
			this.shown.get(row).setFacing(facing);
			this.alwaysUpdated.get(row).setFacing(facing);
			break;
		default:
			this.walks[row] = !this.walks[row];
			break;
		}
	}

	private void walk() {
		for (int row = 0; row < COUNT; row++) {
			if (this.walks[row]) {
				this.game.x[row] = Math.max(-4000, Math.min(4000, this.game.x[row] + 13));
				this.game.y[row] = Math.max(-4000, Math.min(4000, this.game.y[row] - 7));
				this.game.facing[row] = 331;
			}
		}
	}

	private static void assertSame(final RenderUnit expected, final RenderUnit unit, final boolean inView) {
		assertArrayEquals(new float[] { expected.location[0], expected.location[1] },
				new float[] { unit.location[0], unit.location[1] });
		assertEquals(expected.getFacing(), unit.getFacing());
		assertEquals(expected.getPresentedX(), unit.getPresentedX());
		assertEquals(expected.getPresentedY(), unit.getPresentedY());
		assertEquals(expected.getPresentedFacing(), unit.getPresentedFacing());
		assertEquals(expected.isShownToLocalPlayer(), unit.isShownToLocalPlayer());
		assertEquals(expected.getShownTeamColor(), unit.getShownTeamColor());
		final MdxComplexInstance as = expected.instance;
		final MdxComplexInstance is = unit.instance;
		assertEquals(as.hidden(), is.hidden());
		assertEquals(as.sequence, is.sequence);
		assertEquals(as.frame, is.frame);
		assertEquals(as.sequenceEnded, is.sequenceEnded);
		assertArrayEquals(as.vertexColor, is.vertexColor);
		assertEquals(as.localLocation.x, is.localLocation.x);
		assertEquals(as.localLocation.y, is.localLocation.y);
		assertEquals(as.localRotation, is.localRotation);
		if (inView) {
			assertEquals(as.localLocation, is.localLocation);
			assertEquals(as.teamGlowHidden, is.teamGlowHidden);
			assertEquals(as.groundShadow, is.groundShadow);
		}
	}

	private static void assertShadowUnder(final RenderUnit unit) {
		if ((unit.shadow != null) && !unit.instance.hidden()) {
			assertEquals(unit.location[0], (unit.shadow.locs[0] + unit.shadow.locs[2]) / 2, 0.05f);
			assertEquals(unit.location[1], (unit.shadow.locs[1] + unit.shadow.locs[3]) / 2, 0.05f);
		}
	}

	@Test
	void unitsLookTheSameAsThoseThatAreUpdatedInEveryFrame() {
		int seen = 0;
		int left = 0;
		float x = 0;
		float y = 0;
		for (int i = 0; i < 6000; i++) {
			if (this.random.nextInt(25) == 0) {
				x = this.random.nextInt(8000) - 4000;
				y = this.random.nextInt(8000) - 4000;
			}
			else {
				x += 5;
			}
			look(x, y);
			this.late = this.random.nextInt(40) == 0;
			if (this.random.nextInt(3) == 0) {
				changeSomething();
			}
			if ((i % FRAMES_A_STEP) == 0) {
				walk();
			}
			for (int row = 0; row < COUNT; row++) {
				left += (boolean) TestObjects.get(this.shown.get(row), "atRest") ? 1 : 0;
				TestObjects.set(this.alwaysUpdated.get(row), "atRest", false);
			}
			draw();
			for (int row = 0; row < COUNT; row++) {
				final RenderUnit unit = this.shown.get(row);
				final boolean inView = isInView(unit);
				assertSame(this.alwaysUpdated.get(row), unit, inView);
				if (inView) {
					seen++;
					assertShadowUnder(unit);
				}
			}
		}
		assertTrue(seen > 2000, "seen " + seen);
		assertTrue(left > 200000, "at rest " + left);
	}

	@Test
	void aUnitThatStandsOutOfViewIsLeftAloneUntilItIsSeen() {
		look(6000, 6000);
		for (int i = 0; i < 40; i++) {
			draw();
		}
		while (((this.map.frame + 100) & 15) != 1) {
			draw();
		}
		final RenderUnit unit = this.shown.get(0);
		unit.instance.teamGlowHidden = true;
		draw();
		assertTrue(unit.instance.teamGlowHidden);
		look(unit.location[0], unit.location[1]);
		draw();
		assertTrue(isInView(unit));
		assertFalse(unit.instance.teamGlowHidden);
	}

	@Test
	void theShadowOfAWalkingUnitFollowsNowAndThenUntilItIsSeen() {
		look(6000, 6000);
		final RenderUnit unit = this.shown.get(0);
		this.walks[0] = true;
		int moves = 0;
		float shadowX = unit.shadow.locs[0];
		for (int i = 0; i < 160; i++) {
			if ((i % FRAMES_A_STEP) == 0) {
				walk();
			}
			draw();
			moves += shadowX != unit.shadow.locs[0] ? 1 : 0;
			shadowX = unit.shadow.locs[0];
			assertEquals(unit.location[0], (unit.shadow.locs[0] + unit.shadow.locs[2]) / 2, 256);
		}
		assertTrue((moves > 0) && (moves <= 12), "moves " + moves);
		draw();
		look(unit.location[0], unit.location[1]);
		draw();
		assertTrue(isInView(unit));
		assertShadowUnder(unit);
	}

	/** Few frames a second: none comes between the step the hero is dead and hidden in and the one it is back in. */
	@Test
	void theShadowOfARevivedHeroLiesUnderIt() {
		final RenderUnit hero = this.shown.get(0);
		TestObjects.set(hero.getTypeData(), "renderShadowType",
				new RenderShadowType("shadow.blp", 50, 50, 100, 100));
		this.game.flags[0] = UnitFrameState.DEAD | UnitFrameState.HIDDEN;
		this.game.x[0] = -1000;
		this.game.y[0] = 500;
		step();
		step();
		draw();
		draw();
		assertTrue(hero.instance.hidden());
		this.game.flags[0] = SHOWN;
		this.game.x[0] = 1000;
		step();
		step();
		this.map.unitToRenderPeer.put(hero.getSimulationUnit(), hero);
		new War3MapRenderController(this.map).heroRevived(hero.getSimulationUnit(), false, 0, 1000, 500);
		look(1000, 500);
		this.frames = 0;
		draw();
		assertEquals(1000, hero.location[0]);
		assertNotNull(hero.shadow);
		assertShadowUnder(hero);
	}

	@Test
	void aHeroRevivedInTheFogDoesNotShowItsShadow() {
		final RenderUnit hero = this.shown.get(0);
		TestObjects.set(hero.getTypeData(), "renderShadowType",
				new RenderShadowType("shadow.blp", 50, 50, 100, 100));
		this.game.flags[0] = 0;
		step();
		step();
		draw();
		this.map.unitToRenderPeer.put(hero.getSimulationUnit(), hero);
		new War3MapRenderController(this.map).heroRevived(hero.getSimulationUnit(), false, 0, 0, 0);
		draw();
		assertTrue(hero.instance.hidden());
		assertTrue((boolean) TestObjects.get(hero.shadow, "hidden"));
		this.game.flags[0] = SHOWN;
		step();
		step();
		draw();
		assertFalse((boolean) TestObjects.get(hero.shadow, "hidden"));
		assertShadowUnder(hero);
	}
}
