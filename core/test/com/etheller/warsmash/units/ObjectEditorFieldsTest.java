package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import com.etheller.warsmash.NoSurvivedErrors;
import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.ArgbImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.mdx.MdxModel;
import com.etheller.warsmash.viewer5.handlers.w3x.MdxAssetLoader;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDestructable;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderDoodad;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.RenderUnitTypeData;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CDestructableData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CItemData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUnitData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CUpgradeData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.pathing.CBuildingPathingType;

/** The fields of the object editor the game reads for each kind of object, and values in them that are out of the ordinary. */
public class ObjectEditorFieldsTest {
	private static final War3ID ID = War3ID.fromString("x000");

	/** Notes every field that is asked of the rows of a table. */
	private static ObjectData recording(final ObjectData data, final Set<String> asked) {
		return (ObjectData) Proxy.newProxyInstance(ObjectData.class.getClassLoader(), new Class<?>[] { ObjectData.class },
				(proxy, method, args) -> {
					final Object result = call(data, method, args);
					return result instanceof GameObject ? recording((GameObject) result, asked) : result;
				});
	}

	private static GameObject recording(final GameObject row, final Set<String> asked) {
		return (GameObject) Proxy.newProxyInstance(GameObject.class.getClassLoader(), new Class<?>[] { GameObject.class },
				(proxy, method, args) -> {
					if ((args != null) && (args[0] instanceof String)) {
						asked.add((String) args[0]);
					}
					final Object result = call(row, method, args);
					return result instanceof GameObject ? recording((GameObject) result, asked) : result;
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

	private static WarcraftData data(final String fields) {
		final DataTable table = new DataTable(null);
		try {
			table.readTXT(new ByteArrayInputStream(("[x000]\n" + fields).getBytes(StandardCharsets.UTF_8)), true);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
		final WarcraftData data = new WarcraftData(null);
		data.add(table, "Profile", true);
		return data;
	}

	private interface Reader {
		void read(ObjectData data);
	}

	private static CUnitType readUnit(final ObjectData data) {
		final CUpgradeData upgrades = new CUpgradeData(null, data(""), null, 1);
		final CUnitData units = new CUnitData(null, data, null, upgrades, new CPathingTextures(null), 1, 1);
		final CUnitType type = (CUnitType) TestObjects.call(units, "parseUnitType",
				new Class<?>[] { War3ID.class, ArgbImage.class, GameObject.class }, ID, null, data.get(ID));
		units.getFormationRank(ID);
		units.getTurnRate(ID);
		units.getShadowImageCount(ID);
		units.getProjectileLaunchX(ID);
		units.getProjectileLaunchY(ID);
		units.getProjectileLaunchZ(ID);
		return type;
	}

	private static void readUnitArt(final ObjectData data) {
		final MdxAssetLoader loader = (MdxAssetLoader) Proxy.newProxyInstance(MdxAssetLoader.class.getClassLoader(),
				new Class<?>[] { MdxAssetLoader.class }, (proxy, method, args) -> method.getReturnType() == boolean.class
						? (Object) false : method.getReturnType() == MdxModel.class ? TestObjects.allocate(MdxModel.class) : null);
		new RenderUnitTypeData(data, new CompoundDataSource(new ArrayList<>()), loader,
				new DataTable(null), new DataTable(null)).get(ID);
	}

	private static Set<String> asked(final Reader reader) {
		final Set<String> asked = new TreeSet<>();
		reader.read(recording(data("uberSplat=x\n"), asked));
		return asked;
	}

	public static final String[] ODD_VALUES = { "", "-", "_", "-1", "0", "2147483647", "99999999999999999999",
			"-99999999999999", "a,,b, ,c", ",", " hfoo , hpea ", "zzzz", "abc", "x000", "1.5", "nan", "NaN", "Infinity", "1e40",
			"hfoo,hpea,hfoo" };

	public static final String UNIT = "AGI AGIplus Builds DependencyOr Farea1 Farea2 HP Harea1 Harea2 Hfact1 Hfact2 INT INTplus "
					+ "Makeitems MissileHoming Missilearc Missileart Missilespeed Primary Propernames Qarea1 Qarea2 "
					+ "Qfact1 Qfact2 Requires Requiresamount Requirescount Researches Revive RngBuff1 RngBuff2 STR "
					+ "STRplus Sellitems Sellunits Trains Upgrade abilList acquire armor atkType1 atkType2 auto "
					+ "backSw1 backSw2 bldtm bountydice bountyplus bountysides canBuildOn canFlee canSleep "
					+ "cargoSize castbsw castpt collision cool1 cool2 damageLoss1 damageLoss2 death deathType def "
					+ "defType defUp dice1 dice2 dmgUp1 dmgUp2 dmgplus1 dmgplus2 dmgpt1 dmgpt2 fatLOS fmade "
					+ "formation fused goldRep goldcost heroAbilList hideHeroBar hideHeroDeathMsg hideHeroMinimap "
					+ "hideOnMinimap impactZ isBuildOn isbldg launchX launchY launchZ level lumberRep "
					+ "lumberbountydice lumberbountyplus lumberbountysides lumbercost mana0 manaN maxSpd minRange "
					+ "minSpd moveFloor moveHeight movetp nameCount nbmmIcon nsight occH orientInterp points "
					+ "preventPlace prio propWin race rangeN1 rangeN2 regenHP regenMana regenType reptm "
					+ "requirePlace selCircOnWater showUI1 showUI2 sides1 sides2 sight spd special spillDist1 "
					+ "spillDist2 spillRadius1 spillRadius2 splashTargs1 splashTargs2 stockInitial stockMax "
					+ "stockRegen stockStart targCount1 targCount2 targType targs1 targs2 tilesets turnRate type "
					+ "unitShadow upgrades weapTp1 weapTp2 weapType1 weapType2 weapsOn";
	private static final String UNIT_ART = "Attachmentanimprops Specialart animProps blend blue buildingShadow customTeamColor elevPts "
					+ "elevRad file fileVerFlags green isbldg maxPitch maxRoll modelScale orientInterp pathTex race "
					+ "red run scale selZ shadowH shadowW shadowX shadowY teamColor type uberSplat unitShadow "
					+ "unitSound walk";
	public static final String ITEM = "HP Level Requires Requiresamount abilList armor class colorB colorG colorR cooldownID drop "
					+ "droppable goldcost ignoreCD lumbercost morph oldLevel pawnable perishable pickRandom powerup "
					+ "prio scale sellable stackMax stockInitial stockMax stockRegen stockStart usable uses";
	private static final String UPGRADE = "Name class effect1 effect2 effect3 effect4 global goldbase goldmod inherit lumberbase "
					+ "lumbermod maxlevel race timebase timemod";
	public static final String DESTRUCTABLE = "HP Name armor buildTime goldRep lumberRep occH pathTex pathTexDeath repairTime targType";

	private static void readItem(final ObjectData data) {
		new CItemData(data, 1).getItemType(ID);
	}

	private static void readUpgrade(final ObjectData data) {
		new CUpgradeData(null, data, null, 1).getType(ID);
	}

	private static void readDestructable(final ObjectData data) {
		new CDestructableData(data, new CPathingTextures(null)).getUnitType(ID);
	}

	private static void asks(final String fields, final Reader reader) {
		final Set<String> lost = new TreeSet<>(Arrays.asList(fields.split(" ")));
		lost.removeAll(asked(reader));
		assertEquals(Collections.emptySet(), lost, "fields nothing asks for any more");
	}

	@Test
	void everyFieldIsStillAskedFor() {
		asks(UNIT, ObjectEditorFieldsTest::readUnit);
		asks(UNIT_ART, ObjectEditorFieldsTest::readUnitArt);
		asks(ITEM, ObjectEditorFieldsTest::readItem);
		asks(UPGRADE, ObjectEditorFieldsTest::readUpgrade);
		asks(DESTRUCTABLE, ObjectEditorFieldsTest::readDestructable);
	}

	/** Classes that read their fields with the world around them: here only that they still name them. */
	private static void names(final Class<?> reader, final String fields) throws IOException {
		final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (InputStream in = reader.getResourceAsStream(reader.getSimpleName() + ".class")) {
			final byte[] part = new byte[8192];
			for (int read = in.read(part); read >= 0; read = in.read(part)) {
				bytes.write(part, 0, read);
			}
		}
		final String constants = new String(bytes.toByteArray(), StandardCharsets.ISO_8859_1);
		for (final String field : fields.split(" ")) {
			// a text in a class file: the tag 1, its length in two bytes and the text
			assertTrue(constants.contains("\u0001\u0000" + (char) field.length() + field),
					reader.getSimpleName() + " " + field);
		}
	}

	@Test
	void theReadersOfTheWorldStillNameTheirFields() throws Exception {
		final Class<?> doodads = Class.forName("com.etheller.warsmash.viewer5.handlers.w3x.MapViewerDoodads");
		names(doodads, "file numVar pathTex fixedRot maxPitch maxRoll defScale flyH walkable noRender portraitmodel shadow");
		names(RenderDoodad.class, "walkable animInFog showInFog lightweight vertR vertG vertB");
		names(RenderDestructable.class, "texFile texID selcircsize selectable walkable colorR colorG colorB");
		names(AbilityDataUI.class, "Buffart Bufftip Buffubertip TargetArt Targetattach Targetattach1 Targetattachcount "
				+ "SpecialArt Specialattach EffectArt Effectattach Missileart Missilearc Missilespeed MissileHoming "
				+ "LightningEffect Effectsound Effectsoundlooped Art Buttonpos Hotkey Tip Ubertip Revivetip Awakentip "
				+ "Description");
	}

	private static void takesOddValues(final Reader reader) {
		for (final String field : asked(reader)) {
			for (final String value : ODD_VALUES) {
				try {
					reader.read(data("uberSplat=x\nweapsOn=3\n" + field + "=" + value + "\n"));
				}
				catch (final RuntimeException e) {
					throw new AssertionError(field + "=" + value, e);
				}
			}
		}
	}

	@Test
	@NoSurvivedErrors.Expected("Weapons of no known kind")
	void noValueOfAnyFieldBreaksTheType() {
		takesOddValues(ObjectEditorFieldsTest::readUnit);
		takesOddValues(ObjectEditorFieldsTest::readUnitArt);
		takesOddValues(ObjectEditorFieldsTest::readItem);
		takesOddValues(ObjectEditorFieldsTest::readUpgrade);
		takesOddValues(ObjectEditorFieldsTest::readDestructable);
	}

	@Test
	void whatNamesNothingAsksForNothing() {
		final CUnitType type = readUnit(data("auto=-\nrequirePlace=lava,_, Blighted \npreventPlace=-\n"
				+ "Requirescount=40\nRequires1=hkee\n"));
		assertNull(type.getDefaultAutocastAbility());
		assertEquals(EnumSet.of(CBuildingPathingType.BLIGHTED), type.getRequiredPathingTypes());
		assertEquals(EnumSet.noneOf(CBuildingPathingType.class), type.getPreventedPathingTypes());
		assertEquals("hkee", type.getRequirementsTier(1).get(0).getRequirement().asStringValue());
		assertEquals("Adev", readUnit(data("auto= Adev\n")).getDefaultAutocastAbility().asStringValue());
	}
}
