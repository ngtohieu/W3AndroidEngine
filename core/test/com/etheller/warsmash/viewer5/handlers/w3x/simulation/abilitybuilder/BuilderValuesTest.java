package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityMove;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.util.CBuffStun;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.abilitycallbacks.ABAbilityCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.buffcallbacks.ABBuffCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.idcallbacks.ABIDCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.integercallbacks.ABIntegerCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.list.ABSortableListCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.locationcallbacks.ABLocationCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.projectile.ABProjectileCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.targetcallbacks.ABTargetCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedTickingBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABLocalStoreKeys;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener.ABAbilityEffectReactionListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.listener.ABAbilityProjReactionListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.timer.ABTimer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.projectile.CAbilityProjectile;

/** What the value blocks of abilities give and what they leave alone. */
class BuilderValuesTest {
	private final BuilderBench bench = new BuilderBench();

	@Test
	void aRandomPointLeavesThePointItIsChosenAroundWhereItIs() {
		final CUnit caster = this.bench.unit(100, 100);
		final AbilityPointTarget target = new AbilityPointTarget(1000, 1000);
		this.bench.store.put(ABLocalStoreKeys.ABILITYTARGETEDLOCATION + BuilderBench.CAST_ID, target);
		final AbilityPointTarget point = BuilderBench.json(ABLocationCallback.class,
				"{'type':'randomLocationInRange','origin':{'type':'getTargetedLocation'},"
						+ "'range':{'type':'rawFloat','value':300}}")
				.callback(this.bench.game, caster, this.bench.store, BuilderBench.CAST_ID);
		assertNotEquals(1000f, point.getX());
		assertEquals(1000f, target.getX());
		assertEquals(1000f, target.getY());
	}

	@Test
	void aBuffIsFoundByItsIdWhicheverAbilityGaveIt() {
		final CUnit unit = this.bench.unit(100, 100);
		final CBuff buff = new ABTimedBuff(1000, War3ID.fromString("Bslo"), this.bench.store, null, unit, 5, false,
				null, null, null, 0, false, false, true);
		unit.add(this.bench.game, buff);
		this.bench.store.put(ABLocalStoreKeys.ABILITYTARGETEDUNIT + BuilderBench.CAST_ID, unit);
		final String asked = "'unit':{'type':'getAbilityTargetedUnit'},'id':{'type':'getWar3IDFromString','id':'Bslo'}}";
		assertTrue(BuilderBench.json(ABCondition.class, "{'type':'doesUnitHaveBuff'," + asked)
				.callback(this.bench.game, unit, this.bench.store, BuilderBench.CAST_ID));
		assertSame(buff, BuilderBench.json(ABBuffCallback.class, "{'type':'getBuffById'," + asked)
				.callback(this.bench.game, unit, this.bench.store, BuilderBench.CAST_ID));
	}

	private <T> T made(final Class<T> type, final String text) {
		return BuilderBench.json(type, text);
	}

	@Test
	void theLastMissileOfACastIsKnown() {
		final CUnit unit = this.bench.unit(100, 100);
		this.bench.store.put(ABLocalStoreKeys.ABILITYTARGETEDUNIT + BuilderBench.CAST_ID, unit);
		final int before = this.bench.store.size();
		this.bench.run("{'type':'createUnitTargetedProjectile','source':{'type':'getCastingUnit'},"
				+ "'target':{'type':'getAbilityTargetedUnit'},'id':{'type':'getWar3IDFromString','id':'AHtb'}}", unit);
		assertNotNull(made(ABProjectileCallback.class, "{'type':'getLastCreatedProjectile'}").callback(this.bench.game,
				unit, this.bench.store, BuilderBench.CAST_ID));
		assertEquals(before + 1, this.bench.store.size());
	}

	@Test
	void aReactionKnowsTheAbilityTheMissileAndTheTargetItAnswers() {
		final CUnit attacker = this.bench.unit(100, 100);
		final CUnit target = this.bench.unit(200, 100);
		final CAbility ability = new CAbilityMove(1);
		final CAbilityProjectile missile = TestObjects.allocate(CAbilityProjectile.class);
		final List<Object> seen = new ArrayList<>();
		final ABAction look = (game, caster, store, castId) -> {
			seen.add(made(ABUnitCallback.class, "{'type':'getReactionAbilityTargetUnit'}").callback(game, caster, store,
					castId));
			seen.add(made(ABAbilityCallback.class, "{'type':'getReactionAbility'}").callback(game, caster, store, castId));
			seen.add(made(ABProjectileCallback.class, "{'type':'getReactionAbilityProjectile'}").callback(game, caster,
					store, castId));
		};
		new ABAbilityEffectReactionListener(this.bench.store, Arrays.asList(look), 3, true).onHit(this.bench.game,
				attacker, target, ability);
		new ABAbilityProjReactionListener(this.bench.store, Arrays.asList(look), 3, true).onHit(this.bench.game,
				attacker, target, missile);
		assertEquals(Arrays.asList(target, ability, null, target, null, missile), seen);
	}

	@Test
	void aSortedListIsTakenFromAnArgumentAndFromACondition() {
		final CUnit unit = this.bench.unit(100, 100);
		final List<Integer> list = Arrays.asList(3, 1, 2);
		this.bench.store.put(ABLocalStoreKeys.combineUserInstanceKey("list", BuilderBench.CAST_ID), list);
		final String stored = "{'type':'getStoredSortableListByKey','key':{'type':'rawString','value':'list'}}";
		this.bench.store.put(ABLocalStoreKeys.combineArgumentKey("wanted"), made(ABSortableListCallback.class, stored));
		assertSame(list, made(ABSortableListCallback.class,
				"{'type':'argumentSortableList','name':{'type':'rawString','value':'wanted'}}").callback(this.bench.game,
						unit, this.bench.store, BuilderBench.CAST_ID));
		assertSame(list, made(ABSortableListCallback.class,
				"{'type':'inlineConditionSortableList','condition':{'type':'rawBoolean','value':'true'},'pass':" + stored
						+ ",'fail':" + stored + "}").callback(this.bench.game, unit, this.bench.store, BuilderBench.CAST_ID));
	}

	@Test
	void theTargetOfACastMayBeAnItemOrADestructable() {
		final CUnit unit = this.bench.unit(100, 100);
		final ABTargetCallback target = made(ABTargetCallback.class, "{'type':'getAbilityTarget'}");
		final CDestructable tree = TestObjects.allocate(CDestructable.class);
		this.bench.store.put(ABLocalStoreKeys.ABILITYTARGETEDDESTRUCTABLE + BuilderBench.CAST_ID, tree);
		assertSame(tree, target.callback(this.bench.game, unit, this.bench.store, BuilderBench.CAST_ID));
		final CItem item = TestObjects.allocate(CItem.class);
		this.bench.store.put(ABLocalStoreKeys.ABILITYTARGETEDITEM + BuilderBench.CAST_ID, item);
		assertSame(item, target.callback(this.bench.game, unit, this.bench.store, BuilderBench.CAST_ID));
	}

	@Test
	void theSlotOfANamedItemIsItsOwnAndNotThatOfTheItemWithTheAbility() {
		final CUnit unit = this.bench.unit(100, 100);
		final CItem item = TestObjects.allocate(CItem.class);
		this.bench.store.put(ABLocalStoreKeys.ITEMSLOT, 4);
		this.bench.store.put(ABLocalStoreKeys.ABILITYTARGETEDITEM + BuilderBench.CAST_ID, item);
		assertEquals(4, made(ABIntegerCallback.class, "{'type':'getItemSlot'}").callback(this.bench.game, unit,
				this.bench.store, BuilderBench.CAST_ID));
		assertNull(made(ABIntegerCallback.class, "{'type':'getItemSlot','item':{'type':'getAbilityTargetedItem'}}")
				.callback(this.bench.game, unit, this.bench.store, BuilderBench.CAST_ID));
	}

	@Test
	void withoutAFilterEveryBuffCountsAndIsDispelled() {
		final CUnit unit = this.bench.unit(100, 100);
		unit.add(this.bench.game, buff("Bslo", unit));
		unit.add(this.bench.game, buff("Bcrs", unit));
		assertEquals(2, made(ABIntegerCallback.class, "{'type':'countBuffsOnUnitMatchingCondition'}")
				.callback(this.bench.game, unit, this.bench.store, BuilderBench.CAST_ID));
		this.bench.run("{'type':'dispelBuffs'}", unit);
		assertEquals(0, unit.getAbilities().size());
	}

	private CBuff buff(final String id, final CUnit source) {
		return new ABTimedBuff(1000, War3ID.fromString(id), this.bench.store, null, source, 5, false, null, null, null,
				0, false, false, true);
	}

	@Test
	void theCastRangeIsSetOnAnAbilityThatIsNotToggledToo() {
		final CUnit unit = this.bench.unit(100, 100);
		this.bench.ability("Aslo", 0, 0, "100");
		this.bench.run("{'type':'setAbilityCastRange','range':{'type':'rawFloat','value':350}}", unit);
		assertEquals(350f, this.bench.castRange);
	}

	@Test
	@SuppressWarnings("unchecked")
	void anEffectAtAnAttachmentTakesTheArtOfTheAbilityWhenNoneIsNamed() {
		final CUnit unit = this.bench.unit(100, 100);
		this.bench.ability("Aslo", 0, 0, "100");
		((Map<Integer, CUnit>) TestObjects.get(this.bench.game, "handleIdToUnit")).put(unit.getHandleId(), unit);
		this.bench.run("{'type':'createSpellEffectOnUnit','target':{'type':'getCastingUnit'},'effectType':'TARGET',"
				+ "'index':{'type':'rawInteger','value':0}}", unit);
		assertNotNull(this.bench.store.get(ABLocalStoreKeys.LASTCREATEDFX));
	}

	@Test
	void theDamageOfOneHitIsWorkedOutOnce() {
		final CUnit unit = this.bench.unit(100, 100);
		this.bench.store.put(ABLocalStoreKeys.ABILITYTARGETEDUNIT + BuilderBench.CAST_ID, unit);
		final Random expected = new Random(1);
		expected.nextFloat();
		this.bench.run("{'type':'damageTarget','source':{'type':'getCastingUnit'},"
				+ "'target':{'type':'getAbilityTargetedUnit'},'damage':{'type':'randomFloat'}}", unit);
		assertEquals(expected.nextFloat(), this.bench.random.nextFloat());
		expected.nextFloat();
		this.bench.run("{'type':'damageArea','source':{'type':'getCastingUnit'},'target':{'type':'getUnitLocation',"
				+ "'unit':{'type':'getCastingUnit'}},'damage':{'type':'randomFloat'},"
				+ "'radius':{'type':'rawFloat','value':100}}", unit);
		assertEquals(expected.nextFloat(), this.bench.random.nextFloat());
	}

	@Test
	void anAbilityTakesTheTargetsOfTheOneItIsMadeFrom() {
		this.bench.ability("AOws", 0, 0, "25");
		assertNotNull(this.bench.config.getOverrideFields().getExtraTargetsAllowed());
		this.bench.ability("AIlp", 0, 0, "1");
		assertNotNull(this.bench.config.getOverrideFields().getDispel());
	}

	@Test
	void aDeletedValueIsGone() {
		final CUnit unit = this.bench.unit(100, 100);
		for (final String kept : new String[] { "", "'instanceValue':{'type':'rawBoolean','value':'false'}," }) {
			final String key = kept + "'key':{'type':'rawString','value':'note'}";
			this.bench.run("{'type':'storeValueLocally'," + key + ",'valueToStore':{'type':'rawInteger','value':5}}", unit);
			assertEquals(1, this.bench.store.size());
			this.bench.run("{'type':'deleteStoredKey'," + key + "}", unit);
			assertEquals(0, this.bench.store.size());
		}
	}

	@Test
	void aRepeatingTimerKilledWhileItFiresIsOver() {
		final CUnit unit = this.bench.unit(100, 100);
		final ABTimer timer = new ABTimer(unit, this.bench.store,
				Arrays.asList(made(ABAction.class, "{'type':'killTimer','timer':{'type':'getFiringTimer'}}")),
				BuilderBench.CAST_ID);
		timer.setTimeoutTime(0.5f);
		timer.setRepeats(true);
		timer.start(this.bench.game);
		assertTrue(timer.isRunning());
		this.bench.steps(15);
		assertFalse(timer.isRunning());
	}

	@Test
	void aBuffWithoutAGiverIsNeitherAFriendsNorAnEnemys() {
		final CUnit unit = this.bench.unit(100, 100);
		final CBuff buff = new CBuffStun(1000, War3ID.fromString("BPSE"), 5);
		assertNull(buff.getSourceUnit());
		this.bench.store.put(ABLocalStoreKeys.MATCHINGBUFF, buff);
		for (final String side : new String[] { "isBuffAlly", "isBuffEnemy" }) {
			assertFalse(made(ABCondition.class, "{'type':'" + side + "','buff':{'type':'getMatchingBuff'}}")
					.callback(this.bench.game, unit, this.bench.store, BuilderBench.CAST_ID));
		}
	}

	@Test
	void anIdInTheDataMayCarrySpacesOrMoreThanOneId() {
		final CUnit unit = this.bench.unit(100, 100);
		this.bench.ability("Aslo", 0, 0, "hfoo,hkni", "hfoo, hkni");
		assertEquals(War3ID.fromString("hfoo"), made(ABIDCallback.class, "{'type':'getAbilityDataAsID','dataField':'A'}")
				.callback(this.bench.game, unit, this.bench.store, BuilderBench.CAST_ID));
		assertEquals(War3ID.fromString("hkni"), made(ABIDCallback.class,
				"{'type':'getAbilityDataAsIDFromList','dataField':'B','index':{'type':'rawInteger','value':1}}")
				.callback(this.bench.game, unit, this.bench.store, BuilderBench.CAST_ID));
		this.bench.ability("Aslo", 0, 0, " hkni");
		assertEquals(War3ID.fromString("hkni"), made(ABIDCallback.class,
				"{'type':'getAbilityDataAsRandomIDFromList','dataField':'A'}").callback(this.bench.game, unit,
						this.bench.store, BuilderBench.CAST_ID));
	}

	@Test
	void aBouncingMissileKeepsItsSourceOnEveryJump() {
		final CUnit caster = this.bench.unit(100, 900);
		final CUnit source = this.bench.unit(200, 100);
		this.bench.unit(300, 100);
		this.bench.unit(400, 100);
		this.bench.store.put(ABLocalStoreKeys.ABILITYTARGETEDUNIT + BuilderBench.CAST_ID, source);
		this.bench.run("{'type':'createUnitTargetedBouncingProjectile','source':{'type':'getAbilityTargetedUnit'},"
				+ "'target':{'type':'getAbilityTargetedUnit'},'id':{'type':'getWar3IDFromString','id':'AHtb'},"
				+ "'range':{'type':'rawFloat','value':150},'bounces':{'type':'rawInteger','value':2},"
				+ "'allowMultipleBouncesPerUnit':{'type':'rawBoolean','value':'false'}}", caster);
		assertEquals(Collections.nCopies(3, source), this.bench.missileSources);
	}

	@Test
	void aBuffTakenOffByItsOwnLastTickIsRemovedOnce() {
		final CUnit unit = this.bench.unit(100, 100);
		final int[] removals = new int[1];
		final int[] ticks = new int[1];
		final CBuff[] buff = new CBuff[1];
		buff[0] = new ABTimedTickingBuff(1000, War3ID.fromString("Bslo"), this.bench.store, null, unit, 0.25f, false, null,
				Arrays.asList((game, caster, store, castId) -> removals[0]++), null,
				Arrays.asList((game, caster, store, castId) -> {
					if (++ticks[0] == 4) {
						unit.remove(game, buff[0]);
					}
				}), true, 1, false, false, true);
		unit.add(this.bench.game, buff[0]);
		for (int i = 0; i < 4; i++) {
			this.bench.steps(1);
			buff[0].onTick(this.bench.game, unit);
		}
		this.bench.steps(2);
		assertEquals(1, removals[0]);
	}
}
