package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.badlogic.gdx.math.Rectangle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CPrimaryAttribute;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;

/** A unit that comes back by itself: it goes on being its player's, whatever happens to it while it is down. */
class ReincarnationTest extends CorpseTestWorld {
	private static final War3ID HERO = War3ID.fromString("Ofar");
	private static final War3ID SLAYER = War3ID.fromString("Hpal");
	private static final int RISE = 3;

	private enum Kind {
		UNIT(FOOTMAN), HERO(ReincarnationTest.HERO), ANKH(ReincarnationTest.HERO);

		private final War3ID type;

		Kind(final War3ID type) {
			this.type = type;
		}
	}

	private CUnit unit;
	private CUnit slayer;

	@BeforeEach
	void heroes() {
		for (final War3ID id : new War3ID[] { HERO, SLAYER }) {
			final CUnitType type = leavesCorpse(type(id, false, 5, 0, 0));
			TestObjects.set(type, "hero", true);
			TestObjects.set(type, "heroProperNames", new ArrayList<>());
			TestObjects.set(type, "primaryAttribute", CPrimaryAttribute.STRENGTH);
			TestObjects.set(type, "heroAbilityList", new ArrayList<>());
		}
	}

	@Override
	CAbility newAbility(final War3ID id, final int handleId) {
		return new CAbilityInventory(handleId, id, id, true, true, true, true, 6, List.of());
	}

	private CUnit hero(final War3ID type, final int owner, final float x) {
		final CUnit hero = unit(type, owner, x, Y);
		hero.add(this.game, new CAbilityHero(nextId(), List.of()));
		return hero;
	}

	private void start(final Kind kind) throws IOException {
		newGame();
		for (final String table : new String[] { "needHeroXp", "needHeroXpSum" }) {
			TestObjects.set(this.game.getGameplayConstants(), table, new int[] { 1000, 1000, 1000 });
		}
		for (final String table : new String[] { "grantHeroXp", "grantNormalXp" }) {
			TestObjects.set(this.game.getGameplayConstants(), table, new int[] { 40, 40, 40, 40, 40, 40, 40 });
		}
		TestObjects.set(this.game.getGameplayConstants(), "heroExpRange", 1000);
		TestObjects.set(this.game.getGameplayConstants(), "maxHeroLevel", 10);
		this.slayer = hero(SLAYER, OWNER + 1, X + 300);
		this.unit = kind == Kind.UNIT ? unit(FOOTMAN, OWNER, X, Y) : hero(HERO, OWNER, X);
		if (kind == Kind.ANKH) {
			final CItemType type = TestObjects.allocate(CItemType.class);
			TestObjects.set(type, "numberOfCharges", 1);
			final CItem ankh = new CItem(nextId(), 0, 0, 75, War3ID.fromString("ankh"), type);
			ankh.setCharges(1);
			final CAbility ability = shipped("generalPassives", "AIrc", nextId(), EnumSet.noneOf(CTargetType.class), 0, 0, 0, 0,
					RISE + "", "500", "-1");
			ability.setItemAbility(ankh, 0);
			give(this.unit, ability);
		}
		else {
			give(this.unit, shipped("generalPassives", "AOre", nextId(), EnumSet.noneOf(CTargetType.class), 0, 0, 240, 0, RISE + ""));
		}
		run(2);
		assertEquals("", books());
	}

	private void again() throws IOException {
		final int id = this.unit.getHandleId();
		final int slayerId = this.slayer.getHandleId();
		saveAndLoad();
		this.unit = this.game.getUnit(id);
		this.slayer = this.game.getUnit(slayerId);
	}

	private void slay() {
		this.unit.damage(this.game, this.slayer, new CGenericDamageFlags(true, false), CAttackType.NORMAL, CDamageType.NORMAL,
				null, 100000);
	}

	private int found(final CUnit wanted) {
		final int[] count = new int[1];
		this.game.getWorldCollision().enumUnitsOrCorpsesInRect(new Rectangle(0, 0, SIZE, SIZE), (unit) -> {
			count[0] += unit == wanted ? 1 : 0;
			return false;
		});
		return count[0];
	}

	private void assertRisen(final String when) {
		assertFalse(this.unit.isDead(), when);
		assertFalse(this.unit.isFalseDeath(), when);
		assertEquals(1, found(this.unit), when);
		assertEquals(FOOD, this.unit.getFoodUsed(), when);
		assertEquals("", books(), when);
	}

	/** Down, it belongs to its player still; it comes back once, without orders and buffs, and dies the second time. */
	@ParameterizedTest
	@EnumSource(Kind.class)
	void comesBackOnce(final Kind kind) throws IOException {
		for (final int loadedAt : new int[] { -1, 0, 1, 30, RISE * SECOND - 1 }) {
			final String when = kind + " loaded at " + loadedAt;
			start(kind);
			this.unit.add(this.game, new CBuffStun(nextId(), SLAYER, 10f));
			assertTrue(this.unit.order(this.game, OrderIds.move, new AbilityPointTarget(X, Y + 900)));
			this.unit.order(this.game, OrderIds.move, new AbilityPointTarget(X, Y), true);
			run(5);
			slay();
			assertTrue(this.unit.isDead() && this.unit.isFalseDeath(), when);
			assertEquals(0, this.slayer.getHeroData().getXp(), when);
			assertEquals(0, this.unit.getOrderQueue().size(), when);
			assertEquals(null, this.unit.getFirstAbilityOfType(CBuffStun.class), when);
			for (int step = 0; step < ((RISE * SECOND) + 3); step++) {
				if (step == loadedAt) {
					again();
				}
				if (this.unit.isDead()) {
					assertEquals(0, found(this.unit), when);
					this.unit.kill(this.game);
				}
				assertEquals("", books(), when + " step " + step);
				run(1);
			}
			assertRisen(when);
			assertEquals(kind == Kind.ANKH ? 500 : 1000, this.unit.getLife(), 1, when);
			final float x = this.unit.getX();
			run(SECOND);
			assertEquals(x, this.unit.getX(), when);
			slay();
			run(2);
			assertTrue(this.unit.isDead() && !this.unit.isFalseDeath(), when);
			assertEquals(40, this.slayer.getHeroData().getXp(), when);
			assertEquals("", books(), when);
			run((RISE * SECOND) + GONE);
			assertEquals(kind == Kind.UNIT, this.unit.isRemovedFromGame(), when);
			assertTrue(this.unit.isDead(), when);
		}
	}

	private enum Meanwhile {
		REMOVED, GIVEN, TYPE_CHANGED, RESURRECTED, REVIVED, REVIVED_AND_SLAIN
	}

	@ParameterizedTest
	@EnumSource(Meanwhile.class)
	void whatAScriptDoesWhileItIsDownStays(final Meanwhile meanwhile) throws IOException {
		for (final Kind kind : Kind.values()) {
			for (final int step : new int[] { 0, 1, 20, (RISE * SECOND) - 1 }) {
				for (final boolean loaded : new boolean[] { false, true }) {
					final String when = meanwhile + " " + kind + " at " + step + (loaded ? " loaded" : "");
					if ((kind == Kind.UNIT) && meanwhile.name().startsWith("REVIVED")) {
						continue;
					}
					start(kind);
					slay();
					run(step);
					switch (meanwhile) {
					case REMOVED:
						this.game.removeUnit(this.unit);
						break;
					case GIVEN:
						this.unit.changeOwner(this.game, OWNER + 1, true);
						break;
					case TYPE_CHANGED:
						this.unit.setTypeId(this.game, kind == Kind.UNIT ? KNIGHT : SLAYER, true);
						break;
					case RESURRECTED:
						this.unit.resurrect(this.game);
						this.unit.setLife(this.game, 321);
						assertRisen(when);
						break;
					default:
						this.unit.reviveHeroAtPoint(this.game, X + 700, Y, false);
						assertRisen(when);
						this.unit.setLife(this.game, 321);
						break;
					}
					if (loaded && (meanwhile != Meanwhile.REMOVED)) {
						again();
					}
					run(2);
					if (meanwhile == Meanwhile.REVIVED_AND_SLAIN) {
						final CAbility ability = this.unit.getAbilities().stream()
								.filter(a -> !(a instanceof CAbilityHero)).reduce((a, b) -> b).get();
						this.unit.remove(this.game, ability);
						slay();
						assertFalse(this.unit.isFalseDeath(), when);
					}
					assertEquals("", books(), when);
					run((RISE * SECOND) + 5);
					assertEquals("", books(), when);
					if (meanwhile == Meanwhile.REMOVED) {
						assertEquals(0, found(this.unit), when);
						assertTrue(this.unit.isDead(), when);
					}
					else if (meanwhile == Meanwhile.REVIVED_AND_SLAIN) {
						assertTrue(this.unit.isDead(), when);
					}
					else {
						assertRisen(when);
						if ((meanwhile == Meanwhile.RESURRECTED) || (meanwhile == Meanwhile.REVIVED)) {
							assertEquals(321, this.unit.getLife(), when);
						}
						this.unit.kill(this.game);
						if (this.unit.isFalseDeath()) {
							run((RISE * SECOND) + 5);
							this.unit.kill(this.game);
						}
						run(2);
						assertTrue(this.unit.isDead() || (kind != Kind.ANKH), when);
						assertEquals("", books(), when);
					}
				}
			}
		}
	}
}
