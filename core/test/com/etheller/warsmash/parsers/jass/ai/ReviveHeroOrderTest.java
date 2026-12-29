package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.warsmash.parsers.jass.Jass2.CommonEnvironment;
import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CHarmfulAreas;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit.QueueItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.hero.CAbilityHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.queue.CAbilityReviveHero;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedTransformationBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfigPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerUnitOrderExecutor;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.campaign.CCommandEvents;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.command.CommandErrorListener;

/** The order that revives a hero at an altar, given by a script, by the command card and by the computer player. */
class ReviveHeroOrderTest {
	private static final int REVIVE = 852039;
	private static final int FIRST_PLACE = 852027;
	private static final War3ID PALADIN = War3ID.fromString("Hpal");
	private static final War3ID DEMON_HUNTER = War3ID.fromString("Edem");
	private static final War3ID DEMON_FORM = War3ID.fromString("Edmm");

	private static final class NoAbilityData extends CAbilityData {
		NoAbilityData() {
			super(null, 1, null);
		}

		@Override
		public boolean isCustomOrderId(final int orderId) {
			return false;
		}
	}

	private final JassProgram program = new JassProgram();
	private final CSimulation game = TestObjects.allocate(CSimulation.class);
	private final List<String> issued = new ArrayList<>();
	private CPlayer player;
	private CUnit altar;
	private CUnit paladin;
	private int made;

	@BeforeEach
	void makeGame() throws ReflectiveOperationException {
		for (final String list : new String[] { "units", "newUnits", "postUpdateCallbacks" }) {
			TestObjects.set(this.game, list, new ArrayList<>());
		}
		TestObjects.set(this.game, "queuedRequirementUpdates", new HashMap<Integer, Runnable>());
		for (final String map : new String[] { "handleIdToUnit", "handleIdToAbility", "handleIdToDestructable",
				"handleIdToItem" }) {
			TestObjects.set(this.game, map, new HashMap<Integer, Object>());
		}
		final CGameplayConstants constants = TestObjects.allocate(CGameplayConstants.class);
		TestObjects.set(constants, "reviveBaseFactor", 1f);
		TestObjects.set(constants, "reviveBaseLumberFactor", 1f);
		TestObjects.set(constants, "reviveMaxFactor", 4f);
		TestObjects.set(constants, "heroMaxReviveCostGold", -1);
		TestObjects.set(constants, "heroMaxReviveCostLumber", -1);
		TestObjects.set(this.game, "gameplayConstants", constants);
		TestObjects.set(this.game, "commandErrorListener", silent(CommandErrorListener.class));
		TestObjects.set(this.game, "simulationRenderController", silent(SimulationRenderController.class));
		TestObjects.set(this.game, "harmfulAreas", new CHarmfulAreas());
		TestObjects.set(this.game, "abilityData", TestObjects.allocate(NoAbilityData.class));
		TestObjects.set(this.game, "seededRandom", new Random(1));
		TestObjects.set(this.game, "commandEvents", new CCommandEvents());
		TestObjects.set(this.game, "computerCasting", TestObjects.allocate(
				Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.simulation.CComputerCasting")));
		this.player = new CPlayer(null, new float[2], new War3MapConfigPlayer(0, 1), null);
		TestObjects.set(this.game, "players", new ArrayList<>(List.of(this.player)));
		TestObjects.set(this.game, "defaultPlayerUnitOrderExecutors",
				new ArrayList<>(List.of(new CPlayerUnitOrderExecutor(this.game, 0))));
		this.player.setGold(1000);
		this.player.setLumber(500);
		this.player.setFoodCap(50);
		this.altar = altar();
		this.paladin = hero(PALADIN, true);
		noteTargetOrders();
		registerNatives();
	}

	private static <T> T silent(final Class<T> type) {
		return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
			final Class<?> result = method.getReturnType();
			return result == boolean.class ? (Object) false : result == int.class ? (Object) 0 : null;
		}));
	}

	private CUnit unit(final War3ID typeId, final int gold, final int lumber, final int food, final CAbility ability) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "typeId", typeId);
		TestObjects.set(type, "goldCost", gold);
		TestObjects.set(type, "lumberCost", lumber);
		TestObjects.set(type, "foodUsed", food);
		TestObjects.set(type, "upgradesUsed", List.of());
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "attacks", new ArrayList<>());
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		final int handleId = 100 + this.made++;
		final CUnit unit = new CUnit(handleId, 0, 0f, 0f, 100f, typeId, 0f, 50f, 100, 1f, 50, 270, 522, 0, type);
		TestObjects.set(unit, "abilities", new ArrayList<>(List.of(ability)));
		unit.setUnitAnimationListener(CUnitAnimationListener.NONE);
		this.game.getUnits().add(unit);
		map("handleIdToUnit").put(handleId, unit);
		map("handleIdToAbility").put(ability.getHandleId(), ability);
		return unit;
	}

	@SuppressWarnings("unchecked")
	private HashMap<Integer, Object> map(final String name) {
		return (HashMap<Integer, Object>) TestObjects.get(this.game, name);
	}

	private CUnit altar() {
		return unit(War3ID.fromString("halt"), 180, 50, 0, new CAbilityReviveHero(1000 + this.made));
	}

	private CUnit hero(final War3ID typeId, final boolean dead) {
		final CAbilityHero heroData = TestObjects.allocate(CAbilityHero.class);
		TestObjects.set(heroData, "handleId", 1000 + this.made);
		TestObjects.set(heroData, "heroLevel", 1);
		heroData.setAwaitingRevive(dead);
		final CUnit hero = unit(typeId, 425, 100, 5, heroData);
		if (dead) {
			TestObjects.set(hero, "life", 0f);
		}
		this.player.getHeroes().add(hero);
		return hero;
	}

	/** The order events a script sees, written as the order's id and its target. */
	private void noteTargetOrders() {
		this.player.addEvent(new CPlayerEvent(null, this.player, null,
				JassGameEventsWar3.EVENT_PLAYER_UNIT_ISSUED_TARGET_ORDER, null) {
			@Override
			public void fire(final CUnit unit, final TriggerExecutionScope scope) {
				final CommonTriggerExecutionScope order = (CommonTriggerExecutionScope) scope;
				ReviveHeroOrderTest.this.issued
						.add(order.getIssuedOrderId() + " " + order.getOrderTargetUnit().getHandleId());
			}
		});
	}

	private void registerNatives() throws ReflectiveOperationException {
		final CommonEnvironment environment = TestObjects.allocate(CommonEnvironment.class);
		TestObjects.set(environment, "jassProgramVisitor", this.program);
		TestObjects.set(environment, "simulation", this.game);
		final Class<?> natives = Class.forName("com.etheller.warsmash.parsers.jass.OrderNatives");
		final Constructor<?> constructor = natives.getDeclaredConstructor(CommonEnvironment.class);
		constructor.setAccessible(true);
		final Object target = constructor.newInstance(environment);
		final Method register = natives.getDeclaredMethod("register");
		register.setAccessible(true);
		this.program.getGlobalScope().loadTypeDefinition("unit", "handle");
		final String unknownType = "Unknown type: ";
		for (;;) {
			try {
				register.invoke(target);
				return;
			}
			catch (final InvocationTargetException exc) {
				final String message = String.valueOf(exc.getCause().getMessage());
				if (!message.startsWith(unknownType)) {
					throw exc;
				}
				this.program.getGlobalScope().loadTypeDefinition(message.substring(unknownType.length()), "handle");
			}
		}
	}

	private JassValue handle(final CUnit unit) {
		return new HandleJassValue(this.program.getGlobalScope().getHandleType("unit"), unit);
	}

	private boolean call(final String nativeName, final JassValue... arguments) {
		return this.program.getJassNativeManager().getUndeclaredNative(nativeName)
				.call(new ArrayList<>(List.of(arguments)), this.program.getGlobalScope(), null)
				.visit(BooleanJassValueVisitor.getInstance());
	}

	private boolean order(final CUnit altar, final int orderId, final CUnit target) {
		return call("IssueTargetOrderById", handle(altar), IntegerJassValue.of(orderId), handle(target));
	}

	private void assertReviving(final CUnit altar, final CUnit hero) {
		assertTrue(hero.getHeroData().isReviving());
		assertEquals(QueueItemType.HERO_REVIVE, altar.getBuildQueueTypes()[0]);
		assertEquals(hero.getHandleId(), altar.getBuildQueue()[0].getValue());
		assertEquals(1000 - 425, this.player.getGold());
		assertEquals(500 - 100, this.player.getLumber());
		assertEquals(5, this.player.getFoodUsed());
	}

	private void assertNothingHappened() {
		assertNull(this.altar.getBuildQueueTypes()[0]);
		assertEquals(1000, this.player.getGold());
		assertEquals(500, this.player.getLumber());
		assertEquals(List.of(), this.issued);
	}

	@Test
	void aScriptRevivesTheDeadHeroItNamesAsTheTarget() {
		assertTrue(order(this.altar, REVIVE, this.paladin));
		assertReviving(this.altar, this.paladin);
		assertEquals(List.of(REVIVE + " " + this.paladin.getHandleId()), this.issued);
	}

	@Test
	void theOrderOfTheHerosPlaceRevivesIt() {
		assertTrue(order(this.altar, FIRST_PLACE, this.paladin));
		assertReviving(this.altar, this.paladin);
	}

	@Test
	void theOrderOfAnotherPlaceDoesNot() {
		assertFalse(order(this.altar, FIRST_PLACE + 1, this.paladin));
		hero(DEMON_HUNTER, true);
		assertFalse(order(this.altar, FIRST_PLACE + 1, this.paladin));
		assertNothingHappened();
	}

	@Test
	void aHeroIsNotTakenByASecondAltar() {
		final CUnit second = altar();
		assertTrue(order(this.altar, REVIVE, this.paladin));
		assertFalse(order(second, REVIVE, this.paladin));
		assertFalse(order(second, FIRST_PLACE, this.paladin));
		assertNull(second.getBuildQueueTypes()[0]);
		assertEquals(1000 - 425, this.player.getGold());
	}

	@Test
	void aLivingHeroOrAnotherPlayersHeroIsRefused() {
		assertFalse(order(this.altar, REVIVE, hero(DEMON_HUNTER, false)));
		this.player.getHeroes().remove(this.paladin);
		assertFalse(order(this.altar, REVIVE, this.paladin));
		assertNothingHappened();
	}

	@Test
	void anOrderWithoutATargetRevivesNobody() {
		for (final int orderId : new int[] { this.paladin.getHandleId(), PALADIN.getValue(), REVIVE, FIRST_PLACE }) {
			assertFalse(call("IssueImmediateOrderById", handle(this.altar), IntegerJassValue.of(orderId)));
			assertFalse(this.altar.order(this.game, orderId, null));
		}
		assertNothingHappened();
	}

	@Test
	void theButtonOfAHeroCarriesTheHeroAsItsTarget() {
		final CUnit second = hero(DEMON_HUNTER, true);
		final CAbility ability = this.altar.getAbilities().get(0);
		final int orderId = CAbilityReviveHero.getReviveOrderId(1);
		assertEquals(FIRST_PLACE + 1, orderId);
		assertSame(second, ability.getCommandCardTarget(this.game, this.altar, orderId));
		assertNull(ability.getCommandCardTarget(this.game, this.altar, 851976));
		this.game.getDefaultPlayerUnitOrderExecutor(0).issueTargetOrder(this.altar.getHandleId(),
				ability.getHandleId(), orderId, second.getHandleId(), false);
		assertReviving(this.altar, second);
		assertEquals(List.of(orderId + " " + second.getHandleId()), this.issued);
	}

	@Test
	void thePlayersListHasTwelvePlaces() {
		assertEquals(852038, CAbilityReviveHero.getReviveOrderId(11));
		assertEquals(0, CAbilityReviveHero.getReviveOrderId(12));
	}

	/** What the command card's button says is missing. */
	private String missing() {
		final String[] missing = { "hidden" };
		this.altar.getAbilities().get(0).checkCanUse(this.game, this.altar, 0, FIRST_PLACE, false,
				(AbilityActivationReceiver) Proxy.newProxyInstance(getClass().getClassLoader(),
						new Class<?>[] { AbilityActivationReceiver.class }, (proxy, method, args) -> {
							if (method.getName().equals("useOk")) {
								missing[0] = "nothing";
							}
							else if (method.getName().equals("activationCheckFailed")) {
								missing[0] = (String) args[0];
							}
							return null;
						}));
		return missing[0];
	}

	@Test
	void goldIsMissedBeforeLumberAndLumberBeforeFood() {
		this.player.setFoodUsed(48);
		this.player.setGold(424);
		this.player.setLumber(99);
		assertEquals(CommandStringErrorKeys.NOT_ENOUGH_GOLD, missing());
		this.player.setGold(425);
		assertEquals(CommandStringErrorKeys.NOT_ENOUGH_LUMBER, missing());
		this.player.setLumber(100);
		assertEquals(CommandStringErrorKeys.NOT_ENOUGH_FOOD, missing());
		assertFalse(order(this.altar, REVIVE, this.paladin));
		this.player.setFoodUsed(45);
		assertEquals("nothing", missing());
	}

	@Test
	void farmsAreAskedForOnlyWhenTheAltarIsIdle() {
		final CUnit second = hero(DEMON_HUNTER, true);
		assertTrue(order(this.altar, REVIVE, this.paladin));
		this.player.setFoodUsed(48);
		assertTrue(order(this.altar, REVIVE, second));
		assertEquals(second.getHandleId(), this.altar.getBuildQueue()[1].getValue());
	}

	@Test
	void theFoodCeilingRefusesAWaitingHeroToo() {
		final CUnit second = hero(DEMON_HUNTER, true);
		assertTrue(order(this.altar, REVIVE, this.paladin));
		this.player.setFoodUsed(96);
		assertFalse(order(this.altar, REVIVE, second));
		assertNull(this.altar.getBuildQueue()[1]);
	}

	private boolean produceHero(final War3ID typeId) {
		final AIController ai = TestObjects.allocate(AIController.class);
		TestObjects.set(ai, "simulation", this.game);
		TestObjects.set(ai, "player", this.player);
		TestObjects.set(ai, "countCache", new HashMap<War3ID, int[]>());
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "typeId", typeId);
		try {
			final Method produce = AIProduction.class.getDeclaredMethod("produceHero", AIController.class,
					CUnitType.class);
			produce.setAccessible(true);
			return (Boolean) produce.invoke(null, ai, type);
		}
		catch (final ReflectiveOperationException exc) {
			throw new IllegalStateException(exc);
		}
	}

	@Test
	void theComputerPlayerUsesTheFirstIdleAltar() {
		final CUnit second = altar();
		final CUnit demonHunter = hero(DEMON_HUNTER, true);
		assertTrue(order(second, REVIVE, demonHunter));
		this.issued.clear();
		this.game.getUnits().remove(this.altar);
		this.game.getUnits().add(this.altar);
		assertTrue(produceHero(PALADIN));
		assertEquals(this.paladin.getHandleId(), this.altar.getBuildQueue()[0].getValue());
		assertNull(second.getBuildQueue()[1]);
		assertEquals(List.of(REVIVE + " " + this.paladin.getHandleId()), this.issued);
	}

	@Test
	void theComputerPlayerKnowsAHeroThatDiedInAnotherForm() {
		final CUnit demonHunter = hero(DEMON_FORM, true);
		final CUnitType own = TestObjects.allocate(CUnitType.class);
		TestObjects.set(own, "typeId", DEMON_HUNTER);
		final ABTimedTransformationBuff form = TestObjects.allocate(ABTimedTransformationBuff.class);
		TestObjects.set(form, "targetType", own);
		demonHunter.keepFormUntilRevived(form);
		assertTrue(produceHero(DEMON_HUNTER));
		assertTrue(demonHunter.getHeroData().isReviving());
	}
}
