package com.etheller.warsmash.lan;

import java.util.List;
import java.util.Locale;

import com.etheller.warsmash.viewer5.handlers.w3x.replay.GameReplays;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;

import net.warsmash.lan.LanGameSetup;
import net.warsmash.lan.protocol.LanData.ChecksumGroup;
import net.warsmash.lan.protocol.LanData.ParticipantInfo;
import net.warsmash.lan.protocol.LanMessages.Desync;
import net.warsmash.lan.protocol.LanProtocol;

/**
 * What is known when the players' games are no longer the same: at which step, whose game differs and in which parts of
 * the state. Every player logs it, so that it is in the session log of each and in the file a problem report makes of
 * it, beside the replay.
 */
final class LanDesyncReport {
	private LanDesyncReport() {
	}

	/** @param setup the start of the game, null when it is not known yet */
	static String text(final Desync desync, final LanGameSetup setup, final int self) {
		final StringBuilder sb = new StringBuilder();
		sb.append("LAN: the players' games differ, found at the checksum of step ").append(desync.tick).append(" (")
				.append(LanRejoin.clock(desync.tick)).append("); there is one every ")
				.append(GameReplays.CHECKSUM_INTERVAL).append(" steps");
		if (setup != null) {
			sb.append("\n  game ").append(Long.toHexString(setup.gameId)).append(", seed ").append(setup.seed)
					.append(", map ").append(setup.map.name).append(" (CRC32 ").append(hex(setup.map.crc32))
					.append("), this is ").append(who(self, setup));
		}
		for (final ChecksumGroup g : desync.groups) {
			sb.append("\n  checksum ").append(hex(g.crc)).append(": ").append(who(g, setup));
		}
		final String[] names = SimulationChecksum.partNames();
		boolean known = false;
		for (int part = 0; part < names.length; part++) {
			if (!differs(desync.groups, part)) {
				continue;
			}
			known = true;
			sb.append("\n  different: ").append(names[part]).append(" (");
			for (int i = 0; i < desync.groups.size(); i++) {
				sb.append(i == 0 ? "" : ", ").append(hex(desync.groups.get(i).parts[part]));
			}
			sb.append(')');
		}
		if (!known) {
			sb.append("\n  which part differs is not known");
		}
		return sb.toString();
	}

	private static boolean differs(final List<ChecksumGroup> groups, final int part) {
		boolean differs = false;
		for (final ChecksumGroup g : groups) {
			if (part >= g.parts.length) {
				return false;
			}
			differs |= g.parts[part] != groups.get(0).parts[part];
		}
		return differs;
	}

	private static String who(final ChecksumGroup group, final LanGameSetup setup) {
		final StringBuilder sb = new StringBuilder();
		for (final int id : group.participants) {
			sb.append(sb.length() == 0 ? "" : ", ").append(who(id, setup));
		}
		return sb.toString();
	}

	/** By the seat, not by the name: the log is shown to others. */
	private static String who(final int id, final LanGameSetup setup) {
		final ParticipantInfo p = setup == null ? null : setup.participant(id);
		return (p == null) || (p.slot == LanProtocol.NO_SLOT) ? "participant " + id : "player " + (p.slot + 1);
	}

	private static String hex(final int value) {
		return String.format(Locale.ROOT, "%08x", value);
	}
}
