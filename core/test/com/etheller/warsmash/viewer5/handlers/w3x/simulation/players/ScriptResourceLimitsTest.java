package com.etheller.warsmash.viewer5.handlers.w3x.simulation.players;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.CBasePlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;

/** The gold and lumber a script sets are held to 0 to 9999999; the other player states are stored as given. */
class ScriptResourceLimitsTest {
	private static CPlayer player() {
		return new CPlayer(null, new float[2], new War3MapConfig(16).getPlayer(0), null);
	}

	private static void assertStores(final CPlayerState state, final int set, final int stored) {
		final CPlayer player = player();
		player.setPlayerState(null, state, 50);
		player.setPlayerState(null, state, set);
		assertEquals(stored, player.getPlayerState(null, state), state + " " + set);

		final CBasePlayer configPlayer = new War3MapConfig(16).getPlayer(0);
		configPlayer.setConfigPlayerState(state, set);
		assertEquals(stored, new CPlayer(null, new float[2], configPlayer, null).getPlayerState(null, state),
				"set by the config function: " + state + " " + set);
	}

	@Test
	void goldAndLumberAreHeldToTheirRange() {
		for (final CPlayerState state : new CPlayerState[] { CPlayerState.RESOURCE_GOLD,
				CPlayerState.RESOURCE_LUMBER }) {
			assertStores(state, -5, 0);
			assertStores(state, Integer.MIN_VALUE, 0);
			assertStores(state, 0, 0);
			assertStores(state, 750, 750);
			assertStores(state, 9999999, 9999999);
			assertStores(state, 10000000, 9999999);
			assertStores(state, Integer.MAX_VALUE, 9999999);
		}
	}

	@Test
	void otherStatesAreStoredAsGiven() {
		for (final CPlayerState state : new CPlayerState[] { CPlayerState.RESOURCE_HERO_TOKENS,
				CPlayerState.GOLD_GATHERED, CPlayerState.LUMBER_GATHERED }) {
			assertStores(state, -5, -5);
			assertStores(state, 10000000, 10000000);
		}
	}

	@Test
	void whatIsPaidAfterANegativeAmountCountsFromZero() {
		final CPlayer player = player();
		player.setPlayerState(null, CPlayerState.RESOURCE_GOLD, 100);
		player.setPlayerState(null, CPlayerState.RESOURCE_GOLD, -100);
		player.addGold(30);
		assertEquals(30, player.getGold());
	}
}
