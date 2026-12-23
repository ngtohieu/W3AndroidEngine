package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.badlogic.gdx.files.FileHandle;

class CheckpointSavesTest {
	@TempDir
	File folder;
	private final CheckpointSaves saves = new CheckpointSaves();

	private FileHandle file(final String name) {
		return new FileHandle(new File(this.folder, name));
	}

	/** Asked for by the script and then written, or not for want of space. */
	private void save(final String name, final boolean written) {
		this.saves.record(file(name));
		finish(name, written);
	}

	private void finish(final String name, final boolean written) {
		if (written) {
			file(name).writeString(name, false);
		}
		this.saves.finished(file(name), written);
	}

	private String kept() {
		final String[] names = this.folder.list();
		Arrays.sort(names);
		return String.join(" ", names);
	}

	@Test
	void withoutALimitNothingIsPushedOut() {
		for (int i = 0; i < 5; i++) {
			save("c" + i, true);
		}
		assertEquals("c0 c1 c2 c3 c4", kept());
	}

	@Test
	void theOldestSavesGoWhenTheLimitIsReached() {
		this.saves.setMax(2);
		save("a", true);
		save("b", true);
		assertEquals("a b", kept());
		save("c", true);
		assertEquals("b c", kept());
	}

	@Test
	void aSaveMadeAgainIsTheNewestAndLoweringTheLimitTrimsAtOnce() {
		save("a", true);
		save("b", true);
		save("c", true);
		save("a", true);
		this.saves.setMax(1);
		assertEquals("a", kept());
	}

	@Test
	void theNewestSaveStaysEvenForALimitOfZero() {
		this.saves.setMax(0);
		save("a", true);
		assertEquals("a", kept());
		save("b", true);
		assertEquals("b", kept());
	}

	@Test
	void theOlderSaveStaysUntilTheNewOneIsWritten() {
		this.saves.setMax(1);
		save("a", true);
		this.saves.record(file("b"));
		assertEquals("a", kept());
		this.saves.setMax(1);
		assertEquals("a", kept());
		finish("b", true);
		assertEquals("b", kept());
	}

	@Test
	void aSaveThatCouldNotBeWrittenPushesNothingOut() {
		this.saves.setMax(1);
		save("a", true);
		save("b", false);
		save("c", false);
		assertEquals("a", kept());
		save("d", true);
		assertEquals("d", kept());
	}

	@Test
	void ofTwoSavesAskedForTheFirstStaysWhenTheSecondFails() {
		this.saves.setMax(1);
		save("a", true);
		this.saves.record(file("b"));
		this.saves.record(file("c"));
		finish("b", true);
		assertEquals("b", kept());
		finish("c", false);
		assertEquals("b", kept());
	}

	@Test
	void otherSavesPushNothingOut() {
		save("a", true);
		save("b", true);
		this.saves.finished(file("quick"), true);
		assertEquals("a b", kept());
	}
}
