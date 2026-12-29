package com.etheller.warsmash.datasources;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.apache.commons.compress.utils.SeekableInMemoryByteChannel;

import com.etheller.warsmash.util.FileReadChannel;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.SharedChannelView;
import com.etheller.warsmash.util.StreamBytes;

import mpq.ArchivedFile;
import mpq.ArchivedFileExtractor;
import mpq.ArchivedFileStream;
import mpq.HashLookup;
import mpq.MPQArchive;
import mpq.MPQException;

public class MpqDataSource implements DataSource {

	/** The files an archive has beside the listed ones. */
	private static final String[] LISTS = { "(listfile)", "(attributes)", "(signature)" };

	private final MPQArchive archive;
	private final SeekableByteChannel inputChannel;
	private volatile Optional<Set<String>> allNames;
	private volatile Set<String> folders;

	public MpqDataSource(final MPQArchive archive, final SeekableByteChannel inputChannel) {
		this.archive = archive;
		this.inputChannel = inputChannel;
	}

	public MPQArchive getArchive() {
		return this.archive;
	}

	public SeekableByteChannel getInputChannel() {
		return this.inputChannel;
	}

	@Override
	public InputStream getResourceAsStream(final String filepath) throws IOException {
		ArchivedFile file = null;
		try {
			file = this.archive.lookupHash2(nameOf(filepath));
		}
		catch (final MPQException exc) {
			if (exc.getMessage().equals("lookup not found")) {
				return null;
			}
			else {
				throw new IOException(exc);
			}
		}
		final ArchivedFileStream stream = stream(file);
		// The first sector is loaded now, and kept for the first read: a protector's entry without data is then
		// refused as this one file, for which another data source may have one.
		stream.read(ByteBuffer.allocate(0));
		final InputStream content = new Content(stream, file);
		return isText(filepath) ? new ByteArrayInputStream(StreamBytes.readAll(content)) : content;
	}

	/** The tables, which their readers take row by row: one that breaks off would leave the rows before it. */
	private static boolean isText(final String filepath) {
		final String name = filepath.toLowerCase(Locale.ROOT);
		return name.endsWith(".slk") || name.endsWith(".txt") || name.endsWith(".wts");
	}

	/** The bytes of a file; those who read it whole make an array of the size it says is available. */
	private final class Content extends FilterInputStream {
		/** Files up to this size are taken at their word. */
		private static final long TRUSTED = 1 << 20;
		/** A file that claims to unpack to more than this many times its stored bytes is read to see. */
		private static final long USUAL_RATIO = 32;

		private final long trusted;

		private Content(final ArchivedFileStream stream, final ArchivedFile file) throws IOException {
			super(Channels.newInputStream(stream));
			final long stored = Math.min(file.compressedSize, MpqDataSource.this.inputChannel.size() - file.fileOffset);
			this.trusted = Math.max(TRUSTED, stored * USUAL_RATIO);
		}

		@Override
		public int available() throws IOException {
			return (int) Math.min(super.available(), this.trusted);
		}
	}

	/**
	 * Every stream has an extractor of its own, whose buffers and decoders keep state, and a channel whose position is
	 * its own: threads read streams of this data source at the same time. A {@link FileReadChannel} keeps its position
	 * per thread, and a held archive is given to each stream as another channel over the same bytes.
	 */
	private ArchivedFileStream stream(final ArchivedFile file) {
		return new ArchivedFileStream(channel(), new ArchivedFileExtractor(), file);
	}

	private SeekableByteChannel channel() {
		if (this.inputChannel instanceof FileReadChannel) {
			return this.inputChannel;
		}
		if (this.inputChannel instanceof SeekableInMemoryByteChannel) {
			return new SeekableInMemoryByteChannel(((SeekableInMemoryByteChannel) this.inputChannel).array());
		}
		return new SharedChannelView(this.inputChannel);
	}

	/**
	 * A helper thread can read what this opens while the game thread reads others. The file is looked up again when
	 * opened: a sector table is loaded into the file the first time it is read.
	 */
	@Override
	public IndependentStream.Opener opener(final String filepath) {
		final HashLookup name = nameOf(filepath);
		try {
			this.archive.lookupHash2(name);
		}
		catch (final MPQException exc) {
			return null;
		}
		return () -> {
			final ArchivedFile file;
			try {
				file = this.archive.lookupHash2(name);
			}
			catch (final MPQException exc) {
				throw new IOException(exc);
			}
			return new IndependentStream.Buffered(new Content(stream(file), file), 65536);
		};
	}

	@Override
	public String originOf(final String filepath) {
		try {
			final ArchivedFile file = this.archive.lookupHash2(nameOf(filepath));
			return Long.toHexString(file.fileOffset) + "-" + Integer.toHexString(file.fileSize) + "-"
					+ Integer.toHexString(file.compressedSize) + "-" + Integer.toHexString(file.flags);
		}
		catch (final MPQException exc) {
			return null;
		}
	}

	@Override
	public ByteBuffer read(final String path) throws IOException {
		ArchivedFile file = null;
		try {
			file = this.archive.lookupHash2(nameOf(path));
		}
		catch (final MPQException exc) {
			if (exc.getMessage().equals("lookup not found")) {
				return null;
			}
			else {
				throw new IOException(exc);
			}
		}
		try (InputStream stream = new Content(stream(file), file)) {
			return ByteBuffer.wrap(StreamBytes.readAll(stream));
		}
	}

	@Override
	public File getFile(final String filepath) throws IOException {
		// TODO Auto-generated method stub
		// System.out.println("getting it from the outside: " +
		// filepath);
		ArchivedFile file = null;
		try {
			file = this.archive.lookupHash2(nameOf(filepath));
		}
		catch (final MPQException exc) {
			if (exc.getMessage().equals("lookup not found")) {
				return null;
			}
			else {
				throw new IOException(exc);
			}
		}
		final File tempDir = new File(System.getProperty("java.io.tmpdir"), "RMSExtract");
		final File tempProduct = new File(tempDir, filepath.replace('\\', '/'));
		// Archive names come from the map: one with ".." must not write beside the extraction folder.
		if (!tempProduct.getCanonicalPath().startsWith(tempDir.getCanonicalPath() + File.separator)) {
			throw new IOException("Archive path outside the extraction folder: " + filepath);
		}
		tempProduct.delete();
		tempProduct.getParentFile().mkdirs();
		try (InputStream newInputStream = Channels
				.newInputStream(stream(file))) {
			Files.copy(newInputStream, tempProduct.toPath());
		}
		tempProduct.deleteOnExit();
		return tempProduct;
	}

	@Override
	public File getDirectory(final String filepath) throws IOException {
		return null;
	}

	@Override
	public boolean mayHaveFolder(final String folder) {
		Optional<Set<String>> names = this.allNames;
		if (names == null) {
			names = findAllNames();
			this.allNames = names;
		}
		if (!names.isPresent()) {
			return true;
		}
		Set<String> made = this.folders;
		if (made == null) {
			made = DataSource.foldersOf(names.get());
			this.folders = made;
		}
		return made.contains(CascDataSource.normalizePath(folder));
	}

	/**
	 * The names of all files, or empty when some are unknown: the archive itself tells only how many files it has, and
	 * protected maps empty or thin out the list of their names.
	 */
	private Optional<Set<String>> findAllNames() {
		final Set<String> names = new HashSet<>();
		for (final String name : LISTS) {
			addFound(names, name);
		}
		for (final String name : getListfile()) {
			addFound(names, name);
		}
		return names.size() == this.archive.countFiles() ? Optional.of(names) : Optional.empty();
	}

	private void addFound(final Set<String> names, final String name) {
		if (has(name)) {
			names.add(name.replace('/', '\\').toUpperCase(Locale.ROOT));
		}
	}

	@Override
	public boolean has(final String filepath) {
		try {
			this.archive.lookupHash(nameOf(filepath));
			return true;
		}
		catch (final MPQException exc) {
			if (exc.getMessage().equals("lookup not found")) {
				return false;
			}
			else {
				throw new RuntimeException(exc);
			}
		}
	}

	/** Empty when the archive has no listfile, as protected maps do not. */
	@Override
	public Collection<String> getListfile() {
		final ArchivedFile listfileContents;
		try {
			listfileContents = this.archive.lookupHash2(new HashLookup("(listfile)"));
		}
		catch (final MPQException exc) {
			// there is none, or its entry holds numbers that no file has
			return Collections.emptySet();
		}
		final Set<String> listfile = new HashSet<>();
		final InputStream newInputStream = Channels.newInputStream(stream(listfileContents));
		try (BufferedReader reader = new BufferedReader(new InputStreamReader(newInputStream))) {
			String line;
			while ((line = reader.readLine()) != null) {
				listfile.add(line);
			}
		}
		catch (final IOException exc) {
			// The game finds every file by its name and never reads the listfile; protected maps store one that does
			// not unpack. Without it the archive is one with no listfile.
			Log.warn("The (listfile) of an archive does not read: " + exc.getMessage());
			return Collections.emptySet();
		}
		return listfile;
	}

	/** Like the original's archives, a path names the same file with / as with \. */
	/**
	 * The archive finds a file by the bytes of its name. Those of a letter outside ASCII are UTF-8 today and were of the
	 * code page of the author's system before; a name that was no UTF-8 where it was read has one letter for each byte.
	 */
	private HashLookup nameOf(final String filepath) {
		final String path = filepath.replace('/', '\\');
		final HashLookup name = new HashLookup(path);
		int letters = 0;
		for (int i = 0; i < path.length(); i++) {
			letters |= path.charAt(i);
		}
		if ((letters < 0x80) || (letters > 0xFF)) {
			return name;
		}
		try {
			this.archive.lookupHash(name);
			return name;
		}
		catch (final MPQException exc) {
			return new HashLookup(path.getBytes(StandardCharsets.ISO_8859_1));
		}
	}

	@Override
	public void close() throws IOException {
		this.inputChannel.close();
	}

}
