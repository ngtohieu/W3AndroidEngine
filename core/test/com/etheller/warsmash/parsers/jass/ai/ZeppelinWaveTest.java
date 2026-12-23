package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHold;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;

/** The computer player's group that flies: what happens when the zeppelin or one of the group is no longer there. */
class ZeppelinWaveTest {
	private static final War3ID ID = War3ID.fromString("nzep");

	/** Notes its orders; the units it cannot load are given. */
	private static final class Zeppelin extends CUnit {
		private final List<String> orders = new ArrayList<>();
		private final Set<AbilityTarget> refused = new HashSet<>();

		Zeppelin() {
			super(1, 0, 0f, 0f, 100f, ID, 0f, 0f, 100, 0f, 0, 270, 522, 0, type());
		}

		@Override
		public boolean order(final CSimulation game, final int orderId, final AbilityTarget target) {
			if (this.refused.contains(target)) {
				return false;
			}
			this.orders.add(orderId == OrderIds.load ? "load " + ((CUnit) target).getHandleId()
					: orderId == OrderIds.unloadall ? "unload" : "other");
			return true;
		}
	}

	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final AIController ai;
	private final Zeppelin zeppelin = new Zeppelin();
	private final CAbilityCargoHold hold = new CAbilityCargoHold(5, ID, ID, 2, 0.5f, 100f, 200f,
			EnumSet.of(CTargetType.GROUND));
	private final CUnit first = member(11);
	private final CUnit second = member(12);
	private final AIController.AIZepWave wave = new AIController.AIZepWave(this.zeppelin, 1000, 1000);

	ZeppelinWaveTest() throws IOException {
		final War3MapWpm wpm = new War3MapWpm(null);
		wpm.getSize()[0] = 100;
		wpm.getSize()[1] = 100;
		wpm.setPathing(new short[100 * 100]);
		TestObjects.set(this.game, "pathingGrid", new PathingGrid(wpm, new float[] { 0, 0 }));
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(TestObjects.allocate(CPlayer.class))));
		this.ai = new AIController(this.game, null, 0);
		this.zeppelin.getAbilities().add(this.hold);
		this.wave.cargo.add(this.first);
		this.wave.cargo.add(this.second);
		this.ai.zepWaves.add(this.wave);
	}

	private static CUnitType type() {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.GROUND));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "cargoSize", 1);
		return type;
	}

	private static CUnit member(final int handleId) {
		return new CUnit(handleId, 0, 0f, 0f, 100f, ID, 0f, 0f, 100, 0f, 0, 270, 522, 0, type());
	}

	private String update() {
		this.zeppelin.orders.clear();
		AIZeppelins.updateZepWaves(this.ai);
		return String.join(", ", this.zeppelin.orders);
	}

	@Test
	void theGroupIsFreeAgainWhenTheZeppelinIsRemoved() {
		TestObjects.set(this.zeppelin, "removedFromGame", true);
		assertEquals("", update());
		assertFalse(AIZeppelins.isAboard(this.ai, this.first));
	}

	@Test
	void theGroupIsFreeAgainWhenTheZeppelinLosesItsHold() {
		for (final boolean flying : new boolean[] { false, true }) {
			this.ai.zepWaves.clear();
			this.ai.zepWaves.add(this.wave);
			this.wave.flying = flying;
			this.zeppelin.getAbilities().clear();
			assertEquals("", update());
			assertFalse(AIZeppelins.isAboard(this.ai, this.first));
		}
	}

	@Test
	void whoCannotGoAboardIsLeftBehind() {
		assertEquals("load 11", update());
		this.zeppelin.refused.add(this.first);
		assertEquals("", update());
		assertFalse(AIZeppelins.isAboard(this.ai, this.first));
		assertEquals("load 12", update());
		this.hold.addUnit(this.zeppelin, this.second);
		assertEquals("unload", update());
	}

	@Test
	void whoFindsNoRoomIsLeftBehind() {
		this.hold.addUnit(this.zeppelin, member(21));
		this.hold.addUnit(this.zeppelin, this.first);
		assertEquals("", update());
		assertTrue(AIZeppelins.isAboard(this.ai, this.first));
		assertFalse(AIZeppelins.isAboard(this.ai, this.second));
		assertEquals("unload", update());
	}

	@Test
	void aHexedZeppelinKeepsItsGroup() {
		TestObjects.set(this.hold, "disabled", (byte) 1);
		assertTrue(((CAbility) this.hold).isDisabled());
		this.zeppelin.refused.add(this.first);
		assertEquals("", update());
		assertTrue(AIZeppelins.isAboard(this.ai, this.first));
		TestObjects.set(this.hold, "disabled", (byte) 0);
		this.zeppelin.refused.clear();
		assertEquals("load 11", update());
	}

	@Test
	void aZeppelinPausedByAScriptKeepsItsGroup() {
		TestObjects.set(this.zeppelin, "scriptPaused", true);
		TestObjects.set(this.zeppelin, "paused", true);
		this.zeppelin.refused.add(this.first);
		assertEquals("", update());
		assertTrue(AIZeppelins.isAboard(this.ai, this.first));
		TestObjects.set(this.zeppelin, "scriptPaused", false);
		TestObjects.set(this.zeppelin, "paused", false);
		this.zeppelin.refused.clear();
		assertEquals("load 11", update());
	}
}
