package com.etheller.warsmash.viewer5.handlers.w3x.simulation.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3iFlags;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CMapFlag;

/** The map flags a map starts with, by the forces setting of its map information. */
class MapFlagsFromMapInfoTest {
	private static final int LOCK_ALLIANCE_CHANGES = 1024;
	private static final int LOCK_RANDOM_SEED = 32768;
	private static final int CUSTOM_FORCES = 1048576;

	/** The ids of the flags that are set, of all a script can name. */
	private static Set<Integer> flagsOf(final long mapInfoFlags) throws Exception {
		final War3MapW3i mapInfo = new War3MapW3i(null);
		TestObjects.set(mapInfo, "flags", mapInfoFlags);
		final War3MapConfig config = new War3MapConfig(28);
		config.applyMapInformation(mapInfo);
		final Set<Integer> set = new TreeSet<>();
		for (int bit = 0; bit <= 20; bit++) {
			final CMapFlag flag = CMapFlag.getById(1 << bit);
			if ((flag != null) && config.isMapFlagSet(flag)) {
				set.add(1 << bit);
			}
		}
		return set;
	}

	@Test
	void withoutCustomForcesOnlyTheRandomSeedIsLocked() throws Exception {
		assertEquals(Set.of(LOCK_RANDOM_SEED), flagsOf(0));
		assertEquals(Set.of(LOCK_RANDOM_SEED), flagsOf(0xFFFFL & ~War3MapW3iFlags.USE_CUSTOM_FORCES));
	}

	@Test
	void customForcesSetTwoFlagsMore() throws Exception {
		assertEquals(Set.of(LOCK_ALLIANCE_CHANGES, LOCK_RANDOM_SEED, CUSTOM_FORCES),
				flagsOf(War3MapW3iFlags.USE_CUSTOM_FORCES));
	}

	@Test
	void theFlagIsTheLastConstant() {
		final CMapFlag flag = CMapFlag.getById(CUSTOM_FORCES);
		assertNotNull(flag);
		assertEquals(CMapFlag.VALUES.length - 1, flag.ordinal());
		assertEquals(CUSTOM_FORCES, flag.getHandleId());
		assertEquals(CMapFlag.MAP_RELOADED.ordinal() + 1, flag.ordinal());
	}
}
