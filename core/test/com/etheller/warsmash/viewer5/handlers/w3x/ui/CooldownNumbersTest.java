package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.GdxNativesLoader;
import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;

/** The seconds in the middle of a button that cools down, on the card, in the inventory and on the round buttons. */
class CooldownNumbersTest {
	static {
		GdxNativesLoader.load();
	}

	private static final int MINUTES = 100;

	/** How many letters are drawn, and where between left and right. */
	private static final class LetterLog extends SpriteBatch {
		private int letters;
		private float x;

		private LetterLog() {
		}

		private void clear() {
			this.letters = 0;
			this.x = 0;
		}

		@Override
		public void draw(final Texture texture, final float[] vertices, final int offset, final int count) {
			for (int i = offset; i < (offset + count); i += 20) {
				this.letters++;
				this.x += (vertices[i] + vertices[i + 10]) / 2;
			}
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height) {
		}

		@Override
		public void setColor(final Color tint) {
		}

		@Override
		public void setColor(final float r, final float g, final float b, final float a) {
		}
	}

	private final LetterLog batch = TestObjects.allocate(LetterLog.class);
	private final GlyphLayout glyphs = new GlyphLayout();

	private static Texture picture() {
		final Texture picture = TestObjects.allocate(Texture.class);
		TestObjects.set(picture, "data", InterfaceStage.nothing(TextureData.class));
		return picture;
	}

	private static void cool(final CommandCardIcon icon, final float remaining, final float max) {
		icon.setCommandButtonData(picture(), 1, 2, 0, false, false, false, "", "", '\0', 0, 0, 0, 0, false,
				remaining, max, -1);
	}

	private int lettersOf(final CooldownNumberLayer layer) {
		this.batch.clear();
		layer.render(this.batch, null, this.glyphs);
		return this.batch.letters;
	}

	@Test
	void wholeSecondsRoundedUpAndTheTextMadeOnlyWhenTheyChange() {
		final CooldownNumber number = new CooldownNumber();
		assertEquals("5", number.of(5));
		final String four = number.of(3.9f);
		assertEquals("4", four);
		assertSame(four, number.of(3.1f));
		assertEquals("1", number.of(0.01f));
		assertNull(number.of(0));
		assertNull(number.of(-1));
	}

	@Test
	void theCardAndTheInventoryShowTheSecondsInTheMiddleOfTheButton() throws IOException {
		try (HudStage stage = new HudStage(1600, 1200, 100, HudStage.Data.OLD, false, 3)) {
			final MeleeUI ui = stage.stage.ui;
			final CooldownNumberLayer layer = new CooldownNumberLayer(ui);
			assertEquals(0, lettersOf(layer));
			for (final CommandCardIcon icon : new CommandCardIcon[] { ui.commandCard[1][2], ui.inventoryIcons[1][0] }) {
				cool(icon, 11.5f, 30);
				icon.positionBounds(stage.stage.root, stage.stage.viewport);
				// two digits and their shadows
				assertEquals(4, lettersOf(layer));
				assertEquals("12", TestObjects.get(TestObjects.get(icon, "cooldownNumberFrame"), "text"));
				final float width = icon.getRenderBounds().width;
				assertEquals(icon.getRenderBounds().x + (width / 2), this.batch.x / 4, width * 0.05f);
				GameOptions.get().setCooldownNumbers(false);
				assertEquals(0, lettersOf(layer), "turned off");
				GameOptions.get().setCooldownNumbers(true);
				icon.clear();
				assertEquals(0, lettersOf(layer), "an empty place");
			}
			cool(ui.commandCard[0][0], 5, 5);
			assertEquals(2, lettersOf(layer));
			ui.smashCommandButtons.setVisible(false);
			assertEquals(0, lettersOf(layer), "a hidden card");
		}
	}

	@Test
	void theLayerAllocatesNothingWhileTheNumbersStay() throws IOException {
		try (HudStage stage = new HudStage(1600, 1200, 100, HudStage.Data.OLD, false, 3)) {
			final MeleeUI ui = stage.stage.ui;
			for (final CommandCardIcon[] row : ui.commandCard) {
				for (final CommandCardIcon icon : row) {
					cool(icon, MINUTES * 60, MINUTES * 60);
				}
			}
			final CooldownNumberLayer layer = new CooldownNumberLayer(ui);
			assertEquals(0, AllocatedBytes.perRun(() -> layer.render(this.batch, null, this.glyphs)));
			assertTrue(this.batch.letters > 0);
		}
	}

	private HeroArenaHud.Slot round(final HeroArenaHud hud, final CommandCardIcon icon, final long now) {
		final HeroArenaHud.Slot slot = ((HeroArenaHud.Slot[]) TestObjects.get(hud, "slots"))[0];
		TestObjects.call(hud, "fromIcon", new Class<?>[] { HeroArenaHud.Slot.class, CommandCardIcon.class, long.class }, slot,
				icon, now);
		return slot;
	}

	private int lettersOf(final HeroArenaHud hud, final HeroArenaHud.Slot slot, final long now) {
		this.batch.clear();
		TestObjects.call(hud, "renderRound",
				new Class<?>[] { SpriteBatch.class, HeroArenaHud.Slot.class, float[].class, long.class, boolean.class },
				this.batch, slot, hud.hudLayout().abilities[0], now, false);
		return this.batch.letters;
	}

	private static void follow(final HeroArenaHud hud, final long now) {
		TestObjects.call(hud, "followCooldowns", new Class<?>[] { long.class }, now);
	}

	@Test
	void aRoundButtonShowsTheSecondsToo() throws IOException {
		try (HudStage stage = new HudStage(2400, 1080, 100, HudStage.Data.WIDE, true, 3)) {
			final HeroArenaHud hud = stage.arenaHud();
			TestObjects.set(hud, "fontDp", 0f);
			final CommandCardIcon icon = stage.stage.ui.commandCard[2][0];
			cool(icon, 11.5f, 30);
			final long now = TimeUtils.millis();
			final HeroArenaHud.Slot slot = round(hud, icon, now);
			final int pie = letters(hud, slot, now, false);
			assertEquals(4, letters(hud, slot, now, true) - pie);
			assertEquals("12", slot.cooldownNumber.of(11.5f));
			assertEquals(0, letters(hud, slot, now + 12000, true) - letters(hud, slot, now + 12000, false), "over");
		}
	}

	/** The pictures and the clock of the button are drawn in the same way as letters. */
	private int letters(final HeroArenaHud hud, final HeroArenaHud.Slot slot, final long now, final boolean numbers) {
		GameOptions.get().setCooldownNumbers(numbers);
		final int drawn = lettersOf(hud, slot, now);
		GameOptions.get().setCooldownNumbers(true);
		return drawn;
	}

	@Test
	void aRoundButtonFollowsTheGameAndNotTheClockOnTheWall() throws IOException {
		try (HudStage stage = new HudStage(2400, 1080, 100, HudStage.Data.WIDE, true, 3)) {
			final HeroArenaHud hud = stage.arenaHud();
			TestObjects.set(stage.stage.viewer, "scriptDialogPause", (BooleanSupplier) () -> false);
			TestObjects.set(stage.stage.viewer, "timeScale", 1f);
			TestObjects.set(stage.stage.viewer, "replaySpeed", 1f);
			final CommandCardIcon icon = stage.stage.ui.commandCard[2][0];
			cool(icon, 10, 10);
			final long now = TimeUtils.millis();
			final HeroArenaHud.Slot slot = round(hud, icon, now);
			follow(hud, now);
			// a script made it shorter
			icon.followCooldown(4, 10, 1, 1, now);
			follow(hud, now);
			assertEquals(0.4f, slot.cooldownLeft(now), 0.01f);
			// a target is asked for, so the card has only Cancel
			icon.clear();
			follow(hud, now + 1000);
			assertEquals(0.3f, slot.cooldownLeft(now + 1000), 0.01f);
			TestObjects.set(stage.stage.viewer, "timeScale", 0f);
			follow(hud, now + 6000);
			assertEquals(0.3f, slot.cooldownLeft(now + 6000), 0.01f, "the game stood");
			TestObjects.set(stage.stage.viewer, "timeScale", 2f);
			follow(hud, now + 7000);
			assertEquals(0.1f, slot.cooldownLeft(now + 7000), 0.01f);
		}
	}

	@Test
	void theNumberOfTheArenaAllocatesNothingWhileItStays() throws IOException {
		try (HudStage stage = new HudStage(2400, 1080, 100, HudStage.Data.WIDE, true, 3)) {
			final HeroArenaHud hud = stage.arenaHud();
			final CommandCardIcon icon = stage.stage.ui.commandCard[2][0];
			cool(icon, MINUTES * 60, MINUTES * 60);
			final long now = TimeUtils.millis();
			final HeroArenaHud.Slot slot = round(hud, icon, now);
			final long[] bytes = new long[2];
			for (final boolean numbers : new boolean[] { false, true }) {
				GameOptions.get().setCooldownNumbers(numbers);
				bytes[numbers ? 1 : 0] = AllocatedBytes.perRun(() -> lettersOf(hud, slot, now));
			}
			assertEquals(bytes[0], bytes[1]);
		}
	}
}
