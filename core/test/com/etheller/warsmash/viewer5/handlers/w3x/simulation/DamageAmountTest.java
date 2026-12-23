package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.interpreter.ast.scope.variableevent.CLimitOp;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.parsers.jass.scope.CDamageEvent;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CSpiritLinkGroup;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.state.CUnitState;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitStateEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.StateModBuffType;

/** The largest, no and negative amounts a script can deal, whatever changes them on the way to the life. */
class DamageAmountTest extends BuildingTestWorld {
	private static final int OTHER = OWNER + 1;
	/** What a script's real past the float range arrives as. */
	private static final float ENDLESS = Float.POSITIVE_INFINITY;
	private static final War3ID TREE = War3ID.fromString("LTlt");

	/** What lets nothing or only a part of a hit through. */
	private enum Reducer {
		NONE, ARMOR_CLASS, HANDICAP, ILLUSION, ETHEREAL, SPIRIT_LINK, BUILDING
	}

	private CUnit source;
	private CUnit target;

	private void start(final Reducer reducer, final float factor) throws IOException {
		newGame();
		final CGameplayConstants constants = this.game.getGameplayConstants();
		TestObjects.set(constants, "grantNormalXp", new int[] { 25 });
		leavesCorpse(this.types.get(KNIGHT));
		final float[] ethereal = new float[CAttackType.values().length];
		Arrays.fill(ethereal, reducer == Reducer.ETHEREAL ? factor : 1f);
		TestObjects.set(constants, "etherealDamageBonus", ethereal);
		this.source = unit(FOOTMAN, OWNER, SITE_X, SITE_Y);
		this.target = unit(KNIGHT, OTHER, SITE_X + 300, SITE_Y);
		run(1);
		switch (reducer) {
		case ARMOR_CLASS:
			for (final float[] row : (float[][]) TestObjects.get(constants, "damageBonusTable")) {
				Arrays.fill(row, factor);
			}
			break;
		case HANDICAP:
			player(OWNER).setHandicapDamage(factor);
			break;
		case ILLUSION:
			this.target.illusionState.illusion = true;
			this.target.illusionState.illusionDamageTakenFactor = factor;
			break;
		case ETHEREAL:
			this.target.addStateModBuff(new StateModBuff(StateModBuffType.ETHEREAL, 1));
			this.target.computeUnitState(this.game, StateModBuffType.ETHEREAL);
			break;
		case SPIRIT_LINK:
			final CSpiritLinkGroup group = new CSpiritLinkGroup(1 - factor);
			group.add(this.target);
			group.add(unit(KNIGHT, OTHER, SITE_X + 400, SITE_Y));
			this.target.addFinalDamageTakenModificationListener(
					(simulation, attacker, unit, flags, attackType, damageType, previousDamage) -> group.distribute(simulation,
							attacker, unit, previousDamage));
			break;
		default:
			break;
		}
	}

	private void onDamage(final JassGameEventsWar3 type, final Consumer<CDamageEvent> script) {
		player(OTHER).addEvent(new CPlayerEvent(null, player(OTHER), null, type, null) {
			@Override
			public void fire(final CUnit unit, final TriggerExecutionScope scope) {
				script.accept(((CommonTriggerExecutionScope) scope).getDamageEvent());
			}
		});
	}

	private void hit(final float amount) {
		this.target.damage(this.game, this.source, new CGenericDamageFlags(true, false), CAttackType.MAGIC, CDamageType.FIRE, null,
				amount);
	}

	private void assertLife(final String when, final float expected) {
		assertEquals(expected, this.target.getLife(), when);
		assertEquals(expected == 0, this.target.isDead(), when);
	}

	@Test
	void amountsPastEveryNumber() {
		final List<Executable> cases = new ArrayList<>();
		for (final Reducer reducer : Reducer.values()) {
			for (final float factor : new float[] { 0, 0.5f, 1 }) {
				for (final float amount : new float[] { ENDLESS, Float.MAX_VALUE, -ENDLESS, -Float.MAX_VALUE, 0 }) {
					cases.add(() -> {
						start(reducer, factor);
						this.target.setLife(this.game, 500);
						hit(amount);
						final boolean none = (amount == 0) || ((factor == 0) && (reducer != Reducer.NONE)
								&& (reducer != Reducer.BUILDING) && ((amount > 0)
										|| ((reducer != Reducer.HANDICAP) && (reducer != Reducer.SPIRIT_LINK))));
						assertLife(reducer + " " + factor + " of " + amount, none ? 500 : amount > 0 ? 0 : 1000);
					});
				}
			}
		}
		assertAll(cases);
	}

	/** Infinity less infinity, in both of the signs it can carry. */
	@Test
	void anAmountThatIsNoNumberIsNoDamage() throws IOException {
		for (final int bits : new int[] { 0x7fc00000, 0xffc00000 }) {
			final float none = Float.intBitsToFloat(bits);
			start(Reducer.NONE, 1);
			this.target.setLife(this.game, 500);
			hit(none);
			assertLife("hit", 500);
			this.target.damage(this.game, this.source, new CGenericDamageFlags(true, false), CAttackType.MAGIC,
					CDamageType.FIRE, null, ENDLESS, -ENDLESS);
			assertLife("hit and bonus", 500);
			for (final JassGameEventsWar3 type : new JassGameEventsWar3[] { JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING,
					JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED }) {
				start(Reducer.NONE, 1);
				onDamage(type, (event) -> event.setDamage(none));
				this.target.setLife(this.game, 500);
				hit(10);
				assertLife(type.toString(), 500);
			}
			start(Reducer.NONE, 1);
			this.target.addFinalDamageTakenModificationListener(
					(simulation, attacker, unit, flags, attackType, damageType, previousDamage) -> none);
			this.target.setLife(this.game, 500);
			hit(10);
			assertLife("last part", 500);
		}
	}

	/** A unit's life set above its maximum reads the maximum. */
	@Test
	void aScriptThatMakesTheDamageNegative() {
		final List<Executable> cases = new ArrayList<>();
		for (final JassGameEventsWar3 type : new JassGameEventsWar3[] { JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGING,
				JassGameEventsWar3.EVENT_PLAYER_UNIT_DAMAGED }) {
			for (final float amount : new float[] { -100, -5000, -ENDLESS }) {
				cases.add(() -> {
					start(Reducer.NONE, 1);
					onDamage(type, (event) -> event.setDamage(amount));
					this.target.setLife(this.game, 500);
					hit(10);
					assertLife(type + " " + amount, amount == -100 ? 600 : 1000);
				});
			}
		}
		assertAll(cases);
	}

	@Test
	void aFelledTreeStaysFelled() throws IOException {
		newGame();
		destructableType(TREE, CTargetType.TREE, 50, 0, closed(2, 2), null);
		final CDestructable tree = destructable(TREE, SITE_X, SITE_Y);
		final CUnit unit = unit(FOOTMAN, OWNER, SITE_X + 200, SITE_Y);
		final Consumer<Float> hit = (amount) -> tree.damage(this.game, unit, new CGenericDamageFlags(true, false),
				CAttackType.NORMAL, CDamageType.NORMAL, null, amount);
		hit.accept(20f);
		assertEquals(30, tree.getLife());
		hit.accept(ENDLESS);
		assertTrue(tree.isDead());
		hit.accept(-20f);
		assertEquals(0, tree.getLife(), "no damage brings it back");
		assertTrue(this.grid.isPathable(SITE_X, SITE_Y, PathingGrid.PathingType.WALKABLE));
	}

	/** What a script does at the event of the life falling to nothing, which comes before the death. */
	private enum AtNothing {
		NOTHING, KILL, REMOVE, HIT, REVIVE
	}

	@Test
	void theEventOfTheLifeAtNothing() {
		final List<Executable> cases = new ArrayList<>();
		for (final AtNothing act : AtNothing.values()) {
			for (final int by : new int[] { 0, 1, 2 }) {
				cases.add(() -> {
					start(Reducer.NONE, 1);
					final int[] deaths = new int[1];
					player(OTHER).addEvent(new CPlayerEvent(null, player(OTHER), null, JassGameEventsWar3.EVENT_PLAYER_UNIT_DEATH,
							null) {
						@Override
						public void fire(final CUnit unit, final TriggerExecutionScope scope) {
							deaths[0]++;
						}
					});
					final CUnit unit = this.target;
					final Trigger script = new Trigger() {
						@Override
						public boolean evaluate(final GlobalScope globalScope, final TriggerExecutionScope triggerScope) {
							switch (act) {
							case KILL:
								unit.kill(DamageAmountTest.this.game);
								break;
							case REMOVE:
								script("RemoveUnit", handle(unit));
								break;
							case HIT:
								hit(100);
								break;
							case REVIVE:
								script("SetWidgetLife", handle(unit), RealJassValue.of(300));
								break;
							default:
								break;
							}
							return false;
						}
					};
					unit.addEvent(new CUnitStateEvent(new JassProgram().getGlobalScope(), unit, script, CUnitState.LIFE,
							CLimitOp.LESS_THAN, 0.5));
					if (by == 0) {
						hit(5000);
					}
					else if (by == 1) {
						unit.setLife(this.game, 0);
					}
					else {
						unit.kill(this.game);
					}
					run(3);
					assertEquals(1, deaths[0], act + " " + by);
					assertTrue(isGone(unit), act + " " + by);
					assertEquals("", accounts(), act + " " + by);
				});
			}
		}
		assertAll(cases);
	}
}
