package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.Arrays;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.datamodel.MenuItem;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.CheckBoxFrame;
import com.etheller.warsmash.parsers.fdf.frames.MenuFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;

/** A text too long for its place in a window of the game goes on more lines or gets smaller, and is cut only then. */
class FrameTextFitTest {
	private final InterfaceStage stage = new InterfaceStage(1600, 1200, 1);

	@AfterEach
	void close() {
		this.stage.close();
	}

	private StringFrame text() {
		return this.stage.root.createStringFrame("Text", this.stage.root, Color.WHITE, TextJustify.LEFT,
				TextJustify.MIDDLE, 0.02f);
	}

	@Test
	void aTextThatFitsKeepsItsFont() {
		final StringFrame frame = text();
		final BitmapFont own = frame.getFrameFont();
		final float letter = own.getLineHeight() / 2;
		FrameTextFit.line(this.stage.root, frame, "|cffff0000Quest|r", 5 * letter);
		assertSame(own, frame.getFrameFont());
		assertEquals("|cffff0000Quest|r", frame.getText());
		FrameTextFit.line(this.stage.root, frame, "Longer", 5 * letter);
		assertTrue(frame.getFrameFont().getLineHeight() < own.getLineHeight());
		assertEquals("Longer", frame.getText());
		FrameTextFit.line(this.stage.root, frame, "Short", 5 * letter);
		assertSame(own, frame.getFrameFont(), "back to its own size");
	}

	@Test
	void itIsCutOnlyWhenTheSmallestSizeIsTooWideToo() {
		final StringFrame frame = text();
		final float letter = frame.getFrameFont().getLineHeight() / 2;
		FrameTextFit.line(this.stage.root, frame, "Verteidigungsanlagen", 5 * letter);
		assertTrue(frame.getText().endsWith("..."), frame.getText());
		assertTrue(frame.getPredictedViewportWidth() <= (5 * letter), "over its place");
	}

	@Test
	void theShadowIsAsFarOffAsTheLettersAreLargeAtEveryScreenSize() {
		for (final int[] screen : new int[][] { { 800, 600 }, { 1600, 1200 }, { 2400, 1080 }, { 2560, 1600 } }) {
			try (InterfaceStage own = new InterfaceStage(screen[0], screen[1], 1)) {
				final StringFrame frame = own.root.createStringFrame("Text", own.root, Color.WHITE, TextJustify.LEFT,
						TextJustify.MIDDLE, 0.02f);
				frame.setFontShadowColor(Color.BLACK);
				final float width = 5 * (frame.getFrameFont().getLineHeight() / 2);
				frame.setFontShadowOffsetX(GameUI.convertX(own.viewport, 0.002f));
				frame.setFontShadowOffsetY(GameUI.convertY(own.viewport, -0.002f));
				for (final String text : new String[] { "Tab", "Rohstoff", "Einheiten", "Tab" }) {
					FrameTextFit.line(own.root, frame, text, width);
					final float height = frame.getFrameFont().getLineHeight();
					final Object line = ((java.util.List<?>) TestObjects.get(frame, "internalFrames")).get(0);
					assertEquals(0.1f, (float) TestObjects.get(line, "fontShadowOffsetX") / height, 0.01f, text);
					assertEquals(-0.1f, (float) TestObjects.get(line, "fontShadowOffsetY") / height, 0.01f, text);
				}
			}
		}
	}

	@Test
	void aPlaceOfTwoLinesIsFilledBeforeTheTextGetsSmaller() {
		final StringFrame frame = text();
		final BitmapFont own = frame.getFrameFont();
		final float letter = own.getLineHeight() / 2;
		FrameTextFit.lines(this.stage.root, frame, "One line and one more", 12 * letter, 2 * own.getLineHeight());
		assertSame(own, frame.getFrameFont());
		assertEquals("One line and|none more", frame.getText());
	}

	@Test
	void aMapsButtonStaysInsideItsBorder() {
		final CScriptDialog dialog = this.stage.messages.createScriptDialog(new GlobalScope());
		this.stage.messages.setScriptDialogTitle(dialog, "Wähle den Schwierigkeitsgrad");
		this.stage.messages.createScriptDialogButton(dialog, "Normal", (char) 0);
		this.stage.messages.createScriptDialogButton(dialog,
				"Schwer (Gegner haben dreihundert Prozent mehr Trefferpunkte und greifen öfter an)", (char) 0);
		dialog.setVisible(true);
		for (int i = 0; i < 2; i++) {
			final AbstractRenderableFrame button = dialog.getButtons().get(i).getButtonFrame();
			final StringFrame label = (StringFrame) dialog.getButtons().get(i).getButtonFrame().getButtonText();
			assertTrue(label.getPredictedViewportWidth() <= button.getAssignedWidth(), label.getText());
			assertTrue(label.getPredictedViewportHeight() <= button.getAssignedHeight(), label.getText());
		}
	}

	@Test
	void aQuestsTitleStaysInItsRowAndInTheWindow() {
		final CQuest quest = this.stage.simulation.getQuestLog().createQuest();
		quest.setTitle("Die Verteidigung der Hauptstadt der Allianz von Lordaeron und ihrer Verbündeten im Norden");
		quest.setDiscovered(true);
		quest.setEnabled(true);
		quest.setRequired(true);
		final MeleeQuestDialog dialog = this.stage.questDialog();
		dialog.setVisible(true);
		final GameUI root = this.stage.root;
		final StringFrame title = (StringFrame) root.getFrameByName("QuestListItemTitle", 0);
		final Rectangle row = ((AbstractRenderableFrame) root.getFrameByName("QuestListItemButton", 0))
				.getRenderBounds();
		assertTrue(title.getPredictedViewportWidth() <= row.width, title.getText());
		final StringFrame details = (StringFrame) root.getFrameByName("QuestDetailsTitle", 0);
		assertTrue(details.getPredictedViewportWidth() <= root.getFrameByName("QuestItemListContainer", 0)
				.getAssignedWidth(), details.getText());
	}

	private CScriptDialog mapDialog(final String title, final int buttons) {
		final CScriptDialog dialog = this.stage.messages.createScriptDialog(new GlobalScope());
		this.stage.messages.setScriptDialogTitle(dialog, title);
		for (int i = 0; i < buttons; i++) {
			this.stage.messages.createScriptDialogButton(dialog, "Button " + i, (char) 0);
		}
		dialog.setVisible(true);
		return dialog;
	}

	private float below(final UIFrame box, final UIFrame frame) {
		return GameUI.unconvertY(this.stage.viewport,
				box.getFramePointY(FramePoint.TOP) - frame.getFramePointY(FramePoint.TOP));
	}

	/** The box, the title in it and the first button for 0 to 5 buttons. */
	@Test
	void aMapsBoxIsAWholeNumberOfTilesAroundItsContent() {
		for (int buttons = 0; buttons <= 5; buttons++) {
			final CScriptDialog dialog = mapDialog("Choose", buttons);
			final SimpleFrame box = dialog.getScriptDialogFrame();
			final StringFrame title = dialog.getScriptDialogTextFrame();
			final float text = GameUI.unconvertY(this.stage.viewport, title.getPredictedViewportHeight());
			final float content = 0.060f + text + (buttons == 0 ? 0 : (0.011f + (buttons * 0.037f)) - 0.003f);
			float height = 0.096f;
			while (height < (content - 0.0001f)) {
				height += 0.048f;
			}
			assertEquals(height, GameUI.unconvertY(this.stage.viewport, box.getAssignedHeight()), 0.001f);
			assertEquals(content < 0.096f ? 0.030f : 0.030f + ((height - content) / 2), below(box, title), 0.001f);
			for (int i = 0; i < buttons; i++) {
				assertEquals(below(box, title) + text + 0.011f + (i * 0.037f),
						below(box, dialog.getButtons().get(i).getButtonFrame()), 0.001f);
			}
		}
	}

	@Test
	void aMapsBoxWithoutATitleBeginsWithItsButtons() {
		for (final String title : new String[] { null, "" }) {
			final CScriptDialog dialog = this.stage.messages.createScriptDialog(new GlobalScope());
			final SimpleFrame box = dialog.getScriptDialogFrame();
			assertEquals(0.096f, GameUI.unconvertY(this.stage.viewport, box.getAssignedHeight()), 0.001f);
			if (title != null) {
				this.stage.messages.setScriptDialogTitle(dialog, "Choose");
				this.stage.messages.setScriptDialogTitle(dialog, title);
			}
			this.stage.messages.createScriptDialogButton(dialog, "One", (char) 0);
			this.stage.messages.createScriptDialogButton(dialog, "Two", (char) 0);
			assertEquals(0.144f, GameUI.unconvertY(this.stage.viewport, box.getAssignedHeight()), 0.001f);
			assertEquals(0.027f, below(box, dialog.getButtons().get(0).getButtonFrame()), 0.001f);
			assertEquals(0.064f, below(box, dialog.getButtons().get(1).getButtonFrame()), 0.001f);
			// a title given later takes its room
			this.stage.messages.setScriptDialogTitle(dialog, "Choose");
			assertEquals(0.192f, GameUI.unconvertY(this.stage.viewport, box.getAssignedHeight()), 0.001f);
		}
	}

	@Test
	void aMapsTitleOfOneLongWordStaysInTheBox() {
		final StringFrame title = mapDialog("Verteidigungsanlagenerweiterungsbeschluss", 2).getScriptDialogTextFrame();
		assertTrue(title.getPredictedViewportHeight() < (1.5f * title.getLineSpacing()), "a word in two pieces");
		assertTrue(title.getPredictedViewportWidth() <= title.getAssignedWidth(), title.getText());
	}

	@Test
	void aMapsTitleMakesTheBoxTallerOnlyAsFarAsTheScreenGoes() {
		final StringBuilder text = new StringBuilder("Choose");
		for (int i = 0; i < 120; i++) {
			text.append(" one more");
		}
		final CScriptDialog dialog = mapDialog(text.toString(), 10);
		assertTrue(dialog.getScriptDialogFrame().getAssignedHeight() <= (this.stage.viewport.getWorldHeight() + 0.01f),
				"over the screen: " + dialog.getScriptDialogFrame().getAssignedHeight());
		final float gap = dialog.getScriptDialogTextFrame().getFramePointY(FramePoint.BOTTOM)
				- dialog.getButtons().get(0).getButtonFrame().getFramePointY(FramePoint.TOP);
		assertEquals(GameUI.convertY(this.stage.viewport, CScriptDialog.FIRST_BUTTON_GAP), gap, 0.01f);
		assertTrue(dialog.getScriptDialogTextFrame().getText().startsWith("Choose one more"));
		// A title that has room on the screen keeps its own size and all its lines.
		final StringFrame three = mapDialog("Choose one of the three ways that lead out of the burning city", 3)
				.getScriptDialogTextFrame();
		assertSame(three.getOwnFont(), three.getFrameFont());
		assertTrue(three.getText().endsWith("city"));
	}

	@Test
	void aSavesNameStaysInTheQuestionAboveTheButtons() {
		final SimpleFrame container = new SimpleFrame("Container", this.stage.root);
		container.setWidth(GameUI.convertX(this.stage.viewport, 0.3f));
		final StringFrame message = text();
		message.setWidth(GameUI.convertX(this.stage.viewport, 0.25f));
		message.addAnchor(new AnchorDefinition(FramePoint.TOP, 0, GameUI.convertY(this.stage.viewport, -0.1f)));
		message.positionBounds(this.stage.root, this.stage.viewport);
		final SimpleFrame button = new SimpleFrame("Button", this.stage.root);
		button.addAnchor(new AnchorDefinition(FramePoint.TOP, 0, GameUI.convertY(this.stage.viewport, -0.145f)));
		button.positionBounds(this.stage.root, this.stage.viewport);
		SavedGameDialog.showQuestion(this.stage.root, message,
				"Do you want to overwrite TheSaveOfTheLastEveningBeforeTheBattleForTheCapital which exists already "
						+ "and holds the long way through the northern forests to the gates?",
				container, java.util.Collections.singletonList(button));
		assertTrue(message.getPredictedViewportWidth() <= message.getAssignedWidth(), message.getText());
		assertTrue(message.getFramePointY(FramePoint.BOTTOM) >= button.getFramePointY(FramePoint.TOP),
				message.getText());
	}

	@Test
	void theNamesOfTheOpenedListEndInTheList() {
		final MenuFrame menu = new MenuFrame("Menu", this.stage.root);
		menu.setFrameFont(text().getOwnFont());
		menu.setItemHeight(GameUI.convertY(this.stage.viewport, 0.02f));
		menu.setBorder(GameUI.convertY(this.stage.viewport, 0.005f));
		menu.setWidth(GameUI.convertX(this.stage.viewport, 0.12f));
		menu.setItems(this.stage.viewport, Arrays.asList(new MenuItem("Bob", 0), new MenuItem("AVeryLongNameOfAPlayer", 1)));
		menu.positionBounds(this.stage.root, this.stage.viewport);
		MeleeChat.fitNames(this.stage.root, menu, Arrays.asList("Bob", "AVeryLongNameOfAPlayer"));
		assertSame(menu.getItemText(0).getOwnFont(), menu.getItemText(0).getFrameFont());
		final StringFrame name = menu.getItemText(1);
		assertTrue(name.getPredictedViewportWidth() <= (menu.getAssignedWidth() - (2 * menu.getBorder())),
				name.getText());
	}

	/** The German reason has three lines of the text's own size, in a place of two. */
	@Test
	void whyASaveCannotBeLoadedStaysBetweenTheListAndTheButtons() throws Exception {
		final StringFrame reason = text();
		reason.setWidth(GameUI.convertX(this.stage.viewport, 0.25f));
		reason.setHeight(GameUI.convertY(this.stage.viewport, 0.03f));
		final SavedGameDialog dialog = TestObjects.allocate(SavedGameDialog.class);
		TestObjects.set(dialog, "rootFrame", this.stage.root);
		TestObjects.set(dialog, "reasonText", reason);
		final Method show = SavedGameDialog.class.getDeclaredMethod("showReason", String.class);
		show.setAccessible(true);
		show.invoke(dialog, "|CFFFF0000Dieses Spiel wurde mit einer anderen Version gespeichert.");
		assertTrue(reason.getPredictedViewportHeight() <= reason.getAssignedHeight(), reason.getText());
		assertTrue(reason.getPredictedViewportWidth() <= reason.getAssignedWidth(), reason.getText());
		assertTrue(reason.getText().endsWith("gespeichert."), reason.getText());
	}

	@Test
	void aPlayersNameEndsBeforeTheBoxBesideIt() throws Exception {
		final Class<?> rowClass = Class.forName(MeleeAllianceDialog.class.getName() + "$Row");
		final Object row = TestObjects.allocate(rowClass);
		final MeleeAllianceDialog dialog = TestObjects.allocate(MeleeAllianceDialog.class);
		TestObjects.set(dialog, "rootFrame", this.stage.root);
		TestObjects.set(dialog, "uiViewport", this.stage.viewport);
		final CPlayer other = TestObjects.allocate(CPlayer.class);
		TestObjects.set(other, "name", "Die Untoten Diener des Lichkönigs");
		final StringFrame label = text();
		label.addAnchor(new AnchorDefinition(FramePoint.LEFT, 0, 0));
		label.positionBounds(this.stage.root, this.stage.viewport);
		final CheckBoxFrame ally = new CheckBoxFrame("Ally", this.stage.root);
		ally.getRenderBounds().set(label.getFramePointX(FramePoint.LEFT) + GameUI.convertX(this.stage.viewport, 0.2f),
				0, 10, 10);
		TestObjects.set(row, "this$0", dialog);
		TestObjects.set(row, "other", other);
		TestObjects.set(row, "nameLabel", label);
		TestObjects.set(row, "ally", ally);
		final Method show = rowClass.getDeclaredMethod("showName");
		show.setAccessible(true);
		show.invoke(row);
		assertTrue(label.getText().startsWith("Die Untoten Diener"), label.getText());
		assertTrue(label.getPredictedViewportWidth() <= GameUI.convertX(this.stage.viewport, 0.2f), label.getText());
	}

	@Test
	void theNextQuestsTitleIsAtItsOwnSizeAgain() {
		final CQuest hidden = this.stage.simulation.getQuestLog().createQuest();
		final MeleeQuestDialog dialog = this.stage.questDialog();
		hidden.setTitle("Die Verteidigung der Hauptstadt der Allianz von Lordaeron und ihrer Verbündeten im Norden");
		hidden.setDiscovered(true);
		hidden.setEnabled(true);
		hidden.setRequired(true);
		dialog.setVisible(true);
		final StringFrame details = (StringFrame) this.stage.root.getFrameByName("QuestDetailsTitle", 0);
		assertTrue(details.getFrameFont() != details.getOwnFont());
		hidden.setDiscovered(false);
		this.stage.frame();
		assertSame(details.getOwnFont(), details.getFrameFont(), details.getText());
	}
}
