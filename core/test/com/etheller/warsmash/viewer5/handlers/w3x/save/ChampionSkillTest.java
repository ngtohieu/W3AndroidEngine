package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.function.BiConsumer;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitBonuses;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;

/**
 * The hero skills of the newest campaign, each cast in a small game by the order of a player: what it does to the
 * caster, to friends and enemies, and that a game saved meanwhile goes on the same way.
 */
class ChampionSkillTest {
	private static final int CAST = 5;
	private static final float START_LIFE = 2000;

	/** The caster of player 0 at 1000, 2000; the enemies and friends as the test places them in step 1. */
	private static final class Skill extends ContinuedGame.Story {
		private final String rows;
		private final String abilities;
		private final BiConsumer<Integer, ContinuedGame> script;

		private Skill(final String abilities, final String rows, final BiConsumer<Integer, ContinuedGame> script) {
			this.abilities = abilities;
			this.rows = rows;
			this.script = script;
		}

		@Override
		String units() {
			final String stands = OldSaveWorld.FIGHTER + "\nacquire=0\nHP=2000\nregenHP=0\ndef=0\ndefType=none\ntype=\n";
			return "[ycas]\n" + stands + "manaN=500\nmana0=400\nregenMana=0\nabilList=" + this.abilities + "\n[yfoe]\n"
					+ stands + "weapsOn=0\n[yund]\n" + stands + "weapsOn=0\ntype=undead\n[yhit]\n" + stands
					+ "[yfrd]\n" + stands + "weapsOn=0\n[yswa]\n" + OldSaveWorld.FIGHTER
					+ "\nmovetp=fly\nspd=400\nHP=100\nabilList=Aloc,Amda\n";
		}

		@Override
		String abilities() {
			return this.rows;
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("ycas", 0, 1000, 2000);
			}
			this.script.accept(step, game);
		}
	}

	private static String row(final String id, final String fields) {
		return "[" + id + "]\ncode=" + id + "\nlevels=1\nCool1=20\nCost1=50\nAnimnames=spell\n"
				+ fields.replace(' ', '\n') + "\n";
	}

	private static CUnit caster(final ContinuedGame game) {
		return game.unit("ycas", 0, 0);
	}

	private static CUnit foe(final ContinuedGame game) {
		return game.unit("yfoe", 1, 0);
	}

	private static float lost(final CUnit unit) {
		return START_LIFE - unit.getLife();
	}

	private static int steps(final double seconds) {
		return (int) Math.round(seconds / WarsmashConstants.SIMULATION_STEP_TIME);
	}

	private static boolean isStunned(final CUnit unit) {
		for (final CAbility ability : unit.getAbilities()) {
			if (ability instanceof CBuffStun) {
				return true;
			}
		}
		return false;
	}

	private interface Look {
		void at(ContinuedGame game);
	}

	/** Plays to each of the seconds after the order and looks at the game there, then compares it with saved ones. */
	private static void play(final Skill skill, final Object... secondsAndLooks) throws IOException {
		final ContinuedGame game = new ContinuedGame(skill);
		int last = 0;
		for (int i = 0; i < secondsAndLooks.length; i += 2) {
			last = CAST + steps(((Number) secondsAndLooks[i]).doubleValue());
			game.playTo(last);
			((Look) secondsAndLooks[i + 1]).at(game);
		}
		game.close();
		assertEquals("", ContinuedGame.differences(skill, 4, 64, 6, Math.max(last, 80)));
	}

	private static BiConsumer<Integer, ContinuedGame> script(final Look places, final Look orders) {
		return (step, game) -> {
			if (step == 1) {
				places.at(game);
			}
			else if (step == CAST) {
				orders.at(game);
			}
		};
	}

	@Test
	void aDashHurtsAndStunsWhoeverStandsInItsWay() throws IOException {
		play(new Skill("AHch", row("AHch",
				"targs1=ground,enemy,vuln,neutral Dur1=1 HeroDur1=0.5 Area1=100 Rng1=500 DataA1=1000 DataB1=100"),
				script(game -> {
					game.place("yfoe", 1, 1250, 2000);
					game.place("yfoe", 1, 1250, 2400);
				}, game -> game.order(caster(game), "AHch", OrderIds.valiantcharge, 1450, 2000, false))), 1.2,
				(Look) game -> {
					assertEquals(100, lost(foe(game)), 0.5);
					assertTrue(isStunned(foe(game)));
					assertEquals(0, lost(game.unit("yfoe", 1, 1)), "the one beside the way");
					assertTrue(caster(game).getX() > 1350, "it stands at " + caster(game).getX());
					assertEquals(350, caster(game).getMana(), 0.01);
				}, 2.5, (Look) game -> assertFalse(isStunned(foe(game))));
	}

	@Test
	void aConeStrikeHitsBeforeTheCasterAndHealsItForEach() throws IOException {
		play(new Skill("AHsw",
				row("AHsw", "targs1=ground,enemy,vuln Dur1=7 HeroDur1=5 Area1=300 Rng1=300 DataA1=100 DataB1=90 DataC1=0.1 "
						+ "DataE1=25 DataF1=10 DataG1=2 BuffID1=Bder"),
				script(game -> {
					game.place("yfoe", 1, 1150, 2000);
					game.place("yfoe", 1, 1200, 2050);
					game.place("yfoe", 1, 850, 2000);
					caster(game).setLife(game.game, 1000);
				}, game -> game.order(caster(game), "AHsw", OrderIds.sweepingstrike, 1200, 2000, false))), 2,
				(Look) game -> {
					assertEquals(100, lost(foe(game)), 0.5);
					assertEquals(100, lost(game.unit("yfoe", 1, 1)), 0.5);
					assertEquals(0, lost(game.unit("yfoe", 1, 2)), "the one behind");
					assertEquals(1050, caster(game).getLife(), 0.5);
				});
	}

	@Test
	void aHeavyStrikeHurtsMoreUnderHarmfulMagic() throws IOException {
		play(new Skill("AHhs,AHch",
				row("AHhs", "targs1=ground,enemy Rng1=100 DataA1=100 DataB1=0.25 DataD1=0.5") + row("AHch",
						"targs1=ground,enemy,vuln,neutral Dur1=5 HeroDur1=0.5 Area1=100 Rng1=500 DataA1=1000 DataB1=100"),
				(step, game) -> {
					if (step == 1) {
						game.place("yfoe", 1, 1150, 2000);
						caster(game).setLife(game.game, 1000);
					}
					else if (step == CAST) {
						game.order(caster(game), "AHch", OrderIds.valiantcharge, 1250, 2000, false);
					}
					else if (step == (CAST + 20)) {
						game.order(caster(game), "AHhs", OrderIds.heroicslash, foe(game).getHandleId(), false);
					}
				}), 3, (Look) game -> {
					assertEquals(225, lost(foe(game)), 0.5);
					assertEquals(1062.5, caster(game).getLife(), 0.5);
				});
	}

	@Test
	void encouragementGivesArmorToTheFriendsAround() throws IOException {
		play(new Skill("AHic",
				row("AHic", "targs1=air,ground,friend,self Dur1=2 HeroDur1=2 Area1=500 DataA1=3 DataB1=0.15 DataD1=75 "
						+ "BuffID1=BHic"),
				script(game -> {
					game.place("yfrd", 0, 1200, 2000).setLife(game.game, 1000);
					game.place("yfoe", 1, 1150, 2000);
				}, game -> game.order(caster(game), "AHic", OrderIds.inspirecourage, false))), 1, (Look) game -> {
					assertEquals(3, game.unit("yfrd", 0, 0).getDefense(), 0.01);
					assertEquals(1075, game.unit("yfrd", 0, 0).getLife(), 0.01);
					assertEquals(3, caster(game).getDefense(), 0.01);
					assertEquals(0, foe(game).getDefense(), 0.01);
				}, 4, (Look) game -> assertEquals(0, caster(game).getDefense(), 0.01));
	}

	@Test
	void aGuardTakesLessDamageAndReturnsAShare() throws IOException {
		play(new Skill("AHbd",
				row("AHbd", "Dur1=10 HeroDur1=10 DataA1=40 DataB1=50 DataC1=15 DataD1=3 DataF1=50 DataH1=20 BuffID1=BHbt,BHbo"),
				(step, game) -> {
					if (step == 1) {
						game.place("yhit", 1, 1060, 2000);
					}
					else if (step == CAST) {
						game.order(caster(game), "AHbd", OrderIds.unyieldingguard, false);
					}
					else if (step == (CAST + 20)) {
						game.order(game.unit("yhit", 1, 0), "CAbilityAttack", OrderIds.attack, caster(game).getHandleId(),
								false);
					}
				}), 1, (Look) game -> assertEquals(135, caster(game).getSpeed(), 1), 4, (Look) game -> {
					final float taken = lost(caster(game));
					assertTrue(taken > 5, "taken " + taken);
					assertEquals(0, taken % 0.6f, 0.61);
					assertTrue(lost(game.unit("yhit", 1, 0)) >= (taken * 0.49f), "returned "
							+ lost(game.unit("yhit", 1, 0)));
					assertEquals(0.2f, CUnitBonuses.get(caster(game), CUnitBonus.COOLDOWN_SHARE), 0.001);
				});
	}

	@Test
	void aWarCryLendsItsAbilities() throws IOException {
		play(new Skill("AHwc",
				row("AHwc", "Dur1=2 DataA1=AGls BuffID1=BHwc") + "[AGls]\ncode=AIva\nlevels=1\nDataA1=0.3\n",
				script(game -> {
				}, game -> game.order(caster(game), "AHwc", OrderIds.warcry, false))), 1,
				(Look) game -> assertTrue(ContinuedGame.ability(caster(game), "AGls") != 0), 4,
				(Look) game -> assertEquals(null, caster(game).getAbilityByRawcode(
						com.etheller.warsmash.util.War3ID.fromString("AGls"))));
	}

	@Test
	void holyFireHealsTheLivingAndBurnsTheUndead() throws IOException {
		play(new Skill("AHsf",
				row("AHsf", "targs1=ground,enemy,neutral,friend,self,organic Dur1=3 HeroDur1=5 Area1=200 Rng1=800 DataA1=10 "
						+ "DataB1=1 DataD1=100 DataE1=1 DataG1=200 BuffID1=BHsf"),
				script(game -> {
					game.place("yfrd", 0, 1500, 2000).setLife(game.game, 1000);
					game.place("yund", 1, 1550, 2000);
					game.place("yfoe", 1, 1500, 2100);
				}, game -> game.order(caster(game), "AHsf", OrderIds.lightsmercy, 1500, 2000, false))), 6,
				(Look) game -> {
					assertEquals(1100, game.unit("yfrd", 0, 0).getLife(), 0.01);
					assertEquals(30, lost(game.unit("yund", 1, 0)), 10.5);
					assertEquals(0, lost(foe(game)), 0.01);
				});
	}

	@Test
	void aControlledMindObeysAndGoesBack() throws IOException {
		play(new Skill("AHmc",
				row("AHmc", "targs1=air,ground,nonhero,enemy,neutral Dur1=2 HeroDur1=2 Rng1=500 DataA1=5 DataC1=2 BuffID1=BHmc"),
				script(game -> game.place("yfoe", 1, 1300, 2000), game -> game.order(caster(game), "AHmc",
						OrderIds.mindcontrol, foe(game).getHandleId(), false))),
				1.5, (Look) game -> assertEquals(0, game.unit("yfoe", 0, 0).getPlayerIndex()), 4,
				(Look) game -> assertEquals(1, foe(game).getPlayerIndex()));
	}

	@Test
	void aControlledMindMayBlowUp() throws IOException {
		play(new Skill("AHmc",
				row("AHmc", "targs1=air,ground,nonhero,enemy,neutral Dur1=2 HeroDur1=2 Area1=250 Rng1=500 DataA1=5 DataB1=75 "
						+ "DataC1=2 BuffID1=BHmc"),
				script(game -> {
					game.place("yund", 1, 1300, 2000);
					game.place("yfoe", 1, 1400, 2000);
				}, game -> game.order(caster(game), "AHmc", OrderIds.mindcontrol, game.unit("yund", 1, 0).getHandleId(),
						false))),
				4, (Look) game -> assertEquals(75, lost(foe(game)), 0.5));
	}

	@Test
	void attacksHealTheMostHurtFriend() throws IOException {
		play(new Skill("AHsl",
				row("AHsl", "targs1=self,ally Dur1=10 HeroDur1=10 Area1=800 DataA1=25 DataD1=20 DataF1=100 DataG1=50 DataH1=50"),
				(step, game) -> {
					if (step == 1) {
						game.place("yfoe", 1, 1060, 2000);
						game.place("yfrd", 0, 1200, 2200).setLife(game.game, 1000);
					}
					else if (step == CAST) {
						game.order(caster(game), "AHsl", OrderIds.surgeoflight, false);
					}
					else if (step == (CAST + 30)) {
						game.order(caster(game), "CAbilityAttack", OrderIds.attack, foe(game).getHandleId(), false);
					}
				}), 1.4, (Look) game -> assertEquals(405, caster(game).getSpeed(), 1), 5,
				(Look) game -> assertEquals(1050, game.unit("yfrd", 0, 0).getLife(), 0.5));
	}

	@Test
	void lifeIsGivenForPower() throws IOException {
		play(new Skill("AUvg",
				row("AUvg", "targs1=ground,enemy,vuln Dur1=2 HeroDur1=2 Area1=200 DataA1=35 DataB1=15 DataC1=25 DataD1=25 "
						+ "DataE1=10 DataF1=40 DataG1=100 BuffID1=BUvg"),
				script(game -> {
					game.place("yfoe", 1, 1100, 2000);
					caster(game).setLife(game.game, 700);
				}, game -> game.order(caster(game), "AUvg", OrderIds.grimconviction, false))), 1, (Look) game -> {
					assertTrue(caster(game).getLife() >= 455 && caster(game).getLife() < 480, "life "
							+ caster(game).getLife());
					assertEquals(0.5f, CUnitBonuses.get(caster(game), CUnitBonus.BAD_BUFF_TIME_SHARE), 0.001, "twice at low life");
					assertEquals(100, lost(foe(game)), 0.5);
				}, 4, (Look) game -> assertEquals(0, CUnitBonuses.get(caster(game), CUnitBonus.BAD_BUFF_TIME_SHARE), 0.001));
	}

	private static final String STACKS = row("AUdb",
			"targs1=air,ground,enemy,neutral Dur1=5 HeroDur1=5 DataA1=80 DataC1=4 DataD1=0.08 DataE1=20 BuffID1=BUdb");

	@Test
	void anArrowHurtsTheAreaAndCountsAsAStrike() throws IOException {
		play(new Skill("AUwf,AUdb",
				row("AUwf", "targs1=ground,enemy,vuln Dur1=5 HeroDur1=4 Area1=75 Rng1=750 DataA1=2 DataB1=10 DataC1=100 "
						+ "DataD1=2 BuffID1=BUwf").replace("Cool1=20", "Cool1=0.5") + STACKS,
				(step, game) -> {
					if (step == 1) {
						game.place("yfoe", 1, 1500, 2000);
					}
					else if ((step == CAST) || (step == (CAST + 40)) || (step == (CAST + 80))) {
						game.order(caster(game), "AUwf", OrderIds.witheringfire, 1500, 2000, false);
					}
				}), 1.9, (Look) game -> {
					assertEquals(100, lost(foe(game)), 0.5);
					assertEquals(-2, foe(game).getDefense(), 0.01);
				}, 6, (Look) game -> assertEquals(200, lost(foe(game)), 0.5, "two were in store"));
	}

	@Test
	void everyFourthStrikeHurtsMore() throws IOException {
		play(new Skill("AUdb", STACKS, script(game -> game.place("yfoe", 1, 1060, 2000),
				game -> game.order(caster(game), "CAbilityAttack", OrderIds.attack, foe(game).getHandleId(), false))), 4,
				(Look) game -> assertTrue(lost(foe(game)) < 45, "three: " + lost(foe(game))), 5.5,
				(Look) game -> assertTrue((lost(foe(game)) > 128) && (lost(foe(game)) < 160),
						"four or five: " + lost(foe(game))));
	}

	private static final String TETHER = row("AUla",
			"targs1=ally,self,player,enemy,organic Area1=550 Rng1=400 DataA1=15 DataB1=25 DataC1=10 DataD1=15 DataG1=15 "
					+ "DataH1=40 LightningEffect=CLPB");

	@Test
	void aTetherHealsAFriendUntilItIsTakenOff() throws IOException {
		play(new Skill("AUla", TETHER, (step, game) -> {
			if (step == 1) {
				game.place("yfrd", 0, 1300, 2000).setLife(game.game, 1000);
			}
			else if (step == CAST) {
				game.order(caster(game), "AUla", OrderIds.soullantern, game.unit("yfrd", 0, 0).getHandleId(), false);
			}
			else if (step == (CAST + steps(5))) {
				game.order(caster(game), "AUla", OrderIds.unsoullantern, false);
			}
		}), 4.9, (Look) game -> {
			assertEquals(1000 + (4.4 * 25), game.unit("yfrd", 0, 0).getLife(), 13);
			assertEquals(350 - (4.4 * 15), caster(game).getMana(), 8);
			assertEquals(0.15f, CUnitBonuses.get(game.unit("yfrd", 0, 0), CUnitBonus.SPELL_DAMAGE_SHARE), 0.001);
		}, 5.2, (Look) game -> assertEquals(0, CUnitBonuses.get(game.unit("yfrd", 0, 0), CUnitBonus.SPELL_DAMAGE_SHARE), 0.001));
	}

	@Test
	void aTetherHurtsAnEnemyAndBreaksTooFarAway() throws IOException {
		play(new Skill("AUla", TETHER, (step, game) -> {
			if (step == 1) {
				game.place("yfoe", 1, 1300, 2000);
			}
			else if (step == CAST) {
				game.order(caster(game), "AUla", OrderIds.soullantern, foe(game).getHandleId(), false);
			}
			else if (step == (CAST + steps(2))) {
				game.order(foe(game), "CAbilityMove", OrderIds.move, 2600, 2000, false);
			}
		}), 1.9, (Look) game -> assertEquals(60, lost(foe(game)), 21), 7, (Look) game -> {
			assertTrue(lost(foe(game)) < 150, "lost " + lost(foe(game)));
			assertTrue(caster(game).getMana() > 280, "mana " + caster(game).getMana());
		});
	}

	@Test
	void theNextAttackIsEmpowered() throws IOException {
		play(new Skill("AHhr",
				row("AHhr", "targs1=enemy Dur1=7 HeroDur1=7 Area1=150 DataA1=100 DataB1=2 DataC1=1 DataD1=10 DataE1=6 "
						+ "DataF1=15 DataG1=1"),
				(step, game) -> {
					if (step == 1) {
						game.place("yfoe", 1, 1060, 2000);
						game.place("yfoe", 1, 1100, 2040);
					}
					else if (step == CAST) {
						game.order(caster(game), "AHhr", OrderIds.headsplitter, false);
						game.order(caster(game), "CAbilityAttack", OrderIds.attack, foe(game).getHandleId(), true);
					}
				}), 1.2, (Look) game -> {
					assertTrue(lost(foe(game)) >= 112 && lost(foe(game)) <= 115, "lost " + lost(foe(game)));
					assertTrue(isStunned(foe(game)));
					assertTrue(isStunned(game.unit("yfoe", 1, 1)), "the one beside it");
				}, 2.6, (Look) game -> assertEquals(113 + (13 * 1.15), lost(foe(game)), 2.5, "the second is a common one"));
	}

	@Test
	void aChallengeDrawsTheAttacksOnItsShield() throws IOException {
		play(new Skill("AHhc",
				row("AHhc", "targs1=air,ground,enemy,vuln Dur1=5 HeroDur1=5 Area1=450 DataF1=30 DataG1=50 DataH1=5 DataI1=2"),
				script(game -> {
					game.place("yhit", 1, 1200, 2000);
					game.place("yfoe", 1, 1700, 2000);
				}, game -> game.order(caster(game), "AHhc", OrderIds.heroicchallenge, false))), 1,
				(Look) game -> {
					assertEquals(-2, game.unit("yhit", 1, 0).getDefense(), 0.01);
					assertEquals(0, foe(game).getDefense(), 0.01);
				}, 4.5, (Look) game -> {
					assertTrue(lost(game.unit("yhit", 1, 0)) >= 12, "returned " + lost(game.unit("yhit", 1, 0)));
					assertTrue(lost(caster(game)) < 25, "through the shield " + lost(caster(game)));
				}, 6, (Look) game -> assertEquals(0, game.unit("yhit", 1, 0).getDefense(), 0.01));
	}

	@Test
	void armorGrowsWithEveryAttackTaken() throws IOException {
		play(new Skill("AHgr", row("AHgr", "targs1=enemy,neutral Dur1=2 HeroDur1=2 DataA1=5 DataB1=10 DataD1=100"),
				(step, game) -> {
					if (step == 1) {
						game.place("yhit", 1, 1060, 2000);
					}
					else if (step == CAST) {
						game.order(game.unit("yhit", 1, 0), "CAbilityAttack", OrderIds.attack, caster(game).getHandleId(),
								false);
					}
					else if (step == (CAST + steps(4))) {
						game.order(game.unit("yhit", 1, 0), "CAbilityMove", OrderIds.move, 1800, 2000, false);
					}
				}), 1, (Look) game -> assertEquals(5, caster(game).getDefense(), 0.01), 3.9,
				(Look) game -> assertEquals(10, caster(game).getDefense(), 0.01), 7,
				(Look) game -> assertEquals(0, caster(game).getDefense(), 0.01));
	}

	@Test
	void anInspiringPresenceKeepsFriendsAliveWhileItIsPaidFor() throws IOException {
		play(new Skill("AHgh",
				row("AHgh", "targs1=air,ground,friend,self Area1=900 DataA1=20 DataB1=10 DataE1=1 DataF1=50 DataG1=10"),
				(step, game) -> {
					if (step == 1) {
						game.place("yfrd", 0, 1200, 2000).setLife(game.game, 5);
						game.place("yhit", 1, 1260, 2000);
					}
					else if (step == CAST) {
						game.order(caster(game), "AHgh", OrderIds.guidinghand, false);
						game.order(game.unit("yhit", 1, 0), "CAbilityAttack", OrderIds.attack,
								game.unit("yfrd", 0, 0).getHandleId(), false);
					}
				}), 5, (Look) game -> {
					assertEquals(1, game.unit("yfrd", 0, 0).getLife(), 0.01);
					assertEquals(297, game.unit("yfrd", 0, 0).getSpeed(), 1);
					assertEquals(100, caster(game).getMana(), 12);
				}, 10, (Look) game -> {
					assertTrue(game.unit("yfrd", 0, 0).isDead(), "the mana is gone");
					assertEquals(0, CUnitBonuses.get(caster(game), CUnitBonus.COOLDOWN_SHARE), 0.001);
				});
	}

	@Test
	void aHolyConeBurnsUndead() throws IOException {
		play(new Skill("AHpb",
				row("AHpb", "targs1=ground,enemy,vuln Dur1=10 HeroDur1=10 Area1=300 Rng1=300 DataA1=100 DataB1=90 DataC1=0.1 "
						+ "DataE1=50 DataF1=1 DataG1=400 BuffID1=BHpb"),
				script(game -> {
					game.place("yfoe", 1, 1150, 1950);
					game.place("yund", 1, 1150, 2050);
				}, game -> game.order(caster(game), "AHpb", OrderIds.holywrath, 1200, 2000, false))), 5,
				(Look) game -> {
					assertEquals(100, lost(foe(game)), 0.5);
					assertTrue(lost(game.unit("yund", 1, 0)) > 200, "burned " + lost(game.unit("yund", 1, 0)));
				});
	}

	@Test
	void aNetMayStunAndLetItsTargetTakeMoreDamage() throws IOException {
		play(new Skill("AHen,AHhs",
				row("AHen", "targs1=ground,air,enemy,neutral Dur1=8 HeroDur1=3 Rng1=500 DataA1=0.6 DataB1=200 DataC1=128 "
						+ "DataD1=2 DataE1=0.3 DataF1=0.5 BuffID1=BHaa,BHag Order=apprehend Missilespeed=1500")
								.replace("code=AHen", "code=Aens")
						+ row("AHhs", "targs1=ground,enemy Rng1=100 DataA1=100"),
				(step, game) -> {
					if (step == 1) {
						game.place("yfoe", 1, 1100, 2000);
					}
					else if (step == CAST) {
						game.order(caster(game), "AHen", OrderIds.apprehend, foe(game).getHandleId(), false);
					}
					else if (step == (CAST + 25)) {
						game.order(caster(game), "AHhs", OrderIds.heroicslash, foe(game).getHandleId(), false);
					}
				}), 1.2, (Look) game -> assertTrue(isStunned(foe(game))), 3.5, (Look) game -> {
					assertFalse(isStunned(foe(game)));
					assertEquals(150, lost(foe(game)), 0.5);
				});
	}

	@Test
	void aSwarmFeedsTheFriendsAroundAndWeakensWhomItBites() throws IOException {
		play(new Skill("AUwc",
				row("AUwc", "targs1=air,ground,enemy Dur1=30 HeroDur1=30 Area1=800 DataA1=4 DataB1=0.2 DataC1=4 DataD1=1 "
						+ "DataE1=10 DataF1=5 DataG1=600 UnitID1=yswa")
						+ row("Amda", "targs1=ground,enemy Dur1=4 HeroDur1=4 DataA1=0.1 BuffID1=Bmda") + "[Aloc]\ncode=Aloc\n",
				script(game -> {
					game.place("yfoe", 1, 1300, 2000);
					game.place("yfrd", 0, 1200, 2200).setLife(game.game, 1000);
					caster(game).setLife(game.game, 1000);
				}, game -> game.order(caster(game), "AUwc", OrderIds.locustswarm, false))), 10, (Look) game -> {
					assertTrue(lost(foe(game)) > 30, "bitten for " + lost(foe(game)));
					assertEquals(-0.1f, CUnitBonuses.get(foe(game), CUnitBonus.SPELL_DAMAGE_TAKEN_SHARE), 0.001);
					assertTrue(caster(game).getLife() > 1005, "caster " + caster(game).getLife());
					assertEquals(caster(game).getLife(), game.unit("yfrd", 0, 0).getLife(), 0.1);
					assertTrue(caster(game).getMana() > 352, "mana " + caster(game).getMana());
				});
	}

	@Test
	void everyCastIsToldToTheScriptsOnce() throws IOException {
		final Object[][] casts = { { "AHch", OrderIds.valiantcharge, "point" }, { "AUbr", OrderIds.batteringram, "point" },
				{ "AHsw", OrderIds.sweepingstrike, "point" }, { "AHpb", OrderIds.holywrath, "point" },
				{ "AHsf", OrderIds.lightsmercy, "point" }, { "AUwf", OrderIds.witheringfire, "point" },
				{ "AHhs", OrderIds.heroicslash, "unit" }, { "AHmc", OrderIds.mindcontrol, "unit" },
				{ "AUla", OrderIds.soullantern, "unit" }, { "AHic", OrderIds.inspirecourage, "" },
				{ "AHbd", OrderIds.unyieldingguard, "" }, { "AHwc", OrderIds.warcry, "" },
				{ "AHsl", OrderIds.surgeoflight, "" }, { "AUvg", OrderIds.grimconviction, "" },
				{ "AUwc", OrderIds.locustswarm, "" }, { "AHhr", OrderIds.headsplitter, "" },
				{ "AHhc", OrderIds.heroicchallenge, "" }, { "AHgh", OrderIds.guidinghand, "" } };
		for (final Object[] cast : casts) {
			final String id = (String) cast[0];
			final int order = (Integer) cast[1];
			final StringBuilder told = new StringBuilder();
			final ContinuedGame game = new ContinuedGame(new Skill(id, row(id,
					"targs1=ground,enemy,vuln Dur1=2 HeroDur1=2 Area1=300 Rng1=600 DataA1=9 DataB1=1 DataC1=1 UnitID1=yswa BuffID1=Btst"),
					script(it -> {
						it.place("yfoe", 1, 1200, 2000);
						for (final JassGameEventsWar3 event : new JassGameEventsWar3[] {
								JassGameEventsWar3.EVENT_UNIT_SPELL_CAST, JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT }) {
							caster(it).addEvent(new CWidgetEvent(null, caster(it), null, event, null) {
								@Override
								public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
									told.append(event).append(' ')
											.append(((CommonTriggerExecutionScope) scope).getSpellAbilityId()).append(' ');
								}
							});
						}
					}, it -> {
						if (cast[2].equals("point")) {
							it.order(caster(it), id, order, 1200, 2000, false);
						}
						else if (cast[2].equals("unit")) {
							it.order(caster(it), id, order, foe(it).getHandleId(), false);
						}
						else {
							it.order(caster(it), id, order, false);
						}
					})));
			game.playTo(CAST + steps(1.5));
			game.close();
			assertEquals("EVENT_UNIT_SPELL_CAST " + id + " EVENT_UNIT_SPELL_EFFECT " + id + " ", told.toString());
		}
	}
}
