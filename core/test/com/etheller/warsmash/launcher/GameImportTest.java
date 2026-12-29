package com.etheller.warsmash.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.LayeredDataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.testing.Waiting;

/** The "Import your game" flow: the plan, pauses, cancelling, the runner and the originals. */
class GameImportTest {
	private static final long GB = 1L << 30;

	@TempDir
	File temp;

	private static GameImport.Plan mpqPlan(final long bytes) {
		return new GameImport.Plan("mpq", "1.27.1.7085", "esES", 17216, bytes, 0, 0, bytes + (64L << 20));
	}

	private static GameImport planned(final boolean phone, final long bytes, final long free, final int workers) {
		final GameImport flow = new GameImport(phone);
		flow.planning(new File("game"));
		assertEquals(GameImport.Phase.PLANNING, flow.phase());
		flow.planned(mpqPlan(bytes), free, 6 * GB, workers);
		return flow;
	}

	@Test
	void aBuildRunsAtOnceWithoutConfirmations() {
		final GameImport flow = planned(true, (long) (1.14 * GB), 10 * GB, 3);
		assertEquals(GameImport.Phase.PLANNED, flow.phase());
		assertTrue(flow.canStart());
		flow.start();
		assertEquals(GameImport.Phase.RUNNING, flow.phase());

		final GameImport long20 = planned(true, 20 * GB, 40 * GB, 1);
		long20.start();
		assertEquals(GameImport.Phase.RUNNING, long20.phase());
	}

	@Test
	void aComputerAsksNothing() {
		final GameImport flow = planned(false, 20 * GB, 40 * GB, 3);
		flow.start();
		assertEquals(GameImport.Phase.RUNNING, flow.phase());
		assertFalse(flow.device(60, false, 5));
		assertEquals(GameImport.Phase.RUNNING, flow.phase());
	}

	@Test
	void tooLittleSpaceOrMemoryKeepsThePlan() {
		final GameImport small = planned(true, 2 * GB, GB, 3);
		assertFalse(small.spaceOk());
		assertFalse(small.canStart());
		small.start();
		assertEquals(GameImport.Phase.PLANNED, small.phase());

		final GameImport noMemory = planned(true, GB, 10 * GB, 0);
		assertTrue(noMemory.spaceOk());
		assertFalse(noMemory.canStart());
		noMemory.start();
		assertEquals(GameImport.Phase.PLANNED, noMemory.phase());
	}

	@Test
	void anInstalledGameIsNotImported() {
		final GameImport flow = new GameImport(true);
		flow.planning(new File("game"));
		flow.planned(new GameImport.Plan("casc", "3.0.1.24371", "enUS", 30000, 2 * GB, 0, 0, 2 * GB), 50 * GB,
				6 * GB, 3);
		assertEquals(GameImport.Phase.FAILED, flow.phase());
		assertEquals(GameImport.Failure.INSTALLED_GAME, flow.failure());
	}

	@Test
	void aHotPhonePausesAndGoesOnOnceCool() {
		final GameImport flow = planned(true, GB, 10 * GB, 2);
		flow.start();
		assertFalse(flow.device(38, false, 80));
		assertTrue(flow.device(43, false, 80));
		assertEquals(GameImport.Phase.PAUSED, flow.phase());
		assertEquals(GameImport.Pause.HOT, flow.pause());
		assertFalse(flow.device(41, false, 80));
		assertEquals(GameImport.Phase.PAUSED, flow.phase());
		flow.device(39.5f, false, 80);
		assertEquals(GameImport.Phase.RUNNING, flow.phase());
	}

	@Test
	void aLowBatteryPausesUntilTheChargerIsIn() {
		final GameImport flow = planned(true, GB, 10 * GB, 2);
		flow.start();
		assertFalse(flow.device(30, true, 10));
		assertTrue(flow.device(30, false, 14));
		assertEquals(GameImport.Pause.LOW_BATTERY, flow.pause());
		flow.device(30, true, 14);
		assertEquals(GameImport.Phase.RUNNING, flow.phase());
	}

	@Test
	void theEstimateFitsTheMeasuredBuilds() {
		final long phone = GameImport.estimateSeconds((long) (1.14 * GB), 3, true);
		assertTrue((phone >= 60) && (phone <= 120), Long.toString(phone));
		final long desktop = GameImport.estimateSeconds((long) (1.14 * GB), 3, false);
		assertTrue((desktop >= 25) && (desktop <= 60), Long.toString(desktop));
		assertTrue(GameImport.estimateSeconds(GB, 1, true) > GameImport.estimateSeconds(GB, 3, true));
		final GameImport flow = planned(true, GB, 10 * GB, 3);
		assertEquals(flow.estimateSeconds(), flow.remainingSeconds());
	}

	@Test
	void cancellingAPlanOrABuildEndsIt() {
		final GameImport flow = planned(true, GB, 10 * GB, 2);
		flow.cancel();
		assertEquals(GameImport.Phase.CANCELLED, flow.phase());
		flow.reset();
		assertEquals(GameImport.Phase.IDLE, flow.phase());
		assertNull(flow.plan());
	}

	/** A backend that writes nothing: each write waits until it is stopped or let through. */
	private static final class FakeBackend implements GameImport.Backend {
		final AtomicInteger writes = new AtomicInteger();
		final AtomicInteger commits = new AtomicInteger();
		volatile CountDownLatch started = new CountDownLatch(1);
		volatile CountDownLatch release = new CountDownLatch(1);
		volatile boolean stopped;
		volatile GameImport.Failed failOnWrite;

		@Override
		public GameImport.Plan plan(final File source, final File target) {
			return mpqPlan(GB);
		}

		@Override
		public GameImport.Plan plan(final com.nikoltu.w3prep.FolderAccess source, final File target) {
			return mpqPlan(GB);
		}

		@Override
		public int workers(final long freeMemoryBytes) {
			return 2;
		}

		@Override
		public void startOver(final File target) {
		}

		@Override
		public void write(final int workers) throws GameImport.Failed, GameImport.Stopped {
			this.writes.incrementAndGet();
			this.stopped = false;
			this.started.countDown();
			if (this.failOnWrite != null) {
				throw this.failOnWrite;
			}
			try {
				while (!this.stopped) {
					if (this.release.await(10, TimeUnit.MILLISECONDS)) {
						return;
					}
				}
			}
			catch (final InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			throw new GameImport.Stopped();
		}

		@Override
		public void stop() {
			this.stopped = true;
		}

		@Override
		public GameImport.Progress progress() {
			return new GameImport.Progress(GameImport.Progress.COPY, 0.5, 10, 100, "war3.mpq");
		}

		@Override
		public void commit(final File target) {
			this.commits.incrementAndGet();
		}

		@Override
		public void close() {
		}
	}

	private static void waitFor(final GameImport flow, final GameImport.Phase phase) throws InterruptedException {
		Waiting.until(() -> flow.phase() == phase);
		assertEquals(phase, flow.phase());
	}

	/** Waits until the runner's work so far has come to its end. */
	private static void waitForThread(final GameImportRunner runner) throws InterruptedException {
		final Thread thread = (Thread) TestObjects.get(runner, "thread");
		assertTrue(Waiting.until(() -> !thread.isAlive()));
	}

	@Test
	void aBuildAskedForWhileThePlansThreadStillEndsIsStarted() throws Exception {
		for (final boolean cancelled : new boolean[] { false, true }) {
			final FakeBackend backend = new FakeBackend();
			final GameImport flow = new GameImport(true);
			final GameImportRunner runner = new GameImportRunner(flow, backend, new File(this.temp, "data"),
					() -> 6 * GB, null);
			final CountDownLatch end = new CountDownLatch(1);
			runner.plan(new File(this.temp, "game"));
			waitFor(flow, GameImport.Phase.PLANNED);
			waitForThread(runner);
			final Thread plan = new Thread(() -> {
				try {
					end.await();
				}
				catch (final InterruptedException e) {
					Thread.currentThread().interrupt();
				}
			});
			plan.start();
			TestObjects.set(runner, "thread", plan);
			assertTrue(runner.startIfClear());
			runner.build();
			assertEquals(0, backend.writes.get(), "the plan still holds the target");
			if (cancelled) {
				runner.cancel();
			}
			else {
				backend.release.countDown();
			}
			end.countDown();
			waitForThread(runner);
			assertEquals(cancelled ? GameImport.Phase.CANCELLED : GameImport.Phase.DONE, flow.phase());
			assertEquals(cancelled ? 0 : 1, backend.writes.get());
		}
	}

	@Test
	void anUpdateIsNotInstalledOverABuildAnImportOrANetworkGame() throws Exception {
		final FakeBackend backend = new FakeBackend();
		final GameImport flow = new GameImport(true);
		final GameImportRunner runner = new GameImportRunner(flow, backend, new File(this.temp, "data"), () -> 6 * GB,
				into -> {
				});
		assertTrue(UpdateCheck.mayInstall(null, false, false));
		assertFalse(UpdateCheck.mayInstall(null, true, false));
		assertFalse(UpdateCheck.mayInstall(null, false, true));
		assertTrue(UpdateCheck.mayInstall(flow, false, false));
		runner.plan(new File(this.temp, "game"));
		waitFor(flow, GameImport.Phase.PLANNED);
		flow.start();
		runner.build();
		assertTrue(backend.started.await(Waiting.LIMIT_SECONDS, TimeUnit.SECONDS));
		assertFalse(UpdateCheck.mayInstall(flow, false, false));
		runner.device(45, false, 80);
		assertEquals(GameImport.Phase.PAUSED, flow.phase());
		assertFalse(UpdateCheck.mayInstall(flow, false, false));
		backend.started = new CountDownLatch(1);
		runner.device(35, false, 80);
		assertTrue(backend.started.await(Waiting.LIMIT_SECONDS, TimeUnit.SECONDS));
		backend.release.countDown();
		waitFor(flow, GameImport.Phase.DONE);
		assertTrue(UpdateCheck.mayInstall(flow, false, false));
	}

	@Test
	void theRunnerPlansBuildsPausesAndCommits() throws Exception {
		final FakeBackend backend = new FakeBackend();
		final GameImport flow = new GameImport(true);
		final File target = new File(this.temp, "data");
		final File[] committed = new File[1];
		final GameImportRunner runner = new GameImportRunner(flow, backend, target, () -> 6 * GB,
				into -> committed[0] = into);
		runner.plan(new File(this.temp, "game"));
		waitFor(flow, GameImport.Phase.PLANNED);
		assertEquals(2, flow.workers());
		flow.start();
		runner.build();
		assertTrue(backend.started.await(Waiting.LIMIT_SECONDS, TimeUnit.SECONDS));
		runner.tick();
		assertEquals(10, flow.progress().files);
		backend.started = new CountDownLatch(1);
		runner.device(45, false, 80);
		assertEquals(GameImport.Phase.PAUSED, flow.phase());
		runner.device(35, false, 80);
		assertTrue(backend.started.await(Waiting.LIMIT_SECONDS, TimeUnit.SECONDS));
		assertEquals(2, backend.writes.get());
		backend.release.countDown();
		waitFor(flow, GameImport.Phase.DONE);
		assertEquals(1, backend.commits.get());
		assertEquals(target, committed[0]);
	}

	@Test
	void aPlanIsNotMadeOverAFlowThatHasStartedBeforeItsBuildThreadExists() throws Exception {
		final FakeBackend backend = new FakeBackend();
		final GameImport flow = new GameImport(true);
		final GameImportRunner runner = new GameImportRunner(flow, backend, new File(this.temp, "data"), () -> 6 * GB,
				null);
		runner.plan(new File(this.temp, "game"));
		waitFor(flow, GameImport.Phase.PLANNED);
		flow.start();
		runner.plan(new File(this.temp, "other"));
		assertEquals(GameImport.Phase.RUNNING, flow.phase());
		runner.build();
		assertTrue(backend.started.await(Waiting.LIMIT_SECONDS, TimeUnit.SECONDS));
		backend.release.countDown();
		waitFor(flow, GameImport.Phase.DONE);
	}

	@Test
	void aFreshPlanStartsByItselfAndAStoppedOneWaitsForTheAnswer() throws Exception {
		final FakeBackend backend = new FakeBackend();
		final GameImport flow = new GameImport(true);
		final GameImportRunner runner = new GameImportRunner(flow, backend, new File(this.temp, "data"), () -> 6 * GB,
				null);
		runner.plan(new File(this.temp, "game"));
		waitFor(flow, GameImport.Phase.PLANNED);
		assertTrue(runner.startIfClear());
		assertTrue(backend.started.await(Waiting.LIMIT_SECONDS, TimeUnit.SECONDS));
		assertEquals(GameImport.Phase.RUNNING, flow.phase());
		assertFalse(runner.startIfClear());
		backend.release.countDown();
		waitFor(flow, GameImport.Phase.DONE);

		final GameImport tight = new GameImport(true);
		tight.planning(new File("game"));
		tight.planned(mpqPlan(4 * GB), GB, 6 * GB, 2);
		final GameImportRunner small = new GameImportRunner(tight, new FakeBackend(), new File(this.temp, "other"),
				() -> 6 * GB, null);
		assertFalse(small.startIfClear());
		assertEquals(GameImport.Phase.PLANNED, tight.phase());

		final GameImport stopped = new GameImport(true);
		stopped.planning(new File("game"));
		stopped.planned(new GameImport.Plan("mpq", "1.27.1.7085", "esES", 100, GB, 40, GB / 2, GB), 10 * GB, 6 * GB, 2);
		final GameImportRunner again = new GameImportRunner(stopped, new FakeBackend(), new File(this.temp, "again"),
				() -> 6 * GB, null);
		assertFalse(again.startIfClear());
		assertEquals(GameImport.Phase.PLANNED, stopped.phase());
	}

	@Test
	void theRunnerStopsOnCancelAndKeepsTheBuild() throws Exception {
		final FakeBackend backend = new FakeBackend();
		final GameImport flow = new GameImport(false);
		final File target = new File(this.temp, "data");
		GameImport.staging(target).mkdirs();
		final GameImportRunner runner = new GameImportRunner(flow, backend, target, () -> 6 * GB, null);
		runner.plan(new File(this.temp, "game"));
		waitFor(flow, GameImport.Phase.PLANNED);
		flow.start();
		runner.build();
		assertTrue(backend.started.await(Waiting.LIMIT_SECONDS, TimeUnit.SECONDS));
		runner.cancel();
		assertEquals(GameImport.Phase.CANCELLED, flow.phase());
		waitForThread(runner);
		assertEquals(0, backend.commits.get());
		assertEquals(new File(this.temp, "game").getAbsoluteFile(), GameImport.stoppedBuild(target));
		GameImport.forget(target, true);
		assertNull(GameImport.stoppedBuild(target));
		assertFalse(GameImport.staging(target).exists());
	}

	@Test
	void aBuildOfAPickedTreeIsFoundAgainByItsReference() throws Exception {
		final FakeBackend backend = new FakeBackend();
		final GameImport flow = new GameImport(false);
		final File target = new File(this.temp, "data");
		GameImport.staging(target).mkdirs();
		final GameImportRunner runner = new GameImportRunner(flow, backend, target, () -> 6 * GB, null);
		runner.plan(new File(this.temp, "tree"), com.nikoltu.w3prep.FolderAccess.of(this.temp.toPath()), "content://provider/tree/primary%3AGames");
		waitFor(flow, GameImport.Phase.PLANNED);
		flow.start();
		runner.build();
		assertTrue(backend.started.await(Waiting.LIMIT_SECONDS, TimeUnit.SECONDS));
		runner.cancel();
		waitForThread(runner);
		assertNull(GameImport.stoppedBuild(target));
		assertEquals("content://provider/tree/primary%3AGames", GameImport.stoppedBuildReference(target));
		GameImport.rememberSource(target, new File(this.temp, "game"));
		assertNull(GameImport.stoppedBuildReference(target));
		assertEquals(new File(this.temp, "game").getAbsoluteFile(), GameImport.stoppedBuild(target));
	}

	/** A game folder with one archive, last changed at a given time. */
	private File game(final long changed) throws IOException {
		final File archive = new File(this.temp, "game/war3.mpq");
		touch(archive, 10);
		assertTrue(archive.setLastModified(changed));
		return archive.getParentFile();
	}

	@Test
	void aBuildIsNotContinuedWithTheFilesOfAGameThatChangedSince() throws Exception {
		final File target = new File(this.temp, "data");
		final File staging = GameImport.staging(target);
		final File game = game(1_000_000_000_000L);
		touch(new File(staging, ".w3-build-plan"), 1);
		GameImport.rememberSource(target, game);
		final GameImport flow = new GameImport(false);
		final GameImportRunner runner = new GameImportRunner(flow, new FakeBackend(), target, () -> 6 * GB, null);
		runner.plan(game);
		waitFor(flow, GameImport.Phase.PLANNED);
		assertTrue(staging.exists());
		flow.cancel();
		flow.reset();
		// The same names and sizes: only the time tells.
		game(1_000_000_100_000L);
		waitForThread(runner);
		runner.plan(game);
		waitFor(flow, GameImport.Phase.PLANNED);
		assertFalse(staging.exists());
	}

	@Test
	void aGameThatChangesDuringTheBuildDoesNotBecomeTheData() throws Exception {
		final FakeBackend backend = new FakeBackend();
		final GameImport flow = new GameImport(false);
		final File target = new File(this.temp, "data");
		final File game = game(1_000_000_000_000L);
		GameImport.staging(target).mkdirs();
		final GameImportRunner runner = new GameImportRunner(flow, backend, target, () -> 6 * GB, null);
		runner.plan(game);
		waitFor(flow, GameImport.Phase.PLANNED);
		flow.start();
		runner.build();
		assertTrue(backend.started.await(Waiting.LIMIT_SECONDS, TimeUnit.SECONDS));
		game(1_000_000_100_000L);
		backend.release.countDown();
		waitFor(flow, GameImport.Phase.FAILED);
		assertEquals(GameImport.Failure.SOURCE_CHANGED, flow.failure());
		assertEquals(0, backend.commits.get());
		assertFalse(GameImport.staging(target).exists());
	}

	@Test
	void theSpaceIsLookedAtAgainWhenTheBuildStarts() throws Exception {
		final FakeBackend backend = new FakeBackend();
		final GameImport flow = new GameImport(false);
		flow.planning(new File(this.temp, "game"));
		// There was room when the plan was made.
		flow.planned(mpqPlan(1L << 60), 1L << 61, 6 * GB, 2);
		flow.start();
		final GameImportRunner runner = new GameImportRunner(flow, backend, new File(this.temp, "data"), () -> 6 * GB, null);
		runner.build();
		waitFor(flow, GameImport.Phase.FAILED);
		waitForThread(runner);
		assertEquals(GameImport.Failure.NO_SPACE, flow.failure());
		assertTrue(flow.freeBytes() < (1L << 60));
		assertEquals(0, backend.writes.get());
		assertEquals(0, this.temp.list().length);
	}

	@Test
	void aTargetThatAnotherImportWritesIsNotBuiltInto() throws Exception {
		final FakeBackend backend = new FakeBackend();
		final GameImport flow = new GameImport(false);
		final File target = new File(this.temp, "data");
		flow.planning(new File(this.temp, "game"));
		flow.planned(mpqPlan(1), GB, 6 * GB, 2);
		flow.start();
		try (com.etheller.warsmash.util.ProgramLock lock = com.etheller.warsmash.util.ProgramLock.tryTake(target)) {
			new GameImportRunner(flow, backend, target, () -> 6 * GB, null).build();
			waitFor(flow, GameImport.Phase.FAILED);
		}
		assertEquals(GameImport.Failure.TARGET_BUSY, flow.failure());
		assertEquals(0, backend.writes.get());
	}

	@Test
	void thePlanShowsTheEditionWhenTheVersionIsNotKnown() {
		assertTrue(mpqPlan(1L).versionKnown());
		assertFalse(new GameImport.Plan("mpq", "unknown", "enUS", "roc+tft", 10, 1, 0, 0, 1).versionKnown());
		assertEquals("roc+tft", new GameImport.Plan("mpq", "unknown", "enUS", "roc+tft", 10, 1, 0, 0, 1).edition);
		assertEquals("", mpqPlan(1L).edition);
	}

	@Test
	void aFailedWriteIsReportedWithItsFile() throws Exception {
		final FakeBackend backend = new FakeBackend();
		backend.failOnWrite = new GameImport.Failed(GameImport.Failure.READ_FAILED, "units/unitdata.slk");
		final GameImport flow = new GameImport(false);
		final GameImportRunner runner = new GameImportRunner(flow, backend, new File(this.temp, "data"),
				() -> 6 * GB, null);
		runner.plan(new File(this.temp, "game"));
		waitFor(flow, GameImport.Phase.PLANNED);
		flow.start();
		runner.build();
		waitFor(flow, GameImport.Phase.FAILED);
		assertEquals(GameImport.Failure.READ_FAILED, flow.failure());
		assertEquals("units/unitdata.slk", flow.failedFile());
		final List<String> log = flow.logLines();
		assertTrue(log.get(log.size() - 1).contains("units/unitdata.slk"), log.toString());
	}

	private static void touch(final File file, final int bytes) throws IOException {
		file.getParentFile().mkdirs();
		Files.write(file.toPath(), new byte[bytes]);
	}

	@Test
	void theOldGameIsFoundInTheChosenFolderOrBelow() throws IOException {
		final File game = new File(this.temp, "Games/Warcraft III");
		touch(new File(game, "War3.MPQ"), 1);
		assertEquals(game, GameImport.findOldGame(game));
		assertEquals(game, GameImport.findOldGame(new File(this.temp, "Games")));
		assertNull(GameImport.findOldGame(new File(this.temp, "nothing")));
	}

	@Test
	void theOriginalsAreTheArchivesOnly() throws IOException {
		final File game = new File(this.temp, "game");
		touch(new File(game, "war3.mpq"), 10);
		touch(new File(game, "War3x.mpq"), 20);
		touch(new File(game, "Maps/(2)Lake.w3m"), 5);
		touch(new File(game, "game.dll"), 3);
		final List<File> originals = GameImport.originals(game, new File(this.temp, "app/data"));
		assertEquals(2, originals.size());
		assertEquals(30, GameImport.bytesOf(originals));
		assertTrue(GameImport.originals(this.temp, new File(this.temp, "data")).isEmpty());
		assertEquals(30, GameImport.deleteOriginals(originals));
		assertTrue(new File(game, "Maps/(2)Lake.w3m").isFile());
		assertTrue(new File(game, "game.dll").isFile());
	}

	@Test
	void theImportTailPutsTheBuildInPlaceAndLeavesNothingOfTheOldPackage() throws IOException {
		final File target = new File(this.temp, "data");
		touch(new File(target, "stale.txt"), 1);
		touch(new File(target, LayeredDataSource.DE_PACKAGE + "/units/a.mdx"), 4);
		touch(new File(target, LayeredDataSource.HD_PACKAGE + "/units/a.mdx"), 4);
		touch(new File(target, "_locales/deDE.w3mod/ui/a.txt"), 4);
		final File staging = GameImport.staging(target);
		Files.write(touch(staging, "ui/WorldEditGameStrings.txt"), "[WorldEditStrings]\n".getBytes(StandardCharsets.UTF_8));
		Files.write(touch(staging, "units/UnitData.slk"), "ID;PWXL;N;E\n".getBytes(StandardCharsets.UTF_8));
		DataPackage.commitStaged(staging, target);
		assertFalse(staging.exists());
		assertEquals(java.util.Arrays.asList("ui/WorldEditGameStrings.txt", "units/UnitData.slk"), filesBelow(target));
		assertFalse(new File(this.temp, "data.import-replaced").exists());
	}

	@Test
	void aZipImportStillKeepsTheGraphicsSetsOfTheOldFolder() throws IOException {
		final File target = new File(this.temp, "data");
		touch(new File(target, "stale.txt"), 1);
		touch(new File(target, LayeredDataSource.HD_PACKAGE + "/units/a.mdx"), 4);
		final File staging = GameImport.staging(target);
		Files.write(touch(staging, "units/UnitData.slk"), "ID;PWXL;N;E\n".getBytes(StandardCharsets.UTF_8));
		Files.write(touch(staging, "ui/WorldEditGameStrings.txt"), ("[WorldEditStrings]\n").getBytes(StandardCharsets.UTF_8));
		DataPackage.commitStaged(staging, target, true);
		assertFalse(new File(target, "stale.txt").exists());
		assertTrue(new File(target, LayeredDataSource.HD_PACKAGE + "/units/a.mdx").isFile());
		assertTrue(new File(target, "units/UnitData.slk").isFile());
	}

	@Test
	void anImportThatStoppedBetweenTheRenamesGivesTheOldPackageBackBeforeTheNextOne() throws IOException {
		final File target = new File(this.temp, "data");
		final File old = new File(this.temp, "data.import-replaced");
		touch(new File(old, "units/UnitData.slk"), 7);
		touch(new File(old, LayeredDataSource.DE_PACKAGE + "/units/a.mdx"), 4);
		final File staging = GameImport.staging(target);
		// The next build is not game data: it is refused, and the old package is the target again, whole.
		touch(new File(staging, "readme.txt"), 1);
		assertThrows(DataPackage.ImportException.class, () -> DataPackage.commitStaged(staging, target));
		assertTrue(new File(target, "units/UnitData.slk").isFile());
		assertTrue(new File(target, LayeredDataSource.DE_PACKAGE + "/units/a.mdx").isFile());
		assertFalse(old.exists());
		// A good build then replaces it without the old sets.
		DataPackage.deleteTree(staging);
		final File good = GameImport.staging(target);
		Files.write(touch(good, "units/UnitData.slk"), "ID;PWXL;N;E\n".getBytes(StandardCharsets.UTF_8));
		Files.write(touch(good, "ui/WorldEditGameStrings.txt"), "[WorldEditStrings]\n".getBytes(StandardCharsets.UTF_8));
		DataPackage.commitStaged(good, target);
		assertEquals(java.util.Arrays.asList("ui/WorldEditGameStrings.txt", "units/UnitData.slk"), filesBelow(target));
	}

	@Test
	void anOldFolderLeftBesideAFinishedSwapIsNotMergedIntoTheNewPackage() throws IOException {
		final File target = new File(this.temp, "data");
		final File old = new File(this.temp, "data.import-replaced");
		touch(new File(target, "units/UnitData.slk"), 1);
		touch(new File(old, LayeredDataSource.DE_PACKAGE + "/units/a.mdx"), 4);
		final File staging = GameImport.staging(target);
		Files.write(touch(staging, "units/UnitData.slk"), "ID;PWXL;N;E\n".getBytes(StandardCharsets.UTF_8));
		Files.write(touch(staging, "ui/WorldEditGameStrings.txt"), "[WorldEditStrings]\n".getBytes(StandardCharsets.UTF_8));
		DataPackage.commitStaged(staging, target);
		assertEquals(java.util.Arrays.asList("ui/WorldEditGameStrings.txt", "units/UnitData.slk"), filesBelow(target));
		assertFalse(old.exists());
	}

	/** The files below a folder as "a/b.txt" paths in name order, folders not listed. */
	private static List<String> filesBelow(final File folder) {
		final List<String> found = new java.util.ArrayList<>();
		collect(folder, "", found);
		java.util.Collections.sort(found);
		return found;
	}

	private static void collect(final File folder, final String prefix, final List<String> found) {
		final File[] children = folder.listFiles();
		if (children == null) {
			return;
		}
		for (final File child : children) {
			if (child.isDirectory()) {
				collect(child, prefix + child.getName() + "/", found);
			} else {
				found.add(prefix + child.getName());
			}
		}
	}

	@Test
	void theImportTailRefusesAFolderWithoutGameData() throws IOException {
		final File target = new File(this.temp, "data");
		touch(new File(target, "units/UnitData.slk"), 1);
		final File staging = GameImport.staging(target);
		touch(new File(staging, "readme.txt"), 1);
		final DataPackage.ImportException refused = assertThrows(DataPackage.ImportException.class,
				() -> DataPackage.commitStaged(staging, target));
		assertEquals(DataPackage.Problem.NO_GAME_DATA, refused.problem);
		assertTrue(new File(target, "units/UnitData.slk").isFile());
		assertTrue(staging.isDirectory());
	}

	private static java.nio.file.Path touch(final File folder, final String path) {
		final File file = new File(folder, path);
		file.getParentFile().mkdirs();
		return file.toPath();
	}
}
