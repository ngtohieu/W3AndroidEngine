package com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.util.StringBundle;
import com.etheller.warsmash.util.War3ID;

/** The numbers of the object data in the texts of tooltips, over made-up objects. */
class TooltipTextTest {
	private static final int LEVELS = 4;
	private static final String[] FIELDS = { "DataA", "DataB", "DataF", "Dur", "HeroDur", "Cost", "Cool", "Rng",
			"Area" };
	/** A value as the data has it, how it is shown and how it is shown as a percentage. */
	private static final String[][] VALUES = { { "0", "0", "0" }, { "7", "7", "700" }, { "1.5", "1.5", "150" },
			{ "0.29", "0.29", "29" }, { "0.07", "0.07", "7" }, { "0.55", "0.55", "55" }, { "1.15", "1.15", "115" },
			{ "400.0", "400", "40000" }, { "-0.29", "-0.29", "-29" }, { "-15.0", "-15", "-1500" },
			{ "0.125", "0.125", "12" }, { "1.0E7", "10000000", "1000000000" }, { "5.0E-4", "0.0005", "0" } };

	private DataTable units;
	private DataTable items;
	private DataTable abilities;
	private DataTable buffs;
	private DataTable upgrades;

	@BeforeEach
	void data() {
		this.units = table();
		this.items = table();
		this.abilities = table();
		this.buffs = table();
		this.upgrades = table();
	}

	private static DataTable table() {
		return new DataTable(StringBundle.EMPTY);
	}

	private static void add(final DataTable table, final String id, final String... fields) {
		final StringBuilder text = new StringBuilder("[" + id
				+ "]\nCasterArt=a.mdl\nTargetArt=a.mdl\nLightningEffect=AAAA\n");
		for (final String field : fields) {
			text.append(field).append('\n');
		}
		try {
			table.readTXT(new ByteArrayInputStream(text.toString().getBytes(StandardCharsets.UTF_8)), true);
		}
		catch (final IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private AbilityDataUI ui() {
		final GameUI gameUI = TestObjects.allocate(GameUI.class);
		final DataTable skins = table();
		final Element skin = new Element("Default", skins);
		skin.setField("CommandButtonDisabledArtPath", "Disabled\\");
		TestObjects.set(gameUI, "skin", skin);
		TestObjects.set(gameUI, "skinData", skins);
		return new AbilityDataUI(new Warcraft3MapRuntimeObjectData(this.units, this.items, table(), table(),
				this.abilities, this.buffs, this.upgrades, table(), null), gameUI, null);
	}

	private static void assertTip(final String expected, final IconUI icon) {
		Assertions.assertTimeoutPreemptively(Duration.ofSeconds(10),
				() -> assertEquals(expected, icon.getUberTip()));
	}

	@Test
	void everyFieldAtEveryLevelInEveryKindOfText() {
		final StringBuilder[] tips = new StringBuilder[LEVELS];
		final StringBuilder[] shown = new StringBuilder[LEVELS];
		final String[] fields = new String[FIELDS.length * LEVELS];
		int value = 0;
		for (int level = 0; level < LEVELS; level++) {
			tips[level] = new StringBuilder("L").append(level + 1);
			shown[level] = new StringBuilder("L").append(level + 1);
			for (int i = 0; i < FIELDS.length; i++) {
				final String[] entry = VALUES[value % VALUES.length];
				final String field = FIELDS[i] + (level + 1);
				fields[value++] = field + "=" + entry[0];
				tips[level].append(" <A000,").append(field).append("> <a000,").append(field.toLowerCase())
						.append("> <A000:Abas,").append(field).append(",%>%");
				shown[level].append(' ').append(entry[1]).append(' ').append(entry[1]).append(' ').append(entry[2])
						.append('%');
			}
		}
		add(this.abilities, "A000", fields);
		final String quoted = "\"" + String.join("\",\"", tips) + "\"";
		add(this.abilities, "Askl", "levels=" + LEVELS, "Ubertip=" + quoted, "Unubertip=" + quoted,
				"Researchubertip=\"" + tips[LEVELS - 1] + "\"");
		add(this.items, "Iite", "Ubertip=\"" + tips[1] + "\"", "Description=\"" + tips[2] + "\"");
		add(this.buffs, "Bbuf", "Buffubertip=\"" + tips[0] + "\"");
		add(this.upgrades, "Rupg", "maxlevel=" + LEVELS, "Ubertip=" + quoted);
		add(this.units, "hfoo", "Ubertip=\"" + tips[3] + "\"");
		final AbilityDataUI ui = ui();
		final AbilityUI skill = ui.getUI(War3ID.fromString("Askl"));
		for (int level = 0; level < LEVELS; level++) {
			assertTip(shown[level].toString(), skill.getOnIconUI(level));
			assertTip(shown[level].toString(), skill.getOffIconUI(level));
			assertTip(shown[level].toString(), ui.getUpgradeUI(War3ID.fromString("Rupg"), level));
		}
		// Past the last level the last text stays.
		assertTip(shown[LEVELS - 1].toString(), skill.getOnIconUI(LEVELS + 3));
		assertTip(shown[LEVELS - 1].toString(), ui.getUpgradeUI(War3ID.fromString("Rupg"), LEVELS + 3));
		assertTip(shown[LEVELS - 1].toString(), skill.getLearnIconUI());
		assertTip(shown[1].toString(), ui.getItemUI(War3ID.fromString("Iite")).getIconUI());
		assertEquals(shown[2].toString(), ui.getItemUI(War3ID.fromString("Iite")).getDescription());
		assertTip(shown[0].toString(), ui.getBuffUI(War3ID.fromString("Bbuf")).getOnIconUI());
		assertTip(shown[3].toString(), ui.getUnitUI(War3ID.fromString("hfoo")));
	}

	@Test
	void anAbilityMakesOnlyTheLevelsThatAreAskedFor() {
		add(this.abilities, "Askl", "levels=4", "Tip=\"One\",\"Two\",\"Three\",\"Four\"");
		final AbilityDataUI ui = ui();
		final AbilityUI skill = ui.getUI(War3ID.fromString("Askl"));
		assertEquals("One", skill.getOnIconUI(0).getToolTip());
		this.abilities.get("Askl").setField("Tip", "Later", 2);
		assertEquals("Later", skill.getOnIconUI(2).getToolTip(), "read when it is first shown");
		assertEquals(4, skill.getLevelCount());
	}

	private String shown(final String text) {
		add(this.abilities, "Atxt", "levels=1", "Ubertip=\"" + text + "\"");
		final IconUI icon = ui().getUI(War3ID.fromString("Atxt")).getOnIconUI(0);
		return Assertions.assertTimeoutPreemptively(Duration.ofSeconds(10), icon::getUberTip);
	}

	@Test
	void comparisonSignsInTheTextLeaveTheReferencesAlone() {
		add(this.abilities, "A000", "Dur1=5");
		assertEquals("Life > 50: 5 seconds", shown("Life > 50: <A000,Dur1> seconds"));
		assertEquals("Life < 50: 5 seconds", shown("Life < 50: <A000,Dur1> seconds"));
		assertEquals("5 seconds, life > 50 or < 9", shown("<A000,Dur1> seconds, life > 50 or < 9"));
	}

	@Test
	void spacesInAReferenceAreNoPartOfIt() {
		add(this.abilities, "A000", "Dur1=0.5");
		assertEquals("0.5 0.5 50 50", shown("<A000, Dur1> < A000 , Dur1 > <A000,Dur1, %> < A000, Dur1 , % >"));
		add(this.abilities, "Aspc", "levels=2", "Ubertip=\"<Aspc, Level>\",\"<Aspc, level >\"");
		assertTip("2", ui().getUI(War3ID.fromString("Aspc")).getOnIconUI(1));
	}

	@Test
	void aLevelAboveTheLastTakesTheLast() {
		// what the table has after the ability's own levels is left from the ability it was made of
		add(this.abilities, "A000", "levels=2", "DataA1=0.1", "DataA2=0.2", "DataA3=0.9", "Buffid1=B");
		assertEquals("0.1 0.2 0.2 0.2 20", shown("<A000,DataA1> <A000,DataA2> <A000,DataA3> <A000,dataa12> <A000,DataA9,%>"));
		add(this.units, "hfoo", "dice1=2", "level=3", "dmgplus2=7");
		assertEquals("2 7", shown("<hfoo,dice1> <hfoo,dmgplus2>"));
	}

	@Test
	void aTextInAReferenceIsFilledInButNotWithItself() {
		add(this.abilities, "A000", "Dur1=5", "Ubertip=\"lasts <A000,Dur1>\"");
		add(this.abilities, "A001", "Ubertip=\"again <A001,Ubertip>\"");
		assertEquals("It lasts 5.", shown("It <A000,Ubertip>."));
		assertEquals("It again .", shown("It <A001,Ubertip>."));
	}

	@Test
	void theLevelOfASummonedUnitIsNotTheLevelOfTheSkill() {
		add(this.units, "hwat", "level=6");
		add(this.abilities, "Asum", "levels=2", "Ubertip=\"<Asum,Level>: a level <hwat,level> unit\","
				+ "\"<Asum,Level>: two level <hwat,level> units\"");
		final AbilityUI skill = ui().getUI(War3ID.fromString("Asum"));
		assertTip("1: a level 6 unit", skill.getOnIconUI(0));
		assertTip("2: two level 6 units", skill.getOnIconUI(1));
	}

	@Test
	void anUpgradeWithoutLevelsHasNoIcon() {
		add(this.upgrades, "Rnon", "maxlevel=0");
		assertNull(ui().getUpgradeUI(War3ID.fromString("Rnon"), 0));
	}

	@Test
	void theTitleOfASkillToLearnCanHoldAPerCentSign() {
		assertEquals("Learn Bash - [Level 2]", TooltipText.learnTip("Learn Bash - [Level %d]", 2));
		assertEquals("Learn 50% Chance (100%) - [Level 3]", TooltipText.learnTip("Learn 50% Chance (100%) - [Level %d]", 3));
		assertEquals("Learn 50% Chance", TooltipText.learnTip("Learn 50%% Chance", 1));
	}

	@Test
	void theLearnTitleOfALearnedSkillNamesTheLevelItHas() {
		assertEquals("Learn Remnant - [Level 3]", TooltipText.learnedTip("Learn Remnant - [Level %d]", 3));
		assertEquals("Learn Remnant - [Level 1]", TooltipText.learnedTip("Learn Remnant - [Level %d]", 0));
	}
}
