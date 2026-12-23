package com.etheller.warsmash.units;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;

/** The ability text files are read once for the abilities and the buffs, whose tables stay what they were. */
class AbilityTextsReadOnceTest {
	@TempDir
	File temp;

	private final Map<String, Integer> reads = new TreeMap<>();

	private void file(final String path, final String text) throws IOException {
		final File file = new File(this.temp, path);
		Files.createDirectories(file.getParentFile().toPath());
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
	}

	private static String slk(final String... ids) {
		final StringBuilder slk = new StringBuilder("ID;PWXL;N;E\r\nB;X2;Y" + (ids.length + 1)
				+ ";D0\r\nC;Y1;X1;K\"alias\"\r\nC;X2;K\"code\"\r\n");
		for (int i = 0; i < ids.length; i++) {
			slk.append("C;Y" + (i + 2) + ";X1;K\"" + ids[i] + "\"\r\nC;X2;K\"" + ids[i] + "\"\r\n");
		}
		return slk + "E\r\n";
	}

	/** Lists on two lines, blank fields, rows that differ only in case, and fields for a graphics package. */
	private StandardObjectData data() throws IOException {
		file("UI/WorldEditGameStrings.txt", "[WorldEditStrings]\r\n");
		file("Units/AbilityData.slk", slk("AHhb", "AChv", "AChV", "Aone"));
		file("Units/AbilityBuffData.slk", slk("BHab", "Bbla", "AChv"));
		final StringBuilder many = new StringBuilder("[Aone]\r\n");
		for (int i = 1; i <= 40; i++) {
			many.append("Tip" + i + "=Level " + i + ",a,b\r\n");
		}
		file("Units/HumanAbilityFunc.txt", "[AHhb]\r\nArt=a.blp\r\nRequires=hkee\r\nRequires=hcas\r\nTargetart=\r\n"
				+ "[AChv]\r\nArt=small.blp\r\n[AChV]\r\nArt=big.blp\r\nUntip=u\r\n[BHab]\r\nTargetart=t.mdl\r\n" + many);
		file("Units/HumanAbilityStrings.txt", "[ahhb]\r\nName=\"Holy, Bolt\"\r\n[BHab]\r\nBufftip=Tip\r\n[Bbla]\r\nBuffart=\r\n");
		file("Units/OrcAbilityStrings.txt", "[Aone]\r\nTip7=other\r\nTip8=\r\n");
		file("Units/AbilitySkin.txt", "[AHhb]\r\nArt:sd=classic.blp\r\nArt:hd=new.blp\r\n[BHab]\r\nTargetart:sd=c.mdl\r\n");
		file("Units/AbilityBuffSkin.txt", "[BHab]\r\nBuffart=skin.blp\r\n");
		return new StandardObjectData(new FolderDataSource(this.temp.toPath()) {
			@Override
			public InputStream getResourceAsStream(final String filepath) throws IOException {
				AbilityTextsReadOnceTest.this.reads.merge(filepath, 1, Integer::sum);
				return super.getResourceAsStream(filepath);
			}
		}, GraphicsSet.REFORGED);
	}

	/** Every row and field in the order they are gone through, which the steps after this one go by. */
	private static List<String> dump(final WarcraftData data) {
		final List<String> lines = new ArrayList<>();
		for (final String name : new String[] { "Profile", "AbilityData" }) {
			final DataTable table = data.getTable(name);
			for (final Element row : table.dataTable.values()) {
				dump(lines, name, table, row);
			}
			for (final String id : table.keySet()) {
				dump(lines, name + " by id", table, table.get(id));
			}
		}
		return lines;
	}

	private static void dump(final List<String> lines, final String name, final DataTable table, final Element row) {
		assertSame(table, row.parentTable);
		lines.add(name + " [" + row.getId() + "] " + row.getClass().getSimpleName() + " blank " + row.isBlankField("Targetart")
				+ row.isBlankField("Buffart") + row.isBlankField("Tip8"));
		for (final StringKey field : row.fields.keyList()) {
			lines.add(field.getString() + "=" + new ArrayList<>(row.getFieldAsList(field.getString())));
		}
	}

	private static List<String> each(final Supplier<WarcraftData> data) {
		return dump(data.get());
	}

	@Test
	void eachTextFileIsReadOnce() throws IOException {
		final StandardObjectData data = data();
		data.getStandardAbilities();
		data.getStandardAbilityBuffs();
		final Map<String, Integer> texts = new TreeMap<>(this.reads);
		texts.keySet().removeIf(path -> !path.contains("Ability") || !path.endsWith(".txt"));
		assertEquals(18, texts.size(), texts::toString);
		texts.values().removeIf(count -> count == 1);
		assertEquals("{}", texts.toString());
	}

	@Test
	void theTablesAreThoseOfReadingTheFilesForEach() throws IOException {
		final List<String> abilities = each(data()::getStandardAbilities);
		final List<String> buffs = each(data()::getStandardAbilityBuffs);
		assertFalse(abilities.equals(buffs));
		final StandardObjectData both = data();
		assertEquals(abilities, each(both::getStandardAbilities));
		assertEquals(buffs, each(both::getStandardAbilityBuffs));
		final StandardObjectData buffsFirst = data();
		assertEquals(buffs, each(buffsFirst::getStandardAbilityBuffs));
		assertEquals(abilities, each(buffsFirst::getStandardAbilities));
		assertEquals(abilities, each(buffsFirst::getStandardAbilities));
	}

	@Test
	void aChangeOfOneTableIsNotSeenInTheOther() throws IOException {
		final List<String> buffs = each(data()::getStandardAbilityBuffs);
		final StandardObjectData both = data();
		final DataTable abilities = both.getStandardAbilities().getTable("Profile");
		for (final String id : abilities.keySet()) {
			for (int i = 0; i < 50; i++) {
				abilities.get(id).setField("Name" + i, "changed");
			}
			abilities.get(id).setField("Targetart", "changed", 3);
			abilities.get(id).setField("Bufftip", new ArrayList<>());
		}
		assertEquals(buffs, each(both::getStandardAbilityBuffs));
	}
}
