package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;

class CGameplayConstantsMiscKeysTest {
	private static CGameplayConstants constants(final String misc) {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try {
			table.readTXT(new ByteArrayInputStream(("[Misc]\n" + misc).getBytes(StandardCharsets.UTF_8)), true);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
		return new CGameplayConstants(table);
	}

	@Test
	void keysTheGameDoesNotSetKeepTheStockBehavior() {
		final CGameplayConstants stock = constants("ReactionDelay=0.25\nEtherealHealBonus=1.66\n");
		assertTrue(stock.isItemStackingEnabled());
		assertFalse(stock.isDisplayBuildingStatus());
		assertFalse(stock.isIllusionsBestowAuras());
		assertTrue(stock.isIllusionsCanRestoreLife());
		assertFalse(stock.isAnimatedUnitsBestowAuras());
		assertFalse(stock.isMoveSpeedBonusesStack());
		assertTrue(stock.isMassTeleportCluster());
		assertEquals(0.25f, stock.getReactionDelay(), 1e-6f);
		assertEquals(1.66f, stock.getEtherealHealBonus(), 1e-6f);
	}

	@Test
	void aMapsConstantsOverrideThem() {
		final CGameplayConstants map = constants("ReactionDelay=5\nEtherealHealBonus=3\nItemStackingEnabled=0\n"
				+ "DisplayBuildingStatus=1\nIllusionsBestowAuras=1\nIllusionsCanRestoreLife=0\nAnimatedUnitsBestowAuras=1\nMoveSpeedBonusesStack=1\n"
				+ "MassTeleportCluster=0\n");
		assertFalse(map.isItemStackingEnabled());
		assertTrue(map.isDisplayBuildingStatus());
		assertTrue(map.isIllusionsBestowAuras());
		assertFalse(map.isIllusionsCanRestoreLife());
		assertTrue(map.isAnimatedUnitsBestowAuras());
		assertTrue(map.isMoveSpeedBonusesStack());
		assertFalse(map.isMassTeleportCluster());
		assertEquals(5f, map.getReactionDelay(), 1e-6f);
		assertEquals(3f, map.getEtherealHealBonus(), 1e-6f);
	}
}
