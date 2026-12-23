package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Gdx2DPixmap;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderFogGhost;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;

/** The sizes, places, colours and order of what the minimap draws. */
class MeleeUIMinimapIconsTest {
	private static final int VISIBLE = UnitFrameState.VISIBLE_TO_LOCAL;
	private static final int BUILDING = UnitFrameState.BUILDING;
	private static final int HERO = UnitFrameState.HERO;
	private static final int LOCAL_PLAYER = 0;
	private static final int OTHER_PLAYER = 1;
	private static final int NEUTRAL_PASSIVE = 3;
	/** The picture is 256 pixels a side, so one of them is 2 wide here and 1 high. */
	private static final Rectangle MINIMAP = new Rectangle(10, 20, 512, 256);

	private final Texture terrain = texture();
	private final Texture fog = texture();
	private final Texture white = texture();
	private final Texture[] teamColors = { texture(), texture() };
	private final Texture mine = texture();
	private final Texture neutral = texture();
	private final Texture hero = texture();
	private final Texture plain = texture();
	private Drawings drawings;
	private final SimFrame frame = new SimFrame();
	private final List<RenderUnit> units = new ArrayList<>();
	private final List<RenderFogGhost> ghosts = new ArrayList<>();
	private MeleeUIMinimap minimap;

	private static Texture texture() {
		return TestObjects.allocate(Texture.class);
	}

	private static final class Drawing {
		private Texture texture;
		private float x;
		private float y;
		private float width;
		private float height;
		private float[] color;
	}

	/** The fog's picture on the graphics card: counts how often it is sent there. */
	private static final class SentTexture extends Texture {
		private int sent;

		private SentTexture() {
			super((String) null);
		}

		@Override
		public void draw(final Pixmap pixmap, final int x, final int y) {
			this.sent++;
		}
	}

	/** A batch that only keeps what it is given. */
	private static final class Drawings extends SpriteBatch {
		private List<Drawing> made;
		private float[] now;

		@Override
		public void setColor(final Color tint) {
			this.now = new float[] { tint.r, tint.g, tint.b, tint.a };
		}

		@Override
		public void setColor(final float r, final float g, final float b, final float a) {
			this.now = new float[] { r, g, b, a };
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float width, final float height) {
			final Drawing drawing = new Drawing();
			drawing.texture = texture;
			drawing.x = x;
			drawing.y = y;
			drawing.width = width;
			drawing.height = height;
			drawing.color = this.now;
			this.made.add(drawing);
		}

		@Override
		public void draw(final Texture texture, final float x, final float y, final float originX, final float originY,
				final float width, final float height, final float scaleX, final float scaleY, final float rotation,
				final int srcX, final int srcY, final int srcWidth, final int srcHeight, final boolean flipX,
				final boolean flipY) {
			draw(texture, x, y, width, height);
		}
	}

	@BeforeEach
	void setUp() {
		this.drawings = TestObjects.allocate(Drawings.class);
		this.drawings.made = new ArrayList<>();
		this.drawings.now = new float[] { 1, 1, 1, 1 };
	}

	private void map(final int tilesX, final int tilesY) {
		this.minimap = new MeleeUIMinimap(new Rectangle(MINIMAP), new Rectangle(0, 0, tilesX * 128, tilesY * 128),
				this.terrain, this.teamColors,
				new Texture[] { this.mine, this.neutral, this.hero, this.mine, this.mine, this.plain });
		this.minimap.setInterfaceUnit(1000, 2000);
		this.minimap.setMaskedAreasPartiallyVisible(true);
		TestObjects.set(this.minimap, "lineTexture", this.white);
		// The fog's own picture is not filled here: nothing is due for a while.
		final Gdx2DPixmap pixels = TestObjects.allocate(Gdx2DPixmap.class);
		TestObjects.set(pixels, "width", tilesX);
		TestObjects.set(pixels, "height", tilesY);
		final Pixmap pixmap = TestObjects.allocate(Pixmap.class);
		TestObjects.set(pixmap, "pixmap", pixels);
		TestObjects.set(this.minimap, "fogPixmap", pixmap);
		TestObjects.set(this.minimap, "fogTexture", this.fog);
		TestObjects.set(this.minimap, "fogRefreshedMillis", Long.MAX_VALUE / 2);
		final PresentationClock clock = (PresentationClock) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { PresentationClock.class },
				(proxy, method, args) -> "frameBefore".equals(method.getName()) ? this.frame : null);
		final UiFrameState state = new UiFrameState();
		state.playersWritten = true;
		for (int i = 0; i < UiFrameState.PLAYER_SLOTS; i++) {
			state.playerColor[i] = i;
		}
		final UiFrameSource source = new UiFrameSource(null);
		TestObjects.set(source, "presentedCopy", state);
		TestObjects.set(source, "presentedAny", true);
		this.minimap.setFrameSource(() -> clock, () -> source);
	}

	private void unit(final int flags, final int player, final int landmark, final float x, final float y) {
		final UnitFrameState rows = this.frame.units;
		final int row = rows.addRow();
		rows.handle[row] = row + 1;
		rows.serial[row] = 7;
		rows.flags[row] = flags;
		rows.teamPlayer[row] = player;
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "handleId", row + 1);
		TestObjects.set(unit, "creationSerial", 7);
		final RenderUnit peer = TestObjects.allocate(RenderUnit.class);
		TestObjects.set(peer, "simulationUnit", unit);
		TestObjects.set(peer, "frameMode", true);
		TestObjects.set(peer, "frameLandmark", landmark);
		TestObjects.set(peer, "location", new float[] { x, y, 0 });
		this.units.add(peer);
	}

	private void ghost(final int player, final int landmark, final float x, final float y) {
		final RenderFogGhost ghost = TestObjects.allocate(RenderFogGhost.class);
		TestObjects.set(ghost, "fakePlayerIndex", player);
		TestObjects.set(ghost, "minimapLandmarkKind", landmark);
		TestObjects.set(ghost, "x", x);
		TestObjects.set(ghost, "y", y);
		this.ghosts.add(ghost);
	}

	private void render() {
		render(TestObjects.allocate(CPlayerFogOfWar.class));
	}

	private void render(final CPlayerFogOfWar fogOfWar) {
		final PathingGrid grid = TestObjects.allocate(PathingGrid.class);
		TestObjects.set(grid, "centerOffset", new float[2]);
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "players", new ArrayList<>(Collections.nCopies(NEUTRAL_PASSIVE + 1, null)));
		TestObjects.set(game, "fogEnabled", true);
		TestObjects.set(game, "fogMaskEnabled", true);
		this.minimap.render(game, this.drawings, this.units, this.ghosts, grid, fogOfWar,
				TestObjects.allocate(CPlayer.class));
	}

	private Drawing only(final Texture texture) {
		Drawing found = null;
		for (final Drawing drawing : this.drawings.made) {
			if (drawing.texture == texture) {
				assertNull(found, "drawn twice");
				found = drawing;
			}
		}
		assertTrue(found != null, "not drawn");
		return found;
	}

	private int place(final Texture texture) {
		return this.drawings.made.indexOf(only(texture));
	}

	private static void assertSize(final float share, final Drawing drawing) {
		assertEquals(MINIMAP.width * share, drawing.width, 1e-3f);
		assertEquals(MINIMAP.height * share, drawing.height, 1e-3f);
	}

	@Test
	void unitsBuildingsAndIconsKeepTheirShareOfTheMinimapOnAnyMap() {
		for (final int tiles : new int[] { 64, 128 }) {
			setUp();
			this.units.clear();
			this.frame.units.clear();
			map(tiles, tiles);
			unit(VISIBLE, LOCAL_PLAYER, RenderUnit.LANDMARK_NONE, 4000, 4000);
			unit(VISIBLE | BUILDING, OTHER_PLAYER, RenderUnit.LANDMARK_NONE, 4000, 4000);
			unit(VISIBLE | BUILDING, NEUTRAL_PASSIVE, RenderUnit.LANDMARK_GOLD_MINE, 4000, 4000);
			unit(VISIBLE | BUILDING, NEUTRAL_PASSIVE, RenderUnit.LANDMARK_NEUTRAL_BUILDING, 4000, 4000);
			render();
			assertSize(1 / 64f, only(this.plain));
			assertSize(1 / 32f, only(this.teamColors[1]));
			assertSize(1 / 16f, only(this.mine));
			assertSize(1 / 16f, only(this.neutral));
		}
	}

	@Test
	void aHeroIsLargerOnASmallerMap() {
		final int[] tiles = { 64, 128, 256 };
		final float[] sides = { 0.016f, 0.008f, 0.004f };
		for (int i = 0; i < tiles.length; i++) {
			setUp();
			this.units.clear();
			this.frame.units.clear();
			map(tiles[i], tiles[i]);
			unit(VISIBLE | HERO, LOCAL_PLAYER, RenderUnit.LANDMARK_NONE, 4000, 4000);
			render();
			assertEquals(1000 * sides[i], only(this.hero).width, 1e-3f);
			assertEquals(2000 * sides[i], only(this.hero).height, 1e-3f);
		}
	}

	@Test
	void aHeroHasItsPlayersColour() {
		map(128, 128);
		unit(VISIBLE | HERO, OTHER_PLAYER, RenderUnit.LANDMARK_NONE, 4000, 4000);
		render();
		final float[] color = only(this.hero).color;
		assertArrayEquals(new float[] { 0, 0x42 / 255f, 1 }, new float[] { color[0], color[1], color[2] });
	}

	@Test
	void heroesFadeInAndOutAtAnEvenPaceInTwoSeconds() {
		assertEquals(0f, MeleeUIMinimap.heroAlpha(6000), 1e-6f);
		assertEquals(0.5f, MeleeUIMinimap.heroAlpha(6500), 1e-6f);
		assertEquals(1f, MeleeUIMinimap.heroAlpha(7000), 1e-6f);
		assertEquals(0.5f, MeleeUIMinimap.heroAlpha(7500), 1e-6f);
		assertEquals(0f, MeleeUIMinimap.heroAlpha(8000), 1e-6f);
	}

	@Test
	void aDotStandsOnTheMiddleOfItsTile() {
		map(128, 128);
		unit(VISIBLE, OTHER_PLAYER, RenderUnit.LANDMARK_NONE, (30 * 128) + 1, (40 * 128) + 127);
		render();
		final Drawing dot = only(this.teamColors[1]);
		assertEquals(MINIMAP.x + (30.5f * 4), dot.x + (dot.width / 2), 1e-3f);
		assertEquals(MINIMAP.y + (40.5f * 2), dot.y + (dot.height / 2), 1e-3f);
	}

	@Test
	void anIconAtTheEdgeOfTheMapStaysInside() {
		map(128, 128);
		unit(VISIBLE | BUILDING, NEUTRAL_PASSIVE, RenderUnit.LANDMARK_GOLD_MINE, 10, (128 * 128) - 10);
		render();
		final Drawing icon = only(this.mine);
		assertEquals(MINIMAP.x, icon.x, 1e-3f);
		assertEquals(MINIMAP.y + MINIMAP.height, icon.y + icon.height, 1e-3f);
	}

	@Test
	void aMapsOwnIconStaysInsideTooWhereAFrameStandsRoundTheMinimap() {
		for (final boolean inside : new boolean[] { false, true }) {
			for (final float edge : new float[] { 1, (128 * 128) - 1 }) {
				setUp();
				map(128, 128);
				final ScriptMinimapIcon icon = new ScriptMinimapIcon(edge, edge, null, 255, 255, 255, "own.blp", 7);
				this.minimap.setAltIconSource(() -> null, path -> this.plain);
				this.minimap.setScriptIconSource(() -> new ArrayList<>(Collections.singletonList(icon)));
				this.minimap.setObserverView(true);
				this.minimap.setKeepIconsInside(inside);
				render();
				final Drawing drawn = only(this.plain);
				assertEquals(inside, (drawn.x >= MINIMAP.x) && (drawn.y >= MINIMAP.y)
						&& ((drawn.x + drawn.width) <= (MINIMAP.x + MINIMAP.width))
						&& ((drawn.y + drawn.height) <= (MINIMAP.y + MINIMAP.height)));
			}
		}
	}

	@Test
	void anIconOnAUnitWaitsForTheFirstFrameThatHasTheUnit() {
		map(128, 128);
		final CUnit unit = TestObjects.allocate(CUnit.class);
		TestObjects.set(unit, "handleId", 1);
		TestObjects.set(unit, "creationSerial", 7);
		final ScriptMinimapIcon icon = new ScriptMinimapIcon(0, 0, unit, 255, 255, 255, "own.blp", 7);
		this.minimap.setAltIconSource(() -> null, path -> this.plain);
		this.minimap.setScriptIconSource(() -> new ArrayList<>(Collections.singletonList(icon)));
		this.minimap.setObserverView(true);
		render();
		assertFalse(this.drawings.made.stream().anyMatch(drawing -> drawing.texture == this.plain),
				"no frame says yet where the unit is");
		unit(VISIBLE, OTHER_PLAYER, RenderUnit.LANDMARK_NONE, 0, 0);
		this.frame.units.x[0] = 64 * 128;
		this.frame.units.y[0] = 64 * 128;
		render();
		final Drawing drawn = only(this.plain);
		assertEquals(MINIMAP.x + (MINIMAP.width / 2), drawn.x + (drawn.width / 2), 1e-3f);
		this.frame.units.clear();
		this.drawings.made.clear();
		render();
		assertEquals(drawn.x, only(this.plain).x, "it stays where the unit was last");
	}

	@Test
	void aPictureAScriptComesBackToIsLoadedOnce() {
		map(128, 128);
		final List<String> loaded = new ArrayList<>();
		final String[] shown = new String[1];
		this.minimap.setAltIconSource(() -> shown[0], path -> {
			loaded.add(path);
			return path.contains("none") ? null : this.plain;
		});
		this.minimap.setTerrainTextureSource(() -> shown[0]);
		unit(VISIBLE | UnitFrameState.ALT_MINIMAP_ICON, OTHER_PLAYER, RenderUnit.LANDMARK_NONE, 4000, 4000);
		for (int i = 0; i < 9; i++) {
			shown[0] = new String[] { "day.blp", "night.blp", "none.blp" }[i % 3];
			this.drawings.made.clear();
			render();
			assertEquals(i % 3 == 2 ? this.terrain : this.plain, this.drawings.made.get(0).texture);
		}
		assertEquals(Arrays.asList("day.blp", "night.blp", "none.blp"), loaded);
	}

	@Test
	void whatIsNotInSightLiesUnderTheFog() {
		map(128, 128);
		unit(VISIBLE | HERO, LOCAL_PLAYER, RenderUnit.LANDMARK_NONE, 4000, 4000);
		unit(VISIBLE | BUILDING, NEUTRAL_PASSIVE, RenderUnit.LANDMARK_GOLD_MINE, 4000, 4000);
		unit(BUILDING, NEUTRAL_PASSIVE, RenderUnit.LANDMARK_NEUTRAL_BUILDING, 4000, 4000);
		unit(VISIBLE, LOCAL_PLAYER, RenderUnit.LANDMARK_NONE, 4000, 4000);
		ghost(OTHER_PLAYER, RenderUnit.LANDMARK_NONE, 4000, 4000);
		render();
		assertTrue(place(this.terrain) < place(this.plain));
		assertTrue(place(this.plain) < place(this.teamColors[1]));
		assertTrue(place(this.teamColors[1]) < place(this.fog));
		assertTrue(place(this.fog) < place(this.neutral), "a neutral building stays bright out of sight");
		assertTrue(place(this.fog) < place(this.mine));
		assertTrue(place(this.mine) < place(this.hero));
		int frameLines = 0;
		for (int i = place(this.hero) + 1; i < this.drawings.made.size(); i++) {
			assertEquals(this.white, this.drawings.made.get(i).texture);
			frameLines++;
		}
		assertTrue(frameLines > 0, "the camera frame lies over the heroes");
		final Drawing remembered = only(this.teamColors[1]);
		assertSize(1 / 32f, remembered);
		assertArrayEquals(new float[] { 1, 1, 1, 1 }, remembered.color);
	}

	@Test
	void aRememberedMineKeepsItsIcon() {
		map(128, 128);
		ghost(NEUTRAL_PASSIVE, RenderUnit.LANDMARK_GOLD_MINE, 4000, 4000);
		render();
		assertSize(1 / 16f, only(this.mine));
		assertTrue(place(this.fog) < place(this.mine));
	}

	@Test
	void theLocalPlayersOwnAreWhite() {
		map(128, 128);
		unit(VISIBLE | BUILDING, LOCAL_PLAYER, RenderUnit.LANDMARK_NONE, 4000, 4000);
		unit(VISIBLE | BUILDING, OTHER_PLAYER, RenderUnit.LANDMARK_NONE, 6000, 4000);
		render();
		assertArrayEquals(new float[] { 1, 1, 1, 1 }, only(this.plain).color);
		assertEquals(1, this.drawings.made.stream().filter((drawing) -> drawing.texture == this.teamColors[1]).count());
	}

	@Test
	void aCritterHasNoDot() {
		map(128, 128);
		unit(VISIBLE, NEUTRAL_PASSIVE, RenderUnit.LANDMARK_NONE, 4000, 4000);
		render();
		assertEquals(0, this.drawings.made.stream().filter((drawing) -> drawing.texture == this.teamColors[1]).count());
		unit(VISIBLE | BUILDING, NEUTRAL_PASSIVE, RenderUnit.LANDMARK_NONE, 4000, 4000);
		render();
		assertSize(1 / 32f, only(this.teamColors[1]));
	}

	private int borderLines(final int tilesX, final int tilesY, final Color color) {
		setUp();
		map(tilesX, tilesY);
		this.minimap.setBorderColor(color);
		render();
		int lines = 0;
		for (int i = place(this.fog) + 1; i < this.drawings.made.size(); i++) {
			final Drawing drawing = this.drawings.made.get(i);
			if ((color != null) && (drawing.color[0] == color.r)) {
				lines++;
				assertEquals(tilesX > tilesY ? 2f : MINIMAP.height, drawing.height, 1e-3f);
				assertEquals(tilesX > tilesY ? MINIMAP.width : 4f, drawing.width, 1e-3f);
			}
		}
		return lines;
	}

	@Test
	void aMapThatIsNotSquareHasLinesAtItsLongSides() {
		final Color color = new Color(0.25f, 0.5f, 0.75f, 1);
		assertEquals(2, borderLines(128, 64, color));
		assertEquals(2, borderLines(64, 128, color));
		assertEquals(0, borderLines(128, 128, color));
		assertEquals(0, borderLines(128, 125, color));
		assertEquals(0, borderLines(128, 64, null));
	}

	@Test
	void theFogIsSentToTheGraphicsCardOnlyWhenItChanged() {
		map(2, 2);
		final SentTexture sent = TestObjects.allocate(SentTexture.class);
		TestObjects.set(this.minimap, "fogTexture", sent);
		final ByteBuffer pixels = ByteBuffer.allocate(2 * 2 * 4);
		TestObjects.set(TestObjects.get(TestObjects.get(this.minimap, "fogPixmap"), "pixmap"), "pixelPtr", pixels);
		final byte[] cells = { -1, -1, -1, -1, -1, -1, -1, -1, -1 };
		final CPlayerFogOfWar fogOfWar = TestObjects.allocate(CPlayerFogOfWar.class);
		TestObjects.set(fogOfWar, "width", 3);
		TestObjects.set(fogOfWar, "height", 3);
		TestObjects.set(fogOfWar, "fogOfWar", cells);
		refreshFog(fogOfWar);
		assertEquals(1, sent.sent);
		refreshFog(fogOfWar);
		assertEquals(1, sent.sent);
		cells[0] = 0;
		refreshFog(fogOfWar);
		assertEquals(2, sent.sent);
		assertEquals((byte) 0xFF, pixels.get(3));
		// the cell of the lower left corner is in the picture's last row
		assertEquals(0, pixels.get(11));
	}

	private void refreshFog(final CPlayerFogOfWar fogOfWar) {
		TestObjects.set(this.minimap, "fogRefreshedMillis", 0L);
		this.minimap.setMaskedAreasPartiallyVisible(false);
		render(fogOfWar);
	}
}
