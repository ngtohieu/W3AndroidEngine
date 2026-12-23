package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.parsers.w3x.wpm.War3MapWpm;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.PathingGrid;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.channel.CAbilityChannel;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderActiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorAbilityBuilderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.CBehaviorFinishTransformation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorFollow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorVisitor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.build.CBehaviorHumanBuild;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorNoTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CWidgetEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** A script that places a unit with SetUnitPosition ends what the unit is doing. */
class CUnitScriptPlacementTest {
	/** Notes the events that are fired on it and runs a script's answer to one of them. */
	private static final class ScriptedUnit extends CUnit {
		private final List<JassGameEventsWar3> events = new ArrayList<>();
		private JassGameEventsWar3 answered;
		private Runnable answer;
		private Consumer<JassGameEventsWar3> answerToAll;
		private final List<String> movedTo = new ArrayList<>();

		ScriptedUnit(final CUnitType type) {
			super(1, 0, 10, 20, 100f, War3ID.fromString("hfoo"), 0f, 50f, 100, 0f, 50, 270, 522, 0, type);
		}

		@Override
		protected List<CWidgetEvent> getEventList(final JassGameEventsWar3 eventType) {
			// asked for during the constructor of the unit too
			if (this.events != null) {
				this.events.add(eventType);
				if (eventType == this.answered) {
					this.answer.run();
				}
				if (this.answerToAll != null) {
					this.answerToAll.accept(eventType);
				}
			}
			return null;
		}

		/** Only notes the order the unit has when it is moved: there is no map to move it on. */
		@Override
		public void setPointAndCheckUnstuck(final float newX, final float newY, final CSimulation game) {
			this.movedTo.add(newX + "," + newY + " with order " + getCurrentOrderId());
		}

		void answerAll(final Consumer<JassGameEventsWar3> script) {
			this.answered = null;
			this.answerToAll = script;
		}

		void answer(final JassGameEventsWar3 event, final Runnable script) {
			this.answered = event;
			this.answer = script;
		}
	}

	/** An action whose step raises an event of its own unit and then goes on. */
	private static final class EventfulBehavior implements CBehavior {
		private final Runnable event;
		private int updates;
		private int ends;

		EventfulBehavior(final Runnable event) {
			this.event = event;
		}

		@Override
		public CBehavior update(final CSimulation game) {
			this.updates++;
			this.event.run();
			return this;
		}

		@Override
		public void begin(final CSimulation game) {
		}

		@Override
		public void end(final CSimulation game, final boolean interrupted) {
			this.ends++;
		}

		@Override
		public int getHighlightOrderId() {
			return OrderIds.repair;
		}

		@Override
		public boolean interruptable() {
			return true;
		}

		@Override
		public CBehaviorCategory getBehaviorCategory() {
			return CBehaviorCategory.BUILD;
		}

		@Override
		public <T> T visit(final CBehaviorVisitor<T> visitor) {
			return visitor.accept(this);
		}
	}

	/** A part whose answers do not matter here: nothing, 0 or false. */
	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Class<?> result = method.getReturnType();
			return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
		}));
	}

	private CSimulation game;
	private ScriptedUnit unit;

	@BeforeEach
	void makeUnit() {
		this.game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(this.game, "handleIdToAbility", new HashMap<Integer, CAbility>());
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "computerCasting", new CComputerCasting());
		TestObjects.set(this.game, "simulationRenderController", silent(SimulationRenderController.class));
		TestObjects.set(this.game, "gameTurnTick", 100);
		TestObjects.set(this.game, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
		final List<CPlayer> players = new ArrayList<>();
		for (int i = 0; i < 16; i++) {
			final CPlayer player = TestObjects.allocate(CPlayer.class);
			TestObjects.set(player, "eventTypeToEvents", new EnumMap<>(JassGameEventsWar3.class));
			players.add(player);
		}
		TestObjects.set(this.game, "players", players);

		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		this.unit = new ScriptedUnit(type);
		this.unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		this.unit.orders.currentBehavior = this.unit.getStopBehavior();
	}

	private static COrder order(final int orderId) {
		return new COrderNoTarget(0, 7, orderId, false);
	}

	private void busyWith(final CBehavior behavior, final int orderId) {
		this.unit.orders.currentBehavior = behavior;
		this.unit.orders.lastStartedOrder = order(orderId);
		this.unit.events.clear();
	}

	private void place() {
		CUnitScriptPlacement.endOrder(this.unit, this.game);
	}

	private void assertIdleWithoutOrder() {
		assertSame(this.unit.getStopBehavior(), this.unit.getCurrentBehavior());
		assertEquals(0, this.unit.getCurrentOrderId());
		assertTrue(this.unit.getOrderQueue().isEmpty());
	}

	/** The spell events of the unit; its order events are checked on their own. */
	private void assertSpellEvents(final JassGameEventsWar3... expected) {
		assertEquals(1, this.unit.events.stream().filter(JassGameEventsWar3.EVENT_UNIT_ISSUED_ORDER::equals).count());
		assertEquals(List.of(expected),
				this.unit.events.stream().filter(event -> event != JassGameEventsWar3.EVENT_UNIT_ISSUED_ORDER).toList());
	}

	/** What a script that listens to the orders of the unit hears when it is placed. */
	private List<Integer> ordersHeard() {
		final List<Integer> heard = new ArrayList<>();
		this.unit.answer(JassGameEventsWar3.EVENT_UNIT_ISSUED_ORDER, () -> heard.add(this.unit.getEventOrderId()));
		place();
		return heard;
	}

	private CBehaviorNoTargetSpellBase channelling(final CAbilityChannel ability) {
		final CBehaviorNoTargetSpellBase channel = new CBehaviorNoTargetSpellBase(this.unit, ability);
		TestObjects.set(channel, "doneEffect", true);
		TestObjects.set(channel, "castEventsFired", true);
		return channel;
	}

	@Test
	void aChannelledSpellEndsWithItsEndOfCast() {
		busyWith(channelling(new CAbilityChannel(7, War3ID.fromString("ANcl"))), OrderIds.starfall);
		place();
		assertIdleWithoutOrder();
		assertEquals(List.of(JassGameEventsWar3.EVENT_UNIT_ISSUED_ORDER, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST),
				this.unit.events);
	}

	@Test
	void everyLivingUnitHearsAStop() {
		assertEquals(List.of(OrderIds.stop), ordersHeard(), "idle");
		assertIdleWithoutOrder();
		busyWith(new CBehaviorFollow(this.unit), OrderIds.smart);
		assertEquals(List.of(OrderIds.stop), ordersHeard(), "following");
		assertIdleWithoutOrder();
		busyWith(channelling(new CAbilityChannel(7, War3ID.fromString("ANcl"))), OrderIds.starfall);
		assertEquals(List.of(OrderIds.stop), ordersHeard(), "channelling");
		assertIdleWithoutOrder();
	}

	@Test
	void aPausedOrDeadUnitHearsNothing() {
		TestObjects.set(this.unit, "paused", true);
		assertEquals(List.of(), ordersHeard(), "paused and idle");
		busyWith(new CBehaviorFollow(this.unit), OrderIds.smart);
		assertEquals(List.of(), ordersHeard(), "paused on its way");
		assertIdleWithoutOrder();
		TestObjects.set(this.unit, "paused", false);
		TestObjects.set(this.unit, "life", 0f);
		assertEquals(List.of(), ordersHeard(), "dead");
	}

	@Test
	void aUnitStoppedByItsOwnOrderHasNoOrderOncePlaced() {
		this.unit.orders.lastStartedOrder = order(OrderIds.stop);
		place();
		assertIdleWithoutOrder();
	}

	@Test
	void anIdleUnitPlacedInTheEventOfItsNewOrderKeepsThatOrder() {
		final COrder walk = order(OrderIds.move);
		this.unit.orders.lastStartedOrder = walk;
		place();
		assertSame(walk, this.unit.getCurrentOrder());
	}

	@Test
	void aChannelThatRefusesOtherOrdersEndsToo() {
		final CAbilityChannel cast = new CAbilityChannel(7, War3ID.fromString("ANcl"));
		final CAbilityChannel other = new CAbilityChannel(8, War3ID.fromString("ANcl"));
		TestObjects.set(this.unit, "abilities", new ArrayList<CAbility>(List.of(cast, other)));
		TestObjects.set(cast.getChannelSpell(), "followThroughTime", 5f);
		TestObjects.set(cast.getChannelSpell(), "disableOtherAbilities", true);
		cast.getChannelSpell().begin(this.game, this.unit, cast);
		assertTrue(this.unit.isChannelOrdersLocked() && other.isDisabled());

		busyWith(channelling(cast), OrderIds.channel);
		place();
		assertIdleWithoutOrder();
		assertFalse(this.unit.isChannelOrdersLocked());
		assertFalse(other.isDisabled());
	}

	@Test
	void aBuildingOrderEnds() {
		busyWith(new CBehaviorHumanBuild(this.unit), OrderIds.build);
		place();
		assertIdleWithoutOrder();
	}

	@Test
	void aFollowEnds() {
		busyWith(new CBehaviorFollow(this.unit), OrderIds.smart);
		place();
		assertIdleWithoutOrder();
	}

	@Test
	void anIdleUnitKeepsWhatItHas() {
		final COrder waiting = order(OrderIds.move);
		this.unit.orders.orderQueue.add(waiting);
		place();
		assertSame(this.unit.getStopBehavior(), this.unit.getCurrentBehavior());
		assertSame(waiting, this.unit.getOrderQueue().peek());
		assertFalse(this.unit.walkInterrupted);
	}

	@Test
	void aDeadUnitIsLeftAlone() {
		final CBehavior follow = new CBehaviorFollow(this.unit);
		busyWith(follow, OrderIds.smart);
		TestObjects.set(this.unit, "life", 0f);
		place();
		assertSame(follow, this.unit.getCurrentBehavior());
		assertEquals(OrderIds.smart, this.unit.getCurrentOrderId());
	}

	@Test
	void aTransformationGoesOnAndTheStopWaits() {
		final CBehavior transformation = TestObjects.allocate(CBehaviorFinishTransformation.class);
		busyWith(transformation, OrderIds.bearform);
		place();
		assertSame(transformation, this.unit.getCurrentBehavior());
		assertEquals(0, this.unit.getCurrentOrderId());
		assertEquals(OrderIds.stop, this.unit.getOrderQueue().peek().getOrderId());
		assertFalse(this.unit.walkInterrupted, "the transformation could not hand over when it is done");
	}

	/** A cast whose end a trigger answers by placing the unit again. */
	private CBehavior castOfAbilityBuilder() {
		final CBehavior cast = new CBehaviorAbilityBuilderNoTarget(this.unit, new HashMap<>(),
				silent(AbilityBuilderActiveAbility.class));
		// Under way: its channel event has been fired.
		TestObjects.set(cast, "castEventsFired", true);
		busyWith(cast, OrderIds.roar);
		this.unit.setCastOrderId(OrderIds.roar);
		this.unit.answer(JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST, this::placeAndExpectNoOrder);
		return cast;
	}

	private void placeAndExpectNoOrder() {
		place();
		assertEquals(0, this.unit.getEventOrderId());
		assertEquals(0, this.unit.getCurrentOrderId());
	}

	@Test
	void aUnitPlacedInBothEventsAtTheEndOfItsCastHearsOfTheEndOnce() {
		castOfAbilityBuilder();
		final List<JassGameEventsWar3> spellEvents = new ArrayList<>();
		this.unit.answerAll(event -> {
			if ((event == JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH)
					|| (event == JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST)) {
				spellEvents.add(event);
				assertEquals(OrderIds.roar, this.unit.getEventOrderId());
				placeAndExpectNoOrder();
				placeAndExpectNoOrder();
			}
		});
		this.unit.beginBehavior(this.game, this.unit.pollNextOrderBehavior(this.game));
		assertIdleWithoutOrder();
		assertEquals(List.of(JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST),
				spellEvents);
	}

	@Test
	void aUnitPlacedAtTheEndOfItsCastHearsOfTheEndOnce() {
		castOfAbilityBuilder();
		this.unit.beginBehavior(this.game, this.unit.pollNextOrderBehavior(this.game));
		assertIdleWithoutOrder();
		assertSpellEvents(JassGameEventsWar3.EVENT_UNIT_SPELL_FINISH, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST);
	}

	@Test
	void aUnitPlacedAgainWhenItsCastBreaksHearsOfTheEndOnce() {
		castOfAbilityBuilder();
		place();
		assertIdleWithoutOrder();
		assertEquals(List.of(JassGameEventsWar3.EVENT_UNIT_ISSUED_ORDER, JassGameEventsWar3.EVENT_UNIT_SPELL_ENDCAST,
				JassGameEventsWar3.EVENT_UNIT_ISSUED_ORDER), this.unit.events);
	}

	@Test
	void anOrderEventThatPlacesAChannellingUnitEndsTheChannel() {
		final CBehavior channel = channelling(new CAbilityChannel(7, War3ID.fromString("ANcl")));
		busyWith(channel, OrderIds.starfall);
		// Its own placement raises an order event too, which such a script has to let pass.
		this.unit.answer(JassGameEventsWar3.EVENT_UNIT_ISSUED_ORDER, () -> {
			if (this.unit.getEventOrderId() != OrderIds.stop) {
				place();
			}
		});
		this.unit.fireOrderEvents(this.game, new COrderNoTarget(0, 8, OrderIds.berserk, false));
		assertSame(this.unit.getStopBehavior(), this.unit.getCurrentBehavior());
		assertEquals(0, this.unit.getCurrentOrderId());
	}

	@Test
	void anActionThatPlacesItsOwnUnitDoesNotComeBack() {
		final EventfulBehavior action = new EventfulBehavior(this::place);
		busyWith(action, OrderIds.repair);
		CUnitUpdate.update(this.unit, this.game);
		assertEquals(1, action.updates);
		assertEquals(1, action.ends);
		assertIdleWithoutOrder();
	}

	@Test
	void anOrderGivenRightAfterThePlacementIsKept() {
		final CBehavior next = new EventfulBehavior(() -> {
		});
		final COrder nextOrder = order(OrderIds.move);
		final EventfulBehavior action = new EventfulBehavior(() -> {
			place();
			this.unit.orders.lastStartedOrder = nextOrder;
			this.unit.beginBehavior(this.game, next, true);
		});
		busyWith(action, OrderIds.repair);
		CUnitUpdate.update(this.unit, this.game);
		assertSame(next, this.unit.getCurrentBehavior());
		assertEquals(OrderIds.move, this.unit.getCurrentOrderId());
	}

	/** The natives of positions, on the simulation of this test. */
	private JassProgram positionNatives() throws ReflectiveOperationException {
		final JassProgram program = new JassProgram();
		for (final String type : new String[] { "unit", "destructable", "location" }) {
			program.getGlobalScope().loadTypeDefinition(type, "handle");
		}
		final Class<?> environmentType = Class.forName("com.etheller.warsmash.parsers.jass.Jass2$CommonEnvironment");
		final Object environment = TestObjects.allocate(environmentType);
		TestObjects.set(environment, "jassProgramVisitor", program);
		TestObjects.set(environment, "simulation", this.game);
		final Constructor<?> constructor = Class.forName("com.etheller.warsmash.parsers.jass.UnitNatives")
				.getDeclaredConstructor(environmentType);
		constructor.setAccessible(true);
		TestObjects.call(constructor.newInstance(environment), "registerPositionAndMovement", new Class<?>[0]);
		return program;
	}

	@Test
	void theNativesEndTheOrderBeforeTheyMoveTheUnit() throws ReflectiveOperationException, IOException {
		final War3MapWpm ground = new War3MapWpm(null);
		ground.getSize()[0] = 8;
		ground.getSize()[1] = 8;
		ground.setPathing(new short[64]);
		TestObjects.set(this.game, "pathingGrid", new PathingGrid(ground, new float[] { 0, 0 }));
		final JassProgram program = positionNatives();
		final GlobalScope globals = program.getGlobalScope();
		final HandleJassType handle = globals.getHandleType("handle");
		final TriggerExecutionScope scope = TestObjects.allocate(TriggerExecutionScope.class);
		final JassValue unitValue = new HandleJassValue(handle, this.unit);

		busyWith(new CBehaviorFollow(this.unit), OrderIds.smart);
		program.getJassNativeManager().getUndeclaredNative("SetUnitPosition")
				.call(List.of(unitValue, RealJassValue.of(30), RealJassValue.of(40)), globals, scope);
		assertIdleWithoutOrder();

		busyWith(new CBehaviorFollow(this.unit), OrderIds.smart);
		program.getJassNativeManager().getUndeclaredNative("SetUnitPositionLoc")
				.call(List.of(unitValue, new HandleJassValue(handle, new AbilityPointTarget(50, 60))), globals, scope);
		assertIdleWithoutOrder();
		assertEquals(List.of("30.0,40.0 with order 0", "50.0,60.0 with order 0"), this.unit.movedTo);
	}
}
