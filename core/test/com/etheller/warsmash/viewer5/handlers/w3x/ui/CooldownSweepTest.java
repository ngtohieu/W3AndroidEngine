package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;

import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextureFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandButtonModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.CommandCardModel;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UnitDetailsModel;

/** The cooldown on a button of the card and of the inventory, while the game stands, runs fast or falls behind. */
class CooldownSweepTest {
	/** What the sprite would show: it runs with the viewer's animations, which stand in a pause. */
	private static final class Sweep extends SpriteFrame {
		private float speed;
		private float ratio;
		private int placed;
		private Color color;

		private Sweep() {
			super("sweep", null, null, null);
		}

		@Override
		public void setVertexColor(final Color color) {
			this.color = color;
		}

		@Override
		public void setAnimationSpeed(final float speedRatio) {
			this.speed = speedRatio;
		}

		@Override
		public void setFrameByRatio(final float ratioOfAnimationCompleted) {
			this.ratio = ratioOfAnimationCompleted;
			this.placed++;
		}
	}

	private final Sweep sweep = new Sweep();
	private final Sweep itemSweep = new Sweep();
	private final CommandCardIcon icon = icon(this.sweep);
	private final CommandCardIcon item = icon(this.itemSweep);
	private final UiFrameState state = new UiFrameState();
	private final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
	private MeleeUIInfoPanel panel;

	private static CommandCardIcon icon(final Sweep sweep) {
		final CommandCardIcon icon = new CommandCardIcon("button", null, null);
		icon.set(new TextureFrame("icon", null, false, null), null, sweep, null, null, null);
		return icon;
	}

	@BeforeEach
	void setUp() {
		TestObjects.set(this.viewer, "scriptDialogPause", (BooleanSupplier) () -> false);
		TestObjects.set(this.viewer, "timeScale", 1f);
		TestObjects.set(this.viewer, "replaySpeed", 1f);
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		TestObjects.set(ui, "war3MapViewer", this.viewer);
		final CommandCardIcon[][] card = new CommandCardIcon[MeleeUI.COMMAND_CARD_HEIGHT][MeleeUI.COMMAND_CARD_WIDTH];
		card[1][2] = this.icon;
		TestObjects.set(ui, "commandCard", card);
		TestObjects.set(ui, "inventoryWidth", 2);
		TestObjects.set(ui, "inventoryIcons", new CommandCardIcon[][] { { null, this.item }, { null, null }, { null, null } });
		this.panel = new MeleeUIInfoPanel(ui);

		final CommandButtonModel button = this.state.commandCard.nextButton();
		button.slot = 6;
		button.cooldownTotal = 10;
		this.state.active.inventoryShown = true;
		this.state.active.itemTypeIds[1] = 1;
		this.state.active.itemCooldownMax[1] = 10;
		game(10);
		show(this.icon);
		show(this.item);
	}

	private static void show(final CommandCardIcon icon) {
		icon.setCommandButtonData(null, 1, 2, 0, false, false, false, "", "", '\0', 0, 0, 0, 0, false, 10, 10, -1);
	}

	/** What is left in the game. */
	private void game(final float remaining) {
		this.state.commandCard.buttons[0].cooldownRemaining = remaining;
		this.state.active.itemCooldown[1] = remaining;
	}

	private void frame() {
		TestObjects.call(this.panel, "followCooldowns", new Class<?>[] { CommandCardModel.class, UnitDetailsModel.class },
				this.state.commandCard, this.state.active);
	}

	private void assertLeft(final float seconds, final long afterMillis) {
		final long then = TimeUtils.millis() + afterMillis;
		assertEquals(seconds / 10, this.icon.cooldownLeft(then), 0.02f);
		assertEquals(seconds / 10, this.item.cooldownLeft(then), 0.02f);
	}

	@Test
	void aRunningSweepHasTheShadeItsDataAskFor() {
		final Color shade = new Color(0, 0, 0, 0.5f);
		this.icon.setSweepShade(shade);
		show(this.icon);
		assertSame(shade, this.sweep.color);
	}

	@Test
	void aSweepInStepWithTheGameIsLeftAlone() {
		final int placed = this.sweep.placed;
		game(9.95f);
		frame();
		assertEquals(placed, this.sweep.placed);
		assertLeft(6, 4000);
	}

	@Test
	void aGameThatFellBehindOrACooldownAScriptShortenedMovesTheSweep() {
		game(4);
		frame();
		assertEquals(0.6f, this.sweep.ratio, 0.001f);
		assertEquals(0.6f, this.itemSweep.ratio, 0.001f);
		assertLeft(4, 0);
		game(0);
		frame();
		assertLeft(0, 0);
	}

	@Test
	void theCooldownStandsWhileTheGameIsPaused() {
		game(8);
		this.viewer.setGamePaused(War3MapViewer.PauseSource.PLAYER, true);
		frame();
		assertLeft(8, 5000);
		this.viewer.setGamePaused(War3MapViewer.PauseSource.PLAYER, false);
		frame();
		assertLeft(3, 5000);
	}

	@Test
	void theCooldownRunsAsFastAsTheGame() {
		TestObjects.set(this.viewer, "timeScale", 2f);
		TestObjects.set(this.viewer, "replaySpeed", 1.5f);
		frame();
		assertLeft(4, 2000);
		// the replay's speed is in the viewer's animations already
		assertEquals(0.2f, this.sweep.speed, 0.0001f);
		show(this.icon);
		assertEquals(0.2f, this.sweep.speed, 0.0001f);
		assertLeft(4, 2000);
	}
}
