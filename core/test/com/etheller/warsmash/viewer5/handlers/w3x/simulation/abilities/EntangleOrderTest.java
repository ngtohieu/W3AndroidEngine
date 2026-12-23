package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.function.Consumer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.trigger.RemovableTriggerEvent;
import com.etheller.interpreter.ast.scope.trigger.Trigger;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CGameplayConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CPlayerStateListener.CPlayerStateNotifier;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitAnimationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWidget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.HandleIdAllocator;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityEntangledMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.mine.CAbilityOverlayedMinableMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.root.CAbilityEntangleGoldMine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.skills.CBehaviorTargetSpellBase;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrder;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.COrderNoTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayerScore;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityActivationReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.CommandStringErrorKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * An Entangle Gold Mine order is accepted for every plain gold mine and refused for anything else; a mine out of the
 * range of the tree, which cannot walk, is not entangled, and one within it is taken inside the order call.
 */
class EntangleOrderTest {
	private static final War3ID ID = War3ID.fromString("Aent");
	private static final float CAST_RANGE = 100f;

	static final class TestSimulation extends CSimulation {
		CPlayer player;
		TestUnit entangledMine;
		int minesCreated;

		TestSimulation() {
			super(null, 0, 0, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
					null);
		}

		@Override
		public boolean isScriptOrder() {
			return true;
		}

		@Override
		public CPlayer getPlayer(final int index) {
			return this.player;
		}

		@Override
		public CUnit createUnit(final War3ID typeId, final int playerIndex, final float x, final float y,
				final float facing) {
			this.minesCreated++;
			return this.entangledMine;
		}

		@Override
		public void unitConstructedEvent(final CUnit constructingUnit, final CUnit constructedStructure) {
		}
	}

	static final class NoUnitData extends CUnitData {
		NoUnitData() {
			super(null, null, null, null, null, 0, 0);
		}

		@Override
		public CUnitType getUnitType(final War3ID typeId) {
			return null;
		}
	}

	static final class TestUnit extends CUnit {
		int ordersEnded;
		final List<String> log = new ArrayList<>();
		/** What a script does in a spell event of this unit. */
		Consumer<JassGameEventsWar3> script = event -> {
		};
		CBehavior current;
		COrder order;

		TestUnit(final int handleId, final float x, final CUnitType type) {
			super(handleId, 0, x, 0f, 100f, ID, 0f, 100f, 100, 0f, 0, 0, 0, 0, type);
		}

		@Override
		public CBehavior pollNextOrderBehavior(final CSimulation game) {
			this.ordersEnded++;
			return null;
		}

		@Override
		public void add(final CSimulation simulation, final CAbility ability) {
			getAbilities().add(ability);
		}

		@Override
		public CBehavior getCurrentBehavior() {
			return this.current;
		}

		@Override
		public COrder getCurrentOrder() {
			return this.order;
		}

		@Override
		public void fireSpellEvents(final CSimulation game, final JassGameEventsWar3 event, final CAbility ability,
				final AbilityTarget target) {
			this.log.add(event.name().substring("EVENT_UNIT_SPELL_".length())
					+ ((target != null) && ((CUnit) target).isHidden() ? " mine hidden" : "") + " mana " + (int) getMana());
			this.script.accept(event);
		}

		@Override
		public void beginCooldown(final CSimulation game, final War3ID abilityId, final float cooldownDuration) {
			this.log.add("cooldown " + (int) cooldownDuration);
		}

		@Override
		public RemovableTriggerEvent addDeathEvent(final GlobalScope globalScope, final Trigger trigger) {
			return null;
		}

		@Override
		public boolean isInvulnerable() {
			return true;
		}
	}

	static final class Receiver implements AbilityTargetCheckReceiver<CWidget> {
		CWidget target;
		String failure;

		@Override
		public void targetOk(final CWidget target) {
			this.target = target;
		}

		@Override
		public void notAnActiveAbility() {
			this.failure = "not active";
		}

		@Override
		public void orderIdNotAccepted() {
			this.failure = "order id";
		}

		@Override
		public void targetCheckFailed(final String commandStringErrorKey) {
			this.failure = commandStringErrorKey;
		}
	}

	private TestSimulation game;
	private TestUnit tree;
	private CAbilityEntangleGoldMine entangle;

	private static Object ignoring(final Class<?> type) {
		return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, arguments) -> null);
	}

	private static TestUnit unit(final int handleId, final float x) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.of(CTargetType.STRUCTURE));
		TestObjects.set(type, "defenseType", CDefenseType.values()[0]);
		TestObjects.set(type, "attacks", new ArrayList<>());
		final TestUnit unit = new TestUnit(handleId, x, type);
		TestObjects.set(unit, "unitAnimationListener", ignoring(CUnitAnimationListener.class));
		return unit;
	}

	private static TestUnit with(final TestUnit unit, final CAbility ability) {
		unit.getAbilities().add(ability);
		return unit;
	}

	private static TestUnit mine(final float x) {
		return with(unit(2, x), new CAbilityGoldMine(3, ID, ID, 12500, 1f, 1));
	}

	@BeforeEach
	void setUp() {
		this.game = TestObjects.allocate(TestSimulation.class);
		this.game.player = TestObjects.allocate(CPlayer.class);
		TestObjects.set(this.game.player, "scores", new int[CPlayerScore.VALUES.length]);
		TestObjects.set(this.game.player, "stateNotifier", new CPlayerStateNotifier());
		TestObjects.set(this.game.player, "rawcodeToTechtreeInProgress", new HashMap<>());
		TestObjects.set(this.game.player, "rawcodeToTechtreeUnlocked", new HashMap<>());
		TestObjects.set(this.game, "queuedRequirementUpdates", new HashMap<>());
		TestObjects.set(this.game, "postUpdateCallbacks", new ArrayList<>());
		TestObjects.set(this.game, "unitData", TestObjects.allocate(NoUnitData.class));
		TestObjects.set(this.game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(this.game, "gameplayConstants", TestObjects.allocate(CGameplayConstants.class));
		TestObjects.set(this.game, "simulationRenderController",
				ignoring(SimulationRenderController.class));
		this.game.entangledMine = with(unit(5, CAST_RANGE), new CAbilityEntangledMine(6, ID, ID));
		this.tree = unit(1, 0f);
		this.tree.setMoveBehavior(null);
		this.entangle = new CAbilityEntangleGoldMine(4, ID);
		this.entangle.setCastRange(CAST_RANGE);
		allow(CTargetType.STRUCTURE);
		this.entangle.onAdd(this.game, this.tree);
	}

	private void allow(final CTargetType type) {
		this.entangle.setTargetsAllowed(EnumSet.of(type, CTargetType.INVULNERABLE, CTargetType.VULNERABLE));
	}

	private Receiver check(final CWidget target, final int orderId) {
		final Receiver receiver = new Receiver();
		this.entangle.checkCanTarget(this.game, this.tree, 0, orderId, false, target, receiver);
		return receiver;
	}

	private void assertAccepted(final CWidget target) {
		for (final int orderId : new int[] { OrderIds.entangle, OrderIds.entangleinstant }) {
			final Receiver receiver = check(target, orderId);
			assertNull(receiver.failure);
			assertSame(target, receiver.target);
		}
	}

	private void assertRefused(final CWidget target) {
		for (final int orderId : new int[] { OrderIds.entangle, OrderIds.entangleinstant }) {
			final Receiver receiver = check(target, orderId);
			assertNull(receiver.target);
			assertEquals(CommandStringErrorKeys.MUST_TARGET_A_GOLD_MINE, receiver.failure);
		}
	}

	@Test
	void aMineInRangeIsAcceptedAndTakenInsideTheOrder() {
		for (final int orderId : new int[] { OrderIds.entangle, OrderIds.entangleinstant }) {
			setUp();
			this.tree.setMana(60);
			this.entangle.setManaCost(25);
			this.entangle.setCooldown(7);
			final TestUnit mine = mine(CAST_RANGE);
			assertAccepted(mine);
			assertNull(this.entangle.begin(this.game, this.tree, 0, orderId, false, mine));
			assertTrue(mine.isHidden());
			assertEquals(1, this.game.minesCreated);
			assertEquals(orderId == OrderIds.entangle, this.game.entangledMine.isConstructing());
			assertEquals(Arrays.asList("CHANNEL mana 60", "CAST mana 60", "EFFECT mana 60", "cooldown 7",
					"FINISH mine hidden mana 35", "ENDCAST mine hidden mana 35"), this.tree.log);
			assertEquals(1, this.tree.ordersEnded);
		}
	}

	@Test
	void aTakenMineRefusesASecondOrder() {
		final TestUnit mine = mine(CAST_RANGE);
		this.entangle.begin(this.game, this.tree, 0, OrderIds.entangle, false, mine);
		assertRefused(mine);
		for (final int orderId : new int[] { OrderIds.entangle, OrderIds.entangleinstant }) {
			final BooleanAbilityActivationReceiver receiver = new BooleanAbilityActivationReceiver();
			this.entangle.checkCanUse(this.game, this.tree, 0, orderId, false, receiver);
			assertFalse(receiver.isOk());
		}
	}

	@Test
	void aScriptThatOrdersTheSameMineInTheCastEventTakesItOnce() {
		final TestUnit mine = mine(CAST_RANGE);
		this.tree.script = event -> {
			if ((event == JassGameEventsWar3.EVENT_UNIT_SPELL_CAST) && !mine.isHidden()) {
				this.tree.script = again -> {
				};
				this.entangle.begin(this.game, this.tree, 0, OrderIds.entangle, false, mine);
			}
		};
		this.entangle.begin(this.game, this.tree, 0, OrderIds.entangle, false, mine);
		assertEquals(1, this.game.minesCreated);
	}

	@Test
	void anOrderAScriptGivesBeforeTheEffectEndsTheCast() {
		final TestUnit mine = mine(CAST_RANGE);
		final CBehavior ordered = TestObjects.allocate(CBehaviorStop.class);
		this.tree.script = event -> this.tree.current = ordered;
		assertSame(ordered, this.entangle.begin(this.game, this.tree, 0, OrderIds.entangle, false, mine));
		assertFalse(mine.isHidden());
		assertEquals(Arrays.asList("CHANNEL mana 0", "ENDCAST mana 0"), this.tree.log);
		assertEquals(0, this.tree.ordersEnded);
	}

	/** A stop leaves the tree as idle as it was, only its order is another one. */
	private TestUnit mineOfATreeStoppedIn(final JassGameEventsWar3 stopped) {
		this.tree.setMana(60);
		this.entangle.setManaCost(25);
		this.entangle.setCooldown(7);
		this.tree.getAbilities().add(this.entangle);
		this.tree.current = this.tree.getStopBehavior();
		this.tree.script = event -> {
			if (event == stopped) {
				this.tree.order = new COrderNoTarget(0, 0, OrderIds.stop, false);
			}
		};
		final TestUnit mine = mine(CAST_RANGE);
		assertNull(this.entangle.begin(this.game, this.tree, 0, OrderIds.entangle, false, mine));
		return mine;
	}

	@Test
	void aTreeStoppedInTheEffectEventPaysButDoesNotTakeTheMine() {
		assertFalse(mineOfATreeStoppedIn(JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT).isHidden());
		assertEquals(0, this.game.minesCreated);
		assertEquals(Arrays.asList("CHANNEL mana 60", "CAST mana 60", "EFFECT mana 60", "cooldown 7",
				"ENDCAST mana 35"), this.tree.log);
	}

	@Test
	void aTreeStoppedBeforeTheEffectDoesNotCast() {
		assertFalse(mineOfATreeStoppedIn(JassGameEventsWar3.EVENT_UNIT_SPELL_CAST).isHidden());
		assertEquals(Arrays.asList("CHANNEL mana 60", "CAST mana 60", "ENDCAST mana 60"), this.tree.log);
	}

	@Test
	void aTreeStoppedInTheChannelEventFinishesAfterItsEndOfCast() {
		assertFalse(mineOfATreeStoppedIn(JassGameEventsWar3.EVENT_UNIT_SPELL_CHANNEL).isHidden());
		assertEquals(Arrays.asList("CHANNEL mana 60", "ENDCAST mana 60", "FINISH mana 60"), this.tree.log);
	}

	@Test
	void aScriptThatOrdersTheSameMineInTheEffectEventTakesItOnce() {
		final TestUnit mine = mine(CAST_RANGE);
		this.tree.script = event -> {
			if (event == JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT) {
				this.tree.script = again -> {
				};
				this.entangle.begin(this.game, this.tree, 0, OrderIds.entangle, false, mine);
			}
		};
		this.entangle.begin(this.game, this.tree, 0, OrderIds.entangle, false, mine);
		assertEquals(1, this.game.minesCreated);
	}

	@Test
	void aTreeThatWalksGoesToAMineOutOfRange() {
		this.tree.setMoveBehavior(new CBehaviorMove(this.tree));
		final TestUnit mine = mine(CAST_RANGE + 200);
		final CBehavior behavior = this.entangle.begin(this.game, this.tree, 0, OrderIds.entangle, false, mine);
		assertSame(this.tree.getMoveBehavior(), behavior);
		assertTrue(this.tree.getMoveBehavior().getRangedBehavior() instanceof CBehaviorTargetSpellBase);
		assertFalse(mine.isHidden());
		assertTrue(this.tree.log.isEmpty());
		assertEquals(0, this.tree.ordersEnded);
	}

	@Test
	void theAllowedTargetsDoNotRefuseAMine() {
		allow(CTargetType.AIR);
		assertAccepted(mine(CAST_RANGE));
	}

	@Test
	void aMineOutOfRangeIsAcceptedAndTheOrderEndsWithoutACast() {
		final TestUnit mine = mine(CAST_RANGE + 200);
		assertAccepted(mine);
		assertNull(this.entangle.begin(this.game, this.tree, 0, OrderIds.entangle, false, mine));
		assertEquals(1, this.tree.ordersEnded);
	}

	/** An order a unit gives itself begins its cast from up to 64 farther than the cast range. */
	@Test
	void anOrderOfItsOwnReachesNoFartherThanTheCastRange() {
		final TestUnit mine = mine(CAST_RANGE + 30);
		assertAccepted(mine);
		assertNull(this.entangle.begin(this.game, this.tree, 0, OrderIds.entangle, true, mine));
		assertEquals(1, this.tree.ordersEnded);
	}

	@Test
	void anEntangledMineIsRefused() {
		assertRefused(with(unit(2, CAST_RANGE), new CAbilityEntangledMine(3, ID, ID)));
	}

	@Test
	void aHauntedMineIsRefused() {
		assertRefused(with(unit(2, CAST_RANGE), new CAbilityOverlayedMinableMine(3, ID, ID, 0, 1f, 1)));
	}

	@Test
	void theHiddenMineUnderAnEntangledOneIsRefused() {
		final TestUnit mine = mine(CAST_RANGE);
		mine.setHidden(true);
		assertRefused(mine);
	}

	@Test
	void anotherUnitIsRefused() {
		assertRefused(unit(2, CAST_RANGE));
	}

	@Test
	void aDeadMineIsRefused() {
		final TestUnit mine = mine(CAST_RANGE);
		TestObjects.set(mine, "life", 0f);
		final Receiver receiver = check(mine, OrderIds.entangle);
		assertNull(receiver.target);
		assertEquals(CommandStringErrorKeys.MUST_TARGET_A_UNIT_WITH_THIS_ACTION, receiver.failure);
	}

	@Test
	void aTreeWithAMineCannotUseIt() {
		final BooleanAbilityActivationReceiver receiver = new BooleanAbilityActivationReceiver();
		this.entangle.checkCanUse(this.game, this.tree, 0, OrderIds.entangle, false, receiver);
		assertTrue(receiver.isOk());
		TestObjects.set(this.entangle, "entangledMine", mine(CAST_RANGE));
		final BooleanAbilityActivationReceiver second = new BooleanAbilityActivationReceiver();
		this.entangle.checkCanUse(this.game, this.tree, 0, OrderIds.entangle, false, second);
		assertFalse(second.isOk());
	}

	@Test
	void theWorkersInsideTheMineComeOutBeforeItIsHidden() {
		final List<String> log = new ArrayList<>();
		final TestUnit mine = unit(2, CAST_RANGE);
		with(mine, new CAbilityGoldMine(3, ID, ID, 12500, 1f, 1) {
			@Override
			public void letMinersOut(final CSimulation game) {
				log.add(mine.isHidden() ? "hidden" : "shown");
			}
		});
		this.entangle.doEffect(this.game, this.tree, mine);
		assertEquals(List.of("shown"), log);
		assertTrue(mine.isHidden());
	}

	@Test
	void aTreeWhoseMineWasRemovedCanEntangleAgain() {
		this.entangle.doEffect(this.game, this.tree, mine(CAST_RANGE));
		assertSame(this.game.entangledMine, TestObjects.get(this.entangle, "entangledMine"));
		this.entangle.onTick(this.game, this.tree);
		assertSame(this.game.entangledMine, TestObjects.get(this.entangle, "entangledMine"));

		TestObjects.set(this.game.entangledMine, "removedFromGame", true);
		this.entangle.onTick(this.game, this.tree);
		assertNull(TestObjects.get(this.entangle, "entangledMine"));
		assertTrue(this.entangle.isIconShowing());
		assertFalse(this.entangle.isPermanent());
	}
}
