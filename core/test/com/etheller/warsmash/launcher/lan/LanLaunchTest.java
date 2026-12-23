package com.etheller.warsmash.launcher.lan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Locale;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.launcher.GameResult;
import com.etheller.warsmash.launcher.LaunchRequest;
import com.etheller.warsmash.launcher.MapIssue;

/** A LAN game that is gone is not told as a map that is missing. */
class LanLaunchTest {
	@Test
	void aLostGameIsNoMissingMap() {
		assertNull(LanLaunch.lostGame(true, true));
		for (final boolean connected : new boolean[] { false, true }) {
			final Exception lost = LanLaunch.lostGame(connected, false);
			assertEquals(MapIssue.NONE, MapIssue.ofFailure(lost));
			final GameResult result = new GameResult();
			result.source = LaunchRequest.SOURCE_LAN;
			result.map = "Arena.w3x";
			result.reason = GameResult.describeFailure(lost);
			assertFalse(result.dataFilesProblem(), result.reason);
			assertFalse(result.reason.toLowerCase(Locale.ROOT).contains("map"), result.reason);
		}
	}
}
