package com.etheller.warsmash.viewer5.handlers.w3x.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffSpellArt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CDamageTakenPhase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackFinalDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitAttackPostDamageListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.replacement.CUnitPriorityLoopData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CUnitState;
import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;

/**
 * What takes part in a hit is told of it once, whatever joins or leaves in the middle, and a hit inside another one
 * leaves the outer one its own values.
 */
class HitInAHitTest {
	/** Two units that stand still; the second one carries a mana shield. */
	private static class Pair extends ContinuedGame.Story {
		@Override
		String units() {
			final String man = OldSaveWorld.FIGHTER + "\nacquire=0\nregenHP=0\nregenMana=0\nmanaN=100\nmana0=100\nHP=1000\ndef=0\n";
			return String.join("\n", "[x0a1]", man, "[x0a2]", man, "weapsOn=0", "abilList=ANms");
		}

		@Override
		String abilities() {
			return String.join("\n", "[ANms]", "code=ANms", "levels=1", "DataA1=0.5", "DataB1=1", "Cost1=0",
					"BuffID1=BNms");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			if (step == 1) {
				game.place("x0a1", 0, 1100, 1100);
				game.place("x0a2", 1, 1300, 1100);
			}
		}
	}

	private static ContinuedGame pair() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Pair());
		game.playTo(2);
		return game;
	}

	private static final class PostListener implements CUnitAttackPostDamageListener {
		private final String name;
		private final List<String> calls;
		private Runnable act = () -> {
		};

		private PostListener(final String name, final List<String> calls) {
			this.name = name;
			this.calls = calls;
		}

		@Override
		public void onHit(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
				final CUnitAttack attack, final float damage, final CUnitPriorityLoopData loop) {
			this.calls.add(this.name);
			this.act.run();
		}

		@Override
		public int getPriority(final CSimulation simulation, final CUnit attacker, final AbilityTarget target,
				final CUnitAttack attack) {
			return 0;
		}
	}

	private static List<String> hearHit(final Consumer<Hit> second) throws IOException {
		final Hit hit = new Hit();
		final ContinuedGame game = pair();
		hit.attacker = game.unit("x0a1", 0, 0);
		for (final String name : new String[] { "a", "b", "c", "d" }) {
			final PostListener listener = new PostListener(name, hit.calls);
			hit.listeners.add(listener);
			hit.attacker.addPostDamageListener(listener);
		}
		hit.listeners.get(1).act = () -> second.accept(hit);
		hit.attacker.getCurrentAttacks().get(0).runPostDamageListeners(game.game, hit.attacker, game.unit("x0a2", 1, 0), 5,
				null);
		return hit.calls;
	}

	private static final class Hit {
		private final List<String> calls = new ArrayList<>();
		private final List<PostListener> listeners = new ArrayList<>();
		private CUnit attacker;
	}

	@Test
	void whoLeavesOrJoinsInTheMiddleOfAHitChangesNothingForTheOthers() throws IOException {
		assertEquals(List.of("a", "b", "c", "d"), hearHit(hit -> {
		}));
		assertEquals(List.of("a", "b", "d"), hearHit(hit -> hit.attacker.removePostDamageListener(hit.listeners.get(2))));
		assertEquals(List.of("a", "b"), hearHit(hit -> {
			hit.attacker.removePostDamageListener(hit.listeners.get(2));
			hit.attacker.removePostDamageListener(hit.listeners.get(3));
		}));
		assertEquals(List.of("a", "b", "c", "d"), hearHit(hit -> {
			hit.attacker.removePostDamageListener(hit.listeners.get(0));
			hit.attacker.removePostDamageListener(hit.listeners.get(1));
		}));
		assertEquals(List.of("a", "b", "c", "d"),
				hearHit(hit -> hit.attacker.addPostDamageListener(new PostListener("e", hit.calls))));
	}

	@Test
	void anAbilityTicksAndDiesOnceWhenAnotherTakesOldOnesOffTheUnit() throws IOException {
		for (final boolean death : new boolean[] { false, true }) {
			final ContinuedGame game = pair();
			final CUnit unit = game.unit("x0a1", 0, 0);
			final List<String> calls = new ArrayList<>();
			final List<CBuffSpellArt> buffs = new ArrayList<>();
			for (final String name : new String[] { "a", "b", "c", "d" }) {
				final CBuffSpellArt buff = new CBuffSpellArt(game.game.getHandleIdAllocator().createId(),
						War3ID.fromString("Bx0" + name), true, false) {
					private void call(final CSimulation simulation) {
						calls.add(name);
						if (name.equals("c")) {
							unit.remove(simulation, buffs.get(0));
						}
					}

					@Override
					public void onTick(final CSimulation simulation, final CUnit on) {
						if (!death) {
							call(simulation);
						}
					}

					@Override
					public void onDeath(final CSimulation simulation, final CUnit on) {
						if (death) {
							call(simulation);
						}
					}
				};
				buffs.add(buff);
				unit.add(game.game, buff);
			}
			if (death) {
				unit.kill(game.game);
			}
			else {
				game.playTo(3);
			}
			assertEquals(List.of("d", "c", "b"), calls);
		}
	}

	@Test
	void whatChangesTheLastOfAHitMayBeGoneAfterIt() throws IOException {
		final ContinuedGame game = pair();
		final CUnit target = game.unit("x0a1", 0, 0);
		final List<CUnitAttackFinalDamageTakenModificationListener> all = new ArrayList<>();
		for (int i = 0; i < 3; i++) {
			final CUnitAttackFinalDamageTakenModificationListener listener = new CUnitAttackFinalDamageTakenModificationListener() {
				@Override
				public float onDamage(final CSimulation simulation, final CUnit attacker, final CUnit damaged,
						final CDamageFlags flags, final CAttackType attackType, final CDamageType damageType,
						final float previousDamage) {
					damaged.removeFinalDamageTakenModificationListener(this);
					return previousDamage - 10;
				}

				@Override
				public int getPhase() {
					return CDamageTakenPhase.LAST;
				}
			};
			all.add(listener);
			target.addFinalDamageTakenModificationListener(listener);
		}
		hit(game, game.unit("x0a2", 1, 0), target, 100);
		assertEquals(930, target.getLife());
		hit(game, game.unit("x0a2", 1, 0), target, 100);
		assertEquals(830, target.getLife());
	}

	private static void hit(final ContinuedGame game, final CUnit source, final CUnit target, final float damage) {
		target.damage(game.game, source, new CGenericDamageFlags(false, false), CAttackType.CHAOS, CDamageType.UNIVERSAL,
				"WHOKNOWS", damage);
	}

	/** The shield takes 2 damage for a mana. In the event of its mana sinking the unit is hit again. */
	private static class Shielded extends Pair {
		private boolean again;

		@Override
		boolean needsDescribedSpells() {
			return true;
		}

		@Override
		String script() {
			return String.join("\n", "globals", "trigger onMana = null", "endglobals", "function OnMana takes nothing returns nothing",
					"call Say(\"mana\")", "endfunction", "function main takes nothing returns nothing", "set onMana = CreateTrigger()",
					"call TriggerAddAction(onMana, function OnMana)", "endfunction", "");
		}

		@Override
		void before(final int step, final ContinuedGame game) {
			super.before(step, game);
			if (step == 3) {
				game.order(game.unit("x0a2", 1, 0), "ANms", OrderIds.manashieldon, false);
			}
		}

		@Override
		void whileSaid(final String what, final ContinuedGame game) {
			if (what.equals("mana") && this.again) {
				this.again = false;
				hit(game, game.unit("x0a1", 0, 0), game.unit("x0a2", 1, 0), 40);
			}
		}
	}

	private static float[] shieldedHit(final float damage, final float manaLimit) throws IOException {
		final Shielded story = new Shielded();
		final ContinuedGame game = new ContinuedGame(story);
		game.playTo(6);
		final CUnit target = game.unit("x0a2", 1, 0);
		target.addStateEvent(game.game.getGlobalScope(), (Trigger) game.global("onMana"), CUnitState.MANA, CLimitOp.LESS_THAN,
				manaLimit);
		story.again = true;
		hit(game, game.unit("x0a1", 0, 0), target, damage);
		assertEquals(false, story.again);
		return new float[] { target.getLife(), target.getMana() };
	}

	@Test
	void aManaShieldHoldsBothHitsWhenItsManaRaisesOne() throws IOException {
		// 60 for 30 mana and in it 40 for 20
		assertArrayEquals(new float[] { 1000, 50 }, shieldedHit(60, 80));
		// the first one takes all the mana for 200 of its 300, so nothing holds the 40
		assertArrayEquals(new float[] { 860, 0 }, shieldedHit(300, 80));
	}

	/** Each hit sets the values of its event, hits again up to 20 deep and then reads its own. */
	private static class Changing extends Pair {
		@Override
		String script() {
			final String hit = "takes unit u, widget w, real r, boolean a, boolean b, attacktype t, damagetype d, weapontype s returns boolean";
			return String.join("\n", "type attacktype extends handle", "type damagetype extends handle",
					"type weapontype extends handle", "globals", "integer deep = 0", "integer deepest = 20", "unit first = null", "endglobals",
					"native UnitDamageTarget " + hit, "native GetEventDamageSource takes nothing returns unit",
					"native GetEventDamage takes nothing returns real",
					"native BlzSetEventDamage takes real r returns nothing",
					"native BlzSetEventAttackType takes attacktype t returns boolean",
					"native BlzSetEventDamageType takes damagetype t returns boolean",
					"native BlzSetEventWeaponType takes weapontype t returns boolean",
					"native BlzGetEventAttackType takes nothing returns attacktype",
					"native BlzGetEventDamageType takes nothing returns damagetype",
					"native BlzGetEventWeaponType takes nothing returns weapontype",
					"native ConvertAttackType takes integer i returns attacktype",
					"native ConvertDamageType takes integer i returns damagetype",
					"native ConvertWeaponType takes integer i returns weapontype", "function Values takes string when returns nothing",
					"call Say(when + \" \" + I2S(deep) + \": \" + R2S(GetEventDamage()) + \" \" + I2S(GetHandleId(BlzGetEventAttackType())) + \" \" + I2S(GetHandleId(BlzGetEventDamageType())) + \" \" + I2S(GetHandleId(BlzGetEventWeaponType())) + \" \" + I2S(GetHandleId(GetTriggerUnit())))",
					"endfunction", "function OnDamaging takes nothing returns nothing", "set deep = deep + 1",
					"call BlzSetEventDamage(100.0 + deep)", "call BlzSetEventAttackType(ConvertAttackType(1 + deep - deep / 4 * 4))",
					"call BlzSetEventDamageType(ConvertDamageType(8 + deep - deep / 4 * 4))",
					"call BlzSetEventWeaponType(ConvertWeaponType(1 + deep))", "call Values(\"set\")", "if deep < deepest then",
					"call UnitDamageTarget(GetTriggerUnit(), GetEventDamageSource(), 1.0, false, false, ConvertAttackType(5), ConvertDamageType(26), null)",
					"endif", "call Values(\"kept\")", "set deep = deep - 1", "endfunction",
					"function OnDamaged takes nothing returns nothing", "call Values(\"took\")", "endfunction",
					"function main takes nothing returns nothing", "local trigger t = CreateTrigger()",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(315), null)",
					"call TriggerRegisterPlayerUnitEvent(t, Player(1), ConvertPlayerUnitEvent(315), null)",
					"call TriggerAddAction(t, function OnDamaging)", "set t = CreateTrigger()",
					"call TriggerRegisterPlayerUnitEvent(t, Player(0), ConvertPlayerUnitEvent(308), null)",
					"call TriggerRegisterPlayerUnitEvent(t, Player(1), ConvertPlayerUnitEvent(308), null)",
					"call TriggerAddAction(t, function OnDamaged)", "endfunction", "");
		}
	}

	@Test
	void eachHitInTheEventsOfOthersKeepsItsOwnValues() throws IOException {
		final ContinuedGame game = new ContinuedGame(new Changing());
		game.playTo(3);
		game.said.clear();
		final CUnit one = game.unit("x0a1", 0, 0);
		final CUnit other = game.unit("x0a2", 1, 0);
		one.setMaximumLife(5000);
		one.setLife(game.game, 5000);
		other.setMaximumLife(5000);
		other.setLife(game.game, 5000);
		hit(game, one, other, 7);
		final List<String> expected = new ArrayList<>();
		final float[] lost = new float[2];
		for (int deep = 1; deep <= 20; deep++) {
			expected.add("3: set " + deep + ": " + values(deep, 100 + deep, one, other));
		}
		for (int deep = 20; deep >= 1; deep--) {
			expected.add("3: kept " + deep + ": " + values(deep, 100 + deep, one, other));
			// siege damage counts twice against the armor of these
			final int taken = (100 + deep) * ((deep % 4) == 3 ? 2 : 1);
			expected.add("3: took " + (deep - 1) + ": " + values(deep, taken, one, other));
			lost[deep % 2] += taken;
		}
		assertEquals(String.join("\n", expected), String.join("\n", game.said));
		assertEquals(5000 - lost[1], other.getLife());
		assertEquals(5000 - lost[0], one.getLife());
	}

	private static String values(final int deep, final int damage, final CUnit one, final CUnit other) {
		return damage + ".000 " + (1 + (deep % 4)) + " " + (8 + (deep % 4)) + " " + (1 + deep) + " "
				+ ((deep % 2) == 0 ? one : other).getHandleId();
	}
}
