package com.etheller.warsmash.viewer5.handlers.w3x;

import java.util.ArrayList;
import java.util.List;

/** The files a row of the sound tables gives its label. */
public final class SoundLabelFiles {
	private SoundLabelFiles() {
	}

	/** The names of a list of files, which commas or spaces divide. */
	public static String[] names(final String list) {
		final List<String> names = new ArrayList<>();
		int start = 0;
		for (int end = 0; end <= list.length(); end++) {
			if ((end == list.length()) || (list.charAt(end) == ',') || (list.charAt(end) == ' ')) {
				if (end > start) {
					names.add(list.substring(start, end));
				}
				start = end + 1;
			}
		}
		return names.toArray(new String[0]);
	}

	/** The path of a file under the folder of its row, which ends with a backslash or not. */
	public static String path(final String directory, final String name) {
		if (directory.isEmpty() || directory.endsWith("\\") || directory.endsWith("/")) {
			return directory + name;
		}
		return directory + "\\" + name;
	}
}
