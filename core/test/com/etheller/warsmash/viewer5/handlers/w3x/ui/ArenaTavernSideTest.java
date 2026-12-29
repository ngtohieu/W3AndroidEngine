package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilitySellUnits;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

class ArenaTavernSideTest {
	private static final List<String> FORCES = Arrays.asList("The Sentinel", "The Scourge");

	@Test
	void aTavernNamedAfterASideBelongsToIt() {
		assertEquals(0, ArenaShopWindow.sideOfName(FORCES, "Agility (Sentinel - 1)"));
		assertEquals(1, ArenaShopWindow.sideOfName(FORCES, "Strength (Scourge - 2)"));
	}

	@Test
	void aTavernNamingNoSideOrBothBelongsToNone() {
		assertEquals(-1, ArenaShopWindow.sideOfName(FORCES, "Tavern"));
		assertEquals(-1, ArenaShopWindow.sideOfName(FORCES, "Sentinel and Scourge Tavern"));
		assertEquals(-1, ArenaShopWindow.sideOfName(FORCES, null));
	}

	private static final War3ID GUARD = War3ID.fromString("Hgua");
	private static final War3ID RIDER = War3ID.fromString("Hrid");
	private static final War3ID LICH = War3ID.fromString("Ulic");
	private static final War3ID WOLF = War3ID.fromString("nwlf");
	private static final int[] TWO_AND_TWO = { 0, 0, 1, 1 };

	private final CSimulation game = game();
	private final CAbilitySellUnits first = tavern(GUARD, WOLF);
	private final CAbilitySellUnits second = tavern(RIDER);
	private final CAbilitySellUnits third = tavern(LICH, WOLF);
	private final List<CAbilitySellUnits> taverns = Arrays.asList(this.first, this.second, this.third);

	private static CSimulation game() {
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 4; i++) {
			players.add(new CPlayer(null, new float[2], new War3MapConfigPlayer(i, 4), null));
		}
		TestObjects.set(game, "players", players);
		TestObjects.set(game, "unitData", new CUnitData(null, null, null, null, null, 0, 1) {
			@Override
			public CUnitType getUnitType(final War3ID id) {
				final CUnitType type = TestObjects.allocate(CUnitType.class);
				TestObjects.set(type, "hero", !WOLF.equals(id));
				return type;
			}
		});
		return game;
	}

	private static CAbilitySellUnits tavern(final War3ID... sold) {
		final CAbilitySellUnits tavern = TestObjects.allocate(CAbilitySellUnits.class);
		TestObjects.set(tavern, "unitsSold", new LinkedHashSet<>(Arrays.asList(sold)));
		return tavern;
	}

	private void refuse(final int player, final War3ID... heroes) {
		for (final War3ID hero : heroes) {
			this.game.getPlayer(player).setTechtreeMaxAllowed(hero, 0);
		}
	}

	private int side(final CAbilitySellUnits tavern, final int... forces) {
		return ArenaShopWindow.sideOfOffers(this.game, forces, this.taverns, tavern);
	}

	@Test
	void aTavernTheMapKeepsAnotherSideFromBelongsToTheOneItServes() {
		refuse(0, LICH);
		refuse(1, LICH);
		refuse(2, GUARD, RIDER);
		refuse(3, GUARD, RIDER);
		assertEquals(0, side(this.first, TWO_AND_TWO));
		assertEquals(0, side(this.second, TWO_AND_TWO));
		assertEquals(1, side(this.third, TWO_AND_TWO));
	}

	@Test
	void aTavernOpenToAllBelongsToNone() {
		assertEquals(-1, side(this.first, TWO_AND_TWO));
		refuse(2, GUARD);
		assertEquals(-1, side(this.first, TWO_AND_TWO), "its neighbour may still hire there");
	}

	@Test
	void whoMayHireNoHeroAtAllSaysNothing() {
		refuse(0, LICH);
		refuse(1, GUARD, RIDER, LICH);
		refuse(2, GUARD, RIDER, LICH);
		refuse(3, GUARD, RIDER, LICH);
		assertEquals(-1, side(this.first, TWO_AND_TWO));
	}

	@Test
	void anEmptySlotSaysNothing() {
		refuse(2, GUARD, RIDER);
		assertEquals(0, side(this.first, TWO_AND_TWO[0], -1, 1, -1));
		assertEquals(-1, side(this.first, 0, 0, -1, -1));
	}
}
