package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructableType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.ChecksumSteps;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;

/** The checksum of a LAN game names the part of the state that is another one. */
class ChecksumPartsTest {
	private static OldSaveWorld played() throws Exception {
		final OldSaveWorld world = new OldSaveWorld();
		world.play();
		world.game.getGlobalScope().createGlobal("wave", JassType.INTEGER);
		final CDestructable tree = TestObjects.allocate(CDestructable.class);
		final CDestructableType type = TestObjects.allocate(CDestructableType.class);
		TestObjects.set(type, "typeId", War3ID.fromString("xtre"));
		TestObjects.set(tree, "destType", type);
		TestObjects.set(tree, "life", 50f);
		world.game.getDestructables().add(tree);
		return world;
	}

	/** A checksum spread over the steps, of a game that stands still but for its step count. */
	private static ChecksumSteps checksum(final CSimulation game) {
		final ChecksumSteps steps = SimulationChecksum.sliced(60);
		for (int tick = 360; tick < 420; tick++) {
			TestObjects.set(game, "gameTurnTick", tick);
			if (steps.afterStep(game)) {
				assertEquals(360, steps.startTick());
				return steps;
			}
		}
		throw new AssertionError("no checksum");
	}

	private static List<String> different(final ChecksumSteps one, final ChecksumSteps other) {
		final List<String> names = new ArrayList<>();
		for (int i = 0; i < one.parts().length; i++) {
			if (one.parts()[i] != other.parts()[i]) {
				names.add(SimulationChecksum.partNames()[i]);
			}
		}
		return names;
	}

	@Test
	void aChangeInEachPartIsFoundInThatPartAndNoOther() throws Exception {
		final ChecksumSteps same = checksum(played().game);
		final Map<String, Consumer<OldSaveWorld>> changes = new LinkedHashMap<>();
		changes.put("units", w -> {
			final CUnit unit = w.game.getUnits().get(0);
			TestObjects.set(unit, "life", unit.getLife() - 1);
		});
		changes.put("order", w -> Collections.swap(w.game.getUnits(), 0, 1));
		changes.put("players", w -> w.game.getPlayer(0).addGold(1));
		changes.put("items", w -> {
			final CItem item = w.game.getItems().iterator().next();
			item.setCharges(item.getCharges() + 1);
		});
		changes.put("destructables",
				w -> TestObjects.set(w.game.getDestructables().iterator().next(), "life", 49f));
		changes.put("projectiles", w -> w.game.getProjectiles().remove(0));
		changes.put("timers", w -> TestObjects.set(w.game.getActiveTimers().get(0), "engineFireTick",
				w.game.getActiveTimers().get(0).getEngineFireTick() + 1));
		changes.put("random", w -> w.game.getSeededRandom().nextInt());
		changes.put("handles", w -> w.game.getHandleIdAllocator().createId());
		changes.put("pathing", w -> TestObjects.set(w.game.getPathfindingProcessors()[0], "pathfindJobId",
				w.game.getPathfindingProcessors()[0].getPathfindJobId() + 1));
		changes.put("jass",
				w -> w.game.getGlobalScope().getAssignableGlobal("wave").setValue(new IntegerJassValue(4)));
		changes.put("ai", w -> w.ai.get(0).getGlobalScope().getAssignableGlobal("rounds")
				.setValue(new IntegerJassValue(-1)));
		// the last part is the step count itself, which a checksum named by its step cannot differ in
		final List<String> names = new ArrayList<>(changes.keySet());
		names.add("tick");
		assertArrayEquals(SimulationChecksum.partNames(), names.toArray());

		final ChecksumSteps again = checksum(played().game);
		assertEquals(same.value(), again.value(), "two games played the same");
		assertArrayEquals(same.parts(), again.parts());
		for (final Map.Entry<String, Consumer<OldSaveWorld>> change : changes.entrySet()) {
			final OldSaveWorld world = played();
			change.getValue().accept(world);
			final ChecksumSteps other = checksum(world.game);
			// A script may keep the local player in a variable: that alone does not set two games apart.
			assertEquals(!change.getKey().equals("jass"), same.value() != other.value(), change.getKey());
			assertEquals(List.of(change.getKey()), different(same, other));
		}
	}
}
