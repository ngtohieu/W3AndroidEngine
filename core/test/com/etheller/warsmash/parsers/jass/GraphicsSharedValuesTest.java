package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.interpreter.ast.function.ConvertedConstant;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.IntegerJassValue;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.RealJassValue;
import com.etheller.interpreter.ast.value.StringJassValue;
import com.etheller.interpreter.ast.value.visitor.BooleanJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.ObjectJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;
import com.etheller.interpreter.ast.value.visitor.StringJassValueVisitor;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.StandardObjectData;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability.AbilityDataUI;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItem;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CItemType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilities.CAbilityGenericDoNothing;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CItemData;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.trigger.enumtypes.CEffectType;

/**
 * Players of one game may play with different graphics, whose packages give the object data other values. What a
 * script reads is the same for all of them.
 */
class GraphicsSharedValuesTest {
	private static final int UNIT = War3ID.fromString("x001").getValue();
	private static final String[] UNIT_NUMBERS = { "modelScale", "scale", "selZ", "walk", "run", "blend", "red", "green",
			"blue" };

	@TempDir
	File temp;
	private DataSource files;

	@BeforeEach
	void gameData() throws Exception {
		write("UI/WorldEditGameStrings.txt", "[WorldEditStrings]\r\n");
		final StringBuilder unit = new StringBuilder("[x001]\r\nfile=unit\\classic\r\nfile:hd=unit\\hd\r\n");
		int value = 20;
		for (final String field : UNIT_NUMBERS) {
			// half of them with a value of the Classic graphics' own, half with one for all
			unit.append(field).append((value % 2) == 0 ? "=" : ":sd=").append(value).append("\r\n");
			unit.append(field).append(":hd=").append(value + 100).append("\r\n");
			value++;
		}
		write("Units/UnitSkin.txt", unit.toString());
		write("Units/UnitUI.slk", slk("unitUIID", "x001", "name", "unit"));
		write("Units/ItemSkin.txt", "[i001]\r\nfile=item\\classic\r\nfile:hd=item\\hd\r\nscale=1.5\r\nscale:hd=2.5\r\n"
				+ "colorR=11\r\ncolorR:hd=111\r\ncolorG:sd=12\r\ncolorG:hd=112\r\ncolorB=13\r\ncolorB:hd=113\r\n"
				+ "Art=classic.blp\r\nArt:hd=hd.blp\r\n");
		write("Units/ItemData.slk", slk("itemID", "i001", "HP", "75"));
		write("Units/AbilitySkin.txt", "[A000]\r\nArt=classic.blp\r\nArt:hd=hd.blp\r\nCasterart=one.mdl,two.mdl\r\n"
				+ "Casterart:hd=hd.mdl\r\nTargetart=t.mdl\r\nTargetart:hd=thd.mdl\r\nSpecialart:hd=only.mdl\r\n"
				+ "Researchart=r.blp\r\nResearchart:hd=rhd.blp\r\nEffectart:sd=e.mdl\r\nEffectart:hd=ehd.mdl\r\n"
				+ "[B000]\r\nTargetart=buff.mdl\r\nTargetart:hd=buffhd.mdl\r\n");
		write("Units/AbilityData.slk", slk("alias", "A000", "code", "A000"));
		write("Units/AbilityBuffData.slk", slk("alias", "B000", "code", "B000"));
		write("Units/AbilityMetaData.slk", "ID;PWXL;N;E\r\nB;X5;Y3;D0\r\nC;Y1;X1;K\"ID\"\r\nC;X2;K\"field\"\r\n"
				+ "C;X3;K\"slk\"\r\nC;X4;K\"index\"\r\nC;X5;K\"type\"\r\n"
				+ "C;Y2;X1;K\"aart\"\r\nC;X2;K\"Art\"\r\nC;X3;K\"Profile\"\r\nC;X4;K0\r\nC;X5;K\"icon\"\r\n"
				+ "C;Y3;X1;K\"acat\"\r\nC;X2;K\"Casterart\"\r\nC;X3;K\"Profile\"\r\nC;X4;K0\r\nC;X5;K\"modelList\"\r\nE\r\n");
		this.files = new FolderDataSource(this.temp.toPath());
	}

	private void write(final String path, final String text) throws Exception {
		final File file = new File(this.temp, path);
		Files.createDirectories(file.getParentFile().toPath());
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
	}

	private static String slk(final String idColumn, final String id, final String column, final String value) {
		return "ID;PWXL;N;E\r\nB;X2;Y2;D0\r\nC;Y1;X1;K\"" + idColumn + "\"\r\nC;X2;K\"" + column + "\"\r\nC;Y2;X1;K\"" + id
				+ "\"\r\nC;X2;K\"" + value + "\"\r\nE\r\n";
	}

	/** One player's game: the same map and data, with their own graphics. */
	private final class Player {
		private final NativeTestWorld world = new NativeTestWorld();
		private final CUnit unit;
		private final CItem item;
		private final WarcraftData units;
		private final WarcraftData items;
		private final WarcraftData abilities;

		Player(final GraphicsSet graphics) throws Exception {
			final StandardObjectData data = new StandardObjectData(GraphicsSharedValuesTest.this.files, graphics);
			this.units = data.getStandardUnits();
			this.items = data.getStandardItems();
			this.abilities = data.getStandardAbilities();
			this.unit = this.world.game.createUnit(new War3ID(UNIT), 0, 500, 500, 0);
			this.unit.setVertexColor(null);
			TestObjects.set(this.world.game.getUnitData(), "unitData", this.units);
			TestObjects.set(this.world.game, "itemData", new CItemData(this.items, 1));
			final CItemType type = this.world.game.getItemData().getItemType(War3ID.fromString("i001"));
			this.item = new CItem(900, 0, 0, 75, War3ID.fromString("i001"), type);
			final GameUI gameUI = TestObjects.allocate(GameUI.class);
			final DataTable skins = new DataTable(StringBundle.EMPTY);
			final Element skin = new Element("Default", skins);
			skin.setField("CommandButtonDisabledArtPath", "Disabled\\");
			TestObjects.set(gameUI, "skin", skin);
			TestObjects.set(gameUI, "skinData", skins);
			final Warcraft3MapRuntimeObjectData all = new Warcraft3MapRuntimeObjectData(this.units, this.items,
					new DataTable(StringBundle.EMPTY), new DataTable(StringBundle.EMPTY), this.abilities,
					data.getStandardAbilityBuffs(), new DataTable(StringBundle.EMPTY), null, null);
			TestObjects.set(this.world.viewer, "allObjectData", all);
			TestObjects.set(this.world.viewer, "dataSource", GraphicsSharedValuesTest.this.files);
			TestObjects.set(this.world.viewer, "abilityDataUI", new AbilityDataUI(all, gameUI, null));
		}

		private JassValue call(final String name, final JassValue... arguments) {
			return this.world.program.getJassNativeManager().getUndeclaredNative(name).call(Arrays.asList(arguments),
					this.world.program.getGlobalScope(), null);
		}

		private String text(final String name, final JassValue... arguments) {
			return call(name, arguments).visit(StringJassValueVisitor.getInstance());
		}

		/** Every field of units and items a script can ask for, with what this player's game answers. */
		private Map<String, Object> fields() throws Exception {
			final Map<String, Object> answers = new TreeMap<>();
			for (final String of : new String[] { "Unit", "Item" }) {
				final HandleJassValue object = new HandleJassValue(null, "Unit".equals(of) ? this.unit : this.item);
				for (final int field : codes(of, "INT")) {
					answers.put(of + new War3ID(field), call("BlzGet" + of + "IntegerField", object, constant(field))
							.visit(IntegerJassValueVisitor.getInstance()));
				}
				for (final int field : codes(of, "REAL")) {
					answers.put(of + new War3ID(field), call("BlzGet" + of + "RealField", object, constant(field))
							.visit(RealJassValueVisitor.getInstance()));
				}
				for (final int field : codes(of, "BOOL")) {
					answers.put(of + new War3ID(field), call("BlzGet" + of + "BooleanField", object, constant(field))
							.visit(BooleanJassValueVisitor.getInstance()));
				}
				for (final int field : codes(of, "STRING")) {
					answers.put(of + new War3ID(field),
							text("BlzGet" + of + "StringField", object, constant(field)));
				}
			}
			return answers;
		}
	}

	private static JassValue constant(final int field) {
		return new HandleJassValue(null, new ConvertedConstant("field", field));
	}

	private static JassValue code(final String rawcode) {
		return IntegerJassValue.of(War3ID.fromString(rawcode).getValue());
	}

	@SuppressWarnings("unchecked")
	private static Collection<Integer> codes(final String of, final String kind) throws Exception {
		final java.lang.reflect.Field field = ObjectFieldNatives.class
				.getDeclaredField(of.toUpperCase() + "_" + kind + "_GET");
		field.setAccessible(true);
		return ((Map<Integer, ?>) field.get(null)).keySet();
	}

	@Test
	void everyFieldOfAUnitAndAnItemIsTheSameForBoth() throws Exception {
		final Player classic = new Player(GraphicsSet.CLASSIC);
		final Player reforged = new Player(GraphicsSet.REFORGED);
		// the tables themselves differ
		assertNotEquals(classic.units.get("x001").getField("walk"), reforged.units.get("x001").getField("walk"));
		assertNotEquals(classic.items.get("i001").getField("Art"), reforged.items.get("i001").getField("Art"));
		final Map<String, Object> answers = classic.fields();
		assertTrue(answers.size() > 80, answers.keySet()::toString);
		assertEquals(answers, reforged.fields());
		assertEquals(20.0, answers.get("Unitusca"));
		assertEquals(23.0, answers.get("Unituwal"));
		assertEquals(24.0, answers.get("Uniturun"));
		assertEquals(26, answers.get("Unituclr"));
		assertEquals(1.5, answers.get("Itemisca"));
		assertEquals(12, answers.get("Itemiclg"));
		assertEquals("item\\classic", answers.get("Itemifil"));
		assertEquals("classic.blp", answers.get("Itemiico"));
	}

	@Test
	void theLooksOfAbilitiesAreReadTheSameByBoth() throws Exception {
		final List<String> answers = new ArrayList<>();
		for (final GraphicsSet graphics : new GraphicsSet[] { GraphicsSet.CLASSIC, GraphicsSet.REFORGED }) {
			final Player player = new Player(graphics);
			final StringBuilder read = new StringBuilder();
			for (final String rawcode : new String[] { "A000", "B000" }) {
				for (final CEffectType type : new CEffectType[] { CEffectType.TARGET, CEffectType.SPECIAL,
						CEffectType.EFFECT }) {
					read.append(player.text("GetAbilityEffectById", code(rawcode), new HandleJassValue(null, type),
							IntegerJassValue.of(0))).append(';');
				}
			}
			read.append(player.text("GetAbilityEffectById", code("A000"), new HandleJassValue(null, CEffectType.CASTER),
					IntegerJassValue.of(1))).append(';');
			// art only the package has: no effect for anyone, as a handle more would be a difference
			final Object effect = player.call("AddSpellEffectById", code("A000"),
					new HandleJassValue(null, CEffectType.SPECIAL), RealJassValue.of(0), RealJassValue.of(0))
					.visit(ObjectJassValueVisitor.getInstance());
			read.append(effect).append(';');
			read.append(player.text("BlzGetAbilityIcon", code("A000"))).append(';');
			read.append(player.text("BlzGetItemIconPath", new HandleJassValue(null, player.item))).append(';');
			final HandleJassValue ability = new HandleJassValue(null, new CAbilityGenericDoNothing(
					War3ID.fromString("A000"), War3ID.fromString("A000"), 1));
			read.append(player.text("BlzGetAbilityStringField", ability, constant(War3ID.fromString("aart").getValue())))
					.append(';');
			read.append(player.text("BlzGetAbilityStringLevelArrayField", ability,
					constant(War3ID.fromString("acat").getValue()), IntegerJassValue.of(0), IntegerJassValue.of(1)))
					.append(';');
			final GameObject row = player.abilities.get("A000");
			read.append(player.text("GetGameObjectField", new HandleJassValue(null, row),
					new StringJassValue("Researchart"))).append(';');
			// what a script gives is read back by everyone
			player.call("BlzSetAbilityIcon", code("A000"), new StringJassValue("own.blp"));
			player.call("BlzSetItemIconPath", new HandleJassValue(null, player.item), new StringJassValue("own.blp"));
			read.append(player.text("BlzGetAbilityIcon", code("A000")))
					.append(player.text("BlzGetItemIconPath", new HandleJassValue(null, player.item)));
			answers.add(read.toString());
		}
		assertEquals("t.mdl;;e.mdl;buff.mdl;;;one.mdl;null;classic.blp;classic.blp;classic.blp;two.mdl;r.blp;"
				+ "own.blpown.blp", answers.get(0));
		assertEquals(answers.get(0), answers.get(1));
	}

	@Test
	void whatAMapChangesIsTheSameForBoth() throws Exception {
		final List<String> answers = new ArrayList<>();
		for (final GraphicsSet graphics : new GraphicsSet[] { GraphicsSet.CLASSIC, GraphicsSet.REFORGED }) {
			final StandardObjectData data = new StandardObjectData(this.files, graphics);
			final WarcraftData units = data.getStandardUnits();
			final WarcraftData abilities = data.getStandardAbilities();
			units.cloneUnit("x001", "x002");
			units.get("x002").setField("UnitUI", "walk", "300");
			units.get("x002").setField("UnitUI", "run", "310", 0);
			units.get("x002").clearFieldList("UnitUI", "blend");
			units.cloneUnit("x002", "x003");
			abilities.cloneUnit("A000", "A001");
			abilities.get("A001").setField("Profile", "Casterart", "new.mdl", 1);
			abilities.get("A001").setField("Profile", "Specialart", "s.mdl");
			abilities.cloneUnit("A000", "A002");
			abilities.get("A002").setFieldRange("Profile", "Art", "up.blp", 1, 4);
			units.compactFields();
			abilities.compactFields();
			final StringBuilder read = new StringBuilder();
			for (final String id : new String[] { "x001", "x002", "x003" }) {
				final GameObject unit = units.get(id).getClassic();
				for (final String field : UNIT_NUMBERS) {
					read.append(unit.getFieldAsFloat(field, 0)).append(' ');
				}
				read.append(unit.getField("file")).append(unit.getName()).append(unit.getId()).append(';');
			}
			for (final String id : new String[] { "A000", "A001", "A002" }) {
				final GameObject ability = abilities.get(id).getClassic();
				for (final String field : new String[] { "Casterart", "Specialart", "Art" }) {
					read.append(ability.getFieldAsList(field)).append(ability.getField(field, 1));
				}
			}
			answers.add(read.toString());
		}
		assertEquals(answers.get(0), answers.get(1));
		assertTrue(answers.get(0).contains("300.0 310.0 0.0"), answers.get(0));
		assertTrue(answers.get(0).contains("[one.mdl, new.mdl]new.mdl[s.mdl]"), answers.get(0));
	}
}
