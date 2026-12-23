package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/**
 * What the interface asks of a unit it shows is answered from the frame on screen when the game runs its simulation on
 * a thread, and from the unit itself otherwise; the same answer in both, and none for a unit the frame does not have.
 */
class UnitFrameViewTest {
	private static final int LOCAL = 2;

	private static War3MapViewer viewer(final SimFrame frame) {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "localPlayerIndex", LOCAL);
		if (frame != null) {
			final PresentationClock clock = (PresentationClock) Proxy.newProxyInstance(
					PresentationClock.class.getClassLoader(), new Class<?>[] { PresentationClock.class },
					(proxy, method, args) -> {
						if (method.getName().equals("frameBefore")) {
							return frame;
						}
						throw new UnsupportedOperationException(method.getName());
					});
			TestObjects.set(viewer, "presentation", clock);
		}
		return viewer;
	}

	private static Class<?> statsType() {
		try {
			return CUnit.class.getDeclaredField("stats").getType();
		}
		catch (final NoSuchFieldException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Class<?> productionType() {
		try {
			return CUnit.class.getDeclaredField("production").getType();
		}
		catch (final NoSuchFieldException e) {
			throw new IllegalStateException(e);
		}
	}

	private static RenderUnit renderUnit(final int handle, final int owner, final float life, final float maxLife) {
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "handleId", handle);
		TestObjects.set(unit, "playerIndex", owner);
		TestObjects.set(unit, "life", life);
		final Object stats = TestObjects.allocate(statsType());
		TestObjects.set(stats, "maximumLife", (int) maxLife);
		TestObjects.set(unit, "stats", stats);
		final RenderUnit render = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(render, "simulationUnit", unit);
		TestObjects.set(render, "handleId", handle);
		return render;
	}

	private static SimFrame frameWith(final int handle, final int owner, final int flags, final int targetClass,
			final float hp) {
		final SimFrame frame = TestObjects.allocate(SimFrame.class);
		TestObjects.set(frame, "units", new UnitFrameState());
		final UnitFrameState units = frame.units;
		final int row = units.addRow();
		units.handle[row] = handle;
		units.owner[row] = owner;
		units.flags[row] = flags;
		units.targetClass[row] = (byte) targetClass;
		units.hpFraction[row] = hp;
		units.manaFraction[row] = 0.25f;
		units.heroLevel[row] = 7;
		return frame;
	}

	@Test
	void aUnitTheFrameDoesNotHaveHasNothingToRead() {
		final UnitFrameView view = new UnitFrameView(viewer(frameWith(10, 0, 0, 0, 1f)));
		assertFalse(view.unit(renderUnit(99, 0, 10, 10)));
		assertTrue(view.unit(renderUnit(10, 0, 10, 10)));
	}

	@Test
	void theFrameAnswersFromItsFlagsAndFractions() {
		final int flags = UnitFrameState.DEAD | UnitFrameState.BUILDING | UnitFrameState.CONSTRUCTING
				| UnitFrameState.HERO_BAR | UnitFrameState.HAS_MANA | UnitFrameState.SELECTABLE
				| UnitFrameState.VISIBLE_TO_LOCAL | UnitFrameState.UNTARGETABLE_BY_LOCAL
				| UnitFrameState.CONTROL_SHARED | UnitFrameState.TEAM_ALLIED;
		final UnitFrameView view = new UnitFrameView(
				viewer(frameWith(10, 5, flags, UnitFrameState.TARGET_ALLY | UnitFrameState.TARGET_INVULNERABLE, 0.5f)));
		assertTrue(view.unit(renderUnit(10, 5, 1, 1)));
		assertTrue(view.isDead());
		assertTrue(view.isBuilding());
		assertTrue(view.isConstructingOrUpgrading());
		assertTrue(view.isHeroForBar());
		assertTrue(view.hasMana());
		assertTrue(view.isSelectableByLocal());
		assertTrue(view.isUntargetableByLocal());
		assertTrue(view.isControlledByLocal());
		assertTrue(view.isTeamAllied());
		assertFalse(view.isTeamControlShared());
		assertTrue(view.isAllyOfLocal());
		assertTrue(view.isInvulnerable());
		assertFalse(view.isHiddenFromLocal());
		assertEquals(5, view.ownerIndex());
		assertEquals(7, view.heroLevel());
		assertEquals(0.5f, view.lifeRatio());
		assertEquals(0.25f, view.manaRatio());
	}

	@Test
	void aUnitOutOfSightIsHiddenAndOneOfAnotherOwnerIsNotControlledWithoutSharing() {
		final UnitFrameView view = new UnitFrameView(viewer(frameWith(10, 5, 0, 0, 1f)));
		assertTrue(view.unit(renderUnit(10, 5, 1, 1)));
		assertTrue(view.isHiddenFromLocal());
		assertFalse(view.isControlledByLocal());
		assertFalse(view.isSelectableByLocal());
		assertTrue(new UnitFrameView(viewer(frameWith(11, LOCAL, 0, 0, 1f))).unit(renderUnit(11, LOCAL, 1, 1)));
		final UnitFrameView own = new UnitFrameView(viewer(frameWith(11, LOCAL, 0, 0, 1f)));
		own.unit(renderUnit(11, LOCAL, 1, 1));
		assertTrue(own.isControlledByLocal());
	}

	@Test
	void withoutAFrameTheUnitItselfIsAskedAndAlwaysThere() {
		final UnitFrameView view = new UnitFrameView(viewer(null));
		assertFalse(view.isFrameMode());
		final RenderUnit alive = renderUnit(10, 3, 50, 100);
		assertTrue(view.unit(alive));
		assertFalse(view.isDead());
		assertEquals(3, view.ownerIndex());
		assertEquals(0.5f, view.lifeRatio());
		final RenderUnit dead = renderUnit(11, 3, 0, 100);
		assertTrue(view.unit(dead));
		assertTrue(view.isDead());
	}

	/** Such a building answers its selection with the sound of building. */
	@Test
	void anUpgradingBuildingIsUnderConstructionInBoth() {
		final RenderUnit unit = renderUnit(10, 3, 100, 100);
		final Object upgrading = TestObjects.allocate(productionType());
		TestObjects.set(upgrading, "constructing", true);
		TestObjects.set(upgrading, "upgradeIdType", War3ID.fromString("hkee"));
		TestObjects.set(unit.getSimulationUnit(), "production", upgrading);
		final UnitFrameView live = new UnitFrameView(viewer(null));
		final UnitFrameView framed = new UnitFrameView(viewer(frameWith(10, 3, UnitFrameState.CONSTRUCTING, 0, 1f)));
		assertTrue(live.unit(unit));
		assertTrue(framed.unit(unit));
		assertTrue(live.isConstructingOrUpgrading());
		assertTrue(framed.isConstructingOrUpgrading());
	}

	@Test
	void theFrameAndTheUnitAgreeOnWhatBothKnow() {
		final RenderUnit unit = renderUnit(10, 3, 25, 100);
		final UnitFrameView live = new UnitFrameView(viewer(null));
		final UnitFrameView framed = new UnitFrameView(viewer(frameWith(10, 3, 0, 0, 0.25f)));
		assertTrue(live.unit(unit));
		assertTrue(framed.unit(unit));
		assertEquals(live.isDead(), framed.isDead());
		assertEquals(live.ownerIndex(), framed.ownerIndex());
		assertEquals(live.lifeRatio(), framed.lifeRatio());
	}
}
