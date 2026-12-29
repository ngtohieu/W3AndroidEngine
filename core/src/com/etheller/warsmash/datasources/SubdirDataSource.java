package com.etheller.warsmash.datasources;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

public class SubdirDataSource implements DataSource {
	private final DataSource dataSource;
	private final String subdir;
	/**
	 * Gives the file a path is an alias of, or null. A folder of a tileset has to resolve the aliases of the game data
	 * itself: the data below it only knows an alias by its own path, and so answers an aliased path with the file
	 * of the game's base folder instead of the tileset's file of that name.
	 */
	private final UnaryOperator<String> aliases;

	public SubdirDataSource(final DataSource dataSource, final String subdir) {
		this(dataSource, subdir, null);
	}

	public SubdirDataSource(final DataSource dataSource, final String subdir, final UnaryOperator<String> aliases) {
		this.dataSource = dataSource;
		this.subdir = subdir;
		this.aliases = aliases;
	}

	/** The data source this folder is a part of. */
	protected DataSource base() {
		return this.dataSource;
	}

	/** Whether the folder is known to be missing, and the revision of the data that is true of. */
	private static final class Presence {
		private final boolean missing;
		private final int revision;

		private Presence(final boolean missing, final int revision) {
			this.missing = missing;
			this.revision = revision;
		}
	}

	private volatile Presence presence;

	/** A game asks each of its folders for every file, and most data have not all of the folders. */
	private boolean isMissing() {
		final int revision = this.dataSource.revision();
		Presence known = this.presence;
		if ((known == null) || (known.revision != revision)) {
			known = new Presence(!this.dataSource.mayHaveFolder(this.subdir), revision);
			this.presence = known;
		}
		return known.missing;
	}

	@Override
	public boolean mayHaveFolder(final String folder) {
		return !isMissing() && ((this.aliases != null) || this.dataSource.mayHaveFolder(this.subdir + folder));
	}

	/** The alias target of a path this folder does not have under its own name, or null. */
	private String aliasOf(final String filepath) {
		if ((this.aliases == null) || this.dataSource.has(this.subdir + filepath)) {
			return null;
		}
		final String alias = this.aliases.apply(filepath);
		return (alias != null) && this.dataSource.has(this.subdir + alias) ? alias : null;
	}

	private String resolved(final String filepath) {
		final String alias = aliasOf(filepath);
		return this.subdir + (alias == null ? filepath : alias);
	}

	@Override
	public DataSource graphicsIndependent() {
		final DataSource inner = this.dataSource.graphicsIndependent();
		return inner == this.dataSource ? this : new SubdirDataSource(inner, this.subdir, this.aliases);
	}

	@Override
	public File getFile(final String filepath) throws IOException {
		return isMissing() ? null : this.dataSource.getFile(resolved(filepath));
	}

	@Override
	public File fileOnDisk(final String filepath) {
		return isMissing() ? null : this.dataSource.fileOnDisk(resolved(filepath));
	}

	@Override
	public File getDirectory(String filepath) throws IOException {
		return this.dataSource.getDirectory(this.subdir + filepath);
	}

	@Override
	public ByteBuffer read(final String path) throws IOException {
		return isMissing() ? null : this.dataSource.read(resolved(path));
	}

	@Override
	public InputStream getResourceAsStream(final String filepath) throws IOException {
		return isMissing() ? null : this.dataSource.getResourceAsStream(resolved(filepath));
	}

	@Override
	public IndependentStream.Opener opener(final String filepath) {
		return isMissing() ? null : this.dataSource.opener(resolved(filepath));
	}

	@Override
	public String originOf(final String filepath) {
		return isMissing() ? null : this.dataSource.originOf(resolved(filepath));
	}

	@Override
	public boolean has(final String filepath) {
		return !isMissing() && (this.dataSource.has(this.subdir + filepath) || (aliasOf(filepath) != null));
	}

	@Override
	public String findFirst(final String... filepaths) {
		if (isMissing()) {
			return null;
		}
		final String[] subdirPaths = new String[filepaths.length];
		for (int i = 0; i < filepaths.length; i++) {
			subdirPaths[i] = this.subdir + filepaths[i];
		}
		final String found = this.dataSource.findFirst(subdirPaths);
		if (found != null) {
			return found.substring(this.subdir.length());
		}
		for (final String filepath : filepaths) {
			if (aliasOf(filepath) != null) {
				return filepath;
			}
		}
		return null;
	}

	@Override
	public Collection<String> getListfile() {
		final List<String> results = new ArrayList<>();
		for (final String x : this.dataSource.getListfile()) {
			if (x.startsWith(this.subdir)) {
				results.add(x.substring(this.subdir.length()));
			}
		}
		return results;
	}

	@Override
	public Collection<String> getListfile(final Predicate<String> accept) {
		final List<String> results = new ArrayList<>();
		final int length = this.subdir.length();
		final PathFilter filter = PathFilter.of(accept);
		// Filtered by the source below: a package folder holds nearly every path of the game data, and they were all
		// gathered into a set first.
		final PathFilter inFolder = (path, from) -> path.startsWith(this.subdir, from)
				&& filter.test(path, from + length);
		for (final String x : this.dataSource.getListfile(inFolder)) {
			results.add(x.substring(length));
		}
		return results;
	}

	@Override
	public Collection<String> getListfileByExtension(final String extension) {
		final List<String> results = new ArrayList<>();
		final int length = this.subdir.length();
		for (final String x : this.dataSource.getListfileByExtension(extension)) {
			if (x.startsWith(this.subdir) && ((x.length() - length) >= extension.length())) {
				results.add(x.substring(length));
			}
		}
		return results;
	}

	@Override
	public void close() throws IOException {
		this.dataSource.close();
	}
}
