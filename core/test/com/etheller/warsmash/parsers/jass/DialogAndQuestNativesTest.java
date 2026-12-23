package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.TextAreaFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CDefeatCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuestItem;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.InterfaceStage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.MeleeQuestDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialog;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CScriptDialogButton;

/** Every native of the dialogs and quests, with the values a script should not hand over too. */
class DialogAndQuestNativesTest {
	private static final List<String> DIALOG = Arrays.asList("DialogSetMessage dialog string",
			"DialogAddButton dialog string integer", "DialogAddQuitButton dialog boolean string integer",
			"DialogDisplay player dialog boolean", "DialogClear dialog");
	private static final List<String> QUEST = Arrays.asList("QuestSetTitle quest string",
			"QuestSetDescription quest string", "QuestSetIconPath quest string", "QuestSetRequired quest boolean",
			"QuestSetCompleted quest boolean", "QuestSetDiscovered quest boolean", "QuestSetFailed quest boolean",
			"QuestSetEnabled quest boolean", "IsQuestRequired quest", "IsQuestCompleted quest",
			"IsQuestDiscovered quest", "IsQuestFailed quest", "IsQuestEnabled quest", "QuestCreateItem quest",
			"QuestItemSetDescription questitem string", "QuestItemSetCompleted questitem boolean",
			"IsQuestItemCompleted questitem", "CreateDefeatCondition",
			"DefeatConditionSetDescription defeatcondition string", "FlashQuestDialogButton", "ForceQuestDialogUpdate");
	private static final String LONG = "a text that is longer than the whole width of the page and goes on and on until "
			+ "there is no room at all for the last of its words, whatever the size of the letters is";

	private final InterfaceStage stage = new InterfaceStage(1600, 1200, 1);
	private final StagedNatives natives = new StagedNatives(this.stage);

	@AfterEach
	void close() {
		this.stage.close();
	}

	private void call(final String name, final Object... arguments) {
		this.natives.callValue(name, arguments);
	}

	private void display(final CScriptDialog dialog, final boolean shown) {
		call("DialogDisplay", this.natives.players.get(0), dialog, shown);
	}

	@Test
	void noValueFails() {
		final CScriptDialog dialog = this.natives.make("DialogCreate");
		final CScriptDialog goneDialog = this.natives.make("DialogCreate");
		call("DialogDestroy", goneDialog);
		call("DialogDestroy", goneDialog);
		call("DialogDestroy", (Object) null);
		final CQuest quest = this.natives.make("CreateQuest");
		final CQuest goneQuest = this.natives.make("CreateQuest");
		final CQuestItem item = this.natives.make("QuestCreateItem", quest);
		final CQuestItem goneItem = this.natives.make("QuestCreateItem", goneQuest);
		call("DestroyQuest", goneQuest);
		final CDefeatCondition condition = this.natives.make("CreateDefeatCondition");
		final CDefeatCondition goneCondition = this.natives.make("CreateDefeatCondition");
		call("DestroyDefeatCondition", goneCondition);
		this.stage.questDialog().setVisible(true);

		final Map<String, List<Object>> values = new HashMap<>();
		values.put("dialog", Arrays.asList(null, goneDialog, dialog));
		values.put("quest", Arrays.asList(null, goneQuest, quest));
		values.put("questitem", Arrays.asList(null, goneItem, item));
		values.put("defeatcondition", Arrays.asList(null, goneCondition, condition));
		values.put("player", Arrays.asList(null, this.natives.players.get(0), this.natives.players.get(1)));
		values.put("boolean", Arrays.asList(true, false, true));
		values.put("integer", Arrays.asList(Integer.MIN_VALUE, -1, 0, 'Q' + 0, 512, 0x20041));
		values.put("string", Arrays.asList(new StringJassValue(null), "", "|cffff00", "|n|n|n|n|n|n|n|n", LONG,
				InterfaceStage.ICON));
		final Map<String, String> failures = this.natives.callAll(DIALOG, values, this.stage::frame);
		failures.putAll(this.natives.callAll(QUEST, values, this.stage::frame));
		assertEquals(Collections.emptyMap(), failures);
		assertFalse(goneDialog.isVisible());
		assertTrue(goneDialog.getButtons().isEmpty());
		assertNull(this.natives.make("DialogAddButton", goneDialog, "x", 0));
		assertNull(this.natives.make("DialogAddQuitButton", null, true, "x", 0));
	}

	@Test
	void aDestroyedDialogDoesNotStopTheGame() {
		final CScriptDialog dialog = this.natives.make("DialogCreate");
		call("DialogAddButton", dialog, "Go on", 'G' + 0);
		display(dialog, true);
		assertTrue(this.stage.isStoppedByDialog());
		call("DialogDestroy", dialog);
		assertFalse(this.stage.isStoppedByDialog(), "destroyed while it was shown");
		display(dialog, true);
		assertFalse(this.stage.isStoppedByDialog(), "shown after it was destroyed");
	}

	@Test
	void aDialogForAnotherPlayerIsNotShownHere() {
		final CScriptDialog dialog = this.natives.make("DialogCreate");
		final int turnBefore = this.stage.simulation.getGameTurnTick();
		call("DialogDisplay", this.natives.players.get(1), dialog, true);
		assertFalse(dialog.isVisible());
		for (final Object player : this.natives.players) {
			call("DialogDisplay", player, dialog, true);
		}
		assertTrue(dialog.isVisible());
		call("DialogDisplay", this.natives.players.get(1), dialog, false);
		assertTrue(dialog.isVisible(), "hidden for the other player");
		assertEquals(turnBefore, this.stage.simulation.getGameTurnTick());
	}

	@Test
	void ofTwoDialogsTheLaterIsShownAndTheFirstDoesNotComeBack() {
		final CScriptDialog first = this.natives.make("DialogCreate");
		final CScriptDialog second = this.natives.make("DialogCreate");
		display(first, true);
		display(second, true);
		assertFalse(first.isVisible());
		assertTrue(second.isVisible());
		call("DialogDestroy", second);
		assertFalse(first.isVisible());
		assertFalse(this.stage.isStoppedByDialog());
	}

	@Test
	void buttonsStandUnderAMessageSetAfterThem() {
		final CScriptDialog dialog = this.natives.make("DialogCreate");
		call("DialogSetMessage", dialog, "One");
		final CScriptDialogButton first = this.natives.make("DialogAddButton", dialog, "A", 'A' + 0);
		final CScriptDialogButton last = this.natives.make("DialogAddButton", dialog, "B", 'B' + 0);
		display(dialog, true);
		call("DialogSetMessage", dialog, "One|nTwo|nThree|nFour|nFive");
		assertTrue(first.getButtonFrame().getFramePointY(FramePoint.TOP) < dialog.getScriptDialogTextFrame()
				.getFramePointY(FramePoint.BOTTOM), "the first button is under the message");
		assertTrue(last.getButtonFrame().getFramePointY(FramePoint.BOTTOM) > dialog.getScriptDialogFrame()
				.getFramePointY(FramePoint.BOTTOM), "the box ends under the last button");
		assertEquals(Arrays.asList(first, last), dialog.getButtons());
	}

	private String rows() {
		final StringBuilder rows = new StringBuilder();
		for (final Object line : (List<?>) TestObjects.get(this.stage.questDialog(), "requirementLines")) {
			rows.append(((StringFrame) line).getText()).append('\n');
		}
		return rows.toString();
	}

	private CQuest questWithItems(final int items) {
		final CQuest quest = this.natives.make("CreateQuest");
		for (int i = 0; i < items; i++) {
			call("QuestItemSetDescription", this.natives.<CQuestItem>make("QuestCreateItem", quest), "item " + i);
		}
		return quest;
	}

	@Test
	void theLogStaysScrolledWhileAScriptChangesIt() {
		final CQuest quest = questWithItems(10);
		call("QuestSetDescription", quest, LONG + "|n" + LONG + "|n" + LONG + "|n" + LONG + "|n" + LONG + "|n" + LONG);
		final MeleeQuestDialog log = this.stage.questDialog();
		log.setVisible(true);
		final ScrollBarFrame items = (ScrollBarFrame) TestObjects.get(log, "requirementsScrollBar");
		final TextAreaFrame description = (TextAreaFrame) TestObjects.get(log, "display");
		assertEquals("- item 0\n- item 1\n- item 2\n- item 3\n", rows());
		items.setValue(this.stage.root, this.stage.viewport, 50);
		description.getScrollBarFrame().setValue(this.stage.root, this.stage.viewport, 40);
		assertEquals("- item 3\n- item 4\n- item 5\n- item 6\n", rows());

		call("QuestItemSetCompleted", quest.getItems().get(9), true);
		this.stage.frame();
		assertEquals("- item 3\n- item 4\n- item 5\n- item 6\n", rows());
		assertEquals(40, description.getScrollBarFrame().getValue());
		call("QuestCreateItem", quest);
		call("ForceQuestDialogUpdate");
		assertEquals("- item 3\n- item 4\n- item 5\n- item 6\n", rows());

		call("QuestSetDescription", quest, LONG);
		this.stage.frame();
		assertEquals(100, description.getScrollBarFrame().getValue(), "a new text starts at its top");
		log.setVisible(false);
		log.setVisible(true);
		assertEquals("- item 0\n- item 1\n- item 2\n- item 3\n", rows(), "opened again");
	}

	/** The titles of the quests on the page's list of the quests a map requires, from the top. */
	private String listed() {
		final StringBuilder listed = new StringBuilder();
		final UIFrame list = this.stage.root.getFrameByName("QuestMainContainer", 0);
		final Map<Float, String> byPlace = new TreeMap<>();
		for (final Object item : (List<?>) TestObjects.get(TestObjects.get(this.stage.questDialog(), "mainList"),
				"items")) {
			final UIFrame frame = (UIFrame) TestObjects.get(item, "frame");
			if (frame.isVisible()) {
				byPlace.put(list.getFramePointY(FramePoint.TOP) - frame.getFramePointY(FramePoint.TOP),
						((StringFrame) TestObjects.get(item, "title")).getText());
			}
		}
		for (final String title : byPlace.values()) {
			listed.append(title).append(' ');
		}
		return listed.toString().trim();
	}

	@Test
	void theBarOfALongListIsWhereTheListIs() {
		final List<CQuest> quests = new ArrayList<>();
		for (int i = 0; i < 30; i++) {
			quests.add(this.natives.<CQuest>make("CreateQuest"));
			call("QuestSetTitle", quests.get(i), "q" + i);
		}
		final MeleeQuestDialog log = this.stage.questDialog();
		log.setVisible(true);
		final ScrollBarFrame bar = (ScrollBarFrame) TestObjects.get(TestObjects.get(log, "mainList"), "scrollBar");
		assertEquals("q0 q1 q2", listed());
		assertEquals(100, bar.getValue());
		bar.setValue(this.stage.root, this.stage.viewport, 0);
		assertEquals("q27 q28 q29", listed());
		for (int i = 10; i < 30; i++) {
			call("QuestSetEnabled", quests.get(i), false);
		}
		this.stage.frame();
		assertEquals("q7 q8 q9", listed());
		assertEquals(0, bar.getValue());
		for (int i = 10; i < 24; i++) {
			call("QuestSetEnabled", quests.get(i), true);
		}
		this.stage.frame();
		assertEquals("q7 q8 q9", listed(), "it stays where it is scrolled to");
		assertEquals(67, bar.getValue());
		call("QuestSetCompleted", quests.get(7), true);
		call("QuestSetFailed", quests.get(8), true);
		this.stage.frame();
		assertEquals("q9 q10 q11", listed(), "done and failed ones go to the end");
		bar.setValue(this.stage.root, this.stage.viewport, 0);
		assertEquals("q23 q8 q7", listed());
	}

	@Test
	void aRequirementTakesTheRowsItNeeds() {
		final CQuest quest = questWithItems(1);
		call("QuestItemSetDescription", quest.getItems().get(0), "first|nsecond");
		final MeleeQuestDialog log = this.stage.questDialog();
		log.setVisible(true);
		assertEquals("- first\nsecond\n\n\n", rows());
		call("QuestItemSetDescription", quest.getItems().get(0), LONG);
		this.stage.frame();
		final StringBuilder shown = new StringBuilder();
		final UIFrame container = this.stage.root.getFrameByName("QuestItemListContainer", 0);
		for (final Object line : (List<?>) TestObjects.get(log, "requirementLines")) {
			final StringFrame text = (StringFrame) line;
			assertTrue(text.getPredictedViewportWidth() <= (container.getFramePointX(FramePoint.RIGHT)
					- text.getFramePointX(FramePoint.LEFT)), text.getText());
			shown.append(text.getText()).append(' ');
		}
		assertEquals("- " + LONG, shown.toString().trim());
	}

	@Test
	void theLogFollowsQuestsMadeHiddenAndDestroyedWhileItIsOpen() {
		final CQuest quest = questWithItems(1);
		final MeleeQuestDialog log = this.stage.questDialog();
		log.setVisible(true);
		final CQuest other = questWithItems(2);
		call("QuestSetTitle", quest, "First");
		call("QuestSetTitle", other, "Other");
		this.stage.frame();
		final StringFrame title = (StringFrame) TestObjects.get(log, "detailsTitle");
		assertEquals("First", title.getText());
		call("QuestSetEnabled", quest, false);
		this.stage.frame();
		assertEquals("Other", title.getText());
		call("DestroyQuest", other);
		this.stage.frame();
		assertEquals("", title.getText());
		assertEquals("\n\n\n\n", rows());
	}

	@Test
	void theButtonFlashesOnlyWhileTheLogIsClosed() {
		final MeleeQuestDialog log = this.stage.questDialog();
		log.setVisible(true);
		call("FlashQuestDialogButton");
		assertFalse(this.stage.isQuestButtonFlashing());
		log.setVisible(false);
		call("FlashQuestDialogButton");
		assertTrue(this.stage.isQuestButtonFlashing());
	}

	/** What an open page does is its own: the quests a script reads are the same after it. */
	@Test
	void anOpenLogChangesNoQuest() {
		final CQuest quest = questWithItems(3);
		final List<String> before = new ArrayList<>();
		final List<String> after = new ArrayList<>();
		for (final List<String> read : Arrays.asList(before, after)) {
			for (final String flag : new String[] { "Required", "Completed", "Discovered", "Failed", "Enabled" }) {
				read.add(this.natives.read("IsQuest" + flag, quest));
			}
			this.stage.questDialog().setVisible(true);
		}
		assertEquals(before, after);
		assertNotNull(quest.getItems());
	}
}
