package com.etheller.warsmash.util;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.function.Predicate;
import java.util.zip.CRC32;

/**
 * A small file the player cannot get back when it is lost. Beside it lies a copy of its last good content, which is
 * read when the file itself is damaged, and a file nothing could be read from (a damaged one, or one a later version
 * wrote) is kept under another name before it is written over.
 * <p>
 * A binary file ends with a checksum of all before it. Builds that do not know it stop reading before it, and a file
 * without one is an older build's: it is good when its content reads to its last byte. A text file has no checksum,
 * since other programs read it too; it is damaged when it ends with zeros or is no more than the start of its copy.
 * A text the player edits too may be the start of its copy when it stops at the end of a line, and any other change in
 * it is the player's. The copy of a text only programs write ends with a checksum in blanks, which builds that do not
 * know it read over; the text is damaged when it differs from that copy in a single byte.
 * <p>
 * Every change is made under the file's {@link ProgramLock}. Who changes a part of a file takes it before reading.
 */
public final class KeptFile {
	public static final String COPY = ".bak";
	static final String UNREAD = ".unread";
	private static final int SEAL_MARK = 0x4B435243;
	private static final int SEAL_LENGTH = 8;
	private static final int TEXT_SEAL_LENGTH = 34;
	/** How long to wait for another program's change of the file, which takes some milliseconds. */
	private static final long LOCK_WAIT_MILLIS = 5000;

	private KeptFile() {
	}

	/** The lock to hold from reading a file until its changed content is written, so that no other change is lost. */
	public static ProgramLock lock(final File file) throws IOException {
		// Two programs that are the first to write there would each find no folder to put the lock in.
		file.getAbsoluteFile().getParentFile().mkdirs();
		return ProgramLock.take(file, LOCK_WAIT_MILLIS);
	}

	/** Reads the content; what it throws tells that this build cannot read the file. */
	public interface Reader<T> {
		T read(DataInputStream in) throws IOException;
	}

	/** What the file holds, or its copy when the file is damaged; null when there is no file or neither can be read. */
	public static synchronized <T> T read(final File file, final Reader<T> reader) {
		if (!file.isFile()) {
			return null;
		}
		final byte[] copy = bytesOf(copyOf(file));
		try {
			return parse(bytesOf(file), copy, reader);
		}
		catch (final IOException e) {
			Log.error(file + " cannot be read, its copy is taken: " + e);
		}
		try {
			return parse(copy, null, reader);
		}
		catch (final IOException e) {
			Log.error("No copy of " + file + " can be read: " + e);
			return null;
		}
	}

	/** Replaces the file, which stays as it was when this throws. */
	public static void write(final File file, final byte[] content, final Reader<?> reader) throws IOException {
		write(file, content, reader, new Disk());
	}

	static void write(final File file, final byte[] content, final Reader<?> reader, final Disk disk)
			throws IOException {
		// The lock comes before the monitor: whoever has the lock of a file may still need the monitor to write it.
		try (ProgramLock lock = lock(file)) {
			synchronized (KeptFile.class) {
				keepUnread(file, content, reader, disk);
				final byte[] sealed = sealed(content);
				replace(file, sealed, sealed, disk);
			}
		}
	}

	/** Removes the file; one that cannot be read is still kept under its other name. */
	public static boolean delete(final File file, final Reader<?> reader) throws IOException {
		if (!file.getAbsoluteFile().getParentFile().isDirectory()) {
			return true;
		}
		try (ProgramLock lock = lock(file)) {
			synchronized (KeptFile.class) {
				keepUnread(file, null, reader, new Disk());
				return remove(file);
			}
		}
	}

	/**
	 * The bytes of a text file, or its copy's when the file is damaged. Without a good copy they are what is left of
	 * the file, which can be empty; null when there is no file.
	 */
	public static byte[] readText(final File file) {
		return readText(file, text -> true, false);
	}

	/** @param known tells the texts of programs this build can read; the copy also stands in for one it cannot */
	public static byte[] readText(final File file, final Predicate<byte[]> known) {
		return readText(file, known, true);
	}

	private static synchronized byte[] readText(final File file, final Predicate<byte[]> known,
			final boolean programs) {
		if (!file.isFile()) {
			return null;
		}
		final byte[] bytes = bytesOf(file);
		final byte[] sealed = bytesOf(copyOf(file));
		final byte[] copy = textOf(sealed);
		if (isWholeText(bytes, copy, false) && !(programs && isChanged(bytes, sealed, copy)) && known.test(bytes)) {
			return bytes;
		}
		if (isWholeText(copy, null, false) && known.test(copy)) {
			Log.error(file + " is damaged, its copy is taken");
			return copy;
		}
		return bytes == null ? new byte[0] : Arrays.copyOf(bytes, writtenLength(bytes));
	}

	/** Replaces a text file, which stays as it was when this throws. */
	public static void writeText(final File file, final byte[] bytes) throws IOException {
		writeText(file, bytes, text -> true, false, false, new Disk());
	}

	public static void writeText(final File file, final byte[] bytes, final Predicate<byte[]> known)
			throws IOException {
		writeText(file, bytes, known, new Disk());
	}

	static void writeText(final File file, final byte[] bytes, final Predicate<byte[]> known, final Disk disk)
			throws IOException {
		writeText(file, bytes, known, false, true, disk);
	}

	private static void writeText(final File file, final byte[] bytes, final Predicate<byte[]> known,
			final boolean edited, final boolean programs, final Disk disk) throws IOException {
		try (ProgramLock lock = lock(file)) {
			synchronized (KeptFile.class) {
				keepUnreadText(file, known, edited, disk);
				replace(file, bytes, programs ? sealedText(bytes) : bytes, disk);
			}
		}
	}

	public static boolean deleteText(final File file) throws IOException {
		if (!file.getAbsoluteFile().getParentFile().isDirectory()) {
			return true;
		}
		try (ProgramLock lock = lock(file)) {
			synchronized (KeptFile.class) {
				keepUnreadText(file, text -> true, false, new Disk());
				return remove(file);
			}
		}
	}

	/**
	 * As {@link #readText(File)} for a text the player edits too. A file the disk does not give and that has no copy
	 * is no empty text here.
	 */
	public static synchronized byte[] readEditedText(final File file) throws IOException {
		if (!file.isFile()) {
			return null;
		}
		final byte[] bytes = bytesOf(file);
		final byte[] copy = textOf(bytesOf(copyOf(file)));
		if (isWholeText(bytes, copy, true)) {
			return bytes;
		}
		if (isWholeText(copy, null, true)) {
			Log.error(file + " is damaged, its copy is taken");
			return copy;
		}
		if (bytes == null) {
			throw new IOException(file + " cannot be read");
		}
		return Arrays.copyOf(bytes, writtenLength(bytes));
	}

	public static void writeEditedText(final File file, final byte[] bytes) throws IOException {
		writeText(file, bytes, text -> true, true, false, new Disk());
	}

	/** What writing asks of the disk. */
	static class Disk {
		OutputStream create(final File file) throws IOException {
			return new FileOutputStream(file);
		}

		void sync(final OutputStream out) throws IOException {
			((FileOutputStream) out).getFD().sync();
		}
	}

	private static File copyOf(final File file) {
		return new File(file.getAbsoluteFile().getParentFile(), file.getName() + COPY);
	}

	/** Null for a file that is not there or that the disk does not give. */
	private static byte[] bytesOf(final File file) {
		if (!file.isFile()) {
			return null;
		}
		try {
			return Files.readAllBytes(file.toPath());
		}
		catch (final IOException e) {
			Log.error("Unable to read " + file + ": " + e);
			return null;
		}
	}

	private static <T> T parse(final byte[] bytes, final byte[] copy, final Reader<T> reader) throws IOException {
		if (bytes == null) {
			throw new IOException("no bytes");
		}
		final boolean sealed = isSealed(bytes);
		final int length = sealed ? bytes.length - SEAL_LENGTH : bytes.length;
		final ByteArrayInputStream in = new ByteArrayInputStream(bytes, 0, length);
		final T content;
		try {
			content = reader.read(new DataInputStream(in));
		}
		catch (final RuntimeException e) {
			// An older build's file has nothing but its content to show that it is damaged.
			throw new IOException("damaged", e);
		}
		if (!sealed) {
			if (in.available() > 0) {
				throw new IOException("damaged at its end");
			}
			if (isStartOf(bytes, bytes.length, copy) && isSealed(copy)) {
				throw new EOFException("cut off");
			}
		}
		return content;
	}

	private static byte[] sealed(final byte[] content) throws IOException {
		final CRC32 crc = new CRC32();
		crc.update(content, 0, content.length);
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream(content.length + SEAL_LENGTH);
		final DataOutputStream out = new DataOutputStream(bytes);
		out.write(content);
		out.writeInt(SEAL_MARK);
		out.writeInt((int) crc.getValue());
		return bytes.toByteArray();
	}

	private static boolean isSealed(final byte[] bytes) {
		final int length = bytes.length - SEAL_LENGTH;
		if ((length < 0) || (intAt(bytes, length) != SEAL_MARK)) {
			return false;
		}
		final CRC32 crc = new CRC32();
		crc.update(bytes, 0, length);
		return intAt(bytes, length + 4) == (int) crc.getValue();
	}

	private static int intAt(final byte[] bytes, final int at) {
		return ((bytes[at] & 0xFF) << 24) | ((bytes[at + 1] & 0xFF) << 16) | ((bytes[at + 2] & 0xFF) << 8)
				| (bytes[at + 3] & 0xFF);
	}

	/** Whether these are the first bytes of the copy and it goes on after them. */
	private static boolean isStartOf(final byte[] bytes, final int length, final byte[] copy) {
		if ((copy == null) || (length >= copy.length)) {
			return false;
		}
		for (int i = 0; i < length; i++) {
			if (bytes[i] != copy[i]) {
				return false;
			}
		}
		return true;
	}

	private static int writtenLength(final byte[] bytes) {
		int length = bytes.length;
		while ((length > 0) && (bytes[length - 1] == 0)) {
			length--;
		}
		if ((length < bytes.length) && ((length % 2) == 1) && (length > 2) && (bytes[0] == (byte) 0xFF)
				&& (bytes[1] == (byte) 0xFE)) {
			// The second byte of the last character of a UTF-16 text.
			length++;
		}
		return length;
	}

	private static boolean isWholeText(final byte[] bytes, final byte[] copy, final boolean edited) {
		if ((bytes == null) || (bytes.length == 0) || (writtenLength(bytes) < bytes.length)) {
			return false;
		}
		if (edited && (copy != null) && (bytes.length < copy.length)
				&& (isLineEnd(bytes[bytes.length - 1]) || isLineEnd(copy[bytes.length]))) {
			return true;
		}
		return !isStartOf(bytes, bytes.length, copy) || (writtenLength(copy) < copy.length);
	}

	/** The text and an empty line whose blanks are the bits of the checksum: a tab for each that is set. */
	private static byte[] sealedText(final byte[] text) {
		final CRC32 crc = new CRC32();
		crc.update(text, 0, text.length);
		final byte[] sealed = Arrays.copyOf(text, text.length + TEXT_SEAL_LENGTH);
		sealed[text.length] = '\n';
		for (int i = 0; i < 32; i++) {
			sealed[text.length + 1 + i] = (byte) (((crc.getValue() >> i) & 1) != 0 ? '\t' : ' ');
		}
		sealed[sealed.length - 1] = '\n';
		return sealed;
	}

	private static boolean isSealedText(final byte[] bytes) {
		return (bytes.length >= TEXT_SEAL_LENGTH)
				&& Arrays.equals(bytes, sealedText(Arrays.copyOf(bytes, bytes.length - TEXT_SEAL_LENGTH)));
	}

	/** The copy of a text without its checksum; not every copy has one. */
	private static byte[] textOf(final byte[] copy) {
		if (copy == null) {
			return null;
		}
		if (isSealedText(copy)) {
			return Arrays.copyOf(copy, copy.length - TEXT_SEAL_LENGTH);
		}
		// Some builds ended it as a binary file.
		return isSealed(copy) ? Arrays.copyOf(copy, copy.length - SEAL_LENGTH) : copy;
	}

	/** Whether a single byte of the text is not the one its copy, which is known to be right, has there. */
	private static boolean isChanged(final byte[] bytes, final byte[] sealed, final byte[] copy) {
		if ((bytes == null) || (copy == sealed) || (bytes.length != copy.length)) {
			return false;
		}
		int at = -1;
		for (int i = 0; i < bytes.length; i++) {
			if (bytes[i] != copy[i]) {
				if (at >= 0) {
					return false;
				}
				at = i;
			}
		}
		return at >= 0;
	}

	private static boolean isLineEnd(final byte b) {
		return (b == '\n') || (b == '\r');
	}

	private static void keepUnread(final File file, final byte[] content, final Reader<?> reader, final Disk disk)
			throws IOException {
		if (file.isFile()) {
			final byte[] bytes = bytesOf(file);
			// The files start with their version. One that is whole and of the version now written needs no reading.
			if ((bytes != null) && (content != null) && (content.length >= 4) && isSealed(bytes)
					&& (intAt(bytes, 0) == intAt(content, 0))) {
				return;
			}
			try {
				parse(bytes, bytesOf(copyOf(file)), reader);
			}
			catch (final IOException e) {
				keep(file, disk);
			}
		}
	}

	private static void keepUnreadText(final File file, final Predicate<byte[]> known, final boolean edited,
			final Disk disk) throws IOException {
		if (file.isFile()) {
			final byte[] bytes = bytesOf(file);
			if (!isWholeText(bytes, textOf(bytesOf(copyOf(file))), edited) || !known.test(bytes)) {
				keep(file, disk);
			}
		}
	}

	private static void keep(final File file, final Disk disk) throws IOException {
		final byte[] bytes = Files.readAllBytes(file.toPath());
		if (writtenLength(bytes) == 0) {
			return;
		}
		final File folder = file.getAbsoluteFile().getParentFile();
		File target = new File(folder, file.getName() + UNREAD);
		for (int n = 2; target.exists(); n++) {
			if (Arrays.equals(bytes, bytesOf(target))) {
				return;
			}
			target = new File(folder, file.getName() + UNREAD + "-" + n);
		}
		put(target, bytes, true, disk);
	}

	/**
	 * The copy goes first, so that it is never older than the file. It is not forced to the disk: a power loss that
	 * takes it finds the file whole, the old one or the new one.
	 */
	private static void replace(final File file, final byte[] bytes, final byte[] copy, final Disk disk)
			throws IOException {
		final File target = file.getAbsoluteFile();
		target.getParentFile().mkdirs();
		AtomicFileWrite.sweep(target.getParentFile(), Arrays.asList(target.getName(), copyOf(target).getName()), ".tmp");
		put(copyOf(target), copy, false, disk);
		put(target, bytes, true, disk);
	}

	private static void put(final File file, final byte[] bytes, final boolean sync, final Disk disk)
			throws IOException {
		final File partial = AtomicFileWrite.temporary(file, ".tmp");
		boolean moved = false;
		try {
			try (OutputStream out = disk.create(partial)) {
				out.write(bytes);
				if (sync) {
					disk.sync(out);
				}
			}
			AtomicFileWrite.replace(partial, file);
			moved = true;
		}
		finally {
			if (!moved) {
				partial.delete();
			}
		}
	}

	private static boolean remove(final File file) {
		final File copy = copyOf(file);
		return (!copy.exists() || copy.delete()) && (!file.exists() || file.delete());
	}
}
