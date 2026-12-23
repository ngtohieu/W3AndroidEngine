package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WarsmashConstants;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.nightelf.moonwell.CAbilityMoonWell;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.human.bloodmage.CBuffDrainBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template.CAbilityAbilityBuilderStatAuraTemplate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template.CAbilityAbilityBuilderStatPassiveTemplate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.stats.ABActionAddNonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.stats.ABActionRemoveNonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit.ABActionAddMp;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.action.unit.ABActionHeal;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.floatcallbacks.ABFloatCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.statbuffcallbacks.ABNonStackingStatBuffCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABCallbackGetBuffedUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABCallbackGetCastingUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.behavior.callback.unitcallbacks.ABUnitCallback;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.buff.ABTimedBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.core.ABSingleAction;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.DataFieldLetter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.StatBuffFromDataField;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.StatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.behaviors.CBehavior;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.listeners.CUnitDefaultLifestealListener;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CAllianceType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.players.CPlayer;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders.OrderIds;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.AbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.BooleanAbilityTargetCheckReceiver;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/**
 * What an illusion gets from other units, items and buffs with each constant at 0, at 1 and missing. A real unit gets
 * everything whatever the constants say.
 */
class IllusionRulesTest {
	private static final War3ID ID = War3ID.fromString("hfoo");
	private static final String LIFE = "IllusionsCanRestoreLife";
	private static final String MANA = "IllusionsCanRestoreMana";
	private static final String DEFENSE = "IllusionsGetDefenseBonus";
	private static final String SPEED = "IllusionsGetMoveSpeedBonus";

	/** Half of its life and mana, no regeneration of its own; may be targeted by everything. */
	private static final class TestUnit extends CUnit {
		TestUnit(final CUnitType type) {
			super(1, 0, 0f, 0f, 50f, ID, 0f, 50f, 100, 0f, 100, 270, 522, 0, type);
		}

		@Override
		public boolean canBeTargetedBy(final CSimulation simulation, final CUnit source,
				final Set<CTargetType> targetsAllowed, final AbilityTargetCheckReceiver<CWidget> receiver) {
			return true;
		}

		@Override
		public CBehavior pollNextOrderBehavior(final CSimulation game) {
			return null;
		}
	}

	private interface Source {
		/** What the source changes on the unit, 0 for nothing. */
		float given(CSimulation game, CUnit unit);
	}

	private static CSimulation game(final String misc) {
		final DataTable table = new DataTable(StringBundle.EMPTY);
		try {
			table.readTXT(new ByteArrayInputStream(("[Misc]\n" + misc).getBytes(StandardCharsets.UTF_8)), true);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
		final CSimulation game = TestObjects.allocate(CSimulation.class);
		TestObjects.set(game, "gameplayConstants", new CGameplayConstants(table));
		TestObjects.set(game, "simulationRenderController",
				Proxy.newProxyInstance(SimulationRenderController.class.getClassLoader(),
						new Class<?>[] { SimulationRenderController.class }, (proxy, method, arguments) -> null));
		return game;
	}

	private static CUnit unit(final boolean illusion) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		final CUnit unit = new TestUnit(type);
		TestObjects.set(TestObjects.get(unit, "illusionState"), "illusion", illusion);
		return unit;
	}

	/** The source gives the same to every unit, except nothing to an illusion with the constant at 0. */
	private static void assertFollows(final String key, final float expected, final Source source) {
		for (final String misc : new String[] { "", key + "=1\n", key + "=0\n" }) {
			assertEquals(expected, source.given(game(misc), unit(false)), 1e-3f, "real unit, " + misc);
		}
		assertEquals(expected, source.given(game(""), unit(true)), 1e-3f, "illusion, constant missing");
		assertEquals(expected, source.given(game(key + "=1\n"), unit(true)), 1e-3f, "illusion, constant 1");
		assertEquals(0f, source.given(game(key + "=0\n"), unit(true)), 1e-3f, "illusion, constant 0");
	}

	private static void assertAlwaysGiven(final String key, final float expected, final Source source) {
		for (final String misc : new String[] { "", key + "=1\n", key + "=0\n" }) {
			assertEquals(expected, source.given(game(misc), unit(false)), 1e-3f, "real unit, " + misc);
			assertEquals(expected, source.given(game(misc), unit(true)), 1e-3f, "illusion, " + misc);
		}
	}

	private static ABFloatCallback amount(final float value) {
		return new ABFloatCallback() {
			@Override
			public Float callback(final CSimulation game, final CUnit caster, final Map<String, Object> localStore,
					final int castId) {
				return value;
			}
		};
	}

	/** Runs the action on the unit, either as the unit a buff is on or as the caster itself. */
	private static void run(final ABSingleAction action, final ABUnitCallback target, final float value,
			final CSimulation game, final CUnit unit) {
		TestObjects.set(action, "target", target);
		TestObjects.set(action, "amount", amount(value));
		action.runAction(game, unit, new HashMap<>(), 0);
	}

	@Test
	void aBuffThatHealsOverTime() {
		assertFollows(LIFE, 7f, (game, unit) -> {
			run(new ABActionHeal(), new ABCallbackGetBuffedUnit(), 7f, game, unit);
			return unit.getLife() - 50f;
		});
	}

	@Test
	void aBuffThatGivesManaOverTime() {
		assertFollows(MANA, 7f, (game, unit) -> {
			run(new ABActionAddMp(), new ABCallbackGetBuffedUnit(), 7f, game, unit);
			return unit.getMana() - 50f;
		});
	}

	@Test
	void takingManaAwayStaysPossible() {
		assertAlwaysGiven(MANA, -7f, (game, unit) -> {
			run(new ABActionAddMp(), new ABCallbackGetBuffedUnit(), -7f, game, unit);
			return unit.getMana() - 50f;
		});
	}

	@Test
	void anItemThatRestoresItsUserAtOnce() {
		assertAlwaysGiven(LIFE, 7f, (game, unit) -> {
			run(new ABActionHeal(), new ABCallbackGetCastingUnit(), 7f, game, unit);
			return unit.getLife() - 50f;
		});
		assertAlwaysGiven(MANA, 7f, (game, unit) -> {
			run(new ABActionAddMp(), new ABCallbackGetCastingUnit(), 7f, game, unit);
			return unit.getMana() - 50f;
		});
	}

	private static CAbilityMoonWell moonWell() {
		final CAbilityMoonWell well = new CAbilityMoonWell(2, War3ID.fromString("Ambt"));
		TestObjects.set(well, "manaGained", 1f);
		TestObjects.set(well, "hitPointsGained", 1f);
		well.setCastRange(500f);
		well.setTargetsAllowed(EnumSet.noneOf(CTargetType.class));
		return well;
	}

	private static float[] fillFromMoonWell(final CSimulation game, final CUnit target) {
		final CUnit wellUnit = unit(false);
		wellUnit.setMaximumMana(1000);
		wellUnit.setMana(1000f);
		assertNull(moonWell().begin(game, wellUnit, 0, OrderIds.recharge, false, target));
		return new float[] { target.getLife() - 50f, target.getMana() - 50f, 1000f - wellUnit.getMana() };
	}

	@Test
	void aMoonWell() {
		assertFollows(LIFE, 50f, (game, unit) -> fillFromMoonWell(game, unit)[0]);
		assertFollows(MANA, 50f, (game, unit) -> fillFromMoonWell(game, unit)[1]);
		assertAlwaysGiven(LIFE, 50f, (game, unit) -> fillFromMoonWell(game, unit)[1]);
		assertAlwaysGiven(MANA, 50f, (game, unit) -> fillFromMoonWell(game, unit)[0]);
	}

	@Test
	void aMoonWellPaysOnlyForWhatItGives() {
		final float[] manaOnly = fillFromMoonWell(game(LIFE + "=0\n"), unit(true));
		assertEquals(0f, manaOnly[0], 0f);
		assertEquals(50f, manaOnly[1], 0f);
		assertEquals(50f, manaOnly[2], 0f);
		assertEquals(0f, fillFromMoonWell(game(LIFE + "=0\n" + MANA + "=0\n"), unit(true))[2], 0f);
	}

	private static boolean moonWellAccepts(final String misc, final CUnit target, final boolean auto) {
		final BooleanAbilityTargetCheckReceiver<CWidget> receiver = new BooleanAbilityTargetCheckReceiver<>();
		if (auto) {
			moonWell().checkCanAutoTarget(game(misc), unit(false), 0, OrderIds.recharge, target, receiver);
		}
		else {
			moonWell().checkCanTarget(game(misc), unit(false), 0, OrderIds.recharge, false, target, receiver);
		}
		return receiver.isTargetable();
	}

	@Test
	void aMoonWellRefusesAnIllusionItMayGiveNothing() {
		final String both = LIFE + "=0\n" + MANA + "=0\n";
		for (final boolean auto : new boolean[] { false, true }) {
			assertFalse(moonWellAccepts(both, unit(true), auto));
			assertTrue(moonWellAccepts(both, unit(false), auto));
			assertTrue(moonWellAccepts("", unit(true), auto));
			assertTrue(moonWellAccepts(LIFE + "=0\n", unit(true), auto));
			assertTrue(moonWellAccepts(MANA + "=0\n", unit(true), auto));
			final CUnit fullOfMana = unit(true);
			fullOfMana.setMana(100f);
			assertFalse(moonWellAccepts(LIFE + "=0\n", fullOfMana, auto));
			assertTrue(moonWellAccepts(MANA + "=0\n", fullOfMana, auto));
		}
	}

	private static float regeneration(final CUnit unit, final String field) {
		return ((float) TestObjects.get(TestObjects.get(unit, "stats"), field)) / WarsmashConstants.SIMULATION_STEP_TIME;
	}

	private static float lifeRegeneration(final CUnit unit) {
		return regeneration(unit, "currentLifeRegenPerTick");
	}

	private static float manaRegeneration(final CUnit unit) {
		return regeneration(unit, "currentManaRegenPerTick");
	}

	private static void runStatAction(final ABSingleAction action, final NonStackingStatBuff buff,
			final CSimulation game, final CUnit unit) {
		TestObjects.set(action, "targetUnit", new ABCallbackGetBuffedUnit());
		TestObjects.set(action, "buff", new ABNonStackingStatBuffCallback() {
			@Override
			public NonStackingStatBuff callback(final CSimulation game, final CUnit caster,
					final Map<String, Object> localStore, final int castId) {
				return buff;
			}
		});
		action.runAction(game, unit, new HashMap<>(), 0);
	}

	private static Source statAction(final NonStackingStatBuffType type, final float value, final Source read) {
		return (game, unit) -> {
			final NonStackingStatBuff buff = new NonStackingStatBuff(type, "key", value);
			final float before = read.given(game, unit);
			runStatAction(new ABActionAddNonStackingStatBuff(), buff, game, unit);
			final float given = read.given(game, unit) - before;
			runStatAction(new ABActionRemoveNonStackingStatBuff(), buff, game, unit);
			assertEquals(before, read.given(game, unit), 0f, "after the removal");
			return given;
		};
	}

	@Test
	void aStatBuffOfAnAction() {
		final Source armor = (game, unit) -> unit.getTotalTemporaryDefenseBonus();
		assertFollows(DEFENSE, 5f, statAction(NonStackingStatBuffType.DEF, 5f, armor));
		assertFollows(DEFENSE, -4f, statAction(NonStackingStatBuffType.DEF, -4f, armor));
		assertFollows(LIFE, 2f, statAction(NonStackingStatBuffType.HPGEN, 2f, (game, unit) -> lifeRegeneration(unit)));
		assertFollows(MANA, 3f, statAction(NonStackingStatBuffType.MPGEN, 3f, (game, unit) -> manaRegeneration(unit)));
		// Slows and hastes do not follow the move speed constant.
		assertAlwaysGiven(SPEED, -30f,
				statAction(NonStackingStatBuffType.MVSPD, -30f, (game, unit) -> unit.getSpeed() - 270));
	}

	/** An illusion is made from a new unit, whose own abilities have given it their buffs already. */
	@Test
	void aBuffFromBeforeTheUnitBecameAnIllusionIsTakenBack() {
		final CSimulation game = game(DEFENSE + "=0\n");
		final CUnit unit = unit(false);
		final NonStackingStatBuff buff = new NonStackingStatBuff(NonStackingStatBuffType.DEF, "key", 5f);
		runStatAction(new ABActionAddNonStackingStatBuff(), buff, game, unit);
		assertEquals(5f, unit.getTotalTemporaryDefenseBonus(), 0f);
		TestObjects.set(TestObjects.get(unit, "illusionState"), "illusion", true);
		runStatAction(new ABActionRemoveNonStackingStatBuff(), buff, game, unit);
		assertEquals(0f, unit.getTotalTemporaryDefenseBonus(), 0f);
	}

	private static ABTimedBuff timedBuff(final NonStackingStatBuff... buffs) {
		final ABTimedBuff buff = new ABTimedBuff(6, null, new HashMap<>(), null, null, 60f, false, null, null, null, 0,
				false, true, true);
		buff.setStatBuffs(Arrays.asList(buffs));
		return buff;
	}

	private static Source timedStat(final NonStackingStatBuffType type, final float value, final Source read) {
		return (game, unit) -> {
			TestObjects.set(game, "handleIdAllocator", new HandleIdAllocator());
			TestObjects.set(game, "handleIdToAbility", new HashMap<>());
			final ABTimedBuff buff = timedBuff(new NonStackingStatBuff(type, "key", value));
			final float before = read.given(game, unit);
			unit.add(game, buff);
			final float given = read.given(game, unit) - before;
			unit.remove(game, buff);
			assertEquals(before, read.given(game, unit), 0f, "after the removal");
			return given;
		};
	}

	@Test
	void theArmorOfATimedBuff() {
		final Source armor = (game, unit) -> unit.getTotalTemporaryDefenseBonus();
		assertFollows(DEFENSE, 5f, timedStat(NonStackingStatBuffType.DEF, 5f, armor));
		assertFollows(DEFENSE, -4f, timedStat(NonStackingStatBuffType.DEF, -4f, armor));
		// what else such a buff gives does not follow a constant
		assertAlwaysGiven(LIFE, 2f,
				timedStat(NonStackingStatBuffType.HPGEN, 2f, (game, unit) -> lifeRegeneration(unit)));
	}

	@Test
	void theArmorOfATimedBuffGivenBeforeTheUnitWasAnIllusionIsTakenBack() {
		final CSimulation game = game(DEFENSE + "=0\n");
		TestObjects.set(game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(game, "handleIdToAbility", new HashMap<>());
		final CUnit unit = unit(false);
		final ABTimedBuff buff = timedBuff(new NonStackingStatBuff(NonStackingStatBuffType.DEF, "key", 5f));
		unit.add(game, buff);
		assertEquals(5f, unit.getTotalTemporaryDefenseBonus(), 0f);
		TestObjects.set(TestObjects.get(unit, "illusionState"), "illusion", true);
		unit.remove(game, buff);
		assertEquals(0f, unit.getTotalTemporaryDefenseBonus(), 0f);
	}

	private static StatBuffFromDataField parsed(final StatBuffType type) {
		final StatBuffFromDataField parsed = TestObjects.allocate(StatBuffFromDataField.class);
		TestObjects.set(parsed, "type", type);
		TestObjects.set(parsed, "dataField", DataFieldLetter.A);
		TestObjects.set(parsed, "percentageOverride", false);
		return parsed;
	}

	private static CAbilityTypeAbilityBuilderLevelData level(final String value) {
		return new CAbilityTypeAbilityBuilderLevelData(EnumSet.noneOf(CTargetType.class), 0, 0, 0, 0, 0, 0,
				Collections.<War3ID>emptyList(), Collections.<War3ID>emptyList(), 0, Collections.singletonList(value),
				null, Collections.emptyList());
	}

	private static Source passive(final StatBuffType type, final String value, final Source read) {
		return (game, unit) -> {
			final CAbilityAbilityBuilderStatPassiveTemplate ability = new CAbilityAbilityBuilderStatPassiveTemplate(3,
					ID, ID, Collections.singletonList(level(value)), new HashMap<>(),
					Collections.singletonList(parsed(type)));
			final CAbilityDataStub data = TestObjects.allocate(CAbilityDataStub.class);
			TestObjects.set(game, "abilityData", data);
			TestObjects.set(game, "handleIdAllocator", new HandleIdAllocator());
			final float before = read.given(game, unit);
			ability.onAdd(game, unit);
			final float given = read.given(game, unit) - before;
			ability.onRemove(game, unit);
			assertEquals(before, read.given(game, unit), 0f, "after the removal");
			return given;
		};
	}

	private static final class CAbilityDataStub extends CAbilityData {
		private CAbilityDataStub() {
			super(null, 0, null);
		}

		@Override
		public CAbility createAbility(
				final War3ID alias, final int handleId) {
			return null;
		}
	}

	@Test
	void bootsAndItemsOfRegeneration() {
		assertFollows(SPEED, 60f, passive(StatBuffType.MVSPD, "60", (game, unit) -> unit.getSpeed()));
		assertFollows(LIFE, 2f, passive(StatBuffType.HPGEN, "2", (game, unit) -> lifeRegeneration(unit)));
		assertFollows(MANA, 3f, passive(StatBuffType.MPGEN, "3", (game, unit) -> manaRegeneration(unit)));
	}

	private static Source aura(final StatBuffType type, final String value, final Source read) {
		return (game, unit) -> {
			final CAbilityAbilityBuilderStatAuraTemplate aura = new CAbilityAbilityBuilderStatAuraTemplate(4, ID, ID,
					Collections.singletonList(level(value)), new HashMap<>(), Collections.singletonList(parsed(type)),
					null);
			TestObjects.set(aura, "auraGroup", new LinkedHashSet<CUnit>());
			final float before = read.given(game, unit);
			aura.addUnitToAura(game, unit);
			final float given = read.given(game, unit) - before;
			aura.removeUnitFromAura(game, unit);
			assertEquals(before, read.given(game, unit), 0f, "after the removal");
			return given;
		};
	}

	@Test
	void anAuraOfRegeneration() {
		assertFollows(LIFE, 2f, aura(StatBuffType.HPGEN, "2", (game, unit) -> lifeRegeneration(unit)));
		assertFollows(MANA, 3f, aura(StatBuffType.MPGEN, "3", (game, unit) -> manaRegeneration(unit)));
		assertFollows(DEFENSE, 4f, aura(StatBuffType.DEF, "4", (game, unit) -> unit.getTotalTemporaryDefenseBonus()));
		assertFollows(SPEED, 20f, aura(StatBuffType.MVSPD, "20", (game, unit) -> unit.getSpeed()));
	}

	private static CBuffDrainBonus drainBonus(final CUnit unit) {
		final CBuffDrainBonus bonus = new CBuffDrainBonus(5, ID);
		bonus.startChannel(1f, 0f, 1f, 0f);
		bonus.addLife(unit, 8f);
		bonus.addMana(unit, 9f);
		return bonus;
	}

	@Test
	void theBonusOfADrain() {
		assertFollows(LIFE, 8f, (game, unit) -> {
			drainBonus(unit).onTick(game, unit);
			return unit.getLife() - 50f;
		});
		assertFollows(MANA, 9f, (game, unit) -> {
			drainBonus(unit).onTick(game, unit);
			return unit.getMana() - 50f;
		});
		assertFollows(LIFE, 8f, (game, unit) -> 20f - drainBonus(unit).onDamage(game, null, unit, null, null, null, 20f));
	}

	@Test
	void lifesteal() {
		assertFollows(LIFE, 5f, (game, unit) -> {
			final CPlayer owner = TestObjects.allocate(CPlayer.class);
			TestObjects.set(owner, "alliances", new EnumSet[] { EnumSet.noneOf(CAllianceType.class),
					EnumSet.noneOf(CAllianceType.class) });
			TestObjects.set(game, "players", new ArrayList<>(Collections.singletonList(owner)));
			new CUnitDefaultLifestealListener(0.5f).onHit(game, unit, unit(false), null, 10f, null);
			return unit.getLife() - 50f;
		});
	}
}
