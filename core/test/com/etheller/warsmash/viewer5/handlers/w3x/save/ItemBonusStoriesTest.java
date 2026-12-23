package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.inventory.CAbilityInventory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;

/**
 * A hero that got, moved and lost items, gained and lost levels, changed its form and its owner, died and came back, in
 * any order, is worth the same as a hero of that type and level made fresh with the same items.
 */
class ItemBonusStoriesTest {
	private static final String[] GIVES = { "AIab", "AIde", "AIml", "AImm", "AIat", "AIsi", "AIas", "AIrm", "Arel", "AIms",
			"AIva", "AEev", "AIsr", "AIfb", "AIob", "AIcb", "AIpb", "AIlb", "AIzb", "AIsb", "AIdd", "AHad", "AOae", "AUav",
			"AHab", "AUau", "AEar", "AOcr", "AHbh" };
	/** Those take a number, the others a share. */
	private static final Set<String> NUMBERS = Set.of("AIab", "AIde", "AIml", "AImm", "AIat", "AIsi", "Arel", "AIfb",
			"AIob", "AIcb", "AIpb", "AIlb", "AIzb", "AIsb");
	private static final int EVENTS = 25;
	private static final int QUIET = 5 + (EVENTS * 2) + 90;
	/** What runs with the time or belongs to the place. */
	private static final Set<String> NO_BONUS = Set.of("drawnFacing", "drawnTurnVelocity", "drawnFacingTick", "mana",
			"regenTick", "lifeRegenGiven", "lifeAfterRegen", "manaRegenGiven", "manaAfterRegen", "newLifeRegenFrom",
			"newManaRegenFrom");

	private static final class Story extends ContinuedGame.Story {
		private final int seed;

		private Story(final int seed) {
			this.seed = seed;
		}

		@Override
		String units() {
			final String hero = "\nacquire=0\nSTR=22\nAGI=13\nINT=17\nPrimary=STR\nSTRplus=2.7\nAGIplus=1.5\nINTplus=1.7"
					+ "\nPropernames=First\nnameCount=1\nupgrades=Rx01,Rx02,Rx03\nrangeN2=500\ndmgplus2=20\ncool2=2\ndice2=1"
					+ "\nsides2=4\natkType2=normal\nweapTp2=normal\ntargs2=air\n";
			return "[Xh01]\n" + OldSaveWorld.FIGHTER + hero + "abilList=AInv\nmanaN=100\nweapsOn=3\n[Xh02]\n"
					+ OldSaveWorld.FIGHTER + hero + "abilList=AInv\nmanaN=50\nHP=800\ndef=5\nspd=300\nweapsOn=1\ncool1=2\n"
					+ "dmgplus1=30\nsight=1000\n[Xh03]\n" + OldSaveWorld.FIGHTER + hero + "manaN=70\nweapsOn=1\n";
		}

		@Override
		String upgrades() {
			final String upgrade = "\nmaxlevel=3\nlevelcount=3\nclass=x\nrace=human\n";
			return "[Rx01]" + upgrade + "effect1=ratx\nbase1=2\nmod1=2\n[Rx02]" + upgrade
					+ "effect1=rarm\nbase1=2\nmod1=2\neffect2=rhpx\nbase2=50\nmod2=50\n[Rx03]" + upgrade
					+ "effect1=ratd\nbase1=1\nmod1=1\neffect2=rats\nbase2=0.1\nmod2=0.1\n";
		}

		@Override
		String items() {
			final StringBuilder text = new StringBuilder();
			for (int i = 0; i < GIVES.length; i++) {
				text.append('[').append(itemId(i)).append("]\nHP=75\ndroppable=1\nLevel=1\nclass=Permanent\nabilList=")
						.append(GIVES[i]).append((i % 5) == 4 ? "," + GIVES[(i + 7) % 14] : "").append('\n');
			}
			return text.toString();
		}

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder(
					"[AInv]\ncode=AInv\nlevels=1\nDataA1=6\nDataB1=0\nDataC1=1\nDataD1=1\nDataE1=1\n");
			for (int i = 0; i < GIVES.length; i++) {
				text.append('[').append(GIVES[i]).append("]\ncode=").append(GIVES[i]).append("\nlevels=1\nArea1=900\nDur1=3"
						+ "\nHeroDur1=3\nRng1=100\nMissilespeed=500\ntargs1=ground,friend,self,vuln,invu,enemies\nBuffID1=B")
						.append(String.format("%03d", i)).append('\n');
				for (int field = 0; field < 6; field++) {
					text.append("Data").append((char) ('A' + field)).append("1=")
							.append(NUMBERS.contains(GIVES[i]) ? "" + (3 + i + field) : "0." + (1 + field) + (i % 10))
							.append('\n');
				}
			}
			return text.toString();
		}

		private static String itemId(final int index) {
			return "i" + String.format("%03d", index);
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("Xh01", 0, 1000, 1000);
			}
			else if ((step >= 5) && (((step - 5) % 2) == 0) && (((step - 5) / 2) < EVENTS)) {
				happen(game, hero(game), new Random((this.seed * 7919L) + step));
			}
		}

		private static void happen(final ContinuedGame game, final CUnit hero, final Random random) {
			random.nextInt();
			final CAbilityInventory inventory = hero.getInventoryData();
			final int slot = random.nextInt(6);
			final int choice = random.nextInt(6);
			switch (random.nextInt(14)) {
			case 6:
			case 7:
				if ((inventory != null) && (inventory.getItemInSlot(slot) != null)) {
					final CItem item = inventory.getItemInSlot(slot);
					inventory.dropItem(game.game, hero, slot, 1100, 1000, false);
					game.game.removeItem(item);
				}
				break;
			case 8:
				if ((inventory != null) && (inventory.getItemInSlot(slot) != null)) {
					inventory.moveItemToSlot(inventory.getItemInSlot(slot), choice);
				}
				break;
			case 9:
				hero.getHeroData().setHeroLevel(game.game, hero, hero.getHeroData().getHeroLevel() + 1 + (slot / 3), false);
				break;
			case 10:
				if (hero.getHeroData().getHeroLevel() > 2) {
					hero.getHeroData().stripLevels(game.game, hero, 1);
				}
				break;
			case 11:
			case 12:
				hero.setTypeId(game.game,
						War3ID.fromString(new String[] { "Xh01", "Xh02", "Xh01", "Xh02", "Xh01", "Xh03" }[slot]),
						(choice % 2) == 0);
				break;
			case 13:
				if (slot < 2) {
					hero.kill(game.game);
					hero.reviveHeroAtPoint(game.game, 1000, 1000, false);
				}
				else if (slot < 4) {
					hero.changeOwner(game.game, 1 - hero.getPlayerIndex(), true);
				}
				else {
					game.game.getPlayer(hero.getPlayerIndex()).addTechResearched(game.game,
							War3ID.fromString("Rx0" + (1 + (choice % 3))), 1);
				}
				break;
			default:
				if (inventory != null) {
					final CItem item = game.game.createItem(War3ID.fromString(itemId(random.nextInt(GIVES.length))), 1100,
							1000);
					if (inventory.giveItem(game.game, hero, item, slot, false) < 0) {
						game.game.removeItem(item);
					}
				}
				break;
			}
		}
	}

	private static CUnit hero(final ContinuedGame game) {
		for (final CUnit unit : game.game.getUnitsIncludingNew()) {
			if (unit.isHero()) {
				return unit;
			}
		}
		throw new IllegalStateException();
	}

	private static void numbers(final Map<String, Object> values, final String of, final Object state)
			throws IllegalAccessException {
		for (final Field field : state.getClass().getDeclaredFields()) {
			if (!Modifier.isStatic(field.getModifiers()) && field.getType().isPrimitive()
					&& !NO_BONUS.contains(field.getName())) {
				field.setAccessible(true);
				values.put(of + "." + field.getName(), field.get(state));
			}
		}
	}

	private static Map<String, Object> worth(final CUnit hero) throws IllegalAccessException {
		final Map<String, Object> values = new TreeMap<>();
		numbers(values, "stats", TestObjects.get(hero, "stats"));
		numbers(values, "defense", TestObjects.get(hero, "defenseState"));
		numbers(values, "strength", hero.getHeroData().getStrength());
		numbers(values, "agility", hero.getHeroData().getAgility());
		numbers(values, "intelligence", hero.getHeroData().getIntelligence());
		values.put("sight", ((Number) TestObjects.get(TestObjects.get(hero, "visibility"), "sightBonus")));
		int index = 0;
		for (final CUnitAttack attack : hero.getUnitSpecificAttacks()) {
			numbers(values, "attack " + index++, attack);
		}
		final List<String> abilities = new ArrayList<>();
		for (final CAbility ability : hero.getAbilities()) {
			abilities.add(ability.getClass().getSimpleName() + " " + ability.getAlias()
					+ (ability.getAbilityCategory() == CAbilityCategory.BUFF ? " buff" : ""));
		}
		Collections.sort(abilities);
		values.put("abilities", abilities);
		return values;
	}

	private static String differences(final Map<String, Object> played, final Map<String, Object> fresh) {
		final StringBuilder differences = new StringBuilder();
		for (final Map.Entry<String, Object> entry : played.entrySet()) {
			final Object value = entry.getValue();
			final Object other = fresh.get(entry.getKey());
			final boolean same = (value instanceof Float) && (other instanceof Float)
					? Math.abs((Float) value - (Float) other) < (2e-4f * Math.max(1, Math.abs((Float) value)))
					: Objects.equals(value, other);
			if (!same) {
				differences.append(entry.getKey()).append(' ').append(value).append(", fresh ").append(other).append("; ");
			}
		}
		return differences.toString();
	}

	@Test
	void worthTheSameAsAFreshHeroWithTheSameItems() throws IOException, IllegalAccessException {
		final List<String> faults = new ArrayList<>();
		for (int seed = 0; seed < 80; seed++) {
			final ContinuedGame game = new ContinuedGame(new Story(seed));
			game.playTo(QUIET);
			final CUnit hero = hero(game);
			final Map<String, Object> played = worth(hero);
			final CAbilityInventory inventory = hero.getInventoryData();
			final War3ID[] items = new War3ID[6];
			for (int slot = 0; (inventory != null) && (slot < items.length); slot++) {
				final CItem item = inventory.getItemInSlot(slot);
				items[slot] = item == null ? null : item.getTypeId();
			}
			game.game.removeUnit(hero);
			game.playTo(QUIET + 1);
			final CUnit fresh = game.place(hero.getTypeId().toString(), hero.getPlayerIndex(), 1000, 1000);
			if (hero.getHeroData().getHeroLevel() > 1) {
				fresh.getHeroData().setHeroLevel(game.game, fresh, hero.getHeroData().getHeroLevel(), false);
			}
			for (int slot = 0; slot < items.length; slot++) {
				if (items[slot] != null) {
					fresh.getInventoryData().giveItem(game.game, fresh, game.game.createItem(items[slot], 1100, 1000),
							slot, false);
				}
			}
			game.playTo(QUIET + 100);
			final String differences = differences(played, worth(fresh));
			if (!differences.isEmpty()) {
				faults.add(seed + ": " + differences);
			}
			game.close();
		}
		assertEquals("", String.join("\n", faults));
	}

	@Test
	void theSameAfterASaveInBetween() throws IOException {
		for (int seed = 100; seed < 106; seed++) {
			assertEquals("", ContinuedGame.differences(new Story(seed), 6, 56, 10, 110), "story " + seed);
		}
	}

	/** It is placed before it has its life back, and nothing in the area found it until it walked. */
	@Test
	void aRevivedHeroIsFoundWhereItStands() throws IOException {
		final ContinuedGame game = new ContinuedGame(new ContinuedGame.Story() {
			@Override
			String units() {
				return new Story(0).units();
			}

			@Override
			String abilities() {
				return new Story(0).abilities();
			}

			@Override
			boolean needsDescribedSpells() {
				return true;
			}
		});
		game.playTo(1);
		final CUnit hero = game.place("Xh01", 0, 1000, 1000);
		game.playTo(10);
		hero.kill(game.game);
		game.playTo(60);
		hero.reviveHeroAtPoint(game.game, 1200, 1200, false);
		game.playTo(80);
		final List<CUnit> found = new ArrayList<>();
		game.game.getWorldCollision().enumUnitsInRange(1200, 1200, 50, unit -> !found.add(unit));
		assertEquals(List.of(hero), found);
		game.close();
	}
}
