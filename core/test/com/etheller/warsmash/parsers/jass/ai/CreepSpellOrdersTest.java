package com.etheller.warsmash.parsers.jass.ai;

import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.run;
import static com.etheller.warsmash.parsers.jass.ai.ComputerPlayerNativesTest.unit;
import static com.etheller.warsmash.parsers.jass.ai.CreepCampStatesTest.CREEPS;
import static com.etheller.warsmash.parsers.jass.ai.CreepCampStatesTest.DAY;
import static com.etheller.warsmash.parsers.jass.ai.CreepCampStatesTest.SECOND;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid.PathingFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.neutral.creeps.CCreepCastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParser;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.AbilityBuilderParserUtil;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** The spells creeps cast by themselves: no order without a target, mana or a ready spell, and none without end. */
class CreepSpellOrdersTest {
	private static final String[] SPELLS = { "ACtc", "AEer", "AEim", "AHtb", "ANfb", "ANdr", "AOcl", "AOhw", "AOws",
			"AUcs", "AUdc", "AUfn", "AUfu", "AUin", "AUsl", "Ablo", "Acrs", "Acyc", "Aens", "Afae", "Ainf", "Anhe",
			"Aprg", "Arai", "Aslo", "AHbd", "AHch", "AHhc", "AHhr", "AHhs", "AHic", "AHmc", "AHpb", "AHsw", "AHwc", "AUbr",
			"AUwf" };

	private int orders;
	private int casts;

	private static List<AbilityBuilderParser> behaviors;

	/** A new game takes the abilities read ahead for it, so they are put there before each. */
	@SuppressWarnings("unchecked")
	private static void prepareAbilityBehaviors() throws Exception {
		if (behaviors == null) {
			behaviors = new ArrayList<>();
			AbilityBuilderParserUtil.loadAbilityBuilderFiles(behaviors::add, "assets/abilityBehaviors");
		}
		final Field prepared = AbilityBuilderParserUtil.class.getDeclaredField("PREPARED");
		prepared.setAccessible(true);
		((Map<String, Future<List<AbilityBuilderParser>>>) prepared.get(null)).put("abilityBehaviors",
				CompletableFuture.completedFuture(behaviors));
	}

	private static CSimulation newGame(final float cooldown, final int range, final String... spells) throws Exception {
		prepareAbilityBehaviors();
		final StringBuilder rows = new StringBuilder();
		for (final String spell : spells) {
			final boolean corpses = spell.equals("Arai");
			rows.append("[" + spell + "]\ncode=" + spell + "\nlevels=1\nRequires=_\nRequiresamount=_\nOrder=_\nreqLevel=1\n"
					+ "levelSkip=2\ntargs1=ground,air,organic," + (corpses ? "dead" : "neutral,friend,enemies,self")
					+ "\nBuffID1=Bx" + spell.substring(2) + "\nEfctID1=\nUnitID1=ha01\nCost1=10\nCool1=" + cooldown
					+ "\nRng1=" + range + "\nArea1=300\nDur1=5\nHeroDur1=5\nCast1=0\n");
			for (char field = 'A'; field <= 'I'; field++) {
				// Mind Control takes units up to this level.
				final String number = spell.equals("AHmc") && (field == 'A') ? "9" : "1";
				rows.append("Data" + field + "1=" + (corpses && ((field == 'C') || (field == 'D')) ? "ha01" : number) + "\n");
			}
		}
		final String units = ComputerPlayersEnduranceTest.unit("cstr", 5000, 270, 31, 1, 90, 1.35f, false)
				.replaceAll("(?m)^abilList=.*\n", "") + "abilList=" + String.join(",", spells)
				+ "\nmanaN=100000\nmana0=100000\nregenMana=0\n"
				+ ComputerPlayersEnduranceTest.unit("tank", 90000, 270, 31, 1, 90, 1.35f, false);
		final CSimulation game = CreepCampStatesTest.newGame(DAY, units, rows.toString());
		TestObjects.set(game, "commandErrorListener", Proxy.newProxyInstance(CreepSpellOrdersTest.class.getClassLoader(),
				new Class<?>[] { CommandErrorListener.class }, (proxy, method, arguments) -> null));
		return game;
	}

	/** Counts the orders the creep starts and the times it pays mana. */
	private void watch(final CSimulation game, final CUnit creep, final int seconds) {
		this.orders = 0;
		this.casts = 0;
		Object last = lastOrder(creep);
		float mana = creep.getMana();
		for (int i = 0; i < (seconds * SECOND); i++) {
			game.update();
			final Object order = lastOrder(creep);
			if ((order != last) && (order != null)) {
				this.orders++;
			}
			last = order;
			if (creep.getMana() < mana) {
				this.casts++;
			}
			mana = creep.getMana();
		}
	}

	private static Object lastOrder(final CUnit creep) {
		return TestObjects.get(TestObjects.get(creep, "orders"), "lastStartedOrder");
	}

	/** A healer whose hurt ally fights behind a wall. */
	private static CUnit walledOffHealer(final CSimulation game) {
		for (float y = 0; y <= 7900; y += 32) {
			for (float x = 3200; x < 3296; x += 32) {
				game.getPathingGrid().setTerrainFlag(x, y, PathingFlags.UNWALKABLE, true);
			}
		}
		final CUnit healer = unit(game, "cstr", CREEPS, 3150, 3000);
		unit(game, "tank", CREEPS, 3600, 3000).setLife(game, 50000);
		unit(game, "tank", 0, 3680, 3000);
		unit(game, "tank", 0, 3680, 3070);
		return healer;
	}

	@Test
	void aHealerIsNotSentAgainAndAgainToAnAllyItCannotReach() throws Exception {
		for (final String spell : new String[] { "Anhe", "AOhw" }) {
			final CSimulation game = newGame(1, 250, spell);
			final CUnit healer = walledOffHealer(game);
			run(game, 2 * SECOND);
			watch(game, healer, 20);
			assertTrue(this.orders <= 10, spell + " ordered " + this.orders + " times in 20 s");
		}
	}

	@Test
	void aHealerHealsThoseItCanReachWhenAnotherIsWalledOff() throws Exception {
		final CSimulation game = newGame(1, 250, "Anhe");
		final CUnit healer = walledOffHealer(game);
		// hurt less than the one behind the wall
		unit(game, "tank", CREEPS, 3150, 3100).setLife(game, 60000);
		unit(game, "tank", 0, 3080, 3000);
		run(game, 2 * SECOND);
		watch(game, healer, 20);
		assertTrue(this.casts >= 10, "cast " + this.casts + " times in 20 s");
	}

	@Test
	void aCreepThatFindsNoCorpseToRaiseCastsItsOtherSpell() throws Exception {
		final CSimulation game = newGame(1, 500, "Arai", "AOcl");
		final CUnit creep = unit(game, "cstr", CREEPS, 3000, 3000);
		unit(game, "tank", 0, 3400, 3000);
		run(game, 3 * SECOND);
		watch(game, creep, 10);
		assertTrue(this.casts >= 3, "cast " + this.casts + " times in 10 s");
	}

	@Test
	void noSpellIsOrderedWithoutAnEnemyWithoutManaOrBeforeItIsReady() throws Exception {
		for (final String spell : SPELLS) {
			for (int k = 0; k < 3; k++) {
				final CSimulation game = newGame((k == 2) ? 60 : 1, 500, spell);
				final CUnit creep = unit(game, "cstr", CREEPS, 3000, 3000);
				final CUnit friend = unit(game, "tank", CREEPS, 3100, 3100);
				// The Heal of a creep needs no enemy, only somebody who is hurt.
				if ((k > 0) || !spell.equals("Anhe")) {
					friend.setLife(game, 50000);
				}
				unit(game, "crp1", CREEPS, 2900, 3100).kill(game);
				assertTrue(creep.getAbilities().stream().anyMatch(CCreepCastAbility::isCreepSpell), spell);
				if (k > 0) {
					for (int i = 0; i < 4; i++) {
						unit(game, "tank", 0, 3400 + (i * 70), 3000);
					}
				}
				if (k == 1) {
					creep.setMana(0);
				}
				watch(game, creep, 15);
				// A cast from afar counts once as the order and once as the fight taken up again.
				assertTrue(this.orders <= ((k == 2) ? 2 : 0), spell + " case " + k + " ordered " + this.orders);
				if ((k < 2) || !spell.equals("AEim")) {
					assertTrue(this.casts <= ((k == 2) ? 1 : 0), spell + " case " + k + " cast " + this.casts);
				}
			}
		}
	}

	@Test
	void theSkillsOfTheNewestHeroesAreCastInAFight() throws Exception {
		for (final String spell : new String[] { "AHbd", "AHch", "AHhc", "AHhr", "AHhs", "AHic", "AHmc", "AHpb", "AHsw",
				"AHwc", "AUbr", "AUwf" }) {
			final CSimulation game = newGame(3, 250, spell);
			final CUnit creep = unit(game, "cstr", CREEPS, 3000, 3000);
			unit(game, "tank", CREEPS, 2900, 3100);
			unit(game, "tank", 0, 3200, 3000);
			unit(game, "tank", 0, 3200, 3080);
			watch(game, creep, 15);
			assertTrue(this.casts > 0, spell + " is not cast");
		}
	}

	@Test
	void aCreepWithoutACorpseGoesOnFighting() throws Exception {
		final CSimulation game = newGame(1, 500, "Arai");
		final CUnit creep = unit(game, "cstr", CREEPS, 3000, 3000);
		unit(game, "tank", 0, 3100, 3000);
		run(game, 3 * SECOND);
		assertTrue(creep.getAbilities().stream().anyMatch(CCreepCastAbility::isCreepSpell));
		watch(game, creep, 10);
		assertEquals(0, this.orders);
		assertEquals(0, this.casts);
	}
}
