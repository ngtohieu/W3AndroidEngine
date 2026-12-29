package com.etheller.warsmash.parsers.jass.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.CompoundDataSource;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.datasources.GraphicsSet;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.util.KeptBetweenGames;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.SimulationChecksum;

/** A game that follows others in one process, a map with tables and ground of its own among them, goes as it does alone. */
class SecondGameTest {
	private static final int STEPS = 20 * 90;

	@TempDir
	Path game;
	@TempDir
	Path map;

	private static void write(final Path folder, final String name, final String text) throws IOException {
		final Path file = folder.resolve(name);
		Files.createDirectories(file.getParent());
		Files.write(file, text.getBytes(StandardCharsets.UTF_8));
	}

	private static String slk(final List<String> columns, final List<List<String>> rows) {
		final StringBuilder out = new StringBuilder("ID;PWXL;N;E\r\nB;X" + columns.size() + ";Y" + (rows.size() + 1)
				+ ";D0\r\n");
		for (int y = 0; y <= rows.size(); y++) {
			final List<String> row = y == 0 ? columns : rows.get(y - 1);
			for (int x = 0; x < row.size(); x++) {
				out.append("C;" + (x == 0 ? "Y" + (y + 1) + ";" : "") + "X" + (x + 1) + ";K\"" + row.get(x) + "\"\r\n");
			}
		}
		return out.append("E\r\n").toString();
	}

	/** A table of the objects of a profile with one column, which holds nothing the profile has. */
	private static String ids(final String profile, final String column, final String value) {
		final List<List<String>> rows = new ArrayList<>();
		for (final String line : profile.split("\n")) {
			if (line.startsWith("[")) {
				rows.add(Arrays.asList(line.substring(1, 5), value));
			}
		}
		return slk(Arrays.asList("ID", column), rows);
	}

	@BeforeEach
	void writeData() throws IOException {
		final String[] texts = AIPlayersWorld.objectTexts();
		write(this.game, "UI/WorldEditGameStrings.txt", "[WorldEditStrings]\r\n");
		write(this.game, "Units/HumanUnitFunc.txt", texts[0].replace("\nHP=", "\nunused="));
		write(this.game, "Units/UnitData.slk", ids(texts[0], "own", "1"));
		write(this.game, "Units/UnitBalance.slk", ids(texts[0], "HP", "420"));
		write(this.game, "Units/DestructableData.slk", slk(Arrays.asList("ID", "Name", "HP", "targType", "pathTex"),
				Arrays.asList(Arrays.asList("xTre", "Tree", "600", "tree", "own4"))));
		write(this.game, "Units/CommonAbilityFunc.txt", texts[2]);
		write(this.game, "Units/AbilityData.slk", ids(texts[2], "own", "1"));
		write(this.game, "Units/HumanUpgradeFunc.txt", texts[3]);
		write(this.game, "Units/UpgradeData.slk", ids(texts[3], "own", "1"));

		write(this.map, "Units/UnitBalance.slk", ids(texts[0], "HP", "300"));
		write(this.map, "Units/HumanUnitFunc.txt",
				texts[0].replace("\nHP=", "\nunused=").replace("\nspd=270", "\nspd=200"));
	}

	private List<Integer> play(final boolean withMap) throws Exception {
		final DataSource own = new FolderDataSource(this.map);
		final DataSource data = withMap
				? new CompoundDataSource(Arrays.asList(new FolderDataSource(this.game), own))
				: new FolderDataSource(this.game);
		final AIPlayersWorld world = AIPlayersWorld.withData(3, Warcraft3MapRuntimeObjectData.load(data, true, null,
				null, GraphicsSet.CLASSIC, false, withMap ? own : null));
		if (withMap) {
			// other ground: nobody on foot gets from one half to the other
			world.hedge(5000);
		}
		for (final String walker : new String[] { "aWor", "aFoo", "AHer" }) {
			world.game.prewarmPathingParts(world.game.getUnitData().getUnitType(War3ID.fromString(walker)));
		}
		final List<Integer> checksums = new ArrayList<>();
		for (int step = 1; step <= STEPS; step++) {
			world.game.update();
			if ((step % 200) == 0) {
				checksums.add(SimulationChecksum.compute(world.game));
			}
		}
		SimulationChecksum.gameClosed(world.game);
		return checksums;
	}

	@Test
	void eachGameGoesAsItDoesAlone() throws Exception {
		KeptBetweenGames.release();
		final List<Integer> plainAlone = play(false);
		KeptBetweenGames.release();
		final List<Integer> mapAlone = play(true);
		assertNotEquals(plainAlone, mapAlone);

		KeptBetweenGames.release();
		assertEquals(plainAlone, play(false));
		assertEquals(mapAlone, play(true), "a map with its own tables after another game");
		assertEquals(mapAlone, play(true), "the same map again");
		assertEquals(plainAlone, play(false), "a game after that map");
	}
}
