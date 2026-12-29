package com.etheller.warsmash.launcher;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

import com.etheller.warsmash.util.AtomicFileWrite;
import com.nikoltu.w3prep.FolderAccess;
import com.nikoltu.w3prep.FolderWriter;
import com.nikoltu.w3prep.PackCancelledException;
import com.nikoltu.w3prep.PackException;
import com.nikoltu.w3prep.PackOptions;
import com.nikoltu.w3prep.PackPlan;
import com.nikoltu.w3prep.PackWriter;
import com.nikoltu.w3prep.PackageManifest;
import com.nikoltu.w3prep.PackerInfo;
import com.nikoltu.w3prep.ReadFailure;
import com.nikoltu.w3prep.SourceInfo;
import com.nikoltu.w3prep.W3Packer;

/** The game data packer library behind the launcher's import: one game, one plan, one build at a time. */
public final class PackerBackend implements GameImport.Backend {
	/** The packer's list of the files a build has written: path, size and checksum. */
	private static final String JOURNAL = ".w3-build-journal";

	private W3Packer.Source source;
	private PackPlan plan;
	/** The game data folder the planned package replaces. */
	private Path targetPath;
	private volatile com.nikoltu.w3prep.Progress progress;

	/** Names the launcher in the packages it writes. */
	public PackerBackend(final String tool) {
		PackerInfo.setTool(tool);
	}

	/** The stage rules of the bundled packer, which a package's manifest is compared with. */
	public static String rules() {
		return PackageManifest.RULES;
	}

	@Override
	public synchronized GameImport.Plan plan(final FolderAccess folder, final File target) throws GameImport.Failed {
		close();
		try {
			this.source = W3Packer.open(folder);
			final SourceInfo info = W3Packer.describe(this.source);
			if (info.isBlocked()) {
				throw blocked(info);
			}
			this.plan = W3Packer.planClassic(this.source, PackOptions.defaults());
			final Path targetPath = target.getAbsoluteFile().toPath();
			this.targetPath = targetPath;
			final FolderWriter.Status status = W3Packer.status(targetPath, this.plan);
			final boolean continues = status.getState() == FolderWriter.State.CONTINUE;
			return new GameImport.Plan(this.source.getKind(), versionOf(this.source, info, folder),this.source.getLocale(),
					info.getEdition(), this.plan.getFileCount(), this.plan.getTotalBytes(), continues ? status.getDoneFiles() : 0,
					continues ? status.getDoneBytes() : 0, W3Packer.neededBytes(targetPath, this.plan));
		}
		catch (final GameImport.Failed e) {
			close();
			throw e;
		}
		catch (final PackException e) {
			close();
			throw failed(e);
		}
		catch (final IOException | RuntimeException e) {
			close();
			throw new GameImport.Failed(GameImport.Failure.SOURCE_UNREADABLE, "", String.valueOf(e), e);
		}
	}

	/** The version the opened game names; an old game that the opening reads none of may still state it in its description. */
	private static String versionOf(final W3Packer.Source source, final SourceInfo info, final FolderAccess folder) {
		final String opened = source.getGameVersion();
		if ((opened != null) && !opened.isEmpty() && !"unknown".equals(opened)) {
			return opened;
		}
		for (final String described : new String[] { info.getGameVersion(), info.getSourceBuild() }) {
			if ((described != null) && described.matches("\\d+\\.\\d+(\\.\\d+)*.*")) {
				return described;
			}
		}
		final String noted = PatchNotesVersion.ofInstall(folder);
		return noted.isEmpty() ? opened : noted;
	}

	/** The failure a described game that cannot be used stands for. */
	private static GameImport.Failed blocked(final SourceInfo info) {
		GameImport.Failure failure = GameImport.Failure.BLOCKED;
		final StringBuilder detail = new StringBuilder();
		for (final SourceInfo.Problem problem : info.getProblems()) {
			if (problem.isBlocking()) {
				if (problem.getCode() == SourceInfo.Problem.Code.TFT_REQUIRED) {
					failure = GameImport.Failure.TFT_REQUIRED;
				}
				detail.append(detail.length() == 0 ? "" : ", ").append(problem);
			}
		}
		return new GameImport.Failed(failure, PackerSetup.problems(info.getProblems()), "blocked: " + detail);
	}

	private static GameImport.Failed failed(final PackException e) {
		final GameImport.Failure failure;
		switch (e.getKind()) {
		case NOT_AN_INSTALL:
			failure = GameImport.Failure.NOT_A_GAME;
			break;
		case NO_CLASSIC_FILES:
			failure = GameImport.Failure.NO_CLASSIC_FILES;
			break;
		case NOT_ENOUGH_SPACE:
			failure = GameImport.Failure.NO_SPACE;
			break;
		case WRITE_FAILED:
		case BAD_OUTPUT:
			failure = GameImport.Failure.WRITE_FAILED;
			break;
		case GAME_CHANGED:
			failure = GameImport.Failure.SOURCE_CHANGED;
			break;
		default:
			failure = GameImport.Failure.SOURCE_UNREADABLE;
			break;
		}
		return new GameImport.Failed(failure, "", e.getKind() + ": " + e.getMessage(), e);
	}

	@Override
	public int workers(final long freeMemoryBytes) {
		return W3Packer.suggestedWorkers(freeMemoryBytes);
	}

	@Override
	public void startOver(final File target) {
		DataPackage.deleteTree(FolderWriter.stagingFor(target.getAbsoluteFile().toPath()).toFile());
	}

	@Override
	public void write(final int workers) throws GameImport.Failed, GameImport.Stopped {
		final W3Packer.Source game;
		final PackPlan planned;
		final Path into;
		synchronized (this) {
			game = this.source;
			planned = this.plan;
			into = this.targetPath;
		}
		if ((game == null) || (planned == null)) {
			throw new GameImport.Failed(GameImport.Failure.SOURCE_UNREADABLE, "");
		}
		final com.nikoltu.w3prep.Progress running = new com.nikoltu.w3prep.Progress(planned.getTotalBytes(),
				planned.getFileCount(), false);
		this.progress = running;
		final PackWriter.Written written;
		try {
			written = W3Packer.write(game, planned, into, workers, running);
		}
		catch (final PackCancelledException e) {
			throw new GameImport.Stopped();
		}
		catch (final PackException e) {
			if (e.getKind() == PackException.Kind.WRITE_FAILED) {
				dropDamaged(into);
			}
			throw failed(e);
		}
		catch (final IOException | RuntimeException e) {
			if (running.isCancelled()) {
				throw new GameImport.Stopped();
			}
			throw new GameImport.Failed(GameImport.Failure.WRITE_FAILED, "", String.valueOf(e), e);
		}
		if (!written.getFailures().isEmpty()) {
			final ReadFailure first = written.getFailures().get(0);
			throw new GameImport.Failed(GameImport.Failure.READ_FAILED, first.getPath(),
					written.getFailures().size() + " files unreadable, first " + first, null);
		}
	}

	/**
	 * Takes the files that are not as they were written out of the list a build continues from. The packer looks at the
	 * last of them only before it goes on, so with a damaged file further up every retry would end at its last check.
	 */
	static void dropDamaged(final Path target) throws GameImport.Failed {
		final Path staging = FolderWriter.stagingFor(target);
		final Path journal = staging.resolve(JOURNAL);
		try {
			final List<String> good = new ArrayList<>();
			for (final String line : Files.readAllLines(journal, StandardCharsets.UTF_8)) {
				final String[] parts = line.split("\t");
				if (parts.length != 3) {
					continue;
				}
				final Path file = staging.resolve(parts[0]);
				if (Files.isRegularFile(file) && parts[1].equals(Long.toString(Files.size(file)))) {
					final CRC32 crc = new CRC32();
					try (InputStream in = Files.newInputStream(file)) {
						final byte[] buffer = new byte[1 << 16];
						for (int read = in.read(buffer); read != -1; read = in.read(buffer)) {
							crc.update(buffer, 0, read);
						}
					}
					if (parts[2].equals(Long.toHexString(crc.getValue()))) {
						good.add(line + "\n");
					}
				}
			}
			AtomicFileWrite.write(journal.toFile(), String.join("", good).getBytes(StandardCharsets.UTF_8));
		}
		catch (final IOException e) {
			throw new GameImport.Failed(GameImport.Failure.WRITE_FAILED, "", String.valueOf(e), e);
		}
	}

	@Override
	public void stop() {
		final com.nikoltu.w3prep.Progress running = this.progress;
		if (running != null) {
			running.cancel();
		}
	}

	@Override
	public GameImport.Progress progress() {
		final com.nikoltu.w3prep.Progress running = this.progress;
		if (running == null) {
			return null;
		}
		return new GameImport.Progress(
				running.getPhase() == com.nikoltu.w3prep.Progress.Phase.VERIFY ? GameImport.Progress.VERIFY
						: GameImport.Progress.COPY,
				running.getFraction(), running.getCopiedFiles(), running.getCopiedBytes(), running.getCurrentFile());
	}

	@Override
	public void commit(final File target) throws GameImport.Failed {
		close();
		try {
			DataPackage.commitStaged(GameImport.staging(target), target);
		}
		catch (final DataPackage.ImportException e) {
			throw new GameImport.Failed(e.problem == DataPackage.Problem.NO_GAME_DATA ? GameImport.Failure.NO_GAME_DATA
					: GameImport.Failure.IO, e.file, String.valueOf(e), e);
		}
	}

	@Override
	public synchronized void close() {
		if (this.source != null) {
			try {
				this.source.close();
			}
			catch (final IOException e) {
				// Only reading handles of the game; nothing is lost.
			}
			this.source = null;
		}
	}
}
