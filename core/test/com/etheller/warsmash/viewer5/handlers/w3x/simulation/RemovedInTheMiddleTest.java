package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityAcolyteHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityWispHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CBuffShadowSight;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.harvest.CBehaviorWispHarvest;

/**
 * A script takes the caster or the target of a spell out of the game (RemoveUnit, no death) while the spell runs: what
 * the undisturbed spell cleans up in the end must not stay on the others or on the map.
 */
@SuppressWarnings("unchecked")
class RemovedInTheMiddleTest extends SpellCastWorld {
	@Test
	void nothingStaysOfASpellWhoseCasterOrTargetIsRemoved() throws Exception {
		final List<String> faults = new ArrayList<>();
		auditAll("removed", (unit, begins) -> {
			if (begins) {
				this.game.removeUnit(unit);
			}
		}, faults, 13, 25, 60);
		assertTrue(faults.isEmpty(), () -> faults.size() + " faults\n" + String.join("\n", faults));
	}

	/** A removal inside the removal of another unit: the meal of a removed ghoul ends, and its corpse goes too. */
	@Test
	void theCorpseARemovedGhoulWasEatingGoesInTheSameStep() throws Exception {
		setUp();
		learn("Acan", true);
		order(this.corpse);
		steps(60);
		assertTrue(this.caster.getCurrentBehavior().isChanneling());
		this.game.removeUnit(this.caster);
		steps(1);
		assertTrue(this.caster.isRemovedFromGame());
		assertTrue(this.corpse.isRemovedFromGame());
	}

	/** A beetle a script removed does not count toward the limit any more: the next one takes no living one's place. */
	@Test
	void aRemovedBeetleGivesItsPlaceBack() throws Exception {
		setUp();
		learn("AUcb", true);
		order(this.corpse);
		steps(60);
		final List<CUnit> beetles = counted();
		assertEquals(2, beetles.size());
		this.game.removeUnit(beetles.get(0));
		steps(1);
		assertEquals(List.of(beetles.get(1)), counted());
	}

	private List<CUnit> counted() {
		final List<CUnit> counted = new ArrayList<>();
		for (final Object value : ((AbilityBuilderAbility) this.ability).getLocalStore().values()) {
			if (value instanceof Queue) {
				for (final CUnit unit : (Queue<CUnit>) value) {
					if (!counted.contains(unit)) {
						counted.add(unit);
					}
				}
			}
		}
		return counted;
	}

	@Test
	void theSightOnAUnitGoesWithIt() throws Exception {
		setUp();
		final int before = sights(OWN);
		this.enemy.add(this.game, new CBuffShadowSight(6000, War3ID.fromString("Bshs"), OWN));
		assertEquals(before + 1, sights(OWN));
		this.game.removeUnit(this.enemy);
		steps(2);
		assertEquals(before, sights(OWN));
	}

	@Test
	void theTreeOfARemovedWispIsFreeAgain() throws Exception {
		setUp();
		final CDestructable tree = TestObjects.allocate(CDestructable.class);
		TestObjects.set(tree, "life", 50f);
		final CAbilityWispHarvest harvest = new CAbilityWispHarvest(6001, War3ID.fromString("Awha"),
				War3ID.fromString("Awha"), 5, 0f, 100f, 8f);
		this.caster.add(this.game, (CAbility) harvest);
		final CBehaviorWispHarvest work = (CBehaviorWispHarvest) TestObjects.get(harvest, "behaviorWispHarvest");
		TestObjects.set(work, "target", tree);
		final Method start = CBehaviorWispHarvest.class.getDeclaredMethod("onStartHarvesting", CSimulation.class);
		start.setAccessible(true);
		start.invoke(work, this.game);
		TestObjects.set(work, "harvesting", true);
		this.caster.orders.currentBehavior = work;
		assertTrue(this.game.isTreeOwned(tree));
		assertTrue(this.shown.containsValue("createSpellEffectOverDestructable"));
		this.caster.onRemove(this.game);
		assertFalse(this.game.isTreeOwned(tree));
		assertFalse(this.shown.containsValue("createSpellEffectOverDestructable"));
	}

	/** A script had taken the harvest from the player before the worker was made, so it never had a work to end. */
	@Test
	void aWorkerWhoseHarvestWasNeverOnCanBeRemoved() throws Exception {
		for (final String id : new String[] { "Awha", "Aaha" }) {
			setUp();
			final War3ID harvest = War3ID.fromString(id);
			this.game.getPlayer(this.caster.getPlayerIndex()).setAbilityEnabled(this.game, harvest, false);
			this.caster.add(this.game, (CAbility) ("Awha".equals(id)
					? new CAbilityWispHarvest(6001, harvest, harvest, 5, 0f, 100f, 8f)
					: new CAbilityAcolyteHarvest(6001, harvest, harvest, 100f, 1f)));
			this.game.removeUnit(this.caster);
			steps(1);
			assertTrue(this.caster.isRemovedFromGame());
		}
	}

	/** The building stands still like one whose builder was sent away, and another worker takes it over. */
	@Test
	void aRemovedBuilderIsNoLongerTheWorkerOfItsBuilding() {
		final WorkerSite site = new WorkerSite(1000, 60, 100, 50);
		site.startConstruction();
		final WorkerSite.Worker builder = site.human(0);
		final WorkerSite.Worker helper = site.human(0);
		builder.buildOwn(site.building);
		site.steps(5);
		helper.repair(site.building);
		site.steps(5);
		assertEquals(builder, site.building.getWorker());
		assertEquals(1, site.building.getPowerWorkers());
		remove(site, builder);
		assertEquals(null, site.building.getWorker());
		remove(site, helper);
		assertEquals(0, site.building.getPowerWorkers());
	}

	private static void remove(final WorkerSite site, final WorkerSite.Worker worker) {
		worker.orders.currentBehavior = worker.current;
		TestObjects.set(site.player, "foodWaiters", new LinkedHashMap<>());
		TestObjects.set(site.game, "unitSlots", new CUnitSlots());
		TestObjects.set(site.game, "worldCollision", new CWorldCollision(new Rectangle(0, 0, 4096, 4096), 64f));
		worker.onRemove(site.game);
	}
}
