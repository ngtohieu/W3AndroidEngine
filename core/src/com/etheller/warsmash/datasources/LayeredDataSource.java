package com.etheller.warsmash.datasources;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.util.DataSourceFileHandle;

/**
 * Game data with graphics packages laid over the Classic files: a path the package has is read from the package, every
 * other path from the Classic data. The in-game interface (the "ui" folder) and the command button icons come from
 * the same packages as the models: the menus have a look of their own, which the game does not follow.
 * <p>
 * A package keeps the textures of the new materials as .dds, many with a "_diffuse" suffix (the terrain tiles), and
 * the speech of its models in its own locale folder; both are looked for under the names the Classic data asks for.
 */
public final class LayeredDataSource implements DataSource {
	public static final String HD_PACKAGE = "_hd.w3mod";
	public static final String DE_PACKAGE = "_de.w3mod";
	private static final String INTERFACE_FOLDER = "ui\\";
	/**
	 * Interface files whose package version is another picture under the same name: the HD cinematic border is the
	 * stone frame of the portrait, the Classic one the edge strip of the letterbox bars. The Reforged cinematic panel
	 * asks for the package's file by its packaged path.
	 */
	private static final String[] OTHER_PICTURES = { "-cinematic-border." };
	private static final String DIFFUSE_SUFFIX = "_diffuse";
	private static final int NOT_LAYERED = -1;
	private static final int UNKNOWN = -2;

	private final DataSource data;
	private final GraphicsSet graphics;
	private final String[] layers;
	/** Whether the layer is a package's folder of the data's own language while another language is chosen. */
	private final boolean[] fallbackSpeech;
	/** The folders of the chosen language's own speech in the Classic data, empty when no other language is chosen. */
	private final String[] chosenSpeech;
	/** For each asked path the layer it reads from, twice over, plus one for the "_diffuse" name; or NOT_LAYERED. */
	private final PathCache resolved = new PathCache();

	/**
	 * @param graphics the in-game graphics
	 * @param layers   the folders laid over the data, the one that wins first
	 */
	private LayeredDataSource(final DataSource data, final GraphicsSet graphics, final String[] layers) {
		this(data, graphics, layers, new boolean[layers.length], new String[0]);
	}

	private LayeredDataSource(final DataSource data, final GraphicsSet graphics, final String[] layers,
			final boolean[] fallbackSpeech, final String[] chosenSpeech) {
		this.data = data;
		this.graphics = graphics;
		this.layers = layers;
		this.fallbackSpeech = fallbackSpeech;
		this.chosenSpeech = chosenSpeech;
	}

	/** The data as a game reads it with these graphics: the data itself for Classic, or for data without them. */
	public static DataSource wrap(final DataSource data, final GraphicsSet graphics, final String... locales) {
		if ((graphics == GraphicsSet.CLASSIC) || !graphics.isAvailable(data)) {
			return data;
		}
		// The graphics' packages the data lacks are left out; locales are the language folders of the data, such as
		// "enus", the one that wins first.
		final List<String> layers = new ArrayList<>();
		final List<Boolean> fallback = new ArrayList<>();
		layers(data, graphics.getPackages(), locales, layers, fallback);
		final boolean[] fallbackSpeech = new boolean[layers.size()];
		for (int i = 0; i < fallbackSpeech.length; i++) {
			fallbackSpeech[i] = fallback.get(i);
		}
		return new LayeredDataSource(data, graphics, layers.toArray(new String[0]), fallbackSpeech,
				chosenSpeech(locales));
	}

	/** Where the Classic data keeps the speech of the language chosen before the one its data is made for. */
	private static String[] chosenSpeech(final String[] locales) {
		if ((locales.length < 2) || (locales[0] == null) || locales[0].isEmpty()) {
			return new String[0];
		}
		return new String[] { "_locales\\" + locales[0] + ".w3mod\\", "war3.w3mod\\_locales\\" + locales[0] + ".w3mod\\" };
	}

	/**
	 * A map's files with the map's own graphics packages over them: a map made for 2.0 and later data can keep the
	 * textures and models it shows in those graphics in "_hd.w3mod" and "_de.w3mod" folders of its archive, with
	 * language folders inside them, as the game data does. The map files themselves for Classic.
	 */
	public static DataSource overMap(final DataSource mapContents, final GraphicsSet graphics, final String locale) {
		if (graphics == GraphicsSet.CLASSIC) {
			return mapContents;
		}
		final List<String> layers = new ArrayList<>();
		for (final String graphicsPackage : graphics.getPackages()) {
			if ((locale != null) && !locale.isEmpty()) {
				layers.add(graphicsPackage + "\\_locales\\" + locale.toLowerCase(Locale.US) + ".w3mod\\");
			}
			layers.add(graphicsPackage + "\\");
		}
		return new LayeredDataSource(mapContents, graphics, layers.toArray(new String[0]));
	}

	@Override
	public DataSource graphicsIndependent() {
		return this.data.graphicsIndependent();
	}

	/** The graphics a data source shows: its own when it is layered or a map over layered data, else Classic. */
	public static GraphicsSet graphicsOf(final DataSource data) {
		if (data instanceof War3Map) {
			return ((War3Map) data).getGraphics();
		}
		return data instanceof LayeredDataSource ? ((LayeredDataSource) data).graphics : GraphicsSet.CLASSIC;
	}

	/** Whether the game data has the first package of these graphics (its "_de.w3mod" for DE). */
	public static boolean holdsGraphics(final DataSource data, final GraphicsSet graphics) {
		final String[] packages = graphics.getPackages();
		return (packages.length > 0) && data.has(packages[0] + "\\" + GraphicsSet.PACKAGE_MARK);
	}

	private static void layers(final DataSource data, final String[] packages, final String[] locales,
			final List<String> layers, final List<Boolean> fallback) {
		for (final String graphicsPackage : packages) {
			if (data.has(graphicsPackage + "\\" + GraphicsSet.PACKAGE_MARK)) {
				// The package's speech wins over its other files, as a locale layer does over the Classic data.
				for (int i = 0; i < locales.length; i++) {
					final String locale = locales[i];
					if ((locale != null) && !locale.isEmpty()) {
						layers.add(graphicsPackage + "\\_locales\\" + locale + ".w3mod\\");
						fallback.add(i > 0);
					}
				}
				layers.add(graphicsPackage + "\\");
				fallback.add(false);
			}
		}
	}

	/** The path in the data that is read for this path. */
	String resolve(final String filepath) {
		if (filepath == null) {
			return null;
		}
		final int found = foundLayer(filepath);
		if (found == NOT_LAYERED) {
			return filepath;
		}
		final String path = filepath.replace('/', '\\');
		final String layer = this.layers[found >> 1];
		return (found & 1) == 0 ? layer + path : layer + diffuseName(path);
	}

	private static String diffuseName(final String path) {
		return path.substring(0, path.length() - 4) + DIFFUSE_SUFFIX + ".dds";
	}

	/** @return twice the index of the layer that has the path, plus one for its "_diffuse" name; or NOT_LAYERED */
	private int findLayered(final String filepath) {
		final String path = filepath.replace('/', '\\');
		final String lower = path.toLowerCase(Locale.US);
		if (lower.startsWith(HD_PACKAGE) || lower.startsWith(DE_PACKAGE)) {
			return NOT_LAYERED;
		}
		if (lower.startsWith(INTERFACE_FOLDER) && isOtherPicture(lower)) {
			return NOT_LAYERED;
		}
		final String diffuse = lower.endsWith(".dds") && !lower.endsWith(DIFFUSE_SUFFIX + ".dds") ? diffuseName(path)
				: null;
		for (int i = 0; i < this.layers.length; i++) {
			final String layer = this.layers[i];
			if (this.fallbackSpeech[i] && hasChosenSpeech(path)) {
				// The package has the speech of the data's own language only; a voice the chosen language has in the
				// Classic data is the one to hear.
				continue;
			}
			if (this.data.has(layer + path)) {
				return i << 1;
			}
			if ((diffuse != null) && this.data.has(layer + diffuse)) {
				return (i << 1) | 1;
			}
		}
		return NOT_LAYERED;
	}

	private boolean hasChosenSpeech(final String path) {
		if ((this.chosenSpeech.length == 0) || !DataSourceFileHandle.isSoundPath(path)) {
			return false;
		}
		for (final String folder : this.chosenSpeech) {
			for (final String name : DataSourceFileHandle.soundNames(path)) {
				if (this.data.has(folder + name)) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean isOtherPicture(final String lowerPath) {
		for (final String name : OTHER_PICTURES) {
			if (lowerPath.contains(name)) {
				return true;
			}
		}
		return false;
	}

	private boolean isLayered(final String filepath) {
		return foundLayer(filepath) != NOT_LAYERED;
	}

	/** What {@link #findLayered} says of the path, looked up once. */
	private int foundLayer(final String filepath) {
		if (filepath == null) {
			return NOT_LAYERED;
		}
		int found = this.resolved.get(filepath, UNKNOWN);
		if (found == UNKNOWN) {
			found = findLayered(filepath);
			this.resolved.put(filepath, found);
		}
		return found;
	}

	@Override
	public InputStream getResourceAsStream(final String filepath) throws IOException {
		return this.data.getResourceAsStream(resolve(filepath));
	}

	@Override
	public IndependentStream.Opener opener(final String filepath) {
		return this.data.opener(resolve(filepath));
	}

	@Override
	public String originOf(final String filepath) {
		return this.data.originOf(resolve(filepath));
	}

	@Override
	public File getFile(final String filepath) throws IOException {
		return this.data.getFile(resolve(filepath));
	}

	@Override
	public File fileOnDisk(final String filepath) {
		return this.data.fileOnDisk(resolve(filepath));
	}

	@Override
	public File getDirectory(final String filepath) throws IOException {
		return this.data.getDirectory(filepath);
	}

	@Override
	public ByteBuffer read(final String path) throws IOException {
		return this.data.read(resolve(path));
	}

	/** The Classic file of this path, which a package's file of the same name replaces; null when there is none. */
	public ByteBuffer readClassic(final String filepath) throws IOException {
		return this.data.has(filepath) ? this.data.read(filepath) : null;
	}

	@Override
	public boolean mayHaveFolder(final String folder) {
		for (final String layer : this.layers) {
			if (this.data.mayHaveFolder(layer + folder)) {
				return true;
			}
		}
		return this.data.mayHaveFolder(folder);
	}

	@Override
	public boolean has(final String filepath) {
		return isLayered(filepath) || this.data.has(filepath);
	}

	/**
	 * The topmost package with any of the paths decides, whatever the path's place in the list, and the Classic files
	 * come last: a sound the HD package has as .ogg wins over the .flac of the DE package below it.
	 */
	@Override
	public String findFirst(final String... filepaths) {
		int topmost = Integer.MAX_VALUE;
		String topmostPath = null;
		for (final String filepath : filepaths) {
			final int found = foundLayer(filepath);
			if ((found != NOT_LAYERED) && ((found >> 1) < topmost)) {
				topmost = found >> 1;
				topmostPath = filepath;
			}
		}
		return topmostPath != null ? topmostPath : this.data.findFirst(filepaths);
	}

	@Override
	public Collection<String> getListfile() {
		return this.data.getListfile();
	}

	@Override
	public Collection<String> getListfile(final Predicate<String> accept) {
		return this.data.getListfile(accept);
	}

	@Override
	public Collection<String> getListfileByExtension(final String extension) {
		return this.data.getListfileByExtension(extension);
	}

	@Override
	public void close() throws IOException {
		this.data.close();
	}
}
