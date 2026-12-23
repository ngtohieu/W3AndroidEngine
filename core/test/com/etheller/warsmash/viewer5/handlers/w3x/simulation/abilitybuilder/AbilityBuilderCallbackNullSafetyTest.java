package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CSimulation;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CDestructableBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.targeting.AbilityPointTarget;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.abilitycallbacks.ABAbilityCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.buffcallbacks.ABBuffCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.destructable.ABDestructableCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.destructablebuff.ABDestructableBuffCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.idcallbacks.ABIDCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.integercallbacks.ABIntegerCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.item.ABItemCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.list.ABListCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.list.ABSortableListCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.locationcallbacks.ABLocationCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.player.ABPlayerCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitgroupcallbacks.ABUnitGroupCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitqueue.ABUnitQueueCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.visionmodifier.ABVisionModifierCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABCondition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.vision.CFogModifier;

/** An ability-builder callback that finds nothing (an unset stored value, a removed unit) is not a crash. */
class AbilityBuilderCallbackNullSafetyTest {
	private static final String BASE = "com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.";

	private static ABCallback nothing(final Class<?> type) {
		if (type == ABUnitCallback.class) {
			return new ABUnitCallback() {
				@Override
				public CUnit callback(final CSimulation game, final CUnit caster, final Map<String, Object> store,
						final int castId) {
					return null;
				}
			};
		}
		if (type == ABPlayerCallback.class) {
			return new ABPlayerCallback() {
				@Override
				public CPlayer callback(final CSimulation game, final CUnit caster, final Map<String, Object> store,
						final int castId) {
					return null;
				}
			};
		}
		if (type == ABDestructableCallback.class) {
			return new ABDestructableCallback() {
				@Override
				public CDestructable callback(final CSimulation game, final CUnit caster,
						final Map<String, Object> store, final int castId) {
					return null;
				}
			};
		}
		if (type == ABDestructableBuffCallback.class) {
			return new ABDestructableBuffCallback() {
				@Override
				public CDestructableBuff callback(final CSimulation game, final CUnit caster,
						final Map<String, Object> store, final int castId) {
					return null;
				}
			};
		}
		if (type == ABBuffCallback.class) {
			return new ABBuffCallback() {
				@Override
				public CBuff callback(final CSimulation game, final CUnit caster, final Map<String, Object> store,
						final int castId) {
					return null;
				}
			};
		}
		if (type == ABAbilityCallback.class) {
			return new ABAbilityCallback() {
				@Override
				public CAbility callback(final CSimulation game, final CUnit caster, final Map<String, Object> store,
						final int castId) {
					return null;
				}
			};
		}
		if (type == ABLocationCallback.class) {
			return new ABLocationCallback() {
				@Override
				public AbilityPointTarget callback(final CSimulation game, final CUnit caster,
						final Map<String, Object> store, final int castId) {
					return null;
				}
			};
		}
		if (type == ABItemCallback.class) {
			return new ABItemCallback() {
				@Override
				public CItem callback(final CSimulation game, final CUnit caster, final Map<String, Object> store,
						final int castId) {
					return null;
				}
			};
		}
		if (type == ABIntegerCallback.class) {
			return new ABIntegerCallback() {
				@Override
				public Integer callback(final CSimulation game, final CUnit caster, final Map<String, Object> store,
						final int castId) {
					return null;
				}
			};
		}
		if (type == ABFloatCallback.class) {
			return new ABFloatCallback() {
				@Override
				public Float callback(final CSimulation game, final CUnit caster, final Map<String, Object> store,
						final int castId) {
					return null;
				}
			};
		}
		if (type == ABIDCallback.class) {
			return new ABIDCallback() {
				@Override
				public War3ID callback(final CSimulation game, final CUnit caster, final Map<String, Object> store,
						final int castId) {
					return null;
				}
			};
		}
		if (type == ABListCallback.class) {
			return new ABListCallback<Object>() {
				@Override
				public List<Object> callback(final CSimulation game, final CUnit caster,
						final Map<String, Object> store, final int castId) {
					return null;
				}
			};
		}
		if (type == ABSortableListCallback.class) {
			return new ABSortableListCallback<Integer>() {
				@Override
				public List<Integer> callback(final CSimulation game, final CUnit caster,
						final Map<String, Object> store, final int castId) {
					return null;
				}
			};
		}
		if (type == ABUnitGroupCallback.class) {
			return new ABUnitGroupCallback() {
				@Override
				public Set<CUnit> callback(final CSimulation game, final CUnit caster,
						final Map<String, Object> store, final int castId) {
					return null;
				}
			};
		}
		if (type == ABUnitQueueCallback.class) {
			return new ABUnitQueueCallback() {
				@Override
				public Queue<CUnit> callback(final CSimulation game, final CUnit caster,
						final Map<String, Object> store, final int castId) {
					return null;
				}
			};
		}
		if (type == ABVisionModifierCallback.class) {
			return new ABVisionModifierCallback() {
				@Override
				public CFogModifier callback(final CSimulation game, final CUnit caster,
						final Map<String, Object> store, final int castId) {
					return null;
				}
			};
		}
		throw new IllegalArgumentException(type.getName());
	}

	/** Builds the class with the named fields set to callbacks that find nothing; the rest stay unset. */
	private static Object build(final String name, final String... fields) throws Exception {
		final Object o = Class.forName(BASE + name).getDeclaredConstructor().newInstance();
		for (final String fieldName : fields) {
			final Field f = o.getClass().getDeclaredField(fieldName);
			f.setAccessible(true);
			f.set(o, nothing(f.getType()));
		}
		return o;
	}

	private static void run(final String name, final String... fields) throws Exception {
		((ABAction) build(name, fields)).runAction(null, null, new HashMap<>(), 0);
	}

	private static Object get(final String name, final String... fields) throws Exception {
		return ((ABCallback) build(name, fields)).callback(null, null, new HashMap<>(), 0);
	}

	@Test
	void actionsOnAMissingTargetDoNothing() throws Exception {
		for (final String[] spec : new String[][] { { "action.ABActionAddSlowBuff", "unit" },
				{ "action.ABActionAddStunBuff", "unit" }, { "action.unit.ABActionAddNewAbility", "unit" },
				{ "action.unit.ABActionAddRallyAbility", "unit" }, { "action.unit.ABActionHeal", "target" },
				{ "action.unit.ABActionSetHp", "target" },
				{ "action.unitlisteners.ABActionRemoveDeathReplacementEffect", "target" },
				{ "action.buff.ABActionRemoveNonStackingDisplayBuff", "target", "buff" },
				{ "action.destructable.ABActionKillDestructable", "dest" },
				{ "action.destructable.ABActionAddDestructableBuff", "target", "buff" },
				{ "action.destructable.ABActionRemoveDestructableBuff", "target", "buff" },
				{ "action.destructable.ABActionDamageDestructable", "target" },
				{ "action.vision.ABActionRemoveVisionModifier", "modifier" },
				{ "action.list.ABActionListRemove", "list", "index" },
				{ "action.list.ABActionSortableListRemove", "list", "index" },
				{ "action.abilities.ABActionAbilityAttemptToApplyEffect", "orderingPlayer" },
				{ "action.abilities.ABActionAbilityRunEndCastingActions", "orderingPlayer" } }) {
			final String[] fields = new String[spec.length - 1];
			System.arraycopy(spec, 1, fields, 0, fields.length);
			run(spec[0], fields);
		}
	}

	@Test
	void damageAndNonStackingActionsOnAMissingTargetDoNothing() throws Exception {
		final Object damage = build("action.unit.ABActionDamageTarget", "target", "source");
		final Field f = damage.getClass().getDeclaredField("damage");
		f.setAccessible(true);
		f.set(damage, new ABFloatCallback() {
			@Override
			public Float callback(final CSimulation game, final CUnit caster, final Map<String, Object> store,
					final int castId) {
				return 5f;
			}
		});
		((ABAction) damage).runAction(null, null, new HashMap<>(), 0);
		run("action.buff.ABActionAddNonStackingDisplayBuff", "target", "buff");
	}

	@Test
	void numberGettersReadAMissingSourceAsZero() throws Exception {
		final String c = "callback.";
		assertEquals(0f, get(c + "floatcallbacks.ABCallbackGetUnitFacing", "unit"));
		assertEquals(0f, get(c + "floatcallbacks.ABCallbackGetUnitLocationX", "unit"));
		assertEquals(0f, get(c + "floatcallbacks.ABCallbackGetUnitLocationY", "unit"));
		assertEquals(0f, get(c + "floatcallbacks.ABCallbackGetUnitCastPoint", "unit"));
		assertEquals(0f, get(c + "floatcallbacks.ABCallbackGetUnitInitialMana", "unit"));
		assertEquals(0f, get(c + "floatcallbacks.ABCallbackGetUnitCurrentHp", "unit"));
		assertEquals(0f, get(c + "floatcallbacks.ABCallbackGetUnitCurrentMana", "unit"));
		assertEquals(0f, get(c + "floatcallbacks.ABCallbackGetLocationX", "location"));
		assertEquals(0f, get(c + "floatcallbacks.ABCallbackGetLocationY", "location"));
		assertEquals(0f, get(c + "floatcallbacks.ABCallbackIntToFloat", "value"));
		assertEquals(0, get(c + "integercallbacks.ABCallbackGetUnitMaximumHp", "unit"));
		assertEquals(0, get(c + "integercallbacks.ABCallbackGetUnitMaximumMp", "unit"));
		assertEquals(0, get(c + "integercallbacks.ABCallbackGetUnitHandleAsInteger", "unit"));
		assertEquals(0, get(c + "integercallbacks.ABCallbackGetBuffHandleAsInteger", "buff"));
		assertEquals(0, get(c + "integercallbacks.ABCallbackGetAbilityHandleAsInteger", "ability"));
		assertEquals(0, get(c + "integercallbacks.ABCallbackGetListSize", "list"));
		assertEquals(0, get(c + "integercallbacks.ABCallbackGetSortableListSize", "list"));
		assertEquals(0, get(c + "integercallbacks.ABCallbackGetUnitGroupSize", "group"));
		assertEquals(0, get(c + "integercallbacks.ABCallbackGetUnitQueueSize", "queue"));
		assertEquals(0, get(c + "integercallbacks.ABCallbackPlayerToStateModValue", "player"));
		assertEquals(0, get(c + "integercallbacks.ABCallbackTruncateFloatToInteger", "value"));
		assertEquals(0, get(c + "integercallbacks.ABCallbackGetIntegerFromList", "list", "index"));
		assertEquals(-1, get(c + "integercallbacks.ABCallbackGetPlayerId", "player"));
		assertEquals("0", get(c + "stringcallbacks.ABCallbackGetUnitHandleAsString", "unit"));
		assertEquals("0", get(c + "stringcallbacks.ABCallbackGetBuffHandleAsString", "buff"));
		assertEquals("0", get(c + "stringcallbacks.ABCallbackGetAbilityHandleAsString", "ability"));
	}

	@Test
	void objectGettersReadAMissingSourceAsNothing() throws Exception {
		final String c = "callback.";
		assertNull(get(c + "abilitycallbacks.ABCallbackGetBuffSourceAbility", "buff"));
		assertNull(get(c + "enumcallbacks.ABCallbackGetUnitDefenseType", "unit"));
		assertNull(get(c + "enumcallbacks.ABCallbackGetUnitMovementType", "unit"));
		assertNull(get(c + "idcallbacks.ABCallbackGetBuffAlias", "buff"));
		assertNull(get(c + "idcallbacks.ABCallbackGetCode", "ability"));
		assertNull(get(c + "idcallbacks.ABCallbackGetUnitType", "unit"));
		assertNull(get(c + "stringcallbacks.ABCallbackIdToString", "value"));
		assertNull(get(c + "unitcallbacks.ABCallbackPollUnitQueue", "queue"));
		assertNull(get(c + "player.ABCallbackGetOwnerOfUnit", "unit"));
		assertNull(get(c + "locationcallbacks.ABCallbackGetLocationFromList", "list", "index"));
	}

	@Test
	void dataCallbacksReadMissingValuesAsZero() throws Exception {
		assertEquals(0L, get("callback.longcallbacks.ABCallbackCreateDetectedData", "detectionLevel",
				"playerDetectedData"));
	}

	@Test
	void playerMasksSkipAMissingPlayer() throws Exception {
		for (final String name : new String[] { "Include", "Exclude" }) {
			final Object mask = build("callback.longcallbacks.ABCallbackPlayerMask" + name + "Players");
			final Field f = mask.getClass().getDeclaredField("players");
			f.setAccessible(true);
			f.set(mask, List.of(nothing(ABPlayerCallback.class), nothing(ABPlayerCallback.class)));
			assertEquals("Include".equals(name) ? 0L : -1L,
					((ABCallback) mask).callback(null, null, new HashMap<>(), 0));
		}
	}

	@Test
	void conditionsOnAMissingOperandAreFalse() throws Exception {
		final Map<String, Object> store = new HashMap<>();
		assertFalse(((ABCondition) build("condition.ABConditionIsUnitInRangeOfUnit", "caster", "target", "range"))
				.callback(null, null, store, 0));
		assertFalse(((ABCondition) build("condition.item.ABConditionItemHasCharges", "item")).callback(null, null,
				store, 0));
	}
}
