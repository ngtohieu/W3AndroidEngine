package com.etheller.warsmash.viewer5.handlers.w3x;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.etheller.warsmash.datasources.FolderDataSource;
import com.etheller.warsmash.parsers.w3x.War3Map;
import com.etheller.warsmash.parsers.w3x.doo.TerrainDoodad;
import com.etheller.warsmash.parsers.w3x.doo.War3MapDoo;
import com.etheller.warsmash.parsers.w3x.objectdata.Warcraft3MapRuntimeObjectData;
import com.etheller.warsmash.parsers.w3x.w3i.War3MapW3i;
import com.etheller.warsmash.testing.ClosingStream;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.units.GameObject;
import com.etheller.warsmash.units.ObjectData;
import com.etheller.warsmash.util.DataErrors;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.data.CPathingTextures;
import com.google.common.io.LittleEndianDataOutputStream;

class MapViewerDoodadsPathingFileTest {
	@Test
	void thePathingTextureOfATerrainDoodadIsReadAndItsFileClosed() {
		final ClosingStream stream = ClosingStream.of(ClosingStream.tga());
		final War3Map map = TestObjects.allocate(War3Map.class);
		TestObjects.set(map, "dataSource", stream.everyFile());
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		viewer.mapMpq = map;
		viewer.pathingTextures = new CPathingTextures(map);

		final GameObject row = (GameObject) Proxy.newProxyInstance(GameObject.class.getClassLoader(),
				new Class<?>[] { GameObject.class }, (proxy, method, args) -> "pathTex".equals(args[0]) ? "Path.tga" : "a.mdx");
		final ObjectData doodads = (ObjectData) Proxy.newProxyInstance(ObjectData.class.getClassLoader(),
				new Class<?>[] { ObjectData.class }, (proxy, method, args) -> row);
		final Warcraft3MapRuntimeObjectData modifications = TestObjects.allocate(Warcraft3MapRuntimeObjectData.class);
		TestObjects.set(modifications, "doodads", doodads);

		// ends at the terrain, which this viewer has none of
		assertThrows(IllegalStateException.class,
				() -> TestObjects.call(TestObjects.allocate(MapViewerDoodads.class), "loadTerrainDoodad",
						new Class<?>[] { War3MapViewer.class, Warcraft3MapRuntimeObjectData.class, TerrainDoodad.class },
						viewer, modifications, TestObjects.allocate(TerrainDoodad.class)));
		assertEquals(0xFF030201, viewer.pathingTextures.get("path.tga").getRGB(0, 0));
		assertTrue(stream.closed);
	}

	@Test
	void aTerrainDoodadOfAnUnknownTypeIsLeftOut() {
		final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
		TestObjects.set(viewer, "terrainDoodads", new ArrayList<>());
		final ObjectData doodads = (ObjectData) Proxy.newProxyInstance(ObjectData.class.getClassLoader(),
				new Class<?>[] { ObjectData.class }, (proxy, method, args) -> null);
		final Warcraft3MapRuntimeObjectData modifications = TestObjects.allocate(Warcraft3MapRuntimeObjectData.class);
		TestObjects.set(modifications, "doodads", doodads);
		DataErrors.clear();
		TestObjects.call(TestObjects.allocate(MapViewerDoodads.class), "loadTerrainDoodad",
				new Class<?>[] { War3MapViewer.class, Warcraft3MapRuntimeObjectData.class, TerrainDoodad.class }, viewer,
				modifications, TestObjects.allocate(TerrainDoodad.class));
		assertTrue(viewer.terrainDoodads.isEmpty());
		assertEquals(1, DataErrors.size());
		DataErrors.clear();
	}

	@Test
	void aCutTableOfPlacedThingsStopsAGameOfSeveralMachines(@TempDir final Path temp) throws Exception {
		final War3MapW3i info = TestObjects.allocate(War3MapW3i.class);
		for (final String file : new String[] { "war3map.doo", "war3mapUnits.doo" }) {
			final Path folder = Files.createDirectories(temp.resolve(file + ".w3x"));
			// the version, then the file ends
			Files.write(folder.resolve(file), new byte[] { 'W', '3', 'd', 'o', 8, 0, 0, 0, 11, 0 });
			final War3Map map = new War3Map(new FolderDataSource(Files.createDirectories(temp.resolve("data"))),
					folder.toFile());
			readPlaced(map, file, info);
			map.getLeftOutFiles().requireSameGame();
			final IOException refused = assertThrows(IOException.class, () -> readPlaced(map, file, info));
			assertTrue(refused.getMessage().contains(file), refused.getMessage());
			// what a protected map has in its place is the same nothing for everyone
			Files.write(folder.resolve(file), new byte[] { 'n', 'o', 'n', 'e', 8, 0, 0, 0 });
			readPlaced(map, file, info);
		}
	}

	private static void readPlaced(final War3Map map, final String file, final War3MapW3i info) throws IOException {
		if (file.equals("war3map.doo")) {
			assertTrue(map.readDoodads(info).getDoodads().isEmpty());
		}
		else {
			assertTrue(map.readUnits(info).getUnits().isEmpty());
		}
	}

	@Test
	void aDamagedPathingTextureOfAPlacedTerrainDoodadStopsAGameOfSeveralMachines(@TempDir final Path temp)
			throws Exception {
		final String path = "war3mapImported\\Ramp.tga";
		final Path folder = Files.createDirectories(temp.resolve("Test.w3x"));
		Files.createDirectories(folder.resolve("war3mapImported"));
		Files.write(folder.resolve("war3mapImported/Ramp.tga"), new byte[] { 2, 0, 0, 0, 9, 9, 9 });
		final War3MapW3i info = TestObjects.allocate(War3MapW3i.class);
		final War3MapDoo doo = new War3MapDoo(null, info);
		final TerrainDoodad ramp = new TerrainDoodad();
		ramp.setId(War3ID.fromString("YTlb"));
		doo.getTerrainDoodads().add(ramp);
		try (LittleEndianDataOutputStream out = new LittleEndianDataOutputStream(
				Files.newOutputStream(folder.resolve("war3map.doo")))) {
			doo.save(out, info);
		}
		for (final String field : new String[] { "pathTex", "UserList" }) {
			final War3Map map = new War3Map(new FolderDataSource(Files.createDirectories(temp.resolve("data"))),
					folder.toFile());
			map.getLeftOutFiles().requireSameGame();
			final War3MapViewer viewer = TestObjects.allocate(War3MapViewer.class);
			viewer.mapMpq = map;
			viewer.pathingTextures = new CPathingTextures(map);
			final DataTable doodads = new DataTable(null);
			doodads.readTXT(new ByteArrayInputStream(
					("[YTlb]\n" + field + "=" + path + "\n").getBytes(StandardCharsets.US_ASCII)), true);
			final Warcraft3MapRuntimeObjectData modifications = TestObjects.allocate(Warcraft3MapRuntimeObjectData.class);
			TestObjects.set(modifications, "doodads", doodads);
			if (field.equals("pathTex")) {
				final IOException refused = assertThrows(IOException.class,
						() -> MapViewerDoodads.queueDoodadsAndDestructibles(viewer, modifications, info, null));
				assertTrue(refused.getMessage().contains(path), refused.getMessage());
			}
			else {
				// what no placed terrain doodad names is not looked at; there is no loader to go on with
				assertThrows(NullPointerException.class,
						() -> MapViewerDoodads.queueDoodadsAndDestructibles(viewer, modifications, info, null));
			}
		}
	}
}
