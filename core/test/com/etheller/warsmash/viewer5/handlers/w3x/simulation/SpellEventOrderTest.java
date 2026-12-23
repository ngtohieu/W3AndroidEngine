package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3.EVENT_UNIT_SPELL_CAST;
import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL;
import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT;
import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST;
import static com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericDoNothing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;

/** What the triggers of the spell events see of the cast: the order, the target and who is told first. */
class SpellEventOrderTest {
	private static final JassGameEventsWar3[] UNIT_EVENTS = { EVENT_UNIT_SPELL_CHANNEL, EVENT_UNIT_SPELL_CAST,
			EVENT_UNIT_SPELL_EFFECT, EVENT_UNIT_SPELL_FINISH, EVENT_UNIT_SPELL_ENDCAST };
	private static final int CAST = OrderIds.blizzard;
	private static final AbilityTarget POINT = new AbilityPointTarget(30f, 40f);

	private final List<String> log = new ArrayList<>();
	private CSimulation game;
	private CUnit caster;
	private CUnit target;
	private CAbility spell;
	private CAbility otherSpell;

	/** Everything the scope of the event and the caster tell a trigger at that moment. */
	private String seen(final JassGameEventsWar3 eventId, final TriggerExecutionScope triggerScope) {
		final CommonTriggerExecutionScope scope = (CommonTriggerExecutionScope) triggerScope;
		String targetText = "none";
		if (scope.getSpellTargetPoint() != null) {
			targetText = "point";
		}
		else if (scope.getSpellTargetUnit() != null) {
			targetText = "unit";
			assertSame(this.target, scope.getSpellTargetUnit());
		}
		assertSame(this.caster, scope.getSpellAbilityUnit());
		return eventId.name().substring(eventId.name().indexOf("SPELL_") + 6) + " order "
				+ this.caster.getEventOrderId() + " " + targetText;
	}

	private void listen(final CUnit unit) {
		for (final JassGameEventsWar3 eventId : UNIT_EVENTS) {
			unit.addEvent(new CWidgetEvent(null, unit, null, eventId, null) {
				@Override
				public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
					SpellEventOrderTest.this.log.add(seen(eventId, scope));
				}
			});
		}
	}

	private static CUnit unit(final int handleId, final int playerIndex) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		return new CUnit(handleId, playerIndex, 0f, 0f, 100f, War3ID.fromString("hfoo"), 0f, 0f, 100, 0f, 0, 270, 522,
				0, type);
	}

	private static CAbility ability(final String alias, final int handleId) {
		return new CAbilityGenericDoNothing(War3ID.fromString(alias), War3ID.fromString(alias), handleId);
	}

	@BeforeEach
	void aCasterWhoseEventsAreLogged() {
		this.game = TestObjects.allocate(CSimulation.class);
		final CPlayer player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(player)));
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		TestObjects.set(this.game, "spellEffectListeners", new ArrayList<>());
		this.caster = unit(1, 0);
		this.target = unit(2, 0);
		this.spell = ability("AHbz", 3);
		this.otherSpell = ability("AHwe", 4);
		listen(this.caster);
	}

	private void currentOrder(final int orderId) {
		this.caster.orders.lastStartedOrder = (orderId == 0) ? null
				: new COrderNoTarget(0, this.spell.getHandleId(), orderId, false);
	}

	private void fire(final JassGameEventsWar3 eventId, final CAbility ability, final AbilityTarget eventTarget) {
		this.caster.fireSpellEvents(this.game, eventId, ability, eventTarget);
	}

	private void assertLog(final String... expected) {
		assertEquals(List.of(expected), this.log);
	}

	@Test
	void theFinishAndTheEndcastOfASpellThatEndsByItselfSeeItsOrderAndNoTarget() {
		currentOrder(CAST);
		fire(EVENT_UNIT_SPELL_CHANNEL, this.spell, POINT);
		assertEquals(CAST, this.caster.getCastOrderId());
		fire(EVENT_UNIT_SPELL_CAST, this.spell, POINT);
		fire(EVENT_UNIT_SPELL_EFFECT, this.spell, POINT);
		currentOrder(0);
		fire(EVENT_UNIT_SPELL_FINISH, this.spell, POINT);
		assertEquals(CAST, this.caster.getCastOrderId());
		assertEquals(0, this.caster.getEventOrderId());
		fire(EVENT_UNIT_SPELL_ENDCAST, this.spell, POINT);
		assertLog("CHANNEL order 0 point", "CAST order 0 point", "EFFECT order 0 point",
				"FINISH order " + CAST + " none", "ENDCAST order " + CAST + " none");
		assertEquals(0, this.caster.getCastOrderId());
		assertEquals(0, this.caster.getEventOrderId());
		assertNull(this.caster.finishedSpell);
	}

	@Test
	void anInterruptedSpellKeepsItsTargetInTheEndcast() {
		currentOrder(CAST);
		fire(EVENT_UNIT_SPELL_CHANNEL, this.spell, this.target);
		currentOrder(OrderIds.stop);
		fire(EVENT_UNIT_SPELL_ENDCAST, this.spell, this.target);
		assertLog("CHANNEL order 0 unit", "ENDCAST order " + CAST + " unit");
		assertEquals(0, this.caster.getCastOrderId());
	}

	@Test
	void aUnitThatAlreadyHasAnotherOrderDoesNotReportTheSpellsOrder() {
		currentOrder(CAST);
		fire(EVENT_UNIT_SPELL_CHANNEL, this.spell, POINT);
		currentOrder(OrderIds.move);
		fire(EVENT_UNIT_SPELL_FINISH, this.spell, POINT);
		fire(EVENT_UNIT_SPELL_ENDCAST, this.spell, POINT);
		assertLog("CHANNEL order 0 point", "FINISH order 0 none", "ENDCAST order 0 none");
		assertEquals(0, this.caster.getCastOrderId());
	}

	@Test
	void anOrderWhoseEventsAreRunningStaysTheReportedOne() {
		currentOrder(CAST);
		fire(EVENT_UNIT_SPELL_CHANNEL, this.spell, POINT);
		currentOrder(0);
		this.caster.setEventOrderId(OrderIds.move);
		fire(EVENT_UNIT_SPELL_ENDCAST, this.spell, POINT);
		assertLog("CHANNEL order 0 point", "ENDCAST order " + OrderIds.move + " point");
		assertEquals(OrderIds.move, this.caster.getEventOrderId());
	}

	@Test
	void aCastWithoutAnOrderReportsNone() {
		fire(EVENT_UNIT_SPELL_CHANNEL, this.spell, null);
		fire(EVENT_UNIT_SPELL_FINISH, this.spell, null);
		fire(EVENT_UNIT_SPELL_ENDCAST, this.spell, null);
		assertLog("CHANNEL order 0 none", "FINISH order 0 none", "ENDCAST order 0 none");
	}

	@Test
	void theOrderIsTheOneTheUnitReportsForIt() {
		TestObjects.set(this.caster, "orderAliasFrom", CAST);
		TestObjects.set(this.caster, "orderAliasTo", OrderIds.starfall);
		currentOrder(CAST);
		fire(EVENT_UNIT_SPELL_CHANNEL, this.spell, POINT);
		assertEquals(OrderIds.starfall, this.caster.getCastOrderId());
		currentOrder(0);
		fire(EVENT_UNIT_SPELL_FINISH, this.spell, POINT);
		assertLog("CHANNEL order 0 point", "FINISH order " + OrderIds.starfall + " none");
	}

	@Test
	void aFinishWithoutAnEndcastIsForgottenByTheNextCast() {
		fire(EVENT_UNIT_SPELL_FINISH, this.spell, POINT);
		assertSame(this.spell, this.caster.finishedSpell);
		fire(EVENT_UNIT_SPELL_CHANNEL, this.spell, POINT);
		fire(EVENT_UNIT_SPELL_ENDCAST, this.spell, POINT);
		assertLog("FINISH order 0 none", "CHANNEL order 0 point", "ENDCAST order 0 point");
	}

	@Test
	void theFinishOfOneSpellDoesNotTakeTheTargetOfAnother() {
		fire(EVENT_UNIT_SPELL_FINISH, this.spell, POINT);
		fire(EVENT_UNIT_SPELL_ENDCAST, this.otherSpell, POINT);
		// the endcast of the other spell has used the finish up
		fire(EVENT_UNIT_SPELL_ENDCAST, this.spell, POINT);
		assertLog("FINISH order 0 none", "ENDCAST order 0 point", "ENDCAST order 0 point");
	}

	@Test
	void theEffectTellsTheListenersThenTheUnitThenItsPlayerThenTheGame() {
		final List<String> told = new ArrayList<>();
		this.game.addSpellEffectListener((simulation, unit, ability) -> {
			assertNull(this.caster.getSpellEffectAbility());
			told.add("listener");
		});
		this.caster.addEvent(new CWidgetEvent(null, this.caster, null, EVENT_UNIT_SPELL_EFFECT, null) {
			@Override
			public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
				assertSame(SpellEventOrderTest.this.spell, SpellEventOrderTest.this.caster.getSpellEffectAbility());
				told.add("unit");
			}
		});
		final EnumMap<JassGameEventsWar3, List<CPlayerEvent>> playerEvents = new EnumMap<>(JassGameEventsWar3.class);
		playerEvents.put(JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT, List.of(new CPlayerEvent(null, null, null,
				JassGameEventsWar3.EVENT_PLAYER_UNIT_SPELL_EFFECT, null) {
			@Override
			public void fire(final CUnit hero, final TriggerExecutionScope scope) {
				told.add("player");
			}
		}));
		TestObjects.set(this.game.getPlayer(0), "eventTypeToEvents", playerEvents);
		final EnumMap<JassGameEventsWar3, List<CGlobalEvent>> globalEvents = new EnumMap<>(JassGameEventsWar3.class);
		globalEvents.put(EVENT_UNIT_SPELL_EFFECT, List.of(new CGlobalEvent(null) {
			@Override
			public JassGameEventsWar3 getEventType() {
				return EVENT_UNIT_SPELL_EFFECT;
			}

			@Override
			public Trigger getTrigger() {
				return null;
			}

			@Override
			public void fire(final CWidget spellAbilityUnit, final TriggerExecutionScope scope) {
				told.add("game");
			}

			@Override
			public void remove() {
			}
		}));
		TestObjects.set(this.game, "eventTypeToEvents", globalEvents);

		fire(EVENT_UNIT_SPELL_EFFECT, this.spell, POINT);
		assertEquals(List.of("listener", "unit", "player", "game"), told);
		assertNull(this.caster.getSpellEffectAbility());
	}

	@Test
	void theCastAndTheEffectNameTheSpellWhoseCooldownIsStillToStart() {
		for (final JassGameEventsWar3 eventId : UNIT_EVENTS) {
			this.caster = unit(1, 0);
			final List<CAbility> named = new ArrayList<>();
			this.caster.addEvent(new CWidgetEvent(null, this.caster, null, eventId, null) {
				@Override
				public void fire(final CWidget triggerWidget, final TriggerExecutionScope scope) {
					named.add(SpellEventOrderTest.this.caster.getSpellEffectAbility());
				}
			});
			fire(eventId, this.spell, POINT);
			final boolean beforeCooldown = (eventId == EVENT_UNIT_SPELL_CAST) || (eventId == EVENT_UNIT_SPELL_EFFECT);
			assertSame(beforeCooldown ? this.spell : null, named.get(0), eventId.name());
			assertNull(this.caster.getSpellEffectAbility());
		}
	}
}
