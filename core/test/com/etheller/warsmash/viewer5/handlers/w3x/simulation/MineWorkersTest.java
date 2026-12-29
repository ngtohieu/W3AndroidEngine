package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrame;
import com.etheller.warsmash.viewer5.handlers.w3x.simthread.SimFrameWriter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityCargoHoldEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.cargohold.CAbilityLoad;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityAcolyteHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityOverlayedMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderTargetWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.ResourceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** The workers a frame gives for each gold mine: the viewer's own, inside, on their way there and on their way home. */
class MineWorkersTest {
	private static final War3ID WORKER = War3ID.fromString("x005");
	private static final War3ID CODE = War3ID.fromString("Atst");
	private static final int NEUTRAL = 15;
	private static final float X = 3000;
	private static final float Y = 3000;

	private final StepBenchWorld world = new StepBenchWorld();
	private final CSimulation game = this.world.game;
	private final SimFrame[] frames = { new SimFrame(), new SimFrame() };
	private final SimFrameWriter[] writers = { new SimFrameWriter(null, 0), new SimFrameWriter(null, 1) };
	private int nextHandle = 500000;

	MineWorkersTest() throws IOException {
	}

	/** The workers of the mine in the frame of a player. */
	private int shown(final int player, final CUnit mine) {
		final SimFrame frame = this.frames[player];
		frame.units.clear();
		this.writers[player].write(this.game, frame);
		return frame.units.mineWorkers[frame.units.indexOf(mine.getHandleId(), mine.getCreationSerial())];
	}

	private List<CUnit> workers(final int player, final int count) {
		final List<CUnit> workers = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			workers.add(this.world.unit(WORKER, player, X + 250 + (i * 60), Y + (player * 200)));
		}
		return workers;
	}

	private void order(final List<CUnit> units, final Class<? extends CAbility> ability, final int order,
			final CWidget target) {
		for (final CUnit unit : units) {
			unit.order(this.game, new COrderTargetWidget(unit.getPlayerIndex(),
					unit.getFirstAbilityOfType(ability).getHandleId(), order, target.getHandleId(), false), false);
		}
	}

	private CUnit mineOver(final int player, final CAbilityOverlayedMine ability, final float x) {
		final CUnit mine = this.world.unit(StepBenchWorld.HALL, player, x, Y);
		ability.setParentMine(this.world.unit(StepBenchWorld.MINE, NEUTRAL, x, Y + 2000),
				new CAbilityGoldMine(this.nextHandle++, CODE, CODE, 100000, 1f, 1));
		mine.add(this.game, (CAbility) ability);
		return mine;
	}

	@Test
	void theWorkersOfAnOrdinaryMineAreCountedInsideOnTheWayAndWithGold() {
		this.world.unit(StepBenchWorld.HALL, 0, X + 900, Y);
		this.world.unit(StepBenchWorld.HALL, 1, X + 900, Y + 600);
		final CUnit mine = this.world.unit(StepBenchWorld.MINE, NEUTRAL, X, Y);
		final CUnit other = this.world.unit(StepBenchWorld.MINE, NEUTRAL, X, Y - 1200);
		final CDestructable tree = this.world.tree(X + 1200, Y + 200);
		final List<CUnit> own = workers(0, 6);
		final List<CUnit> theirs = workers(1, 2);
		this.game.update();
		assertEquals(0, shown(0, mine));
		order(own, CAbilityHarvest.class, OrderIds.harvest, mine);
		order(theirs, CAbilityHarvest.class, OrderIds.harvest, mine);
		boolean inside = false;
		boolean walking = false;
		boolean withGold = false;
		for (int step = 0; step < 600; step++) {
			this.game.update();
			assertEquals(6, shown(0, mine), "step " + step);
			assertEquals(2, shown(1, mine), "step " + step);
			assertEquals(0, shown(0, other));
			for (final CUnit worker : own) {
				final CAbilityHarvest harvest = worker.getFirstAbilityOfType(CAbilityHarvest.class);
				final boolean gold = (harvest.getCarriedResourceAmount() > 0)
						&& (harvest.getCarriedResourceType() == ResourceType.GOLD);
				inside |= worker.isHidden();
				withGold |= gold && !worker.isHidden();
				walking |= !gold && !worker.isHidden();
			}
		}
		assertTrue(inside && walking && withGold, inside + " " + walking + " " + withGold);

		int left = 6;
		for (final CUnit worker : own) {
			if (worker.isHidden()) {
				continue;
			}
			// one to the wood, one idle, one dead, one to the other mine
			if (left == 6) {
				order(Collections.singletonList(worker), CAbilityHarvest.class, OrderIds.harvest, tree);
				worker.getFirstAbilityOfType(CAbilityHarvest.class).setCarriedResources(ResourceType.LUMBER, 1);
			}
			else if (left == 5) {
				worker.order(this.game, OrderIds.stop, null);
			}
			else if (left == 4) {
				worker.kill(this.game);
			}
			else if (left == 3) {
				worker.getFirstAbilityOfType(CAbilityHarvest.class).setCarriedResources(ResourceType.GOLD, 0);
				order(Collections.singletonList(worker), CAbilityHarvest.class, OrderIds.harvest, other);
			}
			else {
				break;
			}
			left--;
		}
		assertEquals(2, left);
		assertEquals(2, shown(0, mine));
		assertEquals(1, shown(0, other));
		assertEquals(2, shown(1, mine));
	}

	@Test
	void theAcolytesOfAHauntedMineAreCountedForItsOwnerOnly() {
		final CUnit mine = mineOver(0,
				new CAbilityBlightedGoldMine(this.nextHandle++, CODE, CODE, 10, 1f, 5, 200f), X);
		final List<CUnit> acolytes = workers(0, 3);
		this.game.update();
		for (final CUnit acolyte : acolytes) {
			acolyte.add(this.game,
					(CAbility) new CAbilityAcolyteHarvest(this.nextHandle++, CODE, CODE, 100f, 1f));
		}
		assertEquals(0, shown(0, mine));
		order(acolytes.subList(0, 1), CAbilityAcolyteHarvest.class, OrderIds.acolyteharvest, mine);
		assertEquals(1, shown(0, mine));
		order(acolytes, CAbilityAcolyteHarvest.class, OrderIds.acolyteharvest, mine);
		for (int step = 0; step < 200; step++) {
			this.game.update();
			assertEquals(3, shown(0, mine), "step " + step);
			assertEquals(0, shown(1, mine));
		}
		assertTrue(acolytes.stream().anyMatch(acolyte -> acolyte.getCurrentBehavior().showsWork()));
		// now it is another player's building
		mine.setPlayerIndex(this.game, 1, true);
		assertEquals(0, shown(0, mine));
		assertEquals(0, shown(1, mine));
	}

	private CUnit entangledMine(final int places) {
		final CUnit mine = mineOver(0, new CAbilityEntangledMine(this.nextHandle++, CODE, CODE), X);
		final EnumSet<CTargetType> ground = EnumSet.of(CTargetType.GROUND);
		mine.add(this.game, (CAbility) new CAbilityCargoHoldEntangledMine(this.nextHandle++, CODE, CODE, places, 0.5f, 100f,
				ground));
		mine.add(this.game, (CAbility) new CAbilityLoad(this.nextHandle++, CODE, CODE, 100000f,
				Collections.singleton(WORKER)));
		// this map does not block the ground under a building, beside which a Wisp goes in
		TestObjects.set(mine.getUnitType(), "buildingPathingPixelMap", null);
		return mine;
	}

	@Test
	void aFullEntangledMineSaysThatItTakesNoMoreWisps() {
		final Set<String> errors = new TreeSet<>();
		TestObjects.set(this.game, "commandErrorListener", Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CommandErrorListener.class }, (proxy, method, arguments) -> {
					errors.add(arguments[0] + " " + arguments[1]);
					return null;
				}));
		final CUnit mine = entangledMine(3);
		final List<CUnit> wisps = workers(0, 4);
		TestObjects.set(wisps.get(0).getUnitType(), "cargoSize", 1);
		order(wisps, CAbilityMove.class, OrderIds.smart, mine);
		for (int i = 0; (i < 600) && errors.isEmpty(); i++) {
			this.game.update();
		}
		assertEquals(3, mine.getCargoData().getCargoCount());
		assertEquals(Collections.singleton("0 " + CommandStringErrorKeys.THAT_GOLD_MINE_CANT_SUPPORT_ANY_MORE_WISPS),
				errors);
	}

	@Test
	void theWispsOfAnEntangledMineAreCountedOnTheirWayAndInside() {
		final CUnit mine = entangledMine(5);
		final List<CUnit> wisps = workers(0, 4);
		TestObjects.set(wisps.get(0).getUnitType(), "cargoSize", 1);
		this.game.update();
		assertEquals(0, shown(0, mine));
		order(wisps, CAbilityMove.class, OrderIds.smart, mine);
		assertEquals(4, shown(0, mine));
		int steps = 0;
		while (mine.getCargoData().getCargoCount() < 3) {
			this.game.update();
			assertEquals(4, shown(0, mine), "with " + mine.getCargoData().getCargoCount() + " inside");
			assertEquals(0, shown(1, mine));
			assertTrue(++steps < 600);
		}
		assertTrue(steps > 5);
		final List<CUnit> inside = new ArrayList<>(wisps);
		inside.removeIf(wisp -> !wisp.isHidden());
		wisps.removeAll(inside);
		assertEquals(1, wisps.size());
		wisps.get(0).order(this.game, OrderIds.stop, null);
		assertEquals(3, shown(0, mine));
		inside.get(1).kill(this.game);
		assertEquals(2, shown(0, mine));
		assertEquals(0, shown(1, mine));
	}

	@Test
	void countingMakesNoGarbage() throws IOException {
		final StepBenchWorld busy = new StepBenchWorld(600);
		for (int i = 0; i < 200; i++) {
			busy.step();
		}
		final SimFrame frame = this.frames[0];
		assertEquals(0, AllocatedBytes.perRun(() -> {
			frame.units.clear();
			this.writers[0].write(busy.game, frame);
		}));
	}
}
