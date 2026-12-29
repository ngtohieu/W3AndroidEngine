package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.etheller.warsmash.launcher.LauncherOptions;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderFogGhost;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.PresentationClock;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UnitFrameState;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.ui.UiFrameSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CPlayerFogOfWar;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CFogState;

public class MeleeUIMinimap {
	private boolean observerView;
	private AllyColorFilter allyColorFilter;
	private Predicate<CUnit> heroAlertShown;
	private Supplier<String> altIconPath;
	private Function<String, Texture> altIconLoader;
	private boolean keepIconsInside;
	private Supplier<String> terrainTexturePath;
	private Supplier<List<ScriptMinimapIcon>> scriptIcons;
	private Supplier<PresentationClock> presentation;
	private Supplier<UiFrameSource> uiFrames;
	private final Map<String, Texture> scriptIconTextures = new HashMap<>();
	/** The dots and icons are laid out in a picture of this many pixels a side, which fills the minimap. */
	private static final float PICTURE_SIZE = 256f;
	private static final int UNIT_SIZE = 4;
	private static final int BUILDING_SIZE = 8;
	private static final int LANDMARK_SIZE = 16;
	private static final float ALT_ICON_SIZE = 21;
	/** The side of a hero's mark on a map PICTURE_SIZE tiles long, in interface units. */
	private static final float HERO_SIZE = 0.004f;
	private static final long HERO_BLINK_MILLIS = 2000;
	private static final float TILE_SIZE = 128f;
	/** How far the map goes on beyond the bounds of the camera, at the sides and above and below. */
	private static final float CAMERA_MARGIN_X = 512f;
	private static final float CAMERA_MARGIN_Y = 256f;
	private static final int BORDER_WIDTH = 2;
	private static final int BORDER_MIN_DIFFERENCE = 6;
	// What is drawn over what; the fog comes after REMEMBERED_LAYER, the border lines after LANDMARK_LAYER. Mines and
	// neutral buildings keep their brightness out of sight too (measured on 1.29).
	private static final int DOT_LAYER = 1;
	private static final int REMEMBERED_LAYER = 2;
	private static final int LANDMARK_LAYER = 3;
	private static final int HERO_LAYER = 4;
	private static final int SCRIPT_LAYER = 5;
	private final float[] ownColor = { 1f, 1f, 1f };
	private final float[] alliedHeroColor = { 0f, 1f, 0f };
	private final float[] enemyHeroColor = { 1f, 0f, 0f };
	private boolean heroesBySide;
	private final Rectangle minimap;
	private final Rectangle minimapFilledArea;
	private final Texture minimapTexture;
	/** The part of the world the minimap shows: the whole map until a script sets the bounds of the camera. */
	private final Rectangle playableMapArea;
	private final Rectangle wholeMapArea;
	/** The square of the world the map's picture shows, and the one that fills the minimap now. */
	private final Rectangle pictureSquare;
	private final Rectangle shownSquare = new Rectangle();
	private final Texture[] teamColors;
	private final Texture[] specialIcons;
	private float heroAlpha;
	private float interfaceUnitX = 2000f;
	private float interfaceUnitY = 2000f;
	private Color borderColor;
	private static final int ICON_VALUES = 8;
	private Texture[] iconTextures = new Texture[64];
	private float[] iconValues = new float[64 * ICON_VALUES];
	private int iconCount;
	// The icons of each layer in the order they were added: the first, the last, and the one after each icon.
	private final int[] firstIcon = new int[SCRIPT_LAYER + 1];
	private final int[] lastIcon = new int[SCRIPT_LAYER + 1];
	private int[] nextIcon = new int[64];
	private final float[][] heroColors;
	// Worked out once a frame: how much of the minimap a tile, a pixel of the picture and a hero's mark take.
	private float tileWidth;
	private float tileHeight;
	private float pixelWidth;
	private float pixelHeight;
	private float heroWidth;
	private float heroHeight;
	private boolean visible = true;
	private boolean scriptVisible = true;
	private boolean terrainVisible = true;
	private boolean maskedAreasPartiallyVisible;
	// Neutral Hostile dots take MiscData's FogColorCreepNormal / FogColorCreepAllied (dark navy), not the team color.
	private final float[] creepColor = { 0, 0, 50 / 255f };
	private final float[] alliedCreepColor = { 0, 0, 50 / 255f };
	/** What the camera sees, on the map: the middle and half the width and height. */
	private float cameraX;
	private float cameraY;
	private float cameraHalfWidth;
	private float cameraHalfHeight;
	private float screenPixelX = 1f;
	private float screenPixelY = 1f;
	private Texture lineTexture;
	// The fog was drawn as one sprite per fog cell every frame, thousands of them, which phones could not keep up
	// with; it is now painted into a texture a few times a second and drawn as one sprite.
	private static final long FOG_REFRESH_MILLIS = 250;
	private Pixmap fogPixmap;
	private Texture fogTexture;
	private long fogRefreshedMillis;
	private final byte[] fogAlphaByCell = new byte[256];
	private byte[] fogBytes;
	private CPlayerFogOfWar lastFogOfWar;

	// The map's picture shows the ground as the map was saved. Blight that spread since is painted over it, a pixel for
	// each corner of the ground, as the player last saw it.
	private Terrain blightedGround;
	private float[] blightColor;
	private Pixmap blightPixmap;
	private Texture blightTexture;
	private byte[] blightBytes;
	private int blightChanges = -1;
	private long blightRefreshedMillis;
	private boolean blightShown;

	public MeleeUIMinimap(final Rectangle displayArea, final Rectangle playableMapArea, final Texture minimapTexture,
			final Texture[] teamColors, final Texture[] specialIcons) {
		this.wholeMapArea = new Rectangle(playableMapArea);
		this.playableMapArea = new Rectangle(playableMapArea);
		this.pictureSquare = squareRound(playableMapArea, new Rectangle());
		this.minimapTexture = minimapTexture;
		this.teamColors = teamColors;
		this.minimap = displayArea;
		this.specialIcons = specialIcons;
		this.heroColors = new float[teamColors.length][];
		for (int i = 0; i < teamColors.length; i++) {
			final int rgba = MeleeChat.playerTextColorRgba(i);
			this.heroColors[i] = new float[] { ((rgba >>> 24) & 0xFF) / 255f, ((rgba >>> 16) & 0xFF) / 255f,
					((rgba >>> 8) & 0xFF) / 255f };
		}
		this.minimapFilledArea = new Rectangle();
		layoutFilledArea();
	}

	private static Rectangle squareRound(final Rectangle area, final Rectangle out) {
		final float side = Math.max(area.width, area.height);
		return out.set(area.x - ((side - area.width) / 2), area.y - ((side - area.height) / 2), side, side);
	}

	/**
	 * The minimap shows what the bounds of the camera and the margins round them take in, from the moment a script
	 * sets them: a map that lets the player into one part of it at a time shows that part alone.
	 */
	public void setCameraBounds(final Rectangle bounds) {
		if (bounds == null) {
			return;
		}
		final float x = bounds.x - CAMERA_MARGIN_X;
		final float y = bounds.y - CAMERA_MARGIN_Y;
		final float width = bounds.width + (2 * CAMERA_MARGIN_X);
		final float height = bounds.height + (2 * CAMERA_MARGIN_Y);
		final Rectangle shown = this.playableMapArea;
		if ((x != shown.x) || (y != shown.y) || (width != shown.width) || (height != shown.height)) {
			shown.set(x, y, width, height);
			layoutFilledArea();
		}
	}

	private void layoutFilledArea() {
		squareRound(this.playableMapArea, this.shownSquare);
		final float worldWidth = this.playableMapArea.getWidth();
		final float worldHeight = this.playableMapArea.getHeight();
		final float worldSize = Math.max(worldWidth, worldHeight);
		final float minimapFilledWidth = (worldWidth / worldSize) * this.minimap.width;
		final float minimapFilledHeight = (worldHeight / worldSize) * this.minimap.height;
		this.minimapFilledArea.set(this.minimap.x + ((this.minimap.width - minimapFilledWidth) / 2),
				this.minimap.y + ((this.minimap.height - minimapFilledHeight) / 2), minimapFilledWidth,
				minimapFilledHeight);
	}

	/** The part of the minimap frame the map's picture covers, in interface units: a map that is not square leaves bands. */
	public Rectangle getFilledArea() {
		return this.minimapFilledArea;
	}

	/** The minimap frame's area in interface units. */
	public Rectangle getDisplayArea() {
		return this.minimap;
	}

	/** Where the minimap sits in the interface: a map script moves and resizes the minimap frame. */
	public void setDisplayArea(final float x, final float y, final float width, final float height) {
		if ((x != this.minimap.x) || (y != this.minimap.y) || (width != this.minimap.width)
				|| (height != this.minimap.height)) {
			this.minimap.set(x, y, width, height);
			layoutFilledArea();
		}
	}

	public Rectangle getDisplayArea(final Rectangle out) {
		return out.set(this.minimap);
	}

	/** A map script's hiding of the minimap frame, apart from the interface's own showing and hiding. */
	public void setScriptVisible(final boolean scriptVisible) {
		this.scriptVisible = scriptVisible;
	}

	public void setObserverView(final boolean observerView) {
		this.observerView = observerView;
	}

	/** What one unit of the interface's own measure (0.8 wide, 0.6 high) is in the units the minimap is drawn in. */
	public void setInterfaceUnit(final float x, final float y) {
		this.interfaceUnitX = x;
		this.interfaceUnitY = y;
	}

	/** The colour of the lines between the map and the bands beside a map that is not square; null for no lines. */
	public void setBorderColor(final Color borderColor) {
		this.borderColor = borderColor;
	}

	/** While a hurt hero's alert flashes on, its mark is drawn red instead. */
	public void setHeroAlertShown(final Predicate<CUnit> heroAlertShown) {
		this.heroAlertShown = heroAlertShown;
	}

	public void setAllyColorFilter(final AllyColorFilter allyColorFilter) {
		this.allyColorFilter = allyColorFilter;
	}

	/** Where the map's alternate icon (SetAltMinimapIcon) comes from: its current path and a texture loader. */
	public void setAltIconSource(final Supplier<String> altIconPath, final Function<String, Texture> loader) {
		this.altIconPath = altIconPath;
		this.altIconLoader = loader;
	}

	/** Where a script's picture for the minimap's terrain (BlzChangeMinimapTerrainTex) is named; it loads like the icons do. */
	public void setTerrainTextureSource(final Supplier<String> terrainTexturePath) {
		this.terrainTexturePath = terrainTexturePath;
	}

	private Texture terrainTexture() {
		final Texture texture = this.terrainTexturePath == null ? null
				: scriptIconTexture(this.terrainTexturePath.get());
		return texture == null ? this.minimapTexture : texture;
	}

	/**
	 * Where the units come from when the game is shown from presented frames: the clock whose frame is on screen and
	 * the interface state that goes with it. Without a clock the minimap reads the live simulation.
	 */
	public void setFrameSource(final Supplier<PresentationClock> presentation, final Supplier<UiFrameSource> uiFrames) {
		this.presentation = presentation;
		this.uiFrames = uiFrames;
	}

	/** The icons map scripts created (CreateMinimapIcon*); their textures come from the alternate icon's loader. */
	public void setScriptIconSource(final Supplier<List<ScriptMinimapIcon>> scriptIcons) {
		this.scriptIcons = scriptIcons;
	}

	/** A script's picture for the minimap, loaded once: a map can go back and forth between some all game long. */
	private Texture scriptIconTexture(final String path) {
		if ((path == null) || path.isEmpty() || (this.altIconLoader == null)) {
			return null;
		}
		if (!this.scriptIconTextures.containsKey(path)) {
			Texture texture = loadScriptIconTexture(path);
			if ((texture == null) && (path.toLowerCase(Locale.ROOT).endsWith(".mdx") || path.toLowerCase(Locale.ROOT).endsWith(".mdl"))) {
				// The Reforged data names the icon's model; the sprite batch can only draw the texture of the same name.
				texture = loadScriptIconTexture(path.substring(0, path.length() - 4) + ".blp");
			}
			this.scriptIconTextures.put(path, texture);
		}
		return this.scriptIconTextures.get(path);
	}

	private Texture loadScriptIconTexture(final String path) {
		try {
			return this.altIconLoader.apply(path);
		}
		catch (final RuntimeException e) {
			return null;
		}
	}

	private Texture altIcon() {
		// HumanX05 names UI\Minimap\Minimap-Special, which the 1.29 data does not have: no icon then.
		return this.altIconPath == null ? null : scriptIconTexture(this.altIconPath.get());
	}

	public void render(final CSimulation game, final SpriteBatch batch, final List<RenderUnit> units,
			final List<RenderFogGhost> fogGhosts, final PathingGrid pathingGrid, final CPlayerFogOfWar fogOfWar,
			final CPlayer player) {
		if (!this.visible || !this.scriptVisible) {
			return;
		}
		this.lastFogOfWar = fogOfWar;
		// A map without a minimap picture has no terrain texture either; it shows black like the terrain-off view.
		final Texture terrain = this.terrainVisible ? terrainTexture() : null;
		final boolean wholePicture = this.shownSquare.equals(this.pictureSquare);
		if ((terrain != null) && wholePicture) {
			batch.draw(terrain, this.minimap.x, this.minimap.y, this.minimap.width, this.minimap.height);
		}
		else {
			batch.setColor(0, 0, 0, 1);
			batch.draw(whiteTexture(), this.minimap.x, this.minimap.y, this.minimap.width, this.minimap.height);
			batch.setColor(1, 1, 1, 1);
			if (terrain != null) {
				drawShownPart(batch, terrain, this.pictureSquare);
			}
		}
		if (this.terrainVisible) {
			drawBlight(batch);
		}
		this.heroAlpha = heroAlpha(System.currentTimeMillis());
		// One who watches has no side of their own.
		this.heroesBySide = !this.observerView
				&& (GameOptions.get().getHeroMinimapColors() == LauncherOptions.HERO_COLORS_BY_SIDE);
		measureIcons();
		this.iconCount = 0;
		Arrays.fill(this.firstIcon, -1);
		final PresentationClock clock = this.presentation == null ? null : this.presentation.get();
		final UiFrameSource uiSource = this.uiFrames == null ? null : this.uiFrames.get();
		final SimFrame frame = clock == null ? null : clock.frameBefore();
		final UiFrameState ui = (uiSource != null) && uiSource.isPresented() ? uiSource.current() : null;
		if (clock != null) {
			// The game is shown from frames: nothing of the units is read from the simulation, and nothing is
			// drawn for them until a frame and the interface state that goes with it have arrived.
			if ((frame != null) && (ui != null) && ui.playersWritten) {
				addIconsFromFrame(game, units, fogGhosts, pathingGrid, fogOfWar, player.getId(), frame.units, ui);
			}
		}
		else {
			addIconsFromSimulation(game, units, fogGhosts, pathingGrid, fogOfWar, player);
		}
		addScriptIcons(game, pathingGrid, fogOfWar, frame == null ? null : frame.units, clock != null);
		drawIcons(batch, DOT_LAYER, REMEMBERED_LAYER);
		drawFog(game, batch, pathingGrid, fogOfWar);
		drawIcons(batch, LANDMARK_LAYER, LANDMARK_LAYER);
		drawBorder(batch);
		drawIcons(batch, HERO_LAYER, SCRIPT_LAYER);
		drawCameraFrame(batch);
		batch.setColor(1, 1, 1, 1);
	}

	private void measureIcons() {
		final Rectangle map = this.playableMapArea;
		this.tileWidth = (this.minimapFilledArea.width * TILE_SIZE) / map.width;
		this.tileHeight = (this.minimapFilledArea.height * TILE_SIZE) / map.height;
		this.pixelWidth = this.minimap.width / PICTURE_SIZE;
		this.pixelHeight = this.minimap.height / PICTURE_SIZE;
		final float heroSide = (HERO_SIZE * PICTURE_SIZE * TILE_SIZE) / Math.max(map.width, map.height);
		this.heroWidth = heroSide * this.interfaceUnitX;
		this.heroHeight = heroSide * this.interfaceUnitY;
	}

	/** All heroes blink together, from nothing to full and back at an even pace. */
	static float heroAlpha(final long millis) {
		final float phase = Math.floorMod(millis, HERO_BLINK_MILLIS) / (float) HERO_BLINK_MILLIS;
		return phase < 0.5f ? 2 * phase : 2 - (2 * phase);
	}

	/** The ground whose blight is painted on the minimap, and the red, green and blue of it; no color paints none. */
	void setBlight(final Terrain ground, final float[] color) {
		this.blightedGround = ground;
		this.blightColor = color;
	}

	private void drawBlight(final SpriteBatch batch) {
		if (this.blightColor == null) {
			return;
		}
		final Terrain ground = this.blightedGround;
		final long now = System.currentTimeMillis();
		if ((this.blightChanges != ground.getShownBlightChanges())
				&& ((now - this.blightRefreshedMillis) >= FOG_REFRESH_MILLIS)) {
			this.blightRefreshedMillis = now;
			this.blightChanges = ground.getShownBlightChanges();
			paintBlight(ground);
		}
		if (!this.blightShown) {
			return;
		}
		// A corner's pixel reaches half a tile to each side of it.
		final Rectangle map = this.playableMapArea;
		final float left = (((map.x - ground.centerOffset[0]) / TILE_SIZE) + 0.5f) / ground.columns;
		final float bottom = 1 - ((((map.y - ground.centerOffset[1]) / TILE_SIZE) + 0.5f) / ground.rows);
		final Rectangle area = this.minimapFilledArea;
		batch.setColor(this.blightColor[0], this.blightColor[1], this.blightColor[2], 1f);
		batch.draw(this.blightTexture, area.x, area.y, area.width, area.height, left, bottom,
				left + (map.width / TILE_SIZE / ground.columns), bottom - (map.height / TILE_SIZE / ground.rows));
		batch.setColor(1f, 1f, 1f, 1f);
	}

	private void paintBlight(final Terrain ground) {
		final int columns = ground.columns;
		final int rows = ground.rows;
		if (this.blightBytes == null) {
			this.blightBytes = new byte[columns * rows * 4];
			Arrays.fill(this.blightBytes, (byte) 0xFF);
		}
		this.blightShown = false;
		for (int y = 0; y < rows; y++) {
			// Pixmap rows run top down, the corners bottom up.
			int offset = ((rows - 1 - y) * columns * 4) + 3;
			for (int x = 0; x < columns; x++) {
				final boolean blighted = ground.isBlightShown(x, y);
				this.blightShown |= blighted;
				this.blightBytes[offset] = blighted ? (byte) 0xFF : 0;
				offset += 4;
			}
		}
		if (this.blightShown) {
			sendBlight(columns, rows);
		}
	}

	private void sendBlight(final int columns, final int rows) {
		if (this.blightPixmap == null) {
			this.blightPixmap = new Pixmap(columns, rows, Pixmap.Format.RGBA8888);
			this.blightTexture = new Texture(this.blightPixmap);
			this.blightTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
		}
		final ByteBuffer pixels = this.blightPixmap.getPixels();
		pixels.position(0);
		pixels.put(this.blightBytes);
		pixels.position(0);
		this.blightTexture.draw(this.blightPixmap, 0, 0);
	}

	/** Draws what the minimap shows of a picture that covers the given part of the world. */
	private void drawShownPart(final SpriteBatch batch, final Texture picture, final Rectangle covers) {
		final Rectangle square = this.shownSquare;
		final float left = Math.max(square.x, covers.x);
		final float right = Math.min(square.x + square.width, covers.x + covers.width);
		final float bottom = Math.max(square.y, covers.y);
		final float top = Math.min(square.y + square.height, covers.y + covers.height);
		if ((right <= left) || (top <= bottom)) {
			return;
		}
		final float scaleX = this.minimap.width / square.width;
		final float scaleY = this.minimap.height / square.height;
		batch.draw(picture, this.minimap.x + ((left - square.x) * scaleX),
				this.minimap.y + ((bottom - square.y) * scaleY), (right - left) * scaleX, (top - bottom) * scaleY,
				(left - covers.x) / covers.width, 1 - ((bottom - covers.y) / covers.height),
				(right - covers.x) / covers.width, 1 - ((top - covers.y) / covers.height));
	}

	private void drawFog(final CSimulation game, final SpriteBatch batch, final PathingGrid pathingGrid,
			final CPlayerFogOfWar fogOfWar) {
		// The picture of the fog is of the whole map, whatever part of it is shown.
		final Rectangle map = this.wholeMapArea;
		final int minX = pathingGrid.getFogOfWarIndexX(map.getX());
		final int minY = pathingGrid.getFogOfWarIndexY(map.getY());
		final int maxX = pathingGrid.getFogOfWarIndexX(map.getX() + map.getWidth());
		final int maxY = pathingGrid.getFogOfWarIndexY(map.getY() + map.getHeight());
		final float mapXMod = this.minimapFilledArea.width / (maxX - minX);
		final float mapYMod = this.minimapFilledArea.height / (maxY - minY);

		final int width = maxX - minX;
		final int height = maxY - minY;
		if ((width > 0) && (height > 0)) {
			if ((this.fogPixmap == null) || (this.fogPixmap.getWidth() != width)
					|| (this.fogPixmap.getHeight() != height)) {
				if (this.fogTexture != null) {
					this.fogTexture.dispose();
					this.fogPixmap.dispose();
				}
				this.fogPixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
				this.fogPixmap.setBlending(Pixmap.Blending.None);
				this.fogTexture = new Texture(this.fogPixmap);
				this.fogTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
				this.fogRefreshedMillis = 0;
				this.fogBytes = null;
			}
			final long now = System.currentTimeMillis();
			if ((now - this.fogRefreshedMillis) >= FOG_REFRESH_MILLIS) {
				this.fogRefreshedMillis = now;
				// A put per pixel on the pixmap's direct buffer is slow on Android: the pixels are filled in a plain array
				// and copied at once, and the settings-dependent look is worked out once per stored value, not per cell.
				final byte[] cells = fogOfWar.getFogOfWarBuffer().array();
				final int cellsWide = fogOfWar.getWidth();
				for (int value = 0; value < 256; value++) {
					final CFogState state = CFogState.getByMask(game.getFogStateFromSettings((byte) value));
					// Measured on 1.29: fog leaves 75 % of the minimap's brightness, a partially visible mask 38 %.
					if (CFogState.FOGGED.equals(state)) {
						this.fogAlphaByCell[value] = (byte) 0x3F;
					} else if (CFogState.MASKED.equals(state)) {
						this.fogAlphaByCell[value] = this.maskedAreasPartiallyVisible ? (byte) 0x9F : (byte) 0xFF;
					} else {
						this.fogAlphaByCell[value] = 0;
					}
				}
				boolean changed = this.fogBytes == null;
				if (changed) {
					this.fogBytes = new byte[width * height * 4];
				}
				final byte[] fogBytes = this.fogBytes;
				for (int y = 0; y < height; y++) {
					// Pixmap rows run top down, the minimap's fog cells bottom up.
					int offset = ((height - 1 - y) * width * 4) + 3;
					final int row = (y + minY) * cellsWide;
					for (int x = 0; x < width; x++) {
						final int cell = row + x + minX;
						final byte alpha = (cell >= 0) && (cell < cells.length)
								? this.fogAlphaByCell[cells[cell] & 0xFF]
								: 0;
						if (fogBytes[offset] != alpha) {
							fogBytes[offset] = alpha;
							changed = true;
						}
						offset += 4;
					}
				}
				if (changed) {
					final ByteBuffer fogPixels = this.fogPixmap.getPixels();
					fogPixels.position(0);
					fogPixels.put(fogBytes);
					fogPixels.position(0);
					this.fogTexture.draw(this.fogPixmap, 0, 0);
				}
			}
			batch.setColor(1f, 1f, 1f, 1f);
			if (this.playableMapArea.equals(map)) {
				batch.draw(this.fogTexture, this.minimapFilledArea.x, this.minimapFilledArea.y, width * mapXMod,
						height * mapYMod);
			}
			else {
				drawShownPart(batch, this.fogTexture, map);
			}
		}
	}

	private void drawBorder(final SpriteBatch batch) {
		final float bandX = (this.minimap.width - this.minimapFilledArea.width) / 2;
		final float bandY = (this.minimap.height - this.minimapFilledArea.height) / 2;
		final float pixelX = this.pixelWidth;
		final float pixelY = this.pixelHeight;
		if ((this.borderColor == null) || (((2 * bandX) / pixelX) <= BORDER_MIN_DIFFERENCE)
				&& (((2 * bandY) / pixelY) <= BORDER_MIN_DIFFERENCE)) {
			return;
		}
		final Rectangle map = this.minimapFilledArea;
		final Texture white = whiteTexture();
		batch.setColor(this.borderColor);
		if (bandX > bandY) {
			final float width = Math.min(bandX, BORDER_WIDTH * pixelX);
			batch.draw(white, map.x - width, map.y, width, map.height);
			batch.draw(white, map.x + map.width, map.y, width, map.height);
		}
		else {
			final float height = Math.min(bandY, BORDER_WIDTH * pixelY);
			batch.draw(white, map.x, map.y - height, map.width, height);
			batch.draw(white, map.x, map.y + map.height, map.width, height);
		}
		batch.setColor(1, 1, 1, 1);
	}

	private void addIconsFromSimulation(final CSimulation game, final List<RenderUnit> units,
			final List<RenderFogGhost> fogGhosts, final PathingGrid pathingGrid, final CPlayerFogOfWar fogOfWar,
			final CPlayer player) {
		// The neutral passive units that are no buildings have no dot.
		final int critterPlayer = game.getNeutralPassivePlayerIndex();
		for (int i = 0, n = units.size(); i < n; i++) {
			final RenderUnit unit = units.get(i);
			final CUnit simUnit = unit.getSimulationUnit();
			final boolean unitVisible = this.observerView || simUnit.isVisible(game, player.getId());
			if (!(simUnit.isHidden() || simUnit.isHideMinimapIcon() || (simUnit.isDead() && !simUnit.isMadeWithoutLife()))
					&& (unitVisible || (!unit.hasShownFogGhost() && isExploredLandmark(game, unit.location[0],
							unit.location[1], unit.getMinimapLandmarkKind(), pathingGrid, fogOfWar,
							this.maskedAreasPartiallyVisible)))) {
				final int fakePlayerIndex = simUnit.getFakePlayerIndex();
				final boolean hero = isShownAsHero(simUnit.isHero(), simUnit.isHideHeroMinimap());
				final boolean altIcon = simUnit.isUsesAltMinimapIcon();
				final boolean building = simUnit.isBuilding();
				final int landmarkKind = unit.getMinimapLandmarkKind();
				if ((fakePlayerIndex == critterPlayer) && !building && !hero && !altIcon
						&& (landmarkKind == RenderUnit.LANDMARK_NONE)) {
					continue;
				}
				final float[] heroColor = hero && isColoredBySide(fakePlayerIndex == player.getId())
						&& (fakePlayerIndex != critterPlayer) && !isRecolored(unit, game.getPlayer(simUnit.getPlayerIndex()).getColor())
								? heroColorOfSide(fakePlayerIndex == player.getId(),
										!game.isNeutralAggressive(fakePlayerIndex)
												&& player.hasAlliance(fakePlayerIndex, CAllianceType.PASSIVE))
								: null;
				addUnitIcon(landmarkKind, altIcon, building, hero, simUnit, heroColor,
						game.getPlayer(fakePlayerIndex).getColor(), dotColor(fakePlayerIndex == player.getId(),
								this.allyColorFilter == null ? null
										: this.allyColorFilter.minimapColor(game, player.getId(), fakePlayerIndex)),
						game.isNeutralAggressive(fakePlayerIndex), player.hasAlliance(fakePlayerIndex, CAllianceType.PASSIVE),
						unit.location[0], unit.location[1], false);
			}
		}
		for (int i = 0, n = fogGhosts.size(); i < n; i++) {
			final RenderFogGhost ghost = fogGhosts.get(i);
			if (!ghost.isMinimapIconHidden() && ghost.isShown()) {
				// A ghost is a building, which is never a hero.
				final int fakePlayerIndex = ghost.getFakePlayerIndex();
				addUnitIcon(ghost.getMinimapLandmarkKind(), ghost.isUsesAltMinimapIcon(), true, false, null, null,
						game.getPlayer(fakePlayerIndex).getColor(),
						dotColor(fakePlayerIndex == player.getId(), this.allyColorFilter == null ? null
								: this.allyColorFilter.minimapColor(game, player.getId(), fakePlayerIndex)),
						game.isNeutralAggressive(fakePlayerIndex), player.hasAlliance(fakePlayerIndex, CAllianceType.PASSIVE),
						ghost.getX(), ghost.getY(), true);
			}
		}
	}

	/** The same icons, from the units of the frame on screen: the peers give where they are drawn. */
	private void addIconsFromFrame(final CSimulation game, final List<RenderUnit> units,
			final List<RenderFogGhost> fogGhosts,
			final PathingGrid pathingGrid, final CPlayerFogOfWar fogOfWar, final int localPlayer,
			final UnitFrameState frameUnits, final UiFrameState ui) {
		final int passiveWithLocal = ui.alliancePassive[localPlayer];
		final int critterPlayer = game.getNeutralPassivePlayerIndex();
		for (int i = 0, n = units.size(); i < n; i++) {
			final RenderUnit unit = units.get(i);
			final CUnit simUnit = unit.getSimulationUnit();
			final int row = unit.rowIn(frameUnits);
			if (row < 0) {
				continue;
			}
			final int flags = frameUnits.flags[row];
			final boolean unitVisible = this.observerView || ((flags & UnitFrameState.VISIBLE_TO_LOCAL) != 0);
			if (((flags & (UnitFrameState.HIDDEN | UnitFrameState.HIDE_MINIMAP_ICON | UnitFrameState.DEAD)) == 0)
					&& (unitVisible || (!unit.hasShownFogGhost() && isExploredLandmark(game, unit.location[0],
							unit.location[1], unit.getMinimapLandmarkKind(), pathingGrid, fogOfWar,
							this.maskedAreasPartiallyVisible)))) {
				final int fakePlayerIndex = frameUnits.teamPlayer[row];
				final boolean hero = isShownAsHero((flags & UnitFrameState.HERO) != 0,
						(flags & UnitFrameState.HIDE_HERO_MINIMAP) != 0);
				final boolean building = (flags & UnitFrameState.BUILDING) != 0;
				final boolean altIcon = (flags & UnitFrameState.ALT_MINIMAP_ICON) != 0;
				final int landmarkKind = unit.getMinimapLandmarkKind();
				if ((fakePlayerIndex == critterPlayer) && !building && !hero && !altIcon
						&& (landmarkKind == RenderUnit.LANDMARK_NONE)) {
					continue;
				}
				final float[] heroColor = hero && isColoredBySide(fakePlayerIndex == localPlayer)
						&& (fakePlayerIndex != critterPlayer) && !isRecolored(unit, frameUnits.playerColor[row])
								? heroColorOfSide(fakePlayerIndex == localPlayer,
										(((passiveWithLocal & ~ui.neutralAggressiveMask) >>> fakePlayerIndex) & 1) != 0)
								: null;
				addUnitIcon(landmarkKind, altIcon, building, hero, simUnit, heroColor,
						teamColorOf(ui, fakePlayerIndex), dotColor(fakePlayerIndex == localPlayer,
								this.allyColorFilter == null ? null
										: this.allyColorFilter.minimapColorOfRelation(frameUnits.relation[row])),
						((ui.neutralAggressiveMask >>> fakePlayerIndex) & 1) != 0,
						((passiveWithLocal >>> fakePlayerIndex) & 1) != 0, unit.location[0], unit.location[1],
						false);
			}
		}
		for (int i = 0, n = fogGhosts.size(); i < n; i++) {
			final RenderFogGhost ghost = fogGhosts.get(i);
			if (!ghost.isMinimapIconHidden() && ghost.isShown()) {
				// A ghost is a building, which is never a hero.
				final int fakePlayerIndex = ghost.getFakePlayerIndex();
				addUnitIcon(ghost.getMinimapLandmarkKind(), ghost.isUsesAltMinimapIcon(), true, false, null, null,
						teamColorOf(ui, fakePlayerIndex),
						dotColor(fakePlayerIndex == localPlayer, this.allyColorFilter == null ? null
								: this.allyColorFilter.minimapColorOfRelation(
										AllyColorFilter.relation(ui, localPlayer, fakePlayerIndex))),
						((ui.neutralAggressiveMask >>> fakePlayerIndex) & 1) != 0,
						((passiveWithLocal >>> fakePlayerIndex) & 1) != 0, ghost.getX(), ghost.getY(), true);
			}
		}
	}

	private void addScriptIcons(final CSimulation game, final PathingGrid pathingGrid, final CPlayerFogOfWar fogOfWar,
			final UnitFrameState frameUnits, final boolean fromFrames) {
		final List<ScriptMinimapIcon> icons = this.scriptIcons == null ? null : this.scriptIcons.get();
		if (icons == null) {
			return;
		}
		if (fromFrames && (frameUnits == null)) {
			// the units' places are not known before the first frame
			return;
		}
		for (int i = icons.size() - 1; i >= 0; i--) {
			final ScriptMinimapIcon icon = icons.get(i);
			if (fromFrames ? icon.follow(frameUnits) : icon.isOrphaned()) {
				icons.remove(i);
			}
		}
		for (int i = 0, n = icons.size(); i < n; i++) {
			final ScriptMinimapIcon icon = icons.get(i);
			if (!icon.isVisible() || (fromFrames && !icon.isPlaced())) {
				continue;
			}
			final float x = fromFrames ? icon.getFollowedX() : icon.getX();
			final float y = fromFrames ? icon.getFollowedY() : icon.getY();
			if (!showsPoint(x, y)) {
				continue;
			}
			final CFogState fogState = fogOfWar.getFogState(game, pathingGrid.getFogOfWarIndexX(x),
					pathingGrid.getFogOfWarIndexY(y));
			if (!this.observerView && ((icon.getFogMask() & fogState.getId()) == 0)) {
				continue;
			}
			Texture texture = scriptIconTexture(icon.getPath());
			int dimensions = 16;
			if (texture == null) {
				texture = whiteTexture();
				dimensions = 6;
			}
			final int offset = dimensions / 2;
			addIcon(texture, SCRIPT_LAYER,
					(this.minimapFilledArea.x + (((x - this.playableMapArea.getX()) / this.playableMapArea.getWidth())
							* this.minimapFilledArea.width)) - offset,
					(this.minimapFilledArea.y + (((y - this.playableMapArea.getY()) / this.playableMapArea.getHeight())
							* this.minimapFilledArea.height)) - offset,
					dimensions, dimensions, icon.getRed(), icon.getGreen(), icon.getBlue(), 1f);
		}
	}

	/** The colour a player's dots have: the player's colour, which a map or the lobby can set apart from its slot. */
	private static int teamColorOf(final UiFrameState ui, final int player) {
		final int color = ui.playerColor[player];
		return color >= 0 ? color : player;
	}

	/** The local player's own are white even where the others have the colours of their players (measured on 1.29). */
	private float[] dotColor(final boolean own, final float[] filteredColor) {
		return (filteredColor == null) && own ? this.ownColor : filteredColor;
	}

	/** Whether a map script gave the unit another colour than its owner's. */
	private static boolean isRecolored(final RenderUnit unit, final int ownerColor) {
		return unit.playerIndex != ownerColor;
	}

	/** The player's own heroes are white, as the other units are; those of others only where the player asked for it. */
	private boolean isColoredBySide(final boolean own) {
		return this.heroesBySide || (own && !this.observerView);
	}

	private float[] heroColorOfSide(final boolean own, final boolean allied) {
		return own ? this.ownColor : allied ? this.alliedHeroColor : this.enemyHeroColor;
	}

	/** @param heroColor what a hero's mark is drawn with, null for the colour of its player */
	private void addUnitIcon(final int landmarkKind, final boolean usesAltIcon, final boolean building,
			final boolean hero, final CUnit heroUnit, final float[] heroColor, final int teamColor, final float[] filteredColor,
			final boolean creep, final boolean alliedWithTeam, final float x, final float y, final boolean remembered) {
		final Texture altIcon = usesAltIcon ? altIcon() : null;
		final Texture landmarkIcon = landmarkKind == RenderUnit.LANDMARK_NONE ? null : landmarkIcon(landmarkKind);
		if (altIcon != null) {
			addUnitIcon(altIcon, LANDMARK_LAYER, x, y, ALT_ICON_SIZE, ALT_ICON_SIZE, 1f, 1f, 1f, 1f);
		}
		else if (landmarkIcon != null) {
			addPictureIcon(landmarkIcon, LANDMARK_LAYER, x, y, LANDMARK_SIZE, 1f, 1f, 1f);
		}
		else if (hero) {
			if ((this.heroAlertShown != null) && (heroUnit != null) && this.heroAlertShown.test(heroUnit)) {
				addUnitIcon(this.specialIcons[2], HERO_LAYER, x, y, this.heroWidth, this.heroHeight, 1f, 0f, 0f, 1f);
			}
			else {
				final float[] color = heroColor != null ? heroColor
						: this.heroColors[Math.floorMod(teamColor, this.heroColors.length)];
				addUnitIcon(this.specialIcons[2], HERO_LAYER, x, y, this.heroWidth, this.heroHeight, color[0], color[1],
						color[2], this.heroAlpha);
			}
		}
		else {
			final int layer = remembered ? REMEMBERED_LAYER : DOT_LAYER;
			final int size = building ? BUILDING_SIZE : UNIT_SIZE;
			final float[] color = filteredColor != null ? filteredColor
					: creep ? alliedWithTeam ? this.alliedCreepColor : this.creepColor : null;
			if (color != null) {
				addPictureIcon(this.specialIcons[5], layer, x, y, size, color[0], color[1], color[2]);
			}
			else {
				addPictureIcon(this.teamColors[Math.floorMod(teamColor, this.teamColors.length)], layer, x, y, size, 1f,
						1f, 1f);
			}
		}
	}

	private Texture landmarkIcon(final int landmarkKind) {
		switch (landmarkKind) {
		case RenderUnit.LANDMARK_GOLD_MINE:
			return this.specialIcons[0];
		case RenderUnit.LANDMARK_ENTANGLED_MINE:
			return this.specialIcons[3];
		case RenderUnit.LANDMARK_OTHER_OVERLAY_MINE:
			return this.specialIcons[4];
		default:
			return this.specialIcons[1];
		}
	}

	private void addPictureIcon(final Texture texture, final int layer, final float worldX, final float worldY,
			final int size, final float red, final float green, final float blue) {
		addUnitIcon(texture, layer, worldX, worldY, size * this.pixelWidth, size * this.pixelHeight, red, green, blue, 1f);
	}

	/** An icon stands on the middle of the tile its unit is on, and never reaches out of the minimap. */
	private void addUnitIcon(final Texture texture, final int layer, final float worldX, final float worldY,
			final float width, final float height, final float red, final float green, final float blue,
			final float alpha) {
		if (!showsPoint(worldX, worldY)) {
			return;
		}
		final int tileX = (int) ((worldX - this.playableMapArea.x) / TILE_SIZE);
		final int tileY = (int) ((worldY - this.playableMapArea.y) / TILE_SIZE);
		final float x = (this.minimapFilledArea.x + ((tileX + 0.5f) * this.tileWidth)) - (width / 2);
		final float y = (this.minimapFilledArea.y + ((tileY + 0.5f) * this.tileHeight)) - (height / 2);
		addIcon(texture, layer, inside(x, this.minimap.x, this.minimap.width - width),
				inside(y, this.minimap.y, this.minimap.height - height), width, height, red, green, blue, alpha);
	}

	private static float inside(final float value, final float start, final float room) {
		final float end = start + room;
		return value < start ? start : value > end ? end : value;
	}

	/** A hero whose data hides it on the minimap is a unit there. */
	private static boolean isShownAsHero(final boolean hero, final boolean hiddenOnMinimap) {
		return hero && !hiddenOnMinimap;
	}

	private static boolean isExploredLandmark(final CSimulation game, final float x, final float y,
			final int landmarkKind, final PathingGrid pathingGrid, final CPlayerFogOfWar fogOfWar,
			final boolean maskedAreasPartiallyVisible) {
		return (landmarkKind != RenderUnit.LANDMARK_NONE)
				&& (maskedAreasPartiallyVisible || !CFogState.MASKED.equals(fogOfWar.getFogState(game,
						pathingGrid.getFogOfWarIndexX(x), pathingGrid.getFogOfWarIndexY(y))));
	}

	// Icons are drawn grouped by texture, since every texture change is a separate draw call and the dots of
	// different players otherwise alternate unit by unit.
	private void addIcon(final Texture texture, final int layer, final float x, final float y, final float width,
			final float height, final float red, final float green, final float blue, final float alpha) {
		if (texture == null) {
			return;
		}
		final int index = this.iconCount++;
		if (index >= this.iconTextures.length) {
			final int size = this.iconTextures.length * 2;
			this.iconTextures = Arrays.copyOf(this.iconTextures, size);
			this.iconValues = Arrays.copyOf(this.iconValues, size * ICON_VALUES);
			this.nextIcon = Arrays.copyOf(this.nextIcon, size);
		}
		this.iconTextures[index] = texture;
		if (this.firstIcon[layer] < 0) {
			this.firstIcon[layer] = index;
		}
		else {
			this.nextIcon[this.lastIcon[layer]] = index;
		}
		this.lastIcon[layer] = index;
		this.nextIcon[index] = -1;
		final float[] values = this.iconValues;
		final int base = index * ICON_VALUES;
		values[base] = x;
		values[base + 1] = y;
		values[base + 2] = width;
		values[base + 3] = height;
		values[base + 4] = red;
		values[base + 5] = green;
		values[base + 6] = blue;
		values[base + 7] = alpha;
	}

	private void drawIcons(final SpriteBatch batch, final int firstLayer, final int lastLayer) {
		final Texture[] textures = this.iconTextures;
		final float[] values = this.iconValues;
		final int[] next = this.nextIcon;
		for (int layer = firstLayer; layer <= lastLayer; layer++) {
			int first = this.firstIcon[layer];
			while (first >= 0) {
				final Texture texture = textures[first];
				int otherFirst = -1;
				int otherLast = -1;
				for (int i = first; i >= 0; i = next[i]) {
					if (textures[i] != texture) {
						if (otherLast < 0) {
							otherFirst = i;
						}
						else {
							next[otherLast] = i;
						}
						otherLast = i;
						continue;
					}
					final int base = i * ICON_VALUES;
					batch.setColor(values[base + 4], values[base + 5], values[base + 6], values[base + 7]);
					final float width = values[base + 2];
					final float height = values[base + 3];
					float x = values[base];
					float y = values[base + 1];
					if (this.keepIconsInside) {
						x = inside(x, this.minimap.x, this.minimap.width - width);
						y = inside(y, this.minimap.y, this.minimap.height - height);
					}
					batch.draw(texture, x, y, width, height);
				}
				if (otherLast >= 0) {
					next[otherLast] = -1;
				}
				first = otherFirst;
			}
		}
		batch.setColor(1, 1, 1, 1);
	}

	/** The fog of war the minimap was last drawn with: the one place the interface takes it from the viewer. */
	CPlayerFogOfWar getFogOfWar() {
		return this.lastFogOfWar;
	}

	/** Whether a script's icon at the edge of the map is kept whole inside the minimap, where a frame stands round it. */
	public void setKeepIconsInside(final boolean keep) {
		this.keepIconsInside = keep;
	}

	void setCameraFrame(final float x, final float y, final float halfWidth, final float halfHeight) {
		this.cameraX = x;
		this.cameraY = y;
		this.cameraHalfWidth = halfWidth;
		this.cameraHalfHeight = halfHeight;
	}

	/** How wide and high a pixel of the screen is in the units the minimap is drawn in. */
	void setScreenPixel(final float width, final float height) {
		this.screenPixelX = width;
		this.screenPixelY = height;
	}

	public void dispose() {
		if (this.fogTexture != null) {
			this.fogTexture.dispose();
			this.fogPixmap.dispose();
		}
		if (this.blightTexture != null) {
			this.blightTexture.dispose();
			this.blightPixmap.dispose();
		}
		if (this.lineTexture != null) {
			this.lineTexture.dispose();
		}
		for (final Texture texture : this.scriptIconTextures.values()) {
			if (texture != null) {
				texture.dispose();
			}
		}
		this.scriptIconTextures.clear();
	}

	/** Measured on 1.29: the camera's frame is 1.5 pixels narrower and lower than the ground it stands for. */
	private static final float FRAME_INSET_PIXELS = 0.75f;

	private Texture whiteTexture() {
		if (this.lineTexture == null) {
			final Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
			pixmap.setColor(Color.WHITE);
			pixmap.fill();
			this.lineTexture = new Texture(pixmap);
			pixmap.dispose();
		}
		return this.lineTexture;
	}

	/** The sides end at the border of the map, and one that lies outside it is left out. */
	private void drawCameraFrame(final SpriteBatch batch) {
		final Texture white = whiteTexture();
		batch.setColor(1, 1, 1, 1);
		final Rectangle map = this.playableMapArea;
		final float halfWidth = Math.max(0, this.cameraHalfWidth
				- ((FRAME_INSET_PIXELS * this.screenPixelX * map.width) / this.minimapFilledArea.width));
		final float halfHeight = Math.max(0, this.cameraHalfHeight
				- ((FRAME_INSET_PIXELS * this.screenPixelY * map.height) / this.minimapFilledArea.height));
		final float worldLeft = this.cameraX - halfWidth;
		final float worldRight = this.cameraX + halfWidth;
		final float worldBottom = this.cameraY - halfHeight;
		final float worldTop = this.cameraY + halfHeight;
		if ((worldRight < map.x) || (worldLeft > (map.x + map.width)) || (worldTop < map.y)
				|| (worldBottom > (map.y + map.height))) {
			return;
		}
		final float left = toMinimapX(worldLeft);
		final float right = toMinimapX(worldRight);
		final float bottom = toMinimapY(worldBottom);
		final float top = toMinimapY(worldTop);
		final float lineX = this.screenPixelX;
		final float lineY = this.screenPixelY;
		if (worldBottom >= map.y) {
			batch.draw(white, left, bottom, right - left, lineY);
		}
		if (worldTop <= (map.y + map.height)) {
			batch.draw(white, left, top - lineY, right - left, lineY);
		}
		if (worldLeft >= map.x) {
			batch.draw(white, left, bottom, lineX, top - bottom);
		}
		if (worldRight <= (map.x + map.width)) {
			batch.draw(white, right - lineX, bottom, lineX, top - bottom);
		}
	}

	/** Whether the point lies on the part of the map the minimap shows. */
	boolean showsPoint(final float worldX, final float worldY) {
		return this.playableMapArea.contains(worldX, worldY);
	}

	public float toMinimapX(final float worldX) {
		final float x = this.minimapFilledArea.x + (((worldX - this.playableMapArea.getX())
				/ this.playableMapArea.getWidth()) * this.minimapFilledArea.width);
		return Math.max(this.minimapFilledArea.x, Math.min(this.minimapFilledArea.x + this.minimapFilledArea.width, x));
	}

	public float toMinimapY(final float worldY) {
		final float y = this.minimapFilledArea.y + (((worldY - this.playableMapArea.getY())
				/ this.playableMapArea.getHeight()) * this.minimapFilledArea.height);
		return Math.max(this.minimapFilledArea.y,
				Math.min(this.minimapFilledArea.y + this.minimapFilledArea.height, y));
	}

	public Vector2 getWorldPointFromScreen(final float screenX, final float screenY) {
		final Rectangle filledArea = this.minimapFilledArea;
		final float clickX = (screenX - filledArea.x) / filledArea.width;
		final float clickY = (screenY - filledArea.y) / filledArea.height;
		final float worldX = (clickX * this.playableMapArea.width) + this.playableMapArea.x;
		final float worldY = (clickY * this.playableMapArea.height) + this.playableMapArea.y;
		return new Vector2(worldX, worldY);

	}

	/** The part that takes presses, in the interface's units; null while the minimap is hidden. */
	public Rectangle pressedArea() {
		return this.visible && this.scriptVisible ? this.minimapFilledArea : null;
	}

	public boolean containsMouse(final float x, final float y) {
		return this.visible && this.scriptVisible && this.minimapFilledArea.contains(x, y);
	}

	public void setVisible(final boolean visible) {
		this.visible = visible;
	}

	public boolean isVisible() {
		return this.visible;
	}

	public void setCreepColors(final float[] normal, final float[] allied) {
		System.arraycopy(normal, 0, this.creepColor, 0, 3);
		System.arraycopy(allied, 0, this.alliedCreepColor, 0, 3);
	}

	public void setMaskedAreasPartiallyVisible(final boolean maskedAreasPartiallyVisible) {
		this.maskedAreasPartiallyVisible = maskedAreasPartiallyVisible;
	}

	public void setTerrainVisible(final boolean terrainVisible) {
		this.terrainVisible = terrainVisible;
	}
}
