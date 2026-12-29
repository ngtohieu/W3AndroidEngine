package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;

/** A game that the code of v0.6.29-hotfix1 saved (see {@link OldSaveWorld}) goes on with the present code. */
class SavedByHotfixWorldTest {
	private static final Path FILE = Paths.get("test", "com", "etheller", "warsmash", "viewer5", "handlers", "w3x",
			"save", "world-v0.6.29-hotfix1.bin");
	/** What v0.6.29-hotfix1 writes in the header of its saves. */
	private static final int FORMAT = 11;

	private OldSaveWorld world;

	@BeforeEach
	void load() throws IOException {
		this.world = new OldSaveWorld();
		this.world.load(Files.readAllBytes(FILE), FORMAT);
	}

	private static boolean has(final CUnit unit, final String alias) {
		return unit.getAbilityByRawcode(War3ID.fromString(alias)) != null;
	}

	@Test
	void theValuesAreTheSavedOnes() {
		assertEquals(OldSaveWorld.STEPS, this.world.game.getGameTurnTick());
		assertEquals(600, this.world.game.getPlayer(0).getGold());
		assertEquals(460, this.world.game.getPlayer(0).getLumber());
		assertEquals(20, this.world.game.getPlayer(0).getFoodCap());
		assertEquals(700, this.world.game.getPlayer(1).getGold());
		assertEquals(18, this.world.game.getUnits().size());
		assertEquals(3, this.world.game.getItems().size());

		final CUnit hero = this.world.unit(OldSaveWorld.HERO, 0, 0);
		assertEquals(3, hero.getHeroData().getHeroLevel());
		assertEquals(600, hero.getHeroData().getXp());
		assertEquals(1300, hero.getLife(), 0.01f);
		assertEquals(284.697f, hero.getMana(), 0.01f);
		assertTrue(has(hero, "BHds"));
		assertTrue(hero.isInvulnerable());
		final CAbilityInventory inventory = hero.getInventoryData();
		assertEquals(OldSaveWorld.RING, inventory.getItemInSlot(0).getTypeId());
		assertEquals(OldSaveWorld.POTION, inventory.getItemInSlot(1).getTypeId());
		assertEquals(2, inventory.getItemInSlot(1).getCharges());

		final CUnit soldier = this.world.unit(OldSaveWorld.SOLDIER, 0, 1);
		assertEquals(276.63f, soldier.getLife(), 0.01f);
		assertTrue(has(soldier, "Bblo"));
		assertTrue(has(soldier, "Bslo"));
		assertTrue(has(this.world.unit(OldSaveWorld.SHAMAN, 0, 0), "BNms"));
		assertTrue(this.world.unit(OldSaveWorld.WEAKLING, 1, 0).isDead());

		final CUnit barracks = this.world.unit(OldSaveWorld.BARRACKS, 0, 0);
		assertEquals(OldSaveWorld.SOLDIER, barracks.getBuildQueue()[0]);
		assertEquals(OldSaveWorld.ARCHER, barracks.getBuildQueue()[1]);
		assertEquals(14.95f, barracks.getConstructionProgress(), 0.01f);
		assertEquals(OldSaveWorld.UPGRADE, this.world.unit(OldSaveWorld.BARRACKS, 0, 1).getBuildQueue()[0]);
		final CUnit tower = this.world.unit(OldSaveWorld.TOWER, 0, 0);
		assertTrue(tower.isConstructing());
		assertEquals(14.3f, tower.getConstructionProgress(), 0.01f);
		assertEquals(178.7f, tower.getLife(), 0.01f);
	}

	/** The save has no list of them either; the computer players would find nobody to creep. */
	@Test
	void itsCreepsAreInCampsAgain() {
		assertNull(TestObjects.get(this.world.game, "wayGates"), "looked for when a search asks for them");
		assertEquals(1, this.world.game.creepCamps().size());
		this.world.step(3);
		assertEquals(1, this.world.game.creepCamps().size());
	}

	/** The save has no places of units: they come from the order the units were made in. */
	@Test
	void itsUnitsHavePlacesForTheOrderOfGroups() {
		final List<Integer> slots = new ArrayList<>();
		for (final CUnit unit : this.world.game.getUnitsIncludingNew()) {
			slots.add(unit.getSlot());
		}
		assertEquals(slots.size(), new HashSet<>(slots).size());
		assertFalse(slots.contains(0));

		final CUnit gone = this.world.unit(OldSaveWorld.SOLDIER, 0, 0);
		this.world.game.removeUnit(gone);
		this.world.step(2);
		final CUnit next = this.world.game.createUnit(OldSaveWorld.ARCHER, 0, 500, 500, 0);
		assertEquals(gone.getSlot(), next.getSlot());
		assertEquals(Collections.min(slots) - 1,
				this.world.game.createUnit(OldSaveWorld.ARCHER, 0, 500, 500, 0).getSlot());
	}

	@Test
	void theGameGoesOn() {
		final CUnit hero = this.world.unit(OldSaveWorld.HERO, 0, 0);
		final CUnit walker = this.world.unit(OldSaveWorld.SOLDIER, 0, 0);
		final CUnit summoned = this.world.unit(OldSaveWorld.SOLDIER, 0, 2);
		final CUnit victim = this.world.unit(OldSaveWorld.MAGE, 1, 0);
		final CUnit fighter = this.world.unit(OldSaveWorld.SOLDIER, 1, 0);
		final CUnit workshop = this.world.unit(OldSaveWorld.BARRACKS, 0, 1);
		final CUnit tower = this.world.unit(OldSaveWorld.TOWER, 0, 0);
		final float walkerY = walker.getY();
		final float fighterLife = fighter.getLife();
		final int scriptRounds = this.world.scriptRounds();

		// The wave of the Blizzard that was cut short, then the bolt that was in the air.
		this.world.step(20);
		assertEquals(570, victim.getLife(), 1f);
		assertTrue(walker.getY() > walkerY);
		this.world.step(40);
		assertEquals(470, victim.getLife(), 1f);
		assertTrue(has(victim, "BPSE"));
		assertTrue(fighter.getLife() < fighterLife);

		this.world.step(540);
		assertFalse(has(victim, "BPSE"));
		assertNull(hero.getAbilityByRawcode(War3ID.fromString("BHds")));
		assertFalse(hero.isInvulnerable());
		assertNotNull(this.world.unit(OldSaveWorld.ARCHER, 0, 1));
		assertEquals(4, this.world.game.getPlayer(0).getFoodUsed());
		assertEquals(44.95f, workshop.getConstructionProgress(), 0.01f);
		assertEquals(44.3f, tower.getConstructionProgress(), 0.01f);
		assertEquals(scriptRounds + 30, this.world.scriptRounds(), 1);

		this.world.step(400);
		assertFalse(tower.isConstructing());
		assertEquals(1, this.world.game.getPlayer(0).getTechtreeUnlocked(OldSaveWorld.UPGRADE));
		assertTrue(summoned.isDead());
		assertEquals(0, TestObjects.get(this.world.ai.get(0), "errors"));
	}

	@Test
	void everyMachineThatLoadsItPlaysTheSame() throws IOException {
		final OldSaveWorld other = new OldSaveWorld();
		other.load(Files.readAllBytes(FILE), FORMAT);
		// The present code's own save of the loaded game is the same game again.
		final OldSaveWorld savedAgain = new OldSaveWorld();
		savedAgain.load(this.world.save(), FORMAT);
		this.world.step(600);
		other.step(600);
		savedAgain.step(600);
		assertEquals(this.world.describe(), other.describe());
		assertEquals(this.world.describe(), savedAgain.describe());
	}
}
