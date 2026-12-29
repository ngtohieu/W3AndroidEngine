package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Gdx2DPixmap;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderFogGhost;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.Extrapolator;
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
	private Field currentOptions;
	private Object optionsBefore;

	/** The minimap asks for the colours of heroes; the options as they are without a file. */
	@BeforeEach
	void setOptions() throws ReflectiveOperationException {
		final Constructor<GameOptions> options = GameOptions.class.getDeclaredConstructor();
		options.setAccessible(true);
		this.currentOptions = GameOptions.class.getDeclaredField("current");
		this.currentOptions.setAccessible(true);
		this.optionsBefore = this.currentOptions.get(null);
		this.currentOptions.set(null, options.newInstance());
	}

	@AfterEach
	void restoreOptions() throws IllegalAccessException {
		this.currentOptions.set(null, this.optionsBefore);
	}

	private static Texture texture() {
		return TestObjects.allocate(Texture.class);
	}

	private static final class Drawing {
		private Drawing() {
		}

		private Drawing(final Rectangle place) {
			this.x = place.x;
			this.y = place.y;
			this.width = place.width;
			this.height = place.height;
		}

		private Texture texture;
		private float x;
		private float y;
		private float width;
		private float height;
		private float[] color;
		private float[] part;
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
		public void draw(final Texture texture, final float x, final float y, final float width, final float height,
				final float u, final float v, final float u2, final float v2) {
			draw(texture, x, y, width, height);
			this.made.get(this.made.size() - 1).part = new float[] { u, v, u2, v2 };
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
		TestObjects.set(peer, "handleId", row + 1);
		TestObjects.set(peer, "serial", 7);
		final Extrapolator.UnitPose pose = new Extrapolator.UnitPose();
		pose.row = row;
		TestObjects.set(peer, "pose", pose);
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

	private static Terrain ground(final int corners, final boolean[] blight) {
		final Terrain ground = TestObjects.allocate(Terrain.class);
		TestObjects.set(ground, "columns", corners);
		TestObjects.set(ground, "rows", corners);
		TestObjects.set(ground, "shownBlight", blight);
		ground.centerOffset = new float[] { -256, -128 };
		return ground;
	}

	@Test
	void blightThePlayerSawIsPaintedUnderTheUnitsAndTheFog() {
		map(4, 4);
		final int corners = 8;
		final boolean[] blight = new boolean[corners * corners];
		final Terrain ground = ground(corners, blight);
		this.minimap.setBlight(ground, new float[] { 0.25f, 0.5f, 0.75f });
		final SentTexture picture = TestObjects.allocate(SentTexture.class);
		final ByteBuffer bytes = ByteBuffer.allocate(corners * corners * 4);
		final Gdx2DPixmap pixels = TestObjects.allocate(Gdx2DPixmap.class);
		TestObjects.set(pixels, "pixelPtr", bytes);
		final Pixmap pixmap = TestObjects.allocate(Pixmap.class);
		TestObjects.set(pixmap, "pixmap", pixels);
		TestObjects.set(this.minimap, "blightPixmap", pixmap);
		TestObjects.set(this.minimap, "blightTexture", picture);
		unit(VISIBLE, LOCAL_PLAYER, RenderUnit.LANDMARK_NONE, 200, 200);
		render();
		assertEquals(0, picture.sent);
		for (final Drawing drawing : this.drawings.made) {
			assertTrue(drawing.texture != picture, "no blight, nothing painted");
		}

		blight[(1 * corners) + 2] = true;
		TestObjects.set(ground, "shownBlightChanges", 1);
		render();
		assertEquals(0, picture.sent, "not painted again at once, as units walking over blight uncover it bit by bit");
		TestObjects.set(this.minimap, "blightRefreshedMillis", 0L);
		render();
		render();
		assertEquals(1, picture.sent, "sent only after a change");
		this.drawings.made.clear();
		render();
		final Drawing painted = only(picture);
		assertArrayEquals(new float[] { 0.25f, 0.5f, 0.75f, 1f }, painted.color);
		// The map begins at the corner 2, 1 and ends at 6, 5; the picture's rows run top down.
		assertArrayEquals(new float[] { 2.5f / 8, 6.5f / 8, 6.5f / 8, 2.5f / 8 }, painted.part, 1e-6f);
		assertEquals(MINIMAP, new Rectangle(painted.x, painted.y, painted.width, painted.height));
		for (int row = 0; row < corners; row++) {
			for (int column = 0; column < corners; column++) {
				assertEquals((row == 6) && (column == 2) ? 255 : 0,
						bytes.get((((row * corners) + column) * 4) + 3) & 0xFF, column + " " + row);
			}
		}
		assertTrue(place(this.terrain) < place(picture));
		assertTrue(place(picture) < place(this.plain));
		assertTrue(place(picture) < place(this.fog));

		this.minimap.setTerrainVisible(false);
		this.drawings.made.clear();
		render();
		for (final Drawing drawing : this.drawings.made) {
			assertTrue(drawing.texture != picture, "the ground is not shown");
		}
	}

	@Test
	void theColorOfAPictureIsItsMeanByWhatIsCovered() {
		final ByteBuffer pixels = ByteBuffer.wrap(new byte[] { (byte) 255, 0, 0, (byte) 255, 0, 0, (byte) 255,
				(byte) 255, (byte) 255, (byte) 255, (byte) 255, 0 });
		assertArrayEquals(new float[] { 0.5f, 0f, 0.5f }, ImageUtils.meanColor(pixels, 3), 1e-6f);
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

	/** Every unit of the map is drawn every frame, and none is searched for: here a search would find nothing. */
	@Test
	void aUnitIsTakenFromTheRowItWasPlacedFrom() {
		map(128, 128);
		for (int i = 0; i < 5; i++) {
			unit(VISIBLE, OTHER_PLAYER, RenderUnit.LANDMARK_NONE, i * 1000, 0);
		}
		final int[] handles = this.frame.units.handle;
		for (int i = 0; i < 5; i++) {
			handles[i] = 100 - i;
			TestObjects.set(this.units.get(i), "handleId", 100 - i);
			TestObjects.set(this.units.get(i).getSimulationUnit(), "handleId", 100 - i);
		}
		render();
		assertEquals(5, this.drawings.made.stream().filter(drawing -> drawing.texture == this.teamColors[1]).count());
	}

	/** The units after one that is gone move up a row. */
	@Test
	void aUnitWhoseRowChangedIsStillFoundAndOneThatIsGoneIsNot() {
		map(128, 128);
		for (int i = 0; i < 5; i++) {
			unit(VISIBLE, OTHER_PLAYER, RenderUnit.LANDMARK_NONE, i * 1000, 0);
		}
		final int[] handles = this.frame.units.handle;
		System.arraycopy(handles, 2, handles, 1, 3);
		this.frame.units.count = 4;
		render();
		assertEquals(4, this.drawings.made.stream().filter(drawing -> drawing.texture == this.teamColors[1]).count());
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

	private static void assertPlace(final float x, final float y, final float width, final float height,
			final Drawing drawing) {
		assertArrayEquals(new float[] { x, y, width, height },
				new float[] { drawing.x, drawing.y, drawing.width, drawing.height }, 1e-3f);
	}

	@Test
	void theMinimapShowsWhatTheBoundsOfTheCameraAndTheirMarginsTakeIn() {
		map(128, 128);
		// 512 more at the sides and 256 above and below: the middle quarter of the map.
		this.minimap.setCameraBounds(new Rectangle(4096 + 512, 4096 + 256, 8192 - 1024, 8192 - 512));
		unit(VISIBLE, OTHER_PLAYER, RenderUnit.LANDMARK_NONE, 4096 + 64, 12288 - 64);
		unit(VISIBLE | HERO, OTHER_PLAYER, RenderUnit.LANDMARK_NONE, 4000, 8192);
		render();
		assertPlace(10, 20, 512, 256, only(this.terrain));
		assertArrayEquals(new float[] { 0.25f, 0.75f, 0.75f, 0.25f }, only(this.terrain).part, 1e-6f);
		assertPlace(10, 20, 512, 256, only(this.fog));
		assertArrayEquals(new float[] { 0.25f, 0.75f, 0.75f, 0.25f }, only(this.fog).part, 1e-6f);
		assertEquals(10, only(this.teamColors[1]).x, 1e-3f);
		assertEquals(20 + 256, only(this.teamColors[1]).y + only(this.teamColors[1]).height, 1e-3f);
		assertTrue(this.drawings.made.stream().noneMatch((drawing) -> drawing.texture == this.hero));
		assertEquals(8192, this.minimap.getWorldPointFromScreen(10 + 256, 20 + 128).x, 1e-2f);
	}

	@Test
	void besideBoundsThatAreNotSquareTheRestOfTheMapStaysUnderTheFog() {
		map(128, 128);
		// The upper half of the map: what is shown reaches a quarter of the map above it, where there is nothing.
		this.minimap.setCameraBounds(new Rectangle(512, 8192 + 256, 16384 - 1024, 8192 - 512));
		render();
		assertPlace(10, 20 + 64, 512, 128, new Drawing(this.minimap.getFilledArea()));
		assertPlace(10, 20, 512, 192, only(this.terrain));
		assertPlace(10, 20, 512, 192, only(this.fog));
		assertArrayEquals(new float[] { 0, 0.75f, 1, 0 }, only(this.fog).part, 1e-6f);
	}

	@Test
	void boundsOfNoSizeShowTheirMargins() {
		map(128, 128);
		this.minimap.setCameraBounds(new Rectangle(8192, 8192, 0, 0));
		unit(VISIBLE, OTHER_PLAYER, RenderUnit.LANDMARK_NONE, 8192 + 64, 8192 + 64);
		render();
		assertPlace(10, 20 + 64, 512, 128, new Drawing(this.minimap.getFilledArea()));
		assertArrayEquals(new float[] { 0.46875f, 0.53125f, 0.53125f, 0.46875f }, only(this.terrain).part, 1e-6f);
		assertEquals(10 + (512 * 0.5625f), only(this.teamColors[1]).x + (only(this.teamColors[1]).width / 2), 1e-3f);
	}

	@Test
	void movingBoundsAndAMovedMinimapMakeNoNewPictures() {
		map(128, 128);
		final Object fogPicture = TestObjects.get(this.minimap, "fogTexture");
		final Object fogPixels = TestObjects.get(this.minimap, "fogPixmap");
		final Rectangle bounds = new Rectangle(0, 0, 3072, 3584);
		for (int i = 0; i < 100; i++) {
			this.minimap.setCameraBounds(bounds.setPosition(512 + (i * 32), 256));
			render();
		}
		this.drawings.made.clear();
		this.minimap.setDisplayArea(0, 0, 100, 100);
		render();
		assertEquals(fogPicture, TestObjects.get(this.minimap, "fogTexture"));
		assertEquals(fogPixels, TestObjects.get(this.minimap, "fogPixmap"));
		assertPlace(0, 0, 100, 100, only(this.fog));
		assertEquals(99 * 32 / 16384f, only(this.fog).part[0], 1e-6f);
		assertEquals(0.25f, only(this.fog).part[2] - only(this.fog).part[0], 1e-6f);
	}

	@Test
	void theMapsOwnBoundsChangeNothing() {
		map(128, 64);
		this.minimap.setCameraBounds(new Rectangle(512, 256, 16384 - 1024, 8192 - 512));
		render();
		assertNull(only(this.terrain).part);
		assertNull(only(this.fog).part);
	}

	@Test
	void theReforgedGraphicsHaveNoLinesBesideTheMap() {
		final DataTable data = new DataTable(null);
		final Element section = new Element("Minimap", data);
		section.setField("MinimapColorBorder", "255,60,60,70");
		data.put("Minimap", section);
		assertEquals(60 / 255f, MeleeUIMinimapPanel.minimapBorderColor(data, false).r, 1e-6f);
		assertNull(MeleeUIMinimapPanel.minimapBorderColor(data, true));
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
