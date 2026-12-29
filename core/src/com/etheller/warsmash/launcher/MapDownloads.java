package com.etheller.warsmash.launcher;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

import com.etheller.warsmash.parsers.w3x.UnpackedMapRestore;
import com.etheller.warsmash.parsers.w3x.War3Campaign;
import com.etheller.warsmash.util.AtomicFileWrite;

import net.warsmash.util.FileReplace;

/**
 * Maps and campaigns the player gets from the map sites. What comes from there is untrusted data: it is only ever read
 * as an archive, never run, is kept under a name made safe, is limited in size and has to open as a map before it is
 * installed in the Downloaded folder of the custom maps.
 */
public final class MapDownloads {
	/** The most a downloaded map or what it unpacks to may be. */
	public static final long MAX_BYTES = 128L << 20;
	/** The most a downloaded campaign, an archive or a file of no known kind may be: campaigns carry their own models and sounds. */
	public static final long MAX_CAMPAIGN_BYTES = 2L << 30;
	private static final int MAX_ARCHIVE_DEPTH = 2;
	/** The most folders and names a file may lie below the folder of a map that is kept unpacked. */
	private static final int MAX_MAP_FOLDER_DEPTH = 8;
	private static final String MAP_INFORMATION = "war3map.w3i";
	/** The fixed part of the record at the end of a zip, which a comment of up to 65535 bytes can follow. */
	private static final int ZIP_END_LENGTH = 22;
	private static final String PART = ".part";
	/** A file of an archive that is being installed, beside the archive. */
	private static final String ENTRY = ".entry";
	/** A map that is being replaced; unlike a part it may be the only copy the player has. */
	private static final String ASIDE = ".old";
	/** The User-Agent of the launcher's own requests: the app's name, nothing about the player. */
	public static final String USER_AGENT = "WC3-Android-launcher map browser (+https://github.com/nikoltu/W3AndroidEngine)";
	private static final int MAX_REDIRECTS = 5;
	private static final int CONNECT_MILLIS = 15000;
	private static final int READ_MILLIS = 30000;

	private MapDownloads() {
	}

	/** What an install made. */
	public static final class Installed {
		public final File file;
		public final boolean campaign;

		Installed(final File file, final boolean campaign) {
			this.file = file;
			this.campaign = campaign;
		}

		public String name() {
			return this.file.getName();
		}

		/** The path the custom games list knows a downloaded map by. */
		public String gamePath() {
			return "Maps\\Custom\\Downloaded\\" + this.file.getName();
		}
	}

	/** The player stopped the download. */
	public static final class Cancelled extends IOException {
		private static final long serialVersionUID = 1L;

		public Cancelled() {
			super("cancelled");
		}
	}

	/** Reports how far a download is; total is negative when the site does not say. */
	public interface Progress {
		void bytes(long done, long total);
	}

	/** Whether a file name is one the sites' maps come as: a map, a custom campaign or an archive of them. */
	public static boolean isInstallable(final String name) {
		return (name != null) && (CustomContent.mapFileName(name) != null || CustomCampaigns.isCampaignName(name)
				|| isZipName(name));
	}

	/** The most a download of this name may be: a map is small, anything else may be a campaign or an archive of them. */
	public static long limitFor(final String name) {
		return (name != null) && (CustomContent.mapFileName(name) != null) ? MAX_BYTES : MAX_CAMPAIGN_BYTES;
	}

	/** Whether a name is worth fetching before anything is known of the file: ours, or with no extension to tell. */
	public static boolean isWorthFetching(final String name) {
		if (name == null) {
			return false;
		}
		return isInstallable(name) || name.isEmpty() || name.indexOf('.') < 0;
	}

	/** Whether a name is an archive kind the launcher has no way to open (the player unpacks it and picks the files). */
	public static boolean isUnsupportedArchive(final String name) {
		if (name == null) {
			return false;
		}
		final String lower = name.toLowerCase(Locale.ROOT);
		return lower.endsWith(".rar") || lower.endsWith(".7z");
	}

	static boolean isZipName(final String name) {
		return (name != null) && name.toLowerCase(Locale.ROOT).endsWith(".zip") && name.length() > 4;
	}

	/**
	 * The file name a download goes by: the Content-Disposition's, else the last part of the address. Only the name
	 * is kept, never a folder, and characters a file system dislikes are replaced.
	 */
	public static String fileName(final String url, final String contentDisposition) {
		String name = dispositionName(contentDisposition);
		if ((name == null) || name.isEmpty()) {
			name = pathName(url);
		}
		return clean(name);
	}

	static String dispositionName(final String disposition) {
		if (disposition == null) {
			return null;
		}
		final String lower = disposition.toLowerCase(Locale.ROOT);
		int at = lower.indexOf("filename*=");
		if (at >= 0) {
			String value = disposition.substring(at + "filename*=".length());
			final int end = value.indexOf(';');
			value = (end >= 0 ? value.substring(0, end) : value).trim();
			final int quote = value.indexOf("''");
			if (quote >= 0) {
				final String charset = value.substring(0, quote);
				value = value.substring(quote + 2);
				try {
					return URLDecoder.decode(value.replace("+", "%2B"), charset.isEmpty() ? "UTF-8" : charset);
				}
				catch (final IOException | RuntimeException e) {
					// Falls through to the plain name.
				}
			}
		}
		at = lower.indexOf("filename=");
		if (at < 0) {
			return null;
		}
		String value = disposition.substring(at + "filename=".length()).trim();
		if (value.startsWith("\"")) {
			final int end = value.indexOf('"', 1);
			return end > 0 ? value.substring(1, end) : value.substring(1);
		}
		final int end = value.indexOf(';');
		return (end >= 0 ? value.substring(0, end) : value).trim();
	}

	private static String pathName(final String url) {
		if (url == null) {
			return null;
		}
		try {
			final String path = new URI(url).getPath();
			if (path == null) {
				return null;
			}
			return path.substring(path.lastIndexOf('/') + 1);
		}
		catch (final URISyntaxException e) {
			return null;
		}
	}

	/** A name with no folder in it and none of the characters Windows and Android refuse in a file name. */
	public static String clean(final String name) {
		if (name == null) {
			return "";
		}
		String result = CustomContent.safeName(name);
		while (result.startsWith(".")) {
			result = result.substring(1);
		}
		return result;
	}

	/** Whether the bytes begin as a Warcraft III map archive: the map header or the archive itself, then the archive. */
	public static boolean looksLikeMap(final File file) {
		try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
			final byte[] head = new byte[8192];
			int read = 0;
			while (read < head.length) {
				final int n = in.read(head, read, head.length - read);
				if (n < 0) {
					break;
				}
				read += n;
			}
			return looksLikeMap(head, read);
		}
		catch (final IOException e) {
			return false;
		}
	}

	static boolean looksLikeMap(final byte[] head, final int length) {
		if (length < 4) {
			return false;
		}
		final boolean wrapped = head[0] == 'H' && head[1] == 'M' && head[2] == '3' && head[3] == 'W';
		// The archive starts at a multiple of 512 bytes: at the very start, or after the map's header.
		for (int at = wrapped ? 512 : 0; at + 4 <= length; at += 512) {
			if ((head[at] == 'M') && (head[at + 1] == 'P') && (head[at + 2] == 'Q') && (head[at + 3] == 0x1A)) {
				return true;
			}
			if (!wrapped) {
				return false;
			}
		}
		return false;
	}

	/**
	 * Fetches an address into a file: https only (http for this machine's own addresses), redirects followed a few
	 * times, a limit on the size, a stop when the player cancels. The file is not kept when anything fails.
	 *
	 * @return the name the answer gives the file, or null
	 */
	public static String download(final String address, final Map<String, String> headers, final File to,
			final java.util.function.BooleanSupplier cancelled, final Progress progress) throws IOException {
		return download(address, headers, to, cancelled, progress, MAX_BYTES);
	}

	/** Like {@link #download(String, Map, File, java.util.function.BooleanSupplier, Progress)} with the limit on the size given. */
	public static String download(final String address, final Map<String, String> headers, final File to,
			final java.util.function.BooleanSupplier cancelled, final Progress progress, final long limit)
			throws IOException {
		String current = address;
		final File parent = to.getParentFile();
		if ((parent != null) && !parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
			throw new IOException("No folder " + parent);
		}
		for (int hops = 0; hops <= MAX_REDIRECTS; hops++) {
			final URL url = checked(current);
			final HttpURLConnection connection = (HttpURLConnection) url.openConnection();
			try {
				connection.setInstanceFollowRedirects(false);
				connection.setConnectTimeout(CONNECT_MILLIS);
				connection.setReadTimeout(READ_MILLIS);
				connection.setRequestProperty("User-Agent", USER_AGENT);
				if (headers != null) {
					for (final Map.Entry<String, String> header : headers.entrySet()) {
						if (header.getValue() != null) {
							connection.setRequestProperty(header.getKey(), header.getValue());
						}
					}
				}
				final int code = connection.getResponseCode();
				if ((code >= 300) && (code < 400)) {
					final String next = connection.getHeaderField("Location");
					if (next == null) {
						throw new IOException("Redirect without a place");
					}
					current = new URL(url, next).toString();
					continue;
				}
				if (code != 200) {
					throw new IOException("HTTP " + code);
				}
				final long total = connection.getContentLengthLong();
				if (total > limit) {
					throw new IOException("Too large: " + total);
				}
				if (total > 0) {
					final long free = (parent != null ? parent : to.getAbsoluteFile().getParentFile()).getUsableSpace();
					if (free < total) {
						throw new CustomContent.ImportException(CustomContent.Problem.NO_SPACE, null, total, free);
					}
				}
				final String named = fileName(current, connection.getHeaderField("Content-Disposition"));
				copy(connection.getInputStream(), to, total, cancelled, progress, limit);
				return named.isEmpty() ? null : named;
			}
			finally {
				connection.disconnect();
			}
		}
		throw new IOException("Too many redirects");
	}

	private static void copy(final InputStream source, final File to, final long total,
			final java.util.function.BooleanSupplier cancelled, final Progress progress, final long limit)
			throws IOException {
		boolean done = false;
		try (InputStream in = source; OutputStream out = new FileOutputStream(to)) {
			final byte[] buffer = new byte[32768];
			long count = 0;
			long reported = 0;
			int n;
			while ((n = in.read(buffer)) >= 0) {
				if ((cancelled != null) && cancelled.getAsBoolean()) {
					throw new Cancelled();
				}
				count += n;
				if (count > limit) {
					throw new IOException("Too large");
				}
				out.write(buffer, 0, n);
				if ((progress != null) && ((count - reported) >= 65536)) {
					reported = count;
					progress.bytes(count, total);
				}
			}
			if (progress != null) {
				progress.bytes(count, total >= 0 ? total : count);
			}
			done = true;
		}
		finally {
			if (!done) {
				to.delete();
			}
		}
	}

	static URL checked(final String address) throws IOException {
		final URL url = new URL(address);
		final String protocol = url.getProtocol().toLowerCase(Locale.ROOT);
		final String host = url.getHost().toLowerCase(Locale.ROOT);
		final boolean own = host.equals("localhost") || host.equals("127.0.0.1") || host.equals("[::1]");
		if (!(protocol.equals("https") || (protocol.equals("http") && own)) || host.isEmpty()) {
			throw new IOException("Not a web address the launcher fetches: " + protocol);
		}
		return url;
	}

	/**
	 * Installs a downloaded file: a map goes to the Downloaded folder of the custom maps, a custom campaign to the
	 * Campaigns folder, and an archive gives the maps and campaigns in it by their names only (no folder of the archive
	 * is ever made, but the one of a map kept unpacked as a folder). Each has to open as what it claims to be.
	 *
	 * @param name the name the file was downloaded under
	 */
	public static List<Installed> install(final File root, final File downloaded, final String name)
			throws CustomContent.ImportException, IOException {
		return install(root, downloaded, name, MAX_CAMPAIGN_BYTES);
	}

	/** @param limit the most an archive may unpack to */
	static List<Installed> install(final File root, final File downloaded, final String name, final long limit)
			throws CustomContent.ImportException, IOException {
		final List<Installed> made = new ArrayList<>();
		final String typed = typedName(downloaded, name);
		if (isZipName(typed)) {
			made.addAll(installArchive(root, downloaded, limit));
			if (made.isEmpty()) {
				throw new CustomContent.ImportException(CustomContent.Problem.NOT_A_MAP_NAME, null);
			}
			return made;
		}
		made.add(installOne(root, downloaded, typed));
		return made;
	}

	/**
	 * The name a file is installed under: its own when that tells what it is, else (a site's download address often
	 * carries no extension) one made from what the bytes are: an archive, a campaign or a map.
	 */
	static String typedName(final File file, final String name) {
		if (isInstallable(name)) {
			return name;
		}
		final String base = (name == null) || name.isEmpty() ? "download" : name;
		if (base.indexOf('.') >= 0) {
			return name;
		}
		try (InputStream in = new FileInputStream(file)) {
			final byte[] head = new byte[4];
			if ((in.read(head) == 4) && (head[0] == 'P') && (head[1] == 'K') && (head[2] == 3) && (head[3] == 4)) {
				return base + ".zip";
			}
		}
		catch (final IOException e) {
			return name;
		}
		if (!looksLikeMap(file)) {
			return name;
		}
		try {
			CustomCampaigns.check(file);
			return base + War3Campaign.EXTENSION;
		}
		catch (final CustomContent.ImportException e) {
			return base + ".w3x";
		}
	}

	private static Installed installOne(final File root, final File file, final String name)
			throws CustomContent.ImportException, IOException {
		final long size = file.length();
		if (size > limitFor(name)) {
			throw new CustomContent.ImportException(CustomContent.Problem.IO, null);
		}
		if (CustomCampaigns.isCampaignName(name)) {
			try (InputStream in = new FileInputStream(file)) {
				return new Installed(CustomCampaigns.importCampaign(root, name, in, size), true);
			}
		}
		if (CustomContent.mapFileName(name) == null) {
			throw new CustomContent.ImportException(CustomContent.Problem.NOT_A_MAP_NAME, null);
		}
		if (!looksLikeMap(file)) {
			throw new CustomContent.ImportException(CustomContent.Problem.UNREADABLE, null);
		}
		try (InputStream in = new FileInputStream(file)) {
			return new Installed(CustomContent.importMap(root, CustomContent.DOWNLOAD_FOLDER, name, in, size), false);
		}
	}

	/** Moves the map that is to be replaced out of the way; null when there is none. */
	static File setAside(final File target) throws IOException {
		if (!target.exists()) {
			return null;
		}
		final File aside = AtomicFileWrite.temporary(target, ASIDE);
		// With the map's own date it would count at once as what a stopped process left.
		target.setLastModified(System.currentTimeMillis());
		FileReplace.replace(target, aside);
		return aside;
	}

	/** Puts back what a stopped process set aside of this map and never replaced. */
	static void restoreAside(final File target) throws IOException {
		for (final File left : AtomicFileWrite.leftovers(target.getAbsoluteFile().getParentFile(),
				Collections.singleton(target.getName()), ASIDE)) {
			dropOrRestore(left, target);
		}
	}

	/** Deletes the map that was replaced, or puts it back when nothing took its place. */
	static void dropOrRestore(final File aside, final File target) throws IOException {
		if (aside == null) {
			return;
		}
		if (target.exists()) {
			DataPackage.deleteTree(aside);
		}
		else {
			FileReplace.replace(aside, target);
		}
	}

	/** A map an archive holds as a folder of its files, while it is written. */
	private static final class MapFolder {
		/** The folder's path in the archive, with a slash at the end. */
		final String path;
		final String name;
		final File staging;
		CustomContent.ImportException refused;

		MapFolder(final File root, final String path, final String name) {
			this.path = path;
			this.name = name;
			this.staging = AtomicFileWrite.temporary(new File(new File(root, CustomContent.DOWNLOAD_FOLDER), name), PART);
		}
	}

	/** A map or campaign file of an archive, unpacked under a name of no meaning. */
	private static final class UnpackedFile {
		final File file;
		final String name;

		UnpackedFile(final File file, final String name) {
			this.file = file;
			this.name = name;
		}
	}

	/** What is taken out of an archive and the archives in it before any of it is installed. */
	private static final class Unpacked {
		final List<UnpackedFile> files = new ArrayList<>();
		final List<MapFolder> folders = new ArrayList<>();
		/** The bytes unpacked so far, with those of the archives inside. */
		long bytes;
		/** Why an archive inside was left out. */
		CustomContent.ImportException refused;

		void delete() {
			for (final UnpackedFile file : this.files) {
				file.file.delete();
			}
			for (final MapFolder folder : this.folders) {
				DataPackage.deleteTree(folder.staging);
			}
		}
	}

	/** An archive's own directory, which tells what is in it before anything is unpacked. */
	private static final class Directory {
		/** Archives made by older programs have their names in the writing of the country they come from. */
		Charset names = StandardCharsets.UTF_8;
		final List<MapFolder> folders = new ArrayList<>();
		/** Bytes of what is taken out of the archive, as the archive states them, and of the largest file of it. */
		long bytes;
		long largest;
	}

	/**
	 * Reads the directory of an archive, with the folders named like a map that hold the map information directly. A
	 * folder inside another one is a part of that map. One that cannot be read tells nothing; the files are then taken
	 * as they come.
	 */
	private static Directory directory(final File root, final File zip, final int depth) {
		for (final Charset names : new Charset[] { StandardCharsets.UTF_8, StandardCharsets.ISO_8859_1 }) {
			try (ZipFile archive = new ZipFile(zip, names)) {
				return directory(root, archive, depth, names);
			}
			catch (final IOException | RuntimeException e) {
				LauncherLog.w("The directory of the archive cannot be read as " + names + ": " + zip, e);
			}
		}
		return new Directory();
	}

	private static Directory directory(final File root, final ZipFile archive, final int depth, final Charset names) {
		final Directory directory = new Directory();
		directory.names = names;
		final List<ZipEntry> files = new ArrayList<>();
		final List<MapFolder> found = new ArrayList<>();
		for (final Enumeration<? extends ZipEntry> entries = archive.entries(); entries.hasMoreElements();) {
			final ZipEntry entry = entries.nextElement();
			final String path = entry.getName().replace('\\', '/');
			if (path.endsWith("/")) {
				continue;
			}
			files.add(entry);
			final int file = path.lastIndexOf('/');
			if ((file > 0) && MAP_INFORMATION.equalsIgnoreCase(path.substring(file + 1))) {
				final String name = CustomContent.mapFileName(clean(path.substring(0, file)));
				if (name != null) {
					found.add(new MapFolder(root, path.substring(0, file + 1), name));
				}
			}
		}
		found.sort(Comparator.comparingInt(folder -> folder.path.length()));
		for (final MapFolder folder : found) {
			if (folderOf(directory.folders, folder.path) == null) {
				directory.folders.add(folder);
			}
		}
		for (final ZipEntry entry : files) {
			final String path = entry.getName().replace('\\', '/');
			if ((folderOf(directory.folders, path) != null) || isTaken(clean(path), depth)) {
				directory.bytes += Math.max(0, entry.getSize());
				directory.largest = Math.max(directory.largest, entry.getSize());
			}
		}
		return directory;
	}

	private static boolean isTaken(final String name, final int depth) {
		return (isZipName(name) && (depth < MAX_ARCHIVE_DEPTH)) || (CustomContent.mapFileName(name) != null)
				|| CustomCampaigns.isCampaignName(name);
	}

	/** Whether the archive has its end, which one that was cut off has not, whatever can still be read of it. */
	private static boolean hasEnd(final File zip) throws IOException {
		try (RandomAccessFile file = new RandomAccessFile(zip, "r")) {
			final byte[] end = new byte[(int) Math.min(file.length(), ZIP_END_LENGTH + 0xFFFF)];
			file.seek(file.length() - end.length);
			file.readFully(end);
			for (int i = end.length - ZIP_END_LENGTH; i >= 0; i--) {
				if ((end[i] == 'P') && (end[i + 1] == 'K') && (end[i + 2] == 5) && (end[i + 3] == 6)) {
					return true;
				}
			}
		}
		return false;
	}

	private static MapFolder folderOf(final List<MapFolder> folders, final String path) {
		for (final MapFolder folder : folders) {
			if (path.startsWith(folder.path)) {
				return folder;
			}
		}
		return null;
	}

	/** Where a file of a map kept as a folder goes, or null for a path that is not one below that folder. */
	private static File fileInFolder(final File folder, final String path) {
		final String[] parts = path.split("/", -1);
		if (parts.length > MAX_MAP_FOLDER_DEPTH) {
			return null;
		}
		File file = folder;
		for (final String part : parts) {
			final String name = clean(part);
			if (part.equals(".") || part.equals("..") || name.isEmpty()) {
				return null;
			}
			file = new File(file, name);
		}
		return file;
	}

	/** Checks the whole folder as a map and puts it in place of the map of the same name. */
	private static Installed place(final File root, final MapFolder folder, final String name)
			throws CustomContent.ImportException, IOException {
		if (folder.refused != null) {
			throw folder.refused;
		}
		CustomContent.check(folder.staging);
		final File target = new File(new File(root, CustomContent.DOWNLOAD_FOLDER), name);
		final File before = setAside(target);
		try {
			FileReplace.replace(folder.staging, target);
		}
		finally {
			dropOrRestore(before, target);
		}
		return new Installed(target, false);
	}

	private static void unpack(final InputStream in, final File to, final Unpacked unpacked, final long limit)
			throws IOException {
		try (OutputStream out = new FileOutputStream(to)) {
			final byte[] buffer = new byte[32768];
			int n;
			while ((n = in.read(buffer)) >= 0) {
				unpacked.bytes += n;
				if (unpacked.bytes > limit) {
					throw new IOException("Archive unpacks too large");
				}
				out.write(buffer, 0, n);
			}
		}
	}

	/** Takes everything out of the archive first, so that one with a damaged part changes nothing. */
	private static List<Installed> installArchive(final File root, final File zip, final long limit)
			throws CustomContent.ImportException, IOException {
		AtomicFileWrite.sweep(zip, ENTRY);
		final Unpacked unpacked = new Unpacked();
		try {
			if (!hasEnd(zip)) {
				throw new CustomContent.ImportException(CustomContent.Problem.UNREADABLE, null);
			}
			unzip(root, zip, zip, 0, unpacked, limit);
			return install(root, unpacked);
		}
		catch (final CustomContent.ImportException e) {
			throw e;
		}
		catch (final IOException | RuntimeException e) {
			long free = zip.getAbsoluteFile().getParentFile().getUsableSpace();
			if (root.isDirectory()) {
				free = Math.min(free, root.getUsableSpace());
			}
			if (free < CustomContent.MIN_FREE_UNKNOWN) {
				throw new CustomContent.ImportException(CustomContent.Problem.NO_SPACE, e, 0, free);
			}
			throw e;
		}
		finally {
			unpacked.delete();
		}
	}

	private static List<Installed> install(final File root, final Unpacked unpacked)
			throws CustomContent.ImportException, IOException {
		final List<Installed> made = new ArrayList<>();
		// Folders of an archive can hold different files of one name, and the later must not replace the earlier.
		final Map<String, File> names = new HashMap<>();
		CustomContent.ImportException last = unpacked.refused;
		for (final UnpackedFile file : unpacked.files) {
			try {
				final File same = names.get(file.name.toLowerCase(Locale.ROOT));
				if ((same == null) || !isSame(same, file.file)) {
					final String name = freeName(names, file.name);
					final Installed installed = installOne(root, file.file, name);
					names.put(name.toLowerCase(Locale.ROOT), installed.file);
					made.add(installed);
				}
			}
			catch (final CustomContent.ImportException e) {
				last = e;
			}
			file.file.delete();
		}
		for (final MapFolder folder : unpacked.folders) {
			try {
				final String name = freeName(names, folder.name);
				final Installed installed = place(root, folder, name);
				names.put(name.toLowerCase(Locale.ROOT), installed.file);
				made.add(installed);
			}
			catch (final CustomContent.ImportException e) {
				last = e;
			}
		}
		if (made.isEmpty() && (last != null)) {
			throw last;
		}
		return made;
	}

	/** The name, or "name (2)" and so on when the archive had one of that name before. */
	private static String freeName(final Map<String, File> names, final String name) {
		final int dot = name.lastIndexOf('.');
		String free = name;
		for (int i = 2; names.containsKey(free.toLowerCase(Locale.ROOT)); i++) {
			free = name.substring(0, dot) + " (" + i + ")" + name.substring(dot);
		}
		return free;
	}

	private static boolean isSame(final File a, final File b) throws IOException {
		if (!a.isFile() || (a.length() != b.length())) {
			return false;
		}
		try (InputStream first = new BufferedInputStream(new FileInputStream(a));
				InputStream second = new BufferedInputStream(new FileInputStream(b))) {
			int read;
			do {
				read = first.read();
				if (read != second.read()) {
					return false;
				}
			}
			while (read != -1);
		}
		return true;
	}

	/** @param outer the archive that was downloaded, beside which the files of those inside it are unpacked too */
	private static void unzip(final File root, final File zip, final File outer, final int depth,
			final Unpacked unpacked, final long limit) throws CustomContent.ImportException, IOException {
		final Directory directory = directory(root, zip, depth);
		if ((unpacked.bytes + directory.bytes) > limit) {
			throw new IOException("Archive unpacks too large");
		}
		// The files are copied into their places one by one while the unpacked ones wait.
		final long needed = directory.bytes + directory.largest;
		final long free = outer.getAbsoluteFile().getParentFile().getUsableSpace();
		if (free < needed) {
			throw new CustomContent.ImportException(CustomContent.Problem.NO_SPACE, null, needed, free);
		}
		final List<MapFolder> folders = directory.folders;
		if (!folders.isEmpty()) {
			prepare(root, folders);
			unpacked.folders.addAll(folders);
		}
		try (ZipInputStream in = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)),
				directory.names)) {
			ZipEntry entry;
			while ((entry = in.getNextEntry()) != null) {
				final String path = entry.getName().replace('\\', '/');
				if (path.endsWith("/")) {
					continue;
				}
				final MapFolder folder = folderOf(folders, path);
				if (folder != null) {
					final File file = fileInFolder(folder.staging, path.substring(folder.path.length()));
					if (file == null) {
						folder.refused = new CustomContent.ImportException(CustomContent.Problem.UNREADABLE, null);
					}
					else if (folder.refused == null) {
						Files.createDirectories(file.getParentFile().toPath());
						unpack(in, file, unpacked, limit);
					}
					continue;
				}
				// Only the entry's own name is used; no path of the archive reaches the file system.
				final String name = clean(entry.getName());
				if (!isTaken(name, depth)) {
					continue;
				}
				final File scratch = AtomicFileWrite.temporary(outer, ENTRY);
				if (isZipName(name)) {
					try {
						unpack(in, scratch, unpacked, limit);
						if (hasEnd(scratch)) {
							unzip(root, scratch, outer, depth + 1, unpacked, limit);
						}
						else {
							unpacked.refused = new CustomContent.ImportException(CustomContent.Problem.UNREADABLE, null);
						}
					}
					finally {
						scratch.delete();
					}
				}
				else {
					unpacked.files.add(new UnpackedFile(scratch, name));
					unpack(in, scratch, unpacked, limit);
				}
			}
		}
	}

	/**
	 * Makes the folder the maps go to and clears it of what stopped processes left of these maps. A map that was set
	 * aside and never replaced goes back to its place.
	 */
	private static void prepare(final File root, final List<MapFolder> folders)
			throws CustomContent.ImportException, IOException {
		final File into = new File(root, CustomContent.DOWNLOAD_FOLDER);
		if (!CustomContent.ensureStructure(root) || !(into.isDirectory() || into.mkdirs() || into.isDirectory())) {
			throw new CustomContent.ImportException(CustomContent.Problem.NO_FOLDER, null);
		}
		final List<String> names = new ArrayList<>();
		for (final MapFolder folder : folders) {
			names.add(folder.name);
		}
		for (final File left : AtomicFileWrite.leftovers(into, names, PART)) {
			DataPackage.deleteTree(left);
		}
		for (final MapFolder folder : folders) {
			restoreAside(new File(into, folder.name));
		}
	}

	/**
	 * Clears a folder of maps of the folders stopped processes left of any map, not only of one that is fetched again.
	 * A map that was set aside and never replaced goes back to its place. For the start of the launcher.
	 */
	static void sweepLeftovers(final File folder) {
		try {
			for (final String suffix : new String[] { PART, UnpackedMapRestore.STAGING }) {
				for (final File left : AtomicFileWrite.leftovers(folder, suffix)) {
					DataPackage.deleteTree(left);
				}
			}
			for (final File left : AtomicFileWrite.leftovers(folder, ASIDE)) {
				final String name = AtomicFileWrite.nameBefore(left.getName(), ASIDE);
				// a long name was cut short, and with it the ending that makes the file a map
				if (CustomContent.mapFileName(name) != null) {
					dropOrRestore(left, new File(folder, name));
				}
			}
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to clear " + folder, e);
		}
	}

	/** Removes a temporary file that has served its turn. */
	public static void discard(final File file) {
		try {
			Files.deleteIfExists(file.toPath());
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to delete " + file, e);
		}
	}
}
