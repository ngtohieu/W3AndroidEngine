package com.etheller.warsmash.parsers.w3x.objectdata;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.units.StandardObjectData.WarcraftData;
import com.etheller.warsmash.units.custom.Change;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.War3ID;

/** The object editor files of a map, also when a map protector left a table that does not read. */
class MapObjectChangesetsTest {
	/** A custom object whose first change has no field id, as a protected map's doodad table has. */
	private static byte[] scrambledTable() {
		final ByteBuffer buffer = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN);
		buffer.putInt(2).putInt(0).putInt(1);
		buffer.put("IRcy".getBytes(StandardCharsets.US_ASCII)).put("D000".getBytes(StandardCharsets.US_ASCII));
		buffer.putInt(1).putInt(0).putInt(3).putInt(0).putInt(0);
		return java.util.Arrays.copyOf(buffer.array(), buffer.position());
	}

	private static MapObjectChangesets read(final Path folder) throws IOException {
		return MapObjectChangesets.read(new FolderDataSource(folder), false, null, null, new WarcraftData(null),
				new WarcraftData(null));
	}

	@Test
	void theObjectBeforeTheScrambledPlaceIsKept(@TempDir final Path folder) throws IOException {
		Files.write(folder.resolve("war3map.w3d"), scrambledTable());
		Files.write(folder.resolve("war3map.w3u"), scrambledTable());
		final MapObjectChangesets changesets = read(folder);
		assertEquals("[D000]", changesets.doodads.getCustom().keySet().toString());
		assertEquals("[D000]", changesets.units.getCustom().keySet().toString());
	}

	@Test
	void theTablesAfterADamagedOneAreRead(@TempDir final Path folder) throws IOException {
		Files.write(folder.resolve("war3map.w3u"), scrambledTable());
		Files.write(folder.resolve("war3map.w3a"), scrambledTable());
		Files.write(folder.resolve("war3mapSkin.w3u"), modelOf("hfoo", "war3mapImported\\Mission.mdl"));
		final MapObjectChangesets changesets = read(folder);
		assertEquals("[D000]", changesets.units.getCustom().keySet().toString());
		assertEquals("[D000]", changesets.abilities.getCustom().keySet().toString());
		assertEquals("war3mapImported\\Mission.mdl", modelChange(changesets, "hfoo"));
	}

	/** A unit table that changes the model of a standard unit, as the object editor writes it. */
	private static byte[] modelOf(final String unitId, final String model) {
		final ByteBuffer buffer = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN);
		buffer.putInt(1).putInt(1);
		buffer.put(unitId.getBytes(StandardCharsets.US_ASCII)).putInt(0);
		buffer.putInt(1);
		buffer.put("umdl".getBytes(StandardCharsets.US_ASCII)).putInt(3);
		buffer.put(model.getBytes(StandardCharsets.US_ASCII)).put((byte) 0);
		buffer.putInt(0);
		buffer.putInt(0);
		return java.util.Arrays.copyOf(buffer.array(), buffer.position());
	}

	private static String modelChange(final MapObjectChangesets changesets, final String unitId) {
		final Change change = changesets.units.getOriginal().get(War3ID.fromString(unitId)).getChanges()
				.get(War3ID.fromString("umdl")).get(0);
		return change.getStrval();
	}

	@Test
	void campaignSkinTableCarriesTheModelsOfTheCampaign(@TempDir final Path folder) throws IOException {
		Files.write(folder.resolve("war3campaignSkin.w3u"), modelOf("hfoo", "war3campImported\\Footman.mdl"));
		assertEquals("war3campImported\\Footman.mdl", modelChange(read(folder), "hfoo"));
	}

	@Test
	void artOfTheMapIsOverTheArtOfItsCampaign(@TempDir final Path folder) throws IOException {
		Files.write(folder.resolve("war3campaignSkin.w3u"), modelOf("hfoo", "war3campImported\\Campaign.mdl"));
		Files.write(folder.resolve("war3mapSkin.w3u"), modelOf("hfoo", "war3mapImported\\Mission.mdl"));
		assertEquals("war3mapImported\\Mission.mdl", modelChange(read(folder), "hfoo"));
	}

	@Test
	void tablesOfTheMapAreOverTheTablesOfItsCampaign(@TempDir final Path folder) throws IOException {
		Files.write(folder.resolve("war3campaign.w3u"), modelOf("hfoo", "war3campImported\\Campaign.mdl"));
		Files.write(folder.resolve("war3map.w3u"), modelOf("hfoo", "war3mapImported\\Mission.mdl"));
		assertEquals("war3mapImported\\Mission.mdl", modelChange(read(folder), "hfoo"));
	}

	@Test
	void campaignTableStaysWhereTheMapSaysNothing(@TempDir final Path folder) throws IOException {
		Files.write(folder.resolve("war3campaign.w3u"), modelOf("hfoo", "war3campImported\\Campaign.mdl"));
		Files.write(folder.resolve("war3map.w3u"), modelOf("hrif", "war3mapImported\\Mission.mdl"));
		final MapObjectChangesets changesets = read(folder);
		assertEquals("war3campImported\\Campaign.mdl", modelChange(changesets, "hfoo"));
		assertEquals("war3mapImported\\Mission.mdl", modelChange(changesets, "hrif"));
	}

	/** The same number is another text in each table: a campaign's file is read with the campaign's, a map's with the map's. */
	@Test
	void eachFileIsReadWithTheStringsOfItsOwn(@TempDir final Path folder) throws IOException {
		Files.write(folder.resolve("war3campaign.wts"), strings("STRING 5\n{\ncampaign.mdl\n}\nSTRING 6\n{\nonly.mdl\n}\n"));
		Files.write(folder.resolve("war3map.wts"), strings("STRING 5\n{\nmap.mdl\n}\n"));
		Files.write(folder.resolve("war3campaign.w3u"), modelOf("hfoo", "TRIGSTR_005"));
		Files.write(folder.resolve("war3map.w3u"), modelOf("hrif", "TRIGSTR_005"));
		assertEquals("campaign.mdl", modelInGame(folder, "hfoo"));
		assertEquals("map.mdl", modelInGame(folder, "hrif"));
		// a number the map's table does not have is not looked up in the campaign's
		Files.write(folder.resolve("war3map.w3u"), modelOf("hrif", "TRIGSTR_006"));
		assertEquals("", modelInGame(folder, "hrif"));
	}

	private static byte[] strings(final String table) {
		return table.getBytes(StandardCharsets.UTF_8);
	}

	private static String modelInGame(final Path folder, final String unitId) throws IOException {
		final FolderDataSource source = new FolderDataSource(folder);
		return modelChange(MapObjectChangesets.read(source, true, Warcraft3MapObjectData.loadWTS(source),
				Warcraft3MapObjectData.loadCampaignWTS(source), new WarcraftData(null), new WarcraftData(null)), unitId);
	}

	/** A custom unit table with one entry on the given base unit and one model change. */
	private static byte[] customOn(final String baseId, final String customId, final String model) {
		final ByteBuffer buffer = ByteBuffer.allocate(128).order(ByteOrder.LITTLE_ENDIAN);
		buffer.putInt(2).putInt(0).putInt(1);
		buffer.put(baseId.getBytes(StandardCharsets.US_ASCII)).put(customId.getBytes(StandardCharsets.US_ASCII));
		buffer.putInt(1);
		buffer.put("umdl".getBytes(StandardCharsets.US_ASCII)).putInt(3);
		buffer.put(model.getBytes(StandardCharsets.US_ASCII)).put((byte) 0);
		buffer.putInt(0);
		return java.util.Arrays.copyOf(buffer.array(), buffer.position());
	}

	@Test
	void customObjectOfTheMapKeepsTheBaseObjectOfTheMap(@TempDir final Path folder) throws IOException {
		Files.write(folder.resolve("war3campaign.w3u"), customOn("hfoo", "u000", "a.mdl"));
		Files.write(folder.resolve("war3map.w3u"), customOn("hkni", "u000", "b.mdl"));
		final MapObjectChangesets changesets = read(folder);
		assertEquals("hkni", changesets.units.getCustom().get(War3ID.fromString("u000")).getOldId().toString());
	}

	/** The log names the file, the byte in it, and the object once. */
	@Test
	void theLogNamesThePlaceAndTheObject(@TempDir final Path folder) throws IOException {
		final byte[] table = customOn("hfoo", "u000", "a.mdl");
		Files.write(folder.resolve("war3map.w3u"), java.util.Arrays.copyOf(table, table.length - 2));
		DataErrors.clear();
		read(folder);
		assertEquals("[bad data entry: war3map.w3u: what follows byte " + (table.length - 2)
				+ ", in object u000 is not read: the file ends here]", DataErrors.entries().toString());
		DataErrors.clear();
	}
}
