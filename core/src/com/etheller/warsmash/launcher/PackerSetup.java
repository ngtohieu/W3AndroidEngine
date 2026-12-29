package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.util.ProgramLock;
import com.nikoltu.w3prep.FolderAccess;
import com.nikoltu.w3prep.PackException;
import com.nikoltu.w3prep.Progress;
import com.nikoltu.w3prep.SourceInfo;
import com.nikoltu.w3prep.Verification;
import com.nikoltu.w3prep.W3Packer;

/**
 * The packer behind {@link GameSetup}: a game is opened, described from its indexes, and for a CASC game checked by a
 * sample of its files before the pointer to it is written. Each call opens the game for itself and closes it again.
 */
public final class PackerSetup implements GameSetup.Backend {
	/** So many missing archives are named; a game can have a hundred. */
	private static final int NAMED_ARCHIVES = 3;

	/** What the describing and the pointer need from the game: it is read where it is. */
	private final FolderAccess access;
	private volatile Progress checking;
	private volatile boolean checkRunning;
	private volatile int expectedFiles = 1;
	private volatile GameSetup.Found described;

	/** Where the removal of an old package's files says what it did. */
	private final Consumer<String> log;

	/** A setup that reads the folder it is asked about. */
	public PackerSetup() {
		this(null, line -> System.err.println("PackerSetup: " + line));
	}

	/** A setup that reads the folder it is asked about and reports to the log of the launcher's import. */
	public PackerSetup(final Consumer<String> log) {
		this(null, log);
	}

	/** A setup that reads the given access (a picked document tree) instead of the folder it is asked about. */
	public PackerSetup(final FolderAccess access) {
		this(access, line -> System.err.println("PackerSetup: " + line));
	}

	public PackerSetup(final FolderAccess access, final Consumer<String> log) {
		this.access = access;
		this.log = log;
	}

	@Override
	public GameSetup.Found inspect(final File folder) throws GameSetup.Failed {
		try {
			final List<String> missing = this.access != null ? Collections.emptyList()
					: DataFolderCheck.missingArchives(folder);
			if (!missing.isEmpty()) {
				return incomplete(folder, missing);
			}
			try (W3Packer.Source source = open(folder)) {
				return found(W3Packer.describe(source), folder);
			}
		}
		catch (final PackException e) {
			throw new GameSetup.Failed(e.getKind() == PackException.Kind.NOT_AN_INSTALL, e.getKind() + ": "
					+ e.getMessage(), e);
		}
		catch (final IOException | RuntimeException e) {
			throw new GameSetup.Failed(false, String.valueOf(e), e);
		}
	}

	/** The game as its build info names it; the archives that are missing may be the ones that tell the rest. */
	private static GameSetup.Found incomplete(final File folder, final List<String> missing) {
		final StringBuilder names = new StringBuilder();
		for (int i = 0; i < Math.min(missing.size(), NAMED_ARCHIVES); i++) {
			names.append(i == 0 ? "" : ", ").append(missing.get(i));
		}
		if (missing.size() > NAMED_ARCHIVES) {
			names.append(", …");
		}
		return new GameSetup.Found("casc", DataFolderCheck.installedVersion(folder), "",
				DataFolderCheck.locale(DataFolderCheck.Kind.CASC, folder), Collections.emptyList(), 0, 0,
				Collections.singletonList(new GameSetup.Problem(GameSetup.Issue.INCOMPLETE, true, missing.size(),
						names.toString())),
				folder);
	}

	private W3Packer.Source open(final File folder) throws PackException, IOException {
		return this.access != null ? W3Packer.open(this.access) : W3Packer.open(folder.toPath());
	}

	@Override
	public List<GameSetup.Problem> check(final File folder, final File target) throws GameSetup.Failed {
		this.checkRunning = true;
		this.described = null;
		// A removal of the old package's files that the last run was cut off in is finished before another package goes in.
		DataManifest.resumePackageRemoval(target, this.log);
		try (ProgramLock lock = ProgramLock.tryTake(target)) {
			if (lock == null) {
				throw new GameSetup.Failed(GameImport.Failure.TARGET_BUSY, target + " is being written by an import", null);
			}
			try (W3Packer.Source source = open(folder)) {
				return writePointer(source, target, folder);
			}
		}
		catch (final PackException e) {
			throw new GameSetup.Failed(e.getKind() == PackException.Kind.NOT_AN_INSTALL, e.getKind() + ": "
					+ e.getMessage(), e);
		}
		catch (final IOException | RuntimeException e) {
			throw new GameSetup.Failed(false, String.valueOf(e), e);
		}
		catch (final com.nikoltu.w3prep.PackCancelledException e) {
			throw new GameSetup.Failed(false, "cancelled", e);
		}
		finally {
			this.checkRunning = false;
		}
	}

	@Override
	public List<GameSetup.Problem> checkAgain(final File target) throws GameSetup.Failed {
		final File location = GamePointer.location(target);
		if (location == null) {
			throw new GameSetup.Failed(true, "no pointer in " + target, null);
		}
		return check(location, target);
	}

	@Override
	public double checkFraction() {
		final Progress progress = this.checking;
		if (progress == null) {
			// Reading the game's indexes comes before the files are checked: no part done yet.
			return -1;
		}
		if (progress.getPhase() != Progress.Phase.VERIFY) {
			// The packer reads the game's index again before it reads the first file of the sample, and says nothing
			// meanwhile; a part done of 0 there would stand still for seconds, so the bar waits instead.
			return progress.getPhase() == Progress.Phase.DONE ? 1 : -1;
		}
		return sampleFraction(progress.getCopiedFiles(), this.expectedFiles);
	}

	/**
	 * How far a sample check is. The packer's own fraction counts the bytes of the whole game, and a sample reads a few
	 * dozen files of it, so it hardly moves; the files read so far against the files a sample reads is what advances.
	 */
	static double sampleFraction(final int done, final int expected) {
		return Math.max(0, done) / (double) Math.max(Math.max(1, expected), done + 1);
	}

	/** The files a sample reads: twenty for each graphics set of a CASC game, five for any other game. */
	static int sampleFiles(final String kind, final int sets) {
		return "casc".equals(kind) ? 20 * Math.max(1, sets) : 5;
	}

	@Override
	public GameSetup.Found described() {
		return this.described;
	}

	private List<GameSetup.Problem> writePointer(final W3Packer.Source source, final File target, final File folder)
			throws IOException, com.nikoltu.w3prep.PackCancelledException, GameSetup.Failed {
		final SourceInfo info = W3Packer.describe(source);
		this.described = found(info, folder);
		if (info.isBlocked()) {
			return problems(info.getProblems());
		}
		final Progress progress = new Progress(info.getLocalBytes(), info.getFiles(), false);
		this.expectedFiles = sampleFiles(info.getKind(), info.getSets().size());
		this.checking = progress;
		final Verification verification;
		try {
			verification = W3Packer.verify(source, info, Verification.Level.SAMPLE, progress);
		}
		finally {
			this.checking = null;
		}
		if (verification.isBlocked()) {
			return problems(verification.getProblems());
		}
		// The files of a package the folder held before are listed while its manifest is still the package's.
		final List<String> oldPackage = DataManifest.listedFiles(target);
		try {
			W3Packer.writePointer(source, info, verification, target.toPath());
		}
		catch (final IOException e) {
			throw new GameSetup.Failed(GameImport.Failure.WRITE_FAILED, String.valueOf(e), e);
		}
		if (!oldPackage.isEmpty()) {
			DataManifest.removePackageFiles(target, oldPackage, this.log);
			DataFolderCheck.forget(target);
			FolderDataSource.dropIndex(target);
		}
		return problems(verification.getProblems());
	}

	public static GameSetup.Found found(final SourceInfo info, final File folder) {
		final List<String> sets = new ArrayList<>();
		for (final SourceInfo.GraphicsSetInfo set : info.getSets()) {
			sets.add(set.getName());
		}
		return new GameSetup.Found(info.getKind(), info.getGameVersion(), info.getEdition(), info.getLocale(), sets,
				info.getTotalBytes(), info.getLocalBytes(), problems(info.getProblems()), folder);
	}

	public static List<GameSetup.Problem> problems(final List<SourceInfo.Problem> from) {
		final List<GameSetup.Problem> problems = new ArrayList<>();
		for (final SourceInfo.Problem problem : from) {
			problems.add(new GameSetup.Problem(issue(problem.getCode()), problem.isBlocking(), problem.getCount(),
					problem.getMessage()));
		}
		return problems;
	}

	private static GameSetup.Issue issue(final SourceInfo.Problem.Code code) {
		switch (code) {
		case TFT_REQUIRED:
			return GameSetup.Issue.TFT_REQUIRED;
		case NOT_DOWNLOADED:
			return GameSetup.Issue.NOT_DOWNLOADED;
		case REQUIRED_MISSING:
			return GameSetup.Issue.REQUIRED_MISSING;
		case UNSUPPORTED_VERSION:
			return GameSetup.Issue.UNSUPPORTED_VERSION;
		case HASH_MISMATCH:
			return GameSetup.Issue.HASH_MISMATCH;
		case UNREADABLE_FILES:
			return GameSetup.Issue.UNREADABLE_FILES;
		case INACTIVE_BUILD:
			return GameSetup.Issue.INACTIVE_BUILD;
		default:
			return GameSetup.Issue.OTHER;
		}
	}
}
