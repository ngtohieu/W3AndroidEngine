package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.frames.ScrollBarFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.fdf.frames.UIFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;

/** The lists of the quest log have a frame for each row on the screen, not for each quest. */
class QuestDialogRowsTest {
	private static List<?> items(final Object list) {
		return (List<?>) TestObjects.get(list, "items");
	}

	private static List<String> shown(final Object list) {
		final List<String> titles = new ArrayList<>();
		for (final Object item : items(list)) {
			if (((UIFrame) TestObjects.get(item, "frame")).isVisible()) {
				titles.add(((StringFrame) TestObjects.get(item, "title")).getText());
			}
		}
		return titles;
	}

	@Test
	void theRowsShowTheQuestsScrolledTo() {
		try (InterfaceStage stage = new InterfaceStage(1600, 1200, 1f)) {
			final MeleeQuestDialog dialog = stage.questDialog();
			for (int i = 1; i <= 12; i++) {
				final CQuest quest = stage.simulation.getQuestLog().createQuest();
				quest.setTitle("Quest " + i);
				quest.setIconPath(InterfaceStage.ICON);
				quest.setRequired(true);
				quest.setDiscovered(true);
				quest.setEnabled(true);
			}
			dialog.setVisible(true);
			final Object list = TestObjects.get(dialog, "mainList");
			assertEquals(Arrays.asList("Quest 1", "Quest 2", "Quest 3"), shown(list));
			final ScrollBarFrame bar = (ScrollBarFrame) TestObjects.get(list, "scrollBar");
			bar.setValue(stage.root, stage.viewport, 0);
			assertEquals(Arrays.asList("Quest 10", "Quest 11", "Quest 12"), shown(list));
			bar.setValue(stage.root, stage.viewport, 100);
			assertEquals(Arrays.asList("Quest 1", "Quest 2", "Quest 3"), shown(list));
			assertEquals(3, items(list).size());
		}
	}
}
