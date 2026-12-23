package net.warsmash.lan;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.RandomAccessFile;
import java.security.SecureRandom;
import java.util.List;

import org.junit.jupiter.api.Test;

import net.warsmash.lan.protocol.LanData.CmdEntry;
import net.warsmash.lan.protocol.LanData.PresenceEntry;
import net.warsmash.lan.protocol.LanData.TurnData;
import net.warsmash.lan.protocol.LanMessages;
import net.warsmash.lan.protocol.LanProtocol;
import net.warsmash.lan.protocol.LanProtocolException;
import net.warsmash.lan.protocol.SampleMessages;

class TurnArchiveTest {
	private static File temp() throws Exception {
		final File f = File.createTempFile("lan-turns", ".bin");
		f.deleteOnExit();
		return f;
	}

	@Test
	void keepsTurnsInOrderInMemory() throws Exception {
		final TurnArchive a = new TurnArchive();
		for (int i = 0; i < 50; i++) {
			a.append(SampleMessages.turn(i));
		}
		assertEquals(50, a.size());
		long steps = 0;
		for (int i = 0; i < 50; i++) {
			steps += SampleMessages.turn(i).steps;
		}
		assertEquals(steps, a.totalSteps());
		assertEquals(7, a.get(7).n);
		final List<TurnData> r = a.range(10, 15);
		assertEquals(5, r.size());
		assertEquals(10, r.get(0).n);
		assertEquals(50, a.range(-5, 1000).size());
		assertThrows(LanProtocolException.class, () -> a.append(SampleMessages.turn(51)));
		assertThrows(LanProtocolException.class, () -> a.get(50));
		a.close();
	}

	/** Turns of a game with some large ones, one of them too large for a block. */
	private static TurnData large(final int n) {
		final java.util.Random random = new java.util.Random(n);
		final List<CmdEntry> cmds = new java.util.ArrayList<CmdEntry>();
		for (int i = n == 700 ? 118 : n % 3; i > 0; i--) {
			final byte[] bytes = new byte[n == 700 ? LanProtocol.MAX_COMMAND_BYTES : 300];
			random.nextBytes(bytes);
			cmds.add(new CmdEntry(i % 8, n, bytes));
		}
		return new TurnData(n, 2, cmds, new java.util.ArrayList<PresenceEntry>());
	}

	private static void assertHolds(final TurnArchive a, final int from, final List<TurnData> turns) throws Exception {
		for (int i = 0; i < turns.size(); i++) {
			assertArrayEquals(large(from + i).toBytes(), turns.get(i).toBytes(), "turn " + (from + i));
		}
	}

	@Test
	void packedTurnsAreHeldOnceWithAnotherArchiveWhereBothHaveTheSame() throws Exception {
		final TurnArchive host = new TurnArchive();
		final TurnArchive own = new TurnArchive(() -> host);
		final TurnArchive other = new TurnArchive(() -> host);
		for (int i = 0; i < 3000; i++) {
			host.append(large(i));
			own.append(large(i));
			other.append(i == 1500 ? new TurnData(i, 1, large(i).cmds, large(i).presence) : large(i));
		}
		assertTrue(own.bytes() > 0);
		assertEquals(0, own.bytesBeside(host));
		assertHolds(own, 0, own.range(0, 3000));
		// the part with the turn that differs is its own
		assertTrue(other.bytesBeside(host) > 0 && other.bytesBeside(host) < (other.bytes() / 2));
		assertEquals(1, other.get(1500).steps);
		assertHolds(other, 1501, other.range(1501, 3000));
	}

	@Test
	void packedTurnsAreTheSameAndAreSentFromAnyTurnOn() throws Exception {
		final File f = temp();
		final TurnArchive a = TurnArchive.create(f);
		TurnArchive early = null;
		for (int i = 0; i < 3000; i++) {
			a.append(large(i));
			if (i == 1500) {
				early = a.snapshot();
			}
		}
		assertHolds(a, 0, a.range(0, 3000));
		assertHolds(a, 2999, a.range(2999, 5000));
		for (int i = 2999; i >= 0; i -= 97) {
			assertEquals(i, a.get(i).n);
		}
		for (final int start : new int[] { 0, 1, 699, 700, 701, 1700, 2998 }) {
			int at = start;
			while (at < a.size()) {
				final LanMessages.TurnBlock block = a.block(at);
				final List<TurnData> turns = block == null ? a.range(at, at + 1) : block.unpack();
				assertEquals(at, turns.get(0).n);
				assertHolds(a, at, turns);
				at += turns.size();
			}
			assertEquals(3000, at);
		}
		assertNull(a.block(700));
		assertThrows(LanProtocolException.class, () -> a.block(3000));
		assertEquals(1501, early.size());
		early.append(large(1501));
		assertHolds(early, 0, early.range(0, 1502));
		a.close();
		final TurnArchive b = TurnArchive.recover(f);
		assertEquals(3000, b.size());
		assertHolds(b, 0, b.range(0, 3000));
		b.close();
	}

	/** Whoever holds the first turns of a game gives the same number for them, however its archive came to them. */
	@Test
	void theFirstTurnsAreToldApartFromThoseOfAnotherGame() throws Exception {
		final TurnArchive host = new TurnArchive();
		final TurnArchive player = new TurnArchive(() -> host);
		final TurnArchive other = new TurnArchive(() -> host);
		TurnArchive early = null;
		long digest = host.digest(0);
		for (int i = 0; i < 6000; i++) {
			final TurnData t = large(i);
			host.append(t);
			digest = TurnArchive.digest(digest, t);
			player.append(t);
			other.append(i == 1500 ? new TurnData(i, t.steps + 1, t.cmds, t.presence) : t);
			if (i == 2500) {
				early = host.snapshot();
			}
		}
		assertEquals(digest, host.digest(6000));
		for (final int count : new int[] { 0, 1, 700, 1500, 1501, 2047, 2048, 2049, 5999, 6000 }) {
			assertEquals(host.digest(count), player.digest(count), "" + count);
			assertEquals(count <= 1500, host.digest(count) == other.digest(count), "" + count);
			if (count <= early.size()) {
				assertEquals(host.digest(count), early.digest(count), "" + count);
			}
		}
		assertThrows(LanProtocolException.class, () -> host.digest(6001));
	}

	@Test
	void anHourWithoutOrdersTakesLittle() throws Exception {
		final TurnArchive a = new TurnArchive();
		for (int i = 0; i < 36000; i++) {
			a.append(new TurnData(i, 2, new java.util.ArrayList<CmdEntry>(), new java.util.ArrayList<PresenceEntry>()));
		}
		assertTrue(a.bytes() < 200_000, a.bytes() + " bytes");
		assertEquals(LanProtocol.MAX_BLOCK_TURNS, a.block(0).count());
	}

	@Test
	void diskCopySurvivesAndTruncatedTailIsCut() throws Exception {
		final File f = temp();
		final TurnArchive a = TurnArchive.create(f);
		for (int i = 0; i < 30; i++) {
			a.append(SampleMessages.turn(i));
		}
		a.close();
		final long full = f.length();
		assertTrue(full > 0);

		final TurnArchive b = TurnArchive.recover(f);
		assertEquals(30, b.size());
		long recovered = 0;
		for (int i = 0; i < 30; i++) {
			recovered += SampleMessages.turn(i).steps;
		}
		assertEquals(recovered, b.totalSteps());
		assertArrayEquals(SampleMessages.turn(12).toBytes(), b.get(12).toBytes());
		b.append(SampleMessages.turn(30));
		b.close();

		// a crash in the middle of the last record
		try (RandomAccessFile raf = new RandomAccessFile(f, "rw")) {
			raf.setLength(raf.length() - 5);
		}
		final TurnArchive c = TurnArchive.recover(f);
		assertEquals(30, c.size());
		c.append(SampleMessages.turn(30));
		c.close();
		final TurnArchive d = TurnArchive.recover(f);
		assertEquals(31, d.size());
		d.close();

		// a damaged length in the middle stops recovery there instead of failing
		try (RandomAccessFile raf = new RandomAccessFile(f, "rw")) {
			raf.seek(0);
			raf.writeInt(0x7FFFFFFF);
		}
		final TurnArchive e = TurnArchive.recover(f);
		assertEquals(0, e.size());
		e.close();
		f.delete();
	}

	@Test
	void rejoinKeyRoundTripsThroughTextAndDisk() throws Exception {
		final RejoinKey key = RejoinKey.create(0xFEDCBA9876543210L, new SecureRandom());
		final RejoinKey parsed = RejoinKey.parse(key.serialize());
		assertNotNull(parsed);
		assertEquals(key.gameId, parsed.gameId);
		assertTrue(key.matches(parsed.gameId, parsed.token()));
		assertTrue(!key.matches(parsed.gameId + 1, parsed.token()));
		final byte[] other = parsed.token();
		other[3] ^= 1;
		assertTrue(!key.matches(key.gameId, other));

		final File f = temp();
		key.save(f);
		final RejoinKey loaded = RejoinKey.load(f);
		assertNotNull(loaded);
		assertEquals(key.serialize(), loaded.serialize());
		RejoinKey.delete(f);
		assertNull(RejoinKey.load(f));
	}

	@Test
	void damagedRejoinKeysAreRefused() {
		assertNull(RejoinKey.parse(""));
		assertNull(RejoinKey.parse("zz:00"));
		assertNull(RejoinKey.parse("1:" + "0".repeat(31)));
		assertNull(RejoinKey.parse("1:" + "g".repeat(32)));
		assertNull(RejoinKey.parse(":" + "0".repeat(32)));
	}
}
