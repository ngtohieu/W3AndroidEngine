package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.parsers.fdf.frames.SimpleFrame;
import com.etheller.warsmash.parsers.fdf.frames.SpriteFrame;
import com.etheller.warsmash.parsers.fdf.frames.StringFrame;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3iFlags;
import com.etheller.warsmash.testing.ScreenlessGameUI;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer;

/** The text under the clock tells of a new upkeep level. */
class UpkeepNoticeTest {
	private static final int PLAYER = 2;
	private static final long START = 1000;

	private final ScreenlessGameUI root = new ScreenlessGameUI(Collections.emptyMap());
	private final MeleeUI ui = TestObjects.allocate(MeleeUI.class);
	private final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
	private final UpkeepNotice notice = new UpkeepNotice(this.ui);

	@BeforeEach
	void setUp() {
		final DataTable numbers = new DataTable(null);
		final Element heights = new Element("FontHeights", numbers);
		heights.setField("WorldFrameTopMessage", "0.024");
		numbers.put("FontHeights", heights);
		TestObjects.set(this.viewer, "miscData", numbers);
		TestObjects.set(this.viewer, "fastForwardTarget", -1);
		TestObjects.set(this.ui, "war3MapViewer", this.viewer);
		TestObjects.set(this.ui, "rootFrame", this.root.gameUI);
		final HudViewport viewport = new HudViewport(1600, 1200, new OrthographicCamera());
		TestObjects.set(this.ui, "uiViewport", viewport);
		final SimpleFrame console = new SimpleFrame("console", null);
		console.getRenderBounds().set(0, 0, 1600, 1200);
		TestObjects.set(this.ui, "consoleUI", console);
		final SpriteFrame clock = new SpriteFrame("clock", null, null, null);
		clock.setVisible(true);
		TestObjects.set(this.ui, "timeIndicator", clock);
		this.notice.create();
	}

	private StringFrame text() {
		return (StringFrame) TestObjects.get(this.notice, "text");
	}

	private String at(final int player, final int level, final long time) {
		this.notice.update(player, level, START + time);
		return text().isVisible() ? text().getText() : "";
	}

	@Test
	void aNewLevelIsToldAndFades() {
		assertEquals("", at(PLAYER, -1, 0));
		assertEquals("", at(PLAYER, 0, 0), "a game begins without one");
		assertEquals("UPKEEP_LOW", at(PLAYER, 1, 100));
		assertEquals(new Color(0xFFFF00FF), text().getColor());
		assertEquals(1200 - GameUI.convertY(this.ui.uiViewport, 0.048f), text().getFramePointY(FramePoint.TOP), 0.01f, "under the clock");
		assertEquals("UPKEEP_LOW", at(PLAYER, 1, 9000));
		assertEquals(1f, (float) TestObjects.get(text(), "alpha"));
		assertEquals("UPKEEP_LOW", at(PLAYER, 1, 9600));
		assertEquals(0.5f, (float) TestObjects.get(text(), "alpha"), 0.001f);
		assertEquals("", at(PLAYER, 1, 10200));
		assertEquals("UPKEEP_HIGH", at(PLAYER, 2, 20000));
		assertEquals(new Color(0xFF0000FF), text().getColor());
		assertEquals("UPKEEP_NONE", at(PLAYER, 0, 20100));
		assertEquals(new Color(0x00FF00FF), text().getColor());
		this.ui.timeIndicator.setVisible(false);
		assertEquals("", at(PLAYER, 0, 20200), "a script hides the interface");
	}

	@Test
	void aMeleeGameAndALoadedOneBeginWithoutIt() {
		final War3MapW3i map = TestObjects.allocate(War3MapW3i.class);
		TestObjects.set(map, "flags", War3MapW3iFlags.MELEE_MAP);
		TestObjects.set(this.viewer, "lastLoadedMapInformation", map);
		assertEquals("", at(PLAYER, -1, 0));
		assertEquals("", at(PLAYER, 1, 50));
		assertEquals("UPKEEP_HIGH", at(PLAYER, 2, 100));
	}

	@Test
	void anotherPlayersViewTellsNothing() {
		assertEquals("", at(PLAYER, 1, 0));
		assertEquals("", at(PLAYER + 1, 0, 100));
		assertFalse(text().isVisible());
		assertEquals("UPKEEP_LOW", at(PLAYER + 1, 1, 200));
		assertTrue(text().isVisible());
	}
}
