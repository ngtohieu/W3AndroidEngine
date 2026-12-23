package com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

import com.etheller.warsmash.util.KeptFile;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.ProgramLock;

/**
 * Campaigns a player has opened by hand, for a profile whose campaign progress got stuck. They are kept in a file of
 * their own beside the progress ({@link CCampaignProgress}), by the campaign's name in the campaign list, and the
 * campaign screens show them as played through; the progress, the saved games and the records are never changed, so
 * taking a campaign out of the set shows exactly what the profile had reached.
 */
public final class CampaignUnlock {
	public static final String FILE = "CampaignUnlocks.w3v";
	private static final int VERSION = 1;

	private CampaignUnlock() {
	}

	/** The campaigns of a profile folder that are opened by hand; empty when there are none or the file is unreadable. */
	public static Set<String> read(final File folder) {
		final File file = new File(folder, FILE);
		final Set<String> sections = KeptFile.read(file, CampaignUnlock::parse);
		return sections != null ? sections : new TreeSet<>();
	}

	private static Set<String> parse(final DataInputStream in) throws IOException {
		if (in.readInt() != VERSION) {
			throw new IOException("Unknown version of the opened campaigns");
		}
		final Set<String> sections = new TreeSet<>();
		final int count = in.readInt();
		for (int i = 0; i < count; i++) {
			sections.add(in.readUTF());
		}
		return sections;
	}

	/** Opens a campaign by hand or takes it back, over what the file has by then. */
	public static boolean set(final File folder, final String section, final boolean unlocked) {
		try (ProgramLock lock = KeptFile.lock(new File(folder, FILE))) {
			final Set<String> sections = read(folder);
			return !(unlocked ? sections.add(section) : sections.remove(section)) || write(folder, sections);
		}
		catch (final IOException e) {
			Log.error(e);
			return false;
		}
	}

	/** Keeps the set in the profile folder; an empty set removes the file, as a profile that never used it has. */
	public static boolean write(final File folder, final Set<String> sections) {
		final File file = new File(folder, FILE);
		try {
			if (sections.isEmpty()) {
				return KeptFile.delete(file, CampaignUnlock::parse);
			}
			final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			final DataOutputStream out = new DataOutputStream(bytes);
			out.writeInt(VERSION);
			out.writeInt(sections.size());
			for (final String section : new TreeSet<>(sections)) {
				out.writeUTF(section);
			}
			KeptFile.write(file, bytes.toByteArray(), CampaignUnlock::parse);
			return true;
		}
		catch (final IOException e) {
			Log.error(e);
			return false;
		}
	}

	/** The campaigns the playing profile has opened by hand. */
	public static Set<String> current() {
		try {
			return read(CSaveStorage.profileFile("").file());
		}
		catch (final RuntimeException e) {
			return Collections.emptySet();
		}
	}
}
