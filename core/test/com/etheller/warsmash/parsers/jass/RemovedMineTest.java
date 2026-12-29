package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityBlightedGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityOverlayedMine;

/** What a script that removes a mine standing on a gold mine leaves behind. */
class RemovedMineTest {
	private static final War3ID BUILDING = War3ID.fromString("x0b1");
	private static final War3ID ID = War3ID.fromString("Atst");

	private NativeTestWorld world;
	private CUnit below;
	private CUnit above;

	private void mine(final boolean haunted) throws Exception {
		this.world = new NativeTestWorld();
		this.below = this.world.game.createUnit(BUILDING, 15, 1024, 1024, 270);
		final CAbilityGoldMine gold = new CAbilityGoldMine(handleId(), ID, ID, 12500, 1f, 1);
		this.below.add(this.world.game, (CAbility) gold);
		this.above = this.world.game.createUnit(BUILDING, 0, 1024, 1024, 270);
		final CAbilityOverlayedMine overlay = haunted
				? new CAbilityBlightedGoldMine(handleId(), ID, ID, 10, 1f, 5, 200f)
				: new CAbilityEntangledMine(handleId(), ID, ID);
		overlay.setParentMine(this.below, gold);
		this.above.add(this.world.game, (CAbility) overlay);
		this.below.setHidden(true);
		this.below.setPaused(true, this.world.game);
		this.world.game.update();
	}

	private int handleId() {
		return this.world.game.getHandleIdAllocator().createHandleId();
	}

	private void remove() {
		this.world.program.getJassNativeManager().getUndeclaredNative("RemoveUnit").call(
				List.of(StagedNatives.value(this.above)), this.world.program.getGlobalScope(), TriggerExecutionScope.EMPTY);
		this.world.game.update();
		this.world.game.update();
		assertTrue(this.above.isRemovedFromGame());
	}

	@Test
	void aRemovedHauntedMineLeavesNoGoldMine() throws Exception {
		mine(true);
		remove();
		assertTrue(this.below.isRemovedFromGame());
		assertFalse(this.world.game.getUnits().contains(this.below));
	}

	@Test
	void aRemovedUnfinishedHauntedMineLeavesItsGoldMine() throws Exception {
		mine(true);
		this.above.setConstructing(true);
		remove();
		assertFalse(this.below.isRemovedFromGame());
		assertFalse(this.below.isHidden());
		assertEquals(12500, this.below.getGoldMineData().getGold());
	}

	@Test
	void aHauntedMineThatDiesLeavesItsGoldMine() throws Exception {
		mine(true);
		this.above.kill(this.world.game);
		// the corpse
		remove();
		assertFalse(this.below.isRemovedFromGame());
		assertFalse(this.below.isHidden());
		assertEquals(12500, this.below.getGoldMineData().getGold());
	}

	@Test
	void aRemovedEntangledMineLeavesItsGoldMine() throws Exception {
		mine(false);
		remove();
		assertFalse(this.below.isRemovedFromGame());
		assertFalse(this.below.isHidden());
	}
}
