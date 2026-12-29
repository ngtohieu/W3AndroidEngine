package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.utils.TimeUtils;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.ScreenlessGameUI;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedInterfaceState;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedMessage;

/** The texts on the screen of a saved game are on the screen of the loaded one, for as long as they had left. */
class SavedMessagesTest {
	private static final class Screen {
		final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
		final ScreenlessGameUI root = new ScreenlessGameUI(Collections.emptyMap());
		final MeleeUIMessages messages = new MeleeUIMessages(this.ui);

		Screen() {
			TestObjects.set(this.ui, "rootFrame", this.root.gameUI);
			TestObjects.set(this.ui, "uiViewport", new HudViewport(1600, 1200, new OrthographicCamera()));
			final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
			TestObjects.set(viewer, "fastForwardTarget", -1);
			TestObjects.set(this.ui, "war3MapViewer", viewer);
			final MeleeMessageLog log = TestObjects.allocate(MeleeMessageLog.class);
			final SimpleFrame closed = new SimpleFrame("log", null);
			closed.setVisible(false);
			TestObjects.set(log, "holder", closed);
			TestObjects.set(log, "lines", new ArrayDeque<>());
			TestObjects.set(log, "area", new TextAreaFrame("area", null, null));
			TestObjects.set(log, "rootFrame", this.root.gameUI);
			TestObjects.set(this.ui, "messageLog", log);
			final StringFrame error = this.root.gameUI.createStringFrame("Error", this.root.gameUI, Color.YELLOW,
					TextJustify.LEFT, TextJustify.BOTTOM, 0.01f);
			error.setVisible(false);
			TestObjects.set(this.messages, "errorMessageFrame", error);
			TestObjects.set(this.messages, "worldFrameUnitMessageFontHeight", 0.013f);
		}

		List<String> texts() {
			final List<String> texts = new ArrayList<>();
			for (final UIFrame frame : this.root.gameUI.getChildFrames()) {
				final StringFrame text = (StringFrame) frame;
				if (text.isVisible()) {
					texts.add(text.getText() + " at " + text.getRenderBounds() + " " + text.getColor());
				}
			}
			return texts;
		}

		Screen loaded() {
			final SavedInterfaceState state = new SavedInterfaceState();
			this.messages.captureMessages(state);
			final Screen loaded = new Screen();
			loaded.messages.restoreMessages(state);
			return loaded;
		}
	}

	private static void showError(final Screen screen, final String text) {
		TestObjects.call(screen.messages, "showErrorLine", new Class<?>[] { String.class, long.class }, text,
				TimeUtils.millis() + 9000);
	}

	@Test
	void theyComeBackInTheirPlaces() {
		final Screen screen = new Screen();
		screen.messages.displayTimedText(0.1f, 0.2f, 0, "stays");
		screen.messages.showChatMessage("a line of the chat", 20);
		screen.messages.displayTimedText(0.1f, 0.2f, 10, "two|nlines");
		showError(screen, "Not enough gold.");
		assertEquals(4, screen.texts().size());
		final Screen loaded = screen.loaded();
		assertEquals(sorted(screen.texts()), sorted(loaded.texts()));
		assertEquals(sorted(screen.texts()), sorted(loaded.loaded().texts()));
	}

	private static List<String> sorted(final List<String> texts) {
		Collections.sort(texts);
		return texts;
	}

	private static List<String> log(final Screen screen) {
		return Arrays.asList(screen.ui.messageLog.capture());
	}

	@Test
	void theLogKeepsWhatIsNoLongerOnTheScreen() {
		final Screen screen = new Screen();
		screen.messages.displayTimedText(0.1f, 0.2f, 5, "gone");
		screen.messages.updateMessages(TimeUtils.millis() + 60000);
		screen.messages.displayTimedText(0.1f, 0.2f, 0, "|cffff0000two|nlines");
		assertEquals(Arrays.asList("gone", "|cffff0000two|r", "|cffff0000lines|r"), log(screen));
		assertEquals(log(screen), log(screen.loaded().loaded()));
	}

	@Test
	void theLogOfAnOlderSaveHasTheShownTexts() {
		final SavedInterfaceState state = new SavedInterfaceState();
		final Screen screen = new Screen();
		screen.messages.displayTimedText(0.1f, 0.2f, 0, "stays");
		screen.messages.captureMessages(state);
		state.messageLog = null;
		final Screen loaded = new Screen();
		loaded.messages.restoreMessages(state);
		assertEquals(Arrays.asList("stays"), log(loaded));
	}

	@Test
	void theyGoWhenTheirRestIsOver() {
		final Screen screen = new Screen();
		screen.messages.showGameMessage("stays", 0);
		screen.messages.showGameMessage("short", 5);
		screen.messages.showGameMessage("long", 60);
		showError(screen, "Not enough gold.");
		final SavedInterfaceState state = new SavedInterfaceState();
		screen.messages.captureMessages(state);
		assertEquals(SavedMessage.STAYS, state.messages.get(0).restMillis);
		// The rest is of the saved game's time, however long ago that was.
		state.messages.get(1).restMillis -= 4000;
		state.errorMessage.restMillis -= 8000;
		final Screen loaded = new Screen();
		loaded.messages.restoreMessages(state);
		final long now = TimeUtils.millis();
		loaded.messages.updateMessages(now + 500);
		assertEquals(4, loaded.texts().size());
		loaded.messages.updateMessages(now + 4100);
		assertEquals(2, loaded.texts().size());
		loaded.messages.updateMessages(now + 64000);
		assertEquals(Arrays.asList("stays"), Arrays.asList(loaded.texts().get(0).split(" ")[0]));
		assertEquals(1, loaded.texts().size());
	}

	@Test
	void aHerosDeathIsStillTold() {
		final SavedInterfaceState state = new SavedInterfaceState();
		state.messages = new ArrayList<>();
		final SavedMessage death = new SavedMessage();
		death.text = "The hero has fallen.";
		death.restMillis = 700;
		death.soundField = "HeroDeathSound";
		state.heroDeaths = Arrays.asList(death);
		final Screen screen = new Screen();
		screen.messages.restoreMessages(state);
		screen.messages.advanceGameClock(0.5f);
		screen.messages.updateMessages(TimeUtils.millis());
		assertEquals(Collections.emptyList(), screen.texts());
		final Screen loaded = screen.loaded();
		loaded.messages.advanceGameClock(0.15f);
		loaded.messages.updateMessages(TimeUtils.millis());
		assertEquals(Collections.emptyList(), loaded.texts());
		loaded.messages.advanceGameClock(0.1f);
		loaded.messages.updateMessages(TimeUtils.millis());
		assertEquals(1, loaded.texts().size());
	}

	@Test
	void anEmptyScreenAndAnOlderSaveShowNothing() {
		assertEquals(Collections.emptyList(), new Screen().loaded().texts());
		final Screen screen = new Screen();
		screen.messages.restoreMessages(new SavedInterfaceState());
		assertEquals(Collections.emptyList(), screen.texts());
	}
}
