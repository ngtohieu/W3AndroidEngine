package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.UiFrameState;

class AllyColorFilterTest {
	private static final int LOCAL_PLAYER = 0;
	private static final int ALLIED_PLAYER = 1;
	private static final int ENEMY_PLAYER = 2;
	private static final int CREEP_PLAYER = 3;

	@Test
	void withoutDataCreepsAreNavyAndEnemiesRed() throws IOException {
		assertDefaultColors(new AllyColorFilter(null));
		assertDefaultColors(new AllyColorFilter(miscData("[Other]", "Field=1")));
	}

	@Test
	void creepsTakeTheirOwnField() throws IOException {
		final AllyColorFilter filter = new AllyColorFilter(miscData("[FogOfWar]", "FogColorEnemy=255,200,10,20",
				"FogColorCreepNormal=255,1,2,3", "FogColorCreepAllied=255,30,40,60"));
		assertMinimapColor(filter, CREEP_PLAYER, 30, 40, 60);
		assertMinimapColor(filter, ENEMY_PLAYER, 200, 10, 20);
	}

	@Test
	void aTableWithoutTheCreepFieldKeepsTheDefault() throws IOException {
		final AllyColorFilter filter = new AllyColorFilter(miscData("[FogOfWar]", "FogColorPlayer=255,255,255,255",
				"FogColorAlly=255,0,255,210", "FogColorEnemy=255,255,0,0"));
		assertDefaultColors(filter);
	}

	@Test
	void theWorldColorOfCreepsIsUnchanged() throws IOException {
		final AllyColorFilter filter = new AllyColorFilter(
				miscData("[FogOfWar]", "FogColorCreepAllied=255,30,40,60"));
		filter.setState(2);
		assertEquals(12, filter.worldColorOfRelation(relation(CREEP_PLAYER), 5));
	}

	@Test
	void withTheFilterOffThereIsNoColor() {
		assertNull(new AllyColorFilter(null).minimapColorOfRelation(relation(CREEP_PLAYER)));
	}

	private static void assertDefaultColors(final AllyColorFilter filter) {
		assertMinimapColor(filter, LOCAL_PLAYER, 255, 255, 255);
		assertMinimapColor(filter, ALLIED_PLAYER, 0, 255, 210);
		assertMinimapColor(filter, ENEMY_PLAYER, 255, 0, 0);
		assertMinimapColor(filter, CREEP_PLAYER, 0, 0, 50);
	}

	private static void assertMinimapColor(final AllyColorFilter filter, final int owner, final int red,
			final int green, final int blue) {
		filter.setState(1);
		assertArrayEquals(new float[] { red / 255f, green / 255f, blue / 255f },
				filter.minimapColorOfRelation(relation(owner)));
	}

	private static int relation(final int owner) {
		final UiFrameState players = new UiFrameState();
		players.neutralAggressiveMask = 1 << CREEP_PLAYER;
		players.alliancePassive[LOCAL_PLAYER] = 1 << ALLIED_PLAYER;
		return AllyColorFilter.relation(players, LOCAL_PLAYER, owner);
	}

	private static DataTable miscData(final String... lines) throws IOException {
		final DataTable table = new DataTable(null);
		table.readTXT(new ByteArrayInputStream(String.join("\n", lines).getBytes(StandardCharsets.UTF_8)), true);
		return table;
	}
}
