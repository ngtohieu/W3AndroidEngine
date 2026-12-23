package com.etheller.warsmash.util;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

/**
 * Questions about thousands of files. A disk that takes its time for every answer (a network folder, a slow card, the
 * shared storage of a phone) is asked for many at once and only once for each file, since waiting for one answer after
 * another took minutes.
 */
public final class ManyFiles {
	/** How many files are looked at at once; the threads do nothing but wait for the disk. */
	private static final int LOOKS = 32;
	/** How many files are read at once, each of which may need memory. */
	private static final int READS = 8;
	/** Fewer files than this for each thread are not worth another one. */
	private static final int PER_THREAD = 4;
	private static final long QUICK_NANOS = 100_000;

	private ManyFiles() {
	}

	/**
	 * What the disk says of a file in one answer; of one that is not there it is nothing, as {@link File} says it. Its
	 * time is not to be compared with {@link File#lastModified}, which is in whole seconds on some versions of Android.
	 */
	public static final class Facts {
		public final File file;
		public final boolean isDirectory;
		public final boolean isFile;
		public final long length;
		public final long modified;

		private Facts(final File file, final BasicFileAttributes attributes) {
			this.file = file;
			this.isDirectory = (attributes != null) && attributes.isDirectory();
			this.isFile = (attributes != null) && attributes.isRegularFile();
			this.length = attributes == null ? 0 : attributes.size();
			this.modified = attributes == null ? 0 : attributes.lastModifiedTime().toMillis();
		}

		public static Facts of(final File file) {
			BasicFileAttributes attributes;
			try {
				attributes = Files.readAttributes(file.toPath(), BasicFileAttributes.class);
			}
			catch (final IOException | InvalidPathException e) {
				// A name this system cannot write is no file to java.io.File either.
				attributes = null;
			}
			return new Facts(file, attributes);
		}
	}

	/** The facts of each file, in the order of the files. */
	public static List<Facts> look(final List<File> files) {
		return each(files, Facts::of, LOOKS);
	}

	/** The facts of what lies in a folder, in the order the folder lists it; null when it cannot be listed. */
	public static List<Facts> lookInto(final File folder) {
		final File[] files = folder.listFiles();
		return files == null ? null : look(Arrays.asList(files));
	}

	/** What looking at each of the items tells, several at once, in the order of the items. */
	public static <A, B> List<B> look(final List<A> items, final Function<? super A, ? extends B> look) {
		return each(items, look, LOOKS);
	}

	/** What reading each of the items gives, a few at once, in the order of the items. */
	public static <A, B> List<B> read(final List<A> items, final Function<? super A, ? extends B> read) {
		return each(items, read, READS);
	}

	private static <A, B> List<B> each(final List<A> items, final Function<? super A, ? extends B> work,
			final int atOnce) {
		final int count = items.size();
		final Object[] found = new Object[count];
		final AtomicInteger next = new AtomicInteger();
		final AtomicReference<Throwable> failure = new AtomicReference<>();
		final Runnable share = () -> {
			try {
				for (int i = next.getAndIncrement(); i < count; i = next.getAndIncrement()) {
					found[i] = work.apply(items.get(i));
				}
			}
			catch (final RuntimeException | Error e) {
				failure.compareAndSet(null, e);
				next.set(count);
			}
		};
		// A disk that answers at once is not worth a thread: they are started at the first answer that takes long.
		boolean quick = true;
		for (int i = 0; quick && (i < count); i++) {
			final long asked = System.nanoTime();
			found[i] = work.apply(items.get(i));
			next.set(i + 1);
			quick = (System.nanoTime() - asked) < QUICK_NANOS;
		}
		final Thread[] helpers = new Thread[Math.max(0, Math.min(atOnce, (count - next.get()) / PER_THREAD) - 1)];
		for (int i = 0; i < helpers.length; i++) {
			helpers[i] = new Thread(share, "ManyFiles");
			helpers[i].setDaemon(true);
			helpers[i].start();
		}
		share.run();
		boolean interrupted = false;
		for (final Thread helper : helpers) {
			while (helper.isAlive()) {
				try {
					helper.join();
				}
				catch (final InterruptedException e) {
					interrupted = true;
				}
			}
		}
		if (interrupted) {
			Thread.currentThread().interrupt();
		}
		final Throwable failed = failure.get();
		if (failed instanceof Error) {
			throw (Error) failed;
		}
		if (failed != null) {
			throw (RuntimeException) failed;
		}
		@SuppressWarnings("unchecked")
		final List<B> all = (List<B>) new ArrayList<>(Arrays.asList(found));
		return all;
	}
}
