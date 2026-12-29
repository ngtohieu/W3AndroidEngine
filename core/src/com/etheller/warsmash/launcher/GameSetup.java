package com.etheller.warsmash.launcher;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The first window of the launcher, for both launchers: the player's Warcraft III folder is looked at, and the window
 * says what was found. A CASC game (1.30 and newer) is used where it is: "Continue" checks it and writes the pointer
 * the engine reads it through. An old MPQ game is made into game data: "Import game files" hands the folder to
 * {@link GameImport}. A game the launcher cannot use (an old game without The Frozen Throne, files missing) shows its
 * problems and asks for another folder. Nothing else is chosen by the player. The work is done by a {@link Backend}
 * on a thread of its own; this class keeps the state and is safe to read from any thread.
 */
public final class GameSetup {
	public enum Phase {
		/** No folder looked at yet. */
		IDLE,
		INSPECTING,
		/** A usable game was found; the window shows it with its button. */
		FOUND,
		/** The game cannot be used; the window shows why and asks for another folder. */
		BLOCKED,
		/** A CASC game is being checked and its pointer written. */
		CHECKING,
		/** The pointer is written: the game is set up and the launcher's home can open. */
		READY,
		/** The folder could not be read. */
		FAILED
	}

	/** What is wrong with a game, as the window words it. */
	public enum Issue {
		/** An old game without The Frozen Throne. */
		TFT_REQUIRED,
		/** The game launcher has not downloaded files yet. */
		NOT_DOWNLOADED,
		/** Files the engine cannot run without are missing. */
		REQUIRED_MISSING,
		/** Archives the indexes of the game point at are not there; the message names them. */
		INCOMPLETE,
		/** A version or layout the launcher does not read yet. */
		UNSUPPORTED_VERSION,
		/** Damaged files. */
		HASH_MISMATCH,
		/** Files that cannot be read. */
		UNREADABLE_FILES,
		/** The game names no active build. */
		INACTIVE_BUILD,
		/** Anything else the packer reports. */
		OTHER
	}

	/** One problem of a game. */
	public static final class Problem {
		public final Issue issue;
		public final boolean blocking;
		public final int count;
		/** The packer's sentence, in English, for the log and as a fallback text. */
		public final String message;

		public Problem(final Issue issue, final boolean blocking, final int count, final String message) {
			this.issue = issue;
			this.blocking = blocking;
			this.count = count;
			this.message = message == null ? "" : message;
		}
	}

	/** What a folder holds, as the packer described it from the game's indexes. */
	public static final class Found {
		/** "mpq" or "casc". */
		public final String kind;
		/** "1.30.4.11274" or "1.27.1.7085", or empty when the game does not say. */
		public final String gameVersion;
		/** "roc" or "roc+tft". */
		public final String edition;
		/** "enUS", or empty. */
		public final String locale;
		/** "sd", "hd", "de" in the order the game lists them. */
		public final List<String> sets;
		public final long totalBytes;
		/** What is on this device; less than the total when the game's launcher has not downloaded it all. */
		public final long localBytes;
		public final List<Problem> problems;
		/** The folder that was looked at. */
		public final File folder;

		public Found(final String kind, final String gameVersion, final String edition, final String locale,
				final List<String> sets, final long totalBytes, final long localBytes, final List<Problem> problems,
				final File folder) {
			this.kind = kind;
			this.gameVersion = gameVersion == null || "unknown".equals(gameVersion) ? "" : gameVersion;
			this.edition = edition == null ? "" : edition;
			this.locale = locale == null ? "" : locale;
			this.sets = Collections.unmodifiableList(new ArrayList<>(sets));
			this.totalBytes = totalBytes;
			this.localBytes = localBytes;
			this.problems = Collections.unmodifiableList(new ArrayList<>(problems));
			this.folder = folder;
		}

		/** Whether the game is converted by the importer (an old MPQ game) rather than used where it is. */
		public boolean needsImport() {
			return "mpq".equals(this.kind);
		}

		public boolean blocked() {
			for (final Problem problem : this.problems) {
				if (problem.blocking) {
					return true;
				}
			}
			return false;
		}

		/** Whether the game is an old one without The Frozen Throne. */
		public boolean tftRequired() {
			return has(Issue.TFT_REQUIRED);
		}

		public boolean has(final Issue issue) {
			for (final Problem problem : this.problems) {
				if (problem.issue == issue) {
					return true;
				}
			}
			return false;
		}

		/** The problems that stop the game from being used. */
		public List<Problem> blockingProblems() {
			final List<Problem> blocking = new ArrayList<>();
			for (final Problem problem : this.problems) {
				if (problem.blocking) {
					blocking.add(problem);
				}
			}
			return blocking;
		}

		/** "1.27b"-style short version: "1.27.1.7085" shows as "1.27.1"; an unknown version as empty. */
		public String shortVersion() {
			final String[] parts = this.gameVersion.split("\\.");
			if (parts.length >= 3) {
				return parts[0] + "." + parts[1] + "." + parts[2];
			}
			return this.gameVersion;
		}

		/** The game's size for the window: what is on the device. */
		public long sizeBytes() {
			return this.localBytes > 0 ? this.localBytes : this.totalBytes;
		}

		/** The graphics sets as the window names them: "Classic", "HD", "DE". */
		public List<String> graphicsNames() {
			final List<String> names = new ArrayList<>();
			for (final String set : this.sets) {
				names.add("sd".equals(set) ? "Classic" : set.toUpperCase(Locale.ROOT));
			}
			return names;
		}
	}

	/** Thrown by a backend when the folder holds no game or cannot be read. */
	public static final class Failed extends Exception {
		private static final long serialVersionUID = 1L;
		/** True when the folder holds no Warcraft III at all (as opposed to a game that could not be read). */
		public final boolean notAGame;
		public final GameImport.Failure failure;

		public Failed(final boolean notAGame, final String message, final Throwable cause) {
			this(notAGame ? GameImport.Failure.NOT_A_GAME : GameImport.Failure.SOURCE_UNREADABLE, message, cause);
		}

		public Failed(final GameImport.Failure failure, final String message, final Throwable cause) {
			super(message, cause);
			this.notAGame = failure == GameImport.Failure.NOT_A_GAME;
			this.failure = failure;
		}
	}

	/** The packer behind the window; every call blocks. */
	public interface Backend {
		/** Opens the folder and describes the game in it. */
		Found inspect(File folder) throws Failed;

		/**
		 * Reads a sample of the game's files with their hashes and, when nothing blocks, writes the pointer into the
		 * target. Returns what is still wrong afterwards (empty when the pointer was written).
		 */
		List<Problem> check(File folder, File target) throws Failed;

		/** Checks a game the pointer in the target names, after its launcher updated it, and writes the pointer again. */
		List<Problem> checkAgain(File target) throws Failed;

		/** How much of the running check is done, 0 to 1, or -1 while it has no measure. */
		default double checkFraction() {
			return -1;
		}

		/** The game a running check described when it opened it, or null until then. */
		default Found described() {
			return null;
		}
	}

	private final Backend backend;
	private final Object lock = new Object();
	private final SetupClock clock = new SetupClock();
	private Phase phase = Phase.IDLE;
	private Found found;
	private List<Problem> problems = Collections.emptyList();
	private GameImport.Failure failure = GameImport.Failure.NONE;
	private String error = "";
	private Thread thread;
	private int generation;

	public GameSetup(final Backend backend) {
		this.backend = backend;
	}

	public Phase phase() {
		synchronized (this.lock) {
			return this.phase;
		}
	}

	/** The game the window shows, once looked at; also after it was found blocked. */
	public Found found() {
		final boolean checking;
		synchronized (this.lock) {
			if (this.found != null) {
				return this.found;
			}
			checking = this.phase == Phase.CHECKING;
		}
		// A game checked again after its launcher updated it was never looked at in this window: the check names it.
		return checking ? this.backend.described() : null;
	}

	/** The problems the window lists: of the described game, or of its check. */
	public List<Problem> problems() {
		synchronized (this.lock) {
			return this.problems;
		}
	}

	/** Whether the folder held no Warcraft III at all. */
	public boolean notAGame() {
		synchronized (this.lock) {
			return this.failure == GameImport.Failure.NOT_A_GAME;
		}
	}

	/** Why the phase is {@link Phase#FAILED}. */
	public GameImport.Failure failure() {
		synchronized (this.lock) {
			return this.failure;
		}
	}

	/** The detail of a failure, for the log. */
	public String error() {
		synchronized (this.lock) {
			return this.error;
		}
	}

	/** Looks at the folder on a thread of its own. */
	public void inspect(final File folder) {
		final int mine;
		synchronized (this.lock) {
			mine = ++this.generation;
			this.clock.reset();
			this.phase = Phase.INSPECTING;
			this.found = null;
			this.problems = Collections.emptyList();
			this.failure = GameImport.Failure.NONE;
			this.error = "";
		}
		start(() -> {
			try {
				finishInspect(mine, this.backend.inspect(folder));
			}
			catch (final Failed e) {
				failed(mine, e);
			}
			catch (final RuntimeException e) {
				failed(mine, new Failed(false, String.valueOf(e), e));
			}
		}, "GameSetupInspect");
	}

	private void finishInspect(final int mine, final Found result) {
		synchronized (this.lock) {
			if (mine != this.generation) {
				return;
			}
			this.found = result;
			this.problems = result.problems;
			this.phase = result.blocked() ? Phase.BLOCKED : Phase.FOUND;
		}
	}

	private void failed(final int mine, final Failed e) {
		synchronized (this.lock) {
			if (mine != this.generation) {
				return;
			}
			this.failure = e.failure;
			this.error = String.valueOf(e.getMessage());
			this.phase = Phase.FAILED;
		}
	}

	/**
	 * "Continue" for a CASC game: checks a sample of its files and writes the pointer into the target. Nothing is
	 * copied. The phase becomes {@link Phase#READY}, or {@link Phase#BLOCKED} with the problems the check found.
	 */
	public void useWhereItIs(final File target) {
		final Found game;
		final int mine;
		synchronized (this.lock) {
			game = this.found;
			if ((this.phase != Phase.FOUND) || (game == null) || game.needsImport()) {
				return;
			}
			mine = this.generation;
			this.clock.reset();
			this.phase = Phase.CHECKING;
		}
		start(() -> {
			try {
				finishCheck(mine, this.backend.check(game.folder, target));
			}
			catch (final Failed e) {
				failed(mine, e);
			}
			catch (final RuntimeException e) {
				failed(mine, new Failed(false, String.valueOf(e), e));
			}
		}, "GameSetupCheck");
	}

	/** After the game's launcher updated the game: checks it again and writes the pointer again. */
	public void checkAgain(final File target) {
		final int mine;
		synchronized (this.lock) {
			mine = ++this.generation;
			this.clock.reset();
			this.phase = Phase.CHECKING;
			this.problems = Collections.emptyList();
			this.failure = GameImport.Failure.NONE;
		}
		start(() -> {
			try {
				finishCheck(mine, this.backend.checkAgain(target));
			}
			catch (final Failed e) {
				failed(mine, e);
			}
			catch (final RuntimeException e) {
				failed(mine, new Failed(false, String.valueOf(e), e));
			}
		}, "GameSetupCheck");
	}

	private void finishCheck(final int mine, final List<Problem> left) {
		synchronized (this.lock) {
			if (mine != this.generation) {
				return;
			}
			boolean blocking = false;
			for (final Problem problem : left) {
				blocking |= problem.blocking;
			}
			this.problems = Collections.unmodifiableList(new ArrayList<>(left));
			this.phase = blocking ? Phase.BLOCKED : Phase.READY;
		}
	}

	/**
	 * The part of the check done for the window's bar. The check opens the game and reads its indexes before the sample of
	 * files that the backend measures, so that first stretch fills a third of the bar by time and the files fill the rest.
	 */
	public double checkFraction() {
		return this.clock.fraction("check", this.backend.checkFraction(), 0.3, 4);
	}

	/** The part of the look at the folder done for the window's bar: the look is not measured, it fills by time. */
	public double inspectFraction() {
		return this.clock.fraction("inspect", -1, 0.9, 4);
	}

	/** "Another folder": back to the start. */
	public void reset() {
		synchronized (this.lock) {
			this.generation++;
			this.phase = Phase.IDLE;
			this.found = null;
			this.problems = Collections.emptyList();
			this.failure = GameImport.Failure.NONE;
			this.error = "";
		}
	}

	private void start(final Runnable work, final String name) {
		final Thread thread = new Thread(work, name);
		thread.setDaemon(true);
		synchronized (this.lock) {
			this.thread = thread;
		}
		thread.start();
	}

	/** Waits for the running work; for tests. */
	public void await() throws InterruptedException {
		final Thread running;
		synchronized (this.lock) {
			running = this.thread;
		}
		if (running != null) {
			running.join();
		}
	}
}
