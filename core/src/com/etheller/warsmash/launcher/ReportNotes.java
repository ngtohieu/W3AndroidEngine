package com.etheller.warsmash.launcher;

import java.util.Locale;

/** Lines of a problem report and of the session log that are worked out from numbers alone. */
public final class ReportNotes {
	private ReportNotes() {
	}

	/**
	 * What a report says of the map file it attaches, when that is not the file the game was played on.
	 *
	 * @param recordedChecksum the CRC-32 the replay holds
	 * @param checksum         the CRC-32 of the file now
	 * @return null when the file is the same
	 */
	public static String mapNote(final int recordedChecksum, final long recordedSize, final int checksum,
			final long size) {
		if ((recordedChecksum == checksum) && (recordedSize == size)) {
			return null;
		}
		return String.format(Locale.ROOT, "differs from the one the game was played on: now CRC32 %08x, %d bytes",
				checksum, size);
	}

	/** The memory in use after a game, in whole megabytes, rounded down. */
	public static String heapLine(final long usedBytes, final long maxBytes, final long nativeBytes) {
		return "Heap after return: " + (usedBytes >> 20) + " MB of " + (maxBytes >> 20) + " MB, native "
				+ (nativeBytes >> 20) + " MB";
	}
}
