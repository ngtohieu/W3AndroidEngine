package com.etheller.warsmash.desktop.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator.FreeTypeFontParameter;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.launcher.CampaignChoice;
import com.etheller.warsmash.launcher.FrameGeometry;
import com.etheller.warsmash.launcher.LauncherImages;
import com.etheller.warsmash.launcher.LauncherLog;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.DataSourceFileHandle;
import com.etheller.warsmash.util.StringBundle;

/**
 * The launcher's art on the desktop: the same files of the game data the Android launcher prepares into its cache,
 * read straight from the data source beside the window and drawn once they are there.
 */
final class LauncherArt {
	private static final String CHARACTERS = FreeTypeFontGenerator.DEFAULT_CHARS
			+ "\u00b7\u2026\u2013\u2014\u203a\u2039\u00a9\u00ae\u00b0\u00d7\u2022\u2019\u201c\u201d\u00e9\u00f6\u00fc";

	/** A frame cut into its nine parts; the middle may be absent. */
	static final class Frame {
		final TextureRegion[] parts = new TextureRegion[9];
		final boolean centre;

		Frame(final Texture texture, final int slice, final boolean centre) {
			this(texture, slice, centre, new int[4]);
		}

		/** @param margins what is left out at the picture's left, top, right and bottom */
		Frame(final Texture texture, final int slice, final boolean centre, final int[] margins) {
			this.centre = centre;
			final int right = texture.getWidth() - margins[2];
			final int bottom = texture.getHeight() - margins[3];
			final int[] xs = { margins[0], margins[0] + slice, right - slice, right };
			final int[] ys = { margins[1], margins[1] + slice, bottom - slice, bottom };
			for (int row = 0; row < 3; row++) {
				for (int column = 0; column < 3; column++) {
					final TextureRegion part = new TextureRegion(texture, xs[column], ys[row],
							xs[column + 1] - xs[column], ys[row + 1] - ys[row]);
					part.flip(false, true);
					this.parts[(row * 3) + column] = part;
				}
			}
		}
	}

	/** How long a frame makes textures of finished pictures; one more is made when the time is not up. */
	private static final long UPLOAD_NANOS = 3_000_000L;
	/** The frames whose opening is measured. */
	private static final Set<String> MEASURED = new HashSet<>(
			Arrays.asList(SkinArt.PORTRAIT_FRAME, SkinArt.PORTRAIT_ACTIVE));
	/** Stands for the data's own font among the font generators. */
	private static final String LANGUAGE_FONT = "language";
	/** Fonts of the bold face are kept under their size plus this. */
	private static final int BOLD_KEY = 1 << 16;
	/** Stands for the wide font, which draws the text the skin's Latin fonts have no signs for. */
	private static final String WIDE_FONT = "wide";
	private static final int WIDE_KEY = 1 << 17;
	/** The text font of a launcher that has no game data to take Friz Quadrata from: a plain sans of the system. */
	private static final String[] SYSTEM_TEXT_FONTS = { "C:/Windows/Fonts/segoeui.ttf", "C:/Windows/Fonts/arial.ttf",
			"/System/Library/Fonts/Helvetica.ttc", "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
			"/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf" };
	/** Last resort for the wide font where the game data lacks it: files of the system with Chinese and Korean. */
	private static final String[] SYSTEM_WIDE_FONTS = { "C:/Windows/Fonts/msyh.ttc", "C:/Windows/Fonts/malgun.ttf",
			"C:/Windows/Fonts/msjh.ttc", "/System/Library/Fonts/PingFang.ttc",
			"/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
			"/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc" };

	final boolean reforged;
	/** Whether the chosen skin has the Forsaken Kingdom menu picture among its own. */
	final boolean offersForsaken;
	/** Whether the pictures drawn are the Forsaken Kingdom ones; see {@link SkinChoice#look}. */
	boolean forsaken;
	private final DataSource data;
	private final Map<String, SkinArt.Item> items = new HashMap<>();
	private final Map<String, TextureRegion> images = new HashMap<>();
	private final Map<String, Frame> frames = new HashMap<>();
	private final Map<String, FrameGeometry> geometries = new HashMap<>();
	private final Map<Integer, BitmapFont> fonts = new HashMap<>();
	private final Map<String, Texture> owned = new HashMap<>();
	private final Map<String, FreeTypeFontGenerator> generators = new ConcurrentHashMap<>();
	private final Set<String> generatorsAsked = ConcurrentHashMap.newKeySet();
	/** Fonts that opened but could not make every size; those they made still draw with them. */
	private final Map<String, FreeTypeFontGenerator> damagedGenerators = new HashMap<>();
	/** The files of the game data the log has told of. */
	private final Set<String> unreadable = ConcurrentHashMap.newKeySet();
	private final ArtPictures pictures = new ArtPictures();
	/** The pieces of the skin the game data has, looked up once: its files are not asked for while a page is drawn. */
	private final Set<String> present = new HashSet<>();
	private volatile Map<String, String> missionPictures;
	private boolean missionPicturesAsked;
	/** The font file the data's own skin names where it is not Friz Quadrata; empty for none. */
	private final String languageFont;
	private final String textFont;
	private final String boldFont;
	/** The pictures the first page waits for. */
	private final Set<String> first = new HashSet<>();

	/** Asks the game data what it has of the skin, so it is made away from the window for an open game. */
	LauncherArt(final DataSource data, final boolean reforged) {
		this(data, reforged ? SkinArt.REFORGED_SKIN : SkinArt.CLASSIC_SKIN);
	}

	LauncherArt(final DataSource data, final String skin) {
		this.data = data;
		this.reforged = SkinArt.isReforged(skin);
		this.offersForsaken = SkinArt.FORSAKEN_SKIN.equals(skin);
		this.forsaken = this.offersForsaken;
		for (final SkinArt.Item item : SkinArt.items(this.reforged, this.offersForsaken)) {
			this.items.put(item.name, item);
			if (drawn(item.kind) && inData(item)) {
				this.present.add(item.name);
			}
		}
		this.languageFont = readLanguageFont();
		this.textFont = chooseFont(false);
		this.boldFont = chooseFont(true);
	}

	private static boolean drawn(final SkinArt.Kind kind) {
		switch (kind) {
		case PLAIN:
		case EDGE:
		case HOLDER:
		case TILES:
		case WEB:
		case POSTER:
			return true;
		default:
			return false;
		}
	}

	private boolean inData(final SkinArt.Item item) {
		switch (item.kind) {
		case WEB:
		case POSTER:
			return this.data.has(item.path);
		case TILES:
			return LauncherImages.has(this.data, item.path + "-TopLeft");
		default:
			return LauncherImages.has(this.data, item.path);
		}
	}

	/** Opens the fonts and asks for the pictures every page has, away from the window. */
	void prepare(final Collection<String> firstPictures) {
		generator(false);
		generator(true);
		for (final String asked : firstPictures) {
			final String name = named(asked);
			if (this.present.contains(name)) {
				this.first.add(name);
				ask(name, name, false);
			}
		}
	}

	/** Asks for pictures that are drawn soon. */
	void ask(final Collection<String> names) {
		for (final String name : names) {
			image(name);
		}
	}

	/**
	 * Makes textures of the pictures that are ready, for as long as a frame has room.
	 *
	 * @return whether the first page's pictures are there
	 */
	boolean update() {
		final long start = System.nanoTime();
		ArtPictures.Picture picture;
		while (((System.nanoTime() - start) < UPLOAD_NANOS) && ((picture = this.pictures.take()) != null)) {
			this.first.remove(picture.key);
			if (picture.geometry != null) {
				this.geometries.put(picture.key, picture.geometry);
			}
			TextureRegion region = null;
			if (picture.pixmap != null) {
				region = new TextureRegion(own(picture.key, new Texture(picture.pixmap, false)));
				region.flip(false, true);
				picture.pixmap.dispose();
			}
			else {
				this.present.remove(picture.key);
			}
			this.images.put(picture.key, region);
		}
		return this.first.isEmpty();
	}

	/** Draws from now on with the look that goes with the menu picture. */
	void look(final boolean forsakenScene) {
		this.forsaken = this.offersForsaken && forsakenScene;
	}

	/** A piece's name in the look drawn. */
	private String named(final String name) {
		if (this.forsaken) {
			final String variant = SkinArt.forsakenVariant(name);
			if (this.present.contains(variant)) {
				return variant;
			}
		}
		return name;
	}

	/**
	 * Has the other look's pictures read, those of every piece already drawn and those named, so that the change of
	 * the menu picture finds them there.
	 *
	 * @return the keys to wait for with {@link #awaits}
	 */
	List<String> preload(final boolean forsakenScene, final String... more) {
		final boolean shown = this.forsaken;
		final List<String> names = new ArrayList<>();
		for (final String key : this.images.keySet()) {
			if (this.items.containsKey(key)) {
				final String plain = SkinArt.forsakenVariant("");
				names.add(key.startsWith(plain) ? key.substring(plain.length()) : key);
			}
		}
		Collections.addAll(names, more);
		look(forsakenScene);
		final List<String> asked = new ArrayList<>();
		for (final String name : names) {
			final String key = named(name);
			if (this.present.contains(key) && !this.images.containsKey(key)) {
				ask(key, key, false);
				asked.add(key);
			}
		}
		this.forsaken = shown;
		return asked;
	}

	boolean awaits(final List<String> keys) {
		for (final String key : keys) {
			if (this.pictures.awaits(key)) {
				return true;
			}
		}
		return false;
	}

	DataSource data() {
		return this.data;
	}

	/** Whether the game data has a picture of the skin; {@link #image} may still be waiting for it. */
	boolean has(final String name) {
		return this.present.contains(named(name));
	}

	/** A picture of the skin by its launcher name; null when the game data lacks it and until it is read. */
	TextureRegion image(final String asked) {
		final String name = named(asked);
		final TextureRegion region = this.images.get(name);
		if ((region == null) && this.present.contains(name)) {
			ask(name, name, false);
		}
		return region;
	}

	private void ask(final String key, final String name, final boolean muted) {
		if (!this.pictures.awaits(key)) {
			final SkinArt.Item item = this.items.get(name);
			this.pictures.ask(key, () -> {
				try {
					return read(item, muted);
				}
				catch (final IOException | RuntimeException e) {
					unreadable(item.path, e);
					return null;
				}
			});
		}
	}

	/** A file of the game data that is drawn without, told once however many ways it is drawn in. */
	private void unreadable(final String path, final Exception e) {
		if (this.unreadable.add(path)) {
			LauncherLog.w("Unable to read " + path, e);
		}
	}

	/**
	 * Where the frame of a picture of the skin lies inside it (see {@link FrameGeometry}), measured when it is read; the
	 * whole box when none.
	 */
	FrameGeometry geometry(final String asked) {
		final String name = named(asked);
		final FrameGeometry found = this.geometries.get(name);
		if (found == null) {
			image(name);
			return FrameGeometry.WHOLE;
		}
		return found;
	}

	private static FrameGeometry measure(final Pixmap pixmap) {
		return pixmap.getFormat() != Pixmap.Format.RGBA8888 ? FrameGeometry.WHOLE
				: FrameGeometry.of((x, y) -> pixmap.getPixel(x, y) & 0xFF, (x, y) -> {
					final int pixel = pixmap.getPixel(x, y);
					return Math.max((pixel >>> 24) & 0xFF, Math.max((pixel >>> 16) & 0xFF, (pixel >>> 8) & 0xFF));
				}, pixmap.getWidth(), pixmap.getHeight());
	}

	/** A picture of the skin without its colours and darkened, for what cannot be chosen yet; null when missing. */
	TextureRegion muted(final String asked) {
		final String name = named(asked);
		final String key = "muted:" + name;
		final TextureRegion region = this.images.get(key);
		if ((region == null) && !this.images.containsKey(key) && this.present.contains(name)) {
			ask(key, name, true);
		}
		return region;
	}

	/** A framing picture cut into nine parts: edge files and Reforged frames with their slice. */
	Frame frame(final String asked) {
		final String name = named(asked);
		Frame frame = this.frames.get(name);
		if (frame != null) {
			return frame;
		}
		final SkinArt.Item item = this.items.get(name);
		final TextureRegion image = image(name);
		if ((item != null) && (image != null)) {
			final Texture texture = image.getTexture();
			if (item.kind == SkinArt.Kind.EDGE) {
				frame = new Frame(texture, texture.getWidth() / 3, true);
			}
			else {
				final int slice = item.slice > 0 ? item.slice : 32;
				frame = new Frame(texture,
						Math.min(slice, Math.min(texture.getWidth(), texture.getHeight()) / 3), item.centre,
						SkinArt.frameMargins(name, texture.getWidth(), texture.getHeight()));
			}
			this.frames.put(name, frame);
		}
		return frame;
	}

	private ArtPictures.Picture read(final SkinArt.Item item, final boolean muted) throws IOException {
		final Pixmap pixmap = decode(item);
		if (pixmap == null) {
			return null;
		}
		final FrameGeometry geometry = MEASURED.contains(item.name) && (item.kind == SkinArt.Kind.WEB) && !muted
				? measure(pixmap)
				: null;
		if (muted) {
			mute(pixmap);
		}
		return new ArtPictures.Picture(pixmap, geometry);
	}

	private Pixmap decode(final SkinArt.Item item) throws IOException {
		switch (item.kind) {
		case PLAIN:
			return pixmap(LauncherImages.decode(this.data, item.path));
		case EDGE: {
			final ArgbImage edge = LauncherImages.decode(this.data, item.path);
			return edge == null ? null : pixmap(LauncherImages.edgeNine(edge));
		}
		case HOLDER: {
			final ArgbImage border = LauncherImages.decode(this.data, item.path);
			return border == null ? null : pixmap(LauncherImages.holder(border));
		}
		case TILES:
			return pixmap(LauncherImages.tiles(this.data, item.path));
		case WEB: {
			final Pixmap picture = encoded(item.path);
			// The shield is a large file drawn small, which plain filtering would leave jagged.
			return SkinArt.VERSION_DEFINITIVE.equals(item.name) && (picture != null) ? halved(picture, 512) : picture;
		}
		case POSTER:
			return pixmap(ScenePoster.first(this.data, item.path));
		default:
			return null;
		}
	}

	/** The picture halved until it is no larger than a size; the one given is disposed of when halved. */
	private static Pixmap halved(final Pixmap picture, final int largest) {
		Pixmap small = picture;
		while (Math.max(small.getWidth(), small.getHeight()) > largest) {
			final Pixmap half = new Pixmap(small.getWidth() / 2, small.getHeight() / 2, Pixmap.Format.RGBA8888);
			half.setBlending(Pixmap.Blending.None);
			half.setFilter(Pixmap.Filter.BiLinear);
			half.drawPixmap(small, 0, 0, small.getWidth(), small.getHeight(), 0, 0, half.getWidth(), half.getHeight());
			small.dispose();
			small = half;
		}
		return small;
	}

	/** A PNG or JPEG of the game data. */
	private Pixmap encoded(final String path) throws IOException {
		try (InputStream in = this.data.getResourceAsStream(path)) {
			if (in == null) {
				return null;
			}
			final byte[] bytes = LauncherImages.bytes(in);
			return new Pixmap(bytes, 0, bytes.length);
		}
	}

	private static void mute(final Pixmap pixmap) {
		pixmap.setBlending(Pixmap.Blending.None);
		for (int y = 0; y < pixmap.getHeight(); y++) {
			for (int x = 0; x < pixmap.getWidth(); x++) {
				final int rgba = pixmap.getPixel(x, y);
				final int grey = Math.round(((((rgba >>> 24) & 0xFF) * 0.299f) + (((rgba >> 16) & 0xFF) * 0.587f)
						+ (((rgba >> 8) & 0xFF) * 0.114f)) * 0.8f);
				pixmap.drawPixel(x, y, (grey << 24) | (grey << 16) | (grey << 8) | (rgba & 0xFF));
			}
		}
	}

	private Texture own(final String key, final Texture texture) {
		texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
		final Texture old = this.owned.put(key + "#" + System.identityHashCode(texture), texture);
		if (old != null) {
			old.dispose();
		}
		return texture;
	}

	private static Pixmap pixmap(final ArgbImage image) {
		if (image == null) {
			return null;
		}
		final Pixmap pixmap = new Pixmap(image.getWidth(), image.getHeight(), Pixmap.Format.RGBA8888);
		final int[] pixels = LauncherImages.pixels(image);
		final ByteBuffer rgba = pixmap.getPixels();
		rgba.position(0);
		for (final int argb : pixels) {
			rgba.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >>> 24));
		}
		rgba.position(0);
		return pixmap;
	}

	private Texture texture(final ArgbImage image) {
		final Pixmap pixmap = pixmap(image);
		if (pixmap == null) {
			return null;
		}
		try {
			return own("image", new Texture(pixmap, false));
		}
		finally {
			pixmap.dispose();
		}
	}

	/** A picture made from pixels, owned until the art goes. */
	TextureRegion region(final ArgbImage image) {
		final Texture texture = texture(image);
		if (texture == null) {
			return null;
		}
		final TextureRegion region = new TextureRegion(texture);
		region.flip(false, true);
		return region;
	}

	/** Lets a picture made by {@link #region} go before the art does; it is not drawn any more. */
	void release(final TextureRegion region) {
		if (region != null) {
			final Texture texture = region.getTexture();
			if (this.owned.remove("image#" + System.identityHashCode(texture), texture)) {
				texture.dispose();
			}
		}
	}

	/** A Reforged picture by its data path, or a classic one without extension; null when missing and until it is read. */
	TextureRegion picture(final String path) {
		final String key = "picture:" + path;
		final TextureRegion region = this.images.get(key);
		if ((region == null) && !this.images.containsKey(key)) {
			this.pictures.ask(key, () -> {
				final String lower = path.toLowerCase(Locale.ROOT);
				try {
					final Pixmap pixmap = !lower.endsWith(".jpg") && !lower.endsWith(".png")
							? pixmap(LauncherImages.decode(this.data, path))
							: this.data.has(path) ? encoded(path) : null;
					return pixmap == null ? null : new ArtPictures.Picture(pixmap, null);
				}
				catch (final IOException | RuntimeException e) {
					unreadable(path, e);
					return null;
				}
			});
		}
		return region;
	}

	TextureRegion portrait(final int index) {
		return image(SkinArt.portraitFile(index));
	}

	/**
	 * The Reforged mission pictures of the game data, keyed by their path below the mission folder; none until its list
	 * of files was gone through.
	 */
	Map<String, String> missionPictures() {
		if ((this.missionPictures == null) && !this.missionPicturesAsked) {
			this.missionPicturesAsked = true;
			this.pictures.ask("missions", () -> {
				this.missionPictures = listMissionPictures();
				return null;
			});
		}
		final Map<String, String> found = this.missionPictures;
		return found == null ? Collections.emptyMap() : found;
	}

	private Map<String, String> listMissionPictures() {
		final Map<String, String> found = new LinkedHashMap<>();
		final Collection<String> listed = this.data.getListfile();
		if (listed != null) {
			for (final String listedPath : listed) {
				final String path = listedPath.replace('/', '\\');
				final String lower = path.toLowerCase(Locale.ROOT);
				if (CampaignChoice.missionPicture(lower)) {
					found.put(lower.substring(SkinArt.MISSION_FOLDER.length()), path);
				}
			}
		}
		return found;
	}

	/**
	 * The game's font at a size in screen pixels, made once per size: the text font, or MasterFontBold of the Reforged
	 * interface for headings and names (the text font where the data lacks it).
	 */
	BitmapFont font(final int pixels, final boolean bold) {
		return font(pixels, bold, null);
	}

	/**
	 * As {@link #font(int, boolean)}, for a text: one with Chinese, Japanese or Korean signs, or signs the skin's own
	 * font lacks (Cyrillic in the Classic font), is set in the game data's global font (the system's where the data
	 * lacks it) when the skin's own font is a Latin one.
	 */
	BitmapFont font(final int pixels, final boolean bold, final String text) {
		final boolean wide = (text != null) && !fontName(bold).equals(LANGUAGE_FONT)
				&& (needsWide(text) || lacksSigns(generator(bold), text));
		final int size = Math.max(6, Math.min(400, pixels)) + (wide ? WIDE_KEY : bold ? BOLD_KEY : 0);
		BitmapFont font = this.fonts.get(size);
		if (font == null) {
			FreeTypeFontGenerator generator = wide ? wideGenerator() : generator(bold);
			while ((font == null) && (generator != null)) {
				try {
					font = generate(generator, size & (BOLD_KEY - 1));
				}
				catch (final RuntimeException e) {
					// A damaged file can open and turn out to have no letters.
					generator = withoutDamaged(wide ? WIDE_FONT : fontName(bold), e);
				}
			}
			if ((font == null) && wide) {
				return font(pixels, bold, null);
			}
			if (font == null) {
				font = new BitmapFont(true);
			}
			font.setUseIntegerPositions(false);
			this.fonts.put(size, font);
		}
		return font;
	}

	private static BitmapFont generate(final FreeTypeFontGenerator generator, final int size) {
		final FreeTypeFontParameter parameter = new FreeTypeFontParameter();
		parameter.size = size;
		parameter.flip = true;
		parameter.characters = CHARACTERS;
		// Names and strings of the data may use signs the preset lacks (Chinese, Korean, Cyrillic).
		parameter.incremental = true;
		parameter.minFilter = Texture.TextureFilter.Linear;
		parameter.magFilter = Texture.TextureFilter.Linear;
		final BitmapFont font = generator.generateFont(parameter);
		// A sign the font lacks is left out rather than drawn as a box.
		font.getData().missingGlyph = null;
		return font;
	}

	/** The system's font in the place of the game data's damaged one; null when that one was the system's already. */
	private FreeTypeFontGenerator withoutDamaged(final String name, final RuntimeException e) {
		final FreeTypeFontGenerator damaged = this.generators.remove(name);
		final boolean first = !this.damagedGenerators.containsKey(name);
		this.damagedGenerators.put(first ? name : "system " + name, damaged);
		LauncherLog.w("The font has no letters to draw with: " + name, e);
		final FreeTypeFontGenerator system = first ? systemGenerator(systemFonts(name)) : null;
		if (system != null) {
			this.generators.put(name, system);
		}
		return system;
	}

	/** Whether a text has signs of the Han, Hangul or kana scripts, which the skin's Latin fonts lack. */
	static boolean needsWide(final CharSequence text) {
		for (int i = 0; i < text.length(); i++) {
			final char c = text.charAt(i);
			if (((c >= 0x1100) && (c <= 0x11FF)) || ((c >= 0x2E80) && (c <= 0xA4CF)) || ((c >= 0xAC00) && (c <= 0xD7FF))
					|| ((c >= 0xF900) && (c <= 0xFAFF)) || ((c >= 0xFE30) && (c <= 0xFE4F))
					|| ((c >= 0xFF00) && (c <= 0xFFEF))) {
				return true;
			}
		}
		return false;
	}

	private static boolean lacksSigns(final FreeTypeFontGenerator generator, final CharSequence text) {
		if (generator == null) {
			return false;
		}
		for (int i = 0; i < text.length(); i++) {
			final char c = text.charAt(i);
			if ((c >= 0x80) && !Character.isWhitespace(c) && !generator.hasGlyph(c)) {
				return true;
			}
		}
		return false;
	}

	/** The wide font, a file of many megabytes that is read beside the window; null until then or when there is none. */
	private FreeTypeFontGenerator wideGenerator() {
		if (this.generatorsAsked.add(WIDE_FONT)) {
			this.pictures.ask(WIDE_FONT, () -> {
				final FreeTypeFontGenerator generator = readFont(WIDE_FONT, pathOf(SkinArt.FONT_GLOBAL));
				if (generator != null) {
					this.generators.put(WIDE_FONT, generator);
				}
				if (this.pictures.closed() && (this.generators.remove(WIDE_FONT) != null)) {
					generator.dispose();
				}
				return null;
			});
		}
		return this.generators.get(WIDE_FONT);
	}

	private FreeTypeFontGenerator generator(final boolean bold) {
		final String name = fontName(bold);
		if (this.generatorsAsked.add(name)) {
			final FreeTypeFontGenerator generator = readFont(name,
					name.equals(LANGUAGE_FONT) ? this.languageFont : pathOf(name));
			if (generator != null) {
				this.generators.put(name, generator);
			}
		}
		return this.generators.get(name);
	}

	private FreeTypeFontGenerator readFont(final String name, final String path) {
		if ((path != null) && this.data.has(path)) {
			try {
				return new FreeTypeFontGenerator(new DataSourceFileHandle(this.data, path));
			}
			catch (final RuntimeException e) {
				unreadable(path, e);
			}
		}
		return systemGenerator(systemFonts(name));
	}

	private static String[] systemFonts(final String name) {
		return WIDE_FONT.equals(name) ? SYSTEM_WIDE_FONTS : SYSTEM_TEXT_FONTS;
	}

	/** Where the game data has no font, or a damaged one: the system's, so that text keeps its sizes and signs. */
	private static FreeTypeFontGenerator systemGenerator(final String[] files) {
		for (final String path : files) {
			final FileHandle file = Gdx.files.absolute(path);
			if (file.exists()) {
				try {
					return new FreeTypeFontGenerator(file);
				}
				catch (final RuntimeException e) {
					LauncherLog.w("Unable to read the system font " + path, e);
				}
			}
		}
		return null;
	}

	private String pathOf(final String name) {
		final SkinArt.Item item = this.items.get(name);
		return item == null ? null : item.path;
	}

	/**
	 * The skin's font file: the one the game's own skin names when it is not one of the launcher's Latin fonts (they
	 * have no Chinese, Korean or Cyrillic signs), else the Reforged interface's where the game data has it, else Friz
	 * Quadrata.
	 */
	private String chooseFont(final boolean bold) {
		if (!this.languageFont.isEmpty()) {
			return LANGUAGE_FONT;
		}
		final String own = bold ? SkinArt.FONT_BOLD : SkinArt.FONT_MASTER;
		if (this.reforged && this.items.containsKey(own) && this.data.has(this.items.get(own).path)) {
			return own;
		}
		return SkinArt.FONT;
	}

	private String fontName(final boolean bold) {
		return bold ? this.boldFont : this.textFont;
	}

	/** Whether a font file is one the launcher's skin uses for Latin text, which the data's skin may name as well. */
	private static boolean isLatinFont(final String path) {
		for (final SkinArt.Item item : SkinArt.items(true)) {
			if ((SkinArt.FONT.equals(item.name) || SkinArt.FONT_MASTER.equals(item.name)
					|| SkinArt.FONT_BOLD.equals(item.name)) && item.path.equalsIgnoreCase(path)) {
				return true;
			}
		}
		return false;
	}

	private String readLanguageFont() {
		try (InputStream stream = this.data.getResourceAsStream("UI\\war3skins.txt")) {
			final DataTable skins = new DataTable(StringBundle.EMPTY);
			skins.readTXT(stream, true);
			final Element defaults = skins.get("Default");
			final String font = defaults == null ? null : defaults.getField("MasterFont");
			if ((font != null) && !font.isEmpty() && !isLatinFont(font) && this.data.has(font)) {
				return font;
			}
		}
		catch (final IOException | RuntimeException e) {
			LauncherLog.w("Unable to read the skin's font", e);
		}
		return "";
	}

	/** Fonts are made for a scale; a new scale makes them again. */
	void dropFonts() {
		for (final BitmapFont font : this.fonts.values()) {
			font.dispose();
		}
		this.fonts.clear();
	}

	void dispose() {
		this.pictures.close();
		dropFonts();
		for (final FreeTypeFontGenerator generator : this.generators.values()) {
			if (generator != null) {
				generator.dispose();
			}
		}
		this.generators.clear();
		for (final FreeTypeFontGenerator generator : this.damagedGenerators.values()) {
			generator.dispose();
		}
		this.damagedGenerators.clear();
		for (final Texture texture : this.owned.values()) {
			texture.dispose();
		}
		this.owned.clear();
		this.images.clear();
		this.frames.clear();
	}
}
