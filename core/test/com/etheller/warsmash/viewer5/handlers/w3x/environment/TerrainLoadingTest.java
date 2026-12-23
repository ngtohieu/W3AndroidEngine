package com.etheller.warsmash.viewer5.handlers.w3x.environment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.GL30;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.IntIntMap;
import com.etheller.warsmash.datasources.DataSource;
import com.etheller.warsmash.datasources.IndependentStream;
import com.etheller.warsmash.parsers.w3x.w3e.Corner;
import com.etheller.warsmash.testing.AllocatedBytes;
import com.etheller.warsmash.testing.TestObjects;
import com.etheller.warsmash.units.DataTable;
import com.etheller.warsmash.util.ImageUtils;
import com.etheller.warsmash.util.ImageUtils.RgbaImage;
import com.etheller.warsmash.util.War3ID;
import com.etheller.warsmash.viewer5.handlers.w3x.simulation.CCliffLayout;

/** What the terrain is made of while a map loads. */
class TerrainLoadingTest {
	private static final int SIZE = 24;

	private static byte[] picture(final int seed) {
		final int side = 4;
		final ByteBuffer file = ByteBuffer.allocate(156 + 1024 + (side * side)).order(ByteOrder.LITTLE_ENDIAN);
		file.put("BLP1".getBytes(StandardCharsets.US_ASCII)).putInt(1).putInt(0).putInt(side).putInt(side).putInt(5)
				.putInt(0);
		file.putInt(28, 156 + 1024).putInt(92, side * side);
		final Random random = new Random(seed);
		for (int i = 156; i < file.capacity(); i++) {
			file.put(i, (byte) random.nextInt());
		}
		return file.array();
	}

	/** @param openers the thread each file was opened on, by its path */
	private static DataSource data(final Map<String, byte[]> files, final Map<String, Thread> openers,
			final boolean anyThread) {
		return (DataSource) Proxy.newProxyInstance(DataSource.class.getClassLoader(), new Class<?>[] { DataSource.class },
				(proxy, method, arguments) -> {
					switch (method.getName()) {
					case "has":
						return files.containsKey(arguments[0]);
					case "findFirst":
						for (final String path : (String[]) arguments[0]) {
							if (files.containsKey(path)) {
								return path;
							}
						}
						return null;
					case "opener":
						final byte[] file = files.get(arguments[0]);
						return !anyThread || (file == null) ? null : (IndependentStream.Opener) () -> {
							openers.put((String) arguments[0], Thread.currentThread());
							return new ByteArrayInputStream(file);
						};
					case "getResourceAsStream":
						openers.put((String) arguments[0], Thread.currentThread());
						return files.containsKey(arguments[0]) ? new ByteArrayInputStream(files.get(arguments[0])) : null;
					default:
						return method.getReturnType() == boolean.class ? (Object) false : null;
					}
				});
	}

	@Test
	void thePicturesAreDecodedOnHelperThreads() throws IOException {
		final Map<String, byte[]> files = new TreeMap<>();
		for (int i = 0; i < 20; i++) {
			files.put("Tile" + i + ".blp", picture(i));
		}
		for (final boolean anyThread : new boolean[] { true, false }) {
			final Map<String, Thread> openers = java.util.Collections.synchronizedMap(new TreeMap<>());
			final DataSource data = data(files, openers, anyThread);
			final TerrainPictures pictures = new TerrainPictures(data);
			for (int i = 0; i < 20; i++) {
				pictures.add("Tile" + i + ".blp", 0, i < 12);
			}
			pictures.start();
			for (int i = 0; i < 20; i++) {
				if ((i % 5) == 3) {
					// a tile whose picture the terrain does not take
					continue;
				}
				final String path = "Tile" + i + ".blp";
				final RgbaImage image = pictures.get(path, "tile", true, 0);
				if (anyThread) {
					assertNotSame(Thread.currentThread(), openers.get(path));
				}
				assertEquals(ImageUtils.getAnyExtensionRgbaImage(data, path, "tile", true, 0).getPixels(),
						image.getPixels());
			}
			// one that was not added is read all the same
			assertEquals(4, pictures.get("Tile1.blp", "tile", true, 0).getWidth());
		}
	}

	private static Terrain ground() {
		final Terrain terrain = TestObjects.allocate(Terrain.class);
		TestObjects.set(terrain, "columns", SIZE);
		TestObjects.set(terrain, "rows", SIZE);
		TestObjects.set(terrain, "mapSize", new int[] { SIZE, SIZE });
		TestObjects.set(terrain, "centerOffset", new float[] { 0, 0 });
		final float[] heights = new float[SIZE * SIZE];
		final Random random = new Random(5);
		for (int i = 0; i < heights.length; i++) {
			heights[i] = random.nextFloat() * 4;
		}
		TestObjects.set(terrain, "groundCornerHeights", heights);
		TestObjects.set(terrain, "waterHeights", new float[SIZE * SIZE]);
		TestObjects.set(terrain, "waterExistsData", new byte[SIZE * SIZE]);
		return terrain;
	}

	@Test
	void theSurfaceOfFlyersIsMadeWhileTheMapLoadsOn() {
		final List<float[]> areas = new ArrayList<>();
		areas.add(new float[] { 500, 500, 900, 900, 700 });
		final Terrain expected = ground();
		expected.buildFlyerHeights(6, 3, areas);

		final CountDownLatch goneOn = new CountDownLatch(1);
		final boolean[] waited = new boolean[1];
		final Terrain terrain = ground();
		terrain.buildFlyerHeights(6, 3, new AbstractList<float[]>() {
			@Override
			public float[] get(final int index) {
				return areas.get(index);
			}

			@Override
			public int size() {
				try {
					waited[0] |= goneOn.await(2, TimeUnit.SECONDS);
				}
				catch (final InterruptedException e) {
					throw new IllegalStateException(e);
				}
				return areas.size();
			}
		});
		goneOn.countDown();
		for (float x = 10; x < 2900; x += 97) {
			assertEquals(expected.getFlyerHeight(x, 700), terrain.getFlyerHeight(x, 700));
			assertEquals(expected.getFlyerHeight(x, 700, 1), terrain.getFlyerHeight(x, 700, 1));
		}
		assertTrue(waited[0], "the loading waited for the surface");
	}

	@Test
	void theGroundImagesOfATileAreSortedWithoutGarbage() {
		final Terrain terrain = ground();
		final Random random = new Random(9);
		final Corner[][] stored = new Corner[SIZE][SIZE];
		for (final Corner[] row : stored) {
			for (int i = 0; i < SIZE; i++) {
				row[i] = TestObjects.allocate(Corner.class);
			}
		}
		final RenderCorners corners = new RenderCorners(stored);
		final List<GroundTexture> textures = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			textures.add(TestObjects.allocate(GroundTexture.class));
		}
		for (int i = 0; i < SIZE; i++) {
			for (int j = 0; j < SIZE; j++) {
				corners.setGroundTexture(i, j, random.nextInt(6));
			}
		}
		TestObjects.set(terrain, "corners", corners);
		TestObjects.set(terrain, "groundTextures", textures);
		final short[] list = new short[(SIZE - 1) * (SIZE - 1) * 4];
		TestObjects.set(terrain, "groundTextureList", list);
		TestObjects.set(terrain, "groundTextureData", -1);
		final Rectangle all = new Rectangle(0, 0, SIZE - 1, SIZE - 1);
		terrain.updateGroundTextures(all);
		for (int j = 0; j < (SIZE - 1); j++) {
			for (int i = 0; i < (SIZE - 1); i++) {
				final int[] around = { corners.getGroundTexture(i + 1, j), corners.getGroundTexture(i, j),
						corners.getGroundTexture(i + 1, j + 1), corners.getGroundTexture(i, j + 1) };
				final TreeSet<Integer> sorted = new TreeSet<>();
				for (final int texture : around) {
					sorted.add(texture);
				}
				int at = ((j * (SIZE - 1)) + i) * 4;
				final int end = at + 4;
				assertEquals(sorted.pollFirst().intValue(), list[at++]);
				for (final int texture : sorted) {
					int corner = 0;
					for (int k = 0; k < 4; k++) {
						corner |= around[k] == texture ? 1 << k : 0;
					}
					assertEquals((short) (texture + (corner << GroundBanks.ID_BITS)), list[at++]);
				}
				while (at < end) {
					assertEquals((short) GroundBanks.NO_IMAGE, list[at++]);
				}
			}
		}
		final long bytes = AllocatedBytes.perRun(() -> terrain.updateGroundTextures(all));
		assertTrue(bytes < 4096, bytes + " bytes");
	}

	/** A cliff type the data lacks keeps its place among the map's, without models or the picture of another. */
	@Test
	void anUnknownCliffTypeHasNoModelAndAFlatPicture() throws Exception {
		final Map<String, byte[]> files = new TreeMap<>();
		files.put("Cliff\\Known.blp", picture(1));
		final DataSource data = data(files, new TreeMap<>(), false);
		final DataTable cliffs = new DataTable(null);
		cliffs.readSLK(new ByteArrayInputStream(String.join("\n", "ID;PWXL;N;E", "B;X6;Y2;D0",
				"C;X1;Y1;K\"cliffID\"", "C;X2;K\"cliffModelDir\"", "C;X3;K\"rampModelDir\"", "C;X4;K\"texDir\"",
				"C;X5;K\"texFile\"", "C;X6;K\"groundTile\"", "C;X1;Y2;K\"CLdi\"", "C;X2;K\"Cliffs\"",
				"C;X3;K\"CliffTrans\"", "C;X4;K\"Cliff\"", "C;X5;K\"Known\"", "C;X6;K\"Ldrt\"", "E", "")
				.getBytes(StandardCharsets.US_ASCII)));
		final Terrain terrain = TestObjects.allocate(Terrain.class);
		TestObjects.set(terrain, "cliffTable", cliffs);
		TestObjects.set(terrain, "dataSource", data);
		TestObjects.set(terrain, "rows", SIZE);
		for (final String list : new String[] { "cliffTextureFiles", "cliffTextures", "cliffToGroundTexture",
				"groundTileIds", "groundTextures", "cliffMeshes" }) {
			TestObjects.set(terrain, list, new ArrayList<>());
		}
		for (final String map : new String[] { "groundTextureToId", "pathToCliff", "cliffMeshIndices" }) {
			TestObjects.set(terrain, map, new HashMap<>());
		}
		TestObjects.set(terrain, "cliffOfCell", new IntIntMap());
		TestObjects.set(terrain, "groundBanks", new GroundBanks());
		((Map<Object, Object>) TestObjects.get(terrain, "groundTextureToId")).put("Ldrt", 0);
		((List<Object>) TestObjects.get(terrain, "groundTileIds")).add(War3ID.fromString("Ldrt").getValue());
		// the map's one tile, and the blight behind it
		terrain.groundTextures.add(TestObjects.allocate(GroundTexture.class));
		terrain.groundTextures.add(TestObjects.allocate(GroundTexture.class));
		terrain.blightTextureIndex = 1;
		final List<Integer> flat = new ArrayList<>();
		final GL30 gl = (GL30) Proxy.newProxyInstance(GL30.class.getClassLoader(), new Class<?>[] { GL30.class },
				(proxy, method, arguments) -> {
					if (method.getName().equals("glTexSubImage3D")) {
						flat.add(((ByteBuffer) arguments[10]).getInt(0));
					}
					return method.getReturnType() == int.class ? (Object) 1 : null;
				});
		TestObjects.call(terrain, "loadCliffTextures",
				new Class<?>[] { List.class, TerrainPictures.class, int.class, GL30.class },
				Arrays.asList(War3ID.fromString("COdt"), War3ID.fromString("CLdi")), new TerrainPictures(data), 0, gl);

		assertNull(terrain.getCliffTextureFile(0));
		assertEquals("Cliff\\Known", terrain.getCliffTextureFile(1));
		assertEquals("[1, 0]", TestObjects.get(terrain, "cliffToGroundTexture").toString());
		assertEquals(3, terrain.groundTextures.size());
		assertEquals(2, terrain.blightTextureIndex);
		assertTrue(flat.size() >= 16);

		final Corner[][] corners = new Corner[SIZE][SIZE];
		for (final Corner[] row : corners) {
			for (int i = 0; i < SIZE; i++) {
				row[i] = new Corner();
			}
		}
		TestObjects.set(corners[2][2], "layerHeight", (byte) 1);
		terrain.corners = new RenderCorners(corners);
		final Object placed = Array.newInstance(IVec3.class, 2);
		TestObjects.set(terrain, "placedCliffs", placed);
		((Map<Object, Object>) TestObjects.get(terrain, "pathToCliff")).put("CliffsABAA0", 5);
		final CCliffLayout.Listener placer = (CCliffLayout.Listener) newPlacer(terrain);
		placer.cliff(0, 1, 1, 0, 0);
		placer.ramp(0, "Doodads\\Terrain\\CliffTrans\\CliffTransAAHL0.mdx", 1, 1, 0);
		assertNull(Array.get(placed, 0));
		placer.cliff(1, 1, 1, 0, 1);
		assertNotNull(Array.get(placed, 1));
	}

	private static Object newPlacer(final Terrain terrain) throws ReflectiveOperationException {
		final Constructor<?> constructor = Class.forName(Terrain.class.getName() + "$CliffMeshPlacer")
				.getDeclaredConstructor(Terrain.class);
		constructor.setAccessible(true);
		return constructor.newInstance(terrain);
	}
}
