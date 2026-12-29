package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;

/** Units of a computer player that have no way to where they belong or to what threatens their town. */
class ShutOutTest {
	private static final int SECOND = 20;
	private static final int UNITS = 20;
	private static final float HEDGE = 9000;

	private AIPlayersWorld world;
	private final List<CUnit> units = new ArrayList<>();

	private void start(final String calls) throws Exception {
		this.world = AIPlayersWorld.withScripts("function main takes nothing returns nothing\ncall SetCampaignAI()\n" + calls
				+ "\nendfunction\n", null);
		for (final CUnit unit : new ArrayList<>(this.world.game.getUnitsIncludingNew())) {
			if (this.world.game.isNeutralAggressive(unit.getPlayerIndex())) {
				this.world.game.removeUnit(unit);
			}
		}
		this.world.hedge(HEDGE);
		for (int i = 0; i < SECOND; i++) {
			this.world.game.update();
		}
	}

	private void make(final float y) {
		for (int i = 0; i < UNITS; i++) {
			this.units.add(this.world.game.createUnit(AIPlayersWorld.id('a', "Foo"), 0, 5950 + ((i % 5) * 80), y + ((i / 5) * 80), 270));
		}
	}

	/** How many orders these units get in so many seconds. */
	private int orders(final int seconds) {
		int orders = 0;
		final COrder[] last = new COrder[UNITS];
		for (int i = 0; i < (seconds * SECOND); i++) {
			this.world.game.update();
			for (int j = 0; j < UNITS; j++) {
				final COrder order = this.units.get(j).getCurrentOrder();
				if ((order != null) && (order != last[j])) {
					orders++;
				}
				last[j] = order;
			}
		}
		return orders;
	}

	/** Sent again and again without a pause the twenty got two to ten orders a second between them. */
	private void giveUpTrying(final int most) throws Exception {
		orders(150);
		final long before = WayGateWaveTest.looked();
		final int orders = orders(60);
		final long looked = WayGateWaveTest.looked() - before;
		assertTrue(orders <= most, "orders " + orders);
		assertTrue(looked < 600_000, "points looked at " + looked);
		for (final CUnit unit : this.units) {
			assertTrue(unit.getY() < HEDGE);
		}
	}

	private void goHomeOnceThereIsAWay() {
		for (final CDestructable tree : new ArrayList<>(this.world.game.getDestructables())) {
			if (Math.abs(tree.getY() - HEDGE) < 1) {
				tree.setLife(this.world.game, 0);
			}
		}
		orders(60);
		for (final CUnit unit : this.units) {
			assertTrue(unit.getY() > HEDGE, "still at " + unit.getY());
		}
	}

	@Test
	void defendersWithNoWayHomeTryLessAndLessOften() throws Exception {
		start("call StopGathering()\ncall SetCaptainHome(3, 6144, 9700)");
		make(8000);
		giveUpTrying(120);
		goHomeOnceThereIsAWay();
	}

	@Test
	void guardsWithNoWayToTheirPlacesTryLessAndLessOften() throws Exception {
		start("call SetCaptainHome(3, 6144, 9700)\nloop\ncall Sleep(2)\ncall ReturnGuardPosts()\nendloop");
		make(8000);
		orders(1);
		for (final CUnit unit : this.units) {
			this.world.ai.get(0).getController().guardPositions.put(unit, new float[] { 6144, 9700 });
		}
		giveUpTrying(120);
	}

	@Test
	void defendersWithNoWayToAThreatTryLessAndLessOften() throws Exception {
		start("call StopGathering()\ncall SetCaptainHome(3, 6144, 7500)");
		make(7600);
		orders(10);
		final AIController ai = this.world.ai.get(0).getController();
		final AITown town = AITowns.getTown(ai, 0);
		this.world.game.getPlayer(1).setAlliance(0, CAllianceType.PASSIVE, true);
		final CUnit threat = this.world.game.createUnit(War3ID.fromString("nzep"), 1, town.getCenterX(),
				town.getCenterY() - 500, 270);
		giveUpTrying(60);
		assertSame(threat, ai.threat);
	}
}
