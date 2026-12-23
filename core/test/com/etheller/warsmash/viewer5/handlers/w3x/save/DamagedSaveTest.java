package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Random;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CheckpointSaves;

/** Saved games that are cut, changed or could not be written: they are known as broken and nothing of them is used. */
class DamagedSaveTest {
	@TempDir
	File folder;
	private final byte[] objects = new byte[3000];
	private final byte[] frames = new byte[200];
	private byte[] header;
	private byte[] whole;
	/** Where the packed objects start and the frames' length stands. */
	private int objectsAt;
	private int framesAt;

	@BeforeEach
	void write() throws IOException {
		new Random(5).nextBytes(this.objects);
		new Random(6).nextBytes(this.frames);
		final SavedGame.Header header = new SavedGame.Header();
		header.mapFile = "Maps/Test.w3x";
		header.localPlayerIndex = 1;
		header.scopeSizes.add(1000);
		header.loadedScripts.add(new SavedGame.AiEntry(1, "Scripts/x.ai", "main"));
		header.positions = new SavedScriptPositions.Table();
		final ByteArrayOutputStream headerBytes = new ByteArrayOutputStream();
		header.write(new DataOutputStream(headerBytes));
		this.header = headerBytes.toByteArray();
		final ByteArrayOutputStream packed = new ByteArrayOutputStream();
		try (GZIPOutputStream out = new GZIPOutputStream(packed)) {
			out.write(this.objects);
		}
		final FileHandle file = file("whole");
		SavedGame.writeFile(file, this.header, DamagedSaveTest::writeTable, packed::writeTo, this.frames,
				new CheckpointSaves());
		CSaveStorage.finishBackgroundWrites();
		this.whole = file.readBytes();
		for (int at = this.header.length; !startsAt(at, packed.toByteArray()); at++) {
			this.objectsAt = at + 1;
		}
		this.framesAt = this.objectsAt + packed.size();
	}

	private boolean startsAt(final int at, final byte[] part) {
		return Arrays.equals(part, Arrays.copyOfRange(this.whole, at, at + part.length));
	}

	private static void writeTable(final java.io.OutputStream out) throws IOException {
		final DataOutputStream table = new DataOutputStream(out);
		table.writeInt(1);
		table.writeInt(1);
		table.writeUTF("java.util.ArrayList");
		table.writeInt(0);
		table.write(new byte[20_000]);
		table.flush();
	}

	@AfterEach
	void forget() {
		SavedGame.clearCheckedCache();
	}

	private FileHandle file(final String name) {
		return new FileHandle(new File(this.folder, name + ".w3z"));
	}

	private SavedGame.Loadability listed(final byte[] bytes) throws IOException {
		SavedGame.clearCheckedCache();
		Files.write(file("changed").file().toPath(), bytes);
		return SavedGame.loadability(file("changed"));
	}

	/** Reads what a load reads before it touches the game. */
	private SavedGame.Loading read(final byte[] bytes) throws IOException {
		Files.write(file("changed").file().toPath(), bytes);
		final SavedGame.Loading loading = new SavedGame.Loading(null, file("changed"), null);
		loading.next();
		return loading;
	}

	private void assertUnchanged(final SavedGame.Loading loading) throws IOException {
		assertArrayEquals(this.objects, (byte[]) TestObjects.get(loading, "unpackedBodies"));
		assertArrayEquals(this.frames, (byte[]) TestObjects.get(loading, "frames"));
		assertEquals("Maps/Test.w3x", ((SavedGame.Header) TestObjects.get(loading, "header")).mapFile);
	}

	@Test
	void theWholeSaveIsListedAndRead() throws IOException {
		assertEquals(SavedGame.Loadability.LOADABLE, listed(this.whole));
		assertUnchanged(read(this.whole));
	}

	@Test
	void aSaveCutAnywhereIsListedAsDamagedAndNotRead() throws IOException {
		for (int length = 0; length < this.whole.length; length++) {
			final byte[] cut = Arrays.copyOf(this.whole, length);
			assertEquals(SavedGame.Loadability.DAMAGED, listed(cut), "cut " + length);
			assertThrows(IOException.class, () -> read(cut), "cut " + length);
		}
	}

	@Test
	void aChangedHeaderIsListedAsBrokenAndNotRead() throws IOException {
		for (int at = 0; at < this.header.length; at++) {
			for (final int change : new int[] { 1, 0x80, 0xFF }) {
				final byte[] changed = this.whole.clone();
				changed[at] ^= change;
				assertTrue(listed(changed) != SavedGame.Loadability.LOADABLE, "byte " + at + " by " + change);
				assertThrows(IOException.class, () -> read(changed), "byte " + at + " by " + change);
			}
		}
	}

	/** The bytes of a packed part that say nothing of its content, as its time, may change. */
	@Test
	void nothingThatWasChangedIsRead() throws IOException {
		for (int at = this.header.length; at < this.whole.length; at++) {
			final byte[] changed = this.whole.clone();
			changed[at] ^= 0x41;
			final SavedGame.Loadability listed = listed(changed);
			final SavedGame.Loading loading;
			try {
				loading = read(changed);
			}
			catch (final IOException e) {
				// The list reads all but the objects, which are most of a save.
				assertTrue((listed != SavedGame.Loadability.LOADABLE)
						|| ((at >= this.objectsAt) && (at < this.framesAt)), "byte " + at);
				continue;
			}
			assertEquals(SavedGame.Loadability.LOADABLE, listed, "byte " + at);
			assertUnchanged(loading);
		}
	}

	/** The length a packed part ends with is what its content is given: two gigabytes, for two megabytes packed. */
	@Test
	void aChangedLengthOfALargePartIsNoAllocation() throws IOException {
		final byte[] large = new byte[2_200_000];
		new Random(7).nextBytes(large);
		for (final boolean table : new boolean[] { true, false }) {
			SavedGame.writeFile(file("large"), this.header, out -> {
				writeTable(out);
				if (table) {
					out.write(large);
				}
			}, out -> out.write(this.whole, this.objectsAt, this.framesAt - this.objectsAt),
					table ? this.frames : large, new CheckpointSaves());
			CSaveStorage.finishBackgroundWrites();
			final byte[] changed = file("large").readBytes();
			read(changed);
			final int length = this.header.length;
			final int tableLength = ((changed[length] & 0xFF) << 24) | ((changed[length + 1] & 0xFF) << 16)
					| ((changed[length + 2] & 0xFF) << 8) | (changed[length + 3] & 0xFF);
			// The file ends with the checksum of the header, after the frames.
			final int end = table ? length + 4 + tableLength : changed.length - 4;
			changed[end - 1] = 0x7E;
			assertThrows(IOException.class, () -> read(changed), table ? "table" : "frames");
		}
	}

	@Test
	void aCheckpointThatFindsNoSpaceLeavesTheOlderOne() {
		final CheckpointSaves checkpoints = new CheckpointSaves();
		checkpoints.setMax(1);
		for (final String name : new String[] { "first", "second", "third" }) {
			checkpoints.record(file(name));
			SavedGame.writeFile(file(name), this.header, DamagedSaveTest::writeTable, out -> {
				if (name.equals("second")) {
					throw new IOException("No space left on device");
				}
				out.write(1);
			}, this.frames, checkpoints);
			CSaveStorage.finishBackgroundWrites();
			assertEquals(!name.equals("third"), file("first").exists(), name);
			assertEquals(false, file("second").exists());
			assertEquals(name.equals("third"), file("third").exists(), name);
		}
	}
}
