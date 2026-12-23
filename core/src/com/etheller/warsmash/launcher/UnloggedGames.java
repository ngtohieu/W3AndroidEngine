package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.etheller.warsmash.util.AtomicFileWrite;

/**
 * The games whose results the launcher took and that are not in the match log yet. The result of a game is a file the
 * game leaves; it is put aside here when it is taken, and goes when the log has the game, so that a program that ends
 * between the two, or a full disk, costs no game.
 */
public final class UnloggedGames {
	private static final String PREFIX = "unlogged-game-";
	private static final String SUFFIX = ".json";
	/** In the name of a result that was put aside before it could be read. */
	private static final String UNREAD = "-unread";

	private final File folder;

	/** What is asked of the disk. */
	static class Disk {
		byte[] read(final File file) throws IOException {
			return Files.readAllBytes(file.toPath());
		}

		void move(final File from, final File to) throws IOException {
			AtomicFileWrite.replace(from, to);
		}
	}

	private final Disk disk;

	/** @param folder the one the games leave their results in, so that a full disk does not keep them from being put aside */
	public UnloggedGames(final File folder) {
		this(folder, new Disk());
	}

	UnloggedGames(final File folder, final Disk disk) {
		this.folder = folder;
		this.disk = disk;
	}

	/**
	 * Reads the result a game left and puts its file aside; null when there is none or it cannot be read. A file the disk
	 * does not give now is put aside unread; one it does not move either stays where it is.
	 */
	public GameResult take(final File left) {
		if (!left.isFile()) {
			return null;
		}
		final GameResult result;
		try {
			result = read(left);
		}
		catch (final IllegalArgumentException e) {
			LauncherLog.w("The game result is damaged", e);
			left.delete();
			return null;
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to read the game result now", e);
			move(left, new File(this.folder, PREFIX + System.currentTimeMillis() + UNREAD + SUFFIX));
			return null;
		}
		if (!Profiles.logs(result)) {
			left.delete();
		}
		else if (!move(left, fileOf(result)) && add(result)) {
			left.delete();
		}
		return result;
	}

	private GameResult read(final File file) throws IOException {
		return GameResult.fromJson(new String(this.disk.read(file), StandardCharsets.UTF_8));
	}

	private boolean move(final File from, final File to) {
		try {
			this.disk.move(from, to);
			return true;
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to put the game aside", e);
			return false;
		}
	}

	/** Puts a game aside that the match log could not take; false when the disk did not take it. */
	public boolean add(final GameResult result) {
		try {
			AtomicFileWrite.write(fileOf(result), result.toJson().getBytes(StandardCharsets.UTF_8));
			return true;
		}
		catch (final IOException e) {
			LauncherLog.w("Unable to put the game aside", e);
			return false;
		}
	}

	/** The games still to be logged, in the order they ended. */
	public List<GameResult> games() {
		final List<GameResult> games = new ArrayList<>();
		final File[] files = this.folder.listFiles((folder, name) -> name.startsWith(PREFIX) && name.endsWith(SUFFIX));
		if (files == null) {
			return games;
		}
		Arrays.sort(files);
		for (final File file : files) {
			try {
				final GameResult result = read(file);
				if (file.getName().endsWith(UNREAD + SUFFIX)) {
					if (!Profiles.logs(result)) {
						file.delete();
						continue;
					}
					if (!move(file, fileOf(result))) {
						continue;
					}
				}
				games.add(result);
			}
			catch (final IOException e) {
				LauncherLog.w("The game of " + file + " cannot be read now", e);
			}
			catch (final IllegalArgumentException e) {
				LauncherLog.w("The game of " + file + " is damaged", e);
				file.delete();
			}
		}
		return games;
	}

	/** The match log has the game. */
	public void logged(final GameResult result) {
		fileOf(result).delete();
	}

	private File fileOf(final GameResult result) {
		return new File(this.folder, PREFIX + result.finished + SUFFIX);
	}
}
