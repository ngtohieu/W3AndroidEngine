package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.CanvasProvider;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.save.OldSaveWorld;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.ArenaHudModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;

/** The mark of a finger that aims the arena's buttons comes from the frame shown and never waits for a step. */
class ArenaAimReadingTest {
	/** Hands out what the test put under the finger. */
	private static final class PickingViewer extends War3MapViewer {
		private RenderWidget under;

		private PickingViewer() throws Exception {
			super(null, null, null, null);
		}

		@Override
		public RenderWidget rayPickUnit(final float x, final float y) {
			return this.under;
		}

		@Override
		public void whileSimulationHeld(final Runnable action) {
			throw new AssertionError("the simulation is held");
		}
	}

	private CSimulation game;
	private CUnit hero;
	private MeleeUI ui;
	private PickingViewer viewer;
	private UiFrameSource frames;

	@BeforeEach
	void aHeroOnTheMap() throws IOException {
		final OldSaveWorld world = new OldSaveWorld();
		this.game = world.game;
		this.hero = this.game.createUnit(OldSaveWorld.HERO, 0, 1500, 1024, 90);
		world.step(5);
		this.viewer = TestObjects.allocate(PickingViewer.class);
		TestObjects.set(this.viewer, "simulation", this.game);
		TestObjects.set(this.viewer, "canvas", new CanvasProvider() {
			@Override
			public float getWidth() {
				return 800;
			}

			@Override
			public float getHeight() {
				return 600;
			}
		});
		this.ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(this.ui, "war3MapViewer", this.viewer);
		TestObjects.set(this.ui, "localPlayer", this.game.getPlayer(0));
		TestObjects.set(this.ui, "unitView", new UnitFrameView(this.viewer));
		final ArenaHudWriter writer = new ArenaHudWriter();
		writer.setHero(() -> this.hero, 0, 0);
		writer.setLocalPlayer(0);
		writer.setSchemeOn(true);
		TestObjects.set(this.ui, "arenaWriter", writer);
		this.frames = new UiFrameSource(null);
		final MeleeUICommands commands = TestObjects.allocate(MeleeUICommands.class);
		TestObjects.set(commands, "frames", this.frames);
		TestObjects.set(this.ui, "commands", commands);
		TestObjects.set(this.ui, "arenaHeroCheck", new ArenaHeroPick.Heroes<CUnit>() {
			@Override
			public boolean counts(final CUnit unit) {
				return true;
			}

			@Override
			public boolean dead(final CUnit unit) {
				return unit.isDead();
			}
		});
		frame();
	}

	/** The next frame of the game reaches the screen. */
	private void frame() {
		final UiFrameState state = new UiFrameState();
		((ArenaHudModel.Source) TestObjects.get(this.ui, "arenaWriter")).fill(this.game, state);
		this.frames.present(state);
	}

	private static RenderUnit peer(final CUnit unit) {
		final RenderUnit peer = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(peer, "simulationUnit", unit);
		return peer;
	}

	private static RenderDestructable peer(final CDestructable destructable) {
		final RenderDestructable peer = TestObjects.allocate(RenderDestructable.class);
		TestObjects.set(peer, "simulationDestructable", destructable);
		return peer;
	}

	private ArenaAttackButton.Aim attackAim(final ArenaAttackButton.Aim before) {
		return this.ui.arenaHudAimShown(100, 100, before);
	}

	@Test
	void anAllyLowOnLifeIsMarkedWithTheFrameThatTellsItMayBeDenied() {
		final CUnit ally = this.game.createUnit(OldSaveWorld.SOLDIER, 0, 1700, 1024, 0);
		this.viewer.under = peer(ally);
		assertEquals(ArenaAttackButton.Aim.GROUND, attackAim(null));
		assertFalse(this.ui.isArenaAimAwaited());
		ally.setLife(this.game, 10);
		assertEquals(ArenaAttackButton.Aim.GROUND, attackAim(ArenaAttackButton.Aim.GROUND));
		assertTrue(this.ui.isArenaAimAwaited());
		frame();
		assertEquals(ArenaAttackButton.Aim.DENY, attackAim(ArenaAttackButton.Aim.GROUND));
		assertFalse(this.ui.isArenaAimAwaited());
		assertEquals(this.ui.arenaHudAimAt(100, 100), ArenaAttackButton.Aim.DENY);
		this.hero.setLife(this.game, 10);
		this.viewer.under = peer(this.hero);
		attackAim(ArenaAttackButton.Aim.GROUND);
		frame();
		assertEquals(ArenaAttackButton.Aim.GROUND, attackAim(ArenaAttackButton.Aim.DENY));
	}

	@Test
	void aDestructableIsMarkedAsTheOrderWouldTakeIt() throws Exception {
		final java.lang.reflect.Method plant = OldSaveWorld.class.getDeclaredMethod("plant", float.class, float.class);
		plant.setAccessible(true);
		final OldSaveWorld world = new OldSaveWorld();
		TestObjects.set(world, "game", this.game);
		final CDestructable tree = (CDestructable) plant.invoke(world, 1700f, 1024f);
		this.viewer.under = peer(tree);
		assertEquals(ArenaAttackButton.Aim.ENEMY, attackAim(ArenaAttackButton.Aim.ENEMY));
		assertTrue(this.ui.isArenaAimAwaited());
		frame();
		assertEquals(this.ui.arenaHudAimAt(100, 100), attackAim(ArenaAttackButton.Aim.ENEMY));
		assertEquals(ArenaAttackButton.Aim.GROUND, this.ui.arenaMinionAimShown(100, 100, null));

		tree.getDestType().getTargetedAs().clear();
		tree.getDestType().getTargetedAs()
				.add(com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType.STRUCTURE);
		frame();
		assertEquals(ArenaAttackButton.Aim.ENEMY, attackAim(null));
		assertEquals(ArenaAttackButton.Aim.ENEMY, this.ui.arenaHudAimAt(100, 100));
		assertEquals(ArenaAttackButton.Aim.ENEMY, this.ui.arenaMinionAimShown(100, 100, null));
		assertEquals(ArenaAttackButton.Aim.ENEMY, this.ui.arenaMinionAimAt(100, 100));

		tree.setLife(this.game, 0);
		frame();
		assertEquals(ArenaAttackButton.Aim.GROUND, attackAim(null));
		assertEquals(ArenaAttackButton.Aim.GROUND, this.ui.arenaMinionAimShown(100, 100, null));
		this.hero.kill(this.game);
		frame();
		assertNull(attackAim(null));
	}

	@Test
	void theFramesTellNothingOnceNoFingerAims() {
		final CUnit ally = this.game.createUnit(OldSaveWorld.SOLDIER, 0, 1700, 1024, 0);
		ally.setLife(this.game, 10);
		this.viewer.under = peer(ally);
		attackAim(null);
		frame();
		assertEquals(ally.getHandleId(), this.frames.current().arena.aimTarget);
		this.ui.arenaAimEnded();
		frame();
		assertEquals(0, this.frames.current().arena.aimTarget);
	}
}
