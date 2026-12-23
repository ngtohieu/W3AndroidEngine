package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.ability.template.CAbilityAbilityBuilderStatPassiveTemplate;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.DataFieldLetter;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.StatBuffFromDataField;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template.StatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.types.impl.CAbilityTypeAbilityBuilderLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CDefenseType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffect;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectMovementSpeed;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.CUpgradeEffectMovementSpeedPcnt;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.util.SimulationRenderController;

/** The move speed of a unit with boots, auras, hastes and slows on it. */
class MoveSpeedBonusTest {
	private static final War3ID BOOTS = War3ID.fromString("AIms");

	private static final class NoAbilities extends CAbilityData {
		private NoAbilities() {
			super(null, 0, null);
		}

		@Override
		public CAbility createAbility(final War3ID alias, final int handleId) {
			return null;
		}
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
		TestObjects.set(game, "abilityData", TestObjects.allocate(NoAbilities.class));
		TestObjects.set(game, "handleIdAllocator", new HandleIdAllocator());
		TestObjects.set(game, "simulationRenderController",
				Proxy.newProxyInstance(SimulationRenderController.class.getClassLoader(),
						new Class<?>[] { SimulationRenderController.class }, (proxy, method, arguments) -> null));
		return game;
	}

	private static CUnit unit(final int maxSpeed, final int minSpeed) {
		final CUnitType type = TestObjects.allocate(CUnitType.class);
		TestObjects.set(type, "classifications", EnumSet.noneOf(CUnitClassification.class));
		TestObjects.set(type, "targetedAs", EnumSet.noneOf(CTargetType.class));
		TestObjects.set(type, "defenseType", CDefenseType.NORMAL);
		TestObjects.set(type, "speed", 270);
		return new CUnit(1, 0, 0f, 0f, 50f, War3ID.fromString("hfoo"), 0f, 50f, 100, 0f, 100, 270, maxSpeed, minSpeed,
				type);
	}

	private static CAbilityAbilityBuilderStatPassiveTemplate boots(final int bonus) {
		final StatBuffFromDataField parsed = TestObjects.allocate(StatBuffFromDataField.class);
		TestObjects.set(parsed, "type", StatBuffType.MVSPD);
		TestObjects.set(parsed, "dataField", DataFieldLetter.A);
		TestObjects.set(parsed, "percentageOverride", false);
		final CAbilityTypeAbilityBuilderLevelData level = new CAbilityTypeAbilityBuilderLevelData(
				EnumSet.noneOf(CTargetType.class), 0, 0, 0, 0, 0, 0,
				Collections.<War3ID>emptyList(), Collections.<War3ID>emptyList(), 0,
				Collections.singletonList(Integer.toString(bonus)), null, Collections.emptyList());
		return new CAbilityAbilityBuilderStatPassiveTemplate(3, BOOTS, BOOTS, Collections.singletonList(level),
				new HashMap<>(), Collections.singletonList(parsed));
	}

	private static NonStackingStatBuff percent(final CSimulation game, final CUnit unit, final String key,
			final float value) {
		final NonStackingStatBuff buff = new NonStackingStatBuff(NonStackingStatBuffType.MVSPDPCT, key, value);
		unit.addNonStackingStatBuff(game, buff);
		return buff;
	}

	@Test
	void percentagesRaiseTheBaseWithTheBoots() {
		final CSimulation game = game("");
		final CUnit unit = unit(1000, 0);
		final CAbilityAbilityBuilderStatPassiveTemplate boots = boots(60);
		boots.onAdd(game, unit);
		assertEquals(330, unit.getSpeed(), 0.001f);
		final NonStackingStatBuff aura = percent(game, unit, "aura", 0.1f);
		assertEquals(363, unit.getSpeed(), 0.001f);
		assertEquals(93, unit.getSpeedBonus(), 0.001f);
		final NonStackingStatBuff haste = percent(game, unit, "haste", 0.25f);
		assertEquals(445.5f, unit.getSpeed(), 0.001f);
		unit.removeNonStackingStatBuff(game, haste);
		unit.removeNonStackingStatBuff(game, aura);
		percent(game, unit, "slow", -0.6f);
		assertEquals(132, unit.getSpeed(), 0.001f);
		boots.onRemove(game, unit);
		assertEquals(108, unit.getSpeed(), 0.001f);
	}

	@Test
	void theLimitsComeLast() {
		final CSimulation game = game("");
		final CUnit unit = unit(400, 150);
		boots(60).onAdd(game, unit);
		final NonStackingStatBuff haste = percent(game, unit, "haste", 0.35f);
		assertEquals(400, unit.getSpeed(), 0.001f);
		unit.removeNonStackingStatBuff(game, haste);
		percent(game, unit, "slow", -0.6f);
		assertEquals(150, unit.getSpeed(), 0.001f);
	}

	@Test
	void onlyTheLargestBootsCountUnlessTheConstantStacksThem() {
		final String[] misc = { "", "MoveSpeedBonusesStack=0\n", "MoveSpeedBonusesStack=1\n" };
		final int[] both = { 360, 360, 420 };
		for (int i = 0; i < misc.length; i++) {
			final CSimulation game = game(misc[i]);
			final CUnit unit = unit(1000, 0);
			final CAbilityAbilityBuilderStatPassiveTemplate small = boots(60);
			// Boots a map gave a buff of their own do not add up either.
			final CAbilityAbilityBuilderStatPassiveTemplate large = boots(90);
			for (final StatBuffFromDataField field : fields(large)) {
				field.getBuff().setStackingKey("BIsp");
			}
			small.onAdd(game, unit);
			large.onAdd(game, unit);
			assertEquals(both[i], unit.getSpeed(), 0.001f, misc[i]);
			large.onRemove(game, unit);
			assertEquals(330, unit.getSpeed(), 0.001f, misc[i]);
			large.onAdd(game, unit);
			assertEquals(both[i], unit.getSpeed(), 0.001f, misc[i]);
			small.onRemove(game, unit);
			large.onRemove(game, unit);
			assertEquals(270, unit.getSpeed(), 0.001f, misc[i]);
		}
	}

	@SuppressWarnings("unchecked")
	private static List<StatBuffFromDataField> fields(
			final CAbilityAbilityBuilderStatPassiveTemplate ability) {
		return (List<StatBuffFromDataField>) TestObjects.get(ability, "statBuffDataFields");
	}

	@Test
	void aFlatMalusStillCountsBesideBoots() {
		final CSimulation game = game("");
		final CUnit unit = unit(1000, 0);
		boots(60).onAdd(game, unit);
		unit.addNonStackingStatBuff(game, new NonStackingStatBuff(NonStackingStatBuffType.MVSPD, "mud", -30f));
		assertEquals(300, unit.getSpeed(), 0.001f);
	}

	/** Saves hold the speed as it was; it changes with the next bonus that comes or goes, and nothing stays behind. */
	@Test
	void aUnitSavedUnderTheOldSumKeepsItsSpeedUntilABonusChanges() {
		final CSimulation game = game("");
		final CUnit unit = unit(1000, 0);
		final CAbilityAbilityBuilderStatPassiveTemplate boots = boots(60);
		boots.onAdd(game, unit);
		final NonStackingStatBuff aura = percent(game, unit, "aura", 0.1f);
		unit.stats.speedBonus = 87;
		unit.computeFinalSpeed();
		assertEquals(357, unit.getSpeed(), 0.001f);
		boots.onRemove(game, unit);
		assertEquals(297, unit.getSpeed(), 0.001f);
		unit.removeNonStackingStatBuff(game, aura);
		assertEquals(270, unit.getSpeed(), 0.001f);
	}

	@Test
	void aSpeedUpgradeLeavesOutWhatTheUnitCarries() {
		final CSimulation game = game("");
		for (final CUpgradeEffect upgrade : new CUpgradeEffect[] { new CUpgradeEffectMovementSpeed(27, 0),
				new CUpgradeEffectMovementSpeedPcnt(0.1f, 0f) }) {
			final CUnit unit = unit(400, 0);
			final CAbilityAbilityBuilderStatPassiveTemplate boots = boots(60);
			boots.onAdd(game, unit);
			upgrade.apply(game, unit, 1);
			assertEquals(357, unit.getSpeed(), 0.001f);
			boots.onRemove(game, unit);
			assertEquals(297, unit.getSpeed(), 0.001f);
			boots.onAdd(game, unit);
			percent(game, unit, "haste", 0.5f);
			assertEquals(400, unit.getSpeed(), 0.001f);
			upgrade.unapply(game, unit, 1);
			boots.onRemove(game, unit);
			assertEquals(270, unit.getBaseSpeed(), 0.001f);
			assertEquals(400, unit.getSpeed(), 0.001f);
		}
	}

	@Test
	void aSpeedUpgradeReachesAUnitThatCannotMove() {
		final CSimulation game = game("");
		final CUnit unit = unit(400, 0);
		unit.movement.moveDisabled = true;
		new CUpgradeEffectMovementSpeed(27, 0).apply(game, unit, 1);
		assertEquals(0, unit.getSpeed(), 0.001f);
		unit.movement.moveDisabled = false;
		assertEquals(297, unit.getSpeed(), 0.001f);
	}
}
