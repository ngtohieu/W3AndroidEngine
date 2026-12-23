package com.etheller.warsmash.parsers.w3x;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import com.etheller.warsmash.datasources.BorrowedDataSource;
import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.GameLanguage;
import com.etheller.warsmash.datasources.MpqDataSource;
import com.etheller.warsmash.parsers.w3x.w3f.War3CampaignW3f;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.units.custom.WTSFile;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.FileReadChannel;
import com.etheller.warsmash.util.StreamBytes;

import mpq.MPQArchive;
import mpq.MPQException;

/**
 * A custom campaign (.w3n): an archive holding the campaign's information, its object data and imported files, and
 * the maps of its missions. While a campaign is played its files lie between the game data and the map, so that every
 * mission sees the campaign's object data and imports, and the levels its scripts change to are found in it.
 */
public final class War3Campaign implements Closeable {
	public static final String INFO_FILE = "war3campaign.w3f";
	public static final String STRINGS_FILE = "war3campaign.wts";
	public static final String EXTENSION = ".w3n";

	private static War3Campaign active;

	private final File file;
	private final MpqDataSource archive;
	private final DataSource contents;
	private final War3CampaignW3f info;
	private final WTS strings;
	/** What the file was when it was opened. */
	private final long modified;
	private final long length;

	private War3Campaign(final File file, final MpqDataSource archive) throws IOException {
		this.file = file;
		this.modified = file.lastModified();
		this.length = file.length();
		this.archive = archive;
		this.contents = War3Map.localized(archive, GameLanguage.inGame());
		final byte[] infoBytes;
		try (InputStream in = this.contents.getResourceAsStream(INFO_FILE)) {
			if (in == null) {
				throw new IOException("No campaign information in " + file.getName());
			}
			infoBytes = StreamBytes.readAll(in);
		}
		this.info = new War3CampaignW3f(infoBytes);
		if (this.info.getProblem() != null) {
			DataErrors.report(DataErrors.BAD_ENTRY, file.getName() + ": " + INFO_FILE,
					file.getName() + ": " + this.info.getProblem());
		}
		this.strings = WTSFile.read(this.contents, STRINGS_FILE);
	}

	/** Opens a campaign file; the archive is read from the file as it is needed, none of it kept in the heap. */
	public static War3Campaign open(final File file) throws IOException {
		final FileReadChannel channel = new FileReadChannel(file);
		MpqDataSource archive = null;
		try {
			archive = new MpqDataSource(new MPQArchive(channel), channel);
			return new War3Campaign(file, archive);
		}
		catch (final IOException | MPQException | RuntimeException e) {
			if (archive != null) {
				archive.close();
			}
			else {
				channel.close();
			}
			throw e instanceof IOException ? (IOException) e : new IOException(e);
		}
	}

	/** Whether a file is named like a campaign. */
	public static boolean isCampaignFile(final String name) {
		return (name != null) && name.toLowerCase(Locale.ROOT).endsWith(EXTENSION);
	}

	/**
	 * What the profile keeps a campaign's progress and the saves its missions under: the file's name, which stays the
	 * same wherever the file is kept.
	 */
	public static String keyOf(final File file) {
		return file.getName().toLowerCase(Locale.ROOT);
	}

	public File getFile() {
		return this.file;
	}

	public String getKey() {
		return keyOf(this.file);
	}

	public War3CampaignW3f getInfo() {
		return this.info;
	}

	/** The campaign's files, its maps among them. */
	public DataSource getContents() {
		return this.contents;
	}

	/** The files of the game with the campaign's over them, as a mission of the campaign sees them. */
	public DataSource over(final DataSource game) {
		return new CompoundDataSource(Arrays.asList(game, this.contents));
	}

	/** A text of the campaign's information, its string key resolved. */
	public String text(final String value) {
		return WTS.resolve(this.strings, value);
	}

	public String getName() {
		return text(this.info.getName());
	}

	public boolean hasMap(final String path) {
		return (path != null) && this.contents.has(path);
	}

	/** The mission button that starts a map, by its place in the list; -1 when no button starts it. */
	public int buttonOf(final String mapPath) {
		if (mapPath == null) {
			return -1;
		}
		final String wanted = fileName(mapPath);
		final List<War3CampaignW3f.Button> buttons = this.info.getButtons();
		for (int i = 0; i < buttons.size(); i++) {
			if (fileName(buttons.get(i).getMapPath()).equals(wanted)) {
				return i;
			}
		}
		return -1;
	}

	private static String fileName(final String path) {
		final String normal = path.replace('/', '\\').toLowerCase(Locale.ROOT);
		return normal.substring(normal.lastIndexOf('\\') + 1);
	}

	@Override
	public void close() throws IOException {
		this.archive.close();
	}

	/**
	 * Makes a campaign the one whose files the maps opened from now on see; the campaign played before is closed. The
	 * same file stays open when it is played on, unless another version of it has taken its place.
	 */
	public static synchronized War3Campaign play(final File file) throws IOException {
		if ((active != null) && active.file.getAbsoluteFile().equals(file.getAbsoluteFile())
				&& (active.modified == file.lastModified()) && (active.length == file.length())) {
			return active;
		}
		final War3Campaign opened = open(file);
		stopPlaying();
		active = opened;
		return opened;
	}

	/** No campaign's files are seen any more: a game of no custom campaign follows. */
	public static synchronized void stopPlaying() {
		if (active != null) {
			try {
				active.close();
			}
			catch (final IOException e) {
				// Nothing was written to it.
			}
			active = null;
		}
	}

	/** The campaign being played, or null. */
	public static synchronized War3Campaign playing() {
		return active;
	}

	/**
	 * The files of the campaign being played as a source that maps put between the game data and themselves; null
	 * without a campaign. Closing it leaves the campaign open.
	 */
	public static synchronized DataSource playingContents() {
		return active == null ? null : new BorrowedDataSource(active.contents);
	}
}
