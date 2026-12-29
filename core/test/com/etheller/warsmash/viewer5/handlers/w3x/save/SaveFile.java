package com.etheller.warsmash.viewer5.handlers.w3x.save;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.zip.CRC32;
import java.util.zip.GZIPOutputStream;

/** A save with a whole header and no game in it, which a list takes for one that can be loaded. */
public final class SaveFile {
	private SaveFile() {
	}

	/** @param customCampaign the custom campaign the game is a mission of, null for none */
	public static void write(final File file, final String map, final String customCampaign) throws IOException {
		final SavedGame.Header header = new SavedGame.Header();
		header.mapFile = map;
		header.customCampaign = customCampaign;
		header.positions = new SavedScriptPositions.Table();
		header.positions.scopes.add(new LinkedHashMap<>());
		header.positions.globalTypes.add(new LinkedHashMap<>());
		write(file, header);
	}

	static void write(final File file, final SavedGame.Header header) throws IOException {
		final ByteArrayOutputStream table = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(table))) {
			out.writeInt(1);
			out.writeInt(1);
			out.writeUTF("java.util.ArrayList");
			out.writeInt(0);
		}
		final ByteArrayOutputStream objects = new ByteArrayOutputStream();
		try (GZIPOutputStream out = new GZIPOutputStream(objects)) {
			out.write(new byte[100]);
		}
		file.getParentFile().mkdirs();
		try (DataOutputStream out = new DataOutputStream(new FileOutputStream(file))) {
			final ByteArrayOutputStream headerBytes = new ByteArrayOutputStream();
			header.write(new DataOutputStream(headerBytes));
			headerBytes.writeTo(out);
			out.writeInt(table.size());
			table.writeTo(out);
			out.writeInt(objects.size());
			objects.writeTo(out);
			final ByteArrayOutputStream frames = new ByteArrayOutputStream();
			new GZIPOutputStream(frames).close();
			out.writeInt(frames.size());
			frames.writeTo(out);
			final CRC32 headerSum = new CRC32();
			headerSum.update(headerBytes.toByteArray());
			out.writeInt((int) headerSum.getValue());
		}
	}
}
