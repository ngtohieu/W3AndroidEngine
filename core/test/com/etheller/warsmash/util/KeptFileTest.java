package com.etheller.warsmash.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The last good content is read whatever happened to the file, and nothing unread is written over. */
class KeptFileTest {
	private static final KeptFile.Reader<String> READER = in -> {
		if (in.readInt() != 1) {
			throw new IOException("version");
		}
		return in.readUTF();
	};

	@TempDir
	File temp;

	private static byte[] content(final int version, final String text) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final DataOutputStream out = new DataOutputStream(bytes);
		out.writeInt(version);
		out.writeUTF(text);
		return bytes.toByteArray();
	}

	private static byte[] zeroedFrom(final byte[] bytes, final int at) {
		return Arrays.copyOf(Arrays.copyOf(bytes, at), bytes.length);
	}

	/** Gives up after so many bytes, as a full disk does. */
	private static KeptFile.Disk full(final int room) {
		return new KeptFile.Disk() {
			private int left = room;

			@Override
			OutputStream create(final File file) throws IOException {
				return new FileOutputStream(file) {
					@Override
					public void write(final byte[] bytes) throws IOException {
						final int fits = Math.min(left, bytes.length);
						super.write(bytes, 0, fits);
						left -= fits;
						if (fits < bytes.length) {
							throw new IOException("No space left on device");
						}
					}
				};
			}
		};
	}

	@Test
	void cutOrZeroedAtEveryByteTheLastContentIsRead() throws IOException {
		final File file = new File(this.temp, "a.dat");
		KeptFile.write(file, content(1, "old"), READER);
		KeptFile.write(file, content(1, "the last"), READER);
		final byte[] whole = Files.readAllBytes(file.toPath());
		for (int at = 0; at < whole.length; at++) {
			Files.write(file.toPath(), Arrays.copyOf(whole, at));
			assertEquals("the last", KeptFile.read(file, READER), "cut at " + at);
			Files.write(file.toPath(), zeroedFrom(whole, at));
			assertEquals("the last", KeptFile.read(file, READER), "zeros from " + at);
			final byte[] other = whole.clone();
			other[at] ^= 0x10;
			Files.write(file.toPath(), other);
			assertEquals("the last", KeptFile.read(file, READER), "changed at " + at);
		}
	}

	/** A write that was stopped leaves its unfinished file, of the text or of its copy; a later write clears both. */
	@Test
	void aWriteClearsWhatStoppedOnesLeft() throws IOException {
		final File file = new File(this.temp, "profiles.txt");
		final File ofText = AtomicFileWrite.temporary(file, ".tmp");
		final File ofCopy = AtomicFileWrite.temporary(new File(this.temp, "profiles.txt" + KeptFile.COPY), ".tmp");
		final File beingWritten = AtomicFileWrite.temporary(new File(this.temp, "profiles.txt" + KeptFile.COPY), ".tmp");
		final File ofAnother = AtomicFileWrite.temporary(new File(this.temp, "other.txt"), ".tmp");
		for (final File left : new File[] { ofText, ofCopy, beingWritten, ofAnother }) {
			Files.write(left.toPath(), new byte[] { 1 });
			if (left != beingWritten) {
				left.setLastModified(System.currentTimeMillis() - (48L * 60 * 60 * 1000));
			}
		}
		KeptFile.writeText(file, "text".getBytes(StandardCharsets.UTF_8));
		assertFalse(ofText.exists());
		assertFalse(ofCopy.exists());
		assertEquals(true, beingWritten.exists());
		assertEquals(true, ofAnother.exists());
	}

	@Test
	void aDamagedCopyHarmsNothing() throws IOException {
		final File file = new File(this.temp, "a.dat");
		KeptFile.write(file, content(1, "good"), READER);
		final File copy = new File(this.temp, "a.dat" + KeptFile.COPY);
		final byte[] whole = Files.readAllBytes(copy.toPath());
		for (int at = 0; at < whole.length; at++) {
			Files.write(copy.toPath(), zeroedFrom(whole, at));
			assertEquals("good", KeptFile.read(file, READER));
		}
	}

	@Test
	void theFileOfAnOlderBuildIsReadAndKeptAsItIs() throws IOException {
		final File file = new File(this.temp, "a.dat");
		KeptFile.write(file, content(1, "before the older build"), READER);
		Files.write(file.toPath(), content(1, "older"));
		assertEquals("older", KeptFile.read(file, READER));
		KeptFile.write(file, content(1, "new"), READER);
		assertEquals("new", KeptFile.read(file, READER));
		assertFalse(new File(this.temp, "a.dat" + KeptFile.UNREAD).exists());
	}

	@Test
	void whatCouldNotBeReadIsKeptBeforeItIsWrittenOver() throws IOException {
		final File file = new File(this.temp, "a.dat");
		final byte[] newer = content(2, "from a later version");
		Files.write(file.toPath(), newer);
		assertNull(KeptFile.read(file, READER));
		KeptFile.write(file, content(1, "mine"), READER);
		assertEquals("mine", KeptFile.read(file, READER));
		final File kept = new File(this.temp, "a.dat" + KeptFile.UNREAD);
		assertArrayEquals(newer, Files.readAllBytes(kept.toPath()));
		// The same bytes are kept once, others beside them.
		Files.write(file.toPath(), newer);
		KeptFile.write(file, content(1, "mine"), READER);
		final byte[] damaged = Arrays.copyOf(content(1, "mine"), 7);
		Files.write(file.toPath(), damaged);
		KeptFile.delete(file, READER);
		assertArrayEquals(newer, Files.readAllBytes(kept.toPath()));
		assertArrayEquals(damaged, Files.readAllBytes(new File(kept.getPath() + "-2").toPath()));
		assertArrayEquals(new String[] { kept.getName(), kept.getName() + "-2" }, sorted());
	}

	private String[] sorted() {
		final String[] names = this.temp.list();
		Arrays.sort(names);
		return names;
	}

	@Test
	void aFullDiskLeavesTheFileAsItWas() throws IOException {
		final File file = new File(this.temp, "a.dat");
		KeptFile.write(file, content(1, "old"), READER);
		final int need = 2 * (content(1, "new one").length + 8);
		for (int room = 0; room < need; room++) {
			final int left = room;
			assertThrows(IOException.class,
					() -> KeptFile.write(file, content(1, "new one"), READER, full(left)));
			assertEquals("old", KeptFile.read(file, READER), "room for " + room);
			assertEquals(2, this.temp.list().length, "no half-written file stays");
		}
		// Not even what could not be read is given up for the new content.
		final byte[] newer = content(2, "later");
		Files.write(file.toPath(), newer);
		assertThrows(IOException.class, () -> KeptFile.write(file, content(1, "new one"), READER, full(5)));
		assertArrayEquals(newer, Files.readAllBytes(file.toPath()));
	}

	@Test
	void aTextIsReadWhereverItWasCut() throws IOException {
		final File file = new File(this.temp, "a.txt");
		final byte[] text = "[one]\r\nkey=1\r\n// End\r\n".getBytes(StandardCharsets.UTF_8);
		KeptFile.writeText(file, text);
		for (int at = 0; at < text.length; at++) {
			Files.write(file.toPath(), Arrays.copyOf(text, at));
			assertArrayEquals(text, KeptFile.readText(file), "cut at " + at);
			Files.write(file.toPath(), zeroedFrom(text, at));
			assertArrayEquals(text, KeptFile.readText(file), "zeros from " + at);
		}
		// Changed by hand it is the player's, not damage.
		final byte[] byHand = "// End\r\n".getBytes(StandardCharsets.UTF_8);
		Files.write(file.toPath(), byHand);
		assertArrayEquals(byHand, KeptFile.readText(file));
	}

	@Test
	void aByteThePlayerChangedInATextStaysTheirs() throws IOException {
		final File file = new File(this.temp, "a.txt");
		final byte[] text = "[one]\r\nkey=1\r\n".getBytes(StandardCharsets.UTF_8);
		for (int at = 0; at < text.length; at++) {
			final byte[] byHand = text.clone();
			byHand[at] = 'x';
			KeptFile.writeText(file, text);
			Files.write(file.toPath(), byHand);
			assertArrayEquals(byHand, KeptFile.readText(file), "at " + at);
			KeptFile.writeEditedText(file, text);
			Files.write(file.toPath(), byHand);
			assertArrayEquals(byHand, KeptFile.readEditedText(file), "at " + at);
			// Between programs a single other byte is damage.
			KeptFile.writeText(file, text, bytes -> true);
			Files.write(file.toPath(), byHand);
			assertArrayEquals(text, KeptFile.readText(file, bytes -> true), "at " + at);
		}
	}

	/** A build that knows no checksum of a text takes the whole copy for the text. */
	@Test
	void theCopyOfATextReadsAsTheTextWithoutKnowingItsChecksum() throws IOException {
		final File file = new File(this.temp, "a.txt");
		final byte[] text = "[one]\r\nkey=1".getBytes(StandardCharsets.UTF_8);
		KeptFile.writeText(file, text, bytes -> true);
		final String copy = new String(Files.readAllBytes(new File(this.temp, "a.txt.bak").toPath()),
				StandardCharsets.UTF_8);
		assertEquals("[one]\r\nkey=1", copy.trim());
		KeptFile.writeText(file, text);
		assertArrayEquals(text, Files.readAllBytes(new File(this.temp, "a.txt.bak").toPath()));
		KeptFile.writeEditedText(file, text);
		assertArrayEquals(text, Files.readAllBytes(new File(this.temp, "a.txt.bak").toPath()));
	}

	@Test
	void aFullDiskLeavesTheTextAsItWas() throws IOException {
		final File file = new File(this.temp, "a.txt");
		final byte[] old = "old".getBytes(StandardCharsets.UTF_8);
		final byte[] next = "old and more".getBytes(StandardCharsets.UTF_8);
		KeptFile.writeText(file, old);
		for (int room = 0; room < next.length; room++) {
			final int left = room;
			assertThrows(IOException.class, () -> KeptFile.writeText(file, next, text -> true, full(left)));
			assertArrayEquals(old, KeptFile.readText(file), "room for " + room);
			assertEquals(2, this.temp.list().length);
		}
	}
}
