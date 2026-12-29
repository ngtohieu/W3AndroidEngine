package com.etheller.warsmash.parsers.jass;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.config.War3MapConfig;
import com.etheller.warsmash.util.WarsmashConstants;

/** Maps of a newer editor use constants and functions of blizzard.j that game data of an older version does not have. */
class NewerScriptsOnOldDataTest {
	private static final String[] FILES = { "Scripts\\common.j", "Scripts\\Blizzard.j", "Scripts\\war3map.j" };
	private static final String OLD_COMMON = String.join("\n", //
			"type agent extends handle", "type widget extends agent", "type unit extends widget",
			"type player extends agent", "type trigger extends agent", "type event extends agent",
			"type playerevent extends handle", "type ability extends agent",
			"native TriggerRegisterPlayerEvent takes trigger t, player p, playerevent e returns event",
			"native ConvertPlayerEvent takes integer i returns playerevent",
			"native UnitId2String takes integer id returns string", "native SetPlayers takes integer n returns nothing",
			"");
	private static final String OLD_BLIZZARD = "globals\n    trigger bj_kept = null\nendglobals\n"
			+ "function KeptBJ takes nothing returns trigger\n    return bj_kept\nendfunction\n";
	private static final String MAP = String.join("\n", //
			"globals", "    framepointtype corner = FRAMEPOINT_TOPLEFT", "endglobals", //
			"function Later takes trigger t, player p, ability a returns nothing", //
			"    call TriggerRegisterPlayerMouseEventBJ(t, p, bj_MOUSEEVENTTYPE_DOWN)", //
			"    call BlzTriggerRegisterPlayerKeyEvent(t, p, OSKEY_Q, 0, true)", //
			"    call BlzSetAbilityRealLevelField(a, ABILITY_RLF_COOLDOWN, 0, 3.0)", //
			"    call BlzSetAbilityRealLevelField(a, ABILITY_RLF_AOE_DAMAGE_HTC1, 0, 300.0)", //
			"    call BlzSetUnitMaxHP(null, BlzGetUnitIntegerField(null, UNIT_IF_LEVEL))", //
			"    call CreateLearnCommandButtonEffectBJ('AHtc')", //
			"endfunction", //
			"function config takes nothing returns nothing", "    call SetPlayers(1)", "endfunction", "");

	@TempDir
	Path folder;

	private void write(final String name, final String text) throws IOException {
		Files.createDirectories(this.folder.resolve("Scripts"));
		Files.write(this.folder.resolve(name), text.getBytes(StandardCharsets.UTF_8));
	}

	private Jass2.ConfigEnvironment lobby() {
		return Jass2.loadConfig(new FolderDataSource(this.folder), null, null, null,
				new War3MapConfig(WarsmashConstants.MAX_PLAYERS), FILES);
	}

	@Test
	void aMapOfTodayCompilesOnOldGameData() throws Exception {
		write("Scripts/common.j", OLD_COMMON);
		write("Scripts/Blizzard.j", OLD_BLIZZARD);
		write("war3map.j", MAP);
		assertNull(lobby().getScriptError());
	}

	@Test
	void aLuaMapOfTodayFindsTheNamesOnOldGameData() throws Exception {
		write("Scripts/common.j", OLD_COMMON);
		write("Scripts/Blizzard.j", OLD_BLIZZARD);
		write("war3map.lua", String.join("\n", //
				"assert(bj_MOUSEEVENTTYPE_MOVE == 2)", //
				"assert(type(TriggerRegisterPlayerMouseEventBJ) == 'function')", //
				"assert(type(CreateLearnCommandButtonEffectBJ) == 'function')", //
				"function config() end", "function main() end", ""));
		assertNull(lobby().getScriptError());
	}

	/** Maps of older editors bring functions of the same names with them. */
	@Test
	void whatTheMapDeclaresItselfIsTheMaps() throws Exception {
		write("Scripts/common.j", OLD_COMMON);
		write("Scripts/Blizzard.j", OLD_BLIZZARD);
		write("war3map.j", String.join("\n", //
				"globals", "    constant integer OSKEY_Q = 81", "    integer kept = OSKEY_Q", "endglobals", //
				"function CreateMinimapIconBJ takes integer a returns integer", "    return a + OSKEY_Q", "endfunction", //
				"function config takes nothing returns nothing", "    set kept = CreateMinimapIconBJ(1)", "endfunction", ""));
		assertNull(lobby().getScriptError());
	}

	@Test
	void whatTheFilesDeclareIsNotDeclaredAgain() {
		final String common = CommonSupplement.missingFrom(OLD_COMMON, MAP);
		assertTrue(common.contains("constant framepointtype FRAMEPOINT_TOPLEFT = ConvertFramePointType(0)\n"));
		assertTrue(common.contains(
				"constant abilityreallevelfield ABILITY_RLF_AOE_DAMAGE_HTC1 = ConvertAbilityRealLevelField('Htc1')\n"));
		assertEquals("", CommonSupplement.missingFrom(OLD_COMMON + common, MAP));
		final String blizzard = BlizzardSupplement.missingFrom(OLD_COMMON, OLD_BLIZZARD);
		assertTrue(blizzard.contains("function TriggerRegisterPlayerMouseEventBJ takes "));
		assertEquals("", BlizzardSupplement.missingFrom(OLD_COMMON, OLD_BLIZZARD + blizzard));
		assertFalse(CommonSupplement.missingFrom(OLD_COMMON).contains("HTC1"));
		assertFalse(BlizzardSupplement.missingFrom("", OLD_BLIZZARD).contains("TriggerRegisterPlayerMouseEventBJ"));
	}
}
