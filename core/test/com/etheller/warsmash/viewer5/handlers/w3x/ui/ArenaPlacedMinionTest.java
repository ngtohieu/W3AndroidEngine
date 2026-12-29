package com.etheller.warsmash.viewer5.handlers.w3x.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.utils.IntMap;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.MovementType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CPathPoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderListener;

/** A minion the player has placed somewhere lets the player's own hero walk past. */
class ArenaPlacedMinionTest {
	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final List<CUnit> units = new ArrayList<>();
	private final List<String> given = new ArrayList<>();
	private final CPlayer player = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 2), null);
	private final ArenaMinions minions = new ArenaMinions(new ArenaMinions.Host() {
		@Override
		public CSimulation simulation() {
			return ArenaPlacedMinionTest.this.game;
		}

		@Override
		public CPlayer localPlayer() {
			return ArenaPlacedMinionTest.this.player;
		}

		@Override
		public CPlayerUnitOrderListener orders() {
			return null;
		}

		@Override
		public void held(final Runnable action) {
			action.run();
		}
	});
	private CUnit hero;
	private CUnit placed;

	@BeforeEach
	@SuppressWarnings("unchecked")
	void makeTheUnits() {
		TestObjects.set(this.game, "units", this.units);
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "gameplayConstants", new CGameplayConstants(new DataTable(StringBundle.EMPTY) {
			{
				put("Misc", new Element("Misc", this));
			}
		}));
		this.hero = unit(1, 0, 1000, 1000);
		this.placed = unit(2, 0, 1250, 1010);
		final ArenaMinions.Minion minion = new ArenaMinions.Minion();
		minion.unit = this.placed;
		minion.parked = true;
		((IntMap<ArenaMinions.Minion>) TestObjects.get(this.minions, "minions")).put(2, minion);
		((List<ArenaMinions.Minion>) TestObjects.get(this.minions, "order")).add(minion);
	}

	@SuppressWarnings("unchecked")
	private CUnit unit(final int handleId, final int owner, final float x, final float y) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "dependencyOr", new ArrayList<>());
		TestObjects.set(type, "collisionSize", 16f);
		TestObjects.set(type, "movementType", MovementType.FOOT);
		final CUnit unit = new CUnit(handleId, owner, x, y, 1000f, War3ID.fromString("Atst"), 0f, 0f, 1000, 0f, 0, 270,
				522, 0, type);
		unit.setMoveBehavior(new CBehaviorMove(unit));
		((List<Object>) TestObjects.get(unit, "abilities")).add(new CAbilityMove(handleId + 100));
		stands(unit);
		this.units.add(unit);
		return unit;
	}

	private static void setAt(final CUnit unit, final float x, final float y) {
		TestObjects.set(unit, "x", x);
		TestObjects.set(unit, "y", y);
	}

	private static void stands(final CUnit unit) {
		TestObjects.set(TestObjects.get(unit, "orders"), "currentBehavior", unit.getStopBehavior());
	}

	private static void walks(final CUnit unit, final float x, final float y) {
		final CBehaviorMove move = new CBehaviorMove(unit);
		TestObjects.set(move, "target", new CPathPoint(x, y));
		TestObjects.set(TestObjects.get(unit, "orders"), "currentBehavior", move);
	}

	private List<String> ordersOf(final int thinks) {
		this.given.clear();
		for (int i = 0; i < thinks; i++) {
			TestObjects.set(this.game, "gameTurnTick", this.game.getGameTurnTick() + ArenaMinionRules.THINK_STEPS);
			this.minions.think(this.game, () -> this.hero, 0, 0, new int[0], 0);
			this.minions.giveQueued((CPlayerUnitOrderListener) Proxy.newProxyInstance(getClass().getClassLoader(),
					new Class<?>[] { CPlayerUnitOrderListener.class }, (proxy, method, args) -> {
						this.given.add(method.getName() + " " + args[0] + " " + args[3] + " " + args[4]);
						return null;
					}));
		}
		return this.given;
	}

	@Test
	void itStepsOutOfTheWayOfTheWalkingHeroOnce() {
		walks(this.hero, 2000, 1000);
		assertEquals(List.of("issuePointOrder 2 1250.0 1078.0"), ordersOf(1));
		walks(this.placed, 1250, 1078);
		assertEquals(List.of(), ordersOf(2));
		setAt(this.placed, 1250, 1078);
		stands(this.placed);
		assertEquals(List.of(), ordersOf(5));
	}

	@Test
	void itStaysForAHeroThatStandsOrWalksElsewhere() {
		assertEquals(List.of(), ordersOf(2));
		walks(this.hero, 1000, 2000);
		assertEquals(List.of(), ordersOf(2));
	}

	@Test
	void anAlliedHeroIsNotLetPast() {
		final CUnit ally = unit(3, 1, 1000, 1010);
		setAt(this.hero, 1000, 3000);
		walks(ally, 2000, 1010);
		assertEquals(List.of(), ordersOf(4));
	}

	@Test
	void itGoesToTheSideItAlreadyIsOn() {
		final float[] out = new float[2];
		for (int angle = 0; angle < 360; angle += 15) {
			for (final float beside : new float[] { -40, -1, 1, 40 }) {
				final float facing = (float) Math.toRadians(angle);
				final float x = 500 + (200 * (float) Math.cos(facing)) - (beside * (float) Math.sin(facing));
				final float y = 500 + (200 * (float) Math.sin(facing)) + (beside * (float) Math.cos(facing));
				assertTrue(ArenaFollowSlots.inLane(500, 500, facing, x, y, 32, 16));
				ArenaFollowSlots.besideLane(500, 500, facing, x, y, 32, 16, out);
				assertTrue(!ArenaFollowSlots.inLane(500, 500, facing, out[0], out[1], 32, 16));
				assertEquals(94 - Math.abs(beside), Math.hypot(out[0] - x, out[1] - y), 0.01);
			}
		}
	}
}
