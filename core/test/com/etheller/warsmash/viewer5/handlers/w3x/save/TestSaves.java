package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.zip.GZIPOutputStream;

import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CSaveStorage;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CheckpointSaves;

/** Saved games for lists of them: a whole header and class table, and nothing of a game. */
public final class TestSaves {
	private TestSaves() {
	}

	/** @param scripts how many script sizes the header names, for one as long as that of a big map */
	public static void write(final File file, final String mapFile, final float gameTime, final int scripts)
			throws IOException {
		final SavedGame.Header header = new SavedGame.Header();
		header.mapFile = mapFile;
		header.gameTime = gameTime;
		for (int i = 0; i < scripts; i++) {
			header.scopeSizes.add(i);
		}
		header.positions = new SavedScriptPositions.Table();
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		header.write(new DataOutputStream(bytes));
		final ByteArrayOutputStream packed = new ByteArrayOutputStream();
		try (GZIPOutputStream out = new GZIPOutputStream(packed)) {
			out.write(new byte[1000]);
		}
		SavedGame.writeFile(new FileHandle(file), bytes.toByteArray(), out -> {
			final DataOutputStream table = new DataOutputStream(out);
			table.writeInt(1);
			table.writeInt(1);
			table.writeUTF("java.util.ArrayList");
			table.writeInt(0);
			table.flush();
		}, packed::writeTo, new byte[1000], new CheckpointSaves());
		CSaveStorage.finishBackgroundWrites();
	}

	/** The menu's own memory of the saves it checked, which a new start of the program does not have. */
	public static void forgetChecked() {
		SavedGame.clearCheckedCache();
	}
}
