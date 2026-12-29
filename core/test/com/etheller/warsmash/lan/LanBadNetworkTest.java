package com.etheller.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import com.etheller.warsmash.lan.LanStorm.Machine;

/**
 * Whole LAN games on bad networks, with players who leave (see {@link LanStorm}). Whatever happens, the machines that
 * play make the same steps, nobody waits for ever, and nothing is left when it is over.
 * <p>
 * With {@code JAVA_TOOL_OPTIONS=-Dlan.storm.runs=20} it plays every scenario with that many seeds and prints the table of failures,
 * {@code -Dlan.storm.seed=} starts at another seed, {@code -Dlan.storm.only=} plays the scenarios with that in their
 * name.
 */
class LanBadNetworkTest {
	private interface Scenario {
		void play(LanStorm storm) throws Exception;
	}

	private static final Map<String, Scenario> SCENARIOS = new LinkedHashMap<String, Scenario>();

	/** Seconds of the game's time in the test's milliseconds. */
	private static int s(final double seconds) {
		return (int) ((seconds * 1000) / LanStorm.SPEED);
	}

	private static void players(final LanStorm storm, final int least, final int most) throws Exception {
		storm.join(least + storm.random.nextInt((most - least) + 1), 2, 2, 0);
	}

	private static void loadsSlowly(final LanStorm storm, final Machine m) {
		m.launchMillis = storm.random.nextInt(80);
		m.loadMillis = 60 + storm.random.nextInt(60);
	}

	/** The game goes on for all who are left, as one game, and holds every order. */
	private static void goesOn(final LanStorm storm) {
		storm.awaitSteps(30, s(90));
		storm.checkOneGame();
		storm.checkOrders();
	}

	/** The program is started again until it finds a host. */
	private static void comesBack(final LanStorm storm, final int number) {
		storm.await("P" + number + " back", s(90), () -> {
			if (storm.oneGame()) {
				return true;
			}
			if (storm.machines.get(number).end != null) {
				try {
					storm.startAgain(storm.machines.get(number));
				}
				catch (final Exception e) {
					throw new IllegalStateException(e);
				}
				storm.sleep(s(3));
			}
			return false;
		});
	}

	private static void playToTheEnd(final LanStorm storm) throws Exception {
		storm.endsAt = 60;
		storm.startAndPlay(40);
		storm.awaitAllEnded(s(80));
	}

	private static void stall(final LanStorm storm, final double least, final double most) throws Exception {
		players(storm, 2, 8);
		storm.startAndPlay(40);
		storm.net.stall(storm.guest().number, s(least + ((most - least) * storm.random.nextDouble())));
		storm.sleep(s(most));
		goesOn(storm);
	}

	/** The app of the host or of a guest is in the background for so long; the others wait, or go on after a while. */
	private static void background(final LanStorm storm, final boolean host, final int seconds,
			final boolean frozen) throws Exception {
		players(storm, 2, 8);
		storm.startAndPlay(40);
		final boolean goOn = storm.random.nextBoolean();
		storm.goOnWithout(goOn);
		final Machine away = host ? storm.machines.get(0) : storm.guest();
		final int id = away.session.client().participantId();
		// a host that is frozen is taken for gone, and for a moment goes on by itself when it is back
		storm.split = host && frozen;
		away.background(s(seconds), frozen);
		storm.sleep(s(8));
		if (seconds > 10) {
			for (final Machine m : storm.machines) {
				if (m != away) {
					final Integer why = m.waitsFor.get(id);
					assertTrue(frozen ? (why != null) || host
							: (why != null) && (why == net.warsmash.lan.protocol.LanProtocol.LAG_BACKGROUND),
							"why " + m.name + " waits: " + m.waitsFor);
				}
			}
		}
		storm.sleep(s(seconds - 8));
		storm.goOnWithout(false);
		if (goOn && (seconds > 45)) {
			for (final Machine m : storm.machines) {
				if (m != away) {
					assertTrue(m.told.contains(away.name + " is absent."), m.name + " was told " + m.told);
				}
			}
		}
		oneGameAgain(storm);
	}

	/** Two halves, the host in the first; they come apart for that long. */
	private static java.util.Set<Integer> split(final LanStorm storm, final double least, final double most) {
		final java.util.Set<Integer> other = new java.util.TreeSet<Integer>();
		final int size = 1 + storm.random.nextInt(storm.machines.size() - 1);
		while (other.size() < size) {
			other.add(storm.guest().number);
		}
		storm.split = true;
		final int ms = s(least + ((most - least) * storm.random.nextDouble()));
		storm.net.split(other, ms);
		storm.sleep(ms);
		return other;
	}

	/** The halves have found each other: everyone plays, with one host. */
	private static void oneGameAgain(final LanStorm storm) {
		storm.await("one game", s(60), () -> storm.machines.stream()
				.allMatch(m -> (m.end == null) && !m.loading && !m.session.client().isCatchingUp()
						&& (m.session.client().hostId() == storm.machines.get(0).session.client().hostId())));
		goesOn(storm);
	}

	/** A lobby with a map to load, on a poor network. */
	private static void lobby(final LanStorm storm) throws Exception {
		lobby(storm, 100_000 + storm.random.nextInt(400_000));
	}

	private static byte[] map(final LanStorm storm, final int size) {
		final byte[] map = new byte[size];
		storm.random.nextBytes(map);
		System.arraycopy(new byte[] { 'M', 'P', 'Q', 0x1A }, 0, map, 0, 4);
		return map;
	}

	/** Everyone present has the host's map as it is now. */
	private static void sameMaps(final LanStorm storm) throws Exception {
		final byte[] map = java.nio.file.Files.readAllBytes(storm.map.toPath());
		for (final Machine m : storm.present()) {
			org.junit.jupiter.api.Assertions.assertArrayEquals(map,
					java.nio.file.Files.readAllBytes(m.session.client().mapFile().toPath()), "the map of " + m.name);
		}
	}

	/** The host's launcher: it announces the map again when the file has changed. */
	private static void mapIsReadAgain(final LanStorm storm) {
		final net.warsmash.lan.host.LanHost host = storm.machines.get(0).session.host();
		final java.util.concurrent.atomic.AtomicBoolean reading = new java.util.concurrent.atomic.AtomicBoolean();
		host.setMapListener(new net.warsmash.lan.host.LanHost.MapListener() {
			@Override
			public void onMapSending(final int participantId, final long sent, final int total) {
			}

			@Override
			public void onMapStatus(final int participantId, final int status, final int percent) {
			}

			@Override
			public boolean onMapFileChanged(final File file) {
				if (reading.compareAndSet(false, true)) {
					new Thread(() -> {
						try {
							final net.warsmash.lan.protocol.LanData.MapInfo info = new net.warsmash.lan.maps.LanMapIndex(null,
									null).describe(file);
							reading.set(false);
							host.changeMap(info, file, storm.slots, false);
						}
						catch (final java.io.IOException e) {
							reading.set(false);
						}
					}).start();
				}
				return true;
			}
		});
	}

	private static void lobby(final LanStorm storm, final int mapSize) throws Exception {
		final File dir = java.nio.file.Files.createTempDirectory("lan-storm").toFile();
		storm.map = new File(dir, "Storm.w3x");
		java.nio.file.Files.write(storm.map.toPath(), map(storm, mapSize));
		storm.countdownMs = s(1.5);
		storm.delayMs = 4;
		storm.jitterMs = 10;
		storm.loss = 0.02;
		storm.comes(null);
		storm.settle();
		for (int i = 1 + storm.random.nextInt(4); i > 0; i--) {
			storm.comes(null);
		}
	}

	/** One of the things players do in a lobby. */
	private static void lobbyChange(final LanStorm storm, final boolean hostToo) throws Exception {
		final List<Machine> present = storm.present();
		final Machine m = present.get(storm.random.nextInt(present.size()));
		final Machine owner = storm.owner();
		final int slot = storm.random.nextInt(8);
		final net.warsmash.lan.protocol.LanData.SlotInfo seat = LanStorm.seatOf(m, m.lobby);
		switch (storm.random.nextInt(12)) {
		case 0:
		case 1:
			m.session.client().slotRequest(slot, storm.random.nextInt(5), storm.random.nextInt(4), storm.random.nextInt(8),
					50 + (10 * storm.random.nextInt(6)));
			break;
		case 2:
		case 3:
		case 4:
			if (seat != null) {
				m.session.client().slotRequest(seat.index, storm.random.nextInt(5), storm.random.nextInt(4),
						storm.random.nextInt(8), 50 + (10 * storm.random.nextInt(6)));
			}
			break;
		case 5:
			if (owner != null) {
				owner.session.client().hostSlot(slot, storm.random.nextInt(3), storm.random.nextInt(3));
			}
			break;
		case 6:
			if (owner != null) {
				owner.session.client().hostSetup(slot, storm.random.nextInt(5), storm.random.nextInt(4),
						storm.random.nextInt(8), 100);
			}
			break;
		case 7:
			if ((present.size() < 6) && (owner != null)) {
				storm.comes(null);
			}
			break;
		case 8:
			if (hostToo ? present.size() > 3 : m != owner) {
				if (storm.random.nextBoolean()) {
					m.crash();
				}
				else {
					m.quit();
				}
				if (storm.owner() != null) {
					storm.comes(m);
				}
			}
			break;
		case 9:
			storm.net.stall(m.number, s(3 * storm.random.nextDouble()));
			break;
		case 10:
			m.session.client().setReady(storm.random.nextBoolean());
			break;
		default:
			if (owner != null) {
				for (final Machine other : present) {
					other.session.client().setReady(true);
				}
				storm.sleep(s(0.5));
				owner.session.client().requestStart();
				storm.sleep(s(0.4));
				owner.session.client().cancelCountdown();
			}
			break;
		}
		storm.sleep(storm.random.nextInt(20));
	}

	static {
		SCENARIOS.put("a lobby full of changes", storm -> {
			lobby(storm);
			for (int i = 0; i < 40; i++) {
				lobbyChange(storm, false);
			}
			storm.settle();
			storm.startFromLobby();
			goesOn(storm);
		});
		SCENARIOS.put("a lobby full of changes whose hosts go", storm -> {
			lobby(storm);
			for (int i = 0; i < 3; i++) {
				storm.settle();
				while (storm.present().size() < 4) {
					storm.comes(null);
					storm.settle();
				}
				final Machine owner = storm.owner();
				if (storm.random.nextBoolean()) {
					owner.crash();
				}
				else {
					owner.quit();
				}
				for (int k = 0; k < 10; k++) {
					lobbyChange(storm, true);
				}
			}
			storm.settle();
			storm.startFromLobby();
			goesOn(storm);
		});
		SCENARIOS.put("a lobby falls into two halves and is one again", storm -> {
			lobby(storm);
			storm.settle();
			while (storm.present().size() < 3) {
				storm.comes(null);
				storm.settle();
			}
			for (final Machine m : storm.present()) {
				final int race = storm.random.nextInt(5);
				final int color = storm.random.nextInt(12);
				final int handicap = 50 + (10 * storm.random.nextInt(6));
				storm.await("the seat", 5000, () -> {
					final net.warsmash.lan.protocol.LanData.SlotInfo seat = LanStorm.seatOf(m, m.lobby);
					if (seat == null) {
						return false;
					}
					if ((seat.race == race) && (seat.handicap == handicap)) {
						return true;
					}
					m.session.client().slotRequest(storm.random.nextInt(8), race, storm.random.nextInt(4), color, handicap);
					return false;
				});
			}
			storm.settle();
			storm.sleep(100);
			storm.settle();
			final java.util.Map<Machine, String> seats = new java.util.HashMap<Machine, String>();
			for (final Machine m : storm.present()) {
				seats.put(m, LanStorm.choices(m, storm.owner().lobby));
			}
			final java.util.Set<Integer> other = new java.util.TreeSet<Integer>();
			final int size = 1 + storm.random.nextInt(storm.machines.size() - 1);
			while (other.size() < size) {
				other.add(storm.guest().number);
			}
			final int port = storm.hostPort;
			final boolean newcomers = storm.random.nextBoolean();
			if (newcomers) {
				other.add(storm.machines.size());
			}
			storm.net.split(other, s(newcomers ? 300 : 30));
			if (newcomers) {
				// both halves get somebody new, who has the same number in both
				storm.await("the other host", s(90), () -> storm.hostPort != port);
				storm.sleep(s(7));
				storm.comes(null);
				storm.sleep(s(1));
				storm.hostPort = port;
				storm.comes(null);
				storm.sleep(s(1));
				storm.net.split(other, 0);
			}
			storm.sleep(s(newcomers ? 5 : 30));
			final int half = storm.present().size() - other.size();
			storm.settle();
			assertTrue((half == other.size()) || ((half > other.size()) != other.contains(storm.owner().number)),
					"the lobby of the greater part goes on");
			for (final java.util.Map.Entry<Machine, String> e : seats.entrySet()) {
				assertEquals(e.getValue(), LanStorm.choices(e.getKey(), storm.owner().lobby), e.getKey().name);
			}
			storm.startFromLobby();
			goesOn(storm);
		});
		SCENARIOS.put("a map transfer in the lobby is broken off and goes on", storm -> {
			lobby(storm);
			storm.settle();
			for (int i = 0; i < 4; i++) {
				storm.net.bandwidth(storm.machines.size() + i, 1000);
			}
			Machine m = storm.comes(null);
			final int breaks = 1 + storm.random.nextInt(3);
			int resumed = 0;
			for (int i = 0; i < breaks; i++) {
				final Machine loading = m;
				final int until = 10 + storm.random.nextInt(60);
				storm.await("some of the map", 3000, () -> (loading.mapPercent >= until) || loading.mapReady);
				if (storm.random.nextBoolean()) {
					m.crash();
					m = storm.comes(m);
				}
				else {
					// it comes back by itself
					m.mapHad = -1;
					storm.net.cut(m.number, s(1));
				}
				final Machine back = m;
				storm.await("the map again", 3000, () -> (back.mapHad >= 0) || back.mapReady);
				// the rest may have come before the link broke
				resumed += m.mapHad != 0 ? 1 : 0;
			}
			assertEquals(breaks, resumed, "transfers that went on where they were broken off");
			storm.settle();
			storm.startFromLobby();
			goesOn(storm);
		});
		SCENARIOS.put("the host's map file changes while it is sent, and before the start", storm -> {
			lobby(storm);
			mapIsReadAgain(storm);
			storm.settle();
			final List<Machine> loading = new ArrayList<Machine>();
			for (int i = 1 + storm.random.nextInt(3); i > 0; i--) {
				storm.net.bandwidth(storm.machines.size(), 1000);
				loading.add(storm.comes(null));
			}
			final Machine m = loading.get(0);
			final int until = 5 + storm.random.nextInt(60);
			storm.await("some of the map", 3000, () -> (m.mapPercent >= until) || m.mapReady);
			final int size = (int) storm.map.length();
			for (int i = 0; i < 2; i++) {
				final byte[] changed = map(storm, storm.random.nextBoolean() ? size : size + storm.random.nextInt(100_000));
				if (storm.random.nextBoolean()) {
					java.nio.file.Files.write(storm.map.toPath(), changed);
				}
				else {
					final File next = new File(storm.map.getParentFile(), "next");
					java.nio.file.Files.write(next.toPath(), changed);
					java.nio.file.Files.move(next.toPath(), storm.map.toPath(),
							java.nio.file.StandardCopyOption.REPLACE_EXISTING);
				}
				storm.sleep(storm.random.nextInt(200));
			}
			storm.startFromLobby();
			sameMaps(storm);
			goesOn(storm);
		});
		SCENARIOS.put("a guest has another map of the same name", storm -> {
			lobby(storm);
			final int size = (int) storm.map.length();
			final byte[] other = map(storm, storm.random.nextBoolean() ? size : size - 5000);
			final Machine m = storm.comes(null, prepared -> {
				prepared.ownMaps = new File(storm.map.getParentFile(), "own");
				prepared.downloads = new File(storm.map.getParentFile(), "received");
				for (final File dir : new File[] { prepared.ownMaps, prepared.downloads }) {
					dir.mkdirs();
					try {
						java.nio.file.Files.write(new File(dir, storm.map.getName()).toPath(), other);
					}
					catch (final java.io.IOException e) {
						throw new IllegalStateException(e);
					}
				}
			});
			storm.settle();
			sameMaps(storm);
			org.junit.jupiter.api.Assertions.assertArrayEquals(other,
					java.nio.file.Files.readAllBytes(new File(m.ownMaps, storm.map.getName()).toPath()));
			storm.startFromLobby();
			goesOn(storm);
		});
		SCENARIOS.put("there is no room for the map on a guest's disk", storm -> {
			lobby(storm);
			final File full = new File(storm.map.getParentFile(), "full");
			full.mkdirs();
			final File part = net.warsmash.lan.client.MapDownload.partFile(full,
					new net.warsmash.lan.maps.LanMapIndex(null, null).describe(storm.map));
			// a device on which every write says there is no space; where none can be made, a file that cannot be opened
			if (File.separatorChar == '\\' || new ProcessBuilder("mknod", part.getPath(), "c", "1", "7").redirectErrorStream(true).start().waitFor() != 0) {
				new File(part, "in the way").mkdirs();
			}
			final Machine m = storm.comes(null, prepared -> prepared.downloads = full);
			storm.await("the end for " + m.name, 4000, () -> m.end != null);
			new File(part, "in the way").delete();
			part.delete();
			storm.sleep(s(8));
			storm.settle();
			storm.comes(m);
			storm.settle();
			sameMaps(storm);
			storm.startFromLobby();
			goesOn(storm);
		});
		SCENARIOS.put("eight guests load the map at once", storm -> {
			storm.slots = 9;
			lobby(storm, 1_000_000);
			while (storm.machines.size() < 9) {
				storm.net.bandwidth(storm.machines.size(), 1000 + storm.random.nextInt(4000));
				storm.comes(null);
			}
			storm.settle();
			sameMaps(storm);
			storm.startFromLobby();
			goesOn(storm);
		});
		SCENARIOS.put("a lobby changes while the countdown runs", storm -> {
			lobby(storm);
			storm.everyoneReady();
			for (int i = 0; (i < 30) && storm.present().stream().allMatch(m -> m.setup == null); i++) {
				final Machine owner = storm.owner();
				if (owner != null) {
					for (final Machine other : storm.present()) {
						other.session.client().setReady(true);
					}
					storm.sleep(20);
					owner.session.client().requestStart();
				}
				storm.sleep(storm.random.nextInt(storm.countdownMs));
				lobbyChange(storm, false);
			}
			storm.startFromLobby();
			goesOn(storm);
		});
		SCENARIOS.put("the only guest's network stalls 15 to 35 s", storm -> {
			storm.join(2, 2, 2, 0);
			storm.startAndPlay(40);
			final int ms = s(15 + storm.random.nextInt(20));
			storm.net.stall(1, ms);
			storm.sleep(ms);
			goesOn(storm);
			assertEquals(0, storm.machines.get(1).hostChanges, "it made a game of its own");
		});
		SCENARIOS.put("the only guest loses the host for 18 to 80 s", storm -> {
			storm.join(2, 2, 2, 0);
			storm.startAndPlay(40);
			storm.split = true;
			final int ms = s(18 + storm.random.nextInt(62));
			final long begun = System.nanoTime();
			storm.net.stall(0, ms);
			storm.await("the guest's game", s(16), () -> storm.machines.get(1).hostChanges == 1);
			System.out.println("alone after " + ((System.nanoTime() - begun) / 1_000_000L * LanStorm.SPEED) + " ms");
			storm.sleep(Math.max(0, ms - ((System.nanoTime() - begun) / 1_000_000L)));
			oneGameAgain(storm);
		});
		SCENARIOS.put("a host gives way while its own player is not connected", storm -> {
			storm.join(2, 2, 2, 0);
			storm.startAndPlay(40);
			storm.split = true;
			storm.net.stall(0, s(20));
			storm.machines.get(0).sleepPlayer(s(30));
			storm.await("the guest's game", s(18), () -> storm.machines.get(1).hostChanges == 1);
			storm.await("the end of the first one", s(28), () -> storm.machines.get(0).session.host() == null
					|| (storm.machines.get(0).session.host().wentTo() != null));
			oneGameAgain(storm);
		});
		SCENARIOS.put("a host that became a guest takes the game over again", storm -> {
			storm.join(2, 2, 2, 0);
			storm.startAndPlay(40);
			storm.goOnWithout(true);
			storm.split = true;
			storm.net.stall(0, s(20));
			storm.machines.get(0).sleepPlayer(s(30));
			storm.await("the guest's game", s(18), () -> storm.machines.get(1).hostChanges == 1);
			oneGameAgain(storm);
			final Machine first = storm.machines.get(0);
			final Machine second = storm.machines.get(1);
			storm.await("the first one as a guest", s(20),
					() -> first.session.client().hostId() == second.session.client().participantId());
			second.crash();
			final int step = first.tick;
			storm.await("the game of the first one", s(90), () -> (first.end != null) || (first.tick > (step + 60)));
			assertEquals(null, first.end);
			storm.startAgain(second);
			storm.await("the other one", s(60), () -> storm.oneGame());
			storm.awaitSteps(30, s(60));
			storm.checkOneGame();
		});
		SCENARIOS.put("one that took the game over sleeps, gives way and is alone right then", storm -> {
			storm.join(2, 2, 2, 0);
			storm.startAndPlay(40);
			storm.goOnWithout(true);
			storm.split = true;
			final Machine first = storm.machines.get(0);
			final Machine second = storm.machines.get(1);
			first.crash();
			storm.await("the second one's game", s(80), () -> second.session.host() != null);
			comesBack(storm, 0);
			storm.awaitSteps(30, s(60));
			final net.warsmash.lan.host.LanHost host = second.session.host();
			second.sleep(s(20) + storm.random.nextInt(s(10)));
			storm.await("the first one's game", s(23), () -> first.session.host() != null);
			storm.await("the end of the second one's or one game", s(60), () -> host.hasGivenWay() || storm.oneGame());
			first.crash();
			final int step = second.tick;
			storm.await("the game of the second one", s(90), () -> (second.end != null) || (second.tick > (step + 60)));
			assertEquals(null, second.end);
			comesBack(storm, 0);
			goesOn(storm);
		});
		SCENARIOS.put("the host of two moves, gives way and holds nothing more than before", storm -> {
			storm.join(2, 2, 2, 0);
			storm.startAndPlay(100);
			storm.split = true;
			storm.machines.get(0).move();
			storm.await("one game", s(60), () -> {
				storm.announcementsAreHeard();
				return (storm.machines.get(1).hostChanges > 0) && storm.oneGame();
			});
			goesOn(storm);
			storm.await("empty queues", s(60), () -> storm.machines.stream()
					.allMatch(m -> m.buffers().values().stream().allMatch(n -> n < 60)));
		});
		SCENARIOS.put("one that came back is the host when the former one comes back", storm -> {
			storm.join(3, 2, 2, 0);
			storm.startAndPlay(1000);
			storm.goOnWithout(true);
			storm.machines.get(1).crash();
			storm.startAgain(storm.machines.get(1));
			storm.await("the first one back", s(60), storm::oneGame);
			storm.awaitSteps(30, s(60));
			storm.machines.get(0).crash();
			comesBack(storm, 0);
			goesOn(storm);
			for (final LanStorm.Machine m : storm.machines) {
				if (m.session.host() != null) {
					assertTrue(m.buffers().get("host.checksums") < 20, () -> m.sumsHeld());
				}
			}
		});
		SCENARIOS.put("the only guest starts over as the host gets another address", storm -> {
			storm.join(2, 2, 2, 0);
			storm.startAndPlay(40);
			storm.split = true;
			storm.machines.get(0).move();
			storm.machines.get(1).loseGraphics();
			storm.await("one game", s(60), () -> {
				storm.announcementsAreHeard();
				assertEquals(null, storm.machines.get(1).end);
				return storm.oneGame();
			});
			goesOn(storm);
		});
		SCENARIOS.put("one starts over just as the host's app dies", storm -> {
			storm.join(3, 2, 2, 0);
			storm.startAndPlay(40);
			storm.goOnWithout(true);
			storm.machines.get(0).crash();
			storm.machines.get(1).loseGraphics();
			storm.await("the others in one game", s(80), () -> {
				assertEquals(null, storm.machines.get(1).end);
				return storm.machines.get(2).session.host() != null && !storm.machines.get(1).loading
						&& storm.machines.get(1).session.client().isConnected();
			});
			comesBack(storm, 0);
			goesOn(storm);
		});
		SCENARIOS.put("both players get another address at once", storm -> {
			storm.join(2, 2, 2, 0);
			storm.startAndPlay(40);
			storm.split = true;
			storm.machines.get(0).move();
			storm.machines.get(1).move();
			storm.await("the guest's game", s(80), () -> storm.machines.get(1).hostChanges == 1);
			storm.await("one game", s(60), () -> {
				storm.announcementsAreHeard();
				return storm.oneGame();
			});
			goesOn(storm);
		});
		SCENARIOS.put("the host's app dies while the only guest's device sleeps, and comes back", storm -> {
			storm.join(2, 2, 2, 0);
			storm.startAndPlay(40);
			storm.goOnWithout(true);
			storm.split = true;
			final int ms = s(1 + (29 * storm.random.nextDouble()));
			storm.machines.get(1).sleep(ms);
			storm.sleep(storm.random.nextInt(ms));
			storm.machines.get(0).crash();
			storm.sleep(storm.random.nextInt(s(20)));
			comesBack(storm, 0);
			goesOn(storm);
		});
		SCENARIOS.put("the network falls into two halves for 11 to 80 s", storm -> {
			players(storm, 2, 8);
			storm.startAndPlay(40);
			split(storm, 11, 80);
			oneGameAgain(storm);
		});
		SCENARIOS.put("two halves play on without each other", storm -> {
			players(storm, 4, 8);
			storm.startAndPlay(40);
			storm.goOnWithout(true);
			split(storm, 35, 55);
			storm.goOnWithout(false);
			oneGameAgain(storm);
		});
		SCENARIOS.put("one half has won when the network is whole again", storm -> {
			storm.join(2, 2, 2, 0);
			storm.startAndPlay(40);
			// one of the two has claimed the game and still looks at it when the other could do the same
			// (the guest would have to wait for a minute after it took the game over)
			final int first = 0;
			storm.machines.get(first).votes = true;
			storm.machines.get(first).looksOnMillis = s(60);
			split(storm, 45, 70);
			assertTrue(storm.machines.get(first).won, "the first claim");
			storm.sleep(s(15));
			storm.machines.get(1 - first).votes = true;
			storm.awaitAllEnded(s(160));
			assertEquals(1, storm.machines.stream().filter(m -> m.won).count(), "results recorded");
		});
		SCENARIOS.put("one who was cut off has won over two who play on", storm -> {
			storm.join(3, 2, 2, 0);
			storm.startAndPlay(40);
			final Machine alone = storm.machines.get(0);
			alone.votes = true;
			alone.looksOnMillis = s(60);
			storm.split = true;
			final int ms = s(75 + (15 * storm.random.nextDouble()));
			storm.net.split(java.util.Collections.singleton(0), ms);
			storm.sleep(ms);
			assertTrue(alone.won, "the claim");
			storm.sleep(s(20));
			for (int i = 1; i < 3; i++) {
				final Machine m = storm.machines.get(i);
				final int step = m.tick;
				storm.await(m.name + " plays on", s(20), () -> (m.end != null) || (m.tick > (step + 20)));
				assertTrue((m.end == null) && !m.won && (m.restarts == 0), m.name + " plays on: " + m.end);
			}
		});
		for (final int seconds : new int[] { 10, 60, 300 }) {
			SCENARIOS.put("the host's app in the background for " + seconds + " s", storm -> background(storm, true, seconds, false));
			SCENARIOS.put("a guest's app in the background for " + seconds + " s", storm -> background(storm, false, seconds, false));
			SCENARIOS.put("the host's app frozen for " + seconds + " s", storm -> background(storm, true, seconds, true));
			SCENARIOS.put("a guest's app frozen for " + seconds + " s", storm -> background(storm, false, seconds, true));
		}
		SCENARIOS.put("delay, jitter and loss for everyone", storm -> {
			storm.join(2 + storm.random.nextInt(7), 5 + storm.random.nextInt(15), storm.random.nextInt(15),
					storm.random.nextInt(4) / 100.0);
			storm.startAndPlay(150);
			goesOn(storm);
		});
		SCENARIOS.put("a guest's network stalls 1 to 4 s", storm -> stall(storm, 1, 4));
		SCENARIOS.put("a guest's network stalls 5 to 9 s", storm -> stall(storm, 5, 9));
		SCENARIOS.put("a guest's network stalls 11 to 20 s", storm -> stall(storm, 11, 20));
		SCENARIOS.put("the host's network stalls 1 to 4 s", storm -> {
			players(storm, 2, 8);
			storm.startAndPlay(40);
			storm.net.stall(0, s(1 + (3 * storm.random.nextDouble())));
			storm.sleep(s(4));
			goesOn(storm);
		});
		SCENARIOS.put("a guest's link is cut and returns within 4 s", storm -> {
			players(storm, 2, 8);
			storm.startAndPlay(40);
			for (int i = 0; i < 3; i++) {
				storm.net.cut(storm.guest().number, s(4 * storm.random.nextDouble()));
				storm.sleep(s(5 * storm.random.nextDouble()));
			}
			storm.sleep(s(4));
			goesOn(storm);
		});
		SCENARIOS.put("a guest's socket is half open", storm -> {
			players(storm, 2, 8);
			storm.startAndPlay(40);
			storm.net.halfOpen(storm.guest().number);
			storm.sleep(s(6));
			goesOn(storm);
		});
		SCENARIOS.put("one direction of a guest's network fails 1 to 4 s", storm -> {
			players(storm, 2, 8);
			storm.startAndPlay(40);
			final long ms = s(1 + (3 * storm.random.nextDouble()));
			if (storm.random.nextBoolean()) {
				storm.net.mute(storm.guest().number, ms);
			}
			else {
				storm.net.deafen(storm.guest().number, ms);
			}
			storm.sleep(s(4));
			goesOn(storm);
		});
		for (final boolean host : new boolean[] { true, false }) {
			for (final boolean sends : new boolean[] { true, false }) {
				SCENARIOS.put((host ? "the host " : "a guest ") + (sends ? "is not heard" : "hears nothing") + " for 5 s",
						storm -> {
							players(storm, 2, 8);
							storm.startAndPlay(40);
							final int machine = host ? 0 : storm.guest().number;
							if (sends) {
								storm.net.mute(machine, s(5));
							}
							else {
								storm.net.deafen(machine, s(5));
							}
							storm.sleep(s(6));
							goesOn(storm);
							for (final Machine m : storm.machines) {
								assertEquals(0, m.hostChanges, m.name + " has another host");
								assertEquals(0, m.restarts, m.name + " plays the game through again");
							}
						});
			}
		}
		SCENARIOS.put("a guest quits", storm -> {
			players(storm, 3, 8);
			storm.startAndPlay(40);
			storm.guest().quit();
			goesOn(storm);
		});
		SCENARIOS.put("a guest quits while its link is cut", storm -> {
			players(storm, 3, 8);
			storm.startAndPlay(40);
			final Machine m = storm.guest();
			storm.net.cut(m.number, s(1));
			storm.sleep(s(storm.random.nextDouble()));
			m.quit();
			goesOn(storm);
		});
		SCENARIOS.put("a guest's app dies", storm -> {
			players(storm, 3, 8);
			storm.startAndPlay(40);
			storm.guest().crash();
			goesOn(storm);
		});
		SCENARIOS.put("a guest's device goes off", storm -> {
			players(storm, 3, 8);
			storm.startAndPlay(40);
			storm.guest().powerOff();
			goesOn(storm);
		});
		SCENARIOS.put("the host quits", storm -> {
			players(storm, 3, 8);
			storm.startAndPlay(40);
			storm.machines.get(0).quit();
			goesOn(storm);
		});
		SCENARIOS.put("the host quits while a guest's network stalls", storm -> {
			players(storm, 3, 8);
			storm.startAndPlay(40);
			storm.net.stall(storm.guest().number, s(1 + (2 * storm.random.nextDouble())));
			storm.sleep(s(storm.random.nextDouble()));
			storm.machines.get(0).quit();
			storm.sleep(s(3));
			goesOn(storm);
		});
		SCENARIOS.put("the host's app dies", storm -> {
			players(storm, 3, 8);
			storm.startAndPlay(40);
			storm.machines.get(0).crash();
			goesOn(storm);
		});
		SCENARIOS.put("the host's device goes off", storm -> {
			players(storm, 3, 8);
			storm.startAndPlay(40);
			storm.machines.get(0).powerOff();
			goesOn(storm);
		});
		SCENARIOS.put("one host after the other goes", storm -> {
			players(storm, 4, 8);
			storm.startAndPlay(40);
			for (int i = 0; i < 2; i++) {
				if (storm.random.nextBoolean()) {
					storm.machines.get(i).quit();
				}
				else {
					storm.machines.get(i).crash();
				}
				storm.awaitSteps(30, s(90));
			}
			goesOn(storm);
		});
		SCENARIOS.put("a player pauses, a guest's link is cut, another resumes", storm -> {
			players(storm, 3, 8);
			storm.startAndPlay(40);
			final Machine away = storm.guest();
			storm.machines.get(0).pause(true);
			storm.await("the pause", 3000, () -> away.paused);
			storm.net.cut(away.number, s(1.5));
			storm.sleep(s(0.7));
			storm.machines.get(away.number == 1 ? 2 : 1).pause(false);
			goesOn(storm);
		});
		SCENARIOS.put("the player who paused goes", storm -> {
			players(storm, 3, 8);
			storm.startAndPlay(40);
			final Machine m = storm.guest();
			m.pause(true);
			storm.await("the pause", 3000, () -> storm.machines.get(0).paused);
			if (storm.random.nextBoolean()) {
				m.crash();
			}
			else {
				m.quit();
			}
			storm.sleep(s(2));
			storm.machines.get(0).pause(false);
			goesOn(storm);
		});
		SCENARIOS.put("a player pauses more often than allowed", storm -> {
			players(storm, 2, 8);
			storm.startAndPlay(40);
			final Machine m = storm.guest();
			for (int i = 0; i < (LanPlay.PAUSES_PER_PLAYER + 2); i++) {
				final int refused = m.refusedPauses;
				m.pause(true);
				storm.await("pause " + i, 3000, () -> m.paused || (m.refusedPauses > refused));
				storm.sleep(s(0.5));
				storm.machines.get(0).pause(false);
				storm.awaitSteps(10, 3000);
			}
			for (final Machine other : storm.machines) {
				assertEquals(2, other.refusedPauses, other.name);
			}
			goesOn(storm);
		});
		SCENARIOS.put("players ask to save, also in a paused game", storm -> {
			players(storm, 2, 8);
			storm.startAndPlay(40);
			for (final Machine m : storm.machines) {
				m.save();
			}
			storm.awaitSteps(10, 3000);
			final Machine guest = storm.guest();
			guest.pause(true);
			storm.await("the pause", 3000, () -> storm.machines.stream().allMatch(m -> m.paused));
			guest.save();
			storm.machines.get(0).save();
			storm.sleep(s(0.5));
			guest.pause(false);
			goesOn(storm);
		});
		SCENARIOS.put("a guest loses its graphics and plays the game through again", storm -> {
			players(storm, 2, 8);
			storm.startAndPlay(100);
			final Machine m = storm.guest();
			m.loseGraphics();
			storm.await("the new game", 5000, () -> m.inGame && (m.restarts == 1));
			goesOn(storm);
		});
		SCENARIOS.put("a guest loses its graphics in a paused game", storm -> {
			players(storm, 2, 8);
			storm.startAndPlay(100);
			final Machine m = storm.guest();
			storm.machines.get(0).pause(true);
			storm.await("the pause", 3000, () -> m.paused);
			m.loseGraphics();
			storm.await("the new game", 5000, () -> m.inGame && (m.restarts == 1) && m.paused);
			storm.sleep(s(1));
			storm.machines.get(0).pause(false);
			goesOn(storm);
		});
		SCENARIOS.put("a guest falls out of step", storm -> {
			players(storm, 3, 8);
			storm.startAndPlay(60);
			final Machine m = storm.guest();
			m.corrupt();
			storm.await("the new game", 5000, () -> m.inGame && (m.restarts > 0));
			goesOn(storm);
		});
		SCENARIOS.put("a guest falls out of step and its link is cut", storm -> {
			players(storm, 3, 8);
			storm.startAndPlay(60);
			final Machine m = storm.guest();
			m.corrupt();
			storm.await("the order to start over", 5000, () -> m.restarts > 0);
			storm.net.cut(m.number, s(2 * storm.random.nextDouble()));
			storm.sleep(s(2));
			storm.await("the new game", 5000, () -> m.inGame);
			goesOn(storm);
		});
		SCENARIOS.put("a guest's link is cut while the game loads", storm -> {
			players(storm, 2, 8);
			final Machine m = storm.guest();
			loadsSlowly(storm, m);
			storm.start();
			storm.await("the load", 3000, () -> m.loading);
			storm.net.cut(m.number, storm.random.nextInt(100));
			goesOn(storm);
		});
		SCENARIOS.put("a guest loses the only host while the game loads", storm -> {
			storm.join(2, 2, 2, 0);
			for (final Machine m : storm.machines) {
				loadsSlowly(storm, m);
			}
			storm.machines.get(1).votes = true;
			storm.start();
			storm.await("the load", 3000, () -> storm.machines.stream().allMatch(m -> m.loading));
			storm.sleep(storm.random.nextInt(100));
			if (storm.random.nextBoolean()) {
				storm.machines.get(0).crash();
			}
			else {
				storm.machines.get(0).powerOff();
			}
			storm.awaitAllEnded(s(160));
		});
		SCENARIOS.put("the host's app dies while the game loads", storm -> {
			players(storm, 3, 8);
			for (final Machine m : storm.machines) {
				loadsSlowly(storm, m);
			}
			storm.start();
			storm.await("the load", 3000, () -> storm.machines.stream().allMatch(m -> m.loading));
			storm.sleep(storm.random.nextInt(50));
			storm.machines.get(0).crash();
			goesOn(storm);
		});
		SCENARIOS.put("the game is won while a guest's network stalls", storm -> {
			players(storm, 2, 8);
			storm.endsAt = 60;
			storm.startAndPlay(40);
			storm.net.stall(storm.guest().number, s(3 * storm.random.nextDouble()));
			storm.awaitAllEnded(s(80));
		});
		SCENARIOS.put("the only opponent goes", storm -> {
			storm.join(2, 2, 2, 0);
			storm.startAndPlay(40);
			final Machine goes = storm.machines.get(storm.random.nextInt(2));
			for (final Machine m : storm.machines) {
				m.votes = true;
			}
			switch (storm.random.nextInt(3)) {
			case 0:
				goes.quit();
				break;
			case 1:
				goes.crash();
				break;
			default:
				goes.powerOff();
				break;
			}
			storm.awaitAllEnded(s(160));
		});
		SCENARIOS.put("a second and a third game after the end", storm -> {
			players(storm, 2, 8);
			playToTheEnd(storm);
			for (int i = 0; i < 2; i++) {
				final LanStorm next = new LanStorm(storm.random.nextLong());
				try {
					players(next, 2, 8);
					playToTheEnd(next);
				}
				finally {
					next.close();
				}
				storm.failures.addAll(next.failures);
			}
		});
		SCENARIOS.put("everyone quits at the same time", storm -> {
			players(storm, 2, 8);
			storm.startAndPlay(40);
			for (final Machine m : storm.machines) {
				m.quit();
			}
			storm.awaitAllEnded(s(80));
		});
	}

	/** What went wrong in one game of the scenario, null for nothing. */
	private static String play(final String name, final long seed) {
		String wrong = null;
		String story = "";
		try {
			final LanStorm storm = new LanStorm((name.hashCode() * 31L) + seed);
			try {
				SCENARIOS.get(name).play(storm);
			}
			catch (final Throwable t) {
				wrong = String.valueOf(t.getMessage() == null ? t : t.getMessage());
			}
			finally {
				story = storm.story();
				storm.close();
			}
			if (!storm.failures.isEmpty()) {
				wrong = (wrong == null ? "" : wrong + "; ") + storm.failures;
			}
		}
		catch (final Throwable t) {
			wrong = (wrong == null ? "" : wrong + "; ") + t;
		}
		return wrong == null ? null : name + ", seed " + seed + ": " + wrong + "\n" + story;
	}

	/** The open sockets of this process, or -1 where the system does not list them (only Linux has {@code /proc}). */
	private static int openSockets() {
		final File[] files = new File("/proc/self/fd").listFiles();
		if (files == null) {
			return -1;
		}
		int sockets = 0;
		for (final File f : files) {
			try {
				if (java.nio.file.Files.readSymbolicLink(f.toPath()).toString().startsWith("socket:")) {
					sockets++;
				}
			}
			catch (final java.io.IOException e) {
				// closed since the list was made
			}
		}
		return sockets;
	}

	static List<String> networkThreads() {
		final List<String> names = new ArrayList<String>();
		for (final Thread t : Thread.getAllStackTraces().keySet()) {
			if (t.getName().startsWith("lan-") || t.getName().startsWith("sim-")) {
				names.add(t.getName());
			}
		}
		return names;
	}

	@Test
	@Timeout(1200)
	void everyScenarioEndsWellAndLeavesNothingBehind() throws Exception {
		final int runs = Integer.getInteger("lan.storm.runs", 1);
		final long firstSeed = Long.getLong("lan.storm.seed", 1);
		final String only = System.getProperty("lan.storm.only", "");
		final int socketsBefore = openSockets();
		final ExecutorService pool = Executors.newFixedThreadPool(Integer.getInteger("lan.storm.games", 12));
		final Map<String, List<Future<String>>> results = new LinkedHashMap<String, List<Future<String>>>();
		for (final String name : SCENARIOS.keySet()) {
			// half a minute each, at ten times the speed of a game: only when asked for
			if (name.contains(only) && ((runs > 1) || !name.contains("300 s"))) {
				results.put(name, new ArrayList<Future<String>>());
			}
		}
		for (int i = 0; i < runs; i++) {
			final long seed = firstSeed + i;
			for (final Map.Entry<String, List<Future<String>>> e : results.entrySet()) {
				e.getValue().add(pool.submit(() -> play(e.getKey(), seed)));
			}
		}
		final StringBuilder table = new StringBuilder();
		final StringBuilder wrong = new StringBuilder();
		for (final Map.Entry<String, List<Future<String>>> e : results.entrySet()) {
			int failed = 0;
			for (final Future<String> f : e.getValue()) {
				final String w = f.get();
				if (w != null) {
					failed++;
					wrong.append(w).append('\n');
				}
			}
			table.append(String.format("%-65s %4d runs %4d failed%n", e.getKey(), runs, failed));
		}
		pool.shutdown();
		if (runs > 1) {
			System.out.println(table);
		}
		assertTrue(wrong.length() == 0, () -> table + "\n" + wrong);
		final long end = System.nanoTime() + 5_000_000_000L;
		while (!networkThreads().isEmpty() && (System.nanoTime() < end)) {
			Thread.sleep(10);
		}
		assertEquals(new ArrayList<String>(), networkThreads(), "threads left");
		if (socketsBefore < 0) {
			System.out.println("NOT CHECKED: whether sockets are left; this system has no /proc/self/fd");
			return;
		}
		assertTrue(openSockets() <= socketsBefore, "sockets left: " + (openSockets() - socketsBefore));
	}
}
