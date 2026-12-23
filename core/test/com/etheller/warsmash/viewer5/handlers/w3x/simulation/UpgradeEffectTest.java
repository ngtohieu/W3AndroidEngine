package com.etheller.warsmash.viewer5.handlers.w3x.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.AnimationTokens.SecondaryTag;
import com.etheller.warsmash.viewer5.handlers.w3x.save.SavedObjectGraph;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.AbilityGenericSingleIconPassiveAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.harvest.CAbilityHarvest;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.CAbilityItemManaBonus;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.AreaSpellGame;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.skills.orc.units.CAbilitySpikedBarricades;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityTypeLevelData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CAttackType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CTargetType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.CWeaponType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttack;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileBounce;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.combat.attacks.CUnitAttackMissileLine;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.CUnitAppliedUpgrade;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuff;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.unit.NonStackingStatBuffs;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.upgrade.*;

/**
 * Every kind of upgrade effect on every kind of unit: what a unit has depends on the level its owner has now and not
 * on how it got there, and without the upgrade the unit is what it was before.
 */
class UpgradeEffectTest {
	private static final War3ID UPGRADE = War3ID.fromString("Rtst");
	private static final War3ID SPELL = War3ID.fromString("Atst");
	private static final War3ID FOOTMAN = ProductionTestGame.FOOTMAN;
	private static final War3ID RIFLEMAN = ProductionTestGame.RIFLEMAN;
	private static final int LEVELS = 3;

	private final ProductionTestGame game = ProductionTestGame.create();

	UpgradeEffectTest() {
		TestObjects.set(this.game, "upgradeData",
				new CUpgradeData(null, AreaSpellGame.table("[Rtst]\nmaxlevel=3\n"), null, 1));
		TestObjects.set(this.game.getUnitData(), "upgradeData", this.game.getUpgradeData());
		int mana = 200;
		for (final War3ID id : new War3ID[] { FOOTMAN, RIFLEMAN }) {
			final CUnitType type = this.game.getUnitData().getUnitType(id);
			TestObjects.set(type, "attacks", new ArrayList<>(attacks()));
			TestObjects.set(type, "upgradesUsed", List.of(UPGRADE));
			TestObjects.set(type, "manaMaximum", mana);
			TestObjects.set(type, "maxLife", 100);
			TestObjects.set(type, "manaRegen", 0.7f);
			TestObjects.set(type, "speed", 270);
			TestObjects.set(type, "maxSpeed", 522);
			TestObjects.set(type, "defenseUpgradeBonus", 2);
			mana += 130;
		}
	}

	private static List<CUnitAttack> attacks() {
		return List.of(
				new CUnitAttackMissileLine(0.5f, 0.5f, CAttackType.NORMAL, 1.35f, 10, 2, 6, 1, 90, 250f, true,
						EnumSet.of(CTargetType.GROUND), "sound", CWeaponType.MLINE,
						EnumSet.noneOf(SecondaryTag.class), 0, "", true, 900, 150f, 50f, false),
				new CUnitAttackMissileBounce(0.5f, 0.5f, CAttackType.NORMAL, 1.75f, 20, 1, 4, 1, 400, 250f, true,
						EnumSet.of(CTargetType.AIR), "sound", CWeaponType.MBOUNCE,
						EnumSet.noneOf(SecondaryTag.class), 0, "", true, 900, 0.3f, 1, 100,
						EnumSet.of(CTargetType.AIR)));
	}

	private static Map<String, CUpgradeEffect> effects() {
		final Map<String, CUpgradeEffect> effects = new LinkedHashMap<>();
		effects.put("AttackDamage", new CUpgradeEffectAttackDamage(3, 2));
		effects.put("AttackDice", new CUpgradeEffectAttackDice(1, 1));
		effects.put("AttackRange", new CUpgradeEffectAttackRange(50, 25));
		effects.put("AttackSpeed", new CUpgradeEffectAttackSpeed(0.1f, 0.15f, "Rtst"));
		effects.put("AttackSpillDistance", new CUpgradeEffectAttackSpillDistance(30, 20));
		effects.put("AttackSpillRadius", new CUpgradeEffectAttackSpillRadius(30, 20));
		effects.put("AttackTargetCount", new CUpgradeEffectAttackTargetCount(1, 1));
		effects.put("ArmorType", new CUpgradeEffectArmorType(1));
		effects.put("DefenseUpgradeBonus", new CUpgradeEffectDefenseUpgradeBonus());
		effects.put("EnableWeapons", new CUpgradeEffectEnableWeapons(2));
		effects.put("HitPoints", new CUpgradeEffectHitPoints(50, 25));
		effects.put("HitPointsPcnt", new CUpgradeEffectHitPointsPcnt(0.15f, 0.1f));
		effects.put("HitPointRegen", new CUpgradeEffectHitPointRegen(0.1f, 0.2f));
		effects.put("ManaPoints", new CUpgradeEffectManaPoints(100, 50));
		effects.put("ManaPointsPcnt", new CUpgradeEffectManaPointsPcnt(0.15f, 0.1f));
		effects.put("ManaRegen", new CUpgradeEffectManaRegen(0.1f, 0.2f));
		effects.put("MovementSpeed", new CUpgradeEffectMovementSpeed(20, 10));
		effects.put("MovementSpeedPcnt", new CUpgradeEffectMovementSpeedPcnt(0.1f, 0.05f));
		effects.put("LumberCapacity", new CUpgradeEffectLumberCapacity(10, 10));
		effects.put("SpellLevel", new CUpgradeEffectSpellLevel(1, 1, SPELL));
		effects.put("Thorns", new CUpgradeEffectThorns(0.1f, 0.1f, true, "Rtst"));
		effects.put("SpikedBarricades", new CUpgradeEffectSpikedBarricades(5, 5));
		effects.put("Ultravision", new CUpgradeEffectUltravision());
		return effects;
	}

	private enum Situation {
		PLAIN, HANDICAP, BUFFS, ITEM, ILLUSION, NO_MANA, NO_ATTACK
	}

	@SuppressWarnings("unchecked")
	private void research(final CUpgradeEffect effect) {
		((Map<War3ID, CUpgradeType>) TestObjects.get(this.game.getUpgradeData(), "idToType")).put(UPGRADE,
				new CUpgradeType(UPGRADE, List.of(effect), false, null, 0, 0, LEVELS, 0, 0, null, 0, 0, false,
						Collections.emptyList()));
		for (final int player : new int[] { 0, 1 }) {
			setLevel(player, 0);
		}
	}

	private void setLevel(final int player, final int level) {
		this.game.getPlayer(player).setTechResearched(this.game, UPGRADE, level);
	}

	/** An ability of four levels which remembers no more than its level. */
	private CAbility spell() {
		final CAbility[] ability = new CAbility[1];
		final CAbilityType<CAbilityTypeLevelData> type = new CAbilityType<CAbilityTypeLevelData>(SPELL, SPELL,
				Collections.nCopies(LEVELS + 1, null)) {
			@Override
			public CAbility createAbility(final int handleId) {
				return null;
			}

			@Override
			public void setLevel(final CSimulation game, final CUnit unit, final CLevelingAbility existing,
					final int level) {
				existing.setLevel(game, unit, level);
			}
		};
		final CAbilityData abilityData = TestObjects.allocate(CAbilityData.class);
		TestObjects.set(abilityData, "aliasToAbilityType", new HashMap<>(Map.of(SPELL, type)));
		TestObjects.set(this.game, "abilityData", abilityData);
		ability[0] = new AbilityGenericSingleIconPassiveAbility(
				SPELL, SPELL, 900) {
			@Override
			public void onAdd(final CSimulation game, final CUnit unit) {
			}

			@Override
			public void onRemove(final CSimulation game, final CUnit unit) {
			}

			@Override
			public void onTick(final CSimulation game, final CUnit unit) {
			}
		};
		ability[0].setPermanent(true);
		return ability[0];
	}

	private CUnit unit(final Situation situation) {
		final CUnitType type = this.game.getUnitData().getUnitType(FOOTMAN);
		TestObjects.set(type, "manaMaximum", situation == Situation.NO_MANA ? 0 : 200);
		if (situation == Situation.NO_ATTACK) {
			TestObjects.set(type, "attacks", new ArrayList<>());
		}
		final CUnit unit = this.game.addUnit(FOOTMAN);
		this.game.getUnitData().addMissingDefaultAbilitiesToUnit(this.game, null, type, false, 0, 270, unit);
		unit.setSpeed(270);
		unit.setMaximumMana(type.getManaMaximum());
		unit.setMana(type.getManaMaximum() / 2);
		unit.setLife(this.game, 50);
		unit.add(this.game, spell());
		final CAbilityHarvest harvest = new CAbilityHarvest(901, War3ID.fromString("Ahar"), War3ID.fromString("Ahar"),
				1, 10, 10, 100, 1);
		harvest.setPermanent(true);
		unit.add(this.game, harvest);
		switch (situation) {
		case HANDICAP:
			unit.setHandicap(0.5f);
			break;
		case BUFFS:
			for (final NonStackingStatBuffType buff : new NonStackingStatBuffType[] { NonStackingStatBuffType.MAXHP,
					NonStackingStatBuffType.MAXMP, NonStackingStatBuffType.DEF, NonStackingStatBuffType.MVSPD }) {
				unit.addNonStackingStatBuff(this.game, new NonStackingStatBuff(buff, "test", 40));
			}
			unit.addNonStackingStatBuff(this.game,
					new NonStackingStatBuff(NonStackingStatBuffType.ATKSPD, "test", 0.4f));
			break;
		case ITEM:
			final CAbilityItemManaBonus item = new CAbilityItemManaBonus(902, War3ID.fromString("AItt"));
			TestObjects.set(item, "manaBonus", 100);
			item.setPermanent(true);
			unit.add(this.game, item);
			break;
		case ILLUSION:
			TestObjects.set(TestObjects.get(unit, "illusionState"), "illusion", true);
			break;
		default:
			break;
		}
		this.game.getUnitData().applyPlayerUpgradesToUnit(this.game, unit.getPlayerIndex(), type, unit);
		return unit;
	}

	private static void dump(final String prefix, final Object object, final Map<String, String> into) {
		for (Class<?> type = object.getClass(); type != Object.class; type = type.getSuperclass()) {
			for (final Field field : type.getDeclaredFields()) {
				if (field.getType().isPrimitive() && !Modifier.isStatic(field.getModifiers())) {
					into.put(prefix + field.getName(), String.valueOf(TestObjects.get(object, field.getName())));
				}
			}
		}
	}

	/** All the numbers of a unit an upgrade can reach. */
	private static Map<String, String> numbers(final CUnit unit) {
		final Map<String, String> numbers = new TreeMap<>();
		dump("stats ", TestObjects.get(unit, "stats"), numbers);
		dump("defense ", TestObjects.get(unit, "defenseState"), numbers);
		numbers.put("life", String.valueOf(unit.getLife()));
		numbers.put("armor", String.valueOf(unit.getDefenseTypeIndex()));
		int index = 0;
		for (final CUnitAttack attack : unit.getUnitSpecificAttacks()) {
			dump("attack" + index++ + " ", attack, numbers);
		}
		numbers.put("spell", String.valueOf(((CLevelingAbility) unit.getAbilities().get(0)).getLevel()));
		numbers.put("lumber",
				String.valueOf(unit.getFirstAbilityOfType(CAbilityHarvest.class).getLumberCapacity()));
		numbers.put("ultravision", String.valueOf(unit.visibility.ultravisionSources));
		final Map<String, Float> buffs = new TreeMap<>();
		final NonStackingStatBuffs held =
				(NonStackingStatBuffs) TestObjects
						.get(unit, "nonStackingStatBuffs");
		for (final NonStackingStatBuffType type : NonStackingStatBuffType.values()) {
			final float sum = held.sum(type, 0);
			if (sum != 0) {
				buffs.put(type.name(), sum);
			}
		}
		numbers.put("buffs", buffs.toString());
		numbers.put("spikes", String.valueOf(CAbilitySpikedBarricades.getDamage(unit)));
		numbers.put("upgrades", String.valueOf(unit.getAppliedUpgrades().size()));
		numbers.put("enabled", String.valueOf(((List<?>) TestObjects.get(unit, "stateModBuffs")).size()));
		return numbers;
	}

	private static String difference(final Map<String, String> expected, final Map<String, String> actual) {
		final List<String> lines = new ArrayList<>();
		for (final Map.Entry<String, String> entry : expected.entrySet()) {
			if (!entry.getValue().equals(actual.get(entry.getKey()))) {
				lines.add(entry.getKey() + " " + entry.getValue() + " -> " + actual.get(entry.getKey()));
			}
		}
		return lines.isEmpty() ? "ok" : lines.toString();
	}

	private String run(final Situation situation, final String step) {
		final CUnit living = unit(situation);
		final Map<String, String> before = numbers(living);
		switch (step) {
		case "raised and taken back":
			for (final int level : new int[] { 1, 2, 3, 2, 1, 0 }) {
				setLevel(0, level);
			}
			return difference(before, numbers(living));
		case "set at once and back":
			setLevel(0, 3);
			setLevel(0, 0);
			return difference(before, numbers(living));
		case "raised as made later":
			for (int level = 1; level <= LEVELS; level++) {
				setLevel(0, level);
			}
			final Map<String, String> later = numbers(unit(situation));
			if (situation == Situation.PLAIN) {
				final Map<String, String> plain = new TreeMap<>(before);
				plain.put("upgrades", later.get("upgrades"));
				assertNotEquals(plain, later);
			}
			return difference(later, numbers(living));
		case "lowered as made later":
			setLevel(0, 3);
			setLevel(0, 2);
			setLevel(0, 1);
			return difference(numbers(unit(situation)), numbers(living));
		case "to an owner without":
			setLevel(0, 2);
			CUnitOwnership.changeOwner(living, this.game, 1, false);
			return difference(before, numbers(living));
		case "to an owner of level 1":
			setLevel(0, 1);
			final Map<String, String> first = numbers(living);
			setLevel(0, 3);
			setLevel(1, 1);
			CUnitOwnership.changeOwner(living, this.game, 1, false);
			return difference(first, numbers(living));
		default:
			setLevel(0, 2);
			final Map<String, String> second = numbers(living);
			living.setTypeId(this.game, RIFLEMAN, true);
			living.setTypeId(this.game, FOOTMAN, true);
			final String there = difference(second, numbers(living));
			setLevel(0, 0);
			return "ok".equals(there) ? difference(before, numbers(living)) : there;
		}
	}

	@Test
	void theLevelAloneDecidesWhatAUnitHas() {
		final List<String> faults = new ArrayList<>();
		for (final String name : effects().keySet()) {
			for (final Situation situation : Situation.values()) {
				for (final String step : Arrays.asList("raised and taken back", "set at once and back",
						"raised as made later", "lowered as made later", "to an owner without",
						"to an owner of level 1", "changed type and back")) {
					final UpgradeEffectTest test = new UpgradeEffectTest();
					test.research(effects().get(name));
					String result;
					try {
						result = test.run(situation, step);
					}
					catch (final AssertionError exc) {
						result = "no effect";
					}
					if (!"ok".equals(result)) {
						faults.add(name + " | " + situation + " | " + step + " | " + result);
					}
				}
			}
		}
		assertEquals("", String.join("\n", faults));
	}

	@Test
	void aFormWithoutTheUpgradeTellsTheAbilitiesThatWatchIt() {
		research(new CUpgradeEffectSpikedBarricades(5, 5));
		setLevel(0, 1);
		TestObjects.set(this.game.getUnitData().getUnitType(RIFLEMAN), "upgradesUsed", List.of());
		final CUnit unit = unit(Situation.PLAIN);
		final List<Float> told = new ArrayList<>();
		unit.stateNotifier.subscribe((CUnitStateListener) Proxy.newProxyInstance(getClass().getClassLoader(),
				new Class<?>[] { CUnitStateListener.class }, (proxy, method, args) -> {
					if (method.getName().equals("upgradesChanged")) {
						told.add(CAbilitySpikedBarricades.getDamage(unit));
					}
					return method.getName().equals("hashCode") ? 1 : null;
				}));
		unit.setTypeId(this.game, RIFLEMAN, true);
		assertEquals(List.of(0f), told);
	}

	private static float attackSpeed(final CUnit unit) {
		return unit.getUnitSpecificAttacks().get(0).getTotalAttackSpeedPercent();
	}

	@Test
	void theAttackSpeedOfOnePlayersLevelDoesNotReachTheUnitsOfAnother() {
		research(new CUpgradeEffectAttackSpeed(0.1f, 0.15f, "Rtst"));
		final CUnit mine = unit(Situation.PLAIN);
		final CUnit other = unit(Situation.PLAIN);
		CUnitOwnership.changeOwner(other, this.game, 1, false);
		setLevel(0, 3);
		final float third = attackSpeed(mine);
		setLevel(1, 1);
		final float first = attackSpeed(other);
		assertNotEquals(first, third);
		// Any other bonus coming or going adds the bonuses up again.
		mine.computeDerivedFields(NonStackingStatBuffType.ATKSPD);
		assertEquals(third, attackSpeed(mine));
		setLevel(1, 0);
		assertEquals(1f, attackSpeed(other));
		mine.computeDerivedFields(NonStackingStatBuffType.ATKSPD);
		assertEquals(third, attackSpeed(mine));
	}

	@Test
	void theAttackSpeedBonusHasTheSameKeyInEveryGame() {
		final String[] keys = new String[2];
		for (int i = 0; i < keys.length; i++) {
			final WarcraftData data = new WarcraftData(null);
			data.add(AreaSpellGame.table("[Rtst]\nmaxlevel=3\neffect1=rats\nbase1=.1\nmod1=.1\n"), "UpgradeData",
					true);
			final CUpgradeType type = new CUpgradeData(null, data, null, 1).getType(UPGRADE);
			keys[i] = (String) TestObjects.get(type.getUpgradeEffects().get(0), "stackingKey");
		}
		assertEquals(keys[0], keys[1]);
	}

	private static Object roundTrip(final Object root) throws IOException {
		final InvocationHandler noRules = (proxy, method, args) -> "replace".equals(method.getName()) ? args[0]
				: (method.getReturnType() == boolean.class ? (Object) false : null);
		final SavedObjectGraph.Rules rules = (SavedObjectGraph.Rules) Proxy.newProxyInstance(
				UpgradeEffectTest.class.getClassLoader(), new Class<?>[] { SavedObjectGraph.Rules.class }, noRules);
		final ByteArrayOutputStream bodyBytes = new ByteArrayOutputStream();
		final SavedObjectGraph.Writer writer;
		try (DataOutputStream bodies = new DataOutputStream(bodyBytes)) {
			writer = new SavedObjectGraph.Writer(rules, bodies);
			writer.writeRoot(root);
		}
		try (DataInputStream bodies = new DataInputStream(new ByteArrayInputStream(bodyBytes.toByteArray()))) {
			return new SavedObjectGraph.Reader(rules, writer.finishTable(), bodies).readRoot();
		}
	}

	/** The bonuses of the unit come from the save, the upgrade from the data. */
	@SuppressWarnings("unchecked")
	private void saveAndLoad(final CUnit unit, final CUpgradeEffect newEffect) throws IOException {
		for (final String field : new String[] { "nonStackingStatBuffs", "stateModBuffs" }) {
			TestObjects.set(unit, field, roundTrip(TestObjects.get(unit, field)));
		}
		final CUpgradeType type = new CUpgradeType(UPGRADE, List.of(newEffect), false, null, 0, 0, LEVELS, 0, 0, null,
				0, 0, false, Collections.emptyList());
		((Map<War3ID, CUpgradeType>) TestObjects.get(this.game.getUpgradeData(), "idToType")).put(UPGRADE, type);
		for (final CUnitAppliedUpgrade applied : unit.getAppliedUpgrades()) {
			applied.setType(type);
		}
		this.game.renewUpgradeAttackSpeed();
	}

	@Test
	void theNextLevelAfterALoadedGameReplacesTheOneBefore() throws IOException {
		for (final String name : new String[] { "AttackSpeed", "Thorns", "EnableWeapons" }) {
			final UpgradeEffectTest plain = new UpgradeEffectTest();
			plain.research(effects().get(name));
			final CUnit never = plain.unit(Situation.PLAIN);
			final UpgradeEffectTest loaded = new UpgradeEffectTest();
			loaded.research(effects().get(name));
			final CUnit unit = loaded.unit(Situation.PLAIN);
			for (final int level : new int[] { 3, 1, 2, 0 }) {
				plain.setLevel(0, level);
				loaded.setLevel(0, level);
				loaded.saveAndLoad(unit, effects().get(name));
				assertEquals(numbers(never), numbers(unit), name + " level " + level);
				assertEquals(plain.held(never), loaded.held(unit), name + " level " + level);
			}
		}
	}

	private String held(final CUnit unit) {
		final StringBuilder held = new StringBuilder();
		for (final NonStackingStatBuffType type : NonStackingStatBuffType.values()) {
			for (final List<NonStackingStatBuff> buffs : ((NonStackingStatBuffs) TestObjects.get(unit,
					"nonStackingStatBuffs")).get(type).values()) {
				for (final NonStackingStatBuff buff : buffs) {
					held.append(type).append(' ').append(buff.getStackingKey()).append(' ').append(buff.getValue())
							.append('\n');
				}
			}
		}
		return held.append(((List<?>) TestObjects.get(unit, "stateModBuffs")).size()).toString();
	}

	@Test
	void theAttackSpeedAnOlderVersionSavedCountsOnce() throws IOException {
		research(effects().get("AttackSpeed"));
		final CUnit unit = unit(Situation.BUFFS);
		setLevel(0, 1);
		final float first = attackSpeed(unit);
		setLevel(0, 2);
		final float second = attackSpeed(unit);
		setLevel(0, 1);
		final NonStackingStatBuffs buffs = (NonStackingStatBuffs) TestObjects.get(unit, "nonStackingStatBuffs");
		final List<NonStackingStatBuff> held = buffs.get(NonStackingStatBuffType.ATKSPD).remove("Rtst");
		final String key = "0a6cbd7e-6b0e-4b4c-9a55-3f0f4f7a1c22";
		held.get(0).setStackingKey(key);
		buffs.get(NonStackingStatBuffType.ATKSPD).put(key, held);
		saveAndLoad(unit, effects().get("AttackSpeed"));
		assertEquals(first, attackSpeed(unit));
		setLevel(0, 2);
		assertEquals(second, attackSpeed(unit));
		setLevel(0, 0);
		assertEquals(1.4f, attackSpeed(unit), 1e-5f);
	}

	@Test
	void theUpgradeOfAnAttackKeepsNoUnitThatIsGone() {
		final CUpgradeEffect effect = new CUpgradeEffectEnableWeapons(2);
		research(effect);
		setLevel(0, 1);
		final CUnit unit = unit(Situation.PLAIN);
		assertEquals("1", numbers(unit).get("enabled"));
		unit.onRemove(this.game);
		for (final Field field : CUpgradeEffectEnableWeapons.class.getDeclaredFields()) {
			assertFalse(TestObjects.get(effect, field.getName()) instanceof Map, field.getName());
		}
	}
}
