package com.etheller.warsmash.viewer5.handlers.w3x;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Vector3;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapObjectData;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.Element;
import com.etheller.warsmash.units.StandardObjectData;
import com.etheller.warsmash.units.custom.WTS;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.Log;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.util.WorldEditStrings;
import com.etheller.warsmash.viewer5.FogSettings;
import com.etheller.warsmash.viewer5.Texture;
import com.etheller.warsmash.viewer5.gl.Extensions;
import com.etheller.warsmash.viewer5.handlers.w3x.War3MapViewer.SelectionCircleSize;
import com.etheller.warsmash.viewer5.handlers.w3x.environment.Terrain;
import com.etheller.warsmash.viewer5.handlers.w3x.lightning.LightningEffectModel;
import com.etheller.warsmash.viewer5.handlers.w3x.lightning.LightningEffectModelHandler;
import com.etheller.warsmash.viewer5.handlers.w3x.rendersim.WeatherType;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnit;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitClassification;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CUnitType;
import com.etheller.warsmash.viewer5.handlers.w3x.ui.sound.KeyedSounds;

/**
 * Loads the data tables, sounds and lists a map viewer needs before and while a map loads.
 */
final class MapViewerLoading {
	private MapViewerLoading() {
	}

	static void loadSLKs(final War3MapViewer viewer, final WorldEditStrings worldEditStrings) throws IOException {
		viewer.doodadsAndDestructiblesLoaded = true;

		loadLightningData(viewer, worldEditStrings);
		loadWeatherData(viewer, worldEditStrings);

		viewer.unitsAndItemsLoaded = true;

		viewer.unitAckSoundsTable = new DataTable(worldEditStrings);
		viewer.unitAckSoundsTable.readSLK(viewer.dataSource, "UI\\SoundInfo\\UnitAckSounds.slk");
		viewer.unitCombatSoundsTable = new DataTable(worldEditStrings);
		viewer.unitCombatSoundsTable.readSLK(viewer.dataSource, "UI\\SoundInfo\\UnitCombatSounds.slk");
		viewer.animSoundsTable = new DataTable(worldEditStrings);
		viewer.animSoundsTable.readSLK(viewer.dataSource, "UI\\SoundInfo\\AnimSounds.slk");
		for (final DataTable sounds : new DataTable[] { viewer.unitAckSoundsTable, viewer.unitCombatSoundsTable,
				viewer.animSoundsTable }) {
			viewer.getDialogueLabels().resolve(sounds, viewer.isHdGraphics());
		}
		viewer.miscData = readMiscData(viewer.dataSource, worldEditStrings);
		viewer.simulationMiscData = viewer.dataSource.graphicsIndependent() == viewer.dataSource ? viewer.miscData
				: readMiscData(viewer.dataSource.graphicsIndependent(), worldEditStrings);
		viewer.misc = viewer.miscData.get("Misc");
		// What ResetTerrainFog returns a map without fog of its own to: the editor's default terrain fog.
		final Element zFogElement = viewer.miscData.get("TerrainZFog");
		if (zFogElement != null) {
			viewer.defaultFogSettings = FogSettings.parse(zFogElement, viewer.getGameData().getGameVersion());
		}
		final Element light = viewer.miscData.get("Light");
		final float lightX = light.getFieldFloatValue("Direction", 0);
		final float lightY = light.getFieldFloatValue("Direction", 1);
		final float lightZ = light.getFieldFloatValue("Direction", 2);
		viewer.lightDirection = new Vector3(lightX, lightY, lightZ).nor();
		viewer.unitGlobalStrings = new DataTable(worldEditStrings);
		try (InputStream miscDataTxtStream = viewer.dataSource.getResourceAsStream("Units\\UnitGlobalStrings.txt")) {
			viewer.unitGlobalStrings.readTXT(miscDataTxtStream, true);
		}
		final Element categories = viewer.unitGlobalStrings.get("Categories");
		for (final CUnitClassification unitClassification : CUnitClassification.values()) {
			if (unitClassification.getLocaleKey() != null) {
				final String displayName = categories.getField(unitClassification.getLocaleKey());
				unitClassification.setDisplayName(displayName);
			}
		}
		viewer.selectionCircleSizes.clear();
		final Element selectionCircleData = viewer.miscData.get("SelectionCircle");
		final int selectionCircleNumSizes = selectionCircleData.getFieldValue("NumSizes");
		for (int i = 0; i < selectionCircleNumSizes; i++) {
			final String indexString = i < 10 ? "0" + i : Integer.toString(i);
			final float size = selectionCircleData.getFieldFloatValue("Size" + indexString);
			final String texture = selectionCircleData.getField("Texture" + indexString);
			final String textureDotted = selectionCircleData.getField("TextureDotted" + indexString);
			viewer.selectionCircleSizes.add(new SelectionCircleSize(size, texture, textureDotted));
		}
		viewer.selectionCircleScaleFactor = selectionCircleData.getFieldFloatValue("ScaleFactor");
		viewer.imageWalkableZOffset = selectionCircleData.getFieldValue("ImageWalkableZOffset");
		viewer.selectionCircleColorFriend = War3MapViewer.parseColor(selectionCircleData, "ColorFriend");
		viewer.selectionCircleColorNeutral = War3MapViewer.parseColor(selectionCircleData, "ColorNeutral");
		viewer.selectionCircleColorEnemy = War3MapViewer.parseColor(selectionCircleData, "ColorEnemy");

		viewer.uiSoundsTable = readInterfaceSounds(viewer.dataSource, worldEditStrings);
	}

	static DataTable readInterfaceSounds(final DataSource data, final WorldEditStrings worldEditStrings)
			throws IOException {
		final DataTable sounds = new DataTable(worldEditStrings);
		sounds.readSLK(data, "UI\\SoundInfo\\UISounds.slk");
		sounds.readSLK(data, "UI\\SoundInfo\\AmbienceSounds.slk");
		sounds.readSLK(data, "UI\\SoundInfo\\AbilitySounds.slk");
		// CreateMIDISound labels (day and night ambience) live here; 3.0 ships them as audio files.
		sounds.readSLK(data, "UI\\SoundInfo\\AmbientMusic.slk");
		return sounds;
	}

	/**
	 * The game's constants as these data have them. The simulation's come from the data without graphics packages, so
	 * every graphics set plays by the same ones.
	 */
	static DataTable readMiscData(final DataSource data, final WorldEditStrings worldEditStrings) throws IOException {
		final DataTable miscData = new DataTable(worldEditStrings);
		for (final String file : new String[] { "UI\\MiscData.txt", "Units\\MiscData.txt", "Units\\MiscGame.txt",
				"UI\\MiscUI.txt", "UI\\SoundInfo\\MiscData.txt" }) {
			try (InputStream stream = data.getResourceAsStream(file)) {
				miscData.readTXT(stream, true);
			}
		}
		for (final String file : new String[] { "war3campaignMisc.txt", "war3mapMisc.txt" }) {
			if (data.has(file)) {
				try (InputStream stream = data.getResourceAsStream(file)) {
					miscData.readTXT(stream, true);
				}
			}
		}
		final Element misc = miscData.get("Misc");
		// TODO Find the upkeep constants inside the assets files ?????
		if (!misc.hasField("UpkeepUsage")) {
			misc.setField("UpkeepUsage", "50,80,10000,10000,10000,10000,10000,10000,10000,10000");
		}
		if (!misc.hasField("UpkeepGoldTax")) {
			misc.setField("UpkeepGoldTax", "0.00,0.30,0.60,0.60,0.60,0.60,0.60,0.60,0.60,0.60");
		}
		if (!misc.hasField("UpkeepLumberTax")) {
			misc.setField("UpkeepLumberTax", "0.00,0.00,0.00,0.00,0.00,0.00,0.00,0.00,0.00,0.00");
		}
		return miscData;
	}

	static TextTagConfig parseTextTagConfig(final Element misc, final String name) {
		final Color color = War3MapViewer.parseColor(misc, name + "TextColor");
		final String velocityKey = name + "TextVelocity";
		final float[] velocity = { misc.getFieldFloatValue(velocityKey, 0), misc.getFieldFloatValue(velocityKey, 1),
				misc.getFieldFloatValue(velocityKey, 2) };
		final float lifetime = misc.getFieldFloatValue(name + "TextLifetime");
		final float fadeStart = misc.getFieldFloatValue(name + "TextFadeStart");
		final float height = misc.getFieldFloatValue(name + "TextHeight");
		return new TextTagConfig(color, velocity, lifetime, fadeStart, height);
	}

	static void loadLightningData(final War3MapViewer viewer, final WorldEditStrings worldEditStrings) throws IOException {
		viewer.lightningDataTable = new DataTable(worldEditStrings);
		viewer.lightningDataTable.readSLK(viewer.dataSource, "Splats\\LightningData.slk");
		viewer.lightningTypeToModel = new HashMap<>();
		final LightningEffectModelHandler lightningEffectModelHandler = new LightningEffectModelHandler();
		lightningEffectModelHandler.load(viewer);
		for (final String key : viewer.lightningDataTable.keySet()) {
			final String typeId = key;
			final Element element = viewer.lightningDataTable.get(key);
			final String textureFilePath = ImageUtils.tableTexturePath(element.getField("Dir"), element.getField("file"));
			final float avgSegLen = element.getFieldFloatValue("AvgSegLen");
			final float width = element.getFieldFloatValue("Width");
			final float r = element.getFieldFloatValue("R");
			final float g = element.getFieldFloatValue("G");
			final float b = element.getFieldFloatValue("B");
			final float a = element.getFieldFloatValue("A");
			final float noiseScale = element.getFieldFloatValue("NoiseScale");
			final float texCoordScale = element.getFieldFloatValue("TexCoordScale");
			final float duration = element.getFieldFloatValue("Duration");
			final int version = element.getFieldValue("version");
			final LightningEffectModel lightningEffectModel = new LightningEffectModel(lightningEffectModelHandler,
					viewer, ".lightning", viewer.mapPathSolver, "<lightning:" + key + ">", typeId, textureFilePath,
					avgSegLen, width, new float[] { r / 255f, g / 255f, b / 255f, a / 255f }, noiseScale, texCoordScale,
					duration, version);
			lightningEffectModel.loadData(null, null);
			viewer.lightningTypeToModel.put(typeId, lightningEffectModel);
		}
	}

	static void loadWeatherData(final War3MapViewer viewer, final WorldEditStrings worldEditStrings) throws IOException {
		final DataTable weatherTable = new DataTable(worldEditStrings);
		weatherTable.readSLK(viewer.dataSource, "TerrainArt\\Weather.slk");
		viewer.weatherTypes = new HashMap<>();
		for (final String key : weatherTable.keySet()) {
			if (key.length() != 4) {
				// Scripts name a weather effect by rawcode, so a longer row name from a map's own data cannot be used.
				continue;
			}
			viewer.weatherTypes.put(War3ID.fromString(key), new WeatherType(key, weatherTable.get(key)));
		}
	}

	static DataTable loadWorldEditData(final War3MapViewer viewer, final War3Map map) {
		final StandardObjectData standardObjectData = new StandardObjectData(map);
		viewer.worldEditData = standardObjectData.getWorldEditData();
		return viewer.worldEditData;
	}

	static WTS preloadWTS(final War3MapViewer viewer, final War3Map map) {
		try {
			viewer.preloadedWTS = Warcraft3MapObjectData.loadWTS(map);
			return viewer.preloadedWTS;
		} catch (final IOException e) {
			throw new RuntimeException(e);
		}
	}

	static void loadSounds(final War3MapViewer viewer) {
		viewer.uiSounds = new KeyedSounds(viewer.uiSoundsTable, viewer.mapMpq);
	}

	/**
	 * Decodes the sounds the first minutes of a game play as soon as the map's script has made its starting units in
	 * the first game step, before the player can click anything: the answers to selecting and
	 * ordering the local player's units, the selection and ready answers of every unit type they can build, train or
	 * upgrade into, the selection answer of the other players' units, and these interface sounds. Android plays a
	 * sound only once it is decoded, so the first play of a sound decoded on demand came late or not at all (a unit's
	 * first answer). The rest of a unit type's answers are decoded when first played: all of them for a whole tech
	 * tree took over three times the memory. Only what is heard changes; scripts wait by the length of a file, which comes
	 * from its header and never from this.
	 */
	static void preloadSoundsAtStart(final War3MapViewer viewer, final Collection<String> interfaceSoundKeys) {
		viewer.soundsToPreload = interfaceSoundKeys;
		// The units the map file places are there already: their decoding runs while the opening steps are played.
		queueSounds(viewer, interfaceSoundKeys, false);
	}

	static void preloadSounds(final War3MapViewer viewer, final Collection<String> interfaceSoundKeys) {
		final long started = System.currentTimeMillis();
		final int[] counts = queueSounds(viewer, interfaceSoundKeys, true);
		Extensions.audio.finishLoading(War3MapViewer.SOUND_PRELOAD_WAIT_MILLIS);
		logSoundsPreloaded(counts, started);
	}

	static void logSoundsPreloaded(final int[] counts, final long started) {
		Log.info("Sounds preloaded for " + counts[0] + " unit types of the player, " + counts[1]
				+ " they can make and " + counts[2] + " others in " + (System.currentTimeMillis() - started) + " ms");
	}

	/**
	 * Starts the decoding of the sounds {@link #preloadSounds} waits for, without waiting. What is decoded already or
	 * waited for is left alone, so it can be called again as the game makes more units. The answers of the other
	 * players' units are asked for only when includeOthers is set: they are not heard before the player selects one.
	 *
	 * @return the unit types of the player, those they can make and the others
	 */
	static int[] queueSounds(final War3MapViewer viewer, final Collection<String> interfaceSoundKeys,
			final boolean includeOthers) {
		final Set<War3ID> own = new LinkedHashSet<>();
		final Set<War3ID> others = new LinkedHashSet<>();
		for (final CUnit unit : viewer.simulation.getUnits()) {
			(unit.getPlayerIndex() == viewer.localPlayerIndex ? own : others).add(unit.getTypeId());
		}
		final Set<War3ID> made = new LinkedHashSet<>(own);
		addMadeUnitTypes(viewer, made);
		made.removeAll(own);
		others.removeAll(own);
		// Decoding them together lets what the loading screen has not decoded be done on all processors at once.
		MapViewerPrewarm.prefetchSoundsOf(viewer, own, made, includeOthers ? others : Collections.<War3ID>emptySet());
		for (final String key : interfaceSoundKeys) {
			viewer.uiSounds.getSound(key).prefetch();
		}
		for (final War3ID typeId : own) {
			final UnitSoundset soundset = viewer.renderUnitTypeData.getSoundset(typeId);
			if (soundset != null) {
				soundset.preload();
			}
		}
		for (final War3ID typeId : made) {
			final UnitSoundset soundset = viewer.renderUnitTypeData.getSoundset(typeId);
			if (soundset != null) {
				soundset.ready.preload();
				soundset.what.preload();
			}
		}
		if (includeOthers) {
			for (final War3ID typeId : others) {
				final UnitSoundset soundset = viewer.renderUnitTypeData.getSoundset(typeId);
				if (soundset != null) {
					soundset.what.preload();
				}
			}
		}
		for (final String key : interfaceSoundKeys) {
			viewer.uiSounds.getSound(key).preload();
		}
		return new int[] { own.size(), made.size(), others.size() };
	}

	static void addMadeUnitTypes(final War3MapViewer viewer, final Set<War3ID> typeIds) {
		final ArrayDeque<War3ID> open = new ArrayDeque<>(typeIds);
		while (!open.isEmpty()) {
			final CUnitType unitType = viewer.simulation.getUnitData().getUnitType(open.poll());
			if (unitType == null) {
				continue;
			}
			for (final List<War3ID> made : Arrays.asList(unitType.getStructuresBuilt(), unitType.getUnitsTrained(),
					unitType.getUpgradesTo())) {
				for (final War3ID typeId : made) {
					if (typeIds.add(typeId)) {
						open.add(typeId);
					}
				}
			}
		}
	}

}
