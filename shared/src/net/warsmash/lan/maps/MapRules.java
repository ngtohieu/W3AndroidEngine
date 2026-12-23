package net.warsmash.lan.maps;

import java.util.Locale;

import net.warsmash.lan.protocol.LanData;
import net.warsmash.lan.protocol.LanProtocol;

/**
 * What a map that arrives over the network must look like before it is allowed to touch the disk or the game: a
 * plain file name with a map extension, a sane size, a hash to check against and an MPQ archive near the front.
 */
public final class MapRules {
	public static final int MAX_SIZE = LanData.MapInfo.MAX_SIZE;
	/** Bytes of a file that {@link #checkHeader} needs to decide: protected maps pad the archive back by a few KB. */
	public static final int HEADER_BYTES = 1 << 20;
	/** The identifier and the 24 bytes of the first archive header version. */
	private static final int MPQ_HEADER_MIN = 32;

	private static final String[] RESERVED = { "CON", "PRN", "AUX", "NUL", "COM1", "COM2", "COM3", "COM4", "COM5",
			"COM6", "COM7", "COM8", "COM9", "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9" };

	private MapRules() {
	}

	/** Returns null for a usable file name, otherwise why not. */
	public static String checkName(final String name) {
		if (name == null || name.isEmpty()) {
			return "empty name";
		}
		if (name.length() > LanData.MapInfo.MAX_NAME) {
			return "name too long";
		}
		for (int i = 0; i < name.length(); i++) {
			final char c = name.charAt(i);
			if (c < 32 || c == 127 || "/\\:*?\"<>|".indexOf(c) >= 0) {
				return "illegal character in name";
			}
		}
		if (name.contains("..") || name.startsWith(".") || name.startsWith(" ") || name.endsWith(".")
				|| name.endsWith(" ")) {
			return "illegal name";
		}
		final String lower = name.toLowerCase(Locale.ROOT);
		if (!lower.endsWith(".w3x") && !lower.endsWith(".w3m")) {
			return "not a map file";
		}
		// Windows takes a name for the device whatever follows the first dot.
		final String stem = name.substring(0, name.indexOf('.')).trim().toUpperCase(Locale.ROOT);
		for (final String r : RESERVED) {
			if (stem.equals(r)) {
				return "reserved name";
			}
		}
		return null;
	}

	/** Returns null when the announced map can be downloaded and verified, otherwise why not. */
	public static String checkInfo(final LanData.MapInfo info) {
		final String name = checkName(info.name);
		if (name != null) {
			return name;
		}
		if (info.size <= 0 || info.size > MAX_SIZE) {
			return "bad size";
		}
		if (info.sha256.length != LanProtocol.SHA256_BYTES) {
			return "no hash";
		}
		return null;
	}

	/**
	 * Checks the first bytes of a map the way the game finds its archive: an MPQ (or MPQ user data) signature on any
	 * 512 byte boundary, with room after it for the fixed archive header. Everything inside that header is left to
	 * the MPQ reader, because protected maps move the archive behind padding and fill the header with junk that the
	 * game ignores. Returns null when fine, otherwise why not; {@code len} below {@link #HEADER_BYTES} is judged as a
	 * complete small file.
	 */
	public static String checkHeader(final byte[] head, final int len) {
		for (int at = 0; at + MPQ_HEADER_MIN <= len; at += 512) {
			if (head[at] == 'M' && head[at + 1] == 'P' && head[at + 2] == 'Q'
					&& (head[at + 3] == 0x1A || head[at + 3] == 0x1B)) {
				return null;
			}
		}
		return "not an MPQ archive";
	}
}
