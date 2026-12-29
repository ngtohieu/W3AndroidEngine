package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/** Ritual Dagger: one undead unit of the hero's own dies, and the friends around the hero heal for a while. */
class RitualDaggerTest extends HeroSystemsWorld {
	private CUnit undead;
	private CUnit friend;
	private CUnit far;
	private CUnit foe;

	@BeforeEach
	void begin() throws IOException {
		start(new Story());
		both(played -> {
			played.place("x0u1", 0, X + 200, Y);
			played.place("x001", 0, X, Y + 200);
			played.place("x001", 0, X, Y + 1500);
			played.place("x001", 1, X, Y - 2500);
		});
		carried("ritd");
		this.undead = this.game.unit("x0u1", 0, 0);
		units();
	}

	private void units() {
		this.friend = this.game.unit("x001", 0, 0);
		this.far = this.game.unit("x001", 0, 1);
		this.foe = this.game.unit("x001", 1, 0);
	}

	private void wound() {
		for (final ContinuedGame played : new ContinuedGame[] { this.game, this.other }) {
			for (final CUnit unit : new CUnit[] { played.unit(HERO, 0, 0), played.unit("x001", 0, 0),
					played.unit("x001", 0, 1), played.unit("x001", 1, 0) }) {
				unit.setLife(played.game, 20);
			}
		}
	}

	private void use(final CUnit target) {
		command(player -> player.issueTargetOrder(this.hero.getHandleId(), this.hero.getInventoryData().getHandleId(),
				OrderIds.itemuse00, target.getHandleId(), false));
		steps(40);
	}

	private static boolean heals(final CUnit unit) {
		return unit.getAbilityByRawcode(War3ID.fromString("BIrl")) != null;
	}

	@Test
	void onlyAnUndeadUnitOfOnesOwn() {
		use(this.friend);
		use(this.hero);
		use(this.foe);
		assertFalse(this.friend.isDead());
		assertFalse(this.hero.isDead());
		assertFalse(this.foe.isDead());
		assertFalse(heals(this.hero));
		use(this.undead);
		assertTrue(this.undead.isDead());
		assertTrue(heals(this.hero));
		assertTrue(heals(this.friend));
		assertFalse(heals(this.far));
		assertFalse(heals(this.undead));
	}

	@Test
	void theFriendsAroundHealOverTheTime() {
		final float regeneration = regeneration();
		use(this.undead);
		wound();
		final float before = this.friend.getLife();
		steps(200);
		assertEquals(10 * (200f / 45), this.friend.getLife() - before - regeneration, 0.1f);
		steps(700);
		assertFalse(heals(this.friend));
	}

	/** What ten seconds bring a unit of itself. */
	private float regeneration() {
		wound();
		final float before = this.friend.getLife();
		steps(200);
		return this.friend.getLife() - before;
	}

	@Test
	void aSavedGameGoesOnHealing() throws IOException {
		use(this.undead);
		wound();
		steps(7);
		saveAndLoad();
		units();
		assertTrue(heals(this.friend));
		steps(900);
		assertFalse(heals(this.friend));
	}
}
