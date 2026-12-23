package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.GlueButtonFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.InterfaceStage;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.dialog.CTimerDialog;

/** Every native of the multiboards, leaderboards and timer dialogs, with the values a script should not hand over too. */
class BoardNativesTest {
	private static final List<String> MULTIBOARD = Arrays.asList("MultiboardDisplay multiboard boolean",
			"MultiboardMinimize multiboard boolean", "MultiboardSetTitleText multiboard string",
			"MultiboardSetTitleTextColor multiboard color color color color",
			"MultiboardSetColumnCount multiboard integer", "MultiboardSetRowCount multiboard integer",
			"IsMultiboardDisplayed multiboard", "IsMultiboardMinimized multiboard", "MultiboardGetTitleText multiboard",
			"MultiboardGetRowCount multiboard", "MultiboardGetColumnCount multiboard",
			"MultiboardSetItemsStyle multiboard boolean boolean", "MultiboardSetItemsValue multiboard string",
			"MultiboardSetItemsValueColor multiboard color color color color",
			"MultiboardSetItemsWidth multiboard real", "MultiboardSetItemsIcon multiboard string",
			"MultiboardGetItem multiboard integer integer", "MultiboardSetItemStyle multiboarditem boolean boolean",
			"MultiboardSetItemValue multiboarditem string",
			"MultiboardSetItemValueColor multiboarditem color color color color",
			"MultiboardSetItemWidth multiboarditem real", "MultiboardSetItemIcon multiboarditem string",
			"MultiboardSuppressDisplay boolean", "MultiboardClear multiboard");
	private static final List<String> LEADERBOARD = Arrays.asList("LeaderboardDisplay leaderboard boolean",
			"LeaderboardAddItem leaderboard string integer player", "IsLeaderboardDisplayed leaderboard",
			"LeaderboardGetItemCount leaderboard", "LeaderboardSetSizeByItemCount leaderboard integer",
			"LeaderboardSortItemsByValue leaderboard boolean", "LeaderboardSortItemsByPlayer leaderboard boolean",
			"LeaderboardSortItemsByLabel leaderboard boolean", "LeaderboardHasPlayerItem leaderboard player",
			"LeaderboardGetPlayerIndex leaderboard player", "LeaderboardSetLabel leaderboard string",
			"LeaderboardGetLabelText leaderboard", "PlayerSetLeaderboard player leaderboard",
			"PlayerGetLeaderboard player", "LeaderboardSetLabelColor leaderboard color color color color",
			"LeaderboardSetValueColor leaderboard color color color color",
			"LeaderboardSetStyle leaderboard boolean boolean boolean boolean",
			"LeaderboardSetItemValue leaderboard integer integer", "LeaderboardSetItemLabel leaderboard integer string",
			"LeaderboardSetItemStyle leaderboard integer boolean boolean boolean",
			"LeaderboardSetItemLabelColor leaderboard integer color color color color",
			"LeaderboardSetItemValueColor leaderboard integer color color color color",
			"LeaderboardRemoveItem leaderboard integer", "LeaderboardRemovePlayerItem leaderboard player",
			"LeaderboardClear leaderboard");
	private static final List<String> TIMER_DIALOG = Arrays.asList("CreateTimerDialog timer",
			"TimerDialogDisplay timerdialog boolean", "TimerDialogSetTitle timerdialog string",
			"TimerDialogSetTitleColor timerdialog color color color color",
			"TimerDialogSetTimeColor timerdialog color color color color", "TimerDialogSetSpeed timerdialog real",
			"TimerDialogSetRealTimeRemaining timerdialog real", "IsTimerDialogDisplayed timerdialog");

	private final InterfaceStage stage = new InterfaceStage(1600, 1200, 1);
	private final StagedNatives natives = new StagedNatives(this.stage);
	private final CMultiboard board = this.natives.make("CreateMultiboard");
	private final CMultiboard goneBoard = this.natives.make("CreateMultiboard");
	private final CLeaderboard leaderboard = this.natives.make("CreateLeaderboard");
	private final CLeaderboard goneLeaderboard = this.natives.make("CreateLeaderboard");
	private final CTimerDialog timerDialog = this.natives.make("CreateTimerDialog", (Object) null);
	private final CTimerDialog goneTimerDialog = this.natives.make("CreateTimerDialog", (Object) null);

	@AfterEach
	void close() {
		this.stage.close();
	}

	private void call(final String name, final Object... arguments) {
		this.natives.callValue(name, arguments);
	}

	private boolean isShown(final String frame) {
		return (this.stage.root.getFrameByName(frame, 0) != null)
				&& this.stage.root.getFrameByName(frame, 0).isVisible();
	}

	@Test
	void noValueFailsAndADestroyedOneIsNone() {
		call("MultiboardSetRowCount", this.board, 2);
		call("MultiboardSetColumnCount", this.board, 2);
		call("MultiboardSetRowCount", this.goneBoard, 2);
		call("MultiboardSetColumnCount", this.goneBoard, 2);
		final CMultiboard.ItemHandle item = this.natives.make("MultiboardGetItem", this.board, 1, 1);
		final CMultiboard.ItemHandle outside = this.natives.make("MultiboardGetItem", this.board, 100, -1);
		final CMultiboard.ItemHandle released = this.natives.make("MultiboardGetItem", this.board, 0, 0);
		final CMultiboard.ItemHandle ofGone = this.natives.make("MultiboardGetItem", this.goneBoard, 0, 0);
		call("MultiboardReleaseItem", released);
		call("DestroyMultiboard", this.goneBoard);
		call("DestroyLeaderboard", this.goneLeaderboard);
		call("DestroyTimerDialog", this.goneTimerDialog);
		final int goneVersion = this.goneBoard.getVersion();
		final int goneLeaderboardVersion = this.goneLeaderboard.getVersion();

		final Map<String, List<Object>> values = new HashMap<>();
		values.put("multiboard", Arrays.asList(null, this.goneBoard, this.board));
		values.put("multiboarditem", Arrays.asList(null, released, ofGone, outside, item));
		values.put("leaderboard", Arrays.asList(null, this.goneLeaderboard, this.leaderboard));
		values.put("timerdialog", Arrays.asList(null, this.goneTimerDialog, this.timerDialog));
		values.put("timer", Collections.singletonList(null));
		values.put("player", Arrays.asList(null, this.natives.players.get(0), this.natives.players.get(3)));
		values.put("boolean", Arrays.asList(true, false, true));
		values.put("integer", Arrays.asList(Integer.MIN_VALUE, -1, 0, 1, 40));
		values.put("color", Arrays.asList(-1, 0, 255, 300));
		values.put("real", Arrays.asList(-1e9, -1.0, 0.0, 0.05, 1e9));
		values.put("string", Arrays.asList(new StringJassValue(null), "", "|cffff00", "|n", "|cffff0000Red|r and more|n",
				"icon.blp", "a text that is longer than any of the columns and the boards are wide"));
		final Map<String, String> failures = new TreeMap<>();
		for (final List<String> signatures : Arrays.asList(MULTIBOARD, LEADERBOARD, TIMER_DIALOG)) {
			failures.putAll(this.natives.callAll(signatures, values, this.stage::frame));
		}
		assertEquals(Collections.emptyMap(), failures);
		assertEquals(goneVersion, this.goneBoard.getVersion(), "a destroyed board does not change");
		assertEquals(goneLeaderboardVersion, this.goneLeaderboard.getVersion(), "a destroyed board does not change");
		assertFalse(this.goneTimerDialog.isDisplayed());
	}

	@Test
	void aReleasedItemWritesNoMore() {
		call("MultiboardSetRowCount", this.board, 1);
		call("MultiboardSetColumnCount", this.board, 1);
		final CMultiboard.ItemHandle item = this.natives.make("MultiboardGetItem", this.board, 0, 0);
		call("MultiboardSetItemValue", item, "kept");
		call("MultiboardReleaseItem", item);
		call("MultiboardSetItemValue", item, "lost");
		assertEquals("kept", this.board.getItem(0, 0).value);
	}

	@Test
	void aDestroyedBoardIsOffTheScreenAndStaysOff() {
		call("MultiboardDisplay", this.board, true);
		this.stage.frame();
		assertTrue(isShown("Multiboard"));
		call("DestroyMultiboard", this.board);
		call("MultiboardDisplay", this.board, true);
		this.stage.frame();
		assertFalse(isShown("Multiboard"));

		call("LeaderboardDisplay", this.leaderboard, true);
		assertTrue(isShown("Leaderboard"));
		call("DestroyLeaderboard", this.leaderboard);
		call("LeaderboardDisplay", this.leaderboard, true);
		assertFalse(isShown("Leaderboard"));

		call("TimerDialogDisplay", this.timerDialog, true);
		assertTrue(this.timerDialog.getFrame().isVisible());
		call("DestroyTimerDialog", this.timerDialog);
		call("TimerDialogDisplay", this.timerDialog, true);
		assertFalse(this.timerDialog.getFrame().isVisible());
	}

	@Test
	void hidingOrDestroyingAnotherLeaderboardLeavesTheShownOne() {
		call("LeaderboardDisplay", this.leaderboard, true);
		call("LeaderboardDisplay", this.goneLeaderboard, false);
		assertTrue(isShown("Leaderboard"));
		call("DestroyLeaderboard", this.goneLeaderboard);
		assertTrue(isShown("Leaderboard"));
		call("LeaderboardDisplay", this.leaderboard, false);
		assertFalse(isShown("Leaderboard"));
	}

	@Test
	void aPlayersLeaderboardIsNoneOnceItIsDestroyed() {
		call("PlayerSetLeaderboard", this.natives.players.get(1), this.leaderboard);
		assertEquals(this.leaderboard, this.natives.make("PlayerGetLeaderboard", this.natives.players.get(1)));
		call("DestroyLeaderboard", this.leaderboard);
		assertNull(this.natives.make("PlayerGetLeaderboard", this.natives.players.get(1)));
	}

	@Test
	void whatTheScriptReadsOfATimerDialogIsWhatItAskedFor() {
		call("TimerDialogDisplay", this.timerDialog, true);
		((AbstractRenderableFrame) this.timerDialog.getFrame()).setScriptHidden(true);
		assertEquals(StagedNatives.value(true).toString(), this.natives.read("IsTimerDialogDisplayed", this.timerDialog));
	}

	@Test
	void aTimerDialogShowsTheDigitsOfTheGamesFontInEveryLanguage() {
		final Locale before = Locale.getDefault();
		try {
			Locale.setDefault(Locale.forLanguageTag("ar-EG"));
			call("TimerDialogDisplay", this.timerDialog, true);
			this.timerDialog.update(this.stage.root, 3723);
			assertEquals("01:02:03", ((StringFrame) TestObjects.get(this.timerDialog, "valueFrame")).getText());
		}
		finally {
			Locale.setDefault(before);
		}
	}

	/** The board one player's machine shows is the only thing that differs: what the scripts read of it is not asked. */
	@Test
	void whatIsOnTheScreenChangesNothingAScriptReads() {
		call("MultiboardSetRowCount", this.board, 3);
		call("MultiboardSetColumnCount", this.board, 2);
		call("MultiboardDisplay", this.board, true);
		final int version = this.board.getVersion();
		this.stage.frame();
		((GlueButtonFrame) this.stage.root
				.getFrameByName("MultiboardMinimizeButton", 0)).onClick(0);
		this.stage.frame();
		assertEquals(version, this.board.getVersion());
		assertEquals(StagedNatives.value(false).toString(), this.natives.read("IsMultiboardMinimized", this.board));
	}

	@Test
	void aBoardOfBillionsOfRowsAndColumnsTakesNoTime() {
		assertTimeoutPreemptively(Duration.ofSeconds(20), () -> {
			for (final int huge : new int[] { 100000, Integer.MAX_VALUE }) {
				call("MultiboardSetRowCount", this.board, huge);
				call("MultiboardSetColumnCount", this.board, huge);
				call("MultiboardSetItemsValue", this.board, "x");
				call("MultiboardClear", this.board);
				call("MultiboardSetColumnCount", this.board, huge);
				call("MultiboardSetRowCount", this.board, huge);
				assertTrue((this.board.getRowCount() * this.board.getColumnCount()) <= (1 << 17));
				// a script that then gives it a sane size gets it
				call("MultiboardSetRowCount", this.board, 3);
				call("MultiboardSetColumnCount", this.board, 5);
				call("MultiboardSetRowCount", this.board, 40);
				assertEquals(5, this.board.getColumnCount());
				assertEquals(40, this.board.getRowCount());
				call("MultiboardClear", this.board);
			}
		});
	}

	@Test
	void aBoardAsLargeAsTheOriginalWasSeenToTakeKeepsItsSize() {
		call("MultiboardSetRowCount", this.board, 300);
		call("MultiboardSetColumnCount", this.board, 300);
		assertEquals(300, this.board.getRowCount());
		assertEquals(300, this.board.getColumnCount());
	}

	@Test
	void rowsFarBelowTheScreenAndEmptyCellsGetNoFrames() {
		call("MultiboardDisplay", this.board, true);
		call("MultiboardSetColumnCount", this.board, 3);
		call("MultiboardSetRowCount", this.board, 5000);
		this.stage.frame();
		assertNull(this.stage.root.getFrameByName("SmashMultiboardCell0", 0));
		call("MultiboardSetItemsValue", this.board, "x");
		this.stage.frame();
		assertTrue(isShown("SmashMultiboardCell0"));
		assertTrue(isShown("SmashMultiboardCell120"));
		assertNull(this.stage.root.getFrameByName("SmashMultiboardCell3000", 0));
		call("MultiboardSetItemsValue", this.board, "");
		this.stage.frame();
		assertFalse(isShown("SmashMultiboardCell0"));
	}
}
