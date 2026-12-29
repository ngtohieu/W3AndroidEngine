package com.etheller.warsmash.parsers.w3x;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.zip.Checksum;

import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.FileReadChannel;
import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;

import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.datasources.IndependentStream;
import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.datasources.MpqDataSource;
import com.etheller.warsmash.datasources.SubdirDataSource;
import com.etheller.warsmash.datasources.UnpackedMapDataSource;
import com.etheller.warsmash.parsers.w3x.doo.War3MapDoo;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.parsers.w3x.unitsdoo.War3MapUnitsDoo;
import com.etheller.warsmash.parsers.w3x.w3e.War3MapW3e;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.w3r.War3MapW3r;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.units.custom.WTS;

import mpq.MPQArchive;
import mpq.MPQException;

/**
 * Warcraft 3 map (W3X and W3M).
 */
public class War3Map implements DataSource {

	private CompoundDataSource baseDataSource;
	private DataSource dataSource;
	private DataSource internalMpqContentsDataSource;
	private DataSource mapContentsDataSource;
	/** The files of the custom campaign the map is a mission of, or null. */
	private DataSource campaignContentsDataSource;
	private final LeftOutFiles leftOutFiles = new LeftOutFiles();
	private GraphicsSet graphics = GraphicsSet.CLASSIC;
	/** A map of a data folder bigger than this is read from its file: held in the heap, a big map is too much on Android. */
	private static final long IN_MEMORY_LIMIT = 16L << 20;

	/** Reads the archive straight from the file, which keeps none of its contents in the heap. */
	private static MpqDataSource openFromFile(final File file) throws IOException, MPQException {
		final FileReadChannel sbc = new FileReadChannel(file);
		try {
			return new MpqDataSource(new MPQArchive(sbc), sbc);
		}
		catch (final IOException | MPQException | RuntimeException e) {
			sbc.close();
			throw e;
		}
	}

	public War3Map(final DataSource dataSource, final String mapFileName) {
		this(dataSource, mapFileName, false);
	}

	/**
	 * @param fromDisk
	 *            read an archive that lies in a file from the file whatever its size, as a list of maps does, which
	 *            opens each map only to read a few of its files and keeps none of the archive in the heap
	 */
	public War3Map(final DataSource dataSource, final String mapFileName, final boolean fromDisk) {
		try {
			// Slightly complex. Here's the theory:
			// 1.) Copy map into RAM
			// 2.) Setup a Data Source that will read assets
			// from either the map or the game, giving the map priority.

			// A mission of the custom campaign being played is in the campaign's own archive.
			final DataSource campaign = War3Campaign.playingContents();
			this.campaignContentsDataSource = campaignLayer(campaign, dataSource);
			final DataSource holder = (campaign != null) && campaign.has(mapFileName) ? campaign : dataSource;
			if (isKeptUnpacked(holder, mapFileName)) {
				open(dataSource, new UnpackedMapDataSource(holder, mapFileName));
				return;
			}
			final File onDisk = holder.fileOnDisk(mapFileName);
			if ((onDisk != null) && (fromDisk || (onDisk.length() > IN_MEMORY_LIMIT))) {
				this.internalMpqContentsDataSource = openFromFile(onDisk);
			}
			else {
				final SeekableByteChannel sbc = new SeekableInMemoryByteChannel(holder.read(mapFileName).array());
				this.internalMpqContentsDataSource = new MpqDataSource(new MPQArchive(sbc), sbc);
			}
			this.mapContentsDataSource = LayeredDataSource.overMap(
					localizedFiles(),
					LayeredDataSource.graphicsOf(dataSource), GameLanguage.inGame());
			this.baseDataSource = layered(dataSource, this.campaignContentsDataSource, this.mapContentsDataSource);
			this.baseDataSource.setLeftOut(this.leftOutFiles);
			this.dataSource = this.baseDataSource;
			this.graphics = LayeredDataSource.graphicsOf(dataSource);
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		catch (final MPQException e) {
			throw new RuntimeException(e);
		}
	}

	public War3Map(final DataSource dataSource, final File mapFileName) {
		try {
			open(dataSource, mapFileName);
		}
		catch (final IOException e) {
			throw new RuntimeException(e);
		}
		catch (final MPQException e) {
			throw new RuntimeException(e);
		}
	}

	private void open(final DataSource dataSource, final File mapFileName) throws IOException, MPQException {
		open(dataSource, mapFileName.isDirectory() ? new FolderDataSource(mapFileName.toPath()) : openFromFile(mapFileName));
	}

	private void open(final DataSource dataSource, final DataSource mapFiles) {
		this.internalMpqContentsDataSource = mapFiles;
		this.mapContentsDataSource = LayeredDataSource.overMap(
				localizedFiles(),
				LayeredDataSource.graphicsOf(dataSource), GameLanguage.inGame());
		this.campaignContentsDataSource = campaignLayer(War3Campaign.playingContents(), dataSource);
		this.baseDataSource = layered(dataSource, this.campaignContentsDataSource, this.mapContentsDataSource);
		this.baseDataSource.setLeftOut(this.leftOutFiles);
		this.dataSource = this.baseDataSource;
		this.graphics = LayeredDataSource.graphicsOf(dataSource);
	}

	/**
	 * Whether the game data keeps the map unpacked, as the storage of version 1.30 does for the campaign maps (the files
	 * of "maps\campaign\human01.w3m" lie in a folder of that name). The files are read through the data source, so
	 * the data may be a folder, a package or the game's own storage.
	 */
	public static boolean isUnpackedMap(final DataSource data, final String mapPath) {
		return (mapPath != null) && isMapFileName(mapPath) && data.has(mapPath + "\\war3map.w3i");
	}

	/**
	 * Whether the data has the map only as a folder of its files. The storage of 1.30 also answers for the folder's own
	 * name, with its index of the files ("TVFS"), which is no archive.
	 */
	public static boolean isKeptUnpacked(final DataSource data, final String mapPath) throws IOException {
		if (!isUnpackedMap(data, mapPath)) {
			return false;
		}
		if (!data.has(mapPath)) {
			return true;
		}
		return isStorageIndex(data.read(mapPath));
	}

	/** Whether what the storage of 1.30 gave for a name is its index of the folder of that name, not a file. */
	public static boolean isStorageIndex(final ByteBuffer entry) {
		final int start = entry.position();
		return (entry.remaining() >= 4) && (entry.get(start) == 'T') && (entry.get(start + 1) == 'V')
				&& (entry.get(start + 2) == 'F') && (entry.get(start + 3) == 'S');
	}

	/** Whether the data has the map as an archive or as a folder of its files. */
	public static boolean hasMap(final DataSource data, final String mapPath) {
		return data.has(mapPath) || isUnpackedMap(data, mapPath);
	}

	/**
	 * The maps of the data that are kept unpacked, as the paths of their folders: those with a map information file
	 * in a folder named like a map.
	 */
	public static Collection<String> unpackedMaps(final DataSource data) {
		final Set<String> folders = new LinkedHashSet<>();
		final String info = "war3map.w3i";
		for (final String path : data.getListfile(DataSource.PathFilter.endingWith(info))) {
			final int end = path.length() - info.length() - 1;
			if ((end > 0) && ((path.charAt(end) == '\\') || (path.charAt(end) == '/'))
					&& isMapFileName(path.substring(0, end))) {
				folders.add(path.substring(0, end));
			}
		}
		return folders;
	}

	private static boolean isMapFileName(final String path) {
		final String lower = path.toLowerCase(Locale.ROOT);
		return lower.endsWith(".w3x") || lower.endsWith(".w3m");
	}

	/** The campaign's files as a map's own are read: with the graphics packages in its archive over them. */
	private static DataSource campaignLayer(final DataSource campaign, final DataSource game) {
		return campaign == null ? null
				: LayeredDataSource.overMap(campaign, LayeredDataSource.graphicsOf(game), GameLanguage.inGame());
	}

	/**
	 * The game data, then the files of the custom campaign being played (its object data and imports), then the map's
	 * own files, each over the ones before.
	 */
	static CompoundDataSource layered(final DataSource game, final DataSource campaign,
			final DataSource map) {
		return new CompoundDataSource(
				campaign == null ? Arrays.asList(game, map) : Arrays.asList(game, campaign, map));
	}

	/**
	 * The files of a map archive with the ones of its language folder over them: a map of the Reforged campaigns keeps
	 * its text in each language of the game in a "_Locales/xxXX.w3mod" folder. The files themselves when the language
	 * is English or the map has no folder of it.
	 */
	public static DataSource localized(final DataSource contents, final String locale) {
		final String folder = GameLanguage.mapFolder(locale);
		if ((folder == null) || !hasFolder(contents, folder)) {
			return contents;
		}
		return new CompoundDataSource(Arrays.asList(contents, new SubdirDataSource(contents, folder)));
	}

	/** One of the language folder's own source, too, tells the map of a file that does not read. */
	private DataSource localizedFiles() {
		final DataSource files = localized(this.internalMpqContentsDataSource, GameLanguage.inGame());
		if (files instanceof CompoundDataSource) {
			((CompoundDataSource) files).setLeftOut(this.leftOutFiles);
		}
		return files;
	}

	private static boolean hasFolder(final DataSource contents, final String folder) {
		if (contents.has(folder + "war3map.wts")) {
			return true;
		}
		final String prefix = folder.replace('/', '\\').toLowerCase(Locale.ROOT);
		return !contents.getListfile(path -> path.replace('/', '\\').toLowerCase(Locale.ROOT).startsWith(prefix))
				.isEmpty();
	}

	/** The map's own files, whether it is an archive or a folder. */
	public DataSource getInternalContentsDataSource() {
		return this.internalMpqContentsDataSource;
	}

	public MpqDataSource getInternalMpqContentsDataSource() {
		// TODO remove cast
		return (MpqDataSource) this.internalMpqContentsDataSource;
	}

	public War3MapW3i readMapInformation() throws IOException {
		War3MapW3i mapInfo;
		try (InputStream stream = required("war3map.w3i")) {
			mapInfo = new War3MapW3i(stream);
		}
		noteDamage("war3map.w3i", mapInfo.getProblem());
		return mapInfo;
	}

	/** A file no map starts without. */
	private InputStream required(final String name) throws IOException {
		final InputStream file = this.dataSource.getResourceAsStream(name);
		if (file == null) {
			throw new FileNotFoundException(name + " is missing, the map is incomplete or damaged");
		}
		return file;
	}

	/**
	 * Whether the map has the JASS script the engine runs, where the script file list looks for it. Maps saved with a
	 * Lua script (World Editor 1.31 and later) carry war3map.lua instead.
	 */
	public boolean hasJassScript() {
		return has("Scripts\\war3map.j") || has("war3map.j");
	}

	public boolean hasLuaScript() {
		return has("Scripts\\war3map.lua") || has("war3map.lua");
	}

	/**
	 * Tells of a file that reads only up to some place, if it does: the map is played with what stands before it, unless
	 * the game may not go on without the file.
	 */
	private void noteDamage(final String file, final String damage) throws IOException {
		if (damage != null) {
			DataErrors.record(DataErrors.BAD_ENTRY, file);
			leaveOut(file, "what stands before the damage is used", new IOException(damage));
		}
	}

	public War3MapW3e readEnvironment() throws IOException {
		War3MapW3e environment;
		try (InputStream stream = required("war3map.w3e")) {
			environment = new War3MapW3e(stream);
		}
		return environment;
	}

	/** The pathing of the terrain, or null when the file is missing or does not read: the terrain itself gives it then. */
	public War3MapWpm readPathing() throws IOException {
		try (InputStream stream = required("war3map.wpm")) {
			return new War3MapWpm(stream);
		}
		catch (final IOException e) {
			leaveOut("war3map.wpm", "the pathing is worked out from the terrain", e);
			return null;
		}
	}

	/** The placed doodads that read; that not all do is no reason not to start the map. */
	public War3MapDoo readDoodads(final War3MapW3i war3MapW3i) throws IOException {
		War3MapDoo doodads = null;
		try (InputStream file = this.dataSource.getResourceAsStream("war3map.doo")) {
			if (file != null) {
				doodads = new War3MapDoo(file, war3MapW3i);
			}
		}
		catch (final IOException e) {
			leaveOut("war3map.doo", "the placed doodads are left out", e);
		}
		if (doodads == null) {
			return new War3MapDoo(null, war3MapW3i);
		}
		noteDamage("war3map.doo", doodads.getProblem());
		return doodads;
	}

	/** The units placed in the editor that read; the map's script makes its own. */
	public War3MapUnitsDoo readUnits(final War3MapW3i war3MapW3i) throws IOException {
		War3MapUnitsDoo units = null;
		try (InputStream file = this.dataSource.getResourceAsStream("war3mapUnits.doo")) {
			if (file != null) {
				units = new War3MapUnitsDoo(file, war3MapW3i);
			}
		}
		catch (final IOException e) {
			leaveOut("war3mapUnits.doo", "the placed units are left out", e);
		}
		if (units == null) {
			return new War3MapUnitsDoo(null, war3MapW3i);
		}
		noteDamage("war3mapUnits.doo", units.getProblem());
		return units;
	}

	public War3MapW3r readRegions() throws IOException {
		War3MapW3r unitsFile;
		try (InputStream stream = Objects.requireNonNull(this.dataSource.getResourceAsStream("war3map.w3r"),
				"war3map.w3r")) {
			unitsFile = new War3MapW3r(stream);
		}
		noteDamage("war3map.w3r", unitsFile.getProblem());
		return unitsFile;
	}

	public Warcraft3MapRuntimeObjectData readModifications() throws IOException {
		return readModifications(Warcraft3MapRuntimeObjectData.loadWTS(this.dataSource));
	}

	/** The graphics of the game data under the map. */
	public GraphicsSet getGraphics() {
		return this.graphics;
	}

	/** The map's object data over the standard data of the graphics the game data shows. */
	public Warcraft3MapRuntimeObjectData readModifications(final WTS preloadedWTS) throws IOException {
		final Warcraft3MapRuntimeObjectData changes = Warcraft3MapRuntimeObjectData.load(this.dataSource, true,
				preloadedWTS, Warcraft3MapRuntimeObjectData.loadCampaignWTS(this.dataSource), this.graphics,
				hasOwnAbilityData(), this.mapContentsDataSource);
		return changes;
	}

	/** The steps of {@link #readModifications(WTS)}, which the caller runs one after the other. */
	public Warcraft3MapRuntimeObjectData.Loading readModificationsInSteps(final WTS preloadedWTS) throws IOException {
		return Warcraft3MapRuntimeObjectData.loadInSteps(this.dataSource, true,
				preloadedWTS != null ? preloadedWTS : Warcraft3MapRuntimeObjectData.loadWTS(this.dataSource),
				Warcraft3MapRuntimeObjectData.loadCampaignWTS(this.dataSource), this.graphics, hasOwnAbilityData(),
				this.mapContentsDataSource);
	}

	private boolean hasOwnAbilityData() {
		return this.internalMpqContentsDataSource.has("Units\\AbilityData.slk");
	}

	@Override
	public InputStream getResourceAsStream(final String filepath) throws IOException {
		return this.dataSource.getResourceAsStream(filepath);
	}

	@Override
	public File getFile(final String filepath) throws IOException {
		return this.dataSource.getFile(filepath);
	}

	@Override
	public File getDirectory(final String filepath) throws IOException {
		return this.dataSource.getDirectory(filepath);
	}

	@Override
	public IndependentStream.Opener opener(final String filepath) {
		return this.dataSource.opener(filepath);
	}

	@Override
	public List<DataSource> sourcesOf(final String filepath) {
		return this.dataSource.sourcesOf(filepath);
	}

	@Override
	public String originOf(final String filepath) {
		return this.dataSource.originOf(filepath);
	}

	@Override
	public boolean mayHaveFolder(final String folder) {
		return this.dataSource.mayHaveFolder(folder);
	}

	@Override
	public boolean has(final String filepath) {
		return this.dataSource.has(filepath);
	}

	@Override
	public String findFirst(final String... filepaths) {
		return this.dataSource.findFirst(filepaths);
	}

	@Override
	public ByteBuffer read(final String path) throws IOException {
		return this.dataSource.read(path);
	}

	@Override
	public Collection<String> getListfile() {
		return this.dataSource.getListfile();
	}

	/**
	 * Closes only the map's own archive: the game data under it belongs to whoever passed it in and stays open for
	 * the menu and the next maps (a closed CASC storage cannot be read again).
	 */
	@Override
	public void close() throws IOException {
		this.internalMpqContentsDataSource.close();
	}

	@Override
	public DataSource graphicsIndependent() {
		return this.dataSource.graphicsIndependent();
	}

	/** Only the files of the map itself, which hold more than the game's of the same name. */
	public DataSource getMapContentsDataSource() {
		return this.mapContentsDataSource;
	}

	/** The files of the custom campaign the map is a mission of; null for a map of no custom campaign. */
	public DataSource getCampaignContentsDataSource() {
		return this.campaignContentsDataSource;
	}

	public DataSource getCompoundDataSource() {
		return this.baseDataSource;
	}

	/** The files of the map that did not read and are left out of the game. */
	public LeftOutFiles getLeftOutFiles() {
		return this.leftOutFiles;
	}

	@Override
	public void leaveOut(final String filepath, final String without, final IOException failure) throws IOException {
		this.leftOutFiles.leaveOut(filepath, without, failure);
	}

	public void setDataSource(final CompoundDataSource tilesetSource) {
		tilesetSource.setLeftOut(this.leftOutFiles);
		this.dataSource = tilesetSource;
	}

	/**
	 * The bytes of the map as one stream: an archive map is its file, a map of separate files the bytes their names and
	 * contents stand for, the same on every platform. Closing the stream leaves the map open.
	 */
	public InputStream openContents() throws IOException {
		if (!(this.internalMpqContentsDataSource instanceof MpqDataSource)) {
			return new UnpackedMapBytes(this.internalMpqContentsDataSource);
		}
		final SeekableByteChannel inputChannel = getInternalMpqContentsDataSource().getInputChannel();
		inputChannel.position(0);
		return new FilterInputStream(Channels.newInputStream(inputChannel)) {
			@Override
			public void close() {
			}
		};
	}

	public long computeChecksum(final Checksum checksum) {
		try (InputStream contents = openContents()) {
			final byte[] buffer = new byte[8 * 1024];
			int result;
			checksum.reset();
			while ((result = contents.read(buffer)) != -1) {
				checksum.update(buffer, 0, result);
			}
			return checksum.getValue();
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
