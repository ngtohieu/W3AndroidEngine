package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Array;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.TextJustify;
import com.etheller.warsmash.parsers.fdf.frames.AbstractRenderableFrame;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CLeaderboard;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CMultiboard;

/** The boards of a map are off the screen while a cinematic has the interface hidden, and back after it. */
class BoardsInCinematicsTest {
	private final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
	private final GameUI root = TestObjects.allocate(GameUI.class);
	private final MeleeUICinematics cinematics = new MeleeUICinematics(this.ui);
	private final MeleeUIMessages messages = new MeleeUIMessages(this.ui);
	private final MeleeUIMultiboard multiboard = new MeleeUIMultiboard(this.ui);
	private final SimpleFrame multiboardFrame = new SimpleFrame("Multiboard", this.root);
	private final SimpleFrame leaderboardFrame = new SimpleFrame("Leaderboard", this.root);

	BoardsInCinematicsTest() {
		TestObjects.set(this.root, "renderBounds", new Rectangle(0, 0, 1600, 1200));
		TestObjects.set(this.root, "childFrames", new ArrayList<>());
		TestObjects.set(this.root, "glyphLayout", new GlyphLayout());
		TestObjects.set(this.root, "nameToFrame", new HashMap<>());
		TestObjects.set(this.root, "namedByContext", new HashMap<>());
		TestObjects.set(this.ui, "rootFrame", this.root);
		TestObjects.set(this.ui, "uiViewport", new HudViewport(1600, 1200, new OrthographicCamera()));
		TestObjects.set(this.ui, "war3MapViewer", TestObjects.allocate(War3MapViewer.class));
		TestObjects.set(this.ui, "cinematics", this.cinematics);
		TestObjects.set(this.ui, "messages", this.messages);
		TestObjects.set(this.ui, "multiboard", this.multiboard);
		TestObjects.set(this.ui, "teamResources", new MeleeUITeamResources(this.ui));
		TestObjects.set(this.multiboard, "boardFrame", this.multiboardFrame);
		TestObjects.set(this.multiboard, "titleBackdrop", new SimpleFrame("Title", this.multiboardFrame));
		TestObjects.set(this.multiboard, "bodyBackdrop", new SimpleFrame("Body", this.multiboardFrame));
		TestObjects.set(this.multiboard, "titleFrame", text());
		TestObjects.set(this.messages, "leaderboardFrame", this.leaderboardFrame);
		for (final String rows : new String[] { "leaderboardLabels", "leaderboardValues" }) {
			final StringFrame text = text();
			text.setVisible(false);
			TestObjects.set(this.messages, rows, text);
		}
		this.multiboardFrame.setVisible(false);
		this.leaderboardFrame.setVisible(false);
	}

	private StringFrame text() {
		final BitmapFont.BitmapFontData letters = new BitmapFont.BitmapFontData();
		return new StringFrame("text", this.root, Color.WHITE, TextJustify.LEFT, TextJustify.TOP,
				new BitmapFont(letters, Array.with(new TextureRegion()), true), "", Color.WHITE, Color.WHITE);
	}

	private void interfaceShown(final boolean shown, final float fadeRate) {
		TestObjects.set(this.cinematics, "interfaceShown", shown);
		TestObjects.set(this.cinematics, "interfaceFadeRate", fadeRate);
	}

	private void leaderboardFrame() {
		TestObjects.call(this.messages, "showLeaderboard", new Class<?>[0]);
	}

	private static CMultiboard board() {
		final CMultiboard board = new CMultiboard();
		board.setDisplayed(true);
		return board;
	}

	@Test
	void theMultiboardGoesAtTheStartOfTheFadeAndComesBack() {
		final CMultiboard board = board();
		this.multiboard.update(board);
		assertTrue(this.multiboard.isShowing());
		TestObjects.set(this.multiboard, "localMinimized", true);

		interfaceShown(false, -0.5f);
		this.multiboard.update(board);
		assertFalse(this.multiboard.isShowing(), "at the start of the fade");
		interfaceShown(false, 0);
		board.setTitle("changed");
		this.multiboard.update(board);
		assertFalse(this.multiboard.isShowing(), "a change of the board does not show it");

		interfaceShown(true, 0.5f);
		this.multiboard.update(board);
		assertTrue(this.multiboard.isShowing(), "with the interface");
		assertSame(board, this.multiboard.getShownBoard());
		assertTrue((Boolean) TestObjects.get(this.multiboard, "localMinimized"), "as the player left it");
	}

	@Test
	void aBoardThePlayerMinimizedIsMinimizedInALoadedGame() {
		interfaceShown(true, 0);
		final CMultiboard board = board();
		this.multiboard.update(board);
		assertNull(this.multiboard.getSwitchedBoard(), "as the script set it");
		TestObjects.set(this.multiboard, "localMinimized", true);

		final BoardsInCinematicsTest loaded = new BoardsInCinematicsTest();
		loaded.interfaceShown(false, 0);
		loaded.multiboard.restoreSwitchedBoard(this.multiboard.getSwitchedBoard());
		loaded.multiboard.update(board);
		assertSame(board, loaded.multiboard.getSwitchedBoard(), "saved again before the board was drawn");
		loaded.interfaceShown(true, 0);
		loaded.multiboard.update(board);
		assertTrue((Boolean) TestObjects.get(loaded.multiboard, "localMinimized"));
		assertSame(board, loaded.multiboard.getSwitchedBoard());
		board.setMinimized(true);
		loaded.multiboard.update(board);
		assertTrue((Boolean) TestObjects.get(loaded.multiboard, "localMinimized"), "the script sets it again");
		assertNull(loaded.multiboard.getSwitchedBoard());
		loaded.multiboard.update(board());
		assertFalse((Boolean) TestObjects.get(loaded.multiboard, "localMinimized"), "another board");
	}

	@Test
	void aBoardShownInACinematicWaitsForItsEnd() {
		interfaceShown(false, 0);
		final CMultiboard board = board();
		this.multiboard.update(board);
		assertFalse(this.multiboard.isShowing());
		interfaceShown(true, 0);
		this.multiboard.update(board);
		assertTrue(this.multiboard.isShowing());
	}

	@Test
	void theLeaderboardGoesAtTheStartOfTheFadeAndComesBack() {
		TestObjects.set(this.messages, "shownLeaderboard", TestObjects.allocate(CLeaderboard.class));
		leaderboardFrame();
		assertTrue(this.leaderboardFrame.isVisible());
		interfaceShown(false, -0.5f);
		leaderboardFrame();
		assertFalse(this.leaderboardFrame.isVisible());
		interfaceShown(true, 0.5f);
		leaderboardFrame();
		assertTrue(this.leaderboardFrame.isVisible());
	}

	@Test
	void aLeaderboardAScriptHidStaysHiddenWhenItsFrameIsFreed() {
		TestObjects.set(this.messages, "shownLeaderboard", TestObjects.allocate(CLeaderboard.class));
		leaderboardFrame();
		((AbstractRenderableFrame) this.leaderboardFrame).setScriptHidden(true);
		interfaceShown(false, 0);
		leaderboardFrame();
		((AbstractRenderableFrame) this.leaderboardFrame).setScriptHidden(false);
		assertFalse(this.leaderboardFrame.isVisible());
	}
}
