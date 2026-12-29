package com.etheller.warsmash.datasources;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.ManyFiles;

public class FolderDataSource implements DataSource {

	private final Path folderPath;
	private volatile FolderIndex index;
	/**
	 * Finds the path as stored on disk by the lower case relative path. Lookups are frequent
	 * and mostly miss, so they must not touch the disk, and game data paths do not
	 * match the case of the files on case sensitive file systems.
	 */
	private volatile StoredPaths paths;

	public FolderDataSource(final Path folderPath) {
		this.folderPath = folderPath;
		useCurrentIndex();
	}

	private void useCurrentIndex() {
		FolderIndex index;
		synchronized (INDEXES) {
			index = INDEXES.get(this.folderPath);
			if ((index == null) || !index.isCurrent()) {
				index = new FolderIndex(this.folderPath);
				INDEXES.put(this.folderPath, index);
			}
		}
		this.index = index;
		this.paths = index.paths;
	}

	/**
	 * The data sources are made again for every game, and listing a data folder of tens of thousands of files took
	 * seconds on phones (half a minute over the shared storage). An index is reused while no folder in it has changed
	 * (adding or removing a file changes its folder's modification time), and a large one is kept in a file by
	 * {@link FolderIndexStore} for the next start of the app. Folders that cannot be read are left out instead of
	 * failing the whole source; an index made of such a folder is not kept.
	 */
	private static final Map<Path, FolderIndex> INDEXES = new HashMap<>();

	/** Walks made, for the tests. */
	static final java.util.concurrent.atomic.AtomicInteger WALKS = new java.util.concurrent.atomic.AtomicInteger();

	/** Forgets the index of a folder, in memory and in its file: the folder was changed by something that knows not what. */
	public static void dropIndex(final File folder) {
		synchronized (INDEXES) {
			INDEXES.remove(folder.toPath());
		}
		FolderIndexStore.remove(folder);
	}

	/**
	 * Makes the index of a folder anew after an import changed it, so that the first game after the import does not
	 * walk it. Only where indexes are kept in files; elsewhere the index is made when a game asks for it. A folder
	 * that changed a moment ago is waited for until it can be kept, as the file system's times need.
	 */
	public static void reindex(final File folder) {
		dropIndex(folder);
		if (!FolderIndexStore.isUsed()) {
			return;
		}
		final Path path = folder.toPath();
		try {
			FolderIndex index = new FolderIndex(path);
			if (!index.settled) {
				final long wait = Math.min(FolderSignature.settleMillis, index.millisToSettle(System.currentTimeMillis()));
				Thread.sleep(Math.max(0, wait) + 50);
				index = new FolderIndex(path);
			}
			synchronized (INDEXES) {
				INDEXES.put(path, index);
			}
		}
		catch (final InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		catch (final RuntimeException e) {
			// The import is done; the index is made when a game asks for it.
			Log.warn("The folder index cannot be made after an import: " + e);
		}
	}

	/** Forgets the indexes held in memory, as a new start of the app does; for the tests. */
	static void forgetIndexes() {
		synchronized (INDEXES) {
			INDEXES.clear();
		}
	}

	/** How many folders are listed together; what they hold is kept in memory meanwhile. */
	private static final int FOLDERS_AT_ONCE = 64;

	private static final class FolderIndex {
		// In the order of the walk, so that names that differ in case alone are resolved as they were the first time.
		private final StoredPaths paths;
		/** The folders that hold a file, made when first asked for. */
		private volatile Set<String> folders;
		private final FolderSignature signature = new FolderSignature();
		private final File folder;
		/**
		 * False when a folder changed so shortly before the listing that a file added right after it would leave the
		 * modification time as it was (file systems stamp folders coarsely, FAT in two seconds).
		 */
		private boolean settled = true;
		private volatile boolean complete = true;

		private FolderIndex(final Path folderPath) {
			this.folder = folderPath.toFile();
			final FolderIndexStore.Kept kept = FolderIndexStore.load(this.folder);
			if (kept != null) {
				this.signature.copyFrom(kept.signature);
				this.paths = new StoredPaths(kept.files);
				return;
			}
			final List<String> files = new ArrayList<>();
			walk(folderPath, files);
			this.paths = new StoredPaths(files);
			if (this.settled && this.complete) {
				FolderIndexStore.save(this.folder, this.signature, files);
			}
			else {
				FolderIndexStore.remove(this.folder);
			}
		}

		private Set<String> folders() {
			Set<String> made = this.folders;
			if (made == null) {
				made = DataSource.foldersOf(this.paths.list());
				this.folders = made;
			}
			return made;
		}

		private void walk(final Path folderPath, final List<String> files) {
			WALKS.incrementAndGet();
			final long listedAt = System.currentTimeMillis();
			final BasicFileAttributes attributes = attributesOf(folderPath);
			if ((attributes != null) && attributes.isDirectory()) {
				final Map<Path, Listing> listings = new HashMap<>();
				List<Path> level = Collections.singletonList(folderPath);
				while (!level.isEmpty()) {
					final List<Path> below = new ArrayList<>();
					for (int from = 0; from < level.size(); from += FOLDERS_AT_ONCE) {
						list(folderPath, level.subList(from, Math.min(level.size(), from + FOLDERS_AT_ONCE)), listings, below);
					}
					level = below;
				}
				add(folderPath, listings, files);
			}
			this.settled = this.signature.settled(listedAt);
		}

		/** What a folder holds, in the order it lists it. */
		private final class Listing {
			// Read before the folder is listed, so that a change during the walk shows at the next check, and as the
			// signature reads it (File and the attributes round a time of less than a millisecond differently).
			private final long modified;
			private List<Path> children = new ArrayList<>();
			/** The path of a file below the root, or the Path of a folder. */
			private final List<Object> found = new ArrayList<>();

			private Listing(final Path dir) {
				this.modified = dir.toFile().lastModified();
				try (DirectoryStream<Path> listed = Files.newDirectoryStream(dir)) {
					for (final Path child : listed) {
						this.children.add(child);
					}
				}
				catch (final IOException | DirectoryIteratorException e) {
					Log.error("Data folder listed only in part, it cannot be read: " + e);
					FolderIndex.this.complete = false;
				}
			}
		}

		/**
		 * Lists folders and looks at what is in them, several at once: one by one, a data folder of thousands of folders
		 * or a folder of thousands of maps took a minute on a slow disk.
		 */
		private void list(final Path root, final List<Path> dirs, final Map<Path, Listing> listings,
				final List<Path> below) {
			final List<Listing> listed = ManyFiles.look(dirs, dir -> new Listing(dir));
			final List<Path> children = new ArrayList<>();
			for (final Listing listing : listed) {
				children.addAll(listing.children);
			}
			final List<BasicFileAttributes> attributes = ManyFiles.look(children, this::attributesOf);
			int looked = 0;
			for (int i = 0; i < listed.size(); i++) {
				final Listing listing = listed.get(i);
				for (final Path child : listing.children) {
					final BasicFileAttributes attrs = attributes.get(looked++);
					if (attrs == null) {
						continue;
					}
					if (attrs.isDirectory()) {
						listing.found.add(child);
						below.add(child);
					}
					else if (attrs.isRegularFile()) {
						listing.found.add(root.relativize(child).toString());
					}
				}
				listing.children = null;
				listings.put(dirs.get(i), listing);
			}
		}

		/** Takes the files of a folder and those in it, each where the folder lists it. */
		private void add(final Path dir, final Map<Path, Listing> listings, final List<String> files) {
			final Listing listing = listings.remove(dir);
			final String relative = FolderSignature.relative(this.folder, dir.toFile());
			if (relative == null) {
				this.complete = false;
			}
			else {
				this.signature.dirs.put(relative, listing.modified);
			}
			for (final Object found : listing.found) {
				if (found instanceof Path) {
					add((Path) found, listings, files);
					continue;
				}
				final String relativePath = (String) found;
				files.add(relativePath);
				final String slashed = relativePath.replace(File.separatorChar, '/');
				if (FolderSignature.isOpenedFile(slashed)) {
					final File file = new File(this.folder, relativePath);
					// A file that cannot be opened would make the index look changed at every check.
					if (FolderSignature.isReadable(file)) {
						this.signature.keys.put(slashed, new long[] { file.length(), file.lastModified() });
					}
				}
			}
		}

		/** Null for a file that cannot be looked at, which is left out. */
		private BasicFileAttributes attributesOf(final Path file) {
			try {
				return Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
			}
			catch (final IOException e) {
				Log.error("Data folder entry left out, it cannot be read: " + e);
				this.complete = false;
				return null;
			}
		}

		private boolean isCurrent() {
			if (!this.signature.matches(this.folder)) {
				return false;
			}
			// A large folder that had just changed when it was walked is not walked at every call until it has settled
			// (seconds over the shared storage of a phone): its index is used meanwhile and made once more then. A
			// small one is walked at once, so that a file added right after the listing is never missed.
			return this.settled || (this.paths.list().size() >= FolderIndexStore.MIN_FILES
					&& (System.currentTimeMillis() - this.signature.newest() < FolderSignature.settleMillis));
		}

		private long millisToSettle(final long now) {
			return FolderSignature.settleMillis - (now - this.signature.newest());
		}
	}

	@Override
	public InputStream getResourceAsStream(String filepath) throws IOException {
		final String storedPath = findStoredPath(filepath);
		if (storedPath == null) {
			return null;
		}
		return new IndependentStream.FromFile(this.folderPath.resolve(storedPath).toFile());
	}

	@Override
	public IndependentStream.Opener opener(final String filepath) {
		final String storedPath = findStoredPath(filepath);
		if (storedPath == null) {
			return null;
		}
		final File file = this.folderPath.resolve(storedPath).toFile();
		return () -> new IndependentStream.FromFile(file);
	}

	@Override
	public String originOf(final String filepath) {
		final File file = fileOnDisk(filepath);
		return file == null ? null : Long.toHexString(file.length()) + "-" + Long.toHexString(file.lastModified());
	}

	@Override
	public File fileOnDisk(final String filepath) {
		final String storedPath = findStoredPath(filepath);
		return storedPath == null ? null : this.folderPath.resolve(storedPath).toFile();
	}

	@Override
	public File getFile(String filepath) throws IOException {
		final String storedPath = findStoredPath(filepath);
		if (storedPath == null) {
			return null;
		}
		return new File(this.folderPath.toString() + File.separatorChar + storedPath);
	}

	@Override
	public File getDirectory(String filepath) throws IOException {
		filepath = fixFilepath(filepath);
		// Paths come from map and data content: ".." or an absolute path must not leave the data folder.
		if (!this.folderPath.resolve(filepath).normalize().startsWith(this.folderPath.normalize())) {
			return null;
		}
		File file = new File(this.folderPath.toString() + File.separatorChar + filepath);
		if(!file.exists() || !file.isDirectory()) {
			return null;
		}
		return file;
	}

	@Override
	public ByteBuffer read(String path) throws IOException {
		final String storedPath = findStoredPath(path);
		if (storedPath == null) {
			return null;
		}
		// Reads through a channel (Files.readAllBytes, Files.newInputStream) keep a direct buffer as big as the largest
		// read on every thread that made one; Android counts those on the Java heap.
		final File file = new File(this.folderPath.toString(), storedPath);
		try (DataInputStream stream = new DataInputStream(new FileInputStream(file))) {
			final byte[] bytes = new byte[(int) file.length()];
			stream.readFully(bytes);
			return ByteBuffer.wrap(bytes);
		}
	}

	@Override
	public boolean mayHaveFolder(final String folder) {
		return this.index.folders().contains(CascDataSource.normalizePath(folder));
	}

	@Override
	public boolean has(final String filepath) {
		return findStoredPath(filepath) != null;
	}

	private String findStoredPath(final String filepath) {
		final StoredPaths paths = this.paths;
		final int hash = asciiKeyHash(filepath);
		if ((hash != NOT_ASCII) && !paths.hasHash(hash)) {
			return null;
		}
		final Set<String> twins = paths.caseTwins;
		final String local = fixFilepath(filepath);
		if ((twins != null) && twins.contains(local)) {
			return local;
		}
		return paths.find(local, hash != NOT_ASCII ? hash : local.toLowerCase(Locale.US).hashCode());
	}

	private static final int NOT_ASCII = 0;

	/**
	 * The hash code of the path in lower case with the separators of the disk, without making that path, or NOT_ASCII
	 * for one that is not plain ASCII (or happens to hash to it), which is looked up the long way.
	 */
	private static int asciiKeyHash(final String filepath) {
		final KeyHash last = lastKeyHash;
		if ((last != null) && (last.path == filepath)) {
			return last.hash;
		}
		final int hash = computeAsciiKeyHash(filepath);
		lastKeyHash = new KeyHash(filepath, hash);
		return hash;
	}

	/**
	 * The hash worked out last, on any thread: the game data asks each of its folders for the same path in turn. It
	 * does not change, so another thread's one does no harm; it is used only for the very same path.
	 */
	private static KeyHash lastKeyHash;

	private static final class KeyHash {
		final String path;
		final int hash;

		KeyHash(final String path, final int hash) {
			this.path = path;
			this.hash = hash;
		}
	}

	private static int computeAsciiKeyHash(final String filepath) {
		int hash = 0;
		final int length = filepath.length();
		for (int i = 0; i < length; i++) {
			char c = filepath.charAt(i);
			if (c >= 128) {
				return NOT_ASCII;
			}
			if ((c == '\\') || (c == '/') || (c == ':')) {
				c = File.separatorChar;
			}
			else if ((c >= 'A') && (c <= 'Z')) {
				c += 'a' - 'A';
			}
			hash = (31 * hash) + c;
		}
		return hash;
	}

	@Override
	public Collection<String> getListfile() {
		// A source kept open while files were added or removed (a map dropped into the data folder) lists them anew.
		useCurrentIndex();
		return this.paths.list();
	}

	@Override
	public void close() {
	}

	private static String fixFilepath(final String filepath) {
		return filepath.replace('\\', File.separatorChar).replace('/', File.separatorChar).replace(':',
				File.separatorChar);
	}
}
