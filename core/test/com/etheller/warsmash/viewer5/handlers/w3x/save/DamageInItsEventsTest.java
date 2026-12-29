package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.save.AttackInItsEventsTest.Act;
import com.etheller.warsmash.viewer5.handlers.w3x.save.AttackInItsEventsTest.Kind;
import com.etheller.warsmash.viewer5.handlers.w3x.save.AttackInItsEventsTest.Whom;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimerDamagePoint;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;

/**
 * Damage that is not an attack, from its source to the death of whom it kills, while a script interferes inside the
 * events of just that; the acts and what must be right after them are those of {@link AttackInItsEventsTest}.
 */
class DamageInItsEventsTest {
	/** Where the damage comes from: the abilities of the one that begins it and of the one it is for. */
	enum Source {
		INSTANT("ANfd", ""), AREA("AUfn", ""), OVER_TIME("Apig", ""), SHIELD("Alsh", ""), FORKED("ANfl", ""),
		CHAIN("AOcl", ""), SPLIT("ANfd", "Aspl"), THORNS("", "AUts"), BARRICADES("", "Aspi"), MANA_SHIELD("ANfd", "ANms"),
		MAGIC_SHELL("ANfd", "Aams"), DEATH_BLAST("", "Adda"), KABOOM("Asds", ""), SCRIPT("", ""), SCRIPT_POINT("", ""),
		DRAIN("ANdr", "");

		private final String own;
		private final String others;

		Source(final String own, final String others) {
			this.own = own;
			this.others = others;
		}

		/** Whether one of its abilities is described in the assets, which takes long to read. */
		boolean isDescribed() {
			return (this == CHAIN) || (this == THORNS) || (this == MANA_SHIELD);
		}
	}

	static class Scene extends AttackInItsEventsTest.Scene {
		private final Source source;

		Scene(final Source source, final String event, final int time, final Act act, final Whom whom) {
			super(Kind.SPELL, event, time, act, whom);
			this.source = source;
		}

		@Override
		boolean needsDescribedSpells() {
			return this.source.isDescribed();
		}

		@Override
		String units() {
			final String man = OldSaveWorld.FIGHTER + "\nbountyplus=" + AttackInItsEventsTest.BOUNTY
					+ "\nregenHP=0\nacquire=0\nmanaN=400\nmana0=400\n";
			final boolean struck = (this.source == Source.THORNS) || (this.source == Source.BARRICADES);
			return super.units() + String.join("\n", "\n[x0f1]", man, "abilList=AInv," + this.source.own,
					struck ? "HP=30" : "HP=90\nweapsOn=0", "[x0f2]", man, "weapsOn=0", "abilList=AInv," + this.source.others,
					struck ? "HP=300" : "HP=60", this.source == Source.BARRICADES ? "isbldg=1\nmovetp=\nupgrades=Rx01" : "",
					this.source == Source.MANA_SHIELD ? "manaN=60\nmana0=60" : "", "[x0f3]", man, "HP=45", "weapsOn=0",
					"abilList=AInv", "");
		}

		@Override
		String upgrades() {
			return String.join("\n", "[Rx01]", "class=melee", "maxlevel=1", "timebase=1", "race=orc", "effect1=rspi",
					"base1=10", "mod1=10");
		}

		@Override
		String abilities() {
			final StringBuilder text = new StringBuilder(super.abilities());
			spell(text, "ANfd", "DataA1=0", "DataB1=1", "DataC1=50");
			spell(text, "AUfn", "Area1=200", "DataA1=40", "DataB1=20");
			spell(text, "Apig", "Dur1=1", "HeroDur1=1", "Area1=300", "DataA1=9");
			spell(text, "Alsh", "Area1=300", "DataA1=30");
			spell(text, "ANfl", "Area1=300", "DataA1=70", "DataB1=3", "DataC1=500", "DataD1=300");
			spell(text, "AOcl", "Area1=300", "DataA1=70", "DataB1=3", "DataC1=0.1");
			spell(text, "Aspl", "Area1=600", "DataA1=0.5", "DataB1=3");
			spell(text, "AUts", "DataA1=1", "DataB1=0.8", "DataC1=1");
			spell(text, "Aspi");
			spell(text, "ANms", "DataA1=0.5", "DataB1=1");
			spell(text, "Aams", "DataA1=0", "DataB1=0", "DataC1=80");
			spell(text, "Adda", "Dur1=0.5", "HeroDur1=0.5", "DataA1=100", "DataB1=100", "DataC1=250", "DataD1=50");
			spell(text, "Asds", "Dur1=0.1", "HeroDur1=0.1", "DataA1=100", "DataB1=100",
					"DataC1=250", "DataD1=50", "DataE1=1", "DataF1=1", "Rng1=60");
			spell(text, "ANdr", "Area1=900", "DataA1=15", "DataB1=0", "DataC1=0.5", "DataD1=0", "DataE1=0");
			return text.toString();
		}

		private static void spell(final StringBuilder text, final String code, final String... data) {
			text.append("\n[").append(code).append("]\ncode=").append(code).append("\nlevels=1\nRng1=1000\n"
					+ (String.join("", data).contains("Dur1") ? "" : "Dur1=20\nHeroDur1=20\n") + "Cost1=0\nCool1=0\ntargs1=ground,structure,enemy,friend,self,neutral\n"
					+ "BuffID1=BPSE,Bx01,Bx02,Bx03,Bx04,Bx05,Bx06,Bx07,Bx08\nEfctID1=Xx01\n")
					.append(String.join("\n", data));
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.game.getPlayer(1).setTechResearched(game.game, War3ID.fromString("Rx01"), 1);
				for (int i = 0; i < 3; i++) {
					game.game.getPlayer(i).setPlayerState(game.game, CPlayerState.GIVES_BOUNTY, 1);
				}
				final CUnit[] all = { put(game, "source", "x0f1", 0, 1100, 1100), put(game, "target", "x0f2", 1, 1190, 1100),
						put(game, "bystander", "x0f3", 1, 1230, 1160), put(game, "hero", "Xh01", 0, 600, 1100) };
				put(game, "other hero", "Xh01", 0, 600, 1300);
				for (int i = 0; i < all.length; i++) {
					this.ids[i] = all[i].getHandleId();
					if (i < 3) {
						final CItem item = game.game.createItem(War3ID.fromString("xi01"), all[i].getX(), all[i].getY());
						game.call("UnitAddItem", all[i], item);
					}
				}
			}
			final CUnit target = living(game, Whom.TARGET);
			final CUnit source = living(game, Whom.ATTACKER);
			if ((step == 3) && (target != null)) {
				if (this.source == Source.SPLIT) {
					cast(game, target, "Aspl", OrderIds.spiritlink, target);
				}
				else if (this.source == Source.MAGIC_SHELL) {
					cast(game, target, "Aams", OrderIds.antimagicshell, target);
				}
				else if (this.source == Source.MANA_SHIELD) {
					cast(game, target, "ANms", OrderIds.manashieldon, null);
				}
			}
			if ((step < 10) || (step > 110) || ((step % 25) != 10) || (source == null) || (target == null)) {
				if (step == AttackInItsEventsTest.END) {
					for (final CUnit unit : game.game.getUnitsIncludingNew()) {
						if (!unit.isDead()) {
							unit.setPaused(true, game.game);
						}
					}
				}
				return;
			}
			switch (this.source) {
			case INSTANT:
			case SPLIT:
			case MANA_SHIELD:
			case MAGIC_SHELL:
				cast(game, source, "ANfd", OrderIds.fingerofdeath, target);
				break;
			case AREA:
				cast(game, source, "AUfn", OrderIds.frostnova, target);
				break;
			case SHIELD:
				cast(game, source, "Alsh", OrderIds.lightningshield, target);
				break;
			case FORKED:
				cast(game, source, "ANfl", OrderIds.forkedlightning, target);
				break;
			case CHAIN:
				cast(game, source, "AOcl", OrderIds.chainlightning, target);
				break;
			case THORNS:
			case BARRICADES:
				cast(game, source, "CAbilityAttack", OrderIds.attack, target);
				break;
			case DEATH_BLAST:
				target.damage(game.game, source, new CGenericDamageFlags(false, false), CAttackType.CHAOS,
						CDamageType.UNIVERSAL, "WHOKNOWS", 1000);
				break;
			case KABOOM:
				cast(game, source, "Asds", OrderIds.selfdestruct, target);
				break;
			case SCRIPT:
				target.damage(game.game, source, new CGenericDamageFlags(true, false), CAttackType.CHAOS, CDamageType.FIRE,
						"WHOKNOWS", 40);
				break;
			case SCRIPT_POINT:
				new CTimerDamagePoint(source, target.getX(), target.getY(), 250, 40, true, false, CAttackType.CHAOS,
						CDamageType.FIRE, "WHOKNOWS").damage(game.game);
				break;
			case DRAIN:
				if (step == 10) {
					cast(game, source, "ANdr", OrderIds.drain, target);
				}
				break;
			default:
				break;
			}
		}

		@Override
		List<String> wrong(final ContinuedGame game) {
			final List<String> wrong = super.wrong(game);
			// A toggle has taken effect before the events of its cast, which all follow in the order itself.
			wrong.removeIf(fault -> (this.source == Source.MANA_SHIELD) && fault.contains("_SPELL_")
					&& fault.endsWith(" of the removed target"));
			return wrong;
		}

		private CUnit living(final ContinuedGame game, final Whom whom) {
			final CUnit unit = this.ids[whom.ordinal()] == 0 ? null : of(game, whom);
			return (unit == null) || unit.isDead() ? null : unit;
		}

		private static void cast(final ContinuedGame game, final CUnit caster, final String ability, final int order,
				final CUnit target) {
			final boolean has = ability.equals("CAbilityAttack")
					? caster.getFirstAbilityOfType(CAbilityAttack.class) != null
					: caster.getAbilityByRawcode(War3ID.fromString(ability)) != null;
			if (!has) {
				return;
			}
			if (target == null) {
				game.order(caster, ability, order, false);
			}
			else {
				game.order(caster, ability, order, target.getHandleId(), false);
			}
		}
	}

	@Test
	void undisturbedEachDeathIsPaidForOnce() throws IOException {
		final List<String> found = new ArrayList<>();
		for (final Source source : Source.values()) {
			final Scene scene = new Scene(source, "none", 1, Act.NOTHING, Whom.TARGET);
			final ContinuedGame game = new ContinuedGame(scene);
			game.playTo(AttackInItsEventsTest.END);
			for (final String fault : scene.wrong(game)) {
				found.add(source + ": " + fault);
			}
			if (scene.died.isEmpty()) {
				found.add(source + ": nobody died");
			}
		}
		assertEquals("", String.join("\n", found));
	}

	@Test
	void aGameSavedAroundTheActGoesOnTheSame() throws IOException {
		final StringBuilder report = new StringBuilder();
		int turn = 0;
		for (final Source source : Source.values()) {
			for (final Act act : Act.values()) {
				Scene scene = null;
				// one event and one unit for each, taken in turns; the first that the scene comes to
				while ((scene == null) || !scene.acted) {
					scene = new Scene(source, AttackInItsEventsTest.EVENTS[turn % AttackInItsEventsTest.EVENTS.length].name(), 1,
							act, Whom.values()[turn % 3]);
					turn++;
					new ContinuedGame(scene).playTo(AttackInItsEventsTest.NEXT);
				}
				scene.repeats = true;
				final int first = Math.max(2, scene.actStep - 1);
				final String differences = ContinuedGame.differences(scene, first, first + 6, 2, AttackInItsEventsTest.NEXT);
				// the whole game, the one never saved and the one loaded from before the act
				if (!differences.isEmpty() || (scene.repeatedActs != 3)) {
					report.append(source).append(' ').append(scene.event).append(' ').append(act).append(' ').append(scene.whom)
							.append(" acted ").append(scene.repeatedActs).append(": ").append(differences).append('\n');
				}
			}
		}
		assertEquals("", report.toString());
	}

	@Test
	void whateverAScriptDoesADeathIsOneDeath() throws IOException {
		final List<String> wrong = new ArrayList<>();
		int scenes = 0;
		for (final Source source : Source.values()) {
			for (final JassGameEventsWar3 event : AttackInItsEventsTest.EVENTS) {
				final Scene undisturbed = new Scene(source, event.name(), 1000, Act.NOTHING, Whom.TARGET);
				new ContinuedGame(undisturbed).playTo(AttackInItsEventsTest.NEXT);
				final int times = Math.min(2, undisturbed.heard);
				for (final Whom whom : Whom.values()) {
					for (final Act act : Act.values()) {
						for (int time = 1; time <= times; time++) {
							final Scene scene = new Scene(source, event.name(), time, act, whom);
							final String name = source + " " + event + " " + time + " " + act + " " + whom;
							try {
								final ContinuedGame game = new ContinuedGame(scene);
								game.playTo(AttackInItsEventsTest.END);
								if (!scene.acted) {
									break;
								}
								scenes++;
								for (final String fault : scene.wrong(game)) {
									wrong.add(name + ": " + fault);
								}
							}
							catch (final RuntimeException | StackOverflowError e) {
								wrong.add(name + ": " + e + " at " + e.getStackTrace()[0] + " " + e.getStackTrace()[1]);
							}
						}
					}
				}
			}
		}
		assertEquals("", String.join("\n", wrong));
		assertTrue(scenes > 10000, "only " + scenes + " scenes came about");
	}
}
