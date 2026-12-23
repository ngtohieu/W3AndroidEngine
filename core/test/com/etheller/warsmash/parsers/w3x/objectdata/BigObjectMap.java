package com.etheller.warsmash.parsers.w3x.objectdata;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/**
 * The files of a made-up map with many changed objects of every kind over made-up base tables, the same for the same
 * numbers.
 */
public final class BigObjectMap {
	public int baseObjects = 60;
	public int units = 25;
	public int items = 15;
	public int abilities = 35;
	public int upgrades = 4;
	public int buffs = 9;
	public int destructables = 7;
	public int doodads = 6;
	/** Every so many abilities one has the many levels. */
	public int manyLevelsEvery = 12;
	public int manyLevels = 60;
	public int tooltipLength = 400;

	private static final String LETTERS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
	private static final String[] LEVEL_COLUMNS = { "targs", "Cast", "Dur", "HeroDur", "Cool", "Cost", "Area", "Rng",
			"DataA", "DataB", "DataC", "DataD", "DataE", "DataF", "UnitID", "BuffID", "EfctID" };

	private static String id(final char first, final int number) {
		return "" + first + LETTERS.charAt((number / 1296) % 36) + LETTERS.charAt((number / 36) % 36)
				+ LETTERS.charAt(number % 36);
	}

	private String baseId(final char first, final int number) {
		return id(first, number % this.baseObjects);
	}

	public void write(final Path folder) throws IOException {
		text(folder, "UI/WorldEditGameStrings.txt", "[WorldEditStrings]\r\nWESTRING_NAMED=Named\r\n");
		writeUnits(folder);
		writeItems(folder);
		writeAbilities(folder);
		writeBuffs(folder);
		writeUpgrades(folder);
		writeWidgets(folder, "Units/DestructableData.slk", "Units/DestructableMetaData.slk", "DestructableData", 'B',
				'b', this.destructables, "war3map.w3b", false);
		writeWidgets(folder, "Doodads/Doodads.slk", "Doodads/DoodadMetaData.slk", "DoodadData", 'D', 'd', this.doodads,
				"war3map.w3d", true);
		final StringBuilder strings = new StringBuilder();
		for (int i = 0; i < 200; i++) {
			strings.append("STRING ").append(i).append("\r\n{\r\nText ").append(i).append(" of the map\r\n}\r\n\r\n");
		}
		text(folder, "war3map.wts", strings.toString());
	}

	private static void text(final Path folder, final String name, final String text) throws IOException {
		final Path file = folder.resolve(name);
		Files.createDirectories(file.getParent());
		Files.write(file, text.getBytes(StandardCharsets.UTF_8));
	}

	private static void slk(final Path folder, final String name, final List<String> columns, final int rows,
			final IntFunction<String[]> row) throws IOException {
		final StringBuilder out = new StringBuilder("ID;PWXL;N;E\r\n");
		out.append("B;X").append(columns.size()).append(";Y").append(rows + 1).append(";D0\r\n");
		for (int x = 0; x < columns.size(); x++) {
			out.append("C;").append(x == 0 ? "Y1;" : "").append('X').append(x + 1).append(";K\"").append(columns.get(x))
					.append("\"\r\n");
		}
		for (int y = 0; y < rows; y++) {
			final String[] cells = row.apply(y);
			for (int x = 0; x < cells.length; x++) {
				if (cells[x] != null) {
					out.append("C;").append(x == 0 ? "Y" + (y + 2) + ";" : "").append('X').append(x + 1).append(";K\"")
							.append(cells[x]).append("\"\r\n");
				}
			}
		}
		out.append("E\r\n");
		text(folder, name, out.toString());
	}

	/** A meta table: ID, field, slk, index, repeat, data, appendIndex for each of the rows. */
	private static void meta(final Path folder, final String name, final String... rows) throws IOException {
		final List<String> columns = new ArrayList<>();
		for (final String column : "ID,field,slk,index,repeat,data,appendIndex".split(",")) {
			columns.add(column);
		}
		slk(folder, name, columns, rows.length, y -> {
			final String[] cells = rows[y].split(",", -1);
			for (int i = 0; i < cells.length; i++) {
				cells[i] = cells[i].isEmpty() ? null : cells[i];
			}
			return cells;
		});
	}

	private static List<String> columns(final String... names) {
		final List<String> columns = new ArrayList<>();
		for (final String name : names) {
			columns.add(name);
		}
		return columns;
	}

	private void baseTable(final Path folder, final String name, final char first, final int fillers,
			final String... fields) throws IOException {
		final List<String> columns = columns("ID");
		for (int i = 0; i < fillers; i++) {
			columns.add("filler" + i);
		}
		for (int i = 0; i < fields.length; i += 2) {
			columns.add(fields[i]);
		}
		slk(folder, name, columns, this.baseObjects, y -> {
			final String[] cells = new String[columns.size()];
			cells[0] = id(first, y);
			for (int i = 0; i < fillers; i++) {
				cells[i + 1] = i % 5 == 0 ? "_" : Integer.toString((y * (i % 7)) % 11);
			}
			for (int i = 0; i < fields.length; i += 2) {
				cells[1 + fillers + (i / 2)] = fields[i + 1].replace("#", Integer.toString(y));
			}
			return cells;
		});
	}

	private String profile(final char first, final String fields) {
		final StringBuilder out = new StringBuilder();
		for (int y = 0; y < this.baseObjects; y++) {
			out.append('[').append(id(first, y)).append("]\r\n").append(fields.replace("#", Integer.toString(y)));
		}
		return out.toString();
	}

	private String tooltip(final int object, final int level) {
		final StringBuilder out = new StringBuilder();
		out.append("Object ").append(object).append(" at level ").append(level).append(':');
		while (out.length() < this.tooltipLength) {
			out.append(" deals ").append((object * 7) + (level * 25)).append(" damage, and |cffffcc00slows|r");
		}
		return out.toString();
	}

	private void writeUnits(final Path folder) throws IOException {
		baseTable(folder, "Units/UnitData.slk", 'h', 15, "race", "human", "prio", "4", "type", "Mechanical", "movetp",
				"foot", "moveHeight", "0", "turnRate", "0.5", "targType", "ground", "deathType", "3");
		baseTable(folder, "Units/UnitBalance.slk", 'h', 15, "HP", "42#", "realHP", "42#", "def", "2", "spd", "270",
				"goldcost", "135", "lumbercost", "#", "bldtm", "20", "fused", "2", "sight", "1400", "collision", "31",
				"level", "2");
		baseTable(folder, "Units/UnitUI.slk", 'h', 15, "name", "unit#", "file", "units\\unit#", "modelScale", "1",
				"blend", "0.15", "scale", "1.1", "red", "255");
		baseTable(folder, "Units/UnitWeapons.slk", 'h', 25, "weapsOn", "1", "dmgplus1", "11", "dice1", "1", "sides1",
				"2", "cool1", "1.35", "rangeN1", "90", "targs1", "ground,structure,debris", "atkType1", "normal",
				"weapTp1", "normal");
		baseTable(folder, "Units/UnitAbilities.slk", 'h', 0, "abilList", "A000,A001", "heroAbilList", "", "auto", "_");
		text(folder, "Units/HumanUnitFunc.txt",
				profile('h', "Art=Icons\\unit#.blp\r\nButtonpos=0,#\r\nTrains=h000,h001\r\nRequires=\r\n"));
		text(folder, "Units/HumanUnitStrings.txt", profile('h',
				"Name=Unit #\r\nTip=Train |cffffcc00U|rnit #\r\nUbertip=\"A unit, number #.\"\r\nHotkey=U\r\n"));
		text(folder, "Units/UnitSkin.txt", profile('h', "file=units\\skin#\r\nmodelScale=1.05\r\n"));
		meta(folder, "Units/UnitMetaData.slk", "uhpm,HP,UnitBalance,-1,0,,", "udef,def,UnitBalance,-1,0,,",
				"ugol,goldcost,UnitBalance,-1,0,,", "ulum,lumbercost,UnitBalance,-1,0,,",
				"ubld,bldtm,UnitBalance,-1,0,,", "umvs,spd,UnitBalance,-1,0,,", "usid,sight,UnitBalance,-1,0,,",
				"umdl,file,UnitUI,-1,0,,", "usca,modelScale,UnitUI,-1,0,,", "uclr,red,UnitUI,-1,0,,",
				"ua1b,dmgplus1,UnitWeapons,-1,0,,", "ua1c,cool1,UnitWeapons,-1,0,,", "ua1r,rangeN1,UnitWeapons,-1,0,,",
				"ua1g,targs1,UnitWeapons,-1,0,,", "ua1t,atkType1,UnitWeapons,-1,0,,",
				"uabi,abilList,UnitAbilities,-1,0,,", "unam,Name,Profile,0,0,,", "utip,Tip,Profile,0,0,,",
				"utub,Ubertip,Profile,0,0,,", "uhot,Hotkey,Profile,0,0,,", "uico,Art,Profile,0,0,,",
				"ubpx,Buttonpos,Profile,0,0,,", "ubpy,Buttonpos,Profile,1,0,,", "utra,Trains,Profile,-1,0,,",
				"utyp,type,UnitData,-1,0,,", "iabi,abilList,ItemData,-1,0,,", "igol,goldcost,ItemData,-1,0,,",
				"iuse,uses,ItemData,-1,0,,", "ilev,Level,ItemData,-1,0,,", "icla,class,ItemData,-1,0,,",
				"ihtp,HP,ItemData,-1,0,,", "iper,perishable,ItemData,-1,0,,", "ides,Description,Profile,0,0,,",
				"iico,Art,Profile,0,0,,");
		final Table table = new Table(false);
		for (int i = 0; i < this.units; i++) {
			table.object(baseId('h', i), i < (this.units / 10) ? null : id('u', i));
			table.integer("uhpm", 0, 0, 400 + i);
			table.integer("udef", 0, 0, i % 9);
			table.integer("ugol", 0, 0, 5 * (i % 60));
			table.integer("ulum", 0, 0, 0);
			table.integer("ubld", 0, 0, 1 + (i % 4));
			table.integer("umvs", 0, 0, 270 + (i % 30));
			table.integer("usid", 0, 0, 1800);
			table.string("umdl", 0, 0, "war3mapImported\\model" + (i % 300) + ".mdl");
			table.real("usca", 0, 0, 0.5f + (i % 20) / 10f);
			table.integer("uclr", 0, 0, i % 256);
			table.integer("ua1b", 0, 0, i * 3);
			table.real("ua1c", 0, 0, 1 + (i % 10) / 10f);
			table.integer("ua1r", 0, 0, 100 + (i % 8) * 100);
			table.string("ua1g", 0, 0, "ground,air,enemies,neutral");
			table.string("ua1t", 0, 0, i % 2 == 0 ? "hero" : "magic");
			table.string("uabi", 0, 0, id('A', i % this.baseObjects) + "," + id('b', i % Math.max(1, this.abilities)));
			table.string("unam", 0, 0, i % 50 == 0 ? "TRIGSTR_0" + (i % 200) : "Hero of the map " + i);
			table.string("utip", 0, 0, "Summon hero " + i + " (|cffffcc00Q|r)");
			table.string("utub", 0, 0, tooltip(i, 0));
			table.string("uhot", 0, 0, "Q");
			table.string("uico", 0, 0, "ReplaceableTextures\\CommandButtons\\BTN" + (i % 400) + ".blp");
			table.integer("ubpx", 0, 0, i % 4);
			table.integer("ubpy", 0, 0, i % 3);
			table.string("utra", 0, 0, i % 3 == 0 ? "" : id('u', i / 2) + "," + id('u', i / 3));
			table.string("utyp", 0, 0, "Ancient");
		}
		table.write(folder.resolve("war3map.w3u"));
	}

	private void writeItems(final Path folder) throws IOException {
		baseTable(folder, "Units/ItemData.slk", 'r', 8, "abilList", "A002", "goldcost", "#", "uses", "0", "Level",
				"3", "class", "Permanent", "HP", "75", "perishable", "0", "pickRandom", "1", "stockMax", "1");
		text(folder, "Units/ItemFunc.txt", profile('r', "Art=Icons\\item#.blp\r\nButtonpos=1,1\r\n"));
		text(folder, "Units/ItemStrings.txt",
				profile('r', "Name=Item #\r\nTip=Item\r\nDescription=An item\r\nUbertip=\"Gives # life.\"\r\n"));
		final Table table = new Table(false);
		for (int i = 0; i < this.items; i++) {
			table.object(baseId('r', i), i < (this.items / 10) ? null : id('I', i));
			table.string("iabi", 0, 0, id('b', i % Math.max(1, this.abilities)));
			table.integer("igol", 0, 0, 100 * (i % 40));
			table.integer("iuse", 0, 0, i % 3);
			table.integer("ilev", 0, 0, i % 8);
			table.string("icla", 0, 0, "Artifact");
			table.integer("ihtp", 0, 0, 75);
			table.string("unam", 0, 0, "Sword number " + i);
			table.string("utip", 0, 0, "Purchase sword number " + i);
			table.string("utub", 0, 0, tooltip(i, 1));
			table.string("ides", 0, 0, "Sword number " + i);
			table.string("iico", 0, 0, "ReplaceableTextures\\CommandButtons\\BTN" + (i % 400) + ".blp");
			table.integer("ubpx", 0, 0, i % 4);
		}
		table.write(folder.resolve("war3map.w3t"));
	}

	private void writeAbilities(final Path folder) throws IOException {
		final List<String> columns = columns("alias", "code", "hero", "item", "race", "levels", "reqLevel");
		for (int level = 1; level <= 4; level++) {
			for (final String column : LEVEL_COLUMNS) {
				columns.add(column + level);
			}
		}
		slk(folder, "Units/AbilityData.slk", columns, this.baseObjects, y -> {
			final String[] cells = new String[columns.size()];
			cells[0] = id('A', y);
			cells[1] = id('A', y - (y % 3));
			cells[2] = Integer.toString(y % 2);
			cells[3] = "0";
			cells[4] = "human";
			cells[5] = Integer.toString(1 + (y % 4));
			cells[6] = "1";
			for (int i = 7; i < cells.length; i++) {
				final int column = (i - 7) % LEVEL_COLUMNS.length;
				final int level = 1 + ((i - 7) / LEVEL_COLUMNS.length);
				if (level > (1 + (y % 4))) {
					cells[i] = (y % 2) == 0 ? "_" : null;
				}
				else {
					cells[i] = column == 0 ? "ground,enemy" : column == 15 ? id('B', y) : column > 13 ? "_"
							: Integer.toString((y + column) * level);
				}
			}
			return cells;
		});
		text(folder, "Units/HumanAbilityFunc.txt", profile('A',
				"Art=Icons\\ability#.blp\r\nButtonpos=2,0\r\nCasterart=cast#.mdl\r\nMissilespeed=900\r\nOrder=order#\r\n")
				+ profile('B', "Buffart=Icons\\buff#.blp\r\nTargetart=buff#.mdl\r\nTargetattach=origin\r\n"));
		text(folder, "Units/HumanAbilityStrings.txt", profile('A',
				"Name=Ability #\r\nTip=\"Ability # - [Level 1]\",\"Ability # - [Level 2]\",\"Ability # - [Level 3]\"\r\n"
						+ "Ubertip=\"Hits for #.\",\"Hits for more, #.\",\"Hits, and hits.\"\r\nHotkey=A\r\n")
				+ profile('B', "Bufftip=Buff #\r\nBuffubertip=\"This unit is hit by #.\"\r\n"));
		final List<String> rows = new ArrayList<>();
		final String[] names = { "atar", "acas", "adur", "ahdu", "acdn", "amcs", "aare", "aran" };
		for (int i = 0; i < names.length; i++) {
			rows.add(names[i] + "," + LEVEL_COLUMNS[i] + ",AbilityData,-1,4,0,");
		}
		for (int i = 0; i < 6; i++) {
			rows.add("dat" + (i + 1) + ",Data,AbilityData,-1,4," + (i + 1) + ",");
			rows.add("dbt" + (i + 1) + ",Data,AbilityData,-1,4," + (i + 1) + ",");
		}
		rows.add("abuf,BuffID,AbilityData,-1,4,0,");
		rows.add("alev,levels,AbilityData,-1,0,0,");
		rows.add("aher,hero,AbilityData,-1,0,0,");
		rows.add("anam,Name,Profile,0,0,0,");
		rows.add("atp1,Tip,Profile,0,4,0,");
		rows.add("aub1,Ubertip,Profile,0,4,0,");
		rows.add("ahky,Hotkey,Profile,0,0,0,");
		rows.add("aart,Art,Profile,0,0,0,");
		rows.add("abpx,Buttonpos,Profile,0,0,0,");
		rows.add("abpy,Buttonpos,Profile,1,0,0,");
		rows.add("acat,Casterart,Profile,-1,0,0,");
		rows.add("amsp,Missilespeed,Profile,0,0,0,");
		meta(folder, "Units/AbilityMetaData.slk", rows.toArray(new String[0]));
		final Table table = new Table(true);
		for (int i = 0; i < this.abilities; i++) {
			final int levels = (i % this.manyLevelsEvery) == 0 ? this.manyLevels : 1 + (i % 5);
			table.object(baseId('A', i), i < (this.abilities / 10) ? null : id('b', i));
			table.integer("alev", 0, 0, levels);
			table.integer("aher", 0, 0, i % 2);
			table.string("anam", 0, 0, "Spell " + i);
			table.string("ahky", 0, 0, "W");
			table.string("aart", 0, 0, "ReplaceableTextures\\CommandButtons\\BTN" + (i % 400) + ".blp");
			table.integer("abpx", 0, 0, i % 4);
			table.integer("abpy", 0, 0, i % 3);
			table.string("acat", 0, 0, i % 4 == 0 ? "" : "one.mdl,two.mdl");
			table.integer("amsp", 0, 0, 900 + (i % 5) * 100);
			for (int level = 1; level <= levels; level++) {
				if ((i % 7) != 3 || level < 3) {
					table.string("atp1", level, 0, "Spell " + i + " - [|cffffcc00Level " + level + "|r]");
					table.string("aub1", level, 0, tooltip(i, level));
				}
				table.integer("amcs", level, 0, 75 + (level * 5));
				table.real("acdn", level, 0, Math.max(1, 20 - (level / 4f)));
				if ((level % 3) != 2) {
					table.real("adur", level, 0, level / 2f);
					table.real("aare", level, 0, 200 + (level * 25));
				}
				table.real("dat1", level, 1, level * 40f);
				table.real("dat2", level, 2, 0.01f * level);
				table.integer("dbt4", level, 4, level % 4);
				table.string("atar", level, 0, "air,ground,enemies");
				table.string("abuf", level, 0, id('B', i % this.baseObjects));
			}
		}
		table.write(folder.resolve("war3map.w3a"));
	}

	private void writeBuffs(final Path folder) throws IOException {
		baseTable(folder, "Units/AbilityBuffData.slk", 'B', 2, "code", "B000", "isEffect", "0", "race", "human",
				"EditorSuffix", "WESTRING_NAMED");
		meta(folder, "Units/AbilityBuffMetaData.slk", "fnam,EditorName,Profile,0,0,,",
				"ftip,Bufftip,Profile,0,0,,", "fube,Buffubertip,Profile,0,0,,", "fart,Buffart,Profile,0,0,,",
				"ftat,Targetart,Profile,-1,0,,", "fta0,Targetattach,Profile,0,0,,", "feff,isEffect,AbilityBuffData,-1,0,,");
		final Table table = new Table(false);
		for (int i = 0; i < this.buffs; i++) {
			table.object(baseId('B', i), i < (this.buffs / 10) ? null : id('C', i));
			table.string("fnam", 0, 0, "Buff " + i);
			table.string("ftip", 0, 0, "Slowed " + i);
			table.string("fube", 0, 0, "This unit is slowed by spell " + i + ".");
			table.string("fart", 0, 0, "ReplaceableTextures\\CommandButtons\\BTN" + (i % 400) + ".blp");
			table.string("ftat", 0, 0, i % 3 == 0 ? "" : "war3mapImported\\slow.mdl");
			table.string("fta0", 0, 0, "overhead");
		}
		table.write(folder.resolve("war3map.w3h"));
	}

	private void writeUpgrades(final Path folder) throws IOException {
		baseTable(folder, "Units/UpgradeData.slk", 'R', 4, "class", "melee", "race", "human", "maxlevel", "3",
				"goldbase", "100", "goldmod", "50", "timebase", "60", "effect1", "ratx", "base1", "1", "mod1", "1");
		text(folder, "Units/HumanUpgradeFunc.txt",
				profile('R', "Art=one#.blp,two#.blp,three#.blp\r\nButtonpos=0,0\r\nRequires1=h000\r\n"));
		text(folder, "Units/HumanUpgradeStrings.txt",
				profile('R', "Name=Upgrade #,Better #,Best #\r\nTip=One,Two,Three\r\nUbertip=\"One, #\",\"Two\"\r\n"));
		meta(folder, "Units/UpgradeMetaData.slk", "gnam,Name,Profile,0,4,,0", "gtp1,Tip,Profile,0,4,,0",
				"gub1,Ubertip,Profile,0,4,,0", "gar1,Art,Profile,0,4,,0", "greq,Requires,Profile,-1,4,,1",
				"gbpx,Buttonpos,Profile,0,0,,", "glvl,maxlevel,UpgradeData,-1,0,,", "gglb,goldbase,UpgradeData,-1,0,,",
				"gba1,base1,UpgradeData,-1,0,,");
		meta(folder, "Units/UpgradeEffectMetaData.slk", "ratx,Attack,,,,,");
		final Table table = new Table(true);
		for (int i = 0; i < this.upgrades; i++) {
			table.object(baseId('R', i), i < (this.upgrades / 10) ? null : id('S', i));
			final int levels = 1 + (i % 10);
			table.integer("glvl", 0, 0, levels);
			table.integer("gglb", 0, 0, 10 * i);
			table.integer("gba1", 0, 1, i);
			for (int level = 1; level <= levels; level++) {
				table.string("gnam", level, 0, "Upgrade " + i + " level " + level);
				table.string("gub1", level, 0, tooltip(i, level));
				table.string("greq", level, 0, level % 2 == 0 ? "" : id('u', level));
			}
		}
		table.write(folder.resolve("war3map.w3q"));
	}

	private void writeWidgets(final Path folder, final String slk, final String metaFile, final String table,
			final char base, final char prefix, final int count, final String file, final boolean levels)
			throws IOException {
		baseTable(folder, slk, base == 'B' ? 'L' : 'Y', 12, "Name", "Widget #", "file", "widget#.mdl", "HP", "50",
				"minScale", "0.8", "maxScale", "1.2", "vertR01", "255", "vertR02", "200", "numVar", "2", "pathTex",
				"_");
		meta(folder, metaFile, prefix + "nam,Name," + table + ",-1,0,,", prefix + "fil,file," + table + ",-1,0,,",
				prefix + "hps,HP," + table + ",-1,0,,", prefix + "mis,minScale," + table + ",-1,0,,",
				prefix + "var,numVar," + table + ",-1,0,,", prefix + "vr1,vertR," + table + ",-1,10,,");
		final Table changes = new Table(levels);
		for (int i = 0; i < count; i++) {
			changes.object(baseId(base == 'B' ? 'L' : 'Y', i), i < (count / 10) ? null : id(base, i));
			changes.string(prefix + "nam", 0, 0, "Tree " + i);
			changes.string(prefix + "fil", 0, 0, "war3mapImported\\tree" + (i % 100) + ".mdl");
			changes.integer(prefix + "hps", 0, 0, 10 * i);
			changes.real(prefix + "mis", 0, 0, 0.5f);
			changes.integer(prefix + "var", 0, 0, 1 + (i % 10));
			if (levels) {
				for (int level = 1; level <= (1 + (i % 10)); level++) {
					changes.integer(prefix + "vr1", level, 0, (i * level) % 256);
				}
			}
		}
		changes.write(folder.resolve(file));
	}

	/** An object data file of version 2. */
	static final class Table {
		private final boolean levels;
		private final ByteArrayOutputStream original = new ByteArrayOutputStream();
		private final ByteArrayOutputStream custom = new ByteArrayOutputStream();
		private ByteArrayOutputStream target;
		private final ByteArrayOutputStream changes = new ByteArrayOutputStream();
		private int originals;
		private int customs;
		private int count;

		Table(final boolean levels) {
			this.levels = levels;
		}

		private static void number(final ByteArrayOutputStream out, final int value) {
			for (int shift = 0; shift < 32; shift += 8) {
				out.write(value >>> shift);
			}
		}

		private static void bytes(final ByteArrayOutputStream out, final byte[] bytes) {
			out.write(bytes, 0, bytes.length);
		}

		private void endObject() {
			if (this.target != null) {
				number(this.target, this.count);
				bytes(this.target, this.changes.toByteArray());
			}
			this.changes.reset();
			this.count = 0;
		}

		void object(final String baseId, final String newId) {
			endObject();
			this.target = newId == null ? this.original : this.custom;
			bytes(this.target, baseId.getBytes(StandardCharsets.US_ASCII));
			if (newId == null) {
				this.originals++;
				number(this.target, 0);
			}
			else {
				this.customs++;
				bytes(this.target, newId.getBytes(StandardCharsets.US_ASCII));
			}
		}

		private void change(final String field, final int type, final int level, final int pointer) {
			this.count++;
			bytes(this.changes, field.getBytes(StandardCharsets.US_ASCII));
			number(this.changes, type);
			if (this.levels) {
				number(this.changes, level);
				number(this.changes, pointer);
			}
		}

		void integer(final String field, final int level, final int pointer, final int value) {
			change(field, 0, level, pointer);
			number(this.changes, value);
			number(this.changes, 0);
		}

		void real(final String field, final int level, final int pointer, final float value) {
			change(field, 2, level, pointer);
			number(this.changes, Float.floatToIntBits(value));
			number(this.changes, 0);
		}

		void string(final String field, final int level, final int pointer, final String value) {
			change(field, 3, level, pointer);
			bytes(this.changes, value.getBytes(StandardCharsets.UTF_8));
			this.changes.write(0);
			number(this.changes, 0);
		}

		void write(final Path file) throws IOException {
			endObject();
			final ByteArrayOutputStream out = new ByteArrayOutputStream();
			number(out, 2);
			number(out, this.originals);
			bytes(out, this.original.toByteArray());
			number(out, this.customs);
			bytes(out, this.custom.toByteArray());
			Files.write(file, out.toByteArray());
		}
	}
}
