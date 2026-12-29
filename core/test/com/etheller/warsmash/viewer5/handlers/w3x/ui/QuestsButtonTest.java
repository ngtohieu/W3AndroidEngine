package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.Input;
import com.etheller.warsmash.input.touch.TouchLayout;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.quest.CQuestLog;

/** The Quests button of the upper bar follows the quests a map's script makes. */
class QuestsButtonTest {
	@TempDir
	Path saves;

	@Test
	void theButtonIsGreyWhileThereIsNoQuest() throws IOException {
		try (GameFingers fingers = new GameFingers(new GameWindows(
				new HudStage(2400, 1080, 100, HudStage.Data.values()[0], false, 3, WindowFrames.all(0.4f)), 4, this.saves),
				TouchLayout.SMART)) {
			fingers.windows.menu();
			final MeleeUI ui = fingers.ui;
			TestObjects.set(ui.menus, "questsButtonAvailable", true);
			final CQuestLog log = ui.war3MapViewer.simulation.getQuestLog();
			ui.menus.updateAlliesButton();
			assertFalse(ui.questsButton.isEnabled());
			ui.keyDown(Input.Keys.F9);
			assertFalse(ui.questDialog.isVisible());
			log.createDefeatCondition();
			ui.menus.updateAlliesButton();
			assertFalse(ui.questsButton.isEnabled(), "the page of a defeat condition alone lists no quest");
			final CQuest quest = log.createQuest();
			ui.menus.updateAlliesButton();
			assertTrue(ui.questsButton.isEnabled());
			quest.setEnabled(false);
			ui.menus.updateAlliesButton();
			assertFalse(ui.questsButton.isEnabled(), "a quest the script hides");
			quest.setEnabled(true);
			ui.menus.updateAlliesButton();
			assertTrue(ui.questsButton.isEnabled());
			log.destroyQuest(quest);
			ui.menus.updateAlliesButton();
			assertFalse(ui.questsButton.isEnabled());
		}
	}
}
