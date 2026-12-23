package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CIllusions;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/** Three illusions of a hero, and an illusion of one of them, through whatever happens to the hero and to them. */
class HeroIllusionsTest extends HeroTestWorld {
	private enum Act {
		NOTHING, HERO_KILLED, HERO_REMOVED, HERO_GIVEN, HERO_CHANGED, HERO_LEVELLED, HERO_STRIPPED, HERO_ILLUSIONED_WHILE_DEAD,
		IMAGE_KILLED, IMAGE_REMOVED, IMAGE_GIVEN, IMAGE_CHANGED, IMAGE_MADE_A_UNIT_AND_BACK, IMAGE_REVIVED, IMAGE_ORDERED_BACK,
		IMAGE_LEVELLED, ALL_GIVEN_BACK_AND_FORTH
	}

	private int hero;
	private int altar;
	private int victim;
	private final List<Integer> images = new ArrayList<>();
	private final List<Integer> items = new ArrayList<>();

	private int image(final CUnit of) {
		return CIllusions.create(this.game, of, OWNER, X + 60, Y + 60, 0, 1, 1, 8, SKILL).getHandleId();
	}

	private void start() throws IOException {
		newGame();
		this.images.clear();
		this.items.clear();
		final CUnit unit = unit(PALADIN, OWNER, X, Y);
		this.hero = unit.getHandleId();
		this.altar = unit(ALTAR, OWNER, X + 1024, Y).getHandleId();
		this.victim = unit(FOOTMAN, OWNER + 2, X, Y - 100).getHandleId();
		unit.getHeroData().addXp(this.game, unit, 350, false);
		unit.getHeroData().selectHeroSkill(this.game, unit, SKILL);
		for (final int slot : new int[] { 0, 3 }) {
			final CItem item = item(slot == 0 ? PENDANT : POTION, X, Y);
			this.items.add(item.getHandleId());
			unit.getInventoryData().giveItem(this.game, unit, item, slot, false);
		}
		run(1);
		for (int i = 0; i < 3; i++) {
			this.images.add(image(unit));
		}
		this.images.add(image(at(this.images.get(0))));
		run(2);
	}

	/** The hero has its one button, the images have none, and no more items are about than were carried. */
	private String imageBooks() {
		// The items of a hero that was removed are still its own.
		final StringBuilder wrong = new StringBuilder(heroBooks())
				.append(at(this.hero) == null ? "" : itemBooks(this.items));
		int living = 0;
		for (final int id : this.images) {
			final CUnit image = at(id);
			if (image == null) {
				continue;
			}
			living += image.isDead() ? 0 : 1;
			for (int i = 0; i < PLAYERS; i++) {
				if (player(i).getHeroes().contains(image)) {
					wrong.append(" image ").append(id).append(" has a button");
				}
			}
			if (image.getFoodUsed() != 0) {
				wrong.append(" image ").append(id).append(" eats");
			}
			if (image.isDead() && ((image.getHeroData() != null)
					&& (image.getHeroData().isAwaitingRevive() || image.getHeroData().isReviving()))) {
				wrong.append(" image ").append(id).append(" waits");
			}
		}
		if (living == 0) {
			for (final CItem item : this.game.getItems()) {
				if (!this.items.contains(item.getHandleId())) {
					wrong.append(" item ").append(item.getHandleId()).append(" is left over");
				}
			}
		}
		return wrong.toString();
	}

	private void act(final Act act) {
		final CUnit unit = at(this.hero);
		final CUnit image = at(this.images.get(1));
		switch (act) {
		case HERO_KILLED:
			unit.kill(this.game);
			break;
		case HERO_REMOVED:
			this.game.removeUnit(unit);
			break;
		case HERO_GIVEN:
			unit.changeOwner(this.game, OWNER + 1, true);
			break;
		case HERO_CHANGED:
			unit.setTypeId(this.game, SEER, true);
			break;
		case HERO_LEVELLED:
			unit.getHeroData().setHeroLevel(this.game, unit, 8, false);
			break;
		case HERO_STRIPPED:
			unit.getHeroData().stripLevels(this.game, unit, 5);
			break;
		case HERO_ILLUSIONED_WHILE_DEAD:
			unit.kill(this.game);
			this.images.add(image(unit));
			break;
		case IMAGE_KILLED:
			image.kill(this.game);
			break;
		case IMAGE_REMOVED:
			this.game.removeUnit(image);
			break;
		case IMAGE_GIVEN:
			image.changeOwner(this.game, OWNER + 1, true);
			break;
		case IMAGE_CHANGED:
			image.setTypeId(this.game, SEER, true);
			break;
		case IMAGE_MADE_A_UNIT_AND_BACK:
			image.setTypeId(this.game, FOOTMAN, true);
			image.setTypeId(this.game, PALADIN, true);
			break;
		case IMAGE_REVIVED:
			image.kill(this.game);
			script("ResurrectUnit", handle(image));
			assertEquals("", imageBooks());
			image.kill(this.game);
			break;
		case IMAGE_ORDERED_BACK:
			image.kill(this.game);
			assertFalse(at(this.altar).order(this.game, OrderIds.revive, image, false));
			assertFalse(at(this.altar).order(this.game, OrderIds.awaken, image, false));
			break;
		case IMAGE_LEVELLED:
			image.getHeroData().setHeroLevel(this.game, image, 8, false);
			break;
		case ALL_GIVEN_BACK_AND_FORTH:
			for (final int owner : new int[] { OWNER + 1, OWNER }) {
				for (final int id : this.images) {
					at(id).changeOwner(this.game, owner, true);
				}
				unit.changeOwner(this.game, owner, true);
			}
			break;
		default:
			break;
		}
	}

	@ParameterizedTest
	@EnumSource(Act.class)
	void neverASecondButton(final Act act) {
		final List<Executable> cases = new ArrayList<>();
		for (int loaded = 0; loaded < 3; loaded++) {
			final int save = loaded;
			cases.add(() -> check(act, save));
		}
		assertAll(cases);
	}

	private int xp(final int id) {
		return (at(id) == null) || (at(id).getHeroData() == null) ? 0 : at(id).getHeroData().getXp();
	}

	private void check(final Act act, final int loaded) throws IOException {
		final String when = act + " loaded " + loaded;
		start();
		assertEquals("", imageBooks(), when + " before");
		if (loaded == 1) {
			saveAndLoad();
		}
		act(act);
		assertEquals("", imageBooks(), when + " at once");
		if (loaded == 2) {
			run(2);
			saveAndLoad();
		}
		final CUnit victim = at(this.victim);
		run(1);
		final List<Integer> before = new ArrayList<>();
		for (final int id : this.images) {
			before.add(xp(id));
		}
		final boolean learns = (at(this.hero) != null) && !at(this.hero).isDead() && (at(this.hero).getPlayerIndex() == OWNER);
		final int own = learns ? at(this.hero).getHeroData().getXp() : 0;
		victim.damage(this.game, at(this.images.get(0)), new CGenericDamageFlags(true, false), CAttackType.NORMAL,
				CDamageType.NORMAL, null, 100000);
		for (int i = 0; i < before.size(); i++) {
			assertEquals(before.get(i), xp(this.images.get(i)), when);
		}
		if (learns) {
			assertEquals(own + 40, at(this.hero).getHeroData().getXp(), when);
		}
		for (int step = 0; step < 14 * SECOND; step++) {
			run(1);
			assertEquals("", imageBooks(), when + " step " + step);
		}
		for (final int id : this.images) {
			assertNull(at(id), when);
		}
		if (act == Act.HERO_REMOVED) {
			assertNull(at(this.hero), when);
			return;
		}
		if (at(this.hero).isDead()) {
			run(GONE);
			assertTrue(at(this.altar).order(this.game, OrderIds.revive, at(this.hero), false), when);
			run(REVIVAL * SECOND + 2);
		}
		assertFalse(at(this.hero).isDead(), when);
		assertEquals("", imageBooks(), when + " back");
		assertEquals(this.items.get(0), at(this.hero).getInventoryData().getItemInSlot(0).getHandleId(), when);
		assertEquals(this.items.get(1), at(this.hero).getInventoryData().getItemInSlot(3).getHandleId(), when);
	}
}
