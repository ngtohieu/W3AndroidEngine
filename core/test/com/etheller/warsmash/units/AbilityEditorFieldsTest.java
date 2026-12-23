package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUpgradeType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CWayGates;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.blight.CAbilityBlight;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.item.shop.CAbilityNeutralBuilding;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.generic.CLevelingAbility;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.CAbilityType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.types.definitions.CAbilityTypeDefinition;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.BuilderBench;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CAbilityData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;

/** The fields of the object editor each kind of ability reads, and values out of the ordinary in them and in upgrades. */
class AbilityEditorFieldsTest {
	private static final War3ID MADE_BY_MAP = War3ID.fromString("x000");
	private static final String ABILITY = "Animnames Area1 BuffID1 Cast1 Cool1 Cost1 DataA1 DataB1 DataC1 DataD1 DataE1 "
			+ "DataF1 DataG1 DataH1 DataI1 DataJ1 Dur1 EfctID1 HeroDur1 LightningEffect MissileHoming Missilespeed Order "
			+ "Rng1 Targetattachcount UnitID1 checkDep code levels reqLevel targs1";
	private static final String[] VALUES = { "", "-", "-1", "0", "2147483647", "-99999999999999", "a,,b, ,c", "zzzz",
			"NaN", "1e40", "hfoo,hpea,hfoo" };
	private static BuilderBench bench;
	private static CAbilityData abilityData;
	private static final Map<War3ID, CAbilityTypeDefinition> DEFINITIONS = definitions();

	@SuppressWarnings("unchecked")
	private static Map<War3ID, CAbilityTypeDefinition> definitions() {
		// The spells read their descriptions from the engine's own assets.
		final Files before = Gdx.files;
		Gdx.files = (Files) Proxy.newProxyInstance(AbilityEditorFieldsTest.class.getClassLoader(),
				new Class<?>[] { Files.class }, (proxy, method, args) -> new FileHandle(new File("assets", (String) args[0])));
		try {
			abilityData = new CAbilityData(new DataTable(null), 1, Collections.emptyList());
		}
		finally {
			Gdx.files = before;
		}
		final Map<War3ID, CAbilityTypeDefinition> definitions = new TreeMap<>(
				(a, b) -> a.asStringValue().compareTo(b.asStringValue()));
		definitions.putAll((Map<War3ID, CAbilityTypeDefinition>) TestObjects.get(abilityData, "codeToAbilityTypeDefinition"));
		return definitions;
	}

	private static BuilderBench bench() {
		final BuilderBench bench = new BuilderBench();
		TestObjects.set(bench.game, "abilityData", abilityData);
		TestObjects.set(bench.game, "wayGates", new CWayGates());
		return bench;
	}

	private static GameObject row(final War3ID code, final String fields) {
		final DataTable table = new DataTable(null);
		try {
			table.readTXT(new ByteArrayInputStream(
					("[x000]\ncode=" + code.asStringValue() + "\n" + fields).getBytes(StandardCharsets.UTF_8)), true);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
		final WarcraftData data = new WarcraftData(null);
		data.add(table, "Profile", true);
		return data.get(MADE_BY_MAP);
	}

	private static GameObject recording(final GameObject row, final Set<String> asked) {
		return (GameObject) Proxy.newProxyInstance(GameObject.class.getClassLoader(), new Class<?>[] { GameObject.class },
				(proxy, method, args) -> {
					if ((args != null) && (args[0] instanceof String)) {
						asked.add((String) args[0]);
					}
					return call(row, method, args);
				});
	}

	private static Object call(final Object on, final Method method, final Object[] args) throws Throwable {
		try {
			return method.invoke(on, args);
		}
		catch (final InvocationTargetException e) {
			throw e.getCause();
		}
	}

	/** The type, an ability of it and that ability at each of the levels. */
	private static CAbilityType<?> read(final CAbilityTypeDefinition definition, final GameObject row, final int... levels) {
		final CAbilityType<?> type = definition.createAbilityType(MADE_BY_MAP, row);
		final CAbility ability = type.createAbility(900);
		if (ability instanceof CLevelingAbility) {
			final CUnit unit = bench.unit(100, 100);
			// these two look at the units and the ground round them, which the bench does not have
			if (!(ability instanceof CAbilityNeutralBuilding) && !(ability instanceof CAbilityBlight)) {
				unit.add(bench.game, ability);
			}
			for (final int level : levels) {
				type.setLevel(bench.game, unit, (CLevelingAbility) ability, level);
			}
		}
		return type;
	}

	private static void takes(final Map<String, String> failures, final War3ID code,
			final CAbilityTypeDefinition definition, final String fields, final int... levels) {
		try {
			read(definition, row(code, fields), levels);
		}
		catch (final RuntimeException | OutOfMemoryError e) {
			failures.merge(e + " at " + (e.getStackTrace().length == 0 ? "" : e.getStackTrace()[0]),
					code.asStringValue() + " " + fields.replace('\n', ' '), (a, b) -> a);
		}
	}

	private static Set<String> asked(final CAbilityTypeDefinition definition) {
		final Set<String> asked = new TreeSet<>();
		read(definition, recording(row(MADE_BY_MAP, "levels=1\n"), asked), 1);
		return asked;
	}

	@Test
	void everyFieldIsStillAskedFor() {
		final Set<String> lost = new TreeSet<>(Arrays.asList(ABILITY.split(" ")));
		bench = bench();
		DEFINITIONS.values().forEach(definition -> lost.removeAll(asked(definition)));
		assertEquals(Collections.emptySet(), lost, "fields nothing asks for any more");
	}

	@Test
	void noValueOfAnyFieldBreaksAnAbility() {
		final Map<String, String> failures = new TreeMap<>();
		DEFINITIONS.forEach((code, definition) -> {
			bench = bench();
			for (final String field : asked(definition)) {
				if (!"code".equals(field)) {
					for (final String value : VALUES) {
						takes(failures, code, definition, "levels=1\n" + field + "=" + value + "\n", 1);
					}
				}
			}
		});
		assertEquals(Collections.emptyMap(), failures);
	}

	/** Levels the data have no fields for, no levels at all, and a level the ability does not have. */
	@Test
	void levelsAndDataNeedNotFitEachOther() {
		final Map<String, String> failures = new TreeMap<>();
		DEFINITIONS.forEach((code, definition) -> {
			bench = bench();
			takes(failures, code, definition, "levels=4\nDataA1=2\nDur1=3\n", 1, 2, 4, 1);
			takes(failures, code, definition, "levels=1\nDataA1=2\nDataA2=3\nDataA3=4\n", 1);
			takes(failures, code, definition, "levels=0\nDataA1=2\n", 1);
			takes(failures, code, definition, "", 1);
		});
		assertEquals(Collections.emptyMap(), failures);
	}

	private static final String[] UPGRADE_EFFECTS = { "ratd", "rlev", "rhpx", "rmnx", "rmvx", "rmnr", "rhpo", "rman",
			"rmov", "ratx", "ratr", "rats", "rhpr", "rtma", "rarm", "rspi", "rspp", "rart", "renw", "rlum", "rasd", "rasr",
			"ratc", "raud", "rrai", "rauv" };

	/** What an upgrade of any numbers gives a unit are numbers, and taking it off again gives back what was there. */
	@Test
	void noValueOfAnUpgradeBreaksAUnit() {
		final Map<String, String> failures = new TreeMap<>();
		for (final String effect : UPGRADE_EFFECTS) {
			bench = bench();
			for (final String field : new String[] { "base1", "mod1", "code1" }) {
				for (final String value : VALUES) {
					final WarcraftData data = (WarcraftData) row(MADE_BY_MAP, "maxlevel=3\neffect1=" + effect
							+ "\nbase1=1\nmod1=1\ncode1=Adef\n" + field + "=" + value + "\n").getTable();
					try {
						final CUpgradeType type = new CUpgradeData(null, data, null, 1).getType(MADE_BY_MAP);
						final CUnit unit = bench.unit(100, 100);
						TestObjects.set(unit.getUnitType(), "maxLife", 100);
						TestObjects.set(unit.getUnitType(), "manaMaximum", 50);
						TestObjects.set(unit.getUnitType(), "manaRegen", 1f);
						unit.setMaximumLife(100);
						unit.setLife(bench.game, 100);
						unit.setMaximumMana(50);
						final String before = numbers(unit);
						for (int level = 1; level <= 3; level++) {
							type.apply(bench.game, unit, level);
							final String during = numbers(unit);
							if (during.contains("NaN") || during.contains("Infinity")
									|| (!value.startsWith("-") && ((unit.getLife() < 100) || (unit.getMaximumMana() < 50)))) {
								failures.merge(during, effect + " " + field + "=" + value, (a, b) -> a);
							}
							type.unapply(bench.game, unit, level);
							// not for one that takes all life or mana, nor for one whose size leaves no room for the
							// unit's own number in a float
							if (!value.startsWith("-") && (value.length() < 8) && !value.equals("1e40") && !before.equals(numbers(unit))) {
								failures.merge(effect + " left " + numbers(unit) + " of " + before, field + "=" + value,
										(a, b) -> a);
							}
						}
					}
					catch (final RuntimeException e) {
						failures.merge(e + " at " + e.getStackTrace()[0], effect + " " + field + "=" + value, (a, b) -> a);
					}
				}
			}
		}
		assertEquals(Collections.emptyMap(), failures);
	}

	private static String numbers(final CUnit unit) {
		return unit.getMaximumLife() + " " + unit.getLife() + " " + unit.getMaximumMana() + " " + unit.getMana() + " "
				+ unit.getBaseSpeed() + " " + unit.getSpeed() + " " + unit.getDefense() + " " + unit.getDefenseTypeIndex() + " "
				+ unit.getLifeRegenBonus() + " " + unit.getManaRegenBonus();
	}
}
