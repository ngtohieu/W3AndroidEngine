package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.zip.GZIPOutputStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;

/** Saves of a whole game that are cut, changed or of another engine are told before the running game is left for them. */
class SaveReadWholeTest {
	@TempDir
	Path folder;
	private byte[] file;
	private int header;
	private byte[] table;
	private byte[] bodies;
	private byte[] rest;

	@BeforeEach
	void save() throws IOException {
		final ContinuedGame game = SavedGameLoadTest.game();
		game.playTo(200);
		final File saved = this.folder.resolve("whole.w3z").toFile();
		SavedGameLoadTest.viewer(game).saveTo(saved);
		SavingViewer.finishWriting();
		game.close();
		this.file = Files.readAllBytes(saved.toPath());
		final DataInputStream in = new DataInputStream(new ByteArrayInputStream(this.file));
		SavedGame.Header.read(in);
		this.header = this.file.length - in.available();
		this.table = SavedGame.gunzipFully(SavedGame.readBlock(in, this.file.length));
		this.bodies = SavedGame.gunzipFully(SavedGame.readBlock(in, this.file.length));
		this.rest = new byte[in.available()];
		in.readFully(this.rest);
	}

	private FileHandle written(final byte[] bytes) throws IOException {
		SavedGame.clearCheckedCache();
		final Path changed = this.folder.resolve("changed.w3z");
		Files.write(changed, bytes);
		return new FileHandle(changed.toFile());
	}

	/** The save with another content whose checksums are right, as another engine would have written it. */
	private byte[] madeOf(final byte[] table, final byte[] bodies) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		final DataOutputStream out = new DataOutputStream(bytes);
		out.write(this.file, 0, this.header);
		for (final byte[] part : new byte[][] { table, bodies }) {
			final ByteArrayOutputStream packed = new ByteArrayOutputStream();
			try (GZIPOutputStream gzip = new GZIPOutputStream(packed)) {
				gzip.write(part);
			}
			out.writeInt(packed.size());
			packed.writeTo(out);
		}
		out.write(this.rest);
		return bytes.toByteArray();
	}

	private static byte[] replaced(final byte[] in, final byte[] what, final byte[] by) {
		for (int at = 0; at <= (in.length - what.length); at++) {
			if (Arrays.equals(Arrays.copyOfRange(in, at, at + what.length), what)) {
				final byte[] out = in.clone();
				System.arraycopy(by, 0, out, at, by.length);
				return out;
			}
		}
		throw new IllegalStateException("not found");
	}

	@Test
	void theSaveItselfIsLoadable() throws IOException {
		assertEquals(SavedGame.Loadability.LOADABLE, SavedGame.wholeLoadability(written(this.file), null));
		assertEquals(SavedGame.Loadability.LOADABLE,
				SavedGame.wholeLoadability(written(madeOf(this.table, this.bodies)), null));
	}

	@Test
	void aChangedByteOfTheObjectsIsNoticedBeforeTheGameIsLeft() throws IOException {
		final byte[] changed = this.file.clone();
		changed[this.file.length - this.rest.length - 5000] ^= 16;
		assertEquals(SavedGame.Loadability.DAMAGED, SavedGame.wholeLoadability(written(changed), null));
	}

	@Test
	void aSaveCutAnywhereIsDamaged() throws IOException {
		final int end = this.file.length - this.rest.length;
		for (int length = 0; length < this.file.length; length += (length < 40) || (length > (end - 20)) ? 1 : 997) {
			assertEquals(SavedGame.Loadability.DAMAGED,
					SavedGame.wholeLoadability(written(Arrays.copyOf(this.file, length)), null), length + " bytes");
		}
	}

	@Test
	void aConstantThisEngineHasNotIsAnotherVersion() throws IOException {
		final byte[] name = "\0\12MECHANICAL".getBytes(StandardCharsets.UTF_8);
		final byte[] other = "\0\12MECHANICOL".getBytes(StandardCharsets.UTF_8);
		final FileHandle file = written(madeOf(replaced(this.table, name, other), this.bodies));
		assertEquals(SavedGame.Loadability.OTHER_VERSION, SavedGame.wholeLoadability(file, null));
	}
}
