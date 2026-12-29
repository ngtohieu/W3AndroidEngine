package com.etheller.warsmash.parsers.jass;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;

import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.lua.LuaMapScript;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.StreamBytes;

/** The script files a map is run on, read together, with what tells them from others with the same names. */
final class ScriptFiles {
	private final List<String> paths = new ArrayList<>();
	private final List<byte[]> contents = new ArrayList<>();
	private final MessageDigest digest;

	private ScriptFiles(final MessageDigest digest) {
		this.digest = digest;
	}

	/**
	 * The JASS script a map with a Lua script does not have is left out: the files are then the engine's alone.
	 *
	 * @return null when not every name is one file that can be read; loading them one by one then says what is wrong
	 */
	static ScriptFiles read(final DataSource dataSource, final String[] files) {
		try {
			final ScriptFiles scripts = new ScriptFiles(MessageDigest.getInstance("SHA-256"));
			for (final String file : files) {
				final String path = Jass2.scriptPath(dataSource, file);
				if (path == null) {
					if (Jass2.isMapScript(file) && LuaMapScript.usesLua(dataSource)
							&& Jass2.listedAs(dataSource, file).isEmpty()) {
						continue;
					}
					return null;
				}
				try (InputStream stream = dataSource.getResourceAsStream(path)) {
					if (stream == null) {
						return null;
					}
					scripts.add(path, StreamBytes.readAll(stream));
				}
			}
			return scripts;
		}
		catch (final IOException | NoSuchAlgorithmException e) {
			Log.info("Scripts not read ahead: " + e);
			return null;
		}
	}

	private void add(final String path, final byte[] content) {
		this.paths.add(path);
		this.contents.add(content);
		this.digest.update((path + "\n" + content.length + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
		this.digest.update(content);
	}

	List<String> getPaths() {
		return this.paths;
	}

	/** Names these files with these contents in this order; to be asked once. */
	String fingerprint() {
		final StringBuilder text = new StringBuilder();
		for (final byte part : this.digest.digest()) {
			text.append(Character.forDigit((part >> 4) & 0xF, 16)).append(Character.forDigit(part & 0xF, 16));
		}
		return text.toString();
	}

	/** The file's bytes, which are not kept after. */
	byte[] take(final String path) {
		final int index = this.paths.indexOf(path);
		return index == -1 ? null : this.contents.set(index, null);
	}
}
