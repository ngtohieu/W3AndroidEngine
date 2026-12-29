package com.etheller.warsmash.android;

import static com.etheller.warsmash.launcher.SkinArt.FONT;
import static com.etheller.warsmash.launcher.SkinArt.FONT_BOLD;
import static com.etheller.warsmash.launcher.SkinArt.FONT_GLOBAL;
import static com.etheller.warsmash.launcher.SkinArt.FONT_MASTER;
import static com.etheller.warsmash.launcher.SkinArt.FORSAKEN_SKIN;
import static com.etheller.warsmash.launcher.SkinArt.MISSIONS;
import static com.etheller.warsmash.launcher.SkinArt.MISSION_FOLDER;
import static com.etheller.warsmash.launcher.SkinArt.REFORGED_SKIN;
import static com.etheller.warsmash.launcher.SkinArt.SCENES;
import static com.etheller.warsmash.launcher.SkinArt.STRINGS;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.fonts.Font;
import android.graphics.fonts.FontFamily;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.util.Log;

import com.etheller.warsmash.WarsmashGdxMapScreen;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.launcher.CampaignChoice;
import com.etheller.warsmash.launcher.CustomContent;
import com.etheller.warsmash.launcher.LauncherKeys;
import com.etheller.warsmash.launcher.DataFolderCheck;
import com.etheller.warsmash.launcher.FrameGeometry;
import com.etheller.warsmash.launcher.GlueText;
import com.etheller.warsmash.launcher.KeptFolder;
import com.etheller.warsmash.launcher.LauncherImages;
import com.etheller.warsmash.launcher.SkinArt;
import com.etheller.warsmash.launcher.SkinChoice;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.AtomicFileWrite;

/**
 * The launcher's own copy of the game art it draws with ({@link SkinArt}). The APK carries no game pixels, so the
 * preparation step decodes the art from the player's game data into PNG files, and an outdated or missing set is
 * simply prepared again. The pages read them for as long as the launcher lives, so they are not kept in the cache
 * folder, which Android may empty meanwhile; nor in a folder that is backed up.
 */
final class SkinCache {
	private static final String TAG = "Warsmash";
	/** Raised whenever the list of cached files or the way they are made changes. */
	private static final int FORMAT = 16;
	private static final String STAMP = "stamp";
	/** The game language the glue strings were read in; they alone are made again when it changes. */
	private static final String STRINGS_LANGUAGE = "strings.lang";
	/** Changes when the way the glue strings are made does, so that the ones kept are made again. */
	private static final String STRINGS_RULES = "|own1";
	private static final String PENDING = "pending";
	/** Beside the skins' folder: the import windows' pictures, dropped once a skin of the launcher is prepared. */
	private static final String SETUP_FOLDER = "setup-skin";

	interface Progress {
		void step(int done, int total, String name);
	}

	private interface Maker {
		/** @return false if the game data does not have the file */
		boolean make(DataSource data, File target) throws IOException;
	}

	private static final class Item {
		final String name;
		final String shown;
		final Maker maker;

		Item(final String name, final String shown, final Maker maker) {
			this.name = name;
			this.shown = shown;
			this.maker = maker;
		}
	}

	private final File folder;
	private final String key;
	/** The part of the key that names the game data. */
	private String sources = "";
	/** Whether the Forsaken Kingdom menu picture is the one chosen to be up; asked each time the art is read. */
	private BooleanSupplier forsakenScene = () -> true;
	private final DataTable ini;
	private final String language;
	private final boolean reforged;
	private final boolean forsaken;

	private SkinCache(final File folder, final String key, final String skin, final DataTable ini) {
		this.folder = folder;
		this.key = key;
		this.reforged = SkinArt.isReforged(skin);
		this.forsaken = FORSAKEN_SKIN.equals(skin);
		this.ini = ini;
		this.language = GameLanguage.effective(ini);
	}

	static File iniFile(final Context context) {
		return new File(EngineResources.appFolder(context), AndroidLauncher.INI_FILE_NAME);
	}

	/** The cache of a skin for the data sources the engine configuration names, or null without a configuration. */
	static SkinCache forConfiguration(final Context context, final DataTable ini, final String skin) {
		final Element sources = ini.get("DataSources");
		if (sources == null) {
			return null;
		}
		final String name = folderName(skin);
		final StringBuilder key = new StringBuilder().append(FORMAT).append('|')
				.append(Integer.toHexString(revision(name))).append('|').append(name);
		// The player's maps are not part of the art, so the art is not made again when they change.
		final String dataKey = CustomContent.gameSourcesKey(sources);
		key.append(dataKey);
		return new SkinCache(new File(skins(context), name), key.toString(), name, ini)
				.following(context, dataKey);
	}

	private static File skins(final Context context) {
		// The import windows' pictures of an earlier version leave the cache folder too, for prepare() to drop.
		setupSkins(context);
		return KeptFolder.of(context.getNoBackupFilesDir(), context.getCacheDir(), "skin");
	}

	private static File setupSkins(final Context context) {
		return KeptFolder.of(context.getNoBackupFilesDir(), context.getCacheDir(), SETUP_FOLDER);
	}

	private static String folderName(final String skin) {
		return SkinArt.isReforged(skin) ? skin : SkinArt.CLASSIC_SKIN;
	}

	private static int revision(final String skin) {
		return SkinArt.revision(SkinArt.isReforged(skin), FORSAKEN_SKIN.equals(skin));
	}

	/** The pictures and fonts the windows of the game import draw with. */
	private static final String[] SETUP_ART = { SkinArt.BACKGROUND, SkinArt.SETUP_BACKGROUND, SkinArt.LOGO_TFT, SkinArt.DIALOG_BORDER,
			SkinArt.DIALOG_BACKGROUND, SkinArt.BUTTON_BORDER, SkinArt.BUTTON_BORDER_DOWN,
			SkinArt.BUTTON_BORDER_DISABLED, SkinArt.BUTTON_BACKGROUND, SkinArt.BUTTON_BACKGROUND_DOWN,
			SkinArt.BUTTON_BACKGROUND_DISABLED, SkinArt.SLIDER_BORDER, SkinArt.SLIDER_BACKGROUND, SkinArt.QUESTION,
			SkinArt.FONT, SkinArt.FONT_GLOBAL, SkinArt.FONT_MASTER, SkinArt.FONT_BOLD };

	/**
	 * The cache of the few pictures the import windows draw with, for a game that is found but is not game data yet.
	 * It lives apart from the launcher's own cache, which it never touches.
	 */
	static SkinCache forSetup(final Context context, final DataTable ini, final String skin) {
		final Element sources = ini.get("DataSources");
		if (sources == null) {
			return null;
		}
		final String name = folderName(skin);
		final StringBuilder key = new StringBuilder().append(FORMAT).append("|setup|")
				.append(Integer.toHexString(revision(name))).append('|').append(name);
		key.append(CustomContent.gameSourcesKey(sources));
		return new SkinCache(new File(setupSkins(context), name), key.toString(), name, ini).following(context, "");
	}

	private SkinCache following(final Context context, final String dataKey) {
		this.sources = dataKey;
		final SharedPreferences preferences = context.getSharedPreferences(LauncherKeys.PREFERENCES,
				Context.MODE_PRIVATE);
		this.forsakenScene = () -> preferences.getBoolean(LauncherKeys.KEY_FORSAKEN_SCENE, true);
		return this;
	}

	/** Makes the import windows' pictures of the game in the ini, unless a run for the same game already did. */
	void prepareSetup(final DataTable ini, final String language, final boolean[] cancelled) throws IOException {
		if (this.key.equals(read(file(STAMP)))) {
			return;
		}
		deleteTree(this.folder);
		this.folder.mkdirs();
		final DataSource data = WarsmashGdxMapScreen.parseDataSources(ini, language);
		try {
			for (final SkinArt.Item art : SkinArt.items(this.reforged, this.forsaken)) {
				if (cancelled[0]) {
					return;
				}
				if (!Arrays.asList(SETUP_ART).contains(art.name) && !(art.name.startsWith(SkinArt.forsakenVariant(""))
						&& Arrays.asList(SETUP_ART).contains(art.name.substring(SkinArt.forsakenVariant("").length())))) {
					continue;
				}
				final Item item = item(art);
				try {
					item.maker.make(data, file(item.name));
				}
				catch (final IOException | RuntimeException e) {
					Log.w(TAG, "Setup art " + item.shown + " not prepared", e);
				}
			}
		}
		finally {
			data.close();
		}
		write(file(STAMP), this.key);
	}

	/** Whether {@link #prepareSetup} made the pictures of this game. */
	boolean setupReady() {
		return this.key.equals(read(file(STAMP)));
	}

	/** Whether the game data has the Reforged interface, as the last preparation of either skin found it. */
	static boolean hasReforged(final Context context) {
		return marked(context, SkinArt.REFORGED);
	}

	/** Whether the game data has the Forsaken Kingdom interface, as the last preparation found it. */
	static boolean hasForsaken(final Context context) {
		return marked(context, SkinArt.FORSAKEN);
	}

	private static boolean marked(final Context context, final String mark) {
		final File skins = skins(context);
		return new File(new File(skins, SkinArt.CLASSIC_SKIN), mark).isFile()
				|| new File(new File(skins, REFORGED_SKIN), mark).isFile()
				|| new File(new File(skins, FORSAKEN_SKIN), mark).isFile();
	}

	/** Whether the game data has the package of these in-game graphics, as the last preparation found it. */
	static boolean hasGraphics(final Context context, final GraphicsSet graphics) {
		if (graphics == GraphicsSet.CLASSIC) {
			return true;
		}
		final String mark = graphics == GraphicsSet.DE ? SkinArt.GRAPHICS_DE : SkinArt.GRAPHICS_HD;
		return marked(context, mark);
	}

	boolean reforged() {
		return this.reforged;
	}

	boolean forsaken() {
		return this.forsaken;
	}

	/** The name of the skin this cache holds. */
	String skin() {
		return this.forsaken ? FORSAKEN_SKIN : this.reforged ? REFORGED_SKIN : SkinArt.CLASSIC_SKIN;
	}

	/** How many portraits this skin offers; the files the game data lacks are left out where they are listed. */
	int portraitCount() {
		return SkinArt.portraitCount(this.reforged);
	}

	/** The portraits as the picker shows them. */
	List<SkinArt.PortraitGroup> portraitGroups() {
		return SkinArt.portraitGroups(this.reforged);
	}

	/** The recording this skin plays for a scene: the "_sd" one for the classic skin. */
	String sceneName(final String scene) {
		return SkinArt.sceneName(scene, this.reforged);
	}

	/**
	 * Makes the next start prepare both skins again: the game data in the same folder was replaced, which the cache's
	 * key (the folder's path) does not show.
	 */
	static void invalidateAll(final Context context) {
		deleteTree(skins(context));
	}

	/** Makes the next start prepare everything again from the game data, as Re-check asks. */
	void invalidate() {
		deleteTree(this.folder);
	}

	File file(final String name) {
		return new File(this.folder, name);
	}

	File scene(final String name, final boolean poster) {
		return new File(new File(this.folder, "webms"), name + (poster ? ".jpg" : ".webm"));
	}

	/** Whether every file of the last finished preparation is still there for the same game data. */
	boolean isCurrent() {
		if (!this.key.equals(read(file(STAMP))) || !stringsInLanguage()) {
			return false;
		}
		final String list = read(file(STAMP + ".files"));
		if (list == null) {
			return false;
		}
		for (final String name : list.split("\n")) {
			if (!name.isEmpty() && !file(name).isFile()) {
				return false;
			}
		}
		return true;
	}

	private boolean stringsInLanguage() {
		final String made = read(file(STRINGS_LANGUAGE));
		return (this.language + STRINGS_RULES).equals(made == null ? "" : made);
	}

	int total() {
		return items().size();
	}

	/**
	 * Makes every file that is missing. An interrupted run is resumed from the files it already made; a run for other
	 * game data starts over.
	 */
	void prepare(final DataTable ini, final Progress progress, final boolean[] cancelled) throws IOException {
		final String pending = read(file(PENDING));
		if (!this.key.equals(pending) && !this.key.equals(read(file(STAMP)))) {
			deleteTree(this.folder);
		}
		this.folder.mkdirs();
		new File(this.folder, "webms").mkdirs();
		file(STAMP).delete();
		if (!stringsInLanguage()) {
			file(STRINGS).delete();
		}
		write(file(PENDING), this.key);
		final List<Item> items = items();
		progress.step(0, items.size(), null);
		final DataSource data = WarsmashGdxMapScreen.parseDataSources(ini);
		final StringBuilder made = new StringBuilder();
		try {
			for (int i = 0; i < items.size(); i++) {
				if (cancelled[0]) {
					return;
				}
				final Item item = items.get(i);
				final File target = item.name.startsWith("webms/") ? new File(this.folder, item.name)
						: file(item.name);
				boolean present = target.isFile();
				if (!present) {
					try {
						present = item.maker.make(data, target);
						if (!present) {
							Log.i(TAG, "Launcher art not in the game data: " + item.shown);
						}
					}
					catch (final IOException | RuntimeException e) {
						// A file the decoders cannot read is drawn with its fallback, like a missing one.
						Log.w(TAG, "Launcher art " + item.shown + " not prepared", e);
					}
				}
				if (present && !item.name.startsWith("webms/")) {
					made.append(item.name).append('\n');
				}
				progress.step(i + 1, items.size(), item.shown);
			}
		}
		finally {
			data.close();
		}
		write(file(STRINGS_LANGUAGE), this.language + STRINGS_RULES);
		write(file(STAMP + ".files"), made.toString());
		write(file(STAMP), this.key);
		file(PENDING).delete();
		dropStale();
		deleteTree(new File(this.folder.getParentFile().getParentFile(), SETUP_FOLDER));
	}

	/**
	 * Removes what was made for other skins from other game data: its marks of what that data had would be read as
	 * marks of this one, offering a skin the data cannot draw.
	 */
	private void dropStale() {
		final File[] others = this.folder.getParentFile().listFiles();
		if (others == null) {
			return;
		}
		for (final File other : others) {
			final String made = read(new File(other, STAMP));
			if (!other.equals(this.folder) && ((made == null) || !made.endsWith("|" + other.getName() + this.sources))) {
				deleteTree(other);
			}
		}
	}

	private List<Item> items() {
		final List<Item> items = new ArrayList<>();
		for (final SkinArt.Item art : SkinArt.items(this.reforged, this.forsaken)) {
			items.add(item(art));
		}
		for (final SkinArt.Item pointer : SkinArt.pointers()) {
			items.add(item(pointer));
		}
		return items;
	}

	private Item item(final SkinArt.Item art) {
		switch (art.kind) {
		case PLAIN:
			return image(art, Shape.PLAIN);
		case EDGE:
			return image(art, Shape.EDGE);
		case HOLDER:
			return image(art, Shape.HOLDER);
		case TILES:
			return new Item(art.name, art.shown, (data, target) -> tiles(data, art.path, target));
		case WEB:
			return web(art);
		case STRINGS:
			return new Item(art.name, art.shown, (data, target) -> strings(this.ini, data, target));
		case MARK:
			return new Item(art.name, art.shown, (data, target) -> {
				if (!(SkinArt.FORSAKEN.equals(art.name) ? SkinArt.hasForsakenArt(data::has,
						DataFolderCheck.dataVersion(this.ini.get("DataSources"))) : data.has(art.path))) {
					target.delete();
					return false;
				}
				write(target, "");
				return true;
			});
		case SCENE:
			return new Item(art.name, art.shown, (data, target) -> scene(data, art.path, target));
		case POSTER:
			return new Item(art.name, art.shown, (data, target) -> poster(data, art.path, target));
		case MISSIONS:
			return new Item(art.name, art.shown, SkinCache::missionPictures);
		default:
			return new Item(art.name, art.shown, (data, target) -> copy(data, art.path, target));
		}
	}

	/** Every mission loading picture of the Reforged campaigns, scaled down to the size of a list row. */
	private static boolean missionPictures(final DataSource data, final File index) throws IOException {
		final Collection<String> listed = data.getListfile();
		if (listed == null) {
			return false;
		}
		final File folder = index.getParentFile();
		folder.mkdirs();
		final StringBuilder lines = new StringBuilder();
		int number = 0;
		for (final String listedPath : listed) {
			final String path = listedPath.replace('/', '\\');
			final String lower = path.toLowerCase(Locale.ROOT);
			if (!CampaignChoice.missionPicture(lower)) {
				continue;
			}
			final ByteBuffer file = data.read(path);
			if (file == null) {
				continue;
			}
			final ByteBuffer bytes = file.duplicate();
			bytes.position(0);
			final byte[] encoded = new byte[bytes.remaining()];
			bytes.get(encoded);
			final BitmapFactory.Options options = new BitmapFactory.Options();
			options.inJustDecodeBounds = true;
			BitmapFactory.decodeByteArray(encoded, 0, encoded.length, options);
			options.inJustDecodeBounds = false;
			options.inSampleSize = 1;
			while ((Math.min(options.outWidth, options.outHeight) / (options.inSampleSize * 2)) >= 256) {
				options.inSampleSize *= 2;
			}
			final Bitmap bitmap = BitmapFactory.decodeByteArray(encoded, 0, encoded.length, options);
			if (bitmap == null) {
				continue;
			}
			final String name = String.format(Locale.ROOT, "m%03d.jpg", number++);
			save(bitmap, new File(folder, name), Bitmap.CompressFormat.JPEG);
			bitmap.recycle();
			lines.append(name).append('\t').append(lower.substring(MISSION_FOLDER.length())).append('\n');
		}
		if (number == 0) {
			return false;
		}
		write(index, lines.toString());
		return true;
	}

	private enum Shape {
		PLAIN, EDGE, HOLDER
	}

	private static Item image(final SkinArt.Item art, final Shape shape) {
		return new Item(art.name, art.shown, (data, target) -> {
			ArgbImage image = LauncherImages.decode(data, art.path);
			if ((image == null) && (art.alternative != null)) {
				image = LauncherImages.decode(data, art.alternative);
			}
			if (image == null) {
				return false;
			}
			final ArgbImage shaped;
			switch (shape) {
			case EDGE:
				shaped = LauncherImages.edgeNine(image);
				break;
			case HOLDER:
				shaped = LauncherImages.holder(image);
				break;
			default:
				shaped = image;
				break;
			}
			save(GameCatalog.bitmap(shaped), target, Bitmap.CompressFormat.PNG);
			return true;
		});
	}

	/**
	 * A PNG or JPEG of the Reforged interface. With a slice the image is a whole frame and becomes the 3 x 3 image the
	 * frame drawing takes; pictures larger than a screen are scaled down.
	 */
	private static Item web(final SkinArt.Item art) {
		final String name = art.name;
		final String path = art.path;
		final int slice = art.slice;
		final boolean centre = art.centre;
		return new Item(name, art.shown, (data, target) -> {
			if (!data.has(path)) {
				return false;
			}
			final ByteBuffer file = data.read(path);
			if (file == null) {
				return false;
			}
			final ByteBuffer bytes = file.duplicate();
			bytes.position(0);
			final byte[] encoded = new byte[bytes.remaining()];
			bytes.get(encoded);
			final BitmapFactory.Options options = new BitmapFactory.Options();
			options.inJustDecodeBounds = true;
			BitmapFactory.decodeByteArray(encoded, 0, encoded.length, options);
			options.inJustDecodeBounds = false;
			options.inSampleSize = 1;
			// The shield is a large file drawn small.
			final int largest = SkinArt.VERSION_DEFINITIVE.equals(name) ? 512 : 2048;
			while ((slice == 0) && ((Math.max(options.outWidth, options.outHeight) / options.inSampleSize) > largest)) {
				options.inSampleSize *= 2;
			}
			final Bitmap bitmap = BitmapFactory.decodeByteArray(encoded, 0, encoded.length, options);
			if (bitmap == null) {
				return false;
			}
			save(slice > 0 ? sliced(bitmap, slice, centre) : bitmap, target,
					name.endsWith(".jpg") ? Bitmap.CompressFormat.JPEG : Bitmap.CompressFormat.PNG);
			return true;
		});
	}

	/** Corners kept, edges and middle scaled to squares of the slice size; without centre the middle stays empty. */
	private static Bitmap sliced(final Bitmap frame, final int slice, final boolean centre) {
		final int s = Math.min(slice, Math.min(frame.getWidth(), frame.getHeight()) / 3);
		final int[] xs = { 0, s, frame.getWidth() - s, frame.getWidth() };
		final int[] ys = { 0, s, frame.getHeight() - s, frame.getHeight() };
		final Bitmap nine = Bitmap.createBitmap(s * 3, s * 3, Bitmap.Config.ARGB_8888);
		final Canvas canvas = new Canvas(nine);
		final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 3; column++) {
				if ((row == 1) && (column == 1) && !centre) {
					continue;
				}
				canvas.drawBitmap(frame, new Rect(xs[column], ys[row], xs[column + 1], ys[row + 1]),
						new Rect(column * s, row * s, (column + 1) * s, (row + 1) * s), paint);
			}
		}
		return nine;
	}

	/** The image at a path given without extension: DDS in data from 1.30 on, BLP before. */
	static Bitmap decode(final DataSource data, final String path) throws IOException {
		return GameCatalog.bitmap(LauncherImages.decode(data, path));
	}

	/** Loading screens are four tiles: two square ones above and two half-height ones below. */
	private static boolean tiles(final DataSource data, final String prefix, final File target) throws IOException {
		final ArgbImage joined = LauncherImages.tiles(data, prefix);
		if (joined == null) {
			return false;
		}
		save(GameCatalog.bitmap(joined), target, Bitmap.CompressFormat.JPEG);
		return true;
	}

	private static boolean copy(final DataSource data, final String path, final File target) throws IOException {
		if (!data.has(path)) {
			return false;
		}
		try (InputStream in = data.getResourceAsStream(path)) {
			if (in == null) {
				return false;
			}
			store(in, target);
		}
		return true;
	}

	/** The first picture of a recording, kept as a picture of its own. */
	private static boolean poster(final DataSource data, final String recording, final File target) throws IOException {
		final File copy = new File(target.getParentFile(), target.getName() + ".webm");
		try {
			if (!copy(data, recording, copy)) {
				return false;
			}
			final MediaMetadataRetriever retriever = new MediaMetadataRetriever();
			try {
				retriever.setDataSource(copy.getAbsolutePath());
				final Bitmap frame = retriever.getFrameAtTime(0);
				if (frame == null) {
					return false;
				}
				save(frame, target, Bitmap.CompressFormat.JPEG);
				return true;
			}
			finally {
				try {
					retriever.release();
				}
				catch (final IOException | RuntimeException e) {
					Log.w(TAG, "Unable to release the metadata reader", e);
				}
			}
		}
		finally {
			copy.delete();
		}
	}

	/** The scene recordings and a first frame of each, shown until the recording plays. */
	private static boolean scene(final DataSource data, final String scene, final File target) throws IOException {
		if (!copy(data, "webui\\webms\\" + scene + ".webm", target)) {
			return false;
		}
		final File first = new File(target.getParentFile(), scene + ".jpg");
		boolean unplayable = true;
		try {
			final Bitmap picture = Vp9Decoder.firstPicture(target);
			if (picture != null) {
				save(picture, first, Bitmap.CompressFormat.JPEG);
				unplayable = false;
				return true;
			}
			unplayable = false;
		}
		finally {
			// Without this a recording neither decoder can show would stand where the live scene can.
			if (unplayable) {
				target.delete();
			}
		}
		final MediaMetadataRetriever retriever = new MediaMetadataRetriever();
		try {
			retriever.setDataSource(target.getAbsolutePath());
			final Bitmap frame = retriever.getFrameAtTime(0);
			if (frame != null) {
				save(frame, first, Bitmap.CompressFormat.JPEG);
			}
		}
		catch (final RuntimeException e) {
			Log.w(TAG, "No poster frame for " + scene, e);
		}
		finally {
			try {
				retriever.release();
			}
			catch (final IOException | RuntimeException e) {
				Log.w(TAG, "Unable to release the metadata reader", e);
			}
		}
		return true;
	}

	/** The glue strings the launcher shows, so that it speaks as the installed game does. */
	private static boolean strings(final DataTable ini, final DataSource data, final File target)
			throws IOException {
		final Map<String, String> found = GlueText.read(ini, data);
		if (found == null) {
			return false;
		}
		final StringBuilder text = new StringBuilder();
		for (final Map.Entry<String, String> entry : found.entrySet()) {
			text.append(entry.getKey()).append('\t').append(entry.getValue()).append('\n');
		}
		write(target, text.toString());
		return true;
	}

	private static void save(final Bitmap bitmap, final File target, final Bitmap.CompressFormat format)
			throws IOException {
		AtomicFileWrite.sweep(target, ".part");
		final File partial = AtomicFileWrite.temporary(target, ".part");
		try (OutputStream out = new FileOutputStream(partial)) {
			if (!bitmap.compress(format, 90, out)) {
				throw new IOException("Unable to encode " + target.getName());
			}
		}
		catch (final IOException | RuntimeException e) {
			partial.delete();
			throw e;
		}
		if (!partial.renameTo(target)) {
			partial.delete();
			throw new IOException("Unable to store " + target);
		}
	}

	private static byte[] bytes(final InputStream in) throws IOException {
		final ByteArrayOutputStream out = new ByteArrayOutputStream();
		final byte[] buffer = new byte[65536];
		int read;
		while ((read = in.read(buffer)) != -1) {
			out.write(buffer, 0, read);
		}
		return out.toByteArray();
	}

	private static void store(final InputStream in, final File target) throws IOException {
		AtomicFileWrite.sweep(target, ".part");
		final File partial = AtomicFileWrite.temporary(target, ".part");
		try (OutputStream out = new FileOutputStream(partial)) {
			final byte[] buffer = new byte[65536];
			int read;
			while ((read = in.read(buffer)) != -1) {
				out.write(buffer, 0, read);
			}
		}
		catch (final IOException | RuntimeException e) {
			partial.delete();
			throw e;
		}
		if (!partial.renameTo(target)) {
			partial.delete();
			throw new IOException("Unable to store " + target);
		}
	}

	private static void write(final File file, final String text) throws IOException {
		file.getParentFile().mkdirs();
		AtomicFileWrite.sweep(file, ".part");
		final File partial = AtomicFileWrite.temporary(file, ".part");
		try {
			Files.write(partial.toPath(), text.getBytes(StandardCharsets.UTF_8));
		}
		catch (final IOException e) {
			partial.delete();
			throw e;
		}
		if (!partial.renameTo(file)) {
			partial.delete();
			throw new IOException("Unable to store " + file);
		}
	}

	private static String read(final File file) {
		if (!file.isFile()) {
			return null;
		}
		try {
			return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
		}
		catch (final IOException e) {
			return null;
		}
	}

	private static void deleteTree(final File file) {
		final File[] children = file.listFiles();
		if (children != null) {
			for (final File child : children) {
				deleteTree(child);
			}
		}
		file.delete();
	}

	/** The cached art loaded for drawing. Missing files give null, and the drawings fall back. */
	static final class Art {
		private final SkinCache cache;
		private final Map<String, Bitmap> bitmaps = new HashMap<>();
		private final Map<String, FrameGeometry> geometries = new HashMap<>();
		private final Map<String, String> strings = new HashMap<>();
		private Typeface font;
		private Typeface fontBold;

		/** Whether the pictures are the Forsaken Kingdom ones; see {@link SkinChoice#look}. */
		private final boolean forsakenLook;

		Art(final SkinCache cache) {
			this(cache, cache.forsakenScene.getAsBoolean());
		}

		Art(final SkinCache cache, final boolean forsakenScene) {
			this.cache = cache;
			this.forsakenLook = FORSAKEN_SKIN.equals(SkinChoice.look(cache.skin(), forsakenScene));
			final String text = read(cache.file(STRINGS));
			if (text != null) {
				for (final String line : text.split("\n")) {
					final int tab = line.indexOf('\t');
					if (tab > 0) {
						this.strings.put(line.substring(0, tab), line.substring(tab + 1));
					}
				}
			}
		}

		Bitmap bitmap(final String name) {
			if (!this.bitmaps.containsKey(name)) {
				final File file = file(name);
				Bitmap picture = file.isFile() ? BitmapFactory.decodeFile(file.getAbsolutePath()) : null;
				final File plain = this.cache.file(name);
				if ((picture == null) && !file.equals(plain) && plain.isFile()) {
					// A damaged Forsaken Kingdom picture: the Reforged one stands in.
					picture = BitmapFactory.decodeFile(plain.getAbsolutePath());
				}
				this.bitmaps.put(name, picture != null || file.isFile() ? picture
						: FallbackArt.of(name, this.cache.reforged));
			}
			return this.bitmaps.get(name);
		}

		/** Where the frame of a picture of the skin lies inside it (see {@link FrameGeometry}); the whole box when none. */
		FrameGeometry geometry(final String name) {
			FrameGeometry found = this.geometries.get(name);
			if (found == null) {
				final Bitmap picture = bitmap(name);
				found = picture == null ? FrameGeometry.WHOLE
						: FrameGeometry.of((x, y) -> Color.alpha(picture.getPixel(x, y)), (x, y) -> {
							final int pixel = picture.getPixel(x, y);
							return Math.max(Color.red(pixel), Math.max(Color.green(pixel), Color.blue(pixel)));
						}, picture.getWidth(), picture.getHeight());
				this.geometries.put(name, found);
			}
			return found;
		}

		/** The picture behind the launcher's pages and the preparation: the Reforged skin's menu scene, else the generic screen. */
		Bitmap pageBackground() {
			final Bitmap scene = bitmap(SkinArt.setupBackground(this.cache.reforged));
			return scene != null ? scene : bitmap(SkinArt.BACKGROUND);
		}

		/** The name of a scene's recording in this skin. */
		String sceneName(final String scene) {
			return this.cache.sceneName(scene);
		}

		/** A scene's first frame in this skin, or null when the game data has no recording of it. */
		Bitmap poster(final String scene) {
			final String recorded = this.cache.sceneName(scene);
			final String name = "webms/" + recorded + ".jpg";
			if (!this.bitmaps.containsKey(name)) {
				final File file = this.cache.scene(recorded, true);
				this.bitmaps.put(name, file.isFile() ? BitmapFactory.decodeFile(file.getAbsolutePath()) : null);
			}
			return this.bitmaps.get(name);
		}

		/** The scene's recording in this skin, or null when the game data has none. */
		File recording(final String scene) {
			final File file = this.cache.scene(this.cache.sceneName(scene), false);
			return file.isFile() && (file.length() > 0) ? file : null;
		}

		/** How many of the menu and campaign recordings the game data had. */
		int recordings() {
			int count = 0;
			for (final String scene : SCENES) {
				if (recording(scene) != null) {
					count++;
				}
			}
			return count;
		}

		boolean reforged() {
			return this.cache.reforged;
		}

		/** Whether the art drawn is the Forsaken Kingdom one. */
		boolean forsaken() {
			return this.forsakenLook;
		}

		/** Whether the chosen skin has the Forsaken Kingdom menu picture among its own. */
		boolean offersForsaken() {
			return this.cache.forsaken;
		}

		/** A piece's file in this look. */
		private File file(final String name) {
			if (this.forsakenLook) {
				final File variant = this.cache.file(SkinArt.forsakenVariant(name));
				if (variant.isFile()) {
					return variant;
				}
			}
			return this.cache.file(name);
		}

		/** Reads the pictures another look of the same skin has already drawn with, and those named. */
		void preload(final Collection<String> drawn, final String... more) {
			for (final String name : drawn) {
				if (name.startsWith("webms/")) {
					final File file = this.cache.file(name);
					this.bitmaps.put(name, file.isFile() ? BitmapFactory.decodeFile(file.getAbsolutePath()) : null);
				}
				else {
					bitmap(name);
				}
			}
			for (final String name : more) {
				bitmap(name);
			}
		}

		boolean of(final SkinCache cache, final boolean forsaken) {
			return (this.cache == cache) && (this.forsakenLook == forsaken);
		}

		Collection<String> drawn() {
			return new ArrayList<>(this.bitmaps.keySet());
		}

		SkinArt.Palette palette() {
			return SkinArt.Palette.of(this.cache.reforged, this.forsakenLook);
		}

		int gold() {
			return palette().gold;
		}

		int text() {
			return palette().text;
		}

		int text2() {
			return palette().text2;
		}

		/** Row lines and the plain frames drawn when an edge file is missing. */
		int line() {
			return palette().line;
		}

		boolean has(final String name) {
			return file(name).isFile();
		}

		/** The small mission pictures: their cached name by the lower case path below the campaign pictures. */
		Map<String, String> missionPictures() {
			final Map<String, String> pictures = new LinkedHashMap<>();
			final String index = read(this.cache.file(MISSIONS));
			if (index != null) {
				final String folder = MISSIONS.substring(0, MISSIONS.indexOf('/') + 1);
				for (final String line : index.split("\n")) {
					final int tab = line.indexOf('\t');
					if (tab > 0) {
						pictures.put(line.substring(tab + 1), folder + line.substring(0, tab));
					}
				}
			}
			return pictures;
		}

		/** The skin's text font: the Reforged interface's MasterFont there, Friz Quadrata on the classic skin. */
		Typeface font() {
			if (this.font == null) {
				this.font = load(this.cache.reforged && has(FONT_MASTER) ? FONT_MASTER : FONT);
			}
			return this.font;
		}

		/** MasterFontBold of the Reforged interface, for headings and names; the text font where the data lacks it. */
		Typeface fontBold() {
			if (this.fontBold == null) {
				this.fontBold = this.cache.reforged && has(FONT_BOLD) ? load(FONT_BOLD) : font();
			}
			return this.fontBold;
		}

		private Typeface load(final String name) {
			final File file = this.cache.file(name);
			Typeface loaded = null;
			if (file.isFile()) {
				try {
					loaded = Typeface.createFromFile(file);
				}
				catch (final RuntimeException e) {
					Log.w(TAG, "Unable to load " + file, e);
				}
			}
			if ((loaded != null) && (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)) {
				loaded = withGlobalFallback(file, loaded);
			}
			return loaded != null ? loaded : Typeface.SERIF;
		}

		private Typeface withGlobalFallback(final File main, final Typeface plain) {
			final File global = this.cache.file(FONT_GLOBAL);
			if (!global.isFile()) {
				return plain;
			}
			try {
				return new Typeface.CustomFallbackBuilder(new FontFamily.Builder(new Font.Builder(main).build()).build())
						.addCustomFallback(new FontFamily.Builder(new Font.Builder(global).build()).build())
						// A custom list has no system fonts behind it unless named; they bring the signs the data lacks.
						.setSystemFallback("sans-serif").build();
			}
			catch (final IOException | RuntimeException e) {
				Log.w(TAG, "Unable to add " + global, e);
				return plain;
			}
		}

		String string(final String key, final String fallback) {
			final String value = this.strings.get(key);
			return value != null ? value : fallback;
		}
	}
}
