package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSound;
import com.etheller.warsmash.viewer5.handlers.w3x.UnitSoundset;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.save.PickupWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/** The keys and buttons of the control groups, with the hero in one of them. */
class ArenaGroupPressTest {
	private static final int DOUBLE_PRESS_MILLIS = 400;

	@TempDir
	Path saves;

	private final class Groups implements AutoCloseable {
		private final PickupWorld world = new PickupWorld();
		private final GameFingers fingers;
		private final MeleeUI ui;
		private final RenderUnit hero;
		private final RenderUnit soldier;

		Groups(final TouchLayout layout) throws IOException {
			final HudStage hud = new HudStage(2400, 1080, 100, HudStage.Data.values()[0],
					layout == TouchLayout.HERO_ARENA, 3, WindowFrames.all(0.4f));
			this.fingers = new GameFingers(new GameWindows(hud, 24, ArenaGroupPressTest.this.saves), layout);
			this.ui = this.fingers.ui;
			final InterfaceStage.Viewer viewer = (InterfaceStage.Viewer) hud.stage.viewer;
			viewer.simulation = this.world.game();
			TestObjects.set(viewer, "unitToRenderPeer", new HashMap<>());
			viewer.worldScene = TestObjects.allocate(com.etheller.warsmash.viewer5.WorldScene.class);
			this.hero = shown(this.world.unit("Xh01", 0, 1000, 1000));
			this.soldier = shown(this.world.unit("Xf01", 0, 1400, 1000));
			TestObjects.set(this.ui, "localPlayer", this.world.game().getPlayer(0));
			TestObjects.set(this.ui, "arenaHeroCheck", new ArenaHeroPick.Heroes<CUnit>() {
				@Override
				public boolean counts(final CUnit hero) {
					return true;
				}

				@Override
				public boolean dead(final CUnit hero) {
					return hero.isDead();
				}
			});
			TestObjects.set(this.ui, "unitView", new UnitFrameView(viewer));
			final CPlayerUnitOrderListener watched = new ArenaOrderWatch(this.world.orders(),
					handle -> TestObjects.call(this.ui, "arenaUnitActed", new Class<?>[] { int.class }, handle),
					new ArenaOrderWatch.Orders() {
						@Override
						public void targetOrder(final int unitHandleId, final int abilityHandleId, final int orderId,
								final int targetHandleId) {
						}

						@Override
						public void otherOrder(final int unitHandleId, final int abilityHandleId, final int orderId) {
						}
					}, () -> {
					});
			TestObjects.set(this.ui, "unitOrderListener", watched);
			TestObjects.set(this.ui, "controlGroups", new ArrayList<>(Arrays.asList(
					new ArrayList<>(List.of(this.hero, this.soldier)), new ArrayList<>(List.of(this.soldier)))));
			// The panels show an empty frame: what they draw is not looked at here.
			final UiFrameSource panels = new UiFrameSource(new UiFrameWriter(null, null, null, null, 0));
			panels.present(new UiFrameState());
			TestObjects.set(this.ui.commands, "frames", panels);
			TestObjects.set(this.ui, "selectedUnitFrames", new MultiSelectionIcon[0]);
			this.ui.selectedUnits = new ArrayList<>();
			this.ui.selectedUnit = null;
			this.ui.arenaFollow = false;
		}

		private RenderUnit shown(final CUnit unit) {
			final RenderUnit shown = TestObjects.allocate(RenderUnit.class);
			TestObjects.set(shown, "simulationUnit", unit);
			TestObjects.set(shown, "location", new float[] { unit.getX(), unit.getY(), 0 });
			shown.soundset = TestObjects.allocate(UnitSoundset.class);
			TestObjects.set(shown.soundset, "what", new UnitSound(null, 0, 0, 0, 0, 0, 0, false));
			TestObjects.set(shown.soundset, "pissed", new UnitSound(null, 0, 0, 0, 0, 0, 0, false));
			shown.lastUnitResponseEndTimeMillis = Long.MAX_VALUE;
			return shown;
		}

		/** Where the camera is after the press, null while nothing moved it or bade it follow the hero. */
		Vector3 press(final int group) {
			this.ui.cameraManager.target.setZero();
			assertTrue(this.ui.groups.selectControlGroup(group));
			final Vector3 at = this.ui.cameraManager.target;
			return at.isZero() && !this.ui.arenaFollow ? null : at.cpy();
		}

		/** As if this long had gone by since the last press. */
		void later(final int millis) {
			TestObjects.set(this.ui.groups, "lastControlGroupPressMillis",
					(long) TestObjects.get(this.ui.groups, "lastControlGroupPressMillis") - millis);
		}

		@Override
		public void close() {
			this.fingers.close();
		}
	}

	@Test
	void theFirstPressOnlySelectsAndTheSecondBringsTheCameraToTheHero() throws IOException {
		try (Groups groups = new Groups(TouchLayout.HERO_ARENA)) {
			assertEquals(null, groups.press(0));
			assertTrue(groups.ui.selectedUnits.contains(groups.hero));
			assertEquals(new Vector3(1000, 1000, 0), groups.press(0), "the hero, not the middle of the group");
			assertTrue(groups.ui.arenaFollow);
		}
	}

	@Test
	void aLatePressOrOneOfAnotherGroupIsAFirstPress() throws IOException {
		try (Groups groups = new Groups(TouchLayout.HERO_ARENA)) {
			assertEquals(null, groups.press(0));
			groups.later(DOUBLE_PRESS_MILLIS);
			assertEquals(null, groups.press(0));
			assertEquals(null, groups.press(1));
			assertEquals(null, groups.press(0));
		}
	}

	@Test
	void theOtherLayoutsCenterOnTheWholeGroup() throws IOException {
		try (Groups groups = new Groups(TouchLayout.SMART)) {
			assertEquals(null, groups.press(0));
			assertEquals(new Vector3(1200, 1000, 0), groups.press(0));
			assertFalse(groups.ui.arenaFollow);
		}
	}
}
