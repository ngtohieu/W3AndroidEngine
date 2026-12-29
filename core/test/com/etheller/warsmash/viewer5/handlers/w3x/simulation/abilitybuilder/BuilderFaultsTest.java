package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.jass.scope.CommonTriggerExecutionScope;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.autocast.CAutocastAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.AbilityBuilderAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.COrderStartTransformation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABBuffSlow;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.event.ABWidgetEvent;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener.ABFinalDamageTakenModificationListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorCategory;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehaviorStop;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CGenericDamageFlags;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIdUtils;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.timers.CTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.JassGameEventsWar3;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CDamageType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;



class BuilderFaultsTest {
	private static final String TARGET = "'targetUnit':{'type':'getCastingUnit'}";

	private final BuilderBench bench = new BuilderBench();
	private final CUnit unit = this.bench.unit(100, 100);

	@Test
	void ordersToChangeFormAreEqualWhenTheyStartTheSameChange() {
		final CBehavior change = new CBehaviorStop(this.unit);
		final CBehavior otherChange = new CBehaviorStop(this.unit);
		final COrderStartTransformation order = new COrderStartTransformation(change, 5);
		assertEquals(order, new COrderStartTransformation(change, 5));
		assertNotEquals(order, new COrderStartTransformation(otherChange, 5));
		assertNotEquals(order, new COrderStartTransformation(change, 6));
	}

	private static CommonTriggerExecutionScope cast(final String ability) {
		final CommonTriggerExecutionScope scope = TestObjects.allocate(CommonTriggerExecutionScope.class);
		TestObjects.set(scope, "spellAbilityId", War3ID.fromString(ability));
		return scope;
	}

	@Test
	void theConditionOfAnEventKnowsTheEventAndAnEventInsideItKeepsItsValues() {
		final String key = ABLocalStoreKeys.EVENTABILITYID + BuilderBench.CAST_ID;
		final List<Object> seen = new ArrayList<>();
		final ABWidgetEvent[] event = new ABWidgetEvent[1];
		final ABCondition isFirst = new ABCondition() {
			@Override
			public Boolean callback(final CSimulation game, final CUnit caster, final Map<String, Object> store,
					final int castId) {
				return War3ID.fromString("Afir").equals(store.get(key));
			}
		};
		final ABAction castAnother = (game, caster, store, castId) -> event[0].fire(caster, cast("Asec"));
		final ABAction look = (game, caster, store, castId) -> seen.add(store.get(key));
		event[0] = new ABWidgetEvent(this.bench.game, this.unit, this.bench.store, BuilderBench.CAST_ID, this.unit,
				JassGameEventsWar3.EVENT_UNIT_SPELL_EFFECT, isFirst, Arrays.asList(castAnother, look));
		event[0].fire(this.unit, cast("Asec"));
		assertTrue(seen.isEmpty());
		event[0].fire(this.unit, cast("Afir"));
		assertEquals(Arrays.asList(War3ID.fromString("Afir")), seen);
		assertTrue(this.bench.store.isEmpty());
	}

	@Test
	void aPercentageOfTheDefenseIsOfTheDefenseOfTheUnit() {
		this.unit.setPermanentDefenseBonus(10);
		final String half = "'defenseValue':{'type':'rawFloat','value':0.5},'percentage':{'type':'rawBoolean','value':'true'}}";
		final String add = "{'type':'addDefenseBonus'," + TARGET + "," + half;
		final String remove = "{'type':'removeDefenseBonus'," + TARGET + "," + half;
		this.bench.run(add, this.unit);
		assertEquals(15f, this.unit.getDefense());
		this.bench.run(add, this.unit);
		assertEquals(20f, this.unit.getDefense());
		this.unit.setPermanentDefenseBonus(20);
		assertEquals(40f, this.unit.getDefense());
		this.bench.run(remove, this.unit);
		this.bench.run(remove, this.unit);
		assertEquals(20f, this.unit.getDefense());
		assertEquals(0f, this.unit.getTotalTemporaryDefenseBonus());
	}

	@Test
	void theFinalDamageCanBeMultiplied() {
		final List<ABAction> actions = Arrays.asList(
				BuilderBench.json(ABAction.class,
						"{'type':'multiplyDamageTakenMultiplier','multiplier':{'type':'rawFloat','value':0.5}}"),
				BuilderBench.json(ABAction.class, "{'type':'subtractTotalDamageDealt','amount':{'type':'rawFloat','value':20}}"));
		assertEquals(40f, new ABFinalDamageTakenModificationListener(this.bench.store, actions, 1, true, 0).onDamage(
				this.bench.game, this.unit, this.unit, new CGenericDamageFlags(true, false), CAttackType.NORMAL,
				CDamageType.NORMAL, 100f));
		assertTrue(this.bench.store.isEmpty());
	}

	@Test
	void aPermanentFormTakesTheAbilityAwayAlsoWhenTheChangeTakesTime() {
		final CAbility ability = this.bench.realAbility("Acha", (BuilderBench.BenchUnit) this.unit, 1, "hfoo", "hkni");
		this.bench.store.put(ABLocalStoreKeys.ABILITY, ability);
		this.bench.run("{'type':'transformUnitInstant','baseUnitId':{'type':'getWar3IDFromString','id':'hfoo'},"
				+ "'alternateUnitId':{'type':'getWar3IDFromString','id':'hkni'},"
				+ "'permanent':{'type':'rawBoolean','value':'true'},'transformTime':{'type':'rawFloat','value':0.1}}", this.unit);
		assertTrue(this.unit.getAbilities().contains(ability));
		this.bench.steps(3);
		assertEquals(War3ID.fromString("hkni"), this.unit.getTypeId());
		assertFalse(this.unit.getAbilities().contains(ability));
	}

	private void attack() {
		this.unit.fireBehaviorChangeEvent(this.bench.game, new CBehaviorStop(this.unit) {
			@Override
			public CBehaviorCategory getBehaviorCategory() {
				return CBehaviorCategory.ATTACK;
			}
		}, false);
	}

	@Test
	void theSpheresOfAUnitComeBackAndTheirTimerStopsUntilOneIsUsedAgain() {
		this.bench.fields.put("Targetattachcount", "2");
		this.bench.cooldown = 1;
		final Map<String, Object> store = ((AbilityBuilderAbility) this.bench.realAbility("Asph",
				(BuilderBench.BenchUnit) this.unit, 1)).getLocalStore();
		final CTimer timer = (CTimer) store.get(ABLocalStoreKeys.combineUserKey("orbTimer", 0));
		final String first = ABLocalStoreKeys.combineUserKey("sph0", 0);
		final String second = ABLocalStoreKeys.combineUserKey("sph1", 0);
		assertFalse(timer.isRunning());
		attack();
		attack();
		assertEquals(Arrays.asList(false, false), Arrays.asList(store.get(first), store.get(second)));
		this.bench.steps(20);
		assertEquals(Arrays.asList(true, false), Arrays.asList(store.get(first), store.get(second)));
		this.bench.steps(20);
		assertEquals(Arrays.asList(true, true), Arrays.asList(store.get(first), store.get(second)));
		assertFalse(timer.isRunning());
		this.bench.steps(15);
		attack();
		this.bench.steps(19);
		assertEquals(false, store.get(first));
		this.bench.steps(1);
		assertEquals(true, store.get(first));
	}

	private static void turnsSlowly(final CUnit unit, final float facing) {
		TestObjects.set(unit.getUnitType(), "turnRate", 0.1f);
		unit.setTurnRate(0.1f);
		unit.setFacing(facing);
	}

	@Test
	void aPairIsFreeAgainWhenOneOfThemIsOrderedAwayWhileItStillTurns() {
		final BuilderBench.BenchUnit archer = this.bench.unit(300, 100);
		final BuilderBench.BenchUnit hippogryph = this.bench.unit(100, 100);
		this.bench.realAbility("Acoa", archer, 1, "hfoo");
		this.bench.realAbility("Acoh", hippogryph, 1, "hfoo");
		turnsSlowly(archer, 0);
		turnsSlowly(hippogryph, 180);
		assertTrue(archer.order(this.bench.game, OrderIdUtils.getOrderId("mounthippogryph"), hippogryph));
		assertEquals(CBehaviorCategory.SPELL, archer.getCurrentBehavior().getBehaviorCategory());
		assertEquals(CBehaviorCategory.SPELL, hippogryph.getCurrentBehavior().getBehaviorCategory());
		archer.order(this.bench.game, OrderIds.stop, null);
		assertEquals(CBehaviorCategory.IDLE, archer.getCurrentBehavior().getBehaviorCategory());
		assertEquals(CBehaviorCategory.IDLE, hippogryph.getCurrentBehavior().getBehaviorCategory());
	}

	@Test
	void anArcherSentToAFartherHippogryphWhileItTurnsLeavesTheFirst() {
		final BuilderBench.BenchUnit archer = this.bench.unit(300, 100);
		final BuilderBench.BenchUnit near = this.bench.unit(100, 100);
		final BuilderBench.BenchUnit far = this.bench.unit(2000, 100);
		turnsSlowly(archer, 0);
		turnsSlowly(near, 180);
		archer.add(this.bench.game, new CAbilityMove(900));
		far.add(this.bench.game, new CAbilityMove(901));
		this.bench.realAbility("Acoa", archer, 1, "hfoo");
		this.bench.realAbility("Acoh", near, 1, "hfoo");
		this.bench.realAbility("Acoh", far, 1, "hfoo");
		final int mount = OrderIdUtils.getOrderId("mounthippogryph");
		assertTrue(archer.order(this.bench.game, mount, near));
		assertTrue(archer.order(this.bench.game, mount, far));
		assertEquals(archer.getMoveBehavior(), archer.getCurrentBehavior());
		assertEquals(far.getMoveBehavior(), far.getCurrentBehavior());
		assertEquals(CBehaviorCategory.IDLE, near.getCurrentBehavior().getBehaviorCategory());
		archer.order(this.bench.game, OrderIds.stop, null);
		assertEquals(CBehaviorCategory.IDLE, far.getCurrentBehavior().getBehaviorCategory());
	}

	@Test
	void anArcherSentToAnotherHippogryphOnItsWayLeavesTheFirst() {
		final BuilderBench.BenchUnit archer = this.bench.unit(1000, 100);
		final BuilderBench.BenchUnit first = this.bench.unit(2000, 100);
		final BuilderBench.BenchUnit second = this.bench.unit(3000, 100);
		int move = 900;
		for (final BuilderBench.BenchUnit walker : Arrays.asList(archer, first, second)) {
			walker.add(this.bench.game, new CAbilityMove(move++));
		}
		this.bench.realAbility("Acoa", archer, 1, "hfoo");
		this.bench.realAbility("Acoh", first, 1, "hfoo");
		this.bench.realAbility("Acoh", second, 1, "hfoo");
		final int mount = OrderIdUtils.getOrderId("mounthippogryph");
		assertTrue(archer.order(this.bench.game, mount, first));
		assertTrue(archer.order(this.bench.game, mount, first));
		assertEquals(first.getMoveBehavior(), first.getCurrentBehavior());
		assertTrue(archer.order(this.bench.game, mount, second));
		assertEquals(CBehaviorCategory.IDLE, first.getCurrentBehavior().getBehaviorCategory());
		assertEquals(archer.getMoveBehavior(), archer.getCurrentBehavior());
		assertEquals(second.getMoveBehavior(), second.getCurrentBehavior());
		archer.order(this.bench.game, OrderIds.stop, null);
		assertEquals(CBehaviorCategory.IDLE, second.getCurrentBehavior().getBehaviorCategory());
	}

	private ABBuffSlow slow(final String buff, final float part) {
		final ABBuffSlow slow = new ABBuffSlow(800 + this.unit.getAbilities().size(), War3ID.fromString(buff),
				this.bench.store, null, this.unit, 5, part, part, false);
		this.unit.add(this.bench.game, slow);
		return slow;
	}

	private void color(final float... color) {
		this.bench.game.changeUnitVertexColor(this.unit, color[0], color[1], color[2], color[3]);
	}

	@Test
	void aSlowGivesTheColorItFoundBackAlsoWithAnotherSlowAndAColorOfAScript() {
		final float[] own = { 0.5f, 1f, 0.25f, 0.75f };
		color(own);
		final ABBuffSlow only = slow("Bfro", 0.1f);
		final float[] slowed = this.unit.getVertexColor();
		// The blue of the type's tint covers the script's color; only the alpha is the unit's.
		assertArrayEquals(new float[] { 0.6f, 0.6f, 1, 0.75f }, slowed);
		this.unit.remove(this.bench.game, only);
		assertArrayEquals(own, this.unit.getVertexColor());

		for (final boolean firstEndsFirst : new boolean[] { true, false }) {
			final ABBuffSlow first = slow("Bfro", 0.1f);
			final ABBuffSlow second = slow("Bslo", 0.2f);
			this.unit.remove(this.bench.game, firstEndsFirst ? first : second);
			assertArrayEquals(slowed, this.unit.getVertexColor());
			this.unit.remove(this.bench.game, firstEndsFirst ? second : first);
			assertArrayEquals(own, this.unit.getVertexColor());
		}

		for (final boolean turnsInvisible : new boolean[] { true, false }) {
			// A spell changes the alpha alone during the slow, and that change stays.
			color(new float[] { 0.5f, 1f, 0.25f, turnsInvisible ? 0.75f : 0.375f });
			final ABBuffSlow slow = slow("Bfro", 0.1f);
			color(new float[] { 0.6f, 0.6f, 1, turnsInvisible ? 0.375f : 0.75f });
			this.unit.remove(this.bench.game, slow);
			assertArrayEquals(new float[] { 0.5f, 1f, 0.25f, turnsInvisible ? 0.375f : 0.75f },
					this.unit.getVertexColor());
		}

		final float[] scripted = { 0, 0, 1, 1 };
		final ABBuffSlow before = slow("Bfro", 0.1f);
		color(scripted);
		final ABBuffSlow after = slow("Bslo", 0.2f);
		this.unit.remove(this.bench.game, before);
		this.unit.remove(this.bench.game, after);
		assertArrayEquals(scripted, this.unit.getVertexColor());
	}

	@Test
	void aBurningBuildingCanBeRepairedOnlyWhenTheDataAllowsIt() {
		for (final String repairsAllowed : new String[] { "0", "1" }) {
			final BuilderBench bench = new BuilderBench();
			final BuilderBench.BenchUnit building = bench.unit(200, 100);
			bench.ability("Aliq", 0, 5, "8", "0.5", "0.5", repairsAllowed);
			bench.store.put(ABLocalStoreKeys.ATTACKTARGET + BuilderBench.CAST_ID, building);
			final CUnit rider = bench.unit(100, 100);
			bench.run(bench.config.getReuseActions().get("setup"), rider);
			bench.run(bench.config.getReuseActions().get("onHit"), rider);
			assertEquals("0".equals(repairsAllowed), TestObjects.get(TestObjects.get(building, "blocked"), "repairBlocked"));
			assertEquals(1, building.getAbilities().size());
		}
	}

	@Test
	void aLoopLeavesNoCountAndGivesTheOneAroundItItsOwnBack() {
		final String remember = "{'type':'storeValueLocally','key':{'type':'catStrings','stringList':[{'type':'rawString','value':'%s'},"
				+ "{'type':'i2s','value':{'type':'iterator'}}]},'instanceValue':{'type':'rawBoolean','value':'false'},"
				+ "'valueToStore':{'type':'iterator'}}";
		this.bench.run("{'type':'for','times':{'type':'rawInteger','value':2},'actions':[{'type':'for','times':"
				+ "{'type':'rawInteger','value':3},'actions':[" + String.format(remember, "inner") + "]},"
				+ String.format(remember, "outer") + "]}", this.unit);
		final Map<String, Object> seen = new TreeMap<>(this.bench.store);
		assertEquals("{__inner0=0, __inner1=1, __inner2=2, __outer0=0, __outer1=1}", seen.toString());
	}

	@Test
	void theCheckForSomeoneToReplenishEndsAtTheFirstOneFound() {
		final BuilderBench bench = new BuilderBench();
		final BuilderBench.BenchUnit statue = bench.unit(100, 100);
		for (int i = 0; i < 5; i++) {
			bench.unit(100, 120 + (i * 20)).setLife(bench.game, 10f);
		}
		final CAutocastAbility ability = (CAutocastAbility) bench.realAbility("Arpl", statue, 1, "10", "0", "0", "0", "5");
		final BooleanAbilityTargetCheckReceiver<Void> receiver = new BooleanAbilityTargetCheckReceiver<>();
		statue.reachesAsked = 0;
		ability.checkCanAutoTargetNoTarget(bench.game, statue, 0, ability.getBaseOrderId(), receiver);
		assertTrue(receiver.isTargetable());
		assertTrue(statue.reachesAsked <= 2, statue.reachesAsked + " units looked at");
	}
}
