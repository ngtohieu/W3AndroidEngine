package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.value.InstructionCodeJassValue;
import com.etheller.warsmash.parsers.jass.ai.AIController;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityTalents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** What a computer player makes of a hero's talents, its equipment places and its backpack. */
class ComputerHeroSystemsTest extends HeroSystemsWorld {
	private static final int HEAD = 0;
	private static final int RING = 4;

	private final List<AIController> players = new ArrayList<>();

	@BeforeEach
	void begin() throws IOException {
		start(new Story() {
			@Override
			String script() {
				return super.script().replace("function main takes",
						"function NoSkill takes nothing returns integer\nreturn 0\nendfunction\nfunction main takes");
			}
		});
		both(played -> {
			final AIController ai = new AIController(played.game, played.game.getGlobalScope(), 0);
			// The hero came after the computer player started.
			TestObjects.set(ai, "unitsSeen", true);
			this.players.add(ai);
		});
	}

	private void learns() {
		for (final AIController ai : this.players) {
			final GlobalScope scope = (GlobalScope) TestObjects
					.get(ai, "globalScope");
			ai.setHeroLevelsFunction(new InstructionCodeJassValue(scope.getUserFunctionInstructionPtr("NoSkill")));
		}
	}

	private void takesItems() {
		for (final AIController ai : this.players) {
			ai.setHeroesTakeItems(true);
		}
	}

	private void think(final int steps) {
		for (int i = 0; i < steps; i++) {
			for (final AIController ai : this.players) {
				ai.update();
			}
			steps(1);
		}
	}

	private CAbilityInventory inventory() {
		return this.hero.getInventoryData();
	}

	private CAbilityTalents talents() {
		return CAbilityTalents.of(this.hero);
	}

	private void points(final int points) {
		both(played -> CAbilityTalents.of(played.unit(HERO, 0, 0)).addPoints(played.unit(HERO, 0, 0), points));
	}

	@Test
	void aHeroTakesATalentForEachPoint() {
		learns();
		think(20);
		assertEquals(-1, talents().getChoice(0));
		points(1);
		think(10);
		assertEquals(0, talents().getChoice(0));
		assertEquals(-1, talents().getChoice(1));
		assertEquals(0, talents().getPoints());
		points(2);
		think(10);
		assertEquals(0, talents().getChoice(1));
		assertEquals(1, talents().getPoints());
	}

	@Test
	void oneWhoseScriptLeavesTheSkillsAloneLeavesTheTalentsToo() {
		points(1);
		think(20);
		assertEquals(-1, talents().getChoice(0));
	}

	@Test
	void aHeroOnItsWayWearsWhatItCarriesOnceItsPlacesAreOpen() {
		takesItems();
		carried("xb01");
		final CItem first = carried("xr01");
		final CItem second = carried("xr01");
		final CItem third = carried("xr01");
		final CItem helmet = carried("xh01");
		think(20);
		assertEquals(1, inventory().getSlot(first));
		level(3);
		both(played -> played.unit(HERO, 0, 0).order(played.game, OrderIds.move, new AbilityPointTarget(X + 900, Y)));
		think(10);
		assertEquals(RING, inventory().getLoadoutSlot(first));
		assertEquals(RING + 1, inventory().getLoadoutSlot(second));
		assertEquals(3, inventory().getSlot(third));
		assertEquals(HEAD, inventory().getLoadoutSlot(helmet));
		assertEquals(OrderIds.move, this.hero.getCurrentOrderId());
	}

	@Test
	void whatIsInTheBackpackComesOutIntoEmptySlots() {
		takesItems();
		carried("xb01");
		final CItem ring = carried("xr01");
		itemOrder(OrderIds.stowItem(7), ring);
		assertEquals(7, inventory().getBackpackPlace(ring));
		think(10);
		assertEquals(1, inventory().getSlot(ring));
		level(3);
		itemOrder(OrderIds.stowItem(7), ring);
		think(10);
		assertEquals(RING, inventory().getLoadoutSlot(ring));
	}

	@Test
	void aHeroWithFullSlotsFetchesAnItemForItsBackpack() {
		takesItems();
		carried("xb01");
		for (int i = 0; i < 5; i++) {
			carried("xr01");
		}
		final CItem lying = item("xr01");
		think(60);
		assertEquals(0, inventory().getBackpackPlace(lying));
	}

	@Test
	void aTomeOfTalentIsReadWhileThereAreTiersLeft() {
		learns();
		takesItems();
		final CItem tome = carried("xt02");
		assertSame(tome, inventory().getItemInSlot(0));
		think(20);
		assertNull(inventory().getItemInSlot(0));
		assertEquals(0, talents().getChoice(0));
		assertEquals(0, talents().getChoice(1));
		assertEquals(0, talents().getPoints());
		final CItem spare = carried("xt02");
		think(20);
		assertSame(spare, inventory().getItemInSlot(0));
		assertTrue(!spare.isDead());
	}
}
